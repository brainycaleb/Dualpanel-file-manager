package com.example.imager.data

import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.min

data class RecoveryScanSummary(
    val candidates: List<RecoverableFileCandidate>,
    val badSectorsSkipped: Int
)

/**
 * Pure read-only file recovery engine for Write-Protected, Unformatted (RAW), or Damaged USB Flash Drives.
 * Issues ZERO write operations; combines:
 * 1. Intact + Deleted (0xE5) FAT16/FAT32 directory & cluster catalog scanning
 * 2. Deep Magic-Signature File Carving (JPEG, PNG, PDF, ZIP/Office, MP4, MP3, SQLite, GIF, WAV)
 * 3. Bad-sector-tolerant raw rescue .img cloning
 */
object DriveRecoveryEngine {

    private const val MAX_CARVED_FILE_BYTES = 64L * 1024L * 1024L
    private const val PROGRESS_EMIT_INTERVAL_MS = 80L
    private val JPEG_EOF = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
    private val PNG_EOF = byteArrayOf(0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte())
    private val PDF_EOF = "%%EOF".toByteArray(StandardCharsets.US_ASCII)

    fun scanRecoverableFiles(
        dev: BlockDeviceAccess,
        ctx: CoroutineContext = EmptyCoroutineContext,
        fullCapacityScan: Boolean = true,
        onProgress: (Float, String) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ): RecoveryScanSummary {
        val candidates = mutableListOf<RecoverableFileCandidate>()
        val seenKeys = HashSet<String>()
        var badSectors = 0
        val secSize = dev.sectorSize
        val totalSectors = dev.totalSectors

        onLog("Phase 1/2: Scanning MBR, GPT, and aligned sectors for FAT16/FAT32, exFAT, NTFS, and ext4 catalogs (read-only)…", ImagerLogKind.INFO)
        val candidateVolLbas = linkedSetOf(0L, 63L, 128L, 2048L, 4096L, 8192L, 16384L, 32768L)
        val mbr = runCatching { dev.readSectors(0L, 1) }.getOrDefault(ByteArray(0))
        if (mbr.size >= 512) {
            for (i in 0 until 4) {
                val start = le32(mbr, 446 + i * 16 + 8).toLong() and 0xFFFFFFFFL
                if (start in 1L until totalSectors) candidateVolLbas.add(start)
            }
        }
        val gptEntries = if (totalSectors > 34L) runCatching { dev.readSectors(2L, 8) }.getOrDefault(ByteArray(0)) else ByteArray(0)
        for (i in 0 until (gptEntries.size / 128)) {
            val firstLba = le64(gptEntries, i * 128 + 32)
            if (firstLba in 1L until totalSectors) candidateVolLbas.add(firstLba)
        }

        for (volLba in candidateVolLbas) {
            if (volLba >= totalSectors) continue
            ctx.ensureActive()
            // 1. FAT16 / FAT32 Catalog
            val fatFound = runCatching { scanFatCatalogAt(dev, volLba) }.getOrDefault(emptyList())
            fatFound.forEach { item ->
                if (seenKeys.add("${item.fileName}:${item.startOffsetBytes}")) {
                    candidates.add(item)
                }
            }
            // 2. exFAT Catalog (Intact + Deleted entries)
            val exfatFound = runCatching { scanExFatCatalogAt(dev, volLba) }.getOrDefault(emptyList())
            exfatFound.forEach { item ->
                if (seenKeys.add("${item.fileName}:${item.startOffsetBytes}")) {
                    candidates.add(item)
                }
            }
            // 3. NTFS $MFT Catalog (Intact + Deleted FILE records)
            val ntfsFound = runCatching { scanNtfsCatalogAt(dev, volLba) }.getOrDefault(emptyList())
            ntfsFound.forEach { item ->
                if (seenKeys.add("${item.fileName}:${item.startOffsetBytes}")) {
                    candidates.add(item)
                }
            }
            // 4. ext4 Superblock Inspection
            val ext4Found = runCatching { scanExt4SuperblockAt(dev, volLba) }.getOrDefault(emptyList())
            ext4Found.forEach { item ->
                if (seenKeys.add("${item.fileName}:${item.startOffsetBytes}")) {
                    candidates.add(item)
                }
            }
        }
        if (candidates.isNotEmpty()) {
            onLog("Catalog scan found ${candidates.size} intact/deleted filesystem entries across partitions.", ImagerLogKind.SUCCESS)
        }

        onLog(
            if (fullCapacityScan) "Phase 2/2: Full-capacity signature carving across all sectors (JPEG, PNG, PDF, ZIP, MP4, MP3, SQLite, WAV)…"
            else "Phase 2/2: Fast signature carving across initial sectors (JPEG, PNG, PDF, ZIP, MP4, MP3, SQLite, WAV)…",
            ImagerLogKind.INFO
        )
        val maxCarveScanSectors = if (fullCapacityScan) {
            totalSectors
        } else {
            totalSectors.coerceAtMost((128L * 1024L * 1024L) / secSize.toLong())
        }
        val chunkSecs = 128.coerceAtMost((65536 / secSize).coerceAtLeast(1))
        var lba = 0L
        var carveIndex = 1
        var lastEmitMs = 0L

        while (lba < maxCarveScanSectors) {
            ctx.ensureActive()
            val count = min(chunkSecs.toLong(), maxCarveScanSectors - lba).toInt()
            val chunk = try {
                dev.readSectors(lba, count)
            } catch (_: Throwable) {
                // Read sector-by-sector preserving offsets so good files after bad sectors still recover!
                val built = ByteArray(count * secSize)
                for (s in 0 until count) {
                    val single = runCatching { dev.readSectors(lba + s, 1) }.getOrNull()
                    if (single == null) {
                        badSectors++
                    } else if (single.size == secSize) {
                        System.arraycopy(single, 0, built, s * secSize, secSize)
                    }
                }
                built
            }

            if (chunk.isNotEmpty()) {
                var off = 0
                while (off + 16 <= chunk.size && candidates.size < 2_500) {
                    val absOffset = lba * secSize.toLong() + off.toLong()
                    val sigMatch = detectMagicSignature(chunk, off)
                    if (sigMatch != null) {
                        val (ext, cat, estSize) = sigMatch
                        val detectedLen = measureCarvedLength(dev, absOffset, ext, estSize)
                        val name = "recovered_${carveIndex.toString().padStart(4, '0')}.$ext"
                        if (seenKeys.add("carve:$absOffset")) {
                            candidates.add(
                                RecoverableFileCandidate(
                                    id = "carve_${carveIndex++}_$absOffset",
                                    fileName = name,
                                    extension = ext,
                                    sizeBytes = detectedLen,
                                    startOffsetBytes = absOffset,
                                    recoverySource = "Raw Signature Carve",
                                    isDeletedOrOrphan = true,
                                    category = cat
                                )
                            )
                        }
                    }
                    off += secSize // Scan on sector boundaries where files start
                }
            }

            lba += count.toLong()
            val now = System.currentTimeMillis()
            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || lba >= maxCarveScanSectors) {
                lastEmitMs = now
                val pct = (lba.toFloat() / maxCarveScanSectors.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                onProgress(pct, "Carved ${candidates.size} files (${badSectors} bad sectors skipped)")
            }
        }

        onLog("Recovery scan finished: ${candidates.size} files ready to extract ($badSectors bad sectors bypassed).", ImagerLogKind.SUCCESS)
        return RecoveryScanSummary(candidates, badSectors)
    }

