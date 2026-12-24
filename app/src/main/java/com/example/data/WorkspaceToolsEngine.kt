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
import java.io.File
import java.io.FileInputStream
import java.util.ArrayDeque
import java.util.Locale

@Immutable
data class DiskMapItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val fileCount: Int,
    val folderCount: Int,
    val category: FileCategory,
    val node: FileNode? = null
)

@Immutable
data class DiskMapAnalysis(
    val rootPath: String,
    val rootLabel: String,
    val totalBytes: Long,
    val totalFiles: Int,
    val totalFolders: Int,
    val items: List<DiskMapItem>,
    val categoryTotals: Map<FileCategory, Long>
)

@Immutable
data class AdvancedSearchCriteria(
    val query: String = "",
    val useRegex: Boolean = false,
    val searchInContent: Boolean = false,
    val categories: Set<FileCategory> = emptySet(),
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val modifiedAfterMillis: Long? = null,
    val modifiedBeforeMillis: Long? = null,
    val includeHidden: Boolean = true,
    val includeFolders: Boolean = true,
    val maxResults: Int = 500
)

@Immutable
data class AdvancedSearchProgress(
    val currentPath: String,
    val scannedCount: Int,
    val matchedCount: Int
)

object WorkspaceToolsEngine {

    suspend fun analyzeDiskMap(
        context: Context,
        repository: FileSystemRepository,
        path: String,
        uri: Uri?,
        backend: BackendType,
        label: String,
        rootEnabled: Boolean,
        onProgress: (String, Int, Long) -> Unit = { _, _, _ -> }
    ): Result<DiskMapAnalysis> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val items = mutableListOf<DiskMapItem>()
            val categoryTotals = HashMap<FileCategory, Long>()
            var totalBytes = 0L
            var totalFiles = 0
            var totalFolders = 0

