package com.example.data.archive

import com.example.data.ArchiveEntryInfo
import com.example.data.FileClassifier
import com.github.junrar.Archive as RarArchive
import kotlinx.coroutines.ensureActive
import net.lingala.zip4j.ZipFile as Zip4jFile
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Integrity verification & multi-strategy damaged archive repair engine:
 * - ZIP: Raw binary Local-File-Header (PK\x03\x04) carving + lenient inflate + fresh CRC/CD/EOCD rebuild
 * - TAR: 512-byte POSIX/ustar block resync recovery skipping corrupt/zeroed sectors
 * - TAR.GZ / TAR.BZ2 / TAR.XZ / TAR.LZMA: Lenient stream salvage followed by TAR block resync
 * - GZ / BZ2 / XZ / LZMA: Lenient prefix recovery saving all readable bytes prior to corruption
 * - 7Z / RAR: Entry-by-entry salvage into a clean repaired ZIP container
 *
 * Repair always writes to a NEW file (`<name>_repaired.<ext>`) so originals are never overwritten.
 */
object ArchiveRepairEngine {

    private const val BUF = 64 * 1024
    private val ZIP_LFH_SIG = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val ZIP_EOCD_SIG = byteArrayOf(0x50, 0x4B, 0x05, 0x06)

    // -------------------------------------------------------------------------
    // VERIFY / TEST INTEGRITY
    // -------------------------------------------------------------------------

    fun verifyIntegrity(
        file: File,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): ArchiveIntegrityReport {
        val vs = SplitArchiveHelper.findVolumeSet(file)
        if (vs.isSplit && !vs.isComplete) {
            return ArchiveIntegrityReport(
                format = ArchiveEngine.detectFormat(file).format,
                totalEntries = vs.parts.size,
                validEntries = vs.parts.size,
                corruptEntries = vs.missingParts.size,
                truncatedStream = true,
                healthy = false,
                issues = vs.missingParts.map { "Missing split volume: $it" },
                summary = "Split archive incomplete: ${vs.missingParts.size} missing volume(s)."
            )
        }
        val scratch = file.parentFile?.takeIf { it.canWrite() } ?: File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp")
        return ArchiveEngine.withResolvedArchive(file, scratch, ctx, onProgress) { resolved, _ ->
            verifyResolvedIntegrity(resolved, password, ctx, onProgress)
        }
    }

