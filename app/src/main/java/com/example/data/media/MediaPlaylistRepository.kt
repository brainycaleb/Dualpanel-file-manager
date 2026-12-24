package com.example.data.media

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class MediaPlaylistKind { AUDIO, VIDEO }

@Immutable
data class PlaylistEntry(
    val id: String,
    val name: String,
    val path: String,
    val uriString: String? = null,
    val backend: BackendType = BackendType.LOCAL,
    val sizeBytes: Long = 0L,
    val mimeType: String = "application/octet-stream",
    val extension: String = "",
    val category: FileCategory = FileCategory.AUDIO
) {
    fun toFileNode(): FileNode = FileNode(
        id = id,
        name = name,
        path = path,
        uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() },
        isDirectory = false,
        sizeBytes = sizeBytes,
        lastModifiedMillis = 0L,
        mimeType = mimeType,
        extension = extension,
        category = category,
        backend = backend
    )

    companion object {
        fun fromFileNode(node: FileNode): PlaylistEntry = PlaylistEntry(
            id = node.id,
            name = node.name,
            path = node.path,
            uriString = node.uri?.toString(),
            backend = node.backend,
            sizeBytes = node.sizeBytes,
            mimeType = node.mimeType,
            extension = node.extension,
            category = node.category
        )
    }
}

