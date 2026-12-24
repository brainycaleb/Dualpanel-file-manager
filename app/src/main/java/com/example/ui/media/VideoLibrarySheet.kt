package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.VideoLibraryItem
import com.example.data.media.MediaPlaylist
import com.example.ui.theme.LocalPaneVaultStyle

@Composable
fun VideoLibraryOverlay(
    videos: List<VideoLibraryItem>,
    videoPlaylists: List<MediaPlaylist>,
    favoriteIds: Set<String>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onPlayVideos: (List<FileNode>, Int) -> Unit,
    onPlayVideoPlaylist: (List<FileNode>, Int) -> Unit,
    onToggleFavorite: (FileNode) -> Unit,
    onAddNodesToPlaylist: (String, List<FileNode>) -> Unit,
    onCreateVideoPlaylist: (String, List<FileNode>) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(0) } // 0 = All Videos, 1 = Folders, 2 = Playlists
    var pendingPlaylistTarget by remember { mutableStateOf<FileNode?>(null) }

    val folders = remember(videos) {
        videos.map { it.folderName }.distinct().sorted()
    }
    val filtered = remember(videos, query, selectedFolder) {
        videos.filter { item ->
            val matchFolder = selectedFolder == null || item.folderName == selectedFolder
            val matchQuery = query.isBlank() ||
                item.node.name.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            matchFolder && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Top Header
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("video_lib_close_btn")) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Video Library", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "${videos.size} video(s) found across storage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("video_lib_refresh_btn")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan storage for videos")
                }
            }
        }

        // Tabs + Search
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0; selectedFolder = null }, label = { Text("All (${videos.size})") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Folders (${folders.size})") })
                FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Playlists (${videoPlaylists.size})") })
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search all videos…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (tab == 1 && folders.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFolder == null,
                        onClick = { selectedFolder = null },
                        label = { Text("All Folders") }
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = { selectedFolder = folder },
                            label = { Text(folder) }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (isLoading && videos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Scanning storage for videos…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else if (tab == 2) {
            if (videoPlaylists.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No video playlists yet — tap + on any video to save one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(videoPlaylists, key = { _, pl -> pl.id }) { _, pl ->
                        val nodes = pl.entries.map { it.toFileNode() }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = nodes.isNotEmpty()) {
                                    onPlayVideoPlaylist(nodes, 0)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${pl.entries.size} video(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No videos found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val playQueue = filtered.map { it.node }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(filtered, key = { idx, item -> "${idx}_${item.node.id}" }) { idx, item ->
                    val isFav = item.node.id in favoriteIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayVideos(playQueue, idx) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.node.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                buildString {
                                    append(item.folderName)
                                    if (item.durationMillis > 0L) append(" • ${FileClassifier.formatDuration(item.durationMillis)}")
                                    if (item.width > 0 && item.height > 0) append(" • ${item.width}×${item.height}")
                                    append(" • ${FileClassifier.formatBytes(item.node.sizeBytes)}")
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onToggleFavorite(item.node) }) {
                            Icon(
                                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite video",
                                tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { pendingPlaylistTarget = item.node }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }

    pendingPlaylistTarget?.let { target ->
        AddToPlaylistSheet(
            title = "Save Video to Playlist",
            playlists = videoPlaylists,
            onSelectPlaylist = { pl ->
                onAddNodesToPlaylist(pl.id, listOf(target))
                pendingPlaylistTarget = null
            },
            onCreateNew = { name ->
                onCreateVideoPlaylist(name, listOf(target))
                pendingPlaylistTarget = null
            },
            onDismiss = { pendingPlaylistTarget = null }
        )
    }
}
