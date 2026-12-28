package com.example.data.ebook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Html
import android.util.LruCache
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Unified session interface implemented separately by:
 * - EpubDocumentEngine (dedicated EPUB OPF/NCX/NAV/XHTML engine with custom CSS & formatting override)
 * - PdfDocumentEngine (dedicated Android PdfRenderer engine with rotation, cropping, and LRU cache)
 * - OtherFormatsEngine (FB2, CBZ, MOBI/AZW, Markdown, HTML, TXT)
 */
interface BookDocumentSession : Closeable {
    val format: BookFormat
    val title: String
    val author: String
    val toc: List<TocEntry>
    val chapterCount: Int
    val isVisualPageBased: Boolean get() = false

    suspend fun loadChapter(index: Int): BookChapter
    suspend fun loadImageResource(resourcePath: String): Bitmap? = null
    suspend fun renderVisualPage(
        pageIndex: Int,
        targetWidthPx: Int,
        rotationDegrees: Int = 0,
        cropMarginPercent: Float = 0f
    ): Bitmap? = null
    suspend fun searchText(query: String, maxHits: Int = 40): List<DocumentSearchHit> = emptyList()
}

data class DocumentSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val snippet: String
)

/**
 * Dedicated EPUB Document Engine (separate from PDF and other formats).
 */
class EpubDocumentEngine(private val file: File) : BookDocumentSession {

    override val format: BookFormat = BookFormat.EPUB
    private var zip: ZipFile? = null
    private var baseDir: String = ""
    private var spineItems: List<SpineItem> = emptyList()
    private val chapterCache = object : LruCache<Int, BookChapter>(16) {}

    override var title: String = file.nameWithoutExtension
        private set
    override var author: String = "Unknown Author"
        private set
    override var toc: List<TocEntry> = emptyList()
        private set
    override val chapterCount: Int get() = spineItems.size

    private data class SpineItem(val id: String, val href: String, val title: String)

