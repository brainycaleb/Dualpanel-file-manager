package com.example.data.remote

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class RemoteProtocol(val label: String, val defaultPort: Int) {
    WEBDAV("WebDAV (HTTP/HTTPS)", 443),
    FTP("FTP", 21)
}

/**
 * Saved remote server profile. Passwords are intentionally NOT persisted to plain JSON;
 * they live only in memory for the current session.
 */
@Immutable
data class RemoteProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val protocol: RemoteProtocol = RemoteProtocol.WEBDAV,
    val host: String,
    val port: Int = protocol.defaultPort,
    val basePath: String = "/",
    val username: String = "",
    val useTls: Boolean = protocol == RemoteProtocol.WEBDAV
) {
    fun normalizedBasePath(): String {
        val raw = basePath.trim().ifBlank { "/" }
        return if (raw.startsWith("/")) raw else "/$raw"
    }

    fun endpointSummary(): String {
        val scheme = when (protocol) {
            RemoteProtocol.WEBDAV -> if (useTls) "https" else "http"
            RemoteProtocol.FTP -> "ftp"
        }
        return "$scheme://$host:$port${normalizedBasePath()}"
    }
}

@Immutable
data class RemoteEntry(
    val name: String,
    val remotePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long = 0L
)
