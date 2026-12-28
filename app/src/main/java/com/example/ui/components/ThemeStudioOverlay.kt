package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ThemeMode
import com.example.data.theme.CustomThemeSpec
import com.example.data.theme.FontRepository
import com.example.data.theme.InstalledFontInfo
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.resolveWallpaperModel
import java.util.Locale

private enum class ThemeColorRole(val label: String, val group: String) {
    PRIMARY("Primary", "Accents"),
    SECONDARY("Secondary", "Accents"),
    TERTIARY("Tertiary", "Accents"),
    ERROR("Error / Root", "Accents"),
    BACKGROUND("Canvas BG", "Surfaces"),
    SURFACE("Surface", "Surfaces"),
    SURFACE_VARIANT("Surface Alt", "Surfaces"),
    ON_SURFACE("Primary Text", "Surfaces"),
    ON_SURFACE_VARIANT("Muted Text", "Surfaces"),
    OUTLINE("Border", "Surfaces"),
    ACTIVE_PANE_BORDER("Active Border", "Commander"),
    ACTIVE_PANE_HEADER("Active Header", "Commander"),
    TREE_LINE("Tree Lines", "Commander"),
    FOLDER("Folder Icon", "Commander"),
    CODE("Code Files", "Commander"),
    AUDIO("Audio Files", "Commander"),
    IMAGE("Image Files", "Commander"),
    VIDEO("Video Files", "Commander"),
    ARCHIVE("Archives", "Commander"),
    WORKING_FOLDER("Working Dir", "Workspace"),
    PROGRESS_ACCENT("Progress Bar", "Workspace"),
    BADGE_ACCENT("Badge Accent", "Workspace"),
    CONTEXT_MENU_BG("Context Menu", "Tools"),
    HEX_EDITOR_BG("Hex BG", "Tools"),
    HEX_EDITOR_ACCENT("Hex Accent", "Tools"),
    DISK_MAP_TINT("Disk Map", "Tools"),
    MUSIC_ACCENT("Music Player", "Media"),
    VIDEO_ACCENT("Video Controls", "Media")
}

private fun CustomThemeSpec.hexFor(role: ThemeColorRole): String = when (role) {
    ThemeColorRole.PRIMARY -> primary
    ThemeColorRole.SECONDARY -> secondary
    ThemeColorRole.TERTIARY -> tertiary
    ThemeColorRole.ERROR -> error
    ThemeColorRole.BACKGROUND -> background
    ThemeColorRole.SURFACE -> surface
    ThemeColorRole.SURFACE_VARIANT -> surfaceVariant
    ThemeColorRole.ON_SURFACE -> onSurface
    ThemeColorRole.ON_SURFACE_VARIANT -> onSurfaceVariant
    ThemeColorRole.OUTLINE -> outline
    ThemeColorRole.ACTIVE_PANE_BORDER -> activePaneBorder
    ThemeColorRole.ACTIVE_PANE_HEADER -> activePaneHeader
    ThemeColorRole.TREE_LINE -> treeLineColor
    ThemeColorRole.FOLDER -> folderColor
    ThemeColorRole.CODE -> codeColor
    ThemeColorRole.AUDIO -> audioColor
    ThemeColorRole.IMAGE -> imageColor
    ThemeColorRole.VIDEO -> videoColor
    ThemeColorRole.ARCHIVE -> archiveColor
    ThemeColorRole.WORKING_FOLDER -> workingFolderHighlight
    ThemeColorRole.PROGRESS_ACCENT -> progressAccent
    ThemeColorRole.BADGE_ACCENT -> badgeAccent
    ThemeColorRole.CONTEXT_MENU_BG -> contextMenuBg
    ThemeColorRole.HEX_EDITOR_BG -> hexEditorBg
    ThemeColorRole.HEX_EDITOR_ACCENT -> hexEditorAccent
    ThemeColorRole.DISK_MAP_TINT -> diskMapTint
    ThemeColorRole.MUSIC_ACCENT -> musicPlayerAccent
    ThemeColorRole.VIDEO_ACCENT -> videoControlsAccent
}

