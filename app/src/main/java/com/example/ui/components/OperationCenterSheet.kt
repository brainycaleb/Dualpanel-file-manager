package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ops.LogLevel
import com.example.data.ops.OperationJobItem
import com.example.data.ops.OperationJobStatus
import com.example.data.ops.OperationLog
import com.example.data.ops.OperationLogEntry
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OperationCenterSheet(
    jobs: List<OperationJobItem>,
    logs: List<OperationLogEntry>,
    onTogglePauseJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onClearFinishedJobs: () -> Unit,
    onClearLogs: () -> Unit,
    onNotify: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var logFilter by remember { mutableStateOf<LogLevel?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val filteredLogs = remember(logs, logFilter) {
        if (logFilter == null) logs else logs.filter { it.level == logFilter }
    }
    val activeJobsCount = remember(jobs) { jobs.count { it.isActive } }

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
                                text = "Queue & Diagnostics",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "$activeJobsCount active • ${logs.size} log entries",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selectedTab == 0 && jobs.any { !it.isActive }) {
                            IconButton(onClick = onClearFinishedJobs) {
                                Icon(Icons.Rounded.ClearAll, contentDescription = "Clear finished jobs")
                            }
                        }
                        if (selectedTab == 1) {
                            IconButton(onClick = {
                                val text = OperationLog.exportAsText(logFilter)
                                clipboard.setText(AnnotatedString(text))
                                onNotify("Copied ${filteredLogs.size} log entries")
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy log")
                            }
                            IconButton(onClick = onClearLogs) {
                                Icon(Icons.Rounded.ClearAll, contentDescription = "Clear log")
                            }
                        }
                    }

                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Queue ($activeJobsCount)") },
                            modifier = Modifier.testTag("ops_tab_queue")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Diagnostics (${logs.size})") },
                            modifier = Modifier.testTag("ops_tab_logs")
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (selectedTab == 0) {
                if (jobs.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.TaskAlt,
                            contentDescription = null,
                            tint = ext.progressAccent.copy(alpha = 0.6f),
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
                                shape = RoundedCornerShape(style.cornerRadius.coerceAtLeast(10.dp)),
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
                                                    tint = ext.progressAccent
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
                                                color = if (job.status == OperationJobStatus.PAUSED) Color(0xFFF59E0B) else ext.progressAccent
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                progress = { job.progressFraction },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = if (job.status == OperationJobStatus.PAUSED) Color(0xFFF59E0B) else ext.progressAccent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = logFilter == null,
                            onClick = { logFilter = null },
                            label = { Text("All (${logs.size})") }
                        )
                        FilterChip(
                            selected = logFilter == LogLevel.INFO,
                            onClick = { logFilter = LogLevel.INFO },
                            label = { Text("Info (${logs.count { it.level == LogLevel.INFO }})") }
                        )
                        FilterChip(
                            selected = logFilter == LogLevel.WARN,
                            onClick = { logFilter = LogLevel.WARN },
                            label = { Text("Warn (${logs.count { it.level == LogLevel.WARN }})") }
                        )
                        FilterChip(
                            selected = logFilter == LogLevel.ERROR,
                            onClick = { logFilter = LogLevel.ERROR },
                            label = { Text("Error (${logs.count { it.level == LogLevel.ERROR }})") }
                        )
                    }

                    if (filteredLogs.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No diagnostic entries for this filter.", style = MaterialTheme.typography.bodyMedium)
                            if (logFilter != null) {
                                TextButton(onClick = { logFilter = null }) { Text("Show all entries") }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredLogs, key = { it.id }) { entry ->
                                val badgeColor = when (entry.level) {
                                    LogLevel.INFO -> MaterialTheme.colorScheme.primary
                                    LogLevel.WARN -> Color(0xFFF59E0B)
                                    LogLevel.ERROR -> MaterialTheme.colorScheme.error
                                }
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                timeFmt.format(Date(entry.timestampMillis)),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                            Text(
                                                entry.level.badge,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                                color = badgeColor
                                            )
                                            Text(
                                                entry.category,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = ext.badgeAccent
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(entry.message, style = MaterialTheme.typography.bodySmall)
                                        entry.detail?.let { d ->
                                            Text(
                                                d,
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
    }
}
