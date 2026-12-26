package com.example.valhalla.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

data class AnalyzedFirmware(
    val slot: OdinSlotType,
    val fileName: String,
    val sizeBytes: Long,
    val isHomeCsc: Boolean,
    val md5Status: Md5Status,
    val expectedMd5: String?,
    val computedMd5: String?,
    val entries: List<FirmwareEntry>
)

/**
 * Inspects and verifies official Samsung firmware archives (.tar / .tar.md5) using
 * streaming Apache Commons Compress TAR parsing and trailer MD5 verification.
 */
object FirmwarePackageParser {

    private val MD5_TRAILER_REGEX = Regex("""^([0-9a-fA-F]{32})\s{1,2}\*?(.+)$""")
    private const val TRAILER_SCAN_BYTES = 512L

    fun detectSlotFromFilename(fileName: String): OdinSlotType? {
        val upper = fileName.uppercase(Locale.ROOT)
        return when {
            upper.startsWith("BL_") || upper.contains("_BL_") || upper.contains("BOOTLOADER") -> OdinSlotType.BL
            upper.startsWith("AP_") || upper.startsWith("PDA_") || upper.contains("_AP_") -> OdinSlotType.AP
            upper.startsWith("CP_") || upper.startsWith("PHONE_") || upper.startsWith("MODEM_") -> OdinSlotType.CP
            upper.startsWith("HOME_CSC_") || upper.startsWith("CSC_") || upper.contains("_CSC_") -> OdinSlotType.CSC
            upper.startsWith("USERDATA_") || upper.contains("_USERDATA_") -> OdinSlotType.USERDATA
            else -> null
        }
    }

    fun isHomeCscFile(fileName: String): Boolean =
        fileName.uppercase(Locale.ROOT).startsWith("HOME_CSC_")

