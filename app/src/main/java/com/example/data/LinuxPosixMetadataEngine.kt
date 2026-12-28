package com.example.data

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.compose.runtime.Immutable
import java.io.File
import java.util.Locale

@Immutable
data class LinuxPosixMetadata(
    val octalMode: String = "",
    val modeBits: Int = 0,
    val symbolicMode: String = "",
    val nodeKindLabel: String = "Regular File",
    val hasSetUid: Boolean = false,
    val hasSetGid: Boolean = false,
    val hasStickyBit: Boolean = false,
    val uid: Int = -1,
    val gid: Int = -1,
    val ownerLabel: String = "",
    val groupLabel: String = "",
    val inode: Long = 0L,
    val linkCount: Long = 1L,
    val deviceId: Long = 0L,
    val blockSize: Long = 4096L,
    val allocatedBlocks: Long = 0L,
    val diskUsageBytes: Long = 0L,
    val isSymlink: Boolean = false,
    val symlinkTarget: String = "",
    val isBrokenSymlink: Boolean = false,
    val accessMillis: Long = 0L,
    val modifyMillis: Long = 0L,
    val changeMillis: Long = 0L,
    val selinuxContext: String = "",
    val mountPoint: String = "",
    val filesystemType: String = "",
    val mountFlagsSummary: String = ""
)

data class QuickPosixStat(
    val symbolicMode: String = "",
    val octalMode: String = "",
    val modeBits: Int = -1,
    val uid: Int = -1,
    val gid: Int = -1,
    val isSymlink: Boolean = false,
    val isDirectory: Boolean = false,
    val sizeBytes: Long = -1L,
    val modifyMillis: Long = -1L,
    val symlinkTarget: String = ""
)

/**
 * Linux-aware POSIX metadata, symbolic link, mount-table, and permission engine powered directly
 * by `android.system.Os` (`lstat`, `stat`, `readlink`, `chmod`, `symlink`) with root fallback.
 */
object LinuxPosixMetadataEngine {

    private data class MountEntry(
        val device: String,
        val mountPoint: String,
        val fsType: String,
        val flags: String
    )

    @Volatile
    private var cachedMounts: List<MountEntry> = emptyList()
    @Volatile
    private var mountsLoadedAtMillis: Long = 0L

    fun quickLstatSummary(file: File, resolveSymlinkTarget: Boolean = false): QuickPosixStat {
        return try {
            val st = Os.lstat(file.path)
            val mode = st.st_mode
            val isLink = OsConstants.S_ISLNK(mode)
            val isDir = if (isLink) file.isDirectory else OsConstants.S_ISDIR(mode)
            val permBits = mode and 0xFFF
            val octal = formatOctal(permBits)
            val sym = formatSymbolicMode(isDirectory = OsConstants.S_ISDIR(mode), isSymlink = isLink, modeBits = permBits)
            val linkTarget = if (isLink && resolveSymlinkTarget) {
                runCatching { Os.readlink(file.path) }.getOrDefault("")
            } else ""
            val mtimeMs = st.st_mtime * 1000L
            QuickPosixStat(
                symbolicMode = sym,
                octalMode = octal,
                modeBits = permBits,
                uid = st.st_uid,
                gid = st.st_gid,
                isSymlink = isLink,
                isDirectory = isDir,
                sizeBytes = st.st_size,
                modifyMillis = mtimeMs,
                symlinkTarget = linkTarget
            )
        } catch (_: Throwable) {
            QuickPosixStat()
        }
    }