            val archiveVirtual = repository.parseArchiveVirtualPath(path)
            if (archiveVirtual != null) {
                val (containerPath, subPrefix) = archiveVirtual
                val cleanSub = subPrefix.trim('/')
                val archNode = File(containerPath).let { f ->
                    if (f.exists()) repository.fileNodeFromLocal(f) else error("Archive not found")
                }
                val details = ArchiveEngine.inspect(File(containerPath))
                val folderBuckets = HashMap<String, Triple<Long, Int, Int>>() // size, files, folders
                val fileItems = mutableListOf<DiskMapItem>()

                for (entry in details.entries) {
                    ctx.ensureActive()
                    val clean = entry.name.replace('\\', '/').trim('/')
                    if (clean.isEmpty()) continue
                    if (cleanSub.isNotEmpty()) {
                        if (!clean.startsWith("$cleanSub/")) continue
                    }
                    val rel = if (cleanSub.isEmpty()) clean else clean.removePrefix("$cleanSub/")
                    if (rel.isEmpty()) continue
                    val firstSeg = rel.substringBefore('/')
                    val isNested = rel.contains('/')
                    if (isNested || entry.isDirectory) {
                        val prev = folderBuckets[firstSeg] ?: Triple(0L, 0, 0)
                        if (entry.isDirectory) {
                            folderBuckets[firstSeg] = Triple(prev.first, prev.second, prev.third + 1)
                        } else {
                            val ext = firstSeg.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val cat = FileClassifier.classifyExtension(
                                rel.substringAfterLast('/').substringAfterLast('.', "")
                            )
                            categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + entry.sizeBytes
                            folderBuckets[firstSeg] = Triple(prev.first + entry.sizeBytes, prev.second + 1, prev.third)
                        }
                    } else {
                        val ext = firstSeg.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val cat = FileClassifier.classifyExtension(ext)
                        categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + entry.sizeBytes
                        totalBytes += entry.sizeBytes
                        totalFiles++
                        val fullEntryPath = if (cleanSub.isEmpty()) firstSeg else "$cleanSub/$firstSeg"
                        val node = FileNode(
                            id = "archfile:$containerPath|$fullEntryPath",
                            name = firstSeg,
                            path = "$containerPath!/$fullEntryPath",
                            isDirectory = false,
                            sizeBytes = entry.sizeBytes,
                            lastModifiedMillis = entry.modifiedMillis,
                            mimeType = FileClassifier.mimeTypeForExtension(ext),
                            extension = ext,
                            category = cat,
                            backend = backend,
                            archiveContainerPath = containerPath,
                            archiveEntryPath = fullEntryPath
                        )
                        fileItems.add(
                            DiskMapItem(
                                name = firstSeg,
                                path = node.path,
                                isDirectory = false,
                                sizeBytes = entry.sizeBytes,
                                fileCount = 1,
                                folderCount = 0,
                                category = cat,
                                node = node
                            )
                        )
                    }
                }
                for ((dirName, stats) in folderBuckets) {
                    totalBytes += stats.first
                    totalFiles += stats.second
                    totalFolders += (1 + stats.third)
                    val fullEntryPath = if (cleanSub.isEmpty()) dirName else "$cleanSub/$dirName"
                    val dirNode = FileNode(
                        id = "archdir:$containerPath|$fullEntryPath",
                        name = dirName,
                        path = "$containerPath!/$fullEntryPath",
                        isDirectory = true,
                        sizeBytes = 0L,
                        lastModifiedMillis = archNode.lastModifiedMillis,
                        mimeType = "inode/directory",
                        extension = "",
                        category = FileCategory.FOLDER,
                        backend = backend,
                        archiveContainerPath = containerPath,
                        archiveEntryPath = fullEntryPath
                    )
                    items.add(
                        DiskMapItem(
                            name = dirName,
                            path = dirNode.path,
                            isDirectory = true,
                            sizeBytes = stats.first,
                            fileCount = stats.second,
                            folderCount = stats.third,
                            category = FileCategory.FOLDER,
                            node = dirNode
                        )
                    )
                }
                items.addAll(fileItems)
            } else if (backend == BackendType.SAF && uri != null) {
                val rootDoc = DocumentFile.fromTreeUri(context, uri) ?: error("Unable to read SAF folder")
                for (child in rootDoc.listFiles()) {
                    ctx.ensureActive()
                    val name = child.name ?: "Unnamed"
                    if (child.isDirectory) {
                        var dirBytes = 0L
                        var fCount = 0
                        var dCount = 0
                        val stack = ArrayDeque<DocumentFile>()
                        stack.push(child)
                        while (stack.isNotEmpty()) {
                            ctx.ensureActive()
                            val cur = stack.pop()
                            for (sub in cur.listFiles()) {
                                if (sub.isDirectory) {
                                    dCount++
                                    stack.push(sub)
                                } else {
                                    val sz = sub.length().coerceAtLeast(0L)
                                    val ext = (sub.name ?: "").substringAfterLast('.', "")
                                    val cat = FileClassifier.classifyExtension(ext)
                                    categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + sz
                                    dirBytes += sz
                                    fCount++
                                }
                                onProgress(sub.name ?: name, totalFiles + fCount, totalBytes + dirBytes)
                            }
                        }
                        totalBytes += dirBytes
                        totalFiles += fCount
                        totalFolders += 1 + dCount
                        items.add(
                            DiskMapItem(
                                name = name,
                                path = child.uri.toString(),
                                isDirectory = true,
                                sizeBytes = dirBytes,
                                fileCount = fCount,
                                folderCount = dCount,
                                category = FileCategory.FOLDER,
                                node = FileNode(
                                    id = "saf:${child.uri}",
                                    name = name,
                                    path = child.uri.toString(),
                                    uri = child.uri,
                                    isDirectory = true,
                                    sizeBytes = 0L,
                                    lastModifiedMillis = child.lastModified(),
                                    mimeType = "inode/directory",
                                    extension = "",
                                    category = FileCategory.FOLDER,
                                    backend = BackendType.SAF
                                )
                            )
                        )
                    } else {
                        val sz = child.length().coerceAtLeast(0L)
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val cat = FileClassifier.classifyExtension(ext)
                        categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + sz
                        totalBytes += sz
                        totalFiles++
                        items.add(
                            DiskMapItem(
                                name = name,
                                path = child.uri.toString(),
                                isDirectory = false,
                                sizeBytes = sz,
                                fileCount = 1,
                                folderCount = 0,
                                category = cat,
                                node = FileNode(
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
                        )
                    }
                }
            } else {
                val rootDir = File(path)
                val children = rootDir.listFiles() ?: emptyArray()
                for (child in children) {
                    ctx.ensureActive()
                    if (child.isDirectory) {
                        var dirBytes = 0L
                        var fCount = 0
                        var dCount = 0
                        val stack = ArrayDeque<File>()
                        stack.push(child)
                        while (stack.isNotEmpty()) {
                            ctx.ensureActive()
                            val cur = stack.pop()
                            val subList = cur.listFiles() ?: continue
                            for (sub in subList) {
                                if (sub.isDirectory) {
                                    dCount++
                                    stack.push(sub)
                                } else {
                                    val sz = sub.length().coerceAtLeast(0L)
                                    val cat = FileClassifier.classifyExtension(sub.extension)
                                    categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + sz
                                    dirBytes += sz
                                    fCount++
                                }
                            }
                            if (fCount % 40 == 0) {
                                onProgress(cur.name, totalFiles + fCount, totalBytes + dirBytes)
                            }
                        }
                        totalBytes += dirBytes
                        totalFiles += fCount
                        totalFolders += 1 + dCount
                        items.add(
                            DiskMapItem(
                                name = child.name,
                                path = child.absolutePath,
                                isDirectory = true,
                                sizeBytes = dirBytes,
                                fileCount = fCount,
                                folderCount = dCount,
                                category = FileCategory.FOLDER,
                                node = repository.fileNodeFromLocal(child)
                            )
                        )
                    } else {
                        val sz = child.length().coerceAtLeast(0L)
                        val node = repository.fileNodeFromLocal(child)
                        categoryTotals[node.category] = (categoryTotals[node.category] ?: 0L) + sz
                        totalBytes += sz
                        totalFiles++
                        onProgress(child.name, totalFiles, totalBytes)
                        items.add(
                            DiskMapItem(
                                name = child.name,
                                path = child.absolutePath,
                                isDirectory = false,
                                sizeBytes = sz,
                                fileCount = 1,
                                folderCount = 0,
                                category = node.category,
                                node = node
                            )
                        )
                    }
                }
            }

            DiskMapAnalysis(
                rootPath = path,
                rootLabel = label,
                totalBytes = totalBytes,
                totalFiles = totalFiles,
                totalFolders = totalFolders,
                items = items.sortedByDescending { it.sizeBytes },
                categoryTotals = categoryTotals
            )
        }
    }

