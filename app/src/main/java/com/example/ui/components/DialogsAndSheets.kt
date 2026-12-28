package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppPreferences
import com.example.data.ArchiveEntryInfo
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.LinuxPosixMetadataEngine
import com.example.data.FileNode
import com.example.data.FilePropertiesInfo
import com.example.data.InlineTelemetry
import com.example.data.LayoutMode
import com.example.data.PaneId
import com.example.data.PaneViewMode
import com.example.data.RootAvailability
import com.example.data.RootStatus
import com.example.data.SortBy
import com.example.data.SortOrder
import com.example.data.StorageLocation
import com.example.data.ThemeMode
import com.example.data.TransferProgress
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_text_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value.trim()) },
                enabled = value.isNotBlank(),
                modifier = Modifier.testTag("dialog_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ConfirmDeleteDialog(
    count: Int,
    firstName: String,
    canMoveToTrash: Boolean = false,
    onMoveToTrash: () -> Unit = {},
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $count item${if (count == 1) "" else "s"}?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (canMoveToTrash) {
                        if (count == 1) "Move \"$firstName\" to the Recycle Bin so you can restore it later, or delete it permanently?"
                        else "Move $count selected items to the Recycle Bin, or delete them permanently?"
                    } else {
                        if (count == 1) "\"$firstName\" will be permanently removed."
                        else "$count selected items will be permanently removed from disk."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            if (canMoveToTrash) {
                Button(
                    onClick = onMoveToTrash,
                    modifier = Modifier.testTag("delete_trash_btn")
                ) {
                    Text("Move to Bin")
                }
            } else {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("delete_confirm_btn")
                ) {
                    Text("Delete")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canMoveToTrash) {
                    TextButton(
                        onClick = onConfirm,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("delete_confirm_btn")
                    ) {
                        Text("Delete Forever")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun TransferProgressDialog(
    progress: TransferProgress,
    onHide: () -> Unit = {},
    onTogglePause: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val pausedAmber = Color(0xFFF59E0B)
    val accentColor = if (progress.isPaused) pausedAmber else ext.progressAccent

    val rawFraction = when {
        progress.isScanning || progress.isIndeterminate -> 0f
        progress.totalBytes > 0L -> (progress.bytesProcessed.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
        progress.total > 0 -> (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 120),
        label = "transferProgress"
    )
    val percent = (rawFraction * 100f).toInt().coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = onHide,
        containerColor = if (style.isGlassEnabled) ext.contextMenuBg.copy(alpha = 0.92f) else ext.contextMenuBg,
        shape = RoundedCornerShape(style.cornerRadius.coerceAtLeast(14.dp)),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accentColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = progress.operationKind.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = mono,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (progress.isPaused) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = pausedAmber.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, pausedAmber.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "PAUSED",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = mono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = pausedAmber,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (!progress.isScanning && !progress.isIndeterminate) {
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = mono,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor
                        )
                    }
                }
                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (progress.isPaused) "Paused on: ${progress.currentFile}" else progress.currentFile,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (progress.isScanning || progress.isIndeterminate) {
                    if (progress.isPaused) {
                        LinearProgressIndicator(
                            progress = { smoothFraction.coerceAtLeast(0.35f) },
                            color = accentColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = accentColor,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                } else {
                    LinearProgressIndicator(
                        progress = { smoothFraction },
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Item count & byte progress
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftLabel = when {
                        progress.isScanning -> "${progress.total} found"
                        progress.totalBytes > 0L ->
                            "${FileClassifier.formatBytes(progress.bytesProcessed)} / ${FileClassifier.formatBytes(progress.totalBytes)}"
                        else -> "${progress.completed} / ${progress.total} items"
                    }
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (progress.isPaused) {
                        Text(
                            text = "0 B/s (paused)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = mono,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = pausedAmber
                        )
                    } else if (!progress.isScanning && progress.speedBytesPerSec > 0L) {
                        Text(
                            text = FileClassifier.formatSpeed(progress.speedBytesPerSec),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = mono,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accentColor
                        )
                    } else if (progress.total > 1 && progress.totalBytes > 0L) {
                        Text(
                            text = "${progress.completed}/${progress.total}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Elapsed & Exact / Estimated Remaining Duration
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Elapsed ${FileClassifier.formatElapsedCompact(progress.elapsedMillis)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val etaText = when {
                            progress.isPaused -> "Waiting to resume"
                            progress.isScanning -> "Estimating total…"
                            else -> FileClassifier.formatEta(progress.etaMillis, progress.isExactEta)
                        }
                        Text(
                            text = etaText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = mono,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (progress.isPaused) pausedAmber else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action strip: Hide (Background), Pause/Resume, Cancel (all >= 48.dp touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onHide,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hide_transfer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide to background",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Hide", maxLines = 1)
                    }
                    if (progress.canPause) {
                        Button(
                            onClick = onTogglePause,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF08101C)
                            ),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("pause_resume_transfer_btn")
                        ) {
                            Icon(
                                imageVector = if (progress.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (progress.isPaused) "Resume operation" else "Pause operation",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (progress.isPaused) "Resume" else "Pause", maxLines = 1)
                        }
                    }
                }
                if (progress.canCancel) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("cancel_transfer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel operation",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel Operation", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {},
        modifier = Modifier.testTag("transfer_progress_dialog")
    )
}

/**
 * Floating compact pill displayed when an active operation is hidden to the background.
 * Tap the body to restore the full progress popup, or use inline Pause/Resume & Cancel controls.
 */
@Composable
fun BackgroundProgressPill(
    progress: TransferProgress,
    onRestore: () -> Unit,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val pausedAmber = Color(0xFFF59E0B)
    val accentColor = if (progress.isPaused) pausedAmber else ext.progressAccent

    val rawFraction = when {
        progress.isScanning || progress.isIndeterminate -> 0f
        progress.totalBytes > 0L -> (progress.bytesProcessed.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
        progress.total > 0 -> (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 120),
        label = "bgPillProgress"
    )
    val percent = (rawFraction * 100f).toInt().coerceIn(0, 100)

    Surface(
        color = ext.contextMenuBg.copy(alpha = if (style.isGlassEnabled) 0.90f else 0.98f),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.50f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onRestore)
            .testTag("background_progress_pill")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (progress.isScanning || progress.isIndeterminate) {
                if (progress.isPaused) {
                    LinearProgressIndicator(
                        progress = { 0.35f },
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                } else {
                    LinearProgressIndicator(
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                }
            } else {
                LinearProgressIndicator(
                    progress = { smoothFraction },
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${progress.operationKind}: ${progress.title}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!progress.isScanning && !progress.isIndeterminate) {
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = mono,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accentColor
                            )
                        }
                    }
                    val subtitle = when {
                        progress.isPaused -> "PAUSED • Tap to show controls"
                        progress.isScanning -> progress.currentFile
                        progress.speedBytesPerSec > 0L ->
                            "${FileClassifier.formatSpeed(progress.speedBytesPerSec)} • ${progress.currentFile}"
                        else -> progress.currentFile
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = if (progress.isPaused) pausedAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (progress.canPause) {
                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier.testTag("bg_pill_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (progress.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (progress.isPaused) "Resume operation" else "Pause operation",
                            tint = accentColor
                        )
                    }
                }
                if (progress.canCancel) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("bg_pill_cancel_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel operation",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageLocationsSheet(
    paneId: PaneId,
    locations: List<StorageLocation>,
    rootGranted: Boolean = false,
    expandedLocationIds: Set<String> = emptySet(),
    inlineTelemetry: Map<String, InlineTelemetry> = emptyMap(),
    showInlineInfoToggle: Boolean = true,
    onToggleLocationInfo: ((StorageLocation) -> Unit)? = null,
    onCopyTelemetryText: ((String, String) -> Unit)? = null,
    onSelectLocation: (StorageLocation) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onMountSafFolder: () -> Unit,
    onImportMedia: () -> Unit,
    onImportDocs: () -> Unit,
    onSyncOpposite: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Locations • ${if (paneId == PaneId.LEFT) "Pane A" else "Pane B"}",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Quick Zero-Permission Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onMountSafFolder()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mount_saf_btn")
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mount SAF", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onImportMedia()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Media", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onImportDocs()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Files", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSyncOpposite()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.FolderCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sync Opposite Pane to Current Path")
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                items(locations, key = { it.id }) { loc ->
                    val infoKey = "storage:${loc.id}"
                    val isInfoExpanded = loc.id in expandedLocationIds
                    val telemetry = inlineTelemetry[infoKey]
                    val isLockedRoot = loc.backend == BackendType.ROOT && !rootGranted
                    val icon = when {
                        isLockedRoot -> Icons.Rounded.Lock
                        loc.backend == BackendType.ROOT -> Icons.Rounded.Security
                        loc.isRemovableOrSaf -> Icons.Rounded.Folder
                        loc.id == "internal_shared" -> Icons.Rounded.PhoneAndroid
                        loc.id == "app_docs" -> Icons.Rounded.Description
                        loc.id == "app_media" -> Icons.Rounded.PhotoLibrary
                        loc.id == "app_archives" -> Icons.Rounded.FolderZip
                        loc.id == "dpf_root" -> Icons.Rounded.Dashboard
                        else -> Icons.Rounded.Storage
                    }
                    val tint = when {
                        isLockedRoot -> MaterialTheme.colorScheme.outline
                        loc.backend == BackendType.ROOT -> LocalPaneVaultColors.current.rootAccent
                        loc.id == "dpf_root" -> MaterialTheme.colorScheme.tertiary
                        loc.isRemovableOrSaf -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Column(modifier = Modifier.fillMaxWidth().alpha(if (isLockedRoot) 0.52f else 1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectLocation(loc)
                                    onDismiss()
                                }
                                .padding(
                                    start = if (showInlineInfoToggle && onToggleLocationInfo != null) 0.dp else 8.dp,
                                    end = 8.dp,
                                    top = 8.dp,
                                    bottom = 8.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showInlineInfoToggle && onToggleLocationInfo != null) {
                                InlineInfoTogglePoint(
                                    expanded = isInfoExpanded,
                                    isLoading = telemetry?.isLoading == true,
                                    accentColor = tint,
                                    itemName = loc.label,
                                    onClick = { onToggleLocationInfo(loc) },
                                    tag = "info_toggle_storage_${loc.id}"
                                )
                            }
                            Surface(
                                color = tint.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loc.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val freeText = if (loc.freeBytes > 0L) " • ${FileClassifier.formatBytes(loc.freeBytes)} free" else ""
                                Text(
                                    text = loc.subtitle + freeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isLockedRoot) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = "LOCKED",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (loc.isRemovableOrSaf) {
                                IconButton(onClick = { onRemoveBookmark(loc.path) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Unmount bookmark", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = showInlineInfoToggle && isInfoExpanded && telemetry != null,
                            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                        ) {
                            telemetry?.let { info ->
                                HighDensityInfoRow(
                                    telemetry = info,
                                    accentColor = tint,
                                    onCopyHash = onCopyTelemetryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortAndViewSheet(
    paneId: PaneId,
    currentSortBy: SortBy,
    currentOrder: SortOrder,
    viewMode: PaneViewMode,
    onApplySort: (SortBy, SortOrder) -> Unit,
    onSetViewMode: (PaneViewMode) -> Unit,
    onToggleSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "View & Sort • ${if (paneId == PaneId.LEFT) "Pane A" else "Pane B"}",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = viewMode == PaneViewMode.TREE,
                    onClick = { onSetViewMode(PaneViewMode.TREE) },
                    label = { Text("Tree") }
                )
                FilterChip(
                    selected = viewMode == PaneViewMode.LIST,
                    onClick = { onSetViewMode(PaneViewMode.LIST) },
                    label = { Text("List") }
                )
                FilterChip(
                    selected = viewMode == PaneViewMode.GRID,
                    onClick = { onSetViewMode(PaneViewMode.GRID) },
                    label = { Text("Grid") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        onDismiss()
                        onToggleSearch()
                    },
                    label = { Text("Filter") }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sort By", style = MaterialTheme.typography.titleSmall)
            }
            SortBy.entries.forEach { sort ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onApplySort(sort, currentOrder) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = sort == currentSortBy,
                        onClick = { onApplySort(sort, currentOrder) }
                    )
                    Text(sort.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = currentOrder == SortOrder.ASC,
                    onClick = { onApplySort(currentSortBy, SortOrder.ASC) },
                    label = { Text("Ascending") }
                )
                FilterChip(
                    selected = currentOrder == SortOrder.DESC,
                    onClick = { onApplySort(currentSortBy, SortOrder.DESC) },
                    label = { Text("Descending") }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: AppPreferences,
    rootStatus: RootStatus,
    allFilesAccessGranted: Boolean,
    addonCount: Int,
    onOpenAddons: () -> Unit,
    customThemeCount: Int,
    activeThemeName: String,
    onOpenThemeStudio: () -> Unit,
    onOpenMusicLibrary: () -> Unit = {},
    onOpenDefaultApps: () -> Unit = {},
    onRequestAllFilesAccess: () -> Unit,
    onMountAndroidDataSaf: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onToggleRoot: (Boolean) -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onSetLayout: (LayoutMode) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("PaneVault Settings", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(16.dp))

            // Appearance / Dark Mode Selector
            Text("Appearance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeChoiceChip(
                    label = "System",
                    icon = Icons.Rounded.SettingsBrightness,
                    selected = preferences.themeMode == ThemeMode.SYSTEM,
                    onClick = { onSetTheme(ThemeMode.SYSTEM) }
                )
                ThemeChoiceChip(
                    label = "Light",
                    icon = Icons.Rounded.LightMode,
                    selected = preferences.themeMode == ThemeMode.LIGHT,
                    onClick = { onSetTheme(ThemeMode.LIGHT) }
                )
                ThemeChoiceChip(
                    label = "Dark",
                    icon = Icons.Rounded.DarkMode,
                    selected = preferences.themeMode == ThemeMode.DARK,
                    onClick = { onSetTheme(ThemeMode.DARK) }
                )
                ThemeChoiceChip(
                    label = "AMOLED",
                    icon = Icons.Rounded.DarkMode,
                    selected = preferences.themeMode == ThemeMode.AMOLED,
                    onClick = { onSetTheme(ThemeMode.AMOLED) }
                )
                ThemeChoiceChip(
                    label = "Parchment",
                    icon = Icons.Rounded.MenuBook,
                    selected = preferences.themeMode == ThemeMode.WOOD_PARCHMENT,
                    onClick = { onSetTheme(ThemeMode.WOOD_PARCHMENT) }
                )
                ThemeChoiceChip(
                    label = "Dark Wood",
                    icon = Icons.Rounded.MenuBook,
                    selected = preferences.themeMode == ThemeMode.DARK_WOOD,
                    onClick = { onSetTheme(ThemeMode.DARK_WOOD) }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenThemeStudio,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_theme_studio_btn")
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Theme Studio ($customThemeCount) • $activeThemeName", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Layout Mode
            Text("Pane Layout", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = preferences.layoutMode == LayoutMode.SPLIT_VERTICAL,
                    onClick = { onSetLayout(LayoutMode.SPLIT_VERTICAL) },
                    label = { Text("Side by Side", maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = preferences.layoutMode == LayoutMode.SPLIT_HORIZONTAL,
                    onClick = { onSetLayout(LayoutMode.SPLIT_HORIZONTAL) },
                    label = { Text("Stacked", maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = preferences.layoutMode == LayoutMode.SINGLE_EXPANDED,
                    onClick = { onSetLayout(LayoutMode.SINGLE_EXPANDED) },
                    label = { Text("Single", maxLines = 1) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(12.dp))

            // Full Storage & /Android/data Access Card
            Surface(
                color = if (allFilesAccessGranted) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = if (allFilesAccessGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("All Files Access", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (allFilesAccessGranted) "GRANTED (Full Storage R/W)" else "PERMISSION REQUIRED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (allFilesAccessGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Grants direct access to internal storage. On Android 13–15+, restricted /Android/data folders additionally require SAF mount or Root (SU).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRequestAllFilesAccess,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grant_all_files_btn")
                        ) {
                            Text(if (allFilesAccessGranted) "Manage" else "Grant Access", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onMountAndroidDataSaf,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mount_android_data_btn")
                        ) {
                            Text("/Android/data", maxLines = 1)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Root Privileges Card
            Surface(
                color = if (preferences.rootModeEnabled && rootStatus.availability == RootAvailability.GRANTED) {
                    ext.rootContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = if (preferences.rootModeEnabled) ext.rootAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Root Privileges (SU)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = rootStatus.availability.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rootStatus.availability == RootAvailability.GRANTED) {
                                    ext.rootAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Switch(
                            checked = preferences.rootModeEnabled && rootStatus.availability == RootAvailability.GRANTED,
                            onCheckedChange = onToggleRoot,
                            modifier = Modifier.testTag("settings_root_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = rootStatus.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Add-on Packages Card
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Add-on Packages", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "$addonCount installed • Load .pvaddon tools & presets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onOpenAddons,
                        modifier = Modifier.testTag("settings_open_addons_btn")
                    ) {
                        Text("Manage")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Default Media Player & Android Integration Card
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Music & Video Player", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Registered for Audio, Video & M3U/M3U8 playlists",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Choose PaneVault when opening media files, or open App Info → Open by default to configure system playback defaults.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenMusicLibrary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_music_btn")
                        ) {
                            Text("Music Hub", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenDefaultApps,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_default_apps_btn")
                        ) {
                            Text("App Defaults", maxLines = 1)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Hidden files toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleHidden(!preferences.showHiddenFiles) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show Hidden Files", style = MaterialTheme.typography.bodyLarge)
                    Text("Display dotfiles (.gitignore, .config)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences.showHiddenFiles,
                    onCheckedChange = onToggleHidden
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Android 9–10 uses Storage Permission; Android 11+ uses All Files Access (MANAGE_EXTERNAL_STORAGE); Android 13+ /Android/data uses SAF or Root.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun ThemeChoiceChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveInspectorSheet(
    node: FileNode,
    entries: List<ArchiveEntryInfo>,
    oppositeLabel: String,
    onExtract: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = LocalPaneVaultColors.current.archiveColor, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(node.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${entries.size} entries • ${FileClassifier.formatBytes(node.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onExtract, modifier = Modifier.testTag("extract_archive_btn")) {
                    Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Extract → $oppositeLabel", maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                items(entries, key = { it.name }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            entry.name,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!entry.isDirectory) {
                            Text(
                                FileClassifier.formatBytes(entry.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePropertiesSheet(
    info: FilePropertiesInfo,
    rootEnabled: Boolean,
    oppositeDirPath: String = "",
    onApplyChmod: (mode: String, recursive: Boolean) -> Unit,
    onApplyChown: (ownerGroup: String, recursive: Boolean) -> Unit = { _, _ -> },
    onApplySelinux: (seContext: String, recursive: Boolean) -> Unit = { _, _ -> },
    onCreateSymlink: (destDir: String, linkName: String) -> Unit = { _, _ -> },
    onOpenHexEditor: (com.example.data.FileNode) -> Unit = {},
    onOpenAsArchive: (com.example.data.FileNode) -> Unit = {},
    onDismiss: () -> Unit
) {
    val initialOctal = remember(info) {
        info.posixMetadata?.octalMode?.takeIf { it.isNotBlank() }
            ?: info.node.posixOctal.takeIf { it.isNotBlank() }
            ?: if (info.node.isDirectory) "0755" else "0644"
    }
    var chmodInput by remember(info) { mutableStateOf(initialOctal) }
    var recursiveChmod by remember { mutableStateOf(false) }
    var chownInput by remember(info) {
        val meta = info.posixMetadata
        mutableStateOf(
            if (meta != null && meta.uid >= 0 && meta.gid >= 0) "${meta.uid}:${meta.gid}" else "0:0"
        )
    }
    var seContextInput by remember(info) {
        mutableStateOf(info.posixMetadata?.selinuxContext.orEmpty())
    }
    var showCreateSymlinkDialog by remember { mutableStateOf(false) }
    var symlinkNameDraft by remember(info) { mutableStateOf("${info.node.name}.link") }

    val parsedModeBits = LinuxPosixMetadataEngine.parseOctalMode(chmodInput)
        ?: (if (info.node.isDirectory) 0b111_101_101 else 0b110_100_100)

    fun toggleModeBit(bitMask: Int) {
        val updated = parsedModeBits xor bitMask
        chmodInput = LinuxPosixMetadataEngine.formatOctal(updated)
    }

    val meta = info.posixMetadata

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumbnail(node = info.node, sizeDp = 44)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            info.node.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (info.node.isSymlink || meta?.isSymlink == true) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (info.isBrokenSymlink) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = if (info.isBrokenSymlink) "BROKEN LINK" else "SYMLINK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (info.isBrokenSymlink) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(info.node.mimeType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (info.magicDescription.isNotBlank()) {
                        Text(
                            info.magicDescription,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (!info.node.isDirectory || (info.node.backend == BackendType.LOCAL && oppositeDirPath.isNotBlank() && !oppositeDirPath.contains("!/"))) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!info.node.isDirectory) {
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenHexEditor(info.node) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("props_hex_btn")
                        ) {
                            Text("Edit in Hex", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onDismiss(); onOpenAsArchive(info.node) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("props_archive_btn")
                        ) {
                            Text("Browse Archive", maxLines = 1)
                        }
                    }
                    if (!info.node.isVirtualArchiveEntry && info.node.backend == BackendType.LOCAL && oppositeDirPath.isNotBlank() && !oppositeDirPath.contains("!/")) {
                        OutlinedButton(
                            onClick = { showCreateSymlinkDialog = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("props_symlink_btn")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Symlink", maxLines = 1)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            PropertyRow("Path", info.node.path)
            if (info.symlinkTarget.isNotBlank()) {
                PropertyRow(
                    if (info.isBrokenSymlink) "Symlink Target (Missing)" else "Symlink Target",
                    info.symlinkTarget
                )
            }
            PropertyRow(
                "Size",
                if (info.node.isDirectory && info.totalDirSize != null) {
                    "${FileClassifier.formatBytes(info.totalDirSize)} (${info.itemCount ?: 0} items)"
                } else {
                    "${FileClassifier.formatBytes(info.node.sizeBytes)} (${info.node.sizeBytes} bytes)"
                }
            )
            if (info.node.isDirectory && (info.folderCount != null || info.fileCount != null)) {
                PropertyRow(
                    "Contents",
                    "${info.fileCount ?: 0} files • ${info.folderCount ?: 0} subfolders"
                )
            }
            if (!info.largestItemName.isNullOrBlank() && info.largestItemBytes != null) {
                PropertyRow(
                    "Largest Entry",
                    "${info.largestItemName} (${FileClassifier.formatBytes(info.largestItemBytes)})"
                )
            }
            PropertyRow("Modified", FileClassifier.formatDateFull(info.node.lastModifiedMillis))
            PropertyRow(
                "Permissions",
                buildString {
                    append(info.node.permissions)
                    val oct = meta?.octalMode?.takeIf { it.isNotBlank() } ?: info.node.posixOctal
                    if (oct.isNotBlank()) append(" ($oct)")
                    append("  •  owner: ${info.node.owner.ifBlank { "—" }}")
                }
            )
            PropertyRow("Backend", info.node.backend.name)

            if (meta != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Linux Filesystem & Inode Telemetry",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        PropertyRow("Node Type", "${meta.nodeKindLabel} (${meta.symbolicMode})")
                        if (meta.uid >= 0) {
                            PropertyRow("UID : GID", "${meta.ownerLabel} : ${meta.groupLabel}")
                        }
                        if (meta.inode > 0L) {
                            PropertyRow(
                                "Inode / Links / Disk",
                                "ino ${meta.inode} • ${meta.linkCount} hard link(s) • ${FileClassifier.formatBytes(meta.diskUsageBytes)} on disk"
                            )
                        }
                        if (meta.filesystemType.isNotBlank()) {
                            PropertyRow(
                                "Filesystem & Mount",
                                "${meta.filesystemType} @ ${meta.mountPoint} (${meta.mountFlagsSummary})"
                            )
                        }
                        if (meta.selinuxContext.isNotBlank()) {
                            PropertyRow("SELinux Context", meta.selinuxContext)
                        }
                        if (meta.accessMillis > 0L || meta.changeMillis > 0L) {
                            PropertyRow(
                                "Linux Timestamps",
                                "atime: ${FileClassifier.formatDateFull(meta.accessMillis)}\nctime: ${FileClassifier.formatDateFull(meta.changeMillis)}"
                            )
                        }
                    }
                }
            }

            if (info.crc32.isNotBlank() && info.crc32 != "—") {
                PropertyRow("CRC-32", info.crc32)
            }
            PropertyRow("MD5", info.md5)
            if (info.sha1.isNotBlank() && info.sha1 != "—") {
                PropertyRow("SHA-1", info.sha1)
            }
            PropertyRow("SHA-256", info.sha256)

            if (info.categoryBreakdown.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("Category Breakdown", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        info.categoryBreakdown.entries
                            .sortedByDescending { it.value.second }
                            .take(6)
                            .forEach { (cat, pair) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cat.name, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "${pair.first} files • ${FileClassifier.formatBytes(pair.second)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily)
                                    )
                                }
                            }
                    }
                }
            }

            if (!info.node.isVirtualArchiveEntry && info.node.backend != BackendType.SAF) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("POSIX Permissions Editor", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(
                                LinuxPosixMetadataEngine.formatSymbolicMode(
                                    isDirectory = info.node.isDirectory,
                                    isSymlink = info.node.isSymlink,
                                    modeBits = parsedModeBits
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val scopeRows = listOf(
                            "Owner" to 6,
                            "Group" to 3,
                            "Others" to 0
                        )
                        scopeRows.forEach { (scopeLabel, shift) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    scopeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(56.dp)
                                )
                                listOf("Read" to 4, "Write" to 2, "Exec" to 1).forEach { (permLabel, mask) ->
                                    val bit = mask shl shift
                                    val isOn = (parsedModeBits and bit) != 0
                                    FilterChip(
                                        selected = isOn,
                                        onClick = { toggleModeBit(bit) },
                                        label = { Text(permLabel, maxLines = 1) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "SUID" to 0b100_000_000_000,
                                "SGID" to 0b010_000_000_000,
                                "Sticky" to 0b001_000_000_000
                            ).forEach { (lbl, bit) ->
                                val isOn = (parsedModeBits and bit) != 0
                                FilterChip(
                                    selected = isOn,
                                    onClick = { toggleModeBit(bit) },
                                    label = { Text(lbl, maxLines = 1) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (info.node.isDirectory) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { recursiveChmod = !recursiveChmod },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Apply recursively to subfolders & files", style = MaterialTheme.typography.bodySmall)
                                Checkbox(checked = recursiveChmod, onCheckedChange = { recursiveChmod = it })
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chmodInput,
                                onValueChange = { chmodInput = it.filter { ch -> ch in '0'..'7' }.take(4) },
                                label = { Text("Octal mode (e.g. 0755)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("props_chmod_input")
                            )
                            Button(
                                onClick = { onApplyChmod(chmodInput, recursiveChmod) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("props_chmod_apply_btn")
                            ) {
                                Text("Apply")
                            }
                        }
                        if (rootEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = chownInput,
                                    onValueChange = { chownInput = it },
                                    label = { Text("chown (uid:gid)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onApplyChown(chownInput, recursiveChmod) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("props_chown_apply_btn")
                                ) {
                                    Text("Set Owner")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = seContextInput,
                                    onValueChange = { seContextInput = it },
                                    label = { Text("chcon (SELinux)") },
                                    placeholder = { Text("u:object_r:app_data_file:s0") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onApplySelinux(seContextInput, recursiveChmod) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Set Label")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Hex Header Preview", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = info.hexPreview,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }

    if (showCreateSymlinkDialog) {
        val targetFolder = oppositeDirPath.ifBlank { java.io.File(info.node.path).parent.orEmpty() }
        AlertDialog(
            onDismissRequest = { showCreateSymlinkDialog = false },
            title = { Text("Create Linux Symbolic Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Create a symbolic link in $targetFolder pointing to ${info.node.path}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = symlinkNameDraft,
                        onValueChange = { symlinkNameDraft = it },
                        label = { Text("Symlink filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = symlinkNameDraft.trim().isNotEmpty(),
                    onClick = {
                        showCreateSymlinkDialog = false
                        onCreateSymlink(targetFolder, symlinkNameDraft.trim())
                    }
                ) { Text("Create Link") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSymlinkDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = LocalPaneVaultStyle.current.monoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
