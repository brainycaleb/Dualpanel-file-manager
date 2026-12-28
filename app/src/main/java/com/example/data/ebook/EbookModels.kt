package com.example.data.ebook

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class BookFormat(val label: String, val extensions: Set<String>) {
    EPUB("EPUB", setOf("epub")),
    PDF("PDF", setOf("pdf")),
    FB2("FB2", setOf("fb2")),
    CBZ("CBZ", setOf("cbz")),
    MOBI("MOBI", setOf("mobi", "azw", "azw3")),
    MARKDOWN("MD", setOf("md", "markdown")),
    HTML("HTML", setOf("html", "htm")),
    TXT("TXT", setOf("txt"));

    companion object {
        fun fromExtension(ext: String): BookFormat {
            val lower = ext.lowercase()
            return entries.firstOrNull { lower in it.extensions } ?: TXT
        }
    }
}

enum class ReadingStatus(val label: String) {
    UNREAD("Unread"),
    READING("Reading"),
    FINISHED("Finished")
}

enum class BookSortBy(val label: String) {
    RECENT("Recent"),
    TITLE("Title"),
    AUTHOR("Author"),
    PROGRESS("Progress"),
    FORMAT("Format"),
    ADDED("Date Added")
}

@Immutable
data class BookRecord(
    val id: String,
    val title: String,
    val author: String = "Unknown Author",
    val description: String = "",
    val language: String = "",
    val publisher: String = "",
    val format: BookFormat,
    val path: String,
    val uriString: String = "",
    val sizeBytes: Long = 0L,
    val lastModifiedMillis: Long = 0L,
    val addedMillis: Long = System.currentTimeMillis(),
    val lastOpenedMillis: Long = 0L,
    val pageCount: Int = 0,
    val coverPath: String = "",
    val isFavorite: Boolean = false,
    val shelfIds: List<String> = emptyList(),
    val tags: List<String> = emptyList()
)

@Immutable
data class BookShelf(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdMillis: Long = System.currentTimeMillis()
)

@Immutable
data class TocEntry(
    val title: String,
    val chapterIndex: Int,
    val pageIndex: Int = 0,
    val level: Int = 0
)

@Immutable
data class BookParagraph(
    val text: String,
    val isHeading: Boolean = false,
    val headingLevel: Int = 0,
    val isQuote: Boolean = false,
    val isCode: Boolean = false,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val imagePath: String? = null
)

@Immutable
data class BookChapter(
    val index: Int,
    val id: String,
    val title: String,
    val paragraphs: List<BookParagraph>,
    val plainText: String
)

enum class ReaderThemeMode(val label: String) {
    APP_THEME("App Theme"),
    DAY("Day"),
    PARCHMENT("Parchment"),
    SEPIA("Sepia"),
    PAPER("Crisp Paper"),
    DARK_WOOD("Dark Wood"),
    NIGHT("Night"),
    AMOLED("AMOLED"),
    CUSTOM("Custom")
}

enum class ReaderFontFamily(val label: String) {
    SERIF("Serif"),
    SANS("Sans"),
    MONO("Mono")
}

enum class ReaderPageMode(val label: String) {
    PAGED("Paged"),
    SCROLL("Scroll")
}

enum class ReaderTextAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
    JUSTIFY("Justify")
}

enum class ReaderOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class ReaderPageTransition(val label: String) {
    SLIDE("Slide"),
    FADE("Fade"),
    CURL("Page Lift"),
    NONE("Instant")
}

enum class ReaderTapZonePreset(val label: String) {
    STANDARD("Standard (L/Menu/R)"),
    RIGHT_HANDED("One-Hand Right"),
    LEFT_HANDED("One-Hand Left"),
    EVERYWHERE_NEXT("Tap Anywhere Next")
}

enum class ReaderSwipeAction(val label: String) {
    PAGE_TURN("Turn Page"),
    CHAPTER_SKIP("Skip Chapter"),
    BRIGHTNESS("Brightness"),
    NONE("Disabled")
}

