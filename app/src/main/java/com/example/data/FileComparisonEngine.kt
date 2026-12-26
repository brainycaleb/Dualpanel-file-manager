package com.example.data

import com.example.data.ops.OperationLog
import java.io.File
import java.security.MessageDigest
import kotlin.math.max

enum class FolderDiffStatus {
    IDENTICAL,
    DIFFERENT_CONTENT,
    DIFFERENT_SIZE,
    DIFFERENT_DATE,
    ONLY_IN_A,
    ONLY_IN_B,
    NEWER_IN_A,
    NEWER_IN_B
}

data class FolderComparisonEntry(
    val relativePath: String,
    val fileA: File?,
    val fileB: File?,
    val status: FolderDiffStatus,
    val sizeA: Long = 0L,
    val sizeB: Long = 0L,
    val dateA: Long = 0L,
    val dateB: Long = 0L
)

enum class TextDiffType {
    UNCHANGED,
    ADDED,
    REMOVED,
    MODIFIED
}

data class TextDiffLine(
    val type: TextDiffType,
    val lineA: String?,
    val lineB: String?,
    val lineNumA: Int?,
    val lineNumB: Int?
)

data class BinaryDiffBlock(
    val offset: Long,
    val bytesA: ByteArray,
    val bytesB: ByteArray,
    val isDifferent: Boolean
)

object FileComparisonEngine {

    fun compareDirectories(dirA: File, dirB: File): List<FolderComparisonEntry> {
        val results = mutableListOf<FolderComparisonEntry>()
        val mapA = mutableMapOf<String, File>()
        val mapB = mutableMapOf<String, File>()

        if (dirA.exists() && dirA.isDirectory) {
            dirA.walkTopDown().forEach { f ->
                if (f != dirA) {
                    val rel = f.toURI().toASCIIString().removePrefix(dirA.toURI().toASCIIString())
                    mapA[rel] = f
                }
            }
        }
        if (dirB.exists() && dirB.isDirectory) {
            dirB.walkTopDown().forEach { f ->
                if (f != dirB) {
                    val rel = f.toURI().toASCIIString().removePrefix(dirB.toURI().toASCIIString())
                    mapB[rel] = f
                }
            }
        }

        val allKeys = (mapA.keys + mapB.keys).sorted()
        for (key in allKeys) {
            val fa = mapA[key]
            val fb = mapB[key]
            if (fa != null && fb != null) {
                val isDirA = fa.isDirectory
                val isDirB = fb.isDirectory
                if (isDirA != isDirB) {
                    results.add(FolderComparisonEntry(key, fa, fb, FolderDiffStatus.DIFFERENT_CONTENT, fa.length(), fb.length(), fa.lastModified(), fb.lastModified()))
                    continue
                }
                if (isDirA) continue // directories handled implicitly

                val sizeA = fa.length()
                val sizeB = fb.length()
                val dateA = fa.lastModified()
                val dateB = fb.lastModified()

                val status = when {
                    sizeA != sizeB -> FolderDiffStatus.DIFFERENT_SIZE
                    dateA > dateB + 1000L -> FolderDiffStatus.NEWER_IN_A
                    dateB > dateA + 1000L -> FolderDiffStatus.NEWER_IN_B
                    else -> {
                        // Check hash if sizes match
                        val hashA = computeFileHash(fa)
                        val hashB = computeFileHash(fb)
                        if (hashA != null && hashB != null && hashA == hashB) {
                            FolderDiffStatus.IDENTICAL
                        } else {
                            FolderDiffStatus.DIFFERENT_CONTENT
                        }
                    }
                }
                results.add(FolderComparisonEntry(key, fa, fb, status, sizeA, sizeB, dateA, dateB))
            } else if (fa != null) {
                results.add(FolderComparisonEntry(key, fa, null, FolderDiffStatus.ONLY_IN_A, fa.length(), 0L, fa.lastModified(), 0L))
            } else if (fb != null) {
                results.add(FolderComparisonEntry(key, null, fb, FolderDiffStatus.ONLY_IN_B, 0L, fb.length(), 0L, fb.lastModified()))
            }
        }
        return results
    }

    fun compareTextFiles(fileA: File, fileB: File, ignoreWhitespace: Boolean, caseSensitive: Boolean): List<TextDiffLine> {
        val linesA = try {
            fileA.readLines()
        } catch (e: Exception) {
            OperationLog.error("Compare", "Failed to read text file A: ${fileA.name}", e)
            emptyList()
        }
        val linesB = try {
            fileB.readLines()
        } catch (e: Exception) {
            OperationLog.error("Compare", "Failed to read text file B: ${fileB.name}", e)
            emptyList()
        }
        return compareTextLines(linesA, linesB, ignoreWhitespace, caseSensitive)
    }

