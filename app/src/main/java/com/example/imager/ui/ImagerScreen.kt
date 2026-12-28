package com.example.imager.ui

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.FileNode
import com.example.data.StorageLocation
import com.example.imager.data.ImagerLogKind
import com.example.imager.data.ImagerPickerData
import com.example.imager.data.ImagerPickerMode
import com.example.imager.data.ImagerTab
import com.example.imager.data.ImagerUiState
import com.example.imager.data.OsIsoAnalyzer
import com.example.ui.theme.LocalPaneVaultStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagerScreen(
    state: ImagerUiState,
    viewModel: ImagerViewModel,
    onExit: () -> Unit
) {
    BackHandler {
        when {
            state.pickerMode != null -> viewModel.closePicker()
            state.showLogsSheet -> viewModel.setShowLogsSheet(false)
            else -> onExit()
        }
    }

    val monoFont = LocalPaneVaultStyle.current.monoFontFamily

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onExit, modifier = Modifier.testTag("imager_back_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Imager")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Imager",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Windows 95–11 & Debian Linux USB Creator · Drive Repair & Recovery",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.setShowLogsSheet(true) },
                            modifier = Modifier.testTag("imager_logs_btn")
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = "Operation Logs")
                        }
                        IconButton(
                            onClick = { viewModel.scanUsbDrives(requestPermissionIfNeeded = true) },
                            modifier = Modifier.testTag("imager_refresh_usb_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Scan USB OTG")
                        }
                    }

                    // Attached USB Drive Selector Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.attachedDrives.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("No USB Drive Attached", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            state.attachedDrives.forEach { drive ->
                                val selected = drive.deviceKey == state.selectedDrive?.deviceKey && !state.useLocalOutputImg
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (!drive.hasPermission) viewModel.requestUsbPermission(drive)
                                        else viewModel.selectUsbDrive(drive.deviceKey)
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = {
                                        val cap = if (drive.totalBytes > 0L) " (${OsIsoAnalyzer.formatSize(drive.totalBytes)})" else ""
                                        Text("${drive.displayName}$cap", maxLines = 1)
                                    }
                                )
                            }
                            if (state.selectedDrive != null) {
                                IconButton(onClick = { viewModel.ejectSelectedUsb() }) {
                                    Icon(Icons.Rounded.Eject, contentDescription = "Eject USB Safely")
                                }
                            }
                        }
                    }

                    // Active Operation Progress Banner
                    if (state.isBusy) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.busyTitle.ifBlank { "Working…" },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state.speedMbps > 0f) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f MB/s", state.speedMbps),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont)
                                    )
                                }
                                IconButton(onClick = { viewModel.cancelActiveOperation() }) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = "Cancel Operation")
                                }
                            }
                            LinearProgressIndicator(
                                progress = { state.progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(windowInsets = WindowInsets.navigationBars) {
                ImagerTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        ImagerTab.WRITE -> Icons.Rounded.Usb
                        ImagerTab.GUIDE -> Icons.AutoMirrored.Rounded.MenuBook
                        ImagerTab.REPAIR -> Icons.Rounded.AutoFixHigh
                        ImagerTab.RECOVER -> Icons.Rounded.RestoreFromTrash
                    }
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("imager_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.activeTab) {
                ImagerTab.WRITE -> ImagerWriteTab(state, viewModel, monoFont)
                ImagerTab.GUIDE -> ImagerOsGuideTab(viewModel, monoFont)
                ImagerTab.REPAIR -> ImagerRepairTab(state, viewModel, monoFont)
                ImagerTab.RECOVER -> ImagerRecoveryTab(state, viewModel, monoFont)
            }
        }
    }

    // ---- First-Launch Hardware & Power Safety Notice ----
    if (!state.hasDismissedSafetyNotice) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissSafetyNotice() },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Imager — Recovery Media & USB Safety") },
            text = {
                Text(
                    "Writing OS images or formatting USB drives over Android USB OTG erases the target drive.\n\n" +
                        "• Ensure sufficient phone battery and use a direct, high-quality USB OTG data cable.\n" +
                        "• For Windows 10/11 ISOs with install.wim > 4 GiB, Imager warns before FAT32 overflows and supports NTFS.\n" +
                        "• If a damaged drive is hardware/NAND write-protected and cannot be repaired, use the Recover Files tab for non-destructive read-only extraction."
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissSafetyNotice() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("I Understand")
                }
            }
        )
    }

    // ---- Confirm OS Image Overwrite ----
    if (state.showWriteConfirmDialog) {
        val targetName = if (state.useLocalOutputImg) {
            "Local File: DPF/Imager_Output/${state.localOutputImgName}"
        } else {
            state.selectedDrive?.let { "${it.displayName} (${OsIsoAnalyzer.formatSize(it.totalBytes)})" } ?: "USB Drive"
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissWriteConfirmDialog() },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Confirm Recovery Media Write") },
            text = {
                Text(
                    "All existing data on:\n$targetName\nwill be permanently overwritten.\n\n" +
                        "OS: ${state.sourceAnalysis?.detectedEditionLabel ?: "Unknown"}\n" +
                        "Method: ${state.selectedStrategy.label} (${state.selectedScheme.shortLabel} / ${state.selectedFs.label})"
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmExecuteWrite() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Erase & Write Image")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissWriteConfirmDialog() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // ---- Interactive Safe Repair Confirmation Dialog ----
    state.pendingSafeRepair?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissSafeRepairConfirm() },
            icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Confirm Safe Repair") },
            text = {
                Text(
                    "${action.label}\n\n${action.detail}\n\n" +
                        "Note: Safe repair modifies only boot signatures, GPT/MBR headers, or controller lock flags and preserves your data clusters—though backing up irreplaceable files via Recover Files first is always wise."
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmSafeRepair() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Run Safe Repair")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSafeRepairConfirm() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // ---- Interactive Destructive Repair Warning Dialog (Explicit Acknowledge) ----
    state.pendingDestructiveRepair?.let { action ->
        var acknowledged by remember(action) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { viewModel.dismissDestructiveRepairConfirm() },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("DESTRUCTIVE DRIVE REPAIR WARNING") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${action.label}\n\n${action.detail}\n\nTarget Layout: ${state.destructiveFormatScheme.shortLabel} / ${state.destructiveFormatFs.label}\n\n" +
                            "ALL FILES, PARTITIONS, AND OPERATING SYSTEMS ON THIS USB DRIVE WILL BE PERMANENTLY DESTROYED.",
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { acknowledged = !acknowledged },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                        Text("I understand all data will be permanently erased.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmDestructiveRepair() },
                    enabled = acknowledged,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Permanently Erase & Repair")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDestructiveRepairConfirm() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // ---- Operation Logs Bottom Sheet ----
    if (state.showLogsSheet) {
        ModalBottomSheet(onDismissRequest = { viewModel.setShowLogsSheet(false) }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Imager Operation Logs (${state.logs.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    OutlinedButton(onClick = { viewModel.clearLogs() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.logs.asReversed(), key = { it.id }) { line ->
                        val color = when (line.kind) {
                            ImagerLogKind.ERROR -> MaterialTheme.colorScheme.error
                            ImagerLogKind.WARN -> MaterialTheme.colorScheme.tertiary
                            ImagerLogKind.SUCCESS -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Text(
                            text = "[${line.timestamp}] ${line.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                            color = color
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // ---- PaneVault Storage Picker Modal ----
    state.pickerMode?.let { mode ->
        ImagerPaneVaultPickerDialog(
            mode = mode,
            viewModel = viewModel,
            onDismiss = { viewModel.closePicker() },
            onSelectNode = { node -> viewModel.onPaneVaultNodePicked(mode, node) }
        )
    }
}

@Composable
private fun ImagerPaneVaultPickerDialog(
    mode: ImagerPickerMode,
    viewModel: ImagerViewModel,
    onDismiss: () -> Unit,
    onSelectNode: (FileNode) -> Unit
) {
    var pickerData by remember { mutableStateOf<ImagerPickerData?>(null) }
    var currentLocation by remember { mutableStateOf<StorageLocation?>(null) }
    var currentPath by remember { mutableStateOf("") }
    var currentUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var nodes by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val data = viewModel.loadPaneVaultPickerRoots()
        pickerData = data
        val first = data.locations.firstOrNull()
        if (first != null) {
            currentLocation = first
            currentPath = first.path
            currentUri = first.uri
        }
    }

    LaunchedEffect(currentPath, currentUri, currentLocation) {
        val loc = currentLocation ?: return@LaunchedEffect
        val data = pickerData ?: return@LaunchedEffect
        loadError = null
        viewModel.listPaneVaultDirectory(currentPath, currentUri, loc.backend, data.rootEnabled).fold(
            onSuccess = { list ->
                nodes = list
                    .filter { data.showHiddenDefault || !it.name.startsWith(".") }
                    .sortedWith(compareByDescending<FileNode> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            },
            onFailure = { err -> loadError = err.message ?: "Unable to browse folder." }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (mode) {
                    ImagerPickerMode.SOURCE_OS_IMAGE -> "Select OS Image (.iso / .img)"
                    ImagerPickerMode.DAMAGED_IMG_FOR_RECOVERY -> "Select Damaged .img / .bin Dump"
                    ImagerPickerMode.RESCUE_OUTPUT_FOLDER -> "Select Folder"
                }
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pickerData?.let { data ->
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        data.locations.forEach { loc ->
                            FilterChip(
                                selected = currentLocation?.id == loc.id,
                                onClick = {
                                    currentLocation = loc
                                    currentPath = loc.path
                                    currentUri = loc.uri
                                },
                                label = { Text(loc.label) }
                            )
                        }
                    }
                }
                val parent = currentPath.substringBeforeLast('/', "")
                if (currentLocation != null && currentPath != currentLocation?.path && parent.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            currentPath = parent
                            currentUri = null
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(".. (Up to $parent)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (loadError != null) {
                    Text(loadError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(nodes, key = { "${it.backend}:${it.path}" }) { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (node.isDirectory) {
                                        currentPath = node.path
                                        currentUri = node.uri
                                    } else {
                                        onSelectNode(node)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                if (node.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (node.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(node.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                if (!node.isDirectory) {
                                    Text(OsIsoAnalyzer.formatSize(node.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    )
}