    fun extractRecoveredFiles(
        dev: BlockDeviceAccess,
        files: List<RecoverableFileCandidate>,
        destDir: File,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: (Int, Int, String) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ): Int {
        destDir.mkdirs()
        val secSize = dev.sectorSize
        var saved = 0
        files.forEachIndexed { idx, cand ->
            ctx.ensureActive()
            onProgress(idx + 1, files.size, cand.fileName)
            val target = resolveUniqueDestFile(destDir, cand.fileName)
            val ok = runCatching {
                FileOutputStream(target).use { out ->
                    if (cand.clusterChain.isNotEmpty() && cand.clusterSizeBytes > 0) {
                        var rem = cand.sizeBytes
                        for (clus in cand.clusterChain) {
                            if (rem <= 0L) break
                            val lba = (cand.dataRegionOffsetBytes + (clus - 2L) * cand.clusterSizeBytes.toLong()) / secSize.toLong()
                            val secs = (cand.clusterSizeBytes / secSize).coerceAtLeast(1)
                            val data = readWithBadSectorPadding(dev, lba, secs, secSize)
                            val toWrite = min(data.size.toLong(), rem).toInt()
                            out.write(data, 0, toWrite)
                            rem -= toWrite.toLong()
                        }
                    } else {
                        var offset = cand.startOffsetBytes
                        var rem = cand.sizeBytes.coerceIn(1L, MAX_CARVED_FILE_BYTES)
                        val chunkBytes = 65536
                        while (rem > 0L) {
                            val lba = offset / secSize.toLong()
                            val inSecOff = (offset % secSize.toLong()).toInt()
                            val reqBytes = min(chunkBytes.toLong(), rem + inSecOff).toInt()
                            val secs = ((reqBytes + secSize - 1) / secSize).coerceAtLeast(1)
                            val raw = readWithBadSectorPadding(dev, lba, secs, secSize)
                            val avail = (raw.size - inSecOff).coerceAtLeast(0)
                            val toWrite = min(avail.toLong(), rem).toInt()
                            if (toWrite <= 0) break
                            out.write(raw, inSecOff, toWrite)
                            offset += toWrite.toLong()
                            rem -= toWrite.toLong()
                        }
                    }
                }
                true
            }.getOrElse { err ->
                onLog("Failed extracting ${cand.fileName}: ${UsbMassStorageEngine.formatHumanReadableError(err)}", ImagerLogKind.WARN)
                false
            }
            if (ok) saved++
        }
        onLog("Extracted $saved/${files.size} recovered files into ${destDir.name}.", ImagerLogKind.SUCCESS)
        return saved
    }

