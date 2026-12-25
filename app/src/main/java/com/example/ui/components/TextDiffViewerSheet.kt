package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.example.data.FileComparisonEngine
import com.example.data.TextDiffLine
import com.example.data.TextDiffType
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@Composable
fun TextDiffViewerSheet(
    fileA: File,
    fileB: File,
    onDismiss: () -> Unit,
    onSaveMerged: (String) -> Unit
) {
    var ignoreWhitespace by remember { mutableStateOf(false) }
    var caseSensitive by remember { mutableStateOf(true) }
    val mono = FontFamily.Monospace

    val diffLines = remember(fileA, fileB, ignoreWhitespace, caseSensitive) {
        FileComparisonEngine.compareTextFiles(fileA, fileB, ignoreWhitespace, caseSensitive)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp)
        ) {
            // Header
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
                        Text("Text Comparison", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("${fileA.name} vs ${fileB.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(onClick = {
                    val mergedText = diffLines.joinToString("\n") { it.lineB ?: it.lineA ?: "" }
                    onSaveMerged(mergedText)
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Merged")
                }
            }

            Spacer(Modifier.height(12.dp))

            // Options Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Checkbox(checked = ignoreWhitespace, onCheckedChange = { ignoreWhitespace = it })
                    Text("Ignore Whitespace", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                    Text("Case Sensitive", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Diff Table Header
            Card(
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    Text("File A (${fileA.name})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                    Text("File B (${fileB.name})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                }
            }

            // Diff Lines List
            Card(
                shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                val scrollState = rememberScrollState()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(diffLines) { line ->
                        val bg = when (line.type) {
                            TextDiffType.ADDED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                            TextDiffType.REMOVED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
                            TextDiffType.MODIFIED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)
                            TextDiffType.UNCHANGED -> Color.Transparent
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .horizontalScroll(scrollState),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${line.lineNumA ?: ""} | ${line.lineA ?: ""}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 12.sp),
                                color = if (line.type == TextDiffType.REMOVED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${line.lineNumB ?: ""} | ${line.lineB ?: ""}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 12.sp),
                                color = if (line.type == TextDiffType.ADDED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
