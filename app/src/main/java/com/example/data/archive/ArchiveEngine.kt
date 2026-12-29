package com.example.data.archive

import com.example.data.ArchiveEntryInfo
import com.example.data.FileClassifier
import com.github.junrar.Archive as RarArchive
import com.github.junrar.exception.UnsupportedRarV5Exception
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import net.lingala.zip4j.ZipFile as Zip4jFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.ar.ArArchiveEntry
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.ar.ArArchiveOutputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveEntry
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorInputStream
import org.apache.commons.compress.compressors.lzma.LZMACompressorInputStream
import org.apache.commons.compress.compressors.lzma.LZMACompressorOutputStream
import org.apache.commons.compress.compressors.snappy.FramedSnappyCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.apache.commons.compress.compressors.z.ZCompressorInputStream
import org.brotli.dec.BrotliInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile as JavaZipFile
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Unified Archive & Compression Engine supporting:
 * - Archival only: TAR, ZIP (Store), CPIO, AR
 * - Compression only: GZIP, BZIP2, XZ, LZMA, Brotli (read), Unix Z (read), LZ4 (read), Snappy (read)
 * - Archival + Compression: ZIP (Deflate + AES-256/ZipCrypto + Split), 7Z (LZMA2), TAR.GZ, TAR.BZ2,
 *   TAR.XZ, TAR.LZMA, RAR v4 (read), JAR/APK/CBZ, DEB (read)
 *
 * Includes strict path-traversal (Zip-Slip) protection, max-entry/max-size guards, and atomic
 * temp-file edits for non-ZIP formats.
 */
object ArchiveEngine {

    internal const val BUFFER_SIZE = 64 * 1024
    internal const val MAX_ENTRIES_INSPECT = 2_000
    internal const val MAX_ENTRIES_EXTRACT = 100_000
    internal const val MAX_EXTRACT_BYTES = 20L * 1024 * 1024 * 1024 // 20 GB safety cap

    data class FormatDetection(val format: ArchiveFormat, val detectedByMagic: Boolean)

    fun detectFormat(file: File): FormatDetection {
        val rawName = file.name
        val nameLower = SplitArchiveHelper.stripSplitSuffix(rawName).lowercase(Locale.ROOT)
        val volumeSet = SplitArchiveHelper.findVolumeSet(file)
        val magicFile = when (volumeSet.kind) {
            SplitArchiveHelper.SplitKind.NUMERIC_PARTS -> volumeSet.primaryFile
            SplitArchiveHelper.SplitKind.ZIP_NATIVE -> volumeSet.primaryFile
            SplitArchiveHelper.SplitKind.RAR_PART -> volumeSet.primaryFile
            SplitArchiveHelper.SplitKind.NONE -> file
        }
        val magicFormat = sniffMagic(magicFile)
        // Compound tar.* names take precedence over single-stream magic
        when {
            nameLower.endsWith(".tar.gz") || nameLower.endsWith(".tgz") ->
                return FormatDetection(ArchiveFormat.TAR_GZ, magicFormat == ArchiveFormat.GZIP)
            nameLower.endsWith(".tar.bz2") || nameLower.endsWith(".tbz2") || nameLower.endsWith(".tbz") ->
                return FormatDetection(ArchiveFormat.TAR_BZ2, magicFormat == ArchiveFormat.BZIP2)
            nameLower.endsWith(".tar.xz") || nameLower.endsWith(".txz") ->
                return FormatDetection(ArchiveFormat.TAR_XZ, magicFormat == ArchiveFormat.XZ)
            nameLower.endsWith(".tar.lzma") || nameLower.endsWith(".tlz") ->
                return FormatDetection(ArchiveFormat.TAR_LZMA, false)
            nameLower.endsWith(".tar.z") || nameLower.endsWith(".taz") ->
                return FormatDetection(ArchiveFormat.TAR_Z, magicFormat == ArchiveFormat.Z_UNIX)
            nameLower.endsWith(".tar.lz4") ->
                return FormatDetection(ArchiveFormat.TAR_LZ4, magicFormat == ArchiveFormat.LZ4_FRAMED)
            nameLower.endsWith(".tar.sz") ->
                return FormatDetection(ArchiveFormat.TAR_SNAPPY, magicFormat == ArchiveFormat.SNAPPY_FRAMED)
            nameLower.endsWith(".deb") -> return FormatDetection(ArchiveFormat.DEB, magicFormat == ArchiveFormat.AR)
            nameLower.endsWith(".jar") || nameLower.endsWith(".war") || nameLower.endsWith(".ear") ||
                nameLower.endsWith(".apk") || nameLower.endsWith(".apkm") || nameLower.endsWith(".xapk") ||
                nameLower.endsWith(".apks") || nameLower.endsWith(".aab") || nameLower.endsWith(".cbz") ||
                nameLower.endsWith(".epub") || nameLower.endsWith(".pvaddon") || nameLower.endsWith(".pvtheme") ->
                return FormatDetection(ArchiveFormat.JAR, magicFormat == ArchiveFormat.ZIP)
            nameLower.endsWith(".iso") ->
                return FormatDetection(ArchiveFormat.ISO, DiscImageEngine.looksLikeIso(magicFile))
            nameLower.endsWith(".img") ->
                return FormatDetection(ArchiveFormat.IMG, false)
        }
        if (magicFormat != ArchiveFormat.UNKNOWN) {
            // Check if a GZ/BZ2/XZ stream actually wraps a TAR archive
            val innerTar = when (magicFormat) {
                ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ -> looksLikeCompressedTar(file, magicFormat)
                else -> false
            }
            if (innerTar) {
                return FormatDetection(
                    when (magicFormat) {
                        ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                        ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                        else -> ArchiveFormat.TAR_XZ
                    },
                    detectedByMagic = true
                )
            }
            return FormatDetection(magicFormat, detectedByMagic = true)
        }
        val byExt = when (nameLower.substringAfterLast('.', "")) {
            "zip", "zipx", "z01" -> ArchiveFormat.ZIP
            "7z" -> ArchiveFormat.SEVEN_Z
            "tar" -> ArchiveFormat.TAR
            "gz", "gzip" -> ArchiveFormat.GZIP
            "bz2", "bzip2" -> ArchiveFormat.BZIP2
            "xz" -> ArchiveFormat.XZ
            "lzma" -> if (looksLikeCompressedTar(magicFile, ArchiveFormat.LZMA)) ArchiveFormat.TAR_LZMA else ArchiveFormat.LZMA
            "rar", "cbr" -> ArchiveFormat.RAR
            "iso" -> ArchiveFormat.ISO
            "img" -> ArchiveFormat.IMG
            "ar" -> ArchiveFormat.AR
            "cpio" -> ArchiveFormat.CPIO
            "br" -> ArchiveFormat.BROTLI
            "z" -> ArchiveFormat.Z_UNIX
            "lz4" -> ArchiveFormat.LZ4_FRAMED
            "sz", "snappy" -> ArchiveFormat.SNAPPY_FRAMED
            else -> if (DiscImageEngine.looksLikeIso(magicFile)) ArchiveFormat.ISO else ArchiveFormat.UNKNOWN
        }
        return FormatDetection(byExt, detectedByMagic = false)
    }

