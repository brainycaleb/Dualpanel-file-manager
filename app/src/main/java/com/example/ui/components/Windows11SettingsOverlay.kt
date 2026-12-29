package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.AppPreferences
import com.example.data.FileClassifier
import com.example.data.LayoutMode
import com.example.data.PlayStoreHelper
import com.example.data.RootAvailability
import com.example.data.RootStatus
import com.example.data.StorageLocation
import com.example.data.ThemeMode
import com.example.ui.theme.LocalPaneVaultStyle
import kotlin.math.roundToInt

private enum class Win11SettingsCategory(val label: String, val icon: ImageVector) {
    FEATURES("Features", Icons.Rounded.Tune),
    SYSTEM("System", Icons.Rounded.Build),
    DISPLAY("Display & Scale", Icons.Rounded.DisplaySettings),
    PERSONALIZATION("Personalization", Icons.Rounded.Palette),
    WORKSPACE("Workspace UI", Icons.Rounded.DashboardCustomize),
    MEDIA("Sound & Video", Icons.Rounded.MusicNote),
    STORAGE("Storage", Icons.Rounded.Storage),
    APPS("Apps & Packages", Icons.Rounded.Android),
    SECURITY("Privacy & Root", Icons.Rounded.Security),
    ABOUT("About", Icons.Rounded.Info)
}

