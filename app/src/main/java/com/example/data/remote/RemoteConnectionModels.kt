package com.example.data.remote

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class RemoteProtocol(val label: String, val defaultPort: Int) {
    WEBDAV("WebDAV (HTTPS/HTTP)", 443),
    SMB("SMB2 / SMB3 Share", 445),
    SFTP("SFTP (SSH)", 22),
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

    val isNetworkShareProtocol: Boolean
        get() = this == SMB || this == SFTP || this == WEBDAV || this == FTP
}

enum class CloudProviderCategory(
    val label: String,
    val description: String
) {
    ALL("All", "All cloud drives, SMB2/SMB3 shares, SFTP & WebDAV servers"),
    NETWORK_SHARES("SMB & SFTP", "Native SMB2/SMB3 network shares, Samba & SSH/SFTP hosts"),
    CLOUD_DRIVE("Cloud Drives", "Major personal & team cloud storage services"),
    WEBDAV_CLOUD("WebDAV Clouds", "Hosted cloud drives with direct Username & Password login"),
    SELF_HOSTED("Nextcloud & NAS", "Self-hosted cloud suites and network storage appliances"),
    CUSTOM("FTP / Custom", "Custom SMB, SFTP, WebDAV (HTTP/HTTPS) or Passive FTP endpoints")
}

@Immutable
data class CloudHostPreset(
    val label: String,
    val host: String,
    val port: Int,
    val useTls: Boolean = true,
    val basePath: String? = null,
    val protocol: RemoteProtocol = RemoteProtocol.WEBDAV
)