private fun CustomThemeSpec.withRoleHex(role: ThemeColorRole, hex: String): CustomThemeSpec = when (role) {
    ThemeColorRole.PRIMARY -> copy(primary = hex)
    ThemeColorRole.SECONDARY -> copy(secondary = hex)
    ThemeColorRole.TERTIARY -> copy(tertiary = hex)
    ThemeColorRole.ERROR -> copy(error = hex)
    ThemeColorRole.BACKGROUND -> copy(background = hex)
    ThemeColorRole.SURFACE -> copy(surface = hex)
    ThemeColorRole.SURFACE_VARIANT -> copy(surfaceVariant = hex)
    ThemeColorRole.ON_SURFACE -> copy(onSurface = hex, onBackground = hex)
    ThemeColorRole.ON_SURFACE_VARIANT -> copy(onSurfaceVariant = hex)
    ThemeColorRole.OUTLINE -> copy(outline = hex)
    ThemeColorRole.ACTIVE_PANE_BORDER -> copy(activePaneBorder = hex)
    ThemeColorRole.ACTIVE_PANE_HEADER -> copy(activePaneHeader = hex)
    ThemeColorRole.TREE_LINE -> copy(treeLineColor = hex)
    ThemeColorRole.FOLDER -> copy(folderColor = hex)
    ThemeColorRole.CODE -> copy(codeColor = hex)
    ThemeColorRole.AUDIO -> copy(audioColor = hex)
    ThemeColorRole.IMAGE -> copy(imageColor = hex)
    ThemeColorRole.VIDEO -> copy(videoColor = hex)
    ThemeColorRole.ARCHIVE -> copy(archiveColor = hex)
    ThemeColorRole.WORKING_FOLDER -> copy(workingFolderHighlight = hex)
    ThemeColorRole.PROGRESS_ACCENT -> copy(progressAccent = hex)
    ThemeColorRole.BADGE_ACCENT -> copy(badgeAccent = hex)
    ThemeColorRole.CONTEXT_MENU_BG -> copy(contextMenuBg = hex)
    ThemeColorRole.HEX_EDITOR_BG -> copy(hexEditorBg = hex)
    ThemeColorRole.HEX_EDITOR_ACCENT -> copy(hexEditorAccent = hex)
    ThemeColorRole.DISK_MAP_TINT -> copy(diskMapTint = hex)
    ThemeColorRole.MUSIC_ACCENT -> copy(musicPlayerAccent = hex)
    ThemeColorRole.VIDEO_ACCENT -> copy(videoControlsAccent = hex)
}

private val QuickSwatches = listOf(
    "#7DD3FC", "#60A5FA", "#38BDF8", "#1D4ED8", "#34D399", "#10B981",
    "#2DD4BF", "#FCD34D", "#FBBF24", "#F59E0B", "#FB923C", "#F87171",
    "#FDA4AF", "#F472B6", "#C4B5FD", "#A78BFA", "#ECEFF4", "#94A3B8",
    "#334155", "#13213D", "#0A1228", "#FDF6E3", "#FFFFFF", "#050A07"
)

