package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FileCategory
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.media.AudioPlaybackController
import com.example.data.media.MediaTagData
import com.example.ui.theme.LocalPaneVaultStyle
import java.util.Locale

private val MOOD_SUGGESTIONS = listOf("Chill", "Energetic", "Focus", "Ambient", "Upbeat", "Dark", "Melancholic", "Workout")

private data class SyncLyricLine(
    val timeMs: Long?,
    val text: String
)

private val LRC_LINE_REGEX = Regex("""^\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)$""")

private fun parseLyricsLines(raw: String): List<SyncLyricLine> {
    if (raw.isBlank()) return listOf(SyncLyricLine(null, ""))
    val parsed = raw.lines().mapNotNull { line ->
        val trimmed = line.trimEnd()
        val match = LRC_LINE_REGEX.matchEntire(trimmed)
        if (match != null) {
            val mins = match.groupValues[1].toLongOrNull() ?: 0L
            val secs = match.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[3]
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
            }
            SyncLyricLine(mins * 60_000L + secs * 1000L + millis, match.groupValues[4])
        } else if (trimmed.isNotBlank()) {
            SyncLyricLine(null, trimmed)
        } else {
            null
        }
    }
    return parsed.ifEmpty { listOf(SyncLyricLine(null, "")) }
}

private fun formatLrcTimestamp(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val mins = clamped / 60_000L
    val secs = (clamped % 60_000L) / 1000L
    val hundredths = (clamped % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, hundredths)
}

