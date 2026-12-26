package com.example.data

import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

data class LogEntry(
    val timestamp: String,
    val severity: String, // V, D, I, W, E, F
    val tag: String,
    val message: String,
    val processId: String,
    val threadId: String = "",
    val lineNumber: Int = 0
)

data class LogIssueFinding(
    val category: String,
    val severity: String, // CRITICAL, ERROR, WARNING
    val title: String,
    val detail: String,
    val hint: String,
    val entryIndex: Int,
    val tag: String,
    val occurrences: Int = 1
)

object LogAnalysisEngine {

    private val THREADTIME_REGEX =
        Regex("^(\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d{3})\\s+(\\d+)\\s+(\\d+)\\s+([VDIWEF])\\s+(.+?)\\s*:\\s*(.*)$")
    private val BRIEF_REGEX = Regex("^([VDIWEF])/(.+?)\\(\\s*(\\d+)\\):\\s*(.*)$")

    private data class IssuePattern(
        val category: String,
        val severity: String,
        val title: String,
        val regex: Regex,
        val hint: String
    )

    private val ISSUE_PATTERNS = listOf(
        IssuePattern(
            "Crash", "CRITICAL", "Fatal Exception",
            Regex("FATAL EXCEPTION|AndroidRuntime.*Process:.*PID:", RegexOption.IGNORE_CASE),
            "Inspect the stack trace lines immediately following this entry for the root cause class and line number."
        ),
        IssuePattern(
            "ANR", "CRITICAL", "Application Not Responding (ANR)",
            Regex("ANR in |Input dispatching timed out|Binder transaction failure", RegexOption.IGNORE_CASE),
            "Heavy I/O or lock contention is blocking the main thread for >5s. Move work to Dispatchers.IO."
        ),
        IssuePattern(
            "Memory", "CRITICAL", "OutOfMemoryError",
            Regex("OutOfMemoryError|Failed to allocate a .* allocation", RegexOption.IGNORE_CASE),
            "Check large bitmap decodes, unclosed streams, or retained Activity/Context references."
        ),
        IssuePattern(
            "Exception", "ERROR", "NullPointerException",
            Regex("NullPointerException|kotlin\\.KotlinNullPointerException"),
            "Guard nullable values or verify initialization order before dereferencing."
        ),
        IssuePattern(
            "Database", "ERROR", "SQLite Error",
            Regex("SQLiteException|SQLiteConstraintException|SQLiteCantOpenDatabaseException|no such table", RegexOption.IGNORE_CASE),
            "Validate schema version, migrations, column names, and database file permissions."
        ),
        IssuePattern(
            "Security", "ERROR", "Security / Permission Denial",
            Regex("SecurityException|Permission Denial|EACCES|Permission denied", RegexOption.IGNORE_CASE),
            "Verify runtime permissions, exported component flags, or SAF URI persistable grants."
        ),
        IssuePattern(
            "Network", "ERROR", "Network / Main-Thread Violation",
            Regex("NetworkOnMainThreadException|UnknownHostException|SocketTimeoutException|SSLException", RegexOption.IGNORE_CASE),
            "Run network calls off the UI thread and verify TLS/DNS connectivity."
        ),
        IssuePattern(
            "Exception", "ERROR", "Class / Method Linkage Error",
            Regex("ClassNotFoundException|NoClassDefFoundError|NoSuchMethodError|VerifyError|UnsatisfiedLinkError"),
            "Check DEX class paths, ProGuard/R8 rules, or native ABI library packaging."
        ),
        IssuePattern(
            "Performance", "WARNING", "Dropped Frames / Choreographer Skip",
            Regex("Skipped \\d+ frames", RegexOption.IGNORE_CASE),
            "The main thread missed vsync deadlines. Profile composition/layout or move parsing off UI thread."
        ),
        IssuePattern(
            "Lifecycle", "WARNING", "StrictMode / Resource Leak",
            Regex("StrictMode|A resource failed to call close|leaked window|LeakCanary", RegexOption.IGNORE_CASE),
            "Ensure cursors, files, streams, and dialogs are closed cleanly in use {}/DisposableEffect."
        ),
        IssuePattern(
            "GC", "WARNING", "Heavy Garbage Collection",
            Regex("Background concurrent copying GC|GC_FOR_ALLOC|Clamp target GC heap", RegexOption.IGNORE_CASE),
            "Frequent GC pauses can cause jank. Reduce temporary allocations inside loops or drawing code."
        )
    )

    fun parseLogcat(content: String): List<LogEntry> {
        val entries = mutableListOf<LogEntry>()
        val lines = content.lines()
        lines.forEachIndexed { idx, line ->
            if (line.isBlank()) return@forEachIndexed
            val tt = THREADTIME_REGEX.find(line)
            if (tt != null) {
                val (time, pid, tid, sev, tag, msg) = tt.destructured
                entries.add(LogEntry(time, sev, tag.trim(), msg, pid, tid, idx + 1))
                return@forEachIndexed
            }
            val br = BRIEF_REGEX.find(line)
            if (br != null) {
                val (sev, tag, pid, msg) = br.destructured
                entries.add(LogEntry("--:--:--", sev, tag.trim(), msg, pid, "", idx + 1))
                return@forEachIndexed
            }
            val inferredSev = when {
                line.contains("FATAL EXCEPTION", true) -> "F"
                line.contains("Exception") || line.contains("Error:") || line.trimStart().startsWith("Caused by:") -> "E"
                line.trimStart().startsWith("at ") -> "E"
                line.contains("WARN", true) -> "W"
                else -> "I"
            }
            entries.add(LogEntry("", inferredSev, "Output", line, "", "", idx + 1))
        }
        return entries
    }

