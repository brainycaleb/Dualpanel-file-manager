package com.example.data.ops

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel(val badge: String, val priority: Int) {
    DEBUG("DEBUG", 0),
    INFO("INFO ", 1),
    WARN("WARN ", 2),
    ERROR("ERROR", 3),
    FATAL("FATAL", 4)
}

@Immutable
data class LoggingConfig(
    val enabled: Boolean = true,
    val isPaused: Boolean = false,
    val persistToFile: Boolean = true,
    val minLevel: LogLevel = LogLevel.DEBUG,
    val maxFileSizeKb: Int = 2048,
    val maxRetainedFiles: Int = 12,
    val captureStackTraces: Boolean = true,
    val captureCrashes: Boolean = true
)

@Immutable
data class OperationLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val seq: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val level: LogLevel,
    val category: String,
    val message: String,
    val detail: String? = null,
    val threadName: String = Thread.currentThread().name
)

/**
 * Thread-safe, persistent, user-operable plain-text logging engine for PaneVault.
 *
 * - Captures every user action, navigation event, file operation, media event,
 *   developer tool execution, error, and uncaught crash.
 * - Writes strictly in human-readable plain text (.txt) with structured timestamps,
 *   sequence numbers, severity levels, thread names, categories, messages, and stack traces.
 * - Supports live Pause/Resume, Enable/Disable, minimum severity filtering,
 *   automatic file rotation, retention cleanup, crash-safe synchronous dumps,
 *   and safe tail reading without OOM.
 */
object OperationLog {
    private const val MAX_MEMORY_ENTRIES = 1500
    private const val MAX_DETAIL_CHARS = 8_000
    private const val SESSION_FILE_PREFIX = "panevault_session_"
    private const val CRASH_FILE_PREFIX = "panevault_crash_"
    private const val EXPORT_FILE_PREFIX = "panevault_export_"

