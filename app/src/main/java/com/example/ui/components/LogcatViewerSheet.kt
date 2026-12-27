package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.LogAnalysisEngine
import com.example.data.LogEntry
import com.example.data.LogIssueFinding
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogcatViewerSheet(
    file: File? = null,
    useRoot: Boolean = false,
    embedded: Boolean = false,
    onRefreshFiles: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var activeLocalFile by remember(file) { mutableStateOf(file) }
    var activeUri by remember { mutableStateOf<Uri?>(null) }
    var activeUriLabel by remember { mutableStateOf<String?>(null) }

    var entries by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Log Stream, 1=Issues Finder
    var searchQuery by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var selectedSeverity by remember { mutableStateOf("ALL") }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var highlightedIndex by remember { mutableIntStateOf(-1) }

    var showImportDialog by remember { mutableStateOf(false) }
    var savedAppLogs by remember { mutableStateOf<List<File>>(emptyList()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportFilteredOnly by remember { mutableStateOf(false) }
    var exportIncludeIssues by remember { mutableStateOf(true) }
    var exportAsLogExtension by remember { mutableStateOf(true) }

    val isLiveMode = activeLocalFile == null && activeUri == null
    val sourceLabel = activeLocalFile?.name
        ?: activeUriLabel
        ?: if (useRoot) "Live System Logcat (Root)" else "Live App Logcat"

    fun loadLogs() {
        isLoading = true
        scope.launch {
            val local = activeLocalFile
            val uri = activeUri
            when {
                local != null && local.exists() -> {
                    entries = withContext(Dispatchers.IO) { LogAnalysisEngine.parseLogFile(local) }
                    statusBanner = "Imported ${entries.size} lines from ${local.name}"
                }
                uri != null -> {
                    LogAnalysisEngine.importLogFromUri(context, uri).fold(
                        onSuccess = { (name, parsed) ->
                            activeUriLabel = name
                            entries = parsed
                            statusBanner = "Imported ${parsed.size} lines from $name"
                        },
                        onFailure = { err ->
                            statusBanner = "Import failed: ${err.message}"
                        }
                    )
                }
                else -> {
                    LogAnalysisEngine.captureLiveLogcat(maxLines = 800, useRoot = useRoot).fold(
                        onSuccess = {
                            entries = it
                            statusBanner = if (it.isEmpty()) "No logcat entries returned" else "Captured ${it.size} live log lines"
                        },
                        onFailure = {
                            statusBanner = "Logcat capture failed: ${it.message}"
                        }
                    )
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(activeLocalFile, activeUri, useRoot) { loadLogs() }

    val issues = remember(entries) { LogAnalysisEngine.detectIssues(entries) }
    val severityCounts = remember(entries) { entries.groupingBy { it.severity }.eachCount() }

    val regexError = remember(searchQuery, useRegex) {
        if (useRegex && searchQuery.isNotBlank()) {
            runCatching { Regex(searchQuery, RegexOption.IGNORE_CASE) }.exceptionOrNull()?.message
        } else null
    }

    val filteredEntries = remember(entries, searchQuery, selectedSeverity, useRegex) {
        val regex = if (useRegex && searchQuery.isNotBlank()) {
            runCatching { Regex(searchQuery, RegexOption.IGNORE_CASE) }.getOrNull()
        } else null
        entries.mapIndexedNotNull { idx, entry ->
            val matchesSev = selectedSeverity == "ALL" ||
                (selectedSeverity == "ERR" && (entry.severity == "E" || entry.severity == "F")) ||
                entry.severity == selectedSeverity
            val matchesSearch = when {
                searchQuery.isBlank() -> true
                useRegex && regex == null -> false
                regex != null -> regex.containsMatchIn(entry.tag) || regex.containsMatchIn(entry.message)
                else -> entry.tag.contains(searchQuery, true) || entry.message.contains(searchQuery, true)
            }
            if (matchesSev && matchesSearch) idx to entry else null
        }
    }

    val entriesForExport = remember(entries, filteredEntries, exportFilteredOnly) {
        if (exportFilteredOnly) filteredEntries.map { it.second } else entries
    }

    var showImportBrowser by remember { mutableStateOf(false) }
    var showExportBrowser by remember { mutableStateOf(false) }
    var pendingExportName by remember { mutableStateOf("logcat.log") }

    fun openImportPicker() {
        savedAppLogs = LogAnalysisEngine.listSavedLogsInAppDir(context)
        showImportDialog = true
    }

    fun exportToDpfLogs() {
        val exportList = entriesForExport
        val exportIssues = if (exportIncludeIssues) LogAnalysisEngine.detectIssues(exportList) else emptyList()
        scope.launch {
            val ext = if (exportAsLogExtension) "log" else "txt"
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outDir = File(context.filesDir, "DPF/Logs").apply { mkdirs() }
            val outFile = File(outDir, "logcat_$stamp.$ext")
            val result = withContext(Dispatchers.IO) {
                LogAnalysisEngine.exportLogs(
                    entries = exportList,
                    outputFile = outFile,
                    issues = exportIssues,
                    includeIssuesHeader = exportIncludeIssues,
                    sourceLabel = sourceLabel
                )
            }
            result.fold(
                onSuccess = { count ->
                    onRefreshFiles()
                    statusBanner = "Saved $count lines to DPF/Logs/${outFile.name}"
                    Toast.makeText(context, "Saved DPF/Logs/${outFile.name}", Toast.LENGTH_LONG).show()
                },
                onFailure = { err ->
                    statusBanner = "Save failed: ${err.message}"
                    Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    fun shareExportedLog() {
        val exportList = entriesForExport
        val exportIssues = if (exportIncludeIssues) LogAnalysisEngine.detectIssues(exportList) else emptyList()
        scope.launch {
            val ext = if (exportAsLogExtension) "log" else "txt"
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val tmp = File(context.cacheDir, "share_logcat_$stamp.$ext")
            val res = withContext(Dispatchers.IO) {
                LogAnalysisEngine.exportLogs(
                    entries = exportList,
                    outputFile = tmp,
                    issues = exportIssues,
                    includeIssuesHeader = exportIncludeIssues,
                    sourceLabel = sourceLabel
                )
            }
            res.onSuccess {
                runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Logcat Export ($sourceLabel)")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Logcat File"))
                }.onFailure { err ->
                    Toast.makeText(context, "Share failed: ${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(activeTab, highlightedIndex, filteredEntries.size) {
        if (activeTab == 0 && highlightedIndex >= 0) {
            val targetPos = filteredEntries.indexOfFirst { it.first == highlightedIndex }
            if (targetPos >= 0) {
                listState.animateScrollToItem(targetPos)
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!embedded) Modifier.windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars) else Modifier)
        ) {
            if (!embedded) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Logcat & Issue Finder", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { openImportPicker() },
                            modifier = Modifier.testTag("logcat_header_import_btn")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Import logcat file")
                        }
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = entries.isNotEmpty(),
                            modifier = Modifier.testTag("logcat_header_export_btn")
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = "Export logcat file")
                        }
                        IconButton(onClick = { loadLogs() }, modifier = Modifier.testTag("logcat_refresh_btn")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Capture or reload logs")
                        }
                        if (isLiveMode) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        LogAnalysisEngine.clearLogcatBuffer(useRoot)
                                        entries = emptyList()
                                        statusBanner = "Logcat buffer cleared"
                                    }
                                },
                                modifier = Modifier.testTag("logcat_clear_btn")
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear buffer")
                            }
                        }
                    }
                }
            }

            // Import / Export / Live Capture Operations Strip (available in both Standalone and Embedded modes)
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { openImportPicker() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("logcat_import_btn"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", maxLines = 1)
                    }
                    Button(
                        onClick = { showExportDialog = true },
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("logcat_export_btn"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", maxLines = 1)
                    }
                    if (!isLiveMode) {
                        FilledTonalButton(
                            onClick = {
                                activeLocalFile = null
                                activeUri = null
                                activeUriLabel = null
                                highlightedIndex = -1
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("logcat_live_btn"),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Live Logcat", maxLines = 1)
                        }
                    } else if (embedded) {
                        FilledTonalButton(
                            onClick = { loadLogs() },
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh", maxLines = 1)
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Logs (${filteredEntries.size})") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Issues (${issues.size})")
                            if (issues.any { it.severity == "CRITICAL" || it.severity == "ERROR" }) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                )
            }

            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            when (activeTab) {
                0 -> {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search tag, error, exception...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("logcat_search_input")
                            )
                            FilterChip(
                                selected = useRegex,
                                onClick = { useRegex = !useRegex },
                                label = { Text(".*") }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val chips = listOf(
                                "ALL" to "All (${entries.size})",
                                "ERR" to "Errors (${(severityCounts["E"] ?: 0) + (severityCounts["F"] ?: 0)})",
                                "W" to "Warn (${severityCounts["W"] ?: 0})",
                                "I" to "Info (${severityCounts["I"] ?: 0})",
                                "D" to "Debug (${severityCounts["D"] ?: 0})",
                                "V" to "Verbose (${severityCounts["V"] ?: 0})"
                            )
                            chips.forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedSeverity == key,
                                    onClick = { selectedSeverity = key },
                                    label = { Text(label, maxLines = 1) },
                                    colors = if (key == "ERR") FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                    ) else FilterChipDefaults.filterChipColors()
                                )
                            }
                        }

                        if (regexError != null) {
                            Text(
                                "Invalid regex: $regexError",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        statusBanner?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            if (filteredEntries.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("No matching log entries.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        OutlinedButton(
                                            onClick = { openImportPicker() },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Import a .log / .txt file")
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize().padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    itemsIndexed(filteredEntries) { _, (origIdx, entry) ->
                                        val isHighlight = origIdx == highlightedIndex
                                        val sevColor = when (entry.severity) {
                                            "F" -> Color(0xFFB91C1C)
                                            "E" -> MaterialTheme.colorScheme.error
                                            "W" -> Color(0xFFD97706)
                                            "D" -> MaterialTheme.colorScheme.secondary
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                        val bgColor = when {
                                            isHighlight -> sevColor.copy(alpha = 0.25f)
                                            entry.severity == "F" || entry.severity == "E" -> sevColor.copy(alpha = 0.12f)
                                            entry.severity == "W" -> sevColor.copy(alpha = 0.09f)
                                            else -> Color.Transparent
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(bgColor)
                                                .clickable {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(ClipData.newPlainText("Logcat Entry", LogAnalysisEngine.formatEntryLine(entry)))
                                                    Toast.makeText(context, "Copied log line", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(entry.severity, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), color = sevColor)
                                                if (entry.timestamp.isNotBlank()) {
                                                    Text(entry.timestamp, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 9.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                Text("[${entry.tag}]", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold), color = sevColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(
                                                entry.message,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp),
                                                color = if (entry.severity == "F" || entry.severity == "E") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> { // Issues Finder
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (issues.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                    Text("No critical issues detected", style = MaterialTheme.typography.titleSmall)
                                    Text("Scanned ${entries.size} log lines for crashes, ANRs, OOMs, and exceptions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(issues) { _, issue ->
                                    val color = when (issue.severity) {
                                        "CRITICAL" -> Color(0xFFB91C1C)
                                        "ERROR" -> MaterialTheme.colorScheme.error
                                        else -> Color(0xFFD97706)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = color.copy(alpha = 0.08f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedSeverity = "ALL"
                                                searchQuery = ""
                                                highlightedIndex = issue.entryIndex
                                                activeTab = 0
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(shape = RoundedCornerShape(4.dp), color = color) {
                                                    Text(issue.severity, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                                }
                                                Text(issue.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("×${issue.occurrences}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), color = color)
                                            }
                                            Text("[${issue.tag}] ${issue.detail}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text("Hint: ${issue.hint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    if (showImportDialog) {
        LogcatImportDialog(
            savedAppLogs = savedAppLogs,
            onBrowseDevice = {
                showImportDialog = false
                showImportBrowser = true
            },
            onPickLocalFile = { picked ->
                showImportDialog = false
                activeUri = null
                activeUriLabel = null
                activeLocalFile = picked
                highlightedIndex = -1
                activeTab = 0
            },
            onDismiss = { showImportDialog = false }
        )
    }

    if (showExportDialog) {
        LogcatExportDialog(
            totalCount = entries.size,
            filteredCount = filteredEntries.size,
            issuesCount = issues.size,
            filteredOnly = exportFilteredOnly,
            includeIssuesHeader = exportIncludeIssues,
            asLogExtension = exportAsLogExtension,
            onFilteredOnlyChange = { exportFilteredOnly = it },
            onIncludeIssuesHeaderChange = { exportIncludeIssues = it },
            onAsLogExtensionChange = { exportAsLogExtension = it },
            onSaveToDeviceStorage = {
                showExportDialog = false
                val ext = if (exportAsLogExtension) "log" else "txt"
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                pendingExportName = "logcat_$stamp.$ext"
                showExportBrowser = true
            },
            onSaveToDpfLogs = {
                showExportDialog = false
                exportToDpfLogs()
            },
            onShare = {
                showExportDialog = false
                shareExportedLog()
            },
            onCopyClipboard = {
                showExportDialog = false
                val exportList = entriesForExport
                val exportIssues = if (exportIncludeIssues) LogAnalysisEngine.detectIssues(exportList) else emptyList()
                val text = LogAnalysisEngine.buildExportText(exportList, exportIssues, exportIncludeIssues, sourceLabel)
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val safeText = if (text.length > 250_000) text.takeLast(250_000) else text
                cm?.setPrimaryClip(ClipData.newPlainText("PaneVault Logcat Export", safeText))
                Toast.makeText(context, "Copied ${exportList.size} logcat lines", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showExportDialog = false }
        )
    }

    if (showImportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Import Logcat File",
            subtitle = "Browse PaneVault storage directly",
            extensionFilter = listOf("log", "txt"),
            filterLabel = "Log Files",
            onFilesSelected = { nodes ->
                showImportBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                scope.launch {
                    val staged = stagePaneVaultNodeToFile(context, picked, "logcat_imports")
                    if (staged != null) {
                        activeUri = null
                        activeUriLabel = picked.name
                        activeLocalFile = staged
                        highlightedIndex = -1
                        activeTab = 0
                    } else {
                        statusBanner = "Could not open ${picked.name}"
                    }
                }
            },
            onDismiss = { showImportBrowser = false }
        )
    }

    if (showExportBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.SAVE_AS,
            title = "Export Logcat File",
            subtitle = "Save directly via PaneVault",
            defaultSaveFileName = pendingExportName,
            onSaveTargetSelected = { dirPath, dirUri, dirBackend, fileName ->
                showExportBrowser = false
                val exportList = entriesForExport
                val exportIssues = if (exportIncludeIssues) LogAnalysisEngine.detectIssues(exportList) else emptyList()
                scope.launch {
                    val text = LogAnalysisEngine.buildExportText(exportList, exportIssues, exportIncludeIssues, sourceLabel)
                    writeBytesToPaneVaultTarget(
                        context = context,
                        dirPath = dirPath,
                        dirUri = dirUri,
                        dirBackend = dirBackend,
                        fileName = fileName,
                        bytes = text.toByteArray(Charsets.UTF_8),
                        mimeType = "text/plain"
                    ).fold(
                        onSuccess = { saved ->
                            onRefreshFiles()
                            statusBanner = "Exported ${exportList.size} lines to $saved"
                            Toast.makeText(context, "Exported ${exportList.size} logcat lines", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { err ->
                            statusBanner = "Export failed: ${err.message}"
                            Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            onDismiss = { showExportBrowser = false }
        )
    }
}

@Composable
private fun LogcatImportDialog(
    savedAppLogs: List<File>,
    onBrowseDevice: () -> Unit,
    onPickLocalFile: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val sizeFmt = remember { { b: Long -> if (b >= 1024 * 1024) "${b / (1024 * 1024)} MB" else "${(b / 1024).coerceAtLeast(1)} KB" } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.FileOpen, contentDescription = null) },
        title = { Text("Import Logcat File", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onBrowseDevice,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("logcat_browse_storage_btn")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Browse Device Storage (.log / .txt)")
                }
                Text(
                    text = "Saved App & Session Logs (DPF/Logs)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (savedAppLogs.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "No saved .log or .txt files found in DPF/Logs yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(savedAppLogs, key = { it.absolutePath }) { f ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onPickLocalFile(f) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(f.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sizeFmt(f.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun LogcatExportDialog(
    totalCount: Int,
    filteredCount: Int,
    issuesCount: Int,
    filteredOnly: Boolean,
    includeIssuesHeader: Boolean,
    asLogExtension: Boolean,
    onFilteredOnlyChange: (Boolean) -> Unit,
    onIncludeIssuesHeaderChange: (Boolean) -> Unit,
    onAsLogExtensionChange: (Boolean) -> Unit,
    onSaveToDeviceStorage: () -> Unit,
    onSaveToDpfLogs: () -> Unit,
    onShare: () -> Unit,
    onCopyClipboard: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
        title = { Text("Export Logcat", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (filteredCount != totalCount) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !filteredOnly,
                            onClick = { onFilteredOnlyChange(false) },
                            label = { Text("All ($totalCount)") }
                        )
                        FilterChip(
                            selected = filteredOnly,
                            onClick = { onFilteredOnlyChange(true) },
                            label = { Text("Filtered ($filteredCount)") }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onIncludeIssuesHeaderChange(!includeIssuesHeader) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = includeIssuesHeader, onCheckedChange = onIncludeIssuesHeaderChange)
                    Text("Include Detected Issues Summary ($issuesCount)", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Format:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilterChip(
                        selected = asLogExtension,
                        onClick = { onAsLogExtensionChange(true) },
                        label = { Text(".log") }
                    )
                    FilterChip(
                        selected = !asLogExtension,
                        onClick = { onAsLogExtensionChange(false) },
                        label = { Text(".txt") }
                    )
                }
                HorizontalDivider()
                Button(
                    onClick = onSaveToDeviceStorage,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("logcat_export_saf_btn")
                ) {
                    Icon(Icons.Rounded.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save As (Device Storage)")
                }
                FilledTonalButton(
                    onClick = onSaveToDpfLogs,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("logcat_export_dpf_btn")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save to DPF/Logs/")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("logcat_export_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                    OutlinedButton(
                        onClick = onCopyClipboard,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("logcat_export_copy_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}
