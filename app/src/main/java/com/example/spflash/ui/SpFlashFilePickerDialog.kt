package com.example.spflash.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.StorageLocation
import com.example.spflash.data.ScatterPartition
import com.example.valhalla.ui.PaneVaultPickerData
import java.util.Locale

private val SpAccentTeal = Color(0xFF0D9488)
private val SpAmber = Color(0xFFF59E0B)
private val SpGreen = Color(0xFF16A34A)
private val SpRed = Color(0xFFDC2626)

enum class SpFileFilter(val label: String) {
    ALL("All Files"),
    SCATTER("Scatter (.txt/.xml)"),
    DA_AGENT("Download Agent (.bin)"),
    IMAGES("Images (.img/.bin)"),
    AUTH_CERT("Auth / Cert")
}

sealed interface SpFlashPickerRequest {
    val title: String
    val subtitle: String
    val defaultFilter: SpFileFilter

    data object DownloadAgent : SpFlashPickerRequest {
        override val title: String = "Select Download-Agent (DA)"
        override val subtitle: String = "Choose MTK_AllInOne_DA.bin, DA_PL.bin, or XML DA from PaneVault"
        override val defaultFilter: SpFileFilter = SpFileFilter.DA_AGENT
    }

    data object ScatterFile : SpFlashPickerRequest {
        override val title: String = "Select Scatter-loading File"
        override val subtitle: String = "Choose *_Android_scatter.txt or flash.xml from PaneVault"
        override val defaultFilter: SpFileFilter = SpFileFilter.SCATTER
    }

    data object AuthFile : SpFlashPickerRequest {
        override val title: String = "Select Authentication File"
        override val subtitle: String = "Choose MediaTek .auth file from PaneVault"
        override val defaultFilter: SpFileFilter = SpFileFilter.AUTH_CERT
    }

    data object CertFile : SpFlashPickerRequest {
        override val title: String = "Select Certification File"
        override val subtitle: String = "Choose MediaTek .cert file from PaneVault"
        override val defaultFilter: SpFileFilter = SpFileFilter.AUTH_CERT
    }

    data class PartitionImage(val partition: ScatterPartition) : SpFlashPickerRequest {
        override val title: String = "Select Image for ${partition.partitionName}"
        override val subtitle: String = "Choose .img / .bin for ${partition.region} (${partition.linearStartHex})"
        override val defaultFilter: SpFileFilter = SpFileFilter.IMAGES
    }

    data object WriteMemoryFile : SpFlashPickerRequest {
        override val title: String = "Select Binary for Write Memory"
        override val subtitle: String = "Choose raw .img or .bin file from PaneVault"
        override val defaultFilter: SpFileFilter = SpFileFilter.IMAGES
    }
}

private data class SpPickerCrumb(
    val label: String,
    val path: String,
    val uri: Uri?,
    val backend: BackendType
)

