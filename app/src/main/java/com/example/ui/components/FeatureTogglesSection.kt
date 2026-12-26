package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppPreferences

internal data class FeatureToggleSpec(
    val key: String,
    val group: String,
    val title: String,
    val subtitle: String,
    val isEnabled: (AppPreferences) -> Boolean
)

internal val ALL_FEATURE_SPECS = listOf(
    // Everyday Mode
    FeatureToggleSpec("dual_pane", "Everyday Mode Features", "Dual-Pane Split View", "Allow side-by-side and stacked split layouts") { it.featureDualPaneEnabled },
    FeatureToggleSpec("folder_tabs", "Everyday Mode Features", "Browser-Style Folder Tabs", "Show tab strip to open, switch, and close folders per pane") { it.featureFolderTabsEnabled },
    FeatureToggleSpec("bookmarks", "Everyday Mode Features", "Pinned Folder Bookmarks", "Allow pinning and jumping to favorite folders") { it.featureBookmarksEnabled },
    FeatureToggleSpec("recycle_bin", "Everyday Mode Features", "Recycle Bin / Trash", "Offer recoverable soft-delete to Trash") { it.featureRecycleBinEnabled },
    FeatureToggleSpec("text_editor", "Everyday Mode Features", "Text & Code Editor", "Built-in multi-tab text, script, and config editor") { it.featureTextEditorEnabled },
    FeatureToggleSpec("music_library", "Everyday Mode Features", "Music Library & Player", "Browse indexed music, playlists, and background playback") { it.featureMusicLibraryEnabled },
    FeatureToggleSpec("video_library", "Everyday Mode Features", "Video Library & Player", "Browse and play local videos with gestures and subtitles") { it.featureVideoLibraryEnabled },
    FeatureToggleSpec("image_gallery", "Everyday Mode Features", "Image Gallery Viewer", "Full-screen image viewer and gallery swiping") { it.featureImageGalleryEnabled },
    FeatureToggleSpec("pdf_viewer", "Everyday Mode Features", "PDF Document Viewer", "Built-in PDF page renderer") { it.featurePdfViewerEnabled },
    FeatureToggleSpec("theme_studio", "Everyday Mode Features", "Theme Studio & Fonts", "Create, edit, import, and export custom themes and fonts") { it.featureThemeStudioEnabled },

    // Power-User Mode
    FeatureToggleSpec("remote_storage", "Power-User Mode Features", "Remote Storage (WebDAV / FTP)", "Connect, browse, upload, and download from remote servers") { it.featureRemoteStorageEnabled },
    FeatureToggleSpec("archive_studio", "Power-User Mode Features", "Archive Studio & ZIP", "Create, convert, verify integrity, and repair archives") { it.featureArchiveStudioEnabled },
    FeatureToggleSpec("inline_archive", "Power-User Mode Features", "Inline Archive Tree Browsing", "Expand and browse ZIP, 7Z, TAR, ISO & IMG directly inside panes") { it.featureInlineArchiveBrowseEnabled },
    FeatureToggleSpec("dup_finder", "Power-User Mode Features", "Duplicate Finder & Fixer", "Hash-based duplicate scanning and cleanup") { it.featureDuplicateFinderEnabled },
    FeatureToggleSpec("app_manager", "Power-User Mode Features", "App & Package Manager", "Inspect installed apps, export APKs, and check APK/APKM/XAPK") { it.featureAppManagerEnabled },
    FeatureToggleSpec("bg_ops_service", "Power-User Mode Features", "Background Operations Service", "Keep active transfers alive with a foreground progress notification") { it.featureBackgroundOpsServiceEnabled },
    FeatureToggleSpec("op_queue", "Power-User Mode Features", "Operation Queue & Diagnostics", "Track multi-job queue history and error/event diagnostic logs") { it.featureOperationQueueEnabled },
    FeatureToggleSpec("drag_drop", "Power-User Mode Features", "Drag & Drop Transfers", "Allow dragging items across panes or dropping external URIs") { it.featureDragAndDropEnabled },
    FeatureToggleSpec("desktop_shortcuts", "Power-User Mode Features", "Desktop Keyboard Shortcuts", "Enable F1–F11 and Ctrl/Alt keyboard shortcuts") { it.featureDesktopShortcutsEnabled },
    FeatureToggleSpec("command_palette", "Power-User Mode Features", "Command Palette (Ctrl+Shift+P)", "Enable quick-launch searchable command palette") { it.featureCommandPaletteEnabled },

    // Workstation Mode
    FeatureToggleSpec("hex_editor", "Workstation Mode Features", "Hex & Firmware Editor", "Inspect and edit binary bytes and partition images") { it.featureHexEditorEnabled },
    FeatureToggleSpec("adv_search", "Workstation Mode Features", "Advanced Search", "Multi-criteria search by size, date, extension, and text") { it.featureAdvancedSearchEnabled },
    FeatureToggleSpec("disk_map", "Workstation Mode Features", "Disk Map Analyzer", "Visual storage breakdown and large-folder drill-down") { it.featureDiskMapEnabled },
    FeatureToggleSpec("properties_hashes", "Workstation Mode Features", "Properties & Checksums", "Detailed file info with MD5, SHA-1, SHA-256, and CRC32") { it.featurePropertiesHashesEnabled },
    FeatureToggleSpec("inline_telemetry", "Workstation Mode Features", "Inline High-Density Info", "Toggle point before storage, folders & files to slide down size, date & hashes") { it.featureInlineTelemetryEnabled },
    FeatureToggleSpec("addons", "Workstation Mode Features", "Add-ons & Extensions", "Run and manage PaneVault custom actions & add-on packages") { it.featureAddonsEnabled }
)

