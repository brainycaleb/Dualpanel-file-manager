package com.example.data.trash

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.BackendType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

@Immutable
data class FolderBookmark(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val path: String,
    val backend: BackendType = BackendType.LOCAL,
    val uriString: String? = null,
    val safTreeUriString: String? = null,
    val pinnedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Persists user-pinned folder bookmarks in private JSON storage.
 */
class BookmarksRepository(private val storeFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "folder_bookmarks.json"))

    private val lock = Any()

    suspend fun loadBookmarks(): List<FolderBookmark> = withContext(Dispatchers.IO) {
        synchronized(lock) { readInternal() }
    }

    suspend fun addBookmark(
        label: String,
        path: String,
        backend: BackendType = BackendType.LOCAL,
        uriString: String? = null,
        safTreeUriString: String? = null
    ): List<FolderBookmark> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readInternal()
            val normalizedPath = path.trim()
            if (normalizedPath.isEmpty()) return@synchronized current
            val existing = current.firstOrNull { it.path == normalizedPath && it.backend == backend }
            val updated = if (existing != null) {
                current
            } else {
                val item = FolderBookmark(
                    label = label.trim().ifBlank { normalizedPath.substringAfterLast('/').ifBlank { "Folder" } },
                    path = normalizedPath,
                    backend = backend,
                    uriString = uriString,
                    safTreeUriString = safTreeUriString
                )
                listOf(item) + current
            }
            writeInternal(updated)
            updated
        }
    }

    suspend fun removeBookmark(id: String): List<FolderBookmark> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = readInternal().filterNot { it.id == id }
            writeInternal(updated)
            updated
        }
    }

    suspend fun toggleBookmark(
        label: String,
        path: String,
        backend: BackendType = BackendType.LOCAL,
        uriString: String? = null,
        safTreeUriString: String? = null
    ): Pair<List<FolderBookmark>, Boolean> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readInternal()
            val existing = current.firstOrNull { it.path == path && it.backend == backend }
            val (updated, pinned) = if (existing != null) {
                current.filterNot { it.id == existing.id } to false
            } else {
                val item = FolderBookmark(
                    label = label.trim().ifBlank { path.substringAfterLast('/').ifBlank { "Folder" } },
                    path = path,
                    backend = backend,
                    uriString = uriString,
                    safTreeUriString = safTreeUriString
                )
                (listOf(item) + current) to true
            }
            writeInternal(updated)
            updated to pinned
        }
    }

    private fun readInternal(): List<FolderBookmark> {
        if (!storeFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val path = o.optString("path")
                    if (path.isBlank()) continue
                    val backendName = o.optString("backend", BackendType.LOCAL.name)
                    val backend = runCatching { BackendType.valueOf(backendName) }.getOrDefault(BackendType.LOCAL)
                    add(
                        FolderBookmark(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            label = o.optString("label").ifBlank { path.substringAfterLast('/') },
                            path = path,
                            backend = backend,
                            uriString = o.optString("uriString").ifBlank { null },
                            safTreeUriString = o.optString("safTreeUriString").ifBlank { null },
                            pinnedAtMillis = o.optLong("pinnedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeInternal(items: List<FolderBookmark>) {
        storeFile.parentFile?.mkdirs()
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("label", b.label)
                    .put("path", b.path)
                    .put("backend", b.backend.name)
                    .put("uriString", b.uriString ?: "")
                    .put("safTreeUriString", b.safTreeUriString ?: "")
                    .put("pinnedAtMillis", b.pinnedAtMillis)
            )
        }
        val json = arr.toString(2)
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