enum class ReaderOneHandedSide(val label: String) {
    OFF("Off"),
    LEFT("Left Side"),
    RIGHT("Right Side")
}

enum class ReaderToolbarAction(val label: String) {
    TOC("Contents"),
    STYLE("Style"),
    NOTES("Notes"),
    INTEL("Intel"),
    TTS("Read Aloud"),
    SEARCH("Search"),
    BOOKMARK("Bookmark"),
    PDF_TOOLS("PDF Tools")
}

enum class DictionaryProvider(val label: String) {
    AUTO("Auto (Online + Offline)"),
    DICTIONARY_API("DictionaryAPI.dev"),
    WIKTIONARY("Wiktionary"),
    OFFLINE_BUILTIN("Offline Built-in")
}

enum class PdfFitMode(val label: String) {
    FIT_PAGE("Fit Page"),
    FIT_WIDTH("Fit Width"),
    FIT_HEIGHT("Fit Height")
}

enum class AnnotationExportFormat(val label: String, val extension: String) {
    MARKDOWN("Markdown", "md"),
    TXT("Plain Text", "txt"),
    HTML("HTML", "html")
}

@Immutable
data class ReaderSettings(
    // Theme & Appearance
    val themeMode: ReaderThemeMode = ReaderThemeMode.PARCHMENT,
    val customBgColorHex: Long = 0xFFF7F2E7,
    val customTextColorHex: Long = 0xFF2B2118,
    val lowPowerMode: Boolean = false,
    // Interface & Interaction
    val pageMode: ReaderPageMode = ReaderPageMode.PAGED,
    val pageTransition: ReaderPageTransition = ReaderPageTransition.CURL,
    val tapZonesEnabled: Boolean = true,
    val tapZonePreset: ReaderTapZonePreset = ReaderTapZonePreset.STANDARD,
    val swipeTurnEnabled: Boolean = true,
    val verticalSwipeAction: ReaderSwipeAction = ReaderSwipeAction.BRIGHTNESS,
    val volumeKeyTurnPages: Boolean = false,
    val oneHandedSide: ReaderOneHandedSide = ReaderOneHandedSide.OFF,
    val orientation: ReaderOrientation = ReaderOrientation.AUTO,
    val fullScreen: Boolean = false,
    val immersiveMode: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoBrightness: Boolean = false,
    val brightnessOverride: Float = -1f, // -1 = system default
    val showPageFooter: Boolean = true,
    val autoBookmarkOnExit: Boolean = true,
    val uiScaleFactor: Float = 1.0f,
    val toolbarActions: List<ReaderToolbarAction> = listOf(
        ReaderToolbarAction.TOC,
        ReaderToolbarAction.STYLE,
        ReaderToolbarAction.NOTES,
        ReaderToolbarAction.INTEL,
        ReaderToolbarAction.TTS
    ),
    // Typography & Layout
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val fontSizeSp: Float = 17f,
    val textScaleFactor: Float = 1.0f,
    val fontWeight: Int = 400, // 300..800
    val lineHeightMultiplier: Float = 1.55f,
    val paragraphSpacingDp: Int = 10,
    val letterSpacingSp: Float = 0f,
    val wordSpacingSp: Float = 0f,
    val textAlign: ReaderTextAlign = ReaderTextAlign.LEFT,
    val horizontalMarginDp: Int = 20,
    val verticalMarginDp: Int = 16,
    val firstLineIndentDp: Int = 0,
    val paragraphIndentDp: Int = 0,
    val maxPageWidthDp: Int = 720,
    val columnCount: Int = 1, // 1 or 2
    val twoPageSpread: Boolean = false,
    val landscapeDualPage: Boolean = true,
    val hyphenationEnabled: Boolean = true,
    val ligaturesEnabled: Boolean = true,
    val overridePublisherFormatting: Boolean = false,
    val customEpubCss: String = "",
    // Dictionary, Translation & TTS
    val dictionaryProvider: DictionaryProvider = DictionaryProvider.AUTO,
    val translateTargetLang: String = "es",
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String = "",
    val ttsBackgroundNarration: Boolean = true,
    val ttsFollowAlongHighlight: Boolean = true,
    val ttsAutoScroll: Boolean = true,
    // PDF-Specific
    val pdfFitMode: PdfFitMode = PdfFitMode.FIT_PAGE,
    val pdfNightMode: Boolean = false,
    val pdfRotationDegrees: Int = 0,
    val pdfCropMarginPercent: Float = 0f, // 0..0.20
    val pdfTwoPageView: Boolean = false,
    val pdfReflowMode: Boolean = false
)

