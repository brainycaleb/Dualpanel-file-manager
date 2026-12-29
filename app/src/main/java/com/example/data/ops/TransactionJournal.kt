package com.example.data.ops

import android.content.Context
import android.os.StatFs
import android.system.Os
import androidx.compose.runtime.Immutable
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.LinuxPosixMetadataEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.util.UUID

enum class TransactionKind(val label: String) {
    COPY("Copy"),
    MOVE("Move"),
    BATCH_RENAME("Batch Rename"),
    SAFE_OVERWRITE("Safe Overwrite"),
    REMOTE_DOWNLOAD("Remote Download"),
    REMOTE_UPLOAD("Remote Upload")
}

enum class OverwriteStrategy(val label: String) {
    RENAME_UNIQUE("Keep Both (Unique Name)"),
    SAFE_OVERWRITE("Safe Overwrite (Backup First)"),
    SKIP("Skip Existing")
}

enum class TransactionPhase(val label: String) {
    PREPARED("Prepared"),
    RUNNING("Running"),
    VERIFYING("Verifying"),
    COMMITTING("Committing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    INTERRUPTED("Interrupted"),
    PAUSED_STORAGE_LOSS("Storage Lost"),
    ROLLED_BACK("Rolled Back");

    val isRecoverable: Boolean
        get() = this == INTERRUPTED || this == FAILED || this == PAUSED_STORAGE_LOSS

    val canRollback: Boolean
        get() = this == COMPLETED || this == FAILED || this == INTERRUPTED || this == PAUSED_STORAGE_LOSS
}

enum class TransactionItemStatus {
    PENDING,
    COPIED,
    VERIFIED,
    COMMITTED,
    SKIPPED,
    FAILED,
    ROLLED_BACK
}

@Immutable
data class FilePermissionSnapshot(
    val lastModifiedMillis: Long = 0L,
    val readable: Boolean = true,
    val writable: Boolean = true,
    val executable: Boolean = false,
    val posixMask: String = "",
    val modeBits: Int = -1
)

@Immutable
data class TransactionItemRecord(
    val index: Int,
    val sourcePath: String,
    val sourceName: String,
    val sourceBackend: BackendType,
    val sourceUri: String? = null,
    val destPath: String,
    val destBackend: BackendType,
    val destUri: String? = null,
    val isDirectory: Boolean = false,
    val expectedBytes: Long = 0L,
    val actualDestBytes: Long = 0L,
    val sourceSha256: String = "",
    val destSha256: String = "",
    val preservedModifiedMillis: Long = 0L,
    val preservedReadable: Boolean = true,
    val preservedWritable: Boolean = true,
    val preservedExecutable: Boolean = false,
    val overwriteBackupPath: String? = null,
    val status: TransactionItemStatus = TransactionItemStatus.PENDING,
    val error: String? = null
)

@Immutable
data class TransactionRecord(
    val id: String = UUID.randomUUID().toString(),
    val kind: TransactionKind,
    val strategy: OverwriteStrategy = OverwriteStrategy.RENAME_UNIQUE,
    val title: String,
    val sourceRootPath: String,
    val destRootPath: String,
    val destBackend: BackendType = BackendType.LOCAL,
    val phase: TransactionPhase = TransactionPhase.PREPARED,
    val totalBytesExpected: Long = 0L,
    val bytesCompleted: Long = 0L,
    val items: List<TransactionItemRecord> = emptyList(),
    val diagnosticMessage: String = "Prepared",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
) {
    val completedItemCount: Int
        get() = items.count { it.status == TransactionItemStatus.COMMITTED || it.status == TransactionItemStatus.VERIFIED }
}

/**
 * Safety & verification utilities shared by the transactional file engine:
 * - Symlink boundary & escape protection
 * - Free-space preflight via StatFs
 * - POSIX/Java permission & mtime capture/apply
 * - Partial-file (.pvpart) atomic staging helpers
 * - Streaming SHA-256 verification
 */
object FileEngineSafety {
    const val PARTIAL_SUFFIX = ".pvpart"

    fun isSymbolicLink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    fun nearestExistingAncestor(dir: File): File {
        var cur: File? = dir
        while (cur != null && !cur.exists()) {
            cur = cur.parentFile
        }
        return cur ?: dir
    }

    fun resolveCanonicalRoot(dir: File): File =
        runCatching { dir.canonicalFile }.getOrDefault(dir.absoluteFile)