    fun cloneRescueImage(
        dev: BlockDeviceAccess,
        outputImgFile: File,
        ctx: CoroutineContext = EmptyCoroutineContext,
        fullCapacityClone: Boolean = false,
        onProgress: (Long, Long, Int) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ): Int {
        outputImgFile.parentFile?.mkdirs()
        val secSize = dev.sectorSize
        val maxSectors = if (fullCapacityClone) {
            dev.totalSectors
        } else {
            dev.totalSectors.coerceAtMost((512L * 1024L * 1024L) / secSize.toLong())
        }
        val totalBytes = maxSectors * secSize.toLong()
        val chunkSecs = 128.coerceAtMost((65536 / secSize).coerceAtLeast(1))
        var lba = 0L
        var badCount = 0
        var lastCloneEmitMs = 0L

        onLog("Creating read-only sector rescue image (${OsIsoAnalyzer.formatSize(totalBytes)})…", ImagerLogKind.INFO)
        FileOutputStream(outputImgFile).use { out ->
            while (lba < maxSectors) {
                ctx.ensureActive()
                val count = min(chunkSecs.toLong(), maxSectors - lba).toInt()
                val block = try {
                    dev.readSectors(lba, count)
                } catch (_: Throwable) {
                    val zero = ByteArray(secSize)
                    val built = ByteArray(count * secSize)
                    for (s in 0 until count) {
                        val single = runCatching { dev.readSectors(lba + s, 1) }.getOrNull()
                        if (single != null && single.size == secSize) {
                            System.arraycopy(single, 0, built, s * secSize, secSize)
                        } else {
                            badCount++
                            System.arraycopy(zero, 0, built, s * secSize, secSize)
                        }
                    }
                    built
                }
                out.write(block)
                lba += count.toLong()
                val now = System.currentTimeMillis()
                if (now - lastCloneEmitMs >= PROGRESS_EMIT_INTERVAL_MS || lba >= maxSectors) {
                    lastCloneEmitMs = now
                    onProgress(lba * secSize.toLong(), totalBytes, badCount)
                }
            }
        }
        onLog("Rescue image saved to ${outputImgFile.name} ($badCount unreadable sectors padded).", ImagerLogKind.SUCCESS)
        return badCount
    }

    // ---- FAT16 / FAT32 Intact + Deleted Catalog Parser ----

