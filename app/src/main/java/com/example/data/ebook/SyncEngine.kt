package com.example.data.ebook

import android.content.Context
import android.os.Environment
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Synchronisation Engine:
 * Exports eBook settings, reading progress/states, library index, shelves,
 * highlights, bookmarks, and notes into a portable .pvbooks.zip archive with
 * SHA-256 manifest verification, and restores cleanly with Merge or Overwrite mode.
 */
class SyncEngine(
    private val context: Context,
    private val libraryEngine: LibraryEngine,
    private val readingEngine: ReadingEngine,
    private val annotationEngine: AnnotationEngine
) {

    fun defaultBackupDir(): File {
        val ext = Environment.getExternalStorageDirectory()
        val dir = if (ext != null && ext.exists()) File(ext, "DPF/Backups") else File(context.filesDir, "ebook_backups")
        dir.mkdirs()
        return dir
    }

    suspend fun createBackupZip(destDir: File = defaultBackupDir()): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            libraryEngine.ensureLoaded()
            readingEngine.ensureLoaded()
            annotationEngine.ensureLoaded()
            destDir.mkdirs()

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(destDir, "PaneVault_Books_Backup_$stamp.pvbooks.zip")

            val payloads = linkedMapOf(
                "settings.json" to readingEngine.exportSettingsJson().toByteArray(Charsets.UTF_8),
                "per_book_settings.json" to readingEngine.exportPerBookSettingsJson().toByteArray(Charsets.UTF_8),
                "reading_stats.json" to readingEngine.exportStatsJson().toByteArray(Charsets.UTF_8),
                "library.json" to libraryEngine.exportBooksJson().toByteArray(Charsets.UTF_8),
                "shelves.json" to libraryEngine.exportShelvesJson().toByteArray(Charsets.UTF_8),
                "reading_states.json" to readingEngine.exportStatesJson().toByteArray(Charsets.UTF_8),
                "annotations.json" to annotationEngine.exportAllJson().toByteArray(Charsets.UTF_8)
            )

            val checksums = JSONObject()
            payloads.forEach { (name, bytes) -> checksums.put(name, sha256Hex(bytes)) }

            val manifest = JSONObject().apply {
                put("schemaVersion", 2)
                put("exportedAtMillis", System.currentTimeMillis())
                put("appVersion", BuildConfig.VERSION_NAME)
                put("bookCount", libraryEngine.books.value.size)
                put("readingStateCount", readingEngine.readingStates.value.size)
                put("highlightCount", annotationEngine.highlights.value.size)
                put("bookmarkCount", annotationEngine.bookmarks.value.size)
                put("noteCount", annotationEngine.notes.value.size)
                put("checksums", checksums)
            }

            ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                payloads.forEach { (name, bytes) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
            outFile
        }
    }

    companion object {
        const val MAX_BACKUP_ENTRY_BYTES = 16L * 1024L * 1024L
        const val MAX_TOTAL_RESTORE_BYTES = 48L * 1024L * 1024L
        private const val SUPPORTED_MAX_SCHEMA_VERSION = 2
    }

    suspend fun restoreFromBackupZip(zipFile: File, merge: Boolean = true): Result<EbookRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            if (!zipFile.exists() || !zipFile.isFile) {
                error("Backup ZIP file not found.")
            }
            val extracted = HashMap<String, ByteArray>()
            val allowedNames = setOf(
                "manifest.json",
                "settings.json",
                "per_book_settings.json",
                "reading_stats.json",
                "library.json",
                "shelves.json",
                "reading_states.json",
                "annotations.json"
            )
            var totalDecompressedBytes = 0L

            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val rawName = entry.name
                    if (rawName.contains('\u0000') ||
                        rawName.replace('\\', '/').split('/').any { it == ".." } ||
                        rawName.startsWith("/") ||
                        rawName.startsWith("\\")
                    ) {
                        throw SecurityException("Blocked unsafe path in backup archive: $rawName")
                    }
                    if (!entry.isDirectory) {
                        val normalized = rawName.replace('\\', '/').trim('/')
                        if (normalized in allowedNames) {
                            if (extracted.containsKey(normalized)) {
                                error("Duplicate backup entry rejected: $normalized")
                            }
                            val maxForEntry = minOf(
                                MAX_BACKUP_ENTRY_BYTES,
                                (MAX_TOTAL_RESTORE_BYTES - totalDecompressedBytes).coerceAtLeast(0L)
                            )
                            val bytes = readBoundedEntry(zis, normalized, maxForEntry)
                            totalDecompressedBytes += bytes.size
                            extracted[normalized] = bytes
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extracted.isEmpty()) error("Not a valid PaneVault Books backup ZIP.")

            // Require and strictly verify SHA-256 checksums against manifest.json when present,
            // and require manifest.json whenever payload files exist.
            val mBytes = extracted["manifest.json"]
                ?: error("Backup archive is missing manifest.json integrity metadata.")
            val manifest = JSONObject(String(mBytes, Charsets.UTF_8))
            val schemaVersion = manifest.optInt("schemaVersion", 1)
            if (schemaVersion !in 1..SUPPORTED_MAX_SCHEMA_VERSION) {
                error("Unsupported backup manifest schemaVersion=$schemaVersion.")
            }
            val checks = manifest.optJSONObject("checksums")
                ?: error("Backup manifest is missing SHA-256 checksums.")
            val verifiedKeys = HashSet<String>()
            val checkKeys = checks.keys()
            while (checkKeys.hasNext()) {
                val key = checkKeys.next()
                val expectedHex = checks.optString(key).trim().lowercase(Locale.ROOT)
                require(expectedHex.length == 64 && expectedHex.all { it in '0'..'9' || it in 'a'..'f' }) {
                    "Malformed SHA-256 digest for $key in manifest.json."
                }
                val data = extracted[key]
                    ?: error("Backup archive is incomplete: missing $key listed in manifest.json.")
                val actualDigest = sha256Digest(data)
                val expectedDigest = hexToBytes(expectedHex)
                if (!MessageDigest.isEqual(actualDigest, expectedDigest)) {
                    throw SecurityException("Integrity check failed for $key.")
                }
                verifiedKeys.add(key)
            }
            val unverifiedPayloads = extracted.keys.filter { it != "manifest.json" && it !in verifiedKeys }
            if (unverifiedPayloads.isNotEmpty()) {
                throw SecurityException("Backup contains unverified payload entries: ${unverifiedPayloads.joinToString()}")
            }

            val books = extracted["library.json"]?.let {
                LibraryEngine.parseBooksJson(String(it, Charsets.UTF_8))
            }.orEmpty()
            val shelves = extracted["shelves.json"]?.let {
                LibraryEngine.parseShelvesJson(String(it, Charsets.UTF_8))
            }.orEmpty()
            val settings = extracted["settings.json"]?.let {
                ReadingEngine.parseSettingsJson(String(it, Charsets.UTF_8))
            }
            val states = extracted["reading_states.json"]?.let {
                ReadingEngine.parseStatesJson(String(it, Charsets.UTF_8))
            }.orEmpty()
            val perBookJson = extracted["per_book_settings.json"]?.let { String(it, Charsets.UTF_8) }
            val statsJson = extracted["reading_stats.json"]?.let { String(it, Charsets.UTF_8) }

            libraryEngine.replaceAllData(books, shelves, merge)
            readingEngine.replaceSettingsAndStates(settings, states, merge, perBookJson = perBookJson, statsJson = statsJson)
            extracted["annotations.json"]?.let {
                annotationEngine.replaceAllFromJson(String(it, Charsets.UTF_8), merge)
            }

            EbookRestoreSummary(
                booksRestored = books.size,
                readingStatesRestored = states.size,
                highlightsRestored = annotationEngine.highlights.value.size,
                bookmarksRestored = annotationEngine.bookmarks.value.size,
                notesRestored = annotationEngine.notes.value.size,
                settingsRestored = settings != null
            )
        }
    }

    private fun readBoundedEntry(zis: ZipInputStream, entryName: String, maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var readTotal = 0L
        while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            readTotal += n
            if (readTotal > maxBytes) {
                throw SecurityException(
                    "Backup restore aborted: entry '$entryName' exceeds bounded safety limit ($readTotal > $maxBytes bytes)."
                )
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    fun listLocalBackups(): List<File> {
        val dir = defaultBackupDir()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) && it.name.contains("Books_Backup", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    private fun sha256Digest(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun sha256Hex(bytes: ByteArray): String =
        sha256Digest(bytes).joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }
}
