package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ClipboardState
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.PaneId
import com.example.ui.theme.LocalPaneVaultStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemContextMenuSheet(
    paneId: PaneId,
    node: FileNode,
    oppositeLabel: String,
    clipboard: ClipboardState?,
    rootActive: Boolean,
    onOpen: () -> Unit,
    onInfoInOppositePane: () -> Unit,
    onFullProperties: () -> Unit,
    onCopyToOpposite: () -> Unit,
    onMoveToOpposite: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPasteHere: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCreateArchive: () -> Unit,
    onInspectArchive: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractToOpposite: () -> Unit,
    onInspectPackage: () -> Unit,
    onEditTags: () -> Unit,
    onEditLyrics: () -> Unit,
    onPlayFolderAudio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val oppPaneName = if (paneId == PaneId.LEFT) "Pane B" else "Pane A"
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val dateLabel = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
        .format(Date(node.lastModifiedMillis.coerceAtLeast(0L)))

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumbnail(node = node, sizeDp = 44)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(if (node.isDirectory) "Folder" else FileClassifier.formatBytes(node.sizeBytes))
                            if (!node.isDirectory && node.extension.isNotBlank()) {
                                append(" • ${node.extension.uppercase(Locale.ROOT)}")
                            }
                            append(" • $dateLabel")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Commander Strip (touch-and-hold shortcut bar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { onDismiss(); onToggleMultiSelect() },
                    leadingIcon = { Icon(Icons.Rounded.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Select / Batch") },
                    modifier = Modifier.testTag("ctx_select_btn")
                )
                AssistChip(
                    onClick = { onDismiss(); onInfoInOppositePane() },
                    leadingIcon = { Icon(Icons.Rounded.VerticalSplit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Info → $oppPaneName") },
                    modifier = Modifier.testTag("ctx_info_opposite_btn")
                )
                AssistChip(
                    onClick = { onDismiss(); onCreateArchive() },
                    leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Archive / ISO") },
                    modifier = Modifier.testTag("ctx_archive_chip")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            // Clipboard & Transfer Operations
            Text("FILE & PANE OPERATIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(4.dp))

            ContextActionRow(
                icon = Icons.Rounded.VerticalSplit,
                label = "Display Info on $oppPaneName ($oppositeLabel)",
                onClick = { onDismiss(); onInfoInOppositePane() }
            )
            ContextActionRow(
                icon = Icons.Rounded.Info,
                label = if (rootActive) "Properties, Checksums & CHMOD" else "Full Properties & Checksums",
                onClick = { onDismiss(); onFullProperties() }
            )
            if (!node.isVirtualArchiveEntry) {
                ContextActionRow(
                    icon = Icons.Rounded.FileCopy,
                    label = "Copy → $oppPaneName",
                    onClick = { onDismiss(); onCopyToOpposite() }
                )
                ContextActionRow(
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    label = "Move → $oppPaneName",
                    onClick = { onDismiss(); onMoveToOpposite() }
                )
                ContextActionRow(
                    icon = Icons.Rounded.ContentCut,
                    label = "Cut",
                    onClick = { onDismiss(); onCut() }
                )
                ContextActionRow(
                    icon = Icons.Rounded.FileCopy,
                    label = "Copy to Clipboard",
                    onClick = { onDismiss(); onCopy() }
                )
            }
            if (clipboard != null && clipboard.nodes.isNotEmpty()) {
                ContextActionRow(
                    icon = Icons.Rounded.ContentPaste,
                    label = "Paste ${clipboard.nodes.size} Item(s) Here (${if (clipboard.isCut) "Move" else "Copy"})",
                    tint = MaterialTheme.colorScheme.tertiary,
                    onClick = { onDismiss(); onPasteHere() }
                )
            }
            if (!node.isVirtualArchiveEntry) {
                ContextActionRow(
                    icon = Icons.Rounded.DriveFileRenameOutline,
                    label = "Rename",
                    onClick = { onDismiss(); onRename() }
                )
                ContextActionRow(
                    icon = Icons.Rounded.FolderZip,
                    label = "Create Archive / Split / ISO (7Z, ZIP, TAR, XZ, ISO)",
                    onClick = { onDismiss(); onCreateArchive() }
                )
                ContextActionRow(
                    icon = Icons.Rounded.Delete,
                    label = "Delete",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { onDismiss(); onDelete() }
                )
            }

            // Category-specific Android actions
            when {
                node.category == FileCategory.ARCHIVE && !node.isVirtualArchiveEntry -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("ARCHIVE & DISC IMAGE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.FolderZip,
                        label = "Browse, Edit, Verify & Repair Archive",
                        onClick = { onDismiss(); onInspectArchive() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Unarchive,
                        label = "Extract Here",
                        onClick = { onDismiss(); onExtractHere() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Unarchive,
                        label = "Extract → $oppPaneName",
                        onClick = { onDismiss(); onExtractToOpposite() }
                    )
                }
                node.category == FileCategory.APK -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("ANDROID PACKAGE (${node.extension.uppercase(Locale.ROOT)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.Android,
                        label = "Inspect Metadata, Permissions & Components",
                        onClick = { onDismiss(); onInspectPackage() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.FolderZip,
                        label = "Browse Bundle Contents",
                        onClick = { onDismiss(); onInspectArchive() }
                    )
                    ContextActionRow(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        label = "Open with System Package Handler",
                        onClick = { onDismiss(); onOpenWith() }
                    )
                }
                node.category == FileCategory.AUDIO -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("MUSIC & LYRICS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play Now",
                        onClick = { onDismiss(); onOpen() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Lyrics,
                        label = "Edit & Sync Lyrics",
                        onClick = { onDismiss(); onEditLyrics() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Edit,
                        label = "Edit Audio ID3 Tags",
                        onClick = { onDismiss(); onEditTags() }
                    )
                    ContextActionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Add to Music Playlist",
                        onClick = { onDismiss(); onAddToPlaylist() }
                    )
                }
                node.category == FileCategory.VIDEO -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("VIDEO ACTIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play in Video Studio",
                        onClick = { onDismiss(); onOpen() }
                    )
                    ContextActionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Add to Video Playlist",
                        onClick = { onDismiss(); onAddToPlaylist() }
                    )
                    ContextActionRow(
                        icon = Icons.Rounded.Edit,
                        label = "Edit Video Metadata",
                        onClick = { onDismiss(); onEditTags() }
                    )
                }
                node.category == FileCategory.IMAGE -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("IMAGE ACTIONS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.Edit,
                        label = "Edit Image EXIF Metadata",
                        onClick = { onDismiss(); onEditTags() }
                    )
                }
                node.isDirectory -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("FOLDER MEDIA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    ContextActionRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play Audio Files in Folder",
                        onClick = { onDismiss(); onPlayFolderAudio() }
                    )
                }
            }

            if (!node.isDirectory && !node.isVirtualArchiveEntry) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
                ContextActionRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "Open With External App",
                    onClick = { onDismiss(); onOpenWith() }
                )
                ContextActionRow(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { onDismiss(); onShare() }
                )
            }
            if (rootActive && !node.isVirtualArchiveEntry) {
                ContextActionRow(
                    icon = Icons.Rounded.Security,
                    label = "Root Permissions (CHMOD)",
                    onClick = { onDismiss(); onFullProperties() }
                )
            }
        }
    }
}

@Composable
private fun ContextActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = tint.copy(alpha = 0.12f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.padding(6.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
