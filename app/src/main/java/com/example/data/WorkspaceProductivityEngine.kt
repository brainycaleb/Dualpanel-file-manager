package com.example.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import com.example.data.archive.ArchiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.ArrayDeque
import java.util.Locale

@Immutable
data class SmartFolderAnalysis(
    val rootPath: String,
    val totalSizeBytes: Long,
    val totalFiles: Int,
    val totalFolders: Int,
    val largestFiles: List<FileNode>,
    val categoryDistribution: Map<FileCategory, Pair<Int, Long>>,
    val emptyDirectories: List<String>,
    val unusuallyLargeFiles: List<FileNode>
)

@Immutable
data class FileTagEntry(
    val path: String,
    val tagName: String,
    val colorKey: String = "primary",
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Immutable
data class SavedVirtualCollection(
    val id: String,
    val name: String,
    val query: AdvancedSearchCriteria,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Immutable
data class RecentActivityEntry(
    val id: String,
    val actionKind: String, // OPENED, EDITED, COPIED, MOVED, RENAMED
    val itemName: String,
    val itemPath: String,
    val backend: BackendType,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Immutable
data class BatchRenameRule(
    val findQuery: String = "",
    val replaceQuery: String = "",
    val useRegex: Boolean = false,
    val startNumber: Int = 1,
    val stepNumber: Int = 1,
    val padNumber: Int = 1,
    val dateFormat: String = "", // e.g. yyyyMMdd
    val caseMode: BatchRenameCase = BatchRenameCase.NONE,
    val insertText: String = "",
    val insertPosition: Int = 0
)

enum class BatchRenameCase {
    NONE, UPPER, LOWER, TITLE, SNAKE_CASE, KEBAB_CASE
}

@Immutable
data class PaneComparisonResult(
    val onlyLeft: List<FileNode>,
    val onlyRight: List<FileNode>,
    val different: List<Pair<FileNode, FileNode>>,
    val identicalCount: Int
)

class WorkspaceProductivityEngine(private val context: Context) {
    private val filesDir: File get() = File(context.filesDir, "panevault_productivity").apply { mkdirs() }
    private val tagsFile: File get() = File(filesDir, "file_tags.json")
    private val virtualFoldersFile: File get() = File(filesDir, "virtual_folders.json")
    private val recentActivityFile: File get() = File(filesDir, "recent_activity.json")

    suspend fun analyzeSmartFolder(
        repository: FileSystemRepository,
        path: String,
        uri: Uri?,
        backend: BackendType,
        rootEnabled: Boolean
    ): Result<SmartFolderAnalysis> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val files = mutableListOf<FileNode>()
            val emptyDirs = mutableListOf<String>()
            var totalBytes = 0L
            var totalFolders = 0

            val archiveVirtual = repository.parseArchiveVirtualPath(path)
            if (archiveVirtual != null) {
                val (containerPath, subPrefix) = archiveVirtual
                val details = ArchiveEngine.inspect(File(containerPath))
                val cleanSub = subPrefix.trim('/')
                val dirSet = mutableSetOf<String>()
                val nonEmpDirs = mutableSetOf<String>()

                for (entry in details.entries) {
                    ctx.ensureActive()
                    val clean = entry.name.replace('\\', '/').trim('/')
                    if (clean.isEmpty()) continue
                    if (cleanSub.isNotEmpty() && !clean.startsWith("$cleanSub/")) continue
                    val rel = if (cleanSub.isEmpty()) clean else clean.removePrefix("$cleanSub/")
                    if (rel.isEmpty()) continue

                    if (entry.isDirectory) {
                        dirSet.add(rel)
                    } else {
                        val parent = rel.substringBeforeLast('/', "")
                        if (parent.isNotEmpty()) nonEmpDirs.add(parent)
                        val name = rel.substringAfterLast('/')
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val cat = FileClassifier.classifyExtension(ext)
                        totalBytes += entry.sizeBytes
                        files.add(
                            FileNode(
                                id = "arch:$containerPath|$clean",
                                name = name,
                                path = "$containerPath!/$clean",
                                isDirectory = false,
                                sizeBytes = entry.sizeBytes,
                                lastModifiedMillis = entry.modifiedMillis,
                                mimeType = FileClassifier.mimeTypeForExtension(ext),
                                extension = ext,
                                category = cat,
                                backend = backend
                            )
                        )
                    }
                }
                totalFolders = dirSet.size
                emptyDirs.addAll(dirSet.filter { it !in nonEmpDirs })
            } else if (backend == BackendType.SAF && uri != null) {
                val rootDoc = DocumentFile.fromTreeUri(context, uri) ?: error("Cannot read SAF folder")
                val stack = ArrayDeque<DocumentFile>()
                stack.push(rootDoc)
                while (stack.isNotEmpty()) {
                    ctx.ensureActive()
                    val dir = stack.pop()
                    val children = dir.listFiles()
                    if (children.isEmpty()) {
                        dir.name?.let { emptyDirs.add(it) }
                    } else {
                        totalFolders++
                        for (child in children) {
                            if (child.isDirectory) stack.push(child)
                            else {
                                val sz = child.length().coerceAtLeast(0L)
                                val name = child.name ?: "item"
                                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                                val cat = FileClassifier.classifyExtension(ext)
                                totalBytes += sz
                                files.add(
                                    FileNode(
                                        id = "saf:${child.uri}",
                                        name = name,
                                        path = child.uri.toString(),
                                        uri = child.uri,
                                        isDirectory = false,
                                        sizeBytes = sz,
                                        lastModifiedMillis = child.lastModified(),
                                        mimeType = child.type ?: FileClassifier.mimeTypeForExtension(ext),
                                        extension = ext,
                                        category = cat,
                                        backend = BackendType.SAF
                                    )
                                )
                            }
                        }
                    }
                }
            } else {
                val rootDir = File(path)
                if (rootDir.exists() && rootDir.isDirectory) {
                    rootDir.walkTopDown().forEach { f ->
                        ctx.ensureActive()
                        if (f.isDirectory) {
                            totalFolders++
                            val children = f.listFiles()
                            if (children.isNullOrEmpty() && f.absolutePath != rootDir.absolutePath) {
                                emptyDirs.add(f.absolutePath)
                            }
                        } else {
                            val sz = f.length().coerceAtLeast(0L)
                            totalBytes += sz
                            files.add(repository.fileNodeFromLocal(f))
                        }
                    }
                }
            }

            val sortedFiles = files.sortedByDescending { it.sizeBytes }
            val largest = sortedFiles.take(15)

            // Category breakdown
            val breakdown = HashMap<FileCategory, Pair<Int, Long>>()
            files.forEach { f ->
                val cur = breakdown[f.category] ?: (0 to 0L)
                breakdown[f.category] = (cur.first + 1) to (cur.second + f.sizeBytes)
            }

            // Statistical outliers: >= max(25MB, mean * 2.5)
            val meanSize = if (files.isNotEmpty()) totalBytes / files.size else 0L
            val outlierThreshold = maxOf(25L * 1024L * 1024L, meanSize * 3L)
            val unusuallyLarge = sortedFiles.filter { it.sizeBytes >= outlierThreshold }

            SmartFolderAnalysis(
                rootPath = path,
                totalSizeBytes = totalBytes,
                totalFiles = files.size,
                totalFolders = totalFolders,
                largestFiles = largest,
                categoryDistribution = breakdown,
                emptyDirectories = emptyDirs,
                unusuallyLargeFiles = unusuallyLarge
            )
        }
    }

    suspend fun loadTags(): List<FileTagEntry> = withContext(Dispatchers.IO) {
        if (!tagsFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(tagsFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        FileTagEntry(
                            path = obj.optString("path"),
                            tagName = obj.optString("tagName"),
                            colorKey = obj.optString("colorKey", "primary"),
                            addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveTag(entry: FileTagEntry) = withContext(Dispatchers.IO) {
        runCatching {
            val current = loadTags().toMutableList()
            current.removeAll { it.path == entry.path && it.tagName == entry.tagName }
            current.add(0, entry)
            val arr = JSONArray()
            current.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("path", t.path)
                        put("tagName", t.tagName)
                        put("colorKey", t.colorKey)
                        put("addedAtMillis", t.addedAtMillis)
                    }
                )
            }
            tagsFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    suspend fun removeTag(path: String, tagName: String) = withContext(Dispatchers.IO) {
        runCatching {
            val current = loadTags().toMutableList()
            current.removeAll { it.path == path && it.tagName == tagName }
            val arr = JSONArray()
            current.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("path", t.path)
                        put("tagName", t.tagName)
                        put("colorKey", t.colorKey)
                        put("addedAtMillis", t.addedAtMillis)
                    }
                )
            }
            tagsFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    suspend fun loadVirtualCollections(): List<SavedVirtualCollection> = withContext(Dispatchers.IO) {
        if (!virtualFoldersFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(virtualFoldersFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val qObj = obj.optJSONObject("query")
                    val criteria = AdvancedSearchCriteria(
                        query = qObj?.optString("query").orEmpty(),
                        useRegex = qObj?.optBoolean("useRegex", false) == true
                    )
                    add(
                        SavedVirtualCollection(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            query = criteria,
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveVirtualCollection(collection: SavedVirtualCollection) = withContext(Dispatchers.IO) {
        runCatching {
            val current = loadVirtualCollections().toMutableList()
            current.removeAll { it.id == collection.id }
            current.add(0, collection)
            val arr = JSONArray()
            current.forEach { c ->
                arr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("createdAtMillis", c.createdAtMillis)
                        put(
                            "query",
                            JSONObject().apply {
                                put("query", c.query.query)
                                put("useRegex", c.query.useRegex)
                            }
                        )
                    }
                )
            }
            virtualFoldersFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    suspend fun loadRecentActivity(): List<RecentActivityEntry> = withContext(Dispatchers.IO) {
        if (!recentActivityFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(recentActivityFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        RecentActivityEntry(
                            id = obj.optString("id"),
                            actionKind = obj.optString("actionKind"),
                            itemName = obj.optString("itemName"),
                            itemPath = obj.optString("itemPath"),
                            backend = runCatching { BackendType.valueOf(obj.optString("backend")) }.getOrDefault(BackendType.LOCAL),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun recordRecentActivity(actionKind: String, node: FileNode) = withContext(Dispatchers.IO) {
        runCatching {
            val current = loadRecentActivity().toMutableList()
            current.removeAll { it.itemPath == node.path && it.actionKind == actionKind }
            current.add(
                0,
                RecentActivityEntry(
                    id = java.util.UUID.randomUUID().toString(),
                    actionKind = actionKind,
                    itemName = node.name,
                    itemPath = node.path,
                    backend = node.backend,
                    timestampMillis = System.currentTimeMillis()
                )
            )
            val trimmed = current.take(150)
            val arr = JSONArray()
            trimmed.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("actionKind", r.actionKind)
                        put("itemName", r.itemName)
                        put("itemPath", r.itemPath)
                        put("backend", r.backend.name)
                        put("timestampMillis", r.timestampMillis)
                    }
                )
            }
            recentActivityFile.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }

    fun comparePanes(leftFiles: List<FileNode>, rightFiles: List<FileNode>): PaneComparisonResult {
        val leftMap = leftFiles.associateBy { it.name.lowercase(Locale.ROOT) }
        val rightMap = rightFiles.associateBy { it.name.lowercase(Locale.ROOT) }

        val onlyLeft = mutableListOf<FileNode>()
        val onlyRight = mutableListOf<FileNode>()
        val different = mutableMapOf<FileNode, FileNode>()
        var identical = 0

        leftMap.forEach { (name, lNode) ->
            val rNode = rightMap[name]
            if (rNode == null) {
                onlyLeft.add(lNode)
            } else {
                val sizeDiff = lNode.sizeBytes != rNode.sizeBytes
                val timeDiff = kotlin.math.abs(lNode.lastModifiedMillis - rNode.lastModifiedMillis) > 2000L
                if (sizeDiff || timeDiff) {
                    different[lNode] = rNode
                } else {
                    identical++
                }
            }
        }

        rightMap.forEach { (name, rNode) ->
            if (!leftMap.containsKey(name)) {
                onlyRight.add(rNode)
            }
        }

        return PaneComparisonResult(
            onlyLeft = onlyLeft.sortedBy { it.name.lowercase() },
            onlyRight = onlyRight.sortedBy { it.name.lowercase() },
            different = different.entries.map { it.key to it.value },
            identicalCount = identical
        )
    }

    fun applyBatchRenameRule(nodes: List<FileNode>, rule: BatchRenameRule): List<Pair<FileNode, String>> {
        val out = mutableListOf<Pair<FileNode, String>>()
        var counter = rule.startNumber
        val fmt = java.text.SimpleDateFormat(rule.dateFormat.ifBlank { "yyyyMMdd" }, Locale.US)

        nodes.forEach { node ->
            val origName = node.name
            val dotIdx = origName.lastIndexOf('.')
            val baseName = if (dotIdx > 0) origName.substring(0, dotIdx) else origName
            val ext = if (dotIdx > 0) origName.substring(dotIdx) else ""

            var processed = baseName
            if (rule.findQuery.isNotEmpty()) {
                val regex = runCatching {
                    if (rule.useRegex) Regex(rule.findQuery, RegexOption.IGNORE_CASE)
                    else Regex(Regex.escape(rule.findQuery), RegexOption.IGNORE_CASE)
                }.getOrNull()
                if (regex != null) {
                    processed = regex.replace(processed, rule.replaceQuery)
                }
            }

            if (rule.insertText.isNotEmpty()) {
                val pos = rule.insertPosition.coerceIn(0, processed.length)
                processed = processed.substring(0, pos) + rule.insertText + processed.substring(pos)
            }

            val pad = rule.padNumber.coerceAtLeast(1)
            val numStr = counter.toString().padStart(pad, '0')
            counter += rule.stepNumber

            processed = processed
                .replace("{n}", numStr)
                .replace("{date}", fmt.format(java.util.Date(node.lastModifiedMillis)))

            processed = when (rule.caseMode) {
                BatchRenameCase.UPPER -> processed.uppercase(Locale.ROOT)
                BatchRenameCase.LOWER -> processed.lowercase(Locale.ROOT)
                BatchRenameCase.TITLE -> processed.split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                BatchRenameCase.SNAKE_CASE -> processed.replace(Regex("\\s+"), "_").lowercase(Locale.ROOT)
                BatchRenameCase.KEBAB_CASE -> processed.replace(Regex("\\s+"), "-").lowercase(Locale.ROOT)
                BatchRenameCase.NONE -> processed
            }

            val finalName = if (processed.isBlank()) origName else "$processed$ext"
            out.add(node to finalName)
        }
        return out
    }
}
