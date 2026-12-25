package com.example.data.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/**
 * Portable custom theme specification saved and shared as a `.pvtheme` UTF-8 JSON file.
 * Supports full color theming, color or image backgrounds, liquid-glass translucency & blur,
 * custom corner radii, tree guide lines, and TTF/OTF font references.
 */
@Immutable
data class CustomThemeSpec(
    val id: String,
    val name: String,
    val author: String = "User",
    val description: String = "",
    val version: String = "3.0.0",
    val isDark: Boolean = true,
    // Core Material 3 colors
    val primary: String = "#60A5FA",
    val secondary: String = "#34D399",
    val tertiary: String = "#FBBF24",
    val error: String = "#F87171",
    val background: String = "#090D14",
    val surface: String = "#111722",
    val surfaceVariant: String = "#192231",
    val onBackground: String = "#F1F5F9",
    val onSurface: String = "#F1F5F9",
    val onSurfaceVariant: String = "#94A3B8",
    val outline: String = "#334155",
    // PaneVault commander & file category colors
    val activePaneBorder: String = "#60A5FA",
    val activePaneHeader: String = "#172B4D",
    val treeLineColor: String = "#475569",
    val folderColor: String = "#FBBF24",
    val imageColor: String = "#2DD4BF",
    val videoColor: String = "#F472B6",
    val audioColor: String = "#A78BFA",
    val archiveColor: String = "#FBBF24",
    val codeColor: String = "#34D399",
    val pdfColor: String = "#F87171",
    val systemColor: String = "#FB923C",
    // Workspace, Tools & Media colors (schemaVersion 3)
    val workingFolderHighlight: String = "#38BDF8",
    val contextMenuBg: String = "#162033",
    val progressAccent: String = "#38BDF8",
    val hexEditorBg: String = "#0B1120",
    val hexEditorAccent: String = "#22D3EE",
    val diskMapTint: String = "#60A5FA",
    val musicPlayerAccent: String = "#A78BFA",
    val videoControlsAccent: String = "#F472B6",
    val badgeAccent: String = "#38BDF8",
    // Background & Glass styling
    val backgroundMode: String = BG_MODE_COLOR, // "color" or "image"
    val backgroundImageRef: String = "",        // "builtin:ios27_glass", "builtin:studio_landscape", or local file path
    val backgroundScrimAlpha: Float = 0.25f,    // 0.0..0.90 tint scrim over image background
    val backgroundBlurDp: Float = 0f,           // 0..28dp live blur (Android 12+)
    val glassEnabled: Boolean = false,
    val surfaceAlpha: Float = 1.0f,             // 0.20..1.00 pane/card opacity
    val chromeAlpha: Float = 1.0f,              // 0.25..1.00 top/bottom bars opacity
    val headerAlpha: Float = 1.0f,              // 0.25..1.00 pane header opacity
    val glassBorderHex: String = "#FFFFFF",
    val glassBorderAlpha: Float = 0.32f,        // 0.0..0.85 rim specular opacity
    val cornerRadiusDp: Float = 12f,            // 6..26dp
    // Fonts (TTF/OTF or built-in IDs)
    val uiFontId: String = FontRepository.BUILTIN_DEFAULT,
    val monoFontId: String = FontRepository.BUILTIN_DEFAULT,
    val isBuiltIn: Boolean = false
) {
    fun toJsonString(embeddedWallpaperBase64: String? = null): String {
        val colors = JSONObject().apply {
            put("primary", primary)
            put("secondary", secondary)
            put("tertiary", tertiary)
            put("error", error)
            put("background", background)
            put("surface", surface)
            put("surfaceVariant", surfaceVariant)
            put("onBackground", onBackground)
            put("onSurface", onSurface)
            put("onSurfaceVariant", onSurfaceVariant)
            put("outline", outline)
            put("activePaneBorder", activePaneBorder)
            put("activePaneHeader", activePaneHeader)
            put("treeLineColor", treeLineColor)
            put("folderColor", folderColor)
            put("imageColor", imageColor)
            put("videoColor", videoColor)
            put("audioColor", audioColor)
            put("archiveColor", archiveColor)
            put("codeColor", codeColor)
            put("pdfColor", pdfColor)
            put("systemColor", systemColor)
            put("workingFolderHighlight", workingFolderHighlight)
            put("contextMenuBg", contextMenuBg)
            put("progressAccent", progressAccent)
            put("hexEditorBg", hexEditorBg)
            put("hexEditorAccent", hexEditorAccent)
            put("diskMapTint", diskMapTint)
            put("musicPlayerAccent", musicPlayerAccent)
            put("videoControlsAccent", videoControlsAccent)
            put("badgeAccent", badgeAccent)
        }
        val bgObj = JSONObject().apply {
            put("mode", backgroundMode)
            put("imageRef", if (embeddedWallpaperBase64 != null) "embedded:wallpaper" else backgroundImageRef)
            put("scrimAlpha", backgroundScrimAlpha.toDouble())
            put("blurDp", backgroundBlurDp.toDouble())
            if (embeddedWallpaperBase64 != null) {
                put("embeddedBase64", embeddedWallpaperBase64)
            }
        }
        val glassObj = JSONObject().apply {
            put("enabled", glassEnabled)
            put("surfaceAlpha", surfaceAlpha.toDouble())
            put("chromeAlpha", chromeAlpha.toDouble())
            put("headerAlpha", headerAlpha.toDouble())
            put("borderHex", glassBorderHex)
            put("borderAlpha", glassBorderAlpha.toDouble())
            put("cornerRadiusDp", cornerRadiusDp.toDouble())
        }
        val fontsObj = JSONObject().apply {
            put("uiFontId", uiFontId)
            put("monoFontId", monoFontId)
        }
        return JSONObject().apply {
            put("format", "panevault-theme")
            put("schemaVersion", 3)
            put("id", id)
            put("name", name)
            put("author", author)
            put("description", description)
            put("version", version)
            put("isDark", isDark)
            put("colors", colors)
            put("background", bgObj)
            put("glass", glassObj)
            put("fonts", fontsObj)
        }.toString(2)
    }

    companion object {
        const val BG_MODE_COLOR = "color"
        const val BG_MODE_IMAGE = "image"
        const val BG_BUILTIN_IOS27 = "builtin:ios27_glass"
        const val BG_BUILTIN_STUDIO = "builtin:studio_landscape"

        val HEX_REGEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

        fun normalizeHex(raw: String, fallback: String): String {
            val trimmed = raw.trim().let { if (it.startsWith("#")) it else "#$it" }
            return if (HEX_REGEX.matches(trimmed)) {
                "#" + trimmed.removePrefix("#").uppercase()
            } else {
                fallback
            }
        }

        fun parseColorOrFallback(hex: String, fallback: Color): Color {
            val normalized = normalizeHex(hex, "")
            if (normalized.isEmpty()) return fallback
            return runCatching {
                Color(android.graphics.Color.parseColor(normalized))
            }.getOrDefault(fallback)
        }

        fun defaultDarkBase(id: String = "custom_dark", name: String = "Custom Dark"): CustomThemeSpec =
            CustomThemeSpec(id = id, name = name, isDark = true)

        fun defaultLightBase(id: String = "custom_light", name: String = "Custom Light"): CustomThemeSpec =
            CustomThemeSpec(
                id = id,
                name = name,
                isDark = false,
                primary = "#1D4ED8",
                secondary = "#047857",
                tertiary = "#B45309",
                error = "#DC2626",
                background = "#F1F5F9",
                surface = "#FFFFFF",
                surfaceVariant = "#E8EEF5",
                onBackground = "#0F172A",
                onSurface = "#0F172A",
                onSurfaceVariant = "#475569",
                outline = "#CBD5E1",
                activePaneBorder = "#1D4ED8",
                activePaneHeader = "#DBEAFE",
                treeLineColor = "#94A3B8",
                folderColor = "#D97706",
                imageColor = "#0D9488",
                videoColor = "#DB2777",
                audioColor = "#7C3AED",
                archiveColor = "#B45309",
                codeColor = "#059669",
                pdfColor = "#DC2626",
                systemColor = "#EA580C",
                workingFolderHighlight = "#2563EB",
                contextMenuBg = "#F8FAFC",
                progressAccent = "#1D4ED8",
                hexEditorBg = "#F8FAFC",
                hexEditorAccent = "#0284C7",
                diskMapTint = "#2563EB",
                musicPlayerAccent = "#7C3AED",
                videoControlsAccent = "#DB2777",
                badgeAccent = "#0284C7",
                glassBorderHex = "#FFFFFF"
            )

        fun ios27Glassy(): CustomThemeSpec = CustomThemeSpec(
            id = "ios_27_glassy",
            name = "iOS 27 Glassy",
            author = "PaneVault",
            description = "Translucent liquid-glass surfaces with luminous sapphire/lavender wallpaper, specular rims, soft blur, and rounded geometry.",
            version = "3.0.0",
            isDark = true,
            primary = "#7DD3FC",
            secondary = "#6EE7B7",
            tertiary = "#FDE68A",
            error = "#FDA4AF",
            background = "#0A1228",
            surface = "#13213D",
            surfaceVariant = "#1E3056",
            onBackground = "#F8FAFC",
            onSurface = "#F8FAFC",
            onSurfaceVariant = "#CBD5E1",
            outline = "#94A3B8",
            activePaneBorder = "#BAE6FD",
            activePaneHeader = "#1D3B6B",
            treeLineColor = "#7DD3FC",
            folderColor = "#FCD34D",
            imageColor = "#5EEAD4",
            videoColor = "#F9A8D4",
            audioColor = "#C4B5FD",
            archiveColor = "#FDE68A",
            codeColor = "#6EE7B7",
            pdfColor = "#FDA4AF",
            systemColor = "#FDBA74",
            workingFolderHighlight = "#7DD3FC",
            contextMenuBg = "#172747",
            progressAccent = "#38BDF8",
            hexEditorBg = "#0C152B",
            hexEditorAccent = "#67E8F9",
            diskMapTint = "#7DD3FC",
            musicPlayerAccent = "#C4B5FD",
            videoControlsAccent = "#F9A8D4",
            badgeAccent = "#7DD3FC",
            backgroundMode = BG_MODE_IMAGE,
            backgroundImageRef = BG_BUILTIN_IOS27,
            backgroundScrimAlpha = 0.22f,
            backgroundBlurDp = 10f,
            glassEnabled = true,
            surfaceAlpha = 0.42f,
            chromeAlpha = 0.48f,
            headerAlpha = 0.50f,
            glassBorderHex = "#FFFFFF",
            glassBorderAlpha = 0.36f,
            cornerRadiusDp = 20f,
            uiFontId = FontRepository.BUILTIN_SPACE_GROTESK,
            monoFontId = FontRepository.BUILTIN_JETBRAINS_MONO,
            isBuiltIn = true
        )
    }
}
