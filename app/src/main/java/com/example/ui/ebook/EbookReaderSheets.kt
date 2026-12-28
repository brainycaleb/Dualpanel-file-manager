package com.example.ui.ebook

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ebook.AnnotationEngine
import com.example.data.ebook.AnnotationExportFormat
import com.example.data.ebook.BookBookmark
import com.example.data.ebook.BookDocumentSession
import com.example.data.ebook.BookHighlight
import com.example.data.ebook.BookNote
import com.example.data.ebook.DictionaryDefinition
import com.example.data.ebook.DictionaryProvider
import com.example.data.ebook.HighlightColor
import com.example.data.ebook.IntelligenceEngine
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
import com.example.data.ebook.TranslationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TocNavigationSheet(
    session: BookDocumentSession,
    currentChapterIndex: Int,
    onJumpToChapter: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var pageInput by remember { mutableStateOf("${currentChapterIndex + 1}") }
    var pct by remember { mutableFloatStateOf((currentChapterIndex + 1).toFloat() / session.chapterCount.coerceAtLeast(1).toFloat()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Navigation & Contents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Jump to specific page/chapter number + Percentage jump
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter(Char::isDigit).take(5) },
                    label = { Text(if (session.isVisualPageBased) "Go to page (1-${session.chapterCount})" else "Go to section (1-${session.chapterCount})") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    val target = (pageInput.toIntOrNull() ?: 1) - 1
                    onJumpToChapter(target.coerceIn(0, (session.chapterCount - 1).coerceAtLeast(0)))
                    onDismiss()
                }) { Text("Go") }
            }

            Column {
                Text("Jump by percentage: ${(pct * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = pct,
                        onValueChange = { pct = it },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val target = (pct * (session.chapterCount - 1).coerceAtLeast(0)).toInt()
                        onJumpToChapter(target)
                        onDismiss()
                    }) { Text("Jump") }
                }
            }

            HorizontalDivider()

            LazyColumn(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                items(session.toc) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onJumpToChapter(entry.chapterIndex)
                                onDismiss()
                            }
                            .padding(vertical = 11.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (entry.chapterIndex == currentChapterIndex) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${entry.chapterIndex + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    settings: ReaderSettings,
    isPerBookEnabled: Boolean,
    isEpub: Boolean,
    onTogglePerBook: (Boolean) -> Unit,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val customBgSwatches = listOf(0xFFF7F2E7L, 0xFFFAF8F5L, 0xFFEFE4C8L, 0xFF1E222BL, 0xFF1B140EL, 0xFF000000L, 0xFFE8F1E8L)
    val customInkSwatches = listOf(0xFF2B2118L, 0xFF121212L, 0xFF3E2E1EL, 0xFFE4E7ECL, 0xFFEFE3CFL, 0xFFC5E1A5L)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reader Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                FilterChip(
                    selected = isPerBookEnabled,
                    onClick = { onTogglePerBook(!isPerBookEnabled) },
                    label = { Text(if (isPerBookEnabled) "Per-Book" else "Global") }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf("Theme", "Type & Layout", "Controls").forEachIndexed { idx, label ->
                    Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, maxLines = 1) })
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    0 -> {
                        Text("Color Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdate { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label) }
                                )
                            }
                        }

                        Text("Custom Background Color", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            customBgSwatches.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (settings.customBgColorHex == hex && settings.themeMode == ReaderThemeMode.CUSTOM) 3.dp else 1.dp,
                                            color = if (settings.customBgColorHex == hex && settings.themeMode == ReaderThemeMode.CUSTOM) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdate { it.copy(themeMode = ReaderThemeMode.CUSTOM, customBgColorHex = hex) }
                                        }
                                )
                            }
                        }

                        Text("Custom Text Color", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            customInkSwatches.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (settings.customTextColorHex == hex && settings.themeMode == ReaderThemeMode.CUSTOM) 3.dp else 1.dp,
                                            color = if (settings.customTextColorHex == hex && settings.themeMode == ReaderThemeMode.CUSTOM) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdate { it.copy(themeMode = ReaderThemeMode.CUSTOM, customTextColorHex = hex) }
                                        }
                                )
                            }
                        }

                        HorizontalDivider()
                        ToggleRow("Auto Screen Brightness", settings.autoBrightness) { v -> onUpdate { it.copy(autoBrightness = v) } }
                        if (!settings.autoBrightness) {
                            Text(
                                "Brightness Override: ${if (settings.brightnessOverride < 0f) "System" else "${(settings.brightnessOverride * 100).toInt()}%"}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Slider(
                                value = if (settings.brightnessOverride < 0f) 0.5f else settings.brightnessOverride,
                                onValueChange = { v -> onUpdate { it.copy(brightnessOverride = v.coerceIn(0.05f, 1f)) } }
                            )
                            TextButton(onClick = { onUpdate { it.copy(brightnessOverride = -1f) } }) { Text("Reset to System Brightness") }
                        }
                        ToggleRow("Keep Screen Awake", settings.keepScreenOn) { v -> onUpdate { it.copy(keepScreenOn = v) } }
                        ToggleRow("Low-Power Reading Mode (reduces animations)", settings.lowPowerMode) { v -> onUpdate { it.copy(lowPowerMode = v) } }
                    }

                    1 -> {
                        Text("Reading Flow", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderPageMode.entries.forEach { pm ->
                                FilterChip(selected = settings.pageMode == pm, onClick = { onUpdate { it.copy(pageMode = pm) } }, label = { Text(pm.label) })
                            }
                        }
                        Text("Font Family & Alignment", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderFontFamily.entries.forEach { ff ->
                                FilterChip(selected = settings.fontFamily == ff, onClick = { onUpdate { it.copy(fontFamily = ff) } }, label = { Text(ff.label) })
                            }
                            ReaderTextAlign.entries.forEach { ta ->
                                FilterChip(selected = settings.textAlign == ta, onClick = { onUpdate { it.copy(textAlign = ta) } }, label = { Text(ta.label) })
                            }
                        }

                        LabeledSlider("Font Size", "${settings.fontSizeSp.toInt()} sp", settings.fontSizeSp, 11f..34f) { v -> onUpdate { it.copy(fontSizeSp = v) } }
                        LabeledSlider("Text Scaling", "${"%.2f".format(settings.textScaleFactor)}x", settings.textScaleFactor, 0.8f..1.4f) { v -> onUpdate { it.copy(textScaleFactor = v) } }
                        LabeledSlider("Font Weight", "${settings.fontWeight}", settings.fontWeight.toFloat(), 300f..800f) { v -> onUpdate { it.copy(fontWeight = (v / 100f).toInt() * 100) } }
                        LabeledSlider("Line Height", "${"%.2f".format(settings.lineHeightMultiplier)}x", settings.lineHeightMultiplier, 1.15f..2.25f) { v -> onUpdate { it.copy(lineHeightMultiplier = v) } }
                        LabeledSlider("Paragraph Spacing", "${settings.paragraphSpacingDp} dp", settings.paragraphSpacingDp.toFloat(), 0f..28f) { v -> onUpdate { it.copy(paragraphSpacingDp = v.toInt()) } }
                        LabeledSlider("Letter Spacing", "${"%.2f".format(settings.letterSpacingSp)} sp", settings.letterSpacingSp, -0.5f..2.5f) { v -> onUpdate { it.copy(letterSpacingSp = v) } }
                        LabeledSlider("Word Spacing", "${"%.1f".format(settings.wordSpacingSp)} sp", settings.wordSpacingSp, 0f..6f) { v -> onUpdate { it.copy(wordSpacingSp = v) } }
                        LabeledSlider("Horizontal Margins", "${settings.horizontalMarginDp} dp", settings.horizontalMarginDp.toFloat(), 4f..52f) { v -> onUpdate { it.copy(horizontalMarginDp = v.toInt()) } }
                        LabeledSlider("Vertical Margins", "${settings.verticalMarginDp} dp", settings.verticalMarginDp.toFloat(), 4f..44f) { v -> onUpdate { it.copy(verticalMarginDp = v.toInt()) } }
                        LabeledSlider("First-Line Indent", "${settings.firstLineIndentDp} dp", settings.firstLineIndentDp.toFloat(), 0f..40f) { v -> onUpdate { it.copy(firstLineIndentDp = v.toInt()) } }
                        LabeledSlider("Paragraph Indent", "${settings.paragraphIndentDp} dp", settings.paragraphIndentDp.toFloat(), 0f..36f) { v -> onUpdate { it.copy(paragraphIndentDp = v.toInt()) } }
                        LabeledSlider("Max Page Width", "${settings.maxPageWidthDp} dp", settings.maxPageWidthDp.toFloat(), 340f..1100f) { v -> onUpdate { it.copy(maxPageWidthDp = v.toInt()) } }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = settings.columnCount == 1, onClick = { onUpdate { it.copy(columnCount = 1, twoPageSpread = false) } }, label = { Text("1 Column") })
                            FilterChip(selected = settings.columnCount == 2, onClick = { onUpdate { it.copy(columnCount = 2) } }, label = { Text("2 Columns") })
                            FilterChip(selected = settings.twoPageSpread, onClick = { onUpdate { it.copy(twoPageSpread = !it.twoPageSpread) } }, label = { Text("2-Page Spread") })
                        }
                        ToggleRow("Landscape Dual-Page Mode", settings.landscapeDualPage) { v -> onUpdate { it.copy(landscapeDualPage = v) } }
                        ToggleRow("Hyphenation", settings.hyphenationEnabled) { v -> onUpdate { it.copy(hyphenationEnabled = v) } }
                        ToggleRow("Ligatures & Kerning", settings.ligaturesEnabled) { v -> onUpdate { it.copy(ligaturesEnabled = v) } }

                        if (isEpub) {
                            HorizontalDivider()
                            ToggleRow("Override Publisher Formatting", settings.overridePublisherFormatting) { v -> onUpdate { it.copy(overridePublisherFormatting = v) } }
                            OutlinedTextField(
                                value = settings.customEpubCss,
                                onValueChange = { css -> onUpdate { it.copy(customEpubCss = css) } },
                                label = { Text("Custom EPUB CSS notes/rules") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    2 -> {
                        Text("Page Turn & Gestures", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderPageTransition.entries.forEach { t ->
                                FilterChip(selected = settings.pageTransition == t, onClick = { onUpdate { it.copy(pageTransition = t) } }, label = { Text(t.label) })
                            }
                        }
                        ToggleRow("Tap Zones Enabled", settings.tapZonesEnabled) { v -> onUpdate { it.copy(tapZonesEnabled = v) } }
                        if (settings.tapZonesEnabled) {
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ReaderTapZonePreset.entries.forEach { p ->
                                    FilterChip(selected = settings.tapZonePreset == p, onClick = { onUpdate { it.copy(tapZonePreset = p) } }, label = { Text(p.label) })
                                }
                            }
                        }
                        ToggleRow("Swipe to Turn Pages", settings.swipeTurnEnabled) { v -> onUpdate { it.copy(swipeTurnEnabled = v) } }
                        Text("Vertical Swipe Gesture", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderSwipeAction.entries.forEach { a ->
                                FilterChip(selected = settings.verticalSwipeAction == a, onClick = { onUpdate { it.copy(verticalSwipeAction = a) } }, label = { Text(a.label) })
                            }
                        }
                        ToggleRow("Volume Buttons Turn Pages", settings.volumeKeyTurnPages) { v -> onUpdate { it.copy(volumeKeyTurnPages = v) } }
                        Text("One-Handed Reading Mode", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderOneHandedSide.entries.forEach { s ->
                                FilterChip(selected = settings.oneHandedSide == s, onClick = { onUpdate { it.copy(oneHandedSide = s) } }, label = { Text(s.label) })
                            }
                        }
                        Text("Orientation", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderOrientation.entries.forEach { o ->
                                FilterChip(selected = settings.orientation == o, onClick = { onUpdate { it.copy(orientation = o) } }, label = { Text(o.label) })
                            }
                        }
                        ToggleRow("Full-Screen Reading", settings.fullScreen) { v -> onUpdate { it.copy(fullScreen = v) } }
                        ToggleRow("Immersive System Bars", settings.immersiveMode) { v -> onUpdate { it.copy(immersiveMode = v) } }
                        ToggleRow("Show Minimal Page Footer", settings.showPageFooter) { v -> onUpdate { it.copy(showPageFooter = v) } }
                        ToggleRow("Auto Bookmark on Exit", settings.autoBookmarkOnExit) { v -> onUpdate { it.copy(autoBookmarkOnExit = v) } }
                        LabeledSlider("Interface Scale", "${"%.2f".format(settings.uiScaleFactor)}x", settings.uiScaleFactor, 0.85f..1.30f) { v -> onUpdate { it.copy(uiScaleFactor = v) } }

                        Text("Customize Bottom Toolbar", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReaderToolbarAction.entries.forEach { act ->
                                val selected = act in settings.toolbarActions
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdate { cur ->
                                            val next = if (selected && cur.toolbarActions.size > 2) cur.toolbarActions - act
                                            else if (!selected) cur.toolbarActions + act
                                            else cur.toolbarActions
                                            cur.copy(toolbarActions = next)
                                        }
                                    },
                                    label = { Text(act.label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationsManagerSheet(
    bookId: String,
    bookTitle: String,
    chapterIndex: Int,
    pageIndex: Int,
    selectedExcerpt: String,
    bookmarks: List<BookBookmark>,
    highlights: List<BookHighlight>,
    notes: List<BookNote>,
    annotationEngine: AnnotationEngine,
    scope: CoroutineScope,
    onJumpTo: (chapterIdx: Int, pageIdx: Int) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf(selectedExcerpt) }
    var newDesc by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(HighlightColor.AMBER) }
    var customHex by remember { mutableStateOf(0x66FF7043L) }
    var editingHighlightId by remember { mutableStateOf<String?>(null) }
    var editingNoteId by remember { mutableStateOf<String?>(null) }
    var exportFmt by remember { mutableStateOf(AnnotationExportFormat.MARKDOWN) }
    val customPalette = listOf(0x66FF7043L, 0x6626A69AL, 0x66D4E157L, 0x667E57C2L, 0x66FFA726L)

    val q = search.trim().lowercase()
    val filteredBm = bookmarks.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.description.lowercase().contains(q) }
    val filteredHl = highlights.filter { q.isEmpty() || it.excerpt.lowercase().contains(q) || it.note.lowercase().contains(q) }
    val filteredNotes = notes.filter { q.isEmpty() || it.noteText.lowercase().contains(q) || it.excerpt.lowercase().contains(q) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Highlights, Bookmarks & Notes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text("Search annotations…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                label = { Text(if (editingHighlightId != null) "Edit highlight text" else if (editingNoteId != null) "Edit note" else "Highlight passage, note, or bookmark label…") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newDesc,
                onValueChange = { newDesc = it },
                label = { Text("Optional note / bookmark description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HighlightColor.entries.forEach { hc ->
                    FilterChip(
                        selected = selectedColor == hc,
                        onClick = { selectedColor = hc },
                        label = { Text(hc.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            if (selectedColor == HighlightColor.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    customPalette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex).copy(alpha = 0.85f))
                                .border(if (customHex == hex) 2.5.dp else 1.dp, if (customHex == hex) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { customHex = hex }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            if (editingHighlightId != null) {
                                annotationEngine.updateHighlight(editingHighlightId!!, excerpt = newText, color = selectedColor, customColorHex = if (selectedColor == HighlightColor.CUSTOM) customHex else null, note = newDesc)
                                editingHighlightId = null
                                onNotify("Highlight updated", false)
                            } else {
                                annotationEngine.addHighlight(bookId, chapterIndex, pageIndex, newText, selectedColor, if (selectedColor == HighlightColor.CUSTOM) customHex else null, newDesc)
                                onNotify("Highlight saved", false)
                            }
                            newText = ""; newDesc = ""
                        }
                    },
                    enabled = newText.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text(if (editingHighlightId != null) "Update HL" else "Highlight") }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            if (editingNoteId != null) {
                                annotationEngine.updateNote(editingNoteId!!, newText)
                                editingNoteId = null
                                onNotify("Note updated", false)
                            } else {
                                annotationEngine.addNote(bookId, chapterIndex, pageIndex, selectedExcerpt, newText)
                                onNotify("Note saved", false)
                            }
                            newText = ""; newDesc = ""
                        }
                    },
                    enabled = newText.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text(if (editingNoteId != null) "Update Note" else "Save Note") }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            annotationEngine.addBookmark(bookId, chapterIndex, pageIndex, chapterIndex, newText.ifBlank { "Page ${chapterIndex + 1}" }, description = newDesc, snippet = selectedExcerpt)
                            newText = ""; newDesc = ""
                            onNotify("Bookmark saved", false)
                        }
                    }
                ) { Text("Pin") }
            }

            // Export bar (TXT / HTML / Markdown + Copy / Share)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnnotationExportFormat.entries.forEach { f ->
                    FilterChip(selected = exportFmt == f, onClick = { exportFmt = f }, label = { Text(f.label, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    val data = annotationEngine.exportAnnotations(bookTitle, bookId, exportFmt)
                    copyText(context, "Annotations", data)
                    onNotify("Copied as ${exportFmt.label}", false)
                }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy ${exportFmt.extension.uppercase()}")
                }
                TextButton(onClick = {
                    val data = annotationEngine.exportAnnotations(bookTitle, bookId, exportFmt)
                    sharePlainText(context, "$bookTitle Annotations", data)
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }

            HorizontalDivider()
            Text("Bookmarks (${filteredBm.size})", fontWeight = FontWeight.Bold)
            filteredBm.forEach { bm ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onJumpTo(bm.chapterIndex, bm.pageIndex); onDismiss() }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(bm.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        if (bm.description.isNotBlank()) Text(bm.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { scope.launch { annotationEngine.deleteBookmark(bm.id) } }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Text("Highlights (${filteredHl.size})", fontWeight = FontWeight.Bold)
            filteredHl.forEach { h ->
                Surface(color = Color(h.effectiveColorHex).copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.excerpt, maxLines = 3, style = MaterialTheme.typography.bodySmall)
                            if (h.note.isNotBlank()) Text("Note: ${h.note}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { sharePlainText(context, bookTitle, "\"${h.excerpt}\" — $bookTitle") }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share highlight", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = {
                            editingHighlightId = h.id
                            editingNoteId = null
                            newText = h.excerpt
                            newDesc = h.note
                            selectedColor = h.color
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit highlight", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { scope.launch { annotationEngine.deleteHighlight(h.id) } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete highlight", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Text("Notes (${filteredNotes.size})", fontWeight = FontWeight.Bold)
            filteredNotes.forEach { n ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n.noteText, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = {
                            editingNoteId = n.id
                            editingHighlightId = null
                            newText = n.noteText
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit note", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { scope.launch { annotationEngine.deleteNote(n.id) } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete note", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntelligenceToolSheet(
    settings: ReaderSettings,
    intelligenceEngine: IntelligenceEngine,
    availableVoices: List<String>,
    initialQuery: String,
    initialTranslateText: String,
    isVisualPageBased: Boolean,
    visualBitmap: Bitmap?,
    ocrText: String,
    onOcrTextChanged: (String) -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onSaveOcrNote: (String) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    scope: CoroutineScope,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var dictQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var dictResult by remember { mutableStateOf<DictionaryDefinition?>(null) }
    var dictError by remember { mutableStateOf<String?>(null) }
    var dictLoading by remember { mutableStateOf(false) }

    var transInput by remember(initialTranslateText) { mutableStateOf(initialTranslateText) }
    var detectedLang by remember(transInput) { mutableStateOf(intelligenceEngine.detectLanguage(transInput)) }
    var transResult by remember { mutableStateOf<TranslationResult?>(null) }
    var transError by remember { mutableStateOf<String?>(null) }
    var transLoading by remember { mutableStateOf(false) }
    var ocrLoading by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Dictionary, Language & TTS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Dictionary provider selector
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DictionaryProvider.entries.forEach { p ->
                    FilterChip(
                        selected = settings.dictionaryProvider == p,
                        onClick = { onUpdateSettings { it.copy(dictionaryProvider = p) } },
                        label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = dictQuery,
                    onValueChange = { dictQuery = it },
                    label = { Text("Look up word") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { if (dictQuery.isNotBlank()) intelligenceEngine.pronounceWord(dictQuery, settings.ttsRate, settings.ttsPitch) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Pronounce word")
                }
                Button(
                    onClick = {
                        dictLoading = true
                        dictError = null
                        scope.launch {
                            intelligenceEngine.lookupWord(dictQuery, settings.dictionaryProvider).fold(
                                onSuccess = { dictResult = it },
                                onFailure = { dictError = it.message }
                            )
                            dictLoading = false
                        }
                    },
                    enabled = dictQuery.isNotBlank() && !dictLoading
                ) { Text("Define") }
            }
            if (dictLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp))
            dictError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            dictResult?.let { res ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${res.word} ${res.phonetic}  •  ${res.source}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        res.definitions.forEach { d -> Text("• $d", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            HorizontalDivider()

            // Translation & Language detection
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Translation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Detected: ${detectedLang.uppercase()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                intelligenceEngine.supportedLanguages.forEach { (code, label) ->
                    FilterChip(
                        selected = settings.translateTargetLang == code,
                        onClick = { onUpdateSettings { it.copy(translateTargetLang = code) } },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            OutlinedTextField(
                value = transInput,
                onValueChange = { transInput = it },
                label = { Text("Word or passage to translate") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        transLoading = true
                        transError = null
                        scope.launch {
                            intelligenceEngine.translate(transInput, "auto", settings.translateTargetLang).fold(
                                onSuccess = { transResult = it },
                                onFailure = { transError = it.message }
                            )
                            transLoading = false
                        }
                    },
                    enabled = transInput.isNotBlank() && !transLoading
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Translate")
                }
                TextButton(onClick = { if (transInput.isNotBlank()) { copyText(context, "Passage", transInput); onNotify("Copied passage", false) } }) {
                    Text("Copy")
                }
                TextButton(onClick = { if (transInput.isNotBlank()) sharePlainText(context, "Shared passage", transInput) }) {
                    Text("Share")
                }
            }
            if (transLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp))
            transError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            transResult?.let { res ->
                Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("${res.sourceLang.uppercase()} → ${res.targetLang.uppercase()}: ${res.translated}", modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            HorizontalDivider()

            // TTS controls (Voice, Speed, Pitch, Background narration, Follow-along, Auto-scroll)
            Text("Narration & Text-to-Speech", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            LabeledSlider("Speech Speed", "${"%.1f".format(settings.ttsRate)}x", settings.ttsRate, 0.5f..2.2f) { v -> onUpdateSettings { it.copy(ttsRate = v) } }
            LabeledSlider("Speech Pitch", "${"%.1f".format(settings.ttsPitch)}x", settings.ttsPitch, 0.6f..1.6f) { v -> onUpdateSettings { it.copy(ttsPitch = v) } }
            ToggleRow("Background Narration", settings.ttsBackgroundNarration) { v -> onUpdateSettings { it.copy(ttsBackgroundNarration = v) } }
            ToggleRow("Follow-Along Highlighting", settings.ttsFollowAlongHighlight) { v -> onUpdateSettings { it.copy(ttsFollowAlongHighlight = v) } }
            ToggleRow("Auto-Scroll / Auto-Turn Page", settings.ttsAutoScroll) { v -> onUpdateSettings { it.copy(ttsAutoScroll = v) } }
            if (availableVoices.isNotEmpty()) {
                Text("Voice (${availableVoices.size} offline voices)", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = settings.ttsVoiceName.isBlank(), onClick = { onUpdateSettings { it.copy(ttsVoiceName = "") } }, label = { Text("Default") })
                    availableVoices.take(12).forEach { vName ->
                        FilterChip(
                            selected = settings.ttsVoiceName == vName,
                            onClick = { onUpdateSettings { it.copy(ttsVoiceName = vName) } },
                            label = { Text(vName.take(18), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (isVisualPageBased) {
                HorizontalDivider()
                Text("OCR for Scanned Documents (ML Kit)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Button(
                    onClick = {
                        val bmp = visualBitmap
                        if (bmp == null) { onNotify("Page still rendering", true); return@Button }
                        ocrLoading = true
                        scope.launch {
                            intelligenceEngine.recognizeText(bmp).fold(
                                onSuccess = {
                                    onOcrTextChanged(it)
                                    transInput = it.take(500)
                                },
                                onFailure = { onNotify(it.message ?: "OCR failed", true) }
                            )
                            ocrLoading = false
                        }
                    },
                    enabled = !ocrLoading
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extract Text (OCR)")
                }
                if (ocrLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp))
                if (ocrText.isNotBlank()) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(ocrText, style = MaterialTheme.typography.bodySmall, maxLines = 10, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { copyText(context, "OCR Text", ocrText); onNotify("Copied OCR text", false) }) { Text("Copy") }
                                TextButton(onClick = { intelligenceEngine.speak(ocrText, settings.ttsRate, settings.ttsPitch, settings.ttsVoiceName) }) { Text("Speak") }
                                TextButton(onClick = { onSaveOcrNote(ocrText) }) { Text("Save Note") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolsSheet(
    settings: ReaderSettings,
    zoomScale: Float,
    onZoomChange: (Float) -> Unit,
    onRunOcrReflow: () -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("PDF Studio Tools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Fit Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PdfFitMode.entries.forEach { fm ->
                    FilterChip(
                        selected = settings.pdfFitMode == fm,
                        onClick = { onUpdateSettings { it.copy(pdfFitMode = fm) } },
                        label = { Text(fm.label) }
                    )
                }
            }
            LabeledSlider("Zoom Level", "${(zoomScale * 100).toInt()}%", zoomScale, 1.0f..4.0f, onZoomChange)
            LabeledSlider("Crop Page Margins", "${(settings.pdfCropMarginPercent * 100).toInt()}%", settings.pdfCropMarginPercent, 0f..0.20f) { v ->
                onUpdateSettings { it.copy(pdfCropMarginPercent = v) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    onUpdateSettings { it.copy(pdfRotationDegrees = (it.pdfRotationDegrees + 90) % 360) }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rotate (${settings.pdfRotationDegrees}°)")
                }
                OutlinedButton(onClick = { onZoomChange(1f) }, modifier = Modifier.weight(1f)) { Text("Reset Zoom") }
            }
            ToggleRow("PDF Night Mode (Invert Pages)", settings.pdfNightMode) { v -> onUpdateSettings { it.copy(pdfNightMode = v) } }
            ToggleRow("Two-Page PDF Viewing", settings.pdfTwoPageView) { v -> onUpdateSettings { it.copy(pdfTwoPageView = v) } }
            ToggleRow("PDF Reflow Mode (OCR Text View)", settings.pdfReflowMode) { v ->
                onUpdateSettings { it.copy(pdfReflowMode = v) }
                if (v) onRunOcrReflow()
            }
            Button(onClick = { onRunOcrReflow(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Extract Page Text / Run OCR")
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onValueChange, valueRange = range)
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun sharePlainText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