private fun serializeLyricsLines(lines: List<SyncLyricLine>): String {
    return lines
        .filter { it.text.isNotBlank() || it.timeMs != null }
        .joinToString("\n") { line ->
            if (line.timeMs != null) "[${formatLrcTimestamp(line.timeMs)}] ${line.text}" else line.text
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditorSheet(
    node: FileNode,
    initial: MediaTagData,
    initialLyricsMode: Boolean = false,
    onPlayAudioForSync: (FileNode) -> Unit = {},
    onReplaceArtwork: ((Uri) -> Unit)? = null,
    onSave: (MediaTagData) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial.title) }
    var artist by remember(initial) { mutableStateOf(initial.artist) }
    var album by remember(initial) { mutableStateOf(initial.album) }
    var albumArtist by remember(initial) { mutableStateOf(initial.albumArtist) }
    var composer by remember(initial) { mutableStateOf(initial.composer) }
    var discNumber by remember(initial) { mutableStateOf(initial.discNumber) }
    var trackNumber by remember(initial) { mutableStateOf(initial.trackNumber) }
    var genre by remember(initial) { mutableStateOf(initial.genre) }
    var mood by remember(initial) { mutableStateOf(initial.mood) }
    var bpmText by remember(initial) { mutableStateOf(if (initial.bpm > 0) initial.bpm.toString() else "") }
    var year by remember(initial) { mutableStateOf(initial.year) }
    var comment by remember(initial) { mutableStateOf(initial.comment) }
    var copyright by remember(initial) { mutableStateOf(initial.copyright) }
    var dateTaken by remember(initial) { mutableStateOf(initial.dateTaken) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showArtworkBrowser by remember { mutableStateOf(false) }

    val isImage = node.category == FileCategory.IMAGE
    val isAudio = node.category == FileCategory.AUDIO

    var showLyricsTab by remember(node.id, initialLyricsMode) {
        mutableStateOf(isAudio && initialLyricsMode)
    }
    var lyricLines by remember(initial) { mutableStateOf(parseLyricsLines(initial.lyrics)) }
    var activeLineIdx by remember(initial) { mutableIntStateOf(0) }
    var rawTextMode by remember { mutableStateOf(initial.lyrics.isBlank()) }
    var rawLyricsDraft by remember(initial) { mutableStateOf(initial.lyrics) }

    val audioState by AudioPlaybackController.state.collectAsStateWithLifecycle()
    val isThisTrackLoaded = audioState.hasActiveSession && audioState.currentTrack?.path == node.path
    val mono = LocalPaneVaultStyle.current.monoFontFamily

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumbnail(node = node, sizeDp = 42)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (showLyricsTab) "Lyrics Studio & Sync" else "Edit Metadata",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        node.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isAudio) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showLyricsTab,
                        onClick = { showLyricsTab = false },
                        label = { Text("Metadata Tags") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("metadata_tab_tags")
                    )
                    FilterChip(
                        selected = showLyricsTab,
                        onClick = {
                            if (rawTextMode) {
                                lyricLines = parseLyricsLines(rawLyricsDraft)
                            }
                            showLyricsTab = true
                        },
                        label = { Text("Lyrics & Sync") },
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("metadata_tab_lyrics")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (showLyricsTab && isAudio) {
                // Kid-friendly Playback & Sync Deck
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "1. Press Play  2. Tap the big green button right when each line starts!",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isThisTrackLoaded) {
                                        AudioPlaybackController.togglePlayPause()
                                    } else {
                                        onPlayAudioForSync(node)
                                    }
                                },
                                modifier = Modifier.testTag("lyrics_play_pause_btn")
                            ) {
                                Icon(
                                    if (isThisTrackLoaded && audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play or pause song"
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isThisTrackLoaded && audioState.isPlaying) "Pause" else "Play Song")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isThisTrackLoaded) {
                                        AudioPlaybackController.seekTo((audioState.positionMs - 2000L).coerceAtLeast(0L))
                                    } else {
                                        onPlayAudioForSync(node)
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = "Rewind 2 seconds", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("-2s")
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "[${formatLrcTimestamp(if (isThisTrackLoaded) audioState.positionMs else 0L)}]",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isThisTrackLoaded && audioState.durationMs > 0L) {
                            Slider(
                                value = (audioState.positionMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac ->
                                    AudioPlaybackController.seekTo((frac * audioState.durationMs).toLong())
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !rawTextMode,
                        onClick = {
                            if (rawTextMode) {
                                lyricLines = parseLyricsLines(rawLyricsDraft)
                                activeLineIdx = 0
                                rawTextMode = false
                            }
                        },
                        label = { Text("Tap-to-Sync (${lyricLines.size})") }
                    )
                    FilterChip(
                        selected = rawTextMode,
                        onClick = {
                            if (!rawTextMode) {
                                rawLyricsDraft = serializeLyricsLines(lyricLines)
                                rawTextMode = true
                            }
                        },
                        label = { Text("Write / Paste Words") }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (rawTextMode) {
                    OutlinedTextField(
                        value = rawLyricsDraft,
                        onValueChange = { rawLyricsDraft = it },
                        label = { Text("Type or paste song words (one line per sentence)") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lyrics_raw_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            lyricLines = parseLyricsLines(rawLyricsDraft)
                            activeLineIdx = 0
                            rawTextMode = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ready! Let's Sync These Lines")
                    }
                } else {
                    val safeIdx = activeLineIdx.coerceIn(0, (lyricLines.size - 1).coerceAtLeast(0))
                    val activeLine = lyricLines.getOrNull(safeIdx)

                    // Big Kid-Friendly Stamp Button
                    Button(
                        onClick = {
                            if (!isThisTrackLoaded) {
                                onPlayAudioForSync(node)
                                return@Button
                            }
                            val currentPos = audioState.positionMs.coerceAtLeast(0L)
                            val updated = lyricLines.toMutableList()
                            if (safeIdx in updated.indices) {
                                updated[safeIdx] = updated[safeIdx].copy(timeMs = currentPos)
                                lyricLines = updated
                                if (safeIdx < updated.lastIndex) {
                                    activeLineIdx = safeIdx + 1
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("lyrics_stamp_btn")
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                if (isThisTrackLoaded) "STAMP LINE #${safeIdx + 1} NOW!" else "START SONG TO STAMP",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                activeLine?.text?.ifBlank { "(Empty line)" } ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Active Line Quick Fine-Tune Controls
                    if (activeLine != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = {
                                val nextMs = ((activeLine.timeMs ?: audioState.positionMs) - 500L).coerceAtLeast(0L)
                                val m = lyricLines.toMutableList()
                                m[safeIdx] = activeLine.copy(timeMs = nextMs)
                                lyricLines = m
                            }) { Text("-0.5s") }
                            OutlinedButton(onClick = {
                                val nextMs = (activeLine.timeMs ?: audioState.positionMs) + 500L
                                val m = lyricLines.toMutableList()
                                m[safeIdx] = activeLine.copy(timeMs = nextMs)
                                lyricLines = m
                            }) { Text("+0.5s") }
                            OutlinedButton(onClick = {
                                val m = lyricLines.toMutableList()
                                m[safeIdx] = activeLine.copy(timeMs = null)
                                lyricLines = m
                            }) {
                                Icon(Icons.Rounded.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear Time")
                            }
                            if (activeLine.timeMs != null && isThisTrackLoaded) {
                                OutlinedButton(onClick = {
                                    AudioPlaybackController.seekTo(activeLine.timeMs)
                                }) {
                                    Text("Hear Line")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(6.dp))

                    // Numbered interactive lyric lines
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lyricLines.forEachIndexed { idx, line ->
                            val isSelected = idx == safeIdx
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { activeLineIdx = idx }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${idx + 1}.",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Surface(
                                        color = if (line.timeMs != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (line.timeMs != null) formatLrcTimestamp(line.timeMs) else "--:--.--",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                            color = if (line.timeMs != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedTextField(
                                        value = line.text,
                                        onValueChange = { nextText ->
                                            val m = lyricLines.toMutableList()
                                            m[idx] = line.copy(text = nextText)
                                            lyricLines = m
                                        },
                                        singleLine = true,
                                        placeholder = { Text("Lyric line ${idx + 1}") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (lyricLines.size > 1) {
                                        IconButton(onClick = {
                                            val m = lyricLines.toMutableList()
                                            m.removeAt(idx)
                                            lyricLines = m
                                            activeLineIdx = activeLineIdx.coerceIn(0, (m.size - 1).coerceAtLeast(0))
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete lyric line", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            lyricLines = lyricLines + SyncLyricLine(null, "")
                            activeLineIdx = lyricLines.lastIndex
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Lyric Line")
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (initial.supportsEmbeddedWrite) {
                            if (isImage) "Writes directly to embedded EXIF tags in file"
                            else "Writes directly to embedded ID3v2 tags + library index (incl. Lyrics)"
                        } else {
                            "Saved to persistent local media index for sorting & search"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                if (initial.resolution.isNotBlank() || initial.cameraModel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = listOf(initial.resolution, initial.cameraModel).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isImage) "Title / Description" else "Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(if (isImage) "Photographer / Artist" else "Artist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isImage) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = copyright,
                        onValueChange = { copyright = it },
                        label = { Text("Copyright") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dateTaken,
                        onValueChange = { dateTaken = it },
                        label = { Text("Date Taken (YYYY:MM:DD HH:MM:SS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = album,
                            onValueChange = { album = it },
                            label = { Text("Album") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = year,
                            onValueChange = { year = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("Year") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(96.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = { Text("Genre") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAudio) {
                            OutlinedTextField(
                                value = bpmText,
                                onValueChange = { bpmText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("BPM") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(96.dp)
                            )
                        }
                    }
                    if (isAudio) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = albumArtist,
                            onValueChange = { albumArtist = it },
                            label = { Text("Album Artist") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = composer,
                            onValueChange = { composer = it },
                            label = { Text("Composer") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = discNumber,
                                onValueChange = { discNumber = it.take(7) },
                                label = { Text("Disc # (e.g. 1/2)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = trackNumber,
                                onValueChange = { trackNumber = it.take(7) },
                                label = { Text("Track # (e.g. 3/12)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (onReplaceArtwork != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { showArtworkBrowser = true },
                                modifier = Modifier.fillMaxWidth().testTag("metadata_replace_artwork_btn")
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Replace Cover Artwork")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = mood,
                    onValueChange = { mood = it },
                    label = { Text("Mood") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MOOD_SUGGESTIONS.forEach { suggestion ->
                        FilterChip(
                            selected = mood.equals(suggestion, true),
                            onClick = { mood = suggestion },
                            label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Notes / Comment") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val finalLyrics = if (rawTextMode) rawLyricsDraft.trim() else serializeLyricsLines(lyricLines)
                    onSave(
                        initial.copy(
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            albumArtist = albumArtist.trim(),
                            composer = composer.trim(),
                            discNumber = discNumber.trim(),
                            trackNumber = trackNumber.trim(),
                            genre = genre.trim(),
                            mood = mood.trim(),
                            bpm = bpmText.toIntOrNull() ?: 0,
                            year = year.trim(),
                            comment = comment.trim(),
                            copyright = copyright.trim(),
                            dateTaken = dateTaken.trim(),
                            lyrics = finalLyrics
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metadata_save_btn")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (showLyricsTab) "Save Lyrics & Tags" else "Save Metadata")
            }
        }
    }

    if (showArtworkBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Select Cover Artwork",
            subtitle = "Choose an image from PaneVault storage",
            extensionFilter = listOf("jpg", "jpeg", "png", "webp"),
            filterLabel = "Images",
            onFilesSelected = { nodes ->
                showArtworkBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                scope.launch {
                    resolvePaneVaultNodeToUri(context, picked)?.let { uri ->
                        onReplaceArtwork?.invoke(uri)
                    }
                }
            },
            onDismiss = { showArtworkBrowser = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchMetadataEditorSheet(
    trackCount: Int,
    onApply: (
        artist: String?,
        album: String?,
        albumArtist: String?,
        composer: String?,
        discNumber: String?,
        genre: String?,
        year: String?,
        mood: String?,
        comment: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var albumArtist by remember { mutableStateOf("") }
    var composer by remember { mutableStateOf("") }
    var discNumber by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Batch Edit $trackCount Track(s)", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Only fields you fill in will be updated. Blank fields stay unchanged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = albumArtist, onValueChange = { albumArtist = it }, label = { Text("Album Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text("Composer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = discNumber, onValueChange = { discNumber = it }, label = { Text("Disc #") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text("Mood") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Comment / Notes") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    onApply(
                        artist.trim().ifBlank { null },
                        album.trim().ifBlank { null },
                        albumArtist.trim().ifBlank { null },
                        composer.trim().ifBlank { null },
                        discNumber.trim().ifBlank { null },
                        genre.trim().ifBlank { null },
                        year.trim().ifBlank { null },
                        mood.trim().ifBlank { null },
                        comment.trim().ifBlank { null }
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("batch_metadata_apply_btn")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Apply to $trackCount Track(s)")
            }
        }
    }
}