@Composable
fun SpFlashFilePickerDialog(
    request: SpFlashPickerRequest,
    viewModel: SpFlashViewModel,
    onFileSelected: (FileNode) -> Unit,
    onDismiss: () -> Unit
) {
    var pickerData by remember { mutableStateOf<PaneVaultPickerData?>(null) }
    val navStack = remember { mutableStateListOf<SpPickerCrumb>() }
    var entries by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember(request) { mutableStateOf(request.defaultFilter) }
    var showHidden by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val loaded = viewModel.loadPaneVaultPickerRoots()
        pickerData = loaded
        showHidden = loaded.showHiddenDefault
        val initial = loaded.locations.firstOrNull { it.id == "device_downloads" }
            ?: loaded.locations.firstOrNull { it.id == "internal_shared" }
            ?: loaded.locations.firstOrNull()
        if (initial != null) {
            navStack.clear()
            navStack.add(SpPickerCrumb(initial.label, initial.path, initial.uri, initial.backend))
        } else {
            isLoading = false
            errorMessage = "No accessible storage locations found in PaneVault."
        }
    }

    val currentCrumb = navStack.lastOrNull()

    LaunchedEffect(currentCrumb, refreshTick) {
        if (currentCrumb == null) return@LaunchedEffect
        isLoading = true
        errorMessage = null
        val rootEnabled = pickerData?.rootEnabled == true
        viewModel.listPaneVaultDirectory(
            path = currentCrumb.path,
            uri = currentCrumb.uri,
            backend = currentCrumb.backend,
            rootEnabled = rootEnabled
        ).fold(
            onSuccess = { list ->
                entries = list
                isLoading = false
            },
            onFailure = { err ->
                entries = emptyList()
                errorMessage = err.message ?: "Unable to read directory."
                isLoading = false
            }
        )
    }

    val filteredEntries by remember(entries, searchQuery, activeFilter, showHidden) {
        derivedStateOf {
            val q = searchQuery.trim()
            entries.asSequence()
                .filter { node -> showHidden || !node.isHidden }
                .filter { node -> q.isEmpty() || node.name.contains(q, ignoreCase = true) }
                .filter { node ->
                    if (node.isDirectory) return@filter true
                    val lower = node.name.lowercase(Locale.ROOT)
                    when (activeFilter) {
                        SpFileFilter.ALL -> true
                        SpFileFilter.SCATTER -> lower.endsWith(".txt") || lower.endsWith(".xml")
                        SpFileFilter.DA_AGENT -> lower.endsWith(".bin") || lower.endsWith(".xml")
                        SpFileFilter.IMAGES -> lower.endsWith(".img") || lower.endsWith(".bin") || lower.endsWith(".raw") || lower.endsWith(".ext4")
                        SpFileFilter.AUTH_CERT -> lower.endsWith(".auth") || lower.endsWith(".cert")
                    }
                }
                .sortedWith(
                    compareByDescending<FileNode> { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                )
                .toList()
        }
    }

    val navigateUp: () -> Unit = {
        if (navStack.size > 1) {
            navStack.removeAt(navStack.lastIndex)
            searchQuery = ""
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler { navigateUp() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .testTag("spflash_panevault_picker"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = navigateUp, modifier = Modifier.testTag("sp_picker_back_btn")) {
                        Icon(
                            imageVector = if (navStack.size > 1) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (navStack.size > 1) "Go up" else "Close picker"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(color = SpAccentTeal.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                                Text(
                                    text = "PANE VAULT",
                                    color = SpAccentTeal,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = request.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = request.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showHidden = !showHidden }) {
                        Icon(
                            imageVector = if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Toggle hidden files",
                            tint = if (showHidden) SpAccentTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val locations = pickerData?.locations.orEmpty()
                if (locations.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        locations.forEach { loc ->
                            val isActive = currentCrumb?.backend == loc.backend &&
                                (navStack.firstOrNull()?.path == loc.path)
                            FilterChip(
                                selected = isActive,
                                onClick = {
                                    navStack.clear()
                                    navStack.add(SpPickerCrumb(loc.label, loc.path, loc.uri, loc.backend))
                                    searchQuery = ""
                                },
                                leadingIcon = {
                                    Icon(spLocationIcon(loc), contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(loc.label, maxLines = 1, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    navStack.forEachIndexed { idx, crumb ->
                        if (idx > 0) Text("›", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                        val isLast = idx == navStack.lastIndex
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLast) SpAccentTeal.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !isLast) {
                                    while (navStack.size > idx + 1) navStack.removeAt(navStack.lastIndex)
                                    searchQuery = ""
                                }
                        ) {
                            Text(
                                text = crumb.label,
                                fontSize = 11.sp,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.Monospace,
                                color = if (isLast) SpAccentTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter files…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpFileFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = SpAccentTeal)
                                Text("Reading via PaneVault…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        errorMessage != null -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = SpRed, modifier = Modifier.size(36.dp))
                                Text("Cannot open folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                                Button(onClick = { refreshTick++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Retry")
                                }
                            }
                        }
                        filteredEntries.isEmpty() -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp))
                                Text("No matching files here", style = MaterialTheme.typography.titleSmall)
                                if (activeFilter != SpFileFilter.ALL) {
                                    TextButton(onClick = { activeFilter = SpFileFilter.ALL }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Show All Files")
                                    }
                                }
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filteredEntries, key = { it.id }) { node ->
                                    val badge = if (node.isDirectory) null else spBadgeLabel(node.name)
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (node.isDirectory) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (node.isDirectory) {
                                                    navStack.add(SpPickerCrumb(node.name, node.path, node.uri, node.backend))
                                                    searchQuery = ""
                                                } else {
                                                    onFileSelected(node)
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    node.isDirectory -> Icons.Rounded.Folder
                                                    badge == "SCAT" -> Icons.Rounded.Description
                                                    badge == "DA" -> Icons.Rounded.Memory
                                                    badge == "IMG" -> Icons.Rounded.SdStorage
                                                    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    node.isDirectory -> SpAccentTeal
                                                    badge == "SCAT" -> SpAmber
                                                    badge == "IMG" -> SpGreen
                                                    badge == "DA" -> SpAccentTeal
                                                    else -> Color(0xFF94A3B8)
                                                },
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = node.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (node.isDirectory || badge != null) FontWeight.SemiBold else FontWeight.Normal,
                                                    fontFamily = if (!node.isDirectory) FontFamily.Monospace else FontFamily.Default,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (node.isDirectory) "Folder" else FileClassifier.formatBytes(node.sizeBytes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.sp
                                                )
                                            }
                                            if (badge != null) {
                                                Surface(
                                                    color = SpAccentTeal.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = badge,
                                                        color = SpAccentTeal,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tap a file to load directly",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

private fun spLocationIcon(loc: StorageLocation): ImageVector = when {
    loc.id == "spflash_readbacks" -> Icons.Rounded.FolderSpecial
    loc.id == "device_downloads" -> Icons.Rounded.Download
    loc.id == "internal_shared" -> Icons.Rounded.PhoneAndroid
    loc.id == "system_root" -> Icons.Rounded.Security
    loc.id.startsWith("bookmark:") -> Icons.Rounded.Bookmark
    loc.id.startsWith("saf:") -> Icons.Rounded.FolderOpen
    loc.id.startsWith("extvol:") -> Icons.Rounded.Usb
    else -> Icons.Rounded.Folder
}

private fun spBadgeLabel(name: String): String? {
    val l = name.lowercase(Locale.ROOT)
    return when {
        l.contains("scatter") && (l.endsWith(".txt") || l.endsWith(".xml")) -> "SCAT"
        l.contains("da") && l.endsWith(".bin") -> "DA"
        l.endsWith(".auth") -> "AUTH"
        l.endsWith(".cert") -> "CERT"
        l.endsWith(".img") || l.endsWith(".bin") -> "IMG"
        l.endsWith(".xml") -> "XML"
        else -> null
    }
}
