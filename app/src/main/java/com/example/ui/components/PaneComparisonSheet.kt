package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.PaneComparisonResult
import com.example.ui.theme.LocalPaneVaultStyle

@Composable
fun PaneComparisonSheet(
    leftLabel: String,
    rightLabel: String,
    comparison: PaneComparisonResult,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    var filterTab by remember { mutableIntStateOf(0) } // 0: All, 1: Diffs Only, 2: Left Only, 3: Right Only

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("pane_comparison_screen")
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
                    IconButton(onClick = onClose, modifier = Modifier.testTag("compare_close_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Comparison")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Side-by-Side Comparison",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Pane A ($leftLabel) ⬌ Pane B ($rightLabel)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = filterTab == 0, onClick = { filterTab = 0 }, label = { Text("All") })
                FilterChip(selected = filterTab == 1, onClick = { filterTab = 1 }, label = { Text("Diffs (${comparison.different.size})") })
                FilterChip(selected = filterTab == 2, onClick = { filterTab = 2 }, label = { Text("Left Only (${comparison.onlyLeft.size})") })
                FilterChip(selected = filterTab == 3, onClick = { filterTab = 3 }, label = { Text("Right Only (${comparison.onlyRight.size})") })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (filterTab == 0 || filterTab == 2) {
                    items(comparison.onlyLeft, key = { "l:${it.path}" }) { node ->
                        ComparisonRow(title = "Only in Left ($leftLabel)", node = node, tagColor = MaterialTheme.colorScheme.primary)
                    }
                }
                if (filterTab == 0 || filterTab == 3) {
                    items(comparison.onlyRight, key = { "r:${it.path}" }) { node ->
                        ComparisonRow(title = "Only in Right ($rightLabel)", node = node, tagColor = MaterialTheme.colorScheme.tertiary)
                    }
                }
                if (filterTab == 0 || filterTab == 1) {
                    items(comparison.different, key = { "diff:${it.first.path}|${it.second.path}" }) { (lNode, rNode) ->
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Modified / Size Difference", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.error)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(lNode.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                                    Text("${FileClassifier.formatBytes(lNode.sizeBytes)} ⬌ ${FileClassifier.formatBytes(rNode.sizeBytes)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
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
private fun ComparisonRow(title: String, node: FileNode, tagColor: androidx.compose.ui.graphics.Color) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = tagColor)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = tagColor)
                Text(node.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                Text(FileClassifier.formatBytes(node.sizeBytes), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
