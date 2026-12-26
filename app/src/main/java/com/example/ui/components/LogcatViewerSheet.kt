package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LogAnalysisEngine
import com.example.data.LogEntry
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LogcatViewerSheet(
    file: File? = null,
    useRoot: Boolean = false,
    embedded: Boolean = false,
    onDismiss: () -> Unit
) {
    if (!embedded) BackHandler(onBack = onDismiss)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var entries by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Log Stream, 1=Issues Finder
    var searchQuery by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var selectedSeverity by remember { mutableStateOf("ALL") }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var highlightedIndex by remember { mutableIntStateOf(-1) }

    fun loadLogs() {
        isLoading = true
        scope.launch {
            if (file != null && file.exists()) {
                entries = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    LogAnalysisEngine.parseLogFile(file)
                }
                statusBanner = "Loaded ${entries.size} lines from ${file.name}"
            } else {
                LogAnalysisEngine.captureLiveLogcat(maxLines = 600, useRoot = useRoot).fold(
                    onSuccess = {
                        entries = it
                        statusBanner = if (it.isEmpty()) "No logcat entries returned" else "Captured ${it.size} live log lines"
                    },
                    onFailure = {
                        statusBanner = "Logcat capture failed: ${it.message}"
                    }
                )
            }
            isLoading = false
        }
    }

    LaunchedEffect(file, useRoot) { loadLogs() }

    val issues = remember(entries) { LogAnalysisEngine.detectIssues(entries) }
    val severityCounts = remember(entries) {
        entries.groupingBy { it.severity }.eachCount()
    }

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
                                file?.name ?: (if (useRoot) "Live System Logcat (Root)" else "Live App Logcat"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { loadLogs() }, modifier = Modifier.testTag("logcat_refresh_btn")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Capture / refresh logs")
                        }
                        if (file == null) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        LogAnalysisEngine.clearLogcatBuffer(useRoot)
                                        entries = emptyList()
                                        statusBanner = "Logcat buffer cleared"
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear buffer")
                            }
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
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("No matching log entries.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                                .background(bgColor, RoundedCornerShape(4.dp))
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
}
