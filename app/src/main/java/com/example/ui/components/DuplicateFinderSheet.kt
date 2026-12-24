package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DuplicateProgress
import com.example.data.DuplicateScanReport
import com.example.data.FileClassifier
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.viewmodel.DuplicateSelectionMode

@Composable
fun DuplicateFinderSheet(
    scopeLabel: String,
    scopePath: String,
    isRunning: Boolean,
    progress: DuplicateProgress?,
    report: DuplicateScanReport?,
    selectedPaths: Set<String>,
    onStartScan: (minSizeBytes: Long) -> Unit,
    onCancelScan: () -> Unit,
    onSelectPreset: (DuplicateSelectionMode) -> Unit,
    onTogglePath: (String) -> Unit,
    onQuarantineSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    var minSizeBytes by remember { mutableLongStateOf(1L) }
    var confirmPermanentDelete by remember { mutableStateOf(false) }

    val selectedBytes = remember(report, selectedPaths) {
        report?.groups?.flatMap { it.files }?.filter { it.path in selectedPaths }?.sumOf { it.sizeBytes } ?: 0L
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("duplicate_finder_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("dup_close")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Duplicate Finder")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Duplicate Finder & Fixer",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Text(
                            text = "$scopeLabel • $scopePath",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isRunning) {
                        OutlinedButton(onClick = onCancelScan) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    } else {
                        Button(onClick = { onStartScan(minSizeBytes) }, modifier = Modifier.testTag("dup_scan_btn")) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Scan")
                        }
                    }
                }
            }

            // Min size scope row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Min Size:", style = MaterialTheme.typography.labelMedium)
                listOf(
                    1L to "> 0 B",
                    10_240L to "> 10 KB",
                    102_400L to "> 100 KB",
                    1_048_576L to "> 1 MB"
                ).forEach { (sz, lbl) ->
                    FilterChip(
                        selected = minSizeBytes == sz,
                        onClick = { minSizeBytes = sz },
                        label = { Text(lbl) }
                    )
                }
            }

            if (isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                progress?.let { p ->
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Text(p.phase, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${p.currentFile} • ${p.scanned} processed • ${p.groupsFound} duplicate groups",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (report != null) {
                // Report Summary & Preset Fix Rules
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${report.groups.size} groups (${report.totalDuplicateFiles} files)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "Wasted: ${FileClassifier.formatBytes(report.totalWastedBytes)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (report.groups.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = false,
                                    onClick = { onSelectPreset(DuplicateSelectionMode.KEEP_OLDEST) },
                                    label = { Text("Keep Oldest") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onSelectPreset(DuplicateSelectionMode.KEEP_NEWEST) },
                                    label = { Text("Keep Newest") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onSelectPreset(DuplicateSelectionMode.KEEP_SHORTEST_PATH) },
                                    label = { Text("Keep Shortest Path") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onSelectPreset(DuplicateSelectionMode.CLEAR) },
                                    label = { Text("Clear Selection") }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (report.groups.isEmpty() && !isRunning) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Rounded.FilterNone, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(8.dp))
                            Text("No duplicate files found!", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Scanned ${report.scannedFiles} files (${FileClassifier.formatBytes(report.totalScannedBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(report.groups, key = { "${it.sha256}_${it.sizeBytes}" }) { group ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "SHA-256: ${group.sha256.take(14)}…",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${group.files.size}× ${FileClassifier.formatBytes(group.sizeBytes)} (${FileClassifier.formatBytes(group.wastedBytes)} dup)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                    group.files.forEach { file ->
                                        val checked = file.path in selectedPaths
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onTogglePath(file.path) }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { onTogglePath(file.path) }
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = file.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${file.path} • ${FileClassifier.formatDate(file.lastModifiedMillis)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Action Bar
                    if (report.groups.isNotEmpty()) {
                        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onQuarantineSelected,
                                    enabled = selectedPaths.isNotEmpty() && !isRunning,
                                    modifier = Modifier.weight(1f).testTag("dup_quarantine_btn")
                                ) {
                                    Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Quarantine (${selectedPaths.size})")
                                }
                                Button(
                                    onClick = { confirmPermanentDelete = true },
                                    enabled = selectedPaths.isNotEmpty() && !isRunning,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f).testTag("dup_delete_btn")
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete (${FileClassifier.formatBytes(selectedBytes)})")
                                }
                            }
                        }
                    }
                }
            } else if (!isRunning) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Rounded.FilterNone, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text("3-Stage Exact Hash Duplicate Finder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Groups by size, samples head/mid/tail, and verifies full SHA-256 digests so identical files can be safely quarantined or removed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { onStartScan(minSizeBytes) }) {
                            Text("Scan Active Folder")
                        }
                    }
                }
            }
        }
    }

    if (confirmPermanentDelete) {
        AlertDialog(
            onDismissRequest = { confirmPermanentDelete = false },
            title = { Text("Delete ${selectedPaths.size} Duplicate(s)?") },
            text = {
                Text("This permanently deletes the selected duplicate copies and reclaims ${FileClassifier.formatBytes(selectedBytes)}.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmPermanentDelete = false
                        onDeleteSelected()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { confirmPermanentDelete = false }) { Text("Cancel") }
            }
        )
    }
}