    suspend fun open() = withContext(Dispatchers.IO) {
        val zf = ZipFile(file)
        zip = zf
        val containerEntry = zf.getEntry("META-INF/container.xml")
            ?: throw IllegalStateException("Invalid EPUB: missing container.xml")
        val opfPath = zf.getInputStream(containerEntry).use { parseRootFilePath(it) }
            ?: throw IllegalStateException("Invalid EPUB: missing OPF rootfile")
        baseDir = opfPath.substringBeforeLast('/', "")
        val opfEntry = zf.getEntry(opfPath)
            ?: throw IllegalStateException("Invalid EPUB: missing OPF file")

        val manifest = LinkedHashMap<String, ManifestItem>()
        val spineRefs = mutableListOf<String>()
        var ncxId = ""
        var navHref = ""

        zf.getInputStream(opfEntry).use { stream ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")
            var event = parser.eventType
            var curTag = ""
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        curTag = parser.name.substringAfter(':')
                        when (curTag) {
                            "item" -> {
                                val id = parser.getAttributeValue(null, "id").orEmpty()
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                val media = parser.getAttributeValue(null, "media-type").orEmpty()
                                val props = parser.getAttributeValue(null, "properties").orEmpty()
                                if (id.isNotBlank() && href.isNotBlank()) {
                                    manifest[id] = ManifestItem(id, href, media, props)
                                    if (props.contains("nav")) navHref = href
                                }
                            }
                            "spine" -> ncxId = parser.getAttributeValue(null, "toc").orEmpty()
                            "itemref" -> parser.getAttributeValue(null, "idref")?.let(spineRefs::add)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val txt = parser.text.trim()
                        if (txt.isNotEmpty()) {
                            if (curTag == "title" && title == file.nameWithoutExtension) title = txt
                            if (curTag == "creator" && author == "Unknown Author") author = txt
                        }
                    }
                    XmlPullParser.END_TAG -> curTag = ""
                }
                event = parser.next()
            }
        }

        val hrefTitleMap = HashMap<String, String>()
        if (navHref.isNotBlank()) {
            resolveEntry(navHref)?.let { entry ->
                zf.getInputStream(entry).use { parseNavToc(it, hrefTitleMap) }
            }
        }
        if (hrefTitleMap.isEmpty() && ncxId.isNotBlank()) {
            manifest[ncxId]?.href?.let { ncxHref ->
                resolveEntry(ncxHref)?.let { entry ->
                    zf.getInputStream(entry).use { parseNcxToc(it, hrefTitleMap) }
                }
            }
        }

        spineItems = spineRefs.mapIndexedNotNull { idx, idRef ->
            val item = manifest[idRef] ?: return@mapIndexedNotNull null
            val cleanHref = item.href.substringBefore('#')
            val label = hrefTitleMap.entries.firstOrNull { (k, _) ->
                cleanHref.endsWith(k, ignoreCase = true) || k.endsWith(cleanHref, ignoreCase = true)
            }?.value ?: "Section ${idx + 1}"
            SpineItem(item.id, cleanHref, label)
        }

        toc = spineItems.mapIndexed { idx, s ->
            TocEntry(title = s.title, chapterIndex = idx, pageIndex = 0, level = 0)
        }
    }

    override suspend fun loadChapter(index: Int): BookChapter = withContext(Dispatchers.IO) {
        chapterCache.get(index)?.let { return@withContext it }
        val item = spineItems.getOrNull(index) ?: return@withContext BookChapter(index, "empty", "Empty", emptyList(), "")
        val entry = resolveEntry(item.href)
            ?: return@withContext BookChapter(index, item.id, item.title, listOf(BookParagraph("Unable to open section.")), "Unable to open section.")
        val rawHtml = zip?.getInputStream(entry)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val chapterBase = item.href.substringBeforeLast('/', "")
        val paragraphs = parseXhtmlToParagraphs(rawHtml, chapterBase)
        val effectiveTitle = paragraphs.firstOrNull { it.isHeading }?.text?.take(80) ?: item.title
        val plain = paragraphs.mapNotNull { it.text.takeIf(String::isNotBlank) }.joinToString("\n\n")
        val chapter = BookChapter(
            index = index,
            id = item.id,
            title = effectiveTitle,
            paragraphs = paragraphs,
            plainText = plain
        )
        chapterCache.put(index, chapter)
        chapter
    }

    override suspend fun loadImageResource(resourcePath: String): Bitmap? = withContext(Dispatchers.IO) {
        val entry = resolveEntry(resourcePath) ?: return@withContext null
        if (entry.size > 10_000_000L) return@withContext null
        runCatching {
            zip?.getInputStream(entry)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    override suspend fun searchText(query: String, maxHits: Int): List<DocumentSearchHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val hits = mutableListOf<DocumentSearchHit>()
        val lower = query.lowercase(Locale.ROOT)
        for (idx in spineItems.indices) {
            if (hits.size >= maxHits) break
            val ch = loadChapter(idx)
            val pos = ch.plainText.lowercase(Locale.ROOT).indexOf(lower)
            if (pos >= 0) {
                val start = (pos - 40).coerceAtLeast(0)
                val end = (pos + query.length + 60).coerceAtMost(ch.plainText.length)
                hits.add(DocumentSearchHit(idx, ch.title, ch.plainText.substring(start, end).replace('\n', ' ')))
            }
        }
        hits
    }

    override fun close() {
        runCatching { zip?.close() }
        zip = null
        chapterCache.evictAll()
    }

    private fun resolveEntry(relativePath: String): java.util.zip.ZipEntry? {
        val zf = zip ?: return null
        val decoded = runCatching { java.net.URLDecoder.decode(relativePath.substringBefore('#'), "UTF-8") }
            .getOrDefault(relativePath.substringBefore('#'))
        val normalized = normalizeZipPath(if (baseDir.isBlank()) decoded else "$baseDir/$decoded")
        return zf.getEntry(normalized)
            ?: zf.getEntry(normalizeZipPath(decoded))
            ?: zf.entries().asSequence().firstOrNull { it.name.endsWith(decoded.substringAfterLast('/'), ignoreCase = true) }
    }

    private fun normalizeZipPath(path: String): String {
        val parts = ArrayDeque<String>()
        path.replace('\\', '/').split('/').forEach { seg ->
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(seg)
            }
        }
        return parts.joinToString("/")
    }

    private data class ManifestItem(val id: String, val href: String, val mediaType: String, val properties: String)

    private fun parseRootFilePath(stream: InputStream): String? {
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

    private fun parseNcxToc(stream: InputStream, out: MutableMap<String, String>) {
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")
            var currentLabel = ""
            var curTag = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        curTag = parser.name.substringAfter(':')
                        if (curTag == "content") {
                            val src = parser.getAttributeValue(null, "src")?.substringBefore('#').orEmpty()
                            if (src.isNotBlank() && currentLabel.isNotBlank()) out.putIfAbsent(src, currentLabel)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (curTag == "text") {
                            val txt = parser.text.trim()
                            if (txt.isNotEmpty()) currentLabel = txt
                        }
                    }
                    XmlPullParser.END_TAG -> curTag = ""
                }
                event = parser.next()
            }
        }
    }

    private fun parseNavToc(stream: InputStream, out: MutableMap<String, String>) {
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")
            var inNav = false
            var curHref = ""
            val labelBuf = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "nav") inNav = true
                        if (inNav && tag == "a") {
                            curHref = parser.getAttributeValue(null, "href")?.substringBefore('#').orEmpty()
                            labelBuf.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> if (inNav && curHref.isNotBlank()) labelBuf.append(parser.text)
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (inNav && tag == "a" && curHref.isNotBlank()) {
                            val label = labelBuf.toString().trim()
                            if (label.isNotEmpty()) out.putIfAbsent(curHref, label)
                            curHref = ""
                        }
                        if (tag == "nav") inNav = false
                    }
                }
                event = parser.next()
            }
        }
    }

    private fun parseXhtmlToParagraphs(html: String, chapterBase: String): List<BookParagraph> {
        val result = mutableListOf<BookParagraph>()
        val body = Regex("(?is)<body[^>]*>(.*?)</body>").find(html)?.groupValues?.get(1) ?: html
        val cleaned = body
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")

        val blockRegex = Regex("(?is)<(h[1-6]|p|blockquote|pre|li|div)[^>]*>(.*?)</\\1>|<img[^>]+src=[\"']([^\"']+)[\"'][^>]*>")
        val matches = blockRegex.findAll(cleaned).toList()
        if (matches.isEmpty()) {
            val plain = stripHtml(cleaned)
            plain.split(Regex("\\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                result.add(BookParagraph(it))
            }
            return result
        }

        matches.forEach { m ->
            val imgSrc = m.groupValues.getOrNull(3).orEmpty()
            if (imgSrc.isNotBlank()) {
                val resolved = if (chapterBase.isBlank()) imgSrc else "$chapterBase/$imgSrc"
                result.add(BookParagraph(text = "", imagePath = resolved))
            } else {
                val tag = m.groupValues[1].lowercase(Locale.ROOT)
                val inner = m.groupValues[2]
                Regex("(?i)<img[^>]+src=[\"']([^\"']+)[\"'][^>]*>").findAll(inner).forEach { im ->
                    val src = im.groupValues[1]
                    val resolved = if (chapterBase.isBlank()) src else "$chapterBase/$src"
                    result.add(BookParagraph(text = "", imagePath = resolved))
                }
                val isBold = Regex("(?is)<(strong|b)[^>]*>").containsMatchIn(inner) && stripHtml(inner).length < 180
                val isItalic = Regex("(?is)<(em|i)[^>]*>").containsMatchIn(inner) && stripHtml(inner).length < 220
                val text = stripHtml(inner).trim()
                if (text.isNotEmpty()) {
                    when {
                        tag.startsWith("h") -> result.add(
                            BookParagraph(
                                text = text,
                                isHeading = true,
                                headingLevel = tag.drop(1).toIntOrNull() ?: 2
                            )
                        )
                        tag == "blockquote" -> result.add(BookParagraph(text = text, isQuote = true, isItalic = true))
                        tag == "pre" -> result.add(BookParagraph(text = text, isCode = true))
                        tag == "li" -> result.add(BookParagraph(text = "• $text", isBold = isBold, isItalic = isItalic))
                        else -> result.add(BookParagraph(text = text, isBold = isBold, isItalic = isItalic))
                    }
                }
            }
        }
        return if (result.isEmpty()) listOf(BookParagraph(stripHtml(cleaned).trim())) else result
    }

    private fun stripHtml(input: String): String {
        return Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('\u00A0', ' ')
            .replace(Regex("[ \\t\\r]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}

/**
 * Dedicated PDF Document Engine (separate from EPUB and other formats).
 * Supports page rendering, rotation (0/90/180/270), margin cropping, and bounded LRU bitmap cache.
 */
class PdfDocumentEngine(private val file: File) : BookDocumentSession {

    override val format: BookFormat = BookFormat.PDF
    override val isVisualPageBased: Boolean = true
    override val title: String = file.nameWithoutExtension
    override val author: String = "PDF Document"

    private var fd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private val renderMutex = Mutex()
    private val pageCache = object : LruCache<String, Bitmap>(6) {}

    override var chapterCount: Int = 0
        private set
    override var toc: List<TocEntry> = emptyList()
        private set

    suspend fun open() = withContext(Dispatchers.IO) {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val r = PdfRenderer(pfd)
        fd = pfd
        renderer = r
        chapterCount = r.pageCount.coerceAtLeast(0)
        toc = (0 until chapterCount).map { idx ->
            TocEntry(title = "Page ${idx + 1}", chapterIndex = idx, pageIndex = 0)
        }
    }

    override suspend fun loadChapter(index: Int): BookChapter =
        BookChapter(index = index, id = "pdf_$index", title = "Page ${index + 1}", paragraphs = emptyList(), plainText = "")

    override suspend fun renderVisualPage(
        pageIndex: Int,
        targetWidthPx: Int,
        rotationDegrees: Int,
        cropMarginPercent: Float
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(320, 2200)
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val cropInt = (cropMarginPercent.coerceIn(0f, 0.2f) * 100).toInt()
        val key = "${pageIndex}_${safeWidth}_${normRot}_$cropInt"
        pageCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
        renderMutex.withLock {
            val r = renderer ?: return@withLock null
            if (pageIndex !in 0 until r.pageCount) return@withLock null
            val page = r.openPage(pageIndex)
            try {
                val scale = safeWidth.toFloat() / page.width.coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceIn(320, 3200)
                val raw = Bitmap.createBitmap(safeWidth, height, Bitmap.Config.ARGB_8888)
                raw.eraseColor(Color.WHITE)
                page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val cropped = if (cropInt > 0) {
                    val dx = (raw.width * (cropInt / 100f)).toInt().coerceIn(0, raw.width / 4)
                    val dy = (raw.height * (cropInt / 100f)).toInt().coerceIn(0, raw.height / 4)
                    val cw = (raw.width - dx * 2).coerceAtLeast(100)
                    val ch = (raw.height - dy * 2).coerceAtLeast(100)
                    Bitmap.createBitmap(raw, dx, dy, cw, ch).also { if (it !== raw) raw.recycle() }
                } else raw

                val finalBmp = if (normRot != 0) {
                    val m = Matrix().apply { postRotate(normRot.toFloat()) }
                    Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
                        .also { if (it !== cropped) cropped.recycle() }
                } else cropped

                pageCache.put(key, finalBmp)
                finalBmp
            } finally {
                page.close()
            }
        }
    }

    override fun close() {
        pageCache.evictAll()
        runCatching { renderer?.close() }
        runCatching { fd?.close() }
        renderer = null
        fd = null
    }
}

/**
 * Other Format Renderers Engine (FB2, CBZ comic archive, MOBI/AZW, Markdown, HTML, TXT).
 */
class OtherFormatsEngine(
    private val file: File,
    override val format: BookFormat
) : BookDocumentSession {

    private var cbzZip: ZipFile? = null
    private var cbzEntries: List<String> = emptyList()
    private val cbzCache = object : LruCache<Int, Bitmap>(5) {}
    private var chapters: List<BookChapter> = emptyList()

    override var title: String = file.nameWithoutExtension
        private set
    override var author: String = "Unknown Author"
        private set
    override var toc: List<TocEntry> = emptyList()
        private set
    override val isVisualPageBased: Boolean get() = format == BookFormat.CBZ
    override val chapterCount: Int get() = if (format == BookFormat.CBZ) cbzEntries.size else chapters.size

    suspend fun open() = withContext(Dispatchers.IO) {
        when (format) {
            BookFormat.CBZ -> {
                val zf = ZipFile(file)
                cbzZip = zf
                cbzEntries = zf.entries().asSequence()
                    .filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "webp", "bmp") }
                    .map { it.name }
                    .sorted()
                    .toList()
                toc = cbzEntries.mapIndexed { idx, name ->
                    TocEntry("Page ${idx + 1} — ${name.substringAfterLast('/')}", idx)
                }
            }
            BookFormat.FB2 -> chapters = parseFb2(file)
            BookFormat.HTML -> chapters = parseSimpleHtml(file)
            BookFormat.MARKDOWN -> chapters = parseMarkdown(file)
            BookFormat.MOBI -> chapters = parseMobiFallback(file)
            else -> chapters = parsePlainText(file)
        }
        if (format != BookFormat.CBZ) {
            toc = chapters.mapIndexed { idx, ch -> TocEntry(ch.title, idx) }
        }
    }

    override suspend fun loadChapter(index: Int): BookChapter =
        chapters.getOrNull(index) ?: BookChapter(index, "empty", "Page ${index + 1}", emptyList(), "")

    override suspend fun renderVisualPage(
        pageIndex: Int,
        targetWidthPx: Int,
        rotationDegrees: Int,
        cropMarginPercent: Float
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (format != BookFormat.CBZ) return@withContext null
        cbzCache.get(pageIndex)?.let { if (!it.isRecycled) return@withContext it }
        val entryName = cbzEntries.getOrNull(pageIndex) ?: return@withContext null
        val entry = cbzZip?.getEntry(entryName) ?: return@withContext null
        val bmp = runCatching {
            cbzZip?.getInputStream(entry)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
        if (bmp != null) cbzCache.put(pageIndex, bmp)
        bmp
    }

    override suspend fun searchText(query: String, maxHits: Int): List<DocumentSearchHit> = withContext(Dispatchers.IO) {
        if (query.isBlank() || format == BookFormat.CBZ) return@withContext emptyList()
        val lower = query.lowercase(Locale.ROOT)
        val hits = mutableListOf<DocumentSearchHit>()
        chapters.forEachIndexed { idx, ch ->
            if (hits.size >= maxHits) return@forEachIndexed
            val pos = ch.plainText.lowercase(Locale.ROOT).indexOf(lower)
            if (pos >= 0) {
                val start = (pos - 40).coerceAtLeast(0)
                val end = (pos + query.length + 60).coerceAtMost(ch.plainText.length)
                hits.add(DocumentSearchHit(idx, ch.title, ch.plainText.substring(start, end).replace('\n', ' ')))
            }
        }
        hits
    }

    override fun close() {
        cbzCache.evictAll()
        runCatching { cbzZip?.close() }
        cbzZip = null
    }

    private fun parseFb2(file: File): List<BookChapter> {
        val out = mutableListOf<BookChapter>()
        runCatching {
            file.inputStream().use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                var inBody = false
                var inSection = false
                var inTitle = false
                var curSectionTitle = ""
                val curParagraphs = mutableListOf<BookParagraph>()
                val buf = StringBuilder()
                var tag = ""
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            tag = parser.name
                            when (tag) {
                                "body" -> inBody = true
                                "section" -> if (inBody) {
                                    inSection = true
                                    curSectionTitle = ""
                                    curParagraphs.clear()
                                }
                                "title" -> inTitle = true
                                "p", "v", "subtitle" -> buf.setLength(0)
                            }
                        }
                        XmlPullParser.TEXT -> {
                            val txt = parser.text
                            if (!inBody && tag == "book-title") title = txt.trim()
                            if (inBody && (tag == "p" || tag == "v" || tag == "subtitle")) buf.append(txt)
                        }
                        XmlPullParser.END_TAG -> {
                            val endTag = parser.name
                            if (inBody && (endTag == "p" || endTag == "subtitle")) {
                                val text = buf.toString().trim()
                                if (text.isNotEmpty()) {
                                    if (inTitle) {
                                        if (curSectionTitle.isBlank()) curSectionTitle = text
                                        curParagraphs.add(BookParagraph(text, isHeading = true, headingLevel = 2))
                                    } else curParagraphs.add(BookParagraph(text))
                                }
                                buf.setLength(0)
                            }
                            if (endTag == "title") inTitle = false
                            if (endTag == "section" && inSection) {
                                if (curParagraphs.isNotEmpty()) {
                                    val idx = out.size
                                    out.add(BookChapter(idx, "fb2_$idx", curSectionTitle.ifBlank { "Chapter ${idx + 1}" }, curParagraphs.toList(), curParagraphs.joinToString("\n\n") { it.text }))
                                }
                                inSection = false
                            }
                            if (endTag == "body") inBody = false
                            tag = ""
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return if (out.isEmpty()) parsePlainText(file) else out
    }

    private fun parseMarkdown(file: File): List<BookChapter> {
        val text = file.readText(Charsets.UTF_8)
        val chaptersOut = mutableListOf<BookChapter>()
        var curTitle = file.nameWithoutExtension
        val curParas = mutableListOf<BookParagraph>()
        val paraBuf = StringBuilder()

        fun flushPara() {
            val t = paraBuf.toString().trim()
            if (t.isNotEmpty()) curParas.add(BookParagraph(t))
            paraBuf.setLength(0)
        }

        fun flushChapter() {
            flushPara()
            if (curParas.isNotEmpty()) {
                val idx = chaptersOut.size
                chaptersOut.add(BookChapter(idx, "md_$idx", curTitle, curParas.toList(), curParas.joinToString("\n\n") { it.text }))
                curParas.clear()
            }
        }

        text.lines().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("# ") -> {
                    flushChapter()
                    curTitle = trimmed.removePrefix("# ").trim()
                    curParas.add(BookParagraph(curTitle, isHeading = true, headingLevel = 1))
                }
                trimmed.startsWith("## ") -> {
                    flushPara()
                    curParas.add(BookParagraph(trimmed.removePrefix("## ").trim(), isHeading = true, headingLevel = 2))
                }
                trimmed.startsWith("### ") -> {
                    flushPara()
                    curParas.add(BookParagraph(trimmed.removePrefix("### ").trim(), isHeading = true, headingLevel = 3))
                }
                trimmed.startsWith("> ") -> {
                    flushPara()
                    curParas.add(BookParagraph(trimmed.removePrefix("> ").trim(), isQuote = true, isItalic = true))
                }
                trimmed.isEmpty() -> flushPara()
                else -> {
                    if (paraBuf.isNotEmpty()) paraBuf.append(' ')
                    paraBuf.append(trimmed)
                }
            }
        }
        flushChapter()
        return chaptersOut.ifEmpty { listOf(BookChapter(0, "md_0", title, listOf(BookParagraph(text)), text)) }
    }

    private fun parseSimpleHtml(file: File): List<BookChapter> {
        val raw = file.readText(Charsets.UTF_8)
        val cleaned = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
        return chunkPlainText(cleaned, file.nameWithoutExtension)
    }

    private fun parsePlainText(file: File): List<BookChapter> {
        val raw = file.readText(Charsets.UTF_8)
        return chunkPlainText(raw, file.nameWithoutExtension)
    }

    private fun parseMobiFallback(file: File): List<BookChapter> {
        val bytes = file.readBytes().take(2_500_000).toByteArray()
        val raw = String(bytes, Charsets.ISO_8859_1)
        val readable = Regex("[\\p{Print}\\n\\t]{20,}").findAll(raw)
            .map { it.value.trim() }
            .filter { it.count { c -> c.isLetterOrDigit() } > it.length * 0.45 }
            .joinToString("\n\n")
        val cleaned = if (readable.isBlank()) {
            "This MOBI/AZW file appears encrypted or uses a binary PalmDOC compression variant. Convert it to EPUB or PDF for full rich rendering."
        } else {
            Html.fromHtml(readable, Html.FROM_HTML_MODE_LEGACY).toString()
        }
        return chunkPlainText(cleaned, file.nameWithoutExtension)
    }

    private fun chunkPlainText(text: String, baseTitle: String): List<BookChapter> {
        val paragraphs = text.replace("\r\n", "\n")
            .split(Regex("\\n{2,}"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { BookParagraph(it) }
        if (paragraphs.isEmpty()) {
            return listOf(BookChapter(0, "ch_0", baseTitle, listOf(BookParagraph("(Empty document)")), ""))
        }
        val chunks = mutableListOf<BookChapter>()
        var current = mutableListOf<BookParagraph>()
        var chars = 0
        paragraphs.forEach { p ->
            current.add(p)
            chars += p.text.length
            if (chars >= 12_000) {
                val idx = chunks.size
                chunks.add(BookChapter(idx, "ch_$idx", if (idx == 0) baseTitle else "Part ${idx + 1}", current.toList(), current.joinToString("\n\n") { it.text }))
                current = mutableListOf()
                chars = 0
            }
        }
        if (current.isNotEmpty()) {
            val idx = chunks.size
            chunks.add(BookChapter(idx, "ch_$idx", if (idx == 0) baseTitle else "Part ${idx + 1}", current.toList(), current.joinToString("\n\n") { it.text }))
        }
        return chunks
    }
}

object DocumentEngineRegistry {
    suspend fun openSession(context: Context, file: File, format: BookFormat): BookDocumentSession {
        return when (format) {
            BookFormat.EPUB -> EpubDocumentEngine(file).also { it.open() }
            BookFormat.PDF -> PdfDocumentEngine(file).also { it.open() }
            else -> OtherFormatsEngine(file, format).also { it.open() }
        }
    }
}
