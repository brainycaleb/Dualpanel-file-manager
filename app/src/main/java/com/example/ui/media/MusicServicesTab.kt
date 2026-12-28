package com.example.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileNode
import com.example.data.media.MusicServicesRepository
import com.example.data.media.PopularMusicService
import com.example.data.media.RemoteMusicTrackResult
import com.example.data.media.SelfHostedMusicServer
import com.example.data.media.SelfHostedServerKind
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.contrastingInk
import kotlinx.coroutines.launch

@Composable
fun MusicServicesTabContent(
    onPlayTracks: (List<FileNode>, Int, Boolean, String) -> Unit,
    onPlayNext: (List<FileNode>, String) -> Unit,
    onAddToQueue: (List<FileNode>, String) -> Unit,
    onOpenRemoteConnections: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember(context) { MusicServicesRepository(context) }
    val scope = rememberCoroutineScope()
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )
    val cardShape = RoundedCornerShape(style.cornerRadius)

    var servers by remember { mutableStateOf<List<SelfHostedMusicServer>>(emptyList()) }
    var loadingServerId by remember { mutableStateOf<String?>(null) }
    var loadedResults by remember { mutableStateOf<Map<String, RemoteMusicTrackResult>>(emptyMap()) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var showAddServerDialog by remember { mutableStateOf(false) }

    LaunchedEffect(repo) {
        servers = repo.loadServers()
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().testTag("music_services_list")
    ) {
        // Cloud Storage Drives link (Nextcloud, ownCloud, SMB, SFTP, WebDAV, Google Drive, OneDrive, Dropbox, Box)
        item {
            Surface(
                color = musicAccent.copy(alpha = if (ext.isDark) 0.16f else 0.10f),
                shape = cardShape,
                border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = musicAccent, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Cloud & NAS Music Storage",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Connect Nextcloud, Synology, SMB/SFTP, WebDAV, Google Drive, OneDrive, Dropbox & Box.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onOpenRemoteConnections,
                        colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                        modifier = Modifier.testTag("music_open_cloud_btn")
                    ) {
                        Text("Connect", maxLines = 1)
                    }
                }
            }
        }

        // Personally Hosted Music Servers Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Self-Hosted Servers & Streams",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = musicAccent
                    )
                    Text(
                        "Subsonic/Navidrome, Jellyfin/Emby & direct HTTPS streams (Keystore-encrypted)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showAddServerDialog = true },
                    border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("music_add_server_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = musicAccent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Server", color = musicAccent, maxLines = 1)
                }
            }
        }

        if (statusError != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        statusError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        if (servers.isEmpty()) {
            item {
                Surface(
                    color = cardColor,
                    shape = cardShape,
                    border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "No personal music servers added yet. Tap Add Server to stream from Navidrome, Subsonic, Jellyfin, Emby, or a radio URL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(servers, key = { it.id }) { srv ->
                val result = loadedResults[srv.id]
                val isBusy = loadingServerId == srv.id
                Surface(
                    color = cardColor,
                    shape = cardShape,
                    border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (srv.kind == SelfHostedServerKind.DIRECT_STREAM) Icons.Rounded.Radio else Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = musicAccent,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(srv.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${srv.kind.label} • ${srv.serverUrl}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isBusy) {
                                CircularProgressIndicator(color = musicAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            } else {
                                IconButton(
                                    onClick = {
                                        loadingServerId = srv.id
                                        statusError = null
                                        scope.launch {
                                            val res = repo.fetchPlayableTracks(srv)
                                            loadingServerId = null
                                            res.onSuccess { fetched ->
                                                loadedResults = loadedResults + (srv.id to fetched)
                                            }.onFailure { err ->
                                                statusError = "${srv.name}: ${err.message ?: "Connection failed"}"
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Load tracks from server", tint = musicAccent)
                                }
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        repo.deleteServer(srv.id)
                                        servers = repo.loadServers()
                                        loadedResults = loadedResults - srv.id
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove server", tint = MaterialTheme.colorScheme.error)
                            }
                        }

                        if (result != null && result.tracks.isNotEmpty()) {
                            Text(
                                result.statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = musicAccent
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onPlayTracks(result.tracks, 0, false, srv.name) },
                                    colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Play", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onPlayNext(result.tracks, srv.name) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Next", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onAddToQueue(result.tracks, srv.name) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Queue", maxLines = 1)
                                }
                            }
                        } else if (!isBusy) {
                            OutlinedButton(
                                onClick = {
                                    loadingServerId = srv.id
                                    statusError = null
                                    scope.launch {
                                        val res = repo.fetchPlayableTracks(srv)
                                        loadingServerId = null
                                        res.onSuccess { fetched ->
                                            loadedResults = loadedResults + (srv.id to fetched)
                                            if (srv.kind == SelfHostedServerKind.DIRECT_STREAM && fetched.tracks.isNotEmpty()) {
                                                onPlayTracks(fetched.tracks, 0, false, srv.name)
                                            }
                                        }.onFailure { err ->
                                            statusError = "${srv.name}: ${err.message ?: "Connection failed"}"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (srv.kind == SelfHostedServerKind.DIRECT_STREAM) "Stream Now" else "Connect & Load Library")
                            }
                        }
                    }
                }
            }
        }

        // Popular Online Music Services Section
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Popular Online Music Services",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = musicAccent
            )
            Text(
                "Launch installed official apps or open the web player directly.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(MusicServicesRepository.POPULAR_SERVICES, key = { it.id }) { service ->
            PopularMusicServiceCard(
                service = service,
                installed = remember(service.id) { repo.isServiceAppInstalled(service) },
                cardColor = cardColor,
                cardShape = cardShape,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                onOpen = { repo.launchPopularService(service) }
            )
        }
    }

    if (showAddServerDialog) {
        AddSelfHostedServerDialog(
            onDismiss = { showAddServerDialog = false },
            onSave = { server, secret ->
                scope.launch {
                    val saved = repo.saveServer(server, secret)
                    saved.onSuccess {
                        servers = repo.loadServers()
                        statusError = null
                        showAddServerDialog = false
                    }.onFailure { err ->
                        statusError = err.message ?: "Could not save server"
                    }
                }
            }
        )
    }
}

@Composable
private fun PopularMusicServiceCard(
    service: PopularMusicService,
    installed: Boolean,
    cardColor: Color,
    cardShape: RoundedCornerShape,
    border: BorderStroke?,
    onOpen: () -> Unit
) {
    val badgeColor = Color(service.accentHex)
    Surface(
        color = cardColor,
        shape = cardShape,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("music_service_${service.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = badgeColor.copy(alpha = 0.20f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        service.badge,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = badgeColor
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(service.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                    Surface(
                        color = if (installed) badgeColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            if (installed) "Installed" else "Web",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (installed) badgeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    service.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open ${service.name}",
                tint = badgeColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AddSelfHostedServerDialog(
    onDismiss: () -> Unit,
    onSave: (SelfHostedMusicServer, String) -> Unit
) {
    var kind by remember { mutableStateOf(SelfHostedServerKind.SUBSONIC) }
    var name by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Music Server or Stream") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SelfHostedServerKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = {
                                Text(
                                    when (option) {
                                        SelfHostedServerKind.SUBSONIC -> "Navidrome"
                                        SelfHostedServerKind.JELLYFIN -> "Jellyfin"
                                        SelfHostedServerKind.DIRECT_STREAM -> "Stream URL"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
                Text(
                    kind.authHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text(kind.defaultUrlHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (kind == SelfHostedServerKind.SUBSONIC) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (kind != SelfHostedServerKind.DIRECT_STREAM) {
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text(if (kind == SelfHostedServerKind.JELLYFIN) "API Key" else "Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SelfHostedMusicServer(
                            name = name.ifBlank { kind.label },
                            kind = kind,
                            serverUrl = serverUrl,
                            username = username
                        ),
                        secret
                    )
                },
                enabled = serverUrl.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
