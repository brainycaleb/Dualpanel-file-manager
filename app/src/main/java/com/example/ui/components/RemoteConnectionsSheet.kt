package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.remote.CloudProviderCategory
import com.example.data.remote.CloudProviderId
import com.example.data.remote.ORGANIZED_CLOUD_SECTIONS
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
    getSshPrivateKey: (String) -> String = { "" },
    hasSavedLogin: (RemoteProfile) -> Boolean,
    onSaveProfile: (RemoteProfile, String, String?) -> Unit,
    onUpdateSshFingerprint: (String, String) -> Unit = { _, _ -> },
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

    // Full-screen branded login page state
    var loginPreset by remember { mutableStateOf<CloudProviderId?>(null) }
    var editingProfile by remember { mutableStateOf<RemoteProfile?>(null) }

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
            var effectiveProfile = profile
            val sshKey = getSshPrivateKey(profile.id)
            RemoteStorageClient.listDirectory(
                profile = profile,
                password = pass,
                remotePath = targetPath,
                context = context,
                sshPrivateKey = sshKey,
                onObservedSshFingerprint = { fp ->
                    if (fp.isNotBlank() && profile.sshHostFingerprint != fp) {
                        effectiveProfile = profile.copy(sshHostFingerprint = fp)
                        onUpdateSshFingerprint(profile.id, fp)
                    }
                }
            ).fold(
                onSuccess = { list ->
                    activeProfile = effectiveProfile
                    activePassword = pass
                    pathStack = when {
                        resetStack -> listOf(effectiveProfile.label to targetPath)
                        pushSegmentLabel != null -> pathStack + (pushSegmentLabel to targetPath)
                        pathStack.isEmpty() -> listOf(effectiveProfile.label to targetPath)
                        else -> pathStack
                    }
                    entries = list
                    onTouchConnected(effectiveProfile.id)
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

    fun openDriveOrLoginPage(profile: RemoteProfile) {
        val savedLogin = hasSavedLogin(profile)
        val pass = getPassword(profile.id)
        val sshKey = getSshPrivateKey(profile.id)
        val needsLogin = when {
            profile.protocol == RemoteProtocol.CLOUD_SAF -> profile.safTreeUri.isBlank()
            profile.protocol == RemoteProtocol.SMB -> !savedLogin && pass.isEmpty() && profile.username.isNotBlank()
            profile.protocol == RemoteProtocol.SFTP -> !savedLogin && pass.isEmpty() && sshKey.isEmpty()
            else -> !savedLogin && pass.isEmpty()
        }
        if (needsLogin) {
            editingProfile = profile
            loginPreset = profile.providerId
        } else {
            loadDirectory(
                profile = profile,
                pass = pass,
                targetPath = profile.normalizedBasePath(),
                resetStack = true
            )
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
        when {
            loginPreset != null -> {
                loginPreset = null
                editingProfile = null
            }
            activeProfile != null -> navigateUpOrDisconnect()
            else -> onClose()
        }
    }

    var showUploadBrowser by remember { mutableStateOf(false) }
    var showSaveAsBrowser by remember { mutableStateOf(false) }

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

    val activeLoginPreset = loginPreset
    if (activeLoginPreset != null && activeProfile == null) {
        CloudProviderLoginPage(
            preset = activeLoginPreset,
            existingProfile = editingProfile,
            existingSecret = editingProfile?.let { getPassword(it.id) }.orEmpty(),
            existingSshKey = editingProfile?.let { getSshPrivateKey(it.id) }.orEmpty(),
            onAuthenticated = { verifiedProfile, verifiedSecret, verifiedSshKey, initialEntries ->
                loginPreset = null
                editingProfile = null
                onSaveProfile(verifiedProfile, verifiedSecret, verifiedSshKey)
                onTouchConnected(verifiedProfile.id)
                activeProfile = verifiedProfile
                activePassword = verifiedSecret
                pathStack = listOf(verifiedProfile.label to verifiedProfile.normalizedBasePath())
                entries = initialEntries
                errorText = null
                onNotify("Signed in to ${verifiedProfile.label}", false)
            },
            onBack = {
                loginPreset = null
                editingProfile = null
            }
        )
        return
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
                                text = activeProfile?.label ?: "Cloud & Remote Drives",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeProfile?.let {
                                    "${it.providerId.displayName} • ${it.username.ifBlank { it.protocol.label }}"
                                } ?: "Organized cloud storage providers with account login & encrypted sessions",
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
                                    loginPreset = CloudProviderId.CUSTOM
                                },
                                modifier = Modifier.testTag("remote_add_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add custom server")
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

                    // Clickable breadcrumb bar when inside connected cloud browser
                    if (activeProfile != null && pathStack.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            pathStack.forEachIndexed { idx, segment ->
                                val isCurrent = idx == pathStack.lastIndex
                                TextButton(
                                    onClick = {
                                        if (!isCurrent) {
                                            val p = activeProfile ?: return@TextButton
                                            val nextStack = pathStack.take(idx + 1)
                                            pathStack = nextStack
                                            loadDirectory(p, activePassword, segment.second)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(
                                        text = segment.first,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (!isCurrent) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.outline
                                    )
                                }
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
                                onClick = { showUploadBrowser = true },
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
                    Text("Loading online files…", style = MaterialTheme.typography.bodySmall)
                }
            }

            errorText?.let { err ->
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        activeProfile?.let { prof ->
                            TextButton(
                                onClick = {
                                    activeProfile = null
                                    editingProfile = prof
                                    loginPreset = prof.providerId
                                }
                            ) {
                                Text("Login")
                            }
                        }
                    }
                }
            }

            // Body: Organized Cloud Providers Hub OR Connected Cloud Browser
            if (activeProfile == null) {
                val queryTrimmed = providerFilterQuery.trim()
                val filteredProviders = remember(queryTrimmed, selectedCategory) {
                    POPULAR_CLOUD_PROVIDERS.filter { p ->
                        val catOk = selectedCategory == CloudProviderCategory.ALL || p.category == selectedCategory
                        val qOk = queryTrimmed.isEmpty() ||
                            p.displayName.contains(queryTrimmed, ignoreCase = true) ||
                            p.subtitle.contains(queryTrimmed, ignoreCase = true) ||
                            p.category.label.contains(queryTrimmed, ignoreCase = true)
                        catOk && qOk
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (profiles.isNotEmpty()) {
                        item(key = "header_saved") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Saved Cloud Accounts (${profiles.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Tap to open online files",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(profiles, key = { it.id }) { profile ->
                            val savedLogin = hasSavedLogin(profile)
                            val hasSessionPass = getPassword(profile.id).isNotEmpty()
                            val readyToOpen = (profile.protocol == RemoteProtocol.CLOUD_SAF && profile.safTreeUri.isNotBlank()) ||
                                savedLogin || hasSessionPass
                            SavedRemoteDriveCard(
                                profile = profile,
                                savedLogin = savedLogin,
                                readyToOpen = readyToOpen,
                                cornerRadius = style.cornerRadius,
                                onOpen = { openDriveOrLoginPage(profile) },
                                onEditLogin = {
                                    editingProfile = profile
                                    loginPreset = profile.providerId
                                },
                                onSignOut = { onSignOutProfile(profile.id) },
                                onDelete = { onDeleteProfile(profile.id) }
                            )
                        }
                    }

                    item(key = "header_catalog_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (profiles.isNotEmpty()) Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Cloud Storage Directory",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Select any provider to open its sign-in page and browse online files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = providerFilterQuery,
                                onValueChange = { providerFilterQuery = it },
                                label = { Text("Search cloud providers (pCloud, Nextcloud, Google Drive, NAS…)") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cloud_provider_search_input")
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
                                        label = { Text(cat.label) },
                                        modifier = Modifier.testTag("cloud_category_${cat.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (filteredProviders.isEmpty()) {
                        item(key = "empty_providers") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "No cloud providers match \"$queryTrimmed\"",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            providerFilterQuery = ""
                                            selectedCategory = CloudProviderCategory.ALL
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Show All Providers")
                                    }
                                }
                            }
                        }
                    } else if (selectedCategory == CloudProviderCategory.ALL && queryTrimmed.isEmpty()) {
                        // Organized grouped sections
                        ORGANIZED_CLOUD_SECTIONS.forEach { sectionCat ->
                            val sectionProviders = POPULAR_CLOUD_PROVIDERS.filter { it.category == sectionCat }
                            if (sectionProviders.isNotEmpty()) {
                                item(key = "section_${sectionCat.name}") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp, bottom = 2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = sectionCat.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                Text(
                                                    text = "${sectionProviders.size} providers",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = sectionCat.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                items(sectionProviders, key = { it.name }) { preset ->
                                    val connectedCount = profiles.count { it.providerId == preset && hasSavedLogin(it) }
                                    CloudProviderCatalogCard(
                                        preset = preset,
                                        connectedCount = connectedCount,
                                        cornerRadius = style.cornerRadius,
                                        onSelect = {
                                            editingProfile = null
                                            loginPreset = preset
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredProviders, key = { it.name }) { preset ->
                            val connectedCount = profiles.count { it.providerId == preset && hasSavedLogin(it) }
                            CloudProviderCatalogCard(
                                preset = preset,
                                connectedCount = connectedCount,
                                cornerRadius = style.cornerRadius,
                                onSelect = {
                                    editingProfile = null
                                    loginPreset = preset
                                }
                            )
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
                                    .heightIn(min = 48.dp)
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
                                OutlinedButton(
                                    onClick = { showUploadBrowser = true },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            entry.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (entry.isSymlink) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.tertiaryContainer
                                            ) {
                                                Text(
                                                    text = "LINK",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    val metaParts = buildList {
                                        add(if (entry.isDirectory) "Folder" else FileClassifier.formatBytes(entry.sizeBytes))
                                        if (entry.permissions.isNotBlank()) add(entry.permissions)
                                    }
                                    Text(
                                        metaParts.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                        showSaveAsBrowser = true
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
                            RemoteStorageClient.createDirectory(
                                profile = p,
                                password = activePassword,
                                parentDir = currentPath,
                                folderName = folderName,
                                context = context,
                                sshPrivateKey = getSshPrivateKey(p.id)
                            ).fold(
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
                        RemoteStorageClient.deleteEntry(
                            profile = p,
                            password = activePassword,
                            entry = entry,
                            context = context,
                            sshPrivateKey = getSshPrivateKey(p.id)
                        ).fold(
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

    if (showUploadBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_MULTIPLE_FILES,
            title = "Upload Files to Cloud",
            subtitle = "Choose files directly from PaneVault storage",
            onFilesSelected = { nodes ->
                showUploadBrowser = false
                val p = activeProfile ?: return@PaneVaultFileBrowserDialog
                if (nodes.isEmpty()) return@PaneVaultFileBrowserDialog
                scope.launch {
                    val uris = nodes.mapNotNull { resolvePaneVaultNodeToUri(context, it) }
                    if (uris.isEmpty()) {
                        onNotify("Could not read selected file(s)", true)
                        return@launch
                    }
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
            },
            onDismiss = { showUploadBrowser = false }
        )
    }

    if (showSaveAsBrowser) {
        val targetEntry = saveAsTargetEntry
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.SAVE_AS,
            title = "Save Cloud File As",
            subtitle = "Choose destination inside PaneVault",
            defaultSaveFileName = targetEntry?.let { RemoteStorageClient.sanitizeFileName(it.name) } ?: "download.bin",
            onSaveTargetSelected = { dirPath, dirUri, dirBackend, fileName ->
                showSaveAsBrowser = false
                val entry = saveAsTargetEntry
                saveAsTargetEntry = null
                val p = activeProfile
                if (entry == null || p == null) return@PaneVaultFileBrowserDialog
                scope.launch {
                    isBusy = true
                    val tmpFile = java.io.File(context.cacheDir, "pv_remote_${System.currentTimeMillis()}_${RemoteStorageClient.sanitizeFileName(fileName)}")
                    try {
                        RemoteStorageClient.downloadEntryToFile(
                            profile = p,
                            password = activePassword,
                            entry = entry,
                            destFile = tmpFile,
                            context = context,
                            sshPrivateKey = getSshPrivateKey(p.id),
                            allowResume = true
                        ) { done, total ->
                            transferProgress = RemoteTransferProgress("Saving", entry.name, done, total)
                        }.fold(
                            onSuccess = { dl ->
                                writeBytesToPaneVaultTarget(
                                    context = context,
                                    dirPath = dirPath,
                                    dirUri = dirUri,
                                    dirBackend = dirBackend,
                                    fileName = fileName,
                                    bytes = dl.readBytes(),
                                    mimeType = "*/*"
                                ).fold(
                                    onSuccess = { onNotify("Saved $fileName", false) },
                                    onFailure = { err -> onNotify(err.message ?: "Save failed", true) }
                                )
                            },
                            onFailure = { err ->
                                onNotify(err.message ?: "Download failed", true)
                            }
                        )
                    } finally {
                        tmpFile.delete()
                    }
                    transferProgress = null
                    isBusy = false
                }
            },
            onDismiss = {
                showSaveAsBrowser = false
                saveAsTargetEntry = null
            }
        )
    }
}

@Composable
private fun ProviderMonogramBadge(
    preset: CloudProviderId,
    size: Dp = 44.dp
) {
    val accent = Color(preset.brandColorArgb)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = preset.shortBadge,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
        }
    }
}

@Composable
private fun SavedRemoteDriveCard(
    profile: RemoteProfile,
    savedLogin: Boolean,
    readyToOpen: Boolean,
    cornerRadius: Dp,
    onOpen: () -> Unit,
    onEditLogin: () -> Unit,
    onSignOut: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(cornerRadius.coerceAtLeast(12.dp)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (readyToOpen) Color(profile.providerId.brandColorArgb).copy(alpha = 0.32f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderMonogramBadge(preset = profile.providerId, size = 44.dp)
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
                IconButton(onClick = onEditLogin) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit login for ${profile.label}")
                }
                if (savedLogin) {
                    IconButton(onClick = onSignOut) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out ${profile.label}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDelete) {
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
                    onClick = onOpen,
                    label = {
                        Text(
                            when {
                                profile.protocol == RemoteProtocol.CLOUD_SAF && profile.safTreeUri.isNotBlank() ->
                                    "Open App Drive"
                                savedLogin -> "Persistent Login"
                                readyToOpen -> "Session Active"
                                else -> "Sign In Required"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            if (readyToOpen) Icons.Rounded.Lock else Icons.Rounded.Key,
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

@Composable
private fun CloudProviderCatalogCard(
    preset: CloudProviderId,
    connectedCount: Int,
    cornerRadius: Dp,
    onSelect: () -> Unit
) {
    val brandAccent = Color(preset.brandColorArgb)
    Card(
        shape = RoundedCornerShape(cornerRadius.coerceAtLeast(12.dp)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (connectedCount > 0) brandAccent.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("cloud_provider_${preset.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProviderMonogramBadge(preset = preset, size = 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = brandAccent.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = preset.authBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = brandAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (connectedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Active ($connectedCount)",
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
                onClick = onSelect,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Sign In")
            }
        }
    }
}

/**
 * Dedicated full-screen Cloud Provider Login Page supporting Username & Password authentication,
 * region/server presets, password visibility toggle, live credential verification before opening
 * online files, and Android Keystore encrypted persistence.
 */
@Composable
private fun CloudProviderLoginPage(
    preset: CloudProviderId,
    existingProfile: RemoteProfile?,
    existingSecret: String,
    existingSshKey: String = "",
    onAuthenticated: (RemoteProfile, String, String?, List<RemoteEntry>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val brandAccent = Color(preset.brandColorArgb)

    BackHandler(onBack = onBack)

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
    var password by remember(preset, existingProfile) {
        mutableStateOf(existingSecret)
    }
    var smbShare by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.smbShare.orEmpty())
    }
    var smbDomain by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.smbDomain.orEmpty())
    }
    var sshUseKeyAuth by remember(preset, existingProfile, existingSshKey) {
        mutableStateOf(existingProfile?.sshUseKeyAuth ?: existingSshKey.isNotBlank())
    }
    var sshPrivateKey by remember(preset, existingProfile, existingSshKey) {
        mutableStateOf(existingSshKey)
    }
    var sshHostFingerprint by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.sshHostFingerprint.orEmpty())
    }
    var passwordVisible by remember { mutableStateOf(false) }
    var useTls by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.useTls ?: preset.defaultUseTls)
    }
    var rememberLogin by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.rememberLogin ?: true)
    }
    var safTreeUri by remember(preset, existingProfile) {
        mutableStateOf(existingProfile?.safTreeUri.orEmpty())
    }
    val isAppFirstCloudDrive = preset.category == CloudProviderCategory.CLOUD_DRIVE && preset.supportsSystemCloudAppLink
    var showAdvancedSignInMethods by remember(preset, existingProfile) {
        mutableStateOf(
            !isAppFirstCloudDrive ||
                (existingProfile != null && existingProfile.protocol != RemoteProtocol.CLOUD_SAF)
        )
    }
    var showServerSettings by remember(preset, existingProfile, protocol) {
        mutableStateOf(
            preset.requiresCustomHost ||
                (existingProfile != null && existingProfile.host != preset.defaultHost) ||
                defaultProto == RemoteProtocol.FTP ||
                defaultProto == RemoteProtocol.SMB ||
                defaultProto == RemoteProtocol.SFTP
        )
    }
    var isAuthenticating by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    val directApiProtoForPreset = when (preset) {
        CloudProviderId.GOOGLE_DRIVE -> RemoteProtocol.GOOGLE_DRIVE_API
        CloudProviderId.ONEDRIVE -> RemoteProtocol.ONEDRIVE_API
        CloudProviderId.DROPBOX -> RemoteProtocol.DROPBOX_API
        CloudProviderId.BOX -> RemoteProtocol.BOX_API
        else -> null
    }

    fun buildCandidateProfile(): RemoteProfile {
        val cleanedHost: String
        val cleanedPort: Int
        val cleanedBasePath: String
        val cleanedTls: Boolean
        if (protocol.isNetworkShareProtocol) {
            val rawHostInput = host.trim().ifBlank { preset.defaultHost }
            val parsed = RemoteStorageClient.normalizeServerEndpoint(
                rawHost = rawHostInput,
                currentPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: protocol.defaultPort,
                currentBasePath = basePath.trim().ifBlank { preset.defaultBasePath },
                currentUseTls = useTls,
                protocol = protocol
            )
            cleanedHost = parsed.host
            cleanedPort = parsed.port
            cleanedBasePath = parsed.basePath
            cleanedTls = parsed.useTls
        } else {
            cleanedHost = host.trim().ifBlank { preset.defaultHost }
            cleanedPort = 443
            cleanedBasePath = basePath.trim().ifBlank { preset.defaultBasePath }
            cleanedTls = true
        }
        return RemoteProfile(
            id = existingProfile?.id ?: java.util.UUID.randomUUID().toString(),
            label = label.trim().ifBlank {
                if (protocol == RemoteProtocol.SMB && smbShare.isNotBlank()) {
                    "${cleanedHost.ifBlank { "SMB" }}/${smbShare.trim()}"
                } else {
                    cleanedHost.ifBlank { preset.displayName }
                }
            },
            protocol = protocol,
            host = cleanedHost,
            port = cleanedPort,
            basePath = cleanedBasePath,
            username = username.trim(),
            useTls = cleanedTls,
            providerId = preset,
            safTreeUri = if (protocol == RemoteProtocol.CLOUD_SAF) safTreeUri else "",
            rememberLogin = if (protocol == RemoteProtocol.CLOUD_SAF) true else rememberLogin,
            smbShare = if (protocol == RemoteProtocol.SMB) smbShare.trim() else "",
            smbDomain = if (protocol == RemoteProtocol.SMB) smbDomain.trim() else "",
            sshUseKeyAuth = protocol == RemoteProtocol.SFTP && sshUseKeyAuth,
            sshHostFingerprint = if (protocol == RemoteProtocol.SFTP) sshHostFingerprint.trim() else ""
        )
    }

    fun performOnlineLogin(profileOverride: RemoteProfile? = null, secretOverride: String? = null) {
        var candidate = profileOverride ?: buildCandidateProfile()
        val secretToUse = secretOverride ?: password
        val keyToUse = if (candidate.protocol == RemoteProtocol.SFTP && candidate.sshUseKeyAuth) {
            sshPrivateKey.trim()
        } else ""
        scope.launch {
            isAuthenticating = true
            loginError = null
            RemoteStorageClient.listDirectory(
                profile = candidate,
                password = secretToUse,
                remotePath = candidate.normalizedBasePath(),
                context = context,
                sshPrivateKey = keyToUse,
                onObservedSshFingerprint = { fp ->
                    if (fp.isNotBlank() && candidate.sshHostFingerprint.isBlank()) {
                        candidate = candidate.copy(sshHostFingerprint = fp)
                        sshHostFingerprint = fp
                    }
                }
            ).fold(
                onSuccess = { loadedEntries ->
                    isAuthenticating = false
                    onAuthenticated(candidate, secretToUse, keyToUse.ifBlank { null }, loadedEntries)
                },
                onFailure = { err ->
                    isAuthenticating = false
                    loginError = err.message ?: "Unable to sign in. Verify your credentials and connection."
                }
            )
        }
    }

    var showCloudFolderBrowser by remember { mutableStateOf(false) }
    var showSshKeyPicker by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("cloud_login_page")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        ) {
            // Top bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("cloud_login_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to providers")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (existingProfile != null) "${preset.displayName} Sign In" else "Sign in to ${preset.displayName}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = preset.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = brandAccent.copy(alpha = 0.12f),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = brandAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = brandAccent
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Provider Header Banner
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = brandAccent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, brandAccent.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProviderMonogramBadge(preset = preset, size = 52.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = preset.authHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Sign-In Method Selector (always visible for multi-protocol WebDAV/NAS; tucked under Advanced for One-Tap Cloud Drives)
                val hasMultipleMethods = (directApiProtoForPreset != null) ||
                    preset.supportsSystemCloudAppLink ||
                    preset == CloudProviderId.CUSTOM ||
                    preset == CloudProviderId.SYNOLOGY_NAS ||
                    preset == CloudProviderId.QNAP_NAS ||
                    preset == CloudProviderId.HIDRIVE
                if (hasMultipleMethods && isAppFirstCloudDrive) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAdvancedSignInMethods = !showAdvancedSignInMethods }
                            .testTag("cloud_login_advanced_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (showAdvancedSignInMethods) "Hide Advanced Sign-In Options" else "Advanced Options (WebDAV Bridge / API Token)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showAdvancedSignInMethods) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle advanced sign-in options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (hasMultipleMethods && showAdvancedSignInMethods) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Sign-In Method",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (preset == CloudProviderId.CUSTOM ||
                                preset == CloudProviderId.SYNOLOGY_NAS ||
                                preset == CloudProviderId.QNAP_NAS
                            ) {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.SMB,
                                    onClick = {
                                        protocol = RemoteProtocol.SMB
                                        portText = "445"
                                        useTls = false
                                        showServerSettings = true
                                        loginError = null
                                    },
                                    label = { Text("SMB2 / SMB3") },
                                    modifier = Modifier.testTag("protocol_chip_smb")
                                )
                            }
                            if (preset == CloudProviderId.CUSTOM ||
                                preset == CloudProviderId.SYNOLOGY_NAS ||
                                preset == CloudProviderId.QNAP_NAS ||
                                preset == CloudProviderId.HIDRIVE
                            ) {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.SFTP,
                                    onClick = {
                                        protocol = RemoteProtocol.SFTP
                                        if (preset == CloudProviderId.HIDRIVE) host = "sftp.hidrive.strato.com"
                                        portText = "22"
                                        useTls = true
                                        showServerSettings = true
                                        loginError = null
                                    },
                                    label = { Text("SFTP (SSH)") },
                                    modifier = Modifier.testTag("protocol_chip_sftp")
                                )
                            }
                            if (preset.supportsSystemCloudAppLink && isAppFirstCloudDrive) {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.CLOUD_SAF,
                                    onClick = {
                                        protocol = RemoteProtocol.CLOUD_SAF
                                        loginError = null
                                    },
                                    label = { Text("Cloud App Drive") }
                                )
                            }
                            if (directApiProtoForPreset != null) {
                                FilterChip(
                                    selected = protocol == directApiProtoForPreset,
                                    onClick = {
                                        protocol = directApiProtoForPreset
                                        host = preset.defaultHost
                                        portText = "443"
                                        basePath = preset.defaultBasePath
                                        useTls = true
                                        loginError = null
                                    },
                                    label = { Text("API Token") }
                                )
                                FilterChip(
                                    selected = protocol == RemoteProtocol.WEBDAV,
                                    onClick = {
                                        protocol = RemoteProtocol.WEBDAV
                                        if (host == preset.defaultHost) host = ""
                                        portText = "443"
                                        basePath = "/"
                                        useTls = true
                                        showServerSettings = true
                                        loginError = null
                                    },
                                    label = { Text("WebDAV Bridge (User/Pass)") }
                                )
                            } else {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.WEBDAV,
                                    onClick = {
                                        protocol = RemoteProtocol.WEBDAV
                                        if (preset == CloudProviderId.HIDRIVE) host = "webdav.hidrive.strato.com"
                                        else if (host == preset.defaultHost && preset == CloudProviderId.MEGA) {
                                            host = "127.0.0.1"
                                        }
                                        portText = if (preset == CloudProviderId.CUSTOM || preset == CloudProviderId.SYNOLOGY_NAS || preset == CloudProviderId.QNAP_NAS) "443" else preset.defaultPort.toString()
                                        useTls = true
                                        loginError = null
                                    },
                                    label = { Text(if (isAppFirstCloudDrive) "WebDAV Bridge (User/Pass)" else "WebDAV") }
                                )
                            }
                            if (preset == CloudProviderId.CUSTOM ||
                                preset == CloudProviderId.SYNOLOGY_NAS ||
                                preset == CloudProviderId.QNAP_NAS
                            ) {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.FTP,
                                    onClick = {
                                        protocol = RemoteProtocol.FTP
                                        portText = "21"
                                        useTls = false
                                        showServerSettings = true
                                        loginError = null
                                    },
                                    label = { Text("FTP") }
                                )
                            }
                            if (preset.supportsSystemCloudAppLink && !isAppFirstCloudDrive) {
                                FilterChip(
                                    selected = protocol == RemoteProtocol.CLOUD_SAF,
                                    onClick = {
                                        protocol = RemoteProtocol.CLOUD_SAF
                                        loginError = null
                                    },
                                    label = { Text("Cloud App Drive") }
                                )
                            }
                        }
                    }
                }

                // Region / Server Presets (e.g., pCloud US/EU, Synology HTTPS/HTTP/FTP, QNAP)
                if (preset.hostPresets.isNotEmpty() && protocol != RemoteProtocol.CLOUD_SAF) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Region / Server Preset",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            preset.hostPresets.forEach { hp ->
                                val isSelected = protocol == hp.protocol &&
                                    portText.toIntOrNull() == hp.port &&
                                    useTls == hp.useTls &&
                                    (hp.host.isEmpty() || host.equals(hp.host, ignoreCase = true))
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        protocol = hp.protocol
                                        if (hp.host.isNotEmpty()) host = hp.host
                                        portText = hp.port.toString()
                                        useTls = hp.useTls
                                        hp.basePath?.let { basePath = it }
                                        loginError = null
                                    },
                                    label = { Text(hp.label) }
                                )
                            }
                        }
                    }
                }

                // Main Login Form Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (protocol == RemoteProtocol.CLOUD_SAF) {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                label = { Text("Account / Drive Label") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (safTreeUri.isNotBlank()) {
                                    "Your ${preset.displayName} app drive is linked and persists across app restarts."
                                } else {
                                    "Grant access to your signed-in ${preset.displayName} app folder via Android's document provider so you can upload and download files directly."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showCloudFolderBrowser = true },
                                enabled = !isAuthenticating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (safTreeUri.isNotBlank()) "Relink ${preset.displayName} App Folder" else "Continue with ${preset.displayName} App")
                            }
                        } else {
                            val isApiMode = protocol.isApiBearerToken
                            val isBridgeWebDav = protocol == RemoteProtocol.WEBDAV && directApiProtoForPreset != null
                            val userFieldLabel = when {
                                isBridgeWebDav -> "WebDAV Username / Email"
                                protocol == RemoteProtocol.SMB -> "SMB Username (blank for Guest)"
                                protocol == RemoteProtocol.SFTP -> "SSH Username"
                                else -> preset.usernameLabel
                            }
                            val passFieldLabel = when {
                                isApiMode -> preset.secretLabel
                                isBridgeWebDav -> "WebDAV Password"
                                protocol == RemoteProtocol.SFTP && sshUseKeyAuth -> "Key Passphrase (optional)"
                                else -> preset.secretLabel
                            }

                            if (protocol == RemoteProtocol.SFTP) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilterChip(
                                        selected = !sshUseKeyAuth,
                                        onClick = { sshUseKeyAuth = false },
                                        label = { Text("Password Auth") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                    FilterChip(
                                        selected = sshUseKeyAuth,
                                        onClick = { sshUseKeyAuth = true },
                                        label = { Text("SSH Private Key") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("cloud_login_ssh_key_toggle")
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = username,
                                onValueChange = { nextUser ->
                                    username = nextUser
                                    loginError = null
                                    if ((preset == CloudProviderId.NEXTCLOUD || preset == CloudProviderId.OWNCLOUD) &&
                                        basePath.startsWith("/remote.php/dav/files/")
                                    ) {
                                        val trimmed = nextUser.trim()
                                        basePath = if (trimmed.isNotEmpty()) "/remote.php/dav/files/$trimmed/" else "/remote.php/dav/files/"
                                    }
                                },
                                label = { Text(userFieldLabel) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.AlternateEmail, contentDescription = null)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (protocol == RemoteProtocol.SMB || protocol == RemoteProtocol.SFTP) KeyboardType.Text else KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cloud_login_username_input")
                            )

                            if (protocol == RemoteProtocol.SFTP && sshUseKeyAuth) {
                                OutlinedTextField(
                                    value = sshPrivateKey,
                                    onValueChange = {
                                        sshPrivateKey = it
                                        loginError = null
                                    },
                                    label = { Text("PEM / OpenSSH Private Key") },
                                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cloud_login_ssh_key_input")
                                )
                                OutlinedButton(
                                    onClick = { showSshKeyPicker = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("cloud_login_ssh_key_import_btn")
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (sshPrivateKey.isBlank()) "Import Private Key File (.pem / id_ed25519)" else "Replace Private Key File")
                                }
                            }

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    loginError = null
                                },
                                label = { Text(passFieldLabel) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Key, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        if (!isAuthenticating) performOnlineLogin()
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cloud_login_password_input")
                            )

                            if (protocol == RemoteProtocol.SMB) {
                                OutlinedTextField(
                                    value = smbShare,
                                    onValueChange = {
                                        smbShare = it
                                        loginError = null
                                    },
                                    label = { Text("SMB Share Name (Required)") },
                                    placeholder = { Text("e.g. Media, Public, Users") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cloud_login_smb_share_input")
                                )
                                OutlinedTextField(
                                    value = smbDomain,
                                    onValueChange = { smbDomain = it },
                                    label = { Text("Workgroup / AD Domain (Optional)") },
                                    placeholder = { Text("WORKGROUP") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cloud_login_smb_domain_input")
                                )
                            }

                            if (!showServerSettings) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showServerSettings = true }
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Settings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isApiMode) {
                                                "Folder root & account label"
                                            } else {
                                                "Server: ${host.ifBlank { preset.defaultHost }}:$portText"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ExpandMore,
                                        contentDescription = "Expand server settings",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showServerSettings = false }
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Server & Connection Details",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        Icons.Rounded.ExpandLess,
                                        contentDescription = "Collapse server settings",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }

                                OutlinedTextField(
                                    value = label,
                                    onValueChange = { label = it },
                                    label = { Text("Drive Label (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (protocol.isNetworkShareProtocol) {
                                    OutlinedTextField(
                                        value = host,
                                        onValueChange = {
                                            host = it
                                            loginError = null
                                        },
                                        label = {
                                            Text(
                                                when (protocol) {
                                                    RemoteProtocol.SMB -> "SMB Host / IP Address"
                                                    RemoteProtocol.SFTP -> "SSH Host / IP Address"
                                                    else -> "Server Host / HTTPS URL"
                                                }
                                            )
                                        },
                                        placeholder = { Text("e.g. 192.168.1.50 or nas.local") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cloud_login_host_input")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = portText,
                                            onValueChange = { portText = it },
                                            label = { Text("Port") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(0.85f)
                                        )
                                        OutlinedTextField(
                                            value = basePath,
                                            onValueChange = { basePath = it },
                                            label = { Text(if (protocol == RemoteProtocol.SMB) "Subfolder" else "Root Path") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.55f)
                                        )
                                    }
                                    if (protocol == RemoteProtocol.WEBDAV) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Text("Use HTTPS (TLS)", style = MaterialTheme.typography.bodySmall)
                                            Switch(checked = useTls, onCheckedChange = { useTls = it })
                                        }
                                    }
                                    if (protocol == RemoteProtocol.SFTP && sshHostFingerprint.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Security,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        "Pinned SSH Host Key",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                    Text(
                                                        sshHostFingerprint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                TextButton(onClick = { sshHostFingerprint = "" }) {
                                                    Text("Reset")
                                                }
                                            }
                                        }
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
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Keep me signed in",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        "Saves credentials encrypted with Android Keystore",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = rememberLogin, onCheckedChange = { rememberLogin = it })
                            }
                        }
                    }
                }

                // Inline Authentication Error Banner
                loginError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Bottom Primary Sign-In Action Bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onBack,
                            enabled = !isAuthenticating,
                            modifier = Modifier.heightIn(min = 50.dp)
                        ) {
                            Text("Cancel")
                        }
                        if (protocol == RemoteProtocol.CLOUD_SAF) {
                            Button(
                                onClick = {
                                    if (safTreeUri.isNotBlank()) {
                                        performOnlineLogin()
                                    } else {
                                        showCloudFolderBrowser = true
                                    }
                                },
                                enabled = !isAuthenticating,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("cloud_login_submit_btn")
                            ) {
                                if (isAuthenticating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Connecting…")
                                } else {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (safTreeUri.isNotBlank()) "Open Linked Drive" else "Link Cloud App Drive")
                                }
                            }
                        } else {
                            val canSubmit = when {
                                protocol.isApiBearerToken -> password.isNotBlank()
                                protocol == RemoteProtocol.FTP -> host.trim().isNotEmpty()
                                protocol == RemoteProtocol.SMB -> host.trim().isNotEmpty() &&
                                    (smbShare.trim().isNotEmpty() || basePath.trim('/', '\\').isNotEmpty())
                                protocol == RemoteProtocol.SFTP -> host.trim().isNotEmpty() &&
                                    username.trim().isNotEmpty() &&
                                    (if (sshUseKeyAuth) sshPrivateKey.trim().isNotEmpty() else password.isNotEmpty())
                                else -> host.trim().isNotEmpty() && (username.trim().isNotEmpty() || password.isNotEmpty())
                            }
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    performOnlineLogin()
                                },
                                enabled = canSubmit && !isAuthenticating,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("cloud_login_submit_btn")
                            ) {
                                if (isAuthenticating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Signing In…")
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sign In & Access Files")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSshKeyPicker) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Select SSH Private Key",
            subtitle = "Choose a PEM or OpenSSH private key (max 128 KB)",
            onFilesSelected = { nodes ->
                showSshKeyPicker = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                scope.launch {
                    val keyText = runCatching {
                        if (picked.uri != null) {
                            context.contentResolver.openInputStream(picked.uri)?.use { ins ->
                                ins.readBytes().take(128 * 1024).toByteArray().toString(Charsets.UTF_8)
                            }.orEmpty()
                        } else {
                            val file = java.io.File(picked.path)
                            if (file.length() > 128 * 1024) error("Key file is too large (> 128 KB)")
                            file.readText(Charsets.UTF_8)
                        }
                    }.getOrElse { err ->
                        loginError = err.message ?: "Unable to read SSH private key"
                        ""
                    }
                    if (keyText.isNotBlank()) {
                        sshPrivateKey = keyText.trim()
                        sshUseKeyAuth = true
                        loginError = null
                    }
                }
            },
            onDismiss = { showSshKeyPicker = false }
        )
    }

    if (showCloudFolderBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.PICK_FOLDER,
            title = "Select ${preset.displayName} Folder",
            subtitle = "Choose a synced folder in PaneVault storage",
            onFolderSelected = { dirPath, dirUri, _ ->
                showCloudFolderBrowser = false
                val targetUri = dirUri ?: android.net.Uri.fromFile(java.io.File(dirPath))
                safTreeUri = targetUri.toString()
                val safProfile = RemoteProfile(
                    id = existingProfile?.id ?: java.util.UUID.randomUUID().toString(),
                    label = label.trim().ifBlank { preset.displayName },
                    protocol = RemoteProtocol.CLOUD_SAF,
                    host = preset.defaultHost,
                    port = 443,
                    basePath = if (dirUri == null) dirPath else "/",
                    username = username.trim(),
                    useTls = true,
                    providerId = preset,
                    safTreeUri = targetUri.toString(),
                    rememberLogin = true
                )
                performOnlineLogin(profileOverride = safProfile, secretOverride = "")
            },
            onDismiss = { showCloudFolderBrowser = false }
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
    Box {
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
