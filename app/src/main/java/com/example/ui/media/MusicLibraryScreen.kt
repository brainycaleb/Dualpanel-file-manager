package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.media.AudioFolderGroup
import com.example.data.media.MediaPlaylist
import com.example.data.media.MusicSortBy
import com.example.data.media.MusicTrackItem
import com.example.data.media.NowPlayingSnapshot
import com.example.ui.theme.LocalPaneVaultStyle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicLibraryOverlay(
    tracks: List<MusicTrackItem>,
    playlists: List<MediaPlaylist>,
    videoPlaylists: List<MediaPlaylist> = emptyList(),
    favoriteIds: Set<String>,
    nowPlaying: NowPlayingSnapshot?,
    isLoading: Boolean,
    sortBy: MusicSortBy,
    ascending: Boolean,
    offlineOnly: Boolean,
    onChangeSort: (MusicSortBy, Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (List<FileNode>, Int, Boolean, String) -> Unit,
    onPlayVideoPlaylist: (List<FileNode>, Int) -> Unit = { _, _ -> },
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onStopPlayback: () -> Unit = {},
    onToggleFavorite: (FileNode) -> Unit,
    onCreatePlaylist: (String, List<FileNode>) -> Unit,
    onCreateVideoPlaylist: (String, List<FileNode>) -> Unit = { _, _ -> },
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddNodesToPlaylist: (String, List<FileNode>) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onMoveInPlaylist: (String, Int, Int) -> Unit,
    onExportPlaylistM3u8: (MediaPlaylist) -> Unit,
    onEditTags: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var openPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<MediaPlaylist?>(null) }
    var addToPlaylistNodes by remember { mutableStateOf<List<FileNode>?>(null) }

    BackHandler(onBack = {
        if (openPlaylistId != null) openPlaylistId = null else onClose()
    })

    val mono = LocalPaneVaultStyle.current.monoFontFamily
    val filtered = remember(tracks, search) {
        if (search.isBlank()) tracks
        else tracks.filter { item ->
            val t = item.tags
            t.title.contains(search, true) ||
                t.artist.contains(search, true) ||
                t.album.contains(search, true) ||
                t.genre.contains(search, true) ||
                t.mood.contains(search, true) ||
                t.year.contains(search, true) ||
                item.node.name.contains(search, true) ||
                (t.bpm > 0 && t.bpm.toString().contains(search))
        }
    }

    val folders = remember(filtered) {
        filtered.groupBy { File(it.node.path).parent ?: "/" }
            .map { (dir, list) ->
                AudioFolderGroup(
                    folderPath = dir,
                    folderName = File(dir).name.ifBlank { dir },
                    tracks = list,
                    totalBytes = list.sumOf { it.node.sizeBytes }
                )
            }
            .sortedBy { it.folderName.lowercase() }
    }

    val favorites = remember(filtered, favoriteIds) {
        filtered.filter { it.node.id in favoriteIds }
    }

    val allPlaylists = remember(playlists, videoPlaylists) { playlists + videoPlaylists }
    val openPlaylist = remember(allPlaylists, openPlaylistId) {
        openPlaylistId?.let { id -> allPlaylists.firstOrNull { it.id == id } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (openPlaylist != null) openPlaylistId = null else onClose() },
                modifier = Modifier.testTag("music_lib_close_btn")
            ) {
                Icon(
                    if (openPlaylist != null) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    openPlaylist?.name ?: "Music Player",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (openPlaylist != null) {
                        "${openPlaylist.entries.size} tracks • Playlist"
                    } else {
                        "${filtered.size} tracks • ${playlists.size} playlists • ${favorites.size} liked"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (openPlaylist != null) {
                IconButton(onClick = { onExportPlaylistM3u8(openPlaylist) }) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = "Export M3U8 playlist")
                }
                IconButton(onClick = { renamingPlaylist = openPlaylist }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist")
                }
            } else {
                IconButton(onClick = { showCreatePlaylistDialog = true }, modifier = Modifier.testTag("create_playlist_btn")) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Create playlist")
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan library")
                }
            }
        }

        if (openPlaylist == null) {
            SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                listOf("Tracks", "Folders", "Playlists", "Videos", "Liked").forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }

            // Search bar (tracks / folders / favorites)
            if (selectedTab != 2 && selectedTab != 3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (search.isEmpty()) {
                            Text("Search title, artist, genre, mood, BPM…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Main Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                openPlaylist != null -> PlaylistDetailContent(
                    playlist = openPlaylist,
                    onPlay = { idx, shuffle ->
                        val nodes = openPlaylist.entries.map { it.toFileNode() }
                        if (nodes.isNotEmpty()) {
                            if (openPlaylist.kind == com.example.data.media.MediaPlaylistKind.VIDEO) {
                                val ordered = if (shuffle) nodes.shuffled() else nodes
                                onPlayVideoPlaylist(ordered, if (shuffle) 0 else idx)
                            } else {
                                onPlayTrack(nodes, idx, shuffle, openPlaylist.name)
                            }
                        }
                    },
                    onMove = { from, to -> onMoveInPlaylist(openPlaylist.id, from, to) },
                    onRemove = { entryId -> onRemoveFromPlaylist(openPlaylist.id, entryId) },
                    onDeletePlaylist = {
                        onDeletePlaylist(openPlaylist.id)
                        openPlaylistId = null
                    }
                )

                isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))

                selectedTab == 0 -> TracksTabContent(
                    tracks = filtered,
                    favoriteIds = favoriteIds,
                    sortBy = sortBy,
                    ascending = ascending,
                    offlineOnly = offlineOnly,
                    mono = mono,
                    onChangeSort = onChangeSort,
                    onToggleOfflineOnly = onToggleOfflineOnly,
                    onPlayTrack = { nodes, idx, shuffle -> onPlayTrack(nodes, idx, shuffle, "All Tracks") },
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { addToPlaylistNodes = listOf(it) },
                    onEditTags = onEditTags
                )

                selectedTab == 1 -> FoldersTabContent(
                    folders = folders,
                    mono = mono,
                    onPlayFolder = { folder, shuffle ->
                        onPlayTrack(folder.tracks.map { it.node }, 0, shuffle, folder.folderName)
                    },
                    onAddFolderToPlaylist = { folder ->
                        addToPlaylistNodes = folder.tracks.map { it.node }
                    }
                )

                selectedTab == 2 -> PlaylistsTabContent(
                    playlists = playlists,
                    onCreate = { showCreatePlaylistDialog = true },
                    onOpen = { openPlaylistId = it.id },
                    onPlay = { pl, shuffle ->
                        val nodes = pl.entries.map { it.toFileNode() }
                        if (nodes.isNotEmpty()) onPlayTrack(nodes, 0, shuffle, pl.name)
                    },
                    onDelete = { onDeletePlaylist(it.id) }
                )

                selectedTab == 3 -> PlaylistsTabContent(
                    playlists = videoPlaylists,
                    onCreate = { showCreatePlaylistDialog = true },
                    onOpen = { openPlaylistId = it.id },
                    onPlay = { pl, shuffle ->
                        val nodes = pl.entries.map { it.toFileNode() }
                        val ordered = if (shuffle) nodes.shuffled() else nodes
                        if (ordered.isNotEmpty()) onPlayVideoPlaylist(ordered, 0)
                    },
                    onDelete = { onDeletePlaylist(it.id) }
                )

                selectedTab == 4 -> FavoritesTabContent(
                    favorites = favorites,
                    mono = mono,
                    onPlay = { idx, shuffle ->
                        onPlayTrack(favorites.map { it.node }, idx, shuffle, "Favorites")
                    },
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { addToPlaylistNodes = listOf(it) },
                    onEditTags = onEditTags
                )
            }
        }

        // Persistent Live Mini Now Playing Bar (Controls background service directly!)
        if (nowPlaying != null && nowPlaying.items.isNotEmpty()) {
            val safeDur = nowPlaying.durationMs.coerceAtLeast(1L)
            val progress = (nowPlaying.positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNowPlaying)
                    .testTag("mini_now_playing_bar")
            ) {
                Column {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(2.5.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nowPlaying.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = nowPlaying.subtitle.ifBlank { nowPlaying.playlistLabel.ifBlank { "Now Playing" } },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onSkipPrevious) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (nowPlaying.isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onSkipNext) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onStopPlayback) {
                            Icon(Icons.Rounded.Close, contentDescription = "Stop playback", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        val creatingVideo = selectedTab == 3
        PlaylistNameDialog(
            title = if (creatingVideo) "New Video Playlist" else "New Audio Playlist",
            initialName = "",
            confirmLabel = "Create",
            onConfirm = { name ->
                if (creatingVideo) onCreateVideoPlaylist(name, emptyList())
                else onCreatePlaylist(name, emptyList())
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    renamingPlaylist?.let { pl ->
        PlaylistNameDialog(
            title = "Rename Playlist",
            initialName = pl.name,
            confirmLabel = "Save",
            onConfirm = { name ->
                onRenamePlaylist(pl.id, name)
                renamingPlaylist = null
            },
            onDismiss = { renamingPlaylist = null }
        )
    }

    addToPlaylistNodes?.let { nodes ->
        AddToPlaylistSheet(
            title = if (nodes.size == 1) "Add \"${nodes.first().name.substringBeforeLast('.')}\"" else "Add ${nodes.size} tracks to playlist",
            playlists = playlists,
            onSelectPlaylist = { pl ->
                onAddNodesToPlaylist(pl.id, nodes)
                addToPlaylistNodes = null
            },
            onCreateNew = { name ->
                onCreatePlaylist(name, nodes)
                addToPlaylistNodes = null
            },
            onDismiss = { addToPlaylistNodes = null }
        )
    }
}

@Composable
private fun TracksTabContent(
    tracks: List<MusicTrackItem>,
    favoriteIds: Set<String>,
    sortBy: MusicSortBy,
    ascending: Boolean,
    offlineOnly: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onChangeSort: (MusicSortBy, Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onPlayTrack: (List<FileNode>, Int, Boolean) -> Unit,
    onToggleFavorite: (FileNode) -> Unit,
    onAddToPlaylist: (FileNode) -> Unit,
    onEditTags: (FileNode) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Sort Chips + Offline filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = offlineOnly,
                onClick = { onToggleOfflineOnly(!offlineOnly) },
                label = { Text("Offline", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(14.dp)) }
            )
            MusicSortBy.entries.forEach { field ->
                val isSelected = sortBy == field
                FilterChip(
                    selected = isSelected,
                    onClick = { if (isSelected) onChangeSort(field, !ascending) else onChangeSort(field, true) },
                    label = { Text(field.label, style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    } else null
                )
            }
        }

        if (tracks.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlayTrack(tracks.map { it.node }, 0, false) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play All", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onPlayTrack(tracks.map { it.node }, 0, true) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle", maxLines = 1)
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (tracks.isEmpty()) {
            EmptyLibraryPlaceholder("No audio tracks found", "Import audio or place files in Music / Media folders.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(tracks, key = { _, item -> item.node.id }) { idx, item ->
                    TrackRowItem(
                        item = item,
                        isFavorite = item.node.id in favoriteIds,
                        mono = mono,
                        onPlay = { onPlayTrack(tracks.map { it.node }, idx, false) },
                        onToggleFavorite = { onToggleFavorite(item.node) },
                        onAddToPlaylist = { onAddToPlaylist(item.node) },
                        onEditTags = { onEditTags(item.node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRowItem(
    item: MusicTrackItem,
    isFavorite: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditTags: () -> Unit
) {
    val t = item.tags
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                t.title.ifBlank { item.node.name.substringBeforeLast('.') },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = listOfNotNull(
                t.artist.takeIf { it.isNotBlank() },
                t.album.takeIf { it.isNotBlank() },
                t.genre.takeIf { it.isNotBlank() },
                t.mood.takeIf { it.isNotBlank() },
                t.year.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { FileClassifier.formatBytes(item.node.sizeBytes) }
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (t.bpm > 0) {
            Text(
                "${t.bpm}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        if (t.isOfflineSaved) {
            Icon(Icons.Rounded.CloudDone, contentDescription = "Offline ready", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(15.dp))
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Toggle favorite",
                tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(onClick = onAddToPlaylist) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist", modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onEditTags) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit tags", modifier = Modifier.size(18.dp))
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
}

@Composable
private fun FoldersTabContent(
    folders: List<AudioFolderGroup>,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlayFolder: (AudioFolderGroup, Boolean) -> Unit,
    onAddFolderToPlaylist: (AudioFolderGroup) -> Unit
) {
    if (folders.isEmpty()) {
        EmptyLibraryPlaceholder("No audio folders", "Organize tracks into folders to play entire albums or collections.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(folders, key = { it.folderPath }) { folder ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folder.folderName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${folder.tracks.size} tracks • ${FileClassifier.formatBytes(folder.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onAddFolderToPlaylist(folder) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add folder to playlist")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        folder.folderPath,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onPlayFolder(folder, false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play Folder", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onPlayFolder(folder, true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Shuffle", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    playlists: List<MediaPlaylist>,
    onCreate: () -> Unit,
    onOpen: (MediaPlaylist) -> Unit,
    onPlay: (MediaPlaylist, Boolean) -> Unit,
    onDelete: (MediaPlaylist) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create New Playlist")
            }
        }
        if (playlists.isEmpty()) {
            EmptyLibraryPlaceholder("No playlists yet", "Create a playlist to group favorite songs, albums, or workout mixes.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(playlists, key = { it.id }) { pl ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpen(pl) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(26.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.entries.size} track(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onPlay(pl, false) }, enabled = pl.entries.isNotEmpty()) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist")
                            }
                            IconButton(onClick = { onPlay(pl, true) }, enabled = pl.entries.isNotEmpty()) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist")
                            }
                            IconButton(onClick = { onDelete(pl) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlist: MediaPlaylist,
    onPlay: (Int, Boolean) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onDeletePlaylist: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onPlay(0, false) },
                enabled = playlist.entries.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play")
            }
            OutlinedButton(
                onClick = { onPlay(0, true) },
                enabled = playlist.entries.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Shuffle")
            }
            IconButton(onClick = onDeletePlaylist) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (playlist.entries.isEmpty()) {
            EmptyLibraryPlaceholder("Playlist is empty", "Tap the + playlist icon on any track or folder to add songs.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(playlist.entries, key = { idx, e -> "${e.id}_$idx" }) { idx, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(idx, false) }
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline, modifier = Modifier.width(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name.substringBeforeLast('.'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(FileClassifier.formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onMove(idx, idx - 1) }, enabled = idx > 0) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onMove(idx, idx + 1) }, enabled = idx < playlist.entries.lastIndex) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onRemove(entry.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove from playlist", modifier = Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun FavoritesTabContent(
    favorites: List<MusicTrackItem>,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlay: (Int, Boolean) -> Unit,
    onToggleFavorite: (FileNode) -> Unit,
    onAddToPlaylist: (FileNode) -> Unit,
    onEditTags: (FileNode) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (favorites.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { onPlay(0, false) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Liked")
                }
                OutlinedButton(onClick = { onPlay(0, true) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle")
                }
            }
        }
        if (favorites.isEmpty()) {
            EmptyLibraryPlaceholder("No liked songs yet", "Tap the heart icon on any track or in Now Playing to save it here.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(favorites, key = { _, item -> item.node.id }) { idx, item ->
                    TrackRowItem(
                        item = item,
                        isFavorite = true,
                        mono = mono,
                        onPlay = { onPlay(idx, false) },
                        onToggleFavorite = { onToggleFavorite(item.node) },
                        onAddToPlaylist = { onAddToPlaylist(item.node) },
                        onEditTags = { onEditTags(item.node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(title: String, subtitle: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("playlist_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("playlist_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    title: String,
    playlists: List<MediaPlaylist>,
    onSelectPlaylist: (MediaPlaylist) -> Unit,
    onCreateNew: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Create new playlist") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onCreateNew(newName.trim()) },
                    enabled = newName.isNotBlank()
                ) { Text("Add") }
            }
            if (playlists.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(modifier = Modifier.fillMaxWidth().height((playlists.size * 56).coerceAtMost(240).dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectPlaylist(pl) }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(pl.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text("${pl.entries.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