    suspend fun advancedSearch(
        context: Context,
        repository: FileSystemRepository,
        rootPath: String,
        rootUri: Uri?,
        backend: BackendType,
        criteria: AdvancedSearchCriteria,
        rootEnabled: Boolean,
        onProgress: (AdvancedSearchProgress) -> Unit = {}
    ): Result<List<FileNode>> = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = currentCoroutineContext()
            val results = mutableListOf<FileNode>()
            val regex = if (criteria.useRegex && criteria.query.isNotBlank()) {
                runCatching { Regex(criteria.query, RegexOption.IGNORE_CASE) }.getOrNull()
            } else null

            var scanned = 0
            fun matchesNode(node: FileNode): Boolean {
                if (!criteria.includeHidden && node.isHidden) return false
                if (node.isDirectory && !criteria.includeFolders) return false
                if (criteria.categories.isNotEmpty() && node.category !in criteria.categories) return false
                if (!node.isDirectory) {
                    criteria.minSizeBytes?.let { if (node.sizeBytes < it) return false }
                    criteria.maxSizeBytes?.let { if (node.sizeBytes > it) return false }
                }
                criteria.modifiedAfterMillis?.let { if (node.lastModifiedMillis in 1 until it) return false }
                criteria.modifiedBeforeMillis?.let { if (node.lastModifiedMillis > it) return false }

                val q = criteria.query.trim()
                if (q.isEmpty()) return true
                val nameMatched = if (regex != null) regex.containsMatchIn(node.name) else node.name.contains(q, ignoreCase = true)
                if (nameMatched) return true

                if (criteria.searchInContent && !node.isDirectory && node.sizeBytes in 1L..(2L * 1024L * 1024L)) {
                    return fileContainsText(context, node, q, regex)
                }
                return false
            }

