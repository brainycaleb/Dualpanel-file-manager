package com.example.spflash.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FileClassifier
import com.example.data.theme.CustomThemeSpec
import com.example.spflash.data.MtkBannerState
import com.example.spflash.data.MtkOperationProgress
import com.example.spflash.data.MtkPortSlot
import com.example.spflash.data.MtkSpTab
import com.example.spflash.data.MtkUsbMode
import com.example.spflash.data.SpFlashUiState
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import java.util.Locale

private val MtkTeal = Color(0xFF0D9488)
private val MtkGreen = Color(0xFF16A34A)
private val MtkAmber = Color(0xFFF59E0B)
private val MtkRed = Color(0xFFDC2626)
private val MtkBlue = Color(0xFF0284C7)

@Composable
fun SpFlashScreen(
    state: SpFlashUiState,
    viewModel: SpFlashViewModel,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var pickerRequest by remember { mutableStateOf<SpFlashPickerRequest?>(null) }
    var showOptionsDialog by remember { mutableStateOf(false) }

    val style = LocalPaneVaultStyle.current
    val hasWallpaper = style.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE

    val onCopyLog = {
        val text = viewModel.exportLogAsPlainText()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("SP Flash Tool Log", text))
        Toast.makeText(context, "SP Flash log copied", Toast.LENGTH_SHORT).show()
    }

    val onSaveLog = {
        viewModel.saveLogToDisk { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ThemedWallpaperBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (hasWallpaper) Color.Transparent else MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            SpFlashTopHeader(
                state = state,
                onScanOtg = { viewModel.scanUsbDevices(requestPermissionIfNeeded = true) },
                onProbeChip = { viewModel.probeConnectedChip() },
                onOpenGodMode = viewModel::openGodModeSheet,
                onOpenOptions = { showOptionsDialog = true },
                onCopyLog = onCopyLog,
                onSaveLog = onSaveLog
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SpFlashStatusAndUsbBar(
                state = state,
                onPortClick = { slot ->
                    viewModel.selectPort(slot.index)
                    if (slot.status == MtkUsbMode.NEEDS_PERMISSION) {
                        viewModel.requestActivePortPermission()
                    }
                }
            )

            SpFlashProgressBar(progress = state.progress)

            // Agent & Scatter Slots Strip
            SpFlashAgentHeaderCard(
                state = state,
                onPickDa = { pickerRequest = SpFlashPickerRequest.DownloadAgent },
                onPickScatter = { pickerRequest = SpFlashPickerRequest.ScatterFile },
                onPickAuth = { pickerRequest = SpFlashPickerRequest.AuthFile },
                onClearAuth = viewModel::clearAuthFile,
                onPickCert = { pickerRequest = SpFlashPickerRequest.CertFile },
                onClearCert = viewModel::clearCertFile
            )

            // Functional SP Flash Tool Tabs
            SecondaryScrollableTabRow(
                selectedTabIndex = MtkSpTab.entries.indexOf(state.activeTab),
                edgePadding = 8.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                MtkSpTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.setActiveTab(tab) },
                        modifier = Modifier.testTag("spflash_tab_${tab.name}"),
                        text = {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (state.activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // Active Tab Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (state.activeTab) {
                    MtkSpTab.DOWNLOAD -> SpDownloadTab(
                        state = state,
                        onSelectDownloadMode = viewModel::setDownloadMode,
                        onSearchQueryChange = viewModel::setPartitionSearchQuery,
                        onToggleAll = viewModel::setAllDownloadableChecked,
                        onTogglePartition = viewModel::togglePartitionEnabled,
                        onPickPartitionImage = { part ->
                            pickerRequest = SpFlashPickerRequest.PartitionImage(part)
                        },
                        onQueueReadback = viewModel::addReadbackFromPartition
                    )
                    MtkSpTab.FORMAT -> SpFormatTab(
                        state = state,
                        onUpdateFormat = viewModel::updateFormatConfig
                    )
                    MtkSpTab.READBACK -> SpReadbackTab(
                        state = state,
                        onAddReadback = viewModel::addReadbackItem,
                        onToggleItem = viewModel::toggleReadbackItem,
                        onRemoveItem = viewModel::removeReadbackItem
                    )
                    MtkSpTab.WRITE_MEMORY -> SpWriteMemoryTab(
                        state = state,
                        onPickFile = { pickerRequest = SpFlashPickerRequest.WriteMemoryFile },
                        onAddressChange = viewModel::setWriteMemoryAddress,
                        onRegionChange = viewModel::setWriteMemoryRegion
                    )
                    MtkSpTab.MEMORY_TEST -> SpMemoryTestTab(
                        state = state,
                        onUpdateConfig = viewModel::updateMemoryTestConfig
                    )
                    MtkSpTab.CONSOLE -> SpConsoleChipTab(
                        state = state,
                        onProbeChip = viewModel::probeConnectedChip,
                        onClearLogs = viewModel::clearLogs
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SpFlashBottomBar(
                state = state,
                onExecuteOrStop = {
                    if (state.isBusy) viewModel.stopActiveOperation()
                    else viewModel.requestExecuteCurrentTab()
                },
                onExit = onExit
            )
        }
    }

    pickerRequest?.let { req ->
        SpFlashFilePickerDialog(
            request = req,
            viewModel = viewModel,
            onFileSelected = { node ->
                viewModel.loadSlotFromNode(req, node)
                pickerRequest = null
            },
            onDismiss = { pickerRequest = null }
        )
    }

    if (showOptionsDialog) {
        SpFlashOptionsDialog(
            options = state.options,
            showSimulationTestKits = state.showSimulationTestKits,
            onToggleShowSimulationTestKits = viewModel::setShowSimulationTestKits,
            onUpdateOptions = viewModel::updateOptions,
            onDismiss = { showOptionsDialog = false }
        )
    }

    if (state.showConfirmDangerDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDangerDialog,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MtkRed) },
            title = { Text(state.pendingDangerActionLabel) },
            text = { Text(state.pendingDangerWarning) },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDangerAction,
                    colors = ButtonDefaults.buttonColors(containerColor = MtkRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Proceed")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::dismissDangerDialog,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (state.showGodModeSheet) {
        SpFlashGodModeDialog(
            state = state,
            onToggleGodMode = viewModel::requestToggleGodMode,
            onUpdateOptions = viewModel::updateOptions,
            onDismiss = viewModel::dismissGodModeSheet
        )
    }

    if (state.showGodModeEnableConfirm) {
        SpFlashGodModeEnableDialog(
            onConfirm = viewModel::confirmEnableGodMode,
            onDismiss = viewModel::dismissGodModeConfirm
        )
    }

    if (!state.hasDismissedSafetyNotice) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSafetyNotice,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MtkAmber) },
            title = { Text("Power, Cable & Tool Limitations", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Welcome to PaneVault SP Flash Tool (MediaTek OTG Engine).",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Surface(
                        color = MtkAmber.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MtkAmber)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "• Sufficient Battery Power: Keep both your host device and target phone charged or powered to avoid sudden power drops during flash writes.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "• High-Quality USB OTG Cable: Use a certified high-speed data OTG adapter/cable. Cheap or charge-only cables cause handshake timeouts and soft-bricks.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Tool Limitations:", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "• Requires external MediaTek Download Agent (.bin) and Scatter (.txt/.xml) files from your firmware package.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "• Newer MediaTek chips with hardware Secure Boot (SLA/DAA) or V6 XML-DA enforcement may require OEM .auth/.cert files or an external patched DA (use God-Mode for unsigned DAs).",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "• MediaTek Preloader USB mode times out in ~2 seconds; start your operation before plugging the powered-off target phone.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::dismissSafetyNotice,
                    colors = ButtonDefaults.buttonColors(containerColor = MtkTeal),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("spflash_power_warning_proceed")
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
private fun SpFlashTopHeader(
    state: SpFlashUiState,
    onScanOtg: () -> Unit,
    onProbeChip: () -> Unit,
    onOpenGodMode: () -> Unit,
    onOpenOptions: () -> Unit,
    onCopyLog: () -> Unit,
    onSaveLog: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            color = MtkTeal.copy(alpha = 0.16f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeveloperBoard,
                contentDescription = null,
                tint = MtkTeal,
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "SP Flash",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Surface(
                    color = MtkAmber.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "MTK OTG",
                        color = MtkAmber,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = state.chipInfo?.chipName
                    ?: state.scatter?.let { "${it.platform} (${it.storageType.label}) · ${it.partitions.size} parts" }
                    ?: "MediaTek Smart Phone Flash Tool",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (state.godModeEnabled) MtkAmber else MtkAmber.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MtkAmber.copy(alpha = if (state.godModeEnabled) 1f else 0.6f)),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenGodMode)
                .testTag("spflash_god_mode_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "God-Mode",
                    tint = if (state.godModeEnabled) Color.Black else MtkAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (state.godModeEnabled) "GOD ON" else "God-Mode",
                    color = if (state.godModeEnabled) Color.Black else MtkAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        IconButton(onClick = onProbeChip, enabled = !state.isBusy, modifier = Modifier.testTag("spflash_probe_btn")) {
            Icon(Icons.Rounded.Memory, contentDescription = "Read Chip Info", tint = MtkTeal)
        }
        IconButton(onClick = onScanOtg, modifier = Modifier.testTag("spflash_scan_usb_btn")) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Scan USB OTG")
        }
        IconButton(onClick = onOpenOptions, modifier = Modifier.testTag("spflash_options_btn")) {
            Icon(Icons.Rounded.Settings, contentDescription = "SP Flash Options")
        }
        IconButton(onClick = onCopyLog) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy log")
        }
        IconButton(onClick = onSaveLog) {
            Icon(Icons.Rounded.Save, contentDescription = "Save log")
        }
    }
}

