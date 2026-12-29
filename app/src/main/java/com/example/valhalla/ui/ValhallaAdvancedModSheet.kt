package com.example.valhalla.ui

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.valhalla.data.OdinOptions
import com.example.valhalla.data.OdinUiState
import com.example.valhalla.data.PitEntry
import com.example.valhalla.data.PitTable
import java.util.Locale

private val AdvAmber = Color(0xFFF59E0B)
private val AdvRed = Color(0xFFDC2626)
private val AdvBlue = Color(0xFF0284C7)
private val AdvGreen = Color(0xFF16A34A)

private val COMMON_TARGET_PARTITIONS = listOf(
    "BOOT", "INIT_BOOT", "RECOVERY", "VENDOR_BOOT", "VBMETA", "DTBO",
    "SUPER", "SYSTEM", "VENDOR", "PRODUCT", "ODM", "USERDATA", "RADIO"
)

@Composable
fun ValhallaAdvancedModDialog(
    state: OdinUiState,
    onToggleAdvancedMod: (Boolean) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onSelectTargetPit: (PitEntry) -> Unit,
    onReadDevicePit: () -> Unit,
    onLoadPitFile: () -> Unit,
    onFlashImageNow: () -> Unit,
    onQueueImageToAp: () -> Unit,
    onAutoLoadCustom: () -> Unit,
    onOpenPitTab: () -> Unit,
    onOpenFilesTab: () -> Unit,
    onUpdateOptions: ((OdinOptions) -> OdinOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var showPitPicker by remember { mutableStateOf(false) }
    val enabled = state.advancedModEnabled
    val pitTable = state.pitTable

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .testTag("valhalla_advanced_mod_sheet"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(
                1.dp,
                if (enabled) AdvAmber.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with Master God-Mode Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (enabled) AdvAmber.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (enabled) AdvAmber else MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (enabled) Icons.Rounded.Bolt else Icons.Rounded.Shield,
                            contentDescription = "Advanced Mod mode",
                            tint = if (enabled) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Advanced Mod",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Surface(
                                color = if (enabled) AdvAmber else MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (enabled) "GOD-MODE ON" else "OFF",
                                    color = if (enabled) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (enabled) "Unrestricted custom actions & raw .IMG flashing active"
                            else "Standard Official Odin mode active — flip switch to unlock",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleAdvancedMod,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = AdvAmber
                        ),
                        modifier = Modifier.testTag("valhalla_advanced_mod_switch")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("valhalla_advanced_mod_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Advanced Mod")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!enabled) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Unlock Unrestricted Odin Actions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Flip the switch above to enable custom capabilities not permitted in official Odin3:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                listOf(
                                    "• Direct .IMG / .BIN / .LZ4 flashing to any targeted PIT partition",
                                    "• Custom recoveries & patched boots (TWRP, OrangeFox, Magisk, KernelSU, vbmeta)",
                                    "• Compressed custom archives (.tar.gz, .tgz, .tar.xz, .txz)",
                                    "• Bypass MD5 checks and force-flash mismatched .tar.md5 packages",
                                    "• Manual PIT partition target overrides on any archive entry",
                                    "• Unrestricted options: Re-Partition, NAND Erase, Flash Lock, T-Flash"
                                ).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { onToggleAdvancedMod(true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AdvAmber,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("valhalla_advanced_mod_enable_btn")
                                ) {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Enable Advanced Mod", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        // 1. Direct .IMG -> Target Partition Flasher
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, AdvAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SdStorage,
                                        contentDescription = null,
                                        tint = AdvAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Direct .IMG Partition Flasher",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Install a raw .img/.bin/.lz4 directly to a targeted PIT partition",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Step 1: Select Image
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = onPickImage,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_pick_img_button")
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = state.advancedImageName ?: "1. Pick .IMG File",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (state.advancedImageName != null) {
                                        IconButton(
                                            onClick = onClearImage,
                                            modifier = Modifier.testTag("adv_clear_img_button")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear selected image")
                                        }
                                    }
                                }
                                if (state.advancedImageName != null) {
                                    Text(
                                        text = "Selected: ${state.advancedImageName} (${formatAdvBytes(state.advancedImageSizeBytes)})",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = AdvGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Step 2: Select Target Partition
                                if (pitTable == null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "2. Load a PIT table to pick a target partition",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = onLoadPitFile,
                                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                                ) {
                                                    Text("Load .pit", fontSize = 12.sp, maxLines = 1)
                                                }
                                                Button(
                                                    onClick = onReadDevicePit,
                                                    enabled = !state.isReadingPit,
                                                    colors = ButtonDefaults.buttonColors(containerColor = AdvBlue),
                                                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Read Live PIT", fontSize = 12.sp, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { showPitPicker = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_pick_target_pit_button")
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = state.advancedTargetPit?.let {
                                                "2. Target: ${it.partitionName.ifBlank { "PART_${it.identifier}" }} (ID:${it.identifier})"
                                            } ?: "2. Choose Target Partition (${pitTable.entryCount} available)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 12.sp
                                        )
                                    }

                                    // Quick-pick chips for common target partitions present in this PIT
                                    val quickMatches = remember(pitTable) {
                                        COMMON_TARGET_PARTITIONS.mapNotNull { name ->
                                            pitTable.entries.firstOrNull { it.partitionName.equals(name, ignoreCase = true) }
                                        }
                                    }
                                    if (quickMatches.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            quickMatches.forEach { entry ->
                                                val selected = state.advancedTargetPit?.identifier == entry.identifier
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = { onSelectTargetPit(entry) },
                                                    label = {
                                                        Text(
                                                            text = entry.partitionName,
                                                            fontSize = 11.sp,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Step 3: Direct Flash or Queue to AP
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onFlashImageNow,
                                        enabled = !state.isFlashing &&
                                            state.advancedImageName != null &&
                                            state.advancedTargetPit != null,
                                        colors = ButtonDefaults.buttonColors(containerColor = AdvRed),
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_flash_img_now_button")
                                    ) {
                                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (state.options.dryRunOnly) "Dry-Run .IMG" else "Flash .IMG Now",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onQueueImageToAp,
                                        enabled = !state.isFlashing && state.advancedImageName != null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("adv_queue_ap_button")
                                    ) {
                                        Text("Queue to AP", fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // 2. Quick Custom Actions
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Custom Package & Partition Tools",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedButton(
                                    onClick = onAutoLoadCustom,
                                    enabled = !state.isFlashing && !state.isAnalyzing,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("adv_autoload_custom_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Auto-Load Custom .TAR / .TGZ / .TXZ / .IMG", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenPitTab,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Backup / Restore", fontSize = 11.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenFilesTab,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Map Targets", fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // 3. Unrestricted God-Mode Flags
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "God-Mode Overrides",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                AdvOptionCheckRow(
                                    label = "Skip MD5 Verification",
                                    subtitle = "Bypass trailer MD5 hash check when loading .tar.md5 files",
                                    checked = state.options.skipMd5Check,
                                    enabled = !state.isFlashing,
                                    destructive = false,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(skipMd5Check = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "Force Flash on MD5 Mismatch",
                                    subtitle = "Allow flashing even if a loaded .tar.md5 fails integrity verification",
                                    checked = state.options.allowMd5MismatchBypass,
                                    enabled = !state.isFlashing,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(allowMd5MismatchBypass = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "Re-Partition (.pit Upload)",
                                    subtitle = "Destructive — flashes loaded .pit table before images",
                                    checked = state.options.rePartition,
                                    enabled = !state.isFlashing,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(rePartition = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "NAND Erase",
                                    subtitle = "Destructive — erases NAND before writing partitions",
                                    checked = state.options.nandErase,
                                    enabled = !state.isFlashing,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(nandErase = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "Flash Lock",
                                    subtitle = "Lock bootloader flash flag after update",
                                    checked = state.options.flashLock,
                                    enabled = !state.isFlashing,
                                    destructive = false,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(flashLock = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "T-Flash Mode",
                                    subtitle = "Enable external T-Flash/SD partition target mode",
                                    checked = state.options.tFlash,
                                    enabled = !state.isFlashing,
                                    destructive = false,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(tFlash = c) } }
                                )
                                AdvOptionCheckRow(
                                    label = "Native LZ4 Stream",
                                    subtitle = "Stream .lz4 partitions directly to Loke protocol",
                                    checked = state.options.nativeLz4Stream,
                                    enabled = !state.isFlashing,
                                    destructive = false,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(nativeLz4Stream = c) } }
                                )
                                if (state.showSimulationTestKits) {
                                    AdvOptionCheckRow(
                                        label = "Read-Only Dry Run",
                                        subtitle = "Verify transfers without writing bytes to target device",
                                        checked = state.options.dryRunOnly,
                                        enabled = !state.isFlashing,
                                        destructive = false,
                                        onCheckedChange = { c -> onUpdateOptions { it.copy(dryRunOnly = c) } }
                                    )
                                }
                            }
                        }

                        // Hardware reality disclaimer
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AdvAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, AdvAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AdvAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Note: Advanced Mod removes all software locks inside Valhalla Hall, but Samsung's hardware bootloader still enforces signature verification on locked bootloaders. Unlock the target bootloader first for custom/unsigned .IMG files.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPitPicker && pitTable != null) {
        ValhallaSelectAdvancedPitDialog(
            pitTable = pitTable,
            currentPit = state.advancedTargetPit,
            onSelect = { entry ->
                onSelectTargetPit(entry)
                showPitPicker = false
            },
            onDismiss = { showPitPicker = false }
        )
    }
}

@Composable
fun ValhallaAdvancedModEnableDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AdvAmber) },
        title = { Text("Enable Advanced Mod?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Advanced Mod unlocks custom operations restricted in official Odin3, including direct .IMG → partition flashing, unsigned/compressed archives, manual PIT target overrides, MD5 bypass, Re-Partition, and NAND Erase.",
                    fontSize = 12.sp
                )
                Surface(
                    color = AdvAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, AdvAmber.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Flashing custom or mismatched images can soft-brick a device if targeted to the wrong partition. Custom/unsigned binaries also require an unlocked bootloader.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AdvAmber, contentColor = Color.Black),
                modifier = Modifier.heightIn(min = 48.dp).testTag("valhalla_confirm_advanced_mod_btn")
            ) {
                Text("Unlock Advanced Mod", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Stay in Official Mode")
            }
        }
    )
}

@Composable
fun ValhallaConfirmAdvancedImgFlashDialog(
    state: OdinUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val pit = state.advancedTargetPit ?: return
    val name = state.advancedImageName ?: return
    val targetLabel = pit.partitionName.ifBlank { "PART_${pit.identifier}" }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (state.options.dryRunOnly) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (state.options.dryRunOnly) AdvGreen else AdvRed
            )
        },
        title = {
            Text(
                text = if (state.options.dryRunOnly) "Confirm .IMG Dry-Run" else "Confirm Direct .IMG Flash",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Image: $name (${formatAdvBytes(state.advancedImageSizeBytes)})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                Text(
                    text = "Target: $targetLabel (ID:${pit.identifier})",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (state.options.dryRunOnly) AdvGreen else AdvRed
                )
                if (!state.options.dryRunOnly) {
                    Surface(
                        color = AdvRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, AdvRed)
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AdvRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Double-check the target partition! Writing the wrong .IMG to critical partitions can brick the device. Target bootloader must be unlocked for unsigned images.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Text(
                        text = "DRY-RUN MODE: Verifies handshake & streaming only. Zero bytes written.",
                        fontSize = 11.sp,
                        color = AdvGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.options.dryRunOnly) AdvGreen else AdvRed
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("adv_confirm_img_flash_btn")
            ) {
                Text(if (state.options.dryRunOnly) "Run Dry-Run" else "Flash .IMG Now")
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
private fun ValhallaSelectAdvancedPitDialog(
    pitTable: PitTable,
    currentPit: PitEntry?,
    onSelect: (PitEntry) -> Unit,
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
        title = { Text("Pick Target Partition", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        val isCurrent = currentPit?.identifier == pit.identifier
                        Surface(
                            color = if (isCurrent) AdvAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) AdvAmber else MaterialTheme.colorScheme.outlineVariant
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
                                    color = AdvBlue,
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
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected target partition",
                                        tint = AdvAmber,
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
        }
    )
}

@Composable
private fun AdvOptionCheckRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    destructive: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = if (destructive) AdvRed else AdvAmber,
                checkmarkColor = if (destructive) Color.White else Color.Black
            )
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (destructive && checked) AdvRed else MaterialTheme.colorScheme.onSurface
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

private fun formatAdvBytes(bytes: Long): String {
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
