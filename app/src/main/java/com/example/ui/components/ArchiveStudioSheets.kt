package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ArchiveEntryInfo
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.archive.ArchiveCategory
import com.example.data.archive.ArchiveCompressionLevel
import com.example.data.archive.ArchiveCreateOptions
import com.example.data.archive.ArchiveDetails
import com.example.data.archive.ArchiveEngineSpecs
import com.example.data.archive.ArchiveFormat
import com.example.data.archive.ArchiveIntegrityReport
import com.example.data.archive.ArchiveRepairReport
import com.example.data.archive.ZipEncryptionMode
import com.example.ui.theme.LocalPaneVaultColors

@Composable
fun CreateArchiveStudioDialog(
    selectedCount: Int,
    firstItemName: String,
    oppositeLabel: String,
    onCreate: (ArchiveCreateOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var category by remember { mutableStateOf(ArchiveCategory.ARCHIVAL_AND_COMPRESSION) }
    var format by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var level by remember { mutableStateOf(ArchiveCompressionLevel.BALANCED) }
    val defaultBase = remember(firstItemName, selectedCount) {
        if (selectedCount == 1 && firstItemName.isNotBlank()) {
            firstItemName.substringBeforeLast('.').ifBlank { "archive" }
        } else {
            "archive_${System.currentTimeMillis() % 10000}"
        }
    }
    var baseName by remember { mutableStateOf(defaultBase) }
    var encryption by remember { mutableStateOf(ZipEncryptionMode.NONE) }
    var password by remember { mutableStateOf("") }
    var splitPresetBytes by remember { mutableStateOf(0L) }
    var useCustomSplit by remember { mutableStateOf(false) }
    var customSplitValue by remember { mutableStateOf("10") }
    var customSplitIsKb by remember { mutableStateOf(false) }
    var useGenericNumericSplit by remember { mutableStateOf(false) }
    var saveToOpposite by remember { mutableStateOf(true) }
    var generateSidecar by remember { mutableStateOf(false) }

    val availableFormats = remember(category) { ArchiveFormat.creatableForCategory(category) }
    val effectiveSplitBytes = remember(splitPresetBytes, useCustomSplit, customSplitValue, customSplitIsKb) {
        if (useCustomSplit) {
            val num = customSplitValue.toLongOrNull() ?: 0L
            if (customSplitIsKb) num * 1024L else num * 1024L * 1024L
        } else splitPresetBytes
    }
    val previewExt = format.extension
    val isZipFamily = format == ArchiveFormat.ZIP || format == ArchiveFormat.ZIP_STORE
    val splitPreview = when {
        effectiveSplitBytes < 65536L -> null
        isZipFamily && !useGenericNumericSplit -> "${baseName.ifBlank { "archive" }}.z01, ${baseName.ifBlank { "archive" }}.zip"
        else -> "${baseName.ifBlank { "archive" }}.$previewExt.001, .002, ..."
    }

    var showCapabilityMatrix by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = LocalPaneVaultColors.current.archiveColor)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Archive Studio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "$selectedCount item(s) selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showCapabilityMatrix = true },
                    modifier = Modifier.testTag("archive_studio_matrix_btn")
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = "Archive Format Matrix")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mode tabs: Archive+Compress / Archival / Compress
                Text("Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArchiveCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                val firstFmt = ArchiveFormat.creatableForCategory(cat).firstOrNull()
                                if (firstFmt != null) format = firstFmt
                            },
                            label = { Text(cat.label, maxLines = 1) }
                        )
                    }
                }
                Text(
                    category.subtitle + if (category == ArchiveCategory.COMPRESSION_ONLY && selectedCount > 1) {
                        " (multiple items auto-wrapped in TAR)"
                    } else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Format picker
                Text("Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableFormats.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.displayName, maxLines = 1) }
                        )
                    }
                }

                // Archive Name
                OutlinedTextField(
                    value = baseName,
                    onValueChange = { baseName = it },
                    label = { Text("Archive name") },
                    suffix = { Text(".$previewExt") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("archive_studio_name_input")
                )

                // Compression level
                if (format.supportsCompressionLevel) {
                    Text("Compression Level", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ArchiveCompressionLevel.entries.forEach { lvl ->
                            FilterChip(
                                selected = level == lvl,
                                onClick = { level = lvl },
                                label = { Text(lvl.label, maxLines = 1) }
                            )
                        }
                    }
                }

                // Password / Encryption
                if (format.supportsPassword && isZipFamily) {
                    Text("Encryption", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ZipEncryptionMode.entries.forEach { mode ->
                            FilterChip(
                                selected = encryption == mode,
                                onClick = { encryption = mode },
                                label = { Text(mode.label, maxLines = 1) }
                            )
                        }
                    }
                    AnimatedVisibility(visible = encryption != ZipEncryptionMode.NONE) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Archive password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Split Volumes (ALL formats!)
                Text("Split into Volumes", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val presets = listOf(
                    0L to "Off",
                    1L * 1024 * 1024 to "1 MB",
                    5L * 1024 * 1024 to "5 MB",
                    10L * 1024 * 1024 to "10 MB",
                    25L * 1024 * 1024 to "25 MB",
                    50L * 1024 * 1024 to "50 MB",
                    100L * 1024 * 1024 to "100 MB",
                    700L * 1024 * 1024 to "700 MB"
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (bytes, lbl) ->
                        FilterChip(
                            selected = !useCustomSplit && splitPresetBytes == bytes,
                            onClick = {
                                useCustomSplit = false
                                splitPresetBytes = bytes
                            },
                            label = { Text(lbl, maxLines = 1) }
                        )
                    }
                    FilterChip(
                        selected = useCustomSplit,
                        onClick = { useCustomSplit = true },
                        label = { Text("Custom", maxLines = 1) }
                    )
                }

                AnimatedVisibility(visible = useCustomSplit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customSplitValue,
                            onValueChange = { customSplitValue = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Part size") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = customSplitIsKb,
                            onClick = { customSplitIsKb = true },
                            label = { Text("KB") }
                        )
                        FilterChip(
                            selected = !customSplitIsKb,
                            onClick = { customSplitIsKb = false },
                            label = { Text("MB") }
                        )
                    }
                }

                if (isZipFamily && effectiveSplitBytes >= 65536L) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !useGenericNumericSplit,
                            onClick = { useGenericNumericSplit = false },
                            label = { Text("ZIP Split (.z01/.zip)") }
                        )
                        FilterChip(
                            selected = useGenericNumericSplit,
                            onClick = { useGenericNumericSplit = true },
                            label = { Text("Parts (.001/.002)") }
                        )
                    }
                }
                if (splitPreview != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Output volumes: $splitPreview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Destination & Checksum sidecar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Save to opposite pane ($oppositeLabel)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = saveToOpposite, onCheckedChange = { saveToOpposite = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Create .sha256 checksum file", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = generateSidecar, onCheckedChange = { generateSidecar = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = baseName.trim().ifBlank { "archive" }
                    onCreate(
                        ArchiveCreateOptions(
                            archiveName = "$clean.$previewExt",
                            format = format,
                            level = level,
                            password = if (encryption != ZipEncryptionMode.NONE) password else "",
                            encryptionMode = encryption,
                            splitSizeBytes = if (effectiveSplitBytes >= 65536L) effectiveSplitBytes else 0L,
                            useGenericNumericSplit = useGenericNumericSplit,
                            saveToOppositePane = saveToOpposite,
                            generateChecksumSidecar = generateSidecar
                        )
                    )
                },
                modifier = Modifier.testTag("archive_studio_create_btn")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showCapabilityMatrix) {
        ArchiveCapabilityMatrixDialog(onDismiss = { showCapabilityMatrix = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveStudioSheet(
    node: FileNode,
    entries: List<ArchiveEntryInfo>,
    details: ArchiveDetails?,
    activePassword: String,
    oppositeLabel: String,
    isBusy: Boolean,
    onUnlockWithPassword: (String) -> Unit,
    onExtractAll: () -> Unit,
    onExtractSelected: (Set<String>) -> Unit,
    onAddFromOpposite: (String) -> Unit,
    onDeleteEntries: (Set<String>) -> Unit,
    onRenameEntry: (String, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onVerify: () -> Unit,
    onRepair: () -> Unit,
    onConvert: (ArchiveCreateOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedEntries by remember { mutableStateOf<Set<String>>(emptySet()) }
    var passwordDraft by remember(activePassword) { mutableStateOf(activePassword) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var showConvertDialog by remember { mutableStateOf(false) }
    var showSplitDetails by remember { mutableStateOf(false) }
    var showCapabilityMatrix by remember { mutableStateOf(false) }

    val filtered = remember(entries, searchQuery) {
        if (searchQuery.isBlank()) entries
        else entries.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }
    val isEditable = details?.isEditable == true
    val fmtLabel = details?.format?.displayName ?: "ARCHIVE"
    val ratio = details?.compressionRatioPercent ?: 0

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.FolderZip,
                    contentDescription = null,
                    tint = LocalPaneVaultColors.current.archiveColor,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        node.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        add(fmtLabel)
                        if (details?.isSplitVolume == true) add("${details.splitVolumeCount} volumes")
                        add("${entries.size} entries")
                        val sizeShown = details?.compressedTotalBytes?.takeIf { it > 0L } ?: node.sizeBytes
                        add(FileClassifier.formatBytes(sizeShown))
                        if (ratio > 0) add("-$ratio%")
                    }.joinToString(" • ")
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onExtractAll,
                    modifier = Modifier.testTag("extract_archive_btn")
                ) {
                    Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("→ $oppositeLabel", maxLines = 1)
                }
            }

            // Split Archive Volume Banner
            if (details?.isSplitVolume == true) {
                val missing = details.missingVolumeNames
                Surface(
                    color = if (missing.isNotEmpty()) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showSplitDetails = !showSplitDetails }
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (missing.isNotEmpty()) {
                                "Incomplete split archive: missing ${missing.size} volume(s)"
                            } else {
                                "Multi-volume split archive (${details.splitVolumeCount} parts joined automatically)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (missing.isNotEmpty()) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        AnimatedVisibility(visible = showSplitDetails || missing.isNotEmpty()) {
                            Column(modifier = Modifier.padding(top = 4.dp)) {
                                details.splitVolumeNames.take(12).forEach { part ->
                                    Text(
                                        "• $part",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                missing.forEach { miss ->
                                    Text(
                                        "✗ Missing: $miss",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Warning / Damage Banner with quick Repair button
            details?.warningMessage?.let { warn ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            warn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (details.isRepairable) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(onClick = onRepair, modifier = Modifier.testTag("archive_banner_repair_btn")) {
                                Text("Repair")
                            }
                        }
                    }
                }
            }

            // Password Unlock Bar
            if (details?.isEncrypted == true || details?.isPasswordRequired == true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text("Archive password") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onUnlockWithPassword(passwordDraft) }) {
                        Text("Unlock")
                    }
                }
            }

            // Action Toolbar Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = onVerify,
                    leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Verify") },
                    modifier = Modifier.testTag("archive_verify_btn")
                )
                FilterChip(
                    selected = false,
                    onClick = onRepair,
                    leadingIcon = { Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Repair") },
                    modifier = Modifier.testTag("archive_repair_btn")
                )
                FilterChip(
                    selected = false,
                    onClick = { showConvertDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Convert") },
                    modifier = Modifier.testTag("archive_convert_btn")
                )
                FilterChip(
                    selected = false,
                    onClick = { showCapabilityMatrix = true },
                    leadingIcon = { Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Format Matrix") },
                    modifier = Modifier.testTag("archive_sheet_matrix_btn")
                )
                if (isEditable) {
                    FilterChip(
                        selected = false,
                        onClick = { onAddFromOpposite("") },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Add from $oppositeLabel") },
                        modifier = Modifier.testTag("archive_add_files_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { showNewFolderDialog = true },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("New Folder") }
                    )
                }
                if (selectedEntries.isNotEmpty()) {
                    FilterChip(
                        selected = true,
                        onClick = { onExtractSelected(selectedEntries) },
                        leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Extract (${selectedEntries.size})") }
                    )
                    if (isEditable) {
                        FilterChip(
                            selected = true,
                            onClick = {
                                onDeleteEntries(selectedEntries)
                                selectedEntries = emptySet()
                            },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Delete (${selectedEntries.size})") }
                        )
                    }
                }
            }

            if (details != null && !isEditable && details.warningMessage == null && !details.isSplitVolume) {
                Text(
                    "${details.format.displayName} is read-only — tap Convert to re-pack as ZIP, 7Z, or TAR to edit entries.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter entries…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Entry list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
            ) {
                items(filtered, key = { it.name }) { entry ->
                    val checked = entry.name in selectedEntries
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable {
                                selectedEntries = if (checked) selectedEntries - entry.name else selectedEntries + entry.name
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selectedEntries = if (it) selectedEntries + entry.name else selectedEntries - entry.name
                            }
                        )
                        Icon(
                            if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = if (entry.isDirectory) LocalPaneVaultColors.current.archiveColor
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    entry.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (entry.encrypted) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = "Encrypted",
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            val sub = buildList {
                                if (!entry.isDirectory && entry.sizeBytes > 0L) add(FileClassifier.formatBytes(entry.sizeBytes))
                                if (entry.compressionMethod.isNotBlank()) add(entry.compressionMethod)
                            }.joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(
                                    sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isEditable) {
                            IconButton(
                                onClick = {
                                    renameTarget = entry.name
                                    renameDraft = entry.name.trimEnd('/')
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.DriveFileRenameOutline,
                                    contentDescription = "Rename entry",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteEntries(setOf(entry.name)) }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder in Archive") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder path (e.g. docs/notes)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = newFolderName.trim()
                    if (v.isNotEmpty()) onCreateFolder(v)
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { oldName ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Entry") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("New entry path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = renameDraft.trim()
                    if (v.isNotEmpty() && v != oldName) onRenameEntry(oldName, v)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showConvertDialog) {
        ConvertArchiveDialog(
            sourceName = node.name,
            oppositeLabel = oppositeLabel,
            onConvert = { opts ->
                showConvertDialog = false
                onConvert(opts)
            },
            onDismiss = { showConvertDialog = false }
        )
    }

    if (showCapabilityMatrix) {
        ArchiveCapabilityMatrixDialog(onDismiss = { showCapabilityMatrix = false })
    }
}

@Composable
private fun ConvertArchiveDialog(
    sourceName: String,
    oppositeLabel: String,
    onConvert: (ArchiveCreateOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var targetFmt by remember { mutableStateOf(ArchiveFormat.ZIP) }
    var splitMb by remember { mutableStateOf(0) }
    var saveToOpp by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convert Archive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Re-pack $sourceName into:", style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArchiveFormat.convertibleTargets().forEach { fmt ->
                        FilterChip(
                            selected = targetFmt == fmt,
                            onClick = { targetFmt = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }
                Text("Optional Split Size", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "Off", 10 to "10 MB", 25 to "25 MB", 100 to "100 MB").forEach { (mb, lbl) ->
                        FilterChip(
                            selected = splitMb == mb,
                            onClick = { splitMb = mb },
                            label = { Text(lbl) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Save to opposite pane ($oppositeLabel)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = saveToOpp, onCheckedChange = { saveToOpp = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConvert(
                    ArchiveCreateOptions(
                        archiveName = sourceName,
                        format = targetFmt,
                        splitSizeMb = splitMb,
                        saveToOppositePane = saveToOpp
                    )
                )
            }) { Text("Convert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ArchiveIntegrityReportDialog(
    report: ArchiveIntegrityReport,
    onRepairNow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (report.healthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (report.healthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(if (report.healthy) "Archive Healthy" else "Integrity Issues Found")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(report.summary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Format: ${report.format.displayName} • Total: ${report.totalEntries} • Valid: ${report.validEntries} • Damaged: ${report.corruptEntries}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.issues.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    report.issues.forEach { issue ->
                        Text(
                            "• $issue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!report.healthy) {
                Button(onClick = {
                    onDismiss()
                    onRepairNow()
                }) { Text("Repair Archive") }
            } else {
                Button(onClick = onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            if (!report.healthy) TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ArchiveRepairReportDialog(
    report: ArchiveRepairReport,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (report.success) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (report.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(if (report.success) "Repair Complete" else "Repair Unsuccessful")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Method: ${report.formatUsed}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (report.success) {
                    Text(
                        "Saved to: ${report.outputName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    "Recovered: ${report.recoveredEntries} • Partial: ${report.salvagedPartialEntries} • Skipped: ${report.skippedEntries}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.notes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    report.notes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun ArchiveCapabilityMatrixDialog(
    onDismiss: () -> Unit
) {
    val formats = remember { ArchiveFormat.documentedFormats() }
    var filterCategory by remember { mutableStateOf<ArchiveCategory?>(null) }
    val visibleFormats = remember(filterCategory) {
        if (filterCategory == null) formats else formats.filter { it.category == filterCategory }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.MenuBook,
                contentDescription = null,
                tint = LocalPaneVaultColors.current.archiveColor
            )
        },
        title = { Text("Archive Engine Reference") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "Safety & Streaming Architecture",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            "• Zip-Slip canonical traversal defense • ${ArchiveEngineSpecs.STREAM_BUFFER_KB} KB chunked I/O\n" +
                                "• Bomb caps: ${ArchiveEngineSpecs.MAX_ENTRIES_INSPECT} inspect / ${ArchiveEngineSpecs.MAX_ENTRIES_EXTRACT} extract / ${ArchiveEngineSpecs.MAX_EXTRACT_GIB} GiB max\n" +
                                "• Atomic copy-on-write rebuild for TAR/7Z/ISO + SHA-256 sidecars",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = filterCategory == null,
                        onClick = { filterCategory = null },
                        label = { Text("All (${formats.size})") }
                    )
                    ArchiveCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = filterCategory == cat,
                            onClick = { filterCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleFormats, key = { it.name }) { fmt ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${fmt.displayName} (.${fmt.extension})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        fmt.category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "Magic: ${fmt.magicSignature}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val caps = buildList {
                                    add("Read")
                                    if (fmt.supportsCreate) add("Create")
                                    if (fmt.supportsEdit) add("Edit")
                                    if (fmt.supportsPassword) add("Encrypt")
                                    if (fmt.supportsSplit) add("Split")
                                    if (fmt.supportsRepair) add("Repair")
                                }.joinToString(" • ")
                                Text(
                                    caps,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                                if (fmt.supportsRepair) {
                                    Text(
                                        "Recovery: ${fmt.repairStrategy}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}
