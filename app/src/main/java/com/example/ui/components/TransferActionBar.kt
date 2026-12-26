package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PaneId
import com.example.ui.theme.LocalPaneVaultStyle

private val LocalCompactToolBar = compositionLocalOf { false }

@Composable
fun TransferActionBar(
    activePaneId: PaneId,
    selectedCount: Int,
    onCopyToOpposite: () -> Unit,
    onMoveToOpposite: () -> Unit,
    onZipToOpposite: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
    onEditTags: () -> Unit,
    onShare: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onImportMedia: () -> Unit,
    onSelectAll: () -> Unit,
    onSwapPanes: () -> Unit,
    onOpenAddons: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onPlayFolder: () -> Unit = {},
    onOpenCreateMenu: () -> Unit = {},
    onOpenDiskMap: () -> Unit = {},
    onOpenAdvancedSearch: () -> Unit = {},
    onOpenDuplicateFinder: () -> Unit = {},
    onOpenHexEditor: () -> Unit = {},
    showViewEditAsText: Boolean = false,
    onViewEditAsText: () -> Unit = {},
    clipboardCount: Int = 0,
    onPaste: () -> Unit = {},
    onClearSelection: () -> Unit
) {
    val targetLabel = if (activePaneId == PaneId.LEFT) "B" else "A"
    val directionIcon = if (activePaneId == PaneId.LEFT) Icons.AutoMirrored.Rounded.ArrowForward else Icons.AutoMirrored.Rounded.ArrowBack

    val style = LocalPaneVaultStyle.current
    val barColor = if (style.isGlassEnabled) {
        MaterialTheme.colorScheme.surface.copy(alpha = style.chromeAlpha)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val dividerColor = if (style.isGlassEnabled) {
        style.glassBorderColor
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = barColor,
        tonalElevation = if (style.isGlassEnabled) 0.dp else 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactWidth = maxWidth < 380.dp
            CompositionLocalProvider(LocalCompactToolBar provides isCompactWidth) {
                Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = dividerColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            horizontal = if (isCompactWidth) 4.dp else 8.dp,
                            vertical = if (isCompactWidth) 4.dp else 6.dp
                        ),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactWidth) 3.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedCount > 0) {
                        CommanderToolButton(
                            icon = Icons.Rounded.FileCopy,
                            label = "Copy →$targetLabel",
                            accent = MaterialTheme.colorScheme.primary,
                            compact = isCompactWidth,
                            onClick = onCopyToOpposite,
                            tag = "action_copy"
                        )
                    CommanderToolButton(
                        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                        label = "Move →$targetLabel",
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = onMoveToOpposite,
                        tag = "action_move"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.FolderZip,
                        label = "Archive",
                        onClick = onZipToOpposite,
                        tag = "action_zip"
                    )
                    if (selectedCount == 1) {
                        CommanderToolButton(
                            icon = Icons.Rounded.DriveFileRenameOutline,
                            label = "Rename",
                            onClick = onRename,
                            tag = "action_rename"
                        )
                        CommanderToolButton(
                            icon = Icons.Rounded.Edit,
                            label = "Tags",
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onEditTags,
                            tag = "action_edit_tags"
                        )
                        CommanderToolButton(
                            icon = Icons.Rounded.Info,
                            label = "Info",
                            onClick = onInfo,
                            tag = "action_info"
                        )
                        CommanderToolButton(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            onClick = onShare,
                            tag = "action_share"
                        )
                        CommanderToolButton(
                            icon = Icons.Rounded.PlayArrow,
                            label = "Play Dir",
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = onPlayFolder,
                            tag = "action_play_folder_selected"
                        )
                        if (showViewEditAsText) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Code,
                                label = "As Text",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onViewEditAsText,
                                tag = "action_view_edit_text"
                            )
                        }
                        CommanderToolButton(
                            icon = Icons.Rounded.DataObject,
                            label = "Hex",
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = onOpenHexEditor,
                            tag = "action_hex_selected"
                        )
                    }
                    CommanderToolButton(
                        icon = Icons.Rounded.Delete,
                        label = "Delete",
                        accent = MaterialTheme.colorScheme.error,
                        onClick = onDelete,
                        tag = "action_delete"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.SelectAll,
                        label = "All",
                        onClick = onSelectAll,
                        tag = "action_select_all"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.Extension,
                        label = "Add-on",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onOpenAddons,
                        tag = "action_addons_selected"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.Close,
                        label = "Done",
                        onClick = onClearSelection,
                        tag = "action_clear_selection"
                    )
                } else {
                    CommanderToolButton(
                        icon = Icons.Rounded.AddCircleOutline,
                        label = "Create",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onOpenCreateMenu,
                        tag = "action_create_menu"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.PieChart,
                        label = "Disk Map",
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = onOpenDiskMap,
                        tag = "action_disk_map"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.ManageSearch,
                        label = "Adv Search",
                        onClick = onOpenAdvancedSearch,
                        tag = "action_adv_search"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.FilterNone,
                        label = "Duplicates",
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = onOpenDuplicateFinder,
                        tag = "action_duplicates"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.AddPhotoAlternate,
                        label = "Import",
                        accent = MaterialTheme.colorScheme.secondary,
                        onClick = onImportMedia,
                        tag = "action_import_media"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play Dir",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onPlayFolder,
                        tag = "action_play_folder"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.Extension,
                        label = "Add-ons",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = onOpenAddons,
                        tag = "action_open_addons"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.Palette,
                        label = "Themes",
                        accent = MaterialTheme.colorScheme.tertiary,
                        onClick = onOpenThemeStudio,
                        tag = "action_open_themes"
                    )
                    if (clipboardCount > 0) {
                        CommanderToolButton(
                            icon = Icons.Rounded.ContentPaste,
                            label = "Paste ($clipboardCount)",
                            accent = MaterialTheme.colorScheme.tertiary,
                            onClick = onPaste,
                            tag = "action_paste"
                        )
                    }
                    CommanderToolButton(
                        icon = Icons.Rounded.SwapHoriz,
                        label = "Swap",
                        onClick = onSwapPanes,
                        tag = "action_swap"
                    )
                    CommanderToolButton(
                        icon = Icons.Rounded.SelectAll,
                        label = "Select",
                        onClick = onSelectAll,
                        tag = "action_select_all"
                    )
                    CommanderToolButton(
                        icon = directionIcon,
                        label = "→ $targetLabel",
                        enabled = false,
                        compact = isCompactWidth,
                        onClick = {},
                        tag = "action_target_hint"
                    )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun CommanderToolButton(
    icon: ImageVector,
    label: String,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    compact: Boolean = LocalCompactToolBar.current,
    onClick: () -> Unit,
    tag: String
) {
    val haptics = LocalHapticFeedback.current
    val contentColor = if (enabled) accent else MaterialTheme.colorScheme.outline
    Column(
        modifier = Modifier
            .widthIn(min = if (compact) 48.dp else 56.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (enabled && accent != MaterialTheme.colorScheme.onSurface) {
                    accent.copy(alpha = 0.10f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(enabled = enabled) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 4.dp else 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(if (compact) 18.dp else 20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
