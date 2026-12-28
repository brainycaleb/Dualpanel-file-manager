package com.example.data.ebook

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AnnotationSearchResult(
    val highlights: List<BookHighlight>,
    val bookmarks: List<BookBookmark>,
    val notes: List<BookNote>
)

/**
 * Annotation Engine:
 * - Multi-color & custom-hex highlights (add, edit, delete)
 * - Multiple bookmarks with descriptions & auto-bookmark on exit
 * - Personal / margin notes (add, edit, delete)
 * - Full-text search across annotations
 * - Export to Markdown, plain TXT, and HTML (highlights only, notes only, or everything)
 */
class AnnotationEngine(context: Context) {

    private val storageDir: File = File(context.filesDir, "ebook_engine").apply { mkdirs() }
    private val annotationsFile: File = File(storageDir, "annotations.json")

    private val _highlights = MutableStateFlow<List<BookHighlight>>(emptyList())
    val highlights: StateFlow<List<BookHighlight>> = _highlights.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<BookBookmark>>(emptyList())
    val bookmarks: StateFlow<List<BookBookmark>> = _bookmarks.asStateFlow()

    private val _notes = MutableStateFlow<List<BookNote>>(emptyList())
    val notes: StateFlow<List<BookNote>> = _notes.asStateFlow()

    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        runCatching {
            if (annotationsFile.exists()) {
                val root = JSONObject(annotationsFile.readText())
                _highlights.value = parseHighlights(root.optJSONArray("highlights"))
                _bookmarks.value = parseBookmarks(root.optJSONArray("bookmarks"))
                _notes.value = parseNotes(root.optJSONArray("notes"))
            }
        }
        loaded = true
    }

    suspend fun addHighlight(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        excerpt: String,
        color: HighlightColor,
        customColorHex: Long? = null,
        note: String = ""
    ): BookHighlight = withContext(Dispatchers.IO) {
        ensureLoaded()
        val item = BookHighlight(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            excerpt = excerpt.trim(),
            color = color,
            customColorHex = customColorHex,
            note = note.trim()
        )
        _highlights.value = listOf(item) + _highlights.value
        persist()
        item
    }

    suspend fun updateHighlight(
        id: String,
        excerpt: String? = null,
        color: HighlightColor? = null,
        customColorHex: Long? = null,
        note: String? = null
    ) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val now = System.currentTimeMillis()
        _highlights.value = _highlights.value.map { h ->
            if (h.id != id) h
            else h.copy(
                excerpt = excerpt?.trim() ?: h.excerpt,
                color = color ?: h.color,
                customColorHex = customColorHex ?: h.customColorHex,
                note = note?.trim() ?: h.note,
                updatedMillis = now
            )
        }
        persist()
    }

    suspend fun deleteHighlight(id: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        _highlights.value = _highlights.value.filterNot { it.id == id }
        persist()
    }

    suspend fun addBookmark(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        globalPage: Int,
        label: String,
        description: String = "",
        snippet: String = "",
        isAutoBookmark: Boolean = false
    ): BookBookmark = withContext(Dispatchers.IO) {
        ensureLoaded()
        val item = BookBookmark(
            bookId = bookId,
            label = label.ifBlank { "Page ${globalPage + 1}" },
            description = description.trim(),
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            globalPage = globalPage,
            snippet = snippet.take(180),
            isAutoBookmark = isAutoBookmark
        )
        val base = if (isAutoBookmark) _bookmarks.value.filterNot { it.bookId == bookId && it.isAutoBookmark } else _bookmarks.value
        _bookmarks.value = listOf(item) + base
        persist()
        item
    }

    suspend fun saveAutoBookmark(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        globalPage: Int,
        chapterTitle: String,
        snippet: String
    ) {
        addBookmark(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            globalPage = globalPage,
            label = "Last Position • ${chapterTitle.ifBlank { "Page ${globalPage + 1}" }.take(36)}",
            description = "Saved automatically on exit",
            snippet = snippet,
            isAutoBookmark = true
        )
    }

    suspend fun toggleBookmark(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        globalPage: Int,
        label: String,
        snippet: String,
        description: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        ensureLoaded()
        val existing = _bookmarks.value.firstOrNull {
            !it.isAutoBookmark && it.bookId == bookId && it.chapterIndex == chapterIndex && it.pageIndex == pageIndex
        }
        val added: Boolean
        if (existing != null) {
            _bookmarks.value = _bookmarks.value.filterNot { it.id == existing.id }
            added = false
        } else {
            val item = BookBookmark(
                bookId = bookId,
                label = label.ifBlank { "Page ${globalPage + 1}" },
                description = description.trim(),
                chapterIndex = chapterIndex,
                pageIndex = pageIndex,
                globalPage = globalPage,
                snippet = snippet.take(180)
            )
            _bookmarks.value = listOf(item) + _bookmarks.value
            added = true
        }
        persist()
        added
    }

    suspend fun updateBookmark(id: String, label: String, description: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        _bookmarks.value = _bookmarks.value.map {
            if (it.id == id) it.copy(label = label.trim().ifBlank { it.label }, description = description.trim()) else it
        }
        persist()
    }

    suspend fun deleteBookmark(id: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        _bookmarks.value = _bookmarks.value.filterNot { it.id == id }
        persist()
    }

    suspend fun addNote(
        bookId: String,
        chapterIndex: Int,
        pageIndex: Int,
        excerpt: String,
        noteText: String
    ): BookNote = withContext(Dispatchers.IO) {
        ensureLoaded()
        val item = BookNote(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            excerpt = excerpt.trim(),
            noteText = noteText.trim()
        )
        _notes.value = listOf(item) + _notes.value
        persist()
        item
    }

    suspend fun updateNote(id: String, noteText: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        _notes.value = _notes.value.map {
            if (it.id == id) it.copy(noteText = noteText.trim(), updatedMillis = System.currentTimeMillis()) else it
        }
        persist()
    }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) {
        ensureLoaded()
        _notes.value = _notes.value.filterNot { it.id == id }
        persist()
    }

    fun searchAll(query: String, bookId: String? = null): AnnotationSearchResult {
        val q = query.trim().lowercase(Locale.ROOT)
        val hs = _highlights.value.filter { (bookId == null || it.bookId == bookId) && (q.isEmpty() || it.excerpt.lowercase().contains(q) || it.note.lowercase().contains(q)) }
        val bs = _bookmarks.value.filter { (bookId == null || it.bookId == bookId) && (q.isEmpty() || it.label.lowercase().contains(q) || it.description.lowercase().contains(q) || it.snippet.lowercase().contains(q)) }
        val ns = _notes.value.filter { (bookId == null || it.bookId == bookId) && (q.isEmpty() || it.noteText.lowercase().contains(q) || it.excerpt.lowercase().contains(q)) }
        return AnnotationSearchResult(hs, bs, ns)
    }

    fun exportAnnotations(
        bookTitle: String,
        bookId: String?,
        format: AnnotationExportFormat,
        includeHighlights: Boolean = true,
        includeNotes: Boolean = true,
        includeBookmarks: Boolean = true
    ): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val bHighlights = if (includeHighlights) _highlights.value.filter { bookId == null || it.bookId == bookId } else emptyList()
        val bBookmarks = if (includeBookmarks) _bookmarks.value.filter { bookId == null || it.bookId == bookId } else emptyList()
        val bNotes = if (includeNotes) _notes.value.filter { bookId == null || it.bookId == bookId } else emptyList()

        return when (format) {
            AnnotationExportFormat.MARKDOWN -> buildString {
                appendLine("# Annotations — $bookTitle")
                appendLine()
                if (bBookmarks.isNotEmpty()) {
                    appendLine("## Bookmarks")
                    bBookmarks.forEach {
                        val desc = if (it.description.isNotBlank()) " — ${it.description}" else ""
                        appendLine("- **${it.label}**$desc (Ch. ${it.chapterIndex + 1}, p. ${it.globalPage + 1}) • ${df.format(Date(it.createdMillis))}")
                    }
                    appendLine()
                }
                if (bHighlights.isNotEmpty()) {
                    appendLine("## Highlights")
                    bHighlights.forEach {
                        appendLine("> ${it.excerpt}")
                        if (it.note.isNotBlank()) appendLine("> *Note:* ${it.note}")
                        appendLine("- *${it.color.label}* • Ch. ${it.chapterIndex + 1}, p. ${it.pageIndex + 1}\n")
                    }
                    appendLine()
                }
                if (bNotes.isNotEmpty()) {
                    appendLine("## Notes")
                    bNotes.forEach { n ->
                        if (n.excerpt.isNotBlank()) appendLine("> ${n.excerpt}")
                        appendLine("**Note:** ${n.noteText}")
                        appendLine("- *Ch. ${n.chapterIndex + 1}, p. ${n.pageIndex + 1}*\n")
                    }
                }
            }

            AnnotationExportFormat.TXT -> buildString {
                appendLine("ANNOTATIONS - $bookTitle")
                appendLine("=".repeat(40))
                appendLine()
                if (bBookmarks.isNotEmpty()) {
                    appendLine("[BOOKMARKS]")
                    bBookmarks.forEach {
                        appendLine("* ${it.label} (Ch. ${it.chapterIndex + 1}, p. ${it.globalPage + 1})")
                        if (it.description.isNotBlank()) appendLine("  ${it.description}")
                    }
                    appendLine()
                }
                if (bHighlights.isNotEmpty()) {
                    appendLine("[HIGHLIGHTS]")
                    bHighlights.forEach {
                        appendLine("\"${it.excerpt}\" [${it.color.label}] (Ch. ${it.chapterIndex + 1}, p. ${it.pageIndex + 1})")
                        if (it.note.isNotBlank()) appendLine("  Note: ${it.note}")
                    }
                    appendLine()
                }
                if (bNotes.isNotEmpty()) {
                    appendLine("[NOTES]")
                    bNotes.forEach {
                        if (it.excerpt.isNotBlank()) appendLine("Excerpt: \"${it.excerpt}\"")
                        appendLine("Note: ${it.noteText} (Ch. ${it.chapterIndex + 1}, p. ${it.pageIndex + 1})")
                        appendLine()
                    }
                }
            }

            AnnotationExportFormat.HTML -> buildString {
                fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                appendLine("<!DOCTYPE html><html><head><meta charset='utf-8'><title>${esc(bookTitle)} - Annotations</title>")
                appendLine("<style>body{font-family:Georgia,serif;max-width:760px;margin:2rem auto;padding:0 1rem;color:#2a2118;background:#f8f4ea;}h1,h2{border-bottom:1px solid #d7cbb8;padding-bottom:4px;}.hl{padding:10px 14px;border-left:4px solid #c58b2b;background:#fffaf0;margin:10px 0;}.note{background:#efe7d8;padding:10px;border-radius:6px;margin:8px 0;}.meta{font-size:0.85em;color:#6e5e4e;}</style></head><body>")
                appendLine("<h1>${esc(bookTitle)}</h1>")
                if (bBookmarks.isNotEmpty()) {
                    appendLine("<h2>Bookmarks</h2><ul>")
                    bBookmarks.forEach {
                        appendLine("<li><strong>${esc(it.label)}</strong> ${esc(it.description)} <span class='meta'>(Ch. ${it.chapterIndex + 1}, p. ${it.globalPage + 1})</span></li>")
                    }
                    appendLine("</ul>")
                }
                if (bHighlights.isNotEmpty()) {
                    appendLine("<h2>Highlights</h2>")
                    bHighlights.forEach {
                        val hexCss = "#%06X".format(it.effectiveColorHex and 0xFFFFFF)
                        appendLine("<div class='hl' style='border-left-color:$hexCss'><p>${esc(it.excerpt)}</p>")
                        if (it.note.isNotBlank()) appendLine("<p><em>${esc(it.note)}</em></p>")
                        appendLine("<div class='meta'>${esc(it.color.label)} • Ch. ${it.chapterIndex + 1}, p. ${it.pageIndex + 1}</div></div>")
                    }
                }
                if (bNotes.isNotEmpty()) {
                    appendLine("<h2>Notes</h2>")
                    bNotes.forEach {
                        appendLine("<div class='note'>")
                        if (it.excerpt.isNotBlank()) appendLine("<p class='meta'>&ldquo;${esc(it.excerpt)}&rdquo;</p>")
                        appendLine("<p>${esc(it.noteText)}</p><div class='meta'>Ch. ${it.chapterIndex + 1}, p. ${it.pageIndex + 1}</div></div>")
                    }
                }
                appendLine("</body></html>")
            }
        }
    }

    fun exportAnnotationsMarkdown(bookTitle: String, bookId: String): String =
        exportAnnotations(bookTitle, bookId, AnnotationExportFormat.MARKDOWN)

    fun exportAllJson(): String = buildJsonObject().toString(2)

    suspend fun replaceAllFromJson(json: String, merge: Boolean) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val root = JSONObject(json)
        val inH = parseHighlights(root.optJSONArray("highlights"))
        val inB = parseBookmarks(root.optJSONArray("bookmarks"))
        val inN = parseNotes(root.optJSONArray("notes"))
        if (merge) {
            _highlights.value = (_highlights.value + inH).distinctBy { it.id }
            _bookmarks.value = (_bookmarks.value + inB).distinctBy { it.id }
            _notes.value = (_notes.value + inN).distinctBy { it.id }
        } else {
            _highlights.value = inH
            _bookmarks.value = inB
            _notes.value = inN
        }
        persist()
    }

    private fun persist() {
        val tmp = File(storageDir, "annotations.json.tmp")
        tmp.writeText(buildJsonObject().toString())
        tmp.renameTo(annotationsFile)
    }

    private fun buildJsonObject(): JSONObject = JSONObject().apply {
        put("highlights", JSONArray().apply {
            _highlights.value.forEach { h ->
                put(JSONObject().apply {
                    put("id", h.id)
                    put("bookId", h.bookId)
                    put("chapterIndex", h.chapterIndex)
                    put("pageIndex", h.pageIndex)
                    put("excerpt", h.excerpt)
                    put("color", h.color.name)
                    if (h.customColorHex != null) put("customColorHex", h.customColorHex)
                    put("note", h.note)
                    put("createdMillis", h.createdMillis)
                    put("updatedMillis", h.updatedMillis)
                })
            }
        })
        put("bookmarks", JSONArray().apply {
            _bookmarks.value.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("bookId", b.bookId)
                    put("label", b.label)
                    put("description", b.description)
                    put("chapterIndex", b.chapterIndex)
                    put("pageIndex", b.pageIndex)
                    put("globalPage", b.globalPage)
                    put("snippet", b.snippet)
                    put("isAutoBookmark", b.isAutoBookmark)
                    put("createdMillis", b.createdMillis)
                })
            }
        })
        put("notes", JSONArray().apply {
            _notes.value.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("bookId", n.bookId)
                    put("chapterIndex", n.chapterIndex)
                    put("pageIndex", n.pageIndex)
                    put("excerpt", n.excerpt)
                    put("noteText", n.noteText)
                    put("createdMillis", n.createdMillis)
                    put("updatedMillis", n.updatedMillis)
                })
            }
        })
    }

    private fun parseHighlights(arr: JSONArray?): List<BookHighlight> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(BookHighlight(
                    id = o.optString("id"),
                    bookId = o.optString("bookId"),
                    chapterIndex = o.optInt("chapterIndex"),
                    pageIndex = o.optInt("pageIndex"),
                    excerpt = o.optString("excerpt"),
                    color = runCatching { HighlightColor.valueOf(o.optString("color")) }.getOrDefault(HighlightColor.AMBER),
                    customColorHex = if (o.has("customColorHex")) o.optLong("customColorHex") else null,
                    note = o.optString("note", ""),
                    createdMillis = o.optLong("createdMillis"),
                    updatedMillis = o.optLong("updatedMillis", o.optLong("createdMillis"))
                ))
            }
        }
    }

    private fun parseBookmarks(arr: JSONArray?): List<BookBookmark> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(BookBookmark(
                    id = o.optString("id"),
                    bookId = o.optString("bookId"),
                    label = o.optString("label"),
                    description = o.optString("description", ""),
                    chapterIndex = o.optInt("chapterIndex"),
                    pageIndex = o.optInt("pageIndex"),
                    globalPage = o.optInt("globalPage"),
                    snippet = o.optString("snippet"),
                    isAutoBookmark = o.optBoolean("isAutoBookmark", false),
                    createdMillis = o.optLong("createdMillis")
                ))
            }
        }
    }

    private fun parseNotes(arr: JSONArray?): List<BookNote> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(BookNote(
                    id = o.optString("id"),
                    bookId = o.optString("bookId"),
                    chapterIndex = o.optInt("chapterIndex"),
                    pageIndex = o.optInt("pageIndex"),
                    excerpt = o.optString("excerpt"),
                    noteText = o.optString("noteText"),
                    createdMillis = o.optLong("createdMillis"),
                    updatedMillis = o.optLong("updatedMillis")
                ))
            }
        }
    }
}
