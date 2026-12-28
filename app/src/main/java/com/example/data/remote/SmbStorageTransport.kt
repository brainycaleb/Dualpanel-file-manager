package com.example.data.remote

import com.example.data.FileClassifier
import com.example.data.ops.OperationLog
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Native SMB2 / SMB3 transport built on `com.hierynomus:smbj` supporting:
 * - Multi-protocol negotiation (SMB 2.0.2, 2.1, 3.0, 3.0.2, 3.1.1)
 * - NTLM / Domain / Guest authentication
 * - Directory browsing, mkdir, recursive delete, rename
 * - Random-access byte-offset resumable downloads & uploads
 */
object SmbStorageTransport {

    private const val IO_BUFFER_BYTES = 64 * 1024

    private fun buildConfig(): SmbConfig = SmbConfig.builder()
        .withDialects(
            SMB2Dialect.SMB_3_1_1,
            SMB2Dialect.SMB_3_0_2,
            SMB2Dialect.SMB_3_0,
            SMB2Dialect.SMB_2_1,
            SMB2Dialect.SMB_2_0_2
        )
        .withMultiProtocolNegotiate(true)
        .withTimeout(20, TimeUnit.SECONDS)
        .withSoTimeout(30, TimeUnit.SECONDS)
        .build()

    internal fun toSmbSubPath(remotePath: String, shareName: String): String {
        val norm = remotePath.trim().replace('\\', '/').trim('/')
        val shareTrimmed = shareName.trim().trim('/', '\\')
        val withoutShare = if (shareTrimmed.isNotEmpty() && norm.equals(shareTrimmed, ignoreCase = true)) {
            ""
        } else if (shareTrimmed.isNotEmpty() && norm.startsWith("$shareTrimmed/", ignoreCase = true)) {
            norm.substring(shareTrimmed.length + 1)
        } else {
            norm
        }
        return withoutShare.replace('/', '\\')
    }

    internal fun joinSmbRemotePath(parentRemotePath: String, childName: String): String {
        val base = parentRemotePath.trim().replace('\\', '/').trimEnd('/')
        val cleanChild = childName.trim().replace('\\', '/').trim('/')
        return if (base.isEmpty() || base == "/") "/$cleanChild" else "$base/$cleanChild"
    }

    private fun <T> withDiskShare(
        profile: RemoteProfile,
        password: String,
        block: (DiskShare, String, SMB2Dialect) -> T
    ): T {
        val host = profile.host.trim()
        require(host.isNotEmpty()) { "SMB server hostname or IP is required" }
        val shareName = profile.effectiveSmbShare()
        require(shareName.isNotEmpty()) {
            "SMB Share Name is required (e.g. Public, Shared, Media)"
        }

        val client = SMBClient(buildConfig())
        client.use { smb ->
            val connection = smb.connect(host, profile.port.coerceIn(1, 65535))
            connection.use { conn ->
                val auth = when {
                    profile.username.isBlank() && password.isEmpty() -> AuthenticationContext.guest()
                    else -> AuthenticationContext(
                        profile.username.trim(),
                        password.toCharArray(),
                        profile.smbDomain.trim().ifEmpty { null }
                    )
                }
                val session = conn.authenticate(auth)
                session.use { sess ->
                    val share = sess.connectShare(shareName) as? DiskShare
                        ?: error("Connected SMB share '$shareName' is not a file/disk share")
                    share.use { diskShare ->
                        val dialect = conn.negotiatedProtocol.dialect
                        return block(diskShare, shareName, dialect)
                    }
                }
            }
        }
    }

