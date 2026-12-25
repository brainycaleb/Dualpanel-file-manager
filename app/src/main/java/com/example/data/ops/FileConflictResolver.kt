package com.example.data.ops

import java.io.File

enum class ConflictAction {
    REPLACE,
    SKIP,
    KEEP_BOTH,
    COMPARE,
    ABORT
}

data class ConflictItem(
    val sourceFile: File,
    val destinationFile: File,
    var chosenAction: ConflictAction? = null
)

object FileConflictResolver {
    fun generateSafeDestination(destination: File): File {
        if (!destination.exists()) return destination
        val parent = destination.parentFile ?: File(".")
        val name = destination.nameWithoutExtension
        val ext = destination.extension
        val extensionPart = if (ext.isNotEmpty()) ".$ext" else ""

        var index = 1
        var candidate: File
        while (true) {
            candidate = File(parent, "$name ($index)$extensionPart")
            if (!candidate.exists()) break
            index++
        }
        return candidate
    }
}
