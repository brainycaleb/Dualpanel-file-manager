package com.example.spflash.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FileClassifier
import com.example.spflash.data.MtkDownloadMode
import com.example.spflash.data.MtkFormatConfig
import com.example.spflash.data.MtkFormatMode
import com.example.spflash.data.MtkFormatScope
import com.example.spflash.data.MtkLogKind
import com.example.spflash.data.MtkMemoryTestConfig
import com.example.spflash.data.MtkSpOptions
import com.example.spflash.data.ScatterPartition
import com.example.spflash.data.SpFlashUiState
import java.util.Locale

private val TabTeal = Color(0xFF0D9488)
private val TabGreen = Color(0xFF16A34A)
private val TabAmber = Color(0xFFF59E0B)
private val TabRed = Color(0xFFDC2626)

@Composable
fun SpDownloadTab(
    state: SpFlashUiState,
    onSelectDownloadMode: (MtkDownloadMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onTogglePartition: (ScatterPartition, Boolean) -> Unit,
    onPickPartitionImage: (ScatterPartition) -> Unit,
    onQueueReadback: (ScatterPartition) -> Unit
) {
    val scatter = state.scatter
    var showModeDropdown by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Mode Selector & Quick Select Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.downloadMode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD) {
                        TabRed.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        if (state.downloadMode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD) TabRed else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showModeDropdown = true }
                        .testTag("spflash_download_mode_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Flash Mode",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.downloadMode.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.downloadMode == MtkDownloadMode.FORMAT_ALL_DOWNLOAD) TabRed else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text("▼", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                DropdownMenu(
                    expanded = showModeDropdown,
                    onDismissRequest = { showModeDropdown = false }
                ) {
                    MtkDownloadMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(mode.label, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        mode.subtitle,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                showModeDropdown = false
                                onSelectDownloadMode(mode)
                            }
                        )
                    }
                }
            }

            if (scatter != null) {
                OutlinedButton(
                    onClick = { onToggleAll(true) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("All", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { onToggleAll(false) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("None", fontSize = 12.sp)
                }
            }
        }

        if (scatter == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = TabTeal,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Load a MediaTek Scatter File",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap Scatter-loading above to open *_Android_scatter.txt or flash.xml via PaneVault. Matching partition images in the same folder are mapped automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = state.partitionSearchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Filter partitions by name, region or file…", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (state.partitionSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )

            val q = state.partitionSearchQuery.trim().lowercase(Locale.ROOT)
            val filtered = remember(scatter.partitions, q) {
                if (q.isEmpty()) scatter.partitions
                else scatter.partitions.filter {
                    it.partitionName.lowercase(Locale.ROOT).contains(q) ||
                        it.fileName.lowercase(Locale.ROOT).contains(q) ||
                        it.region.lowercase(Locale.ROOT).contains(q)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { "${it.partitionIndex}_${it.partitionName}" }) { part ->
                    ScatterPartitionRow(
                        partition = part,
                        enabledControls = !state.isBusy,
                        godModeUnlockAll = state.godModeEnabled && state.options.allowAllPartitionsFlash,
                        onToggle = { checked -> onTogglePartition(part, checked) },
                        onPickImage = { onPickPartitionImage(part) },
                        onQueueReadback = { onQueueReadback(part) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScatterPartitionRow(
    partition: ScatterPartition,
    enabledControls: Boolean,
    godModeUnlockAll: Boolean,
    onToggle: (Boolean) -> Unit,
    onPickImage: () -> Unit,
    onQueueReadback: () -> Unit
) {
    val borderColor = when {
        partition.enabled && partition.hasResolvedImage -> TabTeal.copy(alpha = 0.55f)
        partition.expectsFile && !partition.hasResolvedImage -> TabAmber.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (partition.enabled) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Checkbox(
                checked = partition.enabled,
                onCheckedChange = { if (enabledControls) onToggle(it) },
                enabled = enabledControls && (partition.hasResolvedImage || godModeUnlockAll),
                colors = CheckboxDefaults.colors(checkedColor = TabTeal)
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = partition.partitionName,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = partition.region,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "${partition.linearStartHex} · Size: ${FileClassifier.formatBytes(partition.partitionSize)}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val fileLabel = when {
                        partition.hasResolvedImage -> "Image: ${partition.fileName} (${FileClassifier.formatBytes(partition.resolvedSizeBytes)})"
                        partition.expectsFile -> "Missing: ${partition.fileName} (tap folder to locate)"
                        else -> "Non-downloadable (${partition.type})"
                    }
                    Text(
                        text = fileLabel,
                        fontSize = 10.sp,
                        color = when {
                            partition.hasResolvedImage -> TabGreen
                            partition.expectsFile -> TabAmber
                            else -> MaterialTheme.colorScheme.outline
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            IconButton(
                onClick = onQueueReadback,
                enabled = enabledControls
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Add ${partition.partitionName} to Readback",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onPickImage,
                enabled = enabledControls
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = "Assign image for ${partition.partitionName}",
                    tint = TabTeal
                )
            }
        }
    }
}

@Composable
fun SpFormatTab(
    state: SpFlashUiState,
    onUpdateFormat: ((MtkFormatConfig) -> MtkFormatConfig) -> Unit
) {
    val cfg = state.formatConfig
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = TabRed.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, TabRed.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = TabRed)
                Text(
                    text = "Warning: Formatting whole flash erases calibration data (NVRAM / IMEI) unless Preloader/Bootloader or NVRAM partitions are excluded or backed up via Readback first.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Format Mode", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                MtkFormatMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onUpdateFormat { it.copy(mode = mode) } }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = cfg.mode == mode,
                            onClick = { onUpdateFormat { it.copy(mode = mode) } }
                        )
                        Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }

                if (cfg.mode == MtkFormatMode.AUTO) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Auto Format Validation", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    MtkFormatScope.entries.forEach { scope ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onUpdateFormat { it.copy(autoScope = scope) } }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = cfg.autoScope == scope,
                                onClick = { onUpdateFormat { it.copy(autoScope = scope) } }
                            )
                            Text(scope.label, fontSize = 12.sp)
                        }
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Manual Region & Hex Range", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.availableRegions.forEach { reg ->
                            FilterChip(
                                selected = cfg.region == reg,
                                onClick = { onUpdateFormat { it.copy(region = reg) } },
                                label = { Text(reg, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = cfg.manualBeginAddressHex,
                        onValueChange = { v -> onUpdateFormat { it.copy(manualBeginAddressHex = v) } },
                        label = { Text("Begin Address (HEX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.manualLengthHex,
                        onValueChange = { v -> onUpdateFormat { it.copy(manualLengthHex = v) } },
                        label = { Text("Format Length (HEX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun SpReadbackTab(
    state: SpFlashUiState,
    onAddReadback: (name: String, region: String, startHex: String, lenHex: String) -> Unit,
    onToggleItem: (String, Boolean) -> Unit,
    onRemoveItem: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Flash Readback Dump Queue", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Output saves to PaneVault -> DPF/SPFlash_Readbacks/",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.heightIn(min = 48.dp).testTag("spflash_add_readback_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }

        if (state.readbackItems.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No Readback ranges queued. Tap 'Add' or tap the Download icon beside any partition in the Download tab to dump it directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.readbackItems, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = item.enabled,
                                onCheckedChange = { onToggleItem(item.id, it) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    "${item.region} · Start ${item.startAddressHex} · Len ${item.lengthHex}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRemoveItem(item.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = TabRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("ROM_0") }
        var region by remember { mutableStateOf(state.availableRegions.firstOrNull() ?: "EMMC_USER") }
        var startHex by remember { mutableStateOf("0x0000000000000000") }
        var lenHex by remember { mutableStateOf("0x0000000004000000") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Readback Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Partition / File Label") }, singleLine = true)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.availableRegions.forEach { reg ->
                            FilterChip(selected = region == reg, onClick = { region = reg }, label = { Text(reg, fontSize = 10.sp) })
                        }
                    }
                    OutlinedTextField(value = startHex, onValueChange = { startHex = it }, label = { Text("Start Address (HEX)") }, singleLine = true)
                    OutlinedTextField(value = lenHex, onValueChange = { lenHex = it }, label = { Text("Length (HEX)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddReadback(name, region, startHex, lenHex)
                        showAddDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Queue") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SpWriteMemoryTab(
    state: SpFlashUiState,
    onPickFile: () -> Unit,
    onAddressChange: (String) -> Unit,
    onRegionChange: (String) -> Unit
) {
    val cfg = state.writeMemoryConfig
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Raw Write Memory (Direct Flash Offset)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onPickFile)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Source Image / Binary", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (cfg.isReady) "${cfg.fileName} (${FileClassifier.formatBytes(cfg.fileSizeBytes)})" else "Tap to choose .img or .bin via PaneVault",
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (cfg.isReady) FontFamily.Monospace else FontFamily.Default,
                        fontSize = 13.sp
                    )
                }
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick image", tint = TabTeal)
            }
        }

        Text("Target Region", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            state.availableRegions.forEach { reg ->
                FilterChip(
                    selected = cfg.region == reg,
                    onClick = { onRegionChange(reg) },
                    label = { Text(reg, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        OutlinedTextField(
            value = cfg.beginAddressHex,
            onValueChange = onAddressChange,
            label = { Text("Begin Address (HEX)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SpMemoryTestTab(
    state: SpFlashUiState,
    onUpdateConfig: ((MtkMemoryTestConfig) -> MtkMemoryTestConfig) -> Unit
) {
    val cfg = state.memoryTestConfig
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("DRAM & Storage Hardware Diagnostics", fontWeight = FontWeight.Bold, fontSize = 14.sp)

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                MemoryTestCheck("RAM Test Master Switch", cfg.ramTestEnabled) { v -> onUpdateConfig { it.copy(ramTestEnabled = v) } }
                if (cfg.ramTestEnabled) {
                    MemoryTestCheck("  • Data Bus Test", cfg.ramDataBusTest) { v -> onUpdateConfig { it.copy(ramDataBusTest = v) } }
                    MemoryTestCheck("  • Address Bus Test", cfg.ramAddrBusTest) { v -> onUpdateConfig { it.copy(ramAddrBusTest = v) } }
                    MemoryTestCheck("  • Dedicated Pattern Test", cfg.ramDedicatedPatternTest) { v -> onUpdateConfig { it.copy(ramDedicatedPatternTest = v) } }
                    MemoryTestCheck("  • Inc/Dec Pattern Test", cfg.ramIncDecTest) { v -> onUpdateConfig { it.copy(ramIncDecTest = v) } }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                MemoryTestCheck("Storage Flash (eMMC / UFS / NAND) Verify", cfg.storageFlashTestEnabled) { v ->
                    onUpdateConfig { it.copy(storageFlashTestEnabled = v) }
                }
            }
        }

        if (cfg.results.isNotEmpty()) {
            Text("Diagnostic Results", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            cfg.results.forEach { res ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (res.passed) TabGreen else TabRed).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, (if (res.passed) TabGreen else TabRed).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (res.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (res.passed) TabGreen else TabRed
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(res.testName, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(res.detail, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(res.status, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = if (res.passed) TabGreen else TabRed, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTestCheck(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
fun SpConsoleChipTab(
    state: SpFlashUiState,
    onProbeChip: () -> Unit,
    onClearLogs: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Chip Info Card
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SoC & Security Diagnostics", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    TextButton(onClick = onProbeChip, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Probe Chip")
                    }
                }
                val info = state.chipInfo
                if (info == null) {
                    Text(
                        "Connect a MediaTek device in BROM/Preloader mode and tap Probe Chip to read HW Code, HW/SW revisions, SBC/SLA/DAA flags, and MEID.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("SoC: ${info.chipName}", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TabTeal)
                    Text(
                        "HW_CODE=${info.hwCodeHex}  HW_SUB=${info.hwSubCodeHex}  HW_VER=${info.hwVersionHex}  SW_VER=${info.swVersionHex}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    Text(
                        "Security Fuses: SBC=${info.sbcEnabled}  SLA=${info.slaEnabled}  DAA=${info.daaEnabled}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = if (info.slaEnabled || info.daaEnabled) TabAmber else TabGreen
                    )
                    if (info.meIdHex.isNotBlank()) {
                        Text("MEID: ${info.meIdHex}", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Protocol Console (${state.logs.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            TextButton(onClick = onClearLogs, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Clear")
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(state.logs, key = { it.id }) { line ->
                    val color = when (line.kind) {
                        MtkLogKind.SUCCESS -> Color(0xFF4ADE80)
                        MtkLogKind.WARN -> Color(0xFFFBBF24)
                        MtkLogKind.ERROR -> Color(0xFFF87171)
                        MtkLogKind.BROM -> Color(0xFF38BDF8)
                        MtkLogKind.DA -> Color(0xFF2DD4BF)
                        MtkLogKind.INFO -> Color(0xFFE2E8F0)
                    }
                    Text(
                        text = "<${line.timestamp}> ${line.message}",
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SpFlashOptionsDialog(
    options: MtkSpOptions,
    showSimulationTestKits: Boolean = true,
    onToggleShowSimulationTestKits: (Boolean) -> Unit = {},
    onUpdateOptions: ((MtkSpOptions) -> MtkSpOptions) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SP Flash Tool Options") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OptionSwitchRow("Disable Watchdog (WDT) in BROM", options.disableWdtAfterBrom) { v ->
                    onUpdateOptions { it.copy(disableWdtAfterBrom = v) }
                }
                OptionSwitchRow("High-Speed USB Bulk Mode", options.useHighSpeedUsb) { v ->
                    onUpdateOptions { it.copy(useHighSpeedUsb = v) }
                }
                OptionSwitchRow("Verify Checksum After Write", options.verifyChecksumAfterWrite) { v ->
                    onUpdateOptions { it.copy(verifyChecksumAfterWrite = v) }
                }
                OptionSwitchRow("Auto-Reboot After Operation", options.rebootDeviceAfterOp) { v ->
                    onUpdateOptions { it.copy(rebootDeviceAfterOp = v) }
                }
                if (showSimulationTestKits) {
                    OptionSwitchRow("Dry-Run Verification (No USB Writes)", options.dryRunSimulateOnly) { v ->
                        onUpdateOptions { it.copy(dryRunSimulateOnly = v) }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OptionSwitchRow("Show Simulation Test Kits", showSimulationTestKits, onToggleShowSimulationTestKits)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun OptionSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