@Composable
private fun SpFlashStatusAndUsbBar(
    state: SpFlashUiState,
    onPortClick: (MtkPortSlot) -> Unit
) {
    val bannerColor by animateColorAsState(
        targetValue = when (state.banner) {
            MtkBannerState.COMPLETE -> MtkGreen
            MtkBannerState.FAIL, MtkBannerState.ABORTED -> MtkRed
            MtkBannerState.BROM_HANDSHAKE, MtkBannerState.DA_UPLOAD,
            MtkBannerState.FLASHING, MtkBannerState.FORMATTING,
            MtkBannerState.READING_BACK, MtkBannerState.WRITING_MEM,
            MtkBannerState.MEM_TESTING -> MtkTeal
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(250),
        label = "sp_banner_color"
    )
    val bannerTextColor = when (state.banner) {
        MtkBannerState.IDLE, MtkBannerState.WAITING_DEVICE -> MaterialTheme.colorScheme.onSurface
        else -> Color.White
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = bannerColor,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = state.banner.label,
                    color = bannerTextColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (state.bannerSubtext.isNotBlank()) {
                    Text(
                        text = state.bannerSubtext,
                        color = bannerTextColor.copy(alpha = 0.9f),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val activePorts = state.ports.filter { it.status != MtkUsbMode.EMPTY }
            if (activePorts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clickable { }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
                        Text(
                            text = if (state.usbHostSupported) "Waiting for USB OTG (BROM / Preloader)" else "USB OTG Host unavailable",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                activePorts.forEach { slot ->
                    val isSelected = state.selectedPortIndex == slot.index
                    val dotColor = when (slot.status) {
                        MtkUsbMode.BROM, MtkUsbMode.PRELOADER, MtkUsbMode.DA -> MtkGreen
                        MtkUsbMode.NEEDS_PERMISSION -> MtkAmber
                        else -> MtkBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) dotColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, if (isSelected) dotColor else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPortClick(slot) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            Text(
                                text = "VCOM${slot.comNumber}: ${slot.status.label}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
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
private fun SpFlashProgressBar(progress: MtkOperationProgress) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (progress.active || progress.bytesTransferred > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${progress.phaseLabel}: ${progress.currentTarget}".trimEnd(':', ' '),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val pct = (progress.fraction * 100f).toInt().coerceIn(0, 100)
                val speed = if (progress.speedMbps > 0f) String.format(Locale.US, " · %.1f MB/s", progress.speedMbps) else ""
                Text(
                    text = "$pct%$speed",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MtkTeal,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress.fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MtkTeal,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}

@Composable
private fun SpFlashAgentHeaderCard(
    state: SpFlashUiState,
    onPickDa: () -> Unit,
    onPickScatter: () -> Unit,
    onPickAuth: () -> Unit,
    onClearAuth: () -> Unit,
    onPickCert: () -> Unit,
    onClearCert: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val daLabelText = state.downloadAgent?.let {
                val badge = if (!it.isValidHeader) " [UNSIGNED]" else ""
                "${it.fileName} (${it.formatLabel})$badge"
            } ?: if (state.godModeEnabled && state.options.allowUnsignedDa) {
                "Not loaded (Signed or Unsigned DA .bin)"
            } else {
                "Not loaded (MTK_AllInOne_DA.bin)"
            }
            AgentPickerRow(
                label = "Download-Agent",
                value = daLabelText,
                loaded = state.downloadAgent?.isLoaded == true,
                onPick = onPickDa,
                tag = "spflash_pick_da_btn"
            )
            AgentPickerRow(
                label = "Scatter-loading",
                value = state.scatter?.let {
                    "${it.fileName} · ${it.platform} (${it.enabledCount}/${it.downloadableCount} active)"
                } ?: "Not loaded (*_Android_scatter.txt / flash.xml)",
                loaded = state.scatter != null,
                onPick = onPickScatter,
                tag = "spflash_pick_scatter_btn"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onPickAuth)
                        .testTag("spflash_pick_auth_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Auth: " + (state.authFile?.fileName ?: "None"),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.authFile != null) {
                            Text(
                                text = "✕",
                                fontSize = 11.sp,
                                color = MtkRed,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(onClick = onClearAuth)
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onPickCert)
                        .testTag("spflash_pick_cert_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Cert: " + (state.certFile?.fileName ?: "None"),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.certFile != null) {
                            Text(
                                text = "✕",
                                fontSize = 11.sp,
                                color = MtkRed,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(onClick = onClearCert)
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentPickerRow(
    label: String,
    value: String,
    loaded: Boolean,
    onPick: () -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (loaded) MtkTeal.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (loaded) MtkTeal.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onPick)
                .testTag(tag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = value,
                    fontSize = 11.sp,
                    fontFamily = if (loaded) FontFamily.Monospace else FontFamily.Default,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = "Choose $label",
                    tint = MtkTeal,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SpFlashBottomBar(
    state: SpFlashUiState,
    onExecuteOrStop: () -> Unit,
    onExit: () -> Unit
) {
    val actionLabel = when {
        state.isBusy -> "Stop"
        state.activeTab == MtkSpTab.DOWNLOAD -> "Download"
        state.activeTab == MtkSpTab.FORMAT -> "Start Format"
        state.activeTab == MtkSpTab.READBACK -> "Read Back"
        state.activeTab == MtkSpTab.WRITE_MEMORY -> "Write Memory"
        state.activeTab == MtkSpTab.MEMORY_TEST -> "Start Test"
        else -> "Probe Chip"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val showDryRunBadge = state.showSimulationTestKits && state.options.dryRunSimulateOnly
        if (showDryRunBadge) {
            Surface(
                color = MtkAmber.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MtkAmber, modifier = Modifier.size(14.dp))
                    Text("DRY-RUN", color = MtkAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            val totalCheckedBytes = state.scatter?.partitions?.filter { it.enabled }?.sumOf {
                it.resolvedSizeBytes.coerceAtLeast(it.partitionSize)
            } ?: 0L
            Text(
                text = if (state.scatter != null && state.activeTab == MtkSpTab.DOWNLOAD) {
                    "${state.scatter.enabledCount} selected · ${FileClassifier.formatBytes(totalCheckedBytes)}"
                } else {
                    state.activePort?.let { "OTG: ${it.status.label}" } ?: "OTG Standby"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = onExecuteOrStop,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.isBusy) MtkRed else MtkGreen
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("spflash_primary_action_btn")
        ) {
            Icon(
                imageVector = if (state.isBusy) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(actionLabel, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
            onClick = onExit,
            enabled = !state.isBusy,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("spflash_exit_btn")
        ) {
            Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Exit")
        }
    }
}
