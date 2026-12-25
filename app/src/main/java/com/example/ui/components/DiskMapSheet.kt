package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DiskMapAnalysis
import com.example.data.DiskMapItem
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

private data class TreemapTile(
    val item: DiskMapItem,
    val rect: Rect,
    val color: Color
)

@Composable
fun DiskMapSheet(
    analysis: DiskMapAnalysis?,
    isLoading: Boolean,
    statusText: String,
    onDrillDown: (path: String, label: String) -> Unit,
    onNavigateParent: (parentPath: String, label: String) -> Unit,
    onRefresh: () -> Unit,
    onOpenInPane: (FileNode) -> Unit,
    onHexEdit: (FileNode) -> Unit,
    onInspectNode: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val ext = LocalPaneVaultColors.current
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    var categoryFilter by remember { mutableStateOf<FileCategory?>(null) }

    val filteredItems = remember(analysis, categoryFilter) {
        val list = analysis?.items.orEmpty()
        if (categoryFilter == null) list else list.filter { it.category == categoryFilter }
    }

    val tileHitRects = remember { mutableListOf<TreemapTile>() }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("disk_map_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Top bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("disk_map_close")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Disk Map")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Disk Map • ${analysis?.rootLabel ?: "Analyzer"}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = analysis?.rootPath.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val parentFile = remember(analysis?.rootPath) {
                        val p = analysis?.rootPath ?: ""
                        if (p.contains("!/")) null else File(p).parentFile
                    }
                    if (parentFile != null) {
                        IconButton(onClick = { onNavigateParent(parentFile.absolutePath, parentFile.name.ifBlank { "/" }) }) {
                            Icon(Icons.Rounded.Folder, contentDescription = "Up to parent folder")
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan Disk Map")
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    color = ext.diskMapTint,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = ext.diskMapTint)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = statusText.ifBlank { "Mapping storage…" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (analysis == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No disk map data available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                // Summary Strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatBadge("Total", FileClassifier.formatBytes(analysis.totalBytes), mono)
                        StatBadge("Files", "${analysis.totalFiles}", mono)
                        StatBadge("Folders", "${analysis.totalFolders}", mono)
                        StatBadge("Entries", "${analysis.items.size}", mono)
                    }
                }

                // Category filter chips
                if (analysis.categoryTotals.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = categoryFilter == null,
                            onClick = { categoryFilter = null },
                            label = { Text("All (${FileClassifier.formatBytes(analysis.totalBytes)})") }
                        )
                        analysis.categoryTotals.entries
                            .sortedByDescending { it.value }
                            .forEach { (cat, bytes) ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                    label = { Text("${cat.name}: ${FileClassifier.formatBytes(bytes)}") }
                                )
                            }
                    }
                }

                // Interactive Proportional Treemap Canvas (top 18 largest items)
                val treemapItems = remember(filteredItems) {
                    filteredItems.filter { it.sizeBytes > 0L }.take(18)
                }
                if (treemapItems.isNotEmpty()) {
                    Text(
                        text = "Interactive Space Map (tap block to drill in or inspect)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.diskMapTint,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        val borderColor = MaterialTheme.colorScheme.background
                        val itemColors = treemapItems.map { colorForCategory(it.category) }
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(treemapItems) {
                                    detectTapGestures { tapOffset ->
                                        val hit = tileHitRects.firstOrNull { it.rect.contains(tapOffset) }?.item ?: return@detectTapGestures
                                        if (hit.isDirectory) {
                                            onDrillDown(hit.path, hit.name)
                                        } else {
                                            hit.node?.let(onInspectNode)
                                        }
                                    }
                                }
                        ) {
                            tileHitRects.clear()
                            var rx = 0f
                            var ry = 0f
                            var rw = size.width
                            var rh = size.height
                            var remainingSum = treemapItems.sumOf { it.sizeBytes.toDouble() }.coerceAtLeast(1.0)

                            treemapItems.forEachIndexed { idx, item ->
                                val frac = (item.sizeBytes.toDouble() / remainingSum).toFloat().coerceIn(0.02f, 1f)
                                val horizontal = rw >= rh
                                val rect = if (idx == treemapItems.lastIndex) {
                                    Rect(Offset(rx, ry), Size(rw, rh))
                                } else if (horizontal) {
                                    val w = rw * frac
                                    Rect(Offset(rx, ry), Size(w, rh)).also {
                                        rx += w
                                        rw = (rw - w).coerceAtLeast(0f)
                                    }
                                } else {
                                    val h = rh * frac
                                    Rect(Offset(rx, ry), Size(rw, h)).also {
                                        ry += h
                                        rh = (rh - h).coerceAtLeast(0f)
                                    }
                                }
                                remainingSum = (remainingSum - item.sizeBytes.toDouble()).coerceAtLeast(1.0)
                                val fillColor = itemColors[idx].copy(alpha = if (item.isDirectory) 0.78f else 0.92f)
                                drawRect(
                                    color = fillColor,
                                    topLeft = rect.topLeft,
                                    size = rect.size
                                )
                                drawRect(
                                    color = borderColor,
                                    topLeft = rect.topLeft,
                                    size = rect.size,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                                tileHitRects.add(TreemapTile(item, rect, fillColor))
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val denom = analysis.totalBytes.coerceAtLeast(1L).toFloat()
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredItems, key = { it.path }) { item ->
                        val pct = ((item.sizeBytes.toFloat() / denom) * 100f).coerceIn(0f, 100f)
                        val barColor = colorForCategory(item.category)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (item.isDirectory) onDrillDown(item.path, item.name)
                                    else item.node?.let(onInspectNode)
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = iconForCategory(item.category),
                                        contentDescription = null,
                                        tint = barColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (item.isDirectory) {
                                                "${FileClassifier.formatBytes(item.sizeBytes)} (${"%.1f".format(pct)}%) • ${item.fileCount} files"
                                            } else {
                                                "${FileClassifier.formatBytes(item.sizeBytes)} (${"%.1f".format(pct)}%)"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    item.node?.let { n ->
                                        IconButton(onClick = { onOpenInPane(n) }) {
                                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Locate in pane", modifier = Modifier.size(18.dp))
                                        }
                                        if (!n.isDirectory) {
                                            IconButton(onClick = { onHexEdit(n) }) {
                                                Icon(Icons.Rounded.DataObject, contentDescription = "Hex edit", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { onInspectNode(n) }) {
                                            Icon(Icons.Rounded.Info, contentDescription = "Details", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (item.isDirectory) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Drill in")
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0.01f, 1f) },
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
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
private fun StatBadge(label: String, value: String, mono: androidx.compose.ui.text.font.FontFamily) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = mono, fontWeight = FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