            val archiveVirtual = repository.parseArchiveVirtualPath(rootPath)
            if (archiveVirtual != null) {
                val (containerPath, subPrefix) = archiveVirtual
                val details = ArchiveEngine.inspect(File(containerPath))
                val cleanSub = subPrefix.trim('/')
                for (entry in details.entries) {
                    ctx.ensureActive()
                    if (results.size >= criteria.maxResults) break
                    val clean = entry.name.replace('\\', '/').trim('/')
                    if (clean.isEmpty()) continue
                    if (cleanSub.isNotEmpty() && clean != cleanSub && !clean.startsWith("$cleanSub/")) continue
                    scanned++
                    val name = clean.substringAfterLast('/')
                    val ext = if (entry.isDirectory) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val cat = if (entry.isDirectory) FileCategory.FOLDER else FileClassifier.classifyExtension(ext)
                    val node = FileNode(
                        id = if (entry.isDirectory) "archdir:$containerPath|$clean" else "archfile:$containerPath|$clean",
                        name = name,
                        path = "$containerPath!/$clean",
                        isDirectory = entry.isDirectory,
                        sizeBytes = entry.sizeBytes,
                        lastModifiedMillis = entry.modifiedMillis,
                        mimeType = if (entry.isDirectory) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                        extension = ext,
                        category = cat,
                        backend = backend,
                        archiveContainerPath = containerPath,
                        archiveEntryPath = clean
                    )
                    if (matchesNode(node)) results.add(node)
                }
            } else if (backend == BackendType.SAF && rootUri != null) {
                val rootDoc = DocumentFile.fromTreeUri(context, rootUri) ?: error("Unable to open SAF folder")
                val stack = ArrayDeque<DocumentFile>()
                stack.push(rootDoc)
                while (stack.isNotEmpty() && results.size < criteria.maxResults) {
                    ctx.ensureActive()
                    val dir = stack.pop()
                    for (child in dir.listFiles()) {
                        ctx.ensureActive()
                        if (results.size >= criteria.maxResults) break
                        scanned++
                        val name = child.name ?: "Unnamed"
                        val isDir = child.isDirectory
                        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val node = FileNode(
                            id = "saf:${child.uri}",
                            name = name,
                            path = child.uri.toString(),
                            uri = child.uri,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else child.length(),
                            lastModifiedMillis = child.lastModified(),
                            mimeType = child.type ?: if (isDir) "inode/directory" else FileClassifier.mimeTypeForExtension(ext),
                            extension = ext,
                            category = if (isDir) FileCategory.FOLDER else FileClassifier.classifyExtension(ext),
                            backend = BackendType.SAF
                        )
                        if (matchesNode(node)) results.add(node)
                        if (isDir) stack.push(child)
                        if (scanned % 35 == 0) {
                            onProgress(AdvancedSearchProgress(name, scanned, results.size))
                        }
                    }
                }
            } else {
                val rootFile = File(rootPath)
                if (!rootFile.exists()) error("Directory not found: $rootPath")
                val stack = ArrayDeque<File>()
                stack.push(rootFile)
                while (stack.isNotEmpty() && results.size < criteria.maxResults) {
                    ctx.ensureActive()
                    val dir = stack.pop()
                    val children = dir.listFiles() ?: continue
                    for (child in children) {
                        ctx.ensureActive()
                        if (results.size >= criteria.maxResults) break
                        scanned++
                        val node = repository.fileNodeFromLocal(child)
                        if (matchesNode(node)) results.add(node)
                        if (child.isDirectory) stack.push(child)
                        if (scanned % 50 == 0) {
                            onProgress(AdvancedSearchProgress(child.name, scanned, results.size))
                        }
                    }
                }
            }
            onProgress(AdvancedSearchProgress("Completed", scanned, results.size))
            results.sortedWith(compareByDescending<FileNode> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
        }
    }

    private fun fileContainsText(context: Context, node: FileNode, query: String, regex: Regex?): Boolean {
        return runCatching {
            val stream = if (node.backend == BackendType.SAF && node.uri != null) {
                context.contentResolver.openInputStream(node.uri) ?: return false
            } else {
                FileInputStream(File(node.path))
            }
            stream.use { inp ->
                val text = inp.bufferedReader(Charsets.UTF_8).readText()
                if (regex != null) regex.containsMatchIn(text) else text.contains(query, ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    fun detectMagicDescription(bytes: ByteArray, length: Int, ext: String): String {
        if (length <= 0) return "Empty Stream (0 B)"
        fun b(i: Int) = if (i < length) bytes[i].toInt() and 0xFF else -1
        val ascii4 = if (length >= 4) String(bytes, 0, 4, Charsets.US_ASCII) else ""
        return when {
            b(0) == 0x50 && b(1) == 0x4B && (b(2) == 0x03 || b(2) == 0x05 || b(2) == 0x07) ->
                when (ext.lowercase(Locale.ROOT)) {
                    "apk", "apkm", "xapk", "apks" -> "Android APK / Bundle Container (PKZIP)"
                    "jar" -> "Java Archive (JAR / PKZIP)"
                    "docx", "xlsx", "pptx" -> "Office Open XML (PKZIP)"
                    "epub" -> "EPUB eBook Container (PKZIP)"
                    else -> "PKZIP Archive Container (PK\\x03\\x04)"
                }
            b(0) == 0x37 && b(1) == 0x7A && b(2) == 0xBC && b(3) == 0xAF -> "7-Zip LZMA2 Container (7z)"
            b(0) == 0x52 && b(1) == 0x61 && b(2) == 0x72 && b(3) == 0x21 ->
                if (length >= 7 && b(6) == 0x01) "RAR5 Archive" else "RAR v4 Archive"
            b(0) == 0x1F && b(1) == 0x8B -> "GZIP Compressed Stream"
            b(0) == 0x42 && b(1) == 0x5A && b(2) == 0x68 -> "BZIP2 Compressed Stream"
            b(0) == 0xFD && b(1) == 0x37 && b(2) == 0x7A && b(3) == 0x58 -> "XZ Compressed Stream"
            ascii4 == "%PDF" -> "PDF Portable Document"
            b(0) == 0x7F && b(1) == 0x45 && b(2) == 0x4C && b(3) == 0x46 -> "ELF Native Binary (ARM/x86_64)"
            ascii4 == "dex\n" || ascii4 == "cdex" -> "Dalvik Executable Bytecode (DEX)"
            b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47 -> "PNG Raster Image"
            b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF -> "JPEG / JFIF Image"
            ascii4 == "RIFF" && length >= 12 && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "WebP Image"
            ascii4 == "RIFF" && length >= 12 && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE" -> "RIFF PCM Audio (WAV)"
            ascii4 == "GIF8" -> "GIF Animated Image"
            b(0) == 0x42 && b(1) == 0x4D -> "Windows Bitmap (BMP)"
            ascii4 == "fLaC" -> "FLAC Lossless Audio"
            ascii4 == "OggS" -> "Ogg / Opus / Vorbis Container"
            ascii4.startsWith("ID3") || (b(0) == 0xFF && (b(1) and 0xE0) == 0xE0) -> "MPEG Audio (MP3)"
            length >= 8 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" -> "ISO Base Media (MP4 / M4A / HEIC)"
            b(0) == 0x1A && b(1) == 0x45 && b(2) == 0xDF && b(3) == 0xA3 -> "Matroska / WebM EBML Video"
            ascii4 == "SQLi" -> "SQLite 3 Database"
            b(0) == 0x4D && b(1) == 0x5A -> "DOS / Windows PE Executable"
            bytes.take(length).all {
                val u = it.toInt() and 0xFF
                u == 9 || u == 10 || u == 13 || u in 32..126 || u >= 0xC2
            } -> "UTF-8 / ASCII Structured Text"
            else -> "Binary Data (${bytes.take(4).joinToString(" ") { "%02X".format(it) }})"
        }
    }
}
