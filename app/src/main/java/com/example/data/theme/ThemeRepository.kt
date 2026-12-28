package com.example.data.theme

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

/**
 * Manages user-created and imported `.pvtheme` files with full support for:
 * - Solid color or image backgrounds (with optional embedded base64 wallpaper for single-file portability)
 * - Liquid glass translucency, blur, specular rim borders, and corner radius
 * - TTF/OTF font bindings
 */
class ThemeRepository(private val context: Context) {

    companion object {
        const val EXTENSION = ".pvtheme"
        const val CURRENT_SCHEMA_VERSION = 4
        private const val MAX_THEME_FILE_BYTES = 3L * 1024L * 1024L // 3 MB (allows embedded wallpaper)
        private const val MAX_WALLPAPER_EMBED_BYTES = 1500L * 1024L // 1.5 MB embed cap
        private const val MAX_WALLPAPER_COPY_BYTES = 12L * 1024L * 1024L // 12 MB local copy cap
        private val ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{2,80}$")
        private const val SEED_MARKER = ".panevault_themes_seeded_v6"
        private const val LEGACY_REMOVED_THEME_ID = "ios_27_glassy"

        fun isThemeFileName(name: String): Boolean =
            name.lowercase(Locale.ROOT).endsWith(EXTENSION)
    }

    val workspaceThemesDir: File
        get() = File(context.filesDir, "DPF/Themes").apply { mkdirs() }

    private val installedThemesDir: File
        get() = File(context.filesDir, ".installed_themes").apply { mkdirs() }

    private val wallpapersDir: File
        get() = File(installedThemesDir, "wallpapers").apply { mkdirs() }

    suspend fun ensureStarterThemes() = withContext(Dispatchers.IO) {
        // Purge removed legacy iOS 27 theme files if present from earlier installs
        File(installedThemesDir, "$LEGACY_REMOVED_THEME_ID$EXTENSION").takeIf { it.exists() }?.delete()
        File(workspaceThemesDir, "ios_27_glassy$EXTENSION").takeIf { it.exists() }?.delete()

        val marker = File(installedThemesDir, SEED_MARKER)
        if (marker.exists()) return@withContext

        buildStarterThemes().forEach { spec ->
            val installedFile = File(installedThemesDir, "${spec.id}$EXTENSION")
            installedFile.writeText(spec.toJsonString(), Charsets.UTF_8)
            val exportedSample = File(workspaceThemesDir, "${slugifyFileName(spec.name)}$EXTENSION")
            exportedSample.writeText(spec.toJsonString(), Charsets.UTF_8)
        }
        marker.writeText("ok")
    }

    suspend fun loadInstalledThemes(): List<CustomThemeSpec> = withContext(Dispatchers.IO) {
        val files = installedThemesDir.listFiles()?.filter {
            it.isFile && it.name.endsWith(EXTENSION, ignoreCase = true)
        } ?: return@withContext emptyList()

        files.mapNotNull { file ->
            if (file.nameWithoutExtension == LEGACY_REMOVED_THEME_ID) return@mapNotNull null
            if (file.length() > MAX_THEME_FILE_BYTES) return@mapNotNull null
            runCatching {
                val builtIn = file.nameWithoutExtension in builtInIds()
                parseThemeJson(file.readText(Charsets.UTF_8), isBuiltIn = builtIn)
            }.getOrNull()
        }.sortedWith(
            compareByDescending<CustomThemeSpec> { it.id == "amoled_black" }
                .thenBy { !it.isBuiltIn }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }

    suspend fun importWallpaperFromUri(uri: Uri, themeIdHint: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot read selected image")
                val bytes = stream.use { readBounded(it, MAX_WALLPAPER_COPY_BYTES) }
                val safeName = "${sanitizeId(themeIdHint)}_${System.currentTimeMillis() % 100000}.jpg"
                val dest = File(wallpapersDir, safeName)
                verifyInsideDir(dest, wallpapersDir)
                FileOutputStream(dest).use { it.write(bytes) }
                dest.absolutePath
            }
        }