@Immutable
data class MediaPlaylist(
    val id: String,
    val name: String,
    val kind: MediaPlaylistKind,
    val entries: List<PlaylistEntry> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Immutable
data class NowPlayingSnapshot(
    val title: String,
    val subtitle: String,
    val items: List<FileNode>,
    val currentIndex: Int,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val playlistLabel: String = ""
)

@Immutable
data class AudioFolderGroup(
    val folderPath: String,
    val folderName: String,
    val tracks: List<MusicTrackItem>,
    val totalBytes: Long
)

/**
 * Atomic JSON repository for Audio/Video playlists, Favorites, Recent history,
 * M3U/M3U8 export/import, and Video resume timestamps.
 */
class MediaPlaylistRepository(private val context: Context) {

    private val storeFile: File
        get() = File(context.filesDir, "media_library_store.json")

    val playlistsExportDir: File
        get() = File(context.filesDir, "Playlists").apply { mkdirs() }

    private var cachedRoot: JSONObject? = null

    @Synchronized
    private fun loadRoot(): JSONObject {
        cachedRoot?.let { return it }
        val loaded = if (storeFile.exists()) {
            runCatching { JSONObject(storeFile.readText(Charsets.UTF_8)) }.getOrNull()
        } else null
        val root = loaded ?: JSONObject()
        cachedRoot = root
        return root
    }

    @Synchronized
    private fun saveRoot(root: JSONObject) {
        cachedRoot = root
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        runCatching {
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (storeFile.exists()) storeFile.delete()
            tmp.renameTo(storeFile)
        }.onFailure {
            runCatching { tmp.delete() }
        }
    }

    suspend fun loadPlaylists(kind: MediaPlaylistKind? = null): List<MediaPlaylist> = withContext(Dispatchers.IO) {
        val root = loadRoot()
        val arr = root.optJSONArray("playlists") ?: return@withContext emptyList()
        val result = ArrayList<MediaPlaylist>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pKind = runCatching { MediaPlaylistKind.valueOf(obj.optString("kind", "AUDIO")) }
                .getOrDefault(MediaPlaylistKind.AUDIO)
            if (kind != null && pKind != kind) continue
            val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
            val entries = ArrayList<PlaylistEntry>(entriesArr.length())
            for (j in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(j) ?: continue
                entries.add(entryFromJson(e))
            }
            result.add(
                MediaPlaylist(
                    id = obj.optString("id"),
                    name = obj.optString("name", "Playlist"),
                    kind = pKind,
                    entries = entries,
                    createdAtMillis = obj.optLong("createdAt", 0L)
                )
            )
        }
        result.sortedByDescending { it.createdAtMillis }
    }

    suspend fun createPlaylist(name: String, kind: MediaPlaylistKind, initial: List<FileNode> = emptyList()): MediaPlaylist =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().ifBlank { "New Playlist" }
            val playlist = MediaPlaylist(
                id = "pl_${UUID.randomUUID().toString().take(8)}",
                name = cleanName,
                kind = kind,
                entries = initial.distinctBy { it.id }.map { PlaylistEntry.fromFileNode(it) },
                createdAtMillis = System.currentTimeMillis()
            )
            val all = loadAllMutable()
            all.add(0, playlist)
            persistPlaylists(all)
            playlist
        }

    suspend fun renamePlaylist(playlistId: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isEmpty()) return@withContext
        val all = loadAllMutable()
        val idx = all.indexOfFirst { it.id == playlistId }
        if (idx >= 0) {
            all[idx] = all[idx].copy(name = clean)
            persistPlaylists(all)
        }
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val all = loadAllMutable()
        if (all.removeAll { it.id == playlistId }) {
            persistPlaylists(all)
        }
    }

    suspend fun addNodesToPlaylist(playlistId: String, nodes: List<FileNode>): Int = withContext(Dispatchers.IO) {
        val all = loadAllMutable()
        val idx = all.indexOfFirst { it.id == playlistId }
        if (idx < 0) return@withContext 0
        val current = all[idx]
        val existingIds = current.entries.mapTo(HashSet()) { it.id }
        val added = nodes.filter { !it.isDirectory && it.id !in existingIds }
            .distinctBy { it.id }
            .map { PlaylistEntry.fromFileNode(it) }
        if (added.isNotEmpty()) {
            all[idx] = current.copy(entries = current.entries + added)
            persistPlaylists(all)
        }
        added.size
    }

    suspend fun removeEntryFromPlaylist(playlistId: String, entryId: String) = withContext(Dispatchers.IO) {
        val all = loadAllMutable()
        val idx = all.indexOfFirst { it.id == playlistId }
        if (idx < 0) return@withContext
        val current = all[idx]
        all[idx] = current.copy(entries = current.entries.filterNot { it.id == entryId })
        persistPlaylists(all)
    }

    suspend fun moveEntryInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) = withContext(Dispatchers.IO) {
        val all = loadAllMutable()
        val idx = all.indexOfFirst { it.id == playlistId }
        if (idx < 0) return@withContext
        val current = all[idx]
        if (fromIndex !in current.entries.indices || toIndex !in current.entries.indices || fromIndex == toIndex) return@withContext
        val mutable = current.entries.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        all[idx] = current.copy(entries = mutable)
        persistPlaylists(all)
    }

    suspend fun loadFavoriteIds(): Set<String> = withContext(Dispatchers.IO) {
        val arr = loadRoot().optJSONArray("favoriteIds") ?: return@withContext emptySet()
        buildSet {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank()) add(id)
            }
        }
    }

    suspend fun toggleFavorite(nodeId: String): Boolean = withContext(Dispatchers.IO) {
        val root = loadRoot()
        val arr = root.optJSONArray("favoriteIds") ?: JSONArray()
        val set = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val id = arr.optString(i)
            if (id.isNotBlank()) set.add(id)
        }
        val nowFavorite = if (nodeId in set) {
            set.remove(nodeId)
            false
        } else {
            set.add(nodeId)
            true
        }
        val nextArr = JSONArray()
        set.forEach { nextArr.put(it) }
        root.put("favoriteIds", nextArr)
        saveRoot(root)
        nowFavorite
    }

    suspend fun saveVideoPosition(nodeId: String, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        if (durationMs <= 15_000L) return@withContext
        val root = loadRoot()
        val positions = root.optJSONObject("videoPositions") ?: JSONObject()
        // Clear resume mark once watched past 94%
        if (positionMs >= (durationMs * 0.94f).toLong() || positionMs < 3_000L) {
            positions.remove(nodeId)
        } else {
            positions.put(nodeId, positionMs)
        }
        root.put("videoPositions", positions)
        saveRoot(root)
    }

    suspend fun getVideoResumePosition(nodeId: String): Long = withContext(Dispatchers.IO) {
        loadRoot().optJSONObject("videoPositions")?.optLong(nodeId, 0L) ?: 0L
    }

    suspend fun exportPlaylistAsM3u8(playlist: MediaPlaylist): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = playlist.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "playlist" }
            val outFile = File(playlistsExportDir, "$safeName.m3u8")
            val sb = StringBuilder()
            sb.appendLine("#EXTM3U")
            sb.appendLine("#PLAYLIST:${playlist.name}")
            for (entry in playlist.entries) {
                sb.appendLine("#EXTINF:-1,${entry.name.substringBeforeLast('.')}")
                sb.appendLine(entry.path)
            }
            outFile.writeText(sb.toString(), Charsets.UTF_8)
            outFile
        }
    }

    suspend fun importM3uPlaylist(file: File, kind: MediaPlaylistKind = MediaPlaylistKind.AUDIO): Result<MediaPlaylist> =
        withContext(Dispatchers.IO) {
            runCatching {
                val lines = file.readLines(Charsets.UTF_8)
                var title = file.nameWithoutExtension
                val nodes = mutableListOf<FileNode>()
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isBlank()) continue
                    if (line.startsWith("#PLAYLIST:")) {
                        title = line.removePrefix("#PLAYLIST:").trim().ifBlank { title }
                        continue
                    }
                    if (line.startsWith("#")) continue
                    val target = File(line)
                    if (target.exists() && target.isFile) {
                        val ext = target.extension.lowercase(Locale.ROOT)
                        nodes.add(
                            FileNode(
                                id = "local:${target.absolutePath}",
                                name = target.name,
                                path = target.absolutePath,
                                uri = Uri.fromFile(target),
                                isDirectory = false,
                                sizeBytes = target.length(),
                                lastModifiedMillis = target.lastModified(),
                                mimeType = FileClassifier.mimeTypeForExtension(ext),
                                extension = ext,
                                category = FileClassifier.classifyExtension(ext),
                                backend = BackendType.LOCAL
                            )
                        )
                    }
                }
                if (nodes.isEmpty()) error("No readable media files referenced in playlist")
                createPlaylist(title, kind, nodes)
            }
        }

    private suspend fun loadAllMutable(): MutableList<MediaPlaylist> = loadPlaylists(null).toMutableList()

    private fun persistPlaylists(playlists: List<MediaPlaylist>) {
        val root = loadRoot()
        val arr = JSONArray()
        for (p in playlists) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("kind", p.kind.name)
            obj.put("createdAt", p.createdAtMillis)
            val entriesArr = JSONArray()
            for (e in p.entries) {
                val eo = JSONObject()
                eo.put("id", e.id)
                eo.put("name", e.name)
                eo.put("path", e.path)
                e.uriString?.let { eo.put("uri", it) }
                eo.put("backend", e.backend.name)
                eo.put("sizeBytes", e.sizeBytes)
                eo.put("mimeType", e.mimeType)
                eo.put("extension", e.extension)
                eo.put("category", e.category.name)
                entriesArr.put(eo)
            }
            obj.put("entries", entriesArr)
            arr.put(obj)
        }
        root.put("playlists", arr)
        saveRoot(root)
    }

    private fun entryFromJson(obj: JSONObject): PlaylistEntry = PlaylistEntry(
        id = obj.optString("id"),
        name = obj.optString("name", "Media"),
        path = obj.optString("path"),
        uriString = obj.optString("uri").takeIf { it.isNotBlank() },
        backend = runCatching { BackendType.valueOf(obj.optString("backend", "LOCAL")) }.getOrDefault(BackendType.LOCAL),
        sizeBytes = obj.optLong("sizeBytes", 0L),
        mimeType = obj.optString("mimeType", "application/octet-stream"),
        extension = obj.optString("extension", ""),
        category = runCatching { FileCategory.valueOf(obj.optString("category", "AUDIO")) }.getOrDefault(FileCategory.AUDIO)
    )
}
