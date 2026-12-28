package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppPreferences
import com.example.data.PaneVaultMode
import com.example.ui.theme.LocalPaneVaultColors

enum class AppHubCategory(val label: String) {
    ALL("All"),
    CORE("PaneVault Apps"),
    POWER("Power Tools"),
    WORKSTATION("Workstation"),
    SYSTEM("System")
}

data class AppHubItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: AppHubCategory,
    val icon: ImageVector,
    val accent: Color,
    val badge: String? = null,
    val onClick: () -> Unit
)

data class AppHubCallbacks(
    val onOpenLocation: (String) -> Unit,
    val onOpenMusic: () -> Unit,
    val onOpenVideo: () -> Unit,
    val onOpenMediaFolder: () -> Unit,
    val onOpenDocumentsFolder: () -> Unit,
    val onOpenTextEditor: () -> Unit,
    val onOpenThemeStudio: () -> Unit,
    val onOpenRecycleBin: () -> Unit,
    val onOpenBasket: () -> Unit,
    val onOpenAppManager: () -> Unit,
    val onOpenArchiveStudio: () -> Unit,
    val onOpenPaneCompare: () -> Unit,
    val onOpenBatchRename: () -> Unit,
    val onOpenRemote: () -> Unit,
    val onOpenDiskMap: () -> Unit,
    val onOpenAdvancedSearch: () -> Unit,
    val onOpenDuplicateFinder: () -> Unit,
    val onOpenOperationCenter: () -> Unit,
    val onOpenAddons: () -> Unit,
    val onOpenWorkstationHub: (WorkstationStudioTab) -> Unit,
    val onOpenGit: () -> Unit,
    val onOpenDexSmali: () -> Unit,
    val onOpenApkSigner: () -> Unit,
    val onOpenSmaliEditor: () -> Unit,
    val onOpenSqlite: () -> Unit,
    val onOpenLogcat: () -> Unit,
    val onOpenHexEditor: () -> Unit,
    val onOpenValhallaHall: () -> Unit = {},
    val onOpenSpFlashTool: () -> Unit = {},
    val onOpenImager: () -> Unit = {},
    val onOpenCommandPalette: () -> Unit,
    val onOpenModeSelector: () -> Unit,
    val onOpenShortcuts: () -> Unit,
    val onOpenSettings: () -> Unit
)