@Immutable
data class BookReadingState(
    val bookId: String,
    val chapterIndex: Int = 0,
    val pageInChapter: Int = 0,
    val globalPage: Int = 0,
    val totalPages: Int = 1,
    val scrollOffsetRatio: Float = 0f,
    val progressPercent: Float = 0f,
    val totalReadingSeconds: Long = 0L,
    val wordsReadEstimate: Long = 0L,
    val lastReadMillis: Long = System.currentTimeMillis()
) {
    val status: ReadingStatus
        get() = when {
            progressPercent >= 0.98f -> ReadingStatus.FINISHED
            globalPage > 0 || chapterIndex > 0 || progressPercent > 0.01f -> ReadingStatus.READING
            else -> ReadingStatus.UNREAD
        }
}

@Immutable
data class ReadingStats(
    val totalReadingSeconds: Long = 0L,
    val totalWordsRead: Long = 0L,
    val dailyGoalMinutes: Int = 30,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val lastActiveDateKey: String = "",
    val dailySeconds: Map<String, Long> = emptyMap() // yyyy-MM-dd -> seconds
) {
    val averageWpm: Int
        get() {
            val minutes = totalReadingSeconds / 60f
            return if (minutes >= 0.5f && totalWordsRead > 0) (totalWordsRead / minutes).toInt().coerceIn(60, 900) else 230
        }
}

enum class HighlightColor(val label: String, val hex: Long) {
    AMBER("Amber", 0x66FFB300),
    SAGE("Sage", 0x6666BB6A),
    SKY("Sky", 0x6629B6F6),
    ROSE("Rose", 0x66EC407A),
    LAVENDER("Lavender", 0x66AB47BC),
    CUSTOM("Custom", 0x66FF7043)
}

@Immutable
data class BookHighlight(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val excerpt: String,
    val color: HighlightColor = HighlightColor.AMBER,
    val customColorHex: Long? = null,
    val note: String = "",
    val createdMillis: Long = System.currentTimeMillis(),
    val updatedMillis: Long = System.currentTimeMillis()
) {
    val effectiveColorHex: Long
        get() = if (color == HighlightColor.CUSTOM && customColorHex != null) customColorHex else color.hex
}

@Immutable
data class BookBookmark(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val label: String,
    val description: String = "",
    val chapterIndex: Int,
    val pageIndex: Int,
    val globalPage: Int,
    val snippet: String = "",
    val isAutoBookmark: Boolean = false,
    val createdMillis: Long = System.currentTimeMillis()
)

@Immutable
data class BookNote(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val excerpt: String = "",
    val noteText: String,
    val createdMillis: Long = System.currentTimeMillis(),
    val updatedMillis: Long = System.currentTimeMillis()
)

@Immutable
data class DictionaryDefinition(
    val word: String,
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val definitions: List<String> = emptyList(),
    val source: String = "Dictionary"
)

@Immutable
data class TranslationResult(
    val original: String,
    val translated: String,
    val sourceLang: String,
    val targetLang: String,
    val source: String
)

@Immutable
data class EbookSyncManifest(
    val schemaVersion: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "",
    val bookCount: Int = 0,
    val readingStateCount: Int = 0,
    val highlightCount: Int = 0,
    val bookmarkCount: Int = 0,
    val noteCount: Int = 0,
    val checksums: Map<String, String> = emptyMap()
)

@Immutable
data class EbookRestoreSummary(
    val booksRestored: Int,
    val readingStatesRestored: Int,
    val highlightsRestored: Int,
    val bookmarksRestored: Int,
    val notesRestored: Int,
    val settingsRestored: Boolean
)