    private fun verifyResolvedIntegrity(
        file: File,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveIntegrityReport {
        val fmt = ArchiveEngine.detectFormat(file).format
        val issues = mutableListOf<String>()
        var total = 0
        var valid = 0
        var corrupt = 0
        var missingCd = false
        var truncated = false
        val buffer = ByteArray(BUF)

        fun drainStream(input: InputStream, name: String): Boolean = runCatching {
            while (true) {
                ctx.ensureActive()
                val n = input.read(buffer)
                if (n <= 0) break
                onProgress?.invoke(name, n.toLong(), 0)
            }
            true
        }.onFailure { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("EOF", true) || msg.contains("truncat", true)) truncated = true
            issues.add("$name: ${msg.ifBlank { err.javaClass.simpleName }}")
        }.getOrDefault(false)

        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                if (!hasZipEocdSignature(file)) {
                    missingCd = true
                    issues.add("Missing End-of-Central-Directory (EOCD) signature — archive appears truncated or corrupt.")
                }
                try {
                    val z4j = if (password.isNotEmpty()) Zip4jFile(file, password.toCharArray()) else Zip4jFile(file)
                    val headers = z4j.fileHeaders
                    total = headers.size
                    for (h in headers) {
                        ctx.ensureActive()
                        if (h.isDirectory) {
                            valid++
                            continue
                        }
                        val ok = runCatching {
                            z4j.getInputStream(h).use { inp ->
                                val crc = CRC32()
                                while (true) {
                                    ctx.ensureActive()
                                    val n = inp.read(buffer)
                                    if (n <= 0) break
                                    crc.update(buffer, 0, n)
                                    onProgress?.invoke(h.fileName, n.toLong(), 0)
                                }
                                if (h.crc != 0L && crc.value != h.crc && !h.isEncrypted) {
                                    error("CRC mismatch (expected 0x${h.crc.toString(16)}, got 0x${crc.value.toString(16)})")
                                }
                            }
                            true
                        }.onFailure { err ->
                            issues.add("${h.fileName}: ${err.message ?: "corrupt entry"}")
                        }.getOrDefault(false)
                        if (ok) valid++ else corrupt++
                        onProgress?.invoke(h.fileName, 0L, 1)
                    }
                } catch (e: Exception) {
                    missingCd = true
                    issues.add("Central directory unreadable: ${e.message ?: "corrupt header"}")
                    val preview = previewDamagedZipEntries(file)
                    if (preview.isNotEmpty()) {
                        total = preview.size
                        corrupt = preview.size
                        issues.add("Found ${preview.size} recoverable local file headers (PK\\x03\\x04) in raw stream.")
                    }
                }
            }
            ArchiveFormat.SEVEN_Z -> {
                try {
                    val builder = SevenZFile.builder().setFile(file)
                    if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                    builder.get().use { sz ->
                        var e = sz.nextEntry
                        while (e != null) {
                            ctx.ensureActive()
                            total++
                            if (e.isDirectory) {
                                valid++
                            } else {
                                val ok = runCatching {
                                    val crc = CRC32()
                                    while (true) {
                                        ctx.ensureActive()
                                        val n = sz.read(buffer, 0, buffer.size)
                                        if (n <= 0) break
                                        crc.update(buffer, 0, n)
                                        onProgress?.invoke(e.name, n.toLong(), 0)
                                    }
                                    if (e.hasCrc && e.crcValue != 0L && crc.value != e.crcValue) {
                                        error("CRC mismatch")
                                    }
                                    true
                                }.onFailure { err ->
                                    issues.add("${e.name}: ${err.message ?: "corrupt data block"}")
                                }.getOrDefault(false)
                                if (ok) valid++ else corrupt++
                            }
                            e = runCatching { sz.nextEntry }.onFailure {
                                truncated = true
                                issues.add("Archive truncated after $total entries: ${it.message}")
                            }.getOrNull()
                        }
                    }
                } catch (e: Exception) {
                    truncated = true
                    issues.add("7-Zip header error: ${e.message ?: "corrupt"}")
                }
            }
            ArchiveFormat.RAR -> {
                try {
                    val rar = if (password.isNotEmpty()) RarArchive(file, password) else RarArchive(file)
                    rar.use { r ->
                        for (h in r.fileHeaders) {
                            ctx.ensureActive()
                            total++
                            if (h.isDirectory) {
                                valid++
                                continue
                            }
                            val ok = runCatching {
                                r.extractFile(h, NullOutputStream())
                                true
                            }.onFailure { err ->
                                issues.add("${h.fileName}: ${err.message ?: "CRC/stream error"}")
                            }.getOrDefault(false)
                            if (ok) valid++ else corrupt++
                        }
                    }
                } catch (e: Exception) {
                    issues.add("RAR integrity check failed: ${e.message ?: "unsupported or corrupt"}")
                    truncated = true
                }
            }
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA, ArchiveFormat.TAR_Z,
            ArchiveFormat.TAR_LZ4, ArchiveFormat.TAR_SNAPPY -> {
                runCatching {
                    ArchiveEngine.openDecompressedStream(FileInputStream(file), fmt).use { dec ->
                        TarArchiveInputStream(dec).use { tis ->
                            var e = tis.nextEntry
                            while (e != null) {
                                ctx.ensureActive()
                                total++
                                if (e.isDirectory || drainStream(tis, e.name)) valid++ else corrupt++
                                e = tis.nextEntry
                            }
                        }
                    }
                }.onFailure { err ->
                    truncated = true
                    issues.add("TAR stream interrupted after $total entries: ${err.message ?: "corrupt block"}")
                }
            }
            ArchiveFormat.AR, ArchiveFormat.DEB -> {
                runCatching {
                    ArArchiveInputStream(BufferedInputStream(FileInputStream(file), BUF)).use { ais ->
                        var e = ais.nextEntry
                        while (e != null) {
                            ctx.ensureActive()
                            total++
                            if (drainStream(ais, e.name)) valid++ else corrupt++
                            e = ais.nextEntry
                        }
                    }
                }.onFailure { issues.add("AR stream error: ${it.message}") }
            }
            ArchiveFormat.CPIO -> {
                runCatching {
                    CpioArchiveInputStream(BufferedInputStream(FileInputStream(file), BUF)).use { cis ->
                        var e = cis.nextEntry
                        while (e != null) {
                            ctx.ensureActive()
                            total++
                            if (e.isDirectory || drainStream(cis, e.name)) valid++ else corrupt++
                            e = cis.nextEntry
                        }
                    }
                }.onFailure { issues.add("CPIO stream error: ${it.message}") }
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA,
            ArchiveFormat.BROTLI, ArchiveFormat.Z_UNIX, ArchiveFormat.LZ4_FRAMED, ArchiveFormat.SNAPPY_FRAMED -> {
                total = 1
                val ok = runCatching {
                    ArchiveEngine.openDecompressedStream(FileInputStream(file), fmt).use { inp ->
                        drainStream(inp, file.name)
                    }
                }.getOrDefault(false)
                if (ok) valid = 1 else corrupt = 1
            }
            ArchiveFormat.ISO -> {
                runCatching {
                    val entries = DiscImageEngine.inspectIso(file)
                    total = entries.size
                    valid = entries.size
                    if (entries.isEmpty() && !DiscImageEngine.looksLikeIso(file)) {
                        issues.add("Missing ISO-9660 CD001 primary volume descriptor.")
                        truncated = true
                    }
                }.onFailure {
                    corrupt = 1
                    issues.add("ISO image error: ${it.message ?: "corrupt volume descriptor"}")
                }
            }
            ArchiveFormat.IMG -> {
                runCatching {
                    val (_, entries) = DiscImageEngine.inspectImg(file)
                    total = entries.size
                    valid = entries.size
                }.onFailure {
                    corrupt = 1
                    issues.add("IMG disk image error: ${it.message ?: "unreadable partition table or FAT header"}")
                }
            }
            ArchiveFormat.UNKNOWN -> {
                issues.add("Unknown format signature. Try Repair Scan to search for embedded ZIP or TAR records.")
                truncated = true
            }
        }

