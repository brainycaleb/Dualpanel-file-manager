package com.example.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileNode
import com.example.data.remote.RemoteCredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

@Immutable
data class PopularMusicService(
    val id: String,
    val name: String,
    val tagline: String,
    val packageName: String,
    val webUrl: String,
    val badge: String,
    val accentHex: Long
)

enum class SelfHostedServerKind(val label: String, val authHint: String, val defaultUrlHint: String) {
    SUBSONIC(
        label = "Subsonic / Navidrome",
        authHint = "Username & password (salted MD5 token auth)",
        defaultUrlHint = "https://music.example.com"
    ),
    JELLYFIN(
        label = "Jellyfin / Emby",
        authHint = "Server URL & API key (leave username blank)",
        defaultUrlHint = "https://jellyfin.example.com"
    ),
    DIRECT_STREAM(
        label = "Direct Stream / Radio",
        authHint = "Direct HTTP/HTTPS audio stream or playlist URL",
        defaultUrlHint = "https://stream.example.com/live.mp3"
    )
}

@Immutable
data class SelfHostedMusicServer(
    val id: String = "srv_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val kind: SelfHostedServerKind,
    val serverUrl: String,
    val username: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class RemoteMusicTrackResult(
    val serverId: String,
    val serverName: String,
    val tracks: List<FileNode>,
    val statusMessage: String
)

/**
 * Manages popular online music service launchers and Keystore-encrypted connections
 * to personally hosted music servers (Subsonic/Navidrome/Airsonic, Jellyfin/Emby,
 * and direct HTTPS audio streams).
 */
class MusicServicesRepository(private val context: Context) {

    private val storeFile: File
        get() = File(context.filesDir, "music_services.json")

    private val vault: RemoteCredentialVault by lazy {
        RemoteCredentialVault(File(context.filesDir, ".music_service_secrets.enc"))
    }

    companion object {
        val POPULAR_SERVICES: List<PopularMusicService> = listOf(
            PopularMusicService(
                id = "spotify",
                name = "Spotify",
                tagline = "Streaming catalog, podcasts & Connect",
                packageName = "com.spotify.music",
                webUrl = "https://open.spotify.com",
                badge = "SP",
                accentHex = 0xFF1DB954
            ),
            PopularMusicService(
                id = "youtube_music",
                name = "YouTube Music",
                tagline = "Albums, live sets & smart radio",
                packageName = "com.google.android.apps.youtube.music",
                webUrl = "https://music.youtube.com",
                badge = "YM",
                accentHex = 0xFFFF0033
            ),
            PopularMusicService(
                id = "apple_music",
                name = "Apple Music",
                tagline = "Lossless catalog & Spatial Audio",
                packageName = "com.apple.android.music",
                webUrl = "https://music.apple.com",
                badge = "AM",
                accentHex = 0xFFFA2D48
            ),
            PopularMusicService(
                id = "soundcloud",
                name = "SoundCloud",
                tagline = "Indie artists, DJ mixes & uploads",
                packageName = "com.soundcloud.android",
                webUrl = "https://soundcloud.com",
                badge = "SC",
                accentHex = 0xFFFF5500
            ),
            PopularMusicService(
                id = "deezer",
                name = "Deezer",
                tagline = "HiFi FLAC streams & Flow mixes",
                packageName = "deezer.android.app",
                webUrl = "https://www.deezer.com",
                badge = "DZ",
                accentHex = 0xFFA238FF
            ),
            PopularMusicService(
                id = "tidal",
                name = "TIDAL",
                tagline = "Master-quality hi-res audio streaming",
                packageName = "com.aspiro.tidal",
                webUrl = "https://listen.tidal.com",
                badge = "TD",
                accentHex = 0xFF00B8D4
            ),
            PopularMusicService(
                id = "amazon_music",
                name = "Amazon Music",
                tagline = "HD/Ultra HD streaming & playlists",
                packageName = "com.amazon.mp3",
                webUrl = "https://music.amazon.com",
                badge = "AZ",
                accentHex = 0xFF25D1DA
            )
        )

        fun normalizeHttpUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }

    fun isServiceAppInstalled(service: PopularMusicService): Boolean = runCatching {
        context.packageManager.getLaunchIntentForPackage(service.packageName) != null
    }.getOrDefault(false)

    fun launchPopularService(service: PopularMusicService): Boolean {
        val launchIntent = runCatching {
            context.packageManager.getLaunchIntentForPackage(service.packageName)
        }.getOrNull()
        return runCatching {
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            } else {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(service.webUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun loadServers(): List<SelfHostedMusicServer> = withContext(Dispatchers.IO) {
        if (!storeFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val kind = runCatching {
                        SelfHostedServerKind.valueOf(obj.optString("kind", SelfHostedServerKind.SUBSONIC.name))
                    }.getOrDefault(SelfHostedServerKind.SUBSONIC)
                    val url = obj.optString("serverUrl").trim()
                    if (url.isBlank()) continue
                    add(
                        SelfHostedMusicServer(
                            id = obj.optString("id").ifBlank { "srv_${UUID.randomUUID().toString().take(8)}" },
                            name = obj.optString("name", kind.label).ifBlank { kind.label },
                            kind = kind,
                            serverUrl = url,
                            username = obj.optString("username", ""),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMs }
        }.getOrDefault(emptyList())
    }

    suspend fun saveServer(server: SelfHostedMusicServer, secret: String): Result<SelfHostedMusicServer> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = normalizeHttpUrl(server.serverUrl)
                require(cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
                    "Enter a valid HTTP or HTTPS server URL"
                }
                val clean = server.copy(
                    name = server.name.trim().ifBlank { server.kind.label }.take(48),
                    serverUrl = cleanUrl,
                    username = server.username.trim().take(80)
                )
                val all = loadServers().filterNot { it.id == clean.id }.toMutableList()
                all.add(0, clean)
                persistServers(all)
                if (secret.isNotBlank()) {
                    vault.saveSecret(clean.id, secret.trim(), persistToVault = true)
                }
                clean
            }
        }

    suspend fun deleteServer(serverId: String) = withContext(Dispatchers.IO) {
        val remaining = loadServers().filterNot { it.id == serverId }
        persistServers(remaining)
        vault.removeSecret(serverId)
    }

    suspend fun fetchPlayableTracks(server: SelfHostedMusicServer): Result<RemoteMusicTrackResult> =
        withContext(Dispatchers.IO) {
            val secret = vault.getSecret(server.id)
            when (server.kind) {
                SelfHostedServerKind.DIRECT_STREAM -> {
                    val uri = runCatching { Uri.parse(server.serverUrl) }.getOrNull()
                        ?: return@withContext Result.failure(IllegalArgumentException("Invalid stream URL"))
                    val ext = server.serverUrl.substringBefore('?').substringAfterLast('.', "mp3")
                        .lowercase(Locale.ROOT)
                        .takeIf { it.length in 2..5 } ?: "mp3"
                    val node = FileNode(
                        id = "stream:${server.id}",
                        name = "${server.name}.$ext",
                        path = server.serverUrl,
                        uri = uri,
                        isDirectory = false,
                        sizeBytes = 0L,
                        lastModifiedMillis = System.currentTimeMillis(),
                        mimeType = "audio/*",
                        extension = ext,
                        category = FileCategory.AUDIO,
                        backend = BackendType.SAF
                    )
                    Result.success(
                        RemoteMusicTrackResult(
                            serverId = server.id,
                            serverName = server.name,
                            tracks = listOf(node),
                            statusMessage = "Stream ready"
                        )
                    )
                }
                SelfHostedServerKind.SUBSONIC -> fetchSubsonicTracks(server, secret)
                SelfHostedServerKind.JELLYFIN -> fetchJellyfinTracks(server, secret)
            }
        }

    private fun fetchSubsonicTracks(server: SelfHostedMusicServer, password: String): Result<RemoteMusicTrackResult> =
        runCatching {
            require(server.username.isNotBlank() && password.isNotBlank()) {
                "Username and password are required for Subsonic / Navidrome"
            }
            val salt = UUID.randomUUID().toString().replace("-", "").take(10)
            val token = md5Hex(password + salt)
            val authQuery = buildString {
                append("u=").append(urlEncode(server.username))
                append("&t=").append(token)
                append("&s=").append(salt)
                append("&v=1.16.1&c=PaneVault&f=json")
            }
            val listUrl = "${server.serverUrl}/rest/getRandomSongs.view?size=40&$authQuery"
            val body = httpGetJson(listUrl)
            val response = JSONObject(body).optJSONObject("subsonic-response")
                ?: error("Unexpected response from Subsonic server")
            if (response.optString("status") != "ok") {
                val errMsg = response.optJSONObject("error")?.optString("message")
                error(errMsg?.ifBlank { null } ?: "Subsonic authentication failed")
            }
            val songs = response.optJSONObject("randomSongs")?.optJSONArray("song") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until songs.length()) {
                    val s = songs.optJSONObject(i) ?: continue
                    val id = s.optString("id")
                    if (id.isBlank()) continue
                    val title = s.optString("title", "Track ${i + 1}")
                    val artist = s.optString("artist", "")
                    val ext = s.optString("suffix", "mp3").ifBlank { "mp3" }.lowercase(Locale.ROOT)
                    val displayName = if (artist.isNotBlank()) "$artist - $title.$ext" else "$title.$ext"
                    val streamUrl = "${server.serverUrl}/rest/stream.view?id=${urlEncode(id)}&$authQuery"
                    add(
                        FileNode(
                            id = "subsonic:${server.id}:$id",
                            name = displayName,
                            path = streamUrl,
                            uri = Uri.parse(streamUrl),
                            isDirectory = false,
                            sizeBytes = s.optLong("size", 0L),
                            lastModifiedMillis = System.currentTimeMillis(),
                            mimeType = s.optString("contentType", "audio/*"),
                            extension = ext,
                            category = FileCategory.AUDIO,
                            backend = BackendType.SAF
                        )
                    )
                }
            }
            RemoteMusicTrackResult(
                serverId = server.id,
                serverName = server.name,
                tracks = tracks,
                statusMessage = "Loaded ${tracks.size} tracks from ${server.name}"
            )
        }

    private fun fetchJellyfinTracks(server: SelfHostedMusicServer, apiKey: String): Result<RemoteMusicTrackResult> =
        runCatching {
            require(apiKey.isNotBlank()) { "API Key is required for Jellyfin / Emby" }
            val queryUrl = "${server.serverUrl}/Items?IncludeItemTypes=Audio&Recursive=true&Limit=40&Fields=MediaSources"
            val body = httpGetJson(queryUrl, mapOf("X-Emby-Token" to apiKey))
            val items = JSONObject(body).optJSONArray("Items") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val id = item.optString("Id")
                    if (id.isBlank()) continue
                    val title = item.optString("Name", "Track ${i + 1}")
                    val artist = item.optJSONArray("Artists")?.optString(0).orEmpty()
                    val container = item.optJSONArray("MediaSources")
                        ?.optJSONObject(0)
                        ?.optString("Container", "mp3")
                        ?.ifBlank { "mp3" }
                        ?.lowercase(Locale.ROOT) ?: "mp3"
                    val displayName = if (artist.isNotBlank()) "$artist - $title.$container" else "$title.$container"
                    val streamUrl = "${server.serverUrl}/Audio/${urlEncode(id)}/stream?static=true&api_key=${urlEncode(apiKey)}"
                    add(
                        FileNode(
                            id = "jellyfin:${server.id}:$id",
                            name = displayName,
                            path = streamUrl,
                            uri = Uri.parse(streamUrl),
                            isDirectory = false,
                            sizeBytes = 0L,
                            lastModifiedMillis = System.currentTimeMillis(),
                            mimeType = "audio/*",
                            extension = container,
                            category = FileCategory.AUDIO,
                            backend = BackendType.SAF
                        )
                    )
                }
            }
            RemoteMusicTrackResult(
                serverId = server.id,
                serverName = server.name,
                tracks = tracks,
                statusMessage = "Loaded ${tracks.size} tracks from ${server.name}"
            )
        }

    private fun httpGetJson(urlString: String, headers: Map<String, String> = emptyMap()): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 9_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("Server returned HTTP $code")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun persistServers(servers: List<SelfHostedMusicServer>) {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("kind", s.kind.name)
                    put("serverUrl", s.serverUrl)
                    put("username", s.username)
                    put("createdAtMs", s.createdAtMs)
                }
            )
        }
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (storeFile.exists()) storeFile.delete()
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