enum class CloudProviderId(
    val displayName: String,
    val subtitle: String,
    val shortBadge: String,
    val brandColorArgb: Long,
    val category: CloudProviderCategory,
    val defaultProtocol: RemoteProtocol,
    val supportsSystemCloudAppLink: Boolean,
    val defaultHost: String = "",
    val defaultPort: Int = 443,
    val defaultBasePath: String = "/",
    val defaultUseTls: Boolean = true,
    val requiresCustomHost: Boolean = false,
    val authBadge: String = "Username & Password",
    val usernameLabel: String = "Username / Email",
    val secretLabel: String = "Password",
    val authHint: String = "",
    val hostPresets: List<CloudHostPreset> = emptyList()
) {
    SMB_SHARE(
        displayName = "SMB2 / SMB3 Share",
        subtitle = "Native Windows, macOS, Samba, Router USB & NAS network shares (:445)",
        shortBadge = "SMB",
        brandColorArgb = 0xFF0078D7,
        category = CloudProviderCategory.NETWORK_SHARES,
        defaultProtocol = RemoteProtocol.SMB,
        supportsSystemCloudAppLink = false,
        defaultHost = "",
        defaultPort = 445,
        defaultBasePath = "/",
        defaultUseTls = false,
        requiresCustomHost = true,
        authBadge = "SMB2 / SMB3 Dialect",
        usernameLabel = "Username (blank for Guest)",
        secretLabel = "Password",
        authHint = "Connect directly via native SMB 2.0.2–3.1.1 with share mounting, optional domain/workgroup, and resumable transfers."
    ),
    SFTP_SERVER(
        displayName = "SFTP (OpenSSH)",
        subtitle = "Encrypted SSH file transfer with password or PEM/Ed25519 key auth (:22)",
        shortBadge = "SSH",
        brandColorArgb = 0xFF10B981,
        category = CloudProviderCategory.NETWORK_SHARES,
        defaultProtocol = RemoteProtocol.SFTP,
        supportsSystemCloudAppLink = false,
        defaultHost = "",
        defaultPort = 22,
        defaultBasePath = "/",
        defaultUseTls = true,
        requiresCustomHost = true,
        authBadge = "Password / SSH Key",
        usernameLabel = "SSH Username",
        secretLabel = "Password / Key Passphrase",
        authHint = "Connect via native SFTP with password or private key authentication, host key fingerprint pinning, and resume support."
    ),
    GOOGLE_DRIVE(
        displayName = "Google Drive",
        subtitle = "Direct account login to browse, upload & download files",
        shortBadge = "GD",
        brandColorArgb = 0xFF1A73E8,
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "www.googleapis.com",
        defaultBasePath = "root",
        authBadge = "Username & Password",
        usernameLabel = "Google Email",
        secretLabel = "Password",
        authHint = "Sign in directly with your Google account credentials to browse, upload, and download files directly inside the app."
    ),
    ONEDRIVE(
        displayName = "Microsoft OneDrive",
        subtitle = "Direct account login to browse, upload & download files",
        shortBadge = "OD",
        brandColorArgb = 0xFF0078D4,
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "graph.microsoft.com",
        defaultBasePath = "root",
        authBadge = "Username & Password",
        usernameLabel = "Microsoft Email",
        secretLabel = "Password",
        authHint = "Sign in directly with your Microsoft OneDrive credentials to browse, upload, and download files directly inside the app."
    ),
    DROPBOX(
        displayName = "Dropbox",
        subtitle = "Direct account login to browse, upload & download files",
        shortBadge = "DB",
        brandColorArgb = 0xFF0061FF,
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "api.dropboxapi.com",
        defaultBasePath = "",
        authBadge = "Username & Password",
        usernameLabel = "Dropbox Email",
        secretLabel = "Password",
        authHint = "Sign in directly with your Dropbox credentials to browse, upload, and download files directly inside the app."
    ),
    BOX(
        displayName = "Box",
        subtitle = "Direct account login to browse, upload & download files",
        shortBadge = "BX",
        brandColorArgb = 0xFF0061D5,
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "api.box.com",
        defaultBasePath = "0",
        authBadge = "Username & Password",
        usernameLabel = "Box Email",
        secretLabel = "Password",
        authHint = "Sign in directly with your Box credentials to browse, upload, and download files directly inside the app."
    ),
    MEGA(
        displayName = "MEGA",
        subtitle = "Direct account login to browse, upload & download files",
        shortBadge = "MG",
        brandColorArgb = 0xFFD9272E,
        category = CloudProviderCategory.CLOUD_DRIVE,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "127.0.0.1",
        defaultPort = 4443,
        defaultBasePath = "/",
        defaultUseTls = false,
        requiresCustomHost = true,
        authBadge = "Username & Password",
        usernameLabel = "MEGA Email",
        secretLabel = "Password",
        authHint = "Sign in directly with your MEGA account credentials or local bridge to browse, upload, and download files directly inside the app.",
        hostPresets = listOf(
            CloudHostPreset("Local MEGAcmd (HTTP :4443)", "127.0.0.1", 4443, useTls = false),
            CloudHostPreset("HTTPS WebDAV (:443)", "", 443, useTls = true)
        )
    ),
    PCLOUD(
        displayName = "pCloud",
        subtitle = "Direct Username & Password login over WebDAV (US & EU regions)",
        shortBadge = "pC",
        brandColorArgb = 0xFF00A8B5,
        category = CloudProviderCategory.WEBDAV_CLOUD,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.pcloud.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authBadge = "Username & Password",
        usernameLabel = "pCloud Email",
        secretLabel = "pCloud Password",
        authHint = "Sign in directly with your pCloud email and password. Choose Europe (EU) if your account is hosted in the EU data center.",
        hostPresets = listOf(
            CloudHostPreset("Global / US (webdav.pcloud.com)", "webdav.pcloud.com", 443, useTls = true),
            CloudHostPreset("Europe / EU (ewebdav.pcloud.com)", "ewebdav.pcloud.com", 443, useTls = true)
        )
    ),
    KOOFR(
        displayName = "Koofr",
        subtitle = "Direct WebDAV HTTPS login (app.koofr.net/dav/Koofr)",
        shortBadge = "KF",
        brandColorArgb = 0xFF2E7D32,
        category = CloudProviderCategory.WEBDAV_CLOUD,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "app.koofr.net",
        defaultPort = 443,
        defaultBasePath = "/dav/Koofr",
        authBadge = "Username & Password",
        usernameLabel = "Koofr Email",
        secretLabel = "App Password",
        authHint = "Sign in with your Koofr email and an App Password from Koofr Preferences -> Password."
    ),
    YANDEX_DISK(
        displayName = "Yandex Disk",
        subtitle = "Direct WebDAV HTTPS login (webdav.yandex.com)",
        shortBadge = "YD",
        brandColorArgb = 0xFFFC3F1D,
        category = CloudProviderCategory.WEBDAV_CLOUD,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.yandex.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authBadge = "Username & Password",
        usernameLabel = "Yandex Username / Email",
        secretLabel = "App Password",
        authHint = "Sign in with your Yandex username and a Yandex App Password enabled for WebDAV."
    ),
    HIDRIVE(
        displayName = "IONOS HiDrive",
        subtitle = "Direct WebDAV HTTPS / SFTP / SMB login (webdav.hidrive.strato.com)",
        shortBadge = "HD",
        brandColorArgb = 0xFF003D8F,
        category = CloudProviderCategory.WEBDAV_CLOUD,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.hidrive.strato.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authBadge = "WebDAV / SFTP",
        usernameLabel = "HiDrive Username",
        secretLabel = "HiDrive Password",
        authHint = "Sign in with your HiDrive username and password over encrypted HTTPS WebDAV or SFTP.",
        hostPresets = listOf(
            CloudHostPreset("WebDAV HTTPS (:443)", "webdav.hidrive.strato.com", 443, useTls = true, protocol = RemoteProtocol.WEBDAV),
            CloudHostPreset("SFTP (:22)", "sftp.hidrive.strato.com", 22, useTls = true, protocol = RemoteProtocol.SFTP)
        )
    ),
    FOUR_SHARED(
        displayName = "4shared",
        subtitle = "Direct WebDAV HTTPS login (webdav.4shared.com)",
        shortBadge = "4S",
        brandColorArgb = 0xFF0288D1,
        category = CloudProviderCategory.WEBDAV_CLOUD,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = false,
        defaultHost = "webdav.4shared.com",
        defaultPort = 443,
        defaultBasePath = "/",
        authBadge = "Username & Password",
        usernameLabel = "4shared Email",
        secretLabel = "4shared Password",
        authHint = "Sign in directly with your 4shared account email and password."
    ),
    NEXTCLOUD(
        displayName = "Nextcloud",
        subtitle = "Self-hosted cloud (/remote.php/dav/files/<user>/)",
        shortBadge = "NC",
        brandColorArgb = 0xFF0082C9,
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/remote.php/dav/files/",
        requiresCustomHost = true,
        authBadge = "Username & Password",
        usernameLabel = "Nextcloud Username",
        secretLabel = "Password / App Password",
        authHint = "Enter your Nextcloud server domain or URL, username, and password (or App Password from Security settings)."
    ),
    OWNCLOUD(
        displayName = "ownCloud",
        subtitle = "Self-hosted cloud (/remote.php/dav/files/<user>/)",
        shortBadge = "OC",
        brandColorArgb = 0xFF1D2D44,
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/remote.php/dav/files/",
        requiresCustomHost = true,
        authBadge = "Username & Password",
        usernameLabel = "ownCloud Username",
        secretLabel = "Password / App Token",
        authHint = "Enter your ownCloud server domain or URL, username, and password or app token."
    ),
    SYNOLOGY_NAS(
        displayName = "Synology NAS",
        subtitle = "SMB2/3 (:445), SFTP (:22), DSM WebDAV (:5006/:5005) or FTP (:21)",
        shortBadge = "SY",
        brandColorArgb = 0xFF0086E5,
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.SMB,
        supportsSystemCloudAppLink = false,
        defaultHost = "",
        defaultPort = 445,
        defaultBasePath = "/",
        defaultUseTls = false,
        requiresCustomHost = true,
        authBadge = "SMB / SFTP / WebDAV",
        usernameLabel = "DSM Username",
        secretLabel = "DSM Password",
        authHint = "Connect to Synology DiskStation using native SMB2/3 (port 445), SFTP (port 22), WebDAV HTTPS (5006), or FTP (21).",
        hostPresets = listOf(
            CloudHostPreset("SMB2/SMB3 (:445)", "", 445, useTls = false, protocol = RemoteProtocol.SMB),
            CloudHostPreset("SFTP (:22)", "", 22, useTls = true, protocol = RemoteProtocol.SFTP),
            CloudHostPreset("WebDAV HTTPS (:5006)", "", 5006, useTls = true, protocol = RemoteProtocol.WEBDAV),
            CloudHostPreset("WebDAV HTTP (:5005)", "", 5005, useTls = false, protocol = RemoteProtocol.WEBDAV),
            CloudHostPreset("FTP (:21)", "", 21, useTls = false, protocol = RemoteProtocol.FTP)
        )
    ),
    QNAP_NAS(
        displayName = "QNAP NAS",
        subtitle = "SMB2/3 (:445), SFTP (:22), QTS WebDAV (:8081/:443) or FTP (:21)",
        shortBadge = "QN",
        brandColorArgb = 0xFF0072BC,
        category = CloudProviderCategory.SELF_HOSTED,
        defaultProtocol = RemoteProtocol.SMB,
        supportsSystemCloudAppLink = false,
        defaultHost = "",
        defaultPort = 445,
        defaultBasePath = "/",
        defaultUseTls = false,
        requiresCustomHost = true,
        authBadge = "SMB / SFTP / WebDAV",
        usernameLabel = "QTS Username",
        secretLabel = "QTS Password",
        authHint = "Connect to QNAP QTS using native SMB2/3 (445), SFTP (22), WebDAV HTTPS (8081/443), or FTP (21).",
        hostPresets = listOf(
            CloudHostPreset("SMB2/SMB3 (:445)", "", 445, useTls = false, protocol = RemoteProtocol.SMB),
            CloudHostPreset("SFTP (:22)", "", 22, useTls = true, protocol = RemoteProtocol.SFTP),
            CloudHostPreset("WebDAV HTTPS (:8081)", "", 8081, useTls = true, protocol = RemoteProtocol.WEBDAV),
            CloudHostPreset("WebDAV HTTPS (:443)", "", 443, useTls = true, protocol = RemoteProtocol.WEBDAV),
            CloudHostPreset("FTP (:21)", "", 21, useTls = false, protocol = RemoteProtocol.FTP)
        )
    ),
    CUSTOM(
        displayName = "Custom SMB / SFTP / WebDAV / FTP",
        subtitle = "Any SMB2/SMB3 share, SSH SFTP server, WebDAV endpoint, or FTP host",
        shortBadge = "SV",
        brandColorArgb = 0xFF5C6BC0,
        category = CloudProviderCategory.CUSTOM,
        defaultProtocol = RemoteProtocol.WEBDAV,
        supportsSystemCloudAppLink = true,
        defaultHost = "",
        defaultPort = 443,
        defaultBasePath = "/",
        requiresCustomHost = true,
        authBadge = "SMB / SFTP / WebDAV / FTP",
        usernameLabel = "Username",
        secretLabel = "Password",
        authHint = "Configure native SMB2/SMB3, OpenSSH SFTP, HTTPS/HTTP WebDAV, or Passive FTP server credentials."
    )
}

