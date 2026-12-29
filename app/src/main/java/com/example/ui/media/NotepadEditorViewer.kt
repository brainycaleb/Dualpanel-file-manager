package com.example.ui.media

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.PaneVaultBrowserMode
import com.example.ui.components.PaneVaultFileBrowserDialog
import com.example.ui.components.resolvePaneVaultNodeToUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.ExperimentalFoundationApi
import com.example.R
import com.example.data.EditorTab
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch

@Composable
fun TextCodeEditorViewer(
    node: FileNode,
    initialContent: String,
    isReadOnly: Boolean,
    tabs: List<EditorTab> = emptyList(),
    activeTabId: String = node.id,
    onSelectTab: (String) -> Unit = {},
    onCloseTab: (String) -> Unit = {},
    onTabContentChange: (String, String) -> Unit = { _, _ -> },
    onToggleWordWrap: (String) -> Unit = {},
    onSave: (FileNode, String) -> Unit,
    onShare: (FileNode) -> Unit,
    onClose: () -> Unit,
    workspaceFiles: List<FileNode> = emptyList(),
    onOpenFileNode: ((FileNode) -> Unit)? = null,
    onOpenUri: ((Uri) -> Unit)? = null,
    onCreateNewLanguageFile: ((SupportedCodeLanguage, String) -> Unit)? = null,
    onSwitchToHex: ((FileNode) -> Unit)? = null
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var showOpenBrowser by remember { mutableStateOf(false) }
    var languageOverrides by remember { mutableStateOf<Map<String, SupportedCodeLanguage>>(emptyMap()) }
    var showLanguagePickerDialog by remember { mutableStateOf(false) }
    var languageDialogCreatesNewFile by remember { mutableStateOf(false) }
    var showOpenFileDialog by remember { mutableStateOf(false) }

    val effectiveTabs = remember(tabs, node.id, initialContent, isReadOnly) {
        tabs.ifEmpty {
            listOf(
                EditorTab(
                    id = node.id,
                    node = node,
                    content = initialContent,
                    originalContent = initialContent,
                    isReadOnly = isReadOnly
                )
            )
        }
    }
    val currentTab = remember(effectiveTabs, activeTabId) {
        effectiveTabs.firstOrNull { it.id == activeTabId } ?: effectiveTabs.first()
    }

    var fieldValue by remember(currentTab.id) {
        mutableStateOf(TextFieldValue(currentTab.content))
    }
    // Keep external tab reload synced when tab content was saved cleanly
    LaunchedEffect(currentTab.originalContent, currentTab.id) {
        if (currentTab.content == currentTab.originalContent && fieldValue.text != currentTab.content) {
            fieldValue = TextFieldValue(currentTab.content, fieldValue.selection)
        }
    }

    var undoStack by remember(currentTab.id) { mutableStateOf<List<String>>(emptyList()) }
    var redoStack by remember(currentTab.id) { mutableStateOf<List<String>>(emptyList()) }

    var isEditing by remember(currentTab.id) { mutableStateOf(!currentTab.isReadOnly) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var useRegex by remember { mutableStateOf(false) }
    var currentMatchIndex by remember { mutableIntStateOf(0) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var editorFontSizeSp by remember { mutableFloatStateOf(13.5f) }

    val listState = rememberLazyListState()
    val editorScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val rootFocusRequester = remember { FocusRequester() }
    @OptIn(ExperimentalFoundationApi::class)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var lastTextLayout by remember(currentTab.id) { mutableStateOf<TextLayoutResult?>(null) }
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val darkSurface = isSystemInDarkTheme() ||
        MaterialTheme.colorScheme.background.red < 0.35f

    val palette = remember(darkSurface, MaterialTheme.colorScheme) {
        if (darkSurface) {
            SyntaxPalette(
                normal = Color(0xFFE2E8F0),
                keyword = Color(0xFF93C5FD),
                stringLiteral = Color(0xFF86EFAC),
                number = Color(0xFFFCD34D),
                comment = Color(0xFF94A3B8),
                tagOrType = Color(0xFF5EEAD4),
                punctuation = Color(0xFFC4B5FD),
                searchMatchBg = Color(0x55FACC15),
                activeMatchBg = Color(0xAAFB923C)
            )
        } else {
            SyntaxPalette(
                normal = Color(0xFF0F172A),
                keyword = Color(0xFF1D4ED8),
                stringLiteral = Color(0xFF15803D),
                number = Color(0xFFB45309),
                comment = Color(0xFF64748B),
                tagOrType = Color(0xFF0F766E),
                punctuation = Color(0xFF6D28D9),
                searchMatchBg = Color(0x66FDE047),
                activeMatchBg = Color(0xAAFB923C)
            )
        }
    }

    val text = fieldValue.text
    val lines = remember(text) { text.lines() }
    val matches = remember(text, findQuery, matchCase, useRegex) {
        findTextMatches(text, findQuery, matchCase, useRegex)
    }
    val safeMatchIdx = if (matches.isEmpty()) -1 else currentMatchIndex.coerceIn(0, matches.lastIndex)
    val (cursorLine, cursorCol) = remember(text, fieldValue.selection) {
        computeLineAndColumn(text, fieldValue.selection.start)
    }
    val activeLanguage = remember(currentTab.id, currentTab.node.extension, languageOverrides) {
        languageOverrides[currentTab.id] ?: findLanguageForExtension(currentTab.node.extension)
    }
    val languageLabel = activeLanguage.label
    val activeSyntaxExt = activeLanguage.defaultExt

    fun pushEdit(nextText: String, selection: TextRange = TextRange(nextText.length)) {
        if (nextText != fieldValue.text) {
            undoStack = (undoStack + fieldValue.text).takeLast(35)
            redoStack = emptyList()
            fieldValue = TextFieldValue(nextText, selection)
            onTabContentChange(currentTab.id, nextText)
        } else {
            fieldValue = TextFieldValue(nextText, selection)
        }
    }

    fun performUndo() {
        val prev = undoStack.lastOrNull() ?: return
        undoStack = undoStack.dropLast(1)
        redoStack = (redoStack + fieldValue.text).takeLast(35)
        fieldValue = TextFieldValue(prev, TextRange(prev.length))
        onTabContentChange(currentTab.id, prev)
    }

    fun performRedo() {
        val next = redoStack.lastOrNull() ?: return
        redoStack = redoStack.dropLast(1)
        undoStack = (undoStack + fieldValue.text).takeLast(35)
        fieldValue = TextFieldValue(next, TextRange(next.length))
        onTabContentChange(currentTab.id, next)
    }

    fun jumpToMatch(index: Int) {
        if (matches.isEmpty()) return
        val wrapped = ((index % matches.size) + matches.size) % matches.size
        currentMatchIndex = wrapped
        val match = matches[wrapped]
        fieldValue = fieldValue.copy(selection = TextRange(match.start, match.endExclusive))
        val (lineNum, _) = computeLineAndColumn(text, match.start)
        scope.launch {
            listState.animateScrollToItem((lineNum - 2).coerceAtLeast(0))
        }
    }

    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    @OptIn(ExperimentalFoundationApi::class)
    LaunchedEffect(fieldValue.selection, isEditing, imeBottomPx, lastTextLayout) {
        if (!isEditing) return@LaunchedEffect
        val layout = lastTextLayout ?: return@LaunchedEffect
        val safeOffset = fieldValue.selection.end.coerceIn(0, layout.layoutInput.text.length)
        val rect = layout.getCursorRect(safeOffset)
        val padded = Rect(
            left = rect.left,
            top = (rect.top - 24f).coerceAtLeast(0f),
            right = rect.right + 16f,
            bottom = rect.bottom + 56f
        )
        runCatching { bringIntoViewRequester.bringIntoView(padded) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ctrl = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.key == Key.Escape -> {
                        when {
                            showGoToLineDialog -> showGoToLineDialog = false
                            showFindBar -> showFindBar = false
                            else -> onClose()
                        }
                        true
                    }
                    ctrl && event.key == Key.S -> {
                        if (!currentTab.isReadOnly && currentTab.isDirty) {
                            onSave(currentTab.node, text)
                        }
                        true
                    }
                    ctrl && (event.key == Key.F || event.key == Key.H) -> {
                        showFindBar = true
                        true
                    }
                    ctrl && event.key == Key.G -> {
                        showGoToLineDialog = true
                        true
                    }
                    ctrl && event.key == Key.Z && !event.isShiftPressed -> {
                        if (!currentTab.isReadOnly) performUndo()
                        true
                    }
                    ctrl && (event.key == Key.Y || (event.key == Key.Z && event.isShiftPressed)) -> {
                        if (!currentTab.isReadOnly) performRedo()
                        true
                    }
                    ctrl && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> {
                        editorFontSizeSp = (editorFontSizeSp + 1.5f).coerceIn(9f, 30f)
                        true
                    }
                    ctrl && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                        editorFontSizeSp = (editorFontSizeSp - 1.5f).coerceIn(9f, 30f)
                        true
                    }
                    event.key == Key.F3 && findQuery.isNotBlank() && matches.isNotEmpty() -> {
                        jumpToMatch(if (event.isShiftPressed) currentMatchIndex - 1 else currentMatchIndex + 1)
                        true
                    }
                    else -> false
                }
            }
    ) {
        // Primary Toolbar
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactToolbar = maxWidth < 380.dp
            var showToolbarMenu by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = if (isCompactToolbar) 2.dp else 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentTab.isDirty) "${currentTab.node.name} •" else currentTab.node.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val parentFolder = remember(currentTab.node.path, currentTab.isNewUnsaved) {
                        if (currentTab.isNewUnsaved) {
                            currentTab.node.path.substringBeforeLast('/').substringAfterLast('/').ifBlank { "current folder" }
                        } else {
                            null
                        }
                    }
                    Text(
                        text = if (parentFolder != null) {
                            "Unsaved • Save to $parentFolder • $languageLabel"
                        } else {
                            "$languageLabel • ${lines.size} lines • ${(editorFontSizeSp / 13.5f * 100).toInt()}%"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (parentFolder != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!currentTab.isReadOnly && !isCompactToolbar) {
                    IconButton(
                        onClick = { performUndo() },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = { performRedo() },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.testTag("editor_redo_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                }
                if (!currentTab.isReadOnly) {
                    IconButton(
                        onClick = {
                            onSave(currentTab.node, text)
                        },
                        enabled = currentTab.isDirty,
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Save,
                            contentDescription = stringResource(R.string.cd_save),
                            tint = if (currentTab.isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (isCompactToolbar) {
                    Box {
                        IconButton(onClick = { showToolbarMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Editor actions")
                        }
                        DropdownMenu(expanded = showToolbarMenu, onDismissRequest = { showToolbarMenu = false }) {
                            if (!currentTab.isReadOnly) {
                                DropdownMenuItem(
                                    text = { Text("Undo") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null) },
                                    enabled = undoStack.isNotEmpty(),
                                    onClick = {
                                        showToolbarMenu = false
                                        performUndo()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Redo") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = null) },
                                    enabled = redoStack.isNotEmpty(),
                                    onClick = {
                                        showToolbarMenu = false
                                        performRedo()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_share)) },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showToolbarMenu = false
                                    onShare(currentTab.node)
                                }
                            )
                        }
                    }
                } else {
                    IconButton(onClick = { onShare(currentTab.node) }) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
                    }
                }
            }
        }

        // Notepad++ Quick Action Tools Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!currentTab.isReadOnly) {
                FilterChip(
                    selected = isEditing,
                    onClick = { isEditing = !isEditing },
                    leadingIcon = {
                        Icon(
                            if (isEditing) Icons.Rounded.Edit else Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (isEditing) "Edit" else "Syntax", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("editor_mode_toggle")
                )
            }
            FilterChip(
                selected = languageOverrides.containsKey(currentTab.id),
                onClick = {
                    languageDialogCreatesNewFile = false
                    showLanguagePickerDialog = true
                },
                leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(languageLabel, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("editor_language_chip")
            )
            if (onOpenUri != null || (onOpenFileNode != null && workspaceFiles.isNotEmpty())) {
                FilterChip(
                    selected = false,
                    onClick = {
                        if (onOpenFileNode != null && workspaceFiles.isNotEmpty()) {
                            showOpenFileDialog = true
                        } else {
                            showOpenBrowser = true
                        }
                    },
                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Open", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("editor_open_file_btn")
                )
            }
            if (onCreateNewLanguageFile != null) {
                FilterChip(
                    selected = false,
                    onClick = {
                        languageDialogCreatesNewFile = true
                        showLanguagePickerDialog = true
                    },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("New", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("editor_new_file_btn")
                )
            }
            if (onSwitchToHex != null) {
                FilterChip(
                    selected = false,
                    onClick = { onSwitchToHex(currentTab.node) },
                    leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Hex", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("editor_switch_hex_btn")
                )
            }
            FilterChip(
                selected = showFindBar,
                onClick = { showFindBar = !showFindBar },
                leadingIcon = { Icon(Icons.Rounded.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Find & Replace", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("editor_find_btn")
            )
            FilterChip(
                selected = false,
                onClick = { showGoToLineDialog = true },
                leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Go To Line", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("editor_goto_btn")
            )
            FilterChip(
                selected = currentTab.wordWrap,
                onClick = { onToggleWordWrap(currentTab.id) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.WrapText, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Wrap", style = MaterialTheme.typography.labelSmall) }
            )
            IconButton(
                onClick = { editorFontSizeSp = (editorFontSizeSp - 1.5f).coerceIn(9f, 30f) },
                modifier = Modifier.testTag("editor_zoom_out_btn")
            ) {
                Icon(Icons.Rounded.ZoomOut, contentDescription = "Decrease font size", modifier = Modifier.size(18.dp))
            }
            Text(
                text = "${editorFontSizeSp.toInt()}sp",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                modifier = Modifier
                    .clickable { editorFontSizeSp = 13.5f }
                    .padding(horizontal = 4.dp)
            )
            IconButton(
                onClick = { editorFontSizeSp = (editorFontSizeSp + 1.5f).coerceIn(9f, 30f) },
                modifier = Modifier.testTag("editor_zoom_in_btn")
            ) {
                Icon(Icons.Rounded.ZoomIn, contentDescription = "Increase font size", modifier = Modifier.size(18.dp))
            }
        }

        // Multi-Tab Strip
        if (effectiveTabs.size > 1 || tabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                effectiveTabs.forEach { tab ->
                    val selected = tab.id == currentTab.id
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectTab(tab.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (tab.isDirty) "${tab.node.name} •" else tab.node.name,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp)
                            )
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close tab ${tab.node.name}", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Find & Replace Bar
        AnimatedVisibility(visible = showFindBar) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            currentMatchIndex = 0
                        },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_find_input")
                    )
                    Text(
                        text = if (findQuery.isEmpty()) "0/0"
                        else if (matches.isEmpty()) "0/0"
                        else "${safeMatchIdx + 1}/${matches.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(onClick = { jumpToMatch(currentMatchIndex - 1) }, enabled = matches.isNotEmpty()) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { jumpToMatch(currentMatchIndex + 1) }, enabled = matches.isNotEmpty()) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                    }
                }
                if (!currentTab.isReadOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_replace_input")
                        )
                        OutlinedButton(
                            enabled = safeMatchIdx in matches.indices,
                            onClick = {
                                val m = matches[safeMatchIdx]
                                val updated = text.replaceRange(m.start, m.endExclusive, replaceQuery)
                                pushEdit(updated, TextRange(m.start + replaceQuery.length))
                            }
                        ) {
                            Text("Replace", maxLines = 1)
                        }
                        Button(
                            enabled = matches.isNotEmpty(),
                            onClick = {
                                val regex = runCatching {
                                    val opts = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
                                    if (useRegex) Regex(findQuery, opts) else Regex(Regex.escape(findQuery), opts)
                                }.getOrNull() ?: return@Button
                                val updated = if (useRegex) {
                                    regex.replace(text, replaceQuery)
                                } else {
                                    regex.replace(text) { replaceQuery }
                                }
                                pushEdit(updated)
                            }
                        ) {
                            Text("All", maxLines = 1)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = matchCase,
                        onClick = { matchCase = !matchCase },
                        label = { Text("Match Case (Aa)", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = useRegex,
                        onClick = { useRegex = !useRegex },
                        label = { Text("Regex (.*)", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Editor / Highlighted Syntax View Canvas (with Pinch-to-Zoom font size!)
        val zoomModifier = Modifier.pointerInput(Unit) {
            detectTransformGestures { _, _, zoom, _ ->
                if (zoom != 1f) {
                    editorFontSizeSp = (editorFontSizeSp * zoom).coerceIn(9f, 30f)
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .then(zoomModifier)
        ) {
            val hScroll = rememberScrollState()
            if (isEditing && !currentTab.isReadOnly) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(editorScrollState)
                        .then(if (!currentTab.wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    // Line Numbers Gutter
                    Column(
                        modifier = Modifier.padding(end = 10.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        lines.forEachIndexed { idx, _ ->
                            val isCursorLine = (idx + 1) == cursorLine
                            Text(
                                text = (idx + 1).toString().padStart(3, ' '),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = mono,
                                    fontSize = editorFontSizeSp.sp,
                                    lineHeight = (editorFontSizeSp * 1.45f).sp,
                                    fontWeight = if (isCursorLine) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isCursorLine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    @OptIn(ExperimentalFoundationApi::class)
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { next ->
                            // Smart auto-indent when pressing Enter
                            val insertedNewline = next.text.length == fieldValue.text.length + 1 &&
                                next.selection.start > 0 &&
                                next.text[next.selection.start - 1] == '\n'
                            if (insertedNewline) {
                                val cursorPos = next.selection.start
                                val before = next.text.substring(0, cursorPos - 1)
                                val prevLine = before.substringAfterLast('\n')
                                val indent = prevLine.takeWhile { it == ' ' || it == '\t' }
                                if (indent.isNotEmpty()) {
                                    val withIndent = buildString {
                                        append(next.text.substring(0, cursorPos))
                                        append(indent)
                                        append(next.text.substring(cursorPos))
                                    }
                                    pushEdit(withIndent, TextRange(cursorPos + indent.length))
                                    return@BasicTextField
                                }
                            }
                            if (next.text != fieldValue.text) {
                                undoStack = (undoStack + fieldValue.text).takeLast(35)
                                redoStack = emptyList()
                                onTabContentChange(currentTab.id, next.text)
                            }
                            fieldValue = next
                        },
                        onTextLayout = { lastTextLayout = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = mono,
                            fontSize = editorFontSizeSp.sp,
                            lineHeight = (editorFontSizeSp * 1.45f).sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .then(if (currentTab.wordWrap) Modifier.weight(1f) else Modifier.widthIn(min = 900.dp))
                            .bringIntoViewRequester(bringIntoViewRequester)
                            .testTag("editor_text_field")
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!currentTab.wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    itemsIndexed(lines) { idx, line ->
                        val annotated = remember(line, activeSyntaxExt, palette, findQuery, matchCase) {
                            val base = highlightSyntax(line, activeSyntaxExt, palette)
                            if (findQuery.isBlank() || useRegex) {
                                base
                            } else {
                                buildAnnotatedString {
                                    append(base)
                                    val haystack = if (matchCase) line else line.lowercase()
                                    val needle = if (matchCase) findQuery else findQuery.lowercase()
                                    var from = 0
                                    while (needle.isNotEmpty()) {
                                        val hit = haystack.indexOf(needle, from)
                                        if (hit < 0) break
                                        addStyle(
                                            SpanStyle(background = palette.searchMatchBg),
                                            hit,
                                            (hit + needle.length).coerceAtMost(line.length)
                                        )
                                        from = hit + needle.length
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !currentTab.isReadOnly) {
                                    val targetIdx = indexForLineNumber(text, idx + 1)
                                    fieldValue = fieldValue.copy(selection = TextRange(targetIdx))
                                    isEditing = true
                                }
                                .padding(vertical = 1.dp)
                        ) {
                            Text(
                                text = (idx + 1).toString().padStart(4, ' '),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = mono,
                                    fontSize = editorFontSizeSp.sp,
                                    lineHeight = (editorFontSizeSp * 1.45f).sp
                                ),
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.width(44.dp)
                            )
                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = mono,
                                    fontSize = editorFontSizeSp.sp,
                                    lineHeight = (editorFontSizeSp * 1.45f).sp
                                ),
                                softWrap = currentTab.wordWrap,
                                modifier = if (currentTab.wordWrap) Modifier.weight(1f) else Modifier
                            )
                        }
                    }
                }
            }
        }

        // Notepad++-style Bottom Status Bar
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ln $cursorLine, Col $cursorCol",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${text.length} chars",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = FileClassifier.formatBytes(text.toByteArray().size.toLong()),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = detectLineEndingLabel(text),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "UTF-8",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = languageLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showGoToLineDialog) {
        var lineInput by remember { mutableStateOf(cursorLine.toString()) }
        AlertDialog(
            onDismissRequest = { showGoToLineDialog = false },
            title = { Text("Go to Line (1 – ${lines.size})") },
            text = {
                OutlinedTextField(
                    value = lineInput,
                    onValueChange = { lineInput = it.filter(Char::isDigit) },
                    label = { Text("Line number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = (lineInput.toIntOrNull() ?: 1).coerceIn(1, lines.size.coerceAtLeast(1))
                    val idx = indexForLineNumber(text, target)
                    fieldValue = fieldValue.copy(selection = TextRange(idx))
                    scope.launch {
                        listState.animateScrollToItem((target - 1).coerceAtLeast(0))
                    }
                    showGoToLineDialog = false
                }) {
                    Text("Jump")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoToLineDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLanguagePickerDialog) {
        var langQuery by remember { mutableStateOf("") }
        var customFileName by remember { mutableStateOf("") }
        val filteredLanguages = remember(langQuery) {
            val q = langQuery.trim()
            if (q.isEmpty()) SUPPORTED_CODE_LANGUAGES
            else SUPPORTED_CODE_LANGUAGES.filter {
                it.label.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true) ||
                    it.extensions.any { ext -> ext.contains(q, ignoreCase = true) }
            }
        }
        AlertDialog(
            onDismissRequest = { showLanguagePickerDialog = false },
            title = {
                Text(
                    if (languageDialogCreatesNewFile) "New File & Language (${SUPPORTED_CODE_LANGUAGES.size} supported)"
                    else "Select Syntax Language (${SUPPORTED_CODE_LANGUAGES.size})"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = langQuery,
                        onValueChange = { langQuery = it },
                        label = { Text("Filter languages (Kotlin, Python, Smali, SQL…)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (languageDialogCreatesNewFile) {
                        OutlinedTextField(
                            value = customFileName,
                            onValueChange = { customFileName = it },
                            label = { Text("Optional filename (e.g. main)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(filteredLanguages, key = { _, lang -> lang.id }) { _, lang ->
                            val isSelected = !languageDialogCreatesNewFile && lang.id == activeLanguage.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showLanguagePickerDialog = false
                                        if (languageDialogCreatesNewFile) {
                                            onCreateNewLanguageFile?.invoke(lang, customFileName)
                                        } else {
                                            languageOverrides = languageOverrides + (currentTab.id to lang)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lang.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${lang.category} • .${lang.extensions.joinToString(", .")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePickerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showOpenFileDialog) {
        val nonDirFiles = remember(workspaceFiles) { workspaceFiles.filter { !it.isDirectory } }
        AlertDialog(
            onDismissRequest = { showOpenFileDialog = false },
            title = { Text("Open File in Text IDE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenUri != null) {
                        Button(
                            onClick = {
                                showOpenFileDialog = false
                                showOpenBrowser = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Browse Device Storage…")
                        }
                    }
                    if (nonDirFiles.isNotEmpty() && onOpenFileNode != null) {
                        Text(
                            text = "Or open from active pane:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(nonDirFiles, key = { _, item -> item.id }) { _, item ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            showOpenFileDialog = false
                                            onOpenFileNode(item)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = detectLanguageLabel(item.extension),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOpenFileDialog = false }) { Text("Close") }
            }
        )
    }

    if (showOpenBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Open File in Text IDE",
            subtitle = "Browse PaneVault storage directly",
            initialFolderPath = java.io.File(node.path).parent,
            onFilesSelected = { nodes ->
                showOpenBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                if (onOpenFileNode != null) {
                    onOpenFileNode(picked)
                } else {
                    scope.launch {
                        resolvePaneVaultNodeToUri(context, picked)?.let { uri -> onOpenUri?.invoke(uri) }
                    }
                }
            },
            onDismiss = { showOpenBrowser = false }
        )
    }
}
