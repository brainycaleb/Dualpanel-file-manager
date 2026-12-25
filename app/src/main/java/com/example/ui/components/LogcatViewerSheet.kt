package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LogAnalysisEngine
import com.example.data.LogEntry
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@Composable
fun LogcatViewerSheet(
    file: File?,
    onDismiss: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    var searchQuery by remember { mutableStateOf("") }
    var selectedSeverity by remember { mutableStateOf("ALL") }

    val entries = remember(file) {
        if (file != null && file.exists()) {
            LogAnalysisEngine.parseLogFile(file)
        } else {
            // Sample demo live logs if no file provided
            listOf(
                LogEntry("12-25 15:45:01.123", "I", "PaneVault", "System initialized successfully.", "10420"),
                LogEntry("12-25 15:45:02.456", "D", "Workspace", "Loading dual-pane layout configuration...", "10420"),
                LogEntry("12-25 15:45:03.789", "W", "StorageVolume", "External storage volume mounted with SAF.", "10420"),
                LogEntry("12-25 15:45:04.101", "E", "TransactionJournal", "Simulated recoverable journal checkpoint verified.", "10420")
            )
        }
    }

    val filteredEntries = remember(entries, searchQuery, selectedSeverity) {
        entries.filter { entry ->
            val matchesSearch = searchQuery.isBlank() ||
                    entry.tag.contains(searchQuery, true) ||
                    entry.message.contains(searchQuery, true)
            val matchesSeverity = selectedSeverity == "ALL" || entry.severity == selectedSeverity
            matchesSearch && matchesSeverity
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text("Log Analysis & Debugging", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(file?.name ?: "Live Logcat Monitor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Search and Filter Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search logs by tag or keyword...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "V", "D", "I", "W", "E").forEach { sev ->
                    FilterChip(
                        selected = selectedSeverity == sev,
                        onClick = { selectedSeverity = sev },
                        label = { Text(sev) }
                    )
                }
            }

            // Log List Card
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredEntries) { entry ->
                        val sevColor = when (entry.severity) {
                            "E", "F" -> MaterialTheme.colorScheme.error
                            "W" -> MaterialTheme.colorScheme.tertiary
                            "D" -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sevColor.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(entry.severity, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold), color = sevColor)
                            Text(entry.timestamp, style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("[${entry.tag}]", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.secondary)
                            Text(entry.message, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