    suspend fun inspect(
        path: String,
        rootShell: RootShellManager? = null,
        rootEnabled: Boolean = false
    ): LinuxPosixMetadata {
        val file = File(path)
        val mountInfo = findMountForPath(path)
        val direct = runCatching {
            val lstat = Os.lstat(path)
            val rawMode = lstat.st_mode
            val isLink = OsConstants.S_ISLNK(rawMode)
            val isDir = OsConstants.S_ISDIR(rawMode)
            val permBits = rawMode and 0xFFF
            val target = if (isLink) runCatching { Os.readlink(path) }.getOrDefault("") else ""
            val isBroken = if (isLink) {
                runCatching {
                    Os.stat(path)
                    false
                }.getOrDefault(true)
            } else false

            val seCtx = readSelinuxContext(path, rootShell, rootEnabled)
            LinuxPosixMetadata(
                octalMode = formatOctal(permBits),
                modeBits = permBits,
                symbolicMode = formatSymbolicMode(isDir, isLink, permBits),
                nodeKindLabel = classifyNodeKind(rawMode),
                hasSetUid = (permBits and 0b100_000_000_000) != 0,
                hasSetGid = (permBits and 0b010_000_000_000) != 0,
                hasStickyBit = (permBits and 0b001_000_000_000) != 0,
                uid = lstat.st_uid,
                gid = lstat.st_gid,
                ownerLabel = resolveUidLabel(lstat.st_uid),
                groupLabel = resolveUidLabel(lstat.st_gid),
                inode = lstat.st_ino,
                linkCount = lstat.st_nlink,
                deviceId = lstat.st_dev,
                blockSize = lstat.st_blksize,
                allocatedBlocks = lstat.st_blocks,
                diskUsageBytes = lstat.st_blocks * 512L,
                isSymlink = isLink,
                symlinkTarget = target,
                isBrokenSymlink = isBroken,
                accessMillis = lstat.st_atime * 1000L,
                modifyMillis = lstat.st_mtime * 1000L,
                changeMillis = lstat.st_ctime * 1000L,
                selinuxContext = seCtx,
                mountPoint = mountInfo?.mountPoint.orEmpty(),
                filesystemType = mountInfo?.fsType.orEmpty(),
                mountFlagsSummary = mountInfo?.flags.orEmpty()
            )
        }.getOrNull()

        if (direct != null) return direct

        // Fallback via root stat if direct Os.lstat hit EACCES
        if (rootEnabled && rootShell != null) {
            val escaped = rootShell.escapeArg(path)
            val statRes = rootShell.execRoot(
                "stat -c '%a|%f|%u|%U|%g|%G|%i|%h|%b|%B|%X|%Y|%Z' $escaped 2>/dev/null"
            )
            if (statRes.isSuccess && statRes.stdout.contains('|')) {
                val parts = statRes.stdout.trim().lines().firstOrNull().orEmpty().split('|')
                if (parts.size >= 13) {
                    val modeBits = parts[0].toIntOrNull(8) ?: 0
                    val rawHex = parts[1].toLongOrNull(16) ?: 0L
                    val isLink = (rawHex and 0xF000L) == 0xA000L
                    val isDir = (rawHex and 0xF000L) == 0x4000L
                    val linkTarget = if (isLink) {
                        rootShell.execRoot("readlink $escaped 2>/dev/null").stdout.trim()
                    } else ""
                    val isBroken = isLink && !rootShell.execRoot("test -e $escaped").isSuccess
                    val seCtx = readSelinuxContext(path, rootShell, true)
                    return LinuxPosixMetadata(
                        octalMode = formatOctal(modeBits),
                        modeBits = modeBits,
                        symbolicMode = formatSymbolicMode(isDir, isLink, modeBits),
                        nodeKindLabel = when {
                            isLink -> "Symbolic Link"
                            isDir -> "Directory"
                            else -> "Regular File"
                        },
                        hasSetUid = (modeBits and 0b100_000_000_000) != 0,
                        hasSetGid = (modeBits and 0b010_000_000_000) != 0,
                        hasStickyBit = (modeBits and 0b001_000_000_000) != 0,
                        uid = parts[2].toIntOrNull() ?: -1,
                        ownerLabel = parts[3],
                        gid = parts[4].toIntOrNull() ?: -1,
                        groupLabel = parts[5],
                        inode = parts[6].toLongOrNull() ?: 0L,
                        linkCount = parts[7].toLongOrNull() ?: 1L,
                        allocatedBlocks = parts[8].toLongOrNull() ?: 0L,
                        blockSize = parts[9].toLongOrNull() ?: 4096L,
                        diskUsageBytes = (parts[8].toLongOrNull() ?: 0L) * 512L,
                        isSymlink = isLink,
                        symlinkTarget = linkTarget,
                        isBrokenSymlink = isBroken,
                        accessMillis = (parts[10].toLongOrNull() ?: 0L) * 1000L,
                        modifyMillis = (parts[11].toLongOrNull() ?: 0L) * 1000L,
                        changeMillis = (parts[12].toLongOrNull() ?: 0L) * 1000L,
                        selinuxContext = seCtx,
                        mountPoint = mountInfo?.mountPoint.orEmpty(),
                        filesystemType = mountInfo?.fsType.orEmpty(),
                        mountFlagsSummary = mountInfo?.flags.orEmpty()
                    )
                }
            }
        }

        return LinuxPosixMetadata(
            symbolicMode = buildString {
                append(if (file.isDirectory) 'd' else '-')
                append(if (file.canRead()) 'r' else '-')
                append(if (file.canWrite()) 'w' else '-')
                append(if (file.canExecute()) 'x' else '-')
                append("------")
            },
            nodeKindLabel = if (file.isDirectory) "Directory" else "Regular File",
            modifyMillis = file.lastModified(),
            mountPoint = mountInfo?.mountPoint.orEmpty(),
            filesystemType = mountInfo?.fsType.orEmpty(),
            mountFlagsSummary = mountInfo?.flags.orEmpty()
        )
    }

