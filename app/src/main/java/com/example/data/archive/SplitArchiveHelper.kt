package com.example.data.archive

import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Handles discovery, validation, splitting, and reassembly of multi-volume / split archives:
 * - Native ZIP split archives: `name.z01`, `name.z02`, ..., `name.zip`
 * - Generic numbered split volumes: `name.7z.001`, `name.tar.gz.001`, `name.zip.001`, ...
 * - Multi-part RAR naming preview: `name.part1.rar`, `name.part2.rar`, ...
 */
object SplitArchiveHelper {

    enum class SplitKind { NONE, ZIP_NATIVE, NUMERIC_PARTS, RAR_PART }

    data class VolumeSet(
        val kind: SplitKind,
        val baseName: String,
        val parts: List<File>,
        val missingParts: List<String>,
        val primaryFile: File,
        val totalSizeBytes: Long
    ) {
        val isSplit: Boolean get() = kind != SplitKind.NONE && (parts.size > 1 || missingParts.isNotEmpty())
        val isComplete: Boolean get() = missingParts.isEmpty()
    }

    private val NUMERIC_PART_REGEX = Regex("""^(.*)\.(\d{3})$""", RegexOption.IGNORE_CASE)
    private val ZIP_SPLIT_REGEX = Regex("""^(.*)\.z(\d{2,})$""", RegexOption.IGNORE_CASE)
    private val RAR_PART_REGEX = Regex("""^(.*)\.part(\d+)\.rar$""", RegexOption.IGNORE_CASE)
    private const val BUF = 64 * 1024

    fun isNumericPartFile(name: String): Boolean = NUMERIC_PART_REGEX.matches(name)
    fun isZipSplitPart(name: String): Boolean = ZIP_SPLIT_REGEX.matches(name)
    fun isRarPartFile(name: String): Boolean = RAR_PART_REGEX.matches(name)

    fun isAnySplitPartName(name: String): Boolean =
        isNumericPartFile(name) || isZipSplitPart(name) || isRarPartFile(name)

    /**
     * Strips trailing `.001`, `.z01`, or `.part1.rar` so the underlying archive format can be
     * inferred cleanly (e.g., `backup.tar.gz.001` -> `backup.tar.gz`).
     */
    fun stripSplitSuffix(name: String): String {
        NUMERIC_PART_REGEX.matchEntire(name)?.let { return it.groupValues[1] }
        ZIP_SPLIT_REGEX.matchEntire(name)?.let { return "${it.groupValues[1]}.zip" }
        RAR_PART_REGEX.matchEntire(name)?.let { return "${it.groupValues[1]}.rar" }
        return name
    }

