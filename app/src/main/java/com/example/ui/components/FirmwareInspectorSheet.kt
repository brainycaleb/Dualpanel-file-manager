package com.example.ui.components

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.FirmwareAnalysisEngine
import com.example.data.FirmwareAnalysisResult
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@Composable
fun FirmwareInspectorSheet(
    file: File,
    onDismiss: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val result = remember(file) { FirmwareAnalysisEngine.analyze(file) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("Firmware & Partition Inspector", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text(result.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Container Overview", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            InfoRow("Size", FileClassifier.formatBytes(result.fileSize), mono)
                            InfoRow("Table Type", result.partitionTableType, mono)
                            InfoRow("Boot Magic", result.bootImageMagic ?: "None detected", mono)
                            InfoRow("Sparse Image", if (result.isSparseImage) "Yes (Android Sparse)" else "No", mono)
                            result.signatureMatch?.let {
                                InfoRow("File Signature", "${it.description} (${it.extension})", mono)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Checksums & Cryptography", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            InfoRow("MD5", result.md5, mono)
                            InfoRow("SHA-256", result.sha256, mono)
                        }
                    }
                }

                if (result.partitions.isNotEmpty()) {
                    item {
                        Text("Partitions (${result.partitions.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    items(result.partitions) { part ->
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(part.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Offset: 0x%X".format(part.startOffset), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                    Text("Size: ${FileClassifier.formatBytes(part.sizeBytes)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: FontFamily) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}