    private fun scanFatCatalogAt(dev: BlockDeviceAccess, volLba: Long): List<RecoverableFileCandidate> {
        val bpb = dev.readSectors(volLba, 1)
        if (bpb.size < 512) return emptyList()
        val bps = le16(bpb, 11)
        val spc = bpb[13].toInt() and 0xFF
        val reserved = le16(bpb, 14)
        val numFats = bpb[16].toInt() and 0xFF
        val rootEntries = le16(bpb, 17)
        val fatSz16 = le16(bpb, 22)
        val fatSz32 = le32(bpb, 36).toLong() and 0xFFFFFFFFL
        if (bps != dev.sectorSize || spc !in listOf(1, 2, 4, 8, 16, 32, 64, 128) || reserved <= 0 || numFats <= 0) {
            return emptyList()
        }
        val fatSz = if (fatSz16 != 0) fatSz16.toLong() else fatSz32
        val isFat32 = (fatSz16 == 0 && rootEntries == 0)
        val rootDirSectors = ((rootEntries * 32) + bps - 1) / bps
        val firstDataSector = reserved.toLong() + numFats.toLong() * fatSz + rootDirSectors.toLong()
        val dataRegionOffset = (volLba + firstDataSector) * bps.toLong()
        val clusterBytes = spc * bps

        // Read FAT snippet (up to 512 KB) to follow chains for intact files
        val fatSectors = fatSz.coerceAtMost(1024L).toInt()
        val fatData = runCatching { dev.readSectors(volLba + reserved, fatSectors) }.getOrDefault(ByteArray(0))

        fun readClusterChain(firstClus: Long, sizeBytes: Long): List<Long> {
            val needed = ((sizeBytes + clusterBytes - 1L) / clusterBytes).coerceIn(1L, 4096L).toInt()
            val chain = mutableListOf<Long>()
            var cur = firstClus
            var guard = 0
            while (cur >= 2L && guard++ < needed + 4) {
                chain.add(cur)
                if (chain.size >= needed) break
                val next = if (isFat32) {
                    val off = (cur * 4L).toInt()
                    if (off + 4 <= fatData.size) (le32(fatData, off).toLong() and 0x0FFFFFFFL) else (cur + 1L)
                } else {
                    val off = (cur * 2L).toInt()
                    if (off + 2 <= fatData.size) (le16(fatData, off).toLong() and 0xFFFFL) else (cur + 1L)
                }
                if (next == 0L || next >= (if (isFat32) 0x0FFFFFF8L else 0xFFF8L)) {
                    // Deleted entries zero FAT entries — reconstruct contiguous clusters up to needed!
                    while (chain.size < needed) {
                        chain.add(chain.last() + 1L)
                    }
                    break
                }
                cur = next
            }
            return chain
        }

        val dirBytes = if (isFat32) {
            val rootClus = (le32(bpb, 44).toLong() and 0xFFFFFFFFL).coerceAtLeast(2L)
            val lba = (dataRegionOffset + (rootClus - 2L) * clusterBytes.toLong()) / bps.toLong()
            runCatching { dev.readSectors(lba, spc) }.getOrDefault(ByteArray(0))
        } else {
            val rootLba = volLba + reserved.toLong() + numFats.toLong() * fatSz
            runCatching { dev.readSectors(rootLba, rootDirSectors.coerceIn(1, 32)) }.getOrDefault(ByteArray(0))
        }

        val out = mutableListOf<RecoverableFileCandidate>()
        val lfnParts = ArrayList<String>()
        var pos = 0
        var idSeq = 1
        while (pos + 32 <= dirBytes.size) {
            val firstByte = dirBytes[pos].toInt() and 0xFF
            if (firstByte == 0x00) break
            val attr = dirBytes[pos + 11].toInt() and 0xFF
            if (attr == 0x0F) {
                val chars = intArrayOf(1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30)
                val sb = StringBuilder()
                for (c in chars) {
                    val v = le16(dirBytes, pos + c)
                    if (v == 0 || v == 0xFFFF) break
                    sb.append(v.toChar())
                }
                lfnParts.add(0, sb.toString())
                pos += 32
                continue
            }
            if ((attr and 0x08) == 0 && (attr and 0x10) == 0) {
                val isDeleted = firstByte == 0xE5
                val shortNameRaw = String(dirBytes, pos, 8, StandardCharsets.US_ASCII).trim()
                val shortExtRaw = String(dirBytes, pos + 8, 3, StandardCharsets.US_ASCII).trim()
                val shortName = if (shortExtRaw.isNotEmpty()) "$shortNameRaw.$shortExtRaw" else shortNameRaw
                val name = if (lfnParts.isNotEmpty()) lfnParts.joinToString("") else {
                    if (isDeleted && shortName.length > 1) "_${shortName.substring(1)}" else shortName
                }
                val hiClus = if (isFat32) le16(dirBytes, pos + 20).toLong() else 0L
                val loClus = le16(dirBytes, pos + 26).toLong()
                val firstClus = (hiClus shl 16) or loClus
                val sizeBytes = le32(dirBytes, pos + 28).toLong() and 0xFFFFFFFFL
                if (firstClus >= 2L && sizeBytes in 1L..256L * 1024L * 1024L) {
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val offset = dataRegionOffset + (firstClus - 2L) * clusterBytes.toLong()
                    out.add(
                        RecoverableFileCandidate(
                            id = "fat_${volLba}_${idSeq++}",
                            fileName = name,
                            extension = ext,
                            sizeBytes = sizeBytes,
                            startOffsetBytes = offset,
                            recoverySource = if (isDeleted) "Deleted FAT Entry" else "FAT Catalog",
                            isDeletedOrOrphan = isDeleted,
                            category = categoryForExt(ext),
                            clusterChain = readClusterChain(firstClus, sizeBytes),
                            clusterSizeBytes = clusterBytes,
                            dataRegionOffsetBytes = dataRegionOffset
                        )
                    )
                }
            }
            lfnParts.clear()
            pos += 32
        }
        return out
    }