    private fun sniffMagic(file: File): ArchiveFormat {
        if (!file.exists() || !file.canRead() || file.length() < 2L) return ArchiveFormat.UNKNOWN
        return runCatching {
            val head = ByteArray(512)
            val read = FileInputStream(file).use { it.read(head) }
            if (read < 2) return@runCatching ArchiveFormat.UNKNOWN
            fun b(i: Int) = if (i < read) head[i].toInt() and 0xFF else -1
            when {
                b(0) == 0x50 && b(1) == 0x4B && ((b(2) == 0x03 && b(3) == 0x04) || (b(2) == 0x05 && b(3) == 0x06) || (b(2) == 0x07 && b(3) == 0x08)) ->
                    ArchiveFormat.ZIP
                read >= 6 && b(0) == 0x37 && b(1) == 0x7A && b(2) == 0xBC && b(3) == 0xAF && b(4) == 0x27 && b(5) == 0x1C ->
                    ArchiveFormat.SEVEN_Z
                read >= 6 && b(0) == 0x52 && b(1) == 0x61 && b(2) == 0x72 && b(3) == 0x21 && b(4) == 0x1A && b(5) == 0x07 ->
                    ArchiveFormat.RAR
                b(0) == 0x1F && b(1) == 0x8B -> ArchiveFormat.GZIP
                read >= 3 && b(0) == 0x42 && b(1) == 0x5A && b(2) == 0x68 -> ArchiveFormat.BZIP2
                read >= 6 && b(0) == 0xFD && b(1) == 0x37 && b(2) == 0x7A && b(3) == 0x58 && b(4) == 0x5A && b(5) == 0x00 ->
                    ArchiveFormat.XZ
                b(0) == 0x1F && (b(1) == 0x9D || b(1) == 0xA0) -> ArchiveFormat.Z_UNIX
                read >= 4 && b(0) == 0x04 && b(1) == 0x22 && b(2) == 0x4D && b(3) == 0x18 -> ArchiveFormat.LZ4_FRAMED
                read >= 10 && b(0) == 0xFF && b(1) == 0x06 && b(2) == 0x00 && b(3) == 0x00 &&
                    b(4) == 0x73 && b(5) == 0x4E && b(6) == 0x61 && b(7) == 0x50 && b(8) == 0x70 && b(9) == 0x59 ->
                    ArchiveFormat.SNAPPY_FRAMED
                read >= 8 && String(head, 0, 8, Charsets.US_ASCII) == "!<arch>\n" -> ArchiveFormat.AR
                read >= 6 && String(head, 0, 6, Charsets.US_ASCII).let { it == "070701" || it == "070702" || it == "070707" } ->
                    ArchiveFormat.CPIO
                read >= 263 && String(head, 257, 5, Charsets.US_ASCII) == "ustar" -> ArchiveFormat.TAR
                else -> ArchiveFormat.UNKNOWN
            }
        }.getOrDefault(ArchiveFormat.UNKNOWN)
    }

    private fun looksLikeCompressedTar(file: File, outer: ArchiveFormat): Boolean = runCatching {
        openDecompressedStream(FileInputStream(file), outer).use { inp ->
            val buf = ByteArray(512)
            var offset = 0
            while (offset < 512) {
                val n = inp.read(buf, offset, 512 - offset)
                if (n <= 0) break
                offset += n
            }
            offset >= 263 && String(buf, 257, 5, Charsets.US_ASCII) == "ustar"
        }
    }.getOrDefault(false)

    internal fun openDecompressedStream(raw: InputStream, format: ArchiveFormat): InputStream {
        val buffered = BufferedInputStream(raw, BUFFER_SIZE)
        return when (format) {
            ArchiveFormat.GZIP, ArchiveFormat.TAR_GZ -> GzipCompressorInputStream(buffered, true)
            ArchiveFormat.BZIP2, ArchiveFormat.TAR_BZ2 -> BZip2CompressorInputStream(buffered, true)
            ArchiveFormat.XZ, ArchiveFormat.TAR_XZ -> XZCompressorInputStream(buffered, true)
            ArchiveFormat.LZMA, ArchiveFormat.TAR_LZMA -> LZMACompressorInputStream(buffered)
            ArchiveFormat.Z_UNIX, ArchiveFormat.TAR_Z -> ZCompressorInputStream(buffered)
            ArchiveFormat.LZ4_FRAMED, ArchiveFormat.TAR_LZ4 -> FramedLZ4CompressorInputStream(buffered, true)
            ArchiveFormat.SNAPPY_FRAMED, ArchiveFormat.TAR_SNAPPY -> FramedSnappyCompressorInputStream(buffered)
            ArchiveFormat.BROTLI -> BrotliInputStream(buffered)
            else -> buffered
        }
    }

    internal fun sanitizeEntryName(raw: String): String {
        val normalized = raw.replace('\\', '/').trimStart('/')
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        return parts.joinToString("/")
    }

    internal fun resolveSafeChild(root: File, entryName: String): File {
        if (entryName.contains('\u0000')) {
            throw SecurityException("Blocked unsafe archive entry path (null byte): $entryName")
        }
        val normalizedRaw = entryName.replace('\\', '/')
        val rawSegments = normalizedRaw.split('/')
        if (rawSegments.any { it == ".." } || Regex("^[A-Za-z]:").containsMatchIn(normalizedRaw)) {
            throw SecurityException("Blocked unsafe archive entry path: $entryName")
        }
        val canonicalRoot = root.canonicalPath
        val cleaned = sanitizeEntryName(entryName)
        if (cleaned.isEmpty()) return root
        val candidate = File(root, cleaned)
        val canonicalCandidate = candidate.canonicalPath
        if (canonicalCandidate != canonicalRoot && !canonicalCandidate.startsWith(canonicalRoot + File.separator)) {
            throw SecurityException("Blocked unsafe archive entry path: $entryName")
        }
        return candidate
    }

    private fun singleStreamInnerName(file: File): String =
        FileClassifier.stripArchiveExtension(file.name).ifBlank { file.name + ".out" }

    // -------------------------------------------------------------------------
    // INSPECT
    // -------------------------------------------------------------------------

    /**
     * Resolves a split archive (opened from any part like `.001`, `.002`, `.z01`, or `.zip`) to a
     * usable single File for inspection, extraction, verification, or repair. Cleans up any
     * temporary reassembled file automatically when [block] finishes.
     */
    fun <T> withResolvedArchive(
        file: File,
        scratchDir: File,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null,
        block: (resolvedFile: File, volumeSet: SplitArchiveHelper.VolumeSet) -> T
    ): T {
        val vs = SplitArchiveHelper.findVolumeSet(file)
        return when (vs.kind) {
            SplitArchiveHelper.SplitKind.NUMERIC_PARTS -> {
                val joined = File(scratchDir, ".pv_join_${System.currentTimeMillis()}_${vs.baseName}")
                try {
                    SplitArchiveHelper.reassembleParts(vs, joined, ctx, onProgress)
                    block(joined, vs)
                } finally {
                    joined.delete()
                }
            }
            SplitArchiveHelper.SplitKind.ZIP_NATIVE -> block(vs.primaryFile, vs)
            SplitArchiveHelper.SplitKind.RAR_PART -> block(vs.primaryFile, vs)
            SplitArchiveHelper.SplitKind.NONE -> block(file, vs)
        }
    }

