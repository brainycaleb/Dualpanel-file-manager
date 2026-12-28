package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.FileClassifier
import com.example.data.ops.FileEngineSafety
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Unified remote & cloud storage transport client:
 * - WebDAV over HTTP/HTTPS (Nextcloud, ownCloud, pCloud, Yandex Disk, Koofr, 4shared, NAS)
 * - Passive FTP
 * - Google Drive REST API v3, Microsoft OneDrive Graph API v1.0, Dropbox API v2, Box API v2.0
 * - Persistent Android Cloud Document Providers (via [SafCloudDriveClient])
 */
object RemoteStorageClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_HEADER_LINE_BYTES = 16 * 1024
    private const val MAX_REDIRECTS = 3

    data class NormalizedEndpoint(
        val host: String,
        val port: Int,
        val basePath: String,
        val useTls: Boolean
    )

    fun normalizeServerEndpoint(
        rawHost: String,
        currentPort: Int,
        currentBasePath: String,
        currentUseTls: Boolean,
        protocol: RemoteProtocol
    ): NormalizedEndpoint {
        val cleaned = sanitizeControlChars(rawHost).trim()
        if (cleaned.isEmpty()) {
            return NormalizedEndpoint("", currentPort.coerceIn(1, 65535), currentBasePath, currentUseTls)
        }
        val candidateUri = if (cleaned.contains("://")) {
            runCatching { URI(cleaned) }.getOrNull()
        } else if (cleaned.contains("/") || cleaned.contains(":")) {
            val defaultScheme = when {
                protocol == RemoteProtocol.SMB -> "smb"
                protocol == RemoteProtocol.SFTP -> "sftp"
                protocol == RemoteProtocol.FTP -> "ftp"
                currentUseTls -> "https"
                else -> "http"
            }
            runCatching { URI("$defaultScheme://$cleaned") }.getOrNull()
        } else {
            null
        }
        if (candidateUri != null && !candidateUri.host.isNullOrBlank()) {
            val scheme = candidateUri.scheme?.lowercase(Locale.ROOT)
            val resolvedTls = when (scheme) {
                "https", "ftps", "davs", "sftp", "ssh" -> true
                "http", "ftp", "dav", "smb" -> false
                else -> currentUseTls
            }
            val resolvedPort = if (candidateUri.port in 1..65535) {
                candidateUri.port
            } else if (cleaned.contains("://")) {
                when (scheme) {
                    "https", "davs" -> 443
                    "http", "dav" -> 80
                    "ftp" -> 21
                    "smb" -> 445
                    "sftp", "ssh" -> 22
                    else -> currentPort.coerceIn(1, 65535)
                }
            } else {
                currentPort.coerceIn(1, 65535)
            }
            val urlPath = candidateUri.rawPath?.trim().orEmpty()
            val resolvedPath = if (urlPath.isNotEmpty() && urlPath != "/") urlPath else currentBasePath
            return NormalizedEndpoint(
                host = candidateUri.host,
                port = resolvedPort,
                basePath = resolvedPath,
                useTls = if (protocol == RemoteProtocol.FTP || protocol == RemoteProtocol.SMB) false else resolvedTls
            )
        }
        val plainHost = cleaned.trimEnd('/')
        return NormalizedEndpoint(
            host = plainHost,
            port = currentPort.coerceIn(1, 65535),
            basePath = currentBasePath,
            useTls = if (protocol == RemoteProtocol.FTP || protocol == RemoteProtocol.SMB) false else currentUseTls
        )
    }

    fun sanitizeFileName(raw: String): String {
        val stripped = sanitizeControlChars(raw)
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
        return stripped.takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "file_${System.currentTimeMillis()}"
    }

    fun resolveUniqueLocalFile(dir: File, desiredName: String): File {
        val clean = sanitizeFileName(desiredName)
        val base = clean.substringBeforeLast('.', clean)
        val ext = clean.substringAfterLast('.', "")
        var candidate = File(dir, clean)
        var index = 1
        while (candidate.exists() && index < 500) {
            val renamed = if (ext.isNotEmpty()) "$base ($index).$ext" else "$base ($index)"
            candidate = File(dir, renamed)
            index++
        }
        return candidate
    }

    suspend fun listDirectory(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        context: Context? = null,
        sshPrivateKey: String = "",
        onObservedSshFingerprint: (String) -> Unit = {}
    ): Result<List<RemoteEntry>> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            val ctx = context ?: return@withContext Result.failure(
                IllegalStateException("Context required for Cloud App Drive access")
            )
            return@withContext SafCloudDriveClient.listDirectory(ctx, profile, remotePath)
        }
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavList(profile, password, remotePath)
                RemoteProtocol.SMB -> SmbStorageTransport.listDirectory(profile, password, remotePath)
                RemoteProtocol.SFTP -> SftpStorageTransport.listDirectory(profile, password, remotePath, sshPrivateKey, onObservedSshFingerprint)
                RemoteProtocol.FTP -> ftpList(profile, password, remotePath)
                RemoteProtocol.GOOGLE_DRIVE_API -> googleDriveList(password, remotePath)
                RemoteProtocol.ONEDRIVE_API -> oneDriveList(password, remotePath)
                RemoteProtocol.DROPBOX_API -> dropboxList(password, remotePath)
                RemoteProtocol.BOX_API -> boxList(password, remotePath)
                RemoteProtocol.CLOUD_SAF -> error("Handled above")
            }.also {
                OperationLog.info("Remote", "Listed ${it.size} item(s) at ${profile.label}:$remotePath")
            }
        }.onFailure { err ->
            OperationLog.error("Remote", "List failed on ${profile.label}:$remotePath", err)
        }
    }

    suspend fun downloadFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destFile: File
    ): Result<File> = downloadEntryToFile(
        profile = profile,
        password = password,
        entry = RemoteEntry(
            name = sanitizeFileName(remotePath),
            remotePath = remotePath,
            isDirectory = false,
            sizeBytes = 0L,
            remoteId = remotePath
        ),
        destFile = destFile,
        context = null,
        onProgress = { _, _ -> }
    )

    suspend fun downloadEntryToFile(
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        destFile: File,
        context: Context? = null,
        sshPrivateKey: String = "",
        allowResume: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            val ctx = context ?: return@withContext Result.failure(
                IllegalStateException("Context required for Cloud App Drive download")
            )
            return@withContext SafCloudDriveClient.downloadFile(ctx, entry, destFile, onProgress)
        }
        runCatching {
            destFile.parentFile?.mkdirs()
            val deterministicResumeFile = File(destFile.parentFile ?: File("."), ".${destFile.name}${FileEngineSafety.PARTIAL_SUFFIX}")
            val staging = if (allowResume && (profile.protocol == RemoteProtocol.SMB || profile.protocol == RemoteProtocol.SFTP)) {
                deterministicResumeFile
            } else {
                FileEngineSafety.buildPartialStagingFile(destFile)
            }
            var promoted = false
            try {
                when (profile.protocol) {
                    RemoteProtocol.WEBDAV -> webDavDownload(profile, password, entry.remotePath, staging, entry.sizeBytes, onProgress)
                    RemoteProtocol.SMB -> {
                        val resumeOffset = if (allowResume && staging.exists()) staging.length() else 0L
                        SmbStorageTransport.downloadToFile(profile, password, entry.remotePath, staging, entry.sizeBytes, resumeOffset, onProgress)
                    }
                    RemoteProtocol.SFTP -> SftpStorageTransport.downloadToFile(
                        profile, password, entry.remotePath, staging, entry.sizeBytes, sshPrivateKey, allowResume, onProgress
                    )
                    RemoteProtocol.FTP -> ftpDownload(profile, password, entry.remotePath, staging, entry.sizeBytes, onProgress)
                    RemoteProtocol.GOOGLE_DRIVE_API -> googleDriveDownload(password, entry, staging, onProgress)
                    RemoteProtocol.ONEDRIVE_API -> oneDriveDownload(password, entry, staging, onProgress)
                    RemoteProtocol.DROPBOX_API -> dropboxDownload(password, entry, staging, onProgress)
                    RemoteProtocol.BOX_API -> boxDownload(password, entry, staging, onProgress)
                    RemoteProtocol.CLOUD_SAF -> error("Handled above")
                }
                if (destFile.exists()) destFile.delete()
                if (!staging.renameTo(destFile)) {
                    staging.copyTo(destFile, overwrite = true)
                    staging.delete()
                }
                promoted = true
                OperationLog.info("Remote", "Downloaded ${destFile.name} from ${profile.label}")
                destFile
            } finally {
                // Keep deterministic SMB/SFTP .pvpart file on failure so the user can resume from exact byte offset!
                if (!promoted && staging.exists() && !(allowResume && (profile.protocol == RemoteProtocol.SMB || profile.protocol == RemoteProtocol.SFTP))) {
                    runCatching { staging.delete() }
                }
            }
        }.onFailure { err ->
            OperationLog.error("Remote", "Download failed: ${entry.remotePath}", err)
        }
    }

    suspend fun downloadEntryToUri(
        context: Context,
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        destUri: Uri,
        sshPrivateKey: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            return@withContext SafCloudDriveClient.downloadToOutputUri(context, entry, destUri, onProgress)
        }
        runCatching {
            val tmpFile = File.createTempFile("pv_remote_dl_", ".part", context.cacheDir)
            try {
                downloadEntryToFile(
                    profile = profile,
                    password = password,
                    entry = entry,
                    destFile = tmpFile,
                    context = context,
                    sshPrivateKey = sshPrivateKey,
                    allowResume = false,
                    onProgress = onProgress
                ).getOrThrow()
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                    FileInputStream(tmpFile).use { inp -> inp.copyTo(out) }
                    out.flush()
                } ?: error("Cannot open destination URI for saving")
            } finally {
                runCatching { tmpFile.delete() }
            }
            Unit
        }
    }

    suspend fun uploadFile(
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        sourceFile: File,
        context: Context? = null,
        sshPrivateKey: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            val ctx = context ?: return@withContext Result.failure(
                IllegalStateException("Context required for Cloud App Drive upload")
            )
            return@withContext SafCloudDriveClient.uploadFromLocalFile(
                context = ctx,
                folderUriString = remoteDir.ifBlank { profile.safTreeUri },
                sourceFile = sourceFile,
                onProgress = onProgress
            )
        }
        runCatching {
            require(sourceFile.isFile) { "Source must be a file" }
            val cleanName = sanitizeFileName(sourceFile.name)
            val targetPath = joinRemotePath(remoteDir, cleanName)
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavUpload(profile, password, targetPath, sourceFile, onProgress)
                RemoteProtocol.SMB -> SmbStorageTransport.uploadFile(profile, password, targetPath, sourceFile, onProgress = onProgress)
                RemoteProtocol.SFTP -> SftpStorageTransport.uploadFile(profile, password, targetPath, sourceFile, sshPrivateKey, allowResume = true, onProgress = onProgress)
                RemoteProtocol.FTP -> ftpUpload(profile, password, targetPath, sourceFile, onProgress)
                RemoteProtocol.GOOGLE_DRIVE_API -> googleDriveUpload(password, remoteDir, cleanName, sourceFile, onProgress)
                RemoteProtocol.ONEDRIVE_API -> oneDriveUpload(password, remoteDir, cleanName, sourceFile, onProgress)
                RemoteProtocol.DROPBOX_API -> dropboxUpload(password, joinRemotePath(remoteDir, cleanName), sourceFile, onProgress)
                RemoteProtocol.BOX_API -> boxUpload(password, remoteDir, cleanName, sourceFile, onProgress)
                RemoteProtocol.CLOUD_SAF -> error("Handled above")
            }
            OperationLog.info("Remote", "Uploaded $cleanName to ${profile.label}:$remoteDir")
        }.onFailure { err ->
            OperationLog.error("Remote", "Upload failed: ${sourceFile.name}", err)
        }
    }

    suspend fun uploadFromUri(
        context: Context,
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        sourceUri: Uri,
        displayName: String,
        sizeBytes: Long,
        mimeType: String,
        sshPrivateKey: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanName = sanitizeFileName(displayName)
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            return@withContext SafCloudDriveClient.uploadFromUri(
                context = context,
                folderUriString = remoteDir.ifBlank { profile.safTreeUri },
                sourceUri = sourceUri,
                displayName = cleanName,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                onProgress = onProgress
            )
        }
        runCatching {
            val staging = File(context.cacheDir, "pv_remote_up_${System.currentTimeMillis()}_$cleanName")
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                    FileOutputStream(staging).use { out -> inp.copyTo(out) }
                } ?: error("Cannot read selected file $cleanName")
                uploadFile(profile, password, remoteDir, staging, context, sshPrivateKey, onProgress).getOrThrow()
            } finally {
                runCatching { staging.delete() }
            }
            Unit
        }
    }

    suspend fun createDirectory(
        profile: RemoteProfile,
        password: String,
        parentDir: String,
        folderName: String,
        context: Context? = null,
        sshPrivateKey: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            val ctx = context ?: return@withContext Result.failure(
                IllegalStateException("Context required for Cloud App Drive folder creation")
            )
            return@withContext SafCloudDriveClient.createDirectory(
                context = ctx,
                folderUriString = parentDir.ifBlank { profile.safTreeUri },
                folderName = folderName
            )
        }
        runCatching {
            val cleanName = sanitizeSingleSegment(folderName)
            require(cleanName.isNotEmpty()) { "Folder name cannot be empty" }
            val targetPath = joinRemotePath(parentDir, cleanName)
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavMkcol(profile, password, targetPath)
                RemoteProtocol.SMB -> SmbStorageTransport.createDirectory(profile, password, targetPath)
                RemoteProtocol.SFTP -> SftpStorageTransport.createDirectory(profile, password, targetPath, sshPrivateKey)
                RemoteProtocol.FTP -> ftpMkdir(profile, password, targetPath)
                RemoteProtocol.GOOGLE_DRIVE_API -> googleDriveCreateFolder(password, parentDir, cleanName)
                RemoteProtocol.ONEDRIVE_API -> oneDriveCreateFolder(password, parentDir, cleanName)
                RemoteProtocol.DROPBOX_API -> dropboxCreateFolder(password, targetPath)
                RemoteProtocol.BOX_API -> boxCreateFolder(password, parentDir, cleanName)
                RemoteProtocol.CLOUD_SAF -> error("Handled above")
            }
            OperationLog.info("Remote", "Created folder $cleanName on ${profile.label}")
        }.onFailure { err ->
            OperationLog.error("Remote", "Create folder failed: $folderName", err)
        }
    }

    suspend fun deleteEntry(
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        context: Context? = null,
        sshPrivateKey: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (profile.protocol == RemoteProtocol.CLOUD_SAF) {
            val ctx = context ?: return@withContext Result.failure(
                IllegalStateException("Context required for Cloud App Drive delete")
            )
            return@withContext SafCloudDriveClient.deleteEntry(ctx, entry)
        }
        runCatching {
            when (profile.protocol) {
                RemoteProtocol.WEBDAV -> webDavDelete(profile, password, entry.remotePath)
                RemoteProtocol.SMB -> SmbStorageTransport.deleteEntry(profile, password, entry.remotePath, entry.isDirectory)
                RemoteProtocol.SFTP -> SftpStorageTransport.deleteEntry(profile, password, entry.remotePath, entry.isDirectory, sshPrivateKey)
                RemoteProtocol.FTP -> ftpDelete(profile, password, entry.remotePath, entry.isDirectory)
                RemoteProtocol.GOOGLE_DRIVE_API -> googleDriveDelete(password, entry)
                RemoteProtocol.ONEDRIVE_API -> oneDriveDelete(password, entry)
                RemoteProtocol.DROPBOX_API -> dropboxDelete(password, entry.remotePath)
                RemoteProtocol.BOX_API -> boxDelete(password, entry)
                RemoteProtocol.CLOUD_SAF -> error("Handled above")
            }
            OperationLog.info("Remote", "Deleted ${entry.name} on ${profile.label}")
        }.onFailure { err ->
            OperationLog.error("Remote", "Delete failed: ${entry.remotePath}", err)
        }
    }

    fun joinRemotePath(dir: String, name: String): String {
        val base = dir.trim().trimEnd('/').ifEmpty { "" }
        val child = name.trim().trimStart('/')
        return if (child.isEmpty()) base.ifEmpty { "/" } else "$base/$child"
    }

    fun parentRemotePath(path: String): String {
        val clean = path.trim().trimEnd('/')
        if (clean.isEmpty() || clean == "/") return "/"
        val idx = clean.lastIndexOf('/')
        return if (idx <= 0) "/" else clean.substring(0, idx)
    }

    /** Strips control characters (including CR/LF) to prevent protocol command/header injection. */
    internal fun sanitizeControlChars(value: String): String =
        value.replace("\r", "").replace("\n", "").replace("\u0000", "")

    private fun sanitizeSingleSegment(name: String): String =
        sanitizeControlChars(name).trim().trim('/').replace("/", "_")

    // ─── Cloud REST API Clients (Google Drive, OneDrive, Dropbox, Box) ────────

    private fun requireBearerToken(token: String, providerLabel: String): String {
        val clean = sanitizeControlChars(token).trim()
        require(clean.isNotEmpty()) {
            "$providerLabel access token is missing. Tap Sign In / Edit to authenticate."
        }
        return clean
    }

    private fun openTlsJsonConnection(
        url: String,
        method: String,
        bearerToken: String,
        contentType: String? = "application/json",
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection)
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Authorization", "Bearer $bearerToken")
        conn.setRequestProperty("User-Agent", "PaneVault/1.0")
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType)
        }
        extraHeaders.forEach { (k, v) ->
            conn.setRequestProperty(sanitizeControlChars(k), sanitizeControlChars(v))
        }
        return conn
    }

    private fun readHttpTextOrThrow(conn: HttpURLConnection, action: String): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val hint = when (code) {
                401 -> "Session/token expired or invalid (HTTP 401). Please sign in again."
                403 -> "Permission denied (HTTP 403)."
                404 -> "Remote path or item not found (HTTP 404)."
                507 -> "Cloud storage quota full (HTTP 507)."
                else -> "HTTP $code"
            }
            error("$action failed: $hint ${text.take(180)}".trim())
        }
        return text
    }

    // 1) Google Drive REST API v3
    private fun googleDriveList(token: String, folderId: String): List<RemoteEntry> {
        val cleanToken = requireBearerToken(token, "Google Drive")
        val parent = folderId.ifBlank { "root" }.replace("'", "\\'")
        val q = URLEncoder.encode("'$parent' in parents and trashed = false", "UTF-8")
        val fields = URLEncoder.encode("files(id,name,mimeType,size,modifiedTime)", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=$fields&pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        return try {
            val json = JSONObject(readHttpTextOrThrow(conn, "Google Drive list"))
            val arr = json.optJSONArray("files") ?: JSONArray()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val id = f.optString("id")
                    val name = f.optString("name").ifBlank { id }
                    val mime = f.optString("mimeType")
                    val isDir = mime == "application/vnd.google-apps.folder"
                    val size = f.optString("size").toLongOrNull() ?: 0L
                    add(
                        RemoteEntry(
                            name = name,
                            remotePath = id,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else size,
                            remoteId = id,
                            mimeType = mime
                        )
                    )
                }
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            conn.disconnect()
        }
    }

    private fun googleDriveDownload(token: String, entry: RemoteEntry, destFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Google Drive")
        val fileId = entry.remoteId.ifBlank { entry.remotePath }
        val url = "https://www.googleapis.com/drive/v3/files/${URLEncoder.encode(fileId, "UTF-8")}?alt=media&supportsAllDrives=true"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                readHttpTextOrThrow(conn, "Google Drive download")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: entry.sizeBytes
            BufferedInputStream(conn.inputStream).use { inp ->
                FileOutputStream(destFile).use { out ->
                    SafCloudDriveClient.copyWithProgress(inp, out, total, onProgress)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun googleDriveUpload(token: String, parentFolderId: String, fileName: String, sourceFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Google Drive")
        val parent = parentFolderId.ifBlank { "root" }
        val mime = FileClassifier.mimeTypeForExtension(sourceFile.extension)
        val boundary = "pv_gdrive_${System.currentTimeMillis()}"
        val metaJson = JSONObject()
            .put("name", fileName)
            .put("parents", JSONArray().put(parent))
            .toString()
        val headBytes = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" +
            "$metaJson\r\n--$boundary\r\nContent-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8)
        val tailBytes = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val conn = openTlsJsonConnection(
            url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true",
            method = "POST",
            bearerToken = cleanToken,
            contentType = "multipart/related; boundary=$boundary"
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(headBytes.size.toLong() + sourceFile.length() + tailBytes.size.toLong())
        try {
            BufferedOutputStream(conn.outputStream).use { out ->
                out.write(headBytes)
                FileInputStream(sourceFile).use { inp ->
                    SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                }
                out.write(tailBytes)
                out.flush()
            }
            readHttpTextOrThrow(conn, "Google Drive upload")
        } finally {
            conn.disconnect()
        }
    }

    private fun googleDriveCreateFolder(token: String, parentId: String, folderName: String) {
        val cleanToken = requireBearerToken(token, "Google Drive")
        val meta = JSONObject()
            .put("name", folderName)
            .put("mimeType", "application/vnd.google-apps.folder")
            .put("parents", JSONArray().put(parentId.ifBlank { "root" }))
            .toString()
        val conn = openTlsJsonConnection("https://www.googleapis.com/drive/v3/files?supportsAllDrives=true", "POST", cleanToken)
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(meta.toByteArray(Charsets.UTF_8)) }
            readHttpTextOrThrow(conn, "Google Drive create folder")
        } finally {
            conn.disconnect()
        }
    }

    private fun googleDriveDelete(token: String, entry: RemoteEntry) {
        val cleanToken = requireBearerToken(token, "Google Drive")
        val fileId = entry.remoteId.ifBlank { entry.remotePath }
        val conn = openTlsJsonConnection(
            "https://www.googleapis.com/drive/v3/files/${URLEncoder.encode(fileId, "UTF-8")}?supportsAllDrives=true",
            "DELETE",
            cleanToken,
            contentType = null
        )
        try {
            readHttpTextOrThrow(conn, "Google Drive delete")
        } finally {
            conn.disconnect()
        }
    }

    // 2) Microsoft OneDrive (Graph API v1.0)
    private fun oneDriveList(token: String, folderId: String): List<RemoteEntry> {
        val cleanToken = requireBearerToken(token, "OneDrive")
        val segment = if (folderId.isBlank() || folderId == "root" || folderId == "/") {
            "root"
        } else {
            "items/${URLEncoder.encode(folderId, "UTF-8")}"
        }
        val url = "https://graph.microsoft.com/v1.0/me/drive/$segment/children?\$top=200"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        return try {
            val json = JSONObject(readHttpTextOrThrow(conn, "OneDrive list"))
            val arr = json.optJSONArray("value") ?: JSONArray()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val name = item.optString("name").ifBlank { id }
                    val isDir = item.has("folder")
                    val size = item.optLong("size", 0L)
                    add(
                        RemoteEntry(
                            name = name,
                            remotePath = id,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else size,
                            remoteId = id
                        )
                    )
                }
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            conn.disconnect()
        }
    }

    private fun oneDriveDownload(token: String, entry: RemoteEntry, destFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "OneDrive")
        val id = entry.remoteId.ifBlank { entry.remotePath }
        val url = "https://graph.microsoft.com/v1.0/me/drive/items/${URLEncoder.encode(id, "UTF-8")}/content"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        conn.instanceFollowRedirects = true
        try {
            val code = conn.responseCode
            if (code !in 200..299) readHttpTextOrThrow(conn, "OneDrive download")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: entry.sizeBytes
            BufferedInputStream(conn.inputStream).use { inp ->
                FileOutputStream(destFile).use { out ->
                    SafCloudDriveClient.copyWithProgress(inp, out, total, onProgress)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun oneDriveUpload(token: String, parentFolderId: String, fileName: String, sourceFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "OneDrive")
        val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        val parentSegment = if (parentFolderId.isBlank() || parentFolderId == "root" || parentFolderId == "/") {
            "root:/$encodedName:/content"
        } else {
            "items/${URLEncoder.encode(parentFolderId, "UTF-8")}:/$encodedName:/content"
        }
        val conn = openTlsJsonConnection(
            "https://graph.microsoft.com/v1.0/me/drive/$parentSegment",
            "PUT",
            cleanToken,
            contentType = FileClassifier.mimeTypeForExtension(sourceFile.extension)
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(sourceFile.length())
        try {
            BufferedOutputStream(conn.outputStream).use { out ->
                FileInputStream(sourceFile).use { inp ->
                    SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                }
            }
            readHttpTextOrThrow(conn, "OneDrive upload")
        } finally {
            conn.disconnect()
        }
    }

    private fun oneDriveCreateFolder(token: String, parentFolderId: String, folderName: String) {
        val cleanToken = requireBearerToken(token, "OneDrive")
        val segment = if (parentFolderId.isBlank() || parentFolderId == "root" || parentFolderId == "/") {
            "root"
        } else {
            "items/${URLEncoder.encode(parentFolderId, "UTF-8")}"
        }
        val body = JSONObject()
            .put("name", folderName)
            .put("folder", JSONObject())
            .put("@microsoft.graph.conflictBehavior", "rename")
            .toString()
        val conn = openTlsJsonConnection("https://graph.microsoft.com/v1.0/me/drive/$segment/children", "POST", cleanToken)
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            readHttpTextOrThrow(conn, "OneDrive create folder")
        } finally {
            conn.disconnect()
        }
    }

    private fun oneDriveDelete(token: String, entry: RemoteEntry) {
        val cleanToken = requireBearerToken(token, "OneDrive")
        val id = entry.remoteId.ifBlank { entry.remotePath }
        val conn = openTlsJsonConnection(
            "https://graph.microsoft.com/v1.0/me/drive/items/${URLEncoder.encode(id, "UTF-8")}",
            "DELETE",
            cleanToken,
            contentType = null
        )
        try {
            readHttpTextOrThrow(conn, "OneDrive delete")
        } finally {
            conn.disconnect()
        }
    }

    // 3) Dropbox API v2
    private fun dropboxList(token: String, folderPath: String): List<RemoteEntry> {
        val cleanToken = requireBearerToken(token, "Dropbox")
        val dbxPath = if (folderPath == "/" || folderPath.isBlank()) "" else if (folderPath.startsWith("/")) folderPath else "/$folderPath"
        val body = JSONObject().put("path", dbxPath).put("include_deleted", false).toString()
        val conn = openTlsJsonConnection("https://api.dropboxapi.com/2/files/list_folder", "POST", cleanToken)
        conn.doOutput = true
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val json = JSONObject(readHttpTextOrThrow(conn, "Dropbox list"))
            val arr = json.optJSONArray("entries") ?: JSONArray()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val tag = e.optString(".tag")
                    val name = e.optString("name")
                    val pathLower = e.optString("path_display").ifBlank { e.optString("path_lower") }
                    val isDir = tag == "folder"
                    val size = e.optLong("size", 0L)
                    add(
                        RemoteEntry(
                            name = name,
                            remotePath = pathLower,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else size,
                            remoteId = e.optString("id")
                        )
                    )
                }
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            conn.disconnect()
        }
    }

    private fun dropboxDownload(token: String, entry: RemoteEntry, destFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Dropbox")
        val arg = JSONObject().put("path", entry.remotePath).toString()
        val conn = openTlsJsonConnection(
            "https://content.dropboxapi.com/2/files/download",
            "POST",
            cleanToken,
            contentType = null,
            extraHeaders = mapOf("Dropbox-API-Arg" to arg)
        )
        try {
            val code = conn.responseCode
            if (code !in 200..299) readHttpTextOrThrow(conn, "Dropbox download")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: entry.sizeBytes
            BufferedInputStream(conn.inputStream).use { inp ->
                FileOutputStream(destFile).use { out ->
                    SafCloudDriveClient.copyWithProgress(inp, out, total, onProgress)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun dropboxUpload(token: String, targetPath: String, sourceFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Dropbox")
        val dbxPath = if (targetPath.startsWith("/")) targetPath else "/$targetPath"
        val arg = JSONObject()
            .put("path", dbxPath)
            .put("mode", "overwrite")
            .put("autorename", true)
            .toString()
        val conn = openTlsJsonConnection(
            "https://content.dropboxapi.com/2/files/upload",
            "POST",
            cleanToken,
            contentType = "application/octet-stream",
            extraHeaders = mapOf("Dropbox-API-Arg" to arg)
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(sourceFile.length())
        try {
            BufferedOutputStream(conn.outputStream).use { out ->
                FileInputStream(sourceFile).use { inp ->
                    SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                }
            }
            readHttpTextOrThrow(conn, "Dropbox upload")
        } finally {
            conn.disconnect()
        }
    }

    private fun dropboxCreateFolder(token: String, targetPath: String) {
        val cleanToken = requireBearerToken(token, "Dropbox")
        val dbxPath = if (targetPath.startsWith("/")) targetPath else "/$targetPath"
        val body = JSONObject().put("path", dbxPath).put("autorename", false).toString()
        val conn = openTlsJsonConnection("https://api.dropboxapi.com/2/files/create_folder_v2", "POST", cleanToken)
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            readHttpTextOrThrow(conn, "Dropbox create folder")
        } finally {
            conn.disconnect()
        }
    }

    private fun dropboxDelete(token: String, targetPath: String) {
        val cleanToken = requireBearerToken(token, "Dropbox")
        val body = JSONObject().put("path", targetPath).toString()
        val conn = openTlsJsonConnection("https://api.dropboxapi.com/2/files/delete_v2", "POST", cleanToken)
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            readHttpTextOrThrow(conn, "Dropbox delete")
        } finally {
            conn.disconnect()
        }
    }

    // 4) Box Content API v2.0
    private fun boxList(token: String, folderId: String): List<RemoteEntry> {
        val cleanToken = requireBearerToken(token, "Box")
        val id = folderId.ifBlank { "0" }.let { if (it == "/") "0" else it }
        val url = "https://api.box.com/2.0/folders/${URLEncoder.encode(id, "UTF-8")}/items?fields=id,name,type,size&limit=500"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        return try {
            val json = JSONObject(readHttpTextOrThrow(conn, "Box list"))
            val arr = json.optJSONArray("entries") ?: JSONArray()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val itemId = item.optString("id")
                    val name = item.optString("name").ifBlank { itemId }
                    val isDir = item.optString("type") == "folder"
                    val size = item.optLong("size", 0L)
                    add(
                        RemoteEntry(
                            name = name,
                            remotePath = itemId,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else size,
                            remoteId = itemId
                        )
                    )
                }
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        } finally {
            conn.disconnect()
        }
    }

    private fun boxDownload(token: String, entry: RemoteEntry, destFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Box")
        val id = entry.remoteId.ifBlank { entry.remotePath }
        val url = "https://api.box.com/2.0/files/${URLEncoder.encode(id, "UTF-8")}/content"
        val conn = openTlsJsonConnection(url, "GET", cleanToken, contentType = null)
        conn.instanceFollowRedirects = true
        try {
            val code = conn.responseCode
            if (code !in 200..299) readHttpTextOrThrow(conn, "Box download")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: entry.sizeBytes
            BufferedInputStream(conn.inputStream).use { inp ->
                FileOutputStream(destFile).use { out ->
                    SafCloudDriveClient.copyWithProgress(inp, out, total, onProgress)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun boxUpload(token: String, parentFolderId: String, fileName: String, sourceFile: File, onProgress: (Long, Long) -> Unit) {
        val cleanToken = requireBearerToken(token, "Box")
        val parent = parentFolderId.ifBlank { "0" }.let { if (it == "/") "0" else it }
        val boundary = "pv_box_${System.currentTimeMillis()}"
        val attrs = JSONObject()
            .put("name", fileName)
            .put("parent", JSONObject().put("id", parent))
            .toString()
        val mime = FileClassifier.mimeTypeForExtension(sourceFile.extension)
        val part1 = ("--$boundary\r\nContent-Disposition: form-data; name=\"attributes\"\r\n\r\n" +
            "$attrs\r\n--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\nContent-Type: $mime\r\n\r\n")
            .toByteArray(Charsets.UTF_8)
        val partEnd = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val conn = openTlsJsonConnection(
            "https://upload.box.com/api/2.0/files/content",
            "POST",
            cleanToken,
            contentType = "multipart/form-data; boundary=$boundary"
        )
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(part1.size.toLong() + sourceFile.length() + partEnd.size.toLong())
        try {
            BufferedOutputStream(conn.outputStream).use { out ->
                out.write(part1)
                FileInputStream(sourceFile).use { inp ->
                    SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                }
                out.write(partEnd)
                out.flush()
            }
            readHttpTextOrThrow(conn, "Box upload")
        } finally {
            conn.disconnect()
        }
    }

    private fun boxCreateFolder(token: String, parentFolderId: String, folderName: String) {
        val cleanToken = requireBearerToken(token, "Box")
        val parent = parentFolderId.ifBlank { "0" }.let { if (it == "/") "0" else it }
        val body = JSONObject()
            .put("name", folderName)
            .put("parent", JSONObject().put("id", parent))
            .toString()
        val conn = openTlsJsonConnection("https://api.box.com/2.0/folders", "POST", cleanToken)
        conn.doOutput = true
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            readHttpTextOrThrow(conn, "Box create folder")
        } finally {
            conn.disconnect()
        }
    }

    private fun boxDelete(token: String, entry: RemoteEntry) {
        val cleanToken = requireBearerToken(token, "Box")
        val id = entry.remoteId.ifBlank { entry.remotePath }
        val url = if (entry.isDirectory) {
            "https://api.box.com/2.0/folders/${URLEncoder.encode(id, "UTF-8")}?recursive=true"
        } else {
            "https://api.box.com/2.0/files/${URLEncoder.encode(id, "UTF-8")}"
        }
        val conn = openTlsJsonConnection(url, "DELETE", cleanToken, contentType = null)
        try {
            readHttpTextOrThrow(conn, "Box delete")
        } finally {
            conn.disconnect()
        }
    }

    // ─── WebDAV HTTP/1.1 Socket Client (supports PROPFIND, MKCOL, GET, PUT, DELETE) ───

    private data class HttpResponseHead(
        val statusCode: Int,
        val statusLine: String,
        val headers: Map<String, String>
    )

    private fun encodeWebDavPath(remotePath: String, trailingSlash: Boolean): String {
        val cleanPath = sanitizeControlChars(remotePath).trim().let { if (it.startsWith("/")) it else "/$it" }
        val encoded = cleanPath.split('/').joinToString("/") { seg ->
            if (seg.isEmpty()) "" else URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return if (trailingSlash && !encoded.endsWith("/")) "$encoded/" else encoded
    }

    private fun openRawHttpSocket(host: String, port: Int, useTls: Boolean): Socket {
        val cleanHost = sanitizeControlChars(host).trim()
        require(cleanHost.isNotEmpty()) { "Server host or URL is required." }
        val raw = Socket()
        raw.connect(InetSocketAddress(cleanHost, port), CONNECT_TIMEOUT_MS)
        raw.soTimeout = READ_TIMEOUT_MS
        if (!useTls) return raw
        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(raw, cleanHost, port, true) as SSLSocket
            val params: SSLParameters = ssl.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            ssl.sslParameters = params
            ssl.soTimeout = READ_TIMEOUT_MS
            ssl.startHandshake()
            val verifier = HttpsURLConnection.getDefaultHostnameVerifier()
            if (!verifier.verify(cleanHost, ssl.session)) {
                ssl.close()
                error("TLS hostname verification failed for $cleanHost")
            }
            ssl
        } catch (t: Throwable) {
            runCatching { raw.close() }
            throw t
        }
    }

    private fun formatHostHeader(host: String, port: Int, useTls: Boolean): String {
        val defaultPort = if (useTls) 443 else 80
        val clean = sanitizeControlChars(host).trim()
        val bracketed = if (clean.contains(':') && !clean.startsWith("[")) "[$clean]" else clean
        return if (port == defaultPort) bracketed else "$bracketed:$port"
    }

    private fun buildRequestHeaders(
        method: String,
        host: String,
        port: Int,
        useTls: Boolean,
        encodedPath: String,
        username: String,
        password: String,
        contentLength: Long?,
        extraHeaders: Map<String, String>
    ): ByteArray {
        val sb = StringBuilder()
        sb.append(method).append(' ').append(encodedPath).append(" HTTP/1.1\r\n")
        sb.append("Host: ").append(formatHostHeader(host, port, useTls)).append("\r\n")
        sb.append("User-Agent: PaneVault/1.0\r\n")
        sb.append("Connection: close\r\n")
        if (username.isNotBlank() || password.isNotEmpty()) {
            val rawCred = "${sanitizeControlChars(username)}:${sanitizeControlChars(password)}"
            val token = Base64.getEncoder().encodeToString(rawCred.toByteArray(Charsets.UTF_8))
            sb.append("Authorization: Basic ").append(token).append("\r\n")
        }
        if (contentLength != null) {
            sb.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        extraHeaders.forEach { (k, v) ->
            sb.append(sanitizeControlChars(k)).append(": ").append(sanitizeControlChars(v)).append("\r\n")
        }
        sb.append("\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun readAsciiLine(inp: InputStream): String? {
        val out = ByteArrayOutputStream(128)
        while (true) {
            val b = inp.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                if (out.size() < MAX_HEADER_LINE_BYTES) out.write(b)
            }
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }

    private fun readResponseHead(inp: InputStream): HttpResponseHead {
        val statusLine = readAsciiLine(inp) ?: error("Empty HTTP response from WebDAV server")
        val parts = statusLine.split(' ')
        val code = parts.getOrNull(1)?.toIntOrNull() ?: error("Malformed HTTP status: $statusLine")
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readAsciiLine(inp) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }
        return HttpResponseHead(code, statusLine, headers)
    }

    private fun copyResponseBody(
        head: HttpResponseHead,
        inp: InputStream,
        out: OutputStream,
        expectedBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        val te = head.headers["transfer-encoding"].orEmpty().lowercase(Locale.ROOT)
        if (te.contains("chunked")) {
            copyChunkedBody(inp, out, expectedBytes, onProgress)
            return
        }
        val contentLength = head.headers["content-length"]?.toLongOrNull() ?: expectedBytes
        val buf = ByteArray(16 * 1024)
        var transferred = 0L
        if (contentLength > 0L) {
            var remaining = contentLength
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val n = inp.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
                transferred += n
                onProgress(transferred, contentLength)
            }
        } else {
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                transferred += n
                onProgress(transferred, expectedBytes)
            }
        }
        out.flush()
    }

    private fun copyChunkedBody(
        inp: InputStream,
        out: OutputStream,
        expectedBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        val buf = ByteArray(16 * 1024)
        var transferred = 0L
        while (true) {
            val sizeLine = readAsciiLine(inp)?.substringBefore(';')?.trim() ?: break
            if (sizeLine.isEmpty()) continue
            val chunkSize = sizeLine.toIntOrNull(16) ?: error("Malformed HTTP chunk size: $sizeLine")
            if (chunkSize == 0) break
            var remaining = chunkSize
            while (remaining > 0) {
                val toRead = minOf(buf.size, remaining)
                val n = inp.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
                transferred += n
                onProgress(transferred, expectedBytes)
            }
            readAsciiLine(inp)
        }
        out.flush()
    }

    private fun <T> executeWebDav(
        profile: RemoteProfile,
        password: String,
        method: String,
        remotePath: String,
        trailingSlash: Boolean,
        extraHeaders: Map<String, String> = emptyMap(),
        bodyLength: Long? = null,
        writeBody: ((OutputStream) -> Unit)? = null,
        handleResponse: (HttpResponseHead, InputStream) -> T
    ): T {
        val originalHost = profile.host.trim()
        val originalTls = profile.useTls
        var host = originalHost
        var port = profile.port
        var useTls = originalTls
        var encodedPath = encodeWebDavPath(remotePath, trailingSlash)
        var redirects = 0

        while (true) {
            var redirected = false
            var result: T? = null
            var hasResult = false
            val allowAuthHeader = host.equals(originalHost, ignoreCase = true) && (!originalTls || useTls)
            openRawHttpSocket(host, port, useTls).use { sock ->
                val out = BufferedOutputStream(sock.getOutputStream())
                val headerBytes = buildRequestHeaders(
                    method = method,
                    host = host,
                    port = port,
                    useTls = useTls,
                    encodedPath = encodedPath,
                    username = if (allowAuthHeader) profile.username else "",
                    password = if (allowAuthHeader) password else "",
                    contentLength = bodyLength,
                    extraHeaders = extraHeaders
                )
                out.write(headerBytes)
                writeBody?.invoke(out)
                out.flush()

                val inp = BufferedInputStream(sock.getInputStream())
                val head = readResponseHead(inp)
                val loc = head.headers["location"]
                if (head.statusCode in setOf(301, 302, 303, 307, 308) && !loc.isNullOrBlank() && redirects < MAX_REDIRECTS) {
                    val target = runCatching {
                        val base = URI(if (useTls) "https" else "http", null, host, port, encodedPath, null, null)
                        base.resolve(loc)
                    }.getOrNull()
                    if (target != null && !target.host.isNullOrBlank()) {
                        useTls = target.scheme.equals("https", ignoreCase = true)
                        host = target.host
                        port = if (target.port > 0) target.port else if (useTls) 443 else 80
                        encodedPath = target.rawPath.ifBlank { "/" }
                        if (!target.host.equals(originalHost, ignoreCase = true) || (originalTls && !useTls)) {
                            OperationLog.warn(
                                "Remote",
                                "WebDAV redirect changed origin/TLS; stripping credentials",
                                "to=${target.host} tls=$useTls"
                            )
                        }
                        redirects++
                        redirected = true
                        return@use
                    }
                }
                result = handleResponse(head, inp)
                hasResult = true
            }
            if (redirected) continue
            if (hasResult) {
                @Suppress("UNCHECKED_CAST")
                return result as T
            }
            error("WebDAV request terminated without a response")
        }
    }

    private fun webDavList(profile: RemoteProfile, password: String, remotePath: String): List<RemoteEntry> {
        val bodyBytes = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/><D:getcontentlength/><D:getlastmodified/><D:resourcetype/></D:prop></D:propfind>"""
            .toByteArray(Charsets.UTF_8)
        val xml = executeWebDav(
            profile = profile,
            password = password,
            method = "PROPFIND",
            remotePath = remotePath,
            trailingSlash = true,
            extraHeaders = mapOf(
                "Depth" to "1",
                "Content-Type" to "application/xml; charset=utf-8"
            ),
            bodyLength = bodyBytes.size.toLong(),
            writeBody = { it.write(bodyBytes) }
        ) { head, inp ->
            val buf = ByteArrayOutputStream()
            copyResponseBody(head, inp, buf)
            val text = buf.toString(Charsets.UTF_8.name())
            if (head.statusCode == 401 || head.statusCode == 403) {
                error("WebDAV authentication failed (${head.statusCode}). Check username, app password, or WebDAV path.")
            }
            if (head.statusCode !in 200..299 && head.statusCode != 207) {
                error("WebDAV PROPFIND failed (${head.statusCode}) ${text.take(160)}")
            }
            text
        }
        return parsePropfindXml(xml, remotePath)
    }

    internal fun parsePropfindXml(xml: String, requestedPath: String): List<RemoteEntry> {
        val normReq = runCatching { URLDecoder.decode(requestedPath.trim(), "UTF-8") }
            .getOrDefault(requestedPath.trim())
            .trimEnd('/')
            .ifEmpty { "/" }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { isXIncludeAware = false }
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val responses = doc.getElementsByTagNameNS("*", "response")
        val out = mutableListOf<RemoteEntry>()

        for (i in 0 until responses.length) {
            val el = responses.item(i) as? Element ?: continue
            val hrefRaw = firstChildText(el, "href") ?: continue
            val hrefPath = runCatching {
                val parsed = if (hrefRaw.startsWith("http")) URI(hrefRaw).rawPath else hrefRaw
                URLDecoder.decode(parsed, "UTF-8")
            }.getOrDefault(hrefRaw).trimEnd('/').ifEmpty { "/" }

            if (hrefPath.equals(normReq, ignoreCase = false)) continue

            val isDir = el.getElementsByTagNameNS("*", "collection").length > 0
            val displayName = firstChildText(el, "displayname")?.takeIf { it.isNotBlank() }
                ?: hrefPath.substringAfterLast('/').ifBlank { hrefPath }
            val size = firstChildText(el, "getcontentlength")?.toLongOrNull() ?: 0L
            out.add(
                RemoteEntry(
                    name = displayName,
                    remotePath = hrefPath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else size
                )
            )
        }
        return out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val list = parent.getElementsByTagNameNS("*", localName)
        return if (list.length > 0) list.item(0)?.textContent?.trim() else null
    }

    private fun webDavDownload(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destFile: File,
        expectedBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "GET",
            remotePath = remotePath,
            trailingSlash = false
        ) { head, inp ->
            if (head.statusCode !in 200..299) {
                error("WebDAV download failed (${head.statusCode})")
            }
            FileOutputStream(destFile).use { out ->
                copyResponseBody(head, inp, out, expectedBytes, onProgress)
            }
        }
    }

    private fun webDavUpload(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        sourceFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        val mime = FileClassifier.mimeTypeForExtension(sourceFile.extension)
        executeWebDav(
            profile = profile,
            password = password,
            method = "PUT",
            remotePath = remotePath,
            trailingSlash = false,
            extraHeaders = mapOf("Content-Type" to mime),
            bodyLength = sourceFile.length(),
            writeBody = { out ->
                FileInputStream(sourceFile).use { inp ->
                    SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                }
            }
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV upload failed (${head.statusCode})")
            }
        }
    }

    private fun webDavMkcol(profile: RemoteProfile, password: String, remotePath: String) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "MKCOL",
            remotePath = remotePath,
            trailingSlash = true
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV MKCOL failed (${head.statusCode})")
            }
        }
    }

    private fun webDavDelete(profile: RemoteProfile, password: String, remotePath: String) {
        executeWebDav(
            profile = profile,
            password = password,
            method = "DELETE",
            remotePath = remotePath,
            trailingSlash = false
        ) { head, _ ->
            if (head.statusCode !in 200..299) {
                error("WebDAV DELETE failed (${head.statusCode})")
            }
        }
    }

    // ─── Minimal Passive FTP Implementation ─────────────────────────────

    private class FtpSession(private val profile: RemoteProfile, private val password: String) : AutoCloseable {
        private val control = Socket()
        private lateinit var reader: BufferedReader
        private lateinit var writer: BufferedWriter

        fun connect() {
            control.connect(InetSocketAddress(sanitizeControlChars(profile.host).trim(), profile.port), CONNECT_TIMEOUT_MS)
            control.soTimeout = READ_TIMEOUT_MS
            reader = BufferedReader(InputStreamReader(control.getInputStream(), Charsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(control.getOutputStream(), Charsets.UTF_8))
            val welcome = readReply()
            if (welcome.first >= 400) error("FTP rejected connection: ${welcome.second}")
            val user = sanitizeControlChars(profile.username).ifBlank { "anonymous" }
            val pass = if (user == "anonymous" && password.isEmpty()) "panevault@local" else sanitizeControlChars(password)
            val uReply = send("USER $user")
            if (uReply.first == 331) {
                val pReply = send("PASS $pass")
                if (pReply.first >= 400) error("FTP login failed: ${pReply.second}")
            } else if (uReply.first >= 400) {
                error("FTP USER failed: ${uReply.second}")
            }
            send("TYPE I")
        }

        fun send(cmd: String): Pair<Int, String> {
            val safeCmd = sanitizeControlChars(cmd)
            writer.write("$safeCmd\r\n")
            writer.flush()
            return readReply()
        }

        fun openPassiveSocket(): Socket {
            val reply = send("PASV")
            if (reply.first != 227) error("FTP PASV failed: ${reply.second}")
            val match = Regex("\\((\\d+),(\\d+),(\\d+),(\\d+),(\\d+),(\\d+)\\)").find(reply.second)
                ?: error("Could not parse FTP PASV response")
            val g = match.groupValues
            val octets = (1..4).map { g[it].toIntOrNull() ?: -1 }
            if (octets.any { it !in 0..255 }) error("Invalid FTP PASV IP address octets")
            val p1 = g[5].toIntOrNull() ?: -1
            val p2 = g[6].toIntOrNull() ?: -1
            if (p1 !in 0..255 || p2 !in 0..255) error("Invalid FTP PASV port bytes")
            val ip = octets.joinToString(".")
            val port = p1 * 256 + p2
            if (port !in 1..65535) error("Invalid FTP PASV port: $port")
            return Socket().apply {
                connect(InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS)
                soTimeout = READ_TIMEOUT_MS
            }
        }

        fun readReply(): Pair<Int, String> {
            val first = reader.readLine() ?: error("FTP connection closed")
            val code = first.take(3).toIntOrNull() ?: 500
            if (first.length >= 4 && first[3] == '-') {
                val sb = StringBuilder(first)
                val endPrefix = "${first.take(3)} "
                while (true) {
                    val line = reader.readLine() ?: break
                    sb.append('\n').append(line)
                    if (line.startsWith(endPrefix)) break
                }
                return code to sb.toString()
            }
            return code to first
        }

        override fun close() {
            runCatching { send("QUIT") }
            runCatching { control.close() }
        }
    }

    private fun ftpList(profile: RemoteProfile, password: String, remotePath: String): List<RemoteEntry> {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val cwd = ftp.send("CWD ${sanitizeControlChars(remotePath)}")
            if (cwd.first >= 400) error("FTP CWD failed: ${cwd.second}")
            val lines = ftp.openPassiveSocket().use { sock ->
                val listReply = ftp.send("LIST")
                if (listReply.first >= 400) error("FTP LIST failed: ${listReply.second}")
                BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8)).readLines()
            }
            ftp.readReply()
            return parseFtpListLines(lines, remotePath)
        }
    }

    internal fun parseFtpListLines(lines: List<String>, basePath: String): List<RemoteEntry> {
        val out = mutableListOf<RemoteEntry>()
        val unixRegex = Regex("^([d\\-l])[rwxstST\\-]{9}\\s+\\d+\\s+\\S+\\s+\\S+\\s+(\\d+)\\s+\\S+\\s+\\S+\\s+\\S+\\s+(.+)$")
        val dosRegex = Regex("^\\d{2}-\\d{2}-\\d{2,4}\\s+\\d{2}:\\d{2}[APMapm]{2}\\s+(<DIR>|\\d+)\\s+(.+)$")
        lines.forEach { raw ->
            val trimmed = raw.trim()
            val m = unixRegex.find(trimmed)
            if (m != null) {
                val type = m.groupValues[1]
                val size = m.groupValues[2].toLongOrNull() ?: 0L
                val name = m.groupValues[3].trim()
                if (name == "." || name == ".." || name.isEmpty()) return@forEach
                val cleanName = if (type == "l") name.substringBefore(" -> ").trim() else name
                out.add(
                    RemoteEntry(
                        name = cleanName,
                        remotePath = joinRemotePath(basePath, cleanName),
                        isDirectory = type == "d",
                        sizeBytes = if (type == "d") 0L else size
                    )
                )
            } else {
                val d = dosRegex.find(trimmed) ?: return@forEach
                val kindOrSize = d.groupValues[1]
                val name = d.groupValues[2].trim()
                if (name == "." || name == ".." || name.isEmpty()) return@forEach
                val isDir = kindOrSize.equals("<DIR>", ignoreCase = true)
                out.add(
                    RemoteEntry(
                        name = name,
                        remotePath = joinRemotePath(basePath, name),
                        isDirectory = isDir,
                        sizeBytes = if (isDir) 0L else kindOrSize.toLongOrNull() ?: 0L
                    )
                )
            }
        }
        return out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun ftpDownload(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destFile: File,
        expectedBytes: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            ftp.openPassiveSocket().use { sock ->
                val r = ftp.send("RETR ${sanitizeControlChars(remotePath)}")
                if (r.first >= 400) error("FTP RETR failed: ${r.second}")
                BufferedInputStream(sock.getInputStream()).use { inp ->
                    FileOutputStream(destFile).use { out ->
                        SafCloudDriveClient.copyWithProgress(inp, out, expectedBytes, onProgress)
                    }
                }
            }
            ftp.readReply()
        }
    }

    private fun ftpUpload(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        sourceFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            ftp.openPassiveSocket().use { sock ->
                val r = ftp.send("STOR ${sanitizeControlChars(remotePath)}")
                if (r.first >= 400) error("FTP STOR failed: ${r.second}")
                BufferedOutputStream(sock.getOutputStream()).use { out ->
                    FileInputStream(sourceFile).use { inp ->
                        SafCloudDriveClient.copyWithProgress(inp, out, sourceFile.length(), onProgress)
                    }
                }
            }
            ftp.readReply()
        }
    }

    private fun ftpMkdir(profile: RemoteProfile, password: String, remotePath: String) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val r = ftp.send("MKD ${sanitizeControlChars(remotePath)}")
            if (r.first >= 400) error("FTP MKD failed: ${r.second}")
        }
    }

    private fun ftpDelete(profile: RemoteProfile, password: String, remotePath: String, isDir: Boolean) {
        FtpSession(profile, password).use { ftp ->
            ftp.connect()
            val safePath = sanitizeControlChars(remotePath)
            val r = ftp.send(if (isDir) "RMD $safePath" else "DELE $safePath")
            if (r.first >= 400) error("FTP delete failed: ${r.second}")
        }
    }
}