    // ---- exFAT Intact + Deleted Catalog Parser ----

    private fun scanExFatCatalogAt(dev: BlockDeviceAccess, volLba: Long): List<RecoverableFileCandidate> {
        val bpb = runCatching { dev.readSectors(volLba, 1) }.getOrDefault(ByteArray(0))
        if (bpb.size < 512) return emptyList()
        val oem = String(bpb, 3, 8, StandardCharsets.US_ASCII)
        if (oem != "EXFAT   ") return emptyList()

        val secShift = bpb[108].toInt() and 0xFF
        val clusShift = bpb[109].toInt() and 0xFF
        if (secShift !in 9..12 || clusShift !in 0..12) return emptyList()
        val bps = 1 shl secShift
        val spc = 1 shl clusShift
        val clusterBytes = bps * spc

        val clusterHeapOffsetSec = le32(bpb, 88).toLong() and 0xFFFFFFFFL
        val rootDirClus = le32(bpb, 96).toLong() and 0xFFFFFFFFL
        if (rootDirClus < 2L || clusterHeapOffsetSec <= 0L) return emptyList()

        val rootLba = volLba + clusterHeapOffsetSec + (rootDirClus - 2L) * spc.toLong()
        val rootDirSectors = spc.coerceIn(1, 64)
        val dirBytes = runCatching { dev.readSectors(rootLba, rootDirSectors) }.getOrDefault(ByteArray(0))
        if (dirBytes.isEmpty()) return emptyList()

        val out = mutableListOf<RecoverableFileCandidate>()
        var pos = 0
        var idSeq = 1

        while (pos + 32 <= dirBytes.size && out.size < 500) {
            val entryType = dirBytes[pos].toInt() and 0xFF
            if (entryType == 0x00) break

            // 0x85 = Active File Directory Entry, 0x05 = Deleted File Directory Entry
            if (entryType == 0x85 || entryType == 0x05) {
                val isDeleted = (entryType == 0x05)
                val secondaryCount = dirBytes[pos + 1].toInt() and 0xFF
                val fileAttr = le16(dirBytes, pos + 4)
                val isDirectory = (fileAttr and 0x10) != 0

                if (!isDirectory && secondaryCount >= 2 && pos + (secondaryCount + 1) * 32 <= dirBytes.size) {
                    val streamType = dirBytes[pos + 32].toInt() and 0xFF
                    // 0xC0 = Active Stream Extension, 0x40 = Deleted Stream Extension
                    if (streamType == 0xC0 || streamType == 0x40) {
                        val firstClus = le32(dirBytes, pos + 32 + 20).toLong() and 0xFFFFFFFFL
                        val dataLen = le64(dirBytes, pos + 32 + 24)

                        // File Name Directory Entries follow the Stream Extension
                        val nameBuilder = StringBuilder()
                        for (i in 2..secondaryCount) {
                            val fnType = dirBytes[pos + i * 32].toInt() and 0xFF
                            if (fnType == 0xC1 || fnType == 0x41) {
                                for (c in 0 until 15) {
                                    val ch = le16(dirBytes, pos + i * 32 + 2 + c * 2)
                                    if (ch == 0 || ch == 0xFFFF) break
                                    nameBuilder.append(ch.toChar())
                                }
                            }
                        }
                        val fileName = nameBuilder.toString().trim()
                        if (fileName.isNotEmpty() && firstClus >= 2L && dataLen in 1L..MAX_CARVED_FILE_BYTES) {
                            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val fileLba = volLba + clusterHeapOffsetSec + (firstClus - 2L) * spc.toLong()
                            val offsetBytes = fileLba * bps.toLong()

                            out.add(
                                RecoverableFileCandidate(
                                    id = "exfat_${volLba}_${idSeq++}",
                                    fileName = if (isDeleted && !fileName.startsWith("_")) "_$fileName" else fileName,
                                    extension = ext,
                                    sizeBytes = dataLen,
                                    startOffsetBytes = offsetBytes,
                                    recoverySource = if (isDeleted) "Deleted exFAT Entry" else "exFAT Catalog",
                                    isDeletedOrOrphan = isDeleted,
                                    category = categoryForExt(ext),
                                    clusterChain = listOf(firstClus),
                                    clusterSizeBytes = clusterBytes,
                                    dataRegionOffsetBytes = (volLba + clusterHeapOffsetSec) * bps.toLong()
                                )
                            )
                        }
                    }
                }
                pos += (secondaryCount + 1) * 32
            } else {
                pos += 32
            }
        }
        return out
    }

