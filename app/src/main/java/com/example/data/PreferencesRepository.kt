package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.paneVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "panevault_settings"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ROOT_MODE_ENABLED = booleanPreferencesKey("root_mode_enabled")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val SPLIT_RATIO = floatPreferencesKey("split_ratio")
        val SAF_BOOKMARKS = stringSetPreferencesKey("saf_bookmarks")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_PREAMP = floatPreferencesKey("eq_preamp_db")
        val EQ_BANDS = stringPreferencesKey("eq_bands_csv")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_seconds")
        val LYRICS_FONT_SIZE_SP = floatPreferencesKey("lyrics_font_size_sp")
        val SUBTITLE_SCALE = floatPreferencesKey("subtitle_font_scale")
        val ACTIVE_CUSTOM_THEME_ID = stringPreferencesKey("active_custom_theme_id")
        val ACTIVE_UI_FONT_ID = stringPreferencesKey("active_ui_font_id")
        val ACTIVE_MONO_FONT_ID = stringPreferencesKey("active_mono_font_id")
        val UI_FONT_SCALE = floatPreferencesKey("ui_font_scale")
        val FILE_LIST_FONT_SCALE = floatPreferencesKey("file_list_font_scale")
        val HIDE_BOTTOM_ACTION_BAR = booleanPreferencesKey("hide_bottom_action_bar")
        val SHOW_TOP_QUICK_ACTIONS = booleanPreferencesKey("show_top_quick_actions")
        val SHOW_MINI_PLAYER_BAR = booleanPreferencesKey("show_mini_player_bar")
        val SHOW_PANE_FOOTER = booleanPreferencesKey("show_pane_footer")
        val SHOW_PATH_BAR = booleanPreferencesKey("show_path_bar")
        val SHOW_FUTURISTIC_HUD = booleanPreferencesKey("show_futuristic_hud")
        val KEEP_VIDEO_SCREEN_ON = booleanPreferencesKey("keep_video_screen_on")
        val AUTO_BG_MEDIA_SCAN = booleanPreferencesKey("auto_bg_media_scan")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
        val FEAT_DUAL_PANE = booleanPreferencesKey("feat_dual_pane")
        val FEAT_FOLDER_TABS = booleanPreferencesKey("feat_folder_tabs")
        val FEAT_BOOKMARKS = booleanPreferencesKey("feat_bookmarks")
        val FEAT_RECYCLE_BIN = booleanPreferencesKey("feat_recycle_bin")
        val FEAT_DRAG_DROP = booleanPreferencesKey("feat_drag_drop")
        val FEAT_DESKTOP_SHORTCUTS = booleanPreferencesKey("feat_desktop_shortcuts")
        val FEAT_COMMAND_PALETTE = booleanPreferencesKey("feat_command_palette")
        val FEAT_INLINE_ARCHIVE = booleanPreferencesKey("feat_inline_archive")
        val FEAT_ARCHIVE_STUDIO = booleanPreferencesKey("feat_archive_studio")
        val FEAT_DISK_MAP = booleanPreferencesKey("feat_disk_map")
        val FEAT_ADV_SEARCH = booleanPreferencesKey("feat_adv_search")
        val FEAT_DUP_FINDER = booleanPreferencesKey("feat_dup_finder")
        val FEAT_HEX_EDITOR = booleanPreferencesKey("feat_hex_editor")
        val FEAT_TEXT_EDITOR = booleanPreferencesKey("feat_text_editor")
        val FEAT_PDF_VIEWER = booleanPreferencesKey("feat_pdf_viewer")
        val FEAT_PROPERTIES_HASHES = booleanPreferencesKey("feat_properties_hashes")
        val FEAT_MUSIC_LIBRARY = booleanPreferencesKey("feat_music_library")
        val FEAT_VIDEO_LIBRARY = booleanPreferencesKey("feat_video_library")
        val FEAT_IMAGE_GALLERY = booleanPreferencesKey("feat_image_gallery")
        val FEAT_APP_MANAGER = booleanPreferencesKey("feat_app_manager")
        val FEAT_ADDONS = booleanPreferencesKey("feat_addons")
        val FEAT_REMOTE_STORAGE = booleanPreferencesKey("feat_remote_storage")
        val FEAT_BG_OPS_SERVICE = booleanPreferencesKey("feat_bg_ops_service")
        val FEAT_OP_QUEUE = booleanPreferencesKey("feat_op_queue")
        val FEAT_THEME_STUDIO = booleanPreferencesKey("feat_theme_studio")
        val FEAT_INLINE_TELEMETRY = booleanPreferencesKey("feat_inline_telemetry")
        val LOGGING_ENABLED = booleanPreferencesKey("logging_enabled")
        val LOGGING_PERSIST = booleanPreferencesKey("logging_persist_to_file")
        val LOGGING_MIN_LEVEL = stringPreferencesKey("logging_min_level")
        val LOGGING_MAX_SIZE_KB = intPreferencesKey("logging_max_file_size_kb")
        val LOGGING_STACK_TRACES = booleanPreferencesKey("logging_capture_stack_traces")
        val LOGGING_CRASHES = booleanPreferencesKey("logging_capture_crashes")
        val OPERATING_MODE = stringPreferencesKey("operating_mode")
        val SHOW_VIDEO_LAUNCHER = booleanPreferencesKey("show_video_launcher")
        val SHOW_MUSIC_LAUNCHER = booleanPreferencesKey("show_music_launcher")
        val SHOW_VALHALLA_LAUNCHER = booleanPreferencesKey("show_valhalla_launcher")
        val SHOW_SPFLASH_LAUNCHER = booleanPreferencesKey("show_spflash_launcher")
        val SHOW_IMAGER_LAUNCHER = booleanPreferencesKey("show_imager_launcher")
        val SHOW_SIMULATION_TEST_KITS = booleanPreferencesKey("show_simulation_test_kits")
        val PROMPT_ADMIN_FULL_NAME = stringPreferencesKey("prompt_admin_full_name")
        val SUBTITLE_BG_STYLE = stringPreferencesKey("subtitle_bg_style")
        val SUBTITLE_TEXT_COLOR = stringPreferencesKey("subtitle_text_color")
        val HAS_COMPLETED_INTRO_TOUR = booleanPreferencesKey("has_completed_intro_tour")
    }

    val preferencesFlow: Flow<AppPreferences> = context.paneVaultDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val layoutName = prefs[Keys.LAYOUT_MODE] ?: LayoutMode.SPLIT_VERTICAL.name
        val rawBookmarks = prefs[Keys.SAF_BOOKMARKS] ?: emptySet()
        val bandsCsv = prefs[Keys.EQ_BANDS]
        val parsedBands = bandsCsv?.split(',')?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 }
            ?: List(10) { 0f }

        AppPreferences(
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK),
            rootModeEnabled = prefs[Keys.ROOT_MODE_ENABLED] ?: false,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: true,
            layoutMode = runCatching { LayoutMode.valueOf(layoutName) }
                .getOrDefault(LayoutMode.SPLIT_VERTICAL),
            splitRatio = (prefs[Keys.SPLIT_RATIO] ?: 0.5f).coerceIn(0.28f, 0.72f),
            safBookmarks = rawBookmarks.mapNotNull { entry ->
                val idx = entry.indexOf('|')
                if (idx > 0 && idx < entry.length - 1) {
                    entry.substring(0, idx) to entry.substring(idx + 1)
                } else {
                    null
                }
            }.sortedBy { it.second.lowercase() },
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
            eqPreset = prefs[Keys.EQ_PRESET] ?: "Flat",
            eqPreampDb = (prefs[Keys.EQ_PREAMP] ?: 0f).coerceIn(-12f, 12f),
            eqBandsDb = parsedBands,
            crossfadeSeconds = (prefs[Keys.CROSSFADE_SEC] ?: 5).coerceIn(0, 30),
            lyricsFontSizeSp = (prefs[Keys.LYRICS_FONT_SIZE_SP] ?: 16f).coerceIn(12f, 36f),
            subtitleFontScale = (prefs[Keys.SUBTITLE_SCALE] ?: 1.0f).coerceIn(0.5f, 3.0f),
            activeCustomThemeId = prefs[Keys.ACTIVE_CUSTOM_THEME_ID].orEmpty(),
            activeUiFontId = prefs[Keys.ACTIVE_UI_FONT_ID].orEmpty(),
            activeMonoFontId = prefs[Keys.ACTIVE_MONO_FONT_ID].orEmpty(),
            uiFontScale = (prefs[Keys.UI_FONT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.45f),
            fileListFontScale = (prefs[Keys.FILE_LIST_FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 1.6f),
            hideBottomActionBar = prefs[Keys.HIDE_BOTTOM_ACTION_BAR] ?: false,
            showTopQuickActions = prefs[Keys.SHOW_TOP_QUICK_ACTIONS] ?: true,
            showMiniPlayerBar = prefs[Keys.SHOW_MINI_PLAYER_BAR] ?: true,
            showPaneFooter = prefs[Keys.SHOW_PANE_FOOTER] ?: true,
            showPathBar = prefs[Keys.SHOW_PATH_BAR] ?: true,
            showFuturisticHud = prefs[Keys.SHOW_FUTURISTIC_HUD] ?: true,
            keepVideoScreenOn = prefs[Keys.KEEP_VIDEO_SCREEN_ON] ?: true,
            autoBackgroundMediaScan = prefs[Keys.AUTO_BG_MEDIA_SCAN] ?: true,
            confirmDelete = prefs[Keys.CONFIRM_DELETE] ?: true,
            showVideoLauncherShortcut = prefs[Keys.SHOW_VIDEO_LAUNCHER] ?: false,
            showMusicLauncherShortcut = prefs[Keys.SHOW_MUSIC_LAUNCHER] ?: false,
            showValhallaLauncherShortcut = prefs[Keys.SHOW_VALHALLA_LAUNCHER] ?: false,
            showSpFlashLauncherShortcut = prefs[Keys.SHOW_SPFLASH_LAUNCHER] ?: false,
            showImagerLauncherShortcut = prefs[Keys.SHOW_IMAGER_LAUNCHER] ?: false,
            showSimulationTestKits = prefs[Keys.SHOW_SIMULATION_TEST_KITS] ?: true,
            promptAdminFullName = prefs[Keys.PROMPT_ADMIN_FULL_NAME]?.takeIf { it.isNotBlank() } ?: "Chinoso Caleb Amechi",
            subtitleBgStyle = prefs[Keys.SUBTITLE_BG_STYLE] ?: "GLASSY_DARK",
            subtitleTextColor = prefs[Keys.SUBTITLE_TEXT_COLOR] ?: "WHITE",
            hasCompletedIntroTour = prefs[Keys.HAS_COMPLETED_INTRO_TOUR] ?: false,
            featureDualPaneEnabled = prefs[Keys.FEAT_DUAL_PANE] ?: true,
            featureFolderTabsEnabled = prefs[Keys.FEAT_FOLDER_TABS] ?: true,
            featureBookmarksEnabled = prefs[Keys.FEAT_BOOKMARKS] ?: true,
            featureRecycleBinEnabled = prefs[Keys.FEAT_RECYCLE_BIN] ?: true,
            featureDragAndDropEnabled = prefs[Keys.FEAT_DRAG_DROP] ?: true,
            featureDesktopShortcutsEnabled = prefs[Keys.FEAT_DESKTOP_SHORTCUTS] ?: true,
            featureCommandPaletteEnabled = prefs[Keys.FEAT_COMMAND_PALETTE] ?: true,
            featureInlineArchiveBrowseEnabled = prefs[Keys.FEAT_INLINE_ARCHIVE] ?: true,
            featureArchiveStudioEnabled = prefs[Keys.FEAT_ARCHIVE_STUDIO] ?: true,
            featureDiskMapEnabled = prefs[Keys.FEAT_DISK_MAP] ?: true,
            featureAdvancedSearchEnabled = prefs[Keys.FEAT_ADV_SEARCH] ?: true,
            featureDuplicateFinderEnabled = prefs[Keys.FEAT_DUP_FINDER] ?: true,
            featureHexEditorEnabled = prefs[Keys.FEAT_HEX_EDITOR] ?: true,
            featureTextEditorEnabled = prefs[Keys.FEAT_TEXT_EDITOR] ?: true,
            featurePdfViewerEnabled = prefs[Keys.FEAT_PDF_VIEWER] ?: true,
            featurePropertiesHashesEnabled = prefs[Keys.FEAT_PROPERTIES_HASHES] ?: true,
            featureMusicLibraryEnabled = prefs[Keys.FEAT_MUSIC_LIBRARY] ?: true,
            featureVideoLibraryEnabled = prefs[Keys.FEAT_VIDEO_LIBRARY] ?: true,
            featureImageGalleryEnabled = prefs[Keys.FEAT_IMAGE_GALLERY] ?: true,
            featureAppManagerEnabled = prefs[Keys.FEAT_APP_MANAGER] ?: true,
            featureAddonsEnabled = prefs[Keys.FEAT_ADDONS] ?: true,
            featureRemoteStorageEnabled = prefs[Keys.FEAT_REMOTE_STORAGE] ?: true,
            featureBackgroundOpsServiceEnabled = prefs[Keys.FEAT_BG_OPS_SERVICE] ?: true,
            featureOperationQueueEnabled = prefs[Keys.FEAT_OP_QUEUE] ?: true,
            featureThemeStudioEnabled = prefs[Keys.FEAT_THEME_STUDIO] ?: true,
            featureInlineTelemetryEnabled = prefs[Keys.FEAT_INLINE_TELEMETRY] ?: true,
            loggingEnabled = prefs[Keys.LOGGING_ENABLED] ?: true,
            loggingPersistToFile = prefs[Keys.LOGGING_PERSIST] ?: true,
            loggingMinLevel = prefs[Keys.LOGGING_MIN_LEVEL] ?: "DEBUG",
            loggingMaxFileSizeKb = (prefs[Keys.LOGGING_MAX_SIZE_KB] ?: 2048).coerceIn(128, 16_384),
            loggingCaptureStackTraces = prefs[Keys.LOGGING_STACK_TRACES] ?: true,
            loggingCaptureCrashes = prefs[Keys.LOGGING_CRASHES] ?: true,
            operatingMode = runCatching {
                prefs[Keys.OPERATING_MODE]?.let { PaneVaultMode.valueOf(it) } ?: PaneVaultMode.EVERYDAY
            }.getOrDefault(PaneVaultMode.EVERYDAY)
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.paneVaultDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setRootModeEnabled(enabled: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.ROOT_MODE_ENABLED] = enabled }
    }

    suspend fun setShowHiddenFiles(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setLayoutMode(mode: LayoutMode) {
        context.paneVaultDataStore.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setSplitRatio(ratio: Float) {
        context.paneVaultDataStore.edit { it[Keys.SPLIT_RATIO] = ratio.coerceIn(0.28f, 0.72f) }
    }

    suspend fun addSafBookmark(uriString: String, label: String) {
        val cleanLabel = label.replace('|', ' ').ifBlank { "Mounted Folder" }
        context.paneVaultDataStore.edit { prefs ->
            val current = prefs[Keys.SAF_BOOKMARKS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.startsWith("$uriString|") }
            current.add("$uriString|$cleanLabel")
            prefs[Keys.SAF_BOOKMARKS] = current
        }
    }

    suspend fun removeSafBookmark(uriString: String) {
        context.paneVaultDataStore.edit { prefs ->
            val current = prefs[Keys.SAF_BOOKMARKS]?.toMutableSet() ?: return@edit
            current.removeAll { it.startsWith("$uriString|") }
            prefs[Keys.SAF_BOOKMARKS] = current
        }
    }

    suspend fun saveEqSettings(enabled: Boolean, preset: String, preampDb: Float, bandsDb: List<Float>) {
        context.paneVaultDataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = enabled
            prefs[Keys.EQ_PRESET] = preset
            prefs[Keys.EQ_PREAMP] = preampDb.coerceIn(-12f, 12f)
            prefs[Keys.EQ_BANDS] = bandsDb.take(10).joinToString(",")
        }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.paneVaultDataStore.edit { it[Keys.CROSSFADE_SEC] = seconds.coerceIn(0, 30) }
    }

    suspend fun setLyricsFontSizeSp(sizeSp: Float) {
        context.paneVaultDataStore.edit { it[Keys.LYRICS_FONT_SIZE_SP] = sizeSp.coerceIn(12f, 36f) }
    }

    suspend fun setSubtitleFontScale(scale: Float) {
        context.paneVaultDataStore.edit { it[Keys.SUBTITLE_SCALE] = scale.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setActiveCustomThemeId(themeId: String) {
        context.paneVaultDataStore.edit { it[Keys.ACTIVE_CUSTOM_THEME_ID] = themeId }
    }

    suspend fun setActiveUiFontId(fontId: String) {
        context.paneVaultDataStore.edit { it[Keys.ACTIVE_UI_FONT_ID] = fontId }
    }

    suspend fun setActiveMonoFontId(fontId: String) {
        context.paneVaultDataStore.edit { it[Keys.ACTIVE_MONO_FONT_ID] = fontId }
    }

    suspend fun setUiFontScale(scale: Float) {
        context.paneVaultDataStore.edit { it[Keys.UI_FONT_SCALE] = scale.coerceIn(0.8f, 1.45f) }
    }

    suspend fun setFileListFontScale(scale: Float) {
        context.paneVaultDataStore.edit { it[Keys.FILE_LIST_FONT_SCALE] = scale.coerceIn(0.75f, 1.6f) }
    }

    suspend fun setHideBottomActionBar(hide: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.HIDE_BOTTOM_ACTION_BAR] = hide }
    }

    suspend fun setShowTopQuickActions(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_TOP_QUICK_ACTIONS] = show }
    }

    suspend fun setShowMiniPlayerBar(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_MINI_PLAYER_BAR] = show }
    }

    suspend fun setShowPaneFooter(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_PANE_FOOTER] = show }
    }

    suspend fun setShowPathBar(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_PATH_BAR] = show }
    }

    suspend fun setShowFuturisticHud(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_FUTURISTIC_HUD] = show }
    }

    suspend fun setKeepVideoScreenOn(keepOn: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.KEEP_VIDEO_SCREEN_ON] = keepOn }
    }

    suspend fun setAutoBackgroundMediaScan(auto: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.AUTO_BG_MEDIA_SCAN] = auto }
    }

    suspend fun setConfirmDelete(confirm: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.CONFIRM_DELETE] = confirm }
    }

    suspend fun setShowVideoLauncherShortcut(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_VIDEO_LAUNCHER] = show }
    }

    suspend fun setShowMusicLauncherShortcut(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_MUSIC_LAUNCHER] = show }
    }

    suspend fun setShowValhallaLauncherShortcut(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_VALHALLA_LAUNCHER] = show }
    }

    suspend fun setShowSpFlashLauncherShortcut(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_SPFLASH_LAUNCHER] = show }
    }

    suspend fun setShowImagerLauncherShortcut(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_IMAGER_LAUNCHER] = show }
    }

    suspend fun setShowSimulationTestKits(show: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.SHOW_SIMULATION_TEST_KITS] = show }
    }

    suspend fun setPromptAdminFullName(name: String) {
        context.paneVaultDataStore.edit { it[Keys.PROMPT_ADMIN_FULL_NAME] = name.trim() }
    }

    suspend fun setSubtitleBgStyle(style: String) {
        context.paneVaultDataStore.edit { it[Keys.SUBTITLE_BG_STYLE] = style }
    }

    suspend fun setSubtitleTextColor(color: String) {
        context.paneVaultDataStore.edit { it[Keys.SUBTITLE_TEXT_COLOR] = color }
    }

    suspend fun setHasCompletedIntroTour(completed: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.HAS_COMPLETED_INTRO_TOUR] = completed }
    }

    suspend fun setLoggingEnabled(enabled: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_ENABLED] = enabled }
    }

    suspend fun setLoggingPersistToFile(persist: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_PERSIST] = persist }
    }

    suspend fun setLoggingMinLevel(level: String) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_MIN_LEVEL] = level }
    }

    suspend fun setLoggingMaxFileSizeKb(kb: Int) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_MAX_SIZE_KB] = kb.coerceIn(128, 16_384) }
    }

    suspend fun setLoggingCaptureStackTraces(capture: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_STACK_TRACES] = capture }
    }

    suspend fun setLoggingCaptureCrashes(capture: Boolean) {
        context.paneVaultDataStore.edit { it[Keys.LOGGING_CRASHES] = capture }
    }

    suspend fun setOperatingMode(mode: PaneVaultMode) {
        context.paneVaultDataStore.edit { it[Keys.OPERATING_MODE] = mode.name }
    }

    suspend fun setFeatureEnabled(key: String, enabled: Boolean) {
        val prefKey = keyForFeature(key) ?: return
        context.paneVaultDataStore.edit { it[prefKey] = enabled }
    }

    suspend fun setAllFeaturesEnabled(enabled: Boolean) {
        context.paneVaultDataStore.edit { prefs ->
            allFeatureKeys().forEach { prefs[it] = enabled }
        }
    }

    suspend fun applyCoreOnlyPreset() {
        val coreKeys = setOf(
            Keys.FEAT_DUAL_PANE,
            Keys.FEAT_RECYCLE_BIN,
            Keys.FEAT_TEXT_EDITOR,
            Keys.FEAT_INLINE_ARCHIVE,
            Keys.FEAT_PROPERTIES_HASHES,
            Keys.FEAT_INLINE_TELEMETRY
        )
        context.paneVaultDataStore.edit { prefs ->
            allFeatureKeys().forEach { key ->
                prefs[key] = key in coreKeys
            }
        }
    }

    private fun keyForFeature(id: String): Preferences.Key<Boolean>? = when (id) {
        "dual_pane" -> Keys.FEAT_DUAL_PANE
        "folder_tabs" -> Keys.FEAT_FOLDER_TABS
        "bookmarks" -> Keys.FEAT_BOOKMARKS
        "recycle_bin" -> Keys.FEAT_RECYCLE_BIN
        "drag_drop" -> Keys.FEAT_DRAG_DROP
        "desktop_shortcuts" -> Keys.FEAT_DESKTOP_SHORTCUTS
        "command_palette" -> Keys.FEAT_COMMAND_PALETTE
        "inline_archive" -> Keys.FEAT_INLINE_ARCHIVE
        "archive_studio" -> Keys.FEAT_ARCHIVE_STUDIO
        "disk_map" -> Keys.FEAT_DISK_MAP
        "adv_search" -> Keys.FEAT_ADV_SEARCH
        "dup_finder" -> Keys.FEAT_DUP_FINDER
        "hex_editor" -> Keys.FEAT_HEX_EDITOR
        "text_editor" -> Keys.FEAT_TEXT_EDITOR
        "pdf_viewer" -> Keys.FEAT_PDF_VIEWER
        "properties_hashes" -> Keys.FEAT_PROPERTIES_HASHES
        "music_library" -> Keys.FEAT_MUSIC_LIBRARY
        "video_library" -> Keys.FEAT_VIDEO_LIBRARY
        "image_gallery" -> Keys.FEAT_IMAGE_GALLERY
        "app_manager" -> Keys.FEAT_APP_MANAGER
        "addons" -> Keys.FEAT_ADDONS
        "remote_storage" -> Keys.FEAT_REMOTE_STORAGE
        "bg_ops_service" -> Keys.FEAT_BG_OPS_SERVICE
        "op_queue" -> Keys.FEAT_OP_QUEUE
        "theme_studio" -> Keys.FEAT_THEME_STUDIO
        "inline_telemetry" -> Keys.FEAT_INLINE_TELEMETRY
        else -> null
    }

    private fun allFeatureKeys(): List<Preferences.Key<Boolean>> = listOf(
        Keys.FEAT_DUAL_PANE,
        Keys.FEAT_FOLDER_TABS,
        Keys.FEAT_BOOKMARKS,
        Keys.FEAT_RECYCLE_BIN,
        Keys.FEAT_DRAG_DROP,
        Keys.FEAT_DESKTOP_SHORTCUTS,
        Keys.FEAT_COMMAND_PALETTE,
        Keys.FEAT_INLINE_ARCHIVE,
        Keys.FEAT_ARCHIVE_STUDIO,
        Keys.FEAT_DISK_MAP,
        Keys.FEAT_ADV_SEARCH,
        Keys.FEAT_DUP_FINDER,
        Keys.FEAT_HEX_EDITOR,
        Keys.FEAT_TEXT_EDITOR,
        Keys.FEAT_PDF_VIEWER,
        Keys.FEAT_PROPERTIES_HASHES,
        Keys.FEAT_MUSIC_LIBRARY,
        Keys.FEAT_VIDEO_LIBRARY,
        Keys.FEAT_IMAGE_GALLERY,
        Keys.FEAT_APP_MANAGER,
        Keys.FEAT_ADDONS,
        Keys.FEAT_REMOTE_STORAGE,
        Keys.FEAT_BG_OPS_SERVICE,
        Keys.FEAT_OP_QUEUE,
        Keys.FEAT_THEME_STUDIO,
        Keys.FEAT_INLINE_TELEMETRY
    )
}