    suspend fun saveCustomTheme(spec: CustomThemeSpec): Result<CustomThemeSpec> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitizedId = sanitizeId(spec.id.ifBlank { spec.name })
            val cleaned = spec.copy(
                id = sanitizedId,
                name = spec.name.trim().ifBlank { "Untitled Theme" }.take(60),
                author = spec.author.trim().ifBlank { "User" }.take(40),
                description = spec.description.trim().take(200),
                isBuiltIn = false
            )
            val json = cleaned.toJsonString()
            val validated = parseThemeJson(json, isBuiltIn = false)
            val target = File(installedThemesDir, "${validated.id}$EXTENSION")
            verifyInsideDir(target, installedThemesDir)
            target.writeText(validated.toJsonString(), Charsets.UTF_8)
            validated
        }
    }

    fun buildPortableJson(spec: CustomThemeSpec): String {
        val embedBase64 = if (
            spec.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE &&
            spec.backgroundImageRef.isNotBlank() &&
            !spec.backgroundImageRef.startsWith("builtin:")
        ) {
            val imgFile = File(spec.backgroundImageRef)
            if (imgFile.exists() && imgFile.isFile && imgFile.length() in 1..MAX_WALLPAPER_EMBED_BYTES) {
                runCatching {
                    Base64.encodeToString(imgFile.readBytes(), Base64.NO_WRAP)
                }.getOrNull()
            } else null
        } else null
        return spec.toJsonString(embeddedWallpaperBase64 = embedBase64)
    }

    suspend fun exportThemeToWorkspace(spec: CustomThemeSpec): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "${slugifyFileName(spec.name)}$EXTENSION"
            val target = File(workspaceThemesDir, fileName)
            verifyInsideDir(target, workspaceThemesDir)
            target.writeText(buildPortableJson(spec), Charsets.UTF_8)
            target
        }
    }

    suspend fun exportThemeToUri(spec: CustomThemeSpec, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri, "wt")
                ?: throw IllegalStateException("Cannot write to selected destination")
            out.use { it.write(buildPortableJson(spec).toByteArray(Charsets.UTF_8)) }
        }
    }

    suspend fun importThemeFromFile(file: File): Result<CustomThemeSpec> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || !file.canRead()) {
                throw IllegalArgumentException("Cannot read theme file")
            }
            if (file.length() > MAX_THEME_FILE_BYTES) {
                throw SecurityException("Theme file exceeds 3 MB safety limit")
            }
            val parsed = parseThemeJson(file.readText(Charsets.UTF_8), isBuiltIn = false)
            val dest = File(installedThemesDir, "${parsed.id}$EXTENSION")
            verifyInsideDir(dest, installedThemesDir)
            dest.writeText(parsed.toJsonString(), Charsets.UTF_8)
            parsed
        }
    }

    suspend fun importThemeFromUri(uri: Uri): Result<CustomThemeSpec> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected theme file")
            val bytes = stream.use { readBounded(it, MAX_THEME_FILE_BYTES) }
            val parsed = parseThemeJson(bytes.toString(Charsets.UTF_8), isBuiltIn = false)
            val dest = File(installedThemesDir, "${parsed.id}$EXTENSION")
            verifyInsideDir(dest, installedThemesDir)
            dest.writeText(parsed.toJsonString(), Charsets.UTF_8)
            parsed
        }
    }

    suspend fun deleteTheme(themeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(ID_REGEX.matches(themeId) && !themeId.contains("..")) { "Invalid theme identifier" }
            val target = File(installedThemesDir, "$themeId$EXTENSION")
            verifyInsideDir(target, installedThemesDir)
            if (target.exists()) target.delete()
        }
    }

    private fun parseThemeJson(rawJson: String, isBuiltIn: Boolean): CustomThemeSpec {
        val root = JSONObject(rawJson)
        val format = root.optString("format", "panevault-theme")
        require(format == "panevault-theme") {
            "Unrecognized theme format \"$format\". Expected \"panevault-theme\"."
        }
        val schemaVersion = root.optInt("schemaVersion", 1)
        require(schemaVersion in 1..CURRENT_SCHEMA_VERSION) {
            "Unsupported theme schemaVersion ($schemaVersion). Max supported: $CURRENT_SCHEMA_VERSION."
        }

        val name = root.optString("name").trim().ifBlank { "Imported Theme" }.take(60)
        val rawId = root.optString("id").trim().ifBlank { slugifyFileName(name) }
        val id = sanitizeId(rawId)
        val isDark = root.optBoolean("isDark", true)
        val base = if (isDark) CustomThemeSpec.defaultDarkBase(id, name) else CustomThemeSpec.defaultLightBase(id, name)
        val colors = root.optJSONObject("colors") ?: JSONObject()

        fun color(key: String, fallback: String): String =
            CustomThemeSpec.normalizeHex(colors.optString(key, fallback), fallback)

        // Background section (schemaVersion 2)
        val bgObj = root.optJSONObject("background")
        val bgMode = bgObj?.optString("mode", CustomThemeSpec.BG_MODE_COLOR)
            ?.takeIf { it == CustomThemeSpec.BG_MODE_IMAGE || it == CustomThemeSpec.BG_MODE_COLOR }
            ?: CustomThemeSpec.BG_MODE_COLOR
        val rawImgRef = bgObj?.optString("imageRef").orEmpty()
        val embeddedBase64 = bgObj?.optString("embeddedBase64").orEmpty()
        val resolvedImgRef = when {
            embeddedBase64.isNotBlank() -> {
                runCatching {
                    val decoded = Base64.decode(embeddedBase64, Base64.DEFAULT)
                    if (decoded.size > MAX_WALLPAPER_EMBED_BYTES) throw SecurityException("Embedded wallpaper too large")
                    val imgFile = File(wallpapersDir, "${id}_embedded.jpg")
                    verifyInsideDir(imgFile, wallpapersDir)
                    imgFile.writeBytes(decoded)
                    imgFile.absolutePath
                }.getOrDefault("")
            }
            rawImgRef.startsWith("builtin:") -> rawImgRef
            rawImgRef.isNotBlank() -> {
                val f = File(rawImgRef)
                if (f.exists() && f.canonicalPath.startsWith(context.filesDir.canonicalPath + File.separator)) {
                    f.absolutePath
                } else ""
            }
            else -> ""
        }
        val bgScrim = (bgObj?.optDouble("scrimAlpha", base.backgroundScrimAlpha.toDouble()) ?: base.backgroundScrimAlpha.toDouble())
            .toFloat().coerceIn(0f, 0.90f)
        val bgBlur = (bgObj?.optDouble("blurDp", base.backgroundBlurDp.toDouble()) ?: base.backgroundBlurDp.toDouble())
            .toFloat().coerceIn(0f, 28f)
        val ambientVignette = (bgObj?.optDouble("ambientVignetteAlpha", 0.0) ?: 0.0)
            .toFloat().coerceIn(0f, 0.65f)
        val warmTint = (bgObj?.optDouble("warmTintAlpha", 0.0) ?: 0.0)
            .toFloat().coerceIn(0f, 0.35f)

        // Glass section (schemaVersion 2)
        val glassObj = root.optJSONObject("glass")
        val glassEnabled = glassObj?.optBoolean("enabled", false) ?: false
        val surfaceAlpha = (glassObj?.optDouble("surfaceAlpha", if (glassEnabled) 0.45 else 1.0) ?: 1.0)
            .toFloat().coerceIn(0.20f, 1.0f)
        val chromeAlpha = (glassObj?.optDouble("chromeAlpha", if (glassEnabled) 0.50 else 1.0) ?: 1.0)
            .toFloat().coerceIn(0.25f, 1.0f)
        val headerAlpha = (glassObj?.optDouble("headerAlpha", if (glassEnabled) 0.52 else 1.0) ?: 1.0)
            .toFloat().coerceIn(0.25f, 1.0f)
        val glassBorderHex = CustomThemeSpec.normalizeHex(
            glassObj?.optString("borderHex", "#FFFFFF") ?: "#FFFFFF",
            "#FFFFFF"
        )
        val glassBorderAlpha = (glassObj?.optDouble("borderAlpha", 0.34) ?: 0.34)
            .toFloat().coerceIn(0f, 0.85f)
        val cornerRadiusDp = (glassObj?.optDouble("cornerRadiusDp", 12.0) ?: 12.0)
            .toFloat().coerceIn(6f, 26f)

        // Fonts section (schemaVersion 2)
        val fontsObj = root.optJSONObject("fonts")
        val uiFontId = fontsObj?.optString("uiFontId", FontRepository.BUILTIN_DEFAULT)
            ?.ifBlank { FontRepository.BUILTIN_DEFAULT } ?: FontRepository.BUILTIN_DEFAULT
        val monoFontId = fontsObj?.optString("monoFontId", FontRepository.BUILTIN_DEFAULT)
            ?.ifBlank { FontRepository.BUILTIN_DEFAULT } ?: FontRepository.BUILTIN_DEFAULT

        return CustomThemeSpec(
            id = id,
            name = name,
            author = root.optString("author", "Community").trim().take(40).ifBlank { "Community" },
            description = root.optString("description", "").trim().take(200),
            version = root.optString("version", "3.0.0").trim().take(16).ifBlank { "3.0.0" },
            isDark = isDark,
            primary = color("primary", base.primary),
            secondary = color("secondary", base.secondary),
            tertiary = color("tertiary", base.tertiary),
            error = color("error", base.error),
            background = color("background", base.background),
            surface = color("surface", base.surface),
            surfaceVariant = color("surfaceVariant", base.surfaceVariant),
            onBackground = color("onBackground", base.onBackground),
            onSurface = color("onSurface", base.onSurface),
            onSurfaceVariant = color("onSurfaceVariant", base.onSurfaceVariant),
            outline = color("outline", base.outline),
            activePaneBorder = color("activePaneBorder", color("primary", base.activePaneBorder)),
            activePaneHeader = color("activePaneHeader", base.activePaneHeader),
            treeLineColor = color("treeLineColor", base.treeLineColor),
            folderColor = color("folderColor", base.folderColor),
            imageColor = color("imageColor", base.imageColor),
            videoColor = color("videoColor", base.videoColor),
            audioColor = color("audioColor", base.audioColor),
            archiveColor = color("archiveColor", base.archiveColor),
            codeColor = color("codeColor", base.codeColor),
            pdfColor = color("pdfColor", base.pdfColor),
            systemColor = color("systemColor", base.systemColor),
            workingFolderHighlight = color("workingFolderHighlight", color("primary", base.workingFolderHighlight)),
            contextMenuBg = color("contextMenuBg", color("surfaceVariant", base.contextMenuBg)),
            progressAccent = color("progressAccent", color("primary", base.progressAccent)),
            hexEditorBg = color("hexEditorBg", color("background", base.hexEditorBg)),
            hexEditorAccent = color("hexEditorAccent", color("secondary", base.hexEditorAccent)),
            diskMapTint = color("diskMapTint", color("primary", base.diskMapTint)),
            musicPlayerAccent = color("musicPlayerAccent", color("audioColor", base.musicPlayerAccent)),
            videoControlsAccent = color("videoControlsAccent", color("videoColor", base.videoControlsAccent)),
            badgeAccent = color("badgeAccent", color("primary", base.badgeAccent)),
            backgroundMode = if (bgMode == CustomThemeSpec.BG_MODE_IMAGE && resolvedImgRef.isNotBlank()) {
                CustomThemeSpec.BG_MODE_IMAGE
            } else {
                CustomThemeSpec.BG_MODE_COLOR
            },
            backgroundImageRef = resolvedImgRef,
            backgroundScrimAlpha = bgScrim,
            backgroundBlurDp = bgBlur,
            ambientVignetteAlpha = ambientVignette,
            warmTintAlpha = warmTint,
            glassEnabled = glassEnabled,
            surfaceAlpha = surfaceAlpha,
            chromeAlpha = chromeAlpha,
            headerAlpha = headerAlpha,
            glassBorderHex = glassBorderHex,
            glassBorderAlpha = glassBorderAlpha,
            cornerRadiusDp = cornerRadiusDp,
            uiFontId = uiFontId,
            monoFontId = monoFontId,
            isBuiltIn = isBuiltIn
        )
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw SecurityException("File exceeds safety size limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun verifyInsideDir(target: File, dir: File) {
        if (!target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
            throw SecurityException("Blocked invalid theme path")
        }
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim('.', '_', '-')
            .take(70)
        return if (cleaned.length >= 3 && ID_REGEX.matches(cleaned)) cleaned else "theme_${System.currentTimeMillis()}"
    }

    fun slugifyFileName(name: String): String {
        val s = name.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(48)
        return s.ifBlank { "custom_theme" }
    }

    private fun builtInIds(): Set<String> = buildStarterThemes().map { it.id }.toSet()

    private fun buildStarterThemes(): List<CustomThemeSpec> = listOf(
        CustomThemeSpec.amoledBlack(),
        CustomThemeSpec(
            id = "cobalt_vault",
            name = "Cobalt Vault",
            author = "PaneVault",
            description = "Deep midnight navy with crisp amber folders and electric cyan accents.",
            isDark = true,
            primary = "#38BDF8",
            secondary = "#4ADE80",
            tertiary = "#FBBF24",
            error = "#FB7185",
            background = "#060B18",
            surface = "#0D1528",
            surfaceVariant = "#16213A",
            onBackground = "#E2E8F0",
            onSurface = "#F1F5F9",
            onSurfaceVariant = "#94A3B8",
            outline = "#2C3E63",
            activePaneBorder = "#38BDF8",
            activePaneHeader = "#142B4F",
            treeLineColor = "#3B5580",
            folderColor = "#F59E0B",
            imageColor = "#2DD4BF",
            videoColor = "#F472B6",
            audioColor = "#A78BFA",
            archiveColor = "#FBBF24",
            codeColor = "#4ADE80",
            pdfColor = "#FB7185",
            systemColor = "#FB923C",
            workingFolderHighlight = "#38BDF8",
            contextMenuBg = "#131F36",
            progressAccent = "#38BDF8",
            hexEditorBg = "#070D1A",
            hexEditorAccent = "#2DD4BF",
            diskMapTint = "#38BDF8",
            musicPlayerAccent = "#A78BFA",
            videoControlsAccent = "#F472B6",
            badgeAccent = "#38BDF8",
            cornerRadiusDp = 8f,
            isBuiltIn = true
        ),
        CustomThemeSpec(
            id = "nordic_slate",
            name = "Nordic Slate",
            author = "PaneVault",
            description = "Calm Arctic blue-grey palette designed for long dual-pane sessions.",
            isDark = true,
            primary = "#88C0D0",
            secondary = "#A3BE8C",
            tertiary = "#EBCB8B",
            error = "#BF616A",
            background = "#242933",
            surface = "#2E3440",
            surfaceVariant = "#3B4252",
            onBackground = "#ECEFF4",
            onSurface = "#ECEFF4",
            onSurfaceVariant = "#D8DEE9",
            outline = "#4C566A",
            activePaneBorder = "#88C0D0",
            activePaneHeader = "#39485C",
            treeLineColor = "#4C566A",
            folderColor = "#EBCB8B",
            imageColor = "#8FBCBB",
            videoColor = "#B48EAD",
            audioColor = "#81A1C1",
            archiveColor = "#D08770",
            codeColor = "#A3BE8C",
            pdfColor = "#BF616A",
            systemColor = "#D08770",
            workingFolderHighlight = "#88C0D0",
            contextMenuBg = "#353C4B",
            progressAccent = "#88C0D0",
            hexEditorBg = "#242933",
            hexEditorAccent = "#8FBCBB",
            diskMapTint = "#81A1C1",
            musicPlayerAccent = "#B48EAD",
            videoControlsAccent = "#BF616A",
            badgeAccent = "#88C0D0",
            cornerRadiusDp = 12f,
            isBuiltIn = true
        ),
        CustomThemeSpec(
            id = "emerald_terminal",
            name = "Emerald Terminal",
            author = "PaneVault",
            description = "High-contrast obsidian console accented with phosphor emerald green.",
            isDark = true,
            primary = "#10B981",
            secondary = "#22D3EE",
            tertiary = "#FACC15",
            error = "#F43F5E",
            background = "#050A07",
            surface = "#0B140F",
            surfaceVariant = "#122119",
            onBackground = "#D1FAE5",
            onSurface = "#ECFDF5",
            onSurfaceVariant = "#6EE7B7",
            outline = "#1E3A2A",
            activePaneBorder = "#10B981",
            activePaneHeader = "#0F2E20",
            treeLineColor = "#1F6F4E",
            folderColor = "#34D399",
            imageColor = "#22D3EE",
            videoColor = "#E879F9",
            audioColor = "#A3E635",
            archiveColor = "#FACC15",
            codeColor = "#10B981",
            pdfColor = "#FB7185",
            systemColor = "#F59E0B",
            workingFolderHighlight = "#10B981",
            contextMenuBg = "#102018",
            progressAccent = "#34D399",
            hexEditorBg = "#050A07",
            hexEditorAccent = "#22D3EE",
            diskMapTint = "#10B981",
            musicPlayerAccent = "#A3E635",
            videoControlsAccent = "#E879F9",
            badgeAccent = "#34D399",
            cornerRadiusDp = 6f,
            uiFontId = FontRepository.BUILTIN_JETBRAINS_MONO,
            monoFontId = FontRepository.BUILTIN_JETBRAINS_MONO,
            isBuiltIn = true
        ),
        CustomThemeSpec(
            id = "solarized_paper",
            name = "Solarized Paper",
            author = "PaneVault",
            description = "Warm low-glare daylight theme with balanced sepia paper contrast.",
            isDark = false,
            primary = "#268BD2",
            secondary = "#2AA198",
            tertiary = "#B58900",
            error = "#DC322F",
            background = "#EEE8D5",
            surface = "#FDF6E3",
            surfaceVariant = "#E6DFCB",
            onBackground = "#073642",
            onSurface = "#073642",
            onSurfaceVariant = "#586E75",
            outline = "#93A1A1",
            activePaneBorder = "#268BD2",
            activePaneHeader = "#D6E8F0",
            treeLineColor = "#93A1A1",
            folderColor = "#B58900",
            imageColor = "#2AA198",
            videoColor = "#D33682",
            audioColor = "#6C71C4",
            archiveColor = "#CB4B16",
            codeColor = "#859900",
            pdfColor = "#DC322F",
            systemColor = "#CB4B16",
            workingFolderHighlight = "#268BD2",
            contextMenuBg = "#F5EEDB",
            progressAccent = "#268BD2",
            hexEditorBg = "#FDF6E3",
            hexEditorAccent = "#2AA198",
            diskMapTint = "#268BD2",
            musicPlayerAccent = "#6C71C4",
            videoControlsAccent = "#D33682",
            badgeAccent = "#268BD2",
            cornerRadiusDp = 12f,
            isBuiltIn = true
        ),
        CustomThemeSpec(
            id = "wooden_study",
            name = "Wooden Study",
            author = "PaneVault",
            description = "Warm walnut wood, aged parchment vellum, book-cloth sage, and quiet stillness.",
            isDark = false,
            primary = "#5D3A1A",
            secondary = "#4B5D44",
            tertiary = "#9C6B21",
            error = "#8C2D25",
            background = "#F2E7D0",
            surface = "#FAF3E3",
            surfaceVariant = "#E8D9BD",
            onBackground = "#2C1D11",
            onSurface = "#2C1D11",
            onSurfaceVariant = "#6B533B",
            outline = "#BFA885",
            activePaneBorder = "#5D3A1A",
            activePaneHeader = "#E6D3B8",
            treeLineColor = "#BFA885",
            folderColor = "#8A5323",
            imageColor = "#3B6E6B",
            videoColor = "#7A3E52",
            audioColor = "#485175",
            archiveColor = "#A66A1E",
            codeColor = "#3F6338",
            pdfColor = "#94322B",
            systemColor = "#9B4A23",
            workingFolderHighlight = "#5D3A1A",
            contextMenuBg = "#FAF3E3",
            progressAccent = "#9C6B21",
            hexEditorBg = "#FAF3E3",
            hexEditorAccent = "#3B6E6B",
            diskMapTint = "#8A5323",
            musicPlayerAccent = "#485175",
            videoControlsAccent = "#5D3A1A",
            badgeAccent = "#9C6B21",
            backgroundMode = CustomThemeSpec.BG_MODE_IMAGE,
            backgroundImageRef = CustomThemeSpec.BG_BUILTIN_PARCHMENT,
            backgroundScrimAlpha = 0.24f,
            backgroundBlurDp = 0f,
            ambientVignetteAlpha = 0.16f,
            warmTintAlpha = 0.06f,
            glassEnabled = true,
            surfaceAlpha = 0.84f,
            chromeAlpha = 0.90f,
            headerAlpha = 0.88f,
            glassBorderHex = "#C4AE8B",
            glassBorderAlpha = 0.42f,
            cornerRadiusDp = 10f,
            isBuiltIn = true
        ),
        CustomThemeSpec(
            id = "dark_wooden_study",
            name = "Dark Wooden Study",
            author = "PaneVault",
            description = "Candlelit mahogany & dark walnut study with antique brass, sage cloth, and espresso vellum.",
            isDark = true,
            primary = "#D4A55D",
            secondary = "#96AE89",
            tertiary = "#C9845B",
            error = "#D96F66",
            background = "#140E0A",
            surface = "#1D1510",
            surfaceVariant = "#261C15",
            onBackground = "#F0E4CE",
            onSurface = "#F0E4CE",
            onSurfaceVariant = "#B5A189",
            outline = "#544030",
            activePaneBorder = "#D4A55D",
            activePaneHeader = "#3E291A",
            treeLineColor = "#544030",
            folderColor = "#D4A054",
            imageColor = "#72ACA6",
            videoColor = "#C47A8F",
            audioColor = "#909AC4",
            archiveColor = "#C98C47",
            codeColor = "#8AA87A",
            pdfColor = "#D16D65",
            systemColor = "#D1865A",
            workingFolderHighlight = "#D4A55D",
            contextMenuBg = "#221812",
            progressAccent = "#D4A55D",
            hexEditorBg = "#140E0A",
            hexEditorAccent = "#72ACA6",
            diskMapTint = "#D4A054",
            musicPlayerAccent = "#D4A55D",
            videoControlsAccent = "#C9845B",
            badgeAccent = "#D4A55D",
            backgroundMode = CustomThemeSpec.BG_MODE_IMAGE,
            backgroundImageRef = CustomThemeSpec.BG_BUILTIN_DARK_WOOD,
            backgroundScrimAlpha = 0.28f,
            backgroundBlurDp = 0f,
            ambientVignetteAlpha = 0.34f,
            warmTintAlpha = 0.08f,
            glassEnabled = true,
            surfaceAlpha = 0.80f,
            chromeAlpha = 0.88f,
            headerAlpha = 0.86f,
            glassBorderHex = "#B58D54",
            glassBorderAlpha = 0.34f,
            cornerRadiusDp = 10f,
            isBuiltIn = true
        )
    )
}
