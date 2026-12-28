package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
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
import com.example.data.AppPreferences
import com.example.data.PaneId
import com.example.data.PaneVaultMode
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle

private val LocalCompactToolBar = compositionLocalOf { false }

@Composable
fun TransferActionBar(
    activePaneId: PaneId,
    selectedCount: Int,
    operatingMode: PaneVaultMode = PaneVaultMode.WORKSTATION,
    preferences: AppPreferences = AppPreferences(),
    appShortcuts: AppHubCallbacks? = null,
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
    val style = LocalPaneVaultStyle.current
    val ext = LocalPaneVaultColors.current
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
                        // File & folder actions
                        if (selectedCount > 0) {
                            CommanderToolButton(
                                icon = Icons.Rounded.FileCopy,
                                label = "Copy →$targetLabel",
                                accent = MaterialTheme.colorScheme.primary,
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
                            if (operatingMode.allowsArchiveStudio() && preferences.featureArchiveStudioEnabled) {
                                CommanderToolButton(
                                    icon = Icons.Rounded.FolderZip,
                                    label = "Archive",
                                    onClick = onZipToOpposite,
                                    tag = "action_zip"
                                )
                            }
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
                                if (preferences.featurePropertiesHashesEnabled) {
                                    CommanderToolButton(
                                        icon = Icons.Rounded.Info,
                                        label = "Info",
                                        onClick = onInfo,
                                        tag = "action_info"
                                    )
                                }
                                CommanderToolButton(
                                    icon = Icons.Rounded.Share,
                                    label = "Share",
                                    onClick = onShare,
                                    tag = "action_share"
                                )
                                if (preferences.featureMusicLibraryEnabled) {
                                    CommanderToolButton(
                                        icon = Icons.Rounded.PlayArrow,
                                        label = "Play Dir",
                                        accent = MaterialTheme.colorScheme.secondary,
                                        onClick = onPlayFolder,
                                        tag = "action_play_folder_selected"
                                    )
                                }
                                if (showViewEditAsText && preferences.featureTextEditorEnabled && operatingMode.allowsCodeIde()) {
                                    CommanderToolButton(
                                        icon = Icons.Rounded.Code,
                                        label = "As Text",
                                        accent = MaterialTheme.colorScheme.primary,
                                        onClick = onViewEditAsText,
                                        tag = "action_view_edit_text"
                                    )
                                }
                                if (preferences.featureHexEditorEnabled && operatingMode.allowsHexEditor()) {
                                    CommanderToolButton(
                                        icon = Icons.Rounded.DataObject,
                                        label = "Hex",
                                        accent = MaterialTheme.colorScheme.tertiary,
                                        onClick = onOpenHexEditor,
                                        tag = "action_hex_selected"
                                    )
                                }
                            } else if (operatingMode.allowsBatchRename() && appShortcuts != null) {
                                CommanderToolButton(
                                    icon = Icons.Rounded.DriveFileRenameOutline,
                                    label = "Batch Ren",
                                    accent = MaterialTheme.colorScheme.primary,
                                    onClick = appShortcuts.onOpenBatchRename,
                                    tag = "action_batch_rename"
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
                                icon = Icons.Rounded.CreateNewFolder,
                                label = "New Dir",
                                onClick = onNewFolder,
                                tag = "action_new_folder"
                            )
                            CommanderToolButton(
                                icon = Icons.Rounded.NoteAdd,
                                label = "New File",
                                onClick = onNewFile,
                                tag = "action_new_file"
                            )
                            CommanderToolButton(
                                icon = Icons.Rounded.AddPhotoAlternate,
                                label = "Import",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = onImportMedia,
                                tag = "action_import_media"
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
                            if (preferences.featureMusicLibraryEnabled) {
                                CommanderToolButton(
                                    icon = Icons.Rounded.PlayArrow,
                                    label = "Play Dir",
                                    accent = MaterialTheme.colorScheme.primary,
                                    onClick = onPlayFolder,
                                    tag = "action_play_folder"
                                )
                            }
                            if (preferences.featureDualPaneEnabled) {
                                CommanderToolButton(
                                    icon = Icons.Rounded.SwapHoriz,
                                    label = "Swap",
                                    onClick = onSwapPanes,
                                    tag = "action_swap"
                                )
                            }
                            CommanderToolButton(
                                icon = Icons.Rounded.SelectAll,
                                label = "Select",
                                onClick = onSelectAll,
                                tag = "action_select_all"
                            )
                        }

                        // Subtle divider between file/folder actions and PaneVault app shortcuts
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .width(1.dp)
                                .height(30.dp)
                                .background(dividerColor)
                        )

                        // Every PaneVault app shortcut & action button allowed in the active mode & preferences
                        if (preferences.featureMusicLibraryEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.LibraryMusic,
                                label = "Music",
                                accent = ext.musicPlayerAccent,
                                onClick = appShortcuts.onOpenMusic,
                                tag = "bar_app_music"
                            )
                        }
                        if (preferences.featureVideoLibraryEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.VideoLibrary,
                                label = "Video",
                                accent = ext.videoControlsAccent,
                                onClick = appShortcuts.onOpenVideo,
                                tag = "bar_app_video"
                            )
                        }
                        if (preferences.featureImageGalleryEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.PhotoLibrary,
                                label = "Gallery",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenMediaFolder,
                                tag = "bar_app_gallery"
                            )
                        }
                        if (preferences.featurePdfViewerEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.PictureAsPdf,
                                label = "PDF/Docs",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenDocumentsFolder,
                                tag = "bar_app_pdf"
                            )
                        }
                        if (preferences.featureTextEditorEnabled && operatingMode.allowsCodeIde() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.EditNote,
                                label = "Code IDE",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenTextEditor,
                                tag = "bar_app_code_ide"
                            )
                        }
                        if (preferences.featureThemeStudioEnabled) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Palette,
                                label = "Themes",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts?.onOpenThemeStudio ?: onOpenThemeStudio,
                                tag = "action_open_themes"
                            )
                        }
                        if (preferences.featureRecycleBinEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.DeleteOutline,
                                label = "Trash",
                                accent = MaterialTheme.colorScheme.error,
                                onClick = appShortcuts.onOpenRecycleBin,
                                tag = "bar_app_trash"
                            )
                        }
                        if (appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.ShoppingBasket,
                                label = "Basket",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenBasket,
                                tag = "bar_app_basket"
                            )
                        }

                        // Power-User tools
                        if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Android,
                                label = "Apps",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenAppManager,
                                tag = "bar_app_manager"
                            )
                        }
                        if (operatingMode.allowsArchiveStudio() && preferences.featureArchiveStudioEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.FolderZip,
                                label = "Archives",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenArchiveStudio,
                                tag = "bar_app_archive"
                            )
                        }
                        if (operatingMode.allowsFolderCompare() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.CompareArrows,
                                label = "Compare",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts.onOpenPaneCompare,
                                tag = "bar_app_compare"
                            )
                        }
                        if (operatingMode.allowsBatchRename() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.DriveFileRenameOutline,
                                label = "Batch Ren",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenBatchRename,
                                tag = "bar_app_batch_rename"
                            )
                        }
                        if (operatingMode.allowsRemoteDrives() && preferences.featureRemoteStorageEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Cloud,
                                label = "Cloud",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenRemote,
                                tag = "bar_app_remote"
                            )
                        }
                        if (operatingMode.allowsDiskMap() && preferences.featureDiskMapEnabled) {
                            CommanderToolButton(
                                icon = Icons.Rounded.PieChart,
                                label = "Disk Map",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts?.onOpenDiskMap ?: onOpenDiskMap,
                                tag = "action_disk_map"
                            )
                        }
                        if (operatingMode.allowsAdvancedSearch() && preferences.featureAdvancedSearchEnabled) {
                            CommanderToolButton(
                                icon = Icons.Rounded.ManageSearch,
                                label = "Adv Search",
                                onClick = appShortcuts?.onOpenAdvancedSearch ?: onOpenAdvancedSearch,
                                tag = "action_adv_search"
                            )
                        }
                        if (operatingMode.allowsDuplicateFinder() && preferences.featureDuplicateFinderEnabled) {
                            CommanderToolButton(
                                icon = Icons.Rounded.FilterNone,
                                label = "Duplicates",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts?.onOpenDuplicateFinder ?: onOpenDuplicateFinder,
                                tag = "action_duplicates"
                            )
                        }
                        if (operatingMode.allowsOperationCenter() && preferences.featureOperationQueueEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.History,
                                label = "Ops Center",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenOperationCenter,
                                tag = "bar_app_ops"
                            )
                        }
                        if (operatingMode.allowsAddons() && preferences.featureAddonsEnabled) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Extension,
                                label = "Add-ons",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts?.onOpenAddons ?: onOpenAddons,
                                tag = "action_open_addons"
                            )
                        }

                        // Workstation engineering tools
                        if (operatingMode.allowsWorkstationHub() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.DeveloperMode,
                                label = "Workstation",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = { appShortcuts.onOpenWorkstationHub(WorkstationStudioTab.GIT) },
                                tag = "bar_app_workstation"
                            )
                        }
                        if (operatingMode.allowsGit() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.AccountTree,
                                label = "Git",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenGit,
                                tag = "bar_app_git"
                            )
                        }
                        if (operatingMode.allowsDexSmali() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Android,
                                label = "DEX/Smali",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts.onOpenDexSmali,
                                tag = "bar_app_dex"
                            )
                        }
                        if (operatingMode.allowsApkSigner() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Security,
                                label = "APK Sign",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenApkSigner,
                                tag = "bar_app_apk_signer"
                            )
                        }
                        if (operatingMode.allowsSmaliEditor() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Code,
                                label = "Smali",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenSmaliEditor,
                                tag = "bar_app_smali"
                            )
                        }
                        if (operatingMode.allowsSqlite() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Storage,
                                label = "SQLite",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts.onOpenSqlite,
                                tag = "bar_app_sqlite"
                            )
                        }
                        if (operatingMode.allowsLogcat() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.BugReport,
                                label = "Logcat",
                                accent = MaterialTheme.colorScheme.error,
                                onClick = appShortcuts.onOpenLogcat,
                                tag = "bar_app_logcat"
                            )
                        }
                        if (operatingMode.allowsHexEditor() && preferences.featureHexEditorEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.DataObject,
                                label = "Hex/FW",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenHexEditor,
                                tag = "bar_app_hex"
                            )
                        }
                        if (operatingMode.allowsValhallaHall() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Usb,
                                label = "Valhalla",
                                accent = ext.hexEditorAccent,
                                onClick = appShortcuts.onOpenValhallaHall,
                                tag = "bar_app_valhalla"
                            )
                        }
                        if (operatingMode.allowsSpFlashTool() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.DeveloperMode,
                                label = "SP Flash",
                                accent = Color(0xFF0D9488),
                                onClick = appShortcuts.onOpenSpFlashTool,
                                tag = "bar_app_spflash"
                            )
                        }
                        if (operatingMode.allowsImager() && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Usb,
                                label = "Imager",
                                accent = Color(0xFF2563EB),
                                onClick = appShortcuts.onOpenImager,
                                tag = "bar_app_imager"
                            )
                        }

                        // System shortcuts
                        if (operatingMode.allowsCommandPalette() && preferences.featureCommandPaletteEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Terminal,
                                label = "Commands",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenCommandPalette,
                                tag = "bar_app_cmd"
                            )
                        }
                        if (appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Tune,
                                label = "Mode",
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = appShortcuts.onOpenModeSelector,
                                tag = "bar_app_mode"
                            )
                        }
                        if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled && appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Keyboard,
                                label = "Keys",
                                accent = MaterialTheme.colorScheme.secondary,
                                onClick = appShortcuts.onOpenShortcuts,
                                tag = "bar_app_keys"
                            )
                        }
                        if (appShortcuts != null) {
                            CommanderToolButton(
                                icon = Icons.Rounded.Settings,
                                label = "Settings",
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = appShortcuts.onOpenSettings,
                                tag = "bar_app_settings"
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
    compact: Boolean = LocalCompactToolBar.current,
    onClick: () -> Unit,
    tag: String
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .widthIn(min = if (compact) 48.dp else 56.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (accent != MaterialTheme.colorScheme.onSurface) {
                    accent.copy(alpha = 0.10f)
                } else {
                    Color.Transparent
                }
            )
            .clickable {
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
            tint = accent,
            modifier = Modifier.size(if (compact) 18.dp else 20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
