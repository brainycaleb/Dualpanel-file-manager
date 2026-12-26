package com.example.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.VideoLibraryItem
import com.mpatric.mp3agic.ID3v24Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

enum class MusicSortBy(val label: String) {
    TITLE("Title"),
    BPM("BPM"),
    ARTIST("Artist"),
    ALBUM("Album"),
    GENRE("Genre"),
    MOOD("Mood"),
    YEAR("Year")
}

@Immutable
data class MediaTagData(
    val pathOrId: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val composer: String = "",
    val discNumber: String = "",
    val trackNumber: String = "",
    val genre: String = "",
    val mood: String = "",
    val bpm: Int = 0,
    val year: String = "",
    val comment: String = "",
    val copyright: String = "",
    val dateTaken: String = "",
    val cameraModel: String = "",
    val durationMs: Long = 0L,
    val resolution: String = "",
    val replayGainDb: Float = 0f,
    val sampleRateHz: Int = 0,
    val bitrateKbps: Int = 0,
    val isOfflineSaved: Boolean = false,
    val supportsEmbeddedWrite: Boolean = false,
    val lyrics: String = ""
)

@Immutable
data class MusicTrackItem(
    val node: FileNode,
    val tags: MediaTagData
)

/**
 * Unified Multimedia Metadata Reader & Editor:
 * - Real EXIF writing on JPEG/PNG/WebP/HEIC via AndroidX ExifInterface
 * - Real ID3v2.4 writing on MP3 via mp3agic (Title, Artist, Album, Genre, Year, BPM, Comment/Mood)
 * - MediaMetadataRetriever extraction for all audio/video files
 * - Persistent local JSON index for cross-format sorting (BPM, Artist, Album, Genre, Mood, Year)
 * - Dedicated Offline Music cache directory for offline listening of SAF/remote tracks
 */
class MediaMetadataRepository(private val context: Context) {

    private val indexFile: File
        get() = File(context.filesDir, "media_metadata_index.json")

    val offlineMusicDir: File
        get() = File(context.filesDir, "OfflineMusic").apply { mkdirs() }

    val clipsExportDir: File
        get() = File(context.filesDir, "Media/Clips").apply { mkdirs() }

    private fun loadIndex(): JSONObject {
        if (!indexFile.exists()) return JSONObject()
        return runCatching { JSONObject(indexFile.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
    }

    private fun saveIndex(obj: JSONObject) {
        runCatching { indexFile.writeText(obj.toString(2), Charsets.UTF_8) }
    }

    fun isSavedOffline(node: FileNode): Boolean {
        val safeName = sanitizeOfflineName(node)
        return File(offlineMusicDir, safeName).exists() ||
            node.path.startsWith(context.filesDir.absolutePath)
    }

    private fun sanitizeOfflineName(node: FileNode): String {
        return node.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    suspend fun saveTrackOffline(node: FileNode): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dst = File(offlineMusicDir, sanitizeOfflineName(node))
            if (node.backend == BackendType.SAF && node.uri != null) {
                context.contentResolver.openInputStream(node.uri)?.use { input ->
                    FileOutputStream(dst).use { out -> input.copyTo(out) }
                } ?: error("Cannot open track stream")
            } else {
                FileInputStream(File(node.path)).use { input ->
                    FileOutputStream(dst).use { out -> input.copyTo(out) }
                }
            }
            dst
        }
    }

    suspend fun removeOfflineTrack(node: FileNode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dst = File(offlineMusicDir, sanitizeOfflineName(node))
            if (dst.exists()) dst.delete()
        }
    }