    suspend fun applyChmod(
        path: String,
        octalMode: String,
        recursive: Boolean = false,
        rootShell: RootShellManager? = null,
        rootEnabled: Boolean = false
    ): Result<String> {
        val clean = octalMode.filter { it in '0'..'7' }.take(4)
        val parsed = parseOctalMode(clean)
            ?: return Result.failure(IllegalArgumentException("Enter valid 3 or 4-digit octal mode (e.g. 644, 0755, 4755)"))
        val normalizedOctal = formatOctal(parsed)

        var directError: Throwable? = null
        val directWorked = runCatching {
            val rootFile = File(path)
            if (recursive && rootFile.isDirectory) {
                rootFile.walkTopDown().forEach { entry ->
                    // Never follow symlinks when applying recursive chmod
                    val quick = quickLstatSummary(entry)
                    if (!quick.isSymlink) {
                        Os.chmod(entry.path, parsed)
                    }
                }
            } else {
                Os.chmod(path, parsed)
            }
        }.onFailure { err ->
            directError = err
        }.isSuccess

        if (directWorked) {
            return Result.success(normalizedOctal)
        }

        if (rootEnabled && rootShell != null) {
            val recFlag = if (recursive) "-R " else ""
            val res = rootShell.execRoot("chmod $recFlag$normalizedOctal ${rootShell.escapeArg(path)}")
            return if (res.isSuccess) Result.success(normalizedOctal)
            else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root chmod failed" }))
        }

        val errMsg = when (val e = directError) {
            is ErrnoException -> "${e.message} (Root Mode required outside app-owned storage)"
            else -> e?.message ?: "Permission denied applying chmod $normalizedOctal"
        }
        return Result.failure(IllegalStateException(errMsg))
    }

