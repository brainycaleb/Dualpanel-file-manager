package com.example.data.ebook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.util.Xml
import com.example.data.FileClassifier
import com.example.data.FileNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Library Engine:
 * Discovery, indexing, metadata extraction (EPUB OPF, PDF page count, FB2, CBZ, TXT/MD/HTML),
 * cover caching, shelves/collections, favorites, sorting, and atomic JSON persistence.
 */
class LibraryEngine(private val context: Context) {

    private val storageDir: File = File(context.filesDir, "ebook_engine").apply { mkdirs() }
    private val libraryFile: File = File(storageDir, "library.json")
    private val shelvesFile: File = File(storageDir, "shelves.json")
    val coversDir: File = File(storageDir, "covers").apply { mkdirs() }

    private val _books = MutableStateFlow<List<BookRecord>>(emptyList())
    val books: StateFlow<List<BookRecord>> = _books.asStateFlow()

    private val _shelves = MutableStateFlow<List<BookShelf>>(emptyList())
    val shelves: StateFlow<List<BookShelf>> = _shelves.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanStatus = MutableStateFlow("")
    val scanStatus: StateFlow<String> = _scanStatus.asStateFlow()

    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        _books.value = readBooksFromDisk()
        _shelves.value = readShelvesFromDisk()
        loaded = true
    }

    fun coverCacheSizeBytes(): Long =
        coversDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

    suspend fun clearCoverCache() = withContext(Dispatchers.IO) {
        coversDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    suspend fun scanDeviceLibrary(extraRoots: List<File> = emptyList()): Int = withContext(Dispatchers.IO) {
        ensureLoaded()
        if (_isScanning.value) return@withContext _books.value.size
        _isScanning.value = true
        _scanStatus.value = "Discovering books…"
        try {
            val roots = buildList {
                val extRoot = Environment.getExternalStorageDirectory()
                if (extRoot != null && extRoot.exists()) {
                    listOf("Books", "Documents", "Download", "Downloads", "Ebooks", "eBooks", "DPF").forEach { name ->
                        val dir = File(extRoot, name)
                        if (dir.exists() && dir.isDirectory) add(dir)
                    }
                }
                val appBooks = File(context.getExternalFilesDir(null), "Books")
                if (appBooks.exists()) add(appBooks)
                addAll(extraRoots.filter { it.exists() && it.isDirectory })
            }.distinctBy { it.absolutePath }

            val discoveredFiles = LinkedHashMap<String, File>()
            val supportedExts = setOf("epub", "pdf", "fb2", "cbz", "mobi", "azw", "azw3")
            roots.forEach { root ->
                walkBooks(root, depth = 0, maxDepth = 4, exts = supportedExts, out = discoveredFiles)
            }

            val existingByPath = _books.value.associateBy { it.path }
            val merged = mutableListOf<BookRecord>()

            existingByPath.values.forEach { rec ->
                if (rec.path !in discoveredFiles) {
                    val file = File(rec.path)
                    if (rec.uriString.startsWith("content://") || file.exists()) {
                        merged.add(rec)
                    }
                }
            }

            val total = discoveredFiles.size
            var idx = 0
            var reused = 0
            discoveredFiles.values.forEach { file ->
                idx++
                val existing = existingByPath[file.absolutePath]
                if (existing != null && existing.lastModifiedMillis == file.lastModified() && existing.sizeBytes == file.length()) {
                    merged.add(existing)
                    reused++
                } else {
                    _scanStatus.value = "Indexing $idx/$total: ${file.nameWithoutExtension.take(22)}"
                    val extracted = extractBookMetadata(file, existing)
                    merged.add(extracted)
                }
            }

            val sorted = merged.distinctBy { it.id }.sortedByDescending { maxOf(it.lastOpenedMillis, it.addedMillis) }
            _books.value = sorted
            writeBooksToDisk(sorted)
            _scanStatus.value = "Indexed ${sorted.size} books ($reused cached)"
            sorted.size
        } finally {
            _isScanning.value = false
        }
    }

    private fun walkBooks(
        dir: File,
        depth: Int,
        maxDepth: Int,
        exts: Set<String>,
        out: MutableMap<String, File>
    ) {
        if (depth > maxDepth || !dir.canRead()) return
        val name = dir.name
        if (name.startsWith(".") || name.equals("Android", ignoreCase = true)) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                walkBooks(child, depth + 1, maxDepth, exts, out)
            } else if (child.isFile && child.length() > 0L) {
                val ext = child.extension.lowercase(Locale.ROOT)
                if (ext in exts) {
                    out[child.absolutePath] = child
                }
            }
            if (out.size >= 500) return
        }
    }

    suspend fun indexNode(node: FileNode): BookRecord = withContext(Dispatchers.IO) {
        ensureLoaded()
        val id = stableBookId(node.path.ifBlank { node.uri?.toString().orEmpty() })
        val existing = _books.value.firstOrNull { it.id == id || it.path == node.path }
        val file = File(node.path)
        val record = if (file.exists() && file.isFile) {
            extractBookMetadata(file, existing).copy(
                id = existing?.id ?: id,
                uriString = node.uri?.toString().orEmpty(),
                lastOpenedMillis = System.currentTimeMillis()
            )
        } else {
            val fmt = BookFormat.fromExtension(node.extension.ifBlank { node.name.substringAfterLast('.', "") })
            (existing ?: BookRecord(
                id = id,
                title = node.name.substringBeforeLast('.').ifBlank { node.name },
                format = fmt,
                path = node.path,
                uriString = node.uri?.toString().orEmpty(),
                sizeBytes = node.sizeBytes,
                lastModifiedMillis = node.lastModifiedMillis
            )).copy(lastOpenedMillis = System.currentTimeMillis())
        }
        upsertBook(record)
        record
    }

    suspend fun upsertBook(record: BookRecord) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updated = (_books.value.filterNot { it.id == record.id } + record)
            .sortedByDescending { maxOf(it.lastOpenedMillis, it.addedMillis) }
        _books.value = updated
        writeBooksToDisk(updated)
    }

    suspend fun toggleFavorite(bookId: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updated = _books.value.map {
            if (it.id == bookId) it.copy(isFavorite = !it.isFavorite) else it
        }
        _books.value = updated
        writeBooksToDisk(updated)
    }

    suspend fun removeBook(bookId: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updated = _books.value.filterNot { it.id == bookId }
        _books.value = updated
        writeBooksToDisk(updated)
    }

    suspend fun createShelf(name: String): BookShelf = withContext(Dispatchers.IO) {
        ensureLoaded()
        val shelf = BookShelf(name = name.trim())
        val updated = _shelves.value + shelf
        _shelves.value = updated
        writeShelvesToDisk(updated)
        shelf
    }

    suspend fun deleteShelf(shelfId: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updatedShelves = _shelves.value.filterNot { it.id == shelfId }
        _shelves.value = updatedShelves
        writeShelvesToDisk(updatedShelves)
        val updatedBooks = _books.value.map { b ->
            if (shelfId in b.shelfIds) b.copy(shelfIds = b.shelfIds - shelfId) else b
        }
        _books.value = updatedBooks
        writeBooksToDisk(updatedBooks)
    }

    suspend fun toggleBookOnShelf(bookId: String, shelfId: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updated = _books.value.map { b ->
            if (b.id != bookId) b
            else {
                val next = if (shelfId in b.shelfIds) b.shelfIds - shelfId else b.shelfIds + shelfId
                b.copy(shelfIds = next)
            }
        }
        _books.value = updated
        writeBooksToDisk(updated)
    }

    suspend fun replaceAllData(books: List<BookRecord>, shelves: List<BookShelf>, merge: Boolean) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val finalBooks = if (merge) {
            val map = LinkedHashMap<String, BookRecord>()
            _books.value.forEach { map[it.id] = it }
            books.forEach { incoming ->
                val cur = map[incoming.id]
                if (cur == null || incoming.lastOpenedMillis >= cur.lastOpenedMillis) {
                    map[incoming.id] = incoming
                }
            }
            map.values.toList()
        } else books

        val finalShelves = if (merge) {
            val map = LinkedHashMap<String, BookShelf>()
            _shelves.value.forEach { map[it.id] = it }
            shelves.forEach { map.putIfAbsent(it.id, it) }
            map.values.toList()
        } else shelves

        _books.value = finalBooks
        _shelves.value = finalShelves
        writeBooksToDisk(finalBooks)
        writeShelvesToDisk(finalShelves)
    }

    fun exportBooksJson(): String = booksToJson(_books.value).toString(2)
    fun exportShelvesJson(): String = shelvesToJson(_shelves.value).toString(2)

    fun extractBookMetadata(file: File, existing: BookRecord? = null): BookRecord {
        val ext = file.extension.lowercase(Locale.ROOT)
        val format = BookFormat.fromExtension(ext)
        val id = existing?.id ?: stableBookId(file.absolutePath)
        var title = file.nameWithoutExtension.replace('_', ' ').ifBlank { file.name }
        var author = existing?.author ?: "Unknown Author"
        var description = existing?.description.orEmpty()
        var language = existing?.language.orEmpty()
        var publisher = existing?.publisher.orEmpty()
        var pageCount = existing?.pageCount ?: 0
        var coverPath = existing?.coverPath.orEmpty()

        when (format) {
            BookFormat.EPUB -> {
                runCatching {
                    ZipFile(file).use { zip ->
                        val containerEntry = zip.getEntry("META-INF/container.xml") ?: return@use
                        val opfPath = zip.getInputStream(containerEntry).use { parseContainerOpfPath(it) } ?: return@use
                        val opfEntry = zip.getEntry(opfPath) ?: return@use
                        val opfMeta = zip.getInputStream(opfEntry).use { parseOpfMetadata(it) }
                        if (opfMeta.title.isNotBlank()) title = opfMeta.title
                        if (opfMeta.author.isNotBlank()) author = opfMeta.author
                        if (opfMeta.description.isNotBlank()) description = opfMeta.description
                        if (opfMeta.language.isNotBlank()) language = opfMeta.language
                        if (opfMeta.publisher.isNotBlank()) publisher = opfMeta.publisher
                        if (opfMeta.spineCount > 0) pageCount = opfMeta.spineCount
                        if (opfMeta.coverHref.isNotBlank()) {
                            val baseDir = opfPath.substringBeforeLast('/', "")
                            val fullHref = if (baseDir.isBlank()) opfMeta.coverHref else "$baseDir/${opfMeta.coverHref}"
                            val coverEntry = zip.getEntry(fullHref.replace("//", "/"))
                                ?: zip.entries().asSequence().firstOrNull {
                                    it.name.endsWith(opfMeta.coverHref, ignoreCase = true)
                                }
                            if (coverEntry != null && coverEntry.size in 1..4_000_000) {
                                val outCover = File(coversDir, "${id}.img")
                                zip.getInputStream(coverEntry).use { input ->
                                    FileOutputStream(outCover).use { output -> input.copyTo(output) }
                                }
                                coverPath = outCover.absolutePath
                            }
                        }
                    }
                }
            }
            BookFormat.PDF -> {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        PdfRenderer(fd).use { renderer ->
                            pageCount = renderer.pageCount
                            val outCover = File(coversDir, "${id}.png")
                            if (!outCover.exists() && renderer.pageCount > 0) {
                                val page = renderer.openPage(0)
                                val scale = 240f / page.width.coerceAtLeast(1)
                                val w = (page.width * scale).toInt().coerceIn(80, 320)
                                val h = (page.height * scale).toInt().coerceIn(100, 480)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                page.close()
                                FileOutputStream(outCover).use { bmp.compress(Bitmap.CompressFormat.PNG, 85, it) }
                                bmp.recycle()
                                coverPath = outCover.absolutePath
                            } else if (outCover.exists()) {
                                coverPath = outCover.absolutePath
                            }
                        }
                    }
                }
            }
            BookFormat.FB2 -> {
                runCatching {
                    file.inputStream().use { input ->
                        val parser = Xml.newPullParser()
                        parser.setInput(input, "UTF-8")
                        var event = parser.eventType
                        var inTitleInfo = false
                        var tag = ""
                        while (event != XmlPullParser.END_DOCUMENT) {
                            when (event) {
                                XmlPullParser.START_TAG -> {
                                    tag = parser.name
                                    if (tag == "title-info") inTitleInfo = true
                                }
                                XmlPullParser.TEXT -> {
                                    if (inTitleInfo) {
                                        val txt = parser.text.trim()
                                        if (txt.isNotEmpty()) {
                                            when (tag) {
                                                "book-title" -> title = txt
                                                "first-name" -> author = txt
                                                "last-name" -> author = if (author == "Unknown Author") txt else "$author $txt"
                                                "lang" -> language = txt
                                            }
                                        }
                                    }
                                }
                                XmlPullParser.END_TAG -> {
                                    if (parser.name == "title-info") break
                                    tag = ""
                                }
                            }
                            event = parser.next()
                        }
                    }
                }
            }
            BookFormat.CBZ -> {
                runCatching {
                    ZipFile(file).use { zip ->
                        val images = zip.entries().asSequence()
                            .filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "webp") }
                            .sortedBy { it.name }
                            .toList()
                        pageCount = images.size
                        val first = images.firstOrNull()
                        if (first != null && first.size in 1..6_000_000) {
                            val outCover = File(coversDir, "${id}.img")
                            if (!outCover.exists()) {
                                zip.getInputStream(first).use { input ->
                                    FileOutputStream(outCover).use { output -> input.copyTo(output) }
                                }
                            }
                            coverPath = outCover.absolutePath
                        }
                    }
                }
            }
            else -> {
                if (file.length() in 1..500_000) {
                    pageCount = maxOf(1, (file.length() / 2200L).toInt())
                }
            }
        }

        return BookRecord(
            id = id,
            title = title,
            author = author,
            description = description,
            language = language,
            publisher = publisher,
            format = format,
            path = file.absolutePath,
            uriString = existing?.uriString.orEmpty(),
            sizeBytes = file.length(),
            lastModifiedMillis = file.lastModified(),
            addedMillis = existing?.addedMillis ?: System.currentTimeMillis(),
            lastOpenedMillis = existing?.lastOpenedMillis ?: 0L,
            pageCount = pageCount,
            coverPath = coverPath,
            isFavorite = existing?.isFavorite ?: false,
            shelfIds = existing?.shelfIds ?: emptyList(),
            tags = existing?.tags ?: emptyList()
        )
    }

    private data class OpfMeta(
        val title: String = "",
        val author: String = "",
        val description: String = "",
        val language: String = "",
        val publisher: String = "",
        val coverHref: String = "",
        val spineCount: Int = 0
    )

    private fun parseContainerOpfPath(stream: InputStream): String? {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("rootfile")) {
                return parser.getAttributeValue(null, "full-path")
            }
            event = parser.next()
        }
        return null
    }

    private fun parseOpfMetadata(stream: InputStream): OpfMeta {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(stream, "UTF-8")
        var title = ""
        var author = ""
        var description = ""
        var language = ""
        var publisher = ""
        var coverId = ""
        val manifest = HashMap<String, String>()
        var coverHref = ""
        var spineCount = 0
        var curTag = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.substringAfter(':')
                    curTag = name
                    when (name) {
                        "meta" -> {
                            if (parser.getAttributeValue(null, "name") == "cover") {
                                coverId = parser.getAttributeValue(null, "content").orEmpty()
                            }
                        }
                        "item" -> {
                            val itemId = parser.getAttributeValue(null, "id").orEmpty()
                            val href = parser.getAttributeValue(null, "href").orEmpty()
                            val props = parser.getAttributeValue(null, "properties").orEmpty()
                            if (itemId.isNotBlank() && href.isNotBlank()) {
                                manifest[itemId] = href
                                if (props.contains("cover-image")) coverHref = href
                            }
                        }
                        "itemref" -> spineCount++
                    }
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text.trim()
                    if (txt.isNotEmpty()) {
                        when (curTag) {
                            "title" -> if (title.isBlank()) title = txt
                            "creator" -> if (author.isBlank()) author = txt
                            "description" -> if (description.isBlank()) description = txt
                            "language" -> if (language.isBlank()) language = txt
                            "publisher" -> if (publisher.isBlank()) publisher = txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> curTag = ""
            }
            event = parser.next()
        }
        if (coverHref.isBlank() && coverId.isNotBlank()) {
            coverHref = manifest[coverId].orEmpty()
        }
        return OpfMeta(title, author, description.take(600), language, publisher, coverHref, spineCount)
    }

    private fun readBooksFromDisk(): List<BookRecord> = runCatching {
        if (!libraryFile.exists()) return emptyList()
        parseBooksJson(libraryFile.readText())
    }.getOrDefault(emptyList())

    private fun writeBooksToDisk(list: List<BookRecord>) {
        val tmp = File(storageDir, "library.json.tmp")
        tmp.writeText(booksToJson(list).toString())
        tmp.renameTo(libraryFile)
    }

    private fun readShelvesFromDisk(): List<BookShelf> = runCatching {
        if (!shelvesFile.exists()) return emptyList()
        parseShelvesJson(shelvesFile.readText())
    }.getOrDefault(emptyList())

    private fun writeShelvesToDisk(list: List<BookShelf>) {
        val tmp = File(storageDir, "shelves.json.tmp")
        tmp.writeText(shelvesToJson(list).toString())
        tmp.renameTo(shelvesFile)
    }

    companion object {
        fun stableBookId(pathOrUri: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(pathOrUri.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
        }

        fun booksToJson(list: List<BookRecord>): JSONArray {
            val arr = JSONArray()
            list.forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("author", b.author)
                    put("description", b.description)
                    put("language", b.language)
                    put("publisher", b.publisher)
                    put("format", b.format.name)
                    put("path", b.path)
                    put("uriString", b.uriString)
                    put("sizeBytes", b.sizeBytes)
                    put("lastModifiedMillis", b.lastModifiedMillis)
                    put("addedMillis", b.addedMillis)
                    put("lastOpenedMillis", b.lastOpenedMillis)
                    put("pageCount", b.pageCount)
                    put("coverPath", b.coverPath)
                    put("isFavorite", b.isFavorite)
                    put("shelfIds", JSONArray(b.shelfIds))
                    put("tags", JSONArray(b.tags))
                })
            }
            return arr
        }

        fun parseBooksJson(json: String): List<BookRecord> {
            val arr = JSONArray(json)
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val shelves = mutableListOf<String>()
                    o.optJSONArray("shelfIds")?.let { sa ->
                        for (j in 0 until sa.length()) sa.optString(j).takeIf { it.isNotBlank() }?.let(shelves::add)
                    }
                    val tags = mutableListOf<String>()
                    o.optJSONArray("tags")?.let { ta ->
                        for (j in 0 until ta.length()) ta.optString(j).takeIf { it.isNotBlank() }?.let(tags::add)
                    }
                    add(BookRecord(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        author = o.optString("author", "Unknown Author"),
                        description = o.optString("description"),
                        language = o.optString("language"),
                        publisher = o.optString("publisher"),
                        format = runCatching { BookFormat.valueOf(o.optString("format")) }.getOrDefault(BookFormat.TXT),
                        path = o.optString("path"),
                        uriString = o.optString("uriString"),
                        sizeBytes = o.optLong("sizeBytes"),
                        lastModifiedMillis = o.optLong("lastModifiedMillis"),
                        addedMillis = o.optLong("addedMillis"),
                        lastOpenedMillis = o.optLong("lastOpenedMillis"),
                        pageCount = o.optInt("pageCount"),
                        coverPath = o.optString("coverPath"),
                        isFavorite = o.optBoolean("isFavorite"),
                        shelfIds = shelves,
                        tags = tags
                    ))
                }
            }
        }

        fun shelvesToJson(list: List<BookShelf>): JSONArray {
            val arr = JSONArray()
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("createdMillis", s.createdMillis)
                })
            }
            return arr
        }

        fun parseShelvesJson(json: String): List<BookShelf> {
            val arr = JSONArray(json)
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(BookShelf(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        createdMillis = o.optLong("createdMillis")
                    ))
                }
            }
        }
    }
}
