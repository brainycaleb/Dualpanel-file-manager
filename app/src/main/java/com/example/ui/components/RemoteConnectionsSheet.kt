package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.remote.CloudProviderCategory
import com.example.data.remote.CloudProviderId
import com.example.data.remote.POPULAR_CLOUD_PROVIDERS
import com.example.data.remote.RemoteEntry
import com.example.data.remote.RemoteProfile
import com.example.data.remote.RemoteProtocol
import com.example.data.remote.RemoteStorageClient
import com.example.data.remote.RemoteTransferProgress
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteConnectionsSheet(
    profiles: List<RemoteProfile>,
    activePaneLabel: String,
    activePaneFiles: List<FileNode>,
    selectedPaneNodes: List<FileNode>,
    getPassword: (String) -> String,
    hasSavedLogin: (RemoteProfile) -> Boolean,
    onSaveProfile: (RemoteProfile, String) -> Unit,
    onTouchConnected: (String) -> Unit,
    onSignOutProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onUploadNodes: (
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        nodes: List<FileNode>,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Int, String?) -> Unit
    ) -> Unit,
    onUploadUris: (
        profile: RemoteProfile,
        password: String,
        remoteDir: String,
        uris: List<Uri>,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Int, String?) -> Unit
    ) -> Unit,
    onCheckDownloadConflict: (String) -> Boolean,
    onDownloadToActivePane: (
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        overwrite: Boolean,
        onProgress: (RemoteTransferProgress) -> Unit,
        onComplete: (Result<String>) -> Unit
    ) -> Unit,
    onDownloadAndOpen: (
        profile: RemoteProfile,
        password: String,
        entry: RemoteEntry,
        onProgress: (RemoteTransferProgress) -> Unit,
        onDone: (Result<Unit>) -> Unit
    ) -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val scope = rememberCoroutineScope()

    var activeProfile by remember { mutableStateOf<RemoteProfile?>(null) }
    var activePassword by remember { mutableStateOf("") }
    // Stack of (label, remotePathOrId)
    var pathStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var transferProgress by remember { mutableStateOf<RemoteTransferProgress?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var providerFilterQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CloudProviderCategory.ALL) }
    var remoteEntryFilter by remember { mutableStateOf("") }
    var showRemoteSearch by remember { mutableStateOf(false) }

    var connectPreset by remember { mutableStateOf<CloudProviderId?>(null) }
    var editingProfile by remember { mutableStateOf<RemoteProfile?>(null) }
    var promptPasswordProfile by remember { mutableStateOf<RemoteProfile?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showPaneUploadPicker by remember { mutableStateOf(false) }
    var conflictDownloadEntry by remember { mutableStateOf<RemoteEntry?>(null) }
    var deleteConfirmEntry by remember { mutableStateOf<RemoteEntry?>(null) }
    var saveAsTargetEntry by remember { mutableStateOf<RemoteEntry?>(null) }

    val currentPath = pathStack.lastOrNull()?.second ?: activeProfile?.normalizedBasePath() ?: "/"
    val selectedUploadNodes = remember(selectedPaneNodes) { selectedPaneNodes.filter { !it.isDirectory } }
    val paneUploadCandidates = remember(activePaneFiles) { activePaneFiles.filter { !it.isDirectory } }

    fun loadDirectory(
        profile: RemoteProfile,
        pass: String,
        targetPath: String,
        pushSegmentLabel: String? = null,
        resetStack: Boolean = false
    ) {
        scope.launch {
            isBusy = true
            errorText = null
            RemoteStorageClient.listDirectory(profile, pass, targetPath, context).fold(
                onSuccess = { list ->
                    activeProfile = profile
                    activePassword = pass
                    pathStack = when {
                        resetStack -> listOf(profile.label to targetPath)
                        pushSegmentLabel != null -> pathStack + (pushSegmentLabel to targetPath)
                        pathStack.isEmpty() -> listOf(profile.label to targetPath)
                        else -> pathStack
                    }
                    entries = list
                    onTouchConnected(profile.id)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Connection failed"
                    errorText = msg
                    onNotify(msg, true)
                }
            )
            isBusy = false
        }
    }

    fun navigateUpOrDisconnect() {
        val p = activeProfile ?: return
        if (pathStack.size > 1) {
            val nextStack = pathStack.dropLast(1)
            val parent = nextStack.last().second
            pathStack = nextStack
            loadDirectory(p, activePassword, parent, pushSegmentLabel = null, resetStack = false)
        } else {
            activeProfile = null
            pathStack = emptyList()
            entries = emptyList()
            errorText = null
            remoteEntryFilter = ""
            showRemoteSearch = false
        }
    }

    BackHandler {
        if (activeProfile != null) {
            navigateUpOrDisconnect()
        } else {
            onClose()
        }
    }

    // Multi-file upload picker from device storage
    val uploadDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val p = activeProfile ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isBusy = true
        onUploadUris(
            p,
            activePassword,
            currentPath,
            uris,
            { progress -> transferProgress = progress }
        ) { count, err ->
            isBusy = false
            transferProgress = null
            if (count > 0) {
                onNotify("Uploaded $count file(s) to ${p.label}", false)
                loadDirectory(p, activePassword, currentPath)
            }
            if (err != null) onNotify(err, true)
        }
    }

    // Save As... SAF destination picker
    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val entry = saveAsTargetEntry
        saveAsTargetEntry = null
        val p = activeProfile
        if (destUri == null || entry == null || p == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            RemoteStorageClient.downloadEntryToUri(
                context = context,
                profile = p,
                password = activePassword,
                entry = entry,
                destUri = destUri
            ) { done, total ->
                transferProgress = RemoteTransferProgress("Saving", entry.name, done, total)
            }.fold(
                onSuccess = {
                    onNotify("Saved ${entry.name}", false)
                },
                onFailure = { err ->
                    onNotify(err.message ?: "Save As failed", true)
                }
            )
            transferProgress = null
            isBusy = false
        }
    }

    fun startDownloadToPane(entry: RemoteEntry, overwrite: Boolean) {
        val p = activeProfile ?: return
        isBusy = true
        onDownloadToActivePane(
            p,
            activePassword,
            entry,
            overwrite,
            { prog -> transferProgress = prog }
        ) { res ->
            isBusy = false
            transferProgress = null
            res.fold(
                onSuccess = { finalName ->
                    onNotify("Downloaded $finalName to $activePaneLabel", false)
                },
                onFailure = { err ->
                    onNotify(err.message ?: "Download failed", true)
                }
            )
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("remote_connections_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (activeProfile != null) navigateUpOrDisconnect() else onClose()
                            },
                            modifier = Modifier.testTag("remote_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = activeProfile?.label ?: "Remote & Cloud Drives",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeProfile?.let {
                                    "${pathStack.joinToString(" / ") { s -> s.first }} • ${it.protocol.label}"
                                } ?: "Google Drive, OneDrive, Dropbox, Box, Nextcloud, pCloud, WebDAV & FTP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeProfile == null) {
                            IconButton(
                                onClick = {
                                    editingProfile = null
                                    connectPreset = CloudProviderId.CUSTOM
                                },
                                modifier = Modifier.testTag("remote_add_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add custom connection")
                            }
                        } else {
                            IconButton(
                                onClick = { showRemoteSearch = !showRemoteSearch },
                                modifier = Modifier.testTag("remote_search_btn")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Filter remote files")
                            }
                            IconButton(
                                onClick = { showNewFolderDialog = true },
                                modifier = Modifier.testTag("remote_new_folder_btn")
                            ) {
                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New remote folder")
                            }
                            IconButton(
                                onClick = { activeProfile?.let { loadDirectory(it, activePassword, currentPath) } },
                                modifier = Modifier.testTag("remote_refresh_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh remote directory")
                            }
                        }
                    }

                    // Upload & quick file-handling bar when connected
                    if (activeProfile != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedUploadNodes.isNotEmpty()) {
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        val p = activeProfile ?: return@FilterChip
                                        isBusy = true
                                        onUploadNodes(
                                            p,
                                            activePassword,
                                            currentPath,
                                            selectedUploadNodes,
                                            { prog -> transferProgress = prog }
                                        ) { count, err ->
                                            isBusy = false
                                            transferProgress = null
                                            if (count > 0) {
                                                onNotify("Uploaded $count selected file(s)", false)
                                                loadDirectory(p, activePassword, currentPath)
                                            }
                                            if (err != null) onNotify(err, true)
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("Upload Selected (${selectedUploadNodes.size})") },
                                    modifier = Modifier.testTag("remote_upload_selected_chip")
                                )
                            }
                            FilterChip(
                                selected = false,
                                onClick = { uploadDocumentsLauncher.launch(arrayOf("*/*")) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Upload from Storage") },
                                modifier = Modifier.testTag("remote_upload_storage_chip")
                            )
                            if (paneUploadCandidates.isNotEmpty()) {
                                FilterChip(
                                    selected = false,
                                    onClick = { showPaneUploadPicker = true },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("Upload from $activePaneLabel") },
                                    modifier = Modifier.testTag("remote_upload_pane_chip")
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = activeProfile != null && showRemoteSearch) {
                        OutlinedTextField(
                            value = remoteEntryFilter,
                            onValueChange = { remoteEntryFilter = it },
                            label = { Text("Filter files & folders in this directory") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Transfer Progress / Busy Indicator
            if (transferProgress != null) {
                val prog = transferProgress!!
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${prog.operation} ${prog.fileName}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (prog.totalBytes > 0L) {
                                    "${FileClassifier.formatBytes(prog.bytesTransferred)} / ${FileClassifier.formatBytes(prog.totalBytes)}"
                                } else {
                                    FileClassifier.formatBytes(prog.bytesTransferred)
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (prog.fraction != null) {
                            LinearProgressIndicator(
                                progress = { prog.fraction!! },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            } else if (isBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Connecting to cloud storage…", style = MaterialTheme.typography.bodySmall)
                }
            }

            errorText?.let { err ->
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Body: either Drives + Popular Providers Hub OR Active Cloud Directory Browser
            if (activeProfile == null) {
                val filteredProviders = remember(providerFilterQuery, selectedCategory) {
                    val q = providerFilterQuery.trim()
                    POPULAR_CLOUD_PROVIDERS.filter { p ->
                        val catOk = selectedCategory == CloudProviderCategory.ALL || p.category == selectedCategory
                        val qOk = q.isEmpty() ||
                            p.displayName.contains(q, ignoreCase = true) ||
                            p.subtitle.contains(q, ignoreCase = true)
                        catOk && qOk
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (profiles.isNotEmpty()) {
                        item(key = "header_saved") {
                            Text(
                                text = "Connected & Saved Drives (${profiles.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(profiles, key = { it.id }) { profile ->
                            val savedLogin = hasSavedLogin(profile)
                            val needsCreds = profile.protocol != RemoteProtocol.CLOUD_SAF &&
                                !savedLogin &&
                                getPassword(profile.id).isEmpty()
                            Card(
                                shape = RoundedCornerShape(style.cornerRadius.coerceAtLeast(12.dp)),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(
                                    1.dp,
                                    if (savedLogin) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (profile.protocol == RemoteProtocol.CLOUD_SAF && profile.safTreeUri.isBlank()) {
                                            editingProfile = profile
                                            connectPreset = profile.providerId
                                        } else if (needsCreds) {
                                            promptPasswordProfile = profile
                                        } else {
                                            loadDirectory(
                                                profile = profile,
                                                pass = getPassword(profile.id),
                                                targetPath = profile.normalizedBasePath(),
                                                resetStack = true
                                            )
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (savedLogin) Icons.Rounded.CloudDone else Icons.Rounded.Cloud,
                                            contentDescription = null,
                                            tint = if (savedLogin) MaterialTheme.colorScheme.primary else ext.badgeAccent,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                profile.label,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                profile.endpointSummary(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = {
                                            editingProfile = profile
                                            connectPreset = profile.providerId
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${profile.label}")
                                        }
                                        if (savedLogin) {
                                            IconButton(onClick = { onSignOutProfile(profile.id) }) {
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.Logout,
                                                    contentDescription = "Sign out ${profile.label}",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Remove ${profile.label}",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AssistChip(
                                            onClick = {
                                                if (profile.protocol == RemoteProtocol.CLOUD_SAF && profile.safTreeUri.isBlank()) {
                                                    editingProfile = profile
                                                    connectPreset = profile.providerId
                                                } else if (needsCreds) {
                                                    promptPasswordProfile = profile
                                                } else {
                                                    loadDirectory(
                                                        profile = profile,
                                                        pass = getPassword(profile.id),
                                                        targetPath = profile.normalizedBasePath(),
                                                        resetStack = true
                                                    )
                                                }
                                            },
                                            label = {
                                                Text(
                                                    when {
                                                        profile.protocol == RemoteProtocol.CLOUD_SAF && profile.safTreeUri.isNotBlank() ->
                                                            "Persistent App Drive"
                                                        savedLogin -> "Persistent Login Active"
                                                        profile.protocol == RemoteProtocol.CLOUD_SAF -> "Tap to Re-link"
                                                        else -> "Tap to Sign In"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    if (savedLogin) Icons.Rounded.Lock else Icons.Rounded.Key,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                        Text(
                                            text = profile.providerId.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "header_popular_providers") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (profiles.isNotEmpty()) Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Popular Cloud Storage Providers",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Connect with encrypted persistent login or system Cloud App access for uploads & downloads",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = providerFilterQuery,
                                onValueChange = { providerFilterQuery = it },
                                label = { Text("Search providers (Google Drive, Dropbox, OneDrive, Nextcloud…)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CloudProviderCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat.label) }
                                    )
                                }
                            }
                        }
                    }

                    items(filteredProviders, key = { it.name }) { preset ->
                        val connectedCount = profiles.count { it.providerId == preset && hasSavedLogin(it) }
                        Card(
                            shape = RoundedCornerShape(style.cornerRadius.coerceAtLeast(12.dp)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingProfile = null
                                    connectPreset = preset
                                }
                                .testTag("cloud_provider_${preset.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (connectedCount > 0) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (connectedCount > 0) Icons.Rounded.CloudDone else Icons.Rounded.Cloud,
                                        contentDescription = null,
                                        tint = if (connectedCount > 0) MaterialTheme.colorScheme.onPrimaryContainer else ext.badgeAccent,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = preset.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                        if (connectedCount > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "Signed In ($connectedCount)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = {
                                        editingProfile = null
                                        connectPreset = preset
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Connect")
                                }
                            }
                        }
                    }
                }
            } else {
                // Connected Remote Directory Browser
                val filteredEntries = remember(entries, remoteEntryFilter) {
                    val q = remoteEntryFilter.trim()
                    if (q.isEmpty()) entries else entries.filter { it.name.contains(q, ignoreCase = true) }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (pathStack.size > 1) {
                        item(key = "__parent__") {
                            Card(
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigateUpOrDisconnect() }
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = ext.folderColor)
                                    Spacer(Modifier.width(10.dp))
                                    Text(".. (Parent folder)", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if (filteredEntries.isEmpty() && !isBusy) {
                        item(key = "__empty__") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text("This cloud folder is empty", style = MaterialTheme.typography.titleSmall)
                                OutlinedButton(onClick = { uploadDocumentsLauncher.launch(arrayOf("*/*")) }) {
                                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload Files Here")
                                }
                            }
                        }
                    }
                    items(filteredEntries, key = { it.remotePath + "::" + it.name }) { entry ->
                        var rowMenuOpen by remember { mutableStateOf(false) }
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val p = activeProfile ?: return@clickable
                                    if (entry.isDirectory) {
                                        loadDirectory(
                                            profile = p,
                                            pass = activePassword,
                                            targetPath = entry.remotePath,
                                            pushSegmentLabel = entry.name
                                        )
                                    } else {
                                        isBusy = true
                                        onDownloadAndOpen(
                                            p,
                                            activePassword,
                                            entry,
                                            { prog -> transferProgress = prog }
                                        ) { res ->
                                            isBusy = false
                                            transferProgress = null
                                            res.onFailure {
                                                onNotify(it.message ?: "Failed to open remote file", true)
                                            }
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = if (entry.isDirectory) ext.folderColor else ext.badgeAccent
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (entry.isDirectory) "Folder" else FileClassifier.formatBytes(entry.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!entry.isDirectory) {
                                    IconButton(onClick = {
                                        if (onCheckDownloadConflict(entry.name)) {
                                            conflictDownloadEntry = entry
                                        } else {
                                            startDownloadToPane(entry, overwrite = false)
                                        }
                                    }) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Download ${entry.name} to $activePaneLabel",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                DropdownMenuBoxForRemoteEntry(
                                    expanded = rowMenuOpen,
                                    onExpand = { rowMenuOpen = true },
                                    onDismiss = { rowMenuOpen = false },
                                    entry = entry,
                                    activePaneLabel = activePaneLabel,
                                    onDownloadToPane = {
                                        rowMenuOpen = false
                                        if (onCheckDownloadConflict(entry.name)) {
                                            conflictDownloadEntry = entry
                                        } else {
                                            startDownloadToPane(entry, overwrite = false)
                                        }
                                    },
                                    onSaveAs = {
                                        rowMenuOpen = false
                                        saveAsTargetEntry = entry
                                        saveAsLauncher.launch(RemoteStorageClient.sanitizeFileName(entry.name))
                                    },
                                    onDownloadAndOpen = {
                                        rowMenuOpen = false
                                        val p = activeProfile ?: return@DropdownMenuBoxForRemoteEntry
                                        isBusy = true
                                        onDownloadAndOpen(
                                            p,
                                            activePassword,
                                            entry,
                                            { prog -> transferProgress = prog }
                                        ) { res ->
                                            isBusy = false
                                            transferProgress = null
                                            res.onFailure { onNotify(it.message ?: "Failed to open file", true) }
                                        }
                                    },
                                    onDelete = {
                                        rowMenuOpen = false
                                        deleteConfirmEntry = entry
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Provider Setup / Login Dialog
    connectPreset?.let { preset ->
        CloudProviderConnectDialog(
            preset = preset,
            existingProfile = editingProfile,
            existingSecret = editingProfile?.let { getPassword(it.id) }.orEmpty(),
            onSaveAndConnect = { profile, secret ->
                connectPreset = null
                editingProfile = null
                onSaveProfile(profile, secret)
                loadDirectory(profile, secret, profile.normalizedBasePath(), resetStack = true)
            },
            onDismiss = {
                connectPreset = null
                editingProfile = null
            }
        )
    }

    // Prompt password when rememberLogin was disabled
    promptPasswordProfile?.let { p ->
        var secretInput by remember(p.id) { mutableStateOf("") }
        var persistNow by remember(p.id) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { promptPasswordProfile = null },
            title = { Text("Sign in to ${p.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = p.endpointSummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text(if (p.protocol.isApiBearerToken) "Access Token" else "Password / App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Stay signed in (Encrypted)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = persistNow, onCheckedChange = { persistNow = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = secretInput.isNotEmpty(),
                    onClick = {
                        val updated = p.copy(rememberLogin = persistNow)
                        promptPasswordProfile = null
                        onSaveProfile(updated, secretInput)
                        loadDirectory(updated, secretInput, updated.normalizedBasePath(), resetStack = true)
                    }
                ) { Text("Sign In") }
            },
            dismissButton = {
                TextButton(onClick = { promptPasswordProfile = null }) { Text("Cancel") }
            }
        )
    }

    // Create remote folder dialog
    if (showNewFolderDialog && activeProfile != null) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Remote Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.trim().isNotEmpty(),
                    onClick = {
                        val p = activeProfile ?: return@Button
                        showNewFolderDialog = false
                        scope.launch {
                            isBusy = true
                            RemoteStorageClient.createDirectory(p, activePassword, currentPath, folderName, context).fold(
                                onSuccess = {
                                    onNotify("Created folder $folderName", false)
                                    loadDirectory(p, activePassword, currentPath)
                                },
                                onFailure = { onNotify(it.message ?: "Failed to create folder", true) }
                            )
                            isBusy = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Multi-file upload picker from Active Pane
    if (showPaneUploadPicker && activeProfile != null) {
        val checkedIds = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showPaneUploadPicker = false },
            title = { Text("Upload from $activePaneLabel") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(paneUploadCandidates, key = { it.id }) { node ->
                        val isChecked = node.id in checkedIds
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (isChecked) checkedIds.remove(node.id) else checkedIds.add(node.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { if (it) checkedIds.add(node.id) else checkedIds.remove(node.id) }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(node.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        FileClassifier.formatBytes(node.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = checkedIds.isNotEmpty(),
                    onClick = {
                        val p = activeProfile ?: return@Button
                        val toUpload = paneUploadCandidates.filter { it.id in checkedIds }
                        showPaneUploadPicker = false
                        isBusy = true
                        onUploadNodes(
                            p,
                            activePassword,
                            currentPath,
                            toUpload,
                            { prog -> transferProgress = prog }
                        ) { count, err ->
                            isBusy = false
                            transferProgress = null
                            if (count > 0) {
                                onNotify("Uploaded $count file(s) to ${p.label}", false)
                                loadDirectory(p, activePassword, currentPath)
                            }
                            if (err != null) onNotify(err, true)
                        }
                    }
                ) { Text("Upload (${checkedIds.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showPaneUploadPicker = false }) { Text("Cancel") }
            }
        )
    }

    // Download Conflict Resolution Dialog
    conflictDownloadEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { conflictDownloadEntry = null },
            title = { Text("File Already Exists") },
            text = {
                Text(
                    "\"${RemoteStorageClient.sanitizeFileName(entry.name)}\" already exists in $activePaneLabel. Choose how to handle it:",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    conflictDownloadEntry = null
                    startDownloadToPane(entry, overwrite = true)
                }) { Text("Overwrite") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        conflictDownloadEntry = null
                        startDownloadToPane(entry, overwrite = false)
                    }) { Text("Keep Both") }
                    TextButton(onClick = { conflictDownloadEntry = null }) { Text("Cancel") }
                }
            }
        )
    }

    // Delete Confirmation Dialog
    deleteConfirmEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteConfirmEntry = null },
            title = { Text("Delete Remote Item?") },
            text = {
                Text("Delete \"${entry.name}\" from ${activeProfile?.label ?: "cloud storage"}?")
            },
            confirmButton = {
                Button(onClick = {
                    val p = activeProfile ?: return@Button
                    deleteConfirmEntry = null
                    scope.launch {
                        isBusy = true
                        RemoteStorageClient.deleteEntry(p, activePassword, entry, context).fold(
                            onSuccess = {
                                onNotify("Deleted ${entry.name}", false)
                                loadDirectory(p, activePassword, currentPath)
                            },
                            onFailure = { onNotify(it.message ?: "Delete failed", true) }
                        )
                        isBusy = false
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmEntry = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DropdownMenuBoxForRemoteEntry(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    entry: RemoteEntry,
    activePaneLabel: String,
    onDownloadToPane: () -> Unit,
    onSaveAs: () -> Unit,
    onDownloadAndOpen: () -> Unit,
    onDelete: () -> Unit
) {
    androidx.compose.foundation.layout.Box {
        IconButton(onClick = onExpand) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More actions for ${entry.name}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            if (!entry.isDirectory) {
                DropdownMenuItem(
                    text = { Text("Download to $activePaneLabel") },
                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    onClick = onDownloadToPane
                )
                DropdownMenuItem(
                    text = { Text("Save Copy As…") },
                    leadingIcon = { Icon(Icons.Rounded.SaveAs, contentDescription = null) },
                    onClick = onSaveAs
                )
                DropdownMenuItem(
                    text = { Text("Download & Open") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                    onClick = onDownloadAndOpen
                )
            }
            DropdownMenuItem(
                text = { Text("Delete from Cloud") },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun CloudProviderConnectDialog(
    preset: CloudProviderId,
    existingProfile: RemoteProfile?,
    existingSecret: String,
    onSaveAndConnect: (RemoteProfile, String) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultProto = existingProfile?.protocol ?: preset.defaultProtocol
    var protocol by remember(preset, existingProfile) { mutableStateOf(defaultProto) }
    var label by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.label ?: if (preset == CloudProviderId.CUSTOM) "" else preset.displayName)
    }
    var host by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.host?.ifBlank { preset.defaultHost } ?: preset.defaultHost)
    }
    var portText by remember(preset, existingProfile) {
        mutableStateOf((existingProfile?.port ?: preset.defaultPort).toString())
    }
    var basePath by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.basePath ?: preset.defaultBasePath)
    }
    var username by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.username.orEmpty())
    }
    var secret by remember(preset, existingProfile) {
        mutableStateOf(existingSecret)
    }
    var useTls by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.useTls ?: preset.defaultUseTls)
    }
    var rememberLogin by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.rememberLogin ?: true)
    }
    var safTreeUri by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.safTreeUri.orEmpty())
    }

    val directApiProtoForPreset = when (preset) {
        CloudProviderId.GOOGLE_DRIVE -> RemoteProtocol.GOOGLE_DRIVE_API
        CloudProviderId.ONEDRIVE -> RemoteProtocol.ONEDRIVE_API
        CloudProviderId.DROPBOX -> RemoteProtocol.DROPBOX_API
        CloudProviderId.BOX -> RemoteProtocol.BOX_API
        else -> RemoteProtocol.WEBDAV
    }

    val treeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            safTreeUri = uri.toString()
            val profile = RemoteProfile(
                id = existingProfile?.id ?: java.util.UUID.randomUUID().toString(),
                label = label.trim().ifBlank { preset.displayName },
                protocol = RemoteProtocol.CLOUD_SAF,
                host = preset.defaultHost,
                port = 443,
                basePath = "/",
                username = username.trim(),
                useTls = true,
                providerId = preset,
                safTreeUri = uri.toString(),
                rememberLogin = true
            )
            onSaveAndConnect(profile, "")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingProfile != null) "Manage ${preset.displayName}" else "Connect ${preset.displayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (preset.authHint.isNotBlank()) {
                    Text(
                        text = preset.authHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Connection mode switcher
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (preset.supportsSystemCloudAppLink) {
                        FilterChip(
                            selected = protocol == RemoteProtocol.CLOUD_SAF,
                            onClick = { protocol = RemoteProtocol.CLOUD_SAF },
                            label = { Text("Cloud App Drive") }
                        )
                    }
                    if (preset != CloudProviderId.MEGA) {
                        FilterChip(
                            selected = protocol == directApiProtoForPreset,
                            onClick = {
                                protocol = directApiProtoForPreset
                                portText = directApiProtoForPreset.defaultPort.toString()
                                useTls = true
                            },
                            label = {
                                Text(
                                    when (directApiProtoForPreset) {
                                        RemoteProtocol.GOOGLE_DRIVE_API,
                                        RemoteProtocol.ONEDRIVE_API,
                                        RemoteProtocol.DROPBOX_API,
                                        RemoteProtocol.BOX_API -> "REST API Token"
                                        else -> "WebDAV"
                                    }
                                )
                            }
                        )
                    }
                    if (preset == CloudProviderId.CUSTOM) {
                        FilterChip(
                            selected = protocol == RemoteProtocol.FTP,
                            onClick = {
                                protocol = RemoteProtocol.FTP
                                portText = RemoteProtocol.FTP.defaultPort.toString()
                                useTls = false
                            },
                            label = { Text("FTP") }
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Drive Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (protocol == RemoteProtocol.CLOUD_SAF) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (safTreeUri.isNotBlank()) {
                                    "Linked persistent folder grant is active."
                                } else {
                                    "Tap below to select ${preset.displayName} in Android's system storage picker. Access stays signed in across restarts."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = { treeLauncher.launch(null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (safTreeUri.isNotBlank()) "Relink ${preset.displayName} Folder" else "Link Cloud App Drive")
                            }
                        }
                    }
                } else {
                    if (protocol == RemoteProtocol.WEBDAV || protocol == RemoteProtocol.FTP) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Server Host / IP") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = portText,
                                onValueChange = { portText = it },
                                label = { Text("Port") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = basePath,
                                onValueChange = { basePath = it },
                                label = { Text("Root Path") },
                                singleLine = true,
                                modifier = Modifier.weight(1.5f)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = basePath,
                            onValueChange = { basePath = it },
                            label = { Text("Initial Folder ID / Path") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { nextUser ->
                            username = nextUser
                            if ((preset == CloudProviderId.NEXTCLOUD || preset == CloudProviderId.OWNCLOUD) &&
                                (basePath == "/remote.php/dav/files/" || basePath.startsWith("/remote.php/dav/files/"))
                            ) {
                                val trimmed = nextUser.trim()
                                basePath = if (trimmed.isNotEmpty()) "/remote.php/dav/files/$trimmed/" else "/remote.php/dav/files/"
                            }
                        },
                        label = {
                            Text(if (protocol.isApiBearerToken) "Account Email / Name (optional)" else "Username / Email")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = {
                            Text(if (protocol.isApiBearerToken) "OAuth2 Bearer Access Token" else "Password / App Password")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (protocol == RemoteProtocol.WEBDAV) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Use HTTPS (TLS)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = useTls, onCheckedChange = { useTls = it })
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Keep me signed in", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                            Text(
                                "Encrypts credentials in Android Keystore for persistent login",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = rememberLogin, onCheckedChange = { rememberLogin = it })
                    }
                }
            }
        },
        confirmButton = {
            if (protocol == RemoteProtocol.CLOUD_SAF) {
                if (safTreeUri.isNotBlank()) {
                    Button(onClick = {
                        val profile = RemoteProfile(
                            id = existingProfile?.id ?: java.util.UUID.randomUUID().toString(),
                            label = label.trim().ifBlank { preset.displayName },
                            protocol = RemoteProtocol.CLOUD_SAF,
                            host = preset.defaultHost,
                            port = 443,
                            basePath = "/",
                            username = username.trim(),
                            useTls = true,
                            providerId = preset,
                            safTreeUri = safTreeUri,
                            rememberLogin = true
                        )
                        onSaveAndConnect(profile, "")
                    }) { Text("Open Linked Drive") }
                }
            } else {
                val canSave = when {
                    protocol.isApiBearerToken -> secret.isNotBlank()
                    else -> host.trim().isNotEmpty()
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        val profile = RemoteProfile(
                            id = existingProfile?.id ?: java.util.UUID.randomUUID().toString(),
                            label = label.trim().ifBlank { host.trim().ifBlank { preset.displayName } },
                            protocol = protocol,
                            host = host.trim().ifBlank { preset.defaultHost },
                            port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: protocol.defaultPort,
                            basePath = basePath.trim().ifBlank { preset.defaultBasePath },
                            username = username.trim(),
                            useTls = if (protocol.isApiBearerToken) true else useTls,
                            providerId = preset,
                            safTreeUri = "",
                            rememberLogin = rememberLogin
                        )
                        onSaveAndConnect(profile, secret)
                    }
                ) { Text("Sign In & Connect") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
