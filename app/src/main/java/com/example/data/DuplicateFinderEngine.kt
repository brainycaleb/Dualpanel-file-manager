package com.example.data

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.Locale

@Immutable
data class DuplicateGroup(
    val sha256: String,
    val sizeBytes: Long,
    val files: List<FileNode>
) {
    val wastedBytes: Long get() = sizeBytes * (files.size - 1).coerceAtLeast(0)
}

@Immutable
data class DuplicateScanReport(
    val rootLabel: String,
    val scannedFiles: Int,
    val totalScannedBytes: Long,
    val groups: List<DuplicateGroup>,
    val totalDuplicateFiles: Int,
    val totalWastedBytes: Long,
    val elapsedMillis: Long
)

@Immutable
data class DuplicateProgress(
    val phase: String,
    val currentFile: String,
    val scanned: Int,
    val totalCandidates: Int,
    val groupsFound: Int
)

object DuplicateFinderEngine {

    private const val SAMPLE_CHUNK_BYTES = 8 * 1024
    private const val IO_BUFFER_BYTES = 128 * 1024

    suspend fun scanForDuplicates(
        context: Context,
        repository: FileSystemRepository,
        rootPath: String,
        rootUri: Uri?,
        backend: BackendType,
        rootLabel: String,
        minSizeBytes: Long = 1L,
        includeHidden: Boolean = false,
        onProgress: (DuplicateProgress) -> Unit = {}
    ): Result<DuplicateScanReport> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val startMs = SystemClock.elapsedRealtime()
            val allFiles = mutableListOf<FileNode>()
            var totalBytes = 0L

            onProgress(DuplicateProgress("Collecting files…", rootLabel, 0, 0, 0))

            if (backend == BackendType.SAF && rootUri != null) {
                val rootDoc = DocumentFile.fromTreeUri(context, rootUri) ?: error("Unable to read SAF folder")
                val stack = ArrayDeque<DocumentFile>()
                stack.push(rootDoc)
                while (stack.isNotEmpty()) {
                    ctx.ensureActive()
                    val dir = stack.pop()
                    for (child in dir.listFiles()) {
                        ctx.ensureActive()
                        if (child.isDirectory) {
                            stack.push(child)
                        } else {
                            val name = child.name ?: continue
                            if (!includeHidden && name.startsWith(".")) continue
                            val size = child.length()
                            if (size < minSizeBytes) continue
                            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            totalBytes += size
                            allFiles.add(
                                FileNode(
                                    id = "saf:${child.uri}",
                                    name = name,
                                    path = child.uri.toString(),
                                    uri = child.uri,
                                    isDirectory = false,
                                    sizeBytes = size,
                                    lastModifiedMillis = child.lastModified(),
                                    mimeType = child.type ?: FileClassifier.mimeTypeForExtension(ext),
                                    extension = ext,
                                    category = FileClassifier.classifyExtension(ext),
                                    backend = BackendType.SAF
                                )
                            )
                            if (allFiles.size % 40 == 0) {
                                onProgress(DuplicateProgress("Scanning directory tree…", name, allFiles.size, 0, 0))
                            }
                        }
                    }
                }
            } else {
                val rootDir = File(rootPath)
                if (!rootDir.exists()) error("Directory not found: $rootPath")
                val visitedDirs = HashSet<String>()
                val stack = ArrayDeque<File>()
                stack.push(rootDir)
                while (stack.isNotEmpty()) {
                    ctx.ensureActive()
                    val dir = stack.pop()
                    val canon = runCatching { dir.canonicalPath }.getOrNull() ?: continue
                    if (!visitedDirs.add(canon)) continue
                    val list = dir.listFiles() ?: continue
                    for (child in list) {
                        ctx.ensureActive()
                        if (child.isDirectory) {
                            if (includeHidden || !child.name.startsWith(".")) stack.push(child)
                        } else if (child.isFile) {
                            if (!includeHidden && (child.isHidden || child.name.startsWith("."))) continue
                            val size = child.length()
                            if (size < minSizeBytes) continue
                            totalBytes += size
                            allFiles.add(repository.fileNodeFromLocal(child))
                            if (allFiles.size % 80 == 0) {
                                onProgress(DuplicateProgress("Scanning directory tree…", child.name, allFiles.size, 0, 0))
                            }
                        }
                    }
                }
            }

            // Stage 1: Group by exact byte size
            val sizeBuckets = allFiles.groupBy { it.sizeBytes }.values.filter { it.size > 1 }
            val candidates = sizeBuckets.sumOf { it.size }
            var hashedCount = 0

            // Stage 2: Fast partial fingerprint (head + mid + tail)
            val partialBuckets = mutableListOf<List<FileNode>>()
            for (bucket in sizeBuckets) {
                ctx.ensureActive()
                val byPartial = HashMap<String, MutableList<FileNode>>()
                for (node in bucket) {
                    ctx.ensureActive()
                    hashedCount++
                    if (hashedCount % 10 == 0 || hashedCount == candidates) {
                        onProgress(DuplicateProgress("Comparing file headers…", node.name, hashedCount, candidates, 0))
                    }
                    val fp = runCatching { computePartialHash(context, node) }.getOrNull() ?: continue
                    byPartial.getOrPut(fp) { mutableListOf() }.add(node)
                }
                byPartial.values.filter { it.size > 1 }.forEach { partialBuckets.add(it) }
            }