    fun inspect(file: File, password: String = ""): ArchiveDetails {
        val volumeSet = SplitArchiveHelper.findVolumeSet(file)
        val detection = detectFormat(file)
        val fmt = detection.format
        if (volumeSet.isSplit && !volumeSet.isComplete) {
            return ArchiveDetails(
                format = fmt,
                detectedByMagic = detection.detectedByMagic,
                isEditable = false,
                isRepairable = false,
                isSplitVolume = true,
                splitVolumeCount = volumeSet.parts.size,
                splitVolumeNames = volumeSet.parts.map { it.name },
                missingVolumeNames = volumeSet.missingParts,
                compressedTotalBytes = volumeSet.totalSizeBytes,
                warningMessage = "Incomplete split archive — missing: ${volumeSet.missingParts.joinToString(", ")}"
            )
        }

        val workTempDir = file.parentFile?.takeIf { it.canWrite() } ?: File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp")
        var joinedTemp: File? = null
        val targetFile: File = when (volumeSet.kind) {
            SplitArchiveHelper.SplitKind.NUMERIC_PARTS -> {
                val j = File(workTempDir, ".pv_insp_${System.currentTimeMillis()}_${volumeSet.baseName}")
                val ok = runCatching { SplitArchiveHelper.reassembleParts(volumeSet, j) }.isSuccess
                if (ok) {
                    joinedTemp = j
                    j
                } else {
                    return ArchiveDetails(
                        format = fmt,
                        isSplitVolume = true,
                        splitVolumeCount = volumeSet.parts.size,
                        splitVolumeNames = volumeSet.parts.map { it.name },
                        missingVolumeNames = volumeSet.missingParts,
                        compressedTotalBytes = volumeSet.totalSizeBytes,
                        warningMessage = "Could not reassemble split volumes for inspection."
                    )
                }
            }
            SplitArchiveHelper.SplitKind.ZIP_NATIVE -> volumeSet.primaryFile
            SplitArchiveHelper.SplitKind.RAR_PART -> volumeSet.primaryFile
            SplitArchiveHelper.SplitKind.NONE -> file
        }
        try {
            return inspectSingleResolved(targetFile, volumeSet, detection, password)
        } finally {
            joinedTemp?.delete()
        }
    }