@Composable
fun Windows11SettingsOverlay(
    preferences: AppPreferences,
    rootStatus: RootStatus,
    allFilesAccessGranted: Boolean,
    storageLocations: List<StorageLocation>,
    addonCount: Int,
    customThemeCount: Int,
    activeThemeName: String,
    installedAppsCount: Int,
    onSetTheme: (ThemeMode) -> Unit,
    onSetUiFontScale: (Float) -> Unit,
    onSetFileListFontScale: (Float) -> Unit,
    onSetLayout: (LayoutMode) -> Unit,
    onToggleHideBottomBar: (Boolean) -> Unit,
    onToggleShowTopQuickActions: (Boolean) -> Unit,
    onToggleShowMiniPlayerBar: (Boolean) -> Unit,
    onToggleShowPaneFooter: (Boolean) -> Unit,
    onToggleShowPathBar: (Boolean) -> Unit,
    onToggleShowFuturisticHud: (Boolean) -> Unit,
    onToggleKeepVideoScreenOn: (Boolean) -> Unit,
    onToggleAutoBackgroundMediaScan: (Boolean) -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onToggleConfirmDelete: (Boolean) -> Unit,
    onToggleRoot: (Boolean) -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenAddons: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onOpenVideoLibrary: () -> Unit,
    onOpenAppManager: () -> Unit,
    onOpenDefaultApps: () -> Unit,
    onOpenSystemDisplaySettings: () -> Unit,
    onOpenSystemSoundSettings: () -> Unit,
    onOpenSystemStorageSettings: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onMountAndroidDataSaf: () -> Unit,
    onToggleShowVideoLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowMusicLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowValhallaLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowSpFlashLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowImagerLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowSimulationTestKits: (Boolean) -> Unit = {},
    onSetPromptAdminFullName: (String) -> Unit = {},
    onSetDefaultVideoPlayer: () -> Unit = {},
    onSetDefaultMusicPlayer: () -> Unit = {},
    onSetFeatureEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSetAllFeaturesEnabled: (Boolean) -> Unit = {},
    onApplyCoreOnlyFeatures: () -> Unit = {},
    onSetEqEnabled: (Boolean) -> Unit = {},
    onOpenIntroTour: () -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var category by remember { mutableStateOf(Win11SettingsCategory.FEATURES) }
    var globalQuery by remember { mutableStateOf("") }
    val mono = LocalPaneVaultStyle.current.monoFontFamily

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Windows 11-inspired Header + Live Cross-Category Search
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("win11_settings_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "System, Display Scaling, Personalization & Workspace Controls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedTextField(
                    value = globalQuery,
                    onValueChange = { globalQuery = it },
                    placeholder = { Text("Search all settings, toggles, themes, storage…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (globalQuery.isNotEmpty()) {
                            IconButton(onClick = { globalQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear settings search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 10.dp)
                        .testTag("win11_settings_search_input")
                )
            }
        }

        val trimmedQuery = globalQuery.trim()
        if (trimmedQuery.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlobalSettingsSearchResults(
                    query = trimmedQuery,
                    preferences = preferences,
                    rootStatus = rootStatus,
                    allFilesAccessGranted = allFilesAccessGranted,
                    onJumpToCategory = { target ->
                        category = target
                        globalQuery = ""
                    },
                    onToggleHidden = onToggleHidden,
                    onToggleConfirmDelete = onToggleConfirmDelete,
                    onToggleHideBottomBar = onToggleHideBottomBar,
                    onToggleShowFuturisticHud = onToggleShowFuturisticHud,
                    onToggleShowTopQuickActions = onToggleShowTopQuickActions,
                    onToggleShowPathBar = onToggleShowPathBar,
                    onToggleShowPaneFooter = onToggleShowPaneFooter,
                    onToggleShowMiniPlayerBar = onToggleShowMiniPlayerBar,
                    onToggleKeepVideoScreenOn = onToggleKeepVideoScreenOn,
                    onToggleAutoBackgroundMediaScan = onToggleAutoBackgroundMediaScan,
                    onToggleRoot = onToggleRoot,
                    onToggleShowValhallaLauncherShortcut = onToggleShowValhallaLauncherShortcut,
                    onToggleShowSpFlashLauncherShortcut = onToggleShowSpFlashLauncherShortcut,
                    onToggleShowImagerLauncherShortcut = onToggleShowImagerLauncherShortcut,
                    onToggleShowSimulationTestKits = onToggleShowSimulationTestKits,
                    onSetFeatureEnabled = onSetFeatureEnabled,
                    onSetEqEnabled = onSetEqEnabled,
                    onClearSearch = { globalQuery = "" }
                )
            }
            return@Column
        }

        // Category Rail / Scrollable Navigation Pills (adapts to side-by-side pane on unfolded foldables & tablets)
        val foldPosture = LocalFoldPosture.current
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val useTwoPaneSettings = maxWidth >= 600.dp || foldPosture.isBook
            if (useTwoPaneSettings) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(210.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Win11SettingsCategory.entries.forEach { item ->
                            val selected = category == item
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { category = item }
                                    .testTag("win11_cat_${item.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        item.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        item.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(if (foldPosture.isBook) foldPosture.hingeGapDp else 1.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsDetailContent(
                            category = category,
                            preferences = preferences,
                            rootStatus = rootStatus,
                            allFilesAccessGranted = allFilesAccessGranted,
                            storageLocations = storageLocations,
                            addonCount = addonCount,
                            customThemeCount = customThemeCount,
                            activeThemeName = activeThemeName,
                            installedAppsCount = installedAppsCount,
                            mono = mono,
                            onSetTheme = onSetTheme,
                            onSetUiFontScale = onSetUiFontScale,
                            onSetFileListFontScale = onSetFileListFontScale,
                            onSetLayout = onSetLayout,
                            onToggleHideBottomBar = onToggleHideBottomBar,
                            onToggleShowTopQuickActions = onToggleShowTopQuickActions,
                            onToggleShowMiniPlayerBar = onToggleShowMiniPlayerBar,
                            onToggleShowPaneFooter = onToggleShowPaneFooter,
                            onToggleShowPathBar = onToggleShowPathBar,
                            onToggleShowFuturisticHud = onToggleShowFuturisticHud,
                            onToggleKeepVideoScreenOn = onToggleKeepVideoScreenOn,
                            onToggleAutoBackgroundMediaScan = onToggleAutoBackgroundMediaScan,
                            onToggleHidden = onToggleHidden,
                            onToggleConfirmDelete = onToggleConfirmDelete,
                            onToggleRoot = onToggleRoot,
                            onOpenThemeStudio = onOpenThemeStudio,
                            onOpenAddons = onOpenAddons,
                            onOpenMusicLibrary = onOpenMusicLibrary,
                            onOpenVideoLibrary = onOpenVideoLibrary,
                            onOpenAppManager = onOpenAppManager,
                            onOpenDefaultApps = onOpenDefaultApps,
                            onOpenSystemDisplaySettings = onOpenSystemDisplaySettings,
                            onOpenSystemSoundSettings = onOpenSystemSoundSettings,
                            onOpenSystemStorageSettings = onOpenSystemStorageSettings,
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onMountAndroidDataSaf = onMountAndroidDataSaf,
                            onToggleShowVideoLauncherShortcut = onToggleShowVideoLauncherShortcut,
                            onToggleShowMusicLauncherShortcut = onToggleShowMusicLauncherShortcut,
                            onToggleShowValhallaLauncherShortcut = onToggleShowValhallaLauncherShortcut,
                            onToggleShowSpFlashLauncherShortcut = onToggleShowSpFlashLauncherShortcut,
                            onToggleShowImagerLauncherShortcut = onToggleShowImagerLauncherShortcut,
                            onToggleShowSimulationTestKits = onToggleShowSimulationTestKits,
                            onSetPromptAdminFullName = onSetPromptAdminFullName,
                            onSetDefaultVideoPlayer = onSetDefaultVideoPlayer,
                            onSetDefaultMusicPlayer = onSetDefaultMusicPlayer,
                            onSetFeatureEnabled = onSetFeatureEnabled,
                            onSetAllFeaturesEnabled = onSetAllFeaturesEnabled,
                            onApplyCoreOnlyFeatures = onApplyCoreOnlyFeatures,
                            onSetEqEnabled = onSetEqEnabled,
                            onOpenIntroTour = onOpenIntroTour
                        )
                    }
                }
            } else {
                val isNarrowSettings = maxWidth < 360.dp
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = if (isNarrowSettings) 8.dp else 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isNarrowSettings) 6.dp else 8.dp)
                    ) {
                        Win11SettingsCategory.entries.forEach { item ->
                            FilterChip(
                                selected = category == item,
                                onClick = { category = item },
                                leadingIcon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("win11_cat_${item.name.lowercase()}")
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = if (isNarrowSettings) 10.dp else 16.dp, vertical = if (isNarrowSettings) 10.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isNarrowSettings) 10.dp else 12.dp)
                    ) {
                        SettingsDetailContent(
                            category = category,
                            preferences = preferences,
                            rootStatus = rootStatus,
                            allFilesAccessGranted = allFilesAccessGranted,
                            storageLocations = storageLocations,
                            addonCount = addonCount,
                            customThemeCount = customThemeCount,
                            activeThemeName = activeThemeName,
                            installedAppsCount = installedAppsCount,
                            mono = mono,
                            onSetTheme = onSetTheme,
                            onSetUiFontScale = onSetUiFontScale,
                            onSetFileListFontScale = onSetFileListFontScale,
                            onSetLayout = onSetLayout,
                            onToggleHideBottomBar = onToggleHideBottomBar,
                            onToggleShowTopQuickActions = onToggleShowTopQuickActions,
                            onToggleShowMiniPlayerBar = onToggleShowMiniPlayerBar,
                            onToggleShowPaneFooter = onToggleShowPaneFooter,
                            onToggleShowPathBar = onToggleShowPathBar,
                            onToggleShowFuturisticHud = onToggleShowFuturisticHud,
                            onToggleKeepVideoScreenOn = onToggleKeepVideoScreenOn,
                            onToggleAutoBackgroundMediaScan = onToggleAutoBackgroundMediaScan,
                            onToggleHidden = onToggleHidden,
                            onToggleConfirmDelete = onToggleConfirmDelete,
                            onToggleRoot = onToggleRoot,
                            onOpenThemeStudio = onOpenThemeStudio,
                            onOpenAddons = onOpenAddons,
                            onOpenMusicLibrary = onOpenMusicLibrary,
                            onOpenVideoLibrary = onOpenVideoLibrary,
                            onOpenAppManager = onOpenAppManager,
                            onOpenDefaultApps = onOpenDefaultApps,
                            onOpenSystemDisplaySettings = onOpenSystemDisplaySettings,
                            onOpenSystemSoundSettings = onOpenSystemSoundSettings,
                            onOpenSystemStorageSettings = onOpenSystemStorageSettings,
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            onMountAndroidDataSaf = onMountAndroidDataSaf,
                            onToggleShowVideoLauncherShortcut = onToggleShowVideoLauncherShortcut,
                            onToggleShowMusicLauncherShortcut = onToggleShowMusicLauncherShortcut,
                            onToggleShowValhallaLauncherShortcut = onToggleShowValhallaLauncherShortcut,
                            onToggleShowSpFlashLauncherShortcut = onToggleShowSpFlashLauncherShortcut,
                            onToggleShowImagerLauncherShortcut = onToggleShowImagerLauncherShortcut,
                            onToggleShowSimulationTestKits = onToggleShowSimulationTestKits,
                            onSetPromptAdminFullName = onSetPromptAdminFullName,
                            onSetDefaultVideoPlayer = onSetDefaultVideoPlayer,
                            onSetDefaultMusicPlayer = onSetDefaultMusicPlayer,
                            onSetFeatureEnabled = onSetFeatureEnabled,
                            onSetAllFeaturesEnabled = onSetAllFeaturesEnabled,
                            onApplyCoreOnlyFeatures = onApplyCoreOnlyFeatures,
                            onSetEqEnabled = onSetEqEnabled,
                            onOpenIntroTour = onOpenIntroTour
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDetailContent(
    category: Win11SettingsCategory,
    preferences: AppPreferences,
    rootStatus: RootStatus,
    allFilesAccessGranted: Boolean,
    storageLocations: List<StorageLocation>,
    addonCount: Int,
    customThemeCount: Int,
    activeThemeName: String,
    installedAppsCount: Int,
    mono: androidx.compose.ui.text.font.FontFamily,
    onSetTheme: (ThemeMode) -> Unit,
    onSetUiFontScale: (Float) -> Unit,
    onSetFileListFontScale: (Float) -> Unit,
    onSetLayout: (LayoutMode) -> Unit,
    onToggleHideBottomBar: (Boolean) -> Unit,
    onToggleShowTopQuickActions: (Boolean) -> Unit,
    onToggleShowMiniPlayerBar: (Boolean) -> Unit,
    onToggleShowPaneFooter: (Boolean) -> Unit,
    onToggleShowPathBar: (Boolean) -> Unit,
    onToggleShowFuturisticHud: (Boolean) -> Unit,
    onToggleKeepVideoScreenOn: (Boolean) -> Unit,
    onToggleAutoBackgroundMediaScan: (Boolean) -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onToggleConfirmDelete: (Boolean) -> Unit,
    onToggleRoot: (Boolean) -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenAddons: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onOpenVideoLibrary: () -> Unit,
    onOpenAppManager: () -> Unit,
    onOpenDefaultApps: () -> Unit,
    onOpenSystemDisplaySettings: () -> Unit,
    onOpenSystemSoundSettings: () -> Unit,
    onOpenSystemStorageSettings: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onMountAndroidDataSaf: () -> Unit,
    onToggleShowVideoLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowMusicLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowValhallaLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowSpFlashLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowImagerLauncherShortcut: (Boolean) -> Unit = {},
    onToggleShowSimulationTestKits: (Boolean) -> Unit = {},
    onSetPromptAdminFullName: (String) -> Unit = {},
    onSetDefaultVideoPlayer: () -> Unit = {},
    onSetDefaultMusicPlayer: () -> Unit = {},
    onSetFeatureEnabled: (String, Boolean) -> Unit,
    onSetAllFeaturesEnabled: (Boolean) -> Unit,
    onApplyCoreOnlyFeatures: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onOpenIntroTour: () -> Unit = {}
) {
            when (category) {
                Win11SettingsCategory.FEATURES -> {
                    FeatureTogglesContent(
                        preferences = preferences,
                        onSetFeatureEnabled = onSetFeatureEnabled,
                        onSetAllFeaturesEnabled = onSetAllFeaturesEnabled,
                        onApplyCoreOnly = onApplyCoreOnlyFeatures,
                        onSetEqEnabled = onSetEqEnabled
                    )
                }
                Win11SettingsCategory.SYSTEM -> {
                    SettingsSectionCard(title = "Window & Dual-Pane Layout") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = preferences.layoutMode == LayoutMode.SPLIT_VERTICAL,
                                onClick = { onSetLayout(LayoutMode.SPLIT_VERTICAL) },
                                label = { Text("Side-by-Side", maxLines = 1) },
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
                                label = { Text("Focused", maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    SettingsSectionCard(title = "File Operations & Safety") {
                        SettingsSwitchRow(
                            title = "Show Hidden Dotfiles (.)",
                            subtitle = "Reveal hidden UNIX/Android configuration files and folders",
                            checked = preferences.showHiddenFiles,
                            onCheckedChange = onToggleHidden
                        )
                        SettingsSwitchRow(
                            title = "Confirm Before Deleting Files",
                            subtitle = "Ask confirmation before permanent deletion",
                            checked = preferences.confirmDelete,
                            onCheckedChange = onToggleConfirmDelete
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = onOpenAddons, modifier = Modifier.fillMaxWidth()) {
                            Text("PaneVault Extensions & Add-ons ($addonCount)")
                        }
                    }
                }

                Win11SettingsCategory.DISPLAY -> {
                    SettingsSectionCard(title = "Scale & Layout (Verified Live)") {
                        val uiPct = (preferences.uiFontScale * 100f).roundToInt()
                        Text(
                            "App & UI Text Scale: $uiPct%",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Instant Windows 11–style DPI text scaling across toolbars, menus, and dialogs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSetUiFontScale((preferences.uiFontScale - 0.05f).coerceIn(0.8f, 1.45f)) },
                                modifier = Modifier.testTag("settings_ui_scale_minus")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease UI font scale")
                            }
                            Slider(
                                value = preferences.uiFontScale,
                                onValueChange = { onSetUiFontScale(it.coerceIn(0.8f, 1.45f)) },
                                valueRange = 0.8f..1.45f,
                                modifier = Modifier.weight(1f).testTag("settings_ui_scale_slider")
                            )
                            IconButton(
                                onClick = { onSetUiFontScale((preferences.uiFontScale + 0.05f).coerceIn(0.8f, 1.45f)) },
                                modifier = Modifier.testTag("settings_ui_scale_plus")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase UI font scale")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(8.dp))

                        val filePct = (preferences.fileListFontScale * 100f).roundToInt()
                        Text(
                            "File & Folder Display Size: $filePct%",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Scales file/folder names, metadata labels, and thumbnails inside both panes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onSetFileListFontScale((preferences.fileListFontScale - 0.05f).coerceIn(0.75f, 1.6f)) },
                                modifier = Modifier.testTag("settings_file_scale_minus")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease file display scale")
                            }
                            Slider(
                                value = preferences.fileListFontScale,
                                onValueChange = { onSetFileListFontScale(it.coerceIn(0.75f, 1.6f)) },
                                valueRange = 0.75f..1.6f,
                                modifier = Modifier.weight(1f).testTag("settings_file_scale_slider")
                            )
                            IconButton(
                                onClick = { onSetFileListFontScale((preferences.fileListFontScale + 0.05f).coerceIn(0.75f, 1.6f)) },
                                modifier = Modifier.testTag("settings_file_scale_plus")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase file display scale")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSetUiFontScale(1f)
                                    onSetFileListFontScale(1f)
                                }
                            ) { Text("Reset 100%") }
                            OutlinedButton(onClick = onOpenSystemDisplaySettings) {
                                Text("Android Display Settings")
                            }
                        }
                    }
                }

                Win11SettingsCategory.PERSONALIZATION -> {
                    SettingsSectionCard(title = "Theme Mode & Backdrop") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Win11ThemeChoiceChip(
                                label = "System",
                                icon = Icons.Rounded.SettingsBrightness,
                                selected = preferences.themeMode == ThemeMode.SYSTEM,
                                onClick = { onSetTheme(ThemeMode.SYSTEM) }
                            )
                            Win11ThemeChoiceChip(
                                label = "Light",
                                icon = Icons.Rounded.LightMode,
                                selected = preferences.themeMode == ThemeMode.LIGHT,
                                onClick = { onSetTheme(ThemeMode.LIGHT) }
                            )
                            Win11ThemeChoiceChip(
                                label = "Dark",
                                icon = Icons.Rounded.DarkMode,
                                selected = preferences.themeMode == ThemeMode.DARK,
                                onClick = { onSetTheme(ThemeMode.DARK) }
                            )
                            Win11ThemeChoiceChip(
                                label = "AMOLED",
                                icon = Icons.Rounded.DarkMode,
                                selected = preferences.themeMode == ThemeMode.AMOLED,
                                onClick = { onSetTheme(ThemeMode.AMOLED) }
                            )
                            Win11ThemeChoiceChip(
                                label = "Parchment",
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                selected = preferences.themeMode == ThemeMode.WOOD_PARCHMENT,
                                onClick = { onSetTheme(ThemeMode.WOOD_PARCHMENT) }
                            )
                            Win11ThemeChoiceChip(
                                label = "Dark Wood",
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                selected = preferences.themeMode == ThemeMode.DARK_WOOD,
                                onClick = { onSetTheme(ThemeMode.DARK_WOOD) }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onOpenThemeStudio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_theme_studio_btn")
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Theme Studio ($customThemeCount) • $activeThemeName", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Win11SettingsCategory.WORKSPACE -> {
                    SettingsSectionCard(title = "Workspace Chrome & Element Visibility") {
                        SettingsSwitchRow(
                            title = "Minimal Touch-Only Mode (Hide Bottom Controls)",
                            subtitle = "Hides the bottom file & folder action bar; access all tools via Touch & Hold",
                            checked = preferences.hideBottomActionBar,
                            onCheckedChange = onToggleHideBottomBar,
                            tag = "toggle_hide_bottom_bar"
                        )
                        SettingsSwitchRow(
                            title = "Futuristic Telemetry HUD Strip",
                            subtitle = "Shows live RAM headroom, active clipboard, and futuristic shortcut pills",
                            checked = preferences.showFuturisticHud,
                            onCheckedChange = onToggleShowFuturisticHud,
                            tag = "toggle_futuristic_hud"
                        )
                        SettingsSwitchRow(
                            title = "Top Quick Action Icons (Music / Video / Layout / Theme)",
                            subtitle = "Show quick utility icons in the top bar",
                            checked = preferences.showTopQuickActions,
                            onCheckedChange = onToggleShowTopQuickActions
                        )
                        SettingsSwitchRow(
                            title = "Pane Path Breadcrumb Bar",
                            subtitle = "Show breadcrumb path bar under each pane header",
                            checked = preferences.showPathBar,
                            onCheckedChange = onToggleShowPathBar
                        )
                        SettingsSwitchRow(
                            title = "Pane Item & Storage Footer",
                            subtitle = "Show live item counts and selection counters at pane bottom",
                            checked = preferences.showPaneFooter,
                            onCheckedChange = onToggleShowPaneFooter
                        )
                        SettingsSwitchRow(
                            title = "Floating Mini Audio Bar",
                            subtitle = "Display live background Now Playing bar above workspace",
                            checked = preferences.showMiniPlayerBar,
                            onCheckedChange = onToggleShowMiniPlayerBar
                        )
                    }
                }

                Win11SettingsCategory.MEDIA -> {
                    SettingsSectionCard(title = "Video & Audio Playback") {
                        SettingsSwitchRow(
                            title = "Keep Screen Awake While Video Plays",
                            subtitle = "Screen stays awake during playback and sleeps once paused or finished",
                            checked = preferences.keepVideoScreenOn,
                            onCheckedChange = onToggleKeepVideoScreenOn,
                            tag = "toggle_keep_screen_on"
                        )
                        SettingsSwitchRow(
                            title = "Auto-Scan Storage for Music & Video",
                            subtitle = "Continuously index songs and videos across internal/external storage",
                            checked = preferences.autoBackgroundMediaScan,
                            onCheckedChange = onToggleAutoBackgroundMediaScan
                        )
                        SettingsSwitchRow(
                            title = "Show Video Player in App Launcher",
                            subtitle = "Adds PaneVault Video Player shortcut directly to your device home screen launcher",
                            checked = preferences.showVideoLauncherShortcut,
                            onCheckedChange = onToggleShowVideoLauncherShortcut
                        )
                        SettingsSwitchRow(
                            title = "Show Music Player in App Launcher",
                            subtitle = "Adds PaneVault Music Player shortcut directly to your device home screen launcher",
                            checked = preferences.showMusicLauncherShortcut,
                            onCheckedChange = onToggleShowMusicLauncherShortcut
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "Default Player Associations",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Associate PaneVault as your primary default video & music player",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onSetDefaultVideoPlayer, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Default Video", maxLines = 1)
                            }
                            Button(onClick = onSetDefaultMusicPlayer, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Default Music", maxLines = 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = onOpenDefaultApps, modifier = Modifier.fillMaxWidth()) {
                            Text("Open Android Default Apps & Supported Links")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenMusicLibrary, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Music")
                            }
                            OutlinedButton(onClick = onOpenVideoLibrary, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Videos")
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = onOpenSystemSoundSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Android Sound & Output Settings")
                        }
                    }
                }

                Win11SettingsCategory.STORAGE -> {
                    SettingsSectionCard(title = "Storage Access & Connected Drives") {
                        Text(
                            if (allFilesAccessGranted) "All-Files Storage Access: Granted" else "All-Files Storage Access: Needs Permission",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (allFilesAccessGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!allFilesAccessGranted) {
                                Button(onClick = onRequestAllFilesAccess, modifier = Modifier.weight(1f)) {
                                    Text("Grant Full Access")
                                }
                            }
                            OutlinedButton(onClick = onMountAndroidDataSaf, modifier = Modifier.weight(1f)) {
                                Text("Mount Android/data (SAF)")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenSystemStorageSettings, modifier = Modifier.fillMaxWidth()) {
                            Text("Android Storage Sense & Cleaner")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        storageLocations.forEach { loc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(loc.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (loc.freeBytes > 0L) {
                                    Text(
                                        "${FileClassifier.formatBytes(loc.freeBytes)} free",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Win11SettingsCategory.APPS -> {
                    SettingsSectionCard(title = "Installed Apps & Package Inspector") {
                        Text(
                            "Inspect .apk / .apkm / .xapk bundles, export split archives, manage app info & uninstall",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onOpenAppManager,
                            modifier = Modifier.fillMaxWidth().testTag("settings_open_apps_btn")
                        ) {
                            Icon(Icons.Rounded.Android, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open App & Package Manager ($installedAppsCount)")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = onOpenDefaultApps, modifier = Modifier.fillMaxWidth()) {
                            Text("Set Default Music & Video Handlers")
                        }
                    }

                    SettingsSectionCard(title = "Flashing Tools & Launcher Icons") {
                        val isWorkstation = preferences.operatingMode.allowsValhallaHall()
                        Text(
                            text = if (isWorkstation) {
                                "Workstation Mode active — Valhalla Hall & SP Flash Tool are enabled. Toggle standalone home-screen launcher icons below:"
                            } else {
                                "All flashing tools (Valhalla Hall, SP Flash Tool & future flashers) are accessible only in Workstation Mode (currently ${preferences.operatingMode.label})."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isWorkstation) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingsSwitchRow(
                            title = "Show Valhalla Hall in App Launcher",
                            subtitle = if (isWorkstation) {
                                "Adds Valhalla Hall (Samsung OTG) icon directly to your Android home screen"
                            } else {
                                "Requires Workstation Mode"
                            },
                            checked = isWorkstation && preferences.showValhallaLauncherShortcut,
                            enabled = isWorkstation,
                            onCheckedChange = onToggleShowValhallaLauncherShortcut,
                            tag = "toggle_valhalla_launcher_shortcut"
                        )
                        SettingsSwitchRow(
                            title = "Show SP Flash Tool in App Launcher",
                            subtitle = if (isWorkstation) {
                                "Adds SP Flash Tool (MediaTek OTG) icon directly to your Android home screen"
                            } else {
                                "Requires Workstation Mode"
                            },
                            checked = isWorkstation && preferences.showSpFlashLauncherShortcut,
                            enabled = isWorkstation,
                            onCheckedChange = onToggleShowSpFlashLauncherShortcut,
                            tag = "toggle_spflash_launcher_shortcut"
                        )
                        SettingsSwitchRow(
                            title = "Show Imager in App Launcher",
                            subtitle = if (isWorkstation) {
                                "Adds Imager (OS USB Creator & Recovery) icon directly to your Android home screen"
                            } else {
                                "Requires Workstation Mode"
                            },
                            checked = isWorkstation && preferences.showImagerLauncherShortcut,
                            enabled = isWorkstation,
                            onCheckedChange = onToggleShowImagerLauncherShortcut,
                            tag = "toggle_imager_launcher_shortcut"
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        SettingsSwitchRow(
                            title = "Show Simulation Test Kits",
                            subtitle = "Display Dry-Run verification controls and simulation banners inside SP Flash Tool & Valhalla Hall",
                            checked = preferences.showSimulationTestKits,
                            onCheckedChange = onToggleShowSimulationTestKits,
                            tag = "toggle_show_simulation_test_kits"
                        )
                    }
                }

                Win11SettingsCategory.SECURITY -> {
                    SettingsSectionCard(title = "Superuser & System Root") {
                        val rootAvailLabel = when (rootStatus.availability) {
                            RootAvailability.GRANTED -> "Superuser Binary Active (${rootStatus.suPath ?: "su"})"
                            RootAvailability.AVAILABLE -> "Superuser Binary Found (${rootStatus.suPath ?: "su"}) — toggle to elevate"
                            RootAvailability.DENIED -> "Root permission denied by manager"
                            RootAvailability.UNAVAILABLE -> "Device not rooted (STD mode active)"
                            RootAvailability.CHECKING -> "Detecting root availability…"
                        }
                        SettingsSwitchRow(
                            title = "Enable Root Access Mode",
                            subtitle = rootAvailLabel,
                            checked = preferences.rootModeEnabled && rootStatus.availability == RootAvailability.GRANTED,
                            onCheckedChange = onToggleRoot
                        )
                    }
                }

                Win11SettingsCategory.ABOUT -> {
                    val context = LocalContext.current
                    val abis = remember { android.os.Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "unknown" } }
                    val primaryAbi = remember { android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown" }
                    val deviceModel = remember {
                        val mfg = android.os.Build.MANUFACTURER.orEmpty().trim()
                        val model = android.os.Build.MODEL.orEmpty().trim()
                        if (model.startsWith(mfg, ignoreCase = true)) model else "$mfg $model".trim()
                    }
                    val ramInfo = remember(context) {
                        runCatching {
                            val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                            val info = android.app.ActivityManager.MemoryInfo()
                            am.getMemoryInfo(info)
                            "${FileClassifier.formatBytes(info.availMem)} free / ${FileClassifier.formatBytes(info.totalMem)} total"
                        }.getOrDefault("Unavailable")
                    }
                    val storageInfo = remember {
                        runCatching {
                            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                            val free = stat.availableBytes
                            val total = stat.totalBytes
                            "${FileClassifier.formatBytes(free)} free / ${FileClassifier.formatBytes(total)} total"
                        }.getOrDefault("Unavailable")
                    }
                    val displayInfo = remember(context) {
                        val dm = context.resources.displayMetrics
                        "${dm.widthPixels} × ${dm.heightPixels} px (${dm.densityDpi} dpi)"
                    }
                    val kernelVersion = remember { System.getProperty("os.version").orEmpty().ifBlank { "unknown" } }
                    val securityPatch = remember { android.os.Build.VERSION.SECURITY_PATCH.orEmpty().ifBlank { "unknown" } }
                    val localeInfo = remember {
                        "${java.util.Locale.getDefault().toLanguageTag()} • ${java.util.TimeZone.getDefault().id}"
                    }

                    SettingsSectionCard(title = "PaneVault App & Updates") {
                        Text(
                            "PaneVault Futuristic Commander",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        AboutInfoRow(label = "Current Version", value = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", mono = mono)
                        AboutInfoRow(label = "Package ID", value = BuildConfig.APPLICATION_ID, mono = mono)
                        AboutInfoRow(label = "Min / Target SDK", value = "API 28 (Android 9) / API 37", mono = mono)
                        AboutInfoRow(label = "Packaged ABIs", value = "arm64-v8a, armeabi-v7a, x86_64, x86", mono = mono)
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { PlayStoreHelper.openPlayStorePage(context) },
                            modifier = Modifier.fillMaxWidth().testTag("settings_play_store_update_btn")
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update on Google Play Store")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { PlayStoreHelper.openPlayStoreInBrowser(context) },
                            modifier = Modifier.fillMaxWidth().testTag("settings_play_store_web_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Play Store Page in Browser")
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onOpenIntroTour,
                            modifier = Modifier.fillMaxWidth().testTag("settings_replay_intro_tour_btn")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Replay Interactive App Tour")
                        }
                    }

                    SettingsSectionCard(title = "What's New! (v${BuildConfig.VERSION_NAME})") {
                        AboutInfoRow(
                            label = "Imager (USB OS Creator)",
                            value = "Writes bootable Windows 95–11 & Debian-based Linux USB media using official UDF, FAT16/32, NTFS, and ISOHybrid layouts.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "USB Repair & File Recovery",
                            value = "Safe GPT/MBR repair, Destructive reformat with explicit warnings, and Read-Only File Recovery for write-protected or damaged drives.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "SP Flash Tool v5.2224 & God-Mode",
                            value = "MediaTek BROM/Preloader flashing with God-Mode Unsigned DA unlock, startup safety notice, and human-readable error diagnostics.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Workstation Launcher Controls",
                            value = "Valhalla Hall, SP Flash Tool, and Imager are strictly gated to Workstation Mode with opt-in App Launcher icon toggles.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Phase 1–2: Security & Reliability",
                            value = "Fixed SHA-256 verification, bounded eBook restore, fail-closed Workstation access, credential-vault recovery, narrower FileProvider paths, safer transaction journals, and Odin, archive, interruption & USB recovery tests.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Phase 3: Architecture Refinement",
                            value = "Modularized major presentation & logic flows behind explicit subsystem interfaces: FileTransferSubsystem, ArchiveStudioSubsystem, RemoteCloudSubsystem, and SearchAnalyticsSubsystem.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Phase 4: Recovery & Hardware",
                            value = "Full-capacity Imager carving (up to 64 MiB/file) & rescue .img cloning, exFAT/NTFS \$MFT/ext4 parsers, SCSI/GET_MAX_LUN/USB speed telemetry, and 1-tap navigation to Dual-Pane Browser & Hex Editor.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Music Player Lyrics Studio",
                            value = "Added persistent lyrics font zoom (A-/A+/tap-to-reset, 12sp–36sp) and edge-to-edge Fullscreen Synced Lyrics Mode with tap-to-seek LRC lines and mini transport.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Text IDE Draft-First Saving",
                            value = "New Text IDE files remain unsaved drafts with a destination folder hint and save directly into the active pane's current working folder when Save is clicked.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Tour Default & Performance",
                            value = "Skipping or dismissing the first-launch tour defaults to Everyday Mode. Paused idle animations, GPU-layered turntable rotation, and memoized track metadata deliver smoother playback.",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AboutInfoRow(
                            label = "Test Kits & MTK Simulations",
                            value = "Restored MtkProtocolSimulationTest covering BROM/Secure Boot/DA/checksum/Format flows, plus a global Show Simulation Test Kits toggle in Settings and flashing Options (auto-clears Dry-Run when hidden).",
                            mono = mono
                        )
                    }

                    SettingsSectionCard(title = "Credits & Prompt Administration") {
                        AboutInfoRow(
                            label = "AI Engineering Credit",
                            value = "Google Gemini Artificial Intelligence",
                            mono = mono
                        )
                        AboutInfoRow(
                            label = "AI Responsibilities",
                            value = "ALL RUNNING CODES & Technical Maintenance",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        AboutInfoRow(
                            label = "Code Inspector & Quality Assurance",
                            value = "ChatGPT",
                            mono = mono
                        )
                        AboutInfoRow(
                            label = "QA Responsibilities",
                            value = "Code Inspection, Architecture Reviews & Quality Assurance",
                            mono = mono
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        AboutInfoRow(
                            label = "The Prompt Admin",
                            value = "Chinoso Caleb Amechi",
                            mono = mono
                        )
                        AboutInfoRow(
                            label = "Prompt Admin Email",
                            value = "Brainycaleb@gmail.com",
                            mono = mono
                        )
                    }

                    SettingsSectionCard(title = "Device & Hardware") {
                        AboutInfoRow(label = "Device Model", value = deviceModel.ifBlank { "Unknown" }, mono = mono)
                        AboutInfoRow(label = "Brand / Codename", value = "${android.os.Build.BRAND} / ${android.os.Build.DEVICE}", mono = mono)
                        AboutInfoRow(label = "Hardware / Board", value = "${android.os.Build.HARDWARE} / ${android.os.Build.BOARD}", mono = mono)
                        AboutInfoRow(label = "Primary CPU ABI", value = primaryAbi, mono = mono)
                        AboutInfoRow(label = "Supported ABIs", value = abis, mono = mono)
                        AboutInfoRow(label = "Memory (RAM)", value = ramInfo, mono = mono)
                        AboutInfoRow(label = "Internal Storage", value = storageInfo, mono = mono)
                        AboutInfoRow(label = "Display", value = displayInfo, mono = mono)
                    }

                    SettingsSectionCard(title = "Operating System") {
                        AboutInfoRow(label = "Android Version", value = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})", mono = mono)
                        AboutInfoRow(label = "Security Patch", value = securityPatch, mono = mono)
                        AboutInfoRow(label = "Build Number", value = android.os.Build.DISPLAY.ifBlank { android.os.Build.ID }, mono = mono)
                        AboutInfoRow(label = "Build ID", value = android.os.Build.ID, mono = mono)
                        AboutInfoRow(label = "Bootloader", value = android.os.Build.BOOTLOADER.ifBlank { "unknown" }, mono = mono)
                        AboutInfoRow(label = "Kernel Version", value = kernelVersion, mono = mono)
                        AboutInfoRow(label = "Locale / Zone", value = localeInfo, mono = mono)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Supports Android Desktop & ChromeOS freeform multi-windowing, mouse hover & right-click context menus, Ctrl/Shift multi-select, drag-and-drop imports, F1–F11 commander shortcuts, ISO-9660/Joliet, FAT12/16/32 IMG, 7Z/ZIP/TAR/GZ/BZ2/XZ/ZSTD, Split Volumes, APK/APKM/XAPK Inspection, LRC Sync & RBJ 10-Band EQ.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
}

@Composable
private fun AboutInfoRow(
    label: String,
    value: String,
    mono: androidx.compose.ui.text.font.FontFamily
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String = "",
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier
        )
    }
}

@Composable
private fun Win11ThemeChoiceChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GlobalSettingsSearchResults(
    query: String,
    preferences: AppPreferences,
    rootStatus: RootStatus,
    allFilesAccessGranted: Boolean,
    onJumpToCategory: (Win11SettingsCategory) -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onToggleConfirmDelete: (Boolean) -> Unit,
    onToggleHideBottomBar: (Boolean) -> Unit,
    onToggleShowFuturisticHud: (Boolean) -> Unit,
    onToggleShowTopQuickActions: (Boolean) -> Unit,
    onToggleShowPathBar: (Boolean) -> Unit,
    onToggleShowPaneFooter: (Boolean) -> Unit,
    onToggleShowMiniPlayerBar: (Boolean) -> Unit,
    onToggleKeepVideoScreenOn: (Boolean) -> Unit,
    onToggleAutoBackgroundMediaScan: (Boolean) -> Unit,
    onToggleRoot: (Boolean) -> Unit,
    onToggleShowValhallaLauncherShortcut: (Boolean) -> Unit,
    onToggleShowSpFlashLauncherShortcut: (Boolean) -> Unit,
    onToggleShowImagerLauncherShortcut: (Boolean) -> Unit,
    onToggleShowSimulationTestKits: (Boolean) -> Unit,
    onSetFeatureEnabled: (String, Boolean) -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onClearSearch: () -> Unit
) {
    val q = query.lowercase()
    val matchingCategories = remember(q) {
        Win11SettingsCategory.entries.filter {
            it.label.lowercase().contains(q) || it.name.lowercase().contains(q)
        }
    }
    data class QuickToggleMatch(
        val title: String,
        val subtitle: String,
        val categoryLabel: String,
        val checked: Boolean,
        val enabled: Boolean = true,
        val onToggle: (Boolean) -> Unit
    )
    val toggleCandidates = listOf(
        QuickToggleMatch("Show Hidden Dotfiles (.)", "Reveal UNIX/Android hidden files", "System", preferences.showHiddenFiles, true, onToggleHidden),
        QuickToggleMatch("Confirm Before Deleting Files", "Ask confirmation before permanent deletion", "System", preferences.confirmDelete, true, onToggleConfirmDelete),
        QuickToggleMatch("Minimal Touch-Only Mode (Hide Bottom Controls)", "Hide bottom transfer bar", "Workspace UI", preferences.hideBottomActionBar, true, onToggleHideBottomBar),
        QuickToggleMatch("Futuristic Telemetry HUD Strip", "RAM, Disk & shortcut telemetry bar", "Workspace UI", preferences.showFuturisticHud, true, onToggleShowFuturisticHud),
        QuickToggleMatch("Top Quick Action Icons", "Music, Video, Layout, and Theme buttons", "Workspace UI", preferences.showTopQuickActions, true, onToggleShowTopQuickActions),
        QuickToggleMatch("Pane Path Breadcrumb Bar", "Folder breadcrumbs below pane header", "Workspace UI", preferences.showPathBar, true, onToggleShowPathBar),
        QuickToggleMatch("Pane Item & Storage Footer", "Counts & selection bytes strip", "Workspace UI", preferences.showPaneFooter, true, onToggleShowPaneFooter),
        QuickToggleMatch("Floating Mini Audio Bar", "Background Now Playing control strip", "Workspace UI", preferences.showMiniPlayerBar, true, onToggleShowMiniPlayerBar),
        QuickToggleMatch("Keep Screen Awake While Video Plays", "Prevent display timeout during playback", "Sound & Video", preferences.keepVideoScreenOn, true, onToggleKeepVideoScreenOn),
        QuickToggleMatch("Auto-Scan Storage for Music & Video", "Continuous background media indexing", "Sound & Video", preferences.autoBackgroundMediaScan, true, onToggleAutoBackgroundMediaScan),
        QuickToggleMatch("10-Band Audio Equalizer", "RBJ parametric EQ & preamp", "Sound & Video", preferences.eqEnabled, true, onSetEqEnabled),
        QuickToggleMatch(
            "Enable Root Access Mode",
            "Superuser elevation (${rootStatus.suPath ?: "su"})",
            "Privacy & Root",
            preferences.rootModeEnabled && rootStatus.availability == RootAvailability.GRANTED,
            true,
            onToggleRoot
        ),
        QuickToggleMatch(
            "Show Valhalla Hall in App Launcher",
            if (preferences.operatingMode.isWorkstation) "Home Screen launcher icon for Valhalla Hall" else "Requires Workstation Mode",
            "Apps & Packages",
            preferences.showValhallaLauncherShortcut && preferences.operatingMode.isWorkstation,
            preferences.operatingMode.isWorkstation,
            onToggleShowValhallaLauncherShortcut
        ),
        QuickToggleMatch(
            "Show SP Flash Tool in App Launcher",
            if (preferences.operatingMode.isWorkstation) "Home Screen launcher icon for MediaTek SP Flash Tool" else "Requires Workstation Mode",
            "Apps & Packages",
            preferences.showSpFlashLauncherShortcut && preferences.operatingMode.isWorkstation,
            preferences.operatingMode.isWorkstation,
            onToggleShowSpFlashLauncherShortcut
        ),
        QuickToggleMatch(
            "Show Imager in App Launcher",
            if (preferences.operatingMode.isWorkstation) "Home Screen launcher icon for Imager (OS USB Creator & Recovery)" else "Requires Workstation Mode",
            "Apps & Packages",
            preferences.showImagerLauncherShortcut && preferences.operatingMode.isWorkstation,
            preferences.operatingMode.isWorkstation,
            onToggleShowImagerLauncherShortcut
        ),
        QuickToggleMatch(
            "Show Simulation Test Kits",
            "Display Dry-Run verification controls & simulation banners in flashing tools",
            "Apps & Packages",
            preferences.showSimulationTestKits,
            true,
            onToggleShowSimulationTestKits
        )
    )
    val matchingToggles = remember(q, preferences, rootStatus) {
        toggleCandidates.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.categoryLabel.lowercase().contains(q)
        }
    }
    val matchingFeatures = remember(q) {
        ALL_FEATURE_SPECS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.group.lowercase().contains(q)
        }
    }
    val hasQuickLink = q.contains("storage") || q.contains("saf") || q.contains("permission") ||
        q.contains("scale") || q.contains("font") || q.contains("theme") ||
        q.contains("about") || q.contains("what") || q.contains("new") || q.contains("changelog") ||
        q.contains("credit") || q.contains("gemini") || q.contains("chatgpt") || q.contains("inspector") ||
        q.contains("quality") || q.contains("qa") || q.contains("admin") ||
        q.contains("valhalla") || q.contains("flash") || q.contains("imager") || q.contains("launcher") || q.contains("workstation") ||
        q.contains("simulat") || q.contains("test") || q.contains("kit") || q.contains("dry")

    if (matchingCategories.isEmpty() && matchingToggles.isEmpty() && matchingFeatures.isEmpty() && !hasQuickLink) {
        SettingsSectionCard(title = "No matching settings") {
            Text(
                "No settings or feature switches matched \"$query\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onClearSearch, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Clear Search")
            }
        }
        return
    }

    if (matchingCategories.isNotEmpty()) {
        SettingsSectionCard(title = "Jump to Category") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                matchingCategories.forEach { cat ->
                    FilterChip(
                        selected = false,
                        onClick = { onJumpToCategory(cat) },
                        leadingIcon = { Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(cat.label) }
                    )
                }
            }
        }
    }

    if (matchingToggles.isNotEmpty()) {
        SettingsSectionCard(title = "Matching Settings (${matchingToggles.size})") {
            matchingToggles.forEach { item ->
                SettingsSwitchRow(
                    title = item.title,
                    subtitle = "${item.categoryLabel} • ${item.subtitle}",
                    checked = item.checked,
                    onCheckedChange = item.onToggle,
                    enabled = item.enabled
                )
            }
        }
    }

    if (matchingFeatures.isNotEmpty()) {
        SettingsSectionCard(title = "Matching Feature Switches (${matchingFeatures.size})") {
            matchingFeatures.forEach { spec ->
                FeatureToggleRow(
                    title = spec.title,
                    subtitle = "${spec.group} • ${spec.subtitle}",
                    checked = spec.isEnabled(preferences),
                    onCheckedChange = { onSetFeatureEnabled(spec.key, it) },
                    tag = "feat_search_toggle_${spec.key}"
                )
            }
        }
    }

    if (hasQuickLink) {
        SettingsSectionCard(title = "Quick Links") {
            val linkTarget = when {
                q.contains("about") || q.contains("what") || q.contains("new") || q.contains("changelog") ||
                    q.contains("credit") || q.contains("gemini") || q.contains("chatgpt") || q.contains("inspector") ||
                    q.contains("quality") || q.contains("qa") || q.contains("admin") -> Win11SettingsCategory.ABOUT
                q.contains("valhalla") || q.contains("flash") || q.contains("imager") || q.contains("launcher") ||
                    q.contains("simulat") || q.contains("test") || q.contains("kit") || q.contains("dry") -> Win11SettingsCategory.APPS
                q.contains("workstation") -> Win11SettingsCategory.SYSTEM
                q.contains("scale") || q.contains("font") -> Win11SettingsCategory.DISPLAY
                q.contains("theme") -> Win11SettingsCategory.PERSONALIZATION
                else -> Win11SettingsCategory.STORAGE
            }
            OutlinedButton(
                onClick = { onJumpToCategory(linkTarget) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Open ${linkTarget.label}" + if (linkTarget == Win11SettingsCategory.STORAGE && !allFilesAccessGranted) " (Permissions needed)" else "")
            }
        }
    }
}
