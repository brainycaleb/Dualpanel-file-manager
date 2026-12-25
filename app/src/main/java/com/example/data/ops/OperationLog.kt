package com.example.data.ops

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class LogLevel(val badge: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR")
}

@Immutable
data class OperationLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampMillis: Long = System.currentTimeMillis(),
    val level: LogLevel,
    val category: String,
    val message: String,
    val detail: String? = null
)

/**
 * Thread-safe in-memory ring buffer capturing file, archive, trash, remote,
 * and system operation diagnostics for visibility and easy copy/export.
 */
object OperationLog {
    private const val MAX_ENTRIES = 300

    private val _entries = MutableStateFlow<List<OperationLogEntry>>(emptyList())
    val entries: StateFlow<List<OperationLogEntry>> = _entries.asStateFlow()

    fun info(category: String, message: String, detail: String? = null) {
        append(LogLevel.INFO, category, message, detail)
    }

    fun warn(category: String, message: String, detail: String? = null) {
        append(LogLevel.WARN, category, message, detail)
    }

    fun error(category: String, message: String, throwable: Throwable? = null, detail: String? = null) {
        val mergedDetail = buildString {
            if (!detail.isNullOrBlank()) append(detail)
            if (throwable != null) {
                if (isNotEmpty()) append("\n")
                append(throwable::class.java.simpleName)
                throwable.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            }
        }.ifBlank { null }
        append(LogLevel.ERROR, category, message, mergedDetail)
    }

    fun append(level: LogLevel, category: String, message: String, detail: String? = null) {
        val entry = OperationLogEntry(
            level = level,
            category = category.trim().ifBlank { "General" },
            message = message.trim(),
            detail = detail?.trim()?.ifBlank { null }
        )
        _entries.update { current ->
            val next = ArrayList<OperationLogEntry>(minOf(current.size + 1, MAX_ENTRIES))
            next.add(entry)
            val remaining = (MAX_ENTRIES - 1).coerceAtLeast(0)
            for (i in 0 until minOf(current.size, remaining)) {
                next.add(current[i])
            }
            next
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun exportAsText(filter: LogLevel? = null): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val rows = _entries.value.filter { filter == null || it.level == filter }
        if (rows.isEmpty()) return "PaneVault Operation Log (empty)"
        return buildString {
            appendLine("PaneVault Operation Log (${rows.size} entries)")
            appendLine("----------------------------------------")
            rows.forEach { e ->
                append("[")
                append(fmt.format(Date(e.timestampMillis)))
                append("] [")
                append(e.level.badge)
                append("] [")
                append(e.category)
                append("] ")
                appendLine(e.message)
                e.detail?.let { d ->
                    d.lineSequence().forEach { line ->
                        append("    ")
                        appendLine(line)
                    }
                }
            }
        }.trimEnd()
    }
}