    private val sequence = AtomicLong(0L)
    private val fileLock = Any()
    private val writerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PaneVault-TextLogger").apply { isDaemon = true }
    }

    private val _entries = MutableStateFlow<List<OperationLogEntry>>(emptyList())
    val entries: StateFlow<List<OperationLogEntry>> = _entries.asStateFlow()

    private val _config = MutableStateFlow(LoggingConfig())
    val config: StateFlow<LoggingConfig> = _config.asStateFlow()

    private val _currentSessionFile = MutableStateFlow<File?>(null)
    val currentSessionFile: StateFlow<File?> = _currentSessionFile.asStateFlow()

    private val _totalWrittenToDisk = MutableStateFlow(0L)
    val totalWrittenToDisk: StateFlow<Long> = _totalWrittenToDisk.asStateFlow()

    @Volatile
    private var logDir: File? = null

    @Volatile
    private var activeAppVersion: String = "unknown"

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var crashHandlerInstalled: Boolean = false

    @Volatile
    private var previousCrashHandler: Thread.UncaughtExceptionHandler? = null

    private val timestampFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val fileTimestampFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    }

    fun init(context: Context, appVersion: String = "9.0") {
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, "DPF/Logs")
        runCatching { dir.mkdirs() }
        logDir = dir
        activeAppVersion = appVersion

        if (!initialized) {
            initialized = true
            startNewSessionFileLocked(reason = "App Start")
            installCrashHandler()
            info(
                category = "System",
                message = "Plain-text logger initialized",
                detail = "dir=${dir.absolutePath}\nappVersion=$appVersion\nandroidApi=${Build.VERSION.SDK_INT}\ndevice=${Build.MANUFACTURER} ${Build.MODEL}"
            )
        }
    }

    fun getLogsDirectory(): File? = logDir?.apply { if (!exists()) runCatching { mkdirs() } }

    fun updateConfig(transform: (LoggingConfig) -> LoggingConfig) {
        val prev = _config.value
        val next = transform(prev)
        _config.value = next
        if (next.enabled != prev.enabled) {
            val statusMsg = if (next.enabled) "Logging enabled by user" else "Logging disabled by user"
            appendInternal(
                level = LogLevel.INFO,
                category = "Logger",
                message = statusMsg,
                detail = "persistToFile=${next.persistToFile}, minLevel=${next.minLevel.badge.trim()}",
                bypassEnabledCheck = true
            )
        }
        if (next.isPaused != prev.isPaused) {
            val statusMsg = if (next.isPaused) "Live logging paused by user" else "Live logging resumed by user"
            appendInternal(
                level = LogLevel.INFO,
                category = "Logger",
                message = statusMsg,
                detail = null,
                bypassEnabledCheck = true
            )
        }
        if (next.persistToFile && !prev.persistToFile && logDir != null) {
            writerExecutor.execute {
                synchronized(fileLock) {
                    if (_currentSessionFile.value == null) {
                        startNewSessionFileLocked(reason = "File persistence enabled")
                    }
                }
            }
        }
    }

    fun setEnabled(enabled: Boolean) = updateConfig { it.copy(enabled = enabled) }
    fun setPaused(paused: Boolean) = updateConfig { it.copy(isPaused = paused) }
    fun setPersistToFile(persist: Boolean) = updateConfig { it.copy(persistToFile = persist) }
    fun setMinLevel(level: LogLevel) = updateConfig { it.copy(minLevel = level) }
    fun setMaxFileSizeKb(kb: Int) = updateConfig { it.copy(maxFileSizeKb = kb.coerceIn(128, 16_384)) }
    fun setCaptureStackTraces(capture: Boolean) = updateConfig { it.copy(captureStackTraces = capture) }
    fun setCaptureCrashes(capture: Boolean) = updateConfig { it.copy(captureCrashes = capture) }

    fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        previousCrashHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                if (_config.value.captureCrashes) {
                    writeCrashReportSync(thread, throwable)
                }
            } catch (_: Throwable) {
                // Never mask original exception
            } finally {
                previousCrashHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun debug(category: String, message: String, detail: String? = null) {
        append(LogLevel.DEBUG, category, message, detail)
    }

    fun info(category: String, message: String, detail: String? = null) {
        append(LogLevel.INFO, category, message, detail)
    }

    fun warn(category: String, message: String, detail: String? = null) {
        append(LogLevel.WARN, category, message, detail)
    }

    /**
     * Structured helper for logging user interactions and app workflow actions.
     */
    fun action(category: String, actionName: String, target: String? = null, detail: String? = null) {
        val msg = if (target.isNullOrBlank()) actionName else "$actionName: $target"
        append(LogLevel.INFO, category, msg, detail)
    }

    fun error(category: String, message: String, throwable: Throwable? = null, detail: String? = null) {
        val mergedDetail = buildErrorDetail(throwable, detail, includeStack = _config.value.captureStackTraces)
        append(LogLevel.ERROR, category, message, mergedDetail)
    }

    fun fatal(category: String, message: String, throwable: Throwable? = null, detail: String? = null) {
        val mergedDetail = buildErrorDetail(throwable, detail, includeStack = true)
        appendInternal(LogLevel.FATAL, category, message, mergedDetail, bypassEnabledCheck = true)
        flushSync(timeoutMs = 1500L)
    }

    inline fun <T> measure(
        category: String,
        actionName: String,
        detail: String? = null,
        block: () -> T
    ): T {
        val start = System.currentTimeMillis()
        debug(category, "BEGIN $actionName", detail)
        return try {
            val result = block()
            val elapsed = System.currentTimeMillis() - start
            info(category, "OK $actionName (${elapsed}ms)", detail)
            result
        } catch (t: Throwable) {
            val elapsed = System.currentTimeMillis() - start
            error(category, "FAIL $actionName (${elapsed}ms)", t, detail)
            throw t
        }
    }

    fun append(level: LogLevel, category: String, message: String, detail: String? = null) {
        appendInternal(level, category, message, detail, bypassEnabledCheck = false)
    }

    private fun appendInternal(
        level: LogLevel,
        category: String,
        message: String,
        detail: String? = null,
        bypassEnabledCheck: Boolean
    ) {
        val cfg = _config.value
        if (!bypassEnabledCheck) {
            if (!cfg.enabled || cfg.isPaused) return
            if (level.priority < cfg.minLevel.priority) return
        }

        val entry = OperationLogEntry(
            seq = sequence.incrementAndGet(),
            timestampMillis = System.currentTimeMillis(),
            level = level,
            category = category.trim().ifBlank { "General" },
            message = message.trim().ifBlank { "(empty message)" },
            detail = detail?.trim()?.take(MAX_DETAIL_CHARS)?.ifBlank { null },
            threadName = Thread.currentThread().name.take(24)
        )

        _entries.update { current ->
            val next = ArrayList<OperationLogEntry>(minOf(current.size + 1, MAX_MEMORY_ENTRIES))
            next.add(entry)
            val remaining = (MAX_MEMORY_ENTRIES - 1).coerceAtLeast(0)
            for (i in 0 until minOf(current.size, remaining)) {
                next.add(current[i])
            }
            next
        }

        if (cfg.persistToFile && logDir != null) {
            val formattedLine = formatEntryAsText(entry) + "\n"
            writerExecutor.execute {
                writeLineToSessionFile(formattedLine)
            }
        }
    }

    fun recordMarker(label: String = "User Checkpoint") {
        val clean = label.trim().ifBlank { "User Checkpoint" }
        appendInternal(
            level = LogLevel.INFO,
            category = "Marker",
            message = "========== $clean ==========",
            detail = "seq=${sequence.get() + 1}",
            bypassEnabledCheck = true
        )
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun rotateSessionFile() {
        if (logDir == null) return
        writerExecutor.execute {
            synchronized(fileLock) {
                startNewSessionFileLocked(reason = "Manual Rotation")
            }
        }
        info("Logger", "Rotated plain-text session log file")
    }

    fun listLogFiles(): List<File> {
        val dir = logDir ?: return emptyList()
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f ->
            f.isFile && (f.name.endsWith(".txt", ignoreCase = true) || f.name.endsWith(".log", ignoreCase = true))
        }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun readLogFileTail(file: File, maxBytes: Int = 512_000): String {
        if (!file.exists() || !file.isFile || !file.canRead()) {
            return "Log file is not readable: ${file.name}"
        }
        return runCatching {
            val len = file.length()
            if (len <= 0L) return@runCatching "(empty log file)"
            val readLen = minOf(len, maxBytes.toLong()).toInt()
            val startPos = (len - readLen).coerceAtLeast(0L)
            val buf = ByteArray(readLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(startPos)
                var total = 0
                while (total < readLen) {
                    val r = raf.read(buf, total, readLen - total)
                    if (r <= 0) break
                    total += r
                }
                val text = String(buf, 0, total, Charsets.UTF_8)
                if (startPos > 0L) {
                    "... [truncated earlier ${startPos / 1024} KB — showing last ${total / 1024} KB] ...\n$text"
                } else {
                    text
                }
            }
        }.getOrElse { err ->
            "Failed to read ${file.name}: ${err.message ?: err::class.java.simpleName}"
        }
    }

    fun deleteLogFile(file: File): Result<Unit> = runCatching {
        synchronized(fileLock) {
            if (_currentSessionFile.value?.canonicalPath == file.canonicalPath) {
                _currentSessionFile.value = null
            }
            if (file.exists() && !file.delete()) {
                error("Could not delete ${file.name}")
            }
            if (_currentSessionFile.value == null && _config.value.persistToFile && logDir != null) {
                startNewSessionFileLocked(reason = "Previous session log deleted")
            }
        }
    }

    fun deleteAllLogFiles(): Result<Int> = runCatching {
        var deleted = 0
        synchronized(fileLock) {
            listLogFiles().forEach { f ->
                if (f.delete()) deleted++
            }
            _currentSessionFile.value = null
            _totalWrittenToDisk.value = 0L
            if (_config.value.persistToFile && logDir != null) {
                startNewSessionFileLocked(reason = "Logs cleared by user")
            }
        }
        deleted
    }

    fun flushSync(timeoutMs: Long = 1000L) {
        runCatching {
            val future = writerExecutor.submit { /* barrier */ }
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        }
    }

    fun formatEntryAsText(entry: OperationLogEntry): String {
        val fmt = timestampFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val ts = fmt.format(Date(entry.timestampMillis))
        val seqStr = entry.seq.toString().padStart(5, '0')
        val catStr = entry.category.take(14).padEnd(14, ' ')
        val thrStr = entry.threadName.take(14).padEnd(14, ' ')
        return buildString {
            append('#').append(seqStr)
            append(" [").append(ts).append("]")
            append(" [").append(entry.level.badge).append("]")
            append(" [").append(thrStr).append("]")
            append(" [").append(catStr).append("] ")
            append(entry.message)
            entry.detail?.let { d ->
                d.lineSequence().forEach { line ->
                    append("\n        | ").append(line)
                }
            }
        }
    }

    fun exportAsText(
        filter: LogLevel? = null,
        categoryFilter: String? = null,
        searchQuery: String = "",
        chronological: Boolean = true
    ): String {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val filtered = _entries.value.filter { e ->
            (filter == null || e.level.priority >= filter.priority) &&
                (categoryFilter.isNullOrBlank() || e.category.equals(categoryFilter, ignoreCase = true)) &&
                (q.isEmpty() ||
                    e.message.lowercase(Locale.ROOT).contains(q) ||
                    e.category.lowercase(Locale.ROOT).contains(q) ||
                    e.detail?.lowercase(Locale.ROOT)?.contains(q) == true ||
                    e.threadName.lowercase(Locale.ROOT).contains(q))
        }
        val rows = if (chronological) filtered.asReversed() else filtered
        val fmt = timestampFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return buildString {
            appendLine("========================================================================")
            appendLine("PaneVault Activity & Error Log (Plain Text)")
            appendLine("Generated   : ${fmt.format(Date())}")
            appendLine("App Version : $activeAppVersion")
            appendLine("Device      : ${Build.MANUFACTURER} ${Build.MODEL} (Android API ${Build.VERSION.SDK_INT})")
            appendLine("Entries     : ${rows.size} / ${_entries.value.size}")
            if (filter != null) appendLine("Min Level   : ${filter.badge.trim()}")
            if (!categoryFilter.isNullOrBlank()) appendLine("Category    : $categoryFilter")
            if (searchQuery.isNotBlank()) appendLine("Search      : $searchQuery")
            appendLine("========================================================================")
            if (rows.isEmpty()) {
                appendLine("(No matching log entries)")
            } else {
                rows.forEach { appendLine(formatEntryAsText(it)) }
            }
            appendLine("========================================================================")
        }.trimEnd()
    }

    /**
     * Writes strictly plain-text (.txt) output to [targetFile] or a timestamped file under DPF/Logs/.
     */
    fun exportCurrentLogToTextFile(
        filter: LogLevel? = null,
        categoryFilter: String? = null,
        searchQuery: String = "",
        targetFile: File? = null
    ): Result<File> = runCatching {
        val dir = getLogsDirectory() ?: error("Logs directory not initialized")
        val outFile = targetFile ?: run {
            val stamp = (fileTimestampFormat.get() ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)).format(Date())
            File(dir, "$EXPORT_FILE_PREFIX$stamp.txt")
        }
        outFile.parentFile?.mkdirs()
        val text = exportAsText(filter = filter, categoryFilter = categoryFilter, searchQuery = searchQuery)
        FileOutputStream(outFile).use { fos ->
            fos.write(text.toByteArray(Charsets.UTF_8))
            fos.write('\n'.code)
            fos.fd.sync()
        }
        info("Logger", "Exported plain-text log file: ${outFile.name}", "bytes=${outFile.length()}, path=${outFile.absolutePath}")
        outFile
    }

    fun exportAllSessionFilesMergedToText(targetFile: File? = null): Result<File> = runCatching {
        flushSync()
        val dir = getLogsDirectory() ?: error("Logs directory not initialized")
        val outFile = targetFile ?: run {
            val stamp = (fileTimestampFormat.get() ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)).format(Date())
            File(dir, "panevault_full_dump_$stamp.txt")
        }
        outFile.parentFile?.mkdirs()
        val files = listLogFiles().sortedBy { it.lastModified() }
        FileOutputStream(outFile).use { fos ->
            val header = buildString {
                appendLine("PaneVault Combined Plain-Text Log Dump")
                appendLine("Generated : ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())}")
                appendLine("Files     : ${files.size}")
                appendLine("========================================================================")
            }
            fos.write(header.toByteArray(Charsets.UTF_8))
            files.forEach { f ->
                if (f.canonicalPath == outFile.canonicalPath) return@forEach
                fos.write("\n----- FILE: ${f.name} (${f.length()} bytes) -----\n".toByteArray(Charsets.UTF_8))
                fos.write(readLogFileTail(f, maxBytes = 1_048_576).toByteArray(Charsets.UTF_8))
                fos.write('\n'.code)
            }
            fos.fd.sync()
        }
        info("Logger", "Merged ${files.size} log file(s) to ${outFile.name}")
        outFile
    }

    private fun startNewSessionFileLocked(reason: String) {
        val dir = logDir ?: return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val stamp = (fileTimestampFormat.get() ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)).format(Date())
            val sessionFile = File(dir, "$SESSION_FILE_PREFIX$stamp.txt")
            val header = buildString {
                appendLine("========================================================================")
                appendLine("PaneVault Activity Log Session (Plain Text)")
                appendLine("Reason      : $reason")
                appendLine("Started     : ${(timestampFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)).format(Date())}")
                appendLine("App Version : $activeAppVersion")
                appendLine("Device      : ${Build.MANUFACTURER} ${Build.MODEL} (Android API ${Build.VERSION.SDK_INT})")
                appendLine("Format      : #SEQ [TIMESTAMP] [LEVEL] [THREAD] [CATEGORY] MESSAGE")
                appendLine("========================================================================")
            }
            FileOutputStream(sessionFile, true).use { fos ->
                fos.write(header.toByteArray(Charsets.UTF_8))
                fos.fd.sync()
            }
            _currentSessionFile.value = sessionFile
            pruneOldFilesLocked(dir)
        }
    }

    private fun writeLineToSessionFile(line: String) {
        synchronized(fileLock) {
            val dir = logDir ?: return
            var file = _currentSessionFile.value
            val maxBytes = _config.value.maxFileSizeKb.toLong() * 1024L
            if (file == null || !file.exists() || file.length() >= maxBytes) {
                startNewSessionFileLocked(
                    reason = if (file != null && file.exists()) "Auto-rotated at ${_config.value.maxFileSizeKb} KB" else "Session initialized"
                )
                file = _currentSessionFile.value ?: return
            }
            runCatching {
                val bytes = line.toByteArray(Charsets.UTF_8)
                FileOutputStream(file, true).use { fos ->
                    fos.write(bytes)
                }
                _totalWrittenToDisk.value += bytes.size
            }
        }
    }

    private fun writeCrashReportSync(thread: Thread, throwable: Throwable) {
        val dir = logDir ?: return
        synchronized(fileLock) {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val stamp = (fileTimestampFormat.get() ?: SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)).format(Date())
                val crashFile = File(dir, "$CRASH_FILE_PREFIX$stamp.txt")
                val report = buildString {
                    appendLine("========================================================================")
                    appendLine("PANEVAULT UNCAUGHT CRASH REPORT (PLAIN TEXT)")
                    appendLine("Timestamp   : ${(timestampFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)).format(Date())}")
                    appendLine("App Version : $activeAppVersion")
                    appendLine("Device      : ${Build.MANUFACTURER} ${Build.MODEL} (Android API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread      : ${thread.name} (id=${thread.id})")
                    appendLine("Exception   : ${throwable::class.java.name}: ${throwable.message.orEmpty()}")
                    appendLine("------------------------------------------------------------------------")
                    appendLine("STACK TRACE:")
                    appendLine(throwable.stackTraceToString())
                    appendLine("------------------------------------------------------------------------")
                    appendLine("RECENT ACTIVITY TRAIL (last 60 entries):")
                    _entries.value.take(60).asReversed().forEach { appendLine(formatEntryAsText(it)) }
                    appendLine("========================================================================")
                }
                FileOutputStream(crashFile).use { fos ->
                    fos.write(report.toByteArray(Charsets.UTF_8))
                    fos.fd.sync()
                }
                // Also mirror crash header into active session file
                _currentSessionFile.value?.let { sf ->
                    if (sf.exists()) {
                        FileOutputStream(sf, true).use { fos ->
                            fos.write(
                                "\n[FATAL CRASH] Saved full crash report to ${crashFile.name}: ${throwable::class.java.simpleName}: ${throwable.message}\n"
                                    .toByteArray(Charsets.UTF_8)
                            )
                            fos.fd.sync()
                        }
                    }
                }
                pruneOldFilesLocked(dir)
            }
        }
    }

    private fun pruneOldFilesLocked(dir: File) {
        val maxKeep = _config.value.maxRetainedFiles.coerceIn(3, 50)
        val sessions = dir.listFiles { f -> f.isFile && f.name.startsWith(SESSION_FILE_PREFIX) && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        if (sessions.size > maxKeep) {
            sessions.drop(maxKeep).forEach { runCatching { it.delete() } }
        }
        val crashes = dir.listFiles { f -> f.isFile && f.name.startsWith(CRASH_FILE_PREFIX) && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        if (crashes.size > 10) {
            crashes.drop(10).forEach { runCatching { it.delete() } }
        }
    }

    private fun buildErrorDetail(throwable: Throwable?, detail: String?, includeStack: Boolean): String? =
        buildString {
            if (!detail.isNullOrBlank()) append(detail.trim())
            if (throwable != null) {
                if (isNotEmpty()) append('\n')
                if (includeStack) {
                    append(throwable.stackTraceToString().take(MAX_DETAIL_CHARS - 200))
                } else {
                    append(throwable::class.java.simpleName)
                    throwable.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
                }
            }
        }.ifBlank { null }
}
