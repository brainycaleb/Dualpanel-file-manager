package com.example.valhalla.ui

import android.net.Uri
import android.os.Environment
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.valhalla.data.FirmwarePackageParser
import com.example.valhalla.data.OdinSlotType
import com.example.valhalla.data.PitEntry
import java.io.File
import java.util.Locale

private val PvAccentBlue = Color(0xFF0284C7)
private val PvPitAmber = Color(0xFFF59E0B)
private val PvPassGreen = Color(0xFF16A34A)
private val PvWarnRed = Color(0xFFDC2626)

enum class ValhallaFileFilter(val label: String) {
    ALL("All Files"),
    STOCK_TAR("Stock (.tar/.tar.md5)"),
    FIRMWARE_AND_PIT("Firmware, .img & .pit"),
    PIT_ONLY(".pit Files"),
    BACKUP_IMAGES("Images (.img/.bin)")
}

sealed interface ValhallaPickerRequest {
    val title: String
    val subtitle: String
    val multiSelect: Boolean
    val defaultFilter: ValhallaFileFilter

    data class Slot(val slot: OdinSlotType, val advancedMod: Boolean = false) : ValhallaPickerRequest {
        override val title: String = "Select ${slot.code} ${if (advancedMod) "Package / Image" else "Firmware"}"
        override val subtitle: String = if (advancedMod) {
            "Browse Pane Vault for stock or custom ${slot.description}"
        } else {
            "Browse Pane Vault for official .tar / .tar.md5 (${slot.code})"
        }
        override val multiSelect: Boolean = false
        override val defaultFilter: ValhallaFileFilter =
            if (advancedMod) ValhallaFileFilter.FIRMWARE_AND_PIT else ValhallaFileFilter.STOCK_TAR
    }

    data class AutoLoadMulti(val advancedMod: Boolean = false) : ValhallaPickerRequest {
        override val title: String = if (advancedMod) "Auto-Load Firmware, Images & .pit" else "Auto-Load Stock Firmware & .pit"
        override val subtitle: String = if (advancedMod) {
            "Select .tar/.tar.md5/.tar.gz/.tar.xz, .img/.bin/.lz4, or .pit files"
        } else {
            "Select official BL_/AP_/CP_/CSC_/USERDATA_ .tar.md5 or .pit files"
        }
        override val multiSelect: Boolean = true
        override val defaultFilter: ValhallaFileFilter =
            if (advancedMod) ValhallaFileFilter.FIRMWARE_AND_PIT else ValhallaFileFilter.STOCK_TAR
    }

    data object Pit : ValhallaPickerRequest {
        override val title: String = "Load .pit Partition Table"
        override val subtitle: String = "Browse Pane Vault storage for a Samsung .pit file"
        override val multiSelect: Boolean = false
        override val defaultFilter: ValhallaFileFilter = ValhallaFileFilter.PIT_ONLY
    }

    data object AdvancedImage : ValhallaPickerRequest {
        override val title: String = "Select Partition Image (.img)"
        override val subtitle: String = "Pick a raw .img, .img.lz4, .bin, .ext4, or .raw file from Pane Vault"
        override val multiSelect: Boolean = false
        override val defaultFilter: ValhallaFileFilter = ValhallaFileFilter.BACKUP_IMAGES
    }

    data class RestoreImage(val pitEntry: PitEntry) : ValhallaPickerRequest {
        override val title: String = "Restore ${pitEntry.partitionName.ifBlank { "Partition" }}"
        override val subtitle: String = "Select backup image (.img / .bin) from Pane Vault"
        override val multiSelect: Boolean = false
        override val defaultFilter: ValhallaFileFilter = ValhallaFileFilter.BACKUP_IMAGES
    }
}

private data class PickerLocationCrumb(
    val label: String,
    val path: String,
    val uri: Uri?,
    val backend: BackendType
)

data class PaneVaultPickerData(
    val locations: List<StorageLocation>,
    val showHiddenDefault: Boolean,
    val rootEnabled: Boolean
)

