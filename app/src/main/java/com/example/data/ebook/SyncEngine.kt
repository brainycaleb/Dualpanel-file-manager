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

            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val safeName = entry.name.substringAfterLast('/').replace("..", "")
                    if (!entry.isDirectory && safeName in allowedNames) {
                        val bytes = zis.readBytes()
                        if (bytes.size <= 25_000_000) extracted[safeName] = bytes
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extracted.isEmpty()) error("Not a valid PaneVault Books backup ZIP.")

            // Verify SHA-256 checksums if manifest present
            extracted["manifest.json"]?.let { mBytes ->
                val manifest = JSONObject(String(mBytes, Charsets.UTF_8))
                val checks = manifest.optJSONObject("checksums")
                checks?.keys()?.forEach { key ->
                    val expected = checks.optString(key)
                    val data = extracted[key]
                    if (data != null && expected.isNotBlank() && sha256Hex(data) != expected) {
                        error("Integrity check failed for $key.")
                    }
                }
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

    fun listLocalBackups(): List<File> {
        val dir = defaultBackupDir()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) && it.name.contains("Books_Backup", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
