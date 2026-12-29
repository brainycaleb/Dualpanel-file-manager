package com.example.valhalla.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.valhalla.data.FirmwareEntry
import com.example.valhalla.data.FirmwareSlotState
import com.example.valhalla.data.Md5Status
import com.example.valhalla.data.OdinBannerState
import com.example.valhalla.data.OdinFlashProgress
import com.example.valhalla.data.OdinLogKind
import com.example.valhalla.data.OdinLogLine
import com.example.valhalla.data.OdinOptions
import com.example.valhalla.data.OdinPortSlot
import com.example.valhalla.data.OdinSlotType
import com.example.valhalla.data.OdinUiState
import com.example.valhalla.data.PitEntry
import com.example.valhalla.data.PitTable
import com.example.valhalla.data.PortConnectionStatus
import com.example.data.theme.CustomThemeSpec
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import java.io.File
import java.util.Locale

private val OdinPassGreen = Color(0xFF16A34A)
private val OdinFailRed = Color(0xFFDC2626)
private val OdinResetCyan = Color(0xFF06B6D4)
private val OdinActiveBlue = Color(0xFF0284C7)
private val OdinPortSky = Color(0xFF0EA5E9)
private val OdinWarnAmber = Color(0xFFF59E0B)

@Composable
fun ValhallaHallScreen(
    state: OdinUiState,
    viewModel: ValhallaHallViewModel,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var activePickerRequest by remember { mutableStateOf<ValhallaPickerRequest?>(null) }
    var pendingPitEntryForRestore by remember { mutableStateOf<PitEntry?>(null) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var entryPendingPitPick by remember { mutableStateOf<FirmwareEntry?>(null) }

    val onPickSlot: (OdinSlotType) -> Unit = { slot ->
        activePickerRequest = ValhallaPickerRequest.Slot(slot, advancedMod = state.advancedModEnabled)
    }

    val onCopyLog: () -> Unit = {
        val text = viewModel.exportLogAsPlainText()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Valhalla Hall Odin Log", text))
        Toast.makeText(context, "Odin log copied as plain text", Toast.LENGTH_SHORT).show()
    }

    val onSaveLog: () -> Unit = {
        viewModel.saveLogToDisk { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    val style = LocalPaneVaultStyle.current
    val hasWallpaper = style.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ThemedWallpaperBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background
                )
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
        // Authentic Odin3 v3.14.4 Window Header
        ValhallaTopHeader(
            state = state,
            onScanOtg = { viewModel.scanUsbDevices(requestPermissionIfNeeded = true) },
            onCopyLog = onCopyLog,
            onSaveLog = onSaveLog
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Iconic Status Banner + 8-Slot ID:COM Bar
        ValhallaStatusAndComBar(
            state = state,
            onPortClick = { slot ->
                viewModel.selectPort(slot.index)
                if (slot.status == PortConnectionStatus.NEEDS_PERMISSION) {
                    viewModel.requestActivePortPermission()
                }
            }
        )

        // Live Horizontal Transfer Progress Bar
        ValhallaProgressStrip(progress = state.progress)

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Responsive Core Workspace: Side-by-Side Desktop Odin on wide screens, Stacked on phones
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = maxWidth >= 680.dp
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ValhallaLeftConsolePanel(
                        state = state,
                        onSelectTab = viewModel::setActiveTab,
                        onUpdateOptions = viewModel::updateOptions,
                        onLoadPit = { activePickerRequest = ValhallaPickerRequest.Pit },
                        onReadDevicePit = viewModel::readPitFromConnectedDevice,
                        onDumpPitToLog = viewModel::dumpPitSummaryToLog,
                        onBackup = { entry ->
                            viewModel.backupPartition(entry) { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        onRestore = { entry ->
                            activePickerRequest = ValhallaPickerRequest.RestoreImage(entry)
                        },
                        onPickTargetPit = { entry ->
                            if (state.pitTable == null) {
                                Toast.makeText(
                                    context,
                                    "Load a .pit file or Read Device PIT in the Pit tab first.",
                                    Toast.LENGTH_LONG
                                ).show()
                                viewModel.setActiveTab(2)
                            } else {
                                entryPendingPitPick = entry
                            }
                        },
                        onOpenAdvancedMod = viewModel::openAdvancedModSheet,
                        onToggleShowSimulationTestKits = viewModel::setShowSimulationTestKits,
                        modifier = Modifier
                            .weight(0.47f)
                            .fillMaxHeight()
                    )
                    ValhallaRightSlotsPanel(
                        state = state,
                        onToggleSlot = viewModel::toggleSlotEnabled,
                        onPickSlot = onPickSlot,
                        onAutoLoadMulti = {
                            activePickerRequest = ValhallaPickerRequest.AutoLoadMulti(advancedMod = state.advancedModEnabled)
                        },
                        onOpenAdvancedMod = viewModel::openAdvancedModSheet,
                        modifier = Modifier
                            .weight(0.53f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ValhallaRightSlotsPanel(
                        state = state,
                        onToggleSlot = viewModel::toggleSlotEnabled,
                        onPickSlot = onPickSlot,
                        onAutoLoadMulti = {
                            activePickerRequest = ValhallaPickerRequest.AutoLoadMulti(advancedMod = state.advancedModEnabled)
                        },
                        onOpenAdvancedMod = viewModel::openAdvancedModSheet,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ValhallaLeftConsolePanel(
                        state = state,
                        onSelectTab = viewModel::setActiveTab,
                        onUpdateOptions = viewModel::updateOptions,
                        onLoadPit = { activePickerRequest = ValhallaPickerRequest.Pit },
                        onReadDevicePit = viewModel::readPitFromConnectedDevice,
                        onDumpPitToLog = viewModel::dumpPitSummaryToLog,
                        onBackup = { entry ->
                            viewModel.backupPartition(entry) { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        onRestore = { entry ->
                            activePickerRequest = ValhallaPickerRequest.RestoreImage(entry)
                        },
                        onPickTargetPit = { entry ->
                            if (state.pitTable == null) {
                                Toast.makeText(
                                    context,
                                    "Load a .pit file or Read Device PIT in the Pit tab first.",
                                    Toast.LENGTH_LONG
                                ).show()
                                viewModel.setActiveTab(2)
                            } else {
                                entryPendingPitPick = entry
                            }
                        },
                        onOpenAdvancedMod = viewModel::openAdvancedModSheet,
                        onToggleShowSimulationTestKits = viewModel::setShowSimulationTestKits,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 340.dp, max = 440.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Classic Odin Bottom Action Bar: Start / Reset / Exit
        ValhallaBottomActionBar(
            state = state,
            onStartOrAbort = {
                if (state.isFlashing) viewModel.abortFlash() else viewModel.requestStartFlash()
            },
            onReset = viewModel::resetSession,
            onExit = onExit
        )
        }
    }

    if (state.showConfirmFlashDialog) {
        ValhallaConfirmFlashDialog(
            state = state,
            onConfirm = viewModel::confirmAndStartFlash,
            onDismiss = viewModel::dismissConfirmFlashDialog
        )
    }

    val activePitTable = state.pitTable
    val pendingEntry = entryPendingPitPick
    if (pendingEntry != null && activePitTable != null) {
        ValhallaSelectTargetPitDialog(
            entry = pendingEntry,
            pitTable = activePitTable,
            onSelect = { pitEntry ->
                viewModel.setEntryTargetPit(pendingEntry.slot, pendingEntry.entryName, pitEntry)
                entryPendingPitPick = null
            },
            onClearOverride = {
                viewModel.clearEntryTargetPit(pendingEntry.slot, pendingEntry.entryName)
                entryPendingPitPick = null
            },
            onDismiss = { entryPendingPitPick = null }
        )
    }

    if (showRestoreConfirmDialog && pendingPitEntryForRestore != null && pendingRestoreFile != null) {
        ValhallaConfirmRestoreDialog(
            pitEntry = pendingPitEntryForRestore!!,
            backupFile = pendingRestoreFile!!,
            onConfirm = {
                val entry = pendingPitEntryForRestore!!
                val file = pendingRestoreFile!!
                showRestoreConfirmDialog = false
                pendingPitEntryForRestore = null
                pendingRestoreFile = null
                viewModel.restorePartition(entry, file) { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = {
                showRestoreConfirmDialog = false
                pendingPitEntryForRestore = null
                pendingRestoreFile = null
            }
        )
    }

    if (state.showAdvancedModSheet) {
        ValhallaAdvancedModDialog(
            state = state,
            onToggleAdvancedMod = viewModel::requestToggleAdvancedMod,
            onPickImage = { activePickerRequest = ValhallaPickerRequest.AdvancedImage },
            onClearImage = viewModel::clearAdvancedImageSelection,
            onSelectTargetPit = viewModel::setAdvancedTargetPit,
            onReadDevicePit = viewModel::readPitFromConnectedDevice,
            onLoadPitFile = { activePickerRequest = ValhallaPickerRequest.Pit },
            onFlashImageNow = viewModel::requestFlashAdvancedImage,
            onQueueImageToAp = viewModel::queueAdvancedImageToApSlot,
            onAutoLoadCustom = {
                viewModel.dismissAdvancedModSheet()
                activePickerRequest = ValhallaPickerRequest.AutoLoadMulti(advancedMod = true)
            },
            onOpenPitTab = {
                viewModel.dismissAdvancedModSheet()
                viewModel.setActiveTab(2)
            },
            onOpenFilesTab = {
                viewModel.dismissAdvancedModSheet()
                viewModel.setActiveTab(3)
            },
            onUpdateOptions = viewModel::updateOptions,
            onDismiss = viewModel::dismissAdvancedModSheet
        )
    }

    if (state.showAdvancedModEnableConfirm) {
        ValhallaAdvancedModEnableDialog(
            onConfirm = viewModel::confirmEnableAdvancedMod,
            onDismiss = viewModel::dismissAdvancedModEnableConfirm
        )
    }

    if (state.showConfirmAdvancedImgFlash) {
        ValhallaConfirmAdvancedImgFlashDialog(
            state = state,
            onConfirm = {
                viewModel.confirmAndFlashAdvancedImage { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = viewModel::dismissConfirmAdvancedImgFlash
        )
    }

    activePickerRequest?.let { req ->
        PaneVaultFilePickerDialog(
            request = req,
            viewModel = viewModel,
            onFilesSelected = { nodes ->
                activePickerRequest = null
                when (req) {
                    is ValhallaPickerRequest.Slot -> {
                        nodes.firstOrNull()?.let { viewModel.loadSlotFromNode(req.slot, it) }
                    }
                    is ValhallaPickerRequest.AutoLoadMulti -> {
                        if (nodes.isNotEmpty()) viewModel.autoLoadFirmwareNodes(nodes)
                    }
                    is ValhallaPickerRequest.Pit -> {
                        nodes.firstOrNull()?.let { viewModel.loadPitFromNode(it) }
                    }
                    is ValhallaPickerRequest.AdvancedImage -> {
                        nodes.firstOrNull()?.let { viewModel.setAdvancedImageFromNode(it) }
                    }
                    is ValhallaPickerRequest.RestoreImage -> {
                        val node = nodes.firstOrNull()
                        if (node != null) {
                            pendingPitEntryForRestore = req.pitEntry
                            viewModel.prepareRestoreImageFromNode(
                                pitEntry = req.pitEntry,
                                node = node,
                                onReady = { localFile ->
                                    pendingRestoreFile = localFile
                                    showRestoreConfirmDialog = true
                                },
                                onError = { errMsg ->
                                    pendingPitEntryForRestore = null
                                    Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            },
            onDismiss = { activePickerRequest = null }
        )
    }

    if (!state.hasDismissedSafetyNotice) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissSafetyNotice() },
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = OdinWarnAmber) },
            title = { Text("Power & Cable Safety Notice", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Welcome to Valhalla Hall (Odin3 OTG Flasher & Backup Tool).",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Before commencing critical firmware flashing or partition backup/restore operations, please ensure:",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = OdinWarnAmber.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, OdinWarnAmber)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("• Sufficient Battery Charge: Connect your host device and target phone to a power charger to avoid sudden power loss during transfer.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text("• High-Quality USB Cables: Use certified, high-speed USB-C / micro-USB OTG cables to prevent connection drops, CRC errors, or bricking.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissSafetyNotice() },
                    colors = ButtonDefaults.buttonColors(containerColor = OdinActiveBlue),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("valhalla_power_warning_proceed")
                ) {
                    Text("I Understand & Proceed")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onExit,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Exit")
                }
            }
        )
    }
}

@Composable
private fun ValhallaTopHeader(
    state: OdinUiState,
    onScanOtg: () -> Unit,
    onCopyLog: () -> Unit,
    onSaveLog: () -> Unit
) {
    val active = state.activePort
    val statusDotColor = when (active?.status) {
        PortConnectionStatus.READY_DOWNLOAD_MODE -> OdinPortSky
        PortConnectionStatus.NEEDS_PERMISSION -> OdinWarnAmber
        PortConnectionStatus.NON_DOWNLOAD_SAMSUNG -> OdinFailRed
        else -> MaterialTheme.colorScheme.outline
    }

    val style = LocalPaneVaultStyle.current
    val headerBg = if (style.isGlassEnabled) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = style.chromeAlpha)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        color = headerBg,
        tonalElevation = if (style.isGlassEnabled || LocalPaneVaultColors.current.isAmoled) 0.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Usb,
                    contentDescription = "Valhalla Hall USB OTG",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Valhalla Hall",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                }
                Text(
                    text = if (state.advancedModEnabled) "Odin3 v3.14.4 · ADVANCED MOD ACTIVE" else "Odin3 v3.14.4 · USB OTG Flasher",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.advancedModEnabled) OdinWarnAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (state.advancedModEnabled) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onScanOtg,
                modifier = Modifier.testTag("valhalla_scan_otg_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Scan USB OTG devices"
                )
            }
            IconButton(
                onClick = onCopyLog,
                modifier = Modifier.testTag("valhalla_copy_log_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy plain-text log"
                )
            }
            IconButton(
                onClick = onSaveLog,
                modifier = Modifier.testTag("valhalla_save_log_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = "Save plain-text log"
                )
            }
        }
    }
}

@Composable
private fun ValhallaStatusAndComBar(
    state: OdinUiState,
    onPortClick: (OdinPortSlot) -> Unit
) {
    val targetBannerBg = when (state.banner) {
        OdinBannerState.PASS -> OdinPassGreen
        OdinBannerState.FAIL -> OdinFailRed
        OdinBannerState.RESET -> OdinResetCyan
        OdinBannerState.FLASHING,
        OdinBannerState.CONNECTING,
        OdinBannerState.PIT_DUMP,
        OdinBannerState.ANALYZING -> OdinActiveBlue
        OdinBannerState.IDLE -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val bannerBg by animateColorAsState(targetBannerBg, tween(220), label = "odin_banner_bg")
    val bannerInk = if (state.banner == OdinBannerState.IDLE) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Classic Odin Status Box (PASS! / FAIL! / RESET! / FLASH! / SETUP! / MD5)
        Surface(
            color = bannerBg,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .width(96.dp)
                .height(64.dp)
                .testTag("valhalla_status_banner")
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.banner.label,
                    color = bannerInk,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    letterSpacing = 0.5.sp,
                    maxLines = 1
                )
                if (state.bannerSubtext.isNotBlank()) {
                    Text(
                        text = state.bannerSubtext,
                        color = bannerInk.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 8-Slot Classic ID:COM Bar
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ID:COM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        state.connectedReadyCount > 0 -> "${state.connectedReadyCount} Download Mode"
                        state.activePort?.status == PortConnectionStatus.NEEDS_PERMISSION -> "Tap amber slot to allow USB"
                        else -> "No OTG device"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        state.connectedReadyCount > 0 -> OdinPortSky
                        state.activePort?.status == PortConnectionStatus.NEEDS_PERMISSION -> OdinWarnAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.ports.forEach { slot ->
                    OdinComPortBox(
                        slot = slot,
                        selected = slot.index == state.selectedPortIndex && slot.status != PortConnectionStatus.EMPTY,
                        onClick = { onPortClick(slot) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OdinComPortBox(
    slot: OdinPortSlot,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = when (slot.status) {
        PortConnectionStatus.READY_DOWNLOAD_MODE -> OdinPortSky
        PortConnectionStatus.NEEDS_PERMISSION -> OdinWarnAmber
        PortConnectionStatus.NON_DOWNLOAD_SAMSUNG -> OdinFailRed.copy(alpha = 0.85f)
        PortConnectionStatus.EMPTY -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fg = if (slot.status == PortConnectionStatus.EMPTY) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    } else {
        Color.White
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier
            .width(68.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("valhalla_com_port_${slot.index}"),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${slot.index}:[COM${slot.comNumber}]",
                color = fg,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (slot.status != PortConnectionStatus.EMPTY) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
            Text(
                text = when (slot.status) {
                    PortConnectionStatus.READY_DOWNLOAD_MODE -> "READY"
                    PortConnectionStatus.NEEDS_PERMISSION -> "ALLOW?"
                    PortConnectionStatus.NON_DOWNLOAD_SAMSUNG -> "OTHER"
                    PortConnectionStatus.EMPTY -> "—"
                },
                color = fg.copy(alpha = if (slot.status == PortConnectionStatus.EMPTY) 0.5f else 0.92f),
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ValhallaProgressStrip(progress: OdinFlashProgress) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        LinearProgressIndicator(
            progress = { progress.fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .testTag("valhalla_progress_bar"),
            color = if (progress.fraction >= 1f && !progress.active) OdinPassGreen else OdinActiveBlue,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val leftLabel = buildString {
                if (progress.phaseLabel.isNotBlank()) append(progress.phaseLabel)
                if (progress.currentFile.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(progress.currentFile)
                }
                if (isEmpty()) append("Idle — Ready for Samsung Download Mode")
            }
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val stats = if (progress.totalBytes > 0L) {
                val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
                String.format(
                    Locale.US,
                    "%d%% · %.1f MB/s · %.1f/%.1f MB",
                    pct,
                    progress.speedMbps,
                    progress.bytesTransferred / (1024f * 1024f),
                    progress.totalBytes / (1024f * 1024f)
                )
            } else if (progress.active) {
                "${(progress.fraction * 100f).toInt()}%"
            } else {
                "0%"
            }
            Text(
                text = stats,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ValhallaLeftConsolePanel(
    state: OdinUiState,
    onSelectTab: (Int) -> Unit,
    onUpdateOptions: ((OdinOptions) -> OdinOptions) -> Unit,
    onLoadPit: () -> Unit,
    onReadDevicePit: () -> Unit,
    onDumpPitToLog: () -> Unit,
    onBackup: (PitEntry) -> Unit,
    onRestore: (PitEntry) -> Unit,
    onPickTargetPit: (FirmwareEntry) -> Unit,
    onOpenAdvancedMod: () -> Unit,
    onToggleShowSimulationTestKits: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tabLabels = listOf("Log", "Options", "Pit", "Files (${state.allParsedEntries.size})")
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(
                selectedTabIndex = state.activeTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    Tab(
                        selected = state.activeTab == idx,
                        onClick = { onSelectTab(idx) },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (state.activeTab == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("valhalla_tab_$idx")
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.activeTab) {
                    0 -> OdinLogConsole(logs = state.logs)
                    1 -> OdinOptionsTab(
                        options = state.options,
                        enabled = !state.isFlashing,
                        advancedModEnabled = state.advancedModEnabled,
                        showSimulationTestKits = state.showSimulationTestKits,
                        onToggleShowSimulationTestKits = onToggleShowSimulationTestKits,
                        onOpenAdvancedMod = onOpenAdvancedMod,
                        onUpdateOptions = onUpdateOptions
                    )
                    2 -> OdinPitTab(
                        pitTable = state.pitTable,
                        isReadingPit = state.isReadingPit,
                        deviceReady = state.connectedReadyCount > 0,
                        advancedModEnabled = state.advancedModEnabled,
                        onLoadPit = onLoadPit,
                        onReadDevicePit = onReadDevicePit,
                        onDumpPitToLog = onDumpPitToLog,
                        onBackup = onBackup,
                        onRestore = onRestore
                    )
                    3 -> OdinFilesTab(
                        entries = state.allParsedEntries,
                        hasPit = state.pitTable != null,
                        advancedModEnabled = state.advancedModEnabled,
                        onPickTargetPit = onPickTargetPit
                    )
                }
            }
        }
    }
}

@Composable
private fun OdinLogConsole(logs: List<OdinLogLine>) {
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("valhalla_log_console"),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items(logs, key = { it.id }) { line ->
            val color = when (line.kind) {
                OdinLogKind.SUCCESS -> OdinPassGreen
                OdinLogKind.WARN -> OdinWarnAmber
                OdinLogKind.ERROR -> OdinFailRed
                OdinLogKind.PORT -> OdinActiveBlue
                OdinLogKind.OSM -> MaterialTheme.colorScheme.onSurface
            }
            Text(
                text = "[${line.timestamp}] ${line.prefix} ${line.text}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = color
            )
        }
    }
}

@Composable
private fun OdinOptionsTab(
    options: OdinOptions,
    enabled: Boolean,
    advancedModEnabled: Boolean,
    showSimulationTestKits: Boolean = true,
    onToggleShowSimulationTestKits: (Boolean) -> Unit = {},
    onOpenAdvancedMod: () -> Unit,
    onUpdateOptions: ((OdinOptions) -> OdinOptions) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        OdinOptionRow(
            label = "Auto Reboot",
            subtitle = "Reboot device automatically after flashing completes",
            checked = options.autoReboot,
            enabled = enabled,
            tag = "opt_auto_reboot"
        ) { c -> onUpdateOptions { it.copy(autoReboot = c) } }

        OdinOptionRow(
            label = "F. Reset Time",
            subtitle = "Send factory reset timer command at session end",
            checked = options.fResetTime,
            enabled = enabled,
            tag = "opt_f_reset_time"
        ) { c -> onUpdateOptions { it.copy(fResetTime = c) } }

        OdinOptionRow(
            label = "DeviceInfo",
            subtitle = "Log full USB VID/PID and interface descriptors",
            checked = options.deviceInfo,
            enabled = enabled,
            tag = "opt_device_info"
        ) { c -> onUpdateOptions { it.copy(deviceInfo = c) } }

        if (showSimulationTestKits) {
            OdinOptionRow(
                label = "Read-Only Dry Run",
                subtitle = "Handshake, dump PIT & verify payload without writing bytes",
                checked = options.dryRunOnly,
                enabled = enabled,
                tag = "opt_dry_run"
            ) { c -> onUpdateOptions { it.copy(dryRunOnly = c) } }
        }

        OdinOptionRow(
            label = "Show Simulation Test Kits",
            subtitle = "Display Dry-Run controls & simulation banners across flashing tools",
            checked = showSimulationTestKits,
            enabled = true,
            tag = "toggle_valhalla_sim_kits",
            onCheckedChange = onToggleShowSimulationTestKits
        )

        if (advancedModEnabled) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = OdinWarnAmber.copy(alpha = 0.45f)
            )
            Text(
                text = "ADVANCED MOD OVERRIDES",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = OdinWarnAmber,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )

            OdinOptionRow(
                label = "Re-Partition",
                subtitle = "Destructive — flashes loaded .pit table to device",
                checked = options.rePartition,
                enabled = enabled,
                destructive = true,
                tag = "opt_re_partition"
            ) { c -> onUpdateOptions { it.copy(rePartition = c) } }

            OdinOptionRow(
                label = "Nand Erase",
                subtitle = "Destructive — requests NAND erase before writing",
                checked = options.nandErase,
                enabled = enabled,
                destructive = true,
                tag = "opt_nand_erase"
            ) { c -> onUpdateOptions { it.copy(nandErase = c) } }

            OdinOptionRow(
                label = "Flash Lock",
                subtitle = "Lock bootloader flash flag after update",
                checked = options.flashLock,
                enabled = enabled,
                tag = "opt_flash_lock"
            ) { c -> onUpdateOptions { it.copy(flashLock = c) } }

            OdinOptionRow(
                label = "T-Flash",
                subtitle = "Enable external T-Flash/SD partition target mode",
                checked = options.tFlash,
                enabled = enabled,
                tag = "opt_t_flash"
            ) { c -> onUpdateOptions { it.copy(tFlash = c) } }

            OdinOptionRow(
                label = "Skip MD5 Check",
                subtitle = "Bypass trailer MD5 hash verification on .tar.md5 files",
                checked = options.skipMd5Check,
                enabled = enabled,
                tag = "opt_skip_md5"
            ) { c -> onUpdateOptions { it.copy(skipMd5Check = c) } }

            OdinOptionRow(
                label = "Force Flash on MD5 Mismatch",
                subtitle = "Allow flashing even if a .tar.md5 fails integrity check",
                checked = options.allowMd5MismatchBypass,
                enabled = enabled,
                destructive = true,
                tag = "opt_bypass_md5_mismatch"
            ) { c -> onUpdateOptions { it.copy(allowMd5MismatchBypass = c) } }

            OdinOptionRow(
                label = "Native LZ4 Stream",
                subtitle = "Stream .lz4 partitions directly to Loke protocol",
                checked = options.nativeLz4Stream,
                enabled = enabled,
                tag = "opt_native_lz4"
            ) { c -> onUpdateOptions { it.copy(nativeLz4Stream = c) } }
        } else {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenAdvancedMod,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp), tint = OdinWarnAmber)
                Spacer(Modifier.width(6.dp))
                Text("Unlock Restricted Options in Advanced Mod", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun OdinOptionRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    destructive: Boolean = false,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = if (destructive) {
                CheckboxDefaults.colors(checkedColor = OdinFailRed)
            } else {
                CheckboxDefaults.colors(checkedColor = OdinActiveBlue)
            }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (destructive && checked) OdinFailRed else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OdinPitTab(
    pitTable: PitTable?,
    isReadingPit: Boolean,
    deviceReady: Boolean,
    advancedModEnabled: Boolean,
    onLoadPit: () -> Unit,
    onReadDevicePit: () -> Unit,
    onDumpPitToLog: () -> Unit,
    onBackup: (PitEntry) -> Unit,
    onRestore: (PitEntry) -> Unit
) {
    var search by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onLoadPit,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_load_pit_button"),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Load .pit", maxLines = 1, fontSize = 12.sp)
            }
            Button(
                onClick = onReadDevicePit,
                enabled = !isReadingPit,
                modifier = Modifier
                    .weight(1.1f)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_read_pit_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (deviceReady) OdinActiveBlue else MaterialTheme.colorScheme.secondary
                ),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                if (isReadingPit) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("Read Device PIT", maxLines = 1, fontSize = 12.sp, overflow = TextOverflow.Ellipsis)
            }
        }

        if (pitTable != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = OdinWarnAmber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, OdinWarnAmber.copy(alpha = 0.40f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = OdinWarnAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Warning: Restoring partition backup images requires an UNLOCKED BOOTLOADER and matching firmware. Locked bootloaders reject restored images due to cryptographic signature verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${pitTable.sourceLabel} · ${pitTable.entryCount} partitions (Backup/Restore ready)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = OdinPassGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onDumpPitToLog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Dump Summary", fontSize = 12.sp)
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter partition or filename…", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val filtered = remember(pitTable, search) {
                val q = search.trim()
                if (q.isEmpty()) pitTable.entries
                else pitTable.entries.filter {
                    it.partitionName.contains(q, true) ||
                        it.flashFilename.contains(q, true) ||
                        it.identifier.toString() == q
                }
            }
            // Table header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ID", modifier = Modifier.width(30.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("Partition", modifier = Modifier.weight(1f), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("Filename", modifier = Modifier.weight(1f), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                if (advancedModEnabled) {
                    Text("Actions", modifier = Modifier.width(124.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(filtered, key = { "${it.index}_${it.identifier}" }) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${p.identifier}", modifier = Modifier.width(30.dp), fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = OdinActiveBlue)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.partitionName.ifBlank { "—" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.blockCount} blk · ${p.typeLabel}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text(p.flashFilename.ifBlank { "—" }, modifier = Modifier.weight(1f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (advancedModEnabled) {
                            Row(
                                modifier = Modifier.width(124.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onBackup(p) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text("Backup", fontSize = 10.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onRestore(p) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text("Restore", fontSize = 10.sp, maxLines = 1, color = OdinFailRed)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.outline)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "No PIT table loaded",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Load a local .pit file or read live from a connected Samsung device to unlock Partition Backup & Restore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun OdinFilesTab(
    entries: List<FirmwareEntry>,
    hasPit: Boolean,
    advancedModEnabled: Boolean,
    onPickTargetPit: (FirmwareEntry) -> Unit
) {
    if (entries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(
                text = if (advancedModEnabled) {
                    "Load stock .tar/.tar.md5 packages, compressed .tar.gz/.tar.xz archives, or custom raw images (.img, .bin, .lz4) to inspect and map target partitions."
                } else {
                    "Load official BL, AP, CP, CSC, or USERDATA firmware packages to inspect mapped partition images."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(entries, key = { "${it.slot.code}_${it.entryName}" }) { e ->
            val effectiveId = e.effectivePitId
            val effectiveName = e.effectivePitName
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(
                    1.dp,
                    if (e.hasManualOverride) OdinWarnAmber.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = OdinActiveBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = e.slot.code,
                            color = OdinActiveBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = e.entryName,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val pitText = when {
                            effectiveId != null && e.hasManualOverride ->
                                "Target: $effectiveName (ID:$effectiveId) [manual]"
                            effectiveId != null ->
                                "PIT ID:$effectiveId (${effectiveName ?: e.cleanPartitionName})"
                            else ->
                                "PIT: unmapped — tap Map"
                        }
                        Text(
                            text = "${formatBytes(e.sizeBytes)} · $pitText",
                            fontSize = 10.sp,
                            color = when {
                                e.hasManualOverride -> OdinWarnAmber
                                effectiveId != null -> OdinPassGreen
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (e.isRawImage || e.isLz4 || e.hasManualOverride) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (e.isRawImage) SlotBadge(text = "RAW", color = OdinPassGreen)
                                if (e.isLz4) SlotBadge(text = "LZ4", color = OdinWarnAmber)
                                if (e.hasManualOverride) SlotBadge(text = "OVERRIDE", color = OdinWarnAmber)
                            }
                        }
                    }
                    if (advancedModEnabled) {
                        OutlinedButton(
                            onClick = { onPickTargetPit(e) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("valhalla_map_entry_${e.slot.code}_${e.entryName}"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (hasPit) "Target" else "Map",
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ValhallaRightSlotsPanel(
    state: OdinUiState,
    onToggleSlot: (OdinSlotType, Boolean) -> Unit,
    onPickSlot: (OdinSlotType) -> Unit,
    onAutoLoadMulti: () -> Unit,
    onOpenAdvancedMod: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Files [Download]",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Button(
                    onClick = onOpenAdvancedMod,
                    colors = if (state.advancedModEnabled) {
                        ButtonDefaults.buttonColors(containerColor = OdinWarnAmber, contentColor = Color.Black)
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("valhalla_advanced_mod_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (state.advancedModEnabled) "Advanced Mod ON" else "Advanced Mod",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onAutoLoadMulti,
                    enabled = !state.isFlashing && !state.isAnalyzing,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("valhalla_auto_load_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Auto-Load", fontSize = 11.sp, maxLines = 1)
                }
            }

            OdinSlotType.entries.forEach { slotType ->
                val slotState = state.slots[slotType] ?: FirmwareSlotState(slotType)
                OdinFirmwareSlotRow(
                    slotState = slotState,
                    enabled = !state.isFlashing,
                    onToggle = { onToggleSlot(slotType, it) },
                    onPick = { onPickSlot(slotType) }
                )
            }

            // Helpful OTG Download Mode Tip Card
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = OdinActiveBlue.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, OdinActiveBlue.copy(alpha = 0.30f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = OdinActiveBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.advancedModEnabled) {
                            "Advanced Mod active: tap 'Advanced Mod' to flash .IMG files straight to targeted partitions, bypass MD5 checks, or override PIT mappings. Custom/unsigned images require an unlocked bootloader."
                        } else {
                            "Official Odin Mode: load stock BL/AP/CP/CSC/USERDATA .tar.md5 packages. Tap 'Advanced Mod' to unlock raw .IMG flashing and custom operations."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun OdinFirmwareSlotRow(
    slotState: FirmwareSlotState,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onPick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (slotState.enabled && slotState.isLoaded) OdinActiveBlue else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Checkbox(
                checked = slotState.enabled,
                enabled = enabled && slotState.isLoaded && !slotState.isBusy,
                onCheckedChange = onToggle,
                colors = CheckboxDefaults.colors(checkedColor = OdinActiveBlue),
                modifier = Modifier.testTag("valhalla_slot_check_${slotState.slot.code}")
            )
            OutlinedButton(
                onClick = onPick,
                enabled = enabled && !slotState.isBusy,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .width(102.dp)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_slot_btn_${slotState.slot.code}"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Text(
                    text = slotState.slot.code,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slotState.fileName ?: slotState.slot.description,
                    fontFamily = if (slotState.isLoaded) FontFamily.Monospace else FontFamily.Default,
                    fontSize = if (slotState.isLoaded) 11.sp else 11.sp,
                    color = if (slotState.isLoaded) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (slotState.isLoaded || slotState.error != null) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        if (slotState.sizeBytes > 0L) {
                            Text(
                                text = "${formatBytes(slotState.sizeBytes)} · ${slotState.entries.size} img",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (slotState.isHomeCsc) {
                            SlotBadge(text = "HOME_CSC (Keep Data)", color = OdinPassGreen)
                        }
                        if (slotState.isRawImage) {
                            val targetName = slotState.entries.firstOrNull()?.effectivePitName
                            if (!targetName.isNullOrBlank()) {
                                SlotBadge(text = "→ $targetName", color = OdinActiveBlue)
                            }
                        }
                        when (slotState.md5Status) {
                            Md5Status.VERIFIED -> SlotBadge(text = "MD5 OK", color = OdinPassGreen)
                            Md5Status.CHECKING -> SlotBadge(text = "CHECKING", color = OdinActiveBlue)
                            Md5Status.UNSIGNED_TAR -> SlotBadge(text = "UNSIGNED", color = MaterialTheme.colorScheme.outline)
                            Md5Status.RAW_IMAGE -> SlotBadge(text = "RAW IMG", color = OdinPassGreen)
                            Md5Status.MISMATCH -> SlotBadge(text = "MISMATCH", color = OdinFailRed)
                            Md5Status.SKIPPED -> SlotBadge(text = "SKIPPED", color = OdinWarnAmber)
                            Md5Status.ERROR -> SlotBadge(text = "ERROR", color = OdinFailRed)
                            Md5Status.PENDING -> Unit
                        }
                    }
                }
            }
        }
        if (slotState.error != null) {
            Text(
                text = slotState.error,
                color = OdinFailRed,
                fontSize = 10.sp,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun SlotBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun ValhallaBottomActionBar(
    state: OdinUiState,
    onStartOrAbort: () -> Unit,
    onReset: () -> Unit,
    onExit: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onStartOrAbort,
                enabled = state.isFlashing || !state.isAnalyzing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isFlashing) OdinFailRed else OdinActiveBlue
                ),
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_start_button")
            ) {
                Icon(
                    imageVector = if (state.isFlashing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.isFlashing) "Abort" else "Start",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onReset,
                enabled = !state.isFlashing,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_reset_button")
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", maxLines = 1)
            }
            OutlinedButton(
                onClick = onExit,
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_exit_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Exit", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ValhallaConfirmFlashDialog(
    state: OdinUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val active = state.activePort
    val hasDestructiveFlags = state.options.rePartition || state.options.nandErase
    val hasCustomOrRaw = state.selectedSlots.any {
        it.isRawImage || it.md5Status == Md5Status.RAW_IMAGE || it.md5Status == Md5Status.UNSIGNED_TAR
    }
    val manualOverrideCount = state.selectedSlots.sumOf { slot ->
        slot.entries.count { it.hasManualOverride }
    }
    val md5Summary = when {
        state.selectedSlots.all { it.md5Status == Md5Status.VERIFIED } -> "All MD5 verified"
        state.selectedSlots.any { it.md5Status == Md5Status.SKIPPED } -> "Some MD5 checks skipped"
        state.selectedSlots.any { it.md5Status == Md5Status.RAW_IMAGE } -> "Includes custom raw image"
        state.selectedSlots.any { it.md5Status == Md5Status.UNSIGNED_TAR } -> "Includes unsigned/custom archive"
        else -> "Ready"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (hasDestructiveFlags || hasCustomOrRaw) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = when {
                    hasDestructiveFlags -> OdinFailRed
                    hasCustomOrRaw -> OdinWarnAmber
                    else -> OdinActiveBlue
                }
            )
        },
        title = {
            Text(
                text = if (state.options.dryRunOnly) "Confirm Dry-Run Test" else "Confirm Firmware Flash",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Target: Samsung VID:0x04E8 PID:0x${active?.productId?.toString(16)?.uppercase() ?: "????"} (${active?.label ?: "OTG"})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                Text(
                    text = "Slots: ${state.selectedSlots.joinToString(", ") { it.slot.code }}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Total payload: ${formatBytes(state.totalSelectedBytes)} · $md5Summary" +
                        if (manualOverrideCount > 0) " · $manualOverrideCount manual target(s)" else "",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasCustomOrRaw) {
                    Surface(
                        color = OdinWarnAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, OdinWarnAmber.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "Custom/unsigned images require an UNLOCKED BOOTLOADER on the target Samsung device. Locked bootloaders reject unsigned binaries.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (state.options.dryRunOnly) {
                    Text(
                        text = "DRY-RUN MODE: Handshake, PIT read, and payload verification only. Zero bytes will be written.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OdinPassGreen
                    )
                }
                if (hasDestructiveFlags) {
                    Surface(
                        color = OdinFailRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, OdinFailRed)
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = OdinFailRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = buildString {
                                    append("WARNING: ")
                                    if (state.options.rePartition) append("Re-Partition ")
                                    if (state.options.rePartition && state.options.nandErase) append("and ")
                                    if (state.options.nandErase) append("Nand Erase ")
                                    append("enabled — this can wipe all data or brick an incompatible device!")
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = OdinFailRed
                            )
                        }
                    }
                }
                Text(
                    text = "Keep the USB OTG cable connected and ensure both devices have sufficient battery.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasDestructiveFlags) OdinFailRed else OdinActiveBlue
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("valhalla_confirm_flash_button")
            ) {
                Text(if (state.options.dryRunOnly) "Run Dry-Run" else "Flash Now")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
        else -> "$bytes B"
    }
}

@Composable
private fun ValhallaConfirmRestoreDialog(
    pitEntry: PitEntry,
    backupFile: File,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = OdinFailRed) },
        title = { Text("Confirm Partition Restore", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Partition: ${pitEntry.partitionName} (ID:${pitEntry.identifier})",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Image: ${backupFile.name} (${formatBytes(backupFile.length())})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = OdinFailRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, OdinFailRed)
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = OdinFailRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("BOOTLOADER & SIGNING LIMITATION", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = OdinFailRed)
                        }
                        Text(
                            text = "Backed up partition files can ONLY be restored on Samsung devices with an UNLOCKED BOOTLOADER and matching firmware. Locked bootloaders enforce cryptographic signature verification and will reject restored images, resulting in a bricked device.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = OdinFailRed),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Restore Partition")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ValhallaSelectTargetPitDialog(
    entry: FirmwareEntry,
    pitTable: PitTable,
    onSelect: (PitEntry) -> Unit,
    onClearOverride: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(pitTable, query) {
        val q = query.trim()
        if (q.isEmpty()) pitTable.entries
        else pitTable.entries.filter {
            it.partitionName.contains(q, true) ||
                it.flashFilename.contains(q, true) ||
                it.identifier.toString() == q
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Target Partition", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${entry.entryName} (${formatBytes(entry.sizeBytes)})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search BOOT, RECOVERY, VBMETA…", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { "${it.index}_${it.identifier}" }) { pit ->
                        val isCurrent = entry.effectivePitId == pit.identifier
                        Surface(
                            color = if (isCurrent) OdinActiveBlue.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) OdinActiveBlue else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelect(pit) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "#${pit.identifier}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = OdinActiveBlue,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pit.partitionName.ifBlank { "PART_${pit.identifier}" },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (pit.flashFilename.isNotBlank()) {
                                        Text(
                                            text = pit.flashFilename,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected target partition",
                                        tint = OdinActiveBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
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
        },
        dismissButton = if (entry.hasManualOverride) {
            {
                TextButton(onClick = onClearOverride, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Reset Auto")
                }
            }
        } else null
    )
}

