package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.ops.ConflictAction
import com.example.data.ops.ConflictItem
import java.io.File

@Composable
fun FileConflictDialog(
    conflicts: List<ConflictItem>,
    onResolveAll: (ConflictAction) -> Unit,
    onResolveIndividual: (ConflictItem, ConflictAction) -> Unit,
    onCompare: (File, File) -> Unit,
    onDismiss: () -> Unit
) {
    var showOnlyConflictsList by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("File Conflicts Detected (${conflicts.size})")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "You are copying or moving items into a location where ${conflicts.size} target file(s) already exist. Choose how to handle these conflicts:",
                    style = MaterialTheme.typography.bodyMedium
                )

                if (conflicts.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (showOnlyConflictsList) "Showing conflict list" else "Batch Actions",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { showOnlyConflictsList = !showOnlyConflictsList }) {
                            Text(if (showOnlyConflictsList) "Hide Details" else "Show Details (${conflicts.size})")
                        }
                    }
                }

                if (showOnlyConflictsList && conflicts.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(conflicts) { conflict ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(conflict.destinationFile.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Src: ${FileClassifier.formatBytes(conflict.sourceFile.length())} • Dst: ${FileClassifier.formatBytes(conflict.destinationFile.length())}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = { onCompare(conflict.sourceFile, conflict.destinationFile) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Compare, contentDescription = "Compare", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onResolveIndividual(conflict, ConflictAction.REPLACE) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Replace", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onResolveIndividual(conflict, ConflictAction.KEEP_BOTH) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.CopyAll, contentDescription = "Keep Both", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onResolveAll(ConflictAction.REPLACE) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Replace All")
                    }
                    Button(
                        onClick = { onResolveAll(ConflictAction.KEEP_BOTH) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Keep Both")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onResolveAll(ConflictAction.SKIP) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Skip All")
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    )
}
