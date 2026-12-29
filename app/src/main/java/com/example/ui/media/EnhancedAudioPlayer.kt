package com.example.ui.media

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppPreferences
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.audio.AudioConvertPreset
import com.example.data.audio.AudioDspManager
import com.example.data.audio.AudioStudioEngine
import com.example.data.audio.EqConstants
import com.example.data.audio.TenBandEqAudioProcessor
import com.example.data.media.AudioPlaybackController
import com.example.data.media.MediaPlaylist
import com.example.data.media.RepeatCycle
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.ThemedWallpaperBackdrop
import com.example.ui.theme.contrastingInk
import kotlinx.coroutines.launch
import android.net.Uri
import java.io.File
import java.util.Locale

/**
 * Full-screen Now Playing UI connected to the background [com.example.data.media.PaneVaultAudioService].
 * Minimizing/closing this screen keeps music playing seamlessly in the background with live
 * lockscreen/notification controls and the floating mini-bar.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedAudioPlayerViewer(
    preferences: AppPreferences,
    favoriteIds: Set<String> = emptySet(),
    playlists: List<MediaPlaylist> = emptyList(),
    onSaveEq: (Boolean, String, Float, List<Float>) -> Unit,
    onSaveCrossfade: (Int) -> Unit,
    onToggleOffline: (FileNode, Boolean) -> Unit,
    onToggleFavorite: (FileNode) -> Unit = {},
    onAddNodesToPlaylist: (String, List<FileNode>) -> Unit = { _, _ -> },
    onCreatePlaylist: (String, List<FileNode>) -> Unit = { _, _ -> },
    onEditMetadata: (FileNode) -> Unit,
    onEditLyrics: (FileNode) -> Unit = { onEditMetadata(it) },
    onSaveLyricsFontSize: (Float) -> Unit = {},
    onShare: (FileNode) -> Unit,
    onStopAndClose: () -> Unit,
    onMinimize: () -> Unit
) {
    var showFullscreenLyrics by remember { mutableStateOf(false) }
    BackHandler {
        if (showFullscreenLyrics) showFullscreenLyrics = false else onMinimize()
    }
    val state by AudioPlaybackController.state.collectAsStateWithLifecycle()
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val musicAccent = ext.musicPlayerAccent
    val onMusicAccent = contrastingInk(musicAccent)
    val mono = style.monoFontFamily
    val bgBase = MaterialTheme.colorScheme.background
    val onBg = MaterialTheme.colorScheme.onBackground
    val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    val deckTop = lerp(bgBase, musicAccent, if (ext.isDark) 0.18f else 0.12f)
    val deckMid = lerp(bgBase, MaterialTheme.colorScheme.surfaceContainerHigh, 0.55f)
    val deckBottom = lerp(bgBase, MaterialTheme.colorScheme.surface, 0.85f)
    val deckBgAlpha = if (style.isGlassEnabled) 0.72f else 0.96f
    val cardDeckBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (style.isGlassEnabled) style.surfaceAlpha.coerceIn(0.45f, 0.92f) else 1f
    )
    val chipBg = if (ext.isDark) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.80f)
    val chipBorder = if (style.isGlassEnabled) style.glassBorderColor else null
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = musicAccent.copy(alpha = 0.22f),
        selectedLabelColor = musicAccent
    )

    val current = state.currentTrack ?: run {
        LaunchedEffect(Unit) { onMinimize() }
        return
    }

    var showEqSheet by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }
    var showTrimConvertSheet by remember { mutableStateOf(false) }
    var showCrossfadeRow by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var showLyricsView by remember { mutableStateOf(false) }
    var lyricsFontSizeSp by remember(preferences.lyricsFontSizeSp) {
        mutableFloatStateOf(preferences.lyricsFontSizeSp.coerceIn(12f, 36f))
    }

    fun updateLyricsFontSize(newSize: Float) {
        val clamped = newSize.coerceIn(12f, 36f)
        lyricsFontSizeSp = clamped
        onSaveLyricsFontSize(clamped)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeDsp by AudioDspManager.activePreset.collectAsStateWithLifecycle()
    val dspEnabled by AudioDspManager.dspEnabled.collectAsStateWithLifecycle()
    val advancedDsp by AudioDspManager.advanced.collectAsStateWithLifecycle()

    val parsedLyrics = remember(state.currentTags?.lyrics) {
        parsePlayerLyrics(state.currentTags?.lyrics.orEmpty())
    }
    val activeLyricIndex = remember(parsedLyrics, state.positionMs) {
        var idx = -1
        for (i in parsedLyrics.indices) {
            val t = parsedLyrics[i].timeMs
            if (t != null && t <= state.positionMs + 150L) idx = i
        }
        idx
    }
    val lyricsListState = rememberLazyListState()
    val fullscreenLyricsListState = rememberLazyListState()
    LaunchedEffect(activeLyricIndex, showLyricsView) {
        if (showLyricsView && activeLyricIndex >= 0 && activeLyricIndex < parsedLyrics.size) {
            lyricsListState.animateScrollToItem((activeLyricIndex - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(activeLyricIndex, showFullscreenLyrics) {
        if (showFullscreenLyrics && activeLyricIndex >= 0 && activeLyricIndex < parsedLyrics.size) {
            fullscreenLyricsListState.animateScrollToItem((activeLyricIndex - 2).coerceAtLeast(0))
        }
    }

    LaunchedEffect(activeDsp, dspEnabled, advancedDsp) {
        AudioPlaybackController.updateEq(
            enabled = dspEnabled,
            preampDb = activeDsp.preampDb,
            bandsDb = activeDsp.bandsDb,
            stereoWidth = advancedDsp.stereoWidth,
            tubeHarmonics = advancedDsp.tubeHarmonics
        )
        AudioPlaybackController.applyAdvancedDsp(advancedDsp)
    }
    LaunchedEffect(preferences.crossfadeSeconds) {
        AudioPlaybackController.updateCrossfade(preferences.crossfadeSeconds)
    }

    val displayTitle = remember(state.currentTags?.title, current.name) {
        state.currentTags?.title?.ifBlank { current.name.substringBeforeLast('.') }
            ?: current.name.substringBeforeLast('.')
    }
    val displayArtist = remember(state.currentTags?.artist, state.playlistLabel) {
        state.currentTags?.artist?.ifBlank { state.playlistLabel.ifBlank { "PaneVault Music" } }
            ?: state.playlistLabel.ifBlank { "PaneVault Music" }
    }
    val tagMeta = remember(state.currentTags?.album, state.currentTags?.year, state.currentTags?.bpm, state.currentTags?.discNumber) {
        buildList {
            state.currentTags?.album?.takeIf { it.isNotBlank() }?.let { add(it) }
            state.currentTags?.year?.takeIf { it.isNotBlank() }?.let { add(it) }
            state.currentTags?.bpm?.takeIf { it > 0 }?.let { add("$it BPM") }
            state.currentTags?.discNumber?.takeIf { it.isNotBlank() }?.let { add("Disc $it") }
        }.joinToString(" • ")
    }
    val fmtInfo = remember(state.audioFormatInfo, current.extension, state.currentTags?.sampleRateHz, state.currentTags?.bitrateKbps) {
        state.audioFormatInfo.ifBlank {
            buildList {
                add(current.extension.uppercase(Locale.ROOT).ifBlank { "AUDIO" })
                state.currentTags?.sampleRateHz?.takeIf { it > 0 }?.let { add(String.format(Locale.US, "%.1f kHz", it / 1000f)) }
                state.currentTags?.bitrateKbps?.takeIf { it > 0 }?.let { add("$it kbps") }
            }.joinToString(" • ")
        }
    }
    val isOffline = state.currentTags?.isOfflineSaved == true
    val isFavorite = current.id in favoriteIds
    val safeDur = state.durationMs.coerceAtLeast(1L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBase)
    ) {
        ThemedWallpaperBackdrop(style = style, extraScrimBoost = 0.14f)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            deckTop.copy(alpha = deckBgAlpha),
                            deckMid.copy(alpha = deckBgAlpha),
                            deckBottom.copy(alpha = deckBgAlpha)
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val isNarrowWidth = maxWidth < 360.dp
            val isCompactHeight = maxHeight < 640.dp
            val isVeryShortScreen = maxHeight < 560.dp
            val horizPad = if (isNarrowWidth) 12.dp else 18.dp
            val maxArtEdge = minOf(
                maxWidth * if (showLyricsView) 0.94f else 0.72f,
                maxHeight * if (isCompactHeight) 0.30f else 0.42f
            ).coerceIn(112.dp, 320.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isVeryShortScreen) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = horizPad),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar (Minimize keeps background audio playing; Stop ends session)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (isCompactHeight) 2.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMinimize, modifier = Modifier.testTag("viewer_minimize_btn")) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize to background", tint = onBg, modifier = Modifier.size(28.dp))
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.playlistLabel.ifBlank { "NOW PLAYING" }.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = musicAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.trackIndex + 1} / ${state.queue.size.coerceAtLeast(1)} • Background Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onStopAndClose, modifier = Modifier.testTag("audio_stop_btn")) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop playback", tint = MaterialTheme.colorScheme.error)
                    }
                }

                if (!isVeryShortScreen) {
                    Spacer(modifier = Modifier.weight(0.5f))
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Immersive Spinning Vinyl Turntable OR Interactive Synced Lyrics Deck
                val artRadius = (style.cornerRadius * 1.6f).coerceIn(14.dp, 28.dp)
                val artBitmap = remember(state.embeddedArt) { state.embeddedArt?.asImageBitmap() }
                Box(
                    modifier = Modifier
                        .sizeIn(maxWidth = maxArtEdge, maxHeight = maxArtEdge)
                        .fillMaxWidth(if (showLyricsView) 0.94f else 0.78f)
                        .aspectRatio(if (showLyricsView) 0.95f else 1f)
                        .then(
                            if (showLyricsView) Modifier.clip(RoundedCornerShape(artRadius)).background(cardDeckBg)
                            else Modifier
                        )
                        .clickable { showLyricsView = !showLyricsView },
                    contentAlignment = Alignment.Center
                ) {
                    if (showLyricsView) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "LYRICS",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = musicAccent
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = { updateLyricsFontSize(lyricsFontSizeSp - 2f) },
                                        enabled = lyricsFontSizeSp > 12f,
                                        modifier = Modifier.testTag("lyrics_inline_font_dec_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.TextDecrease,
                                            contentDescription = "Decrease lyrics font size",
                                            tint = if (lyricsFontSizeSp > 12f) onBg else mutedInk.copy(alpha = 0.4f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { updateLyricsFontSize(lyricsFontSizeSp + 2f) },
                                        enabled = lyricsFontSizeSp < 36f,
                                        modifier = Modifier.testTag("lyrics_inline_font_inc_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.TextIncrease,
                                            contentDescription = "Increase lyrics font size",
                                            tint = if (lyricsFontSizeSp < 36f) onBg else mutedInk.copy(alpha = 0.4f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showFullscreenLyrics = true },
                                        modifier = Modifier.testTag("lyrics_fullscreen_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Fullscreen,
                                            contentDescription = "Fullscreen lyrics",
                                            tint = musicAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onEditLyrics(current) },
                                        modifier = Modifier.testTag("lyrics_inline_edit_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Edit and sync lyrics",
                                            tint = musicAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (parsedLyrics.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = mutedInk.copy(alpha = 0.55f), modifier = Modifier.size(38.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("No embedded lyrics yet", style = MaterialTheme.typography.bodyMedium, color = mutedInk)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = { onEditLyrics(current) },
                                        colors = ButtonDefaults.buttonColors(containerColor = musicAccent, contentColor = onMusicAccent)
                                    ) {
                                        Text("Add & Sync Lyrics")
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = lyricsListState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy((lyricsFontSizeSp * 0.45f).dp)
                                ) {
                                    itemsIndexed(parsedLyrics) { idx, line ->
                                        val isCurrent = idx == activeLyricIndex
                                        val lineFontSize = if (isCurrent) (lyricsFontSizeSp + 3f).sp else lyricsFontSizeSp.sp
                                        val lineLineHeight = if (isCurrent) ((lyricsFontSizeSp + 3f) * 1.28f).sp else (lyricsFontSizeSp * 1.32f).sp
                                        Text(
                                            text = line.text.ifBlank { "♪" },
                                            style = (if (isCurrent) {
                                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                            } else {
                                                MaterialTheme.typography.bodyLarge
                                            }).copy(fontSize = lineFontSize, lineHeight = lineLineHeight),
                                            color = if (isCurrent) musicAccent else mutedInk,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(enabled = line.timeMs != null) {
                                                    line.timeMs?.let { AudioPlaybackController.seekTo(it) }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        VinylTurntableDisc(
                            isPlaying = state.isPlaying,
                            artworkBitmap = artBitmap,
                            accentColor = musicAccent,
                            discSize = maxArtEdge
                        )
                        if (state.crossfadeActiveLabel != null) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 12.dp)
                            ) {
                                Text(
                                    text = state.crossfadeActiveLabel.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = musicAccent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Bottom-anchored ergonomic thumb-reach zone
                if (!isVeryShortScreen) {
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Live Audio Spectrum Waveform
                DancingWaveformVisualizer(
                    isPlaying = state.isPlaying,
                    accentColor = musicAccent,
                    barCount = if (isNarrowWidth) 22 else 30,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 10.dp))

                // Track Info + Favorite Heart + Add to Playlist
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = (if (isCompactHeight || isNarrowWidth) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall)
                                .copy(fontWeight = FontWeight.Bold),
                            color = onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayArtist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tagMeta.isNotBlank()) {
                            Text(
                                text = tagMeta,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = ext.badgeAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (fmtInfo.isNotBlank()) {
                            Text(
                                text = "$fmtInfo${if (advancedDsp.replayGainLinear > 1.05f) " • RG ${String.format(Locale.US, "%.1fx", advancedDsp.replayGainLinear)}" else ""}${if (state.gaplessEnabled && preferences.crossfadeSeconds == 0) " • Gapless" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = musicAccent.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { onToggleFavorite(current) }, modifier = Modifier.testTag("audio_fav_btn")) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else onBg
                        )
                    }
                    IconButton(onClick = { showAddToPlaylistSheet = true }, modifier = Modifier.testTag("audio_add_playlist_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist", tint = musicAccent)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Utility Chips (Lyrics, EQ, Crossfade, Sleep, Offline, Edit, Share)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerActionChip(
                        icon = Icons.Rounded.Lyrics,
                        label = if (parsedLyrics.isNotEmpty()) "Lyrics (${parsedLyrics.size})" else "Lyrics",
                        active = showLyricsView,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showLyricsView = !showLyricsView }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.GraphicEq,
                        label = if (dspEnabled) "DSP: ${activeDsp.name.substringBefore(" ")}" else "DSP Off",
                        active = dspEnabled,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showDspSheet = true }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Equalizer,
                        label = if (preferences.eqEnabled) "EQ ${preferences.eqPreset}" else "EQ Off",
                        active = preferences.eqEnabled,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showEqSheet = true }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Waves,
                        label = if (preferences.crossfadeSeconds > 0) "XFade ${preferences.crossfadeSeconds}s" else "XFade",
                        active = preferences.crossfadeSeconds > 0,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showCrossfadeRow = !showCrossfadeRow }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Bedtime,
                        label = state.sleepRemainingLabel ?: "Sleep",
                        active = state.sleepRemainingLabel != null,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showSleepSheet = true }
                    )
                    PlayerActionChip(
                        icon = if (isOffline) Icons.Rounded.CloudDone else Icons.Rounded.DownloadForOffline,
                        label = if (isOffline) "Offline" else "Save",
                        active = isOffline,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { onToggleOffline(current, isOffline) }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Edit,
                        label = "Tags",
                        active = false,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { onEditMetadata(current) }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Waves,
                        label = if (state.gaplessEnabled) "Gapless" else "Gap Off",
                        active = state.gaplessEnabled,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { AudioPlaybackController.setGapless(!state.gaplessEnabled) }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.ContentCut,
                        label = "Trim/Conv",
                        active = false,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { showTrimConvertSheet = true }
                    )
                    PlayerActionChip(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        active = false,
                        accentColor = musicAccent,
                        inactiveInk = onBg,
                        inactiveBg = chipBg,
                        borderColor = chipBorder,
                        onClick = { onShare(current) }
                    )
                }

                // Expandable Crossfade Duration Strip (5–30s)
                AnimatedVisibility(visible = showCrossfadeRow) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Crossfade:", style = MaterialTheme.typography.labelSmall, color = mutedInk)
                        listOf(0, 5, 10, 15, 20, 25, 30).forEach { sec ->
                            FilterChip(
                                selected = preferences.crossfadeSeconds == sec,
                                onClick = { onSaveCrossfade(sec) },
                                label = { Text(if (sec == 0) "Off" else "${sec}s", style = MaterialTheme.typography.labelSmall) },
                                colors = chipColors
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Seek Slider & Timestamps
                Slider(
                    value = (state.positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { AudioPlaybackController.seekTo((it * safeDur).toLong()) },
                    colors = SliderDefaults.colors(
                        thumbColor = musicAccent,
                        activeTrackColor = ext.progressAccent,
                        inactiveTrackColor = onBg.copy(alpha = 0.22f)
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(FileClassifier.formatDuration(state.positionMs), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono), color = mutedInk)
                    Text(FileClassifier.formatDuration(state.durationMs), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono), color = mutedInk)
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 8.dp))

                // Main Transport Controls
                val playBtnSize = if (isCompactHeight || isNarrowWidth) 54.dp else 66.dp
                val skipIconSize = if (isNarrowWidth) 28.dp else 34.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { AudioPlaybackController.toggleShuffle() }, modifier = Modifier.testTag("audio_shuffle_btn")) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffleEnabled) musicAccent else mutedInk
                        )
                    }
                    IconButton(onClick = { AudioPlaybackController.skipPrevious() }, modifier = Modifier.testTag("audio_prev_btn")) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track", tint = onBg, modifier = Modifier.size(skipIconSize))
                    }
                    Surface(shape = CircleShape, color = musicAccent, tonalElevation = 4.dp) {
                        IconButton(
                            onClick = { AudioPlaybackController.togglePlayPause() },
                            modifier = Modifier
                                .size(playBtnSize)
                                .testTag("audio_play_pause_btn")
                        ) {
                            Icon(
                                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = onMusicAccent,
                                modifier = Modifier.size(if (isCompactHeight || isNarrowWidth) 30.dp else 36.dp)
                            )
                        }
                    }
                    IconButton(onClick = { AudioPlaybackController.skipNext() }, modifier = Modifier.testTag("audio_next_btn")) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", tint = onBg, modifier = Modifier.size(skipIconSize))
                    }
                    IconButton(onClick = { AudioPlaybackController.cycleRepeat() }, modifier = Modifier.testTag("audio_repeat_btn")) {
                        Icon(
                            if (state.repeatMode == RepeatCycle.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat mode",
                            tint = if (state.repeatMode == RepeatCycle.OFF) mutedInk else musicAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 6.dp))

                // Speed & Queue Footer Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            FilterChip(
                                selected = state.speed == s,
                                onClick = { AudioPlaybackController.setSpeed(s) },
                                label = { Text("${s}x", style = MaterialTheme.typography.labelSmall) },
                                colors = chipColors
                            )
                        }
                    }
                    IconButton(onClick = { showQueueSheet = true }, modifier = Modifier.testTag("audio_queue_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Up Next queue", tint = onBg)
                    }
                }
            }
        }

        // Fullscreen Synced Lyrics Overlay
        AnimatedVisibility(
            visible = showFullscreenLyrics,
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgBase)
            ) {
                ThemedWallpaperBackdrop(style = style, extraScrimBoost = 0.24f)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    deckTop.copy(alpha = 0.90f),
                                    deckMid.copy(alpha = 0.92f),
                                    deckBottom.copy(alpha = 0.96f)
                                )
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    // Fullscreen Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showFullscreenLyrics = false },
                            modifier = Modifier.testTag("lyrics_exit_fullscreen_btn")
                        ) {
                            Icon(
                                Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit fullscreen lyrics",
                                tint = onBg,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = onBg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = displayArtist,
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onEditLyrics(current) },
                            modifier = Modifier.testTag("lyrics_edit_btn")
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Edit and sync lyrics",
                                tint = musicAccent
                            )
                        }
                    }

                    // Font Size Control Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = cardDeckBg,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, chipBorder ?: onBg.copy(alpha = 0.12f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                IconButton(
                                    onClick = { updateLyricsFontSize(lyricsFontSizeSp - 2f) },
                                    enabled = lyricsFontSizeSp > 12f,
                                    modifier = Modifier.testTag("lyrics_font_dec_btn")
                                ) {
                                    Icon(
                                        Icons.Rounded.TextDecrease,
                                        contentDescription = "Decrease lyrics font size",
                                        tint = if (lyricsFontSizeSp > 12f) onBg else mutedInk.copy(alpha = 0.4f)
                                    )
                                }
                                Surface(
                                    color = musicAccent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { updateLyricsFontSize(16f) }
                                        .testTag("lyrics_font_reset_btn")
                                ) {
                                    Text(
                                        text = "${lyricsFontSizeSp.toInt()}sp",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = mono,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = musicAccent,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { updateLyricsFontSize(lyricsFontSizeSp + 2f) },
                                    enabled = lyricsFontSizeSp < 36f,
                                    modifier = Modifier.testTag("lyrics_font_inc_btn")
                                ) {
                                    Icon(
                                        Icons.Rounded.TextIncrease,
                                        contentDescription = "Increase lyrics font size",
                                        tint = if (lyricsFontSizeSp < 36f) onBg else mutedInk.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }

                    // Spacious Fullscreen Lyrics Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (parsedLyrics.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Lyrics,
                                    contentDescription = null,
                                    tint = mutedInk.copy(alpha = 0.5f),
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = "No embedded lyrics for this track",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = mutedInk,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { onEditLyrics(current) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = musicAccent,
                                        contentColor = onMusicAccent
                                    )
                                ) {
                                    Text("Add & Sync Lyrics")
                                }
                            }
                        } else {
                            LazyColumn(
                                state = fullscreenLyricsListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 48.dp, horizontal = 8.dp),
                                verticalArrangement = Arrangement.spacedBy((lyricsFontSizeSp * 0.72f).dp)
                            ) {
                                itemsIndexed(parsedLyrics) { idx, line ->
                                    val isCurrent = idx == activeLyricIndex
                                    val lineFontSize = if (isCurrent) (lyricsFontSizeSp + 6f).sp else (lyricsFontSizeSp + 1f).sp
                                    val lineHeight = if (isCurrent) ((lyricsFontSizeSp + 6f) * 1.28f).sp else ((lyricsFontSizeSp + 1f) * 1.35f).sp
                                    Text(
                                        text = line.text.ifBlank { "♪" },
                                        style = (if (isCurrent) {
                                            MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
                                        } else {
                                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                                        }).copy(fontSize = lineFontSize, lineHeight = lineHeight),
                                        color = if (isCurrent) musicAccent else onBg.copy(alpha = 0.56f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isCurrent) musicAccent.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable(enabled = line.timeMs != null) {
                                                line.timeMs?.let { AudioPlaybackController.seekTo(it) }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Mini-Transport Bar
                    Surface(
                        color = cardDeckBg,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, chipBorder ?: onBg.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Slider(
                                value = (state.positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { AudioPlaybackController.seekTo((it * safeDur).toLong()) },
                                colors = SliderDefaults.colors(
                                    thumbColor = musicAccent,
                                    activeTrackColor = ext.progressAccent,
                                    inactiveTrackColor = onBg.copy(alpha = 0.22f)
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    FileClassifier.formatDuration(state.positionMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = mutedInk
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(onClick = { AudioPlaybackController.skipPrevious() }) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track", tint = onBg)
                                    }
                                    Surface(shape = CircleShape, color = musicAccent) {
                                        IconButton(onClick = { AudioPlaybackController.togglePlayPause() }) {
                                            Icon(
                                                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = stringResource(R.string.cd_play_pause),
                                                tint = onMusicAccent
                                            )
                                        }
                                    }
                                    IconButton(onClick = { AudioPlaybackController.skipNext() }) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next track", tint = onBg)
                                    }
                                }
                                Text(
                                    FileClassifier.formatDuration(state.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = mutedInk
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Premium DSP Add-ons Sheet (Synced with Video Player & Add-ons Manager)
    if (showDspSheet) {
        ModalBottomSheet(onDismissRequest = { showDspSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Premium DSP Add-ons",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Applies live across Music Player & Video Player",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dspEnabled,
                        onCheckedChange = { enabled ->
                            AudioDspManager.toggleDsp(enabled)
                            onSaveEq(enabled, activeDsp.name, activeDsp.preampDb, activeDsp.bandsDb)
                        },
                        modifier = Modifier.testTag("audio_dsp_master_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // ReplayGain (up to 400x) & Loudness Normalisation Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("ReplayGain Amplifier", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        "${String.format(Locale.US, "%.1fx", advancedDsp.replayGainLinear)} (${TenBandEqAudioProcessor.linearToDbLabel(advancedDsp.replayGainLinear)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = advancedDsp.replayGainLinear.coerceIn(1f, 400f),
                                    onValueChange = { AudioDspManager.setReplayGainMultiplier(it) },
                                    valueRange = 1f..400f,
                                    modifier = Modifier.testTag("audio_replaygain_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(1f, 2f, 5f, 10f, 50f, 100f, 200f, 400f).forEach { mult ->
                                        FilterChip(
                                            selected = kotlin.math.abs(advancedDsp.replayGainLinear - mult) < 0.4f,
                                            onClick = { AudioDspManager.setReplayGainMultiplier(mult) },
                                            label = { Text("${mult.toInt()}x", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Loudness Normalisation", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text("Target ${String.format(Locale.US, "%.0f", advancedDsp.loudnessTargetLufs)} LUFS auto-leveling", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(
                                        checked = advancedDsp.loudnessNormEnabled,
                                        onCheckedChange = { AudioDspManager.updateAdvanced { s -> s.copy(loudnessNormEnabled = it) } }
                                    )
                                }
                                if (advancedDsp.loudnessNormEnabled) {
                                    Slider(
                                        value = advancedDsp.loudnessTargetLufs,
                                        onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(loudnessTargetLufs = it) } },
                                        valueRange = -24f..-6f
                                    )
                                }
                            }
                        }
                    }

                    // Advanced DSP Effects Beyond Equalizer
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("DSP Effects Rack", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    FilterChip(
                                        selected = false,
                                        onClick = { AudioDspManager.resetAdvancedEffects() },
                                        label = { Text("Reset", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                Text("Sub-Bass Boost: ${(advancedDsp.bassBoost * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.bassBoost, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(bassBoost = it) } })
                                Text("Stereo Room Reverb: ${(advancedDsp.reverbMix * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.reverbMix, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(reverbMix = it) } })
                                Text("Dynamic Compressor: ${(advancedDsp.compressorAmount * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.compressorAmount, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(compressorAmount = it) } })
                                Text("Headphone Crossfeed: ${(advancedDsp.crossfeedAmount * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.crossfeedAmount, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(crossfeedAmount = it) } })
                                Text("3D Stereo Width: ${(advancedDsp.stereoWidth * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.stereoWidth, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(stereoWidth = it) } }, valueRange = 0.5f..2.0f)
                                Text("Tube Harmonics: ${(advancedDsp.tubeHarmonics * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                                Slider(value = advancedDsp.tubeHarmonics, onValueChange = { AudioDspManager.updateAdvanced { s -> s.copy(tubeHarmonics = it) } })
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = advancedDsp.monoFold,
                                        onClick = { AudioDspManager.updateAdvanced { s -> s.copy(monoFold = !s.monoFold) } },
                                        label = { Text("Mono Downmix") }
                                    )
                                    FilterChip(
                                        selected = advancedDsp.limiterEnabled,
                                        onClick = { AudioDspManager.updateAdvanced { s -> s.copy(limiterEnabled = !s.limiterEnabled) } },
                                        label = { Text("Soft Limiter") }
                                    )
                                }
                            }
                        }
                    }

                    items(AudioDspManager.PRESETS, key = { it.id }) { preset ->
                        val isSelected = dspEnabled && activeDsp.id == preset.id
                        val badges = buildList {
                            if (preset.spatialStereoWidth > 1.01f) add("Spatial ${String.format(Locale.US, "%.0f%%", preset.spatialStereoWidth * 100)}")
                            if (preset.tubeHarmonics > 0.01f) add("Tube ${String.format(Locale.US, "%.0f%%", preset.tubeHarmonics * 100)}")
                            if (preset.bassBoost > 0.01f) add("Bass ${(preset.bassBoost * 100).toInt()}%")
                            if (preset.reverbMix > 0.01f) add("Reverb ${(preset.reverbMix * 100).toInt()}%")
                            if (preset.compressorAmount > 0.01f) add("Comp ${(preset.compressorAmount * 100).toInt()}%")
                            if (preset.crossfeedAmount > 0.01f) add("XFeed ${(preset.crossfeedAmount * 100).toInt()}%")
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    AudioDspManager.toggleDsp(true)
                                    AudioDspManager.selectPreset(preset)
                                    onSaveEq(true, preset.name, preset.preampDb, preset.bandsDb)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        preset.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (badges.isNotEmpty()) {
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            badges.forEach { badge ->
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHighest
                                                ) {
                                                    Text(
                                                        badge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Active DSP preset",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Audio Trimming & Format Conversion Presets Sheet
    if (showTrimConvertSheet) {
        ModalBottomSheet(onDismissRequest = { showTrimConvertSheet = false }) {
            val totalMs = state.durationMs.coerceAtLeast(1000L)
            var trimRange by remember(current.id, totalMs) { mutableStateOf(0f..totalMs.toFloat()) }
            var selectedPreset by remember { mutableStateOf(AudioConvertPreset.AAC_192) }
            var isConverting by remember { mutableStateOf(false) }
            var progress by remember { mutableFloatStateOf(0f) }
            var resultMsg by remember { mutableStateOf<String?>(null) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Audio Trim & Convert Studio", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Trim range: ${FileClassifier.formatDuration(trimRange.start.toLong())} → ${FileClassifier.formatDuration(trimRange.endInclusive.toLong())}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                    color = musicAccent
                )
                RangeSlider(
                    value = trimRange,
                    onValueChange = { trimRange = it },
                    valueRange = 0f..totalMs.toFloat()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = false, onClick = { trimRange = state.positionMs.toFloat().coerceIn(0f, trimRange.endInclusive)..trimRange.endInclusive }, label = { Text("Set Start = Now") })
                    FilterChip(selected = false, onClick = { trimRange = trimRange.start..state.positionMs.toFloat().coerceIn(trimRange.start, totalMs.toFloat()) }, label = { Text("Set End = Now") })
                }
                Text("Conversion Preset", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                AudioConvertPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = { selectedPreset = preset },
                        label = { Text("${preset.label} — ${preset.subtitle}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isConverting) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("Exporting ${(progress * 100).toInt()}%…", style = MaterialTheme.typography.labelSmall)
                }
                resultMsg?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Button(
                    onClick = {
                        val srcUri = when {
                            current.backend == BackendType.SAF && current.uri != null -> current.uri
                            else -> Uri.fromFile(File(current.path))
                        }
                        val outDir = if (current.backend == BackendType.LOCAL) File(current.path).parentFile ?: context.filesDir else context.filesDir
                        val outFile = File(outDir, "${current.name.substringBeforeLast('.')}_trim_${selectedPreset.id}.${selectedPreset.extension}")
                        isConverting = true
                        progress = 0f
                        resultMsg = null
                        scope.launch {
                            AudioStudioEngine.trimAndConvert(
                                context = context,
                                sourceUri = srcUri,
                                outputFile = outFile,
                                startMs = trimRange.start.toLong(),
                                endMs = trimRange.endInclusive.toLong(),
                                preset = selectedPreset,
                                onProgress = { progress = it }
                            ).fold(
                                onSuccess = { saved -> resultMsg = "Exported: ${saved.name} (${FileClassifier.formatBytes(saved.length())})" },
                                onFailure = { err -> resultMsg = "Error: ${err.message ?: "Conversion failed"}" }
                            )
                            isConverting = false
                        }
                    },
                    enabled = !isConverting,
                    modifier = Modifier.fillMaxWidth().testTag("audio_trim_convert_btn")
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Trimmed Audio")
                }
            }
        }
    }

    // 10-Band RBJ Equalizer Sheet
    if (showEqSheet) {
        ModalBottomSheet(onDismissRequest = { showEqSheet = false }) {
            var enabled by remember(preferences.eqEnabled) { mutableStateOf(preferences.eqEnabled) }
            var preset by remember(preferences.eqPreset) { mutableStateOf(preferences.eqPreset) }
            var preamp by remember(preferences.eqPreampDb) { mutableFloatStateOf(preferences.eqPreampDb) }
            var bands by remember(preferences.eqBandsDb) {
                mutableStateOf(
                    if (preferences.eqBandsDb.size == 10) preferences.eqBandsDb
                    else List(10) { 0f }
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("10-Band Equalizer", style = MaterialTheme.typography.headlineSmall)
                    Switch(checked = enabled, onCheckedChange = {
                        enabled = it
                        onSaveEq(enabled, preset, preamp, bands)
                    })
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqConstants.PRESETS.forEach { (name, vals) ->
                        FilterChip(
                            selected = preset == name,
                            onClick = {
                                preset = name
                                bands = vals
                                enabled = true
                                onSaveEq(true, name, preamp, vals)
                            },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Preamp: ${String.format("%.1f", preamp)} dB", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                Slider(
                    value = preamp,
                    onValueChange = {
                        preamp = it
                        onSaveEq(enabled, preset, preamp, bands)
                    },
                    valueRange = -12f..12f
                )
                EqConstants.BAND_LABELS.forEachIndexed { idx, label ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            modifier = Modifier.width(52.dp)
                        )
                        Slider(
                            value = bands[idx],
                            onValueChange = { v ->
                                val next = bands.toMutableList()
                                next[idx] = v
                                bands = next
                                preset = "Custom"
                                onSaveEq(enabled, "Custom", preamp, next)
                            },
                            valueRange = -12f..12f,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${String.format("%+.0f", bands[idx])}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            modifier = Modifier.width(34.dp)
                        )
                    }
                }
            }
        }
    }

    // Sleep Timer Sheet
    if (showSleepSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Sleep Timer", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m").forEach { (min, lbl) ->
                        FilterChip(
                            selected = min == 0 && state.sleepRemainingLabel == null,
                            onClick = {
                                AudioPlaybackController.setSleepMinutes(min)
                                showSleepSheet = false
                            },
                            label = { Text(lbl) }
                        )
                    }
                    FilterChip(
                        selected = state.sleepEndOfTrack,
                        onClick = {
                            AudioPlaybackController.setSleepEndOfTrack()
                            showSleepSheet = false
                        },
                        label = { Text("End of Track") }
                    )
                }
            }
        }
    }

    // Up Next / Now Playing Queue Sheet (Premium Queue Manager)
    var playlistTargetNodes by remember { mutableStateOf<List<FileNode>?>(null) }
    var playlistTargetTitle by remember { mutableStateOf("Add to Music Playlist") }
    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Now Playing Queue (${state.queue.size})", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(
                            state.playlistLabel.ifBlank { "Active Queue" } + " • Track ${state.trackIndex + 1} of ${state.queue.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            playlistTargetNodes = state.queue
                            playlistTargetTitle = "Save Queue (${state.queue.size} tracks)"
                            showQueueSheet = false
                            showAddToPlaylistSheet = true
                        },
                        modifier = Modifier.testTag("audio_save_queue_playlist_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save Queue", maxLines = 1)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { AudioPlaybackController.shuffleUpcoming() },
                        enabled = state.trackIndex + 1 < state.queue.lastIndex,
                        label = { Text("Shuffle Next", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(14.dp)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { AudioPlaybackController.dedupeQueue() },
                        enabled = state.queue.size > 1,
                        label = { Text("Dedupe", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { AudioPlaybackController.clearUpcoming() },
                        enabled = state.trackIndex + 1 < state.queue.size,
                        label = { Text("Clear Next", style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            playlistTargetNodes = listOf(current)
                            playlistTargetTitle = "Add \"${current.name.substringBeforeLast('.')}\""
                            showQueueSheet = false
                            showAddToPlaylistSheet = true
                        },
                        label = { Text("Save Current", style = MaterialTheme.typography.labelSmall) }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                ) {
                    itemsIndexed(state.queue, key = { idx, item -> "${idx}_${item.id}" }) { idx, item ->
                        val active = idx == state.trackIndex
                        var rowMenuExpanded by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    AudioPlaybackController.jumpTo(idx)
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (active) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.name.substringBeforeLast('.'),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        if (active) append("Playing • ")
                                        else if (idx == state.trackIndex + 1) append("Up Next • ")
                                        append(
                                            if (item.path.startsWith("http", ignoreCase = true)) "Stream"
                                            else FileClassifier.formatBytes(item.sizeBytes)
                                        )
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx > 0) {
                                IconButton(onClick = { AudioPlaybackController.moveQueueItem(idx, idx - 1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < state.queue.lastIndex) {
                                IconButton(onClick = { AudioPlaybackController.moveQueueItem(idx, idx + 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                            Box {
                                IconButton(onClick = { rowMenuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Queue item actions", modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = rowMenuExpanded, onDismissRequest = { rowMenuExpanded = false }) {
                                    if (!active) {
                                        DropdownMenuItem(
                                            text = { Text("Play Now") },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                            onClick = {
                                                rowMenuExpanded = false
                                                AudioPlaybackController.jumpTo(idx)
                                                showQueueSheet = false
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Play Next") },
                                            leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, contentDescription = null) },
                                            onClick = {
                                                rowMenuExpanded = false
                                                AudioPlaybackController.moveToPlayNext(idx)
                                            }
                                        )
                                    }
                                    if (idx < state.queue.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Play Last") },
                                            leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null) },
                                            onClick = {
                                                rowMenuExpanded = false
                                                AudioPlaybackController.moveToEndOfQueue(idx)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Add to Playlist…") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                        onClick = {
                                            rowMenuExpanded = false
                                            playlistTargetNodes = listOf(item)
                                            playlistTargetTitle = "Add \"${item.name.substringBeforeLast('.')}\""
                                            showQueueSheet = false
                                            showAddToPlaylistSheet = true
                                        }
                                    )
                                    if (state.queue.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text("Remove from Queue") },
                                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                rowMenuExpanded = false
                                                AudioPlaybackController.removeQueueItem(idx)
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

    if (showAddToPlaylistSheet) {
        val nodesToSave = playlistTargetNodes ?: listOf(current)
        AddToPlaylistSheet(
            title = playlistTargetTitle,
            playlists = playlists,
            onSelectPlaylist = { pl ->
                onAddNodesToPlaylist(pl.id, nodesToSave)
                playlistTargetNodes = null
                playlistTargetTitle = "Add to Music Playlist"
                showAddToPlaylistSheet = false
            },
            onCreateNew = { name ->
                onCreatePlaylist(name, nodesToSave)
                playlistTargetNodes = null
                playlistTargetTitle = "Add to Music Playlist"
                showAddToPlaylistSheet = false
            },
            onDismiss = {
                playlistTargetNodes = null
                playlistTargetTitle = "Add to Music Playlist"
                showAddToPlaylistSheet = false
            }
        )
    }
}

@Composable
private fun PlayerActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    inactiveInk: Color,
    inactiveBg: Color,
    borderColor: Color?,
    onClick: () -> Unit
) {
    val activeInk = contrastingInk(accentColor.copy(alpha = 0.25f))
    val labelTint = if (active) accentColor else inactiveInk
    Surface(
        color = if (active) accentColor.copy(alpha = 0.22f) else inactiveBg,
        shape = RoundedCornerShape(50),
        border = if (active) {
            BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
        } else borderColor?.let { BorderStroke(1.dp, it) },
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = labelTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = labelTint.takeIf { active || it != activeInk } ?: inactiveInk,
                maxLines = 1
            )
        }
    }
}

private data class PlayerLyricLine(
    val timeMs: Long?,
    val text: String
)

private val PLAYER_LRC_REGEX = Regex("""^\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)$""")

private fun parsePlayerLyrics(raw: String): List<PlayerLyricLine> {
    if (raw.isBlank()) return emptyList()
    return raw.lines().mapNotNull { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        val match = PLAYER_LRC_REGEX.matchEntire(trimmed)
        if (match != null) {
            val mins = match.groupValues[1].toLongOrNull() ?: 0L
            val secs = match.groupValues[2].toLongOrNull() ?: 0L
            val frac = match.groupValues[3]
            val millis = when (frac.length) {
                0 -> 0L
                1 -> (frac.toLongOrNull() ?: 0L) * 100L
                2 -> (frac.toLongOrNull() ?: 0L) * 10L
                else -> (frac.take(3).toLongOrNull() ?: 0L)
            }
            PlayerLyricLine(mins * 60_000L + secs * 1000L + millis, match.groupValues[4])
        } else {
            PlayerLyricLine(null, trimmed)
        }
    }
}
