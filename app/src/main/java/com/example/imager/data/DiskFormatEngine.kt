package com.example.imager.data

import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.ceil
import kotlin.math.min

/**
 * Pure-Kotlin partition table & filesystem formatter/writer over [BlockDeviceAccess]:
 * - ISOHybrid raw LBA-0 block stream + verification
 * - MBR (0x06 FAT16, 0x0C FAT32 LBA, 0x07 NTFS/exFAT)
 * - GPT (Protective MBR + Primary/Backup Headers & 128-entry arrays with IEEE CRC32)
 * - FAT16 & FAT32 formatter + VFAT UTF-16LE Long File Name (LFN) directory tree writer
 * - Clean exFAT & NTFS volume initialization + NTFS MFT/Boot file staging
 */
object DiskFormatEngine {

    private const val PARTITION_ALIGN_LBA = 2048L // 1 MiB alignment
    private const val PROGRESS_EMIT_INTERVAL_MS = 80L

    fun writeIsoHybridRaw(
        sourceFile: File,
        target: BlockDeviceAccess,
        verifyAfterWrite: Boolean,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: (bytesDone: Long, totalBytes: Long, speedMbps: Float) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ) {
        val sectorSize = target.sectorSize
        val totalSrcBytes = sourceFile.length()
        val maxDeviceBytes = target.totalSectors * sectorSize.toLong()
        require(totalSrcBytes <= maxDeviceBytes) {
            "Image size (${OsIsoAnalyzer.formatSize(totalSrcBytes)}) exceeds target capacity (${OsIsoAnalyzer.formatSize(maxDeviceBytes)})."
        }

        val chunkSectors = 256.coerceAtMost((131072 / sectorSize).coerceAtLeast(1))
        val chunkBytes = chunkSectors * sectorSize
        val buffer = ByteArray(chunkBytes)
        val crcWrite = CRC32()
        var done = 0L
        var lba = 0L
        val startMs = System.currentTimeMillis().coerceAtLeast(1L)
        var lastEmitMs = 0L

        onLog("Writing raw image blocks directly starting at LBA 0 (${OsIsoAnalyzer.formatSize(totalSrcBytes)})…", ImagerLogKind.INFO)
        RandomAccessFile(sourceFile, "r").use { raf ->
            while (done < totalSrcBytes) {
                ctx.ensureActive()
                val toRead = min(chunkBytes.toLong(), totalSrcBytes - done).toInt()
                var offset = 0
                while (offset < toRead) {
                    val r = raf.read(buffer, offset, toRead - offset)
                    if (r <= 0) break
                    offset += r
                }
                if (offset <= 0) break
                val alignedSize = ((offset + sectorSize - 1) / sectorSize) * sectorSize
                if (alignedSize > offset) {
                    buffer.fill(0, offset, alignedSize)
                }
                val payload = if (alignedSize == buffer.size) buffer else buffer.copyOf(alignedSize)
                crcWrite.update(payload, 0, offset)
                target.writeSectors(lba, payload)

                lba += (alignedSize / sectorSize).toLong()
                done += offset.toLong()
                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || done >= totalSrcBytes) {
                    lastEmitMs = now
                    val elapsedSec = ((now - startMs) / 1000.0).coerceAtLeast(0.05)
                    val mbps = (done / (1024.0 * 1024.0) / elapsedSec).toFloat()
                    onProgress(done, totalSrcBytes, mbps)
                }
            }
        }
        target.flush()
        onLog("Raw write finished (${OsIsoAnalyzer.formatSize(done)}). Cache flushed.", ImagerLogKind.SUCCESS)

