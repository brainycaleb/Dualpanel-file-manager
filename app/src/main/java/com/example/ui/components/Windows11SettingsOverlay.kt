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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppPreferences
import com.example.data.FileClassifier
import com.example.data.LayoutMode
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
    onSetFeatureEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSetAllFeaturesEnabled: (Boolean) -> Unit = {},
    onApplyCoreOnlyFeatures: () -> Unit = {},
    onSetEqEnabled: (Boolean) -> Unit = {},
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
                            onSetFeatureEnabled = onSetFeatureEnabled,
                            onSetAllFeaturesEnabled = onSetAllFeaturesEnabled,
                            onApplyCoreOnlyFeatures = onApplyCoreOnlyFeatures,
                            onSetEqEnabled = onSetEqEnabled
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
                            onSetFeatureEnabled = onSetFeatureEnabled,
                            onSetAllFeaturesEnabled = onSetAllFeaturesEnabled,
                            onApplyCoreOnlyFeatures = onApplyCoreOnlyFeatures,
                            onSetEqEnabled = onSetEqEnabled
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
    onSetFeatureEnabled: (String, Boolean) -> Unit,
    onSetAllFeaturesEnabled: (Boolean) -> Unit,
    onApplyCoreOnlyFeatures: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit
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
                    val abis = remember { android.os.Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "x86_64, arm64-v8a" } }
                    val primaryAbi = remember { android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown" }
                    SettingsSectionCard(title = "PaneVault Futuristic Commander") {
                        Text("Dual-Pane Commander • Media Studio • Archive & Disc Engine", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Android API ${android.os.Build.VERSION.SDK_INT} • Min SDK 28 (Android 9.0)\n" +
                                "Primary CPU ABI: $primaryAbi\n" +
                                "Packaged Native ABIs: arm64-v8a, armeabi-v7a, x86_64, x86\n" +
                                "Runtime Device ABIs: $abis",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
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
    tag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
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
        val onToggle: (Boolean) -> Unit
    )
    val toggleCandidates = listOf(
        QuickToggleMatch("Show Hidden Dotfiles (.)", "Reveal UNIX/Android hidden files", "System", preferences.showHiddenFiles, onToggleHidden),
        QuickToggleMatch("Confirm Before Deleting Files", "Ask confirmation before permanent deletion", "System", preferences.confirmDelete, onToggleConfirmDelete),
        QuickToggleMatch("Minimal Touch-Only Mode (Hide Bottom Controls)", "Hide bottom transfer bar", "Workspace UI", preferences.hideBottomActionBar, onToggleHideBottomBar),
        QuickToggleMatch("Futuristic Telemetry HUD Strip", "RAM, Disk & shortcut telemetry bar", "Workspace UI", preferences.showFuturisticHud, onToggleShowFuturisticHud),
        QuickToggleMatch("Top Quick Action Icons", "Music, Video, Layout, and Theme buttons", "Workspace UI", preferences.showTopQuickActions, onToggleShowTopQuickActions),
        QuickToggleMatch("Pane Path Breadcrumb Bar", "Folder breadcrumbs below pane header", "Workspace UI", preferences.showPathBar, onToggleShowPathBar),
        QuickToggleMatch("Pane Item & Storage Footer", "Counts & selection bytes strip", "Workspace UI", preferences.showPaneFooter, onToggleShowPaneFooter),
        QuickToggleMatch("Floating Mini Audio Bar", "Background Now Playing control strip", "Workspace UI", preferences.showMiniPlayerBar, onToggleShowMiniPlayerBar),
        QuickToggleMatch("Keep Screen Awake While Video Plays", "Prevent display timeout during playback", "Sound & Video", preferences.keepVideoScreenOn, onToggleKeepVideoScreenOn),
        QuickToggleMatch("Auto-Scan Storage for Music & Video", "Continuous background media indexing", "Sound & Video", preferences.autoBackgroundMediaScan, onToggleAutoBackgroundMediaScan),
        QuickToggleMatch("10-Band Audio Equalizer", "RBJ parametric EQ & preamp", "Sound & Video", preferences.eqEnabled, onSetEqEnabled),
        QuickToggleMatch(
            "Enable Root Access Mode",
            "Superuser elevation (${rootStatus.suPath ?: "su"})",
            "Privacy & Root",
            preferences.rootModeEnabled && rootStatus.availability == RootAvailability.GRANTED,
            onToggleRoot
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

    if (matchingCategories.isEmpty() && matchingToggles.isEmpty() && matchingFeatures.isEmpty()) {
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
                    onCheckedChange = item.onToggle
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

    if (q.contains("storage") || q.contains("saf") || q.contains("permission") || q.contains("scale") || q.contains("font") || q.contains("theme")) {
        SettingsSectionCard(title = "Quick Links") {
            val linkTarget = when {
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