            // Stage 3: Full cryptographic SHA-256 verification
            val groups = mutableListOf<DuplicateGroup>()
            val fullCandidates = partialBuckets.sumOf { it.size }
            var verifiedCount = 0
            val buf = ByteArray(IO_BUFFER_BYTES)

            for (bucket in partialBuckets) {
                ctx.ensureActive()
                val byFullHash = HashMap<String, MutableList<FileNode>>()
                for (node in bucket) {
                    ctx.ensureActive()
                    verifiedCount++
                    onProgress(
                        DuplicateProgress(
                            "Verifying SHA-256 checksums…",
                            node.name,
                            verifiedCount,
                            fullCandidates,
                            groups.size
                        )
                    )
                    val digest = runCatching { computeFullSha256(context, node, buf) }.getOrNull() ?: continue
                    byFullHash.getOrPut(digest) { mutableListOf() }.add(node)
                }
                byFullHash.forEach { (hash, matched) ->
                    if (matched.size > 1) {
                        groups.add(
                            DuplicateGroup(
                                sha256 = hash,
                                sizeBytes = matched.first().sizeBytes,
                                files = matched.sortedBy { it.path.lowercase(Locale.ROOT) }
                            )
                        )
                    }
                }
            }

            val sortedGroups = groups.sortedByDescending { it.wastedBytes }
            DuplicateScanReport(
                rootLabel = rootLabel,
                scannedFiles = allFiles.size,
                totalScannedBytes = totalBytes,
                groups = sortedGroups,
                totalDuplicateFiles = sortedGroups.sumOf { (it.files.size - 1).coerceAtLeast(0) },
                totalWastedBytes = sortedGroups.sumOf { it.wastedBytes },
                elapsedMillis = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
            )
        }
    }

    private suspend fun computePartialHash(context: Context, node: FileNode): String {
        val md = MessageDigest.getInstance("SHA-256")
        if (node.backend == BackendType.LOCAL && node.uri?.scheme == "file" || node.backend == BackendType.LOCAL) {
            val f = File(node.path)
            val len = f.length()
            if (len <= SAMPLE_CHUNK_BYTES * 3L) {
                return computeFullSha256(context, node, ByteArray(IO_BUFFER_BYTES))
            }
            RandomAccessFile(f, "r").use { raf ->
                val chunk = ByteArray(SAMPLE_CHUNK_BYTES)
                raf.seek(0L)
                val r1 = raf.read(chunk)
                if (r1 > 0) md.update(chunk, 0, r1)

                raf.seek((len / 2L) - (SAMPLE_CHUNK_BYTES / 2L))
                val r2 = raf.read(chunk)
                if (r2 > 0) md.update(chunk, 0, r2)

                raf.seek((len - SAMPLE_CHUNK_BYTES).coerceAtLeast(0L))
                val r3 = raf.read(chunk)
                if (r3 > 0) md.update(chunk, 0, r3)
            }
        } else if (node.uri != null) {
            context.contentResolver.openInputStream(node.uri)?.use { inp ->
                val chunk = ByteArray(SAMPLE_CHUNK_BYTES)
                val r = inp.read(chunk)
                if (r > 0) md.update(chunk, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun computeFullSha256(context: Context, node: FileNode, buf: ByteArray): String {
        val ctx = currentCoroutineContext()
        val md = MessageDigest.getInstance("SHA-256")
        val inp = if (node.backend == BackendType.SAF && node.uri != null) {
            context.contentResolver.openInputStream(node.uri) ?: error("Cannot read SAF stream")
        } else {
            FileInputStream(File(node.path))
        }
        inp.use { stream ->
            while (true) {
                ctx.ensureActive()
                val n = stream.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun removeOrQuarantineDuplicates(
        context: Context,
        repository: FileSystemRepository,
        toRemove: List<FileNode>,
        quarantineDir: File?,
        rootEnabled: Boolean
    ): Result<Pair<Int, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            var removedCount = 0
            var reclaimedBytes = 0L
            quarantineDir?.mkdirs()
            for (node in toRemove) {
                ctx.ensureActive()
                if (quarantineDir != null && node.backend == BackendType.LOCAL) {
                    val src = File(node.path)
                    if (src.exists()) {
                        var dst = File(quarantineDir, src.name)
                        var n = 1
                        while (dst.exists()) {
                            val base = src.nameWithoutExtension
                            val ext = src.extension
                            dst = File(quarantineDir, if (ext.isNotEmpty()) "${base}_dup$n.$ext" else "${base}_dup$n")
                            n++
                        }
                        val moved = src.renameTo(dst) || runCatching {
                            src.copyTo(dst, overwrite = true)
                            if (dst.length() == src.length()) src.delete() else {
                                runCatching { dst.delete() }
                                false
                            }
                        }.getOrDefault(false)
                        if (moved) {
                            removedCount++
                            reclaimedBytes += node.sizeBytes
                        }
                    }
                } else {
                    if (repository.deleteNode(node, rootEnabled).isSuccess) {
                        removedCount++
                        reclaimedBytes += node.sizeBytes
                    }
                }
            }
            removedCount to reclaimedBytes
        }
    }
}
