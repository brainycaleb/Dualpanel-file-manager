package com.example.data.remote

import com.example.data.FileClassifier
import com.example.data.ops.OperationLog
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.Properties

/**
 * Native OpenSSH-compatible SFTP transport powered by `com.github.mwiede:jsch`:
 * - Supports Ed25519, ECDSA, and RSA-SHA2 keys + password / passphrase auth
 * - SHA-256 host key fingerprint pinning & TOFU verification
 * - Exposes remote Linux POSIX permissions & symlink flags
 * - Native byte-offset resume (`ChannelSftp.RESUME`) for downloads and uploads
 */
object SftpStorageTransport {

    private const val CONNECT_TIMEOUT_MS = 15_000

    data class SftpSessionResult<T>(
        val value: T,
        val observedFingerprint: String
    )

    internal fun computeHostFingerprint(hostKey: HostKey?): String {
        hostKey ?: return ""
        return runCatching {
            val raw = Base64.getDecoder().decode(hostKey.key)
            val sha = MessageDigest.getInstance("SHA-256").digest(raw)
            "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(sha)
        }.getOrDefault("")
    }

    private fun <T> withSftp(
        profile: RemoteProfile,
        password: String,
        privateKeyPem: String = "",
        block: (ChannelSftp, Session) -> T
    ): SftpSessionResult<T> {
        val host = profile.host.trim()
        require(host.isNotEmpty()) { "SFTP server host is required" }
        val user = profile.username.trim()
        require(user.isNotEmpty()) { "SFTP username is required" }

        val jsch = JSch()
        if (profile.sshUseKeyAuth && privateKeyPem.isNotBlank()) {
            val keyBytes = privateKeyPem.toByteArray(Charsets.UTF_8)
            val passphraseBytes = if (password.isNotEmpty()) password.toByteArray(Charsets.UTF_8) else null
            jsch.addIdentity("panevault_key", keyBytes, null, passphraseBytes)
        }

        val session = jsch.getSession(user, host, profile.port.coerceIn(1, 65535))
        if (!profile.sshUseKeyAuth || privateKeyPem.isBlank()) {
            session.setPassword(password)
        }
        val config = Properties().apply {
            put("StrictHostKeyChecking", "no")
            put("PreferredAuthentications", if (profile.sshUseKeyAuth) "publickey,keyboard-interactive,password" else "password,keyboard-interactive,publickey")
        }
        session.setConfig(config)
        session.timeout = 25_000

        session.connect(CONNECT_TIMEOUT_MS)
        try {
            val observedFp = computeHostFingerprint(session.hostKey)
            val pinned = profile.sshHostFingerprint.trim()
            if (pinned.isNotEmpty() && observedFp.isNotEmpty() && pinned != observedFp) {
                throw SecurityException(
                    "SSH host key mismatch for $host! Expected $pinned but server presented $observedFp"
                )
            }
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(CONNECT_TIMEOUT_MS)
            try {
                val res = block(channel, session)
                return SftpSessionResult(res, observedFp)
            } finally {
                runCatching { channel.disconnect() }
            }
        } finally {
            runCatching { session.disconnect() }
        }
    }

    fun listDirectory(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        privateKeyPem: String = "",
        onObservedFingerprint: (String) -> Unit = {}
    ): List<RemoteEntry> {
        val normPath = remotePath.trim().ifEmpty { "/" }
        val res = withSftp(profile, password, privateKeyPem) { sftp, _ ->
            @Suppress("UNCHECKED_CAST")
            val vector = sftp.ls(normPath) as java.util.Vector<ChannelSftp.LsEntry>
            val list = mutableListOf<RemoteEntry>()
            for (entry in vector) {
                val name = entry.filename ?: continue
                if (name == "." || name == "..") continue
                val attrs = entry.attrs
                val isDir = attrs.isDir
                val isLink = attrs.isLink
                val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val fullPath = if (normPath.endsWith("/")) "$normPath$name" else "$normPath/$name"
                list.add(
                    RemoteEntry(
                        name = name,
                        remotePath = fullPath,
                        isDirectory = isDir,
                        sizeBytes = if (isDir) 0L else attrs.size.coerceAtLeast(0L),
                        lastModifiedMillis = attrs.mTime.toLong() * 1000L,
                        mimeType = if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                        permissions = attrs.permissionsString.orEmpty(),
                        isSymlink = isLink
                    )
                )
            }
            list.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
        }
        if (res.observedFingerprint.isNotEmpty()) {
            onObservedFingerprint(res.observedFingerprint)
        }
        return res.value
    }