@Composable
fun FeatureTogglesContent(
    preferences: AppPreferences,
    onSetFeatureEnabled: (String, Boolean) -> Unit,
    onSetAllFeaturesEnabled: (Boolean) -> Unit,
    onApplyCoreOnly: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val enabledCount = remember(preferences) {
        ALL_FEATURE_SPECS.count { it.isEnabled(preferences) } + if (preferences.eqEnabled) 1 else 0
    }
    val totalCount = ALL_FEATURE_SPECS.size + 1

    val grouped = remember(query) {
        val q = query.trim().lowercase()
        val matching = if (q.isEmpty()) ALL_FEATURE_SPECS else ALL_FEATURE_SPECS.filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.group.lowercase().contains(q)
        }
        matching.groupBy { it.group }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "App Features & Module Switches ($enabledCount / $totalCount active)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Categorized by Everyday, Power-User, and Workstation mode profiles.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Filter features…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_feature_filter_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSetAllFeaturesEnabled(true) },
                    modifier = Modifier.weight(1f).testTag("settings_features_enable_all")
                ) { Text("Enable All", maxLines = 1) }
                OutlinedButton(
                    onClick = onApplyCoreOnly,
                    modifier = Modifier.weight(1f).testTag("settings_features_core_only")
                ) { Text("Core Only", maxLines = 1) }
            }
        }
    }

    grouped.forEach { (groupName, specs) ->
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(groupName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                specs.forEach { spec ->
                    val checked = spec.isEnabled(preferences)
                    FeatureToggleRow(
                        title = spec.title,
                        subtitle = spec.subtitle,
                        checked = checked,
                        onCheckedChange = { onSetFeatureEnabled(spec.key, it) },
                        tag = "feat_toggle_${spec.key}"
                    )
                }
                if (groupName == "Everyday Mode Features" &&
                    (query.isBlank() || "equalizer".contains(query.trim().lowercase()) || "eq".contains(query.trim().lowercase()))
                ) {
                    FeatureToggleRow(
                        title = "10-Band Audio Equalizer",
                        subtitle = "Enable RBJ parametric equalizer & preamp inside the audio player",
                        checked = preferences.eqEnabled,
                        onCheckedChange = onSetEqEnabled,
                        tag = "feat_toggle_eq"
                    )
                }
            }
        }
    }
}

@Composable
internal fun FeatureToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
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
            modifier = Modifier.testTag(tag)
        )
    }
}