    fun listDirectory(
        profile: RemoteProfile,
        password: String,
        remotePath: String
    ): List<RemoteEntry> = withDiskShare(profile, password) { share, shareName, dialect ->
        val smbSub = toSmbSubPath(remotePath, shareName)
        val entries = share.list(smbSub)
        val out = mutableListOf<RemoteEntry>()
        for (info in entries) {
            val name = info.fileName ?: continue
            if (name == "." || name == "..") continue
            val isDir = EnumWithValue.EnumUtils.isSet(
                info.fileAttributes,
                FileAttributes.FILE_ATTRIBUTE_DIRECTORY
            )
            val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val modMillis = runCatching { info.changeTime.toEpochMillis() }.getOrDefault(0L)
            out.add(
                RemoteEntry(
                    name = name,
                    remotePath = joinSmbRemotePath(remotePath, name),
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else info.endOfFile.coerceAtLeast(0L),
                    lastModifiedMillis = modMillis,
                    mimeType = if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                    permissions = dialect.name
                )
            )
        }
        out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    fun downloadToFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destStagingFile: File,
        expectedBytes: Long,
        resumeFromOffset: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Long = withDiskShare(profile, password) { share, shareName, _ ->
        val smbPath = toSmbSubPath(remotePath, shareName)
        val remoteFile = share.openFile(
            smbPath,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null
        )
        remoteFile.use { rf ->
            val remoteSize = runCatching { rf.fileInformation.standardInformation.endOfFile }.getOrDefault(expectedBytes)
                .coerceAtLeast(expectedBytes)
            val safeOffset = if (resumeFromOffset > 0L && destStagingFile.exists() && resumeFromOffset <= remoteSize) {
                resumeFromOffset
            } else {
                0L
            }
            var offset = safeOffset
            val buf = ByteArray(IO_BUFFER_BYTES)
            RandomAccessFile(destStagingFile, "rw").use { raf ->
                if (safeOffset == 0L) {
                    raf.setLength(0L)
                } else {
                    raf.seek(safeOffset)
                }
                while (true) {
                    val read = rf.read(buf, offset)
                    if (read <= 0) break
                    raf.write(buf, 0, read)
                    offset += read.toLong()
                    onProgress(offset, remoteSize)
                }
                raf.fd.sync()
            }
            OperationLog.info("SMB", "Downloaded ${destStagingFile.name} (${offset}B, resume=$safeOffset)")
            offset
        }
    }

    fun uploadFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        sourceFile: File,
        resumeFromOffset: Long = 0L,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Long = withDiskShare(profile, password) { share, shareName, _ ->
        val smbPath = toSmbSubPath(remotePath, shareName)
        ensureParentFolders(share, smbPath)
        val total = sourceFile.length().coerceAtLeast(0L)
        val canResume = resumeFromOffset > 0L && resumeFromOffset < total && share.fileExists(smbPath)
        val disposition = if (canResume) {
            SMB2CreateDisposition.FILE_OPEN_IF
        } else {
            SMB2CreateDisposition.FILE_OVERWRITE_IF
        }
        val remoteFile = share.openFile(
            smbPath,
            EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.GENERIC_READ),
            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            SMB2ShareAccess.ALL,
            disposition,
            null
        )
        remoteFile.use { rf ->
            var offset = if (canResume) resumeFromOffset else 0L
            val buf = ByteArray(IO_BUFFER_BYTES)
            FileInputStream(sourceFile).use { fis ->
                if (offset > 0L) {
                    var skipped = 0L
                    while (skipped < offset) {
                        val s = fis.skip(offset - skipped)
                        if (s <= 0L) break
                        skipped += s
                    }
                    offset = skipped
                }
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    val chunk = if (read == buf.size) buf else buf.copyOfRange(0, read)
                    rf.write(chunk, offset)
                    offset += read.toLong()
                    onProgress(offset, total)
                }
            }
            OperationLog.info("SMB", "Uploaded ${sourceFile.name} (${offset}B)")
            offset
        }
    }

    fun createDirectory(profile: RemoteProfile, password: String, remotePath: String) {
        withDiskShare(profile, password) { share, shareName, _ ->
            val smbPath = toSmbSubPath(remotePath, shareName)
            if (smbPath.isNotEmpty() && !share.folderExists(smbPath)) {
                ensureFoldersInclusive(share, smbPath)
            }
        }
    }

    fun deleteEntry(profile: RemoteProfile, password: String, remotePath: String, isDir: Boolean) {
        withDiskShare(profile, password) { share, shareName, _ ->
            val smbPath = toSmbSubPath(remotePath, shareName)
            if (isDir) {
                share.rmdir(smbPath, true)
            } else {
                share.rm(smbPath)
            }
        }
    }

    fun renameEntry(profile: RemoteProfile, password: String, oldRemotePath: String, newRemotePath: String) {
        withDiskShare(profile, password) { share, shareName, _ ->
            val oldSmb = toSmbSubPath(oldRemotePath, shareName)
            val newSmb = toSmbSubPath(newRemotePath, shareName)
            val f = share.openFile(
                oldSmb,
                EnumSet.of(AccessMask.DELETE, AccessMask.MAXIMUM_ALLOWED),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            f.use { it.rename(newSmb, false) }
        }
    }

    private fun ensureParentFolders(share: DiskShare, smbFilePath: String) {
        val lastSep = smbFilePath.lastIndexOf('\\')
        if (lastSep > 0) {
            ensureFoldersInclusive(share, smbFilePath.substring(0, lastSep))
        }
    }

    private fun ensureFoldersInclusive(share: DiskShare, smbDirPath: String) {
        val parts = smbDirPath.split('\\').filter { it.isNotEmpty() }
        var cur = ""
        for (part in parts) {
            cur = if (cur.isEmpty()) part else "$cur\\$part"
            if (!share.folderExists(cur)) {
                share.mkdir(cur)
            }
        }
    }
}