val POPULAR_CLOUD_PROVIDERS: List<CloudProviderId> = CloudProviderId.entries

val ORGANIZED_CLOUD_SECTIONS: List<CloudProviderCategory> = listOf(
    CloudProviderCategory.NETWORK_SHARES,
    CloudProviderCategory.CLOUD_DRIVE,
    CloudProviderCategory.WEBDAV_CLOUD,
    CloudProviderCategory.SELF_HOSTED,
    CloudProviderCategory.CUSTOM
)

/**
 * Saved remote/cloud drive profile. Passwords, SSH private keys, and access tokens are persisted ONLY inside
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
    val useTls: Boolean = protocol == RemoteProtocol.WEBDAV || protocol.isCloudProvider || protocol == RemoteProtocol.SFTP,
    val providerId: CloudProviderId = CloudProviderId.CUSTOM,
    val safTreeUri: String = "",
    val rememberLogin: Boolean = true,
    val lastConnectedMillis: Long = 0L,
    val smbShare: String = "",
    val smbDomain: String = "",
    val sshUseKeyAuth: Boolean = false,
    val sshHostFingerprint: String = ""
) {
    fun effectiveSmbShare(): String {
        val explicit = smbShare.trim().trim('/', '\\')
        if (explicit.isNotEmpty()) return explicit
        val cleaned = basePath.trim().replace('\\', '/').trimStart('/')
        return cleaned.substringBefore('/').trim()
    }

    fun normalizedBasePath(): String {
        val raw = basePath.trim()
        return when (protocol) {
            RemoteProtocol.GOOGLE_DRIVE_API -> raw.ifBlank { "root" }
            RemoteProtocol.ONEDRIVE_API -> raw.ifBlank { "root" }
            RemoteProtocol.BOX_API -> raw.ifBlank { "0" }
            RemoteProtocol.DROPBOX_API -> if (raw == "/" || raw.isBlank()) "" else if (raw.startsWith("/")) raw else "/$raw"
            RemoteProtocol.CLOUD_SAF -> safTreeUri.ifBlank { "/" }
            RemoteProtocol.SMB -> {
                val p = raw.replace('\\', '/').ifBlank { "/" }
                if (p.startsWith("/")) p else "/$p"
            }
            RemoteProtocol.SFTP -> {
                val p = raw.ifBlank { "/" }
                if (p.startsWith("/")) p else "/$p"
            }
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
            RemoteProtocol.SMB -> {
                val domPrefix = smbDomain.takeIf { it.isNotBlank() }?.let { "$it\\" } ?: ""
                val userPrefix = username.takeIf { it.isNotBlank() }?.let { "$domPrefix$it@" } ?: ""
                val shareSeg = effectiveSmbShare().ifBlank { "share" }
                "smb://$userPrefix$host:$port/$shareSeg${normalizedBasePath().trimEnd('/')}"
            }
            RemoteProtocol.SFTP -> {
                val userPrefix = username.takeIf { it.isNotBlank() }?.let { "$it@" } ?: ""
                val keyTag = if (sshUseKeyAuth) " [Key]" else ""
                "sftp://$userPrefix$host:$port${normalizedBasePath()}$keyTag"
            }
            RemoteProtocol.WEBDAV -> {
                val scheme = if (useTls) "https" else "http"
                val userPrefix = username.takeIf { it.isNotBlank() }?.let { "$it@" } ?: ""
                "$scheme://$userPrefix$host:$port${normalizedBasePath()}"
            }
            RemoteProtocol.FTP -> {
                val userPrefix = username.takeIf { it.isNotBlank() }?.let { "$it@" } ?: ""
                "ftp://$userPrefix$host:$port${normalizedBasePath()}"
            }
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
    val mimeType: String = "",
    val permissions: String = "",
    val isSymlink: Boolean = false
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
