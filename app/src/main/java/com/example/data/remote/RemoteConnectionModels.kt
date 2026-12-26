package com.example.data.remote

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class RemoteProtocol(val label: String, val defaultPort: Int) {
    WEBDAV("WebDAV (HTTPS/HTTP)", 443),
    FTP("FTP", 21),
    CLOUD_SAF("Cloud App Drive (System Auth)", 443),
    GOOGLE_DRIVE_API("Google Drive API", 443),
    ONEDRIVE_API("OneDrive Graph API", 443),
    DROPBOX_API("Dropbox API", 443),
    BOX_API("Box API", 443);

    val isApiBearerToken: Boolean
        get() = this == GOOGLE_DRIVE_API || this == ONEDRIVE_API || this == DROPBOX_API || this == BOX_API

    val isCloudProvider: Boolean
        get() = this == CLOUD_SAF || isApiBearerToken
}

enum class CloudProviderCategory(val label: String) {
    ALL("All"),
    CLOUD_DRIVE("Cloud Drives"),
    SELF_HOSTED("Nextcloud & NAS"),
    CUSTOM("FTP / Custom")
}

enum class CloudProviderId(
    val displayName: String,
    val subtitle: String,
    val category: CloudProviderCategory,
    val defaultProtocol: RemoteProtocol,
    val supportsSystemCloudAppLink: Boolean,
    val defaultHost: String = "",
    val defaultPort: Int = 443,
    val defaultBasePath: String = "/",
    val defaultUseTls: Boolean = true,
    val requiresCustomHost: Boolean = false,
    val authHint: String = ""
) {
    GOOGLE_DRIVE(
        displayName = "Google Drive",
        subtitle = "Link via Drive app (persistent) or OAuth Bearer token",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.CLOUD_SAF,
        supportsSystemCloudAppLink = true,
        defaultHost = "www.googleapis.com",
        defaultBasePath = "root",
        authHint = "Use 'Link Cloud App Drive' to pick your signed-in Google Drive folder, or enter a Google Drive API OAuth2 access token."
    ),
    ONEDRIVE(
        displayName = "Microsoft OneDrive",
        subtitle = "Link via OneDrive app (persistent) or Graph API token",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.CLOUD_SAF,
        supportsSystemCloudAppLink = true,
        defaultHost = "graph.microsoft.com",
        defaultBasePath = "root",
        authHint = "Use 'Link Cloud App Drive' for your signed-in OneDrive folder, or enter a Microsoft Graph access token."
    ),
    DROPBOX(
        displayName = "Dropbox",
        subtitle = "Link via Dropbox app (persistent) or Dropbox API v2 token",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.CLOUD_SAF,
        supportsSystemCloudAppLink = true,
        defaultHost = "api.dropboxapi.com",
        defaultBasePath = "",
        authHint = "Use 'Link Cloud App Drive' for your signed-in Dropbox folder, or enter a Dropbox OAuth2 access token."
    ),
    BOX(
        displayName = "Box",
        subtitle = "Link via Box app (persistent) or Box API v2 token",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.CLOUD_SAF,
        supportsSystemCloudAppLink = true,
        defaultHost = "api.box.com",
        defaultBasePath = "0",
        authHint = "Use 'Link Cloud App Drive' for your signed-in Box folder, or enter a Box developer/OAuth2 access token."
    ),
    PCLOUD(
        displayName = "pCloud",
        subtitle = "Direct WebDAV HTTPS (webdav.pcloud.com) or pCloud app link",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "webdav.pcloud.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authHint = "Enter your pCloud email & password (or ewebdav.pcloud.com for EU region), or link via pCloud Android Drive."
    ),
    MEGA(
        displayName = "MEGA",
        subtitle = "Encrypted cloud storage linked via MEGA Android Drive",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.CLOUD_SAF,
        supportsSystemCloudAppLink = true,
        defaultHost = "mega.nz",
        defaultBasePath = "/",
        authHint = "Tap 'Link Cloud App Drive' and choose MEGA from the system storage drawer for persistent access."
    ),
    NEXTCLOUD(
        displayName = "Nextcloud",
        subtitle = "Self-hosted WebDAV (/remote.php/dav/files/<user>/)",
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/remote.php/dav/files/",
        requiresCustomHost = true,
        authHint = "Enter your Nextcloud server host, username, and App Password (recommended in Nextcloud Security settings)."
    ),
    OWNCLOUD(
        displayName = "ownCloud",
        subtitle = "Self-hosted WebDAV (/remote.php/dav/files/<user>/)",
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/remote.php/dav/files/",
        requiresCustomHost = true,
        authHint = "Enter your ownCloud host, username, and password/app token."
    ),
    YANDEX_DISK(
        displayName = "Yandex Disk",
        subtitle = "Direct WebDAV HTTPS (webdav.yandex.com)",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.yandex.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authHint = "Sign in with your Yandex username and Yandex App Password for WebDAV."
    ),
    KOOFR(
        displayName = "Koofr",
        subtitle = "Direct WebDAV HTTPS (app.koofr.net/dav/Koofr)",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "app.koofr.net",
        defaultPort = 443,
        defaultBasePath = "/dav/Koofr",
        authHint = "Use your Koofr email and an App Password generated in Koofr Preferences -> Password."
    ),
    FOUR_SHARED(
        displayName = "4shared",
        subtitle = "Direct WebDAV HTTPS (webdav.4shared.com)",
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.4shared.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authHint = "Sign in with your 4shared account email and password."
    ),
    CUSTOM(
        displayName = "Custom WebDAV / FTP / NAS",
        subtitle = "Synology, QNAP, Apache/Nginx WebDAV, or FTP server",
        category = CloudProviderCategory.CUSTOM,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/",
        requiresCustomHost = true,
        authHint = "Configure any WebDAV (HTTP/HTTPS) or FTP host, port, and login credentials."
    )
}

