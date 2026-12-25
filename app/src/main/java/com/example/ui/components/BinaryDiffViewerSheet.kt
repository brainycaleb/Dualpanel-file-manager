package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.sp
import com.example.data.BinaryDiffBlock
import com.example.data.FileComparisonEngine
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BinaryDiffViewerSheet(
    fileA: File,
    fileB: File,
    onDismiss: () -> Unit
) {
    val mono = FontFamily.Monospace
    val diffBlocks = remember(fileA, fileB) {
        FileComparisonEngine.compareBinaryFiles(fileA, fileB, 16)
    }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val diffIndices = remember(diffBlocks) {
        diffBlocks.indices.filter { diffBlocks[it].isDifferent }
    }
    var currentDiffIndex by remember { mutableStateOf(0) }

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
                        Text("Binary Hex Comparison", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text("${fileA.name} vs ${fileB.name} • ${diffIndices.size} differences found", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (diffIndices.isNotEmpty()) {
                    Button(
                        onClick = {
                            if (diffIndices.isNotEmpty()) {
                                currentDiffIndex = (currentDiffIndex + 1) % diffIndices.size
                                val targetBlockIdx = diffIndices[currentDiffIndex]
                                coroutineScope.launch {
                                    listState.animateScrollToItem(targetBlockIdx)
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Next Diff (${currentDiffIndex + 1}/${diffIndices.size})")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Header Row
            Card(
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Offset", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = mono), modifier = Modifier.width(70.dp))
                    Text("File A (${fileA.name})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = mono), modifier = Modifier.weight(1f))
                    Text("File B (${fileB.name})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFamily = mono), modifier = Modifier.weight(1f))
                }
            }

            // Hex Blocks List
            Card(
                shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(diffBlocks) { block ->
                        val bg = if (block.isDifferent) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainer
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "0x%08X".format(block.offset),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(70.dp)
                            )
                            val hexA = block.bytesA.joinToString(" ") { "%02X".format(it) }
                            val hexB = block.bytesB.joinToString(" ") { "%02X".format(it) }
                            Text(
                                text = hexA.ifEmpty { "(end)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp),
                                color = if (block.isDifferent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = hexB.ifEmpty { "(end)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontSize = 11.sp),
                                color = if (block.isDifferent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