@Composable
fun ThemeStudioOverlay(
    currentThemeMode: ThemeMode,
    activeCustomThemeId: String,
    activeUiFontId: String,
    activeMonoFontId: String,
    installedThemes: List<CustomThemeSpec>,
    installedFonts: List<InstalledFontInfo>,
    resolveFontFamily: (String?, FontFamily) -> FontFamily,
    onSelectBuiltInMode: (ThemeMode) -> Unit,
    onApplyCustomTheme: (CustomThemeSpec) -> Unit,
    onSaveAndApplyTheme: (CustomThemeSpec) -> Unit,
    onExportThemeToWorkspace: (CustomThemeSpec) -> Unit,
    onExportThemeWithPicker: (CustomThemeSpec) -> Unit,
    onShareTheme: (CustomThemeSpec) -> Unit,
    onImportTheme: () -> Unit,
    onDeleteTheme: (CustomThemeSpec) -> Unit,
    onPickBackgroundImage: (themeIdHint: String, onImageReady: (String) -> Unit) -> Unit,
    onImportFont: () -> Unit,
    onSelectUiFont: (String) -> Unit,
    onSelectMonoFont: (String) -> Unit,
    onDeleteFont: (InstalledFontInfo) -> Unit,
    onOpenThemesFolder: () -> Unit,
    onOpenFontsFolder: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    // 0 = Gallery, 1 = Create / Edit, 2 = Fonts (TTF/OTF)
    var tab by remember { mutableIntStateOf(0) }
    var draft by remember {
        mutableStateOf(
            CustomThemeSpec.amoledBlack().copy(
                id = "my_theme_${System.currentTimeMillis() % 10000}",
                name = "My Custom Theme",
                author = "User",
                isBuiltIn = false
            )
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Theme & Font Studio",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Text(
                            text = "Wallpapers, liquid glass, .pvtheme & TTF/OTF fonts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onImportTheme,
                        modifier = Modifier.testTag("theme_import_btn")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import .pvtheme")
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("theme_studio_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Theme Studio")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    label = { Text("Themes (${installedThemes.size})") },
                    modifier = Modifier.testTag("theme_tab_gallery")
                )
                FilterChip(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    label = { Text("Create / Edit") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("theme_tab_editor")
                )
                FilterChip(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    label = { Text("Fonts (${installedFonts.size})") },
                    leadingIcon = { Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("theme_tab_fonts")
                )
            }

            when (tab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        draft = CustomThemeSpec.amoledBlack().copy(
                                            id = "custom_${System.currentTimeMillis() % 100000}",
                                            name = "My Custom Theme",
                                            author = "User",
                                            isBuiltIn = false
                                        )
                                        tab = 1
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_new_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("New Theme", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onImportTheme,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_import_primary_btn")
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import .pvtheme", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        // Built-in standard modes
                        item {
                            Text(
                                text = "Built-in Modes",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    Triple(ThemeMode.SYSTEM, "System", Icons.Rounded.Palette),
                                    Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                                    Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                                    Triple(ThemeMode.AMOLED, "AMOLED", Icons.Rounded.DarkMode),
                                    Triple(ThemeMode.WOOD_PARCHMENT, "Parchment", Icons.Rounded.MenuBook),
                                    Triple(ThemeMode.DARK_WOOD, "Dark Wood", Icons.Rounded.MenuBook)
                                ).forEach { (mode, label, icon) ->
                                    val selected = activeCustomThemeId.isBlank() && currentThemeMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectBuiltInMode(mode) },
                                        label = { Text(label, maxLines = 1) },
                                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        modifier = Modifier.testTag("theme_mode_chip_${mode.name.lowercase(Locale.ROOT)}")
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Installed .pvtheme Packages",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(onClick = onOpenThemesFolder) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Themes/")
                                }
                            }
                        }

                        items(installedThemes, key = { it.id }) { spec ->
                            ThemeGalleryCard(
                                spec = spec,
                                isActive = spec.id == activeCustomThemeId,
                                onApply = { onApplyCustomTheme(spec) },
                                onEditClone = {
                                    draft = if (spec.isBuiltIn) {
                                        spec.copy(
                                            id = "${spec.id}_remix",
                                            name = "${spec.name} Remix",
                                            author = "User",
                                            isBuiltIn = false
                                        )
                                    } else {
                                        spec
                                    }
                                    tab = 1
                                },
                                onExport = { onExportThemeWithPicker(spec) },
                                onShare = { onShareTheme(spec) },
                                onDelete = if (!spec.isBuiltIn) ({ onDeleteTheme(spec) }) else null
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }

                1 -> {
                    ThemeCreatorEditor(
                        draft = draft,
                        installedFonts = installedFonts,
                        resolveFontFamily = resolveFontFamily,
                        onDraftChange = { draft = it },
                        onPickBackgroundImage = {
                            onPickBackgroundImage(draft.id) { path ->
                                draft = draft.copy(
                                    backgroundMode = CustomThemeSpec.BG_MODE_IMAGE,
                                    backgroundImageRef = path
                                )
                            }
                        },
                        onSaveAndApply = {
                            onSaveAndApplyTheme(draft)
                            tab = 0
                        },
                        onExportWorkspace = { onExportThemeToWorkspace(draft) },
                        onExportSaveAs = { onExportThemeWithPicker(draft) },
                        onShare = { onShareTheme(draft) },
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    FontsManagerTab(
                        installedFonts = installedFonts,
                        activeUiFontId = activeUiFontId,
                        activeMonoFontId = activeMonoFontId,
                        resolveFontFamily = resolveFontFamily,
                        onImportFont = onImportFont,
                        onOpenFontsFolder = onOpenFontsFolder,
                        onSelectUiFont = onSelectUiFont,
                        onSelectMonoFont = onSelectMonoFont,
                        onDeleteFont = onDeleteFont,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeGalleryCard(
    spec: CustomThemeSpec,
    isActive: Boolean,
    onApply: () -> Unit,
    onEditClone: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val bg = remember(spec.background) { CustomThemeSpec.parseColorOrFallback(spec.background, Color(0xFF090D14)) }
    val surface = remember(spec.surface) { CustomThemeSpec.parseColorOrFallback(spec.surface, Color(0xFF111722)) }
    val primary = remember(spec.primary) { CustomThemeSpec.parseColorOrFallback(spec.primary, Color(0xFF60A5FA)) }
    val secondary = remember(spec.secondary) { CustomThemeSpec.parseColorOrFallback(spec.secondary, Color(0xFF34D399)) }
    val folder = remember(spec.folderColor) { CustomThemeSpec.parseColorOrFallback(spec.folderColor, Color(0xFFFBBF24)) }
    val wallModel = remember(spec.backgroundMode, spec.backgroundImageRef) {
        if (spec.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE) resolveWallpaperModel(spec.backgroundImageRef) else null
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onApply)
            .testTag("theme_card_${spec.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Swatch or mini wallpaper preview tile
                Box(
                    modifier = Modifier
                        .size(width = 72.dp, height = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (wallModel != null) {
                        AsyncImage(
                            model = wallModel,
                            contentDescription = spec.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(surface.copy(alpha = if (spec.glassEnabled) 0.55f else 0.90f))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(primary, secondary, folder).forEach { col ->
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(col)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = spec.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (spec.glassEnabled) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = "Glass theme",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (isActive) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "Active theme",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(if (spec.isDark) "Dark" else "Light")
                            if (spec.glassEnabled) append(" • Glassy")
                            if (spec.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE) append(" • Wallpaper")
                            append(" • ${spec.author}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onApply,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isActive) "Active" else "Apply", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (spec.description.isNotBlank()) {
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onEditClone) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (spec.isBuiltIn) "Remix" else "Edit", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onExport) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export .pvtheme", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", style = MaterialTheme.typography.labelSmall)
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete ${spec.name}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCreatorEditor(
    draft: CustomThemeSpec,
    installedFonts: List<InstalledFontInfo>,
    resolveFontFamily: (String?, FontFamily) -> FontFamily,
    onDraftChange: (CustomThemeSpec) -> Unit,
    onPickBackgroundImage: () -> Unit,
    onSaveAndApply: () -> Unit,
    onExportWorkspace: () -> Unit,
    onExportSaveAs: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedRole by remember { mutableStateOf(ThemeColorRole.PRIMARY) }
    var hexInput by remember(selectedRole, draft.hexFor(selectedRole)) {
        mutableStateOf(draft.hexFor(selectedRole))
    }

    val currentHex = draft.hexFor(selectedRole)
    val currentColor = remember(currentHex) {
        CustomThemeSpec.parseColorOrFallback(currentHex, Color(0xFF60A5FA))
    }
    val argb = currentColor.toArgb()
    val rVal = ((argb shr 16) and 0xFF).toFloat()
    val gVal = ((argb shr 8) and 0xFF).toFloat()
    val bVal = (argb and 0xFF).toFloat()

    fun updateRgb(r: Float, g: Float, b: Float) {
        val hex = String.format(
            Locale.US,
            "#%02X%02X%02X",
            r.toInt().coerceIn(0, 255),
            g.toInt().coerceIn(0, 255),
            b.toInt().coerceIn(0, 255)
        )
        hexInput = hex
        onDraftChange(draft.withRoleHex(selectedRole, hex))
    }

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // Always-pinned live preview pane with wallpaper, blur, glass translucency, tree lines, and font
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            LiveDualPanePreview(
                draft = draft,
                uiFont = resolveFontFamily(draft.uiFontId, InterFontFamily),
                monoFont = resolveFontFamily(draft.monoFontId, JetBrainsMonoFontFamily)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

        // Name, Author, Base Mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onDraftChange(draft.copy(name = it)) },
                label = { Text("Theme Name") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("theme_name_input")
            )
            OutlinedTextField(
                value = draft.author,
                onValueChange = { onDraftChange(draft.copy(author = it)) },
                label = { Text("Author") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        // Background & Liquid Glass Section
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Background & Glass", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = draft.backgroundMode == CustomThemeSpec.BG_MODE_COLOR,
                        onClick = { onDraftChange(draft.copy(backgroundMode = CustomThemeSpec.BG_MODE_COLOR)) },
                        label = { Text("Solid Color") }
                    )
                    FilterChip(
                        selected = draft.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE,
                        onClick = {
                            val ref = draft.backgroundImageRef.ifBlank { CustomThemeSpec.BG_BUILTIN_STUDIO }
                            onDraftChange(draft.copy(backgroundMode = CustomThemeSpec.BG_MODE_IMAGE, backgroundImageRef = ref))
                        },
                        label = { Text("Image Wallpaper") },
                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }

                if (draft.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = draft.backgroundImageRef == CustomThemeSpec.BG_BUILTIN_STUDIO,
                            onClick = { onDraftChange(draft.copy(backgroundImageRef = CustomThemeSpec.BG_BUILTIN_STUDIO)) },
                            label = { Text("Twilight") }
                        )
                        FilterChip(
                            selected = draft.backgroundImageRef == CustomThemeSpec.BG_BUILTIN_PARCHMENT,
                            onClick = { onDraftChange(draft.copy(backgroundImageRef = CustomThemeSpec.BG_BUILTIN_PARCHMENT)) },
                            label = { Text("Parchment") }
                        )
                        FilterChip(
                            selected = draft.backgroundImageRef == CustomThemeSpec.BG_BUILTIN_DARK_WOOD,
                            onClick = { onDraftChange(draft.copy(backgroundImageRef = CustomThemeSpec.BG_BUILTIN_DARK_WOOD)) },
                            label = { Text("Dark Wood") }
                        )
                        OutlinedButton(
                            onClick = onPickBackgroundImage,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pick Photo")
                        }
                    }
                    LabeledSlider(
                        label = "Backdrop Blur",
                        valueText = "${draft.backgroundBlurDp.toInt()} dp",
                        value = draft.backgroundBlurDp,
                        range = 0f..28f,
                        onValueChange = { onDraftChange(draft.copy(backgroundBlurDp = it)) }
                    )
                    LabeledSlider(
                        label = "Wallpaper Dim",
                        valueText = "${(draft.backgroundScrimAlpha * 100).toInt()}%",
                        value = draft.backgroundScrimAlpha,
                        range = 0f..0.85f,
                        onValueChange = { onDraftChange(draft.copy(backgroundScrimAlpha = it)) }
                    )
                    LabeledSlider(
                        label = "Ambient Vignette",
                        valueText = "${(draft.ambientVignetteAlpha * 100).toInt()}%",
                        value = draft.ambientVignetteAlpha,
                        range = 0f..0.65f,
                        onValueChange = { onDraftChange(draft.copy(ambientVignetteAlpha = it)) }
                    )
                    LabeledSlider(
                        label = "Warm Reading Tint",
                        valueText = "${(draft.warmTintAlpha * 100).toInt()}%",
                        value = draft.warmTintAlpha,
                        range = 0f..0.35f,
                        onValueChange = { onDraftChange(draft.copy(warmTintAlpha = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Liquid Glass Surfaces", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Translucent frosted panes, bars & specular rims",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = draft.glassEnabled,
                        onCheckedChange = { enabled ->
                            onDraftChange(
                                draft.copy(
                                    glassEnabled = enabled,
                                    surfaceAlpha = if (enabled && draft.surfaceAlpha > 0.85f) 0.44f else draft.surfaceAlpha,
                                    chromeAlpha = if (enabled && draft.chromeAlpha > 0.85f) 0.50f else draft.chromeAlpha,
                                    headerAlpha = if (enabled && draft.headerAlpha > 0.85f) 0.52f else draft.headerAlpha
                                )
                            )
                        }
                    )
                }

                if (draft.glassEnabled) {
                    LabeledSlider(
                        label = "Pane Opacity",
                        valueText = "${(draft.surfaceAlpha * 100).toInt()}%",
                        value = draft.surfaceAlpha,
                        range = 0.20f..1.0f,
                        onValueChange = { onDraftChange(draft.copy(surfaceAlpha = it)) }
                    )
                    LabeledSlider(
                        label = "Bars Opacity",
                        valueText = "${(draft.chromeAlpha * 100).toInt()}%",
                        value = draft.chromeAlpha,
                        range = 0.25f..1.0f,
                        onValueChange = { onDraftChange(draft.copy(chromeAlpha = it)) }
                    )
                    LabeledSlider(
                        label = "Rim Glow",
                        valueText = "${(draft.glassBorderAlpha * 100).toInt()}%",
                        value = draft.glassBorderAlpha,
                        range = 0f..0.85f,
                        onValueChange = { onDraftChange(draft.copy(glassBorderAlpha = it)) }
                    )
                }

                LabeledSlider(
                    label = "Corner Radius",
                    valueText = "${draft.cornerRadiusDp.toInt()} dp",
                    value = draft.cornerRadiusDp,
                    range = 6f..26f,
                    onValueChange = { onDraftChange(draft.copy(cornerRadiusDp = it)) }
                )

                // Theme Font Bindings
                Text("Bind Fonts (saved into .pvtheme)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    installedFonts.forEach { font ->
                        FilterChip(
                            selected = draft.uiFontId == font.id,
                            onClick = { onDraftChange(draft.copy(uiFontId = font.id)) },
                            label = { Text(font.displayName, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                    }
                }
            }
        }

        // Base Dark/Light Quick Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Base:", style = MaterialTheme.typography.labelMedium)
            FilterChip(
                selected = draft.isDark,
                onClick = { onDraftChange(draft.copy(isDark = true)) },
                label = { Text("Dark") }
            )
            FilterChip(
                selected = !draft.isDark,
                onClick = { onDraftChange(draft.copy(isDark = false)) },
                label = { Text("Light") }
            )
        }

        // Color role chips
        Text("Customize Every Component Color:", style = MaterialTheme.typography.titleSmall)
        listOf("Accents", "Surfaces", "Commander", "Workspace", "Tools", "Media").forEach { groupName ->
            val roles = remember(groupName) { ThemeColorRole.entries.filter { it.group == groupName } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = groupName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.width(68.dp)
                )
                roles.forEach { role ->
                    val swatch = CustomThemeSpec.parseColorOrFallback(draft.hexFor(role), Color.Gray)
                    FilterChip(
                        selected = selectedRole == role,
                        onClick = { selectedRole = role },
                        label = { Text(role.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        }
                    )
                }
            }
        }

        // Active color editor card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(currentColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedRole.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = currentHex,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            hexInput = raw
                            val norm = CustomThemeSpec.normalizeHex(raw, "")
                            if (norm.isNotEmpty() && norm.length == 7) {
                                onDraftChange(draft.withRoleHex(selectedRole, norm))
                            }
                        },
                        label = { Text("#HEX") },
                        singleLine = true,
                        modifier = Modifier.width(126.dp)
                    )
                }

                RgbChannelSlider("R", rVal, Color(0xFFEF4444)) { updateRgb(it, gVal, bVal) }
                RgbChannelSlider("G", gVal, Color(0xFF22C55E)) { updateRgb(rVal, it, bVal) }
                RgbChannelSlider("B", bVal, Color(0xFF3B82F6)) { updateRgb(rVal, gVal, it) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickSwatches.forEach { swHex ->
                        val col = CustomThemeSpec.parseColorOrFallback(swHex, Color.Gray)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (currentHex.equals(swHex, ignoreCase = true)) 2.dp else 1.dp,
                                    color = if (currentHex.equals(swHex, ignoreCase = true)) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                    },
                                    shape = CircleShape
                                )
                                .clickable {
                                    hexInput = swHex
                                    onDraftChange(draft.withRoleHex(selectedRole, swHex))
                                }
                        )
                    }
                }
            }
        }

        // Save, Export & Share controls
        Button(
            onClick = onSaveAndApply,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("theme_save_apply_btn")
        ) {
            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save & Apply Theme")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onExportSaveAs,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_export_saf_btn")
            ) {
                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export .pvtheme", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onExportWorkspace,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_export_ws_btn")
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save Themes/", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        OutlinedButton(
            onClick = onShare,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("theme_share_btn")
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share .pvtheme File")
        }
        Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FontsManagerTab(
    installedFonts: List<InstalledFontInfo>,
    activeUiFontId: String,
    activeMonoFontId: String,
    resolveFontFamily: (String?, FontFamily) -> FontFamily,
    onImportFont: () -> Unit,
    onOpenFontsFolder: () -> Unit,
    onSelectUiFont: (String) -> Unit,
    onSelectMonoFont: (String) -> Unit,
    onDeleteFont: (InstalledFontInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveUi = activeUiFontId.ifBlank { FontRepository.BUILTIN_DEFAULT }
    val effectiveMono = activeMonoFontId.ifBlank { FontRepository.BUILTIN_DEFAULT }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportFont,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("font_import_btn")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import TTF / OTF", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenFontsFolder,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("font_open_folder_btn")
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fonts Folder", maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tap any .ttf or .otf file in either pane (or Import above) to install and apply it app-wide as your UI or Monospace font.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(installedFonts, key = { it.id }) { font ->
            val previewFamily = remember(font.id, installedFonts) {
                resolveFontFamily(font.id, InterFontFamily)
            }
            val isUiActive = effectiveUi == font.id
            val isMonoActive = effectiveMono == font.id
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = if (isUiActive || isMonoActive) 1.5.dp else 1.dp,
                    color = if (isUiActive || isMonoActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = font.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = previewFamily),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${font.format}${if (font.sizeBytes > 0) " • ${font.sizeBytes / 1024} KB" else " • Built-in"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!font.isBuiltIn) {
                            IconButton(onClick = { onDeleteFont(font) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Remove ${font.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "AaBbCc • PaneVault 012345 • /Android/data",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = previewFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isUiActive,
                            onClick = { onSelectUiFont(font.id) },
                            label = { Text(if (isUiActive) "UI Font ✓" else "Use as UI") }
                        )
                        FilterChip(
                            selected = isMonoActive,
                            onClick = { onSelectMonoFont(font.id) },
                            label = { Text(if (isMonoActive) "Mono ✓" else "Use as Mono") }
                        )
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun RgbChannelSlider(
    channel: String,
    value: Float,
    tint: Color,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = channel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = tint),
            modifier = Modifier.width(16.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value.toInt().toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            modifier = Modifier.width(30.dp)
        )
    }
}

@Composable
private fun LiveDualPanePreview(
    draft: CustomThemeSpec,
    uiFont: FontFamily,
    monoFont: FontFamily
) {
    val bg = CustomThemeSpec.parseColorOrFallback(draft.background, Color(0xFF090D14))
    val surface = CustomThemeSpec.parseColorOrFallback(draft.surface, Color(0xFF111722))
    val surfaceVar = CustomThemeSpec.parseColorOrFallback(draft.surfaceVariant, Color(0xFF192231))
    val primary = CustomThemeSpec.parseColorOrFallback(draft.primary, Color(0xFF60A5FA))
    val onSurface = CustomThemeSpec.parseColorOrFallback(draft.onSurface, Color(0xFFF1F5F9))
    val muted = CustomThemeSpec.parseColorOrFallback(draft.onSurfaceVariant, Color(0xFF94A3B8))
    val outline = CustomThemeSpec.parseColorOrFallback(draft.outline, Color(0xFF334155))
    val activeBorder = CustomThemeSpec.parseColorOrFallback(draft.activePaneBorder, primary)
    val activeHeader = CustomThemeSpec.parseColorOrFallback(draft.activePaneHeader, surfaceVar)
    val folderCol = CustomThemeSpec.parseColorOrFallback(draft.folderColor, Color(0xFFFBBF24))
    val codeCol = CustomThemeSpec.parseColorOrFallback(draft.codeColor, Color(0xFF34D399))
    val audioCol = CustomThemeSpec.parseColorOrFallback(draft.audioColor, Color(0xFFA78BFA))
    val imageCol = CustomThemeSpec.parseColorOrFallback(draft.imageColor, Color(0xFF2DD4BF))
    val workingCol = CustomThemeSpec.parseColorOrFallback(draft.workingFolderHighlight, primary)
    val progressCol = CustomThemeSpec.parseColorOrFallback(draft.progressAccent, primary)
    val contextBg = CustomThemeSpec.parseColorOrFallback(draft.contextMenuBg, surfaceVar)
    val hexBg = CustomThemeSpec.parseColorOrFallback(draft.hexEditorBg, bg)
    val hexAccent = CustomThemeSpec.parseColorOrFallback(draft.hexEditorAccent, codeCol)
    val diskCol = CustomThemeSpec.parseColorOrFallback(draft.diskMapTint, primary)
    val musicCol = CustomThemeSpec.parseColorOrFallback(draft.musicPlayerAccent, audioCol)
    val videoCol = CustomThemeSpec.parseColorOrFallback(draft.videoControlsAccent, Color(0xFFF472B6))
    val badgeCol = CustomThemeSpec.parseColorOrFallback(draft.badgeAccent, primary)
    val rimColor = CustomThemeSpec.parseColorOrFallback(draft.glassBorderHex, Color.White)
        .copy(alpha = draft.glassBorderAlpha)
    val radius = draft.cornerRadiusDp.dp
    val paneBg = if (draft.glassEnabled) surface.copy(alpha = draft.surfaceAlpha) else surface
    val hdrBg = if (draft.glassEnabled) activeHeader.copy(alpha = draft.headerAlpha) else activeHeader
    val inactiveHdrBg = if (draft.glassEnabled) surfaceVar.copy(alpha = draft.headerAlpha) else surfaceVar
    val inactiveBorder = if (draft.glassEnabled) rimColor else outline
    val onPrimary = if (primary.luminance() > 0.45f) Color(0xFF0B1220) else Color.White
    val wallModel = if (draft.backgroundMode == CustomThemeSpec.BG_MODE_IMAGE) {
        resolveWallpaperModel(draft.backgroundImageRef)
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .border(1.dp, if (draft.glassEnabled) rimColor else outline, RoundedCornerShape(radius))
    ) {
        if (wallModel != null) {
            AsyncImage(
                model = wallModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && draft.backgroundBlurDp > 0.5f) {
                            Modifier.blur(draft.backgroundBlurDp.dp)
                        } else Modifier
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bg.copy(alpha = draft.backgroundScrimAlpha))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = draft.name.ifBlank { "Live Preview" },
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = uiFont, fontWeight = FontWeight.Bold),
                    color = onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeCol)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (draft.glassEnabled) "GLASSY" else "LIVE v3",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont),
                        color = if (badgeCol.luminance() > 0.45f) Color(0xFF0B1220) else Color.White
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape((draft.cornerRadiusDp * 0.7f).dp))
                        .background(paneBg)
                        .border(1.5.dp, activeBorder, RoundedCornerShape((draft.cornerRadiusDp * 0.7f).dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(hdrBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Pane A • Tree", style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont), color = onSurface, maxLines = 1)
                    }
                    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        // Highlighted working folder row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(5.dp))
                                .background(workingCol.copy(alpha = 0.22f))
                                .border(0.75.dp, workingCol.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(workingCol)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = folderCol, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Active/", style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont, fontWeight = FontWeight.Bold), color = workingCol, maxLines = 1)
                        }
                        PreviewRow(Icons.Rounded.Code, codeCol, "config.json", onSurface, monoFont)
                        PreviewRow(Icons.Rounded.Code, muted, "notes.md", muted, monoFont)
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape((draft.cornerRadiusDp * 0.7f).dp))
                        .background(paneBg)
                        .border(1.dp, inactiveBorder, RoundedCornerShape((draft.cornerRadiusDp * 0.7f).dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(inactiveHdrBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Pane B • Media", style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont), color = muted, maxLines = 1)
                    }
                    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        PreviewRow(Icons.Rounded.AudioFile, audioCol, "track.wav", onSurface, monoFont)
                        PreviewRow(Icons.Rounded.Image, imageCol, "glass.jpg", onSurface, monoFont)
                        // Mini Hex & Context swatch strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(hexBg)
                                    .border(0.6.dp, hexAccent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("0xAF", style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont), color = hexAccent, maxLines = 1)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(contextBg)
                                    .border(0.6.dp, outline.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("Menu", style = MaterialTheme.typography.labelSmall.copy(fontFamily = uiFont), color = onSurface, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // Mini Progress + Media / Disk accent footer strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(outline.copy(alpha = 0.35f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(progressCol)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(diskCol, musicCol, videoCol, hexAccent).forEach { dotColor ->
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRow(
    icon: ImageVector,
    tint: Color,
    label: String,
    textColor: Color,
    monoFont: FontFamily
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
