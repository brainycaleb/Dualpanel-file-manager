package com.example.data.addons

import android.util.Base64
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.media.MediaMetadataRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sandboxed execution engine for declarative PaneVault add-on actions.
 * Performs all transforms in pure Kotlin with bounded inputs and zero arbitrary code execution.
 */
class AddonExecutor(
    private val addonRepository: AddonRepository,
    private val fileRepository: FileSystemRepository,
    private val mediaMetadata: MediaMetadataRepository
) {
    fun actionMatchesSelection(action: AddonAction, selected: List<FileNode>): Boolean {
        if (action.targets.isEmpty() || AddonTargetType.ANY in action.targets) return true
        if (selected.isEmpty()) return AddonTargetType.NONE in action.targets || AddonTargetType.DIRECTORY in action.targets
        if (AddonTargetType.MULTI_FILE in action.targets && selected.size > 1) return true

        return selected.any { node ->
            val extOk = action.extensions.isEmpty() || node.extension.lowercase(Locale.ROOT) in action.extensions
            val typeOk = action.targets.any { t ->
                when (t) {
                    AddonTargetType.ANY -> true
                    AddonTargetType.NONE -> false
                    AddonTargetType.DIRECTORY -> node.isDirectory
                    AddonTargetType.TEXT -> !node.isDirectory && (node.category == FileCategory.TEXT_CODE || node.extension in setOf("txt", "md", "json", "csv", "log", "xml"))
                    AddonTargetType.AUDIO -> node.category == FileCategory.AUDIO
                    AddonTargetType.VIDEO -> node.category == FileCategory.VIDEO
                    AddonTargetType.IMAGE -> node.category == FileCategory.IMAGE
                    AddonTargetType.MEDIA -> node.category in setOf(FileCategory.AUDIO, FileCategory.VIDEO, FileCategory.IMAGE)
                    AddonTargetType.MULTI_FILE -> selected.size >= 1
                }
            }
            typeOk && extOk
        }
    }

    suspend fun execute(
        addon: AddonPackage,
        action: AddonAction,
        selected: List<FileNode>,
        activeDirPath: String,
        inputValues: Map<String, String>,
        rootEnabled: Boolean,
        onApplyEqPreset: (AddonEqPreset) -> Unit
    ): Result<AddonExecutionResult> = withContext(Dispatchers.IO) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val tsStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val vars = inputValues.toMutableMap().apply {
            putIfAbsent("date", dateStr)
            putIfAbsent("timestamp", tsStr)
        }

        when (action.type) {
            AddonActionType.TEXT_TRANSFORM -> runTextTransform(action, selected, vars, rootEnabled)
            AddonActionType.FILE_REPORT -> runFileReport(action, selected, activeDirPath, vars, rootEnabled)
            AddonActionType.BATCH_RENAME -> buildRenamePreview(action, selected, vars)
            AddonActionType.GENERATE_FILE -> runGenerateFile(addon, action, activeDirPath, vars)
            AddonActionType.METADATA_PRESET -> runMetadataPreset(action, selected)
            AddonActionType.AUDIO_EQ_PRESET -> runEqPreset(action, onApplyEqPreset)
        }
    }

    private suspend fun runTextTransform(
        action: AddonAction,
        selected: List<FileNode>,
        vars: Map<String, String>,
        rootEnabled: Boolean
    ): Result<AddonExecutionResult> = runCatching {
        val target = selected.firstOrNull { !it.isDirectory }
            ?: throw IllegalArgumentException("Select a text or code file first")
        val initial = fileRepository.readTextFile(target, rootEnabled).getOrThrow()
        var current = initial
        for (step in action.steps) {
            val arg1 = interpolate(step.arg1, vars)
            val arg2 = interpolate(step.arg2, vars)
            current = applyTextStep(current, step.op, arg1, arg2, step.ignoreCase)
        }
        val base = target.name.substringBeforeLast('.', target.name)
        val ext = action.outputExtension.ifBlank { target.extension.ifBlank { "txt" } }
        val suggested = if (action.outputFileName.isNotBlank()) {
            sanitizeFileName(interpolate(action.outputFileName, vars))
        } else {
            sanitizeFileName("${base}${action.outputSuffix}.$ext")
        }
        AddonExecutionResult.TextPreview(
            title = "${action.name} — ${target.name}",
            content = current,
            suggestedFileName = suggested
        )
    }

    private fun applyTextStep(
        text: String,
        rawOp: String,
        arg1: String,
        arg2: String,
        ignoreCase: Boolean
    ): String {
        return when (rawOp.lowercase(Locale.ROOT)) {
            "uppercase" -> text.uppercase(Locale.ROOT)
            "lowercase" -> text.lowercase(Locale.ROOT)
            "titlecase" -> text.split(Regex("(\\s+)")).joinToString(" ") { word ->
                word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            "trim_lines" -> text.lines().joinToString("\n") { it.trim() }
            "strip_blank_lines" -> text.lines().filter { it.isNotBlank() }.joinToString("\n")
            "sort_lines" -> text.lines().sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString("\n")
            "sort_lines_desc" -> text.lines().sortedWith(String.CASE_INSENSITIVE_ORDER.reversed()).joinToString("\n")
            "unique_lines" -> text.lines().distinct().joinToString("\n")
            "reverse_lines" -> text.lines().reversed().joinToString("\n")
            "number_lines" -> text.lines().mapIndexed { i, line -> "${i + 1}: $line" }.joinToString("\n")
            "prettify_json" -> {
                val trimmed = text.trim()
                if (trimmed.startsWith("[")) JSONArray(trimmed).toString(2) else JSONObject(trimmed).toString(2)
            }
            "minify_json" -> {
                val trimmed = text.trim()
                if (trimmed.startsWith("[")) JSONArray(trimmed).toString() else JSONObject(trimmed).toString()
            }
            "find_replace" -> {
                if (arg1.isEmpty()) text else text.replace(arg1, arg2, ignoreCase = ignoreCase)
            }
            "regex_replace" -> {
                if (arg1.isEmpty()) text else {
                    val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
                    val regex = Regex(arg1, opts)
                    regex.replace(text, arg2)
                }
            }
            "add_prefix" -> text.lines().joinToString("\n") { "$arg1$it" }
            "add_suffix" -> text.lines().joinToString("\n") { "$it$arg1" }
            "wrap_template" -> arg1.replace("{{content}}", text)
            "base64_encode" -> Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            "base64_decode" -> String(Base64.decode(text.trim(), Base64.DEFAULT), Charsets.UTF_8)
            "url_encode" -> URLEncoder.encode(text, Charsets.UTF_8.name())
            "url_decode" -> URLDecoder.decode(text, Charsets.UTF_8.name())
            else -> throw IllegalArgumentException("Unsupported text step operation: $rawOp")
        }
    }

    private suspend fun runFileReport(
        action: AddonAction,
        selected: List<FileNode>,
        activeDirPath: String,
        vars: Map<String, String>,
        rootEnabled: Boolean
    ): Result<AddonExecutionResult> = runCatching {
        val targetFiles: List<FileNode> = when {
            selected.isNotEmpty() -> {
                val collected = mutableListOf<FileNode>()
                for (node in selected) {
                    if (node.isDirectory) {
                        val dir = File(node.path)
                        if (dir.exists() && dir.canRead()) {
                            dir.walkTopDown().maxDepth(3).filter { it.isFile }.take(100).forEach {
                                collected.add(fileRepository.fileNodeFromLocal(it))
                            }
                        }
                    } else {
                        collected.add(node)
                    }
                }
                collected.distinctBy { it.id }
            }
            activeDirPath.isNotBlank() -> {
                val dir = File(activeDirPath)
                if (dir.exists() && dir.canRead()) {
                    dir.listFiles()?.filter { it.isFile }?.map { fileRepository.fileNodeFromLocal(it) }.orEmpty()
                } else emptyList()
            }
            else -> emptyList()
        }

        if (targetFiles.isEmpty()) {
            throw IllegalArgumentException("No readable files found to report on")
        }

        data class ReportRow(
            val name: String,
            val sizeBytes: Long,
            val ext: String,
            val mime: String,
            val sha256: String,
            val lines: Int?,
            val words: Int?
        )

        val rows = targetFiles.take(150).map { node ->
            val sha = if (action.includeHashes || action.includeDuplicates) {
                computeSha256(node, rootEnabled)
            } else ""
            var lineCount: Int? = null
            var wordCount: Int? = null
            if (action.includeTextStats && node.category == FileCategory.TEXT_CODE && node.sizeBytes in 1..(512 * 1024)) {
                runCatching {
                    val content = fileRepository.readTextFile(node, rootEnabled).getOrThrow()
                    lineCount = content.lines().size
                    wordCount = content.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                }
            }
            ReportRow(
                name = node.name,
                sizeBytes = node.sizeBytes,
                ext = node.extension.ifBlank { "—" },
                mime = node.mimeType,
                sha256 = sha,
                lines = lineCount,
                words = wordCount
            )
        }

        val totalSize = rows.sumOf { it.sizeBytes }
        val dupGroups = if (action.includeDuplicates) {
            rows.filter { it.sha256.isNotBlank() && !it.sha256.startsWith("(") }
                .groupBy { it.sha256 }
                .filterValues { it.size > 1 }
        } else emptyMap()

        val format = action.reportFormat.lowercase(Locale.ROOT)
        val content = when (format) {
            "json" -> JSONObject().apply {
                put("generated", vars["date"])
                put("fileCount", rows.size)
                put("totalBytes", totalSize)
                put("files", JSONArray().apply {
                    rows.forEach { r ->
                        put(JSONObject().apply {
                            put("name", r.name)
                            put("sizeBytes", r.sizeBytes)
                            put("ext", r.ext)
                            put("mime", r.mime)
                            if (r.sha256.isNotBlank()) put("sha256", r.sha256)
                            if (r.lines != null) put("lines", r.lines)
                            if (r.words != null) put("words", r.words)
                        })
                    }
                })
                if (dupGroups.isNotEmpty()) {
                    put("duplicates", JSONArray().apply {
                        dupGroups.forEach { (hash, list) ->
                            put(JSONObject().apply {
                                put("sha256", hash)
                                put("files", JSONArray(list.map { it.name }))
                            })
                        }
                    })
                }
            }.toString(2)

            "csv" -> buildString {
                appendLine("name,size_bytes,ext,mime,sha256,lines,words")
                rows.forEach { r ->
                    appendLine(
                        "\"${r.name.replace("\"", "\"\"")}\",${r.sizeBytes},${r.ext},${r.mime},${r.sha256},${r.lines ?: ""},${r.words ?: ""}"
                    )
                }
            }

            else -> buildString {
                appendLine("# ${action.name}")
                appendLine()
                appendLine("- **Date**: ${vars["date"]}")
                appendLine("- **Files audited**: ${rows.size}")
                appendLine("- **Total size**: ${FileClassifier.formatBytes(totalSize)}")
                if (action.includeDuplicates) {
                    appendLine("- **Duplicate groups**: ${dupGroups.size}")
                }
                appendLine()
                appendLine("| File | Size | Type | Stats | SHA-256 |")
                appendLine("| --- | ---: | --- | --- | --- |")
                rows.forEach { r ->
                    val stats = if (r.lines != null) "${r.lines}L / ${r.words}W" else "—"
                    val shortHash = if (r.sha256.length >= 12) "`${r.sha256.take(12)}…`" else "—"
                    appendLine("| ${r.name} | ${FileClassifier.formatBytes(r.sizeBytes)} | ${r.ext} | $stats | $shortHash |")
                }
                if (dupGroups.isNotEmpty()) {
                    appendLine()
                    appendLine("## Duplicate Files")
                    dupGroups.forEach { (hash, group) ->
                        appendLine("- `${hash.take(16)}…`: ${group.joinToString(", ") { it.name }}")
                    }
                }
            }
        }

        val defaultExt = when (format) { "json" -> "json"; "csv" -> "csv"; else -> "md" }
        val suggestedName = sanitizeFileName(
            interpolate(action.outputFileName.ifBlank { "report_{{timestamp}}.$defaultExt" }, vars)
        )
        AddonExecutionResult.TextPreview(
            title = action.name,
            content = content,
            suggestedFileName = suggestedName
        )
    }

    private fun buildRenamePreview(
        action: AddonAction,
        selected: List<FileNode>,
        vars: Map<String, String>
    ): Result<AddonExecutionResult> = runCatching {
        if (selected.isEmpty()) throw IllegalArgumentException("Select one or more items to rename")
        val rawPattern = interpolate(action.renamePattern, vars)
        val find = interpolate(action.renameFind, vars)
        val replace = interpolate(action.renameReplace, vars)
        val caseMode = interpolate(action.renameCase, vars).lowercase(Locale.ROOT)
        val date = vars["date"].orEmpty()
        val prefix = vars["prefix"].orEmpty()
        val suffix = vars["suffix"].orEmpty()

        val items = selected.mapIndexed { idx, node ->
            val dotIdx = node.name.lastIndexOf('.')
            val baseName = if (!node.isDirectory && dotIdx > 0) node.name.substring(0, dotIdx) else node.name
            val ext = if (!node.isDirectory && dotIdx > 0) node.name.substring(dotIdx + 1) else ""
            val parent = File(node.path).parentFile?.name.orEmpty()

            var formatted = rawPattern
                .replace("{prefix}", prefix)
                .replace("{suffix}", suffix)
                .replace("{name}", baseName)
                .replace("{ext}", ext)
                .replace("{date}", date)
                .replace("{parent}", parent)
                .replace("{index:03d}", String.format(Locale.US, "%03d", idx + 1))
                .replace("{index:02d}", String.format(Locale.US, "%02d", idx + 1))
                .replace("{index}", (idx + 1).toString())

            if (formatted.endsWith(".") && ext.isEmpty()) formatted = formatted.dropLast(1)
            if (find.isNotEmpty()) formatted = formatted.replace(find, replace)
            formatted = when (caseMode) {
                "lower" -> formatted.lowercase(Locale.ROOT)
                "upper" -> formatted.uppercase(Locale.ROOT)
                else -> formatted
            }
            val safeNew = sanitizeFileName(formatted.ifBlank { node.name })
            RenamePreviewItem(
                nodeId = node.id,
                oldName = node.name,
                newName = safeNew,
                path = node.path
            )
        }

        AddonExecutionResult.RenamePreview(
            title = "${action.name} (${items.size} item${if (items.size == 1) "" else "s"})",
            items = items
        )
    }

    private suspend fun runGenerateFile(
        addon: AddonPackage,
        action: AddonAction,
        activeDirPath: String,
        vars: Map<String, String>
    ): Result<AddonExecutionResult> = runCatching {
        val rawTemplate = if (action.templateAsset.isNotBlank()) {
            addonRepository.readAssetText(addon, action.templateAsset).getOrThrow()
        } else {
            action.template
        }
        if (rawTemplate.isBlank()) throw IllegalArgumentException("Action has no template or templateAsset")

        val rendered = interpolate(rawTemplate, vars)
        val fileName = sanitizeFileName(
            interpolate(action.outputFileName.ifBlank { "generated_{{timestamp}}.txt" }, vars)
        )
        if (action.outputMode == AddonOutputMode.SAVE_AS_NEW && activeDirPath.isNotBlank()) {
            val dir = File(activeDirPath)
            if (dir.exists() && dir.canWrite()) {
                val outFile = uniqueTargetFile(dir, fileName)
                outFile.writeText(rendered, Charsets.UTF_8)
                return@runCatching AddonExecutionResult.TextPreview(
                    title = "Generated: ${outFile.name}",
                    content = rendered,
                    suggestedFileName = outFile.name,
                    savedPath = outFile.absolutePath
                )
            }
        }
        AddonExecutionResult.TextPreview(
            title = action.name,
            content = rendered,
            suggestedFileName = fileName
        )
    }

    private suspend fun runMetadataPreset(
        action: AddonAction,
        selected: List<FileNode>
    ): Result<AddonExecutionResult> = runCatching {
        val preset = action.metadataPreset
            ?: throw IllegalArgumentException("Action is missing metadataPreset configuration")
        val mediaNodes = selected.filter {
            it.category in setOf(FileCategory.AUDIO, FileCategory.VIDEO, FileCategory.IMAGE)
        }
        if (mediaNodes.isEmpty()) {
            throw IllegalArgumentException("Select one or more audio, video, or image files")
        }
        var updated = 0
        for (node in mediaNodes) {
            val existing = mediaMetadata.readMetadata(node)
            val merged = existing.copy(
                artist = preset.artist ?: existing.artist,
                album = preset.album ?: existing.album,
                genre = preset.genre ?: existing.genre,
                mood = preset.mood ?: existing.mood,
                bpm = preset.bpm ?: existing.bpm,
                year = preset.year ?: existing.year,
                comment = preset.comment ?: existing.comment,
                copyright = preset.copyright ?: existing.copyright
            )
            if (mediaMetadata.saveMetadata(node, merged).isSuccess) updated++
        }
        AddonExecutionResult.StatusMessage(
            title = action.name,
            message = "Applied metadata preset to $updated of ${mediaNodes.size} media file(s)."
        )
    }

    private fun runEqPreset(
        action: AddonAction,
        onApplyEqPreset: (AddonEqPreset) -> Unit
    ): Result<AddonExecutionResult> = runCatching {
        val preset = action.eqPreset
            ?: throw IllegalArgumentException("Action is missing eqPreset configuration")
        onApplyEqPreset(preset)
        val fadeNote = preset.crossfadeSeconds?.let { " • Crossfade: ${if (it == 0) "Off" else "${it}s"}" }.orEmpty()
        AddonExecutionResult.StatusMessage(
            title = action.name,
            message = "Applied 10-band EQ preset \"${preset.presetName}\" (Preamp ${preset.preampDb} dB)$fadeNote.",
            refreshPanes = false
        )
    }

    private suspend fun computeSha256(node: FileNode, rootEnabled: Boolean): String {
        return runCatching {
            val local = fileRepository.materializeLocalCacheFile(node, rootEnabled).getOrThrow()
            val digest = MessageDigest.getInstance("SHA-256")
            local.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("(unreadable)")
    }

    private fun interpolate(template: String, vars: Map<String, String>): String {
        var result = template
        vars.forEach { (key, value) ->
            result = result.replace("{{$key}}", value)
        }
        return result
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().trim('.')
        return cleaned.ifBlank { "output.txt" }.take(120)
    }

    private fun uniqueTargetFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var i = 1
        while (true) {
            val next = File(dir, if (ext.isNotEmpty() && fileName.contains('.')) "${base}_($i).$ext" else "${base}_($i)")
            if (!next.exists()) return next
            i++
        }
    }
}