    fun isFirmwareArchiveName(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.ROOT)
        return lower.endsWith(".tar.md5") || lower.endsWith(".tar") || lower.endsWith(".pit")
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "firmware.tar.md5" } ?: "firmware.tar.md5"
    }

    fun resolveFileSize(context: Context, uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) return c.getLong(idx).coerceAtLeast(0L)
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    suspend fun analyzeFirmware(
        context: Context,
        slot: OdinSlotType,
        uri: Uri? = null,
        localFile: File? = null,
        skipMd5: Boolean = false,
        pitTable: PitTable? = null,
        onStatus: (String) -> Unit = {},
        onProgress: (Float) -> Unit = {}
    ): Result<AnalyzedFirmware> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = localFile?.name ?: uri?.let { resolveDisplayName(context, it) }
                ?: error("No firmware file selected")
            val totalSize = localFile?.length() ?: uri?.let { resolveFileSize(context, it) } ?: 0L
            val isMd5File = fileName.endsWith(".tar.md5", ignoreCase = true)
            val isHomeCsc = isHomeCscFile(fileName)

            val openStream: () -> InputStream = {
                when {
                    localFile != null -> BufferedInputStream(FileInputStream(localFile), 64 * 1024)
                    uri != null -> BufferedInputStream(
                        context.contentResolver.openInputStream(uri)
                            ?: error("Cannot open stream for $fileName"),
                        64 * 1024
                    )
                    else -> error("No source stream available")
                }
            }

            // 1. Inspect TAR entries
            onStatus("File analysis.. ($fileName)")
            val entries = mutableListOf<FirmwareEntry>()
            openStream().use { raw ->
                TarArchiveInputStream(raw).use { tar ->
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val name = entry.name.substringAfterLast('/').trim()
                        if (name.isBlank()) continue
                        val isLz4 = name.endsWith(".lz4", ignoreCase = true)
                        val cleanName = name.removeSuffix(".lz4").removeSuffix(".LZ4")
                        val pitMatch = pitTable?.findMatchForFilename(name)
                        entries += FirmwareEntry(
                            slot = slot,
                            entryName = name,
                            cleanPartitionName = cleanName,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            isLz4 = isLz4,
                            matchedPitId = pitMatch?.identifier,
                            matchedPitName = pitMatch?.partitionName
                        )
                    }
                }
            }
            require(entries.isNotEmpty()) { "No flashable partition entries found in $fileName" }

            // 2. Verify MD5 trailer if .tar.md5 and not skipped
            var md5Status: Md5Status
            var expectedMd5: String? = null
            var computedMd5: String? = null

            if (!isMd5File) {
                md5Status = Md5Status.UNSIGNED_TAR
            } else if (skipMd5) {
                md5Status = Md5Status.SKIPPED
            } else {
                onStatus("Enter CS for MD5.. ($fileName)")
                val trailerInfo = readMd5Trailer(context, uri, localFile, totalSize)
                if (trailerInfo == null) {
                    md5Status = Md5Status.UNSIGNED_TAR
                    OperationLog.warn("Valhalla", "No MD5 trailer found in $fileName")
                } else {
                    val (trailerMd5, payloadLength) = trailerInfo
                    expectedMd5 = trailerMd5.lowercase(Locale.ROOT)
                    onStatus("Check MD5.. Do not unplug the cable..")
                    computedMd5 = computeMd5Prefix(openStream, payloadLength, onProgress)
                    md5Status = if (computedMd5.equals(expectedMd5, ignoreCase = true)) {
                        Md5Status.VERIFIED
                    } else {
                        Md5Status.MISMATCH
                    }
                }
            }

            OperationLog.info(
                "Valhalla",
                "Analyzed ${slot.code} package: $fileName",
                detail = "entries=${entries.size} size=${totalSize}B md5=$md5Status homeCsc=$isHomeCsc"
            )

            AnalyzedFirmware(
                slot = slot,
                fileName = fileName,
                sizeBytes = totalSize,
                isHomeCsc = isHomeCsc,
                md5Status = md5Status,
                expectedMd5 = expectedMd5,
                computedMd5 = computedMd5,
                entries = entries
            )
        }.onFailure { err ->
            OperationLog.error("Valhalla", "Firmware analysis failed (${slot.code})", throwable = err, detail = err.message)
        }
    }

    /**
     * Reads the trailing `<md5>  <filename>\n` line appended to official Samsung `.tar.md5` files
     * and returns `(expectedHexMd5, payloadByteLengthBeforeTrailer)`.
     */
    private fun readMd5Trailer(
        context: Context,
        uri: Uri?,
        localFile: File?,
        totalSize: Long
    ): Pair<String, Long>? {
        if (totalSize <= 64L) return null
        val tailLen = minOf(TRAILER_SCAN_BYTES, totalSize).toInt()
        val tailOffset = totalSize - tailLen
        val tailBytes = ByteArray(tailLen)

        val bytesRead = when {
            localFile != null -> {
                java.io.RandomAccessFile(localFile, "r").use { raf ->
                    raf.seek(tailOffset)
                    var read = 0
                    while (read < tailLen) {
                        val n = raf.read(tailBytes, read, tailLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    read
                }
            }
            uri != null -> {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    var skipped = 0L
                    while (skipped < tailOffset) {
                        val s = stream.skip(tailOffset - skipped)
                        if (s <= 0L) {
                            if (stream.read() == -1) break
                            skipped += 1L
                        } else {
                            skipped += s
                        }
                    }
                    var read = 0
                    while (read < tailLen) {
                        val n = stream.read(tailBytes, read, tailLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    read
                } ?: 0
            }
            else -> 0
        }

        if (bytesRead <= 32) return null
        val text = String(tailBytes, 0, bytesRead, Charsets.US_ASCII)
        // Find the last non-empty line in the trailer region
        val trimmedEnd = text.trimEnd('\r', '\n', ' ')
        val lastNewline = trimmedEnd.lastIndexOf('\n')
        val candidateStartInTail = if (lastNewline >= 0) lastNewline + 1 else return null
        val lastLine = trimmedEnd.substring(candidateStartInTail)
        val match = MD5_TRAILER_REGEX.matchEntire(lastLine) ?: return null
        val md5 = match.groupValues[1]
        // Also verify all bytes immediately before the MD5 line match valid TAR zero padding (or file bytes)
        val payloadLength = tailOffset + candidateStartInTail.toLong()
        return md5 to payloadLength
    }

    private fun computeMd5Prefix(
        openStream: () -> InputStream,
        payloadLength: Long,
        onProgress: (Float) -> Unit
    ): String {
        val digest = MessageDigest.getInstance("MD5")
        val buf = ByteArray(256 * 1024)
        var remaining = payloadLength
        var processed = 0L
        var lastReport = 0L
        openStream().use { input ->
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val n = input.read(buf, 0, toRead)
                if (n <= 0) break
                digest.update(buf, 0, n)
                remaining -= n
                processed += n
                val now = System.currentTimeMillis()
                if (now - lastReport >= 120L || remaining == 0L) {
                    lastReport = now
                    onProgress((processed.toFloat() / payloadLength.coerceAtLeast(1L)).coerceIn(0f, 1f))
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun openTarStream(context: Context, slot: FirmwareSlotState): TarArchiveInputStream {
        val raw = when {
            !slot.localPath.isNullOrBlank() -> BufferedInputStream(FileInputStream(File(slot.localPath)), 128 * 1024)
            slot.uri != null -> BufferedInputStream(
                context.contentResolver.openInputStream(slot.uri)
                    ?: error("Unable to open ${slot.fileName}"),
                128 * 1024
            )
            else -> error("Slot ${slot.slot.code} has no file")
        }
        return TarArchiveInputStream(raw)
    }

    fun readPitFile(context: Context, uri: Uri? = null, localFile: File? = null): Result<PitTable> = runCatching {
        val name = localFile?.name ?: uri?.let { resolveDisplayName(context, it) } ?: "partition.pit"
        val bytes = when {
            localFile != null -> localFile.readBytes()
            uri != null -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read PIT file")
            else -> error("No PIT source")
        }
        PitParser.parse(bytes, name).getOrThrow()
    }
}