    private fun inspectSingleResolved(
        file: File,
        volumeSet: SplitArchiveHelper.VolumeSet,
        detection: FormatDetection,
        password: String
    ): ArchiveDetails {
        val fmt = detection.format
        val entries = mutableListOf<ArchiveEntryInfo>()
        var encrypted = false
        var passwordRequired = false
        var split = volumeSet.isSplit
        var warning: String? = null
        var uncompressedSum = 0L
        var compressedSum = if (volumeSet.isSplit) volumeSet.totalSizeBytes else 0L

        try {
            when (fmt) {
                ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                    try {
                        val z4j = if (password.isNotEmpty()) Zip4jFile(file, password.toCharArray()) else Zip4jFile(file)
                        encrypted = z4j.isEncrypted
                        split = split || z4j.isSplitArchive
                        val headers = z4j.fileHeaders
                        for (h in headers) {
                            if (entries.size >= MAX_ENTRIES_INSPECT) break
                            val uncomp = h.uncompressedSize.coerceAtLeast(0L)
                            val comp = h.compressedSize.coerceAtLeast(0L)
                            uncompressedSum += uncomp
                            compressedSum += comp
                            entries.add(
                                ArchiveEntryInfo(
                                    name = h.fileName,
                                    sizeBytes = uncomp,
                                    compressedBytes = comp,
                                    isDirectory = h.isDirectory,
                                    crc = h.crc,
                                    encrypted = h.isEncrypted,
                                    modifiedMillis = h.lastModifiedTimeEpoch,
                                    compressionMethod = h.compressionMethod?.name ?: ""
                                )
                            )
                        }
                    } catch (e: Exception) {
                        // Fallback to standard ZipFile, then raw LFH carve for damaged ZIPs
                        try {
                            JavaZipFile(file).use { jz ->
                                val it = jz.entries()
                                while (it.hasMoreElements() && entries.size < MAX_ENTRIES_INSPECT) {
                                    val ze = it.nextElement()
                                    val uncomp = ze.size.coerceAtLeast(0L)
                                    val comp = ze.compressedSize.coerceAtLeast(0L)
                                    uncompressedSum += uncomp
                                    compressedSum += comp
                                    entries.add(
                                        ArchiveEntryInfo(
                                            name = ze.name,
                                            sizeBytes = uncomp,
                                            compressedBytes = comp,
                                            isDirectory = ze.isDirectory,
                                            crc = ze.crc,
                                            modifiedMillis = ze.time.coerceAtLeast(0L),
                                            compressionMethod = if (ze.method == java.util.zip.ZipEntry.STORED) "STORE" else "DEFLATE"
                                        )
                                    )
                                }
                            }
                        } catch (_: Exception) {
                            val carved = ArchiveRepairEngine.previewDamagedZipEntries(file)
                            entries.addAll(carved)
                            uncompressedSum = carved.sumOf { it.sizeBytes }
                            compressedSum = file.length()
                            warning = if (carved.isNotEmpty()) {
                                "Archive header damaged or truncated — previewing ${carved.size} salvaged entries. Tap Repair to rebuild."
                            } else {
                                "ZIP central directory is damaged (${e.message ?: "corrupt"}). Tap Repair to scan raw stream."
                            }
                        }
                    }
                }
                ArchiveFormat.SEVEN_Z -> {
                    try {
                        val builder = SevenZFile.builder().setFile(file)
                        if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                        builder.get().use { sz ->
                            var e = sz.nextEntry
                            while (e != null && entries.size < MAX_ENTRIES_INSPECT) {
                                val size = e.size.coerceAtLeast(0L)
                                uncompressedSum += size
                                entries.add(
                                    ArchiveEntryInfo(
                                        name = e.name,
                                        sizeBytes = size,
                                        compressedBytes = 0L,
                                        isDirectory = e.isDirectory,
                                        crc = if (e.hasCrc) e.crcValue else -1L,
                                        modifiedMillis = if (e.hasLastModifiedDate) e.lastModifiedDate.time else 0L,
                                        compressionMethod = "7Z"
                                    )
                                )
                                e = sz.nextEntry
                            }
                        }
                        compressedSum = file.length()
                    } catch (e: Exception) {
                        val msg = e.message.orEmpty()
                        if (msg.contains("password", ignoreCase = true)) {
                            encrypted = true
                            passwordRequired = true
                            warning = "Password required to open this 7-Zip archive."
                        } else {
                            warning = "7-Zip stream warning: ${msg.ifBlank { "Corrupt or unsupported header" }}"
                        }
                    }
                }
                ArchiveFormat.RAR -> {
                    try {
                        val rar = if (password.isNotEmpty()) RarArchive(file, password) else RarArchive(file)
                        rar.use { r ->
                            encrypted = r.isEncrypted
                            if (r.isEncrypted && password.isEmpty()) {
                                passwordRequired = true
                            }
                            for (h in r.fileHeaders) {
                                if (entries.size >= MAX_ENTRIES_INSPECT) break
                                val uncomp = h.fullUnpackSize.coerceAtLeast(0L)
                                val comp = h.fullPackSize.coerceAtLeast(0L)
                                uncompressedSum += uncomp
                                compressedSum += comp
                                entries.add(
                                    ArchiveEntryInfo(
                                        name = h.fileName.replace('\\', '/'),
                                        sizeBytes = uncomp,
                                        compressedBytes = comp,
                                        isDirectory = h.isDirectory,
                                        crc = h.fileCRC.toLong() and 0xFFFFFFFFL,
                                        encrypted = h.isEncrypted,
                                        modifiedMillis = h.mTime?.time ?: 0L,
                                        compressionMethod = "RAR"
                                    )
                                )
                            }
                        }
                    } catch (_: UnsupportedRarV5Exception) {
                        warning = "RAR5 format detected. RAR v4 extraction is built-in; RAR5 requires converting externally."
                    } catch (e: Exception) {
                        val msg = e.message.orEmpty()
                        if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                            encrypted = true
                            passwordRequired = true
                            warning = "Password required to open this RAR archive."
                        } else {
                            warning = "RAR read error: ${msg.ifBlank { "Damaged header" }}"
                        }
                    }
                }
                ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2,
                ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA, ArchiveFormat.TAR_Z,
                ArchiveFormat.TAR_LZ4, ArchiveFormat.TAR_SNAPPY -> {
                    try {
                        openDecompressedStream(FileInputStream(file), fmt).use { decomp ->
                            TarArchiveInputStream(decomp).use { tis ->
                                var e = tis.nextEntry
                                while (e != null && entries.size < MAX_ENTRIES_INSPECT) {
                                    val sz = e.size.coerceAtLeast(0L)
                                    uncompressedSum += sz
                                    entries.add(
                                        ArchiveEntryInfo(
                                            name = e.name,
                                            sizeBytes = sz,
                                            compressedBytes = 0L,
                                            isDirectory = e.isDirectory,
                                            modifiedMillis = e.modTime?.time ?: 0L,
                                            compressionMethod = fmt.displayName
                                        )
                                    )
                                    e = tis.nextEntry
                                }
                            }
                        }
                        compressedSum = file.length()
                    } catch (e: Exception) {
                        warning = "TAR stream damaged after ${entries.size} entries: ${e.message ?: "truncated"}. Tap Repair to salvage."
                        compressedSum = file.length()
                    }
                }
                ArchiveFormat.AR, ArchiveFormat.DEB -> {
                    ArArchiveInputStream(BufferedInputStream(FileInputStream(file), BUFFER_SIZE)).use { ais ->
                        var e = ais.nextEntry
                        while (e != null && entries.size < MAX_ENTRIES_INSPECT) {
                            val sz = e.size.coerceAtLeast(0L)
                            uncompressedSum += sz
                            entries.add(
                                ArchiveEntryInfo(
                                    name = e.name,
                                    sizeBytes = sz,
                                    compressedBytes = sz,
                                    isDirectory = false,
                                    modifiedMillis = e.lastModified * 1000L,
                                    compressionMethod = "AR"
                                )
                            )
                            e = ais.nextEntry
                        }
                    }
                    compressedSum = file.length()
                }
                ArchiveFormat.CPIO -> {
                    CpioArchiveInputStream(BufferedInputStream(FileInputStream(file), BUFFER_SIZE)).use { cis ->
                        var e = cis.nextEntry
                        while (e != null && entries.size < MAX_ENTRIES_INSPECT) {
                            val sz = e.size.coerceAtLeast(0L)
                            uncompressedSum += sz
                            entries.add(
                                ArchiveEntryInfo(
                                    name = e.name,
                                    sizeBytes = sz,
                                    compressedBytes = sz,
                                    isDirectory = e.isDirectory,
                                    modifiedMillis = e.time * 1000L,
                                    compressionMethod = "CPIO"
                                )
                            )
                            e = cis.nextEntry
                        }
                    }
                    compressedSum = file.length()
                }
                ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA,
                ArchiveFormat.BROTLI, ArchiveFormat.Z_UNIX, ArchiveFormat.LZ4_FRAMED, ArchiveFormat.SNAPPY_FRAMED -> {
                    val innerName = singleStreamInnerName(file)
                    entries.add(
                        ArchiveEntryInfo(
                            name = innerName,
                            sizeBytes = 0L,
                            compressedBytes = file.length(),
                            isDirectory = false,
                            modifiedMillis = file.lastModified(),
                            compressionMethod = fmt.displayName
                        )
                    )
                    compressedSum = file.length()
                }
                ArchiveFormat.ISO -> {
                    val isoEntries = DiscImageEngine.inspectIso(file)
                    entries.addAll(isoEntries)
                    uncompressedSum = isoEntries.sumOf { it.sizeBytes }
                    compressedSum = file.length()
                    if (isoEntries.isEmpty()) {
                        warning = "No ISO-9660 / Joliet directory records found in ${file.name}."
                    }
                }
                ArchiveFormat.IMG -> {
                    val (label, imgEntries) = DiscImageEngine.inspectImg(file)
                    entries.addAll(imgEntries)
                    uncompressedSum = imgEntries.sumOf { it.sizeBytes }
                    compressedSum = file.length()
                    if (imgEntries.isEmpty()) {
                        warning = "$label: No FAT12/FAT16/FAT32 or ISO-9660 filesystem detected (raw partition/ext4 image)."
                    }
                }
                ArchiveFormat.UNKNOWN -> {
                    warning = "Unrecognized archive signature. You can still run Repair Scan to look for embedded ZIP or TAR headers."
                    compressedSum = file.length()
                }
            }
        } catch (e: Exception) {
            warning = warning ?: (e.message ?: "Failed to inspect archive")
        }

        val sorted = entries.sortedWith(
            compareByDescending<ArchiveEntryInfo> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) }
        )
        return ArchiveDetails(
            format = fmt,
            detectedByMagic = detection.detectedByMagic,
            isEncrypted = encrypted,
            isPasswordRequired = passwordRequired,
            isEditable = fmt.supportsEdit && !split && warning == null,
            isRepairable = fmt.supportsRepair || fmt == ArchiveFormat.UNKNOWN,
            isSplitVolume = split,
            splitVolumeCount = volumeSet.parts.size,
            splitVolumeNames = if (split) volumeSet.parts.map { it.name } else emptyList(),
            missingVolumeNames = volumeSet.missingParts,
            uncompressedTotalBytes = uncompressedSum,
            compressedTotalBytes = if (volumeSet.isSplit) volumeSet.totalSizeBytes else if (compressedSum > 0L) compressedSum else file.length(),
            entryCount = sorted.size,
            entries = sorted,
            warningMessage = warning
        )
    }

    // -------------------------------------------------------------------------
    // EXTRACT (All or Selected Entries)
    // -------------------------------------------------------------------------

    fun extract(
        archiveFile: File,
        destDir: File,
        onlyEntries: Set<String>? = null,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): Int {
        val scratch = destDir.parentFile?.takeIf { it.canWrite() } ?: destDir
        return withResolvedArchive(archiveFile, scratch, ctx, onProgress) { resolved, vs ->
            if (vs.isSplit && !vs.isComplete) {
                throw IllegalStateException("Missing split volume(s): ${vs.missingParts.joinToString(", ")}")
            }
            extractResolved(resolved, destDir, onlyEntries, password, ctx, onProgress)
        }
    }

    private fun extractResolved(
        archiveFile: File,
        destDir: File,
        onlyEntries: Set<String>?,
        password: String,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)?
    ): Int {
        destDir.mkdirs()
        val fmt = detectFormat(archiveFile).format
        val filterSet = onlyEntries?.map { it.trimEnd('/') }?.toSet()
        var extractedCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        fun matchesFilter(name: String): Boolean {
            if (filterSet == null) return true
            val clean = name.trimEnd('/')
            return filterSet.any { clean == it || clean.startsWith("$it/") }
        }

        fun copyGuarded(input: InputStream, out: OutputStream, label: String) {
            while (true) {
                ctx.ensureActive()
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                if (totalBytes > MAX_EXTRACT_BYTES) {
                    throw SecurityException("Extraction aborted: archive exceeds 20 GB safety limit.")
                }
                out.write(buffer, 0, read)
                onProgress?.invoke(label, read.toLong(), 0)
            }
        }

        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                val z4j = if (password.isNotEmpty()) Zip4jFile(archiveFile, password.toCharArray()) else Zip4jFile(archiveFile)
                for (h in z4j.fileHeaders) {
                    ctx.ensureActive()
                    if (!matchesFilter(h.fileName)) continue
                    if (++extractedCount > MAX_ENTRIES_EXTRACT) {
                        throw SecurityException("Extraction aborted: too many archive entries.")
                    }
                    val target = resolveSafeChild(destDir, h.fileName)
                    if (h.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        onProgress?.invoke(target.name, 0L, 0)
                        z4j.getInputStream(h).use { input ->
                            BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                copyGuarded(input, out, target.name)
                            }
                        }
                        onProgress?.invoke(target.name, 0L, 1)
                    }
                }
            }
            ArchiveFormat.SEVEN_Z -> {
                val builder = SevenZFile.builder().setFile(archiveFile)
                if (password.isNotEmpty()) builder.setPassword(password.toCharArray())
                builder.get().use { sz ->
                    var e = sz.nextEntry
                    while (e != null) {
                        ctx.ensureActive()
                        if (matchesFilter(e.name)) {
                            if (++extractedCount > MAX_ENTRIES_EXTRACT) {
                                throw SecurityException("Extraction aborted: too many archive entries.")
                            }
                            val target = resolveSafeChild(destDir, e.name)
                            if (e.isDirectory) {
                                target.mkdirs()
                            } else {
                                target.parentFile?.mkdirs()
                                onProgress?.invoke(target.name, 0L, 0)
                                BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                    while (true) {
                                        ctx.ensureActive()
                                        val read = sz.read(buffer, 0, buffer.size)
                                        if (read <= 0) break
                                        totalBytes += read
                                        if (totalBytes > MAX_EXTRACT_BYTES) {
                                            throw SecurityException("Extraction aborted: archive exceeds 20 GB safety limit.")
                                        }
                                        out.write(buffer, 0, read)
                                        onProgress?.invoke(target.name, read.toLong(), 0)
                                    }
                                }
                                onProgress?.invoke(target.name, 0L, 1)
                            }
                        }
                        e = sz.nextEntry
                    }
                }
            }
            ArchiveFormat.RAR -> {
                val rar = if (password.isNotEmpty()) RarArchive(archiveFile, password) else RarArchive(archiveFile)
                rar.use { r ->
                    for (h in r.fileHeaders) {
                        ctx.ensureActive()
                        val entryName = h.fileName.replace('\\', '/')
                        if (!matchesFilter(entryName)) continue
                        if (++extractedCount > MAX_ENTRIES_EXTRACT) {
                            throw SecurityException("Extraction aborted: too many archive entries.")
                        }
                        val target = resolveSafeChild(destDir, entryName)
                        if (h.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            onProgress?.invoke(target.name, 0L, 0)
                            BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                r.extractFile(h, out)
                            }
                            totalBytes += target.length()
                            if (totalBytes > MAX_EXTRACT_BYTES) {
                                throw SecurityException("Extraction aborted: archive exceeds 20 GB safety limit.")
                            }
                            onProgress?.invoke(target.name, target.length(), 1)
                        }
                    }
                }
            }
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA, ArchiveFormat.TAR_Z,
            ArchiveFormat.TAR_LZ4, ArchiveFormat.TAR_SNAPPY -> {
                openDecompressedStream(FileInputStream(archiveFile), fmt).use { decomp ->
                    TarArchiveInputStream(decomp).use { tis ->
                        var e = tis.nextEntry
                        while (e != null) {
                            ctx.ensureActive()
                            if (matchesFilter(e.name)) {
                                if (++extractedCount > MAX_ENTRIES_EXTRACT) {
                                    throw SecurityException("Extraction aborted: too many archive entries.")
                                }
                                val target = resolveSafeChild(destDir, e.name)
                                if (e.isDirectory) {
                                    target.mkdirs()
                                } else if (!e.isSymbolicLink && !e.isLink) {
                                    target.parentFile?.mkdirs()
                                    onProgress?.invoke(target.name, 0L, 0)
                                    BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                        copyGuarded(tis, out, target.name)
                                    }
                                    onProgress?.invoke(target.name, 0L, 1)
                                }
                            }
                            e = tis.nextEntry
                        }
                    }
                }
            }
            ArchiveFormat.AR, ArchiveFormat.DEB -> {
                ArArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile), BUFFER_SIZE)).use { ais ->
                    var e = ais.nextEntry
                    while (e != null) {
                        ctx.ensureActive()
                        if (matchesFilter(e.name)) {
                            extractedCount++
                            val target = resolveSafeChild(destDir, e.name)
                            target.parentFile?.mkdirs()
                            onProgress?.invoke(target.name, 0L, 0)
                            BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                copyGuarded(ais, out, target.name)
                            }
                            onProgress?.invoke(target.name, 0L, 1)
                        }
                        e = ais.nextEntry
                    }
                }
            }
            ArchiveFormat.CPIO -> {
                CpioArchiveInputStream(BufferedInputStream(FileInputStream(archiveFile), BUFFER_SIZE)).use { cis ->
                    var e = cis.nextEntry
                    while (e != null) {
                        ctx.ensureActive()
                        if (matchesFilter(e.name)) {
                            extractedCount++
                            val target = resolveSafeChild(destDir, e.name)
                            if (e.isDirectory) target.mkdirs()
                            else {
                                target.parentFile?.mkdirs()
                                onProgress?.invoke(target.name, 0L, 0)
                                BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                                    copyGuarded(cis, out, target.name)
                                }
                                onProgress?.invoke(target.name, 0L, 1)
                            }
                        }
                        e = cis.nextEntry
                    }
                }
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA,
            ArchiveFormat.BROTLI, ArchiveFormat.Z_UNIX, ArchiveFormat.LZ4_FRAMED, ArchiveFormat.SNAPPY_FRAMED -> {
                val outName = singleStreamInnerName(archiveFile)
                val target = resolveSafeChild(destDir, outName)
                target.parentFile?.mkdirs()
                onProgress?.invoke(target.name, 0L, 0)
                openDecompressedStream(FileInputStream(archiveFile), fmt).use { input ->
                    BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { out ->
                        copyGuarded(input, out, target.name)
                    }
                }
                extractedCount = 1
                onProgress?.invoke(target.name, 0L, 1)
            }
            ArchiveFormat.ISO -> {
                extractedCount = DiscImageEngine.extractIso(archiveFile, destDir, onlyEntries, ctx, onProgress)
            }
            ArchiveFormat.IMG -> {
                extractedCount = DiscImageEngine.extractImg(archiveFile, destDir, onlyEntries, ctx, onProgress)
            }
            ArchiveFormat.UNKNOWN -> throw IllegalArgumentException("Unsupported or corrupted archive format.")
        }
        return extractedCount
    }

    // -------------------------------------------------------------------------
    // CREATE (Archival Only, Compression Only, Archival + Compression)
    // -------------------------------------------------------------------------

    fun createArchive(
        sources: List<File>,
        outputFile: File,
        options: ArchiveCreateOptions,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): File {
        require(sources.isNotEmpty()) { "No files selected to archive." }
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val effectiveFormat = if (
            options.format.category == ArchiveCategory.COMPRESSION_ONLY &&
            (sources.isEmpty() || sources.size > 1 || sources.first().isDirectory)
        ) {
            when (options.format) {
                ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                ArchiveFormat.XZ -> ArchiveFormat.TAR_XZ
                ArchiveFormat.LZMA -> ArchiveFormat.TAR_LZMA
                else -> ArchiveFormat.TAR_GZ
            }
        } else {
            options.format
        }

        val buffer = ByteArray(BUFFER_SIZE)
        fun copyFileProgress(src: File, out: OutputStream) {
            FileInputStream(src).use { inp ->
                while (true) {
                    ctx.ensureActive()
                    val n = inp.read(buffer)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                    onProgress?.invoke(src.name, n.toLong(), 0)
                }
            }
        }

        when (effectiveFormat) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE -> {
                val params = buildZipParameters(options, effectiveFormat == ArchiveFormat.ZIP_STORE)
                val z4j = if (options.password.isNotEmpty() && options.encryptionMode != ZipEncryptionMode.NONE) {
                    Zip4jFile(outputFile, options.password.toCharArray())
                } else {
                    Zip4jFile(outputFile)
                }
                val splitBytes = options.effectiveSplitBytes
                val useNativeZipSplit = splitBytes >= 65536L && !options.useGenericNumericSplit
                if (useNativeZipSplit) {
                    val hasDir = sources.any { it.isDirectory }
                    if (sources.size == 1 && hasDir) {
                        z4j.createSplitZipFileFromFolder(sources.first(), params, true, splitBytes)
                        sources.first().walkTopDown().filter { it.isFile }.forEach { f ->
                            onProgress?.invoke(f.name, f.length(), 1)
                        }
                    } else if (hasDir) {
                        val stage = File(outputFile.parentFile, ".pv_split_stage_${System.currentTimeMillis()}").apply { mkdirs() }
                        try {
                            sources.forEach { src ->
                                val dst = File(stage, src.name)
                                if (src.isDirectory) src.copyRecursively(dst, overwrite = true)
                                else src.copyTo(dst, overwrite = true)
                            }
                            params.isIncludeRootFolder = false
                            z4j.createSplitZipFileFromFolder(stage, params, true, splitBytes)
                            stage.walkTopDown().filter { it.isFile }.forEach { f ->
                                onProgress?.invoke(f.name, f.length(), 1)
                            }
                        } finally {
                            stage.deleteRecursively()
                        }
                    } else {
                        z4j.createSplitZipFile(sources, params, true, splitBytes)
                        sources.forEach { onProgress?.invoke(it.name, it.length(), 1) }
                    }
                } else if (sources.isEmpty()) {
                    // Write valid empty ZIP central directory header
                    java.util.zip.ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile), BUFFER_SIZE)).use {
                        // empty valid ZIP archive
                    }
                } else {
                    for (src in sources) {
                        ctx.ensureActive()
                        if (src.isDirectory) {
                            z4j.addFolder(src, params)
                            var cnt = 0
                            src.walkTopDown().filter { it.isFile }.forEach { f ->
                                cnt++
                                onProgress?.invoke(f.name, f.length(), 1)
                            }
                            if (cnt == 0) onProgress?.invoke(src.name, 0L, 1)
                        } else {
                            onProgress?.invoke(src.name, 0L, 0)
                            z4j.addFile(src, params)
                            onProgress?.invoke(src.name, src.length(), 1)
                        }
                    }
                }
            }
            ArchiveFormat.SEVEN_Z -> {
                SevenZOutputFile(outputFile).use { szOut ->
                    szOut.setContentCompression(
                        if (options.level == ArchiveCompressionLevel.STORE) SevenZMethod.COPY else SevenZMethod.LZMA2
                    )
                    fun addTo7z(f: File, entryName: String) {
                        ctx.ensureActive()
                        val entry = szOut.createArchiveEntry(f, entryName)
                        szOut.putArchiveEntry(entry)
                        if (f.isFile) {
                            onProgress?.invoke(f.name, 0L, 0)
                            FileInputStream(f).use { inp ->
                                while (true) {
                                    ctx.ensureActive()
                                    val n = inp.read(buffer)
                                    if (n <= 0) break
                                    szOut.write(buffer, 0, n)
                                    onProgress?.invoke(f.name, n.toLong(), 0)
                                }
                            }
                            onProgress?.invoke(f.name, 0L, 1)
                        }
                        szOut.closeArchiveEntry()
                        if (f.isDirectory) {
                            f.listFiles()?.forEach { child -> addTo7z(child, "$entryName/${child.name}") }
                        }
                    }
                    for (src in sources) addTo7z(src, src.name)
                    szOut.finish()
                }
            }
            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ, ArchiveFormat.TAR_BZ2,
            ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA -> {
                openCompressedOutput(FileOutputStream(outputFile), effectiveFormat, options.level).use { rawOut ->
                    TarArchiveOutputStream(rawOut).use { tos ->
                        tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        tos.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                        fun addTar(f: File, entryName: String) {
                            ctx.ensureActive()
                            val cleanName = if (f.isDirectory && !entryName.endsWith("/")) "$entryName/" else entryName
                            val entry = TarArchiveEntry(f, cleanName)
                            tos.putArchiveEntry(entry)
                            if (f.isFile) {
                                onProgress?.invoke(f.name, 0L, 0)
                                copyFileProgress(f, tos)
                                onProgress?.invoke(f.name, 0L, 1)
                            }
                            tos.closeArchiveEntry()
                            if (f.isDirectory) {
                                f.listFiles()?.forEach { child -> addTar(child, "$cleanName${child.name}") }
                            }
                        }
                        for (src in sources) addTar(src, src.name)
                        tos.finish()
                    }
                }
            }
            ArchiveFormat.CPIO -> {
                BufferedOutputStream(FileOutputStream(outputFile), BUFFER_SIZE).use { bos ->
                    CpioArchiveOutputStream(bos).use { cos ->
                        fun addCpio(f: File, entryName: String) {
                            ctx.ensureActive()
                            val entry = CpioArchiveEntry(f, entryName)
                            cos.putArchiveEntry(entry)
                            if (f.isFile) {
                                onProgress?.invoke(f.name, 0L, 0)
                                copyFileProgress(f, cos)
                                onProgress?.invoke(f.name, 0L, 1)
                            }
                            cos.closeArchiveEntry()
                            if (f.isDirectory) {
                                f.listFiles()?.forEach { child -> addCpio(child, "$entryName/${child.name}") }
                            }
                        }
                        for (src in sources) addCpio(src, src.name)
                        cos.finish()
                    }
                }
            }
            ArchiveFormat.ISO -> {
                DiscImageEngine.createIso9660(
                    sources = sources,
                    outputFile = outputFile,
                    volumeLabel = options.archiveName.substringBeforeLast('.').ifBlank { "PANEVAULT" },
                    ctx = ctx,
                    onProgress = onProgress
                )
            }
            ArchiveFormat.AR -> {
                BufferedOutputStream(FileOutputStream(outputFile), BUFFER_SIZE).use { bos ->
                    ArArchiveOutputStream(bos).use { aos ->
                        aos.setLongFileMode(ArArchiveOutputStream.LONGFILE_BSD)
                        val flat = mutableListOf<File>()
                        sources.forEach { collectFilesFlat(it, flat) }
                        for (f in flat) {
                            ctx.ensureActive()
                            val entry = ArArchiveEntry(f, f.name)
                            aos.putArchiveEntry(entry)
                            onProgress?.invoke(f.name, 0L, 0)
                            copyFileProgress(f, aos)
                            onProgress?.invoke(f.name, 0L, 1)
                            aos.closeArchiveEntry()
                        }
                        aos.finish()
                    }
                }
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA -> {
                val singleFile = sources.first()
                onProgress?.invoke(singleFile.name, 0L, 0)
                openCompressedOutput(FileOutputStream(outputFile), effectiveFormat, options.level).use { out ->
                    copyFileProgress(singleFile, out)
                }
                onProgress?.invoke(singleFile.name, 0L, 1)
            }
            else -> throw IllegalArgumentException("Format ${effectiveFormat.displayName} does not support creation.")
        }

        val splitBytes = options.effectiveSplitBytes
        val alreadyNativeZipSplit = (effectiveFormat == ArchiveFormat.ZIP || effectiveFormat == ArchiveFormat.ZIP_STORE) &&
            splitBytes >= 65536L && !options.useGenericNumericSplit

        if (splitBytes >= 65536L && !alreadyNativeZipSplit && outputFile.exists() && outputFile.length() > splitBytes) {
            val parts = SplitArchiveHelper.splitFileIntoParts(
                sourceArchive = outputFile,
                partSizeBytes = splitBytes,
                deleteOriginal = true,
                ctx = ctx,
                onProgress = onProgress
            )
            if (options.generateChecksumSidecar && parts.isNotEmpty()) {
                writeSha256Sidecar(parts.first())
            }
            return parts.first()
        }

        if (options.generateChecksumSidecar && outputFile.exists()) {
            writeSha256Sidecar(outputFile)
        }
        return outputFile
    }

    private fun openCompressedOutput(
        raw: OutputStream,
        format: ArchiveFormat,
        level: ArchiveCompressionLevel
    ): OutputStream {
        val bos = BufferedOutputStream(raw, BUFFER_SIZE)
        return when (format) {
            ArchiveFormat.GZIP, ArchiveFormat.TAR_GZ -> {
                val params = GzipParameters().apply { compressionLevel = level.zipLevel.coerceIn(0, 9) }
                GzipCompressorOutputStream(bos, params)
            }
            ArchiveFormat.BZIP2, ArchiveFormat.TAR_BZ2 -> BZip2CompressorOutputStream(bos, level.bz2BlockSize.coerceIn(1, 9))
            ArchiveFormat.XZ, ArchiveFormat.TAR_XZ -> XZCompressorOutputStream(bos, level.xzPreset.coerceIn(0, 9))
            ArchiveFormat.LZMA, ArchiveFormat.TAR_LZMA -> LZMACompressorOutputStream(bos)
            else -> bos
        }
    }

    private fun buildZipParameters(options: ArchiveCreateOptions, forceStore: Boolean): ZipParameters {
        val p = ZipParameters()
        if (forceStore || options.level == ArchiveCompressionLevel.STORE) {
            p.compressionMethod = CompressionMethod.STORE
            p.compressionLevel = CompressionLevel.NO_COMPRESSION
        } else {
            p.compressionMethod = CompressionMethod.DEFLATE
            p.compressionLevel = when (options.level) {
                ArchiveCompressionLevel.FAST -> CompressionLevel.FASTEST
                ArchiveCompressionLevel.BALANCED -> CompressionLevel.NORMAL
                ArchiveCompressionLevel.MAXIMUM -> CompressionLevel.MAXIMUM
                ArchiveCompressionLevel.ULTRA -> CompressionLevel.ULTRA
                else -> CompressionLevel.NORMAL
            }
        }
        if (options.password.isNotEmpty() && options.encryptionMode != ZipEncryptionMode.NONE) {
            p.isEncryptFiles = true
            when (options.encryptionMode) {
                ZipEncryptionMode.AES_256 -> {
                    p.encryptionMethod = EncryptionMethod.AES
                    p.aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
                ZipEncryptionMode.ZIP_CRYPTO -> p.encryptionMethod = EncryptionMethod.ZIP_STANDARD
                ZipEncryptionMode.NONE -> Unit
            }
        }
        return p
    }

    private fun collectFilesFlat(src: File, out: MutableList<File>) {
        if (src.isDirectory) {
            src.listFiles()?.forEach { collectFilesFlat(it, out) }
        } else if (src.isFile) {
            out.add(src)
        }
    }

    private fun writeSha256Sidecar(archive: File) {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER_SIZE)
        FileInputStream(archive).use { inp ->
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        File(archive.parentFile, "${archive.name}.sha256").writeText("$hex  ${archive.name}\n")
    }

    // -------------------------------------------------------------------------
    // EDIT (Add, Delete, Rename, Create Folder, Convert)
    // -------------------------------------------------------------------------

    fun addFilesToArchive(
        archiveFile: File,
        sources: List<File>,
        targetSubFolder: String = "",
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ) {
        val fmt = detectFormat(archiveFile).format
        val prefix = sanitizeEntryName(targetSubFolder).let { if (it.isEmpty()) "" else "$it/" }
        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                val z4j = if (password.isNotEmpty()) Zip4jFile(archiveFile, password.toCharArray()) else Zip4jFile(archiveFile)
                val params = ZipParameters().apply {
                    compressionMethod = if (fmt == ArchiveFormat.ZIP_STORE) CompressionMethod.STORE else CompressionMethod.DEFLATE
                    if (password.isNotEmpty() && z4j.isEncrypted) {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }
                for (src in sources) {
                    ctx.ensureActive()
                    if (src.isDirectory) {
                        val baseParent = src.parentFile ?: src
                        val rootRel = src.relativeTo(baseParent).path.replace('\\', '/').trim('/')
                        val dirParams = ZipParameters(params).apply { fileNameInZip = "$prefix$rootRel/" }
                        z4j.addStream(ByteArrayInputStream(ByteArray(0)), dirParams)
                        src.walkTopDown().forEach { entry ->
                            ctx.ensureActive()
                            if (entry == src) return@forEach
                            val rel = entry.relativeTo(baseParent).path.replace('\\', '/').trim('/')
                            if (entry.isDirectory) {
                                val subParams = ZipParameters(params).apply { fileNameInZip = "$prefix$rel/" }
                                z4j.addStream(ByteArrayInputStream(ByteArray(0)), subParams)
                            } else {
                                params.fileNameInZip = "$prefix$rel"
                                z4j.addFile(entry, params)
                                onProgress?.invoke(entry.name, entry.length(), 1)
                            }
                        }
                    } else {
                        params.fileNameInZip = "$prefix${src.name}"
                        z4j.addFile(src, params)
                        onProgress?.invoke(src.name, src.length(), 1)
                    }
                }
            }
            ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA,
            ArchiveFormat.AR, ArchiveFormat.CPIO, ArchiveFormat.ISO -> {
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = fmt,
                    password = password,
                    addFiles = sources.map { it to prefix },
                    deleteNames = emptySet(),
                    renameMap = emptyMap(),
                    newFolders = emptyList(),
                    ctx = ctx,
                    onProgress = onProgress
                )
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA -> {
                val targetFormat = when (fmt) {
                    ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                    ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                    ArchiveFormat.XZ -> ArchiveFormat.TAR_XZ
                    ArchiveFormat.LZMA -> ArchiveFormat.TAR_LZMA
                    else -> ArchiveFormat.TAR_GZ
                }
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = targetFormat,
                    password = password,
                    addFiles = sources.map { it to prefix },
                    deleteNames = emptySet(),
                    renameMap = emptyMap(),
                    newFolders = emptyList(),
                    ctx = ctx,
                    onProgress = onProgress
                )
            }
            else -> throw IllegalArgumentException("${fmt.displayName} is read-only. Convert it to ZIP, 7Z, ISO, or TAR to edit.")
        }
    }

    fun deleteEntries(
        archiveFile: File,
        entryNames: Set<String>,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext
    ) {
        val fmt = detectFormat(archiveFile).format
        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                val z4j = if (password.isNotEmpty()) Zip4jFile(archiveFile, password.toCharArray()) else Zip4jFile(archiveFile)
                for (name in entryNames) {
                    ctx.ensureActive()
                    val clean = name.trimEnd('/')
                    val matchingHeaders = z4j.fileHeaders.filter { hdr ->
                        val hClean = hdr.fileName.replace('\\', '/').trimEnd('/')
                        hClean == clean || hClean.startsWith("$clean/")
                    }
                    if (matchingHeaders.isNotEmpty()) {
                        matchingHeaders.sortedByDescending { it.fileName.length }.forEach { hdr ->
                            runCatching { z4j.removeFile(hdr) }
                        }
                    } else {
                        runCatching { z4j.removeFile(name) }
                    }
                }
            }
            ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA,
            ArchiveFormat.AR, ArchiveFormat.CPIO, ArchiveFormat.ISO -> {
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = fmt,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = entryNames,
                    renameMap = emptyMap(),
                    newFolders = emptyList(),
                    ctx = ctx
                )
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA -> {
                val targetFormat = when (fmt) {
                    ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                    ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                    ArchiveFormat.XZ -> ArchiveFormat.TAR_XZ
                    ArchiveFormat.LZMA -> ArchiveFormat.TAR_LZMA
                    else -> ArchiveFormat.TAR_GZ
                }
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = targetFormat,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = entryNames,
                    renameMap = emptyMap(),
                    newFolders = emptyList(),
                    ctx = ctx
                )
            }
            else -> throw IllegalArgumentException("${fmt.displayName} is read-only. Convert it to ZIP, 7Z, ISO, or TAR to edit.")
        }
    }

    fun renameEntry(
        archiveFile: File,
        oldName: String,
        newName: String,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext
    ) {
        val fmt = detectFormat(archiveFile).format
        val cleanNew = sanitizeEntryName(newName)
        require(cleanNew.isNotBlank()) { "New entry name cannot be empty." }
        val finalNew = if (oldName.endsWith("/") && !cleanNew.endsWith("/")) "$cleanNew/" else cleanNew
        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                val z4j = if (password.isNotEmpty()) Zip4jFile(archiveFile, password.toCharArray()) else Zip4jFile(archiveFile)
                val cleanOld = oldName.trimEnd('/')
                val header = z4j.getFileHeader(oldName)
                    ?: z4j.getFileHeader("$cleanOld/")
                    ?: z4j.fileHeaders.firstOrNull { it.fileName.replace('\\', '/').trimEnd('/') == cleanOld }
                    ?: error("Entry not found: $oldName")
                z4j.renameFile(header, finalNew)
            }
            ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA,
            ArchiveFormat.AR, ArchiveFormat.CPIO, ArchiveFormat.ISO -> {
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = fmt,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = emptySet(),
                    renameMap = mapOf(oldName to finalNew),
                    newFolders = emptyList(),
                    ctx = ctx
                )
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA -> {
                val targetFormat = when (fmt) {
                    ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                    ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                    ArchiveFormat.XZ -> ArchiveFormat.TAR_XZ
                    ArchiveFormat.LZMA -> ArchiveFormat.TAR_LZMA
                    else -> ArchiveFormat.TAR_GZ
                }
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = targetFormat,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = emptySet(),
                    renameMap = mapOf(oldName to finalNew),
                    newFolders = emptyList(),
                    ctx = ctx
                )
            }
            else -> throw IllegalArgumentException("${fmt.displayName} is read-only. Convert it to ZIP, 7Z, ISO, or TAR to edit.")
        }
    }

    fun createFolderInArchive(
        archiveFile: File,
        folderPath: String,
        password: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext
    ) {
        val fmt = detectFormat(archiveFile).format
        val clean = sanitizeEntryName(folderPath)
        require(clean.isNotBlank()) { "Folder name cannot be empty." }
        val dirEntry = if (clean.endsWith("/")) clean else "$clean/"
        when (fmt) {
            ArchiveFormat.ZIP, ArchiveFormat.ZIP_STORE, ArchiveFormat.JAR -> {
                val z4j = if (password.isNotEmpty()) Zip4jFile(archiveFile, password.toCharArray()) else Zip4jFile(archiveFile)
                val params = ZipParameters().apply { fileNameInZip = dirEntry }
                z4j.addStream(ByteArrayInputStream(ByteArray(0)), params)
            }
            ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ,
            ArchiveFormat.TAR_BZ2, ArchiveFormat.TAR_XZ, ArchiveFormat.TAR_LZMA,
            ArchiveFormat.CPIO, ArchiveFormat.ISO -> {
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = fmt,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = emptySet(),
                    renameMap = emptyMap(),
                    newFolders = listOf(dirEntry),
                    ctx = ctx
                )
            }
            ArchiveFormat.GZIP, ArchiveFormat.BZIP2, ArchiveFormat.XZ, ArchiveFormat.LZMA -> {
                val targetFormat = when (fmt) {
                    ArchiveFormat.GZIP -> ArchiveFormat.TAR_GZ
                    ArchiveFormat.BZIP2 -> ArchiveFormat.TAR_BZ2
                    ArchiveFormat.XZ -> ArchiveFormat.TAR_XZ
                    ArchiveFormat.LZMA -> ArchiveFormat.TAR_LZMA
                    else -> ArchiveFormat.TAR_GZ
                }
                rebuildArchiveWithMutation(
                    archiveFile = archiveFile,
                    format = targetFormat,
                    password = password,
                    addFiles = emptyList(),
                    deleteNames = emptySet(),
                    renameMap = emptyMap(),
                    newFolders = listOf(dirEntry),
                    ctx = ctx
                )
            }
            else -> throw IllegalArgumentException("${fmt.displayName} does not support folders.")
        }
    }

    fun convertArchive(
        sourceFile: File,
        destFile: File,
        options: ArchiveCreateOptions,
        sourcePassword: String = "",
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): File {
        val scratchDir = File(destFile.parentFile ?: sourceFile.parentFile, ".pv_conv_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            extract(sourceFile, scratchDir, null, sourcePassword, ctx, onProgress)
            val children = scratchDir.listFiles()?.toList().orEmpty()
            if (children.isEmpty()) error("Source archive contained no extractable files.")
            return createArchive(children, destFile, options, ctx, onProgress)
        } finally {
            scratchDir.deleteRecursively()
        }
    }

    private fun rebuildArchiveWithMutation(
        archiveFile: File,
        format: ArchiveFormat,
        password: String,
        addFiles: List<Pair<File, String>>,
        deleteNames: Set<String>,
        renameMap: Map<String, String>,
        newFolders: List<String>,
        ctx: CoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ) {
        val parent = archiveFile.parentFile ?: error("Parent folder unavailable")
        val workDir = File(parent, ".pv_edit_${System.currentTimeMillis()}").apply { mkdirs() }
        val tmpOut = File(parent, ".pv_out_${System.currentTimeMillis()}.${format.extension}")
        try {
            if (archiveFile.exists() && archiveFile.length() > 0L) {
                runCatching { extract(archiveFile, workDir, null, password, ctx, onProgress) }
            }
            // Apply deletes
            for (del in deleteNames) {
                val target = resolveSafeChild(workDir, del)
                if (target.exists()) target.deleteRecursively()
            }
            // Apply renames
            for ((oldN, newN) in renameMap) {
                val src = resolveSafeChild(workDir, oldN)
                val dst = resolveSafeChild(workDir, newN)
                if (src.exists()) {
                    dst.parentFile?.mkdirs()
                    src.renameTo(dst)
                }
            }
            // Apply new folders
            for (folder in newFolders) {
                resolveSafeChild(workDir, folder).mkdirs()
            }
            // Copy newly added files into workDir
            for ((srcFile, prefix) in addFiles) {
                val destRoot = if (prefix.isEmpty()) workDir else resolveSafeChild(workDir, prefix).apply { mkdirs() }
                if (srcFile.isDirectory) {
                    srcFile.copyRecursively(File(destRoot, srcFile.name), overwrite = true)
                } else {
                    srcFile.copyTo(File(destRoot, srcFile.name), overwrite = true)
                }
            }
            val topLevel = workDir.listFiles()?.toList().orEmpty()
            if (topLevel.isEmpty() && format == ArchiveFormat.ISO) {
                val emptyKeep = File(workDir, ".empty")
                emptyKeep.createNewFile()
            }
            createArchive(
                sources = workDir.listFiles()?.toList().orEmpty(),
                outputFile = tmpOut,
                options = ArchiveCreateOptions(
                    archiveName = archiveFile.name,
                    format = format,
                    level = ArchiveCompressionLevel.BALANCED,
                    password = password,
                    encryptionMode = if (password.isNotEmpty() && format == ArchiveFormat.ZIP) ZipEncryptionMode.AES_256 else ZipEncryptionMode.NONE
                ),
                ctx = ctx,
                onProgress = onProgress
            )
            // Atomic swap
            if (!tmpOut.renameTo(archiveFile)) {
                tmpOut.copyTo(archiveFile, overwrite = true)
                tmpOut.delete()
            }
        } catch (e: CancellationException) {
            tmpOut.delete()
            throw e
        } finally {
            workDir.deleteRecursively()
            if (tmpOut.exists()) tmpOut.delete()
        }
    }
}
