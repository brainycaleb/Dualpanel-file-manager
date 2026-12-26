package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.FileClassifier
import com.example.data.ops.FileEngineSafety
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Persistent Android Cloud Storage Access Framework (SAF) client.
 * Works with official Android DocumentProviders installed on the device
 * (Google Drive, OneDrive, Dropbox, Box, MEGA, pCloud, Nextcloud, etc.)
 * using persisted tree URI grants across app restarts.
 */
object SafCloudDriveClient {

    suspend fun listDirectory(
        context: Context,
        profile: RemoteProfile,
        folderUriString: String
    ): Result<List<RemoteEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUriStr = folderUriString.ifBlank { profile.safTreeUri }
            require(targetUriStr.isNotBlank()) { "No linked cloud folder URI. Re-link cloud storage." }
            val uri = Uri.parse(targetUriStr)
            val doc = DocumentFile.fromTreeUri(context, uri)
                ?: DocumentFile.fromSingleUri(context, uri)
                ?: error("Linked cloud folder is no longer accessible. Please sign in / re-link.")
            if (!doc.canRead()) {
                error("Read permission expired for ${profile.label}. Tap Re-link to refresh access.")
            }
            val children = doc.listFiles()
            children.mapNotNull { child ->
                val name = child.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val isDir = child.isDirectory
                RemoteEntry(
                    name = name,
                    remotePath = child.uri.toString(),
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else child.length().coerceAtLeast(0L),
                    lastModifiedMillis = child.lastModified(),
                    remoteId = child.uri.toString(),
                    mimeType = child.type.orEmpty()
                )
            }.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }.onFailure { err ->
            OperationLog.error("Remote", "SAF cloud list failed on ${profile.label}", err)
        }
    }

    suspend fun downloadFile(
        context: Context,
        entry: RemoteEntry,
        destFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(entry.remotePath)
            destFile.parentFile?.mkdirs()
            val staging = FileEngineSafety.buildPartialStagingFile(destFile)
            var promoted = false
            try {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(staging).use { out ->
                        copyWithProgress(inp, out, entry.sizeBytes, onProgress)
                    }
                } ?: error("Cannot open cloud input stream for ${entry.name}")
                if (destFile.exists()) destFile.delete()
                if (!staging.renameTo(destFile)) {
                    staging.copyTo(destFile, overwrite = true)
                    staging.delete()
                }
                promoted = true
                destFile
            } finally {
                if (!promoted && staging.exists()) runCatching { staging.delete() }
            }
        }
    }

    suspend fun downloadToOutputUri(
        context: Context,
        entry: RemoteEntry,
        destUri: Uri,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val srcUri = Uri.parse(entry.remotePath)
            context.contentResolver.openInputStream(srcUri)?.use { inp ->
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                    copyWithProgress(inp, out, entry.sizeBytes, onProgress)
                } ?: error("Cannot open destination output stream")
            } ?: error("Cannot open cloud file stream for ${entry.name}")
            Unit
        }
    }

    suspend fun uploadFromLocalFile(
        context: Context,
        folderUriString: String,
        sourceFile: File,
        overwriteIfExists: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.isFile) { "Source must be a file" }
            val ext = sourceFile.extension
            val mime = FileClassifier.mimeTypeForExtension(ext)
            FileInputStream(sourceFile).use { inp ->
                uploadStreamInternal(
                    context = context,
                    folderUriString = folderUriString,
                    fileName = sourceFile.name,
                    mimeType = mime,
                    totalBytes = sourceFile.length(),
                    inputStream = inp,
                    overwriteIfExists = overwriteIfExists,
                    onProgress = onProgress
                )
            }
        }
    }

    suspend fun uploadFromUri(
        context: Context,
        folderUriString: String,
        sourceUri: Uri,
        displayName: String,
        sizeBytes: Long,
        mimeType: String,
        overwriteIfExists: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                uploadStreamInternal(
                    context = context,
                    folderUriString = folderUriString,
                    fileName = displayName,
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    totalBytes = sizeBytes,
                    inputStream = inp,
                    overwriteIfExists = overwriteIfExists,
                    onProgress = onProgress
                )
            } ?: error("Cannot read selected file $displayName")
        }
    }

    private fun uploadStreamInternal(
        context: Context,
        folderUriString: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        inputStream: InputStream,
        overwriteIfExists: Boolean,
        onProgress: (Long, Long) -> Unit
    ) {
        val cleanName = RemoteStorageClient.sanitizeFileName(fileName)
        val parentDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUriString))
            ?: error("Cannot access linked cloud folder")
        val existing = parentDoc.findFile(cleanName)
        val targetDoc = if (existing != null && existing.isFile && overwriteIfExists) {
            existing
        } else {
            val uniqueName = if (existing != null) buildUniqueName(parentDoc, cleanName) else cleanName
            parentDoc.createFile(mimeType, uniqueName)
                ?: error("Cloud provider refused to create $uniqueName (folder may be read-only)")
        }
        context.contentResolver.openOutputStream(targetDoc.uri, "wt")?.use { out ->
            copyWithProgress(inputStream, out, totalBytes, onProgress)
        } ?: error("Cannot open upload stream on cloud provider for $cleanName")
    }

    private fun buildUniqueName(parentDoc: DocumentFile, fileName: String): String {
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var idx = 1
        while (idx < 100) {
            val candidate = if (ext.isNotEmpty()) "$base ($idx).$ext" else "$base ($idx)"
            if (parentDoc.findFile(candidate) == null) return candidate
            idx++
        }
        return "${System.currentTimeMillis()}_$fileName"
    }

    suspend fun createDirectory(
        context: Context,
        folderUriString: String,
        folderName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = RemoteStorageClient.sanitizeFileName(folderName)
            val parentDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUriString))
                ?: error("Cannot access linked cloud folder")
            parentDoc.createDirectory(clean)
                ?: error("Cloud provider could not create folder $clean")
            Unit
        }
    }

    suspend fun deleteEntry(
        context: Context,
        entry: RemoteEntry
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(entry.remotePath)
            val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                .getOrElse {
                    DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
                }
            if (!deleted) error("Could not delete ${entry.name} from cloud drive")
            Unit
        }
    }

    internal fun copyWithProgress(
        inp: InputStream,
        out: OutputStream,
        totalBytes: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        val buf = ByteArray(32 * 1024)
        var transferred = 0L
        var lastEmit = 0L
        while (true) {
            val n = inp.read(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
            transferred += n
            val now = System.currentTimeMillis()
            if (now - lastEmit >= 80L || transferred == totalBytes) {
                lastEmit = now
                onProgress(transferred, totalBytes)
            }
        }
        out.flush()
        onProgress(transferred, if (totalBytes > 0L) totalBytes else transferred)
    }
}