    suspend fun applyChown(
        path: String,
        ownerGroup: String,
        recursive: Boolean = false,
        rootShell: RootShellManager
    ): Result<Unit> {
        val clean = ownerGroup.trim()
        if (!clean.matches(Regex("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+)?$"))) {
            return Result.failure(IllegalArgumentException("Format must be uid or uid:gid (e.g. 1000:1000 or root:root)"))
        }
        val recFlag = if (recursive) "-R " else ""
        val res = rootShell.execRoot("chown $recFlag$clean ${rootShell.escapeArg(path)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "chown failed" }))
    }

    suspend fun applySelinuxContext(
        path: String,
        seContext: String,
        recursive: Boolean = false,
        rootShell: RootShellManager
    ): Result<Unit> {
        val clean = seContext.trim()
        if (!clean.matches(Regex("^[A-Za-z0-9_.:-]+$"))) {
            return Result.failure(IllegalArgumentException("Invalid SELinux context (e.g. u:object_r:app_data_file:s0)"))
        }
        val recFlag = if (recursive) "-R " else ""
        val res = rootShell.execRoot("chcon $recFlag${rootShell.escapeArg(clean)} ${rootShell.escapeArg(path)}")
        return if (res.isSuccess) Result.success(Unit)
        else Result.failure(IllegalStateException(res.stderr.ifBlank { "chcon failed" }))
    }

    suspend fun createSymlink(
        targetPath: String,
        linkPath: String,
        rootShell: RootShellManager? = null,
        rootEnabled: Boolean = false
    ): Result<Unit> {
        val cleanTarget = targetPath.trim()
        val cleanLink = linkPath.trim()
        if (cleanTarget.isEmpty() || cleanLink.isEmpty()) {
            return Result.failure(IllegalArgumentException("Target path and link name are required"))
        }
        val direct = runCatching {
            Os.symlink(cleanTarget, cleanLink)
        }
        if (direct.isSuccess) return Result.success(Unit)
        if (rootEnabled && rootShell != null) {
            val res = rootShell.execRoot("ln -s ${rootShell.escapeArg(cleanTarget)} ${rootShell.escapeArg(cleanLink)}")
            return if (res.isSuccess) Result.success(Unit)
            else Result.failure(IllegalStateException(res.stderr.ifBlank { "Root ln -s failed" }))
        }
        return Result.failure(direct.exceptionOrNull() ?: IllegalStateException("Cannot create symbolic link"))
    }

    fun preservePosixMode(src: File, dst: File) {
        val st = quickLstatSummary(src)
        if (st.modeBits >= 0) {
            runCatching { Os.chmod(dst.path, st.modeBits and 0x1FF) }
        }
        if (st.modifyMillis > 0L) {
            runCatching { dst.setLastModified(st.modifyMillis) }
        }
    }

    fun parseOctalMode(raw: String): Int? {
        val clean = raw.trim().filter { it in '0'..'7' }
        if (clean.length !in 3..4) return null
        return clean.toIntOrNull(8)?.takeIf { it in 0..0xFFF }
    }

    fun formatOctal(modeBits: Int): String =
        String.format(Locale.US, "%04o", modeBits and 0xFFF)

    fun formatSymbolicMode(isDirectory: Boolean, isSymlink: Boolean, modeBits: Int): String {
        val typeChar = when {
            isSymlink -> 'l'
            isDirectory -> 'd'
            else -> '-'
        }
        val suid = (modeBits and 0b100_000_000_000) != 0
        val sgid = (modeBits and 0b010_000_000_000) != 0
        val sticky = (modeBits and 0b001_000_000_000) != 0

        fun rwx(shift: Int, special: Boolean, specialOnChar: Char, specialOffChar: Char): String {
            val bits = (modeBits ushr shift) and 0b111
            val r = if ((bits and 4) != 0) 'r' else '-'
            val w = if ((bits and 2) != 0) 'w' else '-'
            val x = when {
                special && (bits and 1) != 0 -> specialOnChar
                special -> specialOffChar
                (bits and 1) != 0 -> 'x'
                else -> '-'
            }
            return "$r$w$x"
        }

        return "$typeChar${rwx(6, suid, 's', 'S')}${rwx(3, sgid, 's', 'S')}${rwx(0, sticky, 't', 'T')}"
    }

    private fun classifyNodeKind(rawMode: Int): String = when {
        OsConstants.S_ISLNK(rawMode) -> "Symbolic Link"
        OsConstants.S_ISDIR(rawMode) -> "Directory"
        OsConstants.S_ISREG(rawMode) -> "Regular File"
        OsConstants.S_ISFIFO(rawMode) -> "Named Pipe (FIFO)"
        OsConstants.S_ISSOCK(rawMode) -> "Unix Domain Socket"
        OsConstants.S_ISBLK(rawMode) -> "Block Device"
        OsConstants.S_ISCHR(rawMode) -> "Character Device"
        else -> "Special Node"
    }

    private fun resolveUidLabel(id: Int): String = when {
        id == 0 -> "root (0)"
        id == 1000 -> "system (1000)"
        id == 1015 -> "sdcard_rw (1015)"
        id == 9997 -> "everybody (9997)"
        id >= 10000 -> "u${id / 100000}_a${(id % 100000) - 10000} ($id)"
        id > 0 -> id.toString()
        else -> "—"
    }

    private suspend fun readSelinuxContext(
        path: String,
        rootShell: RootShellManager?,
        rootEnabled: Boolean
    ): String {
        val xattr = runCatching {
            val raw = Os.getxattr(path, "security.selinux")
            raw.toString(Charsets.UTF_8).trimEnd('\u0000', '\n', ' ')
        }.getOrDefault("")
        if (xattr.isNotBlank()) return xattr
        if (rootEnabled && rootShell != null) {
            val res = rootShell.execRoot("ls -Zd ${rootShell.escapeArg(path)} 2>/dev/null")
            if (res.isSuccess) {
                val firstToken = res.stdout.trim().lines().firstOrNull()?.trim()?.substringBefore(' ').orEmpty()
                if (firstToken.contains(':')) return firstToken
            }
        }
        return ""
    }

    private fun findMountForPath(path: String): MountEntry? {
        if (!path.startsWith("/")) return null
        val now = System.currentTimeMillis()
        if (cachedMounts.isEmpty() || now - mountsLoadedAtMillis > 15_000L) {
            cachedMounts = runCatching {
                File("/proc/mounts").readLines().mapNotNull { line ->
                    val cols = line.split(' ')
                    if (cols.size >= 4) {
                        MountEntry(
                            device = cols[0],
                            mountPoint = cols[1],
                            fsType = cols[2],
                            flags = cols[3].split(',').take(4).joinToString(",")
                        )
                    } else null
                }
            }.getOrDefault(emptyList())
            mountsLoadedAtMillis = now
        }
        return cachedMounts
            .filter { m ->
                m.mountPoint == "/" || path == m.mountPoint || path.startsWith(m.mountPoint.trimEnd('/') + "/")
            }
            .maxByOrNull { it.mountPoint.length }
    }
}
