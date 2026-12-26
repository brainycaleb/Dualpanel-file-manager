package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FileNode
import com.example.data.audio.AudioDspManager
import com.example.data.addons.AddonAction
import com.example.data.addons.AddonExecutionResult
import com.example.data.addons.AddonPackage
import com.example.data.addons.RenamePreviewItem
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AddonManagerOverlay(
    addons: List<AddonPackage>,
    selectedNodes: List<FileNode>,
    activePaneLabel: String,
    oppositePaneLabel: String,
    addonMatchesSelection: (AddonAction, List<FileNode>) -> Boolean,
    readmeText: String,
    onImportPackage: () -> Unit,
    onCreateStarterTemplate: () -> Unit,
    onOpenAddonsFolder: () -> Unit,
    onToggleEnabled: (AddonPackage, Boolean) -> Unit,
    onUninstall: (AddonPackage) -> Unit,
    onRunAction: (AddonPackage, AddonAction) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    // 0 = Installed, 1 = Matching Selection, 2 = Developer Guide
    var selectedTab by remember { mutableIntStateOf(if (selectedNodes.isNotEmpty()) 1 else 0) }
    var inspectAddon by remember { mutableStateOf<AddonPackage?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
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
                        Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Add-on Packages",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${addons.count { it.isEnabled }} active • ${addons.size} installed • Sandboxed .pvaddon",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = onImportPackage,
                        modifier = Modifier.testTag("addon_import_btn")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import add-on package")
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("addon_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close add-on manager")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Action strip + Selection context
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Installed (${addons.size})") },
                    modifier = Modifier.testTag("addon_tab_installed")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = {
                        val matchCount = addons.filter { it.isEnabled }
                            .sumOf { pkg -> pkg.actions.count { addonMatchesSelection(it, selectedNodes) } }
                        Text("Actions ($matchCount)")
                    },
                    modifier = Modifier.testTag("addon_tab_actions")
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("Dev Guide") },
                    leadingIcon = { Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("addon_tab_guide")
                )
            }

            // Selection context pill
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedNodes.isEmpty()) {
                            "Target: $activePaneLabel (no files selected — showing global & folder actions)"
                        } else if (selectedNodes.size == 1) {
                            "Selected: ${selectedNodes.first().name}  •  Opposite: $oppositePaneLabel"
                        } else {
                            "Selected: ${selectedNodes.size} items in $activePaneLabel  •  Opposite: $oppositePaneLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (selectedTab) {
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
                                    onClick = onImportPackage,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("addon_import_primary_btn")
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import .pvaddon", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onOpenAddonsFolder,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("addon_open_folder_btn")
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Addons Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        item {
                            val activeDsp by AudioDspManager.activePreset.collectAsStateWithLifecycle()
                            val dspEnabled by AudioDspManager.dspEnabled.collectAsStateWithLifecycle()
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column {
                                                Text(
                                                    "Soundstage DSP Add-ons",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                                )
                                                Text(
                                                    if (dspEnabled) "${activeDsp.name} • Active in Music & Video" else "Bypassed • Toggle to enable DSP",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = dspEnabled,
                                            onCheckedChange = { AudioDspManager.toggleDsp(it) },
                                            modifier = Modifier.testTag("addons_dsp_master_switch")
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AudioDspManager.PRESETS.forEach { preset ->
                                            val selected = dspEnabled && activeDsp.id == preset.id
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    AudioDspManager.toggleDsp(true)
                                                    AudioDspManager.selectPreset(preset)
                                                },
                                                label = {
                                                    Text(
                                                        preset.name.substringBefore(" "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (addons.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            Icons.Rounded.Extension,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("No add-on packages installed", style = MaterialTheme.typography.titleSmall)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            "Import a .pvaddon ZIP archive or .pvaddon.json manifest, or generate a starter template in the Dev Guide.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(addons, key = { it.id }) { pkg ->
                                AddonPackageCard(
                                    pkg = pkg,
                                    onToggleEnabled = { enabled -> onToggleEnabled(pkg, enabled) },
                                    onInspect = { inspectAddon = pkg },
                                    onRunAction = { action -> onRunAction(pkg, action) },
                                    onUninstall = { onUninstall(pkg) }
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }

                1 -> {
                    val matchingPairs = remember(addons, selectedNodes) {
                        addons.filter { it.isEnabled }.flatMap { pkg ->
                            pkg.actions
                                .filter { addonMatchesSelection(it, selectedNodes) }
                                .map { action -> pkg to action }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (matchingPairs.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No enabled add-on actions match the current selection. Try selecting a text/media file or open the Installed tab to run any action directly.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(matchingPairs, key = { "${it.first.id}:${it.second.id}" }) { (pkg, action) ->
                                AddonActionRowCard(
                                    pkg = pkg,
                                    action = action,
                                    onRun = { onRunAction(pkg, action) }
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onCreateStarterTemplate,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("addon_create_template_btn")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Template", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenAddonsFolder,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Browse Addons", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = readmeText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    inspectAddon?.let { pkg ->
        AlertDialog(
            onDismissRequest = { inspectAddon = null },
            title = { Text("${pkg.name} v${pkg.version}", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ID: ${pkg.id}\nAuthor: ${pkg.author}\nAPI: v${pkg.apiVersion}\nCategory: ${pkg.category}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (pkg.permissions.isNotEmpty()) {
                        Text(
                            text = "Declared capabilities: ${pkg.permissions.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    HorizontalDivider()
                    Text(
                        text = pkg.readmeContent.ifBlank { pkg.description },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectAddon = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AddonPackageCard(
    pkg: AddonPackage,
    onToggleEnabled: (Boolean) -> Unit,
    onInspect: () -> Unit,
    onRunAction: (AddonAction) -> Unit,
    onUninstall: () -> Unit
) {
    val accent = remember(pkg.accentHex) { parseAccentColor(pkg.accentHex) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (pkg.isEnabled) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("addon_card_${pkg.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = addonIconForName(pkg.icon),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = pkg.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "v${pkg.version}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${pkg.category} • by ${pkg.author}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Switch(
                    checked = pkg.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("addon_toggle_${pkg.id}")
                )
            }

            if (pkg.description.isNotBlank()) {
                Text(
                    text = pkg.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action chips row
            if (pkg.isEnabled && pkg.actions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pkg.actions.forEach { action ->
                        OutlinedButton(
                            onClick = { onRunAction(action) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("addon_run_${action.id}")
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(action.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pkg.permissions.isEmpty()) "No special capabilities" else pkg.permissions.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onInspect) {
                    Text("README", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(
                    onClick = onUninstall,
                    modifier = Modifier.testTag("addon_uninstall_${pkg.id}")
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Uninstall ${pkg.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonActionRowCard(
    pkg: AddonPackage,
    action: AddonAction,
    onRun: () -> Unit
) {
    val accent = remember(pkg.accentHex) { parseAccentColor(pkg.accentHex) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(addonIconForName(pkg.icon), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(action.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${pkg.name} • ${action.type.displayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    maxLines = 1
                )
                if (action.description.isNotBlank()) {
                    Text(
                        text = action.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onRun,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Run")
            }
        }
    }
}

@Composable
fun AddonInputDialog(
    pkg: AddonPackage,
    action: AddonAction,
    onSubmit: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val values = remember(action.id) {
        mutableStateMapOf<String, String>().apply {
            action.inputs.forEach { put(it.key, it.defaultValue) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(action.name, style = MaterialTheme.typography.titleMedium)
                Text(pkg.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (action.description.isNotBlank()) {
                    Text(action.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                action.inputs.forEach { field ->
                    if (field.options.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(field.label, style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                field.options.forEach { option ->
                                    FilterChip(
                                        selected = (values[field.key] ?: field.defaultValue) == option,
                                        onClick = { values[field.key] = option },
                                        label = { Text(option) }
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = values[field.key].orEmpty(),
                            onValueChange = { values[field.key] = it },
                            label = { Text(field.label) },
                            placeholder = if (field.placeholder.isNotBlank()) {
                                { Text(field.placeholder) }
                            } else null,
                            singleLine = !field.multiline,
                            minLines = if (field.multiline) 3 else 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(values.toMap()) },
                modifier = Modifier.testTag("addon_input_run_btn")
            ) {
                Text("Run")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddonResultDialog(
    result: AddonExecutionResult,
    onSaveText: (fileName: String, content: String, toOpposite: Boolean) -> Unit,
    onApplyRename: (List<RenamePreviewItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    when (result) {
        is AddonExecutionResult.TextPreview -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(result.title, style = MaterialTheme.typography.titleMedium, maxLines = 2) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (result.savedPath != null) {
                            Text(
                                text = "Saved to: ${result.savedPath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = result.content.take(24_000),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(result.content)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy")
                            }
                            if (result.savedPath == null && result.canSaveToActive) {
                                Button(
                                    onClick = { onSaveText(result.suggestedFileName, result.content, false) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Save Active")
                                }
                            }
                            if (result.savedPath == null && result.canSaveToOpposite) {
                                OutlinedButton(
                                    onClick = { onSaveText(result.suggestedFileName, result.content, true) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Save → Other")
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
            )
        }

        is AddonExecutionResult.RenamePreview -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(result.title, style = MaterialTheme.typography.titleMedium) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        result.items.forEach { item ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.oldName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "to",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .size(14.dp)
                                    )
                                    Text(
                                        text = item.newName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onApplyRename(result.items) },
                        modifier = Modifier.testTag("addon_apply_rename_btn")
                    ) {
                        Text("Apply Rename")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }

        is AddonExecutionResult.StatusMessage -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(result.title, style = MaterialTheme.typography.titleMedium) },
                text = { Text(result.message, style = MaterialTheme.typography.bodyMedium) },
                confirmButton = { Button(onClick = onDismiss) { Text("OK") } }
            )
        }
    }
}

private fun addonIconForName(name: String): ImageVector = when (name.lowercase()) {
    "code" -> Icons.Rounded.Code
    "equalizer" -> Icons.Rounded.Equalizer
    "verified" -> Icons.Rounded.Verified
    "auto_fix" -> Icons.Rounded.AutoFixHigh
    "bolt" -> Icons.Rounded.Bolt
    "description" -> Icons.Rounded.Description
    "palette" -> Icons.Rounded.Palette
    "folder" -> Icons.Rounded.Folder
    else -> Icons.Rounded.Extension
}

private fun parseAccentColor(hex: String): Color {
    return runCatching { Color(AndroidColor.parseColor(hex)) }
        .getOrDefault(Color(0xFF4F7CFF))
}