    // ---- NTFS $MFT Intact + Deleted Record Parser ----

    private fun scanNtfsCatalogAt(dev: BlockDeviceAccess, volLba: Long): List<RecoverableFileCandidate> {
        val bpb = runCatching { dev.readSectors(volLba, 1) }.getOrDefault(ByteArray(0))
        if (bpb.size < 512) return emptyList()
        val oem = String(bpb, 3, 8, StandardCharsets.US_ASCII)
        if (oem != "NTFS    ") return emptyList()

        val bps = le16(bpb, 11)
        val spc = bpb[13].toInt() and 0xFF
        if (bps <= 0 || spc <= 0) return emptyList()
        val mftClus = le64(bpb, 48)
        if (mftClus <= 0L) return emptyList()

        val clustersPerMftRec = bpb[64].toInt()
        val mftRecSize = if (clustersPerMftRec < 0) {
            1 shl (-clustersPerMftRec)
        } else {
            clustersPerMftRec * spc * bps
        }.coerceIn(512, 4096)

        val mftStartLba = volLba + mftClus * spc.toLong()
        val recordsToScan = 64
        val totalSecs = ((recordsToScan * mftRecSize) + bps - 1) / bps
        val mftBytes = runCatching { dev.readSectors(mftStartLba, totalSecs.coerceIn(1, 256)) }.getOrDefault(ByteArray(0))
        if (mftBytes.size < mftRecSize) return emptyList()

        val out = mutableListOf<RecoverableFileCandidate>()
        var idSeq = 1

        for (recIdx in 0 until (mftBytes.size / mftRecSize)) {
            val recOff = recIdx * mftRecSize
            if (recOff + 24 > mftBytes.size) break
            val magic = String(mftBytes, recOff, 4, StandardCharsets.US_ASCII)
            if (magic != "FILE") continue

            val flags = le16(mftBytes, recOff + 22)
            val inUse = (flags and 0x0001) != 0
            val isDirectory = (flags and 0x0002) != 0
            if (isDirectory) continue

            val isDeleted = !inUse
            val firstAttrOff = le16(mftBytes, recOff + 20)
            if (firstAttrOff !in 24 until mftRecSize) continue

            var attrOff = recOff + firstAttrOff
            var fileName: String? = null
            var fileSize = 0L
            var fileStartOffset = 0L

            while (attrOff + 8 <= recOff + mftRecSize) {
                val attrType = le32(mftBytes, attrOff).toLong() and 0xFFFFFFFFL
                if (attrType == 0xFFFFFFFFL || attrType == 0L) break
                val attrLen = le32(mftBytes, attrOff + 4)
                if (attrLen <= 0 || attrOff + attrLen > recOff + mftRecSize) break

                val nonResident = mftBytes[attrOff + 8].toInt() and 0xFF != 0

                // 0x30 = $FILE_NAME
                if (attrType == 0x30L && !nonResident) {
                    val contentOff = le16(mftBytes, attrOff + 20)
                    val fnOff = attrOff + contentOff
                    if (fnOff + 66 <= attrOff + attrLen) {
                        val nameChars = mftBytes[fnOff + 64].toInt() and 0xFF
                        val namespace = mftBytes[fnOff + 65].toInt() and 0xFF
                        if (nameChars > 0 && fnOff + 66 + nameChars * 2 <= attrOff + attrLen) {
                            val sb = StringBuilder()
                            for (c in 0 until nameChars) {
                                val ch = le16(mftBytes, fnOff + 66 + c * 2)
                                sb.append(ch.toChar())
                            }
                            val candidateName = sb.toString().trim()
                            if (candidateName.isNotEmpty() && (fileName == null || namespace != 2)) {
                                fileName = candidateName
                            }
                        }
                    }
                }

                // 0x80 = $DATA
                if (attrType == 0x80L) {
                    val nameLen = mftBytes[attrOff + 9].toInt() and 0xFF
                    if (nameLen == 0) { // Primary unnamed data stream
                        if (!nonResident) {
                            fileSize = le32(mftBytes, attrOff + 16).toLong() and 0xFFFFFFFFL
                            val contentOff = le16(mftBytes, attrOff + 20)
                            fileStartOffset = (mftStartLba * bps.toLong()) + attrOff.toLong() + contentOff.toLong()
                        } else if (attrOff + 56 <= attrOff + attrLen) {
                            fileSize = le64(mftBytes, attrOff + 48)
                            val runOff = le16(mftBytes, attrOff + 32)
                            val runHeaderOff = attrOff + runOff
                            if (runHeaderOff < attrOff + attrLen) {
                                val runHeader = mftBytes[runHeaderOff].toInt() and 0xFF
                                val lenBytes = runHeader and 0x0F
                                val offBytes = (runHeader shr 4) and 0x0F
                                if (lenBytes in 1..4 && offBytes in 1..4 && runHeaderOff + 1 + lenBytes + offBytes <= attrOff + attrLen) {
                                    var firstClus = 0L
                                    for (b in 0 until offBytes) {
                                        val v = mftBytes[runHeaderOff + 1 + lenBytes + b].toLong() and 0xFFL
                                        firstClus = firstClus or (v shl (b * 8))
                                    }
                                    if (firstClus > 0L) {
                                        fileStartOffset = (volLba + firstClus * spc.toLong()) * bps.toLong()
                                    }
                                }
                            }
                        }
                    }
                }

                attrOff += attrLen
            }

            if (fileName != null && fileSize in 1L..MAX_CARVED_FILE_BYTES && fileStartOffset > 0L) {
                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                out.add(
                    RecoverableFileCandidate(
                        id = "ntfs_${volLba}_${idSeq++}",
                        fileName = if (isDeleted && !fileName.startsWith("_")) "_$fileName" else fileName,
                        extension = ext,
                        sizeBytes = fileSize,
                        startOffsetBytes = fileStartOffset,
                        recoverySource = if (isDeleted) "Deleted NTFS MFT Record" else "NTFS MFT Catalog",
                        isDeletedOrOrphan = isDeleted,
                        category = categoryForExt(ext)
                    )
                )
            }
        }
        return out
    }

