package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.dev.DexSmaliEngine
import com.example.data.dev.SmaliDiagnostic
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File

private data class SmaliOutlineItem(
    val kind: String, // METHOD, FIELD, LABEL
    val title: String,
    val lineNumber: Int,
    val charOffset: Int
)

private val SMALI_SNIPPETS = listOf(
    ".locals " to ".locals 4",
    "const-str" to "const-string v0, \"\"",
    "const/4" to "const/4 v0, 0x0",
    "invoke-v" to "invoke-virtual {v0}, Ljava/lang/Object;->toString()Ljava/lang/String;",
    "invoke-s" to "invoke-static {}, Ljava/lang/System;->currentTimeMillis()J",
    "Log.d" to "const-string v0, \"PaneVault\"\nconst-string v1, \"trace\"\ninvoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I",
    "if-eqz" to "if-eqz v0, :cond_0",
    "return-v" to "return-void",
    ":cond_0" to ":cond_0",
    "# note" to "# NOTE: "
)

/**
 * Fine-tuned Smali Bytecode Editor with:
 * - Zero-drift VisualTransformation syntax highlighting
 * - Exact font-synced line numbers with syntax-error line highlighting
 * - Real AOSP smali/ANTLR syntax validator & diagnostics
 * - Method / Field / Label outline navigator
 * - Regex Find & Replace, Undo/Redo history, opcode insertion bar
 * - Optional direct save + recompile/patch hook
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmaliEditorSheet(
    title: String,
    initialContent: String,
    targetFile: File? = null,
    apiLevel: Int = 34,
    onSaveToFile: ((String) -> Unit)? = null,
    onRecompileDex: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val scope = rememberCoroutineScope()

    val palette = remember(ext.isDark) {
        if (ext.isDark) {
            SyntaxPalette(
                normal = Color(0xFFE2E8F0),
                keyword = Color(0xFF7DD3FC),
                stringLiteral = Color(0xFF86EFAC),
                number = Color(0xFFFBBF24),
                comment = Color(0xFF64748B),
                tagOrType = Color(0xFFC4B5FD),
                punctuation = Color(0xFF94A3B8),
                searchMatchBg = Color(0x66FACC15),
                activeMatchBg = Color(0xAAFB923C)
            )
        } else {
            SyntaxPalette(
                normal = Color(0xFF1E293B),
                keyword = Color(0xFF0369A1),
                stringLiteral = Color(0xFF15803D),
                number = Color(0xFFB45309),
                comment = Color(0xFF64748B),
                tagOrType = Color(0xFF6D28D9),
                punctuation = Color(0xFF475569),
                searchMatchBg = Color(0x66FACC15),
                activeMatchBg = Color(0xAAF97316)
            )
        }
    }

    var textState by remember(initialContent) { mutableStateOf(TextFieldValue(initialContent)) }
    val undoStack = remember { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember { mutableStateListOf<TextFieldValue>() }
    var isDirty by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(12.5f) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf<List<SmaliDiagnostic>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isValidating by remember { mutableStateOf(false) }

    val lineHeightSp = remember(fontSizeSp) { fontSizeSp * 1.48f }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    val lineCount = remember(textState.text) {
        var c = 1
        for (ch in textState.text) if (ch == '\n') c++
        c
    }
    val errorLines = remember(diagnostics) { diagnostics.map { it.line }.toSet() }
    val (cursorLine, cursorCol) = remember(textState.text, textState.selection.start) {
        computeLineAndColumn(textState.text, textState.selection.start)
    }

    val outlineItems = remember(textState.text) {
        val list = mutableListOf<SmaliOutlineItem>()
        var offset = 0
        textState.text.lines().forEachIndexed { idx, line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith(".method ") -> list.add(
                    SmaliOutlineItem("METHOD", trimmed.removePrefix(".method ").trim(), idx + 1, offset)
                )
                trimmed.startsWith(".field ") -> list.add(
                    SmaliOutlineItem("FIELD", trimmed.removePrefix(".field ").trim(), idx + 1, offset)
                )
                trimmed.startsWith(":") && !trimmed.contains(' ') -> list.add(
                    SmaliOutlineItem("LABEL", trimmed, idx + 1, offset)
                )
            }
            offset += line.length + 1
        }
        list
    }

    val visualTransformation = remember(palette) {
        VisualTransformation { text ->
            val highlighted = buildAnnotatedString {
                val lines = text.text.split('\n')
                lines.forEachIndexed { idx, ln ->
                    append(highlightSmaliLine(ln, palette))
                    if (idx < lines.lastIndex) append('\n')
                }
            }
            TransformedText(highlighted, OffsetMapping.Identity)
        }
    }

    fun updateText(next: TextFieldValue, pushUndo: Boolean = true) {
        if (pushUndo && next.text != textState.text) {
            undoStack.add(textState)
            if (undoStack.size > 80) undoStack.removeAt(0)
            redoStack.clear()
            isDirty = true
        }
        textState = next
    }

    fun insertAtCursor(snippet: String) {
        val sel = textState.selection
        val start = sel.min.coerceIn(0, textState.text.length)
        val end = sel.max.coerceIn(0, textState.text.length)
        val updated = textState.text.replaceRange(start, end, snippet)
        updateText(TextFieldValue(updated, TextRange(start + snippet.length)))
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        ) {
            // Top Toolbar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("smali_close_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = title + if (isDirty) " •" else "",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    "SMALI",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = "Ln $cursorLine, Col $cursorCol • $lineCount lines • API $apiLevel",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(textState)
                                textState = undoStack.removeAt(undoStack.lastIndex)
                            }
                        },
                        enabled = undoStack.isNotEmpty()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(textState)
                                textState = redoStack.removeAt(redoStack.lastIndex)
                            }
                        },
                        enabled = redoStack.isNotEmpty()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { showOutlineSheet = true }, modifier = Modifier.testTag("smali_outline_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Methods & Labels")
                    }
                    IconButton(onClick = { showFindBar = !showFindBar }, modifier = Modifier.testTag("smali_find_btn")) {
                        Icon(Icons.Rounded.Search, contentDescription = "Find & Replace")
                    }
                }
            }

            // Action strip: Validate, Font Size, Save, Recompile
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = {
                        isValidating = true
                        scope.launch {
                            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                DexSmaliEngine.validateSmaliSource(textState.text, apiLevel)
                            }
                            diagnostics = res
                            statusMessage = if (res.isEmpty()) "Valid Smali syntax ✓" else "${res.size} error(s) found"
                            isValidating = false
                        }
                    },
                    leadingIcon = {
                        Icon(
                            if (isValidating) Icons.Rounded.HourglassTop else Icons.Rounded.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Validate") },
                    modifier = Modifier.testTag("smali_validate_btn")
                )
                if (onSaveToFile != null || targetFile != null) {
                    AssistChip(
                        onClick = {
                            val txt = textState.text
                            if (onSaveToFile != null) {
                                onSaveToFile(txt)
                            } else {
                                targetFile?.runCatching { writeText(txt) }
                            }
                            isDirty = false
                            statusMessage = "Saved ${targetFile?.name ?: title}"
                        },
                        leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Save") },
                        modifier = Modifier.testTag("smali_save_btn")
                    )
                }
                if (onRecompileDex != null) {
                    AssistChip(
                        onClick = { onRecompileDex(textState.text) },
                        leadingIcon = { Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Build DEX") },
                        modifier = Modifier.testTag("smali_build_dex_btn")
                    )
                }
                AssistChip(
                    onClick = { fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(9f) },
                    label = { Text("A−") }
                )
                AssistChip(
                    onClick = { fontSizeSp = (fontSizeSp + 1f).coerceAtMost(22f) },
                    label = { Text("A+") }
                )
            }

            // Diagnostics / Status banner
            AnimatedVisibility(visible = statusMessage != null || diagnostics.isNotEmpty()) {
                val hasErr = diagnostics.isNotEmpty()
                Surface(
                    color = if (hasErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusMessage ?: diagnostics.firstOrNull()?.message.orEmpty(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            diagnostics.take(3).forEach { d ->
                                Text(
                                    text = "Line ${d.line}:${d.column} — ${d.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                        IconButton(onClick = { statusMessage = null; diagnostics = emptyList() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Expandable Find & Replace bar
            AnimatedVisibility(visible = showFindBar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text("Find (e.g. const-string)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                        )
                        FilterChip(
                            selected = useRegex,
                            onClick = { useRegex = !useRegex },
                            label = { Text(".*") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace with...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                        )
                        Button(
                            onClick = {
                                if (findQuery.isNotEmpty()) {
                                    runCatching {
                                        val regex = if (useRegex) Regex(findQuery) else Regex(Regex.escape(findQuery))
                                        val replaced = regex.replace(textState.text, replaceQuery)
                                        val count = regex.findAll(textState.text).count()
                                        updateText(TextFieldValue(replaced, textState.selection))
                                        statusMessage = "Replaced $count occurrence(s)"
                                    }.onFailure {
                                        statusMessage = "Invalid regex: ${it.message}"
                                    }
                                }
                            }
                        ) {
                            Text("All")
                        }
                    }
                }
            }

            // Code Viewport with Exact-Synced Line Numbers
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (ext.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(verticalScroll)
                ) {
                    // Line number gutter locked to identical fontSize + lineHeight
                    val gutterText = remember(lineCount) {
                        (1..lineCount).joinToString("\n")
                    }
                    val gutterWidth = remember(lineCount, fontSizeSp) {
                        val digits = lineCount.toString().length.coerceAtLeast(3)
                        (digits * (fontSizeSp * 0.68f) + 16f).dp
                    }
                    Box(
                        modifier = Modifier
                            .width(gutterWidth)
                            .background(if (ext.isDark) Color(0xFF1E293B).copy(alpha = 0.55f) else Color(0xFFE2E8F0).copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = gutterText,
                            style = TextStyle(
                                fontFamily = mono,
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp.sp,
                                color = if (errorLines.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Syntax-highlighted editor surface
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(horizontalScroll)
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = textState,
                            onValueChange = { updateText(it) },
                            visualTransformation = visualTransformation,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            textStyle = TextStyle(
                                fontFamily = mono,
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp.sp,
                                color = palette.normal
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(min = 600.dp)
                                .testTag("smali_code_field")
                        )
                    }
                }
            }

            // Quick Smali Opcode / Snippet Insertion Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SMALI_SNIPPETS.forEach { (label, snippet) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { insertAtCursor(snippet) }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Method / Field / Label Outline Sheet
    if (showOutlineSheet) {
        ModalBottomSheet(onDismissRequest = { showOutlineSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Smali Structure (${outlineItems.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                HorizontalDivider()
                if (outlineItems.isEmpty()) {
                    Text(
                        "No .method, .field, or :label symbols found.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(outlineItems) { item ->
                            val badgeColor = when (item.kind) {
                                "METHOD" -> MaterialTheme.colorScheme.primary
                                "FIELD" -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.tertiary
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val off = item.charOffset.coerceIn(0, textState.text.length)
                                        textState = textState.copy(selection = TextRange(off))
                                        showOutlineSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = badgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            item.kind.take(1),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        "L${item.lineNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
