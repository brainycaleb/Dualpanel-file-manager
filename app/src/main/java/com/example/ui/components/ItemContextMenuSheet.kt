package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.example.data.SelectionBasketManager
import java.io.File
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import com.example.ui.theme.LocalPaneVaultColors
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.data.ClipboardState
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.OpenAsMode
import com.example.data.PaneId
import com.example.data.PaneVaultMode
import com.example.ui.theme.LocalPaneVaultStyle
import java.util.Locale

private enum class ContextSubmenu {
    NONE, VIEW_AS, CREATE, ARCHIVE, PANE_TOOLS
}

/**
 * Windows 11-inspired floating right-click / long-press popup menu anchored cleanly
 * near the pointer or tapped file without covering the entire screen.
 */
@Composable
fun ItemContextMenuSheet(
    paneId: PaneId,
    node: FileNode,
    anchorX: Int?,
    anchorY: Int?,
    oppositeLabel: String,
    clipboard: ClipboardState?,
    rootActive: Boolean,
    operatingMode: PaneVaultMode = PaneVaultMode.WORKSTATION,
    onOpen: () -> Unit,
    onViewAs: (OpenAsMode) -> Unit,
    onHexEdit: () -> Unit,
    onInfoInOppositePane: () -> Unit,
    onFullProperties: () -> Unit,
    onCopyToOpposite: () -> Unit,
    onMoveToOpposite: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPasteHere: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCreateNewItem: () -> Unit,
    onCreateFolderQuick: () -> Unit,
    onCreateFileQuick: () -> Unit,
    onCreateArchive: () -> Unit,
    onBrowseArchiveAsFolder: () -> Unit,
    onInspectArchive: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractToOpposite: () -> Unit,
    onInspectPackage: () -> Unit,
    onEditTags: () -> Unit,
    onEditLyrics: () -> Unit,
    onPlayFolderAudio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onOpenDiskMap: () -> Unit,
    onOpenAdvancedSearch: () -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onOpenWorkstation: () -> Unit = {},
    onOpenGitClient: () -> Unit = {},
    onOpenSqlite: () -> Unit = {},
    onOpenLogcat: () -> Unit = {},
    onOpenDexSmali: () -> Unit = {},
    onOpenApkSigner: () -> Unit = {},
    onOpenSmaliEditor: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val oppPaneName = if (paneId == PaneId.LEFT) "Pane B" else "Pane A"
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val density = LocalDensity.current
    val marginPx = with(density) { 10.dp.roundToPx() }
    var activeSubmenu by remember(node.id) { mutableStateOf(ContextSubmenu.NONE) }

    val positionProvider = remember(anchorX, anchorY, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val prefX = anchorX ?: (windowSize.width / 2 - popupContentSize.width / 2)
                val prefY = anchorY ?: (windowSize.height / 2 - popupContentSize.height / 2)
                val minX = marginPx
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(minX)
                val minY = marginPx
                val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(minY)

                val adjustedX = if (prefX > maxX && anchorX != null) {
                    (anchorX - popupContentSize.width).coerceIn(minX, maxX)
                } else {
                    prefX.coerceIn(minX, maxX)
                }
                val adjustedY = if (prefY > maxY && anchorY != null) {
                    (anchorY - popupContentSize.height).coerceIn(minY, maxY)
                } else {
                    prefY.coerceIn(minY, maxY)
                }
                return IntOffset(adjustedX, adjustedY)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = LocalPaneVaultColors.current.contextMenuBg,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .widthIn(min = 256.dp, max = 304.dp)
                .heightIn(max = 460.dp)
                .testTag("win11_context_popup")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Compact Windows-11-style header + quick icon command strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FileThumbnail(node = node, sizeDp = 28)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (node.isDirectory) "Folder"
                            else "${FileClassifier.formatBytes(node.sizeBytes)} • ${node.extension.uppercase(Locale.ROOT).ifBlank { "FILE" }}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                // Quick icon action ribbon (Windows 11 Files top icon bar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onDismiss(); onCut() },
                        modifier = Modifier.testTag("ctx_cut_icon")
                    ) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = "Cut", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { onDismiss(); onCopy() },
                        modifier = Modifier.testTag("ctx_copy_icon")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                    }
                    if (clipboard != null && clipboard.nodes.isNotEmpty()) {
                        IconButton(
                            onClick = { onDismiss(); onPasteHere() },
                            modifier = Modifier.testTag("ctx_paste_icon")
                        ) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Paste",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDismiss(); onRename() },
                        modifier = Modifier.testTag("ctx_rename_icon")
                    ) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                    }
                    if (!node.isDirectory && !node.isVirtualArchiveEntry) {
                        IconButton(
                            onClick = { onDismiss(); onShare() },
                            modifier = Modifier.testTag("ctx_share_icon")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = { onDismiss(); onDelete() },
                        modifier = Modifier.testTag("ctx_delete_icon")
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Scrollable compact command list
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                ) {
                    CompactMenuRow(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        label = if (node.isDirectory) "Open Folder" else "Open",
                        onClick = { onDismiss(); onOpen() }
                    )

                    val isInBasket = remember(node.path) { SelectionBasketManager.contains(File(node.path)) }
                    CompactMenuRow(
                        icon = Icons.Rounded.ShoppingBasket,
                        label = if (isInBasket) "Remove from Basket" else "Collect in Basket",
                        tint = if (isInBasket) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        onClick = {
                            SelectionBasketManager.toggle(File(node.path))
                            onDismiss()
                        },
                        tag = "ctx_toggle_basket_btn"
                    )

                    if (!node.isDirectory) {
                        if (FileClassifier.isExtensionlessOrUnpopularExtension(node.name, node.extension)) {
                            CompactMenuRow(
                                icon = Icons.Rounded.Edit,
                                label = "View or Edit as Text",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = { onDismiss(); onViewAs(OpenAsMode.TEXT_CODE) },
                                tag = "ctx_view_edit_text_btn"
                            )
                        }
                        CompactMenuRow(
                            icon = Icons.Rounded.Visibility,
                            label = "View As",
                            trailingIcon = if (activeSubmenu == ContextSubmenu.VIEW_AS) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            highlighted = activeSubmenu == ContextSubmenu.VIEW_AS,
                            onClick = {
                                activeSubmenu = if (activeSubmenu == ContextSubmenu.VIEW_AS) ContextSubmenu.NONE else ContextSubmenu.VIEW_AS
                            },
                            tag = "ctx_view_as_btn"
                        )
                        AnimatedVisibility(visible = activeSubmenu == ContextSubmenu.VIEW_AS) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            ) {
                                CompactMenuRow(Icons.Rounded.Code, OpenAsMode.TEXT_CODE.label) {
                                    onDismiss(); onViewAs(OpenAsMode.TEXT_CODE)
                                }
                                if (operatingMode.allowsHexEditor()) {
                                    CompactMenuRow(Icons.Rounded.DataObject, OpenAsMode.HEX.label) {
                                        onDismiss(); onViewAs(OpenAsMode.HEX)
                                    }
                                }
                                if (operatingMode.allowsArchiveStudio()) {
                                    CompactMenuRow(Icons.Rounded.Archive, OpenAsMode.ARCHIVE.label) {
                                        onDismiss(); onViewAs(OpenAsMode.ARCHIVE)
                                    }
                                }
                                CompactMenuRow(Icons.Rounded.Image, OpenAsMode.IMAGE.label) {
                                    onDismiss(); onViewAs(OpenAsMode.IMAGE)
                                }
                                CompactMenuRow(Icons.Rounded.VideoFile, OpenAsMode.VIDEO.label) {
                                    onDismiss(); onViewAs(OpenAsMode.VIDEO)
                                }
                                CompactMenuRow(Icons.Rounded.AudioFile, OpenAsMode.AUDIO.label) {
                                    onDismiss(); onViewAs(OpenAsMode.AUDIO)
                                }
                                CompactMenuRow(Icons.Rounded.PictureAsPdf, OpenAsMode.PDF.label) {
                                    onDismiss(); onViewAs(OpenAsMode.PDF)
                                }
                                if (operatingMode.allowsAppManager()) {
                                    CompactMenuRow(Icons.Rounded.Android, OpenAsMode.APK_PACKAGE.label) {
                                        onDismiss(); onViewAs(OpenAsMode.APK_PACKAGE)
                                    }
                                }
                                CompactMenuRow(Icons.AutoMirrored.Rounded.OpenInNew, OpenAsMode.EXTERNAL.label) {
                                    onDismiss(); onViewAs(OpenAsMode.EXTERNAL)
                                }
                            }
                        }

                        if (operatingMode.allowsHexEditor()) {
                            CompactMenuRow(
                                icon = Icons.Rounded.DataObject,
                                label = "Edit in Hex Editor",
                                tint = MaterialTheme.colorScheme.tertiary,
                                onClick = { onDismiss(); onHexEdit() },
                                tag = "ctx_hex_edit_btn"
                            )
                        }
                    }

                    CompactMenuRow(
                        icon = Icons.Rounded.FileCopy,
                        label = "Copy → $oppPaneName",
                        onClick = { onDismiss(); onCopyToOpposite() }
                    )
                    CompactMenuRow(
                        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                        label = "Move → $oppPaneName",
                        onClick = { onDismiss(); onMoveToOpposite() }
                    )
                    CompactMenuRow(
                        icon = Icons.Rounded.CheckBox,
                        label = "Select / Multi-Select",
                        onClick = { onDismiss(); onToggleMultiSelect() },
                        tag = "ctx_select_btn"
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    // Create Here Submenu
                    CompactMenuRow(
                        icon = Icons.Rounded.Add,
                        label = "Create Here",
                        trailingIcon = if (activeSubmenu == ContextSubmenu.CREATE) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        highlighted = activeSubmenu == ContextSubmenu.CREATE,
                        onClick = {
                            activeSubmenu = if (activeSubmenu == ContextSubmenu.CREATE) ContextSubmenu.NONE else ContextSubmenu.CREATE
                        },
                        tag = "ctx_create_btn"
                    )
                    AnimatedVisibility(visible = activeSubmenu == ContextSubmenu.CREATE) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        ) {
                            CompactMenuRow(Icons.Rounded.CreateNewFolder, "New Folder") {
                                onDismiss(); onCreateFolderQuick()
                            }
                            CompactMenuRow(Icons.Rounded.NoteAdd, "New Text File") {
                                onDismiss(); onCreateFileQuick()
                            }
                            CompactMenuRow(Icons.Rounded.FolderZip, "New Archive / ISO…") {
                                onDismiss(); onCreateNewItem()
                            }
                        }
                    }

                    // Archive submenu / actions
                    val isArch = !node.isDirectory && (node.category == FileCategory.ARCHIVE || FileClassifier.isArchiveFileName(node.name))
                    if (operatingMode.allowsArchiveStudio() && (isArch || !node.isVirtualArchiveEntry)) {
                        CompactMenuRow(
                            icon = Icons.Rounded.FolderZip,
                            label = if (isArch) "Archive & ISO Options" else "Compress / Archive",
                            trailingIcon = if (activeSubmenu == ContextSubmenu.ARCHIVE) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            highlighted = activeSubmenu == ContextSubmenu.ARCHIVE,
                            onClick = {
                                activeSubmenu = if (activeSubmenu == ContextSubmenu.ARCHIVE) ContextSubmenu.NONE else ContextSubmenu.ARCHIVE
                            },
                            tag = "ctx_archive_chip"
                        )
                        AnimatedVisibility(visible = activeSubmenu == ContextSubmenu.ARCHIVE) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            ) {
                                if (!node.isVirtualArchiveEntry) {
                                    CompactMenuRow(Icons.Rounded.FolderZip, "Pack to ZIP / 7Z / TAR / ISO…") {
                                        onDismiss(); onCreateArchive()
                                    }
                                }
                                if (isArch && !node.isVirtualArchiveEntry) {
                                    CompactMenuRow(Icons.Rounded.Archive, "Browse as Folder") {
                                        onDismiss(); onBrowseArchiveAsFolder()
                                    }
                                    CompactMenuRow(Icons.Rounded.Build, "Verify / Repair / Convert…") {
                                        onDismiss(); onInspectArchive()
                                    }
                                    CompactMenuRow(Icons.Rounded.Unarchive, "Extract Here") {
                                        onDismiss(); onExtractHere()
                                    }
                                    CompactMenuRow(Icons.Rounded.Unarchive, "Extract → $oppPaneName") {
                                        onDismiss(); onExtractToOpposite()
                                    }
                                }
                            }
                        }
                    }

                    // Category-specific quick actions
                    val lowerExt = node.extension.lowercase(Locale.ROOT)
                    when {
                        node.category == FileCategory.APK || lowerExt == "dex" -> {
                            if (node.category == FileCategory.APK && operatingMode.allowsAppManager()) {
                                CompactMenuRow(Icons.Rounded.Android, "Inspect Package & Install") {
                                    onDismiss(); onInspectPackage()
                                }
                            }
                            if (node.category == FileCategory.APK && operatingMode.allowsApkSigner()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.Security,
                                    label = "Sign / Verify APK",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_apk_signer_btn"
                                ) {
                                    onDismiss(); onOpenApkSigner()
                                }
                            }
                            if (operatingMode.allowsDexSmali()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.DeveloperMode,
                                    label = "Decompile DEX / Smali",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_dex_smali_btn"
                                ) {
                                    onDismiss(); onOpenDexSmali()
                                }
                            }
                        }
                        lowerExt == "smali" -> {
                            if (operatingMode.allowsSmaliEditor()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.Code,
                                    label = "Open in Smali Editor",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_smali_editor_btn"
                                ) {
                                    onDismiss(); onOpenSmaliEditor()
                                }
                            }
                        }
                        lowerExt == "db" || lowerExt == "sqlite" || lowerExt == "sqlite3" -> {
                            if (operatingMode.allowsSqlite()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.Storage,
                                    label = "Browse & Edit SQLite",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_sqlite_browser_btn"
                                ) {
                                    onDismiss(); onOpenSqlite()
                                }
                            }
                        }
                        lowerExt == "log" || lowerExt == "txt" -> {
                            if (operatingMode.allowsLogcat()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.BugReport,
                                    label = "Analyze in Logcat Viewer",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_logcat_viewer_btn"
                                ) {
                                    onDismiss(); onOpenLogcat()
                                }
                            }
                        }
                        node.category == FileCategory.AUDIO -> {
                            CompactMenuRow(Icons.Rounded.Lyrics, "Edit & Sync Lyrics") {
                                onDismiss(); onEditLyrics()
                            }
                            CompactMenuRow(Icons.Rounded.Edit, "Edit ID3 Tags") {
                                onDismiss(); onEditTags()
                            }
                            CompactMenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to Playlist") {
                                onDismiss(); onAddToPlaylist()
                            }
                        }
                        node.category == FileCategory.VIDEO -> {
                            CompactMenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to Video Playlist") {
                                onDismiss(); onAddToPlaylist()
                            }
                            CompactMenuRow(Icons.Rounded.Edit, "Edit Video Metadata") {
                                onDismiss(); onEditTags()
                            }
                        }
                        node.category == FileCategory.IMAGE -> {
                            CompactMenuRow(Icons.Rounded.Edit, "Edit EXIF Metadata") {
                                onDismiss(); onEditTags()
                            }
                        }
                        node.isDirectory -> {
                            CompactMenuRow(Icons.Rounded.PlayArrow, "Play Audio in Folder") {
                                onDismiss(); onPlayFolderAudio()
                            }
                            if (operatingMode.allowsGit()) {
                                CompactMenuRow(
                                    icon = Icons.Rounded.AccountTree,
                                    label = "Open in Git Client",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    tag = "ctx_git_client_btn"
                                ) {
                                    onDismiss(); onOpenGitClient()
                                }
                            }
                        }
                    }

                    if (operatingMode.allowsWorkstationHub() && !node.isVirtualArchiveEntry) {
                        CompactMenuRow(
                            icon = Icons.Rounded.DeveloperMode,
                            label = "Open in Workstation Studio",
                            tag = "ctx_workstation_btn"
                        ) {
                            onDismiss(); onOpenWorkstation()
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    // Properties & Pane Tools
                    CompactMenuRow(
                        icon = Icons.Rounded.VerticalSplit,
                        label = "Info → $oppPaneName ($oppositeLabel)",
                        onClick = { onDismiss(); onInfoInOppositePane() },
                        tag = "ctx_info_opposite_btn"
                    )
                    CompactMenuRow(
                        icon = Icons.Rounded.Info,
                        label = if (rootActive) "Details, Hashes & CHMOD" else "Details & Hashes (CRC/MD5/SHA)",
                        onClick = { onDismiss(); onFullProperties() }
                    )
                    if (operatingMode.allowsDiskMap() || operatingMode.allowsAdvancedSearch() || operatingMode.allowsDuplicateFinder()) {
                        CompactMenuRow(
                            icon = Icons.Rounded.Build,
                            label = "Pane Tools",
                            trailingIcon = if (activeSubmenu == ContextSubmenu.PANE_TOOLS) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            highlighted = activeSubmenu == ContextSubmenu.PANE_TOOLS,
                            onClick = {
                                activeSubmenu = if (activeSubmenu == ContextSubmenu.PANE_TOOLS) ContextSubmenu.NONE else ContextSubmenu.PANE_TOOLS
                            },
                            tag = "ctx_pane_tools_btn"
                        )
                        AnimatedVisibility(visible = activeSubmenu == ContextSubmenu.PANE_TOOLS) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            ) {
                                if (operatingMode.allowsDiskMap()) {
                                    CompactMenuRow(Icons.Rounded.PieChart, "Disk Map Space Analyzer") {
                                        onDismiss(); onOpenDiskMap()
                                    }
                                }
                                if (operatingMode.allowsAdvancedSearch()) {
                                    CompactMenuRow(Icons.Rounded.ManageSearch, "Advanced Search…") {
                                        onDismiss(); onOpenAdvancedSearch()
                                    }
                                }
                                if (operatingMode.allowsDuplicateFinder()) {
                                    CompactMenuRow(Icons.Rounded.FilterNone, "Duplicate Finder & Fixer") {
                                        onDismiss(); onOpenDuplicateFinder()
                                    }
                                }
                            }
                        }
                    }

                    if (!node.isDirectory && !node.isVirtualArchiveEntry) {
                        CompactMenuRow(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = "Open With External App",
                            onClick = { onDismiss(); onOpenWith() }
                        )
                    }
                    if (rootActive && !node.isVirtualArchiveEntry) {
                        CompactMenuRow(
                            icon = Icons.Rounded.Security,
                            label = "Root Permissions (CHMOD)",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { onDismiss(); onFullProperties() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    trailingIcon: ImageVector? = null,
    highlighted: Boolean = false,
    tag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