    fun findVolumeSet(file: File): VolumeSet {
        val parent = file.parentFile
        val name = file.name
        if (parent == null || !parent.isDirectory) {
            return VolumeSet(SplitKind.NONE, name, listOf(file), emptyList(), file, file.length())
        }

        // 1) Generic numeric split volumes: foo.7z.001, foo.tar.gz.002, foo.zip.001, ...
        NUMERIC_PART_REGEX.matchEntire(name)?.let { match ->
            val base = match.groupValues[1]
            val foundMap = mutableMapOf<Int, File>()
            parent.listFiles()?.forEach { sibling ->
                if (!sibling.isFile) return@forEach
                val m = NUMERIC_PART_REGEX.matchEntire(sibling.name) ?: return@forEach
                if (m.groupValues[1].equals(base, ignoreCase = true)) {
                    m.groupValues[2].toIntOrNull()?.let { idx -> foundMap[idx] = sibling }
                }
            }
            val sortedKeys = foundMap.keys.sorted()
            if (sortedKeys.isEmpty()) {
                return VolumeSet(SplitKind.NUMERIC_PARTS, base, listOf(file), emptyList(), file, file.length())
            }
            val maxIdx = sortedKeys.last()
            val missing = mutableListOf<String>()
            for (i in 1..maxIdx) {
                if (i !in foundMap) {
                    missing.add(String.format(Locale.US, "%s.%03d", base, i))
                }
            }
            val parts = sortedKeys.mapNotNull { foundMap[it] }
            val total = parts.sumOf { it.length() }
            return VolumeSet(
                kind = SplitKind.NUMERIC_PARTS,
                baseName = base,
                parts = parts,
                missingParts = missing,
                primaryFile = foundMap[1] ?: parts.first(),
                totalSizeBytes = total
            )
        }

        // 2) Native ZIP split archive: foo.z01, foo.z02, ..., foo.zip
        val zipBase: String? = ZIP_SPLIT_REGEX.matchEntire(name)?.groupValues?.get(1)
            ?: if (name.endsWith(".zip", ignoreCase = true)) {
                val candidateBase = name.dropLast(4)
                val hasZ01 = parent.listFiles()?.any {
                    it.isFile && it.name.equals("$candidateBase.z01", ignoreCase = true)
                } == true
                if (hasZ01) candidateBase else null
            } else null

        if (zipBase != null) {
            val zMap = mutableMapOf<Int, File>()
            var zipTail: File? = null
            parent.listFiles()?.forEach { sibling ->
                if (!sibling.isFile) return@forEach
                val zm = ZIP_SPLIT_REGEX.matchEntire(sibling.name)
                if (zm != null && zm.groupValues[1].equals(zipBase, ignoreCase = true)) {
                    zm.groupValues[2].toIntOrNull()?.let { idx -> zMap[idx] = sibling }
                } else if (sibling.name.equals("$zipBase.zip", ignoreCase = true)) {
                    zipTail = sibling
                }
            }
            val sortedZ = zMap.keys.sorted()
            val maxZ = sortedZ.lastOrNull() ?: 0
            val missing = mutableListOf<String>()
            for (i in 1..maxZ) {
                if (i !in zMap) {
                    missing.add(String.format(Locale.US, "%s.z%02d", zipBase, i))
                }
            }
            if (zipTail == null) {
                missing.add("$zipBase.zip")
            }
            val orderedParts = buildList {
                sortedZ.forEach { zMap[it]?.let(this::add) }
                zipTail?.let(this::add)
            }
            val total = orderedParts.sumOf { it.length() }
            return VolumeSet(
                kind = SplitKind.ZIP_NATIVE,
                baseName = "$zipBase.zip",
                parts = orderedParts,
                missingParts = missing,
                primaryFile = zipTail ?: orderedParts.firstOrNull() ?: file,
                totalSizeBytes = total
            )
        }

        // 3) Multi-part RAR: foo.part1.rar, foo.part2.rar, ...
        RAR_PART_REGEX.matchEntire(name)?.let { match ->
            val base = match.groupValues[1]
            val foundMap = mutableMapOf<Int, File>()
            parent.listFiles()?.forEach { sibling ->
                if (!sibling.isFile) return@forEach
                val m = RAR_PART_REGEX.matchEntire(sibling.name) ?: return@forEach
                if (m.groupValues[1].equals(base, ignoreCase = true)) {
                    m.groupValues[2].toIntOrNull()?.let { idx -> foundMap[idx] = sibling }
                }
            }
            val sortedKeys = foundMap.keys.sorted()
            val maxIdx = sortedKeys.lastOrNull() ?: 0
            val missing = mutableListOf<String>()
            for (i in 1..maxIdx) {
                if (i !in foundMap) missing.add("$base.part$i.rar")
            }
            val parts = sortedKeys.mapNotNull { foundMap[it] }
            return VolumeSet(
                kind = SplitKind.RAR_PART,
                baseName = "$base.rar",
                parts = parts,
                missingParts = missing,
                primaryFile = foundMap[1] ?: parts.firstOrNull() ?: file,
                totalSizeBytes = parts.sumOf { it.length() }
            )
        }

        return VolumeSet(SplitKind.NONE, name, listOf(file), emptyList(), file, file.length())
    }