    /**
     * Prevents traversing symbolic links or path-canonical escapes outside [boundaryRoot].
     */
    fun assertSafeWithinBoundary(candidate: File, boundaryRoot: File, allowRootSymlink: Boolean = true) {
        val boundaryCanon = resolveCanonicalRoot(boundaryRoot).path
        val candidateAbs = candidate.absoluteFile
        val isRootItself = candidateAbs.path == boundaryRoot.absolutePath
        if (!(allowRootSymlink && isRootItself) && isSymbolicLink(candidateAbs)) {
            throw SecurityException("Symlink blocked during traversal: ${candidate.name}")
        }
        val candCanon = resolveCanonicalRoot(candidate).path
        val inside = candCanon == boundaryCanon || candCanon.startsWith(boundaryCanon + File.separator)
        if (!inside) {
            throw SecurityException("Path escapes selected directory boundary: ${candidate.name}")
        }
    }

    fun checkFreeSpace(destDir: File, requiredBytes: Long, safetyHeadroomBytes: Long = 4096L): Result<Long> {
        return runCatching {
            val probe = nearestExistingAncestor(destDir)
            if (!probe.exists()) return@runCatching Long.MAX_VALUE
            val stat = StatFs(probe.absolutePath)
            val avail = stat.availableBytes
            if (avail <= 0L) return@runCatching Long.MAX_VALUE
            val needed = (requiredBytes.coerceAtLeast(0L)) + safetyHeadroomBytes
            if (requiredBytes > 0L && avail < needed) {
                error(
                    "Insufficient free space: need ${FileClassifier.formatBytes(needed)}, " +
                        "only ${FileClassifier.formatBytes(avail)} available on ${probe.name.ifBlank { probe.absolutePath }}"
                )
            }
            avail
        }
    }

    fun capturePermissions(file: File): FilePermissionSnapshot {
        val quick = LinuxPosixMetadataEngine.quickLstatSummary(file)
        val mtime = if (quick.modifyMillis > 0L) quick.modifyMillis else runCatching { file.lastModified() }.getOrDefault(0L)
        val r = runCatching { file.canRead() }.getOrDefault(true)
        val w = runCatching { file.canWrite() }.getOrDefault(true)
        val x = runCatching { file.canExecute() }.getOrDefault(false)
        val posixStr = if (quick.symbolicMode.length == 10) {
            quick.symbolicMode.substring(1)
        } else {
            runCatching {
                val perms = Files.getPosixFilePermissions(file.toPath())
                buildString {
                    append(if (PosixFilePermission.OWNER_READ in perms) 'r' else '-')
                    append(if (PosixFilePermission.OWNER_WRITE in perms) 'w' else '-')
                    append(if (PosixFilePermission.OWNER_EXECUTE in perms) 'x' else '-')
                    append(if (PosixFilePermission.GROUP_READ in perms) 'r' else '-')
                    append(if (PosixFilePermission.GROUP_WRITE in perms) 'w' else '-')
                    append(if (PosixFilePermission.GROUP_EXECUTE in perms) 'x' else '-')
                    append(if (PosixFilePermission.OTHERS_READ in perms) 'r' else '-')
                    append(if (PosixFilePermission.OTHERS_WRITE in perms) 'w' else '-')
                    append(if (PosixFilePermission.OTHERS_EXECUTE in perms) 'x' else '-')
                }
            }.getOrDefault("")
        }
        return FilePermissionSnapshot(
            lastModifiedMillis = mtime,
            readable = r,
            writable = w,
            executable = x,
            posixMask = posixStr,
            modeBits = quick.modeBits
        )
    }

    fun applyPermissions(target: File, snapshot: FilePermissionSnapshot) {
        val appliedNumeric = if (snapshot.modeBits >= 0) {
            runCatching {
                Os.chmod(target.path, snapshot.modeBits and 0x1FF)
                true
            }.getOrDefault(false)
        } else false

        if (!appliedNumeric && snapshot.posixMask.length == 9) {
            runCatching {
                val set = mutableSetOf<PosixFilePermission>()
                val m = snapshot.posixMask
                if (m[0] == 'r') set.add(PosixFilePermission.OWNER_READ)
                if (m[1] == 'w') set.add(PosixFilePermission.OWNER_WRITE)
                if (m[2] == 'x') set.add(PosixFilePermission.OWNER_EXECUTE)
                if (m[3] == 'r') set.add(PosixFilePermission.GROUP_READ)
                if (m[4] == 'w') set.add(PosixFilePermission.GROUP_WRITE)
                if (m[5] == 'x') set.add(PosixFilePermission.GROUP_EXECUTE)
                if (m[6] == 'r') set.add(PosixFilePermission.OTHERS_READ)
                if (m[7] == 'w') set.add(PosixFilePermission.OTHERS_WRITE)
                if (m[8] == 'x') set.add(PosixFilePermission.OTHERS_EXECUTE)
                Files.setPosixFilePermissions(target.toPath(), set)
            }
        } else if (!appliedNumeric) {
            runCatching { target.setReadable(snapshot.readable, false) }
            runCatching { target.setWritable(snapshot.writable, false) }
            runCatching { target.setExecutable(snapshot.executable, false) }
        }
        if (snapshot.lastModifiedMillis > 0L) {
            runCatching { target.setLastModified(snapshot.lastModifiedMillis) }
        }
    }

