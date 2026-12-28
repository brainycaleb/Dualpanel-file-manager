package com.example.spflash.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.spflash.data.MtkSpOptions
import com.example.spflash.data.SpFlashUiState

private val GmAmber = Color(0xFFF59E0B)
private val GmRed = Color(0xFFDC2626)

@Composable
fun SpFlashGodModeDialog(
    state: SpFlashUiState,
    onToggleGodMode: (Boolean) -> Unit,
    onUpdateOptions: ((MtkSpOptions) -> MtkSpOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val enabled = state.godModeEnabled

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
                .testTag("spflash_god_mode_sheet"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(
                1.dp,
                if (enabled) GmAmber.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with Master God-Mode Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (enabled) GmAmber.copy(alpha = 0.14f)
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
                            .background(if (enabled) GmAmber else MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (enabled) Icons.Rounded.Bolt else Icons.Rounded.Shield,
                            contentDescription = "SP Flash God-Mode",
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
                                text = "God-Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Surface(
                                color = if (enabled) GmAmber else MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (enabled) "UNRESTRICTED" else "STANDARD",
                                    color = if (enabled) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (enabled) "Security gates disabled · Unsigned / custom DA binaries allowed"
                            else "Standard MediaTek safety checks active — flip switch to unlock",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleGodMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = GmAmber
                        ),
                        modifier = Modifier.testTag("spflash_god_mode_switch")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("spflash_god_mode_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close God-Mode")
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
                                    text = "Unlock Unrestricted MediaTek Flashing",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "God-Mode disables software security locks inside SP Flash Tool:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                listOf(
                                    "• Load and boot Unsigned / Patched / Custom Download Agent (.bin) files without standard header restrictions",
                                    "• Bypass host SLA/DAA .auth file pre-flight blocks when using SLA-bypass DAs",
                                    "• Ignore DA XOR checksum mismatches during custom Stage-1 BROM injection",
                                    "• Bypass Firmware Upgrade strictness when some scatter images are omitted",
                                    "• Allow toggling protected or unmapped partition rows in Download tab"
                                ).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = { onToggleGodMode(true) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GmAmber,
                                        contentColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("spflash_god_mode_enable_btn")
                                ) {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Enable God-Mode", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, GmAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "God-Mode Security Overrides",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                                GodModeCheckRow(
                                    label = "Allow Unsigned / Custom DA Files",
                                    subtitle = "Accept patched or headerless Download Agents (.bin) and transmit without fixed signature padding",
                                    checked = state.options.allowUnsignedDa,
                                    enabled = !state.isBusy,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(allowUnsignedDa = c) } }
                                )
                                GodModeCheckRow(
                                    label = "Bypass Host SLA / DAA Auth Gate",
                                    subtitle = "Send DA to BROM without requiring a host .auth file (for patched/SLA-bypass DAs or BROM exploit setups)",
                                    checked = state.options.forceBypassHostAuthGate,
                                    enabled = !state.isBusy,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(forceBypassHostAuthGate = c) } }
                                )
                                GodModeCheckRow(
                                    label = "Ignore DA Checksum / Status Mismatch",
                                    subtitle = "Continue booting Download Agent even if BROM reports an unexpected DA checksum status",
                                    checked = state.options.ignoreDaChecksumMismatch,
                                    enabled = !state.isBusy,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(ignoreDaChecksumMismatch = c) } }
                                )
                                GodModeCheckRow(
                                    label = "Bypass Scatter Strictness",
                                    subtitle = "Allow Firmware Upgrade even when non-essential scatter partition images are missing",
                                    checked = state.options.skipScatterStrictness,
                                    enabled = !state.isBusy,
                                    destructive = false,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(skipScatterStrictness = c) } }
                                )
                                GodModeCheckRow(
                                    label = "Unlock All Partition Checkboxes",
                                    subtitle = "Allow selecting protected or unassigned scatter rows so custom images can be mapped and flashed",
                                    checked = state.options.allowAllPartitionsFlash,
                                    enabled = !state.isBusy,
                                    destructive = true,
                                    onCheckedChange = { c -> onUpdateOptions { it.copy(allowAllPartitionsFlash = c) } }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GmAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, GmAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = GmAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Hardware Note: God-Mode removes all app-level verification and allows unsigned DA files in PaneVault, but targets with fused hardware SLA/DAA Secure Boot still enforce cryptographic signature checks inside on-chip BootROM unless patched externally.",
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
}

@Composable
fun SpFlashGodModeEnableDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bolt, contentDescription = null, tint = GmAmber) },
        title = { Text("Enable God-Mode?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "God-Mode disables software security checks in SP Flash Tool, allowing unsigned/custom Download Agent (.bin) binaries, host Auth gate bypasses, checksum overrides, and unrestricted partition selection.",
                    fontSize = 12.sp
                )
                Surface(
                    color = GmAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, GmAmber.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "Flashing unverified binaries or erasing critical calibration regions (preloader, nvram, protect1/2) can permanently hard-brick the target device.",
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
                colors = ButtonDefaults.buttonColors(containerColor = GmAmber, contentColor = Color.Black),
                modifier = Modifier.heightIn(min = 48.dp).testTag("spflash_confirm_god_mode_btn")
            ) {
                Text("Unlock God-Mode", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Stay Protected")
            }
        }
    )
}

@Composable
private fun GodModeCheckRow(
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
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = if (destructive) GmRed else GmAmber
            )
        )
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (destructive && checked) GmRed else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
