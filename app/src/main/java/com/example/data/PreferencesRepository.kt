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
            confirmDelete = prefs[Keys.CONFIRM_DELETE] ?: true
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
}