    suspend fun readMetadata(
        node: FileNode,
        preloadedIndex: JSONObject? = null
    ): MediaTagData = withContext(Dispatchers.IO) {
        val index = preloadedIndex ?: loadIndex()
        val stored = index.optJSONObject(node.path)
        var tag = MediaTagData(
            pathOrId = node.path,
            title = node.name.substringBeforeLast('.'),
            isOfflineSaved = isSavedOffline(node),
            supportsEmbeddedWrite = node.backend == BackendType.LOCAL && (
                node.extension in setOf("mp3", "jpg", "jpeg", "png", "webp", "heic", "heif", "dng")
            )
        )

        when (node.category) {
            FileCategory.IMAGE -> {
                if (node.backend == BackendType.LOCAL) {
                    runCatching {
                        val exif = ExifInterface(node.path)
                        val desc = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION).orEmpty()
                        val artist = exif.getAttribute(ExifInterface.TAG_ARTIST).orEmpty()
                        val copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT).orEmpty()
                        val date = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                            ?: exif.getAttribute(ExifInterface.TAG_DATETIME).orEmpty()
                        val comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty()
                        val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty()
                        val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty()
                        val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                        val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                        tag = tag.copy(
                            title = desc.ifBlank { tag.title },
                            artist = artist,
                            copyright = copyright,
                            dateTaken = date,
                            comment = comment,
                            cameraModel = listOf(make, model).filter { it.isNotBlank() }.joinToString(" "),
                            resolution = if (w > 0 && h > 0) "${w}×${h}" else ""
                        )
                    }
                }
            }
            FileCategory.AUDIO -> {
                // First try real ID3 tags for MP3
                if (node.backend == BackendType.LOCAL && node.extension.equals("mp3", true)) {
                    runCatching {
                        val mp3 = Mp3File(node.path)
                        tag = tag.copy(durationMs = mp3.lengthInMilliseconds)
                        val v2 = mp3.id3v2Tag
                        if (v2 != null) {
                            tag = tag.copy(
                                title = v2.title?.takeIf { it.isNotBlank() } ?: tag.title,
                                artist = v2.artist.orEmpty(),
                                album = v2.album.orEmpty(),
                                albumArtist = v2.albumArtist.orEmpty(),
                                composer = v2.composer.orEmpty(),
                                discNumber = v2.partOfSet.orEmpty(),
                                trackNumber = v2.track.orEmpty(),
                                genre = v2.genreDescription.orEmpty(),
                                year = v2.year.orEmpty(),
                                bpm = v2.bpm.coerceAtLeast(0),
                                comment = v2.comment.orEmpty(),
                                lyrics = v2.lyrics.orEmpty(),
                                sampleRateHz = mp3.sampleRate,
                                bitrateKbps = mp3.bitrate
                            )
                        } else if (mp3.hasId3v1Tag()) {
                            val v1 = mp3.id3v1Tag
                            tag = tag.copy(
                                title = v1.title?.takeIf { it.isNotBlank() } ?: tag.title,
                                artist = v1.artist.orEmpty(),
                                album = v1.album.orEmpty(),
                                genre = v1.genreDescription.orEmpty(),
                                year = v1.year.orEmpty(),
                                comment = v1.comment.orEmpty()
                            )
                        }
                    }
                }
                // Fallback/enrich via MediaMetadataRetriever
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        if (node.backend == BackendType.SAF && node.uri != null) {
                            mmr.setDataSource(context, node.uri)
                        } else {
                            mmr.setDataSource(node.path)
                        }
                        val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        val album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        val albumArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        val composer = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)
                        val disc = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                        val trackNo = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                        val genre = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        val year = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                        val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        val br = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.div(1000) ?: 0
                        val sr = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                        } else 0
                        tag = tag.copy(
                            title = if (tag.title == node.name.substringBeforeLast('.') && !title.isNullOrBlank()) title else tag.title,
                            artist = tag.artist.ifBlank { artist.orEmpty() },
                            album = tag.album.ifBlank { album.orEmpty() },
                            albumArtist = tag.albumArtist.ifBlank { albumArtist.orEmpty() },
                            composer = tag.composer.ifBlank { composer.orEmpty() },
                            discNumber = tag.discNumber.ifBlank { disc.orEmpty() },
                            trackNumber = tag.trackNumber.ifBlank { trackNo.orEmpty() },
                            genre = tag.genre.ifBlank { genre.orEmpty() },
                            year = tag.year.ifBlank { year.orEmpty() },
                            durationMs = if (tag.durationMs > 0L) tag.durationMs else dur,
                            bitrateKbps = if (tag.bitrateKbps > 0) tag.bitrateKbps else br,
                            sampleRateHz = if (tag.sampleRateHz > 0) tag.sampleRateHz else sr
                        )
                    } finally {
                        mmr.release()
                    }
                }
            }
            FileCategory.VIDEO -> {
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        if (node.backend == BackendType.SAF && node.uri != null) {
                            mmr.setDataSource(context, node.uri)
                        } else {
                            mmr.setDataSource(node.path)
                        }
                        val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        val album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        val genre = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        val year = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                        val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).orEmpty()
                        val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).orEmpty()
                        tag = tag.copy(
                            title = title?.takeIf { it.isNotBlank() } ?: tag.title,
                            artist = artist.orEmpty(),
                            album = album.orEmpty(),
                            genre = genre.orEmpty(),
                            year = year.orEmpty(),
                            durationMs = dur,
                            resolution = if (w.isNotBlank() && h.isNotBlank()) "${w}×${h}" else ""
                        )
                    } finally {
                        mmr.release()
                    }
                }
            }
            else -> Unit
        }

        // Check sibling .lrc sidecar file if lyrics still blank
        if (node.category == FileCategory.AUDIO && tag.lyrics.isBlank() && node.backend == BackendType.LOCAL) {
            val lrcFile = siblingLrcFile(File(node.path))
            if (lrcFile.exists() && lrcFile.canRead()) {
                runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { lrc ->
                    tag = tag.copy(lyrics = lrc)
                }
            }
        }

        // Overlay persistent user edits (including Mood, BPM & Lyrics across WAV/M4A/FLAC/MP4)
        if (stored != null) {
            tag = tag.copy(
                title = stored.optString("title", tag.title).ifBlank { tag.title },
                artist = stored.optString("artist", tag.artist),
                album = stored.optString("album", tag.album),
                albumArtist = stored.optString("albumArtist", tag.albumArtist),
                composer = stored.optString("composer", tag.composer),
                discNumber = stored.optString("discNumber", tag.discNumber),
                trackNumber = stored.optString("trackNumber", tag.trackNumber),
                genre = stored.optString("genre", tag.genre),
                mood = stored.optString("mood", tag.mood),
                bpm = stored.optInt("bpm", tag.bpm),
                year = stored.optString("year", tag.year),
                comment = stored.optString("comment", tag.comment),
                copyright = stored.optString("copyright", tag.copyright),
                dateTaken = stored.optString("dateTaken", tag.dateTaken),
                replayGainDb = stored.optDouble("replayGainDb", tag.replayGainDb.toDouble()).toFloat(),
                lyrics = stored.optString("lyrics", tag.lyrics).ifBlank { tag.lyrics }
            )
        }
        tag
    }

    private fun siblingLrcFile(audioFile: File): File {
        val parent = audioFile.parentFile ?: offlineMusicDir
        return File(parent, "${audioFile.nameWithoutExtension}.lrc")
    }

    suspend fun saveMetadata(node: FileNode, updated: MediaTagData): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                var embeddedMsg = "Saved to library metadata index"
                if (node.backend == BackendType.LOCAL) {
                    val file = File(node.path)
                    if (file.exists() && file.canWrite()) {
                        when {
                            node.category == FileCategory.IMAGE && node.extension in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "dng") -> {
                                val exif = ExifInterface(node.path)
                                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, updated.title)
                                exif.setAttribute(ExifInterface.TAG_ARTIST, updated.artist)
                                exif.setAttribute(ExifInterface.TAG_COPYRIGHT, updated.copyright)
                                if (updated.dateTaken.isNotBlank()) {
                                    exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, updated.dateTaken)
                                }
                                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, updated.comment.ifBlank { updated.mood })
                                exif.saveAttributes()
                                embeddedMsg = "Embedded EXIF tags saved to ${node.name}"
                            }
                            node.extension.equals("mp3", true) -> {
                                val mp3 = Mp3File(node.path)
                                val tag = mp3.id3v2Tag ?: ID3v24Tag().also { mp3.id3v2Tag = it }
                                tag.title = updated.title
                                tag.artist = updated.artist
                                tag.album = updated.album
                                if (updated.albumArtist.isNotBlank()) tag.albumArtist = updated.albumArtist
                                if (updated.composer.isNotBlank()) tag.composer = updated.composer
                                if (updated.discNumber.isNotBlank()) tag.partOfSet = updated.discNumber
                                if (updated.trackNumber.isNotBlank()) tag.track = updated.trackNumber
                                tag.genreDescription = updated.genre
                                tag.year = updated.year
                                if (updated.bpm > 0) tag.bpm = updated.bpm
                                val combinedComment = buildString {
                                    if (updated.mood.isNotBlank()) append("Mood: ${updated.mood}")
                                    if (updated.comment.isNotBlank()) {
                                        if (isNotEmpty()) append(" | ")
                                        append(updated.comment)
                                    }
                                }
                                if (combinedComment.isNotBlank()) tag.comment = combinedComment
                                if (updated.lyrics.isNotBlank()) tag.lyrics = updated.lyrics

                                val tmp = File(file.parentFile, ".tmp_${file.name}")
                                mp3.save(tmp.absolutePath)
                                if (tmp.exists() && tmp.length() > 0) {
                                    file.delete()
                                    tmp.renameTo(file)
                                    embeddedMsg = "Embedded ID3v2 tags & lyrics saved to ${node.name}"
                                }
                            }
                        }
                        if (node.category == FileCategory.AUDIO && updated.lyrics.isNotBlank() && file.parentFile?.canWrite() == true) {
                            runCatching { siblingLrcFile(file).writeText(updated.lyrics, Charsets.UTF_8) }
                        }
                    }
                }

                // Always persist full fields (incl. Album Artist, Composer, Disc#, Track#, ReplayGain, Mood, BPM & Lyrics)
                val index = loadIndex()
                index.put(
                    node.path,
                    JSONObject().apply {
                        put("title", updated.title)
                        put("artist", updated.artist)
                        put("album", updated.album)
                        put("albumArtist", updated.albumArtist)
                        put("composer", updated.composer)
                        put("discNumber", updated.discNumber)
                        put("trackNumber", updated.trackNumber)
                        put("genre", updated.genre)
                        put("mood", updated.mood)
                        put("bpm", updated.bpm)
                        put("year", updated.year)
                        put("comment", updated.comment)
                        put("copyright", updated.copyright)
                        put("dateTaken", updated.dateTaken)
                        put("replayGainDb", updated.replayGainDb.toDouble())
                        put("lyrics", updated.lyrics)
                    }
                )
                saveIndex(index)
                embeddedMsg
            }
        }

    /**
     * Replaces embedded cover artwork inside an MP3 (ID3v2 APIC frame) or saves a sibling cover.jpg sidecar.
     */
    suspend fun replaceArtwork(node: FileNode, imageUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: error("Cannot read selected image")
            require(bytes.isNotEmpty()) { "Selected image is empty" }
            val mime = context.contentResolver.getType(imageUri) ?: "image/jpeg"
            if (node.backend == BackendType.LOCAL && node.extension.equals("mp3", true)) {
                val file = File(node.path)
                if (file.exists() && file.canWrite()) {
                    val mp3 = Mp3File(node.path)
                    val tag = mp3.id3v2Tag ?: ID3v24Tag().also { mp3.id3v2Tag = it }
                    tag.setAlbumImage(bytes, mime)
                    val tmp = File(file.parentFile, ".tmp_art_${file.name}")
                    mp3.save(tmp.absolutePath)
                    if (tmp.exists() && tmp.length() > 0) {
                        file.delete()
                        tmp.renameTo(file)
                        return@runCatching "Embedded cover art updated in ${node.name}"
                    }
                }
            }
            // Fallback: save sidecar cover image in cache dir keyed by track path
            val artDir = File(context.filesDir, "Media/Artwork").apply { mkdirs() }
            val key = node.path.hashCode().toUInt().toString(16)
            val ext = if (mime.contains("png", true)) "png" else "jpg"
            File(artDir, "$key.$ext").writeBytes(bytes)
            "Saved custom artwork for ${node.name}"
        }
    }

    /**
     * Applies non-blank metadata fields across multiple selected audio tracks in one batch.
     */
    suspend fun batchUpdateMetadata(
        nodes: List<FileNode>,
        artist: String? = null,
        album: String? = null,
        albumArtist: String? = null,
        composer: String? = null,
        discNumber: String? = null,
        genre: String? = null,
        year: String? = null,
        mood: String? = null,
        comment: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            for (n in nodes) {
                val cur = readMetadata(n)
                val updated = cur.copy(
                    artist = artist?.takeIf { it.isNotBlank() } ?: cur.artist,
                    album = album?.takeIf { it.isNotBlank() } ?: cur.album,
                    albumArtist = albumArtist?.takeIf { it.isNotBlank() } ?: cur.albumArtist,
                    composer = composer?.takeIf { it.isNotBlank() } ?: cur.composer,
                    discNumber = discNumber?.takeIf { it.isNotBlank() } ?: cur.discNumber,
                    genre = genre?.takeIf { it.isNotBlank() } ?: cur.genre,
                    year = year?.takeIf { it.isNotBlank() } ?: cur.year,
                    mood = mood?.takeIf { it.isNotBlank() } ?: cur.mood,
                    comment = comment?.takeIf { it.isNotBlank() } ?: cur.comment
                )
                saveMetadata(n, updated)
                count++
            }
            count
        }
    }

    /**
     * Automatically scans device storage via MediaStore.Audio.Media + workspace/external directories
     * so all device and workspace music tracks appear immediately in the Music tab.
     */
    suspend fun scanMusicLibrary(
        appMediaDir: File,
        sortBy: MusicSortBy,
        ascending: Boolean,
        offlineOnly: Boolean = false
    ): List<MusicTrackItem> = withContext(Dispatchers.IO) {
        val audioExts = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus", "wma")
        val seenPaths = HashSet<String>(256)
        val items = ArrayList<MusicTrackItem>(128)
        val indexSnapshot = loadIndex()

        // 1. MediaStore device audio scan (reads tags directly from cursor to avoid thousands of Mp3File/MMR heap allocations)
        if (!offlineOnly) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                    MediaStore.Audio.Media.MIME_TYPE,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION
                )
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Audio.Media.SIZE} > 0",
                    null,
                    "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val dataIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    val idIdx = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                    val nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                    val modIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                    val mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                    val titleIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                    val artistIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                    val albumIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                    val durIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                    while (cursor.moveToNext() && items.size < 1500) {
                        val path = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                        val file = path?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                        val contentUri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString())
                        val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                            ?: file?.name ?: "track_$id.mp3"
                        val ext = name.substringAfterLast('.', "mp3").lowercase(Locale.ROOT)
                        val key = file?.absolutePath ?: contentUri.toString()
                        if (!seenPaths.add(key)) continue
                        val node = FileNode(
                            id = if (file != null) "local:${file.absolutePath}" else "ms_audio:$id",
                            name = name,
                            path = file?.absolutePath ?: contentUri.toString(),
                            uri = if (file != null) Uri.fromFile(file) else contentUri,
                            isDirectory = false,
                            sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else (file?.length() ?: 0L),
                            lastModifiedMillis = if (modIdx >= 0) cursor.getLong(modIdx) * 1000L else (file?.lastModified() ?: 0L),
                            mimeType = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null) ?: "audio/$ext",
                            extension = ext,
                            category = FileCategory.AUDIO,
                            isReadable = true,
                            isWritable = file?.canWrite() ?: false,
                            backend = if (file != null) BackendType.LOCAL else BackendType.SAF
                        )
                        val rawTitle = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else ""
                        val rawArtist = if (artistIdx >= 0) cursor.getString(artistIdx).orEmpty() else ""
                        val rawAlbum = if (albumIdx >= 0) cursor.getString(albumIdx).orEmpty() else ""
                        val cleanArtist = if (rawArtist == "<unknown>") "" else rawArtist
                        val cleanAlbum = if (rawAlbum == "<unknown>") "" else rawAlbum
                        val durMs = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
                        val stored = indexSnapshot.optJSONObject(node.path)
                        val tag = MediaTagData(
                            pathOrId = node.path,
                            title = stored?.optString("title", "")?.ifBlank { null }
                                ?: rawTitle.ifBlank { node.name.substringBeforeLast('.') },
                            artist = stored?.optString("artist", cleanArtist) ?: cleanArtist,
                            album = stored?.optString("album", cleanAlbum) ?: cleanAlbum,
                            genre = stored?.optString("genre", "").orEmpty(),
                            mood = stored?.optString("mood", "").orEmpty(),
                            bpm = stored?.optInt("bpm", 0) ?: 0,
                            year = stored?.optString("year", "").orEmpty(),
                            comment = stored?.optString("comment", "").orEmpty(),
                            copyright = stored?.optString("copyright", "").orEmpty(),
                            dateTaken = stored?.optString("dateTaken", "").orEmpty(),
                            durationMs = durMs,
                            isOfflineSaved = isSavedOffline(node),
                            supportsEmbeddedWrite = node.backend == BackendType.LOCAL && node.extension == "mp3",
                            lyrics = stored?.optString("lyrics", "").orEmpty()
                        )
                        items.add(MusicTrackItem(node = node, tags = tag))
                    }
                }
            }
        }

        // 2. App workspace + external Music/Downloads directories scan (skips heavy Android/hidden cache subtrees)
        val roots = if (offlineOnly) {
            listOf(offlineMusicDir, appMediaDir)
        } else {
            buildList {
                add(offlineMusicDir)
                add(appMediaDir)
                add(File(context.filesDir, "DPF/Workspace"))
                val extMusic = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val extDl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (extMusic.exists() && extMusic.canRead()) add(extMusic)
                if (extDl.exists() && extDl.canRead()) add(extDl)
                val extRoot = Environment.getExternalStorageDirectory()
                if (extRoot.exists() && extRoot.canRead()) add(extRoot)
            }
        }

        for (root in roots) {
            if (items.size >= 1500) break
            runCatching {
                root.walkTopDown()
                    .onEnter { dir ->
                        dir == root || (dir.name != "Android" && dir.name != ".thumbnails" && !dir.name.startsWith("."))
                    }
                    .maxDepth(4)
                    .forEach { file ->
                        if (items.size >= 1500) return@forEach
                        if (file.isFile && file.extension.lowercase(Locale.ROOT) in audioExts) {
                            if (seenPaths.add(file.absolutePath)) {
                                val ext = file.extension.lowercase(Locale.ROOT)
                                val node = FileNode(
                                    id = "local:${file.absolutePath}",
                                    name = file.name,
                                    path = file.absolutePath,
                                    uri = Uri.fromFile(file),
                                    isDirectory = false,
                                    sizeBytes = file.length(),
                                    lastModifiedMillis = file.lastModified(),
                                    mimeType = FileClassifier.mimeTypeForExtension(ext),
                                    extension = ext,
                                    category = FileCategory.AUDIO,
                                    permissions = if (file.canWrite()) "-rw-" else "-r--",
                                    isReadable = file.canRead(),
                                    isWritable = file.canWrite(),
                                    backend = BackendType.LOCAL
                                )
                                items.add(MusicTrackItem(node = node, tags = readMetadata(node, preloadedIndex = indexSnapshot)))
                            }
                        }
                    }
            }
        }

        val comparator: Comparator<MusicTrackItem> = when (sortBy) {
            MusicSortBy.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.tags.title }
            MusicSortBy.BPM -> compareBy<MusicTrackItem> { it.tags.bpm }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.tags.title }
            MusicSortBy.ARTIST -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.tags.artist.ifBlank { "zzz" } }
            MusicSortBy.ALBUM -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.tags.album.ifBlank { "zzz" } }
            MusicSortBy.GENRE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.tags.genre.ifBlank { "zzz" } }
            MusicSortBy.MOOD -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.tags.mood.ifBlank { "zzz" } }
            MusicSortBy.YEAR -> compareBy<MusicTrackItem> { it.tags.year.toIntOrNull() ?: 0 }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.tags.title }
        }
        items.sortedWith(if (ascending) comparator else comparator.reversed())
    }

    /**
     * Automatically scans entire device storage via MediaStore.Video.Media plus workspace folders
     * so all videos appear immediately when clicking the top Video icon.
     */
    suspend fun scanVideoLibrary(appMediaDir: File): List<VideoLibraryItem> = withContext(Dispatchers.IO) {
        val videoExts = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts")
        val seenPaths = HashSet<String>(256)
        val items = ArrayList<VideoLibraryItem>(128)

        runCatching {
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT
            )
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Video.Media.SIZE} > 0",
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val dataIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val modIdx = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val durIdx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val wIdx = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hIdx = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                while (cursor.moveToNext() && items.size < 1500) {
                    val path = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    val file = path?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val contentUri = Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                        ?: file?.name ?: "video_$id.mp4"
                    val ext = name.substringAfterLast('.', "mp4").lowercase(Locale.ROOT)
                    val key = file?.absolutePath ?: contentUri.toString()
                    if (!seenPaths.add(key)) continue
                    val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null) ?: "video/$ext"
                    val node = FileNode(
                        id = if (file != null) "local:${file.absolutePath}" else "ms_video:$id",
                        name = name,
                        path = file?.absolutePath ?: contentUri.toString(),
                        uri = if (file != null) Uri.fromFile(file) else contentUri,
                        isDirectory = false,
                        sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else (file?.length() ?: 0L),
                        lastModifiedMillis = if (modIdx >= 0) cursor.getLong(modIdx) * 1000L else (file?.lastModified() ?: 0L),
                        mimeType = mime,
                        extension = ext,
                        category = FileCategory.VIDEO,
                        isReadable = true,
                        isWritable = file?.canWrite() ?: false,
                        backend = if (file != null) BackendType.LOCAL else BackendType.SAF
                    )
                    items.add(
                        VideoLibraryItem(
                            node = node,
                            folderName = file?.parentFile?.name ?: "Device Videos",
                            durationMillis = if (durIdx >= 0) cursor.getLong(durIdx) else 0L,
                            width = if (wIdx >= 0) cursor.getInt(wIdx) else 0,
                            height = if (hIdx >= 0) cursor.getInt(hIdx) else 0,
                            mimeType = mime
                        )
                    )
                }
            }
        }

        val scanRoots = buildList {
            add(appMediaDir)
            add(File(context.filesDir, "DPF/Workspace"))
            listOf(
                Environment.DIRECTORY_MOVIES,
                Environment.DIRECTORY_DCIM,
                Environment.DIRECTORY_DOWNLOADS
            ).forEach { dirType ->
                val d = Environment.getExternalStoragePublicDirectory(dirType)
                if (d.exists() && d.canRead()) add(d)
            }
            val extRoot = Environment.getExternalStorageDirectory()
            if (extRoot.exists() && extRoot.canRead()) add(extRoot)
        }

        for (root in scanRoots) {
            if (items.size >= 1500) break
            runCatching {
                root.walkTopDown()
                    .onEnter { dir ->
                        dir == root || (dir.name != "Android" && dir.name != ".thumbnails" && !dir.name.startsWith("."))
                    }
                    .maxDepth(4)
                    .forEach { file ->
                        if (items.size >= 1500) return@forEach
                        if (file.isFile && file.extension.lowercase(Locale.ROOT) in videoExts) {
                            if (seenPaths.add(file.absolutePath)) {
                                val ext = file.extension.lowercase(Locale.ROOT)
                                val mime = FileClassifier.mimeTypeForExtension(ext)
                                val node = FileNode(
                                    id = "local:${file.absolutePath}",
                                    name = file.name,
                                    path = file.absolutePath,
                                    uri = Uri.fromFile(file),
                                    isDirectory = false,
                                    sizeBytes = file.length(),
                                    lastModifiedMillis = file.lastModified(),
                                    mimeType = mime,
                                    extension = ext,
                                    category = FileCategory.VIDEO,
                                    permissions = if (file.canWrite()) "-rw-" else "-r--",
                                    isReadable = file.canRead(),
                                    isWritable = file.canWrite(),
                                    backend = BackendType.LOCAL
                                )
                                items.add(
                                    VideoLibraryItem(
                                        node = node,
                                        folderName = file.parentFile?.name ?: "Videos",
                                        durationMillis = 0L,
                                        mimeType = mime
                                    )
                                )
                            }
                        }
                    }
            }
        }

        items.sortedByDescending { it.node.lastModifiedMillis }
    }

    /**
     * Finds sibling subtitle files (.srt, .vtt, .ass, .ssa, .ttml) in the same folder as a video.
     */
    fun findSiblingSubtitles(videoNode: FileNode): List<File> {
        if (videoNode.backend != BackendType.LOCAL) return emptyList()
        val videoFile = File(videoNode.path)
        val parent = videoFile.parentFile ?: return emptyList()
        val base = videoFile.nameWithoutExtension.lowercase(Locale.ROOT)
        val subExts = setOf("srt", "vtt", "ass", "ssa", "ttml", "xml")
        return parent.listFiles()
            ?.filter { f ->
                f.isFile &&
                    f.extension.lowercase(Locale.ROOT) in subExts &&
                    f.nameWithoutExtension.lowercase(Locale.ROOT).startsWith(base)
            }
            .orEmpty()
    }
}