    /**
     * Splits a single archive file into sequential `.001`, `.002`, `.003`, ... volumes.
     * Returns the ordered list of created part files.
     */
    fun splitFileIntoParts(
        sourceArchive: File,
        partSizeBytes: Long,
        deleteOriginal: Boolean = true,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): List<File> {
        require(partSizeBytes >= 64L * 1024L) { "Minimum split volume size is 64 KB." }
        val totalLen = sourceArchive.length()
        if (totalLen <= partSizeBytes) {
            // Already smaller than one volume; keep single archive without redundant .001 suffix
            return listOf(sourceArchive)
        }
        val parent = sourceArchive.parentFile ?: error("Parent folder unavailable")
        val baseName = sourceArchive.name
        val createdParts = mutableListOf<File>()
        val buffer = ByteArray(BUF)

        var out: BufferedOutputStream? = null
        try {
            BufferedInputStream(FileInputStream(sourceArchive), BUF).use { input ->
                var partIndex = 1
                var bytesRemainingInPart = partSizeBytes
                var currentPart: File? = null

                fun openNextPart() {
                    out?.close()
                    out = null
                    val partName = String.format(Locale.US, "%s.%03d", baseName, partIndex++)
                    val partFile = File(parent, partName)
                    if (partFile.exists()) partFile.delete()
                    currentPart = partFile
                    createdParts.add(partFile)
                    out = BufferedOutputStream(FileOutputStream(partFile), BUF)
                    bytesRemainingInPart = partSizeBytes
                    onProgress?.invoke(partName, 0L, 0)
                }

                while (true) {
                    ctx.ensureActive()
                    if (out == null || bytesRemainingInPart <= 0L) {
                        // Peek next byte before creating an empty trailing part
                        input.mark(1)
                        val peek = input.read()
                        if (peek == -1) break
                        input.reset()
                        openNextPart()
                    }
                    val toRead = minOf(buffer.size.toLong(), bytesRemainingInPart).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read <= 0) break
                    out?.write(buffer, 0, read)
                    bytesRemainingInPart -= read
                    onProgress?.invoke(currentPart?.name ?: baseName, read.toLong(), 0)
                }
            }
            out?.close()
            out = null
            if (deleteOriginal) sourceArchive.delete()
            return createdParts
        } catch (e: Throwable) {
            runCatching { out?.close() }
            out = null
            // Clean up incomplete part files on failure or cancellation
            createdParts.forEach { runCatching { it.delete() } }
            throw e
        } finally {
            runCatching { out?.close() }
        }
    }

    /**
     * Joins `.001`, `.002`, ... volume parts sequentially into a single file for inspection,
     * extraction, verification, editing, or repair.
     */
    fun reassembleParts(
        volumeSet: VolumeSet,
        targetFile: File,
        ctx: CoroutineContext = EmptyCoroutineContext,
        onProgress: ((String, Long, Int) -> Unit)? = null
    ): File {
        require(volumeSet.parts.isNotEmpty()) { "No volume parts found." }
        if (volumeSet.missingParts.isNotEmpty()) {
            throw IllegalStateException(
                "Missing split volume(s): ${volumeSet.missingParts.joinToString(", ")}"
            )
        }
        targetFile.parentFile?.mkdirs()
        if (targetFile.exists()) targetFile.delete()
        val buffer = ByteArray(BUF)
        try {
            BufferedOutputStream(FileOutputStream(targetFile), BUF).use { out ->
                for (part in volumeSet.parts) {
                    ctx.ensureActive()
                    onProgress?.invoke(part.name, 0L, 0)
                    BufferedInputStream(FileInputStream(part), BUF).use { input ->
                        while (true) {
                            ctx.ensureActive()
                            val n = input.read(buffer)
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                            onProgress?.invoke(part.name, n.toLong(), 0)
                        }
                    }
                    onProgress?.invoke(part.name, 0L, 1)
                }
            }
            return targetFile
        } catch (e: Throwable) {
            targetFile.delete()
            throw e
        }
    }

    fun formatPartLabel(bytes: Long): String = when {
        bytes <= 0L -> "Single file"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB / part"
        else -> "${bytes / (1024L * 1024L)} MB / part"
    }
}
