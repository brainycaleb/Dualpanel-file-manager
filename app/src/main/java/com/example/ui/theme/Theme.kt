package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.theme.CustomThemeSpec
import java.io.File

@Immutable
data class PaneVaultExtendedColors(
    val activePaneBorder: Color,
    val activePaneHeader: Color,
    val inactivePaneHeader: Color,
    val rootAccent: Color,
    val rootContainer: Color,
    val onRootContainer: Color,
    val folderColor: Color,
    val imageColor: Color,
    val videoColor: Color,
    val audioColor: Color,
    val archiveColor: Color,
    val codeColor: Color,
    val pdfColor: Color,
    val systemColor: Color,
    val treeLineColor: Color,
    val workingFolderHighlight: Color,
    val contextMenuBg: Color,
    val progressAccent: Color,
    val hexEditorBg: Color,
    val hexEditorAccent: Color,
    val diskMapTint: Color,
    val musicPlayerAccent: Color,
    val videoControlsAccent: Color,
    val badgeAccent: Color,
    val isDark: Boolean,
    val isAmoled: Boolean = false
)

@Immutable
data class PaneVaultVisualStyle(
    val isGlassEnabled: Boolean = false,
    val surfaceAlpha: Float = 1f,
    val chromeAlpha: Float = 1f,
    val headerAlpha: Float = 1f,
    val backgroundMode: String = CustomThemeSpec.BG_MODE_COLOR,
    val backgroundImageRef: String = "",
    val backgroundScrimAlpha: Float = 0.25f,
    val backgroundBlurDp: Dp = 0.dp,
    val glassBorderColor: Color = Color.White.copy(alpha = 0.30f),
    val cornerRadius: Dp = 12.dp,
    val monoFontFamily: FontFamily = JetBrainsMonoFontFamily,
    val uiFontScale: Float = 1f,
    val fileListFontScale: Float = 1f
)

val LocalPaneVaultColors = staticCompositionLocalOf {
    PaneVaultExtendedColors(
        activePaneBorder = CobaltPrimaryLight,
        activePaneHeader = CobaltContainerLight,
        inactivePaneHeader = SurfaceVariantLight,
        rootAccent = CrimsonErrorLight,
        rootContainer = CrimsonContainerLight,
        onRootContainer = OnCrimsonContainerLight,
        folderColor = CategoryFolderLight,
        imageColor = CategoryImageLight,
        videoColor = CategoryVideoLight,
        audioColor = CategoryAudioLight,
        archiveColor = CategoryArchiveLight,
        codeColor = CategoryCodeLight,
        pdfColor = CategoryPdfLight,
        systemColor = CategorySystemLight,
        treeLineColor = OutlineLight,
        workingFolderHighlight = CobaltPrimaryLight,
        contextMenuBg = SurfaceContainerHighLight,
        progressAccent = CobaltPrimaryLight,
        hexEditorBg = SurfaceLight,
        hexEditorAccent = CategoryImageLight,
        diskMapTint = CobaltPrimaryLight,
        musicPlayerAccent = CategoryAudioLight,
        videoControlsAccent = CategoryVideoLight,
        badgeAccent = CobaltPrimaryLight,
        isDark = false
    )
}

val LocalPaneVaultStyle = staticCompositionLocalOf { PaneVaultVisualStyle() }

fun resolveWallpaperModel(imageRef: String): Any? {
    return when (imageRef) {
        "" -> null
        CustomThemeSpec.BG_BUILTIN_STUDIO -> R.drawable.sample_studio_landscape_1798106314624
        else -> File(imageRef).takeIf { it.exists() && it.isFile }
    }
}

