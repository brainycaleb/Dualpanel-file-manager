package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AdvancedSearchCriteria
import com.example.data.AdvancedSearchProgress
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.ui.theme.LocalPaneVaultStyle

@Composable
fun AdvancedSearchSheet(
    scopeLabel: String,
    scopePath: String,
    isRunning: Boolean,
    progress: AdvancedSearchProgress?,
    results: List<FileNode>,
    onRunSearch: (AdvancedSearchCriteria) -> Unit,
    onCancel: () -> Unit,
    onOpenResult: (FileNode) -> Unit,
    onLocateInPane: (FileNode) -> Unit,
    onHexEdit: (FileNode) -> Unit,
    onInspectNode: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val mono = LocalPaneVaultStyle.current.monoFontFamily

    var query by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var searchInContent by remember { mutableStateOf(false) }
    var includeHidden by remember { mutableStateOf(true) }
    var includeFolders by remember { mutableStateOf(true) }
    var selectedCategories by remember { mutableStateOf<Set<FileCategory>>(emptySet()) }
    var minSizeBytes by remember { mutableStateOf<Long?>(null) }
    var maxAgeDays by remember { mutableStateOf<Int?>(null) }

    fun triggerSearch() {
        val modifiedAfter = maxAgeDays?.let { days ->
            System.currentTimeMillis() - days.toLong() * 86_400_000L
        }
        onRunSearch(
            AdvancedSearchCriteria(
                query = query,
                useRegex = useRegex,
                searchInContent = searchInContent,
                categories = selectedCategories,
                minSizeBytes = minSizeBytes,
                modifiedAfterMillis = modifiedAfter,
                includeHidden = includeHidden,
                includeFolders = includeFolders
            )
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("advanced_search_screen")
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
                    IconButton(onClick = onClose, modifier = Modifier.testTag("adv_search_close")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Advanced Search")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advanced Search • $scopeLabel",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = scopePath,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Filename, regex, or text inside file") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adv_search_query_input")
                    )
                    if (isRunning) {
                        OutlinedButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    } else {
                        Button(onClick = ::triggerSearch, modifier = Modifier.testTag("adv_search_run_btn")) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Find")
                        }
                    }
                }

                // Search options chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = useRegex,
                        onClick = { useRegex = !useRegex },
                        label = { Text("Regex") }
                    )
                    FilterChip(
                        selected = searchInContent,
                        onClick = { searchInContent = !searchInContent },
                        label = { Text("Inside Text Files") }
                    )
                    FilterChip(
                        selected = includeHidden,
                        onClick = { includeHidden = !includeHidden },
                        label = { Text("Hidden") }
                    )
                    FilterChip(
                        selected = includeFolders,
                        onClick = { includeFolders = !includeFolders },
                        label = { Text("Folders") }
                    )
                }

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FileCategory.entries.forEach { cat ->
                        val sel = cat in selectedCategories
                        FilterChip(
                            selected = sel,
                            onClick = {
                                selectedCategories = if (sel) selectedCategories - cat else selectedCategories + cat
                            },
                            label = { Text(cat.name) }
                        )
                    }
                }

                // Size & Date filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        null to "Any Size",
                        100_000L to ">100 KB",
                        1_048_576L to ">1 MB",
                        10_485_760L to ">10 MB",
                        104_857_600L to ">100 MB"
                    ).forEach { (sz, lbl) ->
                        FilterChip(
                            selected = minSizeBytes == sz,
                            onClick = { minSizeBytes = sz },
                            label = { Text(lbl) }
                        )
                    }
                    listOf(
                        null to "Any Date",
                        1 to "24h",
                        7 to "7d",
                        30 to "30d"
                    ).forEach { (days, lbl) ->
                        FilterChip(
                            selected = maxAgeDays == days,
                            onClick = { maxAgeDays = days },
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            if (isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            progress?.let { prog ->
                Text(
                    text = "${prog.scannedCount} scanned • ${prog.matchedCount} matched • ${prog.currentPath}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(results, key = { it.id }) { node ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenResult(node) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FileThumbnail(node = node, sizeDp = 34)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = node.path,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (node.isDirectory) "Folder" else "${FileClassifier.formatBytes(node.sizeBytes)} • ${FileClassifier.formatDate(node.lastModifiedMillis)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onLocateInPane(node) }) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Locate in pane", modifier = Modifier.size(18.dp))
                            }
                            if (!node.isDirectory) {
                                IconButton(onClick = { onHexEdit(node) }) {
                                    Icon(Icons.Rounded.DataObject, contentDescription = "Edit in Hex", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onInspectNode(node) }) {
                                Icon(Icons.Rounded.Info, contentDescription = "Details", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