    fun downloadToFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        destStagingFile: File,
        expectedBytes: Long,
        privateKeyPem: String = "",
        allowResume: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Long {
        val res = withSftp(profile, password, privateKeyPem) { sftp, _ ->
            val remoteTotal = runCatching { sftp.stat(remotePath).size }.getOrDefault(expectedBytes).coerceAtLeast(expectedBytes)
            val existingPartial = if (allowResume && destStagingFile.exists()) destStagingFile.length() else 0L
            val mode = if (existingPartial in 1 until remoteTotal) ChannelSftp.RESUME else ChannelSftp.OVERWRITE
            var transferredTotal = existingPartial
            val monitor = object : SftpProgressMonitor {
                override fun init(op: Int, src: String?, dest: String?, max: Long) {
                    onProgress(existingPartial, if (max > 0L) max else remoteTotal)
                }

                override fun count(count: Long): Boolean {
                    transferredTotal += count
                    onProgress(transferredTotal, remoteTotal)
                    return true
                }

                override fun end() {
                    onProgress(remoteTotal.coerceAtLeast(transferredTotal), remoteTotal)
                }
            }
            sftp.get(remotePath, destStagingFile.absolutePath, monitor, mode)
            OperationLog.info("SFTP", "Downloaded ${destStagingFile.name} (mode=${if (mode == ChannelSftp.RESUME) "RESUME" else "OVERWRITE"})")
            destStagingFile.length()
        }
        return res.value
    }

    fun uploadFile(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        sourceFile: File,
        privateKeyPem: String = "",
        allowResume: Boolean = true,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Long {
        val total = sourceFile.length().coerceAtLeast(0L)
        val res = withSftp(profile, password, privateKeyPem) { sftp, _ ->
            val remoteExisting = if (allowResume) runCatching { sftp.stat(remotePath).size }.getOrDefault(0L) else 0L
            val mode = if (remoteExisting in 1 until total) ChannelSftp.RESUME else ChannelSftp.OVERWRITE
            var sentTotal = if (mode == ChannelSftp.RESUME) remoteExisting else 0L
            val monitor = object : SftpProgressMonitor {
                override fun init(op: Int, src: String?, dest: String?, max: Long) {
                    onProgress(sentTotal, total)
                }

                override fun count(count: Long): Boolean {
                    sentTotal += count
                    onProgress(sentTotal, total)
                    return true
                }

                override fun end() {
                    onProgress(total, total)
                }
            }
            sftp.put(sourceFile.absolutePath, remotePath, monitor, mode)
            OperationLog.info("SFTP", "Uploaded ${sourceFile.name} (${total}B)")
            total
        }
        return res.value
    }

    fun createDirectory(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        privateKeyPem: String = ""
    ) {
        withSftp(profile, password, privateKeyPem) { sftp, _ ->
            sftp.mkdir(remotePath)
        }
    }

    fun deleteEntry(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        isDir: Boolean,
        privateKeyPem: String = ""
    ) {
        withSftp(profile, password, privateKeyPem) { sftp, _ ->
            if (isDir) deleteRecursive(sftp, remotePath) else sftp.rm(remotePath)
        }
    }

    private fun deleteRecursive(sftp: ChannelSftp, path: String) {
        @Suppress("UNCHECKED_CAST")
        val entries = sftp.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
        for (entry in entries) {
            val name = entry.filename ?: continue
            if (name == "." || name == "..") continue
            val child = if (path.endsWith("/")) "$path$name" else "$path/$name"
            if (entry.attrs.isDir) deleteRecursive(sftp, child) else sftp.rm(child)
        }
        sftp.rmdir(path)
    }

    fun renameEntry(
        profile: RemoteProfile,
        password: String,
        oldPath: String,
        newPath: String,
        privateKeyPem: String = ""
    ) {
        withSftp(profile, password, privateKeyPem) { sftp, _ ->
            sftp.rename(oldPath, newPath)
        }
    }

    fun chmodEntry(
        profile: RemoteProfile,
        password: String,
        remotePath: String,
        octalMode: String,
        privateKeyPem: String = ""
    ) {
        val clean = octalMode.filter { it in '0'..'7' }.take(4)
        require(clean.length in 3..4) { "Invalid octal permission mask: $octalMode" }
        val modeInt = clean.toInt(8)
        withSftp(profile, password, privateKeyPem) { sftp, _ ->
            sftp.chmod(modeInt, remotePath)
        }
    }
}
