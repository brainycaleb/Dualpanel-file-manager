package com.example.ui.media

import android.net.Uri
import androidx.activity.compose.BackHandler
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.PaneVaultBrowserMode
import com.example.ui.components.PaneVaultFileBrowserDialog
import com.example.ui.components.resolvePaneVaultNodeToUri
import com.example.ui.components.writeBytesToPaneVaultTarget
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.RandomAccessByteWindow
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Interactive Hex & Binary Editor with:
 * - Adaptive 8/16 bytes-per-row offset + hex + ASCII grid
 * - Live Data Inspector (UInt8, Int16 LE, Int32 LE, Float32 LE, Binary, UTF-8)
 * - Overwrite (OVR) and Insert (INS) editing modes + byte deletion
 * - Hex nibble keypad (0–F) + ASCII byte injection + hardware keyboard hex typing
 * - Hex pattern & ASCII text search + Go-to-Offset dialog
 * - Undo/Redo stack and write-back save to Local, SAF, Root, or Virtual Archive entries
 */
@Composable
fun HexEditorViewer(
    node: FileNode,
    isReadOnly: Boolean,
    onLoadBytes: suspend (FileNode) -> Result<Pair<ByteArray, Boolean>>,
    onSaveBytes: (FileNode, ByteArray, (Boolean) -> Unit) -> Unit,
    onClose: () -> Unit,
    workspaceFiles: List<FileNode> = emptyList(),
    onOpenFileNode: ((FileNode) -> Unit)? = null,
    onOpenUri: ((Uri) -> Unit)? = null,
    onSaveCopyToUri: ((Uri, ByteArray, (Boolean) -> Unit) -> Unit)? = null,
    onSwitchToTextEditor: ((FileNode) -> Unit)? = null
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var showOpenBrowser by remember { mutableStateOf(false) }
    var showSaveCopyBrowser by remember { mutableStateOf(false) }
    var bytesPendingSaveCopy by remember { mutableStateOf<ByteArray?>(null) }
    var showOpenSourcePicker by remember { mutableStateOf(false) }

    val ext = LocalPaneVaultColors.current
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var isLoading by remember(node.id) { mutableStateOf(true) }
    var loadError by remember(node.id) { mutableStateOf<String?>(null) }
    var isTruncated by remember(node.id) { mutableStateOf(false) }
    var windowBaseOffset by remember(node.id) { mutableLongStateOf(0L) }
    var totalFileSize by remember(node.id) { mutableLongStateOf(node.sizeBytes) }
    val canPageRandomAccess = remember(node.id) {
        node.backend == BackendType.LOCAL && !node.isVirtualArchiveEntry && File(node.path).let { it.exists() && it.isFile }
    }
    var isPagedMode by remember(node.id) { mutableStateOf(false) }

    var bytes by remember(node.id) { mutableStateOf(ByteArray(0)) }
    var originalBytes by remember(node.id) { mutableStateOf(ByteArray(0)) }
    val undoStack = remember(node.id) { mutableStateListOf<ByteArray>() }
    val redoStack = remember(node.id) { mutableStateListOf<ByteArray>() }

    var cursorIndex by remember(node.id) { mutableIntStateOf(0) }
    var lowNibbleNext by remember(node.id) { mutableStateOf(false) }
    var insertMode by remember(node.id) { mutableStateOf(false) }
    var showKeypad by remember(node.id) { mutableStateOf(true) }
    var isSaving by remember(node.id) { mutableStateOf(false) }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchAsHex by remember { mutableStateOf(true) }
    var matchedIndices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var activeMatchPos by remember { mutableIntStateOf(0) }

    var showGotoDialog by remember { mutableStateOf(false) }
    var showAsciiInjectDialog by remember { mutableStateOf(false) }
    var asciiInjectInput by remember { mutableStateOf("") }

    val effectiveReadOnly = isReadOnly || isTruncated || isPagedMode
    val isDirty = remember(bytes, originalBytes) { !bytes.contentEquals(originalBytes) }

    fun loadWindowAt(targetOffset: Long) {
        if (!canPageRandomAccess) return
        val aligned = (targetOffset / 16L).coerceAtLeast(0L) * 16L
        scope.launch {
            isLoading = true
            loadError = null
            val res = withContext(Dispatchers.IO) {
                RandomAccessByteWindow.readWindow(File(node.path), aligned)
            }
            res.fold(
                onSuccess = { win ->
                    isPagedMode = true
                    isTruncated = true
                    windowBaseOffset = win.baseOffset
                    totalFileSize = win.totalFileSize
                    bytes = win.bytes
                    originalBytes = win.bytes.copyOf()
                    cursorIndex = (targetOffset - win.baseOffset).toInt().coerceIn(0, (win.bytes.size - 1).coerceAtLeast(0))
                    lowNibbleNext = false
                    matchedIndices = emptyList()
                    listState.scrollToItem(0)
                },
                onFailure = { err ->
                    loadError = err.message ?: "Failed to read page at offset"
                }
            )
            isLoading = false
        }
    }

    LaunchedEffect(node.id) {
        isLoading = true
        loadError = null
        windowBaseOffset = 0L
        totalFileSize = node.sizeBytes
        isPagedMode = false
        onLoadBytes(node).fold(
            onSuccess = { (data, truncated) ->
                if (truncated && canPageRandomAccess) {
                    val winRes = withContext(Dispatchers.IO) {
                        RandomAccessByteWindow.readWindow(File(node.path), 0L)
                    }
                    winRes.onSuccess { win ->
                        isPagedMode = true
                        isTruncated = true
                        windowBaseOffset = win.baseOffset
                        totalFileSize = win.totalFileSize
                        bytes = win.bytes
                        originalBytes = win.bytes.copyOf()
                    }.onFailure {
                        bytes = data
                        originalBytes = data.copyOf()
                        isTruncated = true
                    }
                } else {
                    bytes = data
                    originalBytes = data.copyOf()
                    isTruncated = truncated
                }
                cursorIndex = 0
                lowNibbleNext = false
                undoStack.clear()
                redoStack.clear()
            },
            onFailure = { err ->
                loadError = err.message ?: "Failed to load binary bytes"
            }
        )
        isLoading = false
    }

    fun pushUndoSnapshot() {
        undoStack.add(bytes.copyOf())
        if (undoStack.size > 50) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun applyHexNibble(nibble: Int) {
        if (effectiveReadOnly) return
        pushUndoSnapshot()
        if (bytes.isEmpty()) {
            bytes = byteArrayOf((nibble and 0x0F).toByte())
            cursorIndex = 0
            lowNibbleNext = true
            return
        }
        val copy = bytes.copyOf()
        val idx = cursorIndex.coerceIn(0, copy.lastIndex)
        if (insertMode && !lowNibbleNext) {
            val out = ByteArray(copy.size + 1)
            System.arraycopy(copy, 0, out, 0, idx)
            out[idx] = ((nibble and 0x0F) shl 4).toByte()
            System.arraycopy(copy, idx, out, idx + 1, copy.size - idx)
            bytes = out
            lowNibbleNext = true
        } else if (!lowNibbleNext) {
            val oldLow = copy[idx].toInt() and 0x0F
            copy[idx] = (((nibble and 0x0F) shl 4) or oldLow).toByte()
            bytes = copy
            lowNibbleNext = true
        } else {
            val oldHigh = copy[idx].toInt() and 0xF0
            copy[idx] = (oldHigh or (nibble and 0x0F)).toByte()
            bytes = copy
            lowNibbleNext = false
            if (idx < copy.lastIndex) {
                cursorIndex = idx + 1
            }
        }
    }

    fun insertZeroByte() {
        if (effectiveReadOnly) return
        pushUndoSnapshot()
        val out = ByteArray(bytes.size + 1)
        val pos = if (bytes.isEmpty()) 0 else (cursorIndex + 1).coerceIn(0, bytes.size)
        if (pos > 0) System.arraycopy(bytes, 0, out, 0, pos)
        out[pos] = 0
        if (pos < bytes.size) System.arraycopy(bytes, pos, out, pos + 1, bytes.size - pos)
        bytes = out
        cursorIndex = pos
        lowNibbleNext = false
    }

    fun deleteCurrentByte() {
        if (effectiveReadOnly || bytes.isEmpty()) return
        pushUndoSnapshot()
        val idx = cursorIndex.coerceIn(0, bytes.lastIndex)
        val out = ByteArray(bytes.size - 1)
        if (idx > 0) System.arraycopy(bytes, 0, out, 0, idx)
        if (idx < bytes.lastIndex) System.arraycopy(bytes, idx + 1, out, idx, bytes.lastIndex - idx)
        bytes = out
        cursorIndex = idx.coerceAtMost((out.size - 1).coerceAtLeast(0))
        lowNibbleNext = false
    }

    fun insertAsciiText(text: String) {
        if (effectiveReadOnly || text.isEmpty()) return
        val ins = text.toByteArray(Charsets.UTF_8)
        pushUndoSnapshot()
        if (insertMode || bytes.isEmpty()) {
            val pos = cursorIndex.coerceIn(0, bytes.size)
            val out = ByteArray(bytes.size + ins.size)
            System.arraycopy(bytes, 0, out, 0, pos)
            System.arraycopy(ins, 0, out, pos, ins.size)
            System.arraycopy(bytes, pos, out, pos + ins.size, bytes.size - pos)
            bytes = out
            cursorIndex = (pos + ins.size - 1).coerceAtLeast(0)
        } else {
            val needed = (cursorIndex + ins.size).coerceAtLeast(bytes.size)
            val out = bytes.copyOf(needed)
            System.arraycopy(ins, 0, out, cursorIndex, ins.size)
            bytes = out
            cursorIndex = (cursorIndex + ins.size - 1).coerceIn(0, out.lastIndex)
        }
        lowNibbleNext = false
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        redoStack.add(bytes.copyOf())
        bytes = undoStack.removeAt(undoStack.lastIndex)
        cursorIndex = cursorIndex.coerceIn(0, (bytes.size - 1).coerceAtLeast(0))
        lowNibbleNext = false
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        undoStack.add(bytes.copyOf())
        bytes = redoStack.removeAt(redoStack.lastIndex)
        cursorIndex = cursorIndex.coerceIn(0, (bytes.size - 1).coerceAtLeast(0))
        lowNibbleNext = false
    }

    fun runSearch(query: String, hexMode: Boolean) {
        val q = query.trim()
        if (q.isEmpty() || bytes.isEmpty()) {
            matchedIndices = emptyList()
            return
        }
        val pattern: ByteArray = if (hexMode) {
            val tokens = q.replace(",", " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val parsed = tokens.mapNotNull { it.toIntOrNull(16)?.takeIf { v -> v in 0..255 }?.toByte() }
            if (parsed.isEmpty()) {
                val cleanHex = q.replace(" ", "")
                if (cleanHex.length >= 2 && cleanHex.length % 2 == 0) {
                    cleanHex.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                } else {
                    ByteArray(0)
                }
            } else parsed.toByteArray()
        } else {
            q.toByteArray(Charsets.UTF_8)
        }
        if (pattern.isEmpty() || pattern.size > bytes.size) {
            matchedIndices = emptyList()
            return
        }
        val hits = mutableListOf<Int>()
        for (i in 0..(bytes.size - pattern.size)) {
            var ok = true
            for (j in pattern.indices) {
                if (bytes[i + j] != pattern[j]) {
                    ok = false
                    break
                }
            }
            if (ok) {
                hits.add(i)
                if (hits.size >= 500) break
            }
        }
        matchedIndices = hits
        activeMatchPos = 0
        if (hits.isNotEmpty()) {
            cursorIndex = hits.first()
            lowNibbleNext = false
        }
    }

    fun saveNow() {
        if (effectiveReadOnly || isSaving) return
        isSaving = true
        onSaveBytes(node, bytes) { ok ->
            isSaving = false
            if (ok) originalBytes = bytes.copyOf()
        }
    }

    var bytesPerRowState by remember { mutableIntStateOf(8) }

    Surface(
        color = ext.hexEditorBg,
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown || isLoading) return@onPreviewKeyEvent false
                val ctrl = ev.isCtrlPressed || ev.isMetaPressed
                val hexVal = when (ev.key) {
                    Key.Zero, Key.NumPad0 -> 0
                    Key.One, Key.NumPad1 -> 1
                    Key.Two, Key.NumPad2 -> 2
                    Key.Three, Key.NumPad3 -> 3
                    Key.Four, Key.NumPad4 -> 4
                    Key.Five, Key.NumPad5 -> 5
                    Key.Six, Key.NumPad6 -> 6
                    Key.Seven, Key.NumPad7 -> 7
                    Key.Eight, Key.NumPad8 -> 8
                    Key.Nine, Key.NumPad9 -> 9
                    Key.A -> if (!ctrl) 0xA else -1
                    Key.B -> 0xB
                    Key.C -> if (!ctrl) 0xC else -1
                    Key.D -> 0xD
                    Key.E -> 0xE
                    Key.F -> if (!ctrl) 0xF else -1
                    else -> -1
                }
                when {
                    ctrl && ev.key == Key.S -> { saveNow(); true }
                    ctrl && ev.key == Key.Z -> { performUndo(); true }
                    ctrl && ev.key == Key.Y -> { performRedo(); true }
                    ctrl && ev.key == Key.F -> { showSearch = !showSearch; true }
                    ctrl && ev.key == Key.G -> { showGotoDialog = true; true }
                    ev.key == Key.Escape -> { onClose(); true }
                    !showSearch && !showGotoDialog && !showAsciiInjectDialog && hexVal >= 0 -> {
                        applyHexNibble(hexVal); true
                    }
                    !showSearch && ev.key == Key.DirectionRight && bytes.isNotEmpty() -> {
                        cursorIndex = (cursorIndex + 1).coerceAtMost(bytes.lastIndex)
                        lowNibbleNext = false; true
                    }
                    !showSearch && ev.key == Key.DirectionLeft && bytes.isNotEmpty() -> {
                        cursorIndex = (cursorIndex - 1).coerceAtLeast(0)
                        lowNibbleNext = false; true
                    }
                    !showSearch && ev.key == Key.DirectionDown && bytes.isNotEmpty() -> {
                        cursorIndex = (cursorIndex + bytesPerRowState).coerceAtMost(bytes.lastIndex)
                        lowNibbleNext = false; true
                    }
                    !showSearch && ev.key == Key.DirectionUp && bytes.isNotEmpty() -> {
                        cursorIndex = (cursorIndex - bytesPerRowState).coerceAtLeast(0)
                        lowNibbleNext = false; true
                    }
                    !showSearch && ev.key == Key.Backspace -> {
                        deleteCurrentByte(); true
                    }
                    else -> false
                }
            }
            .testTag("hex_editor_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top Toolbar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("hex_close_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Hex Editor")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = (if (isDirty) "* " else "") + node.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("HEX • ${FileClassifier.formatBytes(bytes.size.toLong())} (${bytes.size} B)")
                                    if (effectiveReadOnly) append(" • READ-ONLY")
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (onOpenUri != null || (onOpenFileNode != null && workspaceFiles.isNotEmpty())) {
                            IconButton(
                                onClick = {
                                    if (onOpenFileNode != null && workspaceFiles.isNotEmpty()) {
                                        showOpenSourcePicker = true
                                    } else {
                                        showOpenBrowser = true
                                    }
                                },
                                modifier = Modifier.testTag("hex_open_file_btn")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open file in Hex Editor")
                            }
                        }
                        IconButton(
                            onClick = { showSearch = !showSearch },
                            modifier = Modifier.testTag("hex_search_toggle_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Find hex or ASCII")
                        }
                        IconButton(
                            onClick = { showGotoDialog = true },
                            modifier = Modifier.testTag("hex_goto_btn")
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "Go to offset")
                        }
                        IconButton(
                            onClick = ::performUndo,
                            enabled = undoStack.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = ::performRedo,
                            enabled = redoStack.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                        }
                        if (!effectiveReadOnly) {
                            IconButton(
                                onClick = ::saveNow,
                                enabled = isDirty && !isSaving,
                                modifier = Modifier.testTag("hex_save_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Save,
                                    contentDescription = "Save binary",
                                    tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Compact mode bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = insertMode,
                            onClick = { insertMode = !insertMode },
                            enabled = !effectiveReadOnly,
                            label = { Text(if (insertMode) "Mode: INSERT" else "Mode: OVERWRITE") },
                            modifier = Modifier.testTag("hex_mode_chip")
                        )
                        FilterChip(
                            selected = showKeypad,
                            onClick = { showKeypad = !showKeypad },
                            label = { Text(if (showKeypad) "Keypad: ON" else "Keypad: OFF") }
                        )
                        if (!effectiveReadOnly) {
                            FilterChip(
                                selected = false,
                                onClick = { showAsciiInjectDialog = true },
                                label = { Text("Write ASCII / UTF-8") }
                            )
                        }
                        if (onOpenUri != null) {
                            FilterChip(
                                selected = false,
                                onClick = { showOpenBrowser = true },
                                leadingIcon = {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Load User File") },
                                modifier = Modifier.testTag("hex_load_user_file_chip")
                            )
                        }
                        if (onSaveCopyToUri != null && bytes.isNotEmpty() && !isPagedMode) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    bytesPendingSaveCopy = bytes.copyOf()
                                    showSaveCopyBrowser = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Save Copy As") },
                                modifier = Modifier.testTag("hex_save_copy_chip")
                            )
                        }
                        if (onSwitchToTextEditor != null) {
                            FilterChip(
                                selected = false,
                                onClick = { onSwitchToTextEditor(node) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Text IDE") },
                                modifier = Modifier.testTag("hex_switch_text_chip")
                            )
                        }
                    }

                    // Search panel
                    AnimatedVisibility(visible = showSearch) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        runSearch(it, searchAsHex)
                                    },
                                    label = { Text(if (searchAsHex) "Hex bytes (e.g. 50 4B 03 04)" else "ASCII / UTF-8 text") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = searchAsHex,
                                    onClick = {
                                        searchAsHex = !searchAsHex
                                        runSearch(searchQuery, searchAsHex)
                                    },
                                    label = { Text(if (searchAsHex) "HEX" else "TXT") }
                                )
                            }
                            if (matchedIndices.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "${activeMatchPos + 1} / ${matchedIndices.size} matches (0x${matchedIndices[activeMatchPos].toString(16).uppercase(Locale.ROOT)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        val next = (activeMatchPos - 1 + matchedIndices.size) % matchedIndices.size
                                        activeMatchPos = next
                                        cursorIndex = matchedIndices[next]
                                        scope.launch { listState.animateScrollToItem(cursorIndex / bytesPerRowState) }
                                    }) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                                    }
                                    IconButton(onClick = {
                                        val next = (activeMatchPos + 1) % matchedIndices.size
                                        activeMatchPos = next
                                        cursorIndex = matchedIndices[next]
                                        scope.launch { listState.animateScrollToItem(cursorIndex / bytesPerRowState) }
                                    }) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                                    }
                                }
                            }
                        }
                    }

                    if (isPagedMode) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val prev = (windowBaseOffset - RandomAccessByteWindow.DEFAULT_WINDOW_BYTES).coerceAtLeast(0L)
                                        loadWindowAt(prev)
                                    },
                                    enabled = windowBaseOffset > 0L,
                                    modifier = Modifier.testTag("hex_prev_page_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous 64 KiB page")
                                }
                                Text(
                                    text = "Paged 0x%X–0x%X / %s (read-only)".format(
                                        windowBaseOffset,
                                        (windowBaseOffset + bytes.size - 1L).coerceAtLeast(windowBaseOffset),
                                        FileClassifier.formatBytes(totalFileSize)
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val next = windowBaseOffset + RandomAccessByteWindow.DEFAULT_WINDOW_BYTES
                                        if (next < totalFileSize) loadWindowAt(next)
                                    },
                                    enabled = windowBaseOffset + bytes.size < totalFileSize,
                                    modifier = Modifier.testTag("hex_next_page_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next 64 KiB page")
                                }
                            }
                        }
                    } else if (isTruncated) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Previewing first 8 MiB only — editing disabled for oversized file safety.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Main Hex + ASCII Body
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val bytesPerRow = if (maxWidth >= 680.dp) 16 else 8
                bytesPerRowState = bytesPerRow

                when {
                    isLoading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    loadError != null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = loadError ?: "Error",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (onOpenUri != null) {
                                Button(onClick = { showOpenBrowser = true }) {
                                    Text("Load File from Storage")
                                }
                            }
                        }
                    }
                    bytes.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Empty binary stream (0 bytes)", style = MaterialTheme.typography.titleSmall)
                            if (!effectiveReadOnly) {
                                Button(onClick = ::insertZeroByte) {
                                    Text("Insert First Byte (0x00)")
                                }
                            }
                            if (onOpenUri != null) {
                                TextButton(onClick = { showOpenBrowser = true }) {
                                    Text("Load User File from Storage")
                                }
                            }
                        }
                    }
                    else -> {
                        val rowCount = (bytes.size + bytesPerRow - 1) / bytesPerRow
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            items(rowCount, key = { it }) { rowIdx ->
                                val startOffset = rowIdx * bytesPerRow
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Offset column
                                    Text(
                                        text = "%08X".format(windowBaseOffset + startOffset),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = mono,
                                            fontSize = 11.sp
                                        ),
                                        color = ext.hexEditorAccent,
                                        modifier = Modifier.width(70.dp)
                                    )

                                    // Hex bytes columns
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(if (bytesPerRow == 16) 3.dp else 4.dp)
                                    ) {
                                        for (col in 0 until bytesPerRow) {
                                            val idx = startOffset + col
                                            if (idx < bytes.size) {
                                                val bVal = bytes[idx].toInt() and 0xFF
                                                val isCursor = idx == cursorIndex
                                                val isMatch = idx in matchedIndices
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 28.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(
                                                            when {
                                                                isCursor -> ext.hexEditorAccent
                                                                isMatch -> MaterialTheme.colorScheme.tertiaryContainer
                                                                else -> Color.Transparent
                                                            }
                                                        )
                                                        .clickable {
                                                            cursorIndex = idx
                                                            lowNibbleNext = false
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "%02X".format(bVal),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = mono,
                                                            fontSize = 12.sp,
                                                            fontWeight = if (isCursor) FontWeight.Bold else FontWeight.Normal
                                                        ),
                                                        color = when {
                                                            isCursor -> MaterialTheme.colorScheme.onPrimary
                                                            bVal == 0 -> MaterialTheme.colorScheme.outline
                                                            else -> MaterialTheme.colorScheme.onSurface
                                                        }
                                                    )
                                                }
                                            } else {
                                                Spacer(Modifier.weight(1f))
                                            }
                                            if (bytesPerRow == 16 && col == 7) {
                                                Spacer(Modifier.width(4.dp))
                                            }
                                        }
                                    }

                                    Spacer(Modifier.width(6.dp))

                                    // ASCII column
                                    Row(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        for (col in 0 until bytesPerRow) {
                                            val idx = startOffset + col
                                            if (idx < bytes.size) {
                                                val chInt = bytes[idx].toInt() and 0xFF
                                                val ch = if (chInt in 32..126) chInt.toChar() else '.'
                                                val isCursor = idx == cursorIndex
                                                Text(
                                                    text = ch.toString(),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = mono,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isCursor) FontWeight.Bold else FontWeight.Normal
                                                    ),
                                                    color = if (isCursor) Color(0xFF08101C) else if (chInt in 32..126) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier
                                                        .background(if (isCursor) ext.hexEditorAccent else Color.Transparent)
                                                        .clickable {
                                                            cursorIndex = idx
                                                            lowNibbleNext = false
                                                        }
                                                )
                                            } else {
                                                Text(
                                                    text = " ",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 12.sp)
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

            // Live Data Inspector Strip
            if (bytes.isNotEmpty() && !isLoading) {
                val idx = cursorIndex.coerceIn(0, bytes.lastIndex)
                val u8 = bytes[idx].toInt() and 0xFF
                val bin = u8.toString(2).padStart(8, '0')
                val i16 = if (idx + 1 < bytes.size) {
                    ByteBuffer.wrap(bytes, idx, 2).order(ByteOrder.LITTLE_ENDIAN).short.toString()
                } else "—"
                val i32 = if (idx + 3 < bytes.size) {
                    ByteBuffer.wrap(bytes, idx, 4).order(ByteOrder.LITTLE_ENDIAN).int.toString()
                } else "—"
                val f32 = if (idx + 3 < bytes.size) {
                    "%.3g".format(Locale.US, ByteBuffer.wrap(bytes, idx, 4).order(ByteOrder.LITTLE_ENDIAN).float)
                } else "—"

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InspectorChip("Off", "0x${idx.toString(16).uppercase(Locale.ROOT)}${if (lowNibbleNext) " (Lo)" else " (Hi)"}", mono)
                        InspectorChip("Hex", "%02X".format(u8), mono)
                        InspectorChip("U8", "$u8", mono)
                        InspectorChip("Bin", bin, mono)
                        InspectorChip("I16", i16, mono)
                        InspectorChip("I32", i32, mono)
                        InspectorChip("F32", f32, mono)
                    }
                }
            }

            // Collapsible Touch Hex Nibble Keypad (0–F)
            AnimatedVisibility(visible = showKeypad && !effectiveReadOnly && !isLoading && loadError == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val row1 = listOf("0", "1", "2", "3", "4", "5", "6", "7", "INS+")
                        val row2 = listOf("8", "9", "A", "B", "C", "D", "E", "F", "DEL")
                        listOf(row1, row2).forEach { keys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                keys.forEach { label ->
                                    val isAction = label == "INS+" || label == "DEL"
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when (label) {
                                            "DEL" -> MaterialTheme.colorScheme.errorContainer
                                            "INS+" -> MaterialTheme.colorScheme.tertiaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                            .clickable {
                                                when (label) {
                                                    "INS+" -> insertZeroByte()
                                                    "DEL" -> deleteCurrentByte()
                                                    else -> applyHexNibble(label.toInt(16))
                                                }
                                            }
                                            .testTag("hex_key_$label")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                                            when (label) {
                                                "DEL" -> Icon(
                                                    Icons.AutoMirrored.Rounded.Backspace,
                                                    contentDescription = "Delete byte",
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                "INS+" -> Icon(
                                                    Icons.Rounded.Add,
                                                    contentDescription = "Insert 0x00 byte",
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                else -> Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = mono,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = if (isAction) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface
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
        }
    }

    if (showGotoDialog) {
        var offsetText by remember { mutableStateOf("0x" + (windowBaseOffset + cursorIndex).toString(16).uppercase(Locale.ROOT)) }
        AlertDialog(
            onDismissRequest = { showGotoDialog = false },
            title = { Text("Go to Offset") },
            text = {
                OutlinedTextField(
                    value = offsetText,
                    onValueChange = { offsetText = it },
                    label = { Text("Hex (0x1A0) or Decimal byte index") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = offsetText.trim()
                    val target = if (trimmed.startsWith("0x", ignoreCase = true)) {
                        trimmed.substring(2).toLongOrNull(16)
                    } else {
                        trimmed.toLongOrNull(10) ?: trimmed.toLongOrNull(16)
                    }
                    if (target != null) {
                        if (isPagedMode && canPageRandomAccess) {
                            val clamped = target.coerceIn(0L, (totalFileSize - 1L).coerceAtLeast(0L))
                            loadWindowAt(clamped)
                        } else if (bytes.isNotEmpty()) {
                            cursorIndex = target.toInt().coerceIn(0, bytes.lastIndex)
                            lowNibbleNext = false
                            scope.launch { listState.animateScrollToItem(cursorIndex / bytesPerRowState) }
                        }
                    }
                    showGotoDialog = false
                }) { Text("Jump") }
            },
            dismissButton = {
                TextButton(onClick = { showGotoDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAsciiInjectDialog) {
        AlertDialog(
            onDismissRequest = { showAsciiInjectDialog = false },
            title = { Text("Write ASCII / UTF-8 Bytes") },
            text = {
                OutlinedTextField(
                    value = asciiInjectInput,
                    onValueChange = { asciiInjectInput = it },
                    label = { Text("Text at 0x${cursorIndex.toString(16).uppercase(Locale.ROOT)}") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    insertAsciiText(asciiInjectInput)
                    asciiInjectInput = ""
                    showAsciiInjectDialog = false
                }) { Text(if (insertMode) "Insert Bytes" else "Overwrite Bytes") }
            },
            dismissButton = {
                TextButton(onClick = { showAsciiInjectDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showOpenSourcePicker) {
        val nonDirFiles = remember(workspaceFiles) { workspaceFiles.filter { !it.isDirectory } }
        AlertDialog(
            onDismissRequest = { showOpenSourcePicker = false },
            title = { Text("Open File in Hex Editor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenUri != null) {
                        Button(
                            onClick = {
                                showOpenSourcePicker = false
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
                            text = "Or pick from active pane:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(nonDirFiles.size, key = { nonDirFiles[it].id }) { i ->
                                val item = nonDirFiles[i]
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            showOpenSourcePicker = false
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
                                            text = FileClassifier.formatBytes(item.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOpenSourcePicker = false }) { Text("Close") }
            }
        )
    }

    if (showOpenBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Open File in Hex Editor",
            subtitle = "Browse PaneVault storage directly",
            initialFolderPath = File(node.path).parent,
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

    if (showSaveCopyBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.SAVE_AS,
            title = "Save Binary Copy As",
            subtitle = "Save directly via PaneVault",
            defaultSaveFileName = node.name.ifBlank { "edited.bin" },
            initialFolderPath = File(node.path).parent,
            onSaveTargetSelected = { dirPath, dirUri, dirBackend, fileName ->
                showSaveCopyBrowser = false
                val payload = bytesPendingSaveCopy ?: return@PaneVaultFileBrowserDialog
                bytesPendingSaveCopy = null
                isSaving = true
                scope.launch {
                    writeBytesToPaneVaultTarget(
                        context = context,
                        dirPath = dirPath,
                        dirUri = dirUri,
                        dirBackend = dirBackend,
                        fileName = fileName,
                        bytes = payload,
                        mimeType = "application/octet-stream"
                    ).fold(
                        onSuccess = { saved ->
                            Toast.makeText(context, "Saved copy to $saved", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    )
                    isSaving = false
                }
            },
            onDismiss = {
                showSaveCopyBrowser = false
                bytesPendingSaveCopy = null
            }
        )
    }
}

@Composable
private fun InspectorChip(label: String, value: String, mono: androidx.compose.ui.text.font.FontFamily) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