    fun compareTextLines(linesA: List<String>, linesB: List<String>, ignoreWhitespace: Boolean, caseSensitive: Boolean): List<TextDiffLine> {
        val result = mutableListOf<TextDiffLine>()
        // Simple LCS / Myers-like diff approximation for robust side-by-side display
        var i = 0
        var j = 0
        var numA = 1
        var numB = 1

        fun normalize(s: String): String {
            var res = s
            if (ignoreWhitespace) res = res.replace("\\s+".toRegex(), "")
            if (!caseSensitive) res = res.lowercase()
            return res
        }

        while (i < linesA.size || j < linesB.size) {
            val la = if (i < linesA.size) linesA[i] else null
            val lb = if (j < linesB.size) linesB[j] else null

            if (la != null && lb != null && normalize(la) == normalize(lb)) {
                result.add(TextDiffLine(TextDiffType.UNCHANGED, la, lb, numA++, numB++))
                i++
                j++
            } else {
                // look ahead for match in B
                var foundB = -1
                if (la != null) {
                    for (k in j until minOf(j + 5, linesB.size)) {
                        if (normalize(la) == normalize(linesB[k])) {
                            foundB = k
                            break
                        }
                    }
                }

                // look ahead for match in A
                var foundA = -1
                if (lb != null) {
                    for (k in i until minOf(i + 5, linesA.size)) {
                        if (normalize(linesA[k]) == normalize(lb)) {
                            foundA = k
                            break
                        }
                    }
                }

                if (foundB != -1 && (foundA == -1 || (foundB - j) <= (foundA - i))) {
                    // lines in B before foundB were added
                    while (j < foundB) {
                        result.add(TextDiffLine(TextDiffType.ADDED, null, linesB[j], null, numB++))
                        j++
                    }
                } else if (foundA != -1) {
                    // lines in A before foundA were removed
                    while (i < foundA) {
                        result.add(TextDiffLine(TextDiffType.REMOVED, linesA[i], null, numA++, null))
                        i++
                    }
                } else {
                    if (la != null && lb != null) {
                        result.add(TextDiffLine(TextDiffType.MODIFIED, la, lb, numA++, numB++))
                        i++
                        j++
                    } else if (la != null) {
                        result.add(TextDiffLine(TextDiffType.REMOVED, la, null, numA++, null))
                        i++
                    } else if (lb != null) {
                        result.add(TextDiffLine(TextDiffType.ADDED, null, lb, null, numB++))
                        j++
                    }
                }
            }
        }
        return result
    }

    fun compareBinaryFiles(
        fileA: File,
        fileB: File,
        chunkSize: Int = 16,
        maxBlocks: Int = 16_384
    ): List<BinaryDiffBlock> {
        val blocks = mutableListOf<BinaryDiffBlock>()
        try {
            val safeChunk = chunkSize.coerceIn(4, 1024)
            fileA.inputStream().use { streamA ->
                fileB.inputStream().use { streamB ->
                    var offset = 0L
                    val bufA = ByteArray(safeChunk)
                    val bufB = ByteArray(safeChunk)
                    while (blocks.size < maxBlocks) {
                        val readA = streamA.read(bufA)
                        val readB = streamB.read(bufB)
                        if (readA <= 0 && readB <= 0) break

                        val actualA = if (readA > 0) bufA.copyOf(readA) else ByteArray(0)
                        val actualB = if (readB > 0) bufB.copyOf(readB) else ByteArray(0)
                        val diff = !actualA.contentEquals(actualB)

                        blocks.add(BinaryDiffBlock(offset, actualA, actualB, diff))
                        offset += max(max(readA, 0), max(readB, 0))
                    }
                }
            }
            OperationLog.debug("Compare", "Binary compare finished", detail = "${fileA.name} vs ${fileB.name}: ${blocks.size} block(s)")
        } catch (e: Exception) {
            OperationLog.error("Compare", "Binary compare failed: ${fileA.name} vs ${fileB.name}", e)
        }
        return blocks
    }

    private fun computeFileHash(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var bytesRead = input.read(buffer)
                while (bytesRead != -1) {
                    digest.update(buffer, 0, bytesRead)
                    bytesRead = input.read(buffer)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }
    }
}
