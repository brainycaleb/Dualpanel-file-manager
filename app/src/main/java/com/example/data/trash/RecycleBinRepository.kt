package com.example.data.trash

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

@Immutable
data class RecycleBinItem(
    val id: String,
    val name: String,
    val originalPath: String,
    val storedName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val deletedAtMillis: Long
)

/**
 * Local Recycle Bin / Trash storing soft-deleted files and folders under app-private storage
 * with a JSON manifest for reliable restore (including conflict-safe renaming), permanent delete,
 * and empty trash operations.
 */
class RecycleBinRepository(private val rootDir: File) {

    constructor(context: Context) : this(File(context.filesDir, ".recycle_bin"))

    private val itemsDir: File get() = File(rootDir, "items")
    private val manifestFile: File get() = File(rootDir, "manifest.json")
    private val lock = Any()

    private fun ensureDirs() {
        if (!itemsDir.exists()) itemsDir.mkdirs()
    }

    suspend fun listItems(): List<RecycleBinItem> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            readManifestInternal()
                .sortedByDescending { it.deletedAtMillis }
        }
    }

    suspend fun totalSizeBytes(): Long = withContext(Dispatchers.IO) {
        synchronized(lock) {
            readManifestInternal().sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
    }

    suspend fun moveToTrash(source: File): Result<RecycleBinItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(source.exists()) { "Item does not exist: ${source.name}" }
            val srcCanon = runCatching { source.canonicalPath }.getOrDefault(source.absolutePath)
            val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
            require(srcCanon != rootCanon && !srcCanon.startsWith(rootCanon + File.separator)) {
                "Cannot move Recycle Bin storage into itself"
            }
            synchronized(lock) {
                ensureDirs()
                val id = UUID.randomUUID().toString()
                val safeName = source.name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "item" }
                val storedName = "${id}_$safeName"
                val dest = File(itemsDir, storedName)
                val size = computeSize(source)
                val isDir = source.isDirectory

                val moved = moveOrCopyDelete(source, dest)
                if (!moved) error("Could not move \"${source.name}\" to Recycle Bin")

                val entry = RecycleBinItem(
                    id = id,
                    name = source.name,
                    originalPath = source.absolutePath,
                    storedName = storedName,
                    isDirectory = isDir,
                    sizeBytes = size,
                    deletedAtMillis = System.currentTimeMillis()
                )
                val updated = readManifestInternal() + entry
                writeManifestInternal(updated)
                OperationLog.info("Trash", "Moved to Recycle Bin: ${source.name}", source.absolutePath)
                entry
            }
        }
    }

    suspend fun restoreItem(id: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            synchronized(lock) {
                val manifest = readManifestInternal()
                val item = manifest.firstOrNull { it.id == id }
                    ?: error("Item is no longer in Recycle Bin")
                val storedFile = resolveSafeStoredFile(item.storedName)
                    ?: error("Invalid Recycle Bin entry for \"${item.name}\"")
                if (!storedFile.exists()) {
                    writeManifestInternal(manifest.filterNot { it.id == id })
                    error("Stored payload missing for \"${item.name}\"")
                }

                val desiredDest = File(item.originalPath)
                desiredDest.parentFile?.let { parent ->
                    if (!parent.exists()) parent.mkdirs()
                }
                val finalDest = resolveUniqueDestination(desiredDest)

                val restored = moveOrCopyDelete(storedFile, finalDest)
                if (!restored) error("Failed to restore \"${item.name}\" to ${finalDest.parent}")

                writeManifestInternal(manifest.filterNot { it.id == id })
                OperationLog.info("Trash", "Restored: ${item.name}", finalDest.absolutePath)
                finalDest
            }
        }
    }

    suspend fun deletePermanently(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            synchronized(lock) {
                val manifest = readManifestInternal()
                val item = manifest.firstOrNull { it.id == id } ?: return@runCatching
                val storedFile = resolveSafeStoredFile(item.storedName)
                if (storedFile != null && storedFile.exists()) {
                    val deleted = if (storedFile.isDirectory) storedFile.deleteRecursively() else storedFile.delete()
                    if (!deleted) error("Could not permanently delete \"${item.name}\"")
                }
                writeManifestInternal(manifest.filterNot { it.id == id })
                OperationLog.info("Trash", "Permanently deleted: ${item.name}")
            }
        }
    }

    suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            synchronized(lock) {
                val manifest = readManifestInternal()
                var count = 0
                manifest.forEach { item ->
                    val storedFile = File(itemsDir, item.storedName)
                    if (!storedFile.exists()) {
                        count++
                    } else {
                        val ok = if (storedFile.isDirectory) storedFile.deleteRecursively() else storedFile.delete()
                        if (ok) count++
                    }
                }
                // Sweep any orphan files left in itemsDir
                itemsDir.listFiles()?.forEach { orphan ->
                    runCatching { if (orphan.isDirectory) orphan.deleteRecursively() else orphan.delete() }
                }
                writeManifestInternal(emptyList())
                OperationLog.info("Trash", "Emptied Recycle Bin ($count item(s))")
                count
            }
        }
    }

    private fun readManifestInternal(): List<RecycleBinItem> {
        if (!manifestFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(manifestFile.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val orig = o.optString("originalPath")
                    val stored = o.optString("storedName")
                    if (id.isBlank() || name.isBlank() || orig.isBlank() || stored.isBlank()) continue
                    add(
                        RecycleBinItem(
                            id = id,
                            name = name,
                            originalPath = orig,
                            storedName = stored,
                            isDirectory = o.optBoolean("isDirectory", false),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeManifestInternal(items: List<RecycleBinItem>) {
        ensureDirs()
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("originalPath", item.originalPath)
                    .put("storedName", item.storedName)
                    .put("isDirectory", item.isDirectory)
                    .put("sizeBytes", item.sizeBytes)
                    .put("deletedAtMillis", item.deletedAtMillis)
            )
        }
        val tmp = File(rootDir, "manifest.json.tmp")
        tmp.writeText(arr.toString(2), Charsets.UTF_8)
        if (!tmp.renameTo(manifestFile)) {
            manifestFile.writeText(arr.toString(2), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun resolveSafeStoredFile(storedName: String): File? {
        val baseCanon = runCatching { itemsDir.canonicalPath }.getOrNull() ?: return null
        val candidate = File(itemsDir, File(storedName).name)
        val candCanon = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        return if (candCanon.startsWith(baseCanon + File.separator)) candidate else null
    }

    private fun moveOrCopyDelete(src: File, dst: File): Boolean {
        if (src.renameTo(dst)) return true
        return runCatching {
            if (src.isDirectory) {
                val copied = src.copyRecursively(dst, overwrite = true)
                if (copied) src.deleteRecursively() else {
                    runCatching { dst.deleteRecursively() }
                    false
                }
            } else {
                src.copyTo(dst, overwrite = true)
                if (dst.length() == src.length()) src.delete() else {
                    runCatching { dst.delete() }
                    false
                }
            }
        }.getOrDefault(false)
    }

    private fun computeSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun resolveUniqueDestination(target: File): File {
        if (!target.exists()) return target
        val parent = target.parentFile ?: return target
        val name = target.name
        val dot = if (target.isFile) name.lastIndexOf('.') else -1
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (counter < 10_000) {
            val candidate = File(parent, "$base (restored $counter)$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
        return File(parent, "${base}_${System.currentTimeMillis()}$ext")
    }
}