val POPULAR_CLOUD_PROVIDERS: List<CloudProviderId> = CloudProviderId.entries

/**
 * Saved remote/cloud drive profile. Passwords and access tokens are persisted ONLY inside
 * [RemoteCredentialVault] encrypted by Android Keystore when [rememberLogin] is true.
 */
@Immutable
data class RemoteProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val protocol: RemoteProtocol = RemoteProtocol.WEBDAV,
    val host: String = "",
    val port: Int = protocol.defaultPort,
    val basePath: String = "/",
    val username: String = "",
    val useTls: Boolean = protocol == RemoteProtocol.WEBDAV || protocol.isCloudProvider,
    val providerId: CloudProviderId = CloudProviderId.CUSTOM,
    val safTreeUri: String = "",
    val rememberLogin: Boolean = true,
    val lastConnectedMillis: Long = 0L
) {
    fun normalizedBasePath(): String {
        val raw = basePath.trim()
        return when (protocol) {
            RemoteProtocol.GOOGLE_DRIVE_API -> raw.ifBlank { "root" }
            RemoteProtocol.ONEDRIVE_API -> raw.ifBlank { "root" }
            RemoteProtocol.BOX_API -> raw.ifBlank { "0" }
            RemoteProtocol.DROPBOX_API -> if (raw == "/" || raw.isBlank()) "" else if (raw.startsWith("/")) raw else "/$raw"
            RemoteProtocol.CLOUD_SAF -> safTreeUri.ifBlank { "/" }
            else -> {
                val p = raw.ifBlank { "/" }
                if (p.startsWith("/")) p else "/$p"
            }
        }
    }

    fun endpointSummary(): String {
        return when (protocol) {
            RemoteProtocol.CLOUD_SAF -> "${providerId.displayName} • Persistent Cloud App Link"
            RemoteProtocol.GOOGLE_DRIVE_API -> "Google Drive REST v3 (${username.ifBlank { "OAuth Token" }})"
            RemoteProtocol.ONEDRIVE_API -> "OneDrive Graph API (${username.ifBlank { "OAuth Token" }})"
            RemoteProtocol.DROPBOX_API -> "Dropbox API v2 (${username.ifBlank { "OAuth Token" }})"
            RemoteProtocol.BOX_API -> "Box Content API v2 (${username.ifBlank { "OAuth Token" }})"
            RemoteProtocol.WEBDAV -> {
                val scheme = if (useTls) "https" else "http"
                "$scheme://$host:$port${normalizedBasePath()}"
            }
            RemoteProtocol.FTP -> "ftp://$host:$port${normalizedBasePath()}"
        }
    }
}

@Immutable
data class RemoteEntry(
    val name: String,
    val remotePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long = 0L,
    val remoteId: String = "",
    val mimeType: String = ""
)

@Immutable
data class RemoteTransferProgress(
    val operation: String,
    val fileName: String,
    val bytesTransferred: Long,
    val totalBytes: Long
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}