    // ---- ext4 Superblock Inspector ----

    private fun scanExt4SuperblockAt(dev: BlockDeviceAccess, volLba: Long): List<RecoverableFileCandidate> {
        val secSize = dev.sectorSize
        // Superblock is at byte offset 1024 from partition start
        val sbLba = volLba + (1024 / secSize).coerceAtLeast(1)
        val sbBytes = runCatching { dev.readSectors(sbLba, (1024 + secSize - 1) / secSize) }.getOrDefault(ByteArray(0))
        if (sbBytes.size < 1024) return emptyList()

        val sbInOffset = (1024 % secSize)
        if (sbInOffset + 1024 > sbBytes.size) return emptyList()

        // Magic 0xEF53 at offset 56 of superblock
        val magic = le16(sbBytes, sbInOffset + 56)
        if (magic != 0xEF53) return emptyList()

        val blockShift = le32(sbBytes, sbInOffset + 24)
        val blockSize = (1024L shl blockShift.coerceIn(0, 4)).coerceIn(1024L, 65536L)
        val volNameRaw = String(sbBytes, sbInOffset + 120, 16, StandardCharsets.US_ASCII).trim { it <= ' ' || it.code == 0 }
        val volLabel = if (volNameRaw.isNotEmpty()) volNameRaw else "Linux_ext4"

        return listOf(
            RecoverableFileCandidate(
                id = "ext4_${volLba}_sb",
                fileName = "${volLabel}_filesystem.ext4",
                extension = "ext4",
                sizeBytes = blockSize * 4L,
                startOffsetBytes = volLba * secSize.toLong(),
                recoverySource = "ext4 Superblock (Magic 0xEF53)",
                isDeletedOrOrphan = false,
                category = RecoverCategory.DOCUMENTS
            )
        )
    }

