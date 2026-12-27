package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import com.example.data.BackendType
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.FileSystemRepository
import com.example.data.PreferencesRepository
import com.example.data.RootShellManager
import com.example.data.StorageLocation
import com.example.data.trash.BookmarksRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class PaneVaultBrowserMode {
    OPEN_FILE,
    OPEN_MULTIPLE_FILES,
    SAVE_AS,
    PICK_FOLDER
}

private data class BrowserCrumb(
    val label: String,
    val path: String,
    val uri: Uri?,
    val backend: BackendType
)

/**
 * Universal self-sufficient in-app file & folder browser backed exclusively by PaneVault's
 * storage engine ([FileSystemRepository], [PreferencesRepository], [BookmarksRepository]).
 * Eliminates all calls to Android's stock file manager across the entire application.
 */
@Composable
fun PaneVaultFileBrowserDialog(
    mode: PaneVaultBrowserMode,
    title: String,
    subtitle: String = "Browse PaneVault storage directly",
    extensionFilter: List<String>? = null,
    filterLabel: String = "Matching Files",
    defaultSaveFileName: String = "output.bin",
    initialFolderPath: String? = null,
    onFilesSelected: (List<FileNode>) -> Unit = {},
    onSaveTargetSelected: (dirCrumbPath: String, dirUri: Uri?, dirBackend: BackendType, fileName: String) -> Unit = { _, _, _, _ -> },
    onFolderSelected: (dirPath: String, dirUri: Uri?, dirBackend: BackendType) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val rootShell = remember { RootShellManager() }
    val repo = remember { FileSystemRepository(context.applicationContext, rootShell) }
    val prefsRepo = remember { PreferencesRepository(context.applicationContext) }
    val bookmarksRepo = remember { BookmarksRepository(context.applicationContext) }

    var locations by remember { mutableStateOf<List<StorageLocation>>(emptyList()) }
    var rootEnabled by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(true) }
    val navStack = remember { mutableStateListOf<BrowserCrumb>() }
    var entries by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyMatching by remember { mutableStateOf(!extensionFilter.isNullOrEmpty() && mode != PaneVaultBrowserMode.SAVE_AS && mode != PaneVaultBrowserMode.PICK_FOLDER) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var saveFileName by remember(defaultSaveFileName) { mutableStateOf(defaultSaveFileName) }
    val selectedNodes = remember { mutableStateListOf<FileNode>() }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val prefs = runCatching { prefsRepo.preferencesFlow.first() }.getOrNull()
            val safBookmarks = prefs?.safBookmarks.orEmpty()
            val allowRoot = prefs?.rootModeEnabled == true
            val hidden = prefs?.showHiddenFiles ?: true
            val locs = mutableListOf<StorageLocation>()
            val seen = HashSet<String>()

            if (!initialFolderPath.isNullOrBlank()) {
                val initDir = File(initialFolderPath)
                if (initDir.exists() && initDir.isDirectory && seen.add("${BackendType.LOCAL}:${initDir.absolutePath}")) {
                    locs.add(
                        StorageLocation(
                            id = "initial_dir",
                            label = initDir.name.ifBlank { "Current" },
                            subtitle = initDir.absolutePath,
                            path = initDir.absolutePath,
                            backend = BackendType.LOCAL
                        )
                    )
                }
            }

            val dl = runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull()
            if (dl != null && dl.exists() && seen.add("${BackendType.LOCAL}:${dl.absolutePath}")) {
                locs.add(
                    StorageLocation(
                        id = "device_downloads",
                        label = "Download",
                        subtitle = dl.absolutePath,
                        path = dl.absolutePath,
                        backend = BackendType.LOCAL
                    )
                )
            }

            repo.buildStorageLocations(safBookmarks = safBookmarks, rootGranted = allowRoot).forEach { loc ->
                if (seen.add("${loc.backend}:${loc.path}")) {
                    locs.add(loc)
                }
            }

            runCatching { bookmarksRepo.loadBookmarks() }.getOrDefault(emptyList()).forEach { bm ->
                val uri = bm.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (seen.add("${bm.backend}:${bm.path}")) {
                    locs.add(
                        StorageLocation(
                            id = "bookmark:${bm.id}",
                            label = bm.label,
                            subtitle = bm.path,
                            path = bm.path,
                            uri = uri,
                            backend = bm.backend,
                            isRemovableOrSaf = bm.backend == BackendType.SAF
                        )
                    )
                }
            }
            Triple(locs, allowRoot, hidden)
        }

        locations = loaded.first
        rootEnabled = loaded.second
        showHidden = loaded.third
        val firstLoc = loaded.first.firstOrNull { it.id == "initial_dir" }
            ?: loaded.first.firstOrNull { it.id == "internal_shared" }
            ?: loaded.first.firstOrNull()
        if (firstLoc != null) {
            navStack.clear()
            navStack.add(BrowserCrumb(firstLoc.label, firstLoc.path, firstLoc.uri, firstLoc.backend))
        } else {
            isLoading = false
            errorMessage = "No accessible storage locations found in PaneVault."
        }
    }

    val currentCrumb = navStack.lastOrNull()

    LaunchedEffect(currentCrumb, refreshTick) {
        if (currentCrumb == null) return@LaunchedEffect
        isLoading = true
        errorMessage = null
        repo.listDirectory(
            path = currentCrumb.path,
            uri = currentCrumb.uri,
            backend = currentCrumb.backend,
            rootEnabled = rootEnabled
        ).fold(
            onSuccess = { list ->
                entries = list
                isLoading = false
            },
            onFailure = { err ->
                entries = emptyList()
                errorMessage = err.message ?: "Unable to read this folder in PaneVault."
                isLoading = false
            }
        )
    }

    val normalizedExts = remember(extensionFilter) {
        extensionFilter?.map { it.trim().trimStart('.').lowercase(Locale.ROOT) }?.toSet()
    }

    val filteredEntries by remember(entries, searchQuery, onlyMatching, showHidden, mode, normalizedExts) {
        derivedStateOf {
            val q = searchQuery.trim()
            entries.asSequence()
                .filter { node -> showHidden || !node.isHidden }
                .filter { node -> mode != PaneVaultBrowserMode.PICK_FOLDER || node.isDirectory }
                .filter { node -> q.isEmpty() || node.name.contains(q, ignoreCase = true) }
                .filter { node ->
                    if (node.isDirectory || !onlyMatching || normalizedExts.isNullOrEmpty()) return@filter true
                    val lowerName = node.name.lowercase(Locale.ROOT)
                    normalizedExts.any { ext -> lowerName.endsWith(".$ext") || node.extension.equals(ext, ignoreCase = true) }
                }
                .sortedWith(
                    compareByDescending<FileNode> { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.ROOT) }
                )
                .toList()
        }
    }

    val goUpOrDismiss: () -> Unit = {
        if (navStack.size > 1) {
            navStack.removeAt(navStack.lastIndex)
            searchQuery = ""
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { goUpOrDismiss() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .testTag("panevault_file_browser_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = goUpOrDismiss, modifier = Modifier.testTag("pv_browser_back_btn")) {
                        Icon(
                            imageVector = if (navStack.size > 1) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                            contentDescription = if (navStack.size > 1) "Up folder" else "Close browser"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = "PANEVAULT",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showHidden = !showHidden }) {
                        Icon(
                            imageVector = if (showHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (showHidden) "Hide hidden files" else "Show hidden files",
                            tint = if (showHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Storage roots strip
                if (locations.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        locations.forEach { loc ->
                            val isActive = currentCrumb?.backend == loc.backend &&
                                navStack.firstOrNull()?.path == loc.path
                            FilterChip(
                                selected = isActive,
                                onClick = {
                                    navStack.clear()
                                    navStack.add(BrowserCrumb(loc.label, loc.path, loc.uri, loc.backend))
                                    searchQuery = ""
                                },
                                leadingIcon = {
                                    Icon(browserLocIcon(loc), contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(loc.label, maxLines = 1, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // Breadcrumbs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    navStack.forEachIndexed { idx, crumb ->
                        if (idx > 0) {
                            Text("›", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp)
                        }
                        val isLast = idx == navStack.lastIndex
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLast) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !isLast) {
                                    while (navStack.size > idx + 1) navStack.removeAt(navStack.lastIndex)
                                    searchQuery = ""
                                }
                        ) {
                            Text(
                                text = crumb.label,
                                fontSize = 11.sp,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.Monospace,
                                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Search & optional extension filter toggle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search this folder…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!normalizedExts.isNullOrEmpty() && mode != PaneVaultBrowserMode.PICK_FOLDER) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = onlyMatching,
                                onClick = { onlyMatching = true },
                                label = { Text(filterLabel, fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = !onlyMatching,
                                onClick = { onlyMatching = false },
                                label = { Text("All Files", fontSize = 11.sp) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Content list
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator()
                                Text("Loading PaneVault storage…", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        errorMessage != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(36.dp))
                                Text("Unable to open folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(errorMessage ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (navStack.size > 1) {
                                        OutlinedButton(onClick = { navStack.removeAt(navStack.lastIndex) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Text("Back")
                                        }
                                    }
                                    Button(onClick = { refreshTick++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }

                        filteredEntries.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp))
                                Text(
                                    text = if (onlyMatching && !normalizedExts.isNullOrEmpty()) "No matching files here" else "Empty folder",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (onlyMatching && !normalizedExts.isNullOrEmpty()) {
                                    TextButton(onClick = { onlyMatching = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Show All Files")
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(filteredEntries, key = { it.id }) { node ->
                                    val isSelected = selectedNodes.any { it.id == node.id }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            node.isDirectory -> MaterialTheme.colorScheme.surfaceContainerLow
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (node.isDirectory) {
                                                    navStack.add(BrowserCrumb(node.name, node.path, node.uri, node.backend))
                                                    searchQuery = ""
                                                } else if (mode == PaneVaultBrowserMode.OPEN_MULTIPLE_FILES) {
                                                    if (isSelected) selectedNodes.removeAll { it.id == node.id }
                                                    else selectedNodes.add(node)
                                                } else if (mode == PaneVaultBrowserMode.SAVE_AS) {
                                                    saveFileName = node.name
                                                } else {
                                                    onFilesSelected(listOf(node))
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (!node.isDirectory && mode == PaneVaultBrowserMode.OPEN_MULTIPLE_FILES) {
                                                Icon(
                                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                    contentDescription = if (isSelected) "Selected" else "Not selected",
                                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = browserNodeIcon(node),
                                                    contentDescription = null,
                                                    tint = if (node.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = node.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (node.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                                                    fontFamily = if (!node.isDirectory) FontFamily.Monospace else FontFamily.Default,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (node.isDirectory) {
                                                        when (node.backend) {
                                                            BackendType.SAF -> "Mounted Folder"
                                                            BackendType.ROOT -> "System Folder (Root)"
                                                            BackendType.LOCAL -> "Folder"
                                                        }
                                                    } else {
                                                        FileClassifier.formatBytes(node.sizeBytes)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom bar (Save-As filename field or action buttons)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (mode == PaneVaultBrowserMode.SAVE_AS) {
                        OutlinedTextField(
                            value = saveFileName,
                            onValueChange = { saveFileName = it },
                            label = { Text("File name") },
                            leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pv_browser_save_filename")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (mode) {
                                PaneVaultBrowserMode.OPEN_MULTIPLE_FILES ->
                                    if (selectedNodes.isEmpty()) "Select files" else "${selectedNodes.size} selected"
                                PaneVaultBrowserMode.SAVE_AS ->
                                    "Save inside: ${currentCrumb?.label ?: "Folder"}"
                                PaneVaultBrowserMode.PICK_FOLDER ->
                                    "Folder: ${currentCrumb?.label ?: "—"}"
                                PaneVaultBrowserMode.OPEN_FILE ->
                                    "Tap a file to select"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Cancel")
                        }
                        when (mode) {
                            PaneVaultBrowserMode.OPEN_MULTIPLE_FILES -> {
                                Button(
                                    onClick = { onFilesSelected(selectedNodes.toList()) },
                                    enabled = selectedNodes.isNotEmpty(),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("pv_browser_confirm_btn")
                                ) {
                                    Text("Select (${selectedNodes.size})")
                                }
                            }
                            PaneVaultBrowserMode.SAVE_AS -> {
                                val cleanName = saveFileName.trim()
                                Button(
                                    onClick = {
                                        val c = currentCrumb ?: return@Button
                                        onSaveTargetSelected(c.path, c.uri, c.backend, cleanName)
                                    },
                                    enabled = cleanName.isNotEmpty() && currentCrumb != null,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("pv_browser_save_btn")
                                ) {
                                    Text("Save Here")
                                }
                            }
                            PaneVaultBrowserMode.PICK_FOLDER -> {
                                Button(
                                    onClick = {
                                        val c = currentCrumb ?: return@Button
                                        onFolderSelected(c.path, c.uri, c.backend)
                                    },
                                    enabled = currentCrumb != null,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("pv_browser_pick_folder_btn")
                                ) {
                                    Text("Use Folder")
                                }
                            }
                            PaneVaultBrowserMode.OPEN_FILE -> Unit
                        }
                    }
                }
            }
        }
    }
}

/**
 * Helper to resolve a picked [FileNode] into a local readable [File] (zero-copy for LOCAL,
 * streamed into cache for SAF, copied via `su` for ROOT).
 */
suspend fun stagePaneVaultNodeToFile(
    context: Context,
    node: FileNode,
    cacheSubdir: String = "pv_staged"
): File? = withContext(Dispatchers.IO) {
    when (node.backend) {
        BackendType.LOCAL -> File(node.path).takeIf { it.exists() && it.isFile }
        BackendType.SAF -> {
            val uri = node.uri ?: return@withContext null
            runCatching {
                val cacheDir = File(context.cacheDir, cacheSubdir).apply { mkdirs() }
                val safeName = node.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file.bin" }
                val dst = File(cacheDir, "${System.currentTimeMillis()}_$safeName")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dst).use { out -> input.copyTo(out) }
                } ?: return@runCatching null
                dst.takeIf { it.exists() }
            }.getOrNull()
        }
        BackendType.ROOT -> {
            runCatching {
                val root = RootShellManager()
                val cacheDir = File(context.cacheDir, cacheSubdir).apply { mkdirs() }
                val safeName = node.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file.bin" }
                val dst = File(cacheDir, "${node.path.hashCode().toUInt()}_$safeName")
                val res = root.execRoot("cp -f ${root.escapeArg(node.path)} ${root.escapeArg(dst.absolutePath)} && chmod 644 ${root.escapeArg(dst.absolutePath)}")
                if (res.isSuccess && dst.exists()) dst else null
            }.getOrNull()
        }
    }
}

/**
 * Helper to write bytes directly to a chosen PaneVault directory target (supports LOCAL & SAF).
 */
suspend fun writeBytesToPaneVaultTarget(
    context: Context,
    dirPath: String,
    dirUri: Uri?,
    dirBackend: BackendType,
    fileName: String,
    bytes: ByteArray,
    mimeType: String = "application/octet-stream"
): Result<String> = withContext(Dispatchers.IO) {
    val cleanName = fileName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "output.bin" }
    runCatching {
        when (dirBackend) {
            BackendType.LOCAL -> {
                val dir = File(dirPath).apply { mkdirs() }
                val target = File(dir, cleanName)
                target.writeBytes(bytes)
                target.absolutePath
            }
            BackendType.SAF -> {
                val tree = dirUri?.let { DocumentFile.fromTreeUri(context, it) }
                    ?: error("Mounted folder unavailable")
                val existing = tree.findFile(cleanName)
                val doc = existing ?: tree.createFile(mimeType, cleanName)
                    ?: error("Could not create file in mounted folder")
                context.contentResolver.openOutputStream(doc.uri, "wt")?.use { out ->
                    out.write(bytes)
                } ?: error("Cannot write to mounted folder")
                cleanName
            }
            BackendType.ROOT -> {
                val root = RootShellManager()
                val tmp = File(context.cacheDir, "pv_save_${System.currentTimeMillis()}_$cleanName")
                try {
                    tmp.writeBytes(bytes)
                    val dest = if (dirPath.endsWith("/")) "$dirPath$cleanName" else "$dirPath/$cleanName"
                    val res = root.execRoot("cp -f ${root.escapeArg(tmp.absolutePath)} ${root.escapeArg(dest)}")
                    if (!res.isSuccess) error(res.stderr.ifBlank { "Root save failed" })
                    dest
                } finally {
                    tmp.delete()
                }
            }
        }
    }
}

/**
 * Resolves a picked [FileNode] to a readable content/file [Uri] (for APIs that accept a Uri).
 */
suspend fun resolvePaneVaultNodeToUri(
    context: Context,
    node: FileNode
): Uri? = withContext(Dispatchers.IO) {
    when (node.backend) {
        BackendType.SAF -> node.uri
        BackendType.LOCAL -> File(node.path).takeIf { it.exists() }?.let { Uri.fromFile(it) }
        BackendType.ROOT -> stagePaneVaultNodeToFile(context, node)?.let { Uri.fromFile(it) }
    }
}

private fun browserLocIcon(loc: StorageLocation): ImageVector = when {
    loc.id == "initial_dir" -> Icons.Rounded.FolderOpen
    loc.id == "device_downloads" -> Icons.Rounded.Download
    loc.id == "internal_shared" -> Icons.Rounded.PhoneAndroid
    loc.id == "system_root" -> Icons.Rounded.Security
    loc.id.startsWith("bookmark:") -> Icons.Rounded.Bookmark
    loc.id.startsWith("saf:") -> Icons.Rounded.FolderOpen
    loc.id.startsWith("extvol:") || loc.id.startsWith("extdir:") -> Icons.Rounded.Usb
    loc.isRemovableOrSaf -> Icons.Rounded.SdStorage
    else -> Icons.Rounded.Folder
}

private fun browserNodeIcon(node: FileNode): ImageVector = when {
    node.isDirectory -> Icons.Rounded.Folder
    node.category == FileCategory.IMAGE -> Icons.Rounded.Image
    node.category == FileCategory.VIDEO -> Icons.Rounded.VideoFile
    node.category == FileCategory.AUDIO -> Icons.Rounded.AudioFile
    node.category == FileCategory.ARCHIVE -> Icons.Rounded.Archive
    node.category == FileCategory.TEXT_CODE -> Icons.Rounded.Code
    node.category == FileCategory.PDF -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}