@Composable
fun PaneVaultAppsSheet(
    preferences: AppPreferences,
    operatingMode: PaneVaultMode,
    rootGranted: Boolean,
    musicCount: Int,
    videoCount: Int,
    recycleBinCount: Int,
    basketCount: Int,
    callbacks: AppHubCallbacks,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AppHubCategory.ALL) }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val ext = LocalPaneVaultColors.current

    val allApps = remember(
        preferences,
        operatingMode,
        musicCount,
        videoCount,
        recycleBinCount,
        basketCount,
        primary,
        secondary,
        tertiary,
        errorColor,
        ext
    ) {
        buildList {
            // PaneVault Core & Media Apps
            if (preferences.featureMusicLibraryEnabled) {
                add(
                    AppHubItem(
                        id = "app_music",
                        title = "Music Player",
                        subtitle = "Gapless, ReplayGain 400x & DSPs",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.LibraryMusic,
                        accent = ext.musicPlayerAccent,
                        badge = if (musicCount > 0) "$musicCount" else null,
                        onClick = callbacks.onOpenMusic
                    )
                )
            }
            if (preferences.featureVideoLibraryEnabled) {
                add(
                    AppHubItem(
                        id = "app_video",
                        title = "Video Player",
                        subtitle = "HDR, frame step, subs & decoders",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.VideoLibrary,
                        accent = ext.videoControlsAccent,
                        badge = if (videoCount > 0) "$videoCount" else null,
                        onClick = callbacks.onOpenVideo
                    )
                )
            }
            if (preferences.featureImageGalleryEnabled) {
                add(
                    AppHubItem(
                        id = "app_gallery",
                        title = "Image Gallery",
                        subtitle = "Browse photos in Media Files",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.PhotoLibrary,
                        accent = primary,
                        onClick = callbacks.onOpenMediaFolder
                    )
                )
            }
            if (preferences.featurePdfViewerEnabled) {
                add(
                    AppHubItem(
                        id = "app_pdf",
                        title = "PDF & Docs",
                        subtitle = "Open Documents & PDF viewer",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.PictureAsPdf,
                        accent = secondary,
                        onClick = callbacks.onOpenDocumentsFolder
                    )
                )
            }
            if (preferences.featureTextEditorEnabled && operatingMode.allowsCodeIde()) {
                add(
                    AppHubItem(
                        id = "app_editor",
                        title = "Code & Text IDE",
                        subtitle = "Text IDE (26 langs) & Hex Editor",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.EditNote,
                        accent = primary,
                        onClick = callbacks.onOpenTextEditor
                    )
                )
            }
            if (preferences.featureThemeStudioEnabled) {
                add(
                    AppHubItem(
                        id = "app_themes",
                        title = "Theme Studio",
                        subtitle = "Themes, wallpapers & custom fonts",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.Palette,
                        accent = tertiary,
                        onClick = callbacks.onOpenThemeStudio
                    )
                )
            }
            if (preferences.featureRecycleBinEnabled) {
                add(
                    AppHubItem(
                        id = "app_recycle",
                        title = "Recycle Bin",
                        subtitle = "Restore or purge deleted files",
                        category = AppHubCategory.CORE,
                        icon = Icons.Rounded.DeleteOutline,
                        accent = errorColor,
                        badge = if (recycleBinCount > 0) "$recycleBinCount" else null,
                        onClick = callbacks.onOpenRecycleBin
                    )
                )
            }
            add(
                AppHubItem(
                    id = "app_basket",
                    title = "Selection Basket",
                    subtitle = "Collect & batch-process files",
                    category = AppHubCategory.CORE,
                    icon = Icons.Rounded.ShoppingBasket,
                    accent = secondary,
                    badge = if (basketCount > 0) "$basketCount" else null,
                    onClick = callbacks.onOpenBasket
                )
            )

            // Power-User & Storage Tools
            if (operatingMode.allowsAppManager() && preferences.featureAppManagerEnabled) {
                add(
                    AppHubItem(
                        id = "tool_apps",
                        title = "App Manager",
                        subtitle = "Installed apps, APK export & info",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.Android,
                        accent = primary,
                        onClick = callbacks.onOpenAppManager
                    )
                )
            }
            if (operatingMode.allowsArchiveStudio() && preferences.featureArchiveStudioEnabled) {
                add(
                    AppHubItem(
                        id = "tool_archive",
                        title = "Archive Studio",
                        subtitle = "Pack ZIP / 7Z / TAR / ISO & verify",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.FolderZip,
                        accent = secondary,
                        onClick = callbacks.onOpenArchiveStudio
                    )
                )
            }
            if (operatingMode.allowsFolderCompare()) {
                add(
                    AppHubItem(
                        id = "tool_compare",
                        title = "Folder Compare",
                        subtitle = "Compare Pane A vs Pane B diffs",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.CompareArrows,
                        accent = tertiary,
                        onClick = callbacks.onOpenPaneCompare
                    )
                )
            }
            if (operatingMode.allowsBatchRename()) {
                add(
                    AppHubItem(
                        id = "tool_rename",
                        title = "Batch Rename",
                        subtitle = "Regex, numbering & preview",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.DriveFileRenameOutline,
                        accent = primary,
                        onClick = callbacks.onOpenBatchRename
                    )
                )
            }
            if (operatingMode.allowsRemoteDrives() && preferences.featureRemoteStorageEnabled) {
                add(
                    AppHubItem(
                        id = "tool_remote",
                        title = "Remote Drives",
                        subtitle = "Google Drive, OneDrive, Dropbox, Nextcloud, WebDAV & FTP",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.Cloud,
                        accent = secondary,
                        onClick = callbacks.onOpenRemote
                    )
                )
            }
            if (operatingMode.allowsDiskMap() && preferences.featureDiskMapEnabled) {
                add(
                    AppHubItem(
                        id = "tool_diskmap",
                        title = "Disk Map",
                        subtitle = "Visual storage space analyzer",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.PieChart,
                        accent = tertiary,
                        onClick = callbacks.onOpenDiskMap
                    )
                )
            }
            if (operatingMode.allowsAdvancedSearch() && preferences.featureAdvancedSearchEnabled) {
                add(
                    AppHubItem(
                        id = "tool_search",
                        title = "Advanced Search",
                        subtitle = "Filter by size, date, ext & regex",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.ManageSearch,
                        accent = primary,
                        onClick = callbacks.onOpenAdvancedSearch
                    )
                )
            }
            if (operatingMode.allowsDuplicateFinder() && preferences.featureDuplicateFinderEnabled) {
                add(
                    AppHubItem(
                        id = "tool_dupes",
                        title = "Duplicate Finder",
                        subtitle = "Hash-based duplicate cleanup",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.FilterNone,
                        accent = secondary,
                        onClick = callbacks.onOpenDuplicateFinder
                    )
                )
            }
            if (operatingMode.allowsOperationCenter() && preferences.featureOperationQueueEnabled) {
                add(
                    AppHubItem(
                        id = "tool_ops",
                        title = "Operation Center",
                        subtitle = "Active transfers, queue & logs",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.History,
                        accent = primary,
                        onClick = callbacks.onOpenOperationCenter
                    )
                )
            }
            if (operatingMode.allowsAddons() && preferences.featureAddonsEnabled) {
                add(
                    AppHubItem(
                        id = "tool_addons",
                        title = "Add-ons & DSPs",
                        subtitle = "Extensions & premium audio packs",
                        category = AppHubCategory.POWER,
                        icon = Icons.Rounded.Extension,
                        accent = tertiary,
                        onClick = callbacks.onOpenAddons
                    )
                )
            }

            // Developer Workstation Apps
            if (operatingMode.allowsWorkstationHub()) {
                add(
                    AppHubItem(
                        id = "ws_hub",
                        title = "Workstation Hub",
                        subtitle = "All engineering tools in one suite",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.DeveloperMode,
                        accent = primary,
                        onClick = { callbacks.onOpenWorkstationHub(WorkstationStudioTab.GIT) }
                    )
                )
            }
            if (operatingMode.allowsGit()) {
                add(
                    AppHubItem(
                        id = "ws_git",
                        title = "Git Client",
                        subtitle = "Branches, commits, diff & sync",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.AccountTree,
                        accent = secondary,
                        onClick = callbacks.onOpenGit
                    )
                )
            }
            if (operatingMode.allowsDexSmali()) {
                add(
                    AppHubItem(
                        id = "ws_dex",
                        title = "DEX / Smali Studio",
                        subtitle = "Decompile & rebuild APK / DEX",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Android,
                        accent = tertiary,
                        onClick = callbacks.onOpenDexSmali
                    )
                )
            }
            if (operatingMode.allowsApkSigner()) {
                add(
                    AppHubItem(
                        id = "ws_signer",
                        title = "APK Signer",
                        subtitle = "Sign v1/v2/v3, keys & verify",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Security,
                        accent = primary,
                        onClick = callbacks.onOpenApkSigner
                    )
                )
            }
            if (operatingMode.allowsSmaliEditor()) {
                add(
                    AppHubItem(
                        id = "ws_smali",
                        title = "Smali Editor",
                        subtitle = "Syntax check, outline & opcodes",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Code,
                        accent = secondary,
                        onClick = callbacks.onOpenSmaliEditor
                    )
                )
            }
            if (operatingMode.allowsSqlite()) {
                add(
                    AppHubItem(
                        id = "ws_sqlite",
                        title = "SQLite Browser",
                        subtitle = "Inspect tables, edit & run SQL",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Storage,
                        accent = tertiary,
                        onClick = callbacks.onOpenSqlite
                    )
                )
            }
            if (operatingMode.allowsLogcat()) {
                add(
                    AppHubItem(
                        id = "ws_logcat",
                        title = "Logcat Analyzer",
                        subtitle = "Live logs, errors & issue finder",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.BugReport,
                        accent = errorColor,
                        onClick = callbacks.onOpenLogcat
                    )
                )
            }
            if (operatingMode.allowsHexEditor() && preferences.featureHexEditorEnabled) {
                add(
                    AppHubItem(
                        id = "ws_hex",
                        title = "Hex & Firmware",
                        subtitle = "8/16/32-bit hex, GPT & hashes",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.DataObject,
                        accent = primary,
                        onClick = callbacks.onOpenHexEditor
                    )
                )
            }
            if (operatingMode.allowsValhallaHall()) {
                add(
                    AppHubItem(
                        id = "ws_valhalla",
                        title = "Valhalla Hall",
                        subtitle = "Samsung Odin3 USB OTG flasher",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Usb,
                        accent = Color(0xFF0284C7),
                        badge = "OTG",
                        onClick = callbacks.onOpenValhallaHall
                    )
                )
            }
            if (operatingMode.allowsSpFlashTool()) {
                add(
                    AppHubItem(
                        id = "ws_sp_flash",
                        title = "SP Flash Tool",
                        subtitle = "MediaTek BROM / Preloader OTG flasher",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Memory,
                        accent = Color(0xFF0D9488),
                        badge = "MTK",
                        onClick = callbacks.onOpenSpFlashTool
                    )
                )
            }
            if (operatingMode.allowsImager()) {
                add(
                    AppHubItem(
                        id = "ws_imager",
                        title = "Imager",
                        subtitle = "Windows/Linux USB creator, repair & recovery",
                        category = AppHubCategory.WORKSTATION,
                        icon = Icons.Rounded.Usb,
                        accent = Color(0xFF2563EB),
                        badge = "OS",
                        onClick = callbacks.onOpenImager
                    )
                )
            }

            // System & Preferences
            if (operatingMode.allowsCommandPalette() && preferences.featureCommandPaletteEnabled) {
                add(
                    AppHubItem(
                        id = "sys_cmd",
                        title = "Command Palette",
                        subtitle = "Ctrl+Shift+P quick launcher",
                        category = AppHubCategory.SYSTEM,
                        icon = Icons.Rounded.Terminal,
                        accent = primary,
                        onClick = callbacks.onOpenCommandPalette
                    )
                )
            }
            add(
                AppHubItem(
                    id = "sys_mode",
                    title = "Operating Mode",
                    subtitle = "Everyday, Power-User, Workstation",
                    category = AppHubCategory.SYSTEM,
                    icon = Icons.Rounded.Tune,
                    accent = tertiary,
                    badge = operatingMode.label.substringBefore(" "),
                    onClick = callbacks.onOpenModeSelector
                )
            )
            if (operatingMode.allowsShortcuts() && preferences.featureDesktopShortcutsEnabled) {
                add(
                    AppHubItem(
                        id = "sys_keys",
                        title = "Keyboard Shortcuts",
                        subtitle = "F1 desktop keybindings reference",
                        category = AppHubCategory.SYSTEM,
                        icon = Icons.Rounded.Keyboard,
                        accent = secondary,
                        onClick = callbacks.onOpenShortcuts
                    )
                )
            }
            add(
                AppHubItem(
                    id = "sys_settings",
                    title = "Settings & Modules",
                    subtitle = "Feature switches, root & layout",
                    category = AppHubCategory.SYSTEM,
                    icon = Icons.Rounded.Settings,
                    accent = primary,
                    onClick = callbacks.onOpenSettings
                )
            )
        }
    }

    val filtered = remember(allApps, query, selectedCategory) {
        val q = query.trim().lowercase()
        allApps.filter { item ->
            val catOk = selectedCategory == AppHubCategory.ALL || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.category.label.lowercase().contains(q)
            catOk && qOk
        }
    }

    val grouped = remember(filtered) {
        AppHubCategory.entries
            .filter { it != AppHubCategory.ALL }
            .mapNotNull { cat ->
                val items = filtered.filter { it.category == cat }
                if (items.isEmpty()) null else cat to items
            }
    }

    val availableCategories = remember(allApps) {
        AppHubCategory.entries.filter { cat ->
            cat == AppHubCategory.ALL || allApps.any { it.category == cat }
        }
    }
    if (selectedCategory !in availableCategories) {
        selectedCategory = AppHubCategory.ALL
    }

    val quickLocations = remember(rootGranted, operatingMode) {
        buildList {
            add(Triple("internal_shared", "Internal", Icons.Rounded.PhoneAndroid))
            add(Triple("app_docs", "Documents", Icons.Rounded.Description))
            add(Triple("app_media", "Media", Icons.Rounded.PhotoLibrary))
            add(Triple("app_archives", "Archives", Icons.Rounded.FolderZip))
            add(Triple("dpf_root", "DPF", Icons.Rounded.Dashboard))
            if (rootGranted && operatingMode.allowsRootExplorer()) {
                add(Triple("system_root", "System /", Icons.Rounded.Security))
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("panevault_apps_hub")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("apps_hub_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PaneVault Apps & Workstation",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${allApps.size} organized apps & engineering tools",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = {
                        onDismiss()
                        callbacks.onOpenModeSelector()
                    },
                    label = {
                        Text(
                            text = operatingMode.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() },
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("apps_hub_mode_chip")
                )
            }

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps, tools, or workstation…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("apps_hub_search_input")
            )

            Spacer(Modifier.height(10.dp))

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label, maxLines = 1) },
                        modifier = Modifier.testTag("apps_hub_cat_${cat.name.lowercase()}")
                    )
                }
            }

            // Content
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Quick Sanitized Locations Strip
                if (query.isBlank() && selectedCategory == AppHubCategory.ALL) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "WORKSPACE LOCATIONS",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickLocations.forEach { (id, label, icon) ->
                                    val isRoot = id == "system_root"
                                    val tint = if (isRoot) ext.rootAccent else MaterialTheme.colorScheme.primary
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = tint.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                onDismiss()
                                                callbacks.onOpenLocation(id)
                                            }
                                            .testTag("apps_hub_loc_$id")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (grouped.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No matching apps or tools",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (query.isNotEmpty() || selectedCategory != AppHubCategory.ALL) {
                                OutlinedButton(
                                    onClick = {
                                        query = ""
                                        selectedCategory = AppHubCategory.ALL
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    }
                } else {
                    grouped.forEach { (category, items) ->
                        item(key = category.name) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = category.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${items.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // 2-column clean responsive card grid
                                val rows = items.chunked(2)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { app ->
                                                AppHubCard(
                                                    item = app,
                                                    onClick = {
                                                        onDismiss()
                                                        app.onClick()
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (rowItems.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHubCard(
    item: AppHubItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("apps_hub_item_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(item.accent.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = item.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                item.badge?.let { badgeText ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = item.accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = item.accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