    private fun detectMagicSignature(buf: ByteArray, o: Int): Triple<String, RecoverCategory, Long>? {
        if (o + 12 >= buf.size) return null
        val b0 = buf[o].toInt() and 0xFF
        val b1 = buf[o + 1].toInt() and 0xFF
        val b2 = buf[o + 2].toInt() and 0xFF
        val b3 = buf[o + 3].toInt() and 0xFF

        return when {
            b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF ->
                Triple("jpg", RecoverCategory.IMAGES, 2_500_000L)
            b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 ->
                Triple("png", RecoverCategory.IMAGES, 2_000_000L)
            b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38 ->
                Triple("gif", RecoverCategory.IMAGES, 1_500_000L)
            b0 == 0x25 && b1 == 0x50 && b2 == 0x44 && b3 == 0x46 ->
                Triple("pdf", RecoverCategory.DOCUMENTS, 4_000_000L)
            b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04 ->
                Triple("zip", RecoverCategory.ARCHIVES, 4_000_000L)
            b0 == 0x49 && b1 == 0x44 && b2 == 0x33 ->
                Triple("mp3", RecoverCategory.MEDIA, 5_000_000L)
            buf[o + 4].toInt() == 'f'.code && buf[o + 5].toInt() == 't'.code &&
                buf[o + 6].toInt() == 'y'.code && buf[o + 7].toInt() == 'p'.code ->
                Triple("mp4", RecoverCategory.MEDIA, 8_000_000L)
            b0 == 0x53 && b1 == 0x51 && b2 == 0x4C && b3 == 0x69 && buf[o + 4].toInt() == 't'.code ->
                Triple("db", RecoverCategory.DOCUMENTS, 2_000_000L)
            b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                buf[o + 8].toInt() == 'W'.code && buf[o + 9].toInt() == 'A'.code -> {
                val riffLen = (le32(buf, o + 4).toLong() and 0xFFFFFFFFL) + 8L
                Triple("wav", RecoverCategory.MEDIA, riffLen.coerceIn(512L, MAX_CARVED_FILE_BYTES))
            }
            else -> null
        }
    }

    private fun measureCarvedLength(dev: BlockDeviceAccess, startOffset: Long, ext: String, fallback: Long): Long {
        val secSize = dev.sectorSize
        val startLba = startOffset / secSize.toLong()
        val maxSecs = min(1024L, dev.totalSectors - startLba).toInt().coerceAtLeast(1)
        val probe = readWithBadSectorPadding(dev, startLba, maxSecs, secSize)
        if (probe.isEmpty()) return fallback
        return when (ext) {
            "jpg" -> findFooterOffset(probe, JPEG_EOF, 2) ?: fallback
            "png" -> findFooterOffset(probe, PNG_EOF, 8) ?: fallback
            "pdf" -> findFooterOffset(probe, PDF_EOF, 5) ?: fallback
            else -> fallback
        }.coerceIn(512L, MAX_CARVED_FILE_BYTES)
    }

    private fun findFooterOffset(buf: ByteArray, footer: ByteArray, includeLen: Int): Long? {
        val limit = buf.size - footer.size
        var i = 16
        while (i <= limit) {
            var match = true
            for (j in footer.indices) {
                if (buf[i + j] != footer[j]) {
                    match = false
                    break
                }
            }
            if (match) return (i + includeLen).toLong()
            i++
        }
        return null
    }

    private fun readWithBadSectorPadding(dev: BlockDeviceAccess, lba: Long, secs: Int, secSize: Int): ByteArray {
        return try {
            dev.readSectors(lba, secs)
        } catch (_: Throwable) {
            val out = ByteArray(secs * secSize)
            for (s in 0 until secs) {
                val single = runCatching { dev.readSectors(lba + s, 1) }.getOrNull()
                if (single != null && single.size == secSize) {
                    System.arraycopy(single, 0, out, s * secSize, secSize)
                }
            }
            out
        }
    }

    private fun categoryForExt(ext: String): RecoverCategory = when (ext) {
        "jpg", "jpeg", "png", "gif", "webp", "bmp" -> RecoverCategory.IMAGES
        "pdf", "txt", "doc", "docx", "xls", "xlsx", "db", "sqlite" -> RecoverCategory.DOCUMENTS
        "zip", "7z", "tar", "rar", "iso" -> RecoverCategory.ARCHIVES
        "mp4", "mkv", "mov", "mp3", "wav", "flac" -> RecoverCategory.MEDIA
        else -> RecoverCategory.CATALOG
    }

    private fun resolveUniqueDestFile(dir: File, name: String): File {
        val clean = name.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "recovered.bin" }
        var candidate = File(dir, clean)
        if (!candidate.exists()) return candidate
        val base = clean.substringBeforeLast('.', clean)
        val ext = clean.substringAfterLast('.', "")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx")
            idx++
        }
        return candidate
    }

    private fun le16(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun le64(b: ByteArray, o: Int): Long =
        (le32(b, o).toLong() and 0xFFFFFFFFL) or ((le32(b, o + 4).toLong() and 0xFFFFFFFFL) shl 32)
}