@Composable
fun PaneVaultFilePickerDialog(
    request: ValhallaPickerRequest,
    viewModel: ValhallaHallViewModel,
    onFilesSelected: (List<FileNode>) -> Unit,
    onDismiss: () -> Unit
) {
    var pickerData by remember { mutableStateOf<PaneVaultPickerData?>(null) }
    val navStack = remember { mutableStateListOf<PickerLocationCrumb>() }
    var entries by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember(request) { mutableStateOf(request.defaultFilter) }
    var showHidden by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val selectedNodes = remember(request) { mutableStateListOf<FileNode>() }

    LaunchedEffect(Unit) {
        val loaded = viewModel.loadPaneVaultPickerRoots(preferBackups = request is ValhallaPickerRequest.RestoreImage)
        pickerData = loaded
        showHidden = loaded.showHiddenDefault
        val initialLoc = selectInitialLocation(loaded.locations, request)
        if (initialLoc != null) {
            navStack.clear()
            navStack.add(
                PickerLocationCrumb(
                    label = initialLoc.label,
                    path = initialLoc.path,
                    uri = initialLoc.uri,
                    backend = initialLoc.backend
                )
            )
        } else {
            isLoading = false
            errorMessage = "No accessible storage locations found in Pane Vault."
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
                errorMessage = err.message ?: "Unable to read this directory in Pane Vault."
                isLoading = false
            }
        )
    }

    val filteredEntries by remember(entries, searchQuery, activeFilter, showHidden) {
        derivedStateOf {
            val q = searchQuery.trim()
            entries.asSequence()
                .filter { node -> showHidden || !node.isHidden }
                .filter { node ->
                    if (q.isNotEmpty()) node.name.contains(q, ignoreCase = true) else true
                }
                .filter { node ->
                    if (node.isDirectory) return@filter true
                    when (activeFilter) {
                        ValhallaFileFilter.ALL -> true
                        ValhallaFileFilter.STOCK_TAR -> isStockTarOrPitFile(node.name)
                        ValhallaFileFilter.FIRMWARE_AND_PIT -> isFirmwareOrPitFile(node.name)
                        ValhallaFileFilter.PIT_ONLY -> node.name.endsWith(".pit", ignoreCase = true)
                        ValhallaFileFilter.BACKUP_IMAGES -> isBackupImageFile(node.name)
                    }
                }
                .sortedWith(
                    compareByDescending<FileNode> { it.isDirectory }
                        .thenByDescending { if (!it.isDirectory && matchesRequestPriority(it.name, request)) 1 else 0 }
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { navigateUp() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .testTag("valhalla_pane_vault_picker"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (navStack.size > 1) {
                                navStack.removeAt(navStack.lastIndex)
                                searchQuery = ""
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("pv_picker_back_btn")
                    ) {
                        Icon(
                            imageVector = if (navStack.size > 1) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (navStack.size > 1) "Go up folder" else "Close picker"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = PvAccentBlue.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "PANE VAULT",
                                    color = PvAccentBlue,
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
                            contentDescription = if (showHidden) "Hide hidden files" else "Show hidden files",
                            tint = if (showHidden) PvAccentBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh directory"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Pane Vault Storage Locations Strip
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
                                    navStack.add(
                                        PickerLocationCrumb(
                                            label = loc.label,
                                            path = loc.path,
                                            uri = loc.uri,
                                            backend = loc.backend
                                        )
                                    )
                                    searchQuery = ""
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = storageLocationIcon(loc),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(loc.label, maxLines = 1, fontSize = 12.sp) },
                                modifier = Modifier.testTag("pv_picker_root_${loc.id}")
                            )
                        }
                    }
                }

                // Breadcrumb Path Bar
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
                        if (idx > 0) {
                            Text("›", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                        }
                        val isLast = idx == navStack.lastIndex
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLast) PvAccentBlue.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !isLast) {
                                    while (navStack.size > idx + 1) {
                                        navStack.removeAt(navStack.lastIndex)
                                    }
                                    searchQuery = ""
                                }
                        ) {
                            Text(
                                text = crumb.label,
                                fontSize = 11.sp,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.Monospace,
                                color = if (isLast) PvAccentBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Search & File Type Filter Chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter files in this folder…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pv_picker_search")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ValhallaFileFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.testTag("pv_picker_filter_${filter.name}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // File List Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when {
                        isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = PvAccentBlue)
                                Text(
                                    text = "Reading via Pane Vault…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        errorMessage != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = PvWarnRed,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Cannot open folder",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = errorMessage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Grant All Files Access or mount external drives inside Pane Vault first. Valhalla Hall never opens the stock file manager.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (navStack.size > 1) {
                                        OutlinedButton(
                                            onClick = { navStack.removeAt(navStack.lastIndex) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Go Back")
                                        }
                                    }
                                    Button(
                                        onClick = { refreshTick++ },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }

                        filteredEntries.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (activeFilter != ValhallaFileFilter.ALL) {
                                        "No matching ${activeFilter.label.lowercase(Locale.ROOT)} here"
                                    } else {
                                        "This folder is empty"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (activeFilter != ValhallaFileFilter.ALL) {
                                    TextButton(
                                        onClick = { activeFilter = ValhallaFileFilter.ALL },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Show All Files")
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("pv_picker_list"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filteredEntries, key = { it.id }) { node ->
                                    val isSelected = selectedNodes.any { it.id == node.id }
                                    PaneVaultPickerRow(
                                        node = node,
                                        multiSelect = request.multiSelect,
                                        isSelected = isSelected,
                                        badgeText = if (node.isDirectory) null else fileBadgeLabel(node.name),
                                        onClick = {
                                            if (node.isDirectory) {
                                                navStack.add(
                                                    PickerLocationCrumb(
                                                        label = node.name,
                                                        path = node.path,
                                                        uri = node.uri,
                                                        backend = node.backend
                                                    )
                                                )
                                                searchQuery = ""
                                            } else if (request.multiSelect) {
                                                if (isSelected) {
                                                    selectedNodes.removeAll { it.id == node.id }
                                                } else {
                                                    selectedNodes.add(node)
                                                }
                                            } else {
                                                onFilesSelected(listOf(node))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = when {
                            request.multiSelect && selectedNodes.isNotEmpty() ->
                                "${selectedNodes.size} file(s) selected"
                            request.multiSelect ->
                                "Tap firmware & .pit files to select"
                            else ->
                                "Tap a file to load directly"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    if (request.multiSelect) {
                        Button(
                            onClick = { onFilesSelected(selectedNodes.toList()) },
                            enabled = selectedNodes.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = PvAccentBlue),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pv_picker_confirm_multi_btn")
                        ) {
                            Text("Load (${selectedNodes.size})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneVaultPickerRow(
    node: FileNode,
    multiSelect: Boolean,
    isSelected: Boolean,
    badgeText: String?,
    onClick: () -> Unit
) {
    val bgColor = when {
        isSelected -> PvAccentBlue.copy(alpha = 0.14f)
        node.isDirectory -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isSelected -> PvAccentBlue
        badgeText == "PIT" -> PvPitAmber.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!node.isDirectory && multiSelect) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) PvAccentBlue else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Icon(
                    imageVector = fileNodeIcon(node, badgeText),
                    contentDescription = null,
                    tint = fileNodeTint(node, badgeText),
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (node.isDirectory || badgeText != null) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = if (!node.isDirectory) FontFamily.Monospace else FontFamily.Default,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = if (node.isDirectory) {
                    when (node.backend) {
                        BackendType.SAF -> "Mounted Folder"
                        BackendType.ROOT -> "System Folder (Root)"
                        BackendType.LOCAL -> "Folder"
                    }
                } else {
                    val sizeText = FileClassifier.formatBytes(node.sizeBytes)
                    val dateText = if (node.lastModifiedMillis > 0L) {
                        " · ${FileClassifier.formatDate(node.lastModifiedMillis)}"
                    } else ""
                    "$sizeText$dateText"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (badgeText != null) {
                val badgeColor = when (badgeText) {
                    "PIT" -> PvPitAmber
                    "IMG" -> PvPassGreen
                    else -> PvAccentBlue
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

private fun selectInitialLocation(
    locations: List<StorageLocation>,
    request: ValhallaPickerRequest
): StorageLocation? {
    if (request is ValhallaPickerRequest.RestoreImage) {
        locations.firstOrNull { it.id == "valhalla_backups" }?.let { return it }
    }
    if (request !is ValhallaPickerRequest.RestoreImage) {
        locations.firstOrNull { it.id == "device_downloads" }?.let { return it }
    }
    return locations.firstOrNull { it.id == "internal_shared" } ?: locations.firstOrNull()
}

private fun storageLocationIcon(loc: StorageLocation): ImageVector = when {
    loc.id == "valhalla_backups" -> Icons.Rounded.FolderSpecial
    loc.id == "device_downloads" -> Icons.Rounded.Download
    loc.id == "internal_shared" -> Icons.Rounded.PhoneAndroid
    loc.id == "system_root" -> Icons.Rounded.Security
    loc.id.startsWith("bookmark:") -> Icons.Rounded.Bookmark
    loc.id.startsWith("saf:") -> Icons.Rounded.FolderOpen
    loc.id.startsWith("extvol:") || loc.id.startsWith("extdir:") -> Icons.Rounded.Usb
    loc.isRemovableOrSaf -> Icons.Rounded.SdStorage
    else -> Icons.Rounded.Folder
}

private fun fileNodeIcon(node: FileNode, badgeText: String?): ImageVector = when {
    node.isDirectory -> Icons.Rounded.Folder
    badgeText == "PIT" -> Icons.Rounded.Memory
    badgeText == "IMG" -> Icons.Rounded.SdStorage
    badgeText != null -> Icons.Rounded.Archive
    node.name.endsWith(".md5", ignoreCase = true) || node.name.endsWith(".tar", ignoreCase = true) -> Icons.Rounded.Archive
    node.name.endsWith(".txt", ignoreCase = true) || node.name.endsWith(".log", ignoreCase = true) -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}

private fun fileNodeTint(node: FileNode, badgeText: String?): Color = when {
    node.isDirectory -> PvAccentBlue
    badgeText == "PIT" -> PvPitAmber
    badgeText == "IMG" -> PvPassGreen
    badgeText != null -> PvAccentBlue
    else -> Color(0xFF94A3B8)
}

private fun fileBadgeLabel(name: String): String? {
    val lower = name.lowercase(Locale.ROOT)
    val upper = name.uppercase(Locale.ROOT)
    if (lower.endsWith(".pit")) return "PIT"
    val isStockPrefixed = upper.startsWith("BL_") || upper.startsWith("AP_") || upper.startsWith("PDA_") ||
        upper.startsWith("CP_") || upper.startsWith("PHONE_") || upper.startsWith("MODEM_") ||
        upper.startsWith("HOME_CSC_") || upper.startsWith("CSC_") || upper.startsWith("USERDATA_")
    if (isStockPrefixed) {
        FirmwarePackageParser.detectSlotFromFilename(name)?.let { return it.code }
    }
    if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return "TGZ"
    if (lower.endsWith(".tar.xz") || lower.endsWith(".txz")) return "TXZ"
    if (lower.endsWith(".tar.md5") || lower.endsWith(".tar")) return "TAR"
    if (FirmwarePackageParser.isRawImageName(name)) return if (lower.endsWith(".lz4")) "LZ4" else "IMG"
    return null
}

private fun isStockTarOrPitFile(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".tar.md5") || lower.endsWith(".tar") || lower.endsWith(".pit")
}

private fun isFirmwareOrPitFile(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return FirmwarePackageParser.isFirmwareArchiveName(name) || lower.endsWith(".md5")
}

private fun isBackupImageFile(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return FirmwarePackageParser.isRawImageName(name) ||
        lower.endsWith(".pit") ||
        lower.endsWith(".tar")
}

private fun matchesRequestPriority(name: String, request: ValhallaPickerRequest): Boolean = when (request) {
    is ValhallaPickerRequest.Pit -> name.endsWith(".pit", ignoreCase = true)
    is ValhallaPickerRequest.Slot ->
        FirmwarePackageParser.detectSlotFromFilename(name) == request.slot ||
            if (request.advancedMod) isFirmwareOrPitFile(name) else isStockTarOrPitFile(name)
    is ValhallaPickerRequest.AutoLoadMulti ->
        name.endsWith(".pit", ignoreCase = true) ||
            if (request.advancedMod) FirmwarePackageParser.isFirmwareArchiveName(name)
            else isStockTarOrPitFile(name)
    is ValhallaPickerRequest.AdvancedImage,
    is ValhallaPickerRequest.RestoreImage ->
        isBackupImageFile(name)
}
