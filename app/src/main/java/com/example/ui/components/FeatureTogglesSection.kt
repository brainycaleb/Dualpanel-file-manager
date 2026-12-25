package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

private data class FeatureToggleSpec(
    val key: String,
    val group: String,
    val title: String,
    val subtitle: String,
    val isEnabled: (AppPreferences) -> Boolean
)

private val ALL_FEATURE_SPECS = listOf(
    // Workspace & Navigation
    FeatureToggleSpec("dual_pane", "Workspace & Navigation", "Dual-Pane Split View", "Allow side-by-side and stacked split layouts (off forces single pane)") { it.featureDualPaneEnabled },
    FeatureToggleSpec("folder_tabs", "Workspace & Navigation", "Browser-Style Folder Tabs", "Show tab strip to open, switch, and close multiple folders per pane") { it.featureFolderTabsEnabled },
    FeatureToggleSpec("bookmarks", "Workspace & Navigation", "Pinned Folder Bookmarks", "Allow pinning and jumping to favorite folders") { it.featureBookmarksEnabled },
    FeatureToggleSpec("recycle_bin", "Workspace & Navigation", "Recycle Bin / Trash", "Offer recoverable soft-delete to Trash instead of permanent removal") { it.featureRecycleBinEnabled },
    FeatureToggleSpec("drag_drop", "Workspace & Navigation", "Drag & Drop Transfers", "Allow dragging items across panes or dropping external URIs") { it.featureDragAndDropEnabled },
    FeatureToggleSpec("desktop_shortcuts", "Workspace & Navigation", "Desktop Keyboard Shortcuts", "Enable F1–F11 and Ctrl/Alt keyboard shortcuts") { it.featureDesktopShortcutsEnabled },
    FeatureToggleSpec("command_palette", "Workspace & Navigation", "Command Palette (Ctrl+Shift+P)", "Enable quick-launch searchable command palette") { it.featureCommandPaletteEnabled },
    FeatureToggleSpec("inline_telemetry", "Workspace & Navigation", "Inline High-Density Info", "Toggle point before storage, folders & files to slide down size, date, permissions, type & hashes") { it.featureInlineTelemetryEnabled },

    // Archives, Inspection & Editors
    FeatureToggleSpec("inline_archive", "Archives & Editors", "Inline Archive Tree Browsing", "Expand and browse ZIP, 7Z, TAR, ISO & IMG directly inside panes") { it.featureInlineArchiveBrowseEnabled },
    FeatureToggleSpec("archive_studio", "Archives & Editors", "Archive Studio", "Create, convert, verify integrity, and repair archives") { it.featureArchiveStudioEnabled },
    FeatureToggleSpec("disk_map", "Archives & Editors", "Disk Map Analyzer", "Visual storage breakdown and large-folder drill-down") { it.featureDiskMapEnabled },
    FeatureToggleSpec("adv_search", "Archives & Editors", "Advanced Search", "Multi-criteria search by size, date, extension, and text") { it.featureAdvancedSearchEnabled },
    FeatureToggleSpec("dup_finder", "Archives & Editors", "Duplicate Finder & Fixer", "Hash-based duplicate scanning and cleanup") { it.featureDuplicateFinderEnabled },
    FeatureToggleSpec("hex_editor", "Archives & Editors", "Hex Binary Editor", "Inspect and edit binary bytes including paged random-access reads") { it.featureHexEditorEnabled },
    FeatureToggleSpec("text_editor", "Archives & Editors", "Text & Code Editor", "Built-in multi-tab text, script, and config editor") { it.featureTextEditorEnabled },
    FeatureToggleSpec("pdf_viewer", "Archives & Editors", "PDF Document Viewer", "Built-in PDF page renderer") { it.featurePdfViewerEnabled },
    FeatureToggleSpec("properties_hashes", "Archives & Editors", "Properties & Checksums", "Detailed file info with MD5, SHA-1, SHA-256, and CRC32") { it.featurePropertiesHashesEnabled },

    // Media, Apps & Extensions
    FeatureToggleSpec("music_library", "Media, Apps & Extensions", "Music Library & Audio Player", "Browse indexed music, playlists, lyrics, and background playback") { it.featureMusicLibraryEnabled },
    FeatureToggleSpec("video_library", "Media, Apps & Extensions", "Video Library & Player", "Browse and play local videos with gestures and subtitles") { it.featureVideoLibraryEnabled },
    FeatureToggleSpec("image_gallery", "Media, Apps & Extensions", "Image Gallery Viewer", "Full-screen image viewer and gallery swiping") { it.featureImageGalleryEnabled },
    FeatureToggleSpec("app_manager", "Media, Apps & Extensions", "App & Package Manager", "Inspect installed apps, export APKs, and check APK/APKM/XAPK") { it.featureAppManagerEnabled },
    FeatureToggleSpec("addons", "Media, Apps & Extensions", "Add-ons & Extensions", "Run and manage PaneVault custom actions & add-on packages") { it.featureAddonsEnabled },

    // Network & Background Services
    FeatureToggleSpec("remote_storage", "Network & Background", "Remote Storage (WebDAV / FTP)", "Connect, browse, upload, and download from remote servers") { it.featureRemoteStorageEnabled },
    FeatureToggleSpec("bg_ops_service", "Network & Background", "Background Operations Service", "Keep active transfers alive with a foreground progress notification") { it.featureBackgroundOpsServiceEnabled },
    FeatureToggleSpec("op_queue", "Network & Background", "Operation Queue & Diagnostics", "Track multi-job queue history and error/event diagnostic logs") { it.featureOperationQueueEnabled },

    // Theme & Appearance
    FeatureToggleSpec("theme_studio", "Theme & Appearance", "Theme Studio & Custom Fonts", "Create, edit, import, and export custom themes and fonts") { it.featureThemeStudioEnabled }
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
                text = "Disable any function to hide its entry points and block shortcuts/triggers.",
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
                if (groupName == "Media, Apps & Extensions" &&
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
private fun FeatureToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