    fun buildPartialStagingFile(finalTarget: File): File {
        val parent = finalTarget.parentFile ?: File(".")
        val hiddenPrefix = if (finalTarget.name.startsWith(".")) "" else "."
        return File(parent, "$hiddenPrefix${finalTarget.name}$PARTIAL_SUFFIX.${System.nanoTime().toString(36)}")
    }

    fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { inp ->
            while (true) {
                val r = inp.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun copyFilePreserving(src: File, dst: File) {
        val snap = capturePermissions(src)
        dst.parentFile?.mkdirs()
        val staging = buildPartialStagingFile(dst)
        val swapBak = if (dst.exists()) {
            File(dst.parentFile ?: File("."), ".${dst.name}.swapbak.${System.nanoTime().toString(36)}")
        } else null
        var movedOldToBak = false
        var ok = false
        try {
            FileInputStream(src).use { inp ->
                FileOutputStream(staging).use { out ->
                    inp.copyTo(out, 64 * 1024)
                    out.fd.sync()
                }
            }
            if (swapBak != null && dst.exists()) {
                if (dst.renameTo(swapBak)) {
                    movedOldToBak = true
                } else {
                    FileInputStream(dst).use { inp ->
                        FileOutputStream(swapBak).use { out ->
                            inp.copyTo(out, 64 * 1024)
                            out.fd.sync()
                        }
                    }
                    movedOldToBak = true
                    dst.delete()
                }
            }
            if (!staging.renameTo(dst)) {
                FileInputStream(staging).use { inp ->
                    FileOutputStream(dst).use { out ->
                        inp.copyTo(out, 64 * 1024)
                        out.fd.sync()
                    }
                }
                staging.delete()
            }
            applyPermissions(dst, snap)
            ok = true
        } finally {
            if (!ok) {
                if (staging.exists()) runCatching { staging.delete() }
                if (movedOldToBak && swapBak != null && swapBak.exists() && !dst.exists()) {
                    runCatching {
                        if (!swapBak.renameTo(dst)) {
                            swapBak.copyTo(dst, overwrite = true)
                            swapBak.delete()
                        }
                    }
                }
            } else if (swapBak != null && swapBak.exists()) {
                runCatching { swapBak.delete() }
            }
        }
    }
}

/**
 * Atomic JSON-backed Transaction Journal persisted across restarts for crash recovery,
 * verified moves, safe overwrite backups, storage-loss resume, and operation rollback.
 */
class TransactionJournalRepository(private val filesDir: File) {

    constructor(context: Context) : this(context.filesDir)

    companion object {
        private const val JOURNAL_FILENAME = "panevault_tx_journal.json"
        private const val BACKUP_DIRNAME = ".pv_tx_backups"
        private const val MAX_JOURNAL_RECORDS = 50
    }

    private val lock = Any()
    private val journalFile: File get() = File(filesDir, JOURNAL_FILENAME)
    private val journalBackupFile: File get() = File(filesDir, "$JOURNAL_FILENAME.bak")
    val backupRootDir: File get() = File(filesDir, BACKUP_DIRNAME).apply { mkdirs() }

    @Volatile
    var recoveredFromBackupOnLastLoad: Boolean = false
        private set

    private val _records = MutableStateFlow<List<TransactionRecord>>(emptyList())
    val records: StateFlow<List<TransactionRecord>> = _records.asStateFlow()

    init {
        loadAndRecoverStartup()
    }

    private fun loadAndRecoverStartup() {
        synchronized(lock) {
            val loaded = readFromDisk()
            var recoveredCount = 0
            val reconciled = loaded.map { rec ->
                if (rec.phase == TransactionPhase.PREPARED ||
                    rec.phase == TransactionPhase.RUNNING ||
                    rec.phase == TransactionPhase.VERIFYING ||
                    rec.phase == TransactionPhase.COMMITTING
                ) {
                    recoveredCount++
                    rec.copy(
                        phase = TransactionPhase.INTERRUPTED,
                        updatedAtMillis = System.currentTimeMillis(),
                        diagnosticMessage = "Interrupted during ${rec.phase.label} — ready to Resume or Roll Back"
                    )
                } else rec
            }
            _records.value = reconciled
            if (recoveredCount > 0) {
                writeToDisk(reconciled)
                OperationLog.warn("Journal", "Detected $recoveredCount interrupted operation(s) for crash recovery")
            }
        }
    }

    fun reloadFromDisk() {
        synchronized(lock) {
            _records.value = readFromDisk()
        }
    }

    fun recordPrepared(record: TransactionRecord): TransactionRecord {
        val prepared = record.copy(
            phase = TransactionPhase.PREPARED,
            updatedAtMillis = System.currentTimeMillis()
        )
        upsert(prepared)
        OperationLog.info("Journal", "Prepared ${prepared.kind.label}: ${prepared.title} (${prepared.items.size} items)")
        return prepared
    }

    fun updatePhase(
        txId: String,
        phase: TransactionPhase,
        diagnostic: String? = null,
        bytesCompleted: Long? = null,
        completedAtMillis: Long? = null
    ) {
        synchronized(lock) {
            val next = _records.value.map { rec ->
                if (rec.id != txId) rec
                else rec.copy(
                    phase = phase,
                    diagnosticMessage = diagnostic ?: rec.diagnosticMessage,
                    bytesCompleted = bytesCompleted ?: rec.bytesCompleted,
                    updatedAtMillis = System.currentTimeMillis(),
                    completedAtMillis = completedAtMillis ?: if (phase == TransactionPhase.COMPLETED || phase == TransactionPhase.ROLLED_BACK) {
                        System.currentTimeMillis()
                    } else rec.completedAtMillis
                )
            }
            _records.value = next
            writeToDisk(next)
        }
    }

    fun updateItem(
        txId: String,
        itemIndex: Int,
        bytesCompleted: Long? = null,
        transform: (TransactionItemRecord) -> TransactionItemRecord
    ) {
        synchronized(lock) {
            val next = _records.value.map { rec ->
                if (rec.id != txId) rec
                else {
                    val updatedItems = rec.items.map { item ->
                        if (item.index == itemIndex) transform(item) else item
                    }
                    rec.copy(
                        items = updatedItems,
                        bytesCompleted = bytesCompleted ?: rec.bytesCompleted,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                }
            }
            _records.value = next
            writeToDisk(next)
        }
    }

    fun upsert(record: TransactionRecord) {
        synchronized(lock) {
            val current = _records.value.toMutableList()
            val idx = current.indexOfFirst { it.id == record.id }
            if (idx >= 0) current[idx] = record else current.add(0, record)
            val trimmed = current.take(MAX_JOURNAL_RECORDS)
            _records.value = trimmed
            writeToDisk(trimmed)
        }
    }

    fun getRecord(txId: String): TransactionRecord? = _records.value.firstOrNull { it.id == txId }

    fun createOverwriteBackup(txId: String, itemIndex: Int, existingTarget: File): File? {
        if (!existingTarget.exists()) return null
        val txDir = File(backupRootDir, txId).apply { mkdirs() }
        val backupFile = File(txDir, "${itemIndex}_${existingTarget.name}")
        return runCatching {
            if (existingTarget.isDirectory) {
                copyDirPreserving(existingTarget, backupFile)
            } else {
                FileEngineSafety.copyFilePreserving(existingTarget, backupFile)
            }
            backupFile
        }.getOrNull()
    }

    private fun copyDirPreserving(src: File, dst: File) {
        dst.mkdirs()
        val snap = FileEngineSafety.capturePermissions(src)
        src.listFiles()?.forEach { child ->
            if (!FileEngineSafety.isSymbolicLink(child)) {
                val targetChild = File(dst, child.name)
                if (child.isDirectory) copyDirPreserving(child, targetChild)
                else FileEngineSafety.copyFilePreserving(child, targetChild)
            }
        }
        FileEngineSafety.applyPermissions(dst, snap)
    }

    fun clearFinished() {
        synchronized(lock) {
            val keep = _records.value.filter { it.phase.isRecoverable || it.phase == TransactionPhase.RUNNING || it.phase == TransactionPhase.PREPARED }
            _records.value = keep
            writeToDisk(keep)
            val activeIds = keep.map { it.id }.toSet()
            backupRootDir.listFiles()?.forEach { dir ->
                if (dir.isDirectory && dir.name !in activeIds) {
                    runCatching { dir.deleteRecursively() }
                }
            }
        }
    }

    fun deleteBackupDir(txId: String) {
        runCatching {
            File(backupRootDir, txId).takeIf { it.exists() }?.deleteRecursively()
        }
    }

    private fun parseJournalFile(file: File): Result<List<TransactionRecord>> = runCatching {
        val raw = file.readText(Charsets.UTF_8).trim()
        if (raw.isEmpty()) error("Empty journal file")
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                parseRecord(arr.optJSONObject(i))?.let(::add)
            }
        }
    }

    private fun readFromDisk(): List<TransactionRecord> {
        recoveredFromBackupOnLastLoad = false
        if (journalFile.exists()) {
            val primary = parseJournalFile(journalFile)
            if (primary.isSuccess) return primary.getOrThrow()
            OperationLog.warn(
                "Journal",
                "Primary transaction journal damaged; attempting backup recovery",
                detail = primary.exceptionOrNull()?.message
            )
        }
        if (journalBackupFile.exists()) {
            val backup = parseJournalFile(journalBackupFile)
            if (backup.isSuccess) {
                recoveredFromBackupOnLastLoad = true
                runCatching {
                    val rawBak = journalBackupFile.readText(Charsets.UTF_8)
                    val tmpRestore = File(filesDir, "$JOURNAL_FILENAME.restore.tmp")
                    FileOutputStream(tmpRestore).use { out ->
                        out.write(rawBak.toByteArray(Charsets.UTF_8))
                        out.fd.sync()
                    }
                    if (!tmpRestore.renameTo(journalFile)) {
                        FileOutputStream(journalFile).use { out ->
                            out.write(rawBak.toByteArray(Charsets.UTF_8))
                            out.fd.sync()
                        }
                        tmpRestore.delete()
                    }
                }
                OperationLog.warn("Journal", "Recovered transaction journal from verified backup")
                return backup.getOrThrow()
            }
        }
        return emptyList()
    }

    private fun writeToDisk(records: List<TransactionRecord>) {
        runCatching {
            filesDir.mkdirs()
            val arr = JSONArray()
            records.forEach { arr.put(serializeRecord(it)) }
            val payloadBytes = arr.toString(2).toByteArray(Charsets.UTF_8)

            // 1. Stage & fsync the new journal before touching the current primary or backup
            val tmp = File(filesDir, "$JOURNAL_FILENAME.tmp")
            FileOutputStream(tmp).use { out ->
                out.write(payloadBytes)
                out.fd.sync()
            }

            // 2. Preserve current valid primary journal into synced .bak before replacement
            if (journalFile.exists() && parseJournalFile(journalFile).isSuccess) {
                val bakTmp = File(filesDir, "$JOURNAL_FILENAME.bak.tmp")
                val existingBytes = journalFile.readBytes()
                FileOutputStream(bakTmp).use { out ->
                    out.write(existingBytes)
                    out.fd.sync()
                }
                if (!bakTmp.renameTo(journalBackupFile)) {
                    FileOutputStream(journalBackupFile).use { out ->
                        out.write(existingBytes)
                        out.fd.sync()
                    }
                    bakTmp.delete()
                }
            }

            // 3. Replace primary cleanly without unconditionally unlinking before replacement
            if (!tmp.renameTo(journalFile)) {
                FileOutputStream(journalFile).use { out ->
                    out.write(payloadBytes)
                    out.fd.sync()
                }
                tmp.delete()
            }
        }.onFailure { err ->
            OperationLog.error("Journal", "Failed to persist transaction journal to disk", err)
        }
    }

    private fun serializeRecord(r: TransactionRecord): JSONObject {
        val itemsArr = JSONArray()
        r.items.forEach { item ->
            itemsArr.put(
                JSONObject().apply {
                    put("index", item.index)
                    put("sourcePath", item.sourcePath)
                    put("sourceName", item.sourceName)
                    put("sourceBackend", item.sourceBackend.name)
                    if (item.sourceUri != null) put("sourceUri", item.sourceUri)
                    put("destPath", item.destPath)
                    put("destBackend", item.destBackend.name)
                    if (item.destUri != null) put("destUri", item.destUri)
                    put("isDirectory", item.isDirectory)
                    put("expectedBytes", item.expectedBytes)
                    put("actualDestBytes", item.actualDestBytes)
                    put("sourceSha256", item.sourceSha256)
                    put("destSha256", item.destSha256)
                    put("preservedModifiedMillis", item.preservedModifiedMillis)
                    put("preservedReadable", item.preservedReadable)
                    put("preservedWritable", item.preservedWritable)
                    put("preservedExecutable", item.preservedExecutable)
                    if (item.overwriteBackupPath != null) put("overwriteBackupPath", item.overwriteBackupPath)
                    put("status", item.status.name)
                    if (item.error != null) put("error", item.error)
                }
            )
        }
        return JSONObject().apply {
            put("id", r.id)
            put("kind", r.kind.name)
            put("strategy", r.strategy.name)
            put("title", r.title)
            put("sourceRootPath", r.sourceRootPath)
            put("destRootPath", r.destRootPath)
            put("destBackend", r.destBackend.name)
            put("phase", r.phase.name)
            put("totalBytesExpected", r.totalBytesExpected)
            put("bytesCompleted", r.bytesCompleted)
            put("items", itemsArr)
            put("diagnosticMessage", r.diagnosticMessage)
            put("createdAtMillis", r.createdAtMillis)
            put("updatedAtMillis", r.updatedAtMillis)
            if (r.completedAtMillis != null) put("completedAtMillis", r.completedAtMillis)
        }
    }

    private fun parseRecord(obj: JSONObject?): TransactionRecord? {
        obj ?: return null
        val kind = runCatching { TransactionKind.valueOf(obj.optString("kind")) }.getOrNull() ?: return null
        val strategy = runCatching { OverwriteStrategy.valueOf(obj.optString("strategy")) }
            .getOrDefault(OverwriteStrategy.RENAME_UNIQUE)
        val phase = runCatching { TransactionPhase.valueOf(obj.optString("phase")) }.getOrNull() ?: return null
        val destBackend = runCatching { BackendType.valueOf(obj.optString("destBackend")) }.getOrDefault(BackendType.LOCAL)
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(i) ?: continue
                add(
                    TransactionItemRecord(
                        index = itObj.optInt("index", i),
                        sourcePath = itObj.optString("sourcePath"),
                        sourceName = itObj.optString("sourceName"),
                        sourceBackend = runCatching { BackendType.valueOf(itObj.optString("sourceBackend")) }
                            .getOrDefault(BackendType.LOCAL),
                        sourceUri = itObj.optString("sourceUri").takeIf { it.isNotEmpty() },
                        destPath = itObj.optString("destPath"),
                        destBackend = runCatching { BackendType.valueOf(itObj.optString("destBackend")) }
                            .getOrDefault(BackendType.LOCAL),
                        destUri = itObj.optString("destUri").takeIf { it.isNotEmpty() },
                        isDirectory = itObj.optBoolean("isDirectory", false),
                        expectedBytes = itObj.optLong("expectedBytes", 0L),
                        actualDestBytes = itObj.optLong("actualDestBytes", 0L),
                        sourceSha256 = itObj.optString("sourceSha256", ""),
                        destSha256 = itObj.optString("destSha256", ""),
                        preservedModifiedMillis = itObj.optLong("preservedModifiedMillis", 0L),
                        preservedReadable = itObj.optBoolean("preservedReadable", true),
                        preservedWritable = itObj.optBoolean("preservedWritable", true),
                        preservedExecutable = itObj.optBoolean("preservedExecutable", false),
                        overwriteBackupPath = itObj.optString("overwriteBackupPath").takeIf { it.isNotEmpty() },
                        status = runCatching { TransactionItemStatus.valueOf(itObj.optString("status")) }
                            .getOrDefault(TransactionItemStatus.PENDING),
                        error = itObj.optString("error").takeIf { it.isNotEmpty() }
                    )
                )
            }
        }
        return TransactionRecord(
            id = obj.optString("id"),
            kind = kind,
            strategy = strategy,
            title = obj.optString("title"),
            sourceRootPath = obj.optString("sourceRootPath"),
            destRootPath = obj.optString("destRootPath"),
            destBackend = destBackend,
            phase = phase,
            totalBytesExpected = obj.optLong("totalBytesExpected", 0L),
            bytesCompleted = obj.optLong("bytesCompleted", 0L),
            items = items,
            diagnosticMessage = obj.optString("diagnosticMessage", ""),
            createdAtMillis = obj.optLong("createdAtMillis", 0L),
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            completedAtMillis = if (obj.has("completedAtMillis")) obj.optLong("completedAtMillis") else null
        )
    }
}