        val healthy = corrupt == 0 && !missingCd && !truncated && issues.isEmpty()
        val summary = if (healthy) {
            "Archive is healthy — all $valid entries passed verification."
        } else {
            "Issues detected: $valid valid, $corrupt damaged" +
                (if (missingCd) ", missing Central Directory" else "") +
                (if (truncated) ", truncated stream" else "")
        }
        return ArchiveIntegrityReport(
            format = fmt,
            totalEntries = total,
            validEntries = valid,
            corruptEntries = corrupt,
            missingCentralDir = missingCd,
            truncatedStream = truncated,
            healthy = healthy,
            issues = issues.take(40),
            summary = summary
        )
    }

    // -------------------------------------------------------------------------
    // REPAIR DAMAGED ARCHIVES (Non-destructive: writes <name>_repaired.<ext>)
    // -------------------------------------------------------------------------

    fun repairArchive(
        file: File,
        destDir: File,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): ArchiveRepairReport {
        destDir.mkdirs()
        val vs = SplitArchiveHelper.findVolumeSet(file)
        if (vs.isSplit && !vs.isComplete) {
            return ArchiveRepairReport(
                repairedFile = null,
                outputName = "",
                formatUsed = "Split Archive Volume Check",
                recoveredEntries = 0,
                salvagedPartialEntries = 0,
                skippedEntries = vs.missingParts.size,
                notes = vs.missingParts.map { "Missing volume required before repair: $it" },
                success = false
            )
        }
        return ArchiveEngine.withResolvedArchive(file, destDir, ctx, onProgress) { resolved, _ ->
            val fmt = ArchiveEngine.detectFormat(resolved).format
            val base = FileClassifier.stripArchiveExtension(SplitArchiveHelper.stripSplitSuffix(file.name)).ifBlank { "archive" }
            repairResolved(resolved, destDir, base, fmt, password, ctx, onProgress)
        }
    }

    private fun repairResolved(
        file: File,
        destDir: File,
        base: String,
        fmt: ArchiveFormat,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {

        return when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR ->
                repairZipDeepCarve(file, destDir, base, password, ctx, onProgress)
            ArchiveFormat.TAR ->
                repairTarBlockResync(file, File(destDir, "${base}_repaired.tar"), ctx, onProgress)
            ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA ->
                repairCompressedTar(file, destDir, base, fmt, ctx, onProgress)
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA ->
                repairSingleStream(file, destDir, base, fmt, ctx, onProgress)
            ArchiveFormat.SEVEN_Z ->
                repair7zSalvage(file, destDir, base, password, ctx, onProgress)
            ArchiveFormat.RAR ->
                repairRarSalvage(file, destDir, base, password, ctx, onProgress)
            ArchiveFormat.UNKNOWN -> {
                // Probe raw stream for ZIP LFH signatures first, then TAR blocks
                val zipAttempt = repairZipDeepCarve(file, destDir, base, password, ctx, onProgress)
                if (zipAttempt.success && zipAttempt.recoveredEntries + zipAttempt.salvagedPartialEntries > 0) {
                    zipAttempt
                } else {
                    zipAttempt.repairedFile?.delete()
                    repairTarBlockResync(file, File(destDir, "${base}_repaired.tar"), ctx, onProgress)
                }
            }
            else -> ArchiveRepairReport(
                repairedFile = null,
                outputName = "",
                formatUsed = fmt.displayName,
                recoveredEntries = 0,
                salvagedPartialEntries = 0,
                skippedEntries = 0,
                notes = listOf("Automatic repair is not available for ${fmt.displayName}. Try extracting readable files directly."),
                success = false
            )
        }
    }

    private fun hasZipEocdSignature(file: File): Boolean = runCatching {
        val len = file.length()
        if (len < 22L) return@runCatching false
        val scanLen = minOf(len, 65_557L).toInt()
        val tail = ByteArray(scanLen)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(len - scanLen)
            raf.readFully(tail)
        }
        for (i in scanLen - 22 downTo 0) {
            if (tail[i] == ZIP_EOCD_SIG[0] && tail[i + 1] == ZIP_EOCD_SIG[1] &&
                tail[i + 2] == ZIP_EOCD_SIG[2] && tail[i + 3] == ZIP_EOCD_SIG[3]
            ) return@runCatching true
        }
        false
    }.getOrDefault(false)

    /**
     * Scans a damaged ZIP file for Local File Header signatures (`PK\x03\x04`) so entries can be
     * previewed even when the Central Directory at the end of the file is wiped or truncated.
     */
    fun previewDamagedZipEntries(file: File): List<ArchiveEntryInfo> {
        val results = mutableListOf<ArchiveEntryInfo>()
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val fileLen = raf.length()
                val offsets = findZipLocalHeaders(raf, fileLen, limit = 500)
                for (off in offsets) {
                    val hdr = readLocalHeaderAt(raf, off, fileLen) ?: continue
                    results.add(
                        ArchiveEntryInfo(
                            name = hdr.fileName,
                            sizeBytes = hdr.uncompressedSize.coerceAtLeast(0L),
                            compressedBytes = hdr.compressedSize.coerceAtLeast(0L),
                            isDirectory = hdr.fileName.endsWith("/"),
                            crc = hdr.crc,
                            encrypted = (hdr.flags and 1) != 0,
                            compressionMethod = if (hdr.method == 0) "STORE" else "DEFLATE"
                        )
                    )
                }
            }
        }
        return results
    }

    private data class ZipLocalHeader(
        val offset: Long,
        val dataOffset: Long,
        val flags: Int,
        val method: Int,
        val crc: Long,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val fileName: String
    )

    private fun findZipLocalHeaders(raf: RandomAccessFile, fileLen: Long, limit: Int = 50_000): List<Long> {
        val offsets = mutableListOf<Long>()
        val chunk = ByteArray(BUF)
        var pos = 0L
        var carry = 0
        val overlap = 3
        while (pos < fileLen && offsets.size < limit) {
            raf.seek(pos)
            val toRead = minOf(chunk.size - carry, (fileLen - pos).toInt()).coerceAtLeast(0)
            if (toRead <= 0) break
            val read = raf.read(chunk, carry, toRead)
            if (read <= 0) break
            val total = carry + read
            for (i in 0 until total - 3) {
                if (chunk[i] == ZIP_LFH_SIG[0] && chunk[i + 1] == ZIP_LFH_SIG[1] &&
                    chunk[i + 2] == ZIP_LFH_SIG[2] && chunk[i + 3] == ZIP_LFH_SIG[3]
                ) {
                    val absOffset = pos - carry + i
                    if (absOffset >= 0L) offsets.add(absOffset)
                    if (offsets.size >= limit) break
                }
            }
            if (pos + read >= fileLen) break
            System.arraycopy(chunk, total - overlap, chunk, 0, overlap)
            carry = overlap
            pos += read
        }
        return offsets
    }

    private fun readLocalHeaderAt(raf: RandomAccessFile, offset: Long, fileLen: Long): ZipLocalHeader? {
        if (offset + 30L > fileLen) return null
        val fixed = ByteArray(30)
        raf.seek(offset)
        raf.readFully(fixed)
        val bb = ByteBuffer.wrap(fixed).order(ByteOrder.LITTLE_ENDIAN)
        val sig = bb.int
        if (sig != 0x04034B50) return null
        val flags = bb.getShort(6).toInt() and 0xFFFF
        val method = bb.getShort(8).toInt() and 0xFFFF
        if (method != 0 && method != 8) return null
        val crc = bb.getInt(14).toLong() and 0xFFFFFFFFL
        val compSize = bb.getInt(18).toLong() and 0xFFFFFFFFL
        val uncompSize = bb.getInt(22).toLong() and 0xFFFFFFFFL
        val nameLen = bb.getShort(26).toInt() and 0xFFFF
        val extraLen = bb.getShort(28).toInt() and 0xFFFF
        if (nameLen == 0 || nameLen > 4096) return null
        val dataOffset = offset + 30L + nameLen + extraLen
        if (dataOffset > fileLen) return null
        val nameBytes = ByteArray(nameLen)
        raf.readFully(nameBytes)
        val rawName = String(nameBytes, Charsets.UTF_8)
        val cleanName = ArchiveEngine.sanitizeEntryName(rawName)
        if (cleanName.isBlank()) return null
        val finalName = if (rawName.endsWith("/") && !cleanName.endsWith("/")) "$cleanName/" else cleanName
        return ZipLocalHeader(offset, dataOffset, flags, method, crc, compSize, uncompSize, finalName)
    }

    private fun repairZipDeepCarve(
        source: File,
        destDir: File,
        baseName: String,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val outFile = uniqueFile(destDir, "${baseName}_repaired.zip")
        val notes = mutableListOf<String>()
        var recovered = 0
        var partial = 0
        var skipped = 0
        val seenNames = mutableSetOf<String>()
        val buffer = ByteArray(BUF)

        fun dedupe(name: String): String {
            if (seenNames.add(name)) return name
            val isDir = name.endsWith("/")
            val trimmed = name.trimEnd('/')
            val stem = trimmed.substringBeforeLast('.')
            val ext = if ('.' in trimmed.substringAfterLast('/')) ".${trimmed.substringAfterLast('.')}" else ""
            var i = 1
            while (true) {
                val cand = "${stem}_$i$ext" + if (isDir) "/" else ""
                if (seenNames.add(cand)) return cand
                i++
            }
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), BUF)).use { zos ->
            // Pass 1: Recover intact entries reachable via standard Central Directory
            runCatching {
                val z4j = if (password.isNotEmpty()) Zip4jFile(source, password.toCharArray()) else Zip4jFile(source)
                for (h in z4j.fileHeaders) {
                    ctx.ensureActive()
                    val clean = ArchiveEngine.sanitizeEntryName(h.fileName)
                    if (clean.isBlank()) continue
                    val finalName = dedupe(if (h.isDirectory && !clean.endsWith("/")) "$clean/" else clean)
                    if (h.isDirectory) {
                        zos.putNextEntry(ZipEntry(finalName))
                        zos.closeEntry()
                        recovered++
                        continue
                    }
                    val tmpBytes = runCatching {
                        z4j.getInputStream(h).use { inp ->
                            val out = ByteArrayOutputStream()
                            var totalRead = 0L
                            var hadErr = false
                            try {
                                while (true) {
                                    ctx.ensureActive()
                                    val n = inp.read(buffer)
                                    if (n <= 0) break
                                    out.write(buffer, 0, n)
                                    totalRead += n
                                    onProgress?.invoke(finalName, n.toLong(), 0)
                                    if (totalRead > 64L * 1024 * 1024) break // guard RAM
                                }
                            } catch (_: Exception) {
                                hadErr = true
                            }
                            out.toByteArray() to hadErr
                        }
                    }.getOrNull()

                    if (tmpBytes != null && tmpBytes.first.isNotEmpty()) {
                        zos.putNextEntry(ZipEntry(finalName))
                        zos.write(tmpBytes.first)
                        zos.closeEntry()
                        if (tmpBytes.second) partial++ else recovered++
                    } else if (h.uncompressedSize > 0L) {
                        skipped++
                        notes.add("Skipped unreadable CD entry: $finalName")
                    }
                }
                if (recovered > 0) notes.add("Recovered $recovered entries from Central Directory.")
            }

            // Pass 2: Raw PK\x03\x04 carving to find entries missing from damaged/missing CD or EOCD
            RandomAccessFile(source, "r").use { raf ->
                val fileLen = raf.length()
                val headers = findZipLocalHeaders(raf, fileLen)
                if (headers.isNotEmpty()) {
                    notes.add("Deep-scanned ${headers.size} Local File Headers (PK\\x03\\x04).")
                }
                for (i in headers.indices) {
                    ctx.ensureActive()
                    val hdr = readLocalHeaderAt(raf, headers[i], fileLen) ?: continue
                    if (hdr.fileName in seenNames) continue
                    if ((hdr.flags and 1) != 0) {
                        skipped++
                        notes.add("Skipped encrypted raw header (no CD key info): ${hdr.fileName}")
                        continue
                    }
                    val finalName = dedupe(hdr.fileName)
                    if (finalName.endsWith("/")) {
                        zos.putNextEntry(ZipEntry(finalName))
                        zos.closeEntry()
                        recovered++
                        continue
                    }
                    val nextBoundary = if (i + 1 < headers.size) headers[i + 1] else fileLen
                    val availBytes = if (hdr.compressedSize > 0L && hdr.dataOffset + hdr.compressedSize <= fileLen) {
                        hdr.compressedSize
                    } else {
                        (nextBoundary - hdr.dataOffset).coerceAtLeast(0L)
                    }
                    if (availBytes <= 0L) {
                        skipped++
                        continue
                    }
                    val sliceLen = minOf(availBytes, 64L * 1024 * 1024).toInt()
                    val rawData = ByteArray(sliceLen)
                    raf.seek(hdr.dataOffset)
                    val actualRead = raf.read(rawData)
                    if (actualRead <= 0) {
                        skipped++
                        continue
                    }
                    val compressedSlice = if (actualRead == sliceLen) rawData else rawData.copyOf(actualRead)

                    val (dataBytes, wasPartial) = if (hdr.method == 0) {
                        compressedSlice to (hdr.uncompressedSize > 0L && actualRead < hdr.uncompressedSize)
                    } else {
                        val out = ByteArrayOutputStream()
                        var hitErr = false
                        val inf = Inflater(true)
                        try {
                            InflaterInputStream(ByteArrayInputStream(compressedSlice), inf).use { iis ->
                                while (true) {
                                    ctx.ensureActive()
                                    val n = iis.read(buffer)
                                    if (n <= 0) break
                                    out.write(buffer, 0, n)
                                    onProgress?.invoke(finalName, n.toLong(), 0)
                                    if (out.size() > 64 * 1024 * 1024) break
                                }
                            }
                        } catch (_: Exception) {
                            hitErr = true
                        } finally {
                            inf.end()
                        }
                        out.toByteArray() to hitErr
                    }

                    if (dataBytes.isNotEmpty() || hdr.uncompressedSize == 0L) {
                        zos.putNextEntry(ZipEntry(finalName))
                        zos.write(dataBytes)
                        zos.closeEntry()
                        if (wasPartial) {
                            partial++
                            notes.add("Partially salvaged: $finalName (${FileClassifier.formatBytes(dataBytes.size.toLong())})")
                        } else {
                            recovered++
                        }
                    } else {
                        skipped++
                        notes.add("Unrecoverable raw block: $finalName")
                    }
                    onProgress?.invoke(finalName, 0L, 1)
                }
            }
        }

        val success = recovered + partial > 0
        if (!success) {
            outFile.delete()
            notes.add("No intact or salvageable ZIP file records could be extracted.")
        } else {
            notes.add(0, "Rebuilt clean ZIP with fresh CRC-32 checksums, Central Directory & EOCD.")
        }
        return ArchiveRepairReport(
            repairedFile = if (success) outFile else null,
            outputName = outFile.name,
            formatUsed = "ZIP Deep Carve & EOCD Rebuild",
            recoveredEntries = recovered,
            salvagedPartialEntries = partial,
            skippedEntries = skipped,
            notes = notes.take(30),
            success = success
        )
    }

    private fun repairTarBlockResync(
        source: File,
        outFile: File,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val block = ByteArray(512)
        val notes = mutableListOf<String>()
        var recovered = 0
        var partial = 0
        var skipped = 0
        val fileLen = source.length()

        RandomAccessFile(source, "r").use { raf ->
            TarArchiveOutputStream(BufferedOutputStream(FileOutputStream(outFile), BUF)).use { tos ->
                tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                tos.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                var pos = 0L
                while (pos + 512L <= fileLen) {
                    ctx.ensureActive()
                    raf.seek(pos)
                    raf.readFully(block)
                    if (!isValidTarHeaderChecksum(block)) {
                        skipped++
                        pos += 512L
                        continue
                    }
                    val entry = runCatching { TarArchiveEntry(block) }.getOrNull()
                    if (entry == null || entry.name.isBlank()) {
                        skipped++
                        pos += 512L
                        continue
                    }
                    val cleanName = ArchiveEngine.sanitizeEntryName(entry.name)
                    if (cleanName.isBlank()) {
                        pos += 512L
                        continue
                    }
                    val size = entry.size.coerceAtLeast(0L)
                    val dataStart = pos + 512L
                    val available = (fileLen - dataStart).coerceAtLeast(0L)
                    val isTrunc = size > available
                    val readLen = minOf(size, available)
                    val outEntry = TarArchiveEntry(if (entry.isDirectory) "$cleanName/" else cleanName).apply {
                        this.size = if (entry.isDirectory) 0L else readLen
                    }
                    tos.putArchiveEntry(outEntry)
                    if (!entry.isDirectory && readLen > 0L) {
                        var rem = readLen
                        raf.seek(dataStart)
                        val chunk = ByteArray(BUF)
                        while (rem > 0L) {
                            ctx.ensureActive()
                            val n = raf.read(chunk, 0, minOf(chunk.size.toLong(), rem).toInt())
                            if (n <= 0) break
                            tos.write(chunk, 0, n)
                            rem -= n
                            onProgress?.invoke(cleanName, n.toLong(), 0)
                        }
                    }
                    tos.closeArchiveEntry()
                    if (isTrunc) {
                        partial++
                        notes.add("Truncated TAR entry salvaged: $cleanName")
                    } else {
                        recovered++
                    }
                    val padded = ((size + 511L) / 512L) * 512L
                    pos = dataStart + padded
                    onProgress?.invoke(cleanName, 0L, 1)
                }
                tos.finish()
            }
        }

        val ok = recovered + partial > 0
        if (!ok) {
            outFile.delete()
            notes.add("No valid POSIX/ustar TAR headers were found in this file.")
        } else if (skipped > 0) {
            notes.add(0, "Resynchronized across $skipped damaged/empty 512-byte blocks.")
        }
        return ArchiveRepairReport(
            repairedFile = if (ok) outFile else null,
            outputName = outFile.name,
            formatUsed = "TAR 512-byte Block Resync",
            recoveredEntries = recovered,
            salvagedPartialEntries = partial,
            skippedEntries = skipped,
            notes = notes.take(30),
            success = ok
        )
    }

    private fun isValidTarHeaderChecksum(header: ByteArray): Boolean {
        if (header.size < 512) return false
        var allZero = true
        for (b in header) if (b != 0.toByte()) { allZero = false; break }
        if (allZero) return false
        val storedStr = String(header, 148, 8, Charsets.US_ASCII).trim('\u0000', ' ')
        val stored = storedStr.toLongOrNull(8) ?: return false
        var unsignedSum = 0L
        for (i in 0 until 512) {
            unsignedSum += if (i in 148..155) 32L else (header[i].toInt() and 0xFF).toLong()
        }
        return unsignedSum == stored
    }

    private fun repairCompressedTar(
        source: File,
        destDir: File,
        baseName: String,
        fmt: ArchiveFormat,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val tempTar = File(destDir, ".pv_salvage_${System.currentTimeMillis()}.tar")
        val notes = mutableListOf<String>()
        var streamError: String? = null
        try {
            var salvagedBytes = 0L
            val buf = ByteArray(BUF)
            runCatching {
                ArchiveEngine.openDecompressedStream(FileInputStream(source), fmt).use { dec ->
                    BufferedOutputStream(FileOutputStream(tempTar), BUF).use { out ->
                        while (true) {
                            ctx.ensureActive()
                            val n = dec.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            salvagedBytes += n
                            onProgress?.invoke(source.name, n.toLong(), 0)
                        }
                    }
                }
            }.onFailure { err ->
                streamError = err.message ?: "Stream ended prematurely"
            }
            if (salvagedBytes == 0L) {
                return ArchiveRepairReport(
                    repairedFile = null,
                    outputName = "",
                    formatUsed = "${fmt.displayName} Stream Salvage",
                    recoveredEntries = 0,
                    salvagedPartialEntries = 0,
                    skippedEntries = 1,
                    notes = listOf("Compression header itself is unreadable (${streamError ?: "corrupt"})."),
                    success = false
                )
            }
            notes.add("Decompressed ${FileClassifier.formatBytes(salvagedBytes)} before stream error" +
                (streamError?.let { " ($it)" } ?: "") + ".")
            val cleanTar = uniqueFile(destDir, "${baseName}_repaired.tar")
            val tarReport = repairTarBlockResync(tempTar, cleanTar, ctx, onProgress)
            if (!tarReport.success) return tarReport.copy(notes = notes + tarReport.notes)

            // Recompress back into original wrapper format if possible
            val recompressed = uniqueFile(destDir, "${baseName}_repaired.${fmt.extension}")
            val wrapOk = runCatching {
                val outStream: OutputStream = when (fmt) {
                    ArchiveFormat.TAR_GZ -> GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(recompressed), BUF))
                    ArchiveFormat.TAR_BZ2 -> BZip2CompressorOutputStream(BufferedOutputStream(FileOutputStream(recompressed), BUF))
                    ArchiveFormat.TAR_XZ -> XZCompressorOutputStream(BufferedOutputStream(FileOutputStream(recompressed), BUF))
                    else -> BufferedOutputStream(FileOutputStream(recompressed), BUF)
                }
                outStream.use { os -> FileInputStream(cleanTar).use { it.copyTo(os, BUF) } }
                cleanTar.delete()
                true
            }.getOrDefault(false)

            val finalFile = if (wrapOk) recompressed else cleanTar
            return tarReport.copy(
                repairedFile = finalFile,
                outputName = finalFile.name,
                formatUsed = "${fmt.displayName} Stream Salvage + TAR Resync",
                notes = notes + tarReport.notes
            )
        } finally {
            tempTar.delete()
        }
    }

    private fun repairSingleStream(
        source: File,
        destDir: File,
        baseName: String,
        fmt: ArchiveFormat,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val outFile = uniqueFile(destDir, "${baseName}_salvaged")
        val buf = ByteArray(BUF)
        var bytesSaved = 0L
        var errMsg: String? = null
        runCatching {
            ArchiveEngine.openDecompressedStream(FileInputStream(source), fmt).use { dec ->
                BufferedOutputStream(FileOutputStream(outFile), BUF).use { out ->
                    while (true) {
                        ctx.ensureActive()
                        val n = dec.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        bytesSaved += n
                        onProgress?.invoke(outFile.name, n.toLong(), 0)
                    }
                }
            }
        }.onFailure { errMsg = it.message ?: "Stream error" }
        val ok = bytesSaved > 0L
        if (!ok) outFile.delete()
        return ArchiveRepairReport(
            repairedFile = if (ok) outFile else null,
            outputName = outFile.name,
            formatUsed = "${fmt.displayName} Prefix Salvage",
            recoveredEntries = if (ok && errMsg == null) 1 else 0,
            salvagedPartialEntries = if (ok && errMsg != null) 1 else 0,
            skippedEntries = if (!ok) 1 else 0,
            notes = listOf(
                if (ok) "Salvaged ${FileClassifier.formatBytes(bytesSaved)} of decompressed data" +
                    (errMsg?.let { " before encountering: $it" } ?: ".")
                else "Header could not be decoded (${errMsg ?: "corrupt"})."
            ),
            success = ok
        )
    }

    private fun repair7zSalvage(
        source: File,
        destDir: File,
        baseName: String,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val outFile = uniqueFile(destDir, "${baseName}_repaired.zip")
        val notes = mutableListOf<String>()
        var recovered = 0
        var partial = 0
        var skipped = 0
        val buf = ByteArray(BUF)

        runCatching {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), BUF)).use { zos ->
                val builder = SevenZFile.builder().setFile(source)
                if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sz ->
                    var e = sz.nextEntry
                    while (e != null) {
                        ctx.ensureActive()
                        val clean = ArchiveEngine.sanitizeEntryName(e.name)
                        if (clean.isNotBlank()) {
                            if (e.isDirectory) {
                                zos.putNextEntry(ZipEntry("$clean/"))
                                zos.closeEntry()
                                recovered++
                            } else {
                                val out = ByteArrayOutputStream()
                                var hitErr = false
                                try {
                                    while (true) {
                                        ctx.ensureActive()
                                        val n = sz.read(buf, 0, buf.size)
                                        if (n <= 0) break
                                        out.write(buf, 0, n)
                                        onProgress?.invoke(clean, n.toLong(), 0)
                                        if (out.size() > 64 * 1024 * 1024) break
                                    }
                                } catch (ex: Exception) {
                                    hitErr = true
                                    notes.add("Partial read on $clean: ${ex.message}")
                                }
                                if (out.size() > 0 || e.size == 0L) {
                                    zos.putNextEntry(ZipEntry(clean))
                                    zos.write(out.toByteArray())
                                    zos.closeEntry()
                                    if (hitErr) partial++ else recovered++
                                } else skipped++
                            }
                        }
                        e = runCatching { sz.nextEntry }.onFailure {
                            notes.add("Stopped scanning 7Z stream: ${it.message}")
                        }.getOrNull()
                    }
                }
            }
        }.onFailure { notes.add("7-Zip repair error: ${it.message}") }

        val ok = recovered + partial > 0
        if (!ok) outFile.delete()
        return ArchiveRepairReport(
            repairedFile = if (ok) outFile else null,
            outputName = outFile.name,
            formatUsed = "7-Zip Entry Salvage → ZIP",
            recoveredEntries = recovered,
            salvagedPartialEntries = partial,
            skippedEntries = skipped,
            notes = notes.take(30),
            success = ok
        )
    }

    private fun repairRarSalvage(
        source: File,
        destDir: File,
        baseName: String,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): ArchiveRepairReport {
        val outFile = uniqueFile(destDir, "${baseName}_repaired.zip")
        val notes = mutableListOf<String>()
        var recovered = 0
        var skipped = 0
        runCatching {
            val rar = if (password.isNotEmpty()) RarArchive(source, password) else RarArchive(source)
            rar.use { r ->
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), BUF)).use { zos ->
                    for (h in r.fileHeaders) {
                        ctx.ensureActive()
                        val clean = ArchiveEngine.sanitizeEntryName(h.fileName.replace('\\', '/'))
                        if (clean.isBlank()) continue
                        if (h.isDirectory) {
                            zos.putNextEntry(ZipEntry("$clean/"))
                            zos.closeEntry()
                            recovered++
                            continue
                        }
                        val bytes = runCatching {
                            val baos = ByteArrayOutputStream()
                            r.extractFile(h, baos)
                            baos.toByteArray()
                        }.onFailure {
                            skipped++
                            notes.add("Skipped damaged RAR entry $clean: ${it.message}")
                        }.getOrNull()
                        if (bytes != null) {
                            zos.putNextEntry(ZipEntry(clean))
                            zos.write(bytes)
                            zos.closeEntry()
                            recovered++
                            onProgress?.invoke(clean, bytes.size.toLong(), 1)
                        }
                    }
                }
            }
        }.onFailure { notes.add("RAR salvage error: ${it.message}") }

        val ok = recovered > 0
        if (!ok) outFile.delete()
        return ArchiveRepairReport(
            repairedFile = if (ok) outFile else null,
            outputName = outFile.name,
            formatUsed = "RAR Entry Salvage → ZIP",
            recoveredEntries = recovered,
            salvagedPartialEntries = 0,
            skippedEntries = skipped,
            notes = notes.take(30),
            success = ok
        )
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val stem = FileClassifier.stripArchiveExtension(name)
        val ext = name.removePrefix(stem)
        var i = 1
        while (f.exists()) {
            f = File(dir, "${stem}_$i$ext")
            i++
        }
        return f
    }

    private class NullOutputStream : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }
}
