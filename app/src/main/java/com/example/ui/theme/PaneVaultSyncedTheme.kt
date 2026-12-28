package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppPreferences
import com.example.data.PreferencesRepository
import com.example.data.ThemeMode
import com.example.data.theme.CustomThemeSpec
import com.example.data.theme.FontRepository
import com.example.data.theme.InstalledFontInfo
import com.example.data.theme.ThemeRepository

/**
 * Shared theme host that keeps secondary activities (such as Valhalla Hall)
 * live-synchronized with PaneVault's DataStore preferences, AMOLED Black mode,
 * custom `.pvtheme` packages, installed TTF/OTF fonts, font scales, and system bar contrast.
 */
@Composable
fun PaneVaultSyncedTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val prefsRepo = remember(appContext) { PreferencesRepository(appContext) }
    val themeRepo = remember(appContext) { ThemeRepository(appContext) }
    val fontRepo = remember(appContext) { FontRepository(appContext) }

    val preferences by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = AppPreferences()
    )
    var installedThemes by remember { mutableStateOf<List<CustomThemeSpec>>(emptyList()) }
    var installedFonts by remember { mutableStateOf<List<InstalledFontInfo>>(emptyList()) }

    LaunchedEffect(preferences.activeCustomThemeId, preferences.activeUiFontId, preferences.activeMonoFontId) {
        themeRepo.ensureStarterThemes()
        installedThemes = themeRepo.loadInstalledThemes()
        installedFonts = fontRepo.loadInstalledFonts()
    }

    val activeCustomTheme = remember(preferences.activeCustomThemeId, installedThemes) {
        val id = preferences.activeCustomThemeId
        if (id.isBlank()) null else installedThemes.firstOrNull { it.id == id }
    }

    val systemDark = isSystemInDarkTheme()
    val woodParchment = activeCustomTheme == null && preferences.themeMode == ThemeMode.WOOD_PARCHMENT
    val darkWood = activeCustomTheme == null && preferences.themeMode == ThemeMode.DARK_WOOD
    val amoledBlack = activeCustomTheme == null && preferences.themeMode == ThemeMode.AMOLED
    val darkTheme = activeCustomTheme?.isDark ?: when (preferences.themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED, ThemeMode.DARK_WOOD -> true
        ThemeMode.LIGHT, ThemeMode.WOOD_PARCHMENT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val effectiveUiFontId = preferences.activeUiFontId.ifBlank { activeCustomTheme?.uiFontId.orEmpty() }
    val effectiveMonoFontId = preferences.activeMonoFontId.ifBlank { activeCustomTheme?.monoFontId.orEmpty() }
    val uiFontFamily = remember(effectiveUiFontId, installedFonts) {
        fontRepo.resolveFontFamily(effectiveUiFontId, InterFontFamily)
    }
    val monoFontFamily = remember(effectiveMonoFontId, installedFonts) {
        fontRepo.resolveFontFamily(effectiveMonoFontId, JetBrainsMonoFontFamily)
    }

    val activity = remember(context) { context.findComponentActivity() }
    LaunchedEffect(activity, darkTheme) {
        activity ?: return@LaunchedEffect
        val style = if (darkTheme) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    PaneVaultTheme(
        darkTheme = darkTheme,
        amoledBlack = amoledBlack,
        woodParchment = woodParchment,
        darkWood = darkWood,
        customTheme = activeCustomTheme,
        uiFontFamily = uiFontFamily,
        monoFontFamily = monoFontFamily,
        uiFontScale = preferences.uiFontScale,
        fileListFontScale = preferences.fileListFontScale,
        content = content
    )
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
