package com.example.ui.components

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.ops.LogLevel
import com.example.data.ops.OperationJobItem
import com.example.data.ops.OperationJobStatus
import com.example.data.ops.OperationLog
import com.example.data.ops.OperationLogEntry
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationCenterSheet(
    jobs: List<OperationJobItem>,
    logs: List<OperationLogEntry>,
    onTogglePauseJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onClearFinishedJobs: () -> Unit,
    onClearLogs: () -> Unit,
    onNotify: (String) -> Unit,
    onClose: () -> Unit,
    onSetLoggingEnabled: (Boolean) -> Unit = { OperationLog.setEnabled(it) },
    onSetLoggingPersistToFile: (Boolean) -> Unit = { OperationLog.setPersistToFile(it) },
    onSetLoggingMinLevel: (LogLevel) -> Unit = { OperationLog.setMinLevel(it) },
    onSetLoggingMaxFileSizeKb: (Int) -> Unit = { OperationLog.setMaxFileSizeKb(it) },
    onSetLoggingCaptureStackTraces: (Boolean) -> Unit = { OperationLog.setCaptureStackTraces(it) },
    onSetLoggingCaptureCrashes: (Boolean) -> Unit = { OperationLog.setCaptureCrashes(it) },
    onToggleLoggingPaused: () -> Unit = { OperationLog.setPaused(!OperationLog.config.value.isPaused) },
    onAddLogMarker: (String) -> Unit = { OperationLog.recordMarker(it) },
    onRotateSessionLog: () -> Unit = { OperationLog.rotateSessionFile() },
    onExportActivityLog: (LogLevel?, String?, String) -> Unit = { minLvl, cat, q ->
        OperationLog.exportCurrentLogToTextFile(filter = minLvl, categoryFilter = cat, searchQuery = q)
            .onSuccess { onNotify("Saved ${it.name} in DPF/Logs/") }
            .onFailure { onNotify("Export failed: ${it.message}") }
    },
    onExportMergedLogs: () -> Unit = {
        OperationLog.exportAllSessionFilesMergedToText()
            .onSuccess { onNotify("Merged to ${it.name} in DPF/Logs/") }
            .onFailure { onNotify("Merge failed: ${it.message}") }
    },
    onDeleteLogFile: (File, () -> Unit) -> Unit = { f, done ->
        OperationLog.deleteLogFile(f)
            .onSuccess { onNotify("Deleted ${f.name}") }
            .onFailure { onNotify("Delete failed: ${it.message}") }
        done()
    },
    onDeleteAllLogFiles: (() -> Unit) -> Unit = { done ->
        OperationLog.deleteAllLogFiles()
            .onSuccess { onNotify("Deleted $it log file(s)") }
            .onFailure { onNotify("Delete failed: ${it.message}") }
        done()
    }
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val clipboard = LocalClipboardManager.current

    val loggerConfig by OperationLog.config.collectAsState()
    val activeSessionFile by OperationLog.currentSessionFile.collectAsState()
    val totalWrittenBytes by OperationLog.totalWrittenToDisk.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var logFilter by remember { mutableStateOf<LogLevel?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var rawTextMode by remember { mutableStateOf(false) }
    var showLoggerSettings by remember { mutableStateOf(false) }
    var showMarkerDialog by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    var savedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var filesRefreshTick by remember { mutableIntStateOf(0) }
    var previewFile by remember { mutableStateOf<Pair<File, String>?>(null) }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
    val fileDateFmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.US) }

    LaunchedEffect(selectedTab, filesRefreshTick, activeSessionFile) {
        if (selectedTab == 2 || showLoggerSettings) {
            savedFiles = withContext(Dispatchers.IO) { OperationLog.listLogFiles() }
        }
    }

    val categories = remember(logs) {
        logs.map { it.category }.distinct().sorted()
    }

    val filteredLogs = remember(logs, logFilter, categoryFilter, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        logs.filter { entry ->
            (logFilter == null || entry.level == logFilter) &&
                (categoryFilter == null || entry.category.equals(categoryFilter, ignoreCase = true)) &&
                (q.isEmpty() ||
                    entry.message.lowercase(Locale.ROOT).contains(q) ||
                    entry.category.lowercase(Locale.ROOT).contains(q) ||
                    entry.threadName.lowercase(Locale.ROOT).contains(q) ||
                    entry.detail?.lowercase(Locale.ROOT)?.contains(q) == true)
        }
    }

    val activeJobsCount = remember(jobs) { jobs.count { it.isActive } }

    fun shareTextFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "PaneVault Log - ${file.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share plain-text log"))
        }.onFailure { err ->
            OperationLog.error("Logger", "Share log failed: ${file.name}", throwable = err)
            onNotify("Share failed: ${err.message}")
        }
    }

    fun exportAndShareCurrent() {
        scope.launch(Dispatchers.IO) {
            val res = OperationLog.exportCurrentLogToTextFile(
                filter = logFilter,
                categoryFilter = categoryFilter,
                searchQuery = searchQuery
            )
            withContext(Dispatchers.Main) {
                res.onSuccess { file ->
                    filesRefreshTick++
                    shareTextFile(file)
                }.onFailure { err ->
                    onNotify("Share export failed: ${err.message}")
                }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("operation_center_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("ops_center_close_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Queue & Logs")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Queue & Plain-Text Logs",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val logStateLabel = when {
                                !loggerConfig.enabled -> "Logging OFF"
                                loggerConfig.isPaused -> "Paused"
                                else -> "Recording (.txt)"
                            }
                            Text(
                                text = "$activeJobsCount active • ${logs.size} events • $logStateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    !loggerConfig.enabled -> MaterialTheme.colorScheme.error
                                    loggerConfig.isPaused -> Color(0xFFD97706)
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        if (selectedTab == 0 && jobs.any { !it.isActive }) {
                            IconButton(onClick = onClearFinishedJobs, modifier = Modifier.testTag("ops_clear_jobs_btn")) {
                                Icon(Icons.Rounded.ClearAll, contentDescription = "Clear finished jobs")
                            }
                        }
                        if (selectedTab == 1) {
                            IconButton(
                                onClick = { showLoggerSettings = !showLoggerSettings },
                                modifier = Modifier.testTag("ops_log_settings_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Tune,
                                    contentDescription = "Logger settings",
                                    tint = if (showLoggerSettings) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = {
                                    val text = OperationLog.exportAsText(
                                        filter = logFilter,
                                        categoryFilter = categoryFilter,
                                        searchQuery = searchQuery
                                    )
                                    clipboard.setText(AnnotatedString(text))
                                    onNotify("Copied ${filteredLogs.size} plain-text log entries")
                                },
                                modifier = Modifier.testTag("ops_copy_logs_btn")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy plain-text log")
                            }
                            IconButton(
                                onClick = { exportAndShareCurrent() },
                                modifier = Modifier.testTag("ops_share_logs_btn")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share .txt log")
                            }
                        }
                        if (selectedTab == 2) {
                            IconButton(
                                onClick = { filesRefreshTick++ },
                                modifier = Modifier.testTag("ops_refresh_files_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh saved log files")
                            }
                            if (savedFiles.isNotEmpty()) {
                                IconButton(
                                    onClick = { showDeleteAllConfirm = true },
                                    modifier = Modifier.testTag("ops_delete_all_files_btn")
                                ) {
                                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Delete all log files", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Queue ($activeJobsCount)", maxLines = 1) },
                            modifier = Modifier.testTag("ops_tab_queue")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Activity (${logs.size})", maxLines = 1) },
                            modifier = Modifier.testTag("ops_tab_logs")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text(".txt Files", maxLines = 1) },
                            modifier = Modifier.testTag("ops_tab_files")
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (selectedTab) {
                0 -> QueueTabContent(
                    jobs = jobs,
                    extAccent = ext.progressAccent,
                    cornerRadius = style.cornerRadius,
                    onTogglePauseJob = onTogglePauseJob,
                    onCancelJob = onCancelJob
                )

                1 -> {
                    Column(Modifier.fillMaxSize()) {
                        // Quick User Controls Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = loggerConfig.enabled,
                                onClick = { onSetLoggingEnabled(!loggerConfig.enabled) },
                                label = { Text(if (loggerConfig.enabled) "ON" else "OFF") },
                                leadingIcon = {
                                    Icon(
                                        if (loggerConfig.enabled) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("ops_log_master_toggle")
                            )
                            AssistChip(
                                onClick = onToggleLoggingPaused,
                                leadingIcon = {
                                    Icon(
                                        if (loggerConfig.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (loggerConfig.isPaused) "Resume" else "Pause") },
                                modifier = Modifier.testTag("ops_log_pause_btn")
                            )
                            AssistChip(
                                onClick = { showMarkerDialog = true },
                                leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Marker") },
                                modifier = Modifier.testTag("ops_log_marker_btn")
                            )
                            AssistChip(
                                onClick = {
                                    onExportActivityLog(logFilter, categoryFilter, searchQuery)
                                    filesRefreshTick++
                                },
                                leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Save .txt") },
                                modifier = Modifier.testTag("ops_log_save_txt_btn")
                            )
                            AssistChip(
                                onClick = {
                                    onRotateSessionLog()
                                    filesRefreshTick++
                                },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Rotate") },
                                modifier = Modifier.testTag("ops_log_rotate_btn")
                            )
                            FilterChip(
                                selected = rawTextMode,
                                onClick = { rawTextMode = !rawTextMode },
                                leadingIcon = {
                                    Icon(
                                        if (rawTextMode) Icons.Rounded.Code else Icons.Rounded.ViewAgenda,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (rawTextMode) "Raw .txt" else "Cards") },
                                modifier = Modifier.testTag("ops_log_view_mode_btn")
                            )
                            AssistChip(
                                onClick = onClearLogs,
                                leadingIcon = { Icon(Icons.Rounded.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Clear") },
                                modifier = Modifier.testTag("ops_log_clear_btn")
                            )
                        }

                        // Expandable Logger Settings Panel
                        AnimatedVisibility(visible = showLoggerSettings) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Plain-Text Logger Configuration",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Session: ${activeSessionFile?.name ?: "none"} • Disk written: ${totalWrittenBytes / 1024} KB",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    LoggerSettingRow(
                                        title = "Save Logs to Disk (.txt)",
                                        subtitle = "Write live logs under DPF/Logs/",
                                        checked = loggerConfig.persistToFile,
                                        onCheckedChange = onSetLoggingPersistToFile,
                                        tag = "ops_cfg_persist"
                                    )
                                    LoggerSettingRow(
                                        title = "Include Full Stack Traces",
                                        subtitle = "Capture stack traces for errors in plain text",
                                        checked = loggerConfig.captureStackTraces,
                                        onCheckedChange = onSetLoggingCaptureStackTraces,
                                        tag = "ops_cfg_stacks"
                                    )
                                    LoggerSettingRow(
                                        title = "Capture Uncaught Crashes",
                                        subtitle = "Write panevault_crash_*.txt on unexpected crashes",
                                        checked = loggerConfig.captureCrashes,
                                        onCheckedChange = onSetLoggingCaptureCrashes,
                                        tag = "ops_cfg_crashes"
                                    )
                                    Text("Minimum Recorded Severity", style = MaterialTheme.typography.labelMedium)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LogLevel.entries.forEach { lvl ->
                                            FilterChip(
                                                selected = loggerConfig.minLevel == lvl,
                                                onClick = { onSetLoggingMinLevel(lvl) },
                                                label = { Text(lvl.badge.trim()) }
                                            )
                                        }
                                    }
                                    Text("Rotate File Size", style = MaterialTheme.typography.labelMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(512, 1024, 2048, 5120).forEach { kb ->
                                            val label = if (kb >= 1024) "${kb / 1024} MB" else "$kb KB"
                                            FilterChip(
                                                selected = loggerConfig.maxFileSizeKb == kb,
                                                onClick = { onSetLoggingMaxFileSizeKb(kb) },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Search bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search action, file, category, thread, error…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("ops_log_search_input")
                        )

                        // Level Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = logFilter == null,
                                onClick = { logFilter = null },
                                label = { Text("All (${logs.size})") }
                            )
                            LogLevel.entries.forEach { lvl ->
                                val cnt = logs.count { it.level == lvl }
                                FilterChip(
                                    selected = logFilter == lvl,
                                    onClick = { logFilter = if (logFilter == lvl) null else lvl },
                                    label = { Text("${lvl.badge.trim()} ($cnt)") },
                                    colors = if (lvl == LogLevel.ERROR || lvl == LogLevel.FATAL) {
                                        FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    } else FilterChipDefaults.filterChipColors()
                                )
                            }
                        }

                        // Category Filter Strip
                        if (categories.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = categoryFilter == null,
                                    onClick = { categoryFilter = null },
                                    label = { Text("All Modules") }
                                )
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = categoryFilter == cat,
                                        onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }

                        if (filteredLogs.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No plain-text log entries match this filter.", style = MaterialTheme.typography.bodyMedium)
                                if (logFilter != null || categoryFilter != null || searchQuery.isNotBlank()) {
                                    TextButton(onClick = {
                                        logFilter = null
                                        categoryFilter = null
                                        searchQuery = ""
                                    }) { Text("Reset filters") }
                                }
                            }
                        } else if (rawTextMode) {
                            val rawText = remember(filteredLogs, logFilter, categoryFilter, searchQuery) {
                                OperationLog.exportAsText(
                                    filter = logFilter,
                                    categoryFilter = categoryFilter,
                                    searchQuery = searchQuery,
                                    chronological = false
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = rawText,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = mono,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredLogs, key = { it.id }) { entry ->
                                    val badgeColor = when (entry.level) {
                                        LogLevel.DEBUG -> MaterialTheme.colorScheme.outline
                                        LogLevel.INFO -> MaterialTheme.colorScheme.primary
                                        LogLevel.WARN -> Color(0xFFD97706)
                                        LogLevel.ERROR -> MaterialTheme.colorScheme.error
                                        LogLevel.FATAL -> Color(0xFF991B1B)
                                    }
                                    Card(
                                        shape = RoundedCornerShape(8.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "#${entry.seq}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                                Text(
                                                    timeFmt.format(Date(entry.timestampMillis)),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = badgeColor.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        entry.level.badge.trim(),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                                        color = badgeColor,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                Text(
                                                    entry.category,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = ext.badgeAccent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Text(entry.message, style = MaterialTheme.typography.bodySmall)
                                            entry.detail?.let { d ->
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    d,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 10.5.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 8,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                "thread: ${entry.threadName}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 9.5.sp),
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> { // Saved plain-text log files
                    Column(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onExportMergedLogs()
                                    filesRefreshTick++
                                },
                                enabled = savedFiles.isNotEmpty(),
                                modifier = Modifier.weight(1f).testTag("ops_merge_logs_btn")
                            ) {
                                Icon(Icons.Rounded.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Merge All .txt", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    onRotateSessionLog()
                                    filesRefreshTick++
                                },
                                modifier = Modifier.weight(1f).testTag("ops_new_session_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Session", maxLines = 1)
                            }
                        }

                        Text(
                            "Stored strictly as plain-text UTF-8 (.txt) under DPF/Logs/.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (savedFiles.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No saved .txt log files yet.", style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(savedFiles, key = { it.absolutePath }) { file ->
                                    val isCrash = file.name.contains("crash", ignoreCase = true)
                                    val isActive = activeSessionFile?.absolutePath == file.absolutePath
                                    val accent = when {
                                        isCrash -> MaterialTheme.colorScheme.error
                                        isActive -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Card(
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                scope.launch(Dispatchers.IO) {
                                                    val body = OperationLog.readLogFileTail(file)
                                                    withContext(Dispatchers.Main) {
                                                        previewFile = file to body
                                                    }
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Description, contentDescription = null, tint = accent)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    file.name,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val tagLabel = when {
                                                    isCrash -> "CRASH REPORT • "
                                                    isActive -> "ACTIVE SESSION • "
                                                    file.name.contains("export") -> "EXPORT • "
                                                    else -> ""
                                                }
                                                Text(
                                                    "$tagLabel${(file.length() / 1024f).let { String.format(Locale.US, "%.1f KB", it) }} • ${fileDateFmt.format(Date(file.lastModified()))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent
                                                )
                                            }
                                            IconButton(onClick = { shareTextFile(file) }) {
                                                Icon(Icons.Rounded.Share, contentDescription = "Share ${file.name}")
                                            }
                                            IconButton(onClick = {
                                                onDeleteLogFile(file) { filesRefreshTick++ }
                                            }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${file.name}", tint = MaterialTheme.colorScheme.error)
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

    if (showMarkerDialog) {
        var markerText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMarkerDialog = false },
            title = { Text("Insert Log Checkpoint") },
            text = {
                OutlinedTextField(
                    value = markerText,
                    onValueChange = { markerText = it },
                    label = { Text("Checkpoint label") },
                    placeholder = { Text("e.g. Before extracting archive") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAddLogMarker(markerText.ifBlank { "User Checkpoint" })
                    showMarkerDialog = false
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { showMarkerDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            title = { Text("Delete all saved .txt logs?") },
            text = { Text("Removes all session logs, exports, and crash reports from DPF/Logs/. A fresh session file will start if file persistence is enabled.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAllLogFiles { filesRefreshTick++ }
                    }
                ) { Text("Delete All") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAllConfirm = false }) { Text("Cancel") } }
        )
    }

    previewFile?.let { (file, text) ->
        ModalBottomSheet(onDismissRequest = { previewFile = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${file.length()} bytes • UTF-8 plain text", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(text))
                        onNotify("Copied ${file.name} contents")
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy file text")
                    }
                    IconButton(onClick = { shareTextFile(file) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share file")
                    }
                }
                HorizontalDivider()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp, lineHeight = 16.sp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTabContent(
    jobs: List<OperationJobItem>,
    extAccent: Color,
    cornerRadius: androidx.compose.ui.unit.Dp,
    onTogglePauseJob: (String) -> Unit,
    onCancelJob: (String) -> Unit
) {
    if (jobs.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Rounded.TaskAlt,
                contentDescription = null,
                tint = extAccent.copy(alpha = 0.6f),
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text("No active or recent jobs", style = MaterialTheme.typography.titleMedium)
            Text(
                "Copies, moves, archive operations, and trash tasks appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(jobs, key = { it.id }) { job ->
                Card(
                    shape = RoundedCornerShape(cornerRadius.coerceAtLeast(10.dp)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${job.kind} · ${job.title}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    job.errorMessage ?: job.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (job.status == OperationJobStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (job.isActive && job.canPause) {
                                IconButton(onClick = { onTogglePauseJob(job.id) }) {
                                    Icon(
                                        if (job.status == OperationJobStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = if (job.status == OperationJobStatus.PAUSED) "Resume job" else "Pause job",
                                        tint = extAccent
                                    )
                                }
                            }
                            if (job.isActive && job.canCancel) {
                                IconButton(onClick = { onCancelJob(job.id) }) {
                                    Icon(
                                        Icons.Rounded.Cancel,
                                        contentDescription = "Cancel job",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (job.status == OperationJobStatus.COMPLETED) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Completed", tint = Color(0xFF10B981))
                            }
                            if (job.status == OperationJobStatus.FAILED) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = "Failed", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (job.isActive) {
                            if (job.isIndeterminate) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (job.status == OperationJobStatus.PAUSED) Color(0xFFF59E0B) else extAccent
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { job.progressFraction },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = if (job.status == OperationJobStatus.PAUSED) Color(0xFFF59E0B) else extAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoggerSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}