    fun parseLogFile(file: File): List<LogEntry> {
        if (!file.exists() || !file.canRead()) return emptyList()
        return runCatching {
            val maxBytes = 2_000_000L
            val len = file.length()
            val content = if (len > maxBytes) {
                val readLen = maxBytes.toInt()
                val buf = ByteArray(readLen)
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek((len - maxBytes).coerceAtLeast(0L))
                    var total = 0
                    while (total < readLen) {
                        val r = raf.read(buf, total, readLen - total)
                        if (r <= 0) break
                        total += r
                    }
                    String(buf, 0, total, Charsets.UTF_8)
                }
            } else {
                file.readText(Charsets.UTF_8)
            }
            parseLogcat(content)
        }.onFailure { err ->
            OperationLog.error("LogAnalysis", "Failed to parse log file: ${file.name}", err)
        }.getOrDefault(emptyList())
    }

    /**
     * Captures live Android logcat output for this app process (or full buffer if root is enabled).
     */
    suspend fun captureLiveLogcat(
        maxLines: Int = 600,
        useRoot: Boolean = false
    ): Result<List<LogEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeMax = maxLines.coerceIn(50, 5000)
            val cmd = if (useRoot) {
                listOf("su", "-c", "logcat -d -v threadtime -t $safeMax")
            } else {
                listOf("logcat", "-d", "-v", "threadtime", "-t", safeMax.toString())
            }
            val process = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
            val output = try {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    val sb = StringBuilder()
                    var count = 0
                    while (count < safeMax + 100) {
                        val line = reader.readLine() ?: break
                        sb.appendLine(line)
                        count++
                    }
                    sb.toString()
                }
            } finally {
                if (!process.waitFor(3, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                }
            }
            val parsed = parseLogcat(output)
            OperationLog.debug("LogAnalysis", "Captured ${parsed.size} live logcat entries", detail = "useRoot=$useRoot")
            parsed
        }.onFailure { err ->
            OperationLog.error("LogAnalysis", "Live logcat capture failed", err, detail = "useRoot=$useRoot")
        }
    }

    suspend fun clearLogcatBuffer(useRoot: Boolean = false): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cmd = if (useRoot) listOf("su", "-c", "logcat -c") else listOf("logcat", "-c")
                val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
                try {
                    runCatching { process.inputStream.bufferedReader().use { it.readText() } }
                    if (!process.waitFor(4, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                } finally {
                    if (process.isAlive) process.destroyForcibly()
                }
                OperationLog.action("LogAnalysis", "Cleared logcat buffer", detail = "useRoot=$useRoot")
                Unit
            }.onFailure { err ->
                OperationLog.error("LogAnalysis", "Failed to clear logcat buffer", err)
            }
        }

    fun detectIssues(entries: List<LogEntry>): List<LogIssueFinding> {
        val grouped = LinkedHashMap<String, LogIssueFinding>()
        entries.forEachIndexed { idx, entry ->
            val combined = "${entry.tag}: ${entry.message}"
            var matched = false
            for (pat in ISSUE_PATTERNS) {
                if (pat.regex.containsMatchIn(combined)) {
                    val key = "${pat.title}|${entry.tag}"
                    val existing = grouped[key]
                    if (existing != null) {
                        grouped[key] = existing.copy(occurrences = existing.occurrences + 1)
                    } else {
                        grouped[key] = LogIssueFinding(
                            category = pat.category,
                            severity = pat.severity,
                            title = pat.title,
                            detail = entry.message.take(220),
                            hint = pat.hint,
                            entryIndex = idx,
                            tag = entry.tag
                        )
                    }
                    matched = true
                    break
                }
            }
            if (!matched && (entry.severity == "E" || entry.severity == "F")) {
                val key = "ERR|${entry.tag}|${entry.message.take(48)}"
                val existing = grouped[key]
                if (existing != null) {
                    grouped[key] = existing.copy(occurrences = existing.occurrences + 1)
                } else {
                    grouped[key] = LogIssueFinding(
                        category = if (entry.severity == "F") "Fatal" else "Error",
                        severity = if (entry.severity == "F") "CRITICAL" else "ERROR",
                        title = "Error in ${entry.tag}",
                        detail = entry.message.take(220),
                        hint = "Review surrounding entries from PID ${entry.processId.ifBlank { "?" }} for context.",
                        entryIndex = idx,
                        tag = entry.tag
                    )
                }
            }
        }
        return grouped.values.sortedWith(
            compareBy<LogIssueFinding> {
                when (it.severity) {
                    "CRITICAL" -> 0
                    "ERROR" -> 1
                    else -> 2
                }
            }.thenByDescending { it.occurrences }
        )
    }

    fun exportLogs(entries: List<LogEntry>, outputFile: File): Result<Int> = runCatching {
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            entries.forEach { e ->
                writer.appendLine("${e.timestamp} ${e.processId} ${e.threadId} ${e.severity} ${e.tag}: ${e.message}")
            }
        }
        OperationLog.action("LogAnalysis", "Exported ${entries.size} logcat lines", target = outputFile.name)
        entries.size
    }.onFailure { err ->
        OperationLog.error("LogAnalysis", "Failed to export logcat to ${outputFile.name}", err)
    }
}
