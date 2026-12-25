package com.example.data

import java.io.File

data class LogEntry(
    val timestamp: String,
    val severity: String, // V, D, I, W, E, F
    val tag: String,
    val message: String,
    val processId: String
)

object LogAnalysisEngine {

    fun parseLogcat(content: String): List<LogEntry> {
        val entries = mutableListOf<LogEntry>()
        val lines = content.lines()
        // Typical format: 12-25 15:43:00.123 1000 2000 I MyTag : Log message here
        val regex = "^(\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d{3})\\s+(\\d+)\\s+(\\d+)\\s+([VDIWEF])\\s+(.+?)\\s*:\\s*(.*)$".toRegex()

        for (line in lines) {
            val match = regex.find(line)
            if (match != null) {
                val (time, pid, tid, sev, tag, msg) = match.destructured
                entries.add(LogEntry(time, sev, tag.trim(), msg, pid))
            } else if (line.isNotBlank()) {
                entries.add(LogEntry("00-00 00:00:00.000", "I", "System", line, "0"))
            }
        }
        return entries
    }

    fun parseLogFile(file: File): List<LogEntry> {
        if (!file.exists() || !file.canRead()) return emptyList()
        return try {
            parseLogcat(file.readText())
        } catch (e: Exception) {
            emptyList()
        }
    }
}
