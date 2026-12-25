package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileClassifier
import com.example.data.remote.RemoteEntry
import com.example.data.remote.RemoteProfile
import com.example.data.remote.RemoteProtocol
import com.example.data.remote.RemoteStorageClient
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun RemoteConnectionsSheet(
    profiles: List<RemoteProfile>,
    activeLocalDirPath: String,
    selectedUploadFile: File?,
    getPassword: (String) -> String,
    onSaveProfile: (RemoteProfile, String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onRefreshLocalAfterDownload: () -> Unit,
    onNotify: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val scope = rememberCoroutineScope()

    var activeProfile by remember { mutableStateOf<RemoteProfile?>(null) }
    var activePassword by remember { mutableStateOf("") }
    var currentPath by remember { mutableStateOf("/") }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (activeProfile != null) {
            activeProfile = null
            entries = emptyList()
            errorText = null
        } else {
            onClose()
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    fun loadDir(profile: RemoteProfile, pass: String, path: String) {
        scope.launch {
            isBusy = true
            errorText = null
            RemoteStorageClient.listDirectory(profile, pass, path).fold(
                onSuccess = {
                    activeProfile = profile
                    activePassword = pass
                    currentPath = path
                    entries = it
                },
                onFailure = {
                    val msg = it.message ?: "Connection failed"
                    errorText = msg
                    onNotify(msg, true)
                }
            )
            isBusy = false
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize().testTag("remote_connections_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (activeProfile != null) {
                                activeProfile = null
                                entries = emptyList()
                                errorText = null
                            } else {
                                onClose()
                            }
                        },
                        modifier = Modifier.testTag("remote_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeProfile?.label ?: "Remote Storage",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            activeProfile?.let { "$currentPath • ${it.protocol.label}" } ?: "WebDAV & FTP connections",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeProfile == null) {
                        IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("remote_add_btn")) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add remote connection")
                        }
                    } else {
                        if (selectedUploadFile != null && selectedUploadFile.isFile) {
                            IconButton(onClick = {
                                val p = activeProfile ?: return@IconButton
                                scope.launch {
                                    isBusy = true
                                    RemoteStorageClient.uploadFile(p, activePassword, currentPath, selectedUploadFile).fold(
                                        onSuccess = {
                                            onNotify("Uploaded ${selectedUploadFile.name}", false)
                                            loadDir(p, activePassword, currentPath)
                                        },
                                        onFailure = { onNotify(it.message ?: "Upload failed", true) }
                                    )
                                    isBusy = false
                                }
                            }) {
                                Icon(Icons.Rounded.Upload, contentDescription = "Upload ${selectedUploadFile.name}")
                            }
                        }
                        IconButton(onClick = { showNewFolderDialog = true }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New remote folder")
                        }
                        IconButton(onClick = { activeProfile?.let { loadDir(it, activePassword, currentPath) } }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh remote directory")
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isBusy) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("Communicating with server…", style = MaterialTheme.typography.bodySmall)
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

            if (activeProfile == null) {
                if (profiles.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = ext.badgeAccent.copy(alpha = 0.65f),
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("No remote connections yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Connect to WebDAV (Nextcloud, NAS) or FTP servers. Passwords stay in memory only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { showAddDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Add Connection")
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(profiles, key = { it.id }) { profile ->
                            Card(
                                shape = RoundedCornerShape(style.cornerRadius.coerceAtLeast(10.dp)),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { loadDir(profile, getPassword(profile.id), profile.normalizedBasePath()) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = ext.badgeAccent, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.size(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(profile.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            profile.endpointSummary(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${profile.label}", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val currentProfile = activeProfile
                    if (currentProfile != null && currentPath != "/" && currentPath != currentProfile.normalizedBasePath()) {
                        item(key = "__parent__") {
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val parent = RemoteStorageClient.parentRemotePath(currentPath)
                                        loadDir(currentProfile, activePassword, parent)
                                    }
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = ext.folderColor)
                                    Spacer(Modifier.size(10.dp))
                                    Text(".. (Parent folder)", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    items(entries, key = { it.remotePath }) { entry ->
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val p = activeProfile ?: return@clickable
                                    if (entry.isDirectory) {
                                        loadDir(p, activePassword, entry.remotePath)
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = if (entry.isDirectory) ext.folderColor else ext.badgeAccent
                                )
                                Spacer(Modifier.size(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!entry.isDirectory) {
                                        Text(
                                            FileClassifier.formatBytes(entry.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!entry.isDirectory) {
                                    IconButton(onClick = {
                                        val p = activeProfile ?: return@IconButton
                                        val safeName = File(entry.name.replace('\\', '/')).name
                                            .takeIf { it.isNotBlank() && it != "." && it != ".." }
                                            ?: "download_${System.currentTimeMillis()}"
                                        val localDir = File(activeLocalDirPath)
                                        val localDest = File(localDir, safeName)
                                        val baseCanon = runCatching { localDir.canonicalPath }.getOrNull()
                                        val destCanon = runCatching { localDest.canonicalPath }.getOrNull()
                                        if (baseCanon != null && destCanon != null && !destCanon.startsWith(baseCanon + File.separator)) {
                                            onNotify("Blocked unsafe download filename", true)
                                            return@IconButton
                                        }
                                        scope.launch {
                                            isBusy = true
                                            RemoteStorageClient.downloadFile(p, activePassword, entry.remotePath, localDest).fold(
                                                onSuccess = {
                                                    onRefreshLocalAfterDownload()
                                                    onNotify("Downloaded $safeName", false)
                                                },
                                                onFailure = { onNotify(it.message ?: "Download failed", true) }
                                            )
                                            isBusy = false
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Download ${entry.name}", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                IconButton(onClick = {
                                    val p = activeProfile ?: return@IconButton
                                    scope.launch {
                                        isBusy = true
                                        RemoteStorageClient.deleteEntry(p, activePassword, entry).fold(
                                            onSuccess = {
                                                onNotify("Deleted ${entry.name}", false)
                                                loadDir(p, activePassword, currentPath)
                                            },
                                            onFailure = { onNotify(it.message ?: "Delete failed", true) }
                                        )
                                        isBusy = false
                                    }
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete ${entry.name}", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("") }
        var protocol by remember { mutableStateOf(RemoteProtocol.WEBDAV) }
        var host by remember { mutableStateOf("") }
        var portText by remember { mutableStateOf(protocol.defaultPort.toString()) }
        var basePath by remember { mutableStateOf("/") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var useTls by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Remote Connection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RemoteProtocol.entries.forEach { p ->
                            FilterChip(
                                selected = protocol == p,
                                onClick = {
                                    protocol = p
                                    portText = p.defaultPort.toString()
                                    useTls = p == RemoteProtocol.WEBDAV
                                },
                                label = { Text(if (p == RemoteProtocol.WEBDAV) "WebDAV" else "FTP") }
                            )
                        }
                    }
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = portText, onValueChange = { portText = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = basePath, onValueChange = { basePath = it }, label = { Text("Path") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    }
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (optional)") }, singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (session only)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (protocol == RemoteProtocol.WEBDAV) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Use HTTPS (TLS)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = useTls, onCheckedChange = { useTls = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = host.trim().isNotEmpty(),
                    onClick = {
                        val profile = RemoteProfile(
                            label = label.trim().ifBlank { host.trim() },
                            protocol = protocol,
                            host = host.trim(),
                            port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: protocol.defaultPort,
                            basePath = basePath.trim().ifBlank { "/" },
                            username = username.trim(),
                            useTls = useTls
                        )
                        onSaveProfile(profile, password)
                        showAddDialog = false
                        loadDir(profile, password, profile.normalizedBasePath())
                    }
                ) { Text("Save & Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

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
                    singleLine = true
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
                            RemoteStorageClient.createDirectory(p, activePassword, currentPath, folderName).fold(
                                onSuccess = {
                                    onNotify("Created folder $folderName", false)
                                    loadDir(p, activePassword, currentPath)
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
}