@Composable
fun ThemedWallpaperBackdrop(
    style: PaneVaultVisualStyle = LocalPaneVaultStyle.current,
    extraScrimBoost: Float = 0f
) {
    if (style.backgroundMode != CustomThemeSpec.BG_MODE_IMAGE) return
    val wallpaperModel = remember(style.backgroundImageRef) {
        resolveWallpaperModel(style.backgroundImageRef)
    } ?: return
    val context = LocalContext.current
    val request = remember(wallpaperModel) {
        ImageRequest.Builder(context)
            .data(wallpaperModel)
            .size(1080, 1920)
            .allowRgb565(true)
            .crossfade(true)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && style.backgroundBlurDp > 0.5.dp) {
                    Modifier.blur(style.backgroundBlurDp)
                } else {
                    Modifier
                }
            )
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                MaterialTheme.colorScheme.background.copy(
                    alpha = (style.backgroundScrimAlpha + extraScrimBoost).coerceIn(0.08f, 0.92f)
                )
            )
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = OnEmeraldDark,
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    error = CrimsonErrorDark,
    onError = OnCrimsonDark,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark,
    background = CanvasDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceVariantDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    outline = OutlineDark,
    outlineVariant = OutlineSubtleDark
)

private val AmoledColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltDark,
    primaryContainer = Color(0xFF0D1A2E),
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = OnEmeraldDark,
    secondaryContainer = Color(0xFF061E19),
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberDark,
    tertiaryContainer = Color(0xFF211504),
    onTertiaryContainer = OnAmberContainerDark,
    error = CrimsonErrorDark,
    onError = OnCrimsonDark,
    errorContainer = Color(0xFF24090D),
    onErrorContainer = OnCrimsonContainerDark,
    background = CanvasAmoled,
    onBackground = InkAmoled,
    surface = SurfaceAmoled,
    onSurface = InkAmoled,
    surfaceVariant = SurfaceVariantAmoled,
    onSurfaceVariant = InkMutedAmoled,
    surfaceContainerLowest = CanvasAmoled,
    surfaceContainerLow = SurfaceAmoled,
    surfaceContainer = SurfaceVariantAmoled,
    surfaceContainerHigh = SurfaceContainerHighAmoled,
    surfaceContainerHighest = Color(0xFF1A1A20),
    outline = OutlineAmoled,
    outlineVariant = OutlineSubtleAmoled
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = OnEmeraldContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    error = CrimsonErrorLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = OnCrimsonContainerLight,
    background = CanvasLight,
    onBackground = InkLight,
    surface = SurfaceLight,
    onSurface = InkLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkMutedLight,
    surfaceContainerLow = SurfaceLight,
    surfaceContainer = SurfaceVariantLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    outline = OutlineLight,
    outlineVariant = OutlineSubtleLight
)

fun contrastingInk(bg: Color): Color =
    if (bg.luminance() > 0.45f) Color(0xFF0B1220) else Color(0xFFF8FAFC)

private fun TextStyle.scaledBy(scale: Float): TextStyle {
    if (scale == 1f) return this
    return copy(
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale
    )
}

private fun buildTypographyWithFonts(
    uiFont: FontFamily?,
    monoFont: FontFamily?,
    uiScale: Float = 1f
): Typography {
    val base = PaneVaultTypography
    val safeScale = uiScale.coerceIn(0.8f, 1.45f)
    if (uiFont == null && monoFont == null && safeScale == 1f) return base
    val display = uiFont ?: SpaceGroteskFontFamily
    val body = uiFont ?: InterFontFamily
    val mono = monoFont ?: JetBrainsMonoFontFamily
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = display).scaledBy(safeScale),
        displayMedium = base.displayMedium.copy(fontFamily = display).scaledBy(safeScale),
        displaySmall = base.displaySmall.copy(fontFamily = display).scaledBy(safeScale),
        headlineLarge = base.headlineLarge.copy(fontFamily = display).scaledBy(safeScale),
        headlineMedium = base.headlineMedium.copy(fontFamily = display).scaledBy(safeScale),
        headlineSmall = base.headlineSmall.copy(fontFamily = display).scaledBy(safeScale),
        titleLarge = base.titleLarge.copy(fontFamily = display).scaledBy(safeScale),
        titleMedium = base.titleMedium.copy(fontFamily = body).scaledBy(safeScale),
        titleSmall = base.titleSmall.copy(fontFamily = body).scaledBy(safeScale),
        bodyLarge = base.bodyLarge.copy(fontFamily = body).scaledBy(safeScale),
        bodyMedium = base.bodyMedium.copy(fontFamily = body).scaledBy(safeScale),
        bodySmall = base.bodySmall.copy(fontFamily = body).scaledBy(safeScale),
        labelLarge = base.labelLarge.copy(fontFamily = body).scaledBy(safeScale),
        labelMedium = base.labelMedium.copy(fontFamily = mono).scaledBy(safeScale),
        labelSmall = base.labelSmall.copy(fontFamily = body).scaledBy(safeScale)
    )
}