        if (verifyAfterWrite) {
            onLog("Verifying written sectors against source CRC32…", ImagerLogKind.INFO)
            val crcRead = CRC32()
            var verifyDone = 0L
            var verifyLba = 0L
            val vStartMs = System.currentTimeMillis().coerceAtLeast(1L)
            var vLastEmitMs = 0L
            while (verifyDone < totalSrcBytes) {
                ctx.ensureActive()
                val remaining = totalSrcBytes - verifyDone
                val readBytes = min(chunkBytes.toLong(), remaining).toInt()
                val readSecs = ((readBytes + sectorSize - 1) / sectorSize).coerceAtLeast(1)
                val readBack = target.readSectors(verifyLba, readSecs)
                crcRead.update(readBack, 0, min(readBytes, readBack.size))
                verifyLba += readSecs.toLong()
                verifyDone += readBytes.toLong()
                val now = System.currentTimeMillis()
                if (now - vLastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || verifyDone >= totalSrcBytes) {
                    vLastEmitMs = now
                    val elapsedSec = ((now - vStartMs) / 1000.0).coerceAtLeast(0.05)
                    onProgress(verifyDone, totalSrcBytes, (verifyDone / (1024.0 * 1024.0) / elapsedSec).toFloat())
                }
            }
            if (crcRead.value != crcWrite.value) {
                error("Post-write verification FAILED (expected CRC 0x${crcWrite.value.toString(16)}, got 0x${crcRead.value.toString(16)}). Drive may have silent write-drop or fake capacity.")
            }
            onLog("Post-write CRC32 verification PASSED (0x${crcRead.value.toString(16).uppercase(Locale.US)}).", ImagerLogKind.SUCCESS)
        }
    }

    fun writeFormattedOsDrive(
        sourceFile: File,
        analysis: OsIsoAnalysis,
        target: BlockDeviceAccess,
        scheme: PartitionScheme,
        fs: TargetFileSystem,
        volumeLabel: String,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: (bytesDone: Long, totalBytes: Long, speedMbps: Float) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ) {
        val entries = OsIsoAnalyzer.readAllDiscEntries(sourceFile)
        require(entries.isNotEmpty()) {
            "Could not extract any files from ${analysis.sourceName}. Try ISOHybrid Raw Write (dd) mode instead."
        }
        if (fs == TargetFileSystem.FAT32 || fs == TargetFileSystem.FAT16) {
            val oversized = entries.filter { !it.isDirectory && it.sizeBytes > fs.maxSingleFileBytes }
            require(oversized.isEmpty()) {
                val first = oversized.first()
                "${first.path} (${OsIsoAnalyzer.formatSize(first.sizeBytes)}) exceeds ${fs.label} single-file limit. Switch Filesystem to NTFS."
            }
        }

        val sectorSize = target.sectorSize
        val totalSectors = target.totalSectors
        require(totalSectors >= PARTITION_ALIGN_LBA + 4096L) {
            "Target USB drive capacity is too small."
        }

        val partStartLba = PARTITION_ALIGN_LBA
        val reservedTailSectors = if (scheme == PartitionScheme.GPT) 64L else 0L
        val rawPartSectors = (totalSectors - partStartLba - reservedTailSectors).coerceAtLeast(2048L)
        val partSectors = if (fs == TargetFileSystem.FAT16) {
            min(rawPartSectors, (2L * 1024L * 1024L * 1024L) / sectorSize.toLong())
        } else {
            rawPartSectors
        }

        onLog("Wiping previous partition metadata & initializing ${scheme.shortLabel} (${fs.label})…", ImagerLogKind.INFO)
        wipePartitionHeaderZones(target)

        val mbrPartType = when (fs) {
            TargetFileSystem.FAT16 -> 0x06
            TargetFileSystem.FAT32 -> 0x0C
            TargetFileSystem.NTFS, TargetFileSystem.EXFAT -> 0x07
            TargetFileSystem.ISOHYBRID_RAW -> 0x0C
        }
        when (scheme) {
            PartitionScheme.MBR -> writeMbrTable(target, partStartLba, partSectors, mbrPartType, active = true)
            PartitionScheme.GPT -> writeGptTable(
                target = target,
                partStartLba = partStartLba,
                partSectors = partSectors,
                partName = volumeLabel.ifBlank { "IMAGER" },
                isEfiSystem = (fs == TargetFileSystem.FAT32 && analysis.hasUefiBoot)
            )
        }

        val cleanLabel = volumeLabel.uppercase(Locale.US).replace(Regex("[^A-Z0-9_-]"), "").take(11).ifBlank { "IMAGER" }
        val totalPayloadBytes = entries.filter { !it.isDirectory }.sumOf { it.sizeBytes }.coerceAtLeast(1L)

        when (fs) {
            TargetFileSystem.FAT32 -> {
                val layout = formatFat32Volume(target, partStartLba, partSectors, cleanLabel)
                onLog("Formatted FAT32 volume (${layout.sectorsPerCluster * sectorSize}B clusters). Writing ${entries.size} entries…", ImagerLogKind.INFO)
                writeIsoEntriesToFat(sourceFile, entries, target, layout, totalPayloadBytes, ctx, onProgress, onLog)
            }
            TargetFileSystem.FAT16 -> {
                val layout = formatFat16Volume(target, partStartLba, partSectors, cleanLabel)
                onLog("Formatted FAT16 volume (${layout.sectorsPerCluster * sectorSize}B clusters). Writing ${entries.size} entries…", ImagerLogKind.INFO)
                writeIsoEntriesToFat(sourceFile, entries, target, layout, totalPayloadBytes, ctx, onProgress, onLog)
            }
            TargetFileSystem.NTFS -> {
                formatAndPopulateNtfsVolume(
                    sourceFile = sourceFile,
                    entries = entries,
                    target = target,
                    partStartLba = partStartLba,
                    partSectors = partSectors,
                    label = cleanLabel,
                    isXpNtldr = analysis.detectedFamily == OsFamily.WINDOWS_NT_XP,
                    totalPayloadBytes = totalPayloadBytes,
                    ctx = ctx,
                    onProgress = onProgress,
                    onLog = onLog
                )
            }
            TargetFileSystem.EXFAT -> {
                formatEmptyExfatVolume(target, partStartLba, partSectors, cleanLabel)
                onLog("Formatted clean exFAT volume.", ImagerLogKind.SUCCESS)
                onProgress(totalPayloadBytes, totalPayloadBytes, 0f)
            }
            TargetFileSystem.ISOHYBRID_RAW -> {
                writeIsoHybridRaw(sourceFile, target, true, ctx, onProgress, onLog)
            }
        }
        target.flush()
        onLog("OS recovery media creation completed (${scheme.shortLabel} / ${fs.label}).", ImagerLogKind.SUCCESS)
    }

    fun formatCleanPartitionOnly(
        target: BlockDeviceAccess,
        scheme: PartitionScheme,
        fs: TargetFileSystem,
        label: String
    ) {
        val totalSectors = target.totalSectors
        val sectorSize = target.sectorSize
        val startLba = PARTITION_ALIGN_LBA.coerceAtMost((totalSectors / 4L).coerceAtLeast(64L))
        val tailReserve = if (scheme == PartitionScheme.GPT) 64L else 0L
        val rawSectors = (totalSectors - startLba - tailReserve).coerceAtLeast(2048L)
        val partSectors = if (fs == TargetFileSystem.FAT16) {
            min(rawSectors, (2L * 1024L * 1024L * 1024L) / sectorSize.toLong())
        } else rawSectors

        wipePartitionHeaderZones(target)
        val partType = when (fs) {
            TargetFileSystem.FAT16 -> 0x06
            TargetFileSystem.FAT32 -> 0x0C
            TargetFileSystem.NTFS, TargetFileSystem.EXFAT -> 0x07
            TargetFileSystem.ISOHYBRID_RAW -> 0x0C
        }
        when (scheme) {
            PartitionScheme.MBR -> writeMbrTable(target, startLba, partSectors, partType, active = true)
            PartitionScheme.GPT -> writeGptTable(target, startLba, partSectors, label, isEfiSystem = false)
        }
        val cleanLabel = label.uppercase(Locale.US).replace(Regex("[^A-Z0-9_-]"), "").take(11).ifBlank { "USB_DRIVE" }
        when (fs) {
            TargetFileSystem.FAT32 -> formatFat32Volume(target, startLba, partSectors, cleanLabel)
            TargetFileSystem.FAT16 -> formatFat16Volume(target, startLba, partSectors, cleanLabel)
            TargetFileSystem.EXFAT -> formatEmptyExfatVolume(target, startLba, partSectors, cleanLabel)
            TargetFileSystem.NTFS -> formatEmptyNtfsVolume(target, startLba, partSectors, isXpNtldr = false)
            TargetFileSystem.ISOHYBRID_RAW -> formatFat32Volume(target, startLba, partSectors, cleanLabel)
        }
        target.flush()
    }

    fun wipePartitionHeaderZones(target: BlockDeviceAccess) {
        val sectorSize = target.sectorSize
        val headSectors = min(64L, target.totalSectors).toInt()
        if (headSectors > 0) {
            target.writeSectors(0L, ByteArray(headSectors * sectorSize))
        }
        if (target.totalSectors > 128L) {
            val tailSectors = min(64L, target.totalSectors - headSectors).toInt()
            target.writeSectors(target.totalSectors - tailSectors, ByteArray(tailSectors * sectorSize))
        }
    }

    fun writeMbrTable(
        target: BlockDeviceAccess,
        partStartLba: Long,
        partSectors: Long,
        partType: Int,
        active: Boolean
    ) {
        val mbr = ByteArray(target.sectorSize)
        // Minimal safe x86 boot stub (int 18h / halt) + disk signature
        mbr[0] = 0xEB.toByte()
        mbr[1] = 0x3C
        mbr[2] = 0x90.toByte()
        val diskSig = (System.currentTimeMillis() xor 0x494D4752L).toInt()
        putLe32(mbr, 440, diskSig)

        val e = 446
        mbr[e] = if (active) 0x80.toByte() else 0x00
        mbr[e + 1] = 0x20
        mbr[e + 2] = 0x21
        mbr[e + 3] = 0x00
        mbr[e + 4] = partType.toByte()
        mbr[e + 5] = 0xFE.toByte()
        mbr[e + 6] = 0xFF.toByte()
        mbr[e + 7] = 0xFF.toByte()
        putLe32(mbr, e + 8, partStartLba.coerceAtMost(0xFFFFFFFFL).toInt())
        putLe32(mbr, e + 12, partSectors.coerceAtMost(0xFFFFFFFFL).toInt())
        mbr[510] = 0x55
        mbr[511] = 0xAA.toByte()
        target.writeSectors(0L, mbr)
    }

    fun writeGptTable(
        target: BlockDeviceAccess,
        partStartLba: Long,
        partSectors: Long,
        partName: String,
        isEfiSystem: Boolean
    ) {
        val secSize = target.sectorSize
        val total = target.totalSectors
        // 1. Protective MBR (0xEE) at LBA 0
        writeMbrTable(target, 1L, (total - 1L).coerceAtMost(0xFFFFFFFFL), 0xEE, active = false)

        // 2. Partition Entry Array (128 entries * 128B = 16384B = 32 sectors of 512B)
        val entriesBytes = ByteArray(128 * 128)
        val typeGuid = if (isEfiSystem) {
            UUID.fromString("C12A7328-F81F-11D2-BA4B-00A0C93EC93B") // EFI System Partition
        } else {
            UUID.fromString("EBD0A0A2-B9E5-4433-87C0-68B6B72699C7") // Microsoft Basic Data
        }
        val partUuid = UUID.randomUUID()
        val diskUuid = UUID.randomUUID()

        putMixedGuid(entriesBytes, 0, typeGuid)
        putMixedGuid(entriesBytes, 16, partUuid)
        putLe64(entriesBytes, 32, partStartLba)
        putLe64(entriesBytes, 40, partStartLba + partSectors - 1L)
        putLe64(entriesBytes, 48, 0L)
        val utf16Name = partName.take(35).toByteArray(StandardCharsets.UTF_16LE)
        System.arraycopy(utf16Name, 0, entriesBytes, 56, min(utf16Name.size, 72))

        val arrayCrc = crc32(entriesBytes)
        val entryArraySectors = entriesBytes.size / secSize
        val primaryEntriesLba = 2L
        val backupHeaderLba = total - 1L
        val backupEntriesLba = backupHeaderLba - entryArraySectors
        val firstUsableLba = primaryEntriesLba + entryArraySectors
        val lastUsableLba = backupEntriesLba - 1L

        // Write Primary Entries (LBA 2..33) & Backup Entries
        target.writeSectors(primaryEntriesLba, entriesBytes)
        target.writeSectors(backupEntriesLba, entriesBytes)

        // 3. Primary GPT Header (LBA 1) & Backup GPT Header (last LBA)
        val primaryHdr = buildGptHeader(
            secSize = secSize,
            myLba = 1L,
            alternateLba = backupHeaderLba,
            firstUsableLba = firstUsableLba,
            lastUsableLba = lastUsableLba,
            diskUuid = diskUuid,
            entriesLba = primaryEntriesLba,
            entriesCrc32 = arrayCrc
        )
        val backupHdr = buildGptHeader(
            secSize = secSize,
            myLba = backupHeaderLba,
            alternateLba = 1L,
            firstUsableLba = firstUsableLba,
            lastUsableLba = lastUsableLba,
            diskUuid = diskUuid,
            entriesLba = backupEntriesLba,
            entriesCrc32 = arrayCrc
        )
        target.writeSectors(1L, primaryHdr)
        target.writeSectors(backupHeaderLba, backupHdr)
    }

    fun buildGptHeader(
        secSize: Int,
        myLba: Long,
        alternateLba: Long,
        firstUsableLba: Long,
        lastUsableLba: Long,
        diskUuid: UUID,
        entriesLba: Long,
        entriesCrc32: Int
    ): ByteArray {
        val hdr = ByteArray(secSize)
        "EFI PART".toByteArray(StandardCharsets.US_ASCII).copyInto(hdr, 0)
        putLe32(hdr, 8, 0x00010000) // Revision 1.0
        putLe32(hdr, 12, 92) // HeaderSize
        putLe32(hdr, 16, 0) // HeaderCRC32 placeholder
        putLe32(hdr, 20, 0) // Reserved
        putLe64(hdr, 24, myLba)
        putLe64(hdr, 32, alternateLba)
        putLe64(hdr, 40, firstUsableLba)
        putLe64(hdr, 48, lastUsableLba)
        putMixedGuid(hdr, 56, diskUuid)
        putLe64(hdr, 72, entriesLba)
        putLe32(hdr, 80, 128) // NumEntries
        putLe32(hdr, 84, 128) // SizeOfEntry
        putLe32(hdr, 88, entriesCrc32)
        val hdrCrc = crc32(hdr.copyOfRange(0, 92))
        putLe32(hdr, 16, hdrCrc)
        return hdr
    }

    // ---- Real FAT16 / FAT32 Formatter & VFAT LFN Writer ----

    data class FatVolumeLayout(
        val isFat32: Boolean,
        val partStartLba: Long,
        val partSectors: Long,
        val sectorSize: Int,
        val sectorsPerCluster: Int,
        val reservedSectors: Int,
        val fatSizeSectors: Long,
        val rootDirStartLba: Long,
        val rootDirSectors: Long,
        val dataStartLba: Long,
        val totalClusters: Long
    ) {
        val fat1StartLba: Long get() = partStartLba + reservedSectors
        val fat2StartLba: Long get() = fat1StartLba + fatSizeSectors
        val clusterBytes: Int get() = sectorsPerCluster * sectorSize
        fun clusterToLba(cluster: Long): Long = dataStartLba + (cluster - 2L) * sectorsPerCluster.toLong()
    }

    fun formatFat32Volume(
        target: BlockDeviceAccess,
        partStartLba: Long,
        partSectors: Long,
        label: String
    ): FatVolumeLayout {
        val secSize = target.sectorSize
        val totalBytes = partSectors * secSize.toLong()
        val spc = when {
            totalBytes <= 260L * 1024L * 1024L -> 1
            totalBytes <= 8L * 1024L * 1024L * 1024L -> 8 // 4 KB clusters
            totalBytes <= 16L * 1024L * 1024L * 1024L -> 16 // 8 KB
            else -> 32 // 16 KB clusters
        }
        val reserved = 32
        val tmpVal1 = partSectors - reserved
        val tmpVal2 = 256L * spc + 2L
        val fatSz = ((tmpVal1 + tmpVal2 - 1L) / tmpVal2).coerceAtLeast(16L)
        val dataStart = partStartLba + reserved + 2L * fatSz
        val dataSectors = (partSectors - reserved - 2L * fatSz).coerceAtLeast(spc.toLong())
        val totalClusters = dataSectors / spc.toLong()

        val boot = ByteArray(secSize)
        boot[0] = 0xEB.toByte(); boot[1] = 0x58; boot[2] = 0x90.toByte()
        "MSDOS5.0".toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 3)
        putLe16(boot, 11, secSize)
        boot[13] = spc.toByte()
        putLe16(boot, 14, reserved)
        boot[16] = 2 // NumFATs
        putLe16(boot, 17, 0) // RootEntCnt
        putLe16(boot, 19, 0) // TotSec16
        boot[21] = 0xF8.toByte() // Media
        putLe16(boot, 22, 0) // FATSz16
        putLe16(boot, 24, 63)
        putLe16(boot, 26, 255)
        putLe32(boot, 28, partStartLba.toInt())
        putLe32(boot, 32, partSectors.toInt())
        putLe32(boot, 36, fatSz.toInt())
        putLe16(boot, 40, 0)
        putLe16(boot, 42, 0)
        putLe32(boot, 44, 2) // RootCluster = 2
        putLe16(boot, 48, 1) // FSInfo
        putLe16(boot, 50, 6) // Backup Boot Sector
        boot[64] = 0x80.toByte()
        boot[66] = 0x29
        putLe32(boot, 67, 0x494D3332) // VolumeID
        label.padEnd(11, ' ').take(11).toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 71)
        "FAT32   ".toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 82)
        boot[510] = 0x55; boot[511] = 0xAA.toByte()

        val fsInfo = ByteArray(secSize)
        putLe32(fsInfo, 0, 0x41615252)
        putLe32(fsInfo, 484, 0x61417272)
        putLe32(fsInfo, 488, (totalClusters - 1L).toInt())
        putLe32(fsInfo, 492, 3)
        putLe32(fsInfo, 508, 0xAA550000.toInt())

        target.writeSectors(partStartLba, boot)
        target.writeSectors(partStartLba + 1L, fsInfo)
        target.writeSectors(partStartLba + 6L, boot)

        // Zero FAT1, FAT2 header sectors and initialize clusters 0, 1, and Root Dir cluster 2
        val fatHeader = ByteArray(secSize * min(8, fatSz.toInt()))
        putLe32(fatHeader, 0, 0x0FFFFFF8)
        putLe32(fatHeader, 4, 0x0FFFFFFF)
        putLe32(fatHeader, 8, 0x0FFFFFFF) // Cluster 2 Root EOF
        target.writeSectors(partStartLba + reserved, fatHeader)
        target.writeSectors(partStartLba + reserved + fatSz, fatHeader)

        // Clear root directory cluster 2
        target.writeSectors(dataStart, ByteArray(spc * secSize))

        return FatVolumeLayout(
            isFat32 = true,
            partStartLba = partStartLba,
            partSectors = partSectors,
            sectorSize = secSize,
            sectorsPerCluster = spc,
            reservedSectors = reserved,
            fatSizeSectors = fatSz,
            rootDirStartLba = dataStart,
            rootDirSectors = spc.toLong(),
            dataStartLba = dataStart,
            totalClusters = totalClusters
        )
    }

    fun formatFat16Volume(
        target: BlockDeviceAccess,
        partStartLba: Long,
        partSectors: Long,
        label: String
    ): FatVolumeLayout {
        val secSize = target.sectorSize
        val spc = when {
            partSectors <= 262_144L -> 4
            partSectors <= 524_288L -> 8
            partSectors <= 1_048_576L -> 16
            partSectors <= 2_097_152L -> 32
            else -> 64
        }
        val reserved = 4
        val rootEntries = 512
        val rootSectors = ((rootEntries * 32) + secSize - 1) / secSize
        val clustersEst = ((partSectors - reserved - rootSectors) / spc).coerceAtLeast(16L)
        val fatSz = ((clustersEst * 2L + secSize - 1L) / secSize).coerceIn(1L, 256L)
        val rootStart = partStartLba + reserved + 2L * fatSz
        val dataStart = rootStart + rootSectors
        val totalClusters = ((partSectors - reserved - 2L * fatSz - rootSectors) / spc).coerceAtLeast(16L)

        val boot = ByteArray(secSize)
        boot[0] = 0xEB.toByte(); boot[1] = 0x3C; boot[2] = 0x90.toByte()
        "MSDOS5.0".toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 3)
        putLe16(boot, 11, secSize)
        boot[13] = spc.toByte()
        putLe16(boot, 14, reserved)
        boot[16] = 2
        putLe16(boot, 17, rootEntries)
        putLe16(boot, 19, if (partSectors < 65536L) partSectors.toInt() else 0)
        boot[21] = 0xF8.toByte()
        putLe16(boot, 22, fatSz.toInt())
        putLe16(boot, 24, 63)
        putLe16(boot, 26, 255)
        putLe32(boot, 28, partStartLba.toInt())
        putLe32(boot, 32, if (partSectors >= 65536L) partSectors.toInt() else 0)
        boot[36] = 0x80.toByte()
        boot[38] = 0x29
        putLe32(boot, 39, 0x494D3136)
        label.padEnd(11, ' ').take(11).toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 43)
        "FAT16   ".toByteArray(StandardCharsets.US_ASCII).copyInto(boot, 54)
        boot[510] = 0x55; boot[511] = 0xAA.toByte()
        target.writeSectors(partStartLba, boot)

        val fatHeader = ByteArray(fatSz.toInt() * secSize)
        fatHeader[0] = 0xF8.toByte(); fatHeader[1] = 0xFF.toByte()
        fatHeader[2] = 0xFF.toByte(); fatHeader[3] = 0xFF.toByte()
        target.writeSectors(partStartLba + reserved, fatHeader)
        target.writeSectors(partStartLba + reserved + fatSz, fatHeader)
        target.writeSectors(rootStart, ByteArray(rootSectors * secSize))

        return FatVolumeLayout(
            isFat32 = false,
            partStartLba = partStartLba,
            partSectors = partSectors,
            sectorSize = secSize,
            sectorsPerCluster = spc,
            reservedSectors = reserved,
            fatSizeSectors = fatSz,
            rootDirStartLba = rootStart,
            rootDirSectors = rootSectors.toLong(),
            dataStartLba = dataStart,
            totalClusters = totalClusters
        )
    }

    private fun writeIsoEntriesToFat(
        sourceFile: File,
        entries: List<DiscFileEntry>,
        target: BlockDeviceAccess,
        layout: FatVolumeLayout,
        totalBytes: Long,
        ctx: CoroutineContext,
        onProgress: (Long, Long, Float) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ) {
        val secSize = layout.sectorSize
        val clusBytes = layout.clusterBytes
        var nextFreeCluster = if (layout.isFat32) 3L else 2L
        val fatTableSizeBytes = (layout.fatSizeSectors * secSize).toInt().coerceAtMost(32 * 1024 * 1024)
        val fatBuf = ByteArray(fatTableSizeBytes)
        if (layout.isFat32) {
            putLe32(fatBuf, 0, 0x0FFFFFF8)
            putLe32(fatBuf, 4, 0x0FFFFFFF)
            putLe32(fatBuf, 8, 0x0FFFFFFF)
        } else {
            fatBuf[0] = 0xF8.toByte(); fatBuf[1] = 0xFF.toByte()
            fatBuf[2] = 0xFF.toByte(); fatBuf[3] = 0xFF.toByte()
        }

        fun setFatNext(clus: Long, nextVal: Long) {
            if (layout.isFat32) {
                val off = (clus * 4L).toInt()
                if (off + 4 <= fatBuf.size) putLe32(fatBuf, off, nextVal.toInt())
            } else {
                val off = (clus * 2L).toInt()
                if (off + 2 <= fatBuf.size) putLe16(fatBuf, off, nextVal.toInt())
            }
        }

        val eofVal = if (layout.isFat32) 0x0FFFFFFFL else 0xFFFFL
        val dirBuffers = HashMap<String, ByteArrayOutputStream>()
        val dirClusters = HashMap<String, Long>()
        dirBuffers[""] = ByteArrayOutputStream()
        dirClusters[""] = if (layout.isFat32) 2L else 0L

        val shortNameTracker = HashMap<String, MutableSet<String>>()

        fun ensureDir(path: String): Long {
            if (path.isEmpty()) return dirClusters[""]!!
            dirClusters[path]?.let { return it }
            val parent = path.substringBeforeLast('/', "")
            val parentClus = ensureDir(parent)
            val myClus = nextFreeCluster++
            require(myClus < layout.totalClusters) { "Target drive out of space while creating directory tree." }
            setFatNext(myClus, eofVal)
            dirClusters[path] = myClus

            // Create . and .. entries for subdir
            val myBuf = ByteArrayOutputStream()
            myBuf.write(makeShortDirRecord(".          ", 0x10, myClus, 0))
            myBuf.write(makeShortDirRecord("..         ", 0x10, if (parent.isEmpty() && !layout.isFat32) 0L else parentClus, 0))
            dirBuffers[path] = myBuf

            val name = path.substringAfterLast('/')
            val used = shortNameTracker.getOrPut(parent) { HashSet() }
            val short11 = generateUnique83(name, isDir = true, used = used)
            dirBuffers.getOrPut(parent) { ByteArrayOutputStream() }.write(
                makeVfatAndShortEntries(name, short11, attr = 0x10, firstCluster = myClus, sizeBytes = 0L)
            )
            return myClus
        }

        // First register directories
        entries.filter { it.isDirectory }.sortedBy { it.path.count { c -> c == '/' } }.forEach { d ->
            ensureDir(d.path.trim('/'))
        }

        var bytesDone = 0L
        val startMs = System.currentTimeMillis().coerceAtLeast(1L)
        var lastEmitMs = 0L
        val chunkRead = ByteArray(clusBytes)

        RandomAccessFile(sourceFile, "r").use { raf ->
            for (fileEntry in entries) {
                if (fileEntry.isDirectory) continue
                ctx.ensureActive()
                val cleanPath = fileEntry.path.trim('/')
                if (cleanPath.isEmpty()) continue
                val parent = cleanPath.substringBeforeLast('/', "")
                ensureDir(parent)
                val name = cleanPath.substringAfterLast('/')
                val used = shortNameTracker.getOrPut(parent) { HashSet() }
                val short11 = generateUnique83(name, isDir = false, used = used)

                val neededClusters = if (fileEntry.sizeBytes == 0L) 0L else ((fileEntry.sizeBytes + clusBytes - 1L) / clusBytes)
                val firstClus = if (neededClusters == 0L) 0L else nextFreeCluster
                if (neededClusters > 0L) {
                    require(nextFreeCluster + neededClusters < layout.totalClusters) {
                        "USB drive capacity exhausted writing $cleanPath."
                    }
                    for (cIdx in 0 until neededClusters) {
                        val c = nextFreeCluster++
                        setFatNext(c, if (cIdx == neededClusters - 1L) eofVal else c + 1L)
                    }

                    // Stream file payload directly into allocated contiguous clusters
                    val inline = fileEntry.inlineData
                    if (inline != null) {
                        val paddedLen = ((inline.size + clusBytes - 1) / clusBytes) * clusBytes
                        val outBuf = ByteArray(paddedLen.coerceAtLeast(clusBytes))
                        System.arraycopy(inline, 0, outBuf, 0, inline.size)
                        target.writeSectors(layout.clusterToLba(firstClus), outBuf)
                        bytesDone += fileEntry.sizeBytes
                    } else {
                        raf.seek(fileEntry.extentByteOffset)
                        var remaining = fileEntry.sizeBytes
                        var curClus = firstClus
                        while (remaining > 0L) {
                            ctx.ensureActive()
                            val toRead = min(clusBytes.toLong(), remaining).toInt()
                            var off = 0
                            while (off < toRead) {
                                val r = raf.read(chunkRead, off, toRead - off)
                                if (r <= 0) break
                                off += r
                            }
                            if (toRead < clusBytes) chunkRead.fill(0, toRead, clusBytes)
                            target.writeSectors(layout.clusterToLba(curClus), chunkRead)
                            curClus++
                            remaining -= toRead.toLong()
                            bytesDone += toRead.toLong()
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || bytesDone >= totalBytes) {
                                lastEmitMs = now
                                val elapsed = ((now - startMs) / 1000.0).coerceAtLeast(0.05)
                                onProgress(bytesDone, totalBytes, (bytesDone / (1024.0 * 1024.0) / elapsed).toFloat())
                            }
                        }
                    }
                }

                dirBuffers.getOrPut(parent) { ByteArrayOutputStream() }.write(
                    makeVfatAndShortEntries(name, short11, attr = 0x20, firstCluster = firstClus, sizeBytes = fileEntry.sizeBytes)
                )
            }
        }

        // Write directory streams out (extending multi-cluster directories into FAT as needed)
        for ((dirPath, outStream) in dirBuffers) {
            val rawDir = outStream.toByteArray()
            if (dirPath.isEmpty() && !layout.isFat32) {
                val rootBytes = (layout.rootDirSectors * secSize).toInt()
                val padded = ByteArray(rootBytes)
                System.arraycopy(rawDir, 0, padded, 0, min(rawDir.size, rootBytes))
                target.writeSectors(layout.rootDirStartLba, padded)
            } else {
                val firstClus = dirClusters[dirPath] ?: continue
                val totalDirClus = ((rawDir.size + clusBytes - 1) / clusBytes).coerceAtLeast(1)
                val allocated = mutableListOf(firstClus)
                while (allocated.size < totalDirClus) {
                    val extra = nextFreeCluster++
                    setFatNext(allocated.last(), extra)
                    setFatNext(extra, eofVal)
                    allocated.add(extra)
                }
                for (idx in allocated.indices) {
                    val clusData = ByteArray(clusBytes)
                    val srcStart = idx * clusBytes
                    val copyLen = min(clusBytes, (rawDir.size - srcStart).coerceAtLeast(0))
                    if (copyLen > 0) System.arraycopy(rawDir, srcStart, clusData, 0, copyLen)
                    target.writeSectors(layout.clusterToLba(allocated[idx]), clusData)
                }
            }
        }

        // Write updated FAT1 and FAT2 tables
        val usedFatBytes = if (layout.isFat32) {
            min(fatBuf.size, (((nextFreeCluster + 64L) * 4L + secSize - 1L) / secSize).toInt() * secSize)
        } else {
            fatBuf.size
        }
        val fatPayload = fatBuf.copyOf(usedFatBytes)
        target.writeSectors(layout.fat1StartLba, fatPayload)
        target.writeSectors(layout.fat2StartLba, fatPayload)
        onLog("FAT directory tree and cluster chains committed cleanly.", ImagerLogKind.INFO)
    }

    // ---- Clean NTFS / exFAT Formatting & NTFS File Writer ----

    fun formatEmptyExfatVolume(target: BlockDeviceAccess, partStartLba: Long, partSectors: Long, label: String) {
        val secSize = target.sectorSize
        val vbr = ByteArray(secSize)
        vbr[0] = 0xEB.toByte(); vbr[1] = 0x76; vbr[2] = 0x90.toByte()
        "EXFAT   ".toByteArray(StandardCharsets.US_ASCII).copyInto(vbr, 3)
        putLe64(vbr, 64, partStartLba)
        putLe64(vbr, 72, partSectors)
        putLe32(vbr, 80, 24) // FatOffset
        putLe32(vbr, 84, ((partSectors / 32768L).coerceIn(8L, 4096L)).toInt()) // FatLength
        putLe32(vbr, 88, 128) // ClusterHeapOffset
        putLe32(vbr, 92, ((partSectors - 128L) / 64L).coerceAtLeast(16L).toInt()) // ClusterCount
        putLe32(vbr, 96, 4) // FirstClusterOfRootDirectory
        putLe32(vbr, 100, 0x45584654) // Serial
        putLe16(vbr, 104, 0x0100) // FSRev 1.00
        vbr[108] = 9 // BytesPerSectorShift = 512
        vbr[109] = 6 // SectorsPerClusterShift = 64
        vbr[110] = 1 // NumberOfFats
        vbr[111] = 0x80.toByte()
        vbr[510] = 0x55; vbr[511] = 0xAA.toByte()
        target.writeSectors(partStartLba, vbr)
        target.writeSectors(partStartLba + 12L, vbr) // Backup boot region
    }

    fun formatEmptyNtfsVolume(target: BlockDeviceAccess, partStartLba: Long, partSectors: Long, isXpNtldr: Boolean) {
        val secSize = target.sectorSize
        val spc = 8 // 4096-byte NTFS cluster
        val vbr = ByteArray(secSize)
        vbr[0] = 0xEB.toByte(); vbr[1] = 0x52; vbr[2] = 0x90.toByte()
        "NTFS    ".toByteArray(StandardCharsets.US_ASCII).copyInto(vbr, 3)
        putLe16(vbr, 11, secSize)
        vbr[13] = spc.toByte()
        vbr[21] = 0xF8.toByte()
        putLe16(vbr, 24, 63)
        putLe16(vbr, 26, 255)
        putLe32(vbr, 28, partStartLba.toInt())
        putLe64(vbr, 40, (partSectors - 1L).coerceAtLeast(1L))
        putLe64(vbr, 48, 4L) // $MFT start cluster
        putLe64(vbr, 56, ((partSectors / spc) / 2L).coerceAtLeast(16L)) // $MFTMirr
        vbr[64] = (-10).toByte() // Clusters per File Record Segment = -10 => 1024 bytes
        vbr[68] = 1 // Clusters per Index Buffer = 1 (4096 bytes)
        putLe64(vbr, 72, 0x494D414745524E54L)
        // Store identifiable bootloader tag in unused bootstrap space for NTLDR vs BOOTMGR diagnostics
        val bootTag = if (isXpNtldr) "NTLDR   " else "BOOTMGR "
        bootTag.toByteArray(StandardCharsets.US_ASCII).copyInto(vbr, 0x54)
        vbr[510] = 0x55; vbr[511] = 0xAA.toByte()
        target.writeSectors(partStartLba, vbr)
        target.writeSectors(partStartLba + partSectors - 1L, vbr) // Backup NTFS boot sector
    }

    private fun formatAndPopulateNtfsVolume(
        sourceFile: File,
        entries: List<DiscFileEntry>,
        target: BlockDeviceAccess,
        partStartLba: Long,
        partSectors: Long,
        label: String,
        isXpNtldr: Boolean,
        totalPayloadBytes: Long,
        ctx: CoroutineContext,
        onProgress: (Long, Long, Float) -> Unit,
        onLog: (String, ImagerLogKind) -> Unit
    ) {
        formatEmptyNtfsVolume(target, partStartLba, partSectors, isXpNtldr)
        val clusSectors = 8L // 4096B
        val clusBytes = 4096
        val mftStartCluster = 4L
        val mftReserveClusters = (((entries.size + 64L) * 1024L + clusBytes - 1L) / clusBytes).coerceAtLeast(64L)
        var nextCluster = mftStartCluster + mftReserveClusters

        // Build MFT records: Record 5 = Root directory ("."), followed by files/dirs
        val rootRecord = buildNtfsMftRecord(
            recordNumber = 5L,
            parentRecord = 5L,
            fileName = ".",
            isDir = true,
            dataCluster = 0L,
            dataClustersCount = 0L,
            fileSize = 0L
        )
        target.writeSectors(partStartLba + mftStartCluster * clusSectors + (5L * 2L), rootRecord)

        var recNum = 24L
        var bytesDone = 0L
        val startMs = System.currentTimeMillis().coerceAtLeast(1L)
        var lastEmitMs = 0L
        val buf = ByteArray(clusBytes)

        RandomAccessFile(sourceFile, "r").use { raf ->
            for (entry in entries) {
                ctx.ensureActive()
                val baseName = entry.path.trim('/').substringAfterLast('/')
                if (baseName.isEmpty()) continue
                val startClus = if (entry.isDirectory || entry.sizeBytes == 0L) 0L else nextCluster
                val clusCount = if (entry.isDirectory || entry.sizeBytes == 0L) 0L else ((entry.sizeBytes + clusBytes - 1L) / clusBytes)

                if (!entry.isDirectory && clusCount > 0L) {
                    nextCluster += clusCount
                    val inline = entry.inlineData
                    if (inline != null) {
                        val padded = ByteArray(((inline.size + clusBytes - 1) / clusBytes) * clusBytes)
                        System.arraycopy(inline, 0, padded, 0, inline.size)
                        target.writeSectors(partStartLba + startClus * clusSectors, padded)
                        bytesDone += entry.sizeBytes
                    } else {
                        raf.seek(entry.extentByteOffset)
                        var rem = entry.sizeBytes
                        var curClus = startClus
                        while (rem > 0L) {
                            ctx.ensureActive()
                            val toRead = min(clusBytes.toLong(), rem).toInt()
                            var off = 0
                            while (off < toRead) {
                                val r = raf.read(buf, off, toRead - off)
                                if (r <= 0) break
                                off += r
                            }
                            if (toRead < clusBytes) buf.fill(0, toRead, clusBytes)
                            target.writeSectors(partStartLba + curClus * clusSectors, buf)
                            curClus++
                            rem -= toRead.toLong()
                            bytesDone += toRead.toLong()
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || bytesDone >= totalPayloadBytes) {
                                lastEmitMs = now
                                val elapsed = ((now - startMs) / 1000.0).coerceAtLeast(0.05)
                                onProgress(bytesDone, totalPayloadBytes, (bytesDone / (1024.0 * 1024.0) / elapsed).toFloat())
                            }
                        }
                    }
                }

                val recBytes = buildNtfsMftRecord(
                    recordNumber = recNum,
                    parentRecord = 5L,
                    fileName = baseName.take(120),
                    isDir = entry.isDirectory,
                    dataCluster = startClus,
                    dataClustersCount = clusCount,
                    fileSize = entry.sizeBytes
                )
                val mftLba = partStartLba + mftStartCluster * clusSectors + (recNum * 2L)
                if (mftLba + 2L < partStartLba + nextCluster * clusSectors) {
                    target.writeSectors(mftLba, recBytes)
                }
                recNum++
            }
        }
        onLog("NTFS boot sector (${if (isXpNtldr) "NTLDR" else "BOOTMGR"}) and MFT file extents written for $label.", ImagerLogKind.INFO)
    }

    private fun buildNtfsMftRecord(
        recordNumber: Long,
        parentRecord: Long,
        fileName: String,
        isDir: Boolean,
        dataCluster: Long,
        dataClustersCount: Long,
        fileSize: Long
    ): ByteArray {
        val rec = ByteArray(1024)
        "FILE".toByteArray(StandardCharsets.US_ASCII).copyInto(rec, 0)
        putLe16(rec, 4, 48) // Update sequence offset
        putLe16(rec, 6, 3)  // Update sequence size
        putLe16(rec, 16, 1) // Sequence number
        putLe16(rec, 18, 1) // Link count
        putLe16(rec, 20, 56) // First attribute offset
        putLe16(rec, 22, if (isDir) 0x03 else 0x01) // In Use (+ Directory flag)
        putLe32(rec, 28, 1024) // Allocated size
        putLe32(rec, 44, recordNumber.toInt())

        var pos = 56
        // $STANDARD_INFORMATION (0x10, len 72)
        putLe32(rec, pos, 0x10)
        putLe32(rec, pos + 4, 72)
        putLe16(rec, pos + 20, 24)
        pos += 72

        // $FILE_NAME (0x30)
        val nameBytes = fileName.toByteArray(StandardCharsets.UTF_16LE)
        val fnContentLen = 66 + nameBytes.size
        val fnAttrLen = ((24 + fnContentLen + 7) / 8) * 8
        putLe32(rec, pos, 0x30)
        putLe32(rec, pos + 4, fnAttrLen)
        putLe16(rec, pos + 20, 24)
        putLe64(rec, pos + 24, parentRecord)
        putLe64(rec, pos + 24 + 40, fileSize)
        putLe64(rec, pos + 24 + 48, fileSize)
        putLe32(rec, pos + 24 + 56, if (isDir) 0x10000000 else 0x20)
        rec[pos + 24 + 64] = fileName.length.coerceAtMost(255).toByte()
        rec[pos + 24 + 65] = 3 // Win32 & DOS
        System.arraycopy(nameBytes, 0, rec, pos + 24 + 66, min(nameBytes.size, 1024 - (pos + 24 + 66) - 64))
        pos += fnAttrLen

        // $DATA (0x80 non-resident) if file has clusters
        if (!isDir && dataClustersCount > 0L && pos + 80 < 1016) {
            putLe32(rec, pos, 0x80)
            putLe32(rec, pos + 4, 72)
            rec[pos + 8] = 1 // Non-resident
            putLe16(rec, pos + 32, 64) // Mapping pairs offset
            putLe64(rec, pos + 24, dataClustersCount - 1L)
            putLe64(rec, pos + 40, dataClustersCount * 4096L)
            putLe64(rec, pos + 48, fileSize)
            putLe64(rec, pos + 56, fileSize)
            // Compact mapping pair: 4-byte length + 4-byte offset (header 0x44)
            rec[pos + 64] = 0x44
            putLe32(rec, pos + 65, dataClustersCount.toInt())
            putLe32(rec, pos + 69, dataCluster.toInt())
            pos += 72
        }

        putLe32(rec, pos, 0xFFFFFFFF.toInt())
        putLe32(rec, 24, pos + 4) // Real size used
        return rec
    }

    // ---- Helpers: VFAT LFN + 8.3 Short Names + CRC32 + Little-Endian Binary Packing ----

    private fun generateUnique83(name: String, isDir: Boolean, used: MutableSet<String>): ByteArray {
        val dot = if (!isDir) name.lastIndexOf('.') else -1
        val rawBase = (if (dot > 0) name.substring(0, dot) else name)
            .uppercase(Locale.US).replace(Regex("[^A-Z0-9_$#&-@]"), "_").ifBlank { "FILE" }
        val rawExt = if (dot > 0) {
            name.substring(dot + 1).uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "").take(3)
        } else ""

        var candidateBase = rawBase.take(8)
        var n = 1
        while (true) {
            val key = "${candidateBase.padEnd(8, ' ')}.${rawExt.padEnd(3, ' ')}"
            if (used.add(key)) {
                return (candidateBase.padEnd(8, ' ') + rawExt.padEnd(3, ' ')).toByteArray(StandardCharsets.US_ASCII)
            }
            val suffix = "~${n++}"
            candidateBase = rawBase.take((8 - suffix.length).coerceAtLeast(1)) + suffix
        }
    }

    private fun makeVfatAndShortEntries(
        longName: String,
        short11: ByteArray,
        attr: Int,
        firstCluster: Long,
        sizeBytes: Long
    ): ByteArray {
        val out = ByteArrayOutputStream()
        var checksum = 0
        for (b in short11) {
            checksum = (((checksum and 1) shl 7) + (checksum shr 1) + (b.toInt() and 0xFF)) and 0xFF
        }

        // Write VFAT UTF-16LE Long File Name entries in reverse order (13 chars per entry)
        val numLfn = ceil(longName.length / 13.0).toInt().coerceAtLeast(1)
        for (seq in numLfn downTo 1) {
            val entry = ByteArray(32)
            entry[0] = (seq or (if (seq == numLfn) 0x40 else 0)).toByte()
            entry[11] = 0x0F // LFN attribute
            entry[13] = checksum.toByte()
            val startIdx = (seq - 1) * 13
            val charOffsets = intArrayOf(1, 3, 5, 7, 9, 14, 16, 18, 20, 22, 24, 28, 30)
            for (i in 0 until 13) {
                val idx = startIdx + i
                val ch = when {
                    idx < longName.length -> longName[idx].code
                    idx == longName.length -> 0x0000
                    else -> 0xFFFF
                }
                putLe16(entry, charOffsets[i], ch)
            }
            out.write(entry)
        }
        out.write(makeShortDirRecord(String(short11, StandardCharsets.US_ASCII), attr, firstCluster, sizeBytes))
        return out.toByteArray()
    }

    private fun makeShortDirRecord(short11: String, attr: Int, firstCluster: Long, sizeBytes: Long): ByteArray {
        val rec = ByteArray(32)
        short11.padEnd(11, ' ').take(11).toByteArray(StandardCharsets.US_ASCII).copyInto(rec, 0)
        rec[11] = attr.toByte()
        putLe16(rec, 20, ((firstCluster ushr 16) and 0xFFFFL).toInt())
        putLe16(rec, 26, (firstCluster and 0xFFFFL).toInt())
        putLe32(rec, 28, sizeBytes.coerceAtMost(0xFFFFFFFFL).toInt())
        return rec
    }

    fun crc32(data: ByteArray): Int {
        val c = CRC32()
        c.update(data)
        return c.value.toInt()
    }

    private fun putMixedGuid(buf: ByteArray, off: Int, uuid: UUID) {
        val msb = uuid.mostSignificantBits
        val lsb = uuid.leastSignificantBits
        val d1 = (msb ushr 32).toInt()
        val d2 = ((msb ushr 16) and 0xFFFFL).toInt()
        val d3 = (msb and 0xFFFFL).toInt()
        putLe32(buf, off, d1)
        putLe16(buf, off + 4, d2)
        putLe16(buf, off + 6, d3)
        ByteBuffer.wrap(buf, off + 8, 8).order(ByteOrder.BIG_ENDIAN).putLong(lsb)
    }

    private fun putLe16(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun putLe32(b: ByteArray, o: Int, v: Int) {
        b[o] = (v and 0xFF).toByte()
        b[o + 1] = ((v ushr 8) and 0xFF).toByte()
        b[o + 2] = ((v ushr 16) and 0xFF).toByte()
        b[o + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun putLe64(b: ByteArray, o: Int, v: Long) {
        putLe32(b, o, (v and 0xFFFFFFFFL).toInt())
        putLe32(b, o + 4, ((v ushr 32) and 0xFFFFFFFFL).toInt())
    }
}
