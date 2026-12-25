package com.example.data.ops

import android.content.Context
import android.net.Uri
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.OperationPauseGate
import com.example.data.PaneState
import com.example.data.TransferPlan
import com.example.data.TransferProgressCallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class StorageDisconnectedException(message: String) : IllegalStateException(message)

class VerificationFailedException(message: String) : IllegalStateException(message)

data class BatchRenameMapping(
    val node: FileNode,
    val newName: String
)

data class TransactionExecutionSummary(
    val transactionId: String,
    val phase: TransactionPhase,
    val committedCount: Int,
    val totalCount: Int,
    val message: String
)

/**
 * Orchestrates crash-safe, verifiable, rollback-capable file transfers and batch renames
 * backed by [TransactionJournalRepository] and [FileEngineSafety].
 */
class TransactionalFileEngine(
    private val context: Context,
    private val repository: FileSystemRepository,
    val journal: TransactionJournalRepository
) {
    companion object {
        private const val HASH_VERIFY_CAP_BYTES = 64L * 1024L * 1024L
    }

    suspend fun executeTransfer(
        sources: List<FileNode>,
        destPane: PaneState,
        move: Boolean,
        strategy: OverwriteStrategy,
        rootEnabled: Boolean,
        plan: TransferPlan,
        onProgress: TransferProgressCallback? = null
    ): TransactionExecutionSummary = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        val txId = java.util.UUID.randomUUID().toString()
        val sourceRoot = sources.firstOrNull()?.path?.let { File(it).parent ?: it }.orEmpty()

        // 1. Free-space preflight (when writing to local storage)
        if (destPane.backend == BackendType.LOCAL && repository.parseArchiveVirtualPath(destPane.currentPath) == null) {
            val required = if (move && sources.all { it.backend == BackendType.LOCAL && isSameMount(File(it.path), File(destPane.currentPath)) }) {
                0L // Atomic rename on same filesystem needs zero extra blocks
            } else {
                plan.totalBytes
            }
            if (required > 0L) {
                FileEngineSafety.checkFreeSpace(File(destPane.currentPath), required).getOrThrow()
            }
        }

        // 2. Build item plan & capture source metadata/hashes
        val destArchiveVirtual = repository.parseArchiveVirtualPath(destPane.currentPath)
        val itemEntries = sources.mapIndexed { idx, src ->
            val srcFile = if (src.backend == BackendType.LOCAL && !src.isVirtualArchiveEntry) File(src.path) else null
            if (srcFile != null) {
                FileEngineSafety.assertSafeWithinBoundary(srcFile, srcFile.parentFile ?: srcFile, allowRootSymlink = true)
            }
            val snap = if (srcFile != null && srcFile.exists()) FileEngineSafety.capturePermissions(srcFile) else FilePermissionSnapshot(
                lastModifiedMillis = src.lastModifiedMillis,
                readable = src.isReadable,
                writable = src.isWritable,
                executable = false
            )
            val destTargetPath = if (destPane.backend == BackendType.LOCAL && destArchiveVirtual == null) {
                val dstDir = File(destPane.currentPath)
                when (strategy) {
                    OverwriteStrategy.RENAME_UNIQUE -> {
                        val sameParentMove = move && srcFile?.parentFile?.canonicalPath == dstDir.canonicalPath
                        if (sameParentMove) src.path
                        else repository.resolveUniqueLocalTargetPublic(dstDir, src.name).absolutePath
                    }
                    OverwriteStrategy.SAFE_OVERWRITE, OverwriteStrategy.SKIP -> {
                        File(dstDir, src.name).absolutePath
                    }
                }
            } else {
                "${destPane.currentPath.trimEnd('/')}/${src.name}"
            }
            val expectedBytes = if (srcFile != null && srcFile.isFile) srcFile.length() else src.sizeBytes.coerceAtLeast(0L)
            val srcHash = if (move && srcFile != null && srcFile.isFile && expectedBytes in 1L..HASH_VERIFY_CAP_BYTES) {
                runCatching { FileEngineSafety.computeSha256(srcFile) }.getOrDefault("")
            } else ""

            TransactionItemRecord(
                index = idx,
                sourcePath = src.path,
                sourceName = src.name,
                sourceBackend = src.backend,
                sourceUri = src.uri?.toString(),
                destPath = destTargetPath,
                destBackend = destPane.backend,
                destUri = destPane.currentUri?.toString(),
                isDirectory = src.isDirectory,
                expectedBytes = expectedBytes,
                sourceSha256 = srcHash,
                preservedModifiedMillis = snap.lastModifiedMillis,
                preservedReadable = snap.readable,
                preservedWritable = snap.writable,
                preservedExecutable = snap.executable,
                status = TransactionItemStatus.PENDING
            )
        }

        // 3. PREPARED phase persisted atomically before mutating files
        val prepared = journal.recordPrepared(
            TransactionRecord(
                id = txId,
                kind = if (move) TransactionKind.MOVE else TransactionKind.COPY,
                strategy = strategy,
                title = "${if (move) "Move" else "Copy"} ${sources.size} item(s) to ${destPane.currentLabel}",
                sourceRootPath = sourceRoot,
                destRootPath = destPane.currentPath,
                destBackend = destPane.backend,
                phase = TransactionPhase.PREPARED,
                totalBytesExpected = plan.totalBytes,
                bytesCompleted = 0L,
                items = itemEntries,
                diagnosticMessage = "Prepared (${strategy.label})"
            )
        )

        return@withContext runPreparedTransaction(
            record = prepared,
            sources = sources,
            destPane = destPane,
            rootEnabled = rootEnabled,
            onProgress = onProgress,
            ctx = ctx
        )
    }

    suspend fun resumeTransaction(
        txId: String,
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback? = null
    ): Result<TransactionExecutionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val record = journal.getRecord(txId) ?: error("Transaction not found")
            if (record.kind == TransactionKind.BATCH_RENAME) {
                error("Interrupted batch renames should be rolled back or re-run safely.")
            }
            if (!record.phase.isRecoverable && record.phase != TransactionPhase.PREPARED) {
                error("Transaction is already ${record.phase.label}")
            }
            if (record.destBackend == BackendType.LOCAL && !repository.isLocalDirectoryAccessible(record.destRootPath)) {
                throw StorageDisconnectedException("Destination storage unavailable: ${record.destRootPath}")
            }
            val destPane = PaneState(
                id = com.example.data.PaneId.RIGHT,
                currentPath = record.destRootPath,
                currentUri = record.items.firstOrNull()?.destUri?.let { Uri.parse(it) },
                currentLabel = File(record.destRootPath).name.ifBlank { record.destRootPath },
                backend = record.destBackend
            )
            val reconstructedSources = record.items.map { item ->
                val uri = item.sourceUri?.let { Uri.parse(it) }
                if (item.sourceBackend == BackendType.LOCAL) {
                    val f = File(item.sourcePath)
                    if (f.exists()) repository.fileNodeFromLocal(f)
                    else FileNode(
                        id = "tx:${item.sourcePath}",
                        name = item.sourceName,
                        path = item.sourcePath,
                        uri = uri,
                        isDirectory = item.isDirectory,
                        sizeBytes = item.expectedBytes,
                        lastModifiedMillis = item.preservedModifiedMillis,
                        mimeType = FileClassifier.mimeTypeForExtension(item.sourceName.substringAfterLast('.', "")),
                        extension = item.sourceName.substringAfterLast('.', ""),
                        category = if (item.isDirectory) com.example.data.FileCategory.FOLDER
                        else FileClassifier.classifyExtension(item.sourceName.substringAfterLast('.', "")),
                        backend = item.sourceBackend
                    )
                } else {
                    FileNode(
                        id = "tx:${item.sourcePath}",
                        name = item.sourceName,
                        path = item.sourcePath,
                        uri = uri,
                        isDirectory = item.isDirectory,
                        sizeBytes = item.expectedBytes,
                        lastModifiedMillis = item.preservedModifiedMillis,
                        mimeType = FileClassifier.mimeTypeForExtension(item.sourceName.substringAfterLast('.', "")),
                        extension = item.sourceName.substringAfterLast('.', ""),
                        category = if (item.isDirectory) com.example.data.FileCategory.FOLDER
                        else FileClassifier.classifyExtension(item.sourceName.substringAfterLast('.', "")),
                        backend = item.sourceBackend
                    )
                }
            }
            runPreparedTransaction(
                record = record,
                sources = reconstructedSources,
                destPane = destPane,
                rootEnabled = rootEnabled,
                onProgress = onProgress,
                ctx = ctx
            )
        }
    }

    private suspend fun runPreparedTransaction(
        record: TransactionRecord,
        sources: List<FileNode>,
        destPane: PaneState,
        rootEnabled: Boolean,
        onProgress: TransferProgressCallback?,
        ctx: kotlin.coroutines.CoroutineContext
    ): TransactionExecutionSummary {
        val txId = record.id
        val isMove = record.kind == TransactionKind.MOVE
        var bytesDone = record.bytesCompleted
        var committed = 0

        journal.updatePhase(txId, TransactionPhase.RUNNING, "Executing transfer…", bytesCompleted = bytesDone)
        OperationLog.info("Transaction", "Running ${record.kind.label} tx=${txId.take(8)} (${record.items.size} items)")

        try {
            for (i in record.items.indices) {
                ctx.ensureActive()
                OperationPauseGate.awaitIfPausedBlocking(ctx)

                val item = journal.getRecord(txId)?.items?.getOrNull(i) ?: record.items[i]
                if (item.status == TransactionItemStatus.COMMITTED || item.status == TransactionItemStatus.SKIPPED) {
                    if (item.status == TransactionItemStatus.COMMITTED) committed++
                    continue
                }
                val srcNode = sources.getOrNull(i) ?: continue

                // Storage-loss detection check before processing each item
                if (item.sourceBackend == BackendType.LOCAL && !srcNode.isVirtualArchiveEntry && !File(item.sourcePath).exists()) {
                    // If dest already exists & verified during prior run, we can finish verification/commit cleanly
                    val dstCheck = File(item.destPath)
                    if (!(item.status == TransactionItemStatus.VERIFIED && dstCheck.exists())) {
                        throw StorageDisconnectedException("Source disappeared or volume unmounted: ${item.sourceName}")
                    }
                }
                if (destPane.backend == BackendType.LOCAL && repository.parseArchiveVirtualPath(destPane.currentPath) == null) {
                    if (!repository.isLocalDirectoryAccessible(destPane.currentPath)) {
                        throw StorageDisconnectedException("Destination storage became unavailable: ${destPane.currentPath}")
                    }
                }

                // Local-to-Local transactional pipeline with SAFE_OVERWRITE, .pvpart, VERIFYING, COMMITTING!
                if (srcNode.backend == BackendType.LOCAL &&
                    destPane.backend == BackendType.LOCAL &&
                    !srcNode.isVirtualArchiveEntry &&
                    repository.parseArchiveVirtualPath(destPane.currentPath) == null
                ) {
                    val srcFile = File(item.sourcePath)
                    val targetFile = File(item.destPath)

                    if (item.status != TransactionItemStatus.VERIFIED) {
                        // Skip strategy check
                        if (record.strategy == OverwriteStrategy.SKIP && targetFile.exists() && targetFile.canonicalPath != srcFile.canonicalPath) {
                            journal.updateItem(txId, item.index) {
                                it.copy(status = TransactionItemStatus.SKIPPED, error = "Skipped existing destination")
                            }
                            onProgress?.onProgress(item.sourceName, 0L, 1)
                            continue
                        }

                        // Safe Overwrite: backup existing destination before modifying!
                        var backupPath = item.overwriteBackupPath
                        if (record.strategy == OverwriteStrategy.SAFE_OVERWRITE &&
                            targetFile.exists() &&
                            targetFile.canonicalPath != srcFile.canonicalPath &&
                            backupPath == null
                        ) {
                            val bFile = journal.createOverwriteBackup(txId, item.index, targetFile)
                                ?: error("Failed to create safe backup for ${targetFile.name}")
                            backupPath = bFile.absolutePath
                            journal.updateItem(txId, item.index) {
                                it.copy(overwriteBackupPath = backupPath)
                            }
                        }

                        // Symlink containment check before copying
                        FileEngineSafety.assertSafeWithinBoundary(srcFile, srcFile.parentFile ?: srcFile, allowRootSymlink = true)

                        val canAtomicRename = isMove &&
                            backupPath == null &&
                            !targetFile.exists() &&
                            isSameMount(srcFile, targetFile.parentFile ?: File(destPane.currentPath)) &&
                            srcFile.renameTo(targetFile)

                        if (!canAtomicRename) {
                            if (targetFile.exists() && record.strategy == OverwriteStrategy.SAFE_OVERWRITE) {
                                if (targetFile.isDirectory) targetFile.deleteRecursively() else targetFile.delete()
                            }
                            repository.copyLocalNodeTransactional(
                                src = srcFile,
                                dst = targetFile,
                                boundaryRoot = srcFile.parentFile ?: srcFile,
                                ctx = ctx,
                                onProgress = { name, delta, filesDelta ->
                                    bytesDone += delta
                                    onProgress?.onProgress(name, delta, filesDelta)
                                }
                            )
                        } else {
                            onProgress?.onProgress(item.sourceName, item.expectedBytes, 1)
                            bytesDone += item.expectedBytes
                        }

                        journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                            it.copy(status = TransactionItemStatus.COPIED, overwriteBackupPath = backupPath)
                        }

                        // 4. VERIFYING phase
                        journal.updatePhase(txId, TransactionPhase.VERIFYING, "Verifying ${item.sourceName}…", bytesCompleted = bytesDone)
                        if (!targetFile.exists()) {
                            throw VerificationFailedException("Destination missing after transfer: ${targetFile.name}")
                        }
                        var destSha = ""
                        var actualBytes = item.expectedBytes
                        if (!item.isDirectory) {
                            actualBytes = targetFile.length()
                            if (item.expectedBytes >= 0L && actualBytes != item.expectedBytes) {
                                throw VerificationFailedException(
                                    "Size mismatch on ${targetFile.name}: expected ${item.expectedBytes} B, got $actualBytes B"
                                )
                            }
                            if (item.sourceSha256.isNotEmpty() && actualBytes <= HASH_VERIFY_CAP_BYTES) {
                                destSha = FileEngineSafety.computeSha256(targetFile)
                                if (destSha != item.sourceSha256) {
                                    throw VerificationFailedException("SHA-256 verification failed for ${targetFile.name}")
                                }
                            }
                        }
                        journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                            it.copy(
                                status = TransactionItemStatus.VERIFIED,
                                actualDestBytes = actualBytes,
                                destSha256 = destSha
                            )
                        }
                    }

                    // 5. COMMITTING phase: apply preserved permissions/mtime and delete source ONLY after verification
                    journal.updatePhase(txId, TransactionPhase.COMMITTING, "Committing ${item.sourceName}…", bytesCompleted = bytesDone)
                    val snap = FilePermissionSnapshot(
                        lastModifiedMillis = item.preservedModifiedMillis,
                        readable = item.preservedReadable,
                        writable = item.preservedWritable,
                        executable = item.preservedExecutable
                    )
                    if (targetFile.exists()) {
                        FileEngineSafety.applyPermissions(targetFile, snap)
                    }
                    if (isMove && srcFile.exists() && srcFile.canonicalPath != targetFile.canonicalPath) {
                        val deleted = if (srcFile.isDirectory) srcFile.deleteRecursively() else srcFile.delete()
                        if (!deleted && srcFile.exists()) {
                            error("Verified copy succeeded, but failed to delete source ${srcFile.name}")
                        }
                    }
                    committed++
                    journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                        it.copy(status = TransactionItemStatus.COMMITTED, error = null)
                    }
                } else {
                    // Cross-backend (SAF / Root / Archive virtual): delegate copy, then verify, then delete source if move
                    val copyRes = repository.copyOrMoveNode(
                        source = srcNode,
                        destPane = destPane,
                        move = false,
                        rootEnabled = rootEnabled,
                        onProgress = { name, delta, filesDelta ->
                            bytesDone += delta
                            onProgress?.onProgress(name, delta, filesDelta)
                        }
                    )
                    if (copyRes.isFailure) throw (copyRes.exceptionOrNull() ?: error("Transfer failed"))

                    journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                        it.copy(status = TransactionItemStatus.COPIED)
                    }
                    journal.updatePhase(txId, TransactionPhase.VERIFYING, "Verifying ${item.sourceName}…", bytesCompleted = bytesDone)
                    if (destPane.backend == BackendType.LOCAL && repository.parseArchiveVirtualPath(destPane.currentPath) == null) {
                        val candidate = File(item.destPath)
                        if (candidate.exists() && !item.isDirectory && item.expectedBytes >= 0L && candidate.length() != item.expectedBytes) {
                            throw VerificationFailedException("Destination size mismatch on ${candidate.name}")
                        }
                    }
                    journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                        it.copy(status = TransactionItemStatus.VERIFIED)
                    }

                    journal.updatePhase(txId, TransactionPhase.COMMITTING, "Committing ${item.sourceName}…", bytesCompleted = bytesDone)
                    if (isMove) {
                        repository.deleteNode(srcNode, rootEnabled).getOrThrow()
                    }
                    committed++
                    journal.updateItem(txId, item.index, bytesCompleted = bytesDone) {
                        it.copy(status = TransactionItemStatus.COMMITTED, error = null)
                    }
                }

                // Restore phase label to RUNNING for remaining items
                if (i < record.items.lastIndex) {
                    journal.updatePhase(txId, TransactionPhase.RUNNING, "Transferred ${i + 1}/${record.items.size}", bytesCompleted = bytesDone)
                }
            }

            val diag = "Completed $committed/${record.items.size} item(s) • ${FileClassifier.formatBytes(bytesDone)} verified"
            journal.updatePhase(txId, TransactionPhase.COMPLETED, diag, bytesCompleted = bytesDone)
            OperationLog.info("Transaction", "Completed tx=${txId.take(8)}: $diag")
            return TransactionExecutionSummary(txId, TransactionPhase.COMPLETED, committed, record.items.size, diag)
        } catch (ce: CancellationException) {
            val diag = "Interrupted/paused at $committed/${record.items.size} item(s)"
            journal.updatePhase(txId, TransactionPhase.INTERRUPTED, diag, bytesCompleted = bytesDone)
            OperationLog.warn("Transaction", "Interrupted tx=${txId.take(8)}: $diag")
            throw ce
        } catch (sde: StorageDisconnectedException) {
            val diag = sde.message ?: "Storage volume disconnected mid-operation"
            journal.updatePhase(txId, TransactionPhase.PAUSED_STORAGE_LOSS, diag, bytesCompleted = bytesDone)
            OperationLog.error("Transaction", "Storage loss tx=${txId.take(8)}", sde, diag)
            return TransactionExecutionSummary(txId, TransactionPhase.PAUSED_STORAGE_LOSS, committed, record.items.size, diag)
        } catch (t: Throwable) {
            val diag = t.message ?: "Operation failed"
            journal.updatePhase(txId, TransactionPhase.FAILED, diag, bytesCompleted = bytesDone)
            OperationLog.error("Transaction", "Failed tx=${txId.take(8)}", t, diag)
            return TransactionExecutionSummary(txId, TransactionPhase.FAILED, committed, record.items.size, diag)
        }
    }

    suspend fun executeBatchRename(
        mappings: List<BatchRenameMapping>,
        parentDirPath: String,
        rootEnabled: Boolean
    ): Result<TransactionExecutionSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val txId = java.util.UUID.randomUUID().toString()
            val itemEntries = mappings.mapIndexed { idx, map ->
                val f = File(map.node.path)
                val snap = if (f.exists()) FileEngineSafety.capturePermissions(f) else FilePermissionSnapshot()
                val parent = f.parentFile ?: File(parentDirPath)
                TransactionItemRecord(
                    index = idx,
                    sourcePath = map.node.path,
                    sourceName = map.node.name,
                    sourceBackend = map.node.backend,
                    sourceUri = map.node.uri?.toString(),
                    destPath = if (map.node.backend == BackendType.LOCAL) File(parent, map.newName).absolutePath else map.newName,
                    destBackend = map.node.backend,
                    isDirectory = map.node.isDirectory,
                    expectedBytes = map.node.sizeBytes,
                    preservedModifiedMillis = snap.lastModifiedMillis,
                    preservedReadable = snap.readable,
                    preservedWritable = snap.writable,
                    preservedExecutable = snap.executable
                )
            }
            val prepared = journal.recordPrepared(
                TransactionRecord(
                    id = txId,
                    kind = TransactionKind.BATCH_RENAME,
                    strategy = OverwriteStrategy.RENAME_UNIQUE,
                    title = "Batch rename ${mappings.size} item(s)",
                    sourceRootPath = parentDirPath,
                    destRootPath = parentDirPath,
                    destBackend = mappings.firstOrNull()?.node?.backend ?: BackendType.LOCAL,
                    phase = TransactionPhase.PREPARED,
                    items = itemEntries,
                    diagnosticMessage = "Prepared batch rename"
                )
            )
            journal.updatePhase(txId, TransactionPhase.RUNNING, "Renaming ${mappings.size} item(s)…")
            var done = 0
            try {
                // Two-phase safe rename for local files when cycles exist (e.g. a->b, b->a)
                val stagePairs = mutableListOf<Triple<TransactionItemRecord, File, File>>()
                for ((idx, map) in mappings.withIndex()) {
                    val item = prepared.items[idx]
                    if (map.node.name == map.newName) {
                        journal.updateItem(txId, idx) { it.copy(status = TransactionItemStatus.SKIPPED) }
                        continue
                    }
                    if (map.node.backend == BackendType.LOCAL) {
                        val src = File(map.node.path)
                        val tmp = File(src.parentFile, ".pv_ren_tmp_${txId.take(6)}_$idx")
                        val dst = File(item.destPath)
                        if (!src.renameTo(tmp)) error("Cannot stage rename for ${src.name}")
                        stagePairs.add(Triple(item, tmp, dst))
                    } else {
                        repository.renameNode(map.node, map.newName, rootEnabled).getOrThrow()
                        done++
                        journal.updateItem(txId, idx) { it.copy(status = TransactionItemStatus.COMMITTED) }
                    }
                }
                journal.updatePhase(txId, TransactionPhase.COMMITTING, "Committing renamed entries…")
                for ((item, tmp, dst) in stagePairs) {
                    if (dst.exists()) {
                        val backup = journal.createOverwriteBackup(txId, item.index, dst)
                        if (backup != null) {
                            journal.updateItem(txId, item.index) { it.copy(overwriteBackupPath = backup.absolutePath) }
                            if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
                        }
                    }
                    if (!tmp.renameTo(dst)) error("Failed to finalize rename to ${dst.name}")
                    FileEngineSafety.applyPermissions(
                        dst,
                        FilePermissionSnapshot(
                            lastModifiedMillis = item.preservedModifiedMillis,
                            readable = item.preservedReadable,
                            writable = item.preservedWritable,
                            executable = item.preservedExecutable
                        )
                    )
                    done++
                    journal.updateItem(txId, item.index) { it.copy(status = TransactionItemStatus.COMMITTED) }
                }
                val diag = "Renamed $done/${mappings.size} item(s)"
                journal.updatePhase(txId, TransactionPhase.COMPLETED, diag)
                TransactionExecutionSummary(txId, TransactionPhase.COMPLETED, done, mappings.size, diag)
            } catch (t: Throwable) {
                journal.updatePhase(txId, TransactionPhase.FAILED, t.message ?: "Batch rename failed")
                throw t
            }
        }
    }

    /**
     * Reverses a completed, failed, or interrupted local transaction:
     * - For COPY: deletes created destination targets and restores any overwritten backups.
     * - For MOVE: moves verified destination files back to source paths and restores any overwritten backups.
     * - For BATCH_RENAME: renames destinations back to original source names.
     */
    suspend fun rollbackTransaction(txId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val record = journal.getRecord(txId) ?: error("Transaction record missing")
            if (!record.phase.canRollback) error("Transaction cannot be rolled back from ${record.phase.label}")
            if (record.destBackend != BackendType.LOCAL) {
                error("Rollback is supported for Local storage transactions")
            }

            var reversed = 0
            for (item in record.items.reversed()) {
                val destFile = File(item.destPath)
                val srcFile = File(item.sourcePath)
                val backupFile = item.overwriteBackupPath?.let { File(it) }?.takeIf { it.exists() }

                when (record.kind) {
                    TransactionKind.COPY, TransactionKind.SAFE_OVERWRITE -> {
                        if (destFile.exists() && destFile.canonicalPath != srcFile.canonicalPath) {
                            if (destFile.isDirectory) destFile.deleteRecursively() else destFile.delete()
                            reversed++
                        }
                        if (backupFile != null) {
                            if (backupFile.isDirectory) backupFile.copyRecursively(destFile, overwrite = true)
                            else FileEngineSafety.copyFilePreserving(backupFile, destFile)
                            FileEngineSafety.applyPermissions(
                                destFile,
                                FilePermissionSnapshot(
                                    lastModifiedMillis = item.preservedModifiedMillis,
                                    readable = item.preservedReadable,
                                    writable = item.preservedWritable,
                                    executable = item.preservedExecutable
                                )
                            )
                        }
                    }
                    TransactionKind.MOVE, TransactionKind.BATCH_RENAME -> {
                        if (destFile.exists() && destFile.canonicalPath != srcFile.canonicalPath) {
                            srcFile.parentFile?.mkdirs()
                            if (!srcFile.exists()) {
                                val movedBack = destFile.renameTo(srcFile)
                                if (!movedBack) {
                                    if (destFile.isDirectory) {
                                        destFile.copyRecursively(srcFile, overwrite = false)
                                        destFile.deleteRecursively()
                                    } else {
                                        FileEngineSafety.copyFilePreserving(destFile, srcFile)
                                        destFile.delete()
                                    }
                                }
                                reversed++
                            }
                        }
                        if (backupFile != null) {
                            if (backupFile.isDirectory) backupFile.copyRecursively(destFile, overwrite = true)
                            else FileEngineSafety.copyFilePreserving(backupFile, destFile)
                        }
                    }
                    TransactionKind.REMOTE_DOWNLOAD -> {
                        if (destFile.exists()) {
                            destFile.delete()
                            reversed++
                        }
                        if (backupFile != null) FileEngineSafety.copyFilePreserving(backupFile, destFile)
                    }
                    TransactionKind.REMOTE_UPLOAD -> Unit
                }

                journal.updateItem(txId, item.index) {
                    it.copy(status = TransactionItemStatus.ROLLED_BACK)
                }
            }
            journal.deleteBackupDir(txId)
            val msg = "Rolled back $reversed item(s)"
            journal.updatePhase(txId, TransactionPhase.ROLLED_BACK, msg)
            OperationLog.info("Transaction", "Rollback tx=${txId.take(8)}: $msg")
            msg
        }
    }

    private fun isSameMount(a: File, bDir: File): Boolean {
        return runCatching {
            val sa = a.canonicalPath.trimEnd('/').split('/').take(4)
            val sb = bDir.canonicalPath.trimEnd('/').split('/').take(4)
            sa == sb
        }.getOrDefault(false)
    }
}
