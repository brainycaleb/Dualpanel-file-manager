package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.audio.AudioDspManager
import com.example.data.media.AudioFolderGroup
import com.example.data.media.MediaPlaylist
import com.example.data.media.MusicSortBy
import com.example.data.media.MusicTrackItem
import com.example.data.media.NowPlayingSnapshot
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import com.example.ui.theme.contrastingInk
import java.io.File
import java.util.Locale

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
    onPlayNext: (List<FileNode>, String) -> Unit = { _, _ -> },
    onAddToQueue: (List<FileNode>, String) -> Unit = { _, _ -> },
    onOpenRemoteConnections: () -> Unit = {},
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

    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val chromeColor = MaterialTheme.colorScheme.surface.copy(alpha = style.chromeAlpha)
    val searchBgColor = MaterialTheme.colorScheme.surfaceVariant.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.42f, 0.90f) else 1f
    )
    val activeTrackId = nowPlaying?.items?.getOrNull(nowPlaying.currentIndex)?.id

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

    val albums = remember(filtered) {
        filtered.groupBy { item ->
            item.tags.album.trim().ifBlank {
                File(item.node.path).parentFile?.name?.ifBlank { "Unknown Album" } ?: "Unknown Album"
            }
        }.map { (albumName, list) ->
            val primaryArtist = list.map { it.tags.artist.trim() }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }?.key
                .orEmpty()
            val primaryYear = list.mapNotNull { it.tags.year.trim().takeIf(String::isNotBlank) }.firstOrNull().orEmpty()
            AudioAlbumGroup(
                albumName = albumName,
                artist = primaryArtist,
                year = primaryYear,
                tracks = list.sortedBy { it.tags.title.ifBlank { it.node.name }.lowercase() },
                totalDurationMs = list.sumOf { it.tags.durationMs },
                totalBytes = list.sumOf { it.node.sizeBytes }
            )
        }.sortedBy { it.albumName.lowercase() }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ThemedWallpaperBackdrop(style = style)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Surface(
                color = chromeColor,
                tonalElevation = if (style.isGlassEnabled) 0.dp else 2.dp,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                    Surface(
                        color = musicAccent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = musicAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            openPlaylist?.name ?: "Music Player",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export M3U8 playlist", tint = musicAccent)
                        }
                        IconButton(onClick = { renamingPlaylist = openPlaylist }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist")
                        }
                    } else {
                        IconButton(onClick = { showCreatePlaylistDialog = true }, modifier = Modifier.testTag("create_playlist_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Create playlist", tint = musicAccent)
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan library", tint = musicAccent)
                        }
                    }
                }
            }

            if (openPlaylist == null) {
                val activeDsp by AudioDspManager.activePreset.collectAsStateWithLifecycle()
                val dspEnabled by AudioDspManager.dspEnabled.collectAsStateWithLifecycle()

                // Immersive Soundstage & DSP Add-on Hero Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    musicAccent.copy(alpha = if (ext.isDark) 0.22f else 0.14f),
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
                                )
                            )
                        )
                        .clickable {
                            if (nowPlaying != null && nowPlaying.items.isNotEmpty()) {
                                onOpenNowPlaying()
                            } else if (filtered.isNotEmpty()) {
                                onPlayTrack(filtered.map { it.node }, 0, true, "All Tracks")
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = musicAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (nowPlaying?.isPlaying == true) "FEELING THE VIBE" else "SOUNDSTAGE DSP STUDIO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = musicAccent,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = nowPlaying?.title ?: if (filtered.isNotEmpty()) "Shuffle ${filtered.size} Tracks" else "Your Immersive Audio Deck",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (dspEnabled) "${activeDsp.name} • Active in Music & Video" else "DSP Bypassed • Tap switch to engage",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (filtered.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = musicAccent
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (nowPlaying != null && nowPlaying.items.isNotEmpty()) {
                                                onTogglePlayPause()
                                            } else {
                                                onPlayTrack(filtered.map { it.node }, 0, true, "All Tracks")
                                            }
                                        },
                                        modifier = Modifier.testTag("music_hero_play_btn")
                                    ) {
                                        Icon(
                                            when {
                                                nowPlaying?.isPlaying == true -> Icons.Rounded.Pause
                                                nowPlaying != null -> Icons.Rounded.PlayArrow
                                                else -> Icons.Rounded.Shuffle
                                            },
                                            contentDescription = "Play or shuffle library",
                                            tint = onMusicAccent
                                        )
                                    }
                                }
                            }
                        }

                        DancingWaveformVisualizer(
                            isPlaying = nowPlaying?.isPlaying == true,
                            accentColor = musicAccent,
                            barCount = 26,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        )

                        // Quick DSP Add-on Toggle Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = dspEnabled,
                                onClick = { AudioDspManager.toggleDsp(!dspEnabled) },
                                label = { Text(if (dspEnabled) "DSP ON" else "DSP OFF", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = musicAccent.copy(alpha = 0.24f),
                                    selectedLabelColor = musicAccent
                                )
                            )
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
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = musicAccent.copy(alpha = 0.20f),
                                        selectedLabelColor = musicAccent
                                    )
                                )
                            }
                        }
                    }
                }

                SecondaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 8.dp,
                    containerColor = chromeColor,
                    contentColor = musicAccent,
                    indicator = {
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(selectedTab),
                            color = musicAccent
                        )
                    }
                ) {
                    listOf("Tracks", "Albums", "Folders", "Playlists", "Videos", "Liked", "Services").forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            selectedContentColor = musicAccent,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            text = { Text(label, maxLines = 1, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) }
                        )
                    }
                }

                // Search bar (tracks / albums / folders / favorites)
                if (selectedTab != 3 && selectedTab != 4 && selectedTab != 6) {
                    Surface(
                        color = searchBgColor,
                        shape = RoundedCornerShape(style.cornerRadius),
                        border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = musicAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (search.isEmpty()) {
                                    Text(
                                        "Search title, artist, genre, mood, BPM…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = search,
                                    onValueChange = { search = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(musicAccent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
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
                        isAudioPlaylist = openPlaylist.kind != com.example.data.media.MediaPlaylistKind.VIDEO,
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
                        onPlayNextAll = {
                            val nodes = openPlaylist.entries.map { it.toFileNode() }
                            if (nodes.isNotEmpty()) onPlayNext(nodes, openPlaylist.name)
                        },
                        onAddAllToQueue = {
                            val nodes = openPlaylist.entries.map { it.toFileNode() }
                            if (nodes.isNotEmpty()) onAddToQueue(nodes, openPlaylist.name)
                        },
                        onPlayNextOne = { entry ->
                            onPlayNext(listOf(entry.toFileNode()), openPlaylist.name)
                        },
                        onAddOneToQueue = { entry ->
                            onAddToQueue(listOf(entry.toFileNode()), openPlaylist.name)
                        },
                        onMove = { from, to -> onMoveInPlaylist(openPlaylist.id, from, to) },
                        onRemove = { entryId -> onRemoveFromPlaylist(openPlaylist.id, entryId) },
                        onDeletePlaylist = {
                            onDeletePlaylist(openPlaylist.id)
                            openPlaylistId = null
                        }
                    )

                    isLoading -> CircularProgressIndicator(color = musicAccent, modifier = Modifier.align(Alignment.Center))

                    selectedTab == 0 -> TracksTabContent(
                        tracks = filtered,
                        favoriteIds = favoriteIds,
                        activeTrackId = activeTrackId,
                        sortBy = sortBy,
                        ascending = ascending,
                        offlineOnly = offlineOnly,
                        mono = mono,
                        onChangeSort = onChangeSort,
                        onToggleOfflineOnly = onToggleOfflineOnly,
                        onPlayTrack = { nodes, idx, shuffle -> onPlayTrack(nodes, idx, shuffle, "All Tracks") },
                        onPlayNext = { node -> onPlayNext(listOf(node), "All Tracks") },
                        onAddToQueue = { node -> onAddToQueue(listOf(node), "All Tracks") },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = { addToPlaylistNodes = listOf(it) },
                        onEditTags = onEditTags
                    )

                    selectedTab == 1 -> AlbumsTabContent(
                        albums = albums,
                        mono = mono,
                        onPlayAlbum = { album, shuffle ->
                            onPlayTrack(album.tracks.map { it.node }, 0, shuffle, album.albumName)
                        },
                        onPlayNextAlbum = { album ->
                            onPlayNext(album.tracks.map { it.node }, album.albumName)
                        },
                        onAddAlbumToQueue = { album ->
                            onAddToQueue(album.tracks.map { it.node }, album.albumName)
                        },
                        onAddAlbumToPlaylist = { album ->
                            addToPlaylistNodes = album.tracks.map { it.node }
                        }
                    )

                    selectedTab == 2 -> FoldersTabContent(
                        folders = folders,
                        mono = mono,
                        onPlayFolder = { folder, shuffle ->
                            onPlayTrack(folder.tracks.map { it.node }, 0, shuffle, folder.folderName)
                        },
                        onPlayNextFolder = { folder ->
                            onPlayNext(folder.tracks.map { it.node }, folder.folderName)
                        },
                        onAddFolderToQueue = { folder ->
                            onAddToQueue(folder.tracks.map { it.node }, folder.folderName)
                        },
                        onAddFolderToPlaylist = { folder ->
                            addToPlaylistNodes = folder.tracks.map { it.node }
                        }
                    )

                    selectedTab == 3 -> PlaylistsTabContent(
                        playlists = playlists,
                        isAudioPlaylists = true,
                        onCreate = { showCreatePlaylistDialog = true },
                        onOpen = { openPlaylistId = it.id },
                        onPlay = { pl, shuffle ->
                            val nodes = pl.entries.map { it.toFileNode() }
                            if (nodes.isNotEmpty()) onPlayTrack(nodes, 0, shuffle, pl.name)
                        },
                        onPlayNext = { pl ->
                            val nodes = pl.entries.map { it.toFileNode() }
                            if (nodes.isNotEmpty()) onPlayNext(nodes, pl.name)
                        },
                        onAddToQueue = { pl ->
                            val nodes = pl.entries.map { it.toFileNode() }
                            if (nodes.isNotEmpty()) onAddToQueue(nodes, pl.name)
                        },
                        onDelete = { onDeletePlaylist(it.id) }
                    )

                    selectedTab == 4 -> PlaylistsTabContent(
                        playlists = videoPlaylists,
                        isAudioPlaylists = false,
                        onCreate = { showCreatePlaylistDialog = true },
                        onOpen = { openPlaylistId = it.id },
                        onPlay = { pl, shuffle ->
                            val nodes = pl.entries.map { it.toFileNode() }
                            val ordered = if (shuffle) nodes.shuffled() else nodes
                            if (ordered.isNotEmpty()) onPlayVideoPlaylist(ordered, 0)
                        },
                        onPlayNext = {},
                        onAddToQueue = {},
                        onDelete = { onDeletePlaylist(it.id) }
                    )

                    selectedTab == 5 -> FavoritesTabContent(
                        favorites = favorites,
                        activeTrackId = activeTrackId,
                        mono = mono,
                        onPlay = { idx, shuffle ->
                            onPlayTrack(favorites.map { it.node }, idx, shuffle, "Favorites")
                        },
                        onPlayNext = { node -> onPlayNext(listOf(node), "Favorites") },
                        onAddToQueue = { node -> onAddToQueue(listOf(node), "Favorites") },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = { addToPlaylistNodes = listOf(it) },
                        onEditTags = onEditTags
                    )

                    selectedTab == 6 -> MusicServicesTabContent(
                        onPlayTracks = onPlayTrack,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onOpenRemoteConnections = onOpenRemoteConnections
                    )
                }
            }

            // Persistent Live Mini Now Playing Bar (Controls background service directly!)
            if (nowPlaying != null && nowPlaying.items.isNotEmpty()) {
                val safeDur = nowPlaying.durationMs.coerceAtLeast(1L)
                val progress = (nowPlaying.positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                Surface(
                    color = chromeColor,
                    tonalElevation = if (style.isGlassEnabled) 0.dp else 6.dp,
                    border = BorderStroke(1.dp, if (style.isGlassEnabled) style.glassBorderColor else musicAccent.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenNowPlaying)
                        .testTag("mini_now_playing_bar")
                ) {
                    Column {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = ext.progressAccent,
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isUltraNarrow = maxWidth < 350.dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (isUltraNarrow) 8.dp else 12.dp,
                                        end = 2.dp,
                                        top = 6.dp,
                                        bottom = 6.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = musicAccent.copy(alpha = 0.18f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(if (isUltraNarrow) 32.dp else 38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.AudioFile,
                                            contentDescription = null,
                                            tint = musicAccent,
                                            modifier = Modifier.size(if (isUltraNarrow) 17.dp else 19.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(if (isUltraNarrow) 8.dp else 10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = nowPlaying.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(nowPlaying.subtitle.ifBlank { nowPlaying.playlistLabel.ifBlank { "Now Playing" } })
                                            if (nowPlaying.durationMs > 0L) {
                                                append(" • ${FileClassifier.formatDuration(nowPlaying.positionMs)} / ${FileClassifier.formatDuration(nowPlaying.durationMs)}")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!isUltraNarrow) {
                                    IconButton(onClick = onSkipPrevious) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(20.dp))
                                    }
                                }
                                Surface(
                                    color = musicAccent,
                                    shape = CircleShape,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                ) {
                                    IconButton(onClick = onTogglePlayPause) {
                                        Icon(
                                            if (nowPlaying.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (nowPlaying.isPlaying) "Pause" else "Play",
                                            tint = onMusicAccent
                                        )
                                    }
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
        }
    }

    if (showCreatePlaylistDialog) {
        val creatingVideo = selectedTab == 4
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
    activeTrackId: String?,
    sortBy: MusicSortBy,
    ascending: Boolean,
    offlineOnly: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onChangeSort: (MusicSortBy, Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onPlayTrack: (List<FileNode>, Int, Boolean) -> Unit,
    onPlayNext: (FileNode) -> Unit,
    onAddToQueue: (FileNode) -> Unit,
    onToggleFavorite: (FileNode) -> Unit,
    onAddToPlaylist: (FileNode) -> Unit,
    onEditTags: (FileNode) -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = musicAccent.copy(alpha = 0.22f),
        selectedLabelColor = musicAccent,
        selectedLeadingIconColor = musicAccent,
        selectedTrailingIconColor = musicAccent
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Sort Chips + Offline filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = offlineOnly,
                onClick = { onToggleOfflineOnly(!offlineOnly) },
                label = { Text("Offline", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(14.dp)) },
                colors = chipColors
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
                    } else null,
                    colors = chipColors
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
                    colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                    shape = RoundedCornerShape((style.cornerRadius * 0.85f).coerceAtLeast(8.dp)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play All", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onPlayTrack(tracks.map { it.node }, 0, true) },
                    border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                    shape = RoundedCornerShape((style.cornerRadius * 0.85f).coerceAtLeast(8.dp)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle", maxLines = 1)
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

        if (tracks.isEmpty()) {
            EmptyLibraryPlaceholder("No audio tracks found", "Import audio or place files in Music / Media folders.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(tracks, key = { _, item -> item.node.id }) { idx, item ->
                    TrackRowItem(
                        item = item,
                        isFavorite = item.node.id in favoriteIds,
                        isPlayingCurrent = activeTrackId == item.node.id,
                        mono = mono,
                        onPlay = { onPlayTrack(tracks.map { it.node }, idx, false) },
                        onPlayNext = { onPlayNext(item.node) },
                        onAddToQueue = { onAddToQueue(item.node) },
                        onToggleFavorite = { onToggleFavorite(item.node) },
                        onAddToPlaylist = { onAddToPlaylist(item.node) },
                        onEditTags = { onEditTags(item.node) }
                    )
                }
            }
        }
    }
}

private data class AudioAlbumGroup(
    val albumName: String,
    val artist: String,
    val year: String,
    val tracks: List<MusicTrackItem>,
    val totalDurationMs: Long,
    val totalBytes: Long
)

@Composable
private fun TrackRowItem(
    item: MusicTrackItem,
    isFavorite: Boolean,
    isPlayingCurrent: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditTags: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val cardShape = RoundedCornerShape(style.cornerRadius)
    val baseColor = when {
        isPlayingCurrent -> musicAccent.copy(alpha = if (style.isGlassEnabled) 0.22f else 0.14f)
        style.isGlassEnabled -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = style.surfaceAlpha.coerceIn(0.45f, 0.96f))
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = when {
        isPlayingCurrent -> BorderStroke(1.2.dp, musicAccent.copy(alpha = 0.72f))
        style.isGlassEnabled -> BorderStroke(1.dp, style.glassBorderColor)
        else -> null
    }

    val t = item.tags
    val formatExt = item.node.extension.uppercase(Locale.ROOT).takeIf { it.isNotBlank() }

    Surface(
        color = baseColor,
        shape = cardShape,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onPlay)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactRow = maxWidth < 370.dp
            var showRowMenu by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isCompactRow) 8.dp else 10.dp,
                        end = 2.dp,
                        top = 8.dp,
                        bottom = 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isPlayingCurrent) musicAccent else musicAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape((style.cornerRadius * 0.75f).coerceAtLeast(8.dp)),
                    modifier = Modifier.size(if (isCompactRow) 36.dp else 42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlayingCurrent) Icons.Rounded.PlayArrow else Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = if (isPlayingCurrent) contrastingInk(musicAccent) else musicAccent,
                            modifier = Modifier.size(if (isCompactRow) 19.dp else 22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(if (isCompactRow) 8.dp else 10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        t.title.ifBlank { item.node.name.substringBeforeLast('.') },
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isPlayingCurrent) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (isPlayingCurrent) musicAccent else MaterialTheme.colorScheme.onSurface,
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
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (formatExt != null || t.durationMs > 0L || t.bpm > 0) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (formatExt != null) {
                                Surface(
                                    color = ext.audioColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        formatExt,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                        color = ext.audioColor,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (t.durationMs > 0L) {
                                Text(
                                    FileClassifier.formatDuration(t.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (t.bpm > 0) {
                                Surface(
                                    color = ext.badgeAccent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        "${t.bpm} BPM",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = ext.badgeAccent,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (t.isOfflineSaved) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = "Offline ready", tint = musicAccent, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Toggle favorite",
                        tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box {
                    IconButton(onClick = { showRowMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Track actions", modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = showRowMenu, onDismissRequest = { showRowMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Play Now") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = musicAccent) },
                            onClick = {
                                showRowMenu = false
                                onPlay()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Play Next") },
                            leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, tint = musicAccent) },
                            onClick = {
                                showRowMenu = false
                                onPlayNext()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to Queue") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = musicAccent) },
                            onClick = {
                                showRowMenu = false
                                onAddToQueue()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to Playlist") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = musicAccent) },
                            onClick = {
                                showRowMenu = false
                                onAddToPlaylist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Tags") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                showRowMenu = false
                                onEditTags()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsTabContent(
    albums: List<AudioAlbumGroup>,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlayAlbum: (AudioAlbumGroup, Boolean) -> Unit,
    onPlayNextAlbum: (AudioAlbumGroup) -> Unit,
    onAddAlbumToQueue: (AudioAlbumGroup) -> Unit,
    onAddAlbumToPlaylist: (AudioAlbumGroup) -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )
    val cardShape = RoundedCornerShape(style.cornerRadius)

    if (albums.isEmpty()) {
        EmptyLibraryPlaceholder("No albums found", "Albums are automatically grouped from track tags and folders.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(albums, key = { "${it.albumName}_${it.artist}" }) { album ->
            Surface(
                color = cardColor,
                shape = cardShape,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = musicAccent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape((style.cornerRadius * 0.78f).coerceAtLeast(8.dp)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = musicAccent, modifier = Modifier.size(26.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                album.albumName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOfNotNull(
                                album.artist.takeIf { it.isNotBlank() },
                                album.year.takeIf { it.isNotBlank() },
                                "${album.tracks.size} track(s)",
                                album.totalDurationMs.takeIf { it > 0L }?.let { FileClassifier.formatDuration(it) }
                                    ?: FileClassifier.formatBytes(album.totalBytes)
                            ).joinToString(" • ")
                            Text(
                                meta,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onAddAlbumToPlaylist(album) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add album to playlist", tint = musicAccent)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { onPlayAlbum(album, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onPlayAlbum(album, true) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Shuffle", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onPlayNextAlbum(album) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.QueuePlayNext, contentDescription = "Play album next", modifier = Modifier.size(17.dp))
                        }
                        OutlinedButton(
                            onClick = { onAddAlbumToQueue(album) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Add album to queue", modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FoldersTabContent(
    folders: List<AudioFolderGroup>,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlayFolder: (AudioFolderGroup, Boolean) -> Unit,
    onPlayNextFolder: (AudioFolderGroup) -> Unit,
    onAddFolderToQueue: (AudioFolderGroup) -> Unit,
    onAddFolderToPlaylist: (AudioFolderGroup) -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )
    val cardShape = RoundedCornerShape(style.cornerRadius)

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
                color = cardColor,
                shape = cardShape,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = ext.folderColor, modifier = Modifier.size(26.dp))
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
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add folder to playlist", tint = musicAccent)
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
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onPlayFolder(folder, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onPlayFolder(folder, true) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Shuffle", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onPlayNextFolder(folder) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.QueuePlayNext, contentDescription = "Play folder next", modifier = Modifier.size(17.dp))
                        }
                        OutlinedButton(
                            onClick = { onAddFolderToQueue(folder) },
                            border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Add folder to queue", modifier = Modifier.size(17.dp))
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
    isAudioPlaylists: Boolean,
    onCreate: () -> Unit,
    onOpen: (MediaPlaylist) -> Unit,
    onPlay: (MediaPlaylist, Boolean) -> Unit,
    onPlayNext: (MediaPlaylist) -> Unit,
    onAddToQueue: (MediaPlaylist) -> Unit,
    onDelete: (MediaPlaylist) -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )
    val cardShape = RoundedCornerShape(style.cornerRadius)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onCreate,
                colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                shape = cardShape,
                modifier = Modifier.fillMaxWidth()
            ) {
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
                    var showMenu by remember { mutableStateOf(false) }
                    Surface(
                        color = cardColor,
                        shape = cardShape,
                        border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .clickable { onOpen(pl) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = musicAccent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape((style.cornerRadius * 0.78f).coerceAtLeast(8.dp)),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, tint = musicAccent, modifier = Modifier.size(26.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.entries.size} item(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onPlay(pl, false) }, enabled = pl.entries.isNotEmpty()) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = musicAccent)
                            }
                            IconButton(onClick = { onPlay(pl, true) }, enabled = pl.entries.isNotEmpty()) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist", tint = musicAccent)
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist actions")
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    if (isAudioPlaylists) {
                                        DropdownMenuItem(
                                            text = { Text("Play Next") },
                                            enabled = pl.entries.isNotEmpty(),
                                            leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, tint = musicAccent) },
                                            onClick = {
                                                showMenu = false
                                                onPlayNext(pl)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to Queue") },
                                            enabled = pl.entries.isNotEmpty(),
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = musicAccent) },
                                            onClick = {
                                                showMenu = false
                                                onAddToQueue(pl)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Delete Playlist", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showMenu = false
                                            onDelete(pl)
                                        }
                                    )
                                }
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
    isAudioPlaylist: Boolean,
    onPlay: (Int, Boolean) -> Unit,
    onPlayNextAll: () -> Unit,
    onAddAllToQueue: () -> Unit,
    onPlayNextOne: (com.example.data.media.PlaylistEntry) -> Unit,
    onAddOneToQueue: (com.example.data.media.PlaylistEntry) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (String) -> Unit,
    onDeletePlaylist: () -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onPlay(0, false) },
                enabled = playlist.entries.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", maxLines = 1)
            }
            OutlinedButton(
                onClick = { onPlay(0, true) },
                enabled = playlist.entries.isNotEmpty(),
                border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Shuffle", maxLines = 1)
            }
            if (isAudioPlaylist) {
                IconButton(onClick = onPlayNextAll, enabled = playlist.entries.isNotEmpty()) {
                    Icon(Icons.Rounded.QueuePlayNext, contentDescription = "Play playlist next", tint = musicAccent)
                }
                IconButton(onClick = onAddAllToQueue, enabled = playlist.entries.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Add playlist to queue", tint = musicAccent)
                }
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
                    var showEntryMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(idx, false) }
                            .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = musicAccent, modifier = Modifier.width(24.dp))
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
                        Box {
                            IconButton(onClick = { showEntryMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Song actions", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showEntryMenu, onDismissRequest = { showEntryMenu = false }) {
                                if (isAudioPlaylist) {
                                    DropdownMenuItem(
                                        text = { Text("Play Next") },
                                        leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, tint = musicAccent) },
                                        onClick = {
                                            showEntryMenu = false
                                            onPlayNextOne(entry)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add to Queue") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = musicAccent) },
                                        onClick = {
                                            showEntryMenu = false
                                            onAddOneToQueue(entry)
                                        }
                                    )
                                }
                                if (idx > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move to Top") },
                                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null) },
                                        onClick = {
                                            showEntryMenu = false
                                            onMove(idx, 0)
                                        }
                                    )
                                }
                                if (idx < playlist.entries.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move to Bottom") },
                                        leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null) },
                                        onClick = {
                                            showEntryMenu = false
                                            onMove(idx, playlist.entries.lastIndex)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showEntryMenu = false
                                        onRemove(entry.id)
                                    }
                                )
                            }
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
    activeTrackId: String?,
    mono: androidx.compose.ui.text.font.FontFamily,
    onPlay: (Int, Boolean) -> Unit,
    onPlayNext: (FileNode) -> Unit,
    onAddToQueue: (FileNode) -> Unit,
    onToggleFavorite: (FileNode) -> Unit,
    onAddToPlaylist: (FileNode) -> Unit,
    onEditTags: (FileNode) -> Unit
) {
    val ext = LocalPaneVaultColors.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)

    Column(modifier = Modifier.fillMaxSize()) {
        if (favorites.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlay(0, false) },
                    colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Liked")
                }
                OutlinedButton(
                    onClick = { onPlay(0, true) },
                    border = BorderStroke(1.dp, musicAccent.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = musicAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Shuffle")
                }
            }
        }
        if (favorites.isEmpty()) {
            EmptyLibraryPlaceholder("No liked songs yet", "Tap the heart icon on any track or in Now Playing to save it here.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(favorites, key = { _, item -> item.node.id }) { idx, item ->
                    TrackRowItem(
                        item = item,
                        isFavorite = true,
                        isPlayingCurrent = activeTrackId == item.node.id,
                        mono = mono,
                        onPlay = { onPlay(idx, false) },
                        onPlayNext = { onPlayNext(item.node) },
                        onAddToQueue = { onAddToQueue(item.node) },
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
    val musicAccent = LocalPaneVaultColors.current.musicPlayerAccent
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = musicAccent.copy(alpha = 0.65f), modifier = Modifier.size(44.dp))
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
