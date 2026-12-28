package com.example.ui.ebook

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FileNode
import com.example.data.ebook.AnnotationEngine
import com.example.data.ebook.BookChapter
import com.example.data.ebook.BookDocumentSession
import com.example.data.ebook.BookFormat
import com.example.data.ebook.BookParagraph
import com.example.data.ebook.BookReadingState
import com.example.data.ebook.DocumentEngineRegistry
import com.example.data.ebook.DocumentSearchHit
import com.example.data.ebook.IntelligenceEngine
import com.example.data.ebook.LibraryEngine
import com.example.data.ebook.PaginatedPage
import com.example.data.ebook.PdfFitMode
import com.example.data.ebook.ReaderFontFamily
import com.example.data.ebook.ReaderOneHandedSide
import com.example.data.ebook.ReaderOrientation
import com.example.data.ebook.ReaderPageMode
import com.example.data.ebook.ReaderPageTransition
import com.example.data.ebook.ReaderSettings
import com.example.data.ebook.ReaderSwipeAction
import com.example.data.ebook.ReaderTapZonePreset
import com.example.data.ebook.ReaderTextAlign
import com.example.data.ebook.ReaderThemeMode
import com.example.data.ebook.ReaderToolbarAction
import com.example.data.ebook.ReadingEngine
import com.example.data.ebook.VolumeKeyDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val INVERT_COLOR_FILTER = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EbookReaderScreen(
    node: FileNode,
    initialPage: Int = -1,
    libraryEngine: LibraryEngine,
    readingEngine: ReadingEngine,
    annotationEngine: AnnotationEngine,
    intelligenceEngine: IntelligenceEngine,
    onNotify: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val globalSettings by readingEngine.settings.collectAsStateWithLifecycle()
    val perBookMap by readingEngine.perBookSettings.collectAsStateWithLifecycle()
    val highlights by annotationEngine.highlights.collectAsStateWithLifecycle()
    val bookmarks by annotationEngine.bookmarks.collectAsStateWithLifecycle()
    val notes by annotationEngine.notes.collectAsStateWithLifecycle()
    val isSpeaking by intelligenceEngine.isSpeaking.collectAsStateWithLifecycle()
    val ttsStatus by intelligenceEngine.ttsStatus.collectAsStateWithLifecycle()
    val activeSentenceText by intelligenceEngine.activeSentenceText.collectAsStateWithLifecycle()
    val availableVoices by intelligenceEngine.availableVoices.collectAsStateWithLifecycle()

    var bookId by remember(node.id) {
        mutableStateOf(LibraryEngine.stableBookId(node.path.ifBlank { node.uri?.toString().orEmpty() }))
    }
    val isPerBookEnabled = bookId in perBookMap
    val settings: ReaderSettings = perBookMap[bookId] ?: globalSettings

    var session by remember(node.id) { mutableStateOf<BookDocumentSession?>(null) }
    var loading by remember(node.id) { mutableStateOf(true) }
    var loadError by remember(node.id) { mutableStateOf<String?>(null) }

    var chapterIndex by remember(node.id) { mutableIntStateOf(0) }
    var currentChapter by remember(node.id) { mutableStateOf<BookChapter?>(null) }
    var pageInChapter by remember(node.id) { mutableIntStateOf(0) }
    var pageNavDirection by remember { mutableIntStateOf(1) }
    var visualBitmap by remember(node.id) { mutableStateOf<Bitmap?>(null) }
    var secondVisualBitmap by remember(node.id) { mutableStateOf<Bitmap?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var showChrome by remember { mutableStateOf(!settings.fullScreen) }

    var showTocSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showAnnotationsSheet by remember { mutableStateOf(false) }
    var showIntelSheet by remember { mutableStateOf(false) }
    var showPdfToolsSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }

    var selectedExcerpt by remember { mutableStateOf("") }
    var dictQuery by remember { mutableStateOf("") }
    var transInput by remember { mutableStateOf("") }
    var ocrText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<DocumentSearchHit>>(emptyList()) }

    val sessionStartMillis = remember(node.id) { mutableLongStateOf(System.currentTimeMillis()) }
    var wordsReadInSession by remember(node.id) { mutableLongStateOf(0L) }
    var pendingBrightness by remember { mutableFloatStateOf(settings.brightnessOverride) }
    var ocrReflowLoading by remember { mutableStateOf(false) }

    fun updateActiveSettings(transform: (ReaderSettings) -> ReaderSettings) {
        scope.launch {
            readingEngine.updateSettings(
                bookId = bookId,
                applyPerBook = isPerBookEnabled,
                transform = transform
            )
        }
    }

    fun exitReader() {
        val elapsedSec = ((System.currentTimeMillis() - sessionStartMillis.longValue) / 1000L).coerceAtLeast(0L)
        val opened = session
        val snippet = currentChapter?.plainText?.take(120).orEmpty()
        val chTitle = currentChapter?.title.orEmpty()
        val snapBookId = bookId
        val snapCh = chapterIndex
        val snapPg = pageInChapter
        val autoBm = settings.autoBookmarkOnExit
        val stopTts = !settings.ttsBackgroundNarration
        scope.launch {
            if (elapsedSec >= 5L) {
                readingEngine.recordReadingSession(snapBookId, elapsedSec, wordsReadInSession)
            }
            if (autoBm && opened != null) {
                annotationEngine.saveAutoBookmark(
                    bookId = snapBookId,
                    chapterIndex = snapCh,
                    pageIndex = snapPg,
                    globalPage = snapCh,
                    chapterTitle = chTitle,
                    snippet = snippet
                )
            }
        }
        if (stopTts) intelligenceEngine.stopSpeaking()
        onClose()
    }

    BackHandler(onBack = { exitReader() })

    // Window orientation, keep-screen-on, brightness & immersive system bars
    DisposableEffect(
        settings.keepScreenOn,
        settings.brightnessOverride,
        settings.autoBrightness,
        settings.orientation,
        settings.immersiveMode,
        settings.fullScreen,
        pendingBrightness
    ) {
        val activity = context as? Activity
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: -1f
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }

        if (window != null) {
            if (settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            val lp = window.attributes
            lp.screenBrightness = when {
                settings.autoBrightness -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                pendingBrightness >= 0f -> pendingBrightness.coerceIn(0.05f, 1f)
                settings.brightnessOverride >= 0f -> settings.brightnessOverride.coerceIn(0.05f, 1f)
                else -> -1f
            }
            window.attributes = lp
        }
        if (activity != null) {
            activity.requestedOrientation = when (settings.orientation) {
                ReaderOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                ReaderOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                ReaderOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        if (controller != null) {
            if (settings.immersiveMode || settings.fullScreen) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        onDispose {
            if (!settings.ttsBackgroundNarration) intelligenceEngine.stopSpeaking()
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = window.attributes
                lp.screenBrightness = prevBrightness
                window.attributes = lp
            }
            if (activity != null) {
                activity.requestedOrientation = prevOrientation
            }
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(settings.brightnessOverride) {
        pendingBrightness = settings.brightnessOverride
    }

    // Open document session via dedicated DocumentEngineRegistry
    DisposableEffect(node.id) {
        onDispose {
            VolumeKeyDispatcher.unregister()
            runCatching { session?.close() }
        }
    }

    LaunchedEffect(node.id) {
        loading = true
        loadError = null
        readingEngine.ensureLoaded()
        annotationEngine.ensureLoaded()
        val rec = libraryEngine.indexNode(node)
        bookId = rec.id
        val localFile = withContext(Dispatchers.IO) {
            val f = File(node.path)
            if (f.exists() && f.isFile) f
            else if (node.uri != null) {
                val cacheFile = File(context.cacheDir, "ebook_${rec.id}.${rec.format.extensions.first()}")
                context.contentResolver.openInputStream(node.uri)?.use { input ->
                    FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
                }
                cacheFile
            } else f
        }
        runCatching {
            DocumentEngineRegistry.openSession(context, localFile, rec.format)
        }.fold(
            onSuccess = { opened ->
                session = opened
                val saved = readingEngine.getReadingState(rec.id)
                val startCh = when {
                    initialPage >= 0 && opened.isVisualPageBased -> initialPage.coerceIn(0, (opened.chapterCount - 1).coerceAtLeast(0))
                    saved != null -> saved.chapterIndex.coerceIn(0, (opened.chapterCount - 1).coerceAtLeast(0))
                    else -> 0
                }
                chapterIndex = startCh
                pageInChapter = saved?.pageInChapter ?: 0
                loading = false
            },
            onFailure = { err ->
                loadError = err.message ?: "Failed to open document"
                loading = false
            }
        )
    }

    // Load active chapter or visual PDF/CBZ page (respecting rotation, crop, and two-page view)
    LaunchedEffect(
        session,
        chapterIndex,
        settings.pdfRotationDegrees,
        settings.pdfCropMarginPercent,
        settings.pdfTwoPageView
    ) {
        val s = session ?: return@LaunchedEffect
        zoomScale = 1f
        if (s.isVisualPageBased) {
            visualBitmap = s.renderVisualPage(
                pageIndex = chapterIndex,
                targetWidthPx = 1440,
                rotationDegrees = settings.pdfRotationDegrees,
                cropMarginPercent = settings.pdfCropMarginPercent
            )
            secondVisualBitmap = if (settings.pdfTwoPageView && chapterIndex + 1 < s.chapterCount) {
                s.renderVisualPage(
                    pageIndex = chapterIndex + 1,
                    targetWidthPx = 1080,
                    rotationDegrees = settings.pdfRotationDegrees,
                    cropMarginPercent = settings.pdfCropMarginPercent
                )
            } else null
            currentChapter = s.loadChapter(chapterIndex)
        } else {
            val ch = s.loadChapter(chapterIndex)
            currentChapter = ch
        }
    }

    // Theme palette (all 9 modes incl. DAY and CUSTOM)
    val themeColors = when (settings.themeMode) {
        ReaderThemeMode.DAY -> listOf(Color(0xFFFFFFFF), Color(0xFF1F2328), Color(0xFF5A6573), Color(0xFFF0F2F5))
        ReaderThemeMode.PARCHMENT -> listOf(Color(0xFFF5EFE2), Color(0xFF2D2118), Color(0xFF6B5644), Color(0xFFEBE1CE))
        ReaderThemeMode.DARK_WOOD -> listOf(Color(0xFF1F1712), Color(0xFFEFE4D2), Color(0xFFB5A189), Color(0xFF2C211A))
        ReaderThemeMode.SEPIA -> listOf(Color(0xFFF4ECD8), Color(0xFF3E2E1E), Color(0xFF7B6550), Color(0xFFE7DBC0))
        ReaderThemeMode.PAPER -> listOf(Color(0xFFFAFAFA), Color(0xFF1A1A1A), Color(0xFF666666), Color(0xFFEEEEEE))
        ReaderThemeMode.NIGHT -> listOf(Color(0xFF12161E), Color(0xFFDDE3EC), Color(0xFF8A97AA), Color(0xFF1C222D))
        ReaderThemeMode.AMOLED -> listOf(Color(0xFF000000), Color(0xFFE0E0E0), Color(0xFF888888), Color(0xFF0E0E0E))
        ReaderThemeMode.CUSTOM -> {
            val bg = Color(settings.customBgColorHex)
            val ink = Color(settings.customTextColorHex)
            listOf(bg, ink, ink.copy(alpha = 0.65f), bg.copy(alpha = 0.94f))
        }
        ReaderThemeMode.APP_THEME -> listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.onBackground,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainer
        )
    }
    val readerBg = themeColors[0]
    val readerInk = themeColors[1]
    val readerMuted = themeColors[2]
    val readerChrome = themeColors[3]

    val composeFontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.MONO -> FontFamily.Monospace
    }
    val composeTextAlign = when (settings.textAlign) {
        ReaderTextAlign.LEFT -> TextAlign.Start
        ReaderTextAlign.CENTER -> TextAlign.Center
        ReaderTextAlign.RIGHT -> TextAlign.End
        ReaderTextAlign.JUSTIFY -> TextAlign.Justify
    }
    val composeFontWeight = FontWeight(settings.fontWeight.coerceIn(300, 800))

    val isBookmarkedHere = remember(bookmarks, bookId, chapterIndex, pageInChapter) {
        bookmarks.any { !it.isAutoBookmark && it.bookId == bookId && it.chapterIndex == chapterIndex && it.pageIndex == pageInChapter }
    }
    val bookHighlights = remember(highlights, bookId) { highlights.filter { it.bookId == bookId } }
    val bookBookmarks = remember(bookmarks, bookId) { bookmarks.filter { it.bookId == bookId } }
    val bookNotes = remember(notes, bookId) { notes.filter { it.bookId == bookId } }

    fun runOcrForCurrentPage() {
        val bmp = visualBitmap
        if (bmp == null) {
            onNotify("Page still rendering", true)
            return
        }
        ocrReflowLoading = true
        scope.launch {
            intelligenceEngine.recognizeText(bmp).fold(
                onSuccess = {
                    ocrText = it
                    transInput = it.take(500)
                    if (it.isBlank()) onNotify("No text detected on this page", true)
                },
                onFailure = { onNotify(it.message ?: "OCR failed", true) }
            )
            ocrReflowLoading = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBg)
    ) {
        val vpWidthDp = maxWidth.value
        val vpHeightDp = maxHeight.value
        val isLandscape = vpWidthDp > vpHeightDp
        val effectiveSettings = remember(settings, isLandscape) {
            if (isLandscape && settings.landscapeDualPage && settings.columnCount < 2) {
                settings.copy(twoPageSpread = true)
            } else settings
        }
        val s = session
        val pages: List<PaginatedPage> = remember(currentChapter, effectiveSettings, vpWidthDp, vpHeightDp) {
            val ch = currentChapter ?: return@remember emptyList()
            if (s?.isVisualPageBased == true) emptyList()
            else readingEngine.paginateChapter(ch, effectiveSettings, vpWidthDp, vpHeightDp)
        }
        val safePageIdx = if (pages.isEmpty()) 0 else pageInChapter.coerceIn(0, pages.lastIndex)
        val activePage = pages.getOrNull(safePageIdx)

        // Track approximate words read when turning pages
        LaunchedEffect(activePage) {
            val wc = activePage?.paragraphs?.sumOf { p ->
                p.text.split(Regex("\\s+")).count { it.isNotBlank() }
            } ?: 0
            if (wc > 0) wordsReadInSession += wc.toLong()
        }

        // Persist reading progress automatically
        LaunchedEffect(bookId, s, chapterIndex, safePageIdx, pages.size) {
            val opened = s ?: return@LaunchedEffect
            if (opened.chapterCount <= 0) return@LaunchedEffect
            val totalCh = opened.chapterCount.coerceAtLeast(1)
            val subFrac = if (pages.size > 1) safePageIdx.toFloat() / pages.size.toFloat() else 0f
            val progress = ((chapterIndex.toFloat() + subFrac) / totalCh.toFloat()).coerceIn(0f, 1f)
            readingEngine.saveReadingState(
                BookReadingState(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    pageInChapter = safePageIdx,
                    globalPage = chapterIndex,
                    totalPages = totalCh,
                    progressPercent = progress
                )
            )
        }

        fun goNextPage() {
            val opened = session ?: return
            pageNavDirection = 1
            if (opened.isVisualPageBased) {
                val step = if (settings.pdfTwoPageView) 2 else 1
                if (chapterIndex < opened.chapterCount - 1) {
                    chapterIndex = (chapterIndex + step).coerceAtMost(opened.chapterCount - 1)
                }
            } else {
                if (safePageIdx < pages.lastIndex) pageInChapter = safePageIdx + 1
                else if (chapterIndex < opened.chapterCount - 1) {
                    chapterIndex++
                    pageInChapter = 0
                }
            }
        }

        fun goPrevPage() {
            val opened = session ?: return
            pageNavDirection = -1
            if (opened.isVisualPageBased) {
                val step = if (settings.pdfTwoPageView) 2 else 1
                if (chapterIndex > 0) chapterIndex = (chapterIndex - step).coerceAtLeast(0)
            } else {
                if (safePageIdx > 0) pageInChapter = safePageIdx - 1
                else if (chapterIndex > 0) {
                    chapterIndex--
                    pageInChapter = 0
                }
            }
        }

        fun triggerTtsToggle() {
            val opened = session ?: return
            if (isSpeaking) {
                intelligenceEngine.stopSpeaking()
            } else {
                val textToRead = when {
                    opened.isVisualPageBased && ocrText.isNotBlank() -> ocrText
                    opened.isVisualPageBased -> "Use Intelligence OCR first to extract text from this page for read-aloud."
                    else -> activePage?.paragraphs?.joinToString(". ") { it.text }.orEmpty()
                }
                intelligenceEngine.speak(
                    text = textToRead,
                    rate = settings.ttsRate,
                    pitch = settings.ttsPitch,
                    voiceName = settings.ttsVoiceName
                ) {
                    if (settings.ttsAutoScroll) {
                        scope.launch { goNextPage() }
                    }
                }
            }
        }

        // Physical volume buttons turn pages while enabled
        DisposableEffect(settings.volumeKeyTurnPages, s, pages.size, chapterIndex, safePageIdx) {
            if (settings.volumeKeyTurnPages) {
                VolumeKeyDispatcher.register { isVolumeUp ->
                    if (isVolumeUp) goPrevPage() else goNextPage()
                    true
                }
            } else {
                VolumeKeyDispatcher.unregister()
            }
            onDispose { VolumeKeyDispatcher.unregister() }
        }

        val oneHandedStart = if (settings.oneHandedSide == ReaderOneHandedSide.RIGHT) 56.dp else 0.dp
        val oneHandedEnd = if (settings.oneHandedSide == ReaderOneHandedSide.LEFT) 56.dp else 0.dp

        when {
            loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = readerInk)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Opening ${node.name}…", color = readerMuted)
                }
            }
            loadError != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Unable to open document", color = readerInk, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(loadError.orEmpty(), color = readerMuted)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { exitReader() }) { Text("Close") }
                }
            }
            s != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (settings.immersiveMode || settings.fullScreen) Modifier
                            else Modifier
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        )
                        .padding(start = oneHandedStart, end = oneHandedEnd)
                        .pointerInput(settings.tapZonesEnabled, settings.tapZonePreset, s.isVisualPageBased, pages.size, chapterIndex) {
                            detectTapGestures { offset ->
                                val xRatio = offset.x / size.width.coerceAtLeast(1)
                                if (!settings.tapZonesEnabled) {
                                    showChrome = !showChrome
                                    return@detectTapGestures
                                }
                                when (settings.tapZonePreset) {
                                    ReaderTapZonePreset.STANDARD -> when {
                                        xRatio < 0.25f -> goPrevPage()
                                        xRatio > 0.75f -> goNextPage()
                                        else -> showChrome = !showChrome
                                    }
                                    ReaderTapZonePreset.RIGHT_HANDED -> when {
                                        xRatio < 0.20f -> goPrevPage()
                                        xRatio in 0.20f..0.48f -> showChrome = !showChrome
                                        else -> goNextPage()
                                    }
                                    ReaderTapZonePreset.LEFT_HANDED -> when {
                                        xRatio > 0.80f -> goPrevPage()
                                        xRatio in 0.52f..0.80f -> showChrome = !showChrome
                                        else -> goNextPage()
                                    }
                                    ReaderTapZonePreset.EVERYWHERE_NEXT -> when {
                                        xRatio in 0.35f..0.65f -> showChrome = !showChrome
                                        else -> goNextPage()
                                    }
                                }
                            }
                        }
                        .pointerInput(settings.swipeTurnEnabled, settings.pageMode, zoomScale, s.isVisualPageBased, pages.size, chapterIndex) {
                            if (!settings.swipeTurnEnabled || zoomScale > 1.05f) return@pointerInput
                            var totalDrag = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                onDragEnd = {
                                    if (totalDrag < -90f) goNextPage()
                                    else if (totalDrag > 90f) goPrevPage()
                                }
                            )
                        }
                        .pointerInput(settings.verticalSwipeAction, settings.pageMode, zoomScale) {
                            if (settings.verticalSwipeAction == ReaderSwipeAction.NONE ||
                                settings.pageMode == ReaderPageMode.SCROLL ||
                                zoomScale > 1.05f
                            ) return@pointerInput
                            var vDrag = 0f
                            detectVerticalDragGestures(
                                onDragStart = { vDrag = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    vDrag += dragAmount
                                    if (settings.verticalSwipeAction == ReaderSwipeAction.BRIGHTNESS) {
                                        val base = if (pendingBrightness < 0f) 0.5f else pendingBrightness
                                        pendingBrightness = (base - dragAmount / 1200f).coerceIn(0.05f, 1f)
                                    }
                                },
                                onDragEnd = {
                                    when (settings.verticalSwipeAction) {
                                        ReaderSwipeAction.PAGE_TURN -> {
                                            if (vDrag < -110f) goNextPage() else if (vDrag > 110f) goPrevPage()
                                        }
                                        ReaderSwipeAction.CHAPTER_SKIP -> {
                                            val opened = session ?: return@detectVerticalDragGestures
                                            if (vDrag < -120f && chapterIndex < opened.chapterCount - 1) {
                                                chapterIndex++; pageInChapter = 0
                                            } else if (vDrag > 120f && chapterIndex > 0) {
                                                chapterIndex--; pageInChapter = 0
                                            }
                                        }
                                        ReaderSwipeAction.BRIGHTNESS -> {
                                            updateActiveSettings { it.copy(autoBrightness = false, brightnessOverride = pendingBrightness) }
                                        }
                                        ReaderSwipeAction.NONE -> Unit
                                    }
                                }
                            )
                        }
                ) {
                    if (s.isVisualPageBased && settings.pdfReflowMode) {
                        // PDF OCR Reflow text view
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = settings.horizontalMarginDp.dp, vertical = 60.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("PDF Reflow Mode (OCR Text)", style = MaterialTheme.typography.labelMedium, color = readerMuted)
                            when {
                                ocrReflowLoading -> CircularProgressIndicator(color = readerInk)
                                ocrText.isBlank() -> {
                                    OutlinedButton(onClick = { runOcrForCurrentPage() }) {
                                        Text("Extract Page Text")
                                    }
                                }
                                else -> Text(
                                    text = ocrText,
                                    color = readerInk,
                                    fontFamily = composeFontFamily,
                                    fontSize = (settings.fontSizeSp * settings.textScaleFactor).sp,
                                    lineHeight = (settings.fontSizeSp * settings.textScaleFactor * settings.lineHeightMultiplier).sp,
                                    fontWeight = composeFontWeight,
                                    textAlign = composeTextAlign
                                )
                            }
                        }
                    } else if (s.isVisualPageBased) {
                        // PDF / CBZ visual page viewer with pinch zoom, fit modes, night mode & two-page spread
                        val transformState = rememberTransformableState { zoomChange, _, _ ->
                            zoomScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                        }
                        val fitScale = when (settings.pdfFitMode) {
                            PdfFitMode.FIT_PAGE -> ContentScale.Fit
                            PdfFitMode.FIT_WIDTH -> ContentScale.FillWidth
                            PdfFitMode.FIT_HEIGHT -> ContentScale.FillHeight
                        }
                        val colorFilter = if (settings.pdfNightMode) INVERT_COLOR_FILTER else null
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .transformable(transformState),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = visualBitmap
                            val bmp2 = secondVisualBitmap
                            if (bmp != null && !bmp.isRecycled) {
                                if (settings.pdfTwoPageView && bmp2 != null && !bmp2.isRecycled) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Page ${chapterIndex + 1}",
                                            contentScale = ContentScale.Fit,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.weight(1f).fillMaxSize()
                                        )
                                        Image(
                                            bitmap = bmp2.asImageBitmap(),
                                            contentDescription = "Page ${chapterIndex + 2}",
                                            contentScale = ContentScale.Fit,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.weight(1f).fillMaxSize()
                                        )
                                    }
                                } else {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${chapterIndex + 1}",
                                        contentScale = fitScale,
                                        colorFilter = colorFilter,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                                    )
                                }
                            } else {
                                CircularProgressIndicator(color = readerInk)
                            }
                        }
                    } else if (settings.pageMode == ReaderPageMode.SCROLL) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    horizontal = settings.horizontalMarginDp.dp,
                                    vertical = (settings.verticalMarginDp + 52).dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Column(
                                modifier = Modifier.widthIn(max = settings.maxPageWidthDp.dp).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp)
                            ) {
                                currentChapter?.paragraphs?.forEach { para ->
                                    ReaderParagraphBlock(
                                        para = para,
                                        session = s,
                                        settings = effectiveSettings,
                                        fontFamily = composeFontFamily,
                                        fontWeight = composeFontWeight,
                                        textAlign = composeTextAlign,
                                        ink = readerInk,
                                        muted = readerMuted,
                                        highlightSentence = if (isSpeaking && settings.ttsFollowAlongHighlight) activeSentenceText else "",
                                        onLongSelect = {
                                            selectedExcerpt = it
                                            dictQuery = it.substringBefore(' ').filter(Char::isLetter).take(32)
                                            transInput = it.take(500)
                                            showIntelSheet = true
                                        }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    OutlinedButton(onClick = { goPrevPage() }, enabled = chapterIndex > 0) { Text("Previous Chapter") }
                                    Button(onClick = { goNextPage() }, enabled = chapterIndex < s.chapterCount - 1) { Text("Next Chapter") }
                                }
                            }
                        }
                    } else {
                        // Paged reading mode with configurable page transitions & low-power fallback
                        val transition = if (settings.lowPowerMode) ReaderPageTransition.NONE else settings.pageTransition
                        val pageKey = chapterIndex * 10000 + safePageIdx
                        AnimatedContent(
                            targetState = Pair(pageKey, activePage),
                            transitionSpec = {
                                when (transition) {
                                    ReaderPageTransition.NONE -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    ReaderPageTransition.FADE -> fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                                    ReaderPageTransition.SLIDE -> {
                                        val dir = if (pageNavDirection >= 0) 1 else -1
                                        (slideInHorizontally(tween(220)) { dir * it / 2 } + fadeIn(tween(180))) togetherWith
                                            (slideOutHorizontally(tween(180)) { -dir * it / 2 } + fadeOut(tween(140)))
                                    }
                                    ReaderPageTransition.CURL -> {
                                        val dir = if (pageNavDirection >= 0) 1 else -1
                                        (slideInHorizontally(tween(260)) { dir * it / 3 } + fadeIn(tween(220))) togetherWith
                                            fadeOut(tween(200))
                                    }
                                }
                            },
                            label = "reader_page_transition"
                        ) { (_, renderedPage) ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        horizontal = settings.horizontalMarginDp.dp,
                                        vertical = settings.verticalMarginDp.dp
                                    )
                                    .padding(top = if (showChrome) 52.dp else 10.dp, bottom = if (showChrome) 88.dp else 24.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier.widthIn(max = settings.maxPageWidthDp.dp).fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp)
                                ) {
                                    renderedPage?.paragraphs?.forEach { para ->
                                        ReaderParagraphBlock(
                                            para = para,
                                            session = s,
                                            settings = effectiveSettings,
                                            fontFamily = composeFontFamily,
                                            fontWeight = composeFontWeight,
                                            textAlign = composeTextAlign,
                                            ink = readerInk,
                                            muted = readerMuted,
                                            highlightSentence = if (isSpeaking && settings.ttsFollowAlongHighlight) activeSentenceText else "",
                                            onLongSelect = {
                                                selectedExcerpt = it
                                                dictQuery = it.substringBefore(' ').filter(Char::isLetter).take(32)
                                                transInput = it.take(500)
                                                showIntelSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Minimal Footer Indicator
                    if (settings.showPageFooter && !showChrome) {
                        val footerText = if (s.isVisualPageBased) {
                            "Page ${chapterIndex + 1} / ${s.chapterCount}"
                        } else {
                            "${currentChapter?.title?.take(28).orEmpty()}  •  Ch. ${chapterIndex + 1}/${s.chapterCount}  •  p. ${safePageIdx + 1}/${pages.size.coerceAtLeast(1)}"
                        }
                        Text(
                            text = footerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = readerMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
                        )
                    }

                    // Live TTS Floating Bar when speaking
                    if (isSpeaking) {
                        Surface(
                            color = readerChrome.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, readerMuted.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = if (showChrome) 112.dp else 28.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(ttsStatus, style = MaterialTheme.typography.labelMedium, color = readerInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { intelligenceEngine.stopSpeaking() }) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Stop reading aloud", tint = readerInk)
                                }
                            }
                        }
                    }

                    // Top Collapsible Bar
                    AnimatedVisibility(visible = showChrome, modifier = Modifier.align(Alignment.TopCenter)) {
                        Surface(color = readerChrome.copy(alpha = 0.96f), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { exitReader() }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = readerInk)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        s.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = readerInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${s.format.label} • ${if (s.isVisualPageBased) "Page" else "Ch."} ${chapterIndex + 1}/${s.chapterCount.coerceAtLeast(1)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = readerMuted,
                                        maxLines = 1
                                    )
                                }
                                if (s.isVisualPageBased) {
                                    IconButton(onClick = { showPdfToolsSheet = true }) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF tools", tint = readerInk)
                                    }
                                }
                                IconButton(onClick = { showSearchSheet = true }) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Search inside book", tint = readerInk)
                                }
                                IconButton(
                                    onClick = {
                                        val snippet = activePage?.paragraphs?.firstOrNull()?.text.orEmpty()
                                        scope.launch {
                                            val added = annotationEngine.toggleBookmark(
                                                bookId = bookId,
                                                chapterIndex = chapterIndex,
                                                pageIndex = safePageIdx,
                                                globalPage = chapterIndex,
                                                label = currentChapter?.title?.take(40).orEmpty().ifBlank { "Page ${chapterIndex + 1}" },
                                                snippet = snippet
                                            )
                                            onNotify(if (added) "Bookmark added" else "Bookmark removed", false)
                                        }
                                    }
                                ) {
                                    Icon(
                                        if (isBookmarkedHere) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Toggle bookmark",
                                        tint = if (isBookmarkedHere) MaterialTheme.colorScheme.primary else readerInk
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Collapsible Toolbar (customizable via settings.toolbarActions)
                    AnimatedVisibility(visible = showChrome, modifier = Modifier.align(Alignment.BottomCenter)) {
                        Surface(color = readerChrome.copy(alpha = 0.96f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { goPrevPage() }) {
                                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous", tint = readerInk)
                                    }
                                    val maxIdx = (s.chapterCount - 1).coerceAtLeast(1)
                                    Slider(
                                        value = chapterIndex.toFloat().coerceIn(0f, maxIdx.toFloat()),
                                        onValueChange = { chapterIndex = it.toInt(); pageInChapter = 0 },
                                        valueRange = 0f..maxIdx.toFloat(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { goNextPage() }) {
                                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next", tint = readerInk)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    val actions = settings.toolbarActions.ifEmpty {
                                        listOf(ReaderToolbarAction.TOC, ReaderToolbarAction.STYLE, ReaderToolbarAction.NOTES, ReaderToolbarAction.INTEL, ReaderToolbarAction.TTS)
                                    }
                                    actions.forEach { act ->
                                        when (act) {
                                            ReaderToolbarAction.TOC -> ReaderToolButton(Icons.AutoMirrored.Rounded.List, act.label, readerInk) { showTocSheet = true }
                                            ReaderToolbarAction.STYLE -> ReaderToolButton(Icons.Rounded.FormatSize, act.label, readerInk) { showSettingsSheet = true }
                                            ReaderToolbarAction.NOTES -> ReaderToolButton(Icons.Rounded.FormatQuote, act.label, readerInk) { showAnnotationsSheet = true }
                                            ReaderToolbarAction.INTEL -> ReaderToolButton(Icons.Rounded.Psychology, act.label, readerInk) { showIntelSheet = true }
                                            ReaderToolbarAction.TTS -> ReaderToolButton(
                                                if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                if (isSpeaking) "Stop" else "Read",
                                                readerInk
                                            ) { triggerTtsToggle() }
                                            ReaderToolbarAction.SEARCH -> ReaderToolButton(Icons.Rounded.Search, act.label, readerInk) { showSearchSheet = true }
                                            ReaderToolbarAction.BOOKMARK -> ReaderToolButton(
                                                if (isBookmarkedHere) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                "Pin",
                                                readerInk
                                            ) {
                                                val snippet = activePage?.paragraphs?.firstOrNull()?.text.orEmpty()
                                                scope.launch {
                                                    val added = annotationEngine.toggleBookmark(
                                                        bookId = bookId,
                                                        chapterIndex = chapterIndex,
                                                        pageIndex = safePageIdx,
                                                        globalPage = chapterIndex,
                                                        label = currentChapter?.title?.take(40).orEmpty().ifBlank { "Page ${chapterIndex + 1}" },
                                                        snippet = snippet
                                                    )
                                                    onNotify(if (added) "Bookmark added" else "Bookmark removed", false)
                                                }
                                            }
                                            ReaderToolbarAction.PDF_TOOLS -> if (s.isVisualPageBased) {
                                                ReaderToolButton(Icons.Rounded.PictureAsPdf, "PDF", readerInk) { showPdfToolsSheet = true }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modular Upgraded Sheets from EbookReaderSheets.kt
    if (showTocSheet && session != null) {
        TocNavigationSheet(
            session = session!!,
            currentChapterIndex = chapterIndex,
            onJumpToChapter = { target ->
                chapterIndex = target
                pageInChapter = 0
            },
            onDismiss = { showTocSheet = false }
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            settings = settings,
            isPerBookEnabled = isPerBookEnabled,
            isEpub = session?.format == BookFormat.EPUB,
            onTogglePerBook = { enabled ->
                scope.launch { readingEngine.setPerBookEnabled(bookId, enabled) }
            },
            onUpdate = ::updateActiveSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showAnnotationsSheet) {
        AnnotationsManagerSheet(
            bookId = bookId,
            bookTitle = session?.title ?: node.name,
            chapterIndex = chapterIndex,
            pageIndex = pageInChapter,
            selectedExcerpt = selectedExcerpt,
            bookmarks = bookBookmarks,
            highlights = bookHighlights,
            notes = bookNotes,
            annotationEngine = annotationEngine,
            scope = scope,
            onJumpTo = { chIdx, pgIdx ->
                chapterIndex = chIdx
                pageInChapter = pgIdx
            },
            onNotify = onNotify,
            onDismiss = { showAnnotationsSheet = false }
        )
    }

    if (showIntelSheet) {
        IntelligenceToolSheet(
            settings = settings,
            intelligenceEngine = intelligenceEngine,
            availableVoices = availableVoices,
            initialQuery = dictQuery,
            initialTranslateText = transInput,
            isVisualPageBased = session?.isVisualPageBased == true,
            visualBitmap = visualBitmap,
            ocrText = ocrText,
            onOcrTextChanged = { ocrText = it },
            onUpdateSettings = ::updateActiveSettings,
            onSaveOcrNote = { text ->
                scope.launch {
                    annotationEngine.addNote(bookId, chapterIndex, pageInChapter, "OCR Page ${chapterIndex + 1}", text)
                    onNotify("OCR text saved as note", false)
                }
            },
            onNotify = onNotify,
            scope = scope,
            onDismiss = { showIntelSheet = false }
        )
    }

    if (showPdfToolsSheet && session?.isVisualPageBased == true) {
        PdfToolsSheet(
            settings = settings,
            zoomScale = zoomScale,
            onZoomChange = { zoomScale = it },
            onRunOcrReflow = { runOcrForCurrentPage() },
            onUpdateSettings = ::updateActiveSettings,
            onDismiss = { showPdfToolsSheet = false }
        )
    }

    if (showSearchSheet && session != null) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("Search Book", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Keyword or phrase") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { scope.launch { searchHits = session!!.searchText(searchQuery) } }) {
                        Text("Find")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                    items(searchHits) { hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chapterIndex = hit.chapterIndex
                                    pageInChapter = 0
                                    showSearchSheet = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(hit.chapterTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(hit.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderParagraphBlock(
    para: BookParagraph,
    session: BookDocumentSession,
    settings: ReaderSettings,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    ink: Color,
    muted: Color,
    highlightSentence: String,
    onLongSelect: (String) -> Unit
) {
    if (!para.imagePath.isNullOrBlank()) {
        var bmp by remember(para.imagePath) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(para.imagePath) {
            bmp = session.loadImageResource(para.imagePath)
        }
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Book illustration",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .padding(vertical = 6.dp)
            )
        }
        return
    }

    val baseSize = (settings.fontSizeSp * settings.textScaleFactor).coerceIn(11f, 38f)
    val effectiveSize = when {
        para.isHeading && para.headingLevel == 1 -> baseSize * 1.45f
        para.isHeading && para.headingLevel == 2 -> baseSize * 1.25f
        para.isHeading -> baseSize * 1.12f
        para.isCode -> baseSize * 0.88f
        else -> baseSize
    }
    val hlStart = if (highlightSentence.isNotBlank()) para.text.indexOf(highlightSentence, ignoreCase = true) else -1
    val annotated = remember(para.text, hlStart, highlightSentence.length, ink) {
        if (hlStart >= 0) {
            buildAnnotatedString {
                append(para.text)
                addStyle(
                    SpanStyle(background = Color(0x55FFB300), color = ink),
                    start = hlStart,
                    end = (hlStart + highlightSentence.length).coerceAtMost(para.text.length)
                )
            }
        } else {
            buildAnnotatedString { append(para.text) }
        }
    }
    val indentDp = if (para.isHeading || para.isCode) 0 else settings.firstLineIndentDp
    val paraPadStart = when {
        para.isQuote -> 12.dp
        para.isHeading || para.isCode -> 0.dp
        else -> settings.paragraphIndentDp.dp
    }

    Text(
        text = annotated,
        fontFamily = if (para.isCode) FontFamily.Monospace else fontFamily,
        fontSize = effectiveSize.sp,
        lineHeight = (effectiveSize * settings.lineHeightMultiplier).sp,
        letterSpacing = settings.letterSpacingSp.sp,
        fontWeight = if (para.isHeading || para.isBold) FontWeight.Bold else fontWeight,
        fontStyle = if (para.isQuote || para.isItalic) FontStyle.Italic else FontStyle.Normal,
        textAlign = if (para.isHeading) TextAlign.Start else textAlign,
        style = MaterialTheme.typography.bodyLarge.copy(
            hyphens = if (settings.hyphenationEnabled) Hyphens.Auto else Hyphens.None,
            textIndent = TextIndent(firstLine = indentDp.sp)
        ),
        color = if (para.isQuote) muted else ink,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = paraPadStart)
            .pointerInput(para.text) {
                detectTapGestures(onLongPress = { onLongSelect(para.text) })
            }
    )
}

@Composable
private fun ReaderToolButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}
