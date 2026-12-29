package com.example.imager.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import android.content.Intent
import com.example.MainActivity
import androidx.compose.ui.unit.dp
import com.example.imager.data.DestructiveRepairAction
import com.example.imager.data.DriveHealthStatus
import com.example.imager.data.ImagerPickerMode
import com.example.imager.data.ImagerTab
import com.example.imager.data.ImagerUiState
import com.example.imager.data.OsIsoAnalyzer
import com.example.imager.data.OsOfficialCatalog
import com.example.imager.data.PartitionScheme
import com.example.imager.data.RecoverCategory
import com.example.imager.data.SafeRepairAction
import com.example.imager.data.TargetFileSystem
import com.example.imager.data.WriteStrategy

@Composable
fun ImagerWriteTab(
    state: ImagerUiState,
    viewModel: ImagerViewModel,
    monoFont: FontFamily
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Source OS Image Selection & Live Analyzer
        item {
            ImagerCard(title = "1. Operating System Image (ISO / IMG)") {
                Button(
                    onClick = { viewModel.openPicker(ImagerPickerMode.SOURCE_OS_IMAGE) },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("imager_pick_iso_btn")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.sourceAnalysis == null) "Select Windows / Linux ISO or IMG" else "Change Source Image")
                }

                val analysis = state.sourceAnalysis
                if (analysis != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = analysis.detectedEditionLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${analysis.sourceName} • ${OsIsoAnalyzer.formatSize(analysis.sizeBytes)} • ${analysis.containerFormat}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Files: ${analysis.fileCount} · BIOS: ${if (analysis.hasLegacyBiosBoot) "Yes" else "No"} · UEFI: ${if (analysis.hasUefiBoot) "Yes" else "No"} · ISOHybrid: ${if (analysis.hasIsoHybridBoot) "Yes" else "No"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (analysis.largestEntryPath != null) {
                                Text(
                                    text = "Largest file: ${analysis.largestEntryPath} (${OsIsoAnalyzer.formatSize(analysis.largestEntryBytes)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                    color = if (analysis.exceedsFat32FileLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    analysis.compatibilityWarnings.forEach { warn ->
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Supports Windows 95, 98, Me, 2000, XP, Vista, 7, 8/8.1, 10, 11 (UDF Bridge / Joliet / El Torito) and all Debian-based Linux ISOs (Debian, Ubuntu, Mint, Kali, Proxmox, Tails).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Partition Scheme & Official Filesystem Method
        item {
            val guide = OsOfficialCatalog.forFamily(state.sourceAnalysis?.detectedFamily ?: com.example.imager.data.OsFamily.DEBIAN_LINUX)
            ImagerCard(title = "2. Proven-Viable Filesystem & Layout") {
                Text("Write Strategy", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WriteStrategy.entries.forEach { strat ->
                        FilterChip(
                            selected = state.selectedStrategy == strat,
                            onClick = { viewModel.setWriteStrategy(strat) },
                            enabled = !state.isBusy,
                            label = { Text(strat.label) }
                        )
                    }
                }
                Text(state.selectedStrategy.summary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (state.selectedStrategy == WriteStrategy.FILE_COPY_MBR_GPT) {
                    Spacer(Modifier.height(10.dp))
                    Text("Partition Scheme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PartitionScheme.entries.forEach { sch ->
                            FilterChip(
                                selected = state.selectedScheme == sch,
                                onClick = { viewModel.setPartitionScheme(sch) },
                                enabled = !state.isBusy,
                                label = { Text(sch.shortLabel) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Target Filesystem", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TargetFileSystem.FAT32, TargetFileSystem.FAT16, TargetFileSystem.NTFS, TargetFileSystem.EXFAT).forEach { fs ->
                            FilterChip(
                                selected = state.selectedFs == fs,
                                onClick = { viewModel.setTargetFileSystem(fs) },
                                enabled = !state.isBusy,
                                label = { Text(fs.label) }
                            )
                        }
                    }
                    Text(state.selectedFs.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (state.sourceAnalysis?.exceedsFat32FileLimit == true &&
                        (state.selectedFs == TargetFileSystem.FAT32 || state.selectedFs == TargetFileSystem.FAT16)
                    ) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Warning: Selected ISO contains a file > 4 GiB. Switch Filesystem to NTFS to prevent FAT32 overflow.",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.volumeLabel,
                        onValueChange = viewModel::setVolumeLabel,
                        label = { Text("USB Volume Label") },
                        singleLine = true,
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !state.isBusy) {
                            viewModel.setVerifyAfterWrite(!state.verifyAfterWrite)
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Verify CRC32 After Raw Write", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Reads written blocks back to confirm zero silent write drops", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.verifyAfterWrite, onCheckedChange = viewModel::setVerifyAfterWrite, enabled = !state.isBusy)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Official Doc Reference (${guide.family.badge}): ${guide.officialFileSystems}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        Text(guide.provenViableNotes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 3. Target Destination (USB OTG or Local .IMG)
        item {
            ImagerCard(title = "3. Target USB Flash Drive / Image") {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = !state.isBusy) {
                        viewModel.setUseLocalOutputImg(!state.useLocalOutputImg)
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Write to Local Bootable .IMG File Instead", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Creates a real partitioned/formatted .img inside PaneVault (DPF/Imager_Output/)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.useLocalOutputImg, onCheckedChange = viewModel::setUseLocalOutputImg, enabled = !state.isBusy)
                }

                if (state.useLocalOutputImg) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.localOutputImgName,
                        onValueChange = viewModel::setLocalOutputImgName,
                        label = { Text("Output Image Filename") },
                        singleLine = true,
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val drive = state.selectedDrive
                    if (drive == null) {
                        Text(
                            "No USB Mass Storage drive detected via OTG. Plug in your USB flash drive and tap Refresh above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Surface(
                            color = if (drive.isHardwareWriteProtected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(drive.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    "${OsIsoAnalyzer.formatSize(drive.totalBytes)} • ${drive.sectorSizeBytes}B • ${drive.usbSpeedLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont)
                                )
                                Text(
                                    "${drive.deviceTypeLabel} • ${drive.scsiVersion}${if (drive.maxLun > 0) " • Multi-LUN (Max LUN ${drive.maxLun})" else ""} • ${drive.senseSummary}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!drive.hasPermission) {
                                    OutlinedButton(onClick = { viewModel.requestUsbPermission(drive) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Grant USB OTG Permission")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.requestStartWrite() },
                    enabled = !state.isBusy && state.sourceAnalysis != null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("imager_start_write_btn")
                ) {
                    Icon(Icons.Rounded.Downloading, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WRITE RECOVERY MEDIA", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ImagerOsGuideTab(
    viewModel: ImagerViewModel,
    monoFont: FontFamily
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Official & Proven-Viable Filesystem Reference",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                "Tap Apply Preset on any OS generation to configure Imager with its proven-viable partition scheme, filesystem, and bootloader layout.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(OsOfficialCatalog.profiles, key = { it.family.name }) { profile ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.family.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(profile.eraLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        AssistChip(
                            onClick = { viewModel.applyGuidePreset(profile) },
                            label = { Text("Apply Preset") }
                        )
                    }
                    Text("Official FS: ${profile.officialFileSystems}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = monoFont))
                    Text("Firmware Target: ${profile.firmwareTarget}", style = MaterialTheme.typography.bodySmall)
                    Text("File Size Rule: ${profile.maxSingleFileCaveat}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Text(profile.provenViableNotes, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun ImagerRepairTab(
    state: ImagerUiState,
    viewModel: ImagerViewModel,
    monoFont: FontFamily
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.repairCannotUnlockFallback || state.diagnosticReport?.writeProtected == true) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text("Drive Locked / Write-Protected — Recovery Mode Available", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Text(
                            "This drive cannot be unlocked in software or refused write commands (hardware switch or failing flash NAND protection). You can still salvage your files safely using Read-Only File Recovery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = { viewModel.selectTab(ImagerTab.RECOVER) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open Read-Only File Recovery")
                        }
                    }
                }
            }
        }

        // Diagnostic Scanner Card
        item {
            ImagerCard(title = "USB Health & Partition Diagnostics") {
                Button(
                    onClick = { viewModel.runDriveDiagnostics() },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("imager_diagnose_btn")
                ) {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Inspect MBR, GPT Checksums, Bad Sectors & Write-Protect")
                }

                val report = state.diagnosticReport
                if (report != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = when (report.healthStatus) {
                            DriveHealthStatus.HEALTHY -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            DriveHealthStatus.REPAIRABLE_METADATA -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                            else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(report.healthStatus.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(report.recommendedRepairNote, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                            Text("MBR: ${report.mbrSummary}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont))
                            Text("GPT: ${report.gptSummary}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont))
                            Text("FS: ${report.detectedFileSystem} · Dirty: ${if (report.hasDirtyBit) "YES" else "No"} · WP: ${report.writeProtectSource}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    report.probes.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${p.zoneName} (LBA ${p.lba})", style = MaterialTheme.typography.labelSmall)
                            Text(
                                p.note,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                color = if (p.readable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Safe Non-Destructive Repair Card
        item {
            ImagerCard(title = "Safe Repair (Non-Destructive Metadata Fix)") {
                Text(
                    "Repairs broken boot signatures, restores corrupted Primary GPT from intact Backup GPT, clears dirty bits, or attempts software Write-Protect reset without formatting user files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                SafeRepairAction.entries.forEach { action ->
                    OutlinedButton(
                        onClick = { viewModel.requestSafeRepair(action) },
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(action.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Destructive Repair Card
        item {
            ImagerCard(title = "Destructive Repair (Full Erase & Re-Initialize)") {
                Text(
                    "WARNING: Permanently erases all files, hybrid ISO partitions, and corrupt headers, then creates a clean partition table and filesystem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PartitionScheme.entries.forEach { s ->
                        FilterChip(
                            selected = state.destructiveFormatScheme == s,
                            onClick = { viewModel.setDestructiveFormatOptions(s, state.destructiveFormatFs) },
                            label = { Text(s.shortLabel) }
                        )
                    }
                    listOf(TargetFileSystem.FAT32, TargetFileSystem.FAT16, TargetFileSystem.EXFAT, TargetFileSystem.NTFS).forEach { fs ->
                        FilterChip(
                            selected = state.destructiveFormatFs == fs,
                            onClick = { viewModel.setDestructiveFormatOptions(state.destructiveFormatScheme, fs) },
                            label = { Text(fs.label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                DestructiveRepairAction.entries.forEach { action ->
                    Button(
                        onClick = { viewModel.requestDestructiveRepair(action) },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(action.label)
                    }
                }
            }
        }
    }
}

@Composable
fun ImagerRecoveryTab(
    state: ImagerUiState,
    viewModel: ImagerViewModel,
    monoFont: FontFamily
) {
    val ctx = LocalContext.current
    val filtered = remember(state.recoveredFiles, state.recoveryCategoryFilter) {
        state.recoveredFiles.filter {
            state.recoveryCategoryFilter == RecoverCategory.ALL || it.category == state.recoveryCategoryFilter
        }
    }
    val selectedCount = remember(state.recoveredFiles) {
        state.recoveredFiles.count { it.selected }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ImagerCard(title = "Read-Only Recovery (Damaged & Write-Protected Drives)") {
                Text(
                    "Zero writes issued. Extracts surviving files from Write-Protected, RAW/Unformatted, deleted FAT, or bad-sector USB drives—or from damaged .img disk dumps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.scanDriveForFileRecovery() },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("imager_recovery_scan_btn")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Deep Scan")
                    }
                    OutlinedButton(
                        onClick = { viewModel.cloneRescueDiskImage() },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rescue .IMG")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.openPicker(ImagerPickerMode.DAMAGED_IMG_FOR_RECOVERY) },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.damagedImgName?.let { "Loaded Dump: $it" } ?: "Load Damaged .IMG / .BIN Dump from PaneVault"
                    )
                }

                if (state.damagedImgPath != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(ctx, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_HEX_PATH, state.damagedImgPath)
                                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            ctx.startActivity(intent)
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect Disk Dump in Hex Editor")
                    }
                }
            }
        }

        if (state.lastExtractedDir != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(
                                "Extraction Finished: ${state.lastExtractedCount} file(s) saved",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            "Directory: ${state.lastExtractedDir}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val intent = Intent(ctx, MainActivity::class.java).apply {
                                    putExtra(MainActivity.EXTRA_NAVIGATE_PATH, state.lastExtractedDir)
                                    putExtra(MainActivity.EXTRA_NAVIGATE_LABEL, "Imager Recovery")
                                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                                ctx.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open in PaneVault Dual-Pane")
                        }
                    }
                }
            }
        }

        if (state.recoveredFiles.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecoverCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = state.recoveryCategoryFilter == cat,
                                onClick = { viewModel.setRecoveryFilter(cat) },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${filtered.size} found • $selectedCount selected (Bad sectors skipped: ${state.recoveryLastBadSectors})",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(onClick = { viewModel.setAllRecoveredSelected(selectedCount < state.recoveredFiles.size) }, label = { Text(if (selectedCount < state.recoveredFiles.size) "All" else "None") })
                            Button(
                                onClick = { viewModel.extractSelectedRecoveredFiles() },
                                enabled = !state.isBusy && selectedCount > 0,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Recover ($selectedCount)")
                            }
                        }
                    }
                }
            }

            items(filtered, key = { it.id }) { cand ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleRecoveredFileSelection(cand.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = cand.selected, onCheckedChange = { viewModel.toggleRecoveredFileSelection(cand.id) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cand.fileName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${cand.recoverySource} • ${OsIsoAnalyzer.formatSize(cand.sizeBytes)} • Offset 0x${cand.startOffsetBytes.toString(16)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ImagerCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
