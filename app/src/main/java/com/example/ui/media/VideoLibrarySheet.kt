package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.VideoLibraryItem
import com.example.data.media.MediaPlaylist
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import com.example.ui.theme.contrastingInk
import java.io.File
import java.util.Locale

private enum class VideoSortMode(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    SIZE("Size"),
    DURATION("Length")
}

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
    onDeletePlaylist: (String) -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val videoAccent = ext.videoControlsAccent
    val onVideoAccent = contrastingInk(videoAccent)
    val cardShape = RoundedCornerShape(style.cornerRadius)
    val thumbShape = RoundedCornerShape((style.cornerRadius * 0.78f).coerceAtLeast(8.dp))
    val chromeColor = MaterialTheme.colorScheme.surface.copy(alpha = style.chromeAlpha)
    val cardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.96f) else 1f
    )
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = videoAccent.copy(alpha = 0.22f),
        selectedLabelColor = videoAccent,
        selectedLeadingIconColor = videoAccent,
        selectedTrailingIconColor = videoAccent
    )

    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) } // 0 = All Videos, 1 = Folders, 2 = Playlists
    var sortMode by remember { mutableStateOf(VideoSortMode.RECENT) }
    var sortAscending by remember { mutableStateOf(false) }
    var pendingPlaylistTarget by remember { mutableStateOf<FileNode?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val folders = remember(videos) {
        videos.map { it.folderName }.distinct().sorted()
    }
    val filtered = remember(videos, query, selectedFolder, sortMode, sortAscending) {
        val base = videos.filter { item ->
            val matchFolder = selectedFolder == null || item.folderName == selectedFolder
            val matchQuery = query.isBlank() ||
                item.node.name.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
            matchFolder && matchQuery
        }
        val sorted = when (sortMode) {
            VideoSortMode.RECENT -> base.sortedBy { it.node.lastModifiedMillis }
            VideoSortMode.NAME -> base.sortedBy { it.node.name.lowercase(Locale.ROOT) }
            VideoSortMode.SIZE -> base.sortedBy { it.node.sizeBytes }
            VideoSortMode.DURATION -> base.sortedBy { it.durationMillis }
        }
        if (sortAscending) sorted else sorted.reversed()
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
            // Top Header
            Surface(
                color = chromeColor,
                tonalElevation = if (style.isGlassEnabled) 0.dp else 2.dp,
                border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("video_lib_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                    Surface(
                        color = videoAccent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = videoAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Video Library",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${videos.size} video(s) • ${folders.size} folder(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("video_lib_refresh_btn")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan storage for videos", tint = videoAccent)
                    }
                }
            }

            // Tabs, Sort Chips & Search
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.40f, 0.90f) else 0.92f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = tab == 0,
                            onClick = { tab = 0; selectedFolder = null },
                            label = { Text("All (${videos.size})") },
                            colors = chipColors
                        )
                        FilterChip(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            label = { Text("Folders (${folders.size})") },
                            colors = chipColors
                        )
                        FilterChip(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            label = { Text("Playlists (${videoPlaylists.size})") },
                            colors = chipColors
                        )
                    }

                    if (tab != 2) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = videoAccent) },
                            trailingIcon = if (query.isNotEmpty()) {
                                {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            } else null,
                            placeholder = { Text("Search videos or folders…") },
                            singleLine = true,
                            shape = RoundedCornerShape(style.cornerRadius),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = videoAccent,
                                cursorColor = videoAccent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VideoSortMode.entries.forEach { mode ->
                                val selected = sortMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (selected) sortAscending = !sortAscending
                                        else {
                                            sortMode = mode
                                            sortAscending = mode == VideoSortMode.NAME
                                        }
                                    },
                                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = if (selected) {
                                        {
                                            Icon(
                                                if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    } else null,
                                    colors = chipColors
                                )
                            }
                        }
                    }

                    if (tab == 1 && folders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedFolder == null,
                                onClick = { selectedFolder = null },
                                label = { Text("All Folders") },
                                colors = chipColors
                            )
                            folders.forEach { folder ->
                                FilterChip(
                                    selected = selectedFolder == folder,
                                    onClick = { selectedFolder = folder },
                                    label = { Text(folder) },
                                    colors = chipColors
                                )
                            }
                        }
                    }

                    if (tab != 2 && filtered.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onPlayVideos(filtered.map { it.node }, 0) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = videoAccent,
                                    contentColor = onVideoAccent
                                ),
                                shape = RoundedCornerShape((style.cornerRadius * 0.85f).coerceAtLeast(8.dp)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play All", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shuffled = filtered.map { it.node }.shuffled()
                                    if (shuffled.isNotEmpty()) onPlayVideos(shuffled, 0)
                                },
                                border = BorderStroke(1.dp, videoAccent.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = videoAccent),
                                shape = RoundedCornerShape((style.cornerRadius * 0.85f).coerceAtLeast(8.dp)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Shuffle", maxLines = 1)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            if (isLoading && videos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = videoAccent)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Scanning storage for videos…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (tab == 2) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Button(
                            onClick = { showCreatePlaylistDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = videoAccent,
                                contentColor = onVideoAccent
                            ),
                            shape = cardShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Video Playlist")
                        }
                    }
                    if (videoPlaylists.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "No video playlists yet — tap + on any video to save one.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(videoPlaylists, key = { _, pl -> pl.id }) { _, pl ->
                                val nodes = pl.entries.map { it.toFileNode() }
                                Surface(
                                    color = cardColor,
                                    shape = cardShape,
                                    border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(cardShape)
                                        .clickable(enabled = nodes.isNotEmpty()) {
                                            onPlayVideoPlaylist(nodes, 0)
                                        }
                                ) {
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val isCompactPlaylist = maxWidth < 360.dp
                                        var showPlaylistMenu by remember { mutableStateOf(false) }
                                        Row(
                                            modifier = Modifier.padding(
                                                start = if (isCompactPlaylist) 10.dp else 12.dp,
                                                end = 4.dp,
                                                top = 10.dp,
                                                bottom = 10.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = videoAccent.copy(alpha = 0.18f),
                                                shape = thumbShape,
                                                modifier = Modifier.size(if (isCompactPlaylist) 38.dp else 44.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                        contentDescription = null,
                                                        tint = videoAccent,
                                                        modifier = Modifier.size(if (isCompactPlaylist) 22.dp else 26.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(if (isCompactPlaylist) 10.dp else 12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${pl.entries.size} video(s)",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { if (nodes.isNotEmpty()) onPlayVideoPlaylist(nodes, 0) },
                                                enabled = nodes.isNotEmpty()
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = videoAccent)
                                            }
                                            if (isCompactPlaylist) {
                                                Box {
                                                    IconButton(onClick = { showPlaylistMenu = true }) {
                                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                                                    }
                                                    DropdownMenu(expanded = showPlaylistMenu, onDismissRequest = { showPlaylistMenu = false }) {
                                                        DropdownMenuItem(
                                                            text = { Text("Shuffle") },
                                                            leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = videoAccent) },
                                                            enabled = nodes.isNotEmpty(),
                                                            onClick = {
                                                                showPlaylistMenu = false
                                                                if (nodes.isNotEmpty()) onPlayVideoPlaylist(nodes.shuffled(), 0)
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Delete") },
                                                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                                            onClick = {
                                                                showPlaylistMenu = false
                                                                onDeletePlaylist(pl.id)
                                                            }
                                                        )
                                                    }
                                                }
                                            } else {
                                                IconButton(
                                                    onClick = { if (nodes.isNotEmpty()) onPlayVideoPlaylist(nodes.shuffled(), 0) },
                                                    enabled = nodes.isNotEmpty()
                                                ) {
                                                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist", tint = videoAccent)
                                                }
                                                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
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
                val context = LocalContext.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(filtered, key = { idx, item -> "${idx}_${item.node.id}" }) { idx, item ->
                        val isFav = item.node.id in favoriteIds
                        val modelData: Any = when {
                            item.node.backend == BackendType.SAF && item.node.uri != null -> item.node.uri
                            else -> File(item.node.path)
                        }
                        val thumbRequest = remember(item.node.id, item.node.lastModifiedMillis) {
                            ImageRequest.Builder(context)
                                .data(modelData)
                                .size(192, 108)
                                .allowRgb565(true)
                                .videoFrameMillis(1500L)
                                .crossfade(false)
                                .build()
                        }
                        val qualityBadge = when {
                            item.height >= 2160 || item.width >= 3840 -> "4K"
                            item.height >= 1080 -> "1080p"
                            item.height >= 720 -> "720p"
                            item.height > 0 -> "SD"
                            else -> null
                        }

                        Surface(
                            color = cardColor,
                            shape = cardShape,
                            border = if (style.isGlassEnabled) BorderStroke(1.dp, style.glassBorderColor) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .clickable { onPlayVideos(playQueue, idx) }
                        ) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val isCompactRow = maxWidth < 370.dp
                                var showVideoMenu by remember { mutableStateOf(false) }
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
                                    // 16:9 Real Video Thumbnail with Duration Badge
                                    Box(
                                        modifier = Modifier
                                            .width(if (isCompactRow) 76.dp else 96.dp)
                                            .height(if (isCompactRow) 44.dp else 54.dp)
                                            .clip(thumbShape)
                                            .background(ext.videoColor.copy(alpha = 0.16f))
                                            .border(1.dp, videoAccent.copy(alpha = 0.25f), thumbShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = videoAccent.copy(alpha = 0.65f),
                                            modifier = Modifier.size(if (isCompactRow) 20.dp else 24.dp)
                                        )
                                        AsyncImage(
                                            model = thumbRequest,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.50f),
                                            shape = CircleShape,
                                            modifier = Modifier.size(if (isCompactRow) 20.dp else 24.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(if (isCompactRow) 14.dp else 16.dp)
                                                )
                                            }
                                        }
                                        if (item.durationMillis > 0L) {
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.72f),
                                                shape = RoundedCornerShape(4.dp),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(2.dp)
                                            ) {
                                                Text(
                                                    FileClassifier.formatDuration(item.durationMillis),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(if (isCompactRow) 8.dp else 10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.node.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (qualityBadge != null) {
                                                Surface(
                                                    color = ext.badgeAccent.copy(alpha = 0.16f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        qualityBadge,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                                        color = ext.badgeAccent,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                buildString {
                                                    append(item.folderName)
                                                    append(" • ${FileClassifier.formatBytes(item.node.sizeBytes)}")
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (isCompactRow) {
                                        Box {
                                            IconButton(onClick = { showVideoMenu = true }) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "Video options")
                                            }
                                            DropdownMenu(expanded = showVideoMenu, onDismissRequest = { showVideoMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(if (isFav) "Remove Favorite" else "Add to Favorites") },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                            contentDescription = null,
                                                            tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                                        )
                                                    },
                                                    onClick = {
                                                        showVideoMenu = false
                                                        onToggleFavorite(item.node)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Add to Playlist") },
                                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = videoAccent) },
                                                    onClick = {
                                                        showVideoMenu = false
                                                        pendingPlaylistTarget = item.node
                                                    }
                                                )
                                            }
                                        }
                                    } else {
                                        IconButton(onClick = { onToggleFavorite(item.node) }) {
                                            Icon(
                                                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Favorite video",
                                                tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { pendingPlaylistTarget = item.node }) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = "Add to playlist",
                                                tint = videoAccent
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
    }

    if (showCreatePlaylistDialog) {
        PlaylistNameDialog(
            title = "New Video Playlist",
            initialName = "",
            confirmLabel = "Create",
            onConfirm = { name ->
                onCreateVideoPlaylist(name, emptyList())
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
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