@Composable
fun PaneVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledBlack: Boolean = false,
    customTheme: CustomThemeSpec? = null,
    uiFontFamily: FontFamily? = null,
    monoFontFamily: FontFamily? = null,
    uiFontScale: Float = 1f,
    fileListFontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val effectiveDark = customTheme?.isDark ?: (darkTheme || amoledBlack)
    val effectiveAmoled = if (customTheme != null) {
        customTheme.isDark && customTheme.background.equals("#000000", ignoreCase = true)
    } else {
        amoledBlack
    }
    val colorScheme = if (customTheme != null) {
        val baseFallback = when {
            effectiveAmoled -> AmoledColorScheme
            effectiveDark -> DarkColorScheme
            else -> LightColorScheme
        }
        val primary = CustomThemeSpec.parseColorOrFallback(customTheme.primary, baseFallback.primary)
        val secondary = CustomThemeSpec.parseColorOrFallback(customTheme.secondary, baseFallback.secondary)
        val tertiary = CustomThemeSpec.parseColorOrFallback(customTheme.tertiary, baseFallback.tertiary)
        val error = CustomThemeSpec.parseColorOrFallback(customTheme.error, baseFallback.error)
        val background = CustomThemeSpec.parseColorOrFallback(customTheme.background, baseFallback.background)
        val surface = CustomThemeSpec.parseColorOrFallback(customTheme.surface, baseFallback.surface)
        val surfaceVariant = CustomThemeSpec.parseColorOrFallback(customTheme.surfaceVariant, baseFallback.surfaceVariant)
        val onBackground = CustomThemeSpec.parseColorOrFallback(customTheme.onBackground, baseFallback.onBackground)
        val onSurface = CustomThemeSpec.parseColorOrFallback(customTheme.onSurface, baseFallback.onSurface)
        val onSurfaceVariant = CustomThemeSpec.parseColorOrFallback(customTheme.onSurfaceVariant, baseFallback.onSurfaceVariant)
        val outline = CustomThemeSpec.parseColorOrFallback(customTheme.outline, baseFallback.outline)
        val primaryContainer = lerp(surface, primary, if (effectiveDark) 0.30f else 0.16f)
        val secondaryContainer = lerp(surface, secondary, if (effectiveDark) 0.30f else 0.16f)
        val tertiaryContainer = lerp(surface, tertiary, if (effectiveDark) 0.30f else 0.18f)
        val errorContainer = lerp(surface, error, if (effectiveDark) 0.30f else 0.16f)

        if (effectiveDark) {
            darkColorScheme(
                primary = primary,
                onPrimary = contrastingInk(primary),
                primaryContainer = primaryContainer,
                onPrimaryContainer = contrastingInk(primaryContainer),
                secondary = secondary,
                onSecondary = contrastingInk(secondary),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = contrastingInk(secondaryContainer),
                tertiary = tertiary,
                onTertiary = contrastingInk(tertiary),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = contrastingInk(tertiaryContainer),
                error = error,
                onError = contrastingInk(error),
                errorContainer = errorContainer,
                onErrorContainer = contrastingInk(errorContainer),
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onSurface,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                surfaceContainerLowest = if (effectiveAmoled) Color.Black else background,
                surfaceContainerLow = surface,
                surfaceContainer = surfaceVariant,
                surfaceContainerHigh = lerp(surfaceVariant, onSurface, if (effectiveAmoled) 0.05f else 0.08f),
                surfaceContainerHighest = lerp(surfaceVariant, onSurface, if (effectiveAmoled) 0.10f else 0.14f),
                outline = outline,
                outlineVariant = lerp(surface, outline, 0.50f)
            )
        } else {
            lightColorScheme(
                primary = primary,
                onPrimary = contrastingInk(primary),
                primaryContainer = primaryContainer,
                onPrimaryContainer = contrastingInk(primaryContainer),
                secondary = secondary,
                onSecondary = contrastingInk(secondary),
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = contrastingInk(secondaryContainer),
                tertiary = tertiary,
                onTertiary = contrastingInk(tertiary),
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = contrastingInk(tertiaryContainer),
                error = error,
                onError = contrastingInk(error),
                errorContainer = errorContainer,
                onErrorContainer = contrastingInk(errorContainer),
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onSurface,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                surfaceContainerLow = surface,
                surfaceContainer = surfaceVariant,
                surfaceContainerHigh = lerp(surfaceVariant, outline, 0.35f),
                outline = outline,
                outlineVariant = lerp(surface, outline, 0.45f)
            )
        }
    } else if (effectiveAmoled) {
        AmoledColorScheme
    } else if (darkTheme) {
        DarkColorScheme
    } else {
        LightColorScheme
    }

    val extendedColors = if (customTheme != null) {
        val errorCol = CustomThemeSpec.parseColorOrFallback(
            customTheme.error,
            if (effectiveDark) CrimsonErrorDark else CrimsonErrorLight
        )
        val surfaceCol = CustomThemeSpec.parseColorOrFallback(
            customTheme.surface,
            if (effectiveDark) SurfaceDark else SurfaceLight
        )
        val rootContainer = lerp(surfaceCol, errorCol, if (effectiveDark) 0.30f else 0.16f)
        PaneVaultExtendedColors(
            activePaneBorder = CustomThemeSpec.parseColorOrFallback(customTheme.activePaneBorder, colorScheme.primary),
            activePaneHeader = CustomThemeSpec.parseColorOrFallback(customTheme.activePaneHeader, colorScheme.primaryContainer),
            inactivePaneHeader = colorScheme.surfaceVariant,
            rootAccent = errorCol,
            rootContainer = rootContainer,
            onRootContainer = contrastingInk(rootContainer),
            folderColor = CustomThemeSpec.parseColorOrFallback(customTheme.folderColor, colorScheme.tertiary),
            imageColor = CustomThemeSpec.parseColorOrFallback(customTheme.imageColor, colorScheme.secondary),
            videoColor = CustomThemeSpec.parseColorOrFallback(customTheme.videoColor, if (effectiveDark) CategoryVideoDark else CategoryVideoLight),
            audioColor = CustomThemeSpec.parseColorOrFallback(customTheme.audioColor, if (effectiveDark) CategoryAudioDark else CategoryAudioLight),
            archiveColor = CustomThemeSpec.parseColorOrFallback(customTheme.archiveColor, if (effectiveDark) CategoryArchiveDark else CategoryArchiveLight),
            codeColor = CustomThemeSpec.parseColorOrFallback(customTheme.codeColor, if (effectiveDark) CategoryCodeDark else CategoryCodeLight),
            pdfColor = CustomThemeSpec.parseColorOrFallback(customTheme.pdfColor, if (effectiveDark) CategoryPdfDark else CategoryPdfLight),
            systemColor = CustomThemeSpec.parseColorOrFallback(customTheme.systemColor, if (effectiveDark) CategorySystemDark else CategorySystemLight),
            treeLineColor = CustomThemeSpec.parseColorOrFallback(customTheme.treeLineColor, colorScheme.outline),
            workingFolderHighlight = CustomThemeSpec.parseColorOrFallback(customTheme.workingFolderHighlight, colorScheme.primary),
            contextMenuBg = CustomThemeSpec.parseColorOrFallback(customTheme.contextMenuBg, colorScheme.surfaceContainerHigh),
            progressAccent = CustomThemeSpec.parseColorOrFallback(customTheme.progressAccent, colorScheme.primary),
            hexEditorBg = CustomThemeSpec.parseColorOrFallback(customTheme.hexEditorBg, colorScheme.background),
            hexEditorAccent = CustomThemeSpec.parseColorOrFallback(customTheme.hexEditorAccent, colorScheme.secondary),
            diskMapTint = CustomThemeSpec.parseColorOrFallback(customTheme.diskMapTint, colorScheme.primary),
            musicPlayerAccent = CustomThemeSpec.parseColorOrFallback(customTheme.musicPlayerAccent, CustomThemeSpec.parseColorOrFallback(customTheme.audioColor, colorScheme.primary)),
            videoControlsAccent = CustomThemeSpec.parseColorOrFallback(customTheme.videoControlsAccent, CustomThemeSpec.parseColorOrFallback(customTheme.videoColor, colorScheme.primary)),
            badgeAccent = CustomThemeSpec.parseColorOrFallback(customTheme.badgeAccent, colorScheme.primary),
            isDark = effectiveDark,
            isAmoled = effectiveAmoled
        )
    } else if (effectiveAmoled) {
        PaneVaultExtendedColors(
            activePaneBorder = CobaltPrimaryDark,
            activePaneHeader = Color(0xFF0D1A2E),
            inactivePaneHeader = SurfaceVariantAmoled,
            rootAccent = CrimsonErrorDark,
            rootContainer = Color(0xFF24090D),
            onRootContainer = OnCrimsonContainerDark,
            folderColor = CategoryFolderDark,
            imageColor = CategoryImageDark,
            videoColor = CategoryVideoDark,
            audioColor = CategoryAudioDark,
            archiveColor = CategoryArchiveDark,
            codeColor = CategoryCodeDark,
            pdfColor = CategoryPdfDark,
            systemColor = CategorySystemDark,
            treeLineColor = OutlineAmoled,
            workingFolderHighlight = CobaltPrimaryDark,
            contextMenuBg = SurfaceVariantAmoled,
            progressAccent = CobaltPrimaryDark,
            hexEditorBg = CanvasAmoled,
            hexEditorAccent = CategoryImageDark,
            diskMapTint = CobaltPrimaryDark,
            musicPlayerAccent = CategoryAudioDark,
            videoControlsAccent = CategoryVideoDark,
            badgeAccent = CobaltPrimaryDark,
            isDark = true,
            isAmoled = true
        )
    } else if (darkTheme) {
        PaneVaultExtendedColors(
            activePaneBorder = CobaltPrimaryDark,
            activePaneHeader = CobaltContainerDark,
            inactivePaneHeader = SurfaceVariantDark,
            rootAccent = CrimsonErrorDark,
            rootContainer = CrimsonContainerDark,
            onRootContainer = OnCrimsonContainerDark,
            folderColor = CategoryFolderDark,
            imageColor = CategoryImageDark,
            videoColor = CategoryVideoDark,
            audioColor = CategoryAudioDark,
            archiveColor = CategoryArchiveDark,
            codeColor = CategoryCodeDark,
            pdfColor = CategoryPdfDark,
            systemColor = CategorySystemDark,
            treeLineColor = OutlineDark,
            workingFolderHighlight = CobaltPrimaryDark,
            contextMenuBg = SurfaceContainerHighDark,
            progressAccent = CobaltPrimaryDark,
            hexEditorBg = CanvasDark,
            hexEditorAccent = CategoryImageDark,
            diskMapTint = CobaltPrimaryDark,
            musicPlayerAccent = CategoryAudioDark,
            videoControlsAccent = CategoryVideoDark,
            badgeAccent = CobaltPrimaryDark,
            isDark = true,
            isAmoled = false
        )
    } else {
        PaneVaultExtendedColors(
            activePaneBorder = CobaltPrimaryLight,
            activePaneHeader = CobaltContainerLight,
            inactivePaneHeader = SurfaceVariantLight,
            rootAccent = CrimsonErrorLight,
            rootContainer = CrimsonContainerLight,
            onRootContainer = OnCrimsonContainerLight,
            folderColor = CategoryFolderLight,
            imageColor = CategoryImageLight,
            videoColor = CategoryVideoLight,
            audioColor = CategoryAudioLight,
            archiveColor = CategoryArchiveLight,
            codeColor = CategoryCodeLight,
            pdfColor = CategoryPdfLight,
            systemColor = CategorySystemLight,
            treeLineColor = OutlineLight,
            workingFolderHighlight = CobaltPrimaryLight,
            contextMenuBg = SurfaceContainerHighLight,
            progressAccent = CobaltPrimaryLight,
            hexEditorBg = SurfaceLight,
            hexEditorAccent = CategoryImageLight,
            diskMapTint = CobaltPrimaryLight,
            musicPlayerAccent = CategoryAudioLight,
            videoControlsAccent = CategoryVideoLight,
            badgeAccent = CobaltPrimaryLight,
            isDark = false
        )
    }

    val radius = (customTheme?.cornerRadiusDp ?: 12f).coerceIn(6f, 26f)
    val dynamicShapes = remember(radius) {
        Shapes(
            small = RoundedCornerShape((radius * 0.65f).dp),
            medium = RoundedCornerShape(radius.dp),
            large = RoundedCornerShape((radius * 1.4f).dp),
            extraLarge = RoundedCornerShape((radius * 1.8f).coerceAtMost(32f).dp)
        )
    }

    val glassRimBase = CustomThemeSpec.parseColorOrFallback(
        customTheme?.glassBorderHex ?: "#FFFFFF",
        Color.White
    )
    val visualStyle = PaneVaultVisualStyle(
        isGlassEnabled = customTheme?.glassEnabled ?: false,
        surfaceAlpha = if (customTheme?.glassEnabled == true) customTheme.surfaceAlpha.coerceIn(0.20f, 1f) else 1f,
        chromeAlpha = if (customTheme?.glassEnabled == true) customTheme.chromeAlpha.coerceIn(0.25f, 1f) else 1f,
        headerAlpha = if (customTheme?.glassEnabled == true) customTheme.headerAlpha.coerceIn(0.25f, 1f) else 1f,
        backgroundMode = customTheme?.backgroundMode ?: CustomThemeSpec.BG_MODE_COLOR,
        backgroundImageRef = customTheme?.backgroundImageRef.orEmpty(),
        backgroundScrimAlpha = customTheme?.backgroundScrimAlpha ?: 0.25f,
        backgroundBlurDp = (customTheme?.backgroundBlurDp ?: 0f).dp,
        glassBorderColor = glassRimBase.copy(alpha = customTheme?.glassBorderAlpha ?: 0.34f),
        cornerRadius = radius.dp,
        monoFontFamily = monoFontFamily ?: JetBrainsMonoFontFamily,
        uiFontScale = uiFontScale.coerceIn(0.8f, 1.45f),
        fileListFontScale = fileListFontScale.coerceIn(0.75f, 1.6f)
    )

    val dynamicTypography = remember(uiFontFamily, monoFontFamily, uiFontScale) {
        buildTypographyWithFonts(uiFontFamily, monoFontFamily, uiFontScale)
    }

    CompositionLocalProvider(
        LocalPaneVaultColors provides extendedColors,
        LocalPaneVaultStyle provides visualStyle
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = dynamicTypography,
            shapes = dynamicShapes,
            content = content
        )
    }
}
