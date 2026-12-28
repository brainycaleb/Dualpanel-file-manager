package com.example.ui.media

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import com.example.ui.components.PaneVaultBrowserMode
import com.example.ui.components.PaneVaultFileBrowserDialog
import com.example.ui.components.stagePaneVaultNodeToFile
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SubtitlesOff
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.audio.AudioDspManager
import com.example.data.audio.DspPreset
import com.example.data.audio.TenBandEqAudioProcessor
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import androidx.compose.ui.unit.sp
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.lerp
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.data.media.MediaPlaylist
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.components.LocalFoldPosture
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.contrastingInk
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.media3.common.ColorInfo
import androidx.media3.common.PlaybackException
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.example.data.media.FfmpegVideoEngine
import com.example.data.media.FfmpegVideoEngine.FfmpegProbeInfo
import com.example.data.media.FfmpegVideoEngine.FfmpegRenderPreset
import com.example.data.media.FfmpegVideoEngine.VideoRenderTuning
import com.example.data.media.OnlineSubtitleClient
import com.example.data.media.SubtitleSearchResult
import com.example.data.media.SubtitleSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs

private enum class VideoRepeatMode { OFF, ALL, ONE }

private enum class VideoAspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FILL("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    WIDTH("Fit W", AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH)
}

private enum class OrientationPref(val label: String, val androidMode: Int) {
    AUTO("Auto", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    LANDSCAPE("Land", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    PORTRAIT("Port", ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
}

private enum class ActiveDragAxis { NONE, HORIZONTAL, BRIGHTNESS, VOLUME }

private enum class DecoderMode(val label: String, val subtitle: String) {
    AUTO_FALLBACK("Auto Fallback", "Prefer hardware, fall back to software/FFmpeg on error"),
    HARDWARE_ONLY("Hardware", "Force hardware MediaCodec decoders"),
    SOFTWARE_ONLY("Software", "Force software decoders (c2.android / OMX.google)"),
    FFMPEG_ENGINE("FFmpeg Render", "Free LGPL-3.0 FFmpeg decode, filter & remux engine")
}

private data class VideoStreamSnapshot(
    val videoMime: String = "",
    val videoCodecs: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoBitrateBps: Int = -1,
    val hdrLabel: String = "SDR",
    val isHdr: Boolean = false,
    val colorSpace: String = "Default",
    val colorRange: String = "Limited",
    val videoDecoderName: String = "Detecting…",
    val audioMime: String = "",
    val audioCodecs: String = "",
    val audioSampleRateHz: Int = 0,
    val audioChannels: Int = 0,
    val audioBitrateBps: Int = -1,
    val renderedFrames: Int = 0,
    val droppedFrames: Int = 0
)

@OptIn(UnstableApi::class)
private fun describeHdrAndColor(colorInfo: ColorInfo?): Triple<String, String, String> {
    val hdr = when (colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
        C.COLOR_TRANSFER_HLG -> "HDR (HLG)"
        C.COLOR_TRANSFER_LINEAR -> "Linear HDR"
        else -> "SDR"
    }
    val space = when (colorInfo?.colorSpace) {
        C.COLOR_SPACE_BT2020 -> "BT.2020"
        C.COLOR_SPACE_BT709 -> "BT.709"
        C.COLOR_SPACE_BT601 -> "BT.601"
        else -> "Auto"
    }
    val range = when (colorInfo?.colorRange) {
        C.COLOR_RANGE_FULL -> "Full (0–255)"
        C.COLOR_RANGE_LIMITED -> "Limited (16–235)"
        else -> "Auto"
    }
    return Triple(hdr, space, range)
}

@OptIn(UnstableApi::class)
private fun buildDecoderAwareSelector(mode: DecoderMode): MediaCodecSelector = when (mode) {
    DecoderMode.AUTO_FALLBACK, DecoderMode.FFMPEG_ENGINE -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
        val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
        // Prioritize hardware-accelerated decoders for minimal latency and power draw while keeping SW fallback
        all.sortedBy { if (it.softwareOnly) 1 else 0 }
    }
    DecoderMode.HARDWARE_ONLY -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
        val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
        val hw = all.filter { !it.softwareOnly }
        hw.ifEmpty { all }
    }
    DecoderMode.SOFTWARE_ONLY -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
        val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
        val sw = all.filter {
            it.softwareOnly ||
                it.name.startsWith("c2.android.", ignoreCase = true) ||
                it.name.startsWith("OMX.google.", ignoreCase = true)
        }
        sw.ifEmpty { all }
    }
}

private data class EmbeddedTrackOption(
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val detail: String,
    val isSelected: Boolean
)

private fun buildTrackLabel(group: Tracks.Group, index: Int, prefix: String): String {
    val fmt = group.getTrackFormat(index)
    val lang = fmt.language?.takeIf { it.isNotBlank() && it != "und" }
        ?.let { Locale(it).displayLanguage.ifBlank { it.uppercase(Locale.ROOT) } }
    val custom = fmt.label?.takeIf { it.isNotBlank() }
    val ch = if (fmt.channelCount > 0) when (fmt.channelCount) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> "${fmt.channelCount}ch"
    } else null
    val codec = fmt.sampleMimeType?.substringAfterLast('/')?.uppercase(Locale.ROOT)
    val parts = listOfNotNull(custom ?: lang ?: "$prefix ${index + 1}", ch, codec)
    return parts.joinToString(" • ")
}

private fun buildTrackDetail(group: Tracks.Group, index: Int): String {
    val fmt = group.getTrackFormat(index)
    val details = mutableListOf<String>()
    fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.let {
        details.add("Lang: ${Locale(it).displayLanguage.ifBlank { it }} ($it)")
    }
    fmt.codecs?.takeIf { it.isNotBlank() }?.let { details.add("Codec: $it") }
        ?: fmt.sampleMimeType?.let { details.add("Format: $it") }
    if (fmt.bitrate > 0) details.add("${fmt.bitrate / 1000} kbps")
    if (fmt.sampleRate > 0) details.add("${fmt.sampleRate} Hz")
    if (fmt.width > 0 && fmt.height > 0) details.add("${fmt.width}×${fmt.height}")
    if (fmt.frameRate > 0f) details.add("${String.format(Locale.US, "%.2f", fmt.frameRate)} fps")
    return details.joinToString(" • ")
}

private fun Context.findHostActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun mimeTypeForSubtitle(nameOrUri: String): String {
    val lower = nameOrUri.lowercase(Locale.ROOT)
    return when {
        lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        lower.endsWith(".ttml") || lower.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

private fun formatPreciseTime(millis: Long): String {
    val safe = millis.coerceAtLeast(0L)
    val totalSec = safe / 1000
    val tenths = (safe % 1000) / 100
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d.%d", min, sec, tenths)
}

private fun formatDeltaTime(deltaMs: Long): String {
    val sign = if (deltaMs >= 0) "+" else "-"
    return "$sign${FileClassifier.formatDuration(abs(deltaMs))}"
}

fun applySubtitleStyle(
    subtitleView: SubtitleView?,
    subtitleScale: Float,
    bgStyle: String,
    textColorStyle: String
) {
    if (subtitleView == null) return
    subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * subtitleScale)

    val textColor = when (textColorStyle.uppercase()) {
        "YELLOW" -> AndroidColor.YELLOW
        "CYAN" -> AndroidColor.CYAN
        "GREEN" -> AndroidColor.GREEN
        "AMBER" -> AndroidColor.rgb(255, 191, 0)
        else -> AndroidColor.WHITE
    }

    val bgColor: Int
    val windowColor: Int = AndroidColor.TRANSPARENT
    val edgeType: Int
    val edgeColor: Int

    when (bgStyle.uppercase()) {
        "GLASSY_DARK" -> {
            bgColor = AndroidColor.argb(170, 15, 20, 28)
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(180, 0, 0, 0)
        }
        "GLASSY_LIGHT" -> {
            bgColor = AndroidColor.argb(150, 240, 243, 250)
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(160, 60, 60, 60)
        }
        "GLASSY_CYAN" -> {
            bgColor = AndroidColor.argb(165, 8, 30, 42)
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(190, 0, 18, 26)
        }
        "GLASSY_AMBER" -> {
            bgColor = AndroidColor.argb(165, 42, 28, 10)
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(190, 20, 10, 0)
        }
        "SOLID_BLACK" -> {
            bgColor = AndroidColor.BLACK
            edgeType = CaptionStyleCompat.EDGE_TYPE_NONE
            edgeColor = AndroidColor.BLACK
        }
        "TRANSLUCENT_BLACK" -> {
            bgColor = AndroidColor.argb(130, 0, 0, 0)
            edgeType = CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            edgeColor = AndroidColor.BLACK
        }
        "TRANSPARENT" -> {
            bgColor = AndroidColor.TRANSPARENT
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(220, 0, 0, 0)
        }
        else -> {
            bgColor = AndroidColor.argb(170, 15, 20, 28)
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = AndroidColor.argb(180, 0, 0, 0)
        }
    }

    val style = CaptionStyleCompat(
        textColor,
        bgColor,
        windowColor,
        edgeType,
        edgeColor,
        Typeface.DEFAULT_BOLD
    )
    subtitleView.setStyle(style)
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedVideoPlayerViewer(
    node: FileNode,
    playlist: List<FileNode> = listOf(node),
    initialIndex: Int = 0,
    siblingSubtitlesProvider: (FileNode) -> List<File> = { emptyList() },
    clipsExportDir: File,
    subtitleScale: Float,
    subtitleBgStyle: String = "GLASSY_DARK",
    subtitleTextColor: String = "WHITE",
    keepScreenOnPref: Boolean = true,
    isInPipMode: Boolean = false,
    favoriteIds: Set<String> = emptySet(),
    videoPlaylists: List<MediaPlaylist> = emptyList(),
    onSubtitleScaleChange: (Float) -> Unit,
    onSubtitleBgStyleChange: (String) -> Unit = {},
    onSubtitleTextColorChange: (String) -> Unit = {},
    onGetResumePosition: suspend (String) -> Long = { 0L },
    onSaveResumePosition: (String, Long, Long) -> Unit = { _, _, _ -> },
    onToggleFavorite: (FileNode) -> Unit = {},
    onAddNodesToPlaylist: (String, List<FileNode>) -> Unit = { _, _ -> },
    onCreatePlaylist: (String, List<FileNode>) -> Unit = { _, _ -> },
    onEnterPip: (Int, Int) -> Unit = { _, _ -> },
    onEditMetadata: (FileNode) -> Unit,
    onClipExported: (File) -> Unit,
    onShareFile: (File) -> Unit,
    onMaterialize: (FileNode, (File) -> Unit, (String) -> Unit) -> Unit,
    onShare: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playerFocusRequester = remember { FocusRequester() }
    val ext = LocalPaneVaultColors.current
    val style = LocalPaneVaultStyle.current
    val videoAccent = ext.videoControlsAccent
    val onVideoAccent = contrastingInk(videoAccent)
    val badgeAccent = ext.badgeAccent
    val progressAccent = ext.progressAccent
    val hudPanelBg = if (ext.isAmoled) {
        Color.Black
    } else {
        lerp(Color(0xFF0A0F18), MaterialTheme.colorScheme.surface, if (ext.isDark) 0.42f else 0.12f)
    }
    val hudDrawerBg = (if (ext.isAmoled) {
        Color(0xFF0A0A0D)
    } else {
        lerp(Color(0xFF111827), MaterialTheme.colorScheme.surfaceContainerHigh, if (ext.isDark) 0.45f else 0.14f)
    }).copy(alpha = if (style.isGlassEnabled) style.chromeAlpha.coerceIn(0.68f, 0.94f) else 0.94f)
    val mono = style.monoFontFamily

    val initialList = remember(node, playlist) {
        if (playlist.isEmpty()) listOf(node) else playlist
    }
    var queue by remember(initialList) { mutableStateOf(initialList) }
    var currentIndex by remember(initialList, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (initialList.size - 1).coerceAtLeast(0)))
    }
    val current = queue.getOrElse(currentIndex) { node }
    val siblingSubtitles = remember(current.id) { siblingSubtitlesProvider(current) }

    var mediaUri by remember(current.id) { mutableStateOf<Uri?>(null) }
    var errorMsg by remember(current.id) { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var boostActive by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }

    // Modern playback options
    var autoPlayNext by remember { mutableStateOf(true) }
    var repeatMode by remember { mutableStateOf(VideoRepeatMode.ALL) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var orientationPref by remember { mutableStateOf(OrientationPref.AUTO) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var hudTouchToken by remember { mutableIntStateOf(0) }

    // Resume playback state
    var resumePromptMs by remember(current.id) { mutableLongStateOf(0L) }
    var resumeApplied by remember(current.id) { mutableStateOf(false) }

    // A-B Loop quick markers
    var abStartMs by remember(current.id) { mutableLongStateOf(-1L) }
    var abEndMs by remember(current.id) { mutableLongStateOf(-1L) }

    // Gesture overlays
    var scrubPreviewMs by remember { mutableLongStateOf(-1L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }
    var doubleTapHint by remember { mutableStateOf<String?>(null) }
    var doubleTapToken by remember { mutableIntStateOf(0) }
    var brightnessLevel by remember { mutableFloatStateOf(-1f) }
    var volumeLevel by remember { mutableFloatStateOf(-1f) }
    var meterHideToken by remember { mutableIntStateOf(0) }

    // Sheets & panels
    var showSubtitleControls by remember { mutableStateOf(false) }
    var showTrimPanel by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showStreamInfoSheet by remember { mutableStateOf(false) }
    var showSubtitleFinderDialog by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var showTopOverflow by remember { mutableStateOf(false) }
    var isFunctionsMenuPinned by remember { mutableStateOf(false) }
    val functionsScrollState = rememberScrollState()
    var audioTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }

    // Advanced Video Engine State (Decoder mode, FFmpeg LGPL engine, stream telemetry, audio sync delay)
    val coroutineScope = rememberCoroutineScope()
    val ffmpegRuntime = remember { FfmpegVideoEngine.getRuntimeInfo() }
    var decoderMode by remember { mutableStateOf(DecoderMode.AUTO_FALLBACK) }
    var pendingRestorePosMs by remember { mutableLongStateOf(0L) }
    var pendingRestorePlay by remember { mutableStateOf(true) }
    var decoderFallbackNotice by remember { mutableStateOf<String?>(null) }
    var audioDelayMs by remember { mutableLongStateOf(0L) }
    var streamInfo by remember(current.id) { mutableStateOf(VideoStreamSnapshot()) }
    var detectedFps by remember(current.id) { mutableFloatStateOf(24f) }
    var originalMediaUri by remember(current.id) { mutableStateOf<Uri?>(null) }
    var ffprobeInfo by remember(current.id) { mutableStateOf<FfmpegProbeInfo?>(null) }
    var renderTuning by remember(current.id) { mutableStateOf(VideoRenderTuning()) }
    var appliedGpuTuning by remember(current.id) { mutableStateOf(VideoRenderTuning()) }
    var showRenderStudioSheet by remember { mutableStateOf(false) }
    var isFfmpegRendering by remember { mutableStateOf(false) }
    var ffmpegRenderProgress by remember { mutableFloatStateOf(0f) }
    var ffmpegRenderStatus by remember { mutableStateOf<String?>(null) }
    var ffmpegRenderActiveLabel by remember(current.id) { mutableStateOf<String?>(null) }
    var activeFfmpegSession by remember { mutableStateOf<FFmpegSession?>(null) }
    var ffmpegRenderJob by remember { mutableStateOf<Job?>(null) }
    var activeFfmpegExportSession by remember { mutableStateOf<FFmpegSession?>(null) }
    var frameCaptureNotice by remember { mutableStateOf<String?>(null) }

    // Subtitles & Timing Shift
    var rawSubtitleSourceFile by remember(current.id) { mutableStateOf(siblingSubtitles.firstOrNull()) }
    var subtitleUri by remember(current.id) {
        mutableStateOf(siblingSubtitles.firstOrNull()?.let { Uri.fromFile(it) })
    }
    var subtitleLabel by remember(current.id) {
        mutableStateOf(siblingSubtitles.firstOrNull()?.name ?: "")
    }
    var subtitlesEnabled by remember(current.id) { mutableStateOf(siblingSubtitles.isNotEmpty()) }
    var subtitleOffsetMs by remember(current.id) { mutableLongStateOf(0L) }
    var subtitleShiftStatus by remember(current.id) { mutableStateOf<String?>(null) }
    var subtitleBgStyleState by remember(current.id, subtitleBgStyle) { mutableStateOf(subtitleBgStyle) }
    var subtitleTextColorState by remember(current.id, subtitleTextColor) { mutableStateOf(subtitleTextColor) }

    // Online Subtitle Search State (API key kept strictly in memory)
    var openSubApiKey by remember { mutableStateOf("") }
    var subtitleSearchQuery by remember(current.id) {
        mutableStateOf(OnlineSubtitleClient.parseMediaQuery(current.name).title)
    }
    var subtitleSearchLang by remember { mutableStateOf("en") }
    var directSubtitleUrl by remember { mutableStateOf("") }
    var subtitleSearchResults by remember(current.id) { mutableStateOf<List<SubtitleSearchResult>>(emptyList()) }
    var isSearchingSubtitles by remember { mutableStateOf(false) }
    var subtitleSearchMessage by remember(current.id) { mutableStateOf<String?>(null) }

    // Clip / Trim Studio state
    var clipStartMs by remember(current.id) { mutableLongStateOf(0L) }
    var clipEndMs by remember(current.id) { mutableLongStateOf(0L) }
    var loopClipPreview by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportedClipFile by remember { mutableStateOf<File?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var activeTransformer by remember { mutableStateOf<Transformer?>(null) }

    var showSubtitleBrowser by remember { mutableStateOf(false) }

    // Save original window brightness & orientation so we restore on exit
    val originalBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
    val originalOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    DisposableEffect(Unit) {
        onDispose {
            activeTransformer?.cancel()
            ffmpegRenderJob?.cancel()
            activeFfmpegSession?.let { runCatching { FFmpegKit.cancel(it.sessionId) } }
            activeFfmpegExportSession?.let { runCatching { FFmpegKit.cancel(it.sessionId) } }
            activity?.let { act ->
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = act.window.attributes
                attrs.screenBrightness = originalBrightness
                act.window.attributes = attrs
                act.requestedOrientation = originalOrientation
            }
        }
    }

    // Keep screen awake strictly while video is actively playing; allow sleep on pause, end, or exit
    DisposableEffect(activity, isPlaying, keepScreenOnPref) {
        val win = activity?.window
        if (keepScreenOnPref && isPlaying) {
            win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun bumpHud() {
        controlsVisible = true
        hudTouchToken++
    }

    fun skipNext() {
        if (queue.isEmpty()) return
        onSaveResumePosition(current.id, positionMs, durationMs)
        when {
            currentIndex < queue.lastIndex -> currentIndex++
            repeatMode == VideoRepeatMode.ALL -> currentIndex = 0
        }
        bumpHud()
    }

    fun skipPrev() {
        if (positionMs > 4_000L) {
            positionMs = 0L
        } else if (queue.isNotEmpty()) {
            onSaveResumePosition(current.id, positionMs, durationMs)
            currentIndex = if (currentIndex > 0) currentIndex - 1 else queue.lastIndex
        }
        bumpHud()
    }

    // Resolve media URI for current playlist entry
    LaunchedEffect(current.id) {
        errorMsg = null
        mediaUri = null
        originalMediaUri = null
        ffprobeInfo = null
        ffmpegRenderActiveLabel = null
        when {
            current.backend == BackendType.SAF && current.uri != null -> {
                originalMediaUri = current.uri
                mediaUri = current.uri
            }
            current.backend == BackendType.LOCAL -> {
                val u = Uri.fromFile(File(current.path))
                originalMediaUri = u
                mediaUri = u
            }
            else -> onMaterialize(current, {
                val u = Uri.fromFile(it)
                originalMediaUri = u
                mediaUri = u
            }, { errorMsg = it })
        }
    }

    // Deep FFprobe stream inspection in background for accurate codec/bit-depth/interlace telemetry
    LaunchedEffect(originalMediaUri) {
        val src = originalMediaUri ?: return@LaunchedEffect
        ffprobeInfo = FfmpegVideoEngine.probeMedia(context, src)
    }

    @OptIn(UnstableApi::class)
    val eqProcessor = remember { TenBandEqAudioProcessor() }
    val activeDsp by AudioDspManager.activePreset.collectAsStateWithLifecycle()
    val dspEnabled by AudioDspManager.dspEnabled.collectAsStateWithLifecycle()
    val advancedDsp by AudioDspManager.advanced.collectAsStateWithLifecycle()
    var showDspSheet by remember { mutableStateOf(false) }

    LaunchedEffect(activeDsp, dspEnabled, advancedDsp) {
        if (dspEnabled) {
            eqProcessor.updateSettings(
                enabled = true,
                preampDb = activeDsp.preampDb,
                gainsDb = activeDsp.bandsDb,
                stereoWidth = advancedDsp.stereoWidth,
                tubeHarmonics = advancedDsp.tubeHarmonics,
                bassBoost = advancedDsp.bassBoost,
                reverbMix = advancedDsp.reverbMix,
                compressorAmount = advancedDsp.compressorAmount,
                crossfeedAmount = advancedDsp.crossfeedAmount,
                replayGainLinear = advancedDsp.replayGainLinear,
                loudnessNormEnabled = advancedDsp.loudnessNormEnabled,
                loudnessTargetLufs = advancedDsp.loudnessTargetLufs,
                monoFold = advancedDsp.monoFold,
                limiterEnabled = advancedDsp.limiterEnabled
            )
        } else {
            eqProcessor.updateSettings(false, 0f, emptyList())
        }
    }

    LaunchedEffect(audioDelayMs) {
        eqProcessor.updateAudioDelayMs(audioDelayMs.coerceAtLeast(0L))
    }

    // Decoder-aware ExoPlayer instance; rebuilds seamlessly at exact position when DecoderMode changes
    @OptIn(UnstableApi::class)
    val exoPlayer = remember(decoderMode) {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(ctx)
                .setAudioProcessors(arrayOf(eqProcessor))
                .setEnableFloatOutput(enableFloatOutput)
                .build()
        }.apply {
            setEnableDecoderFallback(decoderMode == DecoderMode.AUTO_FALLBACK)
            setMediaCodecSelector(buildDecoderAwareSelector(decoderMode))
            forceEnableMediaCodecAsynchronousQueueing()
            setAllowedVideoJoiningTimeMs(1_500L)
            setExtensionRendererMode(
                if (decoderMode == DecoderMode.SOFTWARE_ONLY) {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                } else {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                }
            )
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 8_000,
                /* maxBufferMs = */ 25_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(/* backBufferDurationMs = */ 5_000, /* retainBackBufferFromKeyframe = */ true)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .build()
            .apply {
                playWhenReady = pendingRestorePlay
            }
    }
    var hasAppliedGpuEffects by remember(exoPlayer) { mutableStateOf(false) }

    fun cancelFfmpegRender() {
        ffmpegRenderJob?.cancel()
        ffmpegRenderJob = null
        activeFfmpegSession?.let { runCatching { FFmpegKit.cancel(it.sessionId) } }
        activeFfmpegSession = null
        isFfmpegRendering = false
        ffmpegRenderStatus = null
    }

    fun restoreOriginalSource() {
        cancelFfmpegRender()
        val orig = originalMediaUri ?: return
        pendingRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        pendingRestorePlay = exoPlayer.playWhenReady
        renderTuning = VideoRenderTuning()
        appliedGpuTuning = VideoRenderTuning()
        ffmpegRenderActiveLabel = null
        mediaUri = orig
        if (decoderMode == DecoderMode.FFMPEG_ENGINE) {
            decoderMode = DecoderMode.AUTO_FALLBACK
        }
        decoderFallbackNotice = "Restored native Media3 playback"
    }

    fun launchFfmpegRenderPipeline(targetTuning: VideoRenderTuning, noticePrefix: String) {
        val src = originalMediaUri ?: mediaUri ?: return
        cancelFfmpegRender()
        renderTuning = targetTuning
        isFfmpegRendering = true
        ffmpegRenderProgress = 0.04f
        ffmpegRenderStatus = "$noticePrefix…"
        errorMsg = null
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(pendingRestorePosMs)
        val resumePlay = exoPlayer.playWhenReady || pendingRestorePlay

        ffmpegRenderJob = coroutineScope.launch {
            val res = FfmpegVideoEngine.renderMediaForPlayback(
                context = context,
                uri = src,
                cacheKey = current.id,
                durationHintMs = durationMs,
                tuning = targetTuning,
                probeInfo = ffprobeInfo,
                onProgress = { pct, status ->
                    ffmpegRenderProgress = pct
                    ffmpegRenderStatus = status
                },
                onSessionCreated = { session ->
                    activeFfmpegSession = session
                }
            )
            isFfmpegRendering = false
            activeFfmpegSession = null
            ffmpegRenderStatus = null
            res.onSuccess { rendered ->
                pendingRestorePosMs = resumePos
                pendingRestorePlay = resumePlay
                appliedGpuTuning = VideoRenderTuning() // Filters are already baked into FFmpeg output
                ffmpegRenderActiveLabel = rendered.modeDescription
                decoderMode = DecoderMode.FFMPEG_ENGINE
                mediaUri = Uri.fromFile(rendered.outputFile)
                decoderFallbackNotice = "$noticePrefix: ${rendered.modeDescription}"
            }.onFailure { err ->
                if (!err.message.orEmpty().contains("cancelled", ignoreCase = true)) {
                    errorMsg = "FFmpeg render failed: ${err.message ?: "Unsupported stream"}"
                }
            }
        }
    }

    fun captureCurrentFramePng() {
        val src = originalMediaUri ?: mediaUri ?: return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        coroutineScope.launch {
            clipsExportDir.mkdirs()
            val baseName = current.name.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val outPng = File(clipsExportDir, "${baseName}_frame_${pos}ms.png")
            val res = FfmpegVideoEngine.captureFramePng(
                context = context,
                uri = src,
                positionMs = pos,
                outputPngFile = outPng,
                tuning = if (ffmpegRenderActiveLabel != null) VideoRenderTuning() else appliedGpuTuning
            )
            res.onSuccess { saved ->
                frameCaptureNotice = "Frame saved: ${saved.name}"
                onClipExported(saved)
            }.onFailure { err ->
                frameCaptureNotice = err.message ?: "Frame capture failed"
            }
        }
    }

    fun switchDecoderMode(target: DecoderMode, notice: String? = null) {
        if (target == decoderMode && target != DecoderMode.FFMPEG_ENGINE) return
        if (target == DecoderMode.FFMPEG_ENGINE) {
            val compatTuning = if (renderTuning.preset == FfmpegRenderPreset.NATIVE_DIRECT) {
                renderTuning.copy(preset = FfmpegRenderPreset.COMPAT_REMUX)
            } else renderTuning
            launchFfmpegRenderPipeline(compatTuning, notice ?: "FFmpeg Engine")
            return
        }
        pendingRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        pendingRestorePlay = exoPlayer.playWhenReady
        decoderMode = target
        decoderFallbackNotice = notice
    }

    fun stepFrame(direction: Int) {
        val fps = detectedFps.coerceIn(10f, 120f)
        val frameMs = (1000f / fps).toLong().coerceAtLeast(8L)
        exoPlayer.pause()
        exoPlayer.setSeekParameters(SeekParameters.EXACT)
        val target = (exoPlayer.currentPosition + direction * frameMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
        exoPlayer.seekTo(target)
        positionMs = target
        doubleTapHint = if (direction > 0) "+1f (${frameMs}ms)" else "−1f (${frameMs}ms)"
        doubleTapToken++
        bumpHud()
    }

    fun applySubtitleShift(newOffsetMs: Long) {
        val clamped = newOffsetMs.coerceIn(-60_000L, 60_000L)
        subtitleOffsetMs = clamped
        val src = rawSubtitleSourceFile
        if (src == null || !src.exists()) {
            subtitleShiftStatus = "Timing shift requires a local or downloaded .srt/.vtt file"
            return
        }
        coroutineScope.launch {
            val out = File(context.cacheDir, "sub_shifted_${current.id.hashCode()}_${clamped}.${src.extension.ifBlank { "srt" }}")
            val res = OnlineSubtitleClient.shiftSubtitleFile(src, out, clamped)
            res.onSuccess { shiftedFile ->
                subtitleUri = Uri.fromFile(shiftedFile)
                subtitlesEnabled = true
                subtitleShiftStatus = "Subtitle timing: ${if (clamped >= 0) "+" else ""}${clamped} ms"
            }.onFailure { err ->
                subtitleShiftStatus = err.message ?: "Failed to shift subtitle timestamps"
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    onSaveResumePosition(current.id, durationMs, durationMs)
                    when {
                        repeatMode == VideoRepeatMode.ONE -> {
                            exoPlayer.seekTo(0L)
                            exoPlayer.play()
                        }
                        autoPlayNext && currentIndex < queue.lastIndex -> {
                            currentIndex++
                        }
                        autoPlayNext && repeatMode == VideoRepeatMode.ALL && queue.size > 1 -> {
                            currentIndex = 0
                        }
                        else -> {
                            isPlaying = false
                        }
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val foundAudio = mutableListOf<EmbeddedTrackOption>()
                val foundText = mutableListOf<EmbeddedTrackOption>()
                for (group in tracks.groups) {
                    when (group.type) {
                        C.TRACK_TYPE_AUDIO -> {
                            for (i in 0 until group.length) {
                                if (!group.isTrackSupported(i)) continue
                                foundAudio.add(
                                    EmbeddedTrackOption(
                                        group = group,
                                        trackIndex = i,
                                        label = buildTrackLabel(group, i, "Audio"),
                                        detail = buildTrackDetail(group, i),
                                        isSelected = group.isTrackSelected(i)
                                    )
                                )
                            }
                        }
                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                if (!group.isTrackSupported(i)) continue
                                foundText.add(
                                    EmbeddedTrackOption(
                                        group = group,
                                        trackIndex = i,
                                        label = buildTrackLabel(group, i, "Subtitle"),
                                        detail = buildTrackDetail(group, i),
                                        isSelected = group.isTrackSelected(i)
                                    )
                                )
                            }
                        }
                    }
                }
                audioTracks = foundAudio
                textTracks = foundText
            }

            override fun onPlayerError(error: PlaybackException) {
                // Multi-stage decoder fallback cascade including LGPL FFmpeg Compat recovery
                when (decoderMode) {
                    DecoderMode.HARDWARE_ONLY -> {
                        switchDecoderMode(
                            DecoderMode.AUTO_FALLBACK,
                            "Hardware decoder failed — retrying with Auto Fallback"
                        )
                    }
                    DecoderMode.AUTO_FALLBACK -> {
                        switchDecoderMode(
                            DecoderMode.SOFTWARE_ONLY,
                            "Auto decoder failed — falling back to Software decoder"
                        )
                    }
                    DecoderMode.SOFTWARE_ONLY -> {
                        if (!isFfmpegRendering && ffmpegRenderActiveLabel == null) {
                            launchFfmpegRenderPipeline(
                                VideoRenderTuning(preset = FfmpegRenderPreset.COMPAT_REMUX),
                                "FFmpeg Auto-Recovery"
                            )
                        } else {
                            errorMsg = "Playback error (${error.errorCodeName}): ${error.message ?: "Unsupported format"}"
                        }
                    }
                    DecoderMode.FFMPEG_ENGINE -> {
                        errorMsg = "Playback error (${error.errorCodeName}): ${error.message ?: "Unsupported format"}"
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            pendingRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            pendingRestorePlay = exoPlayer.playWhenReady
            onSaveResumePosition(current.id, exoPlayer.currentPosition, exoPlayer.duration)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Load MediaItem + optional subtitles + Media3 GPU VideoEffects + resume timestamp
    LaunchedEffect(
        exoPlayer,
        mediaUri,
        subtitleUri,
        subtitlesEnabled,
        appliedGpuTuning.brightness,
        appliedGpuTuning.contrast,
        appliedGpuTuning.saturation
    ) {
        val uri = mediaUri ?: return@LaunchedEffect
        val wasSameTrack = exoPlayer.currentMediaItem?.localConfiguration?.uri == uri
        val savedPos = when {
            wasSameTrack -> exoPlayer.currentPosition.coerceAtLeast(0L)
            pendingRestorePosMs > 0L -> pendingRestorePosMs
            else -> 0L
        }
        val wasPlaying = if (wasSameTrack) exoPlayer.playWhenReady else pendingRestorePlay
        pendingRestorePosMs = 0L

        val gpuEffects = if (ffmpegRenderActiveLabel == null) {
            buildList {
                if (abs(appliedGpuTuning.brightness) > 0.015f) {
                    add(Brightness(appliedGpuTuning.brightness.coerceIn(-0.8f, 0.8f)))
                }
                val contrastDelta = (appliedGpuTuning.contrast - 1f).coerceIn(-0.8f, 0.8f)
                if (abs(contrastDelta) > 0.02f) {
                    add(Contrast(contrastDelta))
                }
                val satDelta = ((appliedGpuTuning.saturation - 1f) * 100f).coerceIn(-100f, 100f)
                if (abs(satDelta) > 2f) {
                    add(HslAdjustment.Builder().adjustSaturation(satDelta).build())
                }
            }
        } else emptyList()
        if (gpuEffects.isNotEmpty() || hasAppliedGpuEffects) {
            runCatching { exoPlayer.setVideoEffects(gpuEffects) }
            hasAppliedGpuEffects = gpuEffects.isNotEmpty()
        }

        val builder = MediaItem.Builder().setUri(uri)
        val subUri = subtitleUri
        if (subtitlesEnabled && subUri != null) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(mimeTypeForSubtitle(subtitleLabel.ifBlank { subUri.toString() }))
                .setLanguage("en")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        exoPlayer.setMediaItem(builder.build(), savedPos)
        exoPlayer.setPlaybackSpeed(if (boostActive) 2f else speed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying

        if (!resumeApplied) {
            val resumeMs = onGetResumePosition(current.id)
            if (resumeMs >= 3_000L) {
                exoPlayer.seekTo(resumeMs)
                resumePromptMs = resumeMs
            }
            resumeApplied = true
        }
    }

    // Apply playback speed updates
    LaunchedEffect(speed, boostActive) {
        exoPlayer.setPlaybackSpeed(if (boostActive) 2f else speed)
    }

    // Restore fast CLOSEST_SYNC seeking once active playback resumes (frame-step uses EXACT)
    LaunchedEffect(exoPlayer, isPlaying) {
        if (isPlaying) {
            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }
    }

    // Never fade the functions menu while scrolling, pinned, or working inside any sheet/dialog
    val isAnyFunctionsMenuOpen = showSubtitleControls ||
        showTrimPanel ||
        showQueueSheet ||
        showSpeedSheet ||
        showTracksSheet ||
        showStreamInfoSheet ||
        showSubtitleFinderDialog ||
        showAddToPlaylistSheet ||
        showTopOverflow ||
        showRenderStudioSheet ||
        showDspSheet ||
        showSubtitleBrowser

    LaunchedEffect(functionsScrollState.isScrollInProgress) {
        if (functionsScrollState.isScrollInProgress) {
            isFunctionsMenuPinned = true
            bumpHud()
        }
    }

    // Auto-hide immersive HUD while playing only when the user isn't working in the functions menu
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        hudTouchToken,
        isAnyFunctionsMenuOpen,
        isFunctionsMenuPinned,
        functionsScrollState.isScrollInProgress,
        controlsLocked,
        scrubPreviewMs
    ) {
        if (
            controlsVisible &&
            isPlaying &&
            !isAnyFunctionsMenuOpen &&
            !isFunctionsMenuPinned &&
            !functionsScrollState.isScrollInProgress &&
            !controlsLocked &&
            scrubPreviewMs < 0L
        ) {
            delay(4500)
            controlsVisible = false
        }
    }

    // Hide transient double-tap hint pill
    LaunchedEffect(doubleTapToken) {
        if (doubleTapHint != null) {
            delay(650)
            doubleTapHint = null
        }
    }

    // Hide transient brightness/volume meter
    LaunchedEffect(meterHideToken) {
        if (brightnessLevel >= 0f || volumeLevel >= 0f) {
            delay(900)
            brightnessLevel = -1f
            volumeLevel = -1f
        }
    }

    // Hide resume toast pill automatically
    LaunchedEffect(resumePromptMs) {
        if (resumePromptMs > 0L) {
            delay(5000)
            resumePromptMs = 0L
        }
    }

    // Auto-dismiss frame capture pill
    LaunchedEffect(frameCaptureNotice) {
        if (frameCaptureNotice != null) {
            delay(3500)
            frameCaptureNotice = null
        }
    }

    // Poll position, duration, A-B loop, clip preview loop & periodic resume persistence
    LaunchedEffect(exoPlayer, loopClipPreview, clipStartMs, clipEndMs, abStartMs, abEndMs, current.id) {
        var tick = 0
        while (true) {
            if (scrubPreviewMs < 0L) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            if (dur > 0L) {
                durationMs = dur
                if (clipEndMs == 0L || clipEndMs > dur) {
                    clipEndMs = dur
                }
            }
            if (loopClipPreview && clipEndMs > clipStartMs + 200L && positionMs >= clipEndMs) {
                exoPlayer.seekTo(clipStartMs)
            } else if (abStartMs >= 0L && abEndMs > abStartMs + 300L && positionMs >= abEndMs) {
                exoPlayer.seekTo(abStartMs)
            }
            tick++
            val snapshotInterval = if (exoPlayer.isPlaying) 10 else 4
            if (tick % snapshotInterval == 0) {
                val vf = exoPlayer.videoFormat
                val af = exoPlayer.audioFormat
                val vc = exoPlayer.videoDecoderCounters
                val (hdrLbl, spaceLbl, rangeLbl) = describeHdrAndColor(vf?.colorInfo)
                val dvHint = vf?.codecs?.contains("dv", ignoreCase = true) == true ||
                    vf?.sampleMimeType?.contains("dolby-vision", ignoreCase = true) == true
                val finalHdr = if (dvHint) "Dolby Vision" else hdrLbl
                if (vf != null && vf.frameRate > 0f && detectedFps != vf.frameRate) detectedFps = vf.frameRate
                val nextSnapshot = VideoStreamSnapshot(
                    videoMime = vf?.sampleMimeType ?: "—",
                    videoCodecs = vf?.codecs ?: "—",
                    width = vf?.width?.takeIf { it > 0 } ?: videoWidth,
                    height = vf?.height?.takeIf { it > 0 } ?: videoHeight,
                    frameRate = vf?.frameRate?.takeIf { it > 0f } ?: detectedFps,
                    videoBitrateBps = vf?.bitrate ?: -1,
                    hdrLabel = finalHdr,
                    isHdr = finalHdr != "SDR",
                    colorSpace = spaceLbl,
                    colorRange = rangeLbl,
                    videoDecoderName = decoderMode.label + if (decoderMode == DecoderMode.SOFTWARE_ONLY) " (SW)" else " (HW/Auto)",
                    audioMime = af?.sampleMimeType ?: "—",
                    audioCodecs = af?.codecs ?: "—",
                    audioSampleRateHz = af?.sampleRate?.takeIf { it > 0 } ?: 0,
                    audioChannels = af?.channelCount?.takeIf { it > 0 } ?: 0,
                    audioBitrateBps = af?.bitrate ?: -1,
                    renderedFrames = vc?.renderedOutputBufferCount ?: 0,
                    droppedFrames = vc?.droppedBufferCount ?: 0
                )
                if (nextSnapshot != streamInfo) {
                    streamInfo = nextSnapshot
                }
            }
            if (tick % 30 == 0 && dur > 15_000L && exoPlayer.isPlaying) {
                onSaveResumePosition(current.id, positionMs, dur)
            }
            delay(if (exoPlayer.isPlaying) 100L else 500L)
        }
    }

    // Poll Media3 Transformer export progress
    LaunchedEffect(isExporting, activeTransformer) {
        val holder = ProgressHolder()
        val transformer = activeTransformer ?: return@LaunchedEffect
        while (isExporting) {
            val state = transformer.getProgress(holder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                exportProgress = (holder.progress / 100f).coerceIn(0f, 1f)
            }
            delay(200)
        }
    }

    fun startClipExport() {
        val srcUri = originalMediaUri ?: mediaUri ?: return
        if (clipEndMs <= clipStartMs + 250L) {
            exportError = "Select at least 0.25s clip range"
            return
        }
        exportError = null
        exportedClipFile = null
        isExporting = true
        exportProgress = 0f

        clipsExportDir.mkdirs()
        val baseName = current.name.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(clipsExportDir, "${baseName}_clip_${System.currentTimeMillis() % 10000}.mp4")

        val exportWithFfmpegFallback: () -> Unit = {
            coroutineScope.launch {
                val ffRes = FfmpegVideoEngine.exportClip(
                    context = context,
                    uri = srcUri,
                    outputFile = outFile,
                    startMs = clipStartMs,
                    endMs = clipEndMs,
                    tuning = if (ffmpegRenderActiveLabel != null) VideoRenderTuning() else renderTuning,
                    onProgress = { pct -> exportProgress = pct },
                    onSessionCreated = { activeFfmpegExportSession = it }
                )
                activeFfmpegExportSession = null
                isExporting = false
                ffRes.onSuccess { saved ->
                    exportProgress = 1f
                    exportedClipFile = saved
                    onClipExported(saved)
                }.onFailure { err ->
                    exportError = err.message ?: "Export failed"
                }
            }
        }

        // Use FFmpeg directly when FFmpeg enhancement filters or compat remux mode are active
        if (renderTuning.requiresFfmpegVideoTranscode || decoderMode == DecoderMode.FFMPEG_ENGINE) {
            exportWithFfmpegFallback()
            return
        }

        val clippedItem = MediaItem.Builder()
            .setUri(srcUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clipStartMs)
                    .setEndPositionMs(clipEndMs)
                    .build()
            )
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    isExporting = false
                    exportProgress = 1f
                    exportedClipFile = outFile
                    onClipExported(outFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    // Seamless FFmpeg export fallback for containers/codecs Media3 Transformer rejects
                    activeTransformer = null
                    exportProgress = 0.05f
                    exportWithFfmpegFallback()
                }
            })
            .build()

        activeTransformer = transformer
        transformer.start(EditedMediaItem.Builder(clippedItem).build(), outFile.absolutePath)
    }

    val isFavorite = current.id in favoriteIds
    val safeDuration = durationMs.coerceAtLeast(1L)

    LaunchedEffect(Unit) {
        runCatching { playerFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (ext.isAmoled) Color.Black else Color(0xFF04060A))
            .focusRequester(playerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (event.key == Key.Escape) {
                    when {
                        showTracksSheet -> showTracksSheet = false
                        showQueueSheet -> showQueueSheet = false
                        showSpeedSheet -> showSpeedSheet = false
                        showAddToPlaylistSheet -> showAddToPlaylistSheet = false
                        showSubtitleControls -> showSubtitleControls = false
                        showTrimPanel -> showTrimPanel = false
                        else -> onClose()
                    }
                    return@onPreviewKeyEvent true
                }
                if (showTracksSheet || showQueueSheet || showSpeedSheet || showAddToPlaylistSheet) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.Spacebar, Key.K -> {
                        val willPlay = !exoPlayer.isPlaying
                        if (willPlay) exoPlayer.play() else exoPlayer.pause()
                        doubleTapHint = if (willPlay) "Play" else "Pause"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.DirectionLeft -> {
                        val next = (exoPlayer.currentPosition - 5_000L).coerceAtLeast(0L)
                        exoPlayer.seekTo(next)
                        positionMs = next
                        doubleTapHint = "−5s"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.DirectionRight -> {
                        val next = (exoPlayer.currentPosition + 5_000L).coerceAtMost(safeDuration)
                        exoPlayer.seekTo(next)
                        positionMs = next
                        doubleTapHint = "+5s"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.J -> {
                        val next = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                        exoPlayer.seekTo(next)
                        positionMs = next
                        doubleTapHint = "−10s"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.L -> {
                        val next = (exoPlayer.currentPosition + 10_000L).coerceAtMost(safeDuration)
                        exoPlayer.seekTo(next)
                        positionMs = next
                        doubleTapHint = "+10s"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.DirectionUp -> {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = (maxVol / 15).coerceAtLeast(1)
                        val nextVol = (curVol + step).coerceIn(0, maxVol)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                        volumeLevel = nextVol.toFloat() / maxVol
                        meterHideToken++
                        true
                    }
                    Key.DirectionDown -> {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = (maxVol / 15).coerceAtLeast(1)
                        val nextVol = (curVol - step).coerceIn(0, maxVol)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                        volumeLevel = nextVol.toFloat() / maxVol
                        meterHideToken++
                        true
                    }
                    Key.M -> {
                        val nextMuted = !isMuted
                        isMuted = nextMuted
                        exoPlayer.volume = if (nextMuted) 0f else 1f
                        doubleTapHint = if (nextMuted) "Muted" else "Unmuted"
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.F -> {
                        val entries = VideoAspectMode.entries
                        aspectMode = entries[(aspectMode.ordinal + 1) % entries.size]
                        doubleTapHint = aspectMode.label
                        doubleTapToken++
                        bumpHud()
                        true
                    }
                    Key.S -> {
                        showTracksSheet = !showTracksSheet
                        bumpHud()
                        true
                    }
                    Key.N -> {
                        skipNext()
                        true
                    }
                    Key.P -> {
                        skipPrev()
                        true
                    }
                    Key.Comma -> {
                        stepFrame(-1)
                        true
                    }
                    Key.Period -> {
                        stepFrame(1)
                        true
                    }
                    Key.I -> {
                        showStreamInfoSheet = !showStreamInfoSheet
                        true
                    }
                    else -> false
                }
            }
    ) {
    val foldPosture = LocalFoldPosture.current
    val isFlexTabletop = foldPosture.isTabletop && !isInPipMode
    val flexTopFraction = if (isFlexTabletop) foldPosture.hingeFraction.coerceIn(0.38f, 0.62f) else 1f
    val flexBottomFraction = (1f - flexTopFraction).coerceIn(0.32f, 0.58f)

        // Video Surface + Modern Gesture Layer (upper half above horizontal hinge in Flex/Tabletop posture)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(flexTopFraction)
                .align(Alignment.TopCenter)
                .pointerInput(controlsLocked, safeDuration) {
                    if (controlsLocked) {
                        detectTapGestures(onTap = { bumpHud() })
                    } else {
                        detectTapGestures(
                            onTap = {
                                if (controlsVisible) controlsVisible = false else bumpHud()
                            },
                            onDoubleTap = { offset ->
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                if (offset.x < width * 0.45f) {
                                    val nextPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                    exoPlayer.seekTo(nextPos)
                                    positionMs = nextPos
                                    doubleTapHint = "−10s"
                                } else if (offset.x > width * 0.55f) {
                                    val nextPos = (exoPlayer.currentPosition + 10_000L).coerceAtMost(safeDuration)
                                    exoPlayer.seekTo(nextPos)
                                    positionMs = nextPos
                                    doubleTapHint = "+10s"
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    doubleTapHint = if (exoPlayer.isPlaying) "Play" else "Pause"
                                }
                                doubleTapToken++
                            },
                            onLongPress = {
                                boostActive = true
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (boostActive) boostActive = false
                            }
                        )
                    }
                }
                .pointerInput(controlsLocked, safeDuration) {
                    if (controlsLocked) return@pointerInput
                    var dragAxis = ActiveDragAxis.NONE
                    var startPosMs = 0L
                    var accumDx = 0f
                    var startBrightness = 0.5f
                    var startVolume = 0f
                    var isLeftSide = true
                    var accumDy = 0f
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

                    detectDragGestures(
                        onDragStart = { startOffset ->
                            boostActive = false
                            dragAxis = ActiveDragAxis.NONE
                            accumDx = 0f
                            accumDy = 0f
                            startPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            isLeftSide = startOffset.x < size.width * 0.5f
                            val winBright = activity?.window?.attributes?.screenBrightness ?: -1f
                            startBrightness = if (winBright in 0f..1f) winBright else 0.5f
                            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            accumDx += dragAmount.x
                            accumDy -= dragAmount.y
                            if (dragAxis == ActiveDragAxis.NONE) {
                                if (abs(accumDx) > 16f || abs(accumDy) > 16f) {
                                    dragAxis = when {
                                        abs(accumDx) > abs(accumDy) -> ActiveDragAxis.HORIZONTAL
                                        isLeftSide -> ActiveDragAxis.BRIGHTNESS
                                        else -> ActiveDragAxis.VOLUME
                                    }
                                }
                            }
                            when (dragAxis) {
                                ActiveDragAxis.HORIZONTAL -> {
                                    val totalW = size.width.toFloat().coerceAtLeast(1f)
                                    // Full-width drag covers up to 90s (or full duration if shorter)
                                    val spanMs = safeDuration.coerceAtMost(90_000L).toFloat()
                                    val delta = ((accumDx / totalW) * spanMs).toLong()
                                    scrubDeltaMs = delta
                                    scrubPreviewMs = (startPosMs + delta).coerceIn(0L, safeDuration)
                                }
                                ActiveDragAxis.BRIGHTNESS -> {
                                    val totalH = (size.height.toFloat() * 0.6f).coerceAtLeast(1f)
                                    val next = (startBrightness + accumDy / totalH).coerceIn(0.02f, 1f)
                                    brightnessLevel = next
                                    meterHideToken++
                                    activity?.let { act ->
                                        val attrs = act.window.attributes
                                        attrs.screenBrightness = next
                                        act.window.attributes = attrs
                                    }
                                }
                                ActiveDragAxis.VOLUME -> {
                                    val totalH = (size.height.toFloat() * 0.6f).coerceAtLeast(1f)
                                    val next = (startVolume + accumDy / totalH).coerceIn(0f, 1f)
                                    volumeLevel = next
                                    meterHideToken++
                                    val targetVol = (next * maxVol).toInt().coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                }
                                ActiveDragAxis.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (dragAxis == ActiveDragAxis.HORIZONTAL && scrubPreviewMs >= 0L) {
                                exoPlayer.seekTo(scrubPreviewMs)
                                positionMs = scrubPreviewMs
                            }
                            scrubPreviewMs = -1L
                            dragAxis = ActiveDragAxis.NONE
                        },
                        onDragCancel = {
                            scrubPreviewMs = -1L
                            dragAxis = ActiveDragAxis.NONE
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> Text(errorMsg ?: "Playback error", color = Color.White)
                mediaUri == null -> CircularProgressIndicator(color = Color.White)
                else -> AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = aspectMode.resizeMode
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            applySubtitleStyle(subtitleView, subtitleScale, subtitleBgStyleState, subtitleTextColorState)
                            keepScreenOn = keepScreenOnPref && isPlaying
                        }
                    },
                    update = { view ->
                        view.player = exoPlayer
                        view.resizeMode = aspectMode.resizeMode
                        view.keepScreenOn = keepScreenOnPref && isPlaying
                        applySubtitleStyle(view.subtitleView, subtitleScale, subtitleBgStyleState, subtitleTextColorState)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isBuffering && mediaUri != null) {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(44.dp))
            }

            // FFmpeg rendering progress banner
            AnimatedVisibility(
                visible = isFfmpegRendering && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, videoAccent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .width(280.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.MovieFilter, contentDescription = null, tint = videoAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    ffmpegRenderStatus ?: "FFmpeg Rendering…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { cancelFfmpegRender() },
                                modifier = Modifier.testTag("ffmpeg_cancel_render_btn")
                            ) {
                                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { ffmpegRenderProgress.coerceIn(0f, 1f) },
                            color = videoAccent,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Frame capture notification pill
            AnimatedVisibility(
                visible = frameCaptureNotice != null && !isInPipMode && !isFfmpegRendering,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable { frameCaptureNotice = null }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            frameCaptureNotice.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Decoder fallback banner (when ExoPlayer or FFmpeg recovers via fallback strategy)
            AnimatedVisibility(
                visible = decoderFallbackNotice != null && !isInPipMode && !isFfmpegRendering && frameCaptureNotice == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable { decoderFallbackNotice = null }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            decoderFallbackNotice.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2.0x Hold Speed Boost Pill
            AnimatedVisibility(
                visible = boostActive,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = if (decoderFallbackNotice != null) 98.dp else 60.dp)
            ) {
                Surface(color = Color.Black.copy(alpha = 0.72f), shape = RoundedCornerShape(50)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = badgeAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("2.0x Speed", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Floating Scrub-Seek Preview Pill
            AnimatedVisibility(
                visible = scrubPreviewMs >= 0L,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(style.cornerRadius)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = FileClassifier.formatDuration(scrubPreviewMs.coerceAtLeast(0L)),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = formatDeltaTime(scrubDeltaMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                            color = videoAccent
                        )
                    }
                }
            }

            // Double-Tap ±10s Pill
            AnimatedVisibility(
                visible = doubleTapHint != null && scrubPreviewMs < 0L,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(color = Color.Black.copy(alpha = 0.72f), shape = RoundedCornerShape(50)) {
                    Text(
                        text = doubleTapHint.orEmpty(),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }

            // Brightness / Volume Swipe Meters
            AnimatedVisibility(
                visible = brightnessLevel >= 0f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
            ) {
                GestureMeterPill(
                    icon = Icons.Rounded.BrightnessMedium,
                    label = "${(brightnessLevel * 100).toInt()}%",
                    progress = brightnessLevel.coerceIn(0f, 1f),
                    accentColor = videoAccent
                )
            }

            AnimatedVisibility(
                visible = volumeLevel >= 0f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 24.dp)
            ) {
                GestureMeterPill(
                    icon = if (volumeLevel <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "${(volumeLevel * 100).toInt()}%",
                    progress = volumeLevel.coerceIn(0f, 1f),
                    accentColor = videoAccent
                )
            }

            // Resumed Playback Pill
            AnimatedVisibility(
                visible = resumePromptMs > 0L && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, bottom = 148.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Resumed at ${FileClassifier.formatDuration(resumePromptMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = Color.White
                        )
                        TextButton(onClick = {
                            exoPlayer.seekTo(0L)
                            positionMs = 0L
                            resumePromptMs = 0L
                        }) {
                            Text("Start Over", color = videoAccent, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Touch-Lock Compact Unlock Button
        AnimatedVisibility(
            visible = controlsLocked && controlsVisible && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = CircleShape,
                modifier = Modifier.clip(CircleShape)
            ) {
                IconButton(
                    onClick = {
                        controlsLocked = false
                        bumpHud()
                    },
                    modifier = Modifier.testTag("video_unlock_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Unlock controls", tint = videoAccent)
                }
            }
        }

        // Top Immersive Gradient Header
        AnimatedVisibility(
            visible = controlsVisible && !controlsLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isSmallHeader = maxWidth < 380.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(hudPanelBg.copy(alpha = 0.90f), Color.Transparent)
                            )
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = if (isSmallHeader) 2.dp else 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            current.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildString {
                            if (queue.size > 1) append("${currentIndex + 1}/${queue.size} • ")
                            if (streamInfo.isHdr) append("${streamInfo.hdrLabel} • ")
                            if (decoderMode != DecoderMode.AUTO_FALLBACK) append("${decoderMode.label} • ")
                            if (audioDelayMs > 0L) append("A-Delay +${audioDelayMs}ms • ")
                            if (subtitlesEnabled && subtitleLabel.isNotBlank()) append("SUB: $subtitleLabel")
                            else append("${streamInfo.width}×${streamInfo.height} • ${String.format(Locale.US, "%.0f", streamInfo.frameRate)}fps")
                        }
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (subtitlesEnabled) videoAccent else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isSmallHeader) {
                        IconButton(onClick = { onToggleFavorite(current) }, modifier = Modifier.testTag("video_fav_btn")) {
                            Icon(
                                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFavorite) MaterialTheme.colorScheme.error else Color.White
                            )
                        }
                        IconButton(onClick = { showAddToPlaylistSheet = true }, modifier = Modifier.testTag("video_add_playlist_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Add to playlist", tint = Color.White)
                        }
                        IconButton(onClick = { onEnterPip(videoWidth, videoHeight) }, modifier = Modifier.testTag("video_pip_btn")) {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                        }
                    }
                    IconButton(onClick = { showQueueSheet = true }, modifier = Modifier.testTag("video_queue_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Video playlist", tint = Color.White)
                    }
                    if (isSmallHeader) {
                        Box {
                            IconButton(
                                onClick = { showTopOverflow = true },
                                modifier = Modifier.testTag("video_top_more_btn")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More video options", tint = Color.White)
                            }
                            DropdownMenu(expanded = showTopOverflow, onDismissRequest = { showTopOverflow = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (isFavorite) "Remove Favorite" else "Add to Favorites") },
                                    leadingIcon = {
                                        Icon(
                                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        showTopOverflow = false
                                        onToggleFavorite(current)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Playlist") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                    onClick = {
                                        showTopOverflow = false
                                        showAddToPlaylistSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Picture in Picture") },
                                    leadingIcon = { Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null) },
                                    onClick = {
                                        showTopOverflow = false
                                        onEnterPip(videoWidth, videoHeight)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Immersive Transport + Panels (stays open while working in functions menu or pinned)
        AnimatedVisibility(
            visible = !isInPipMode && (isFlexTabletop || (controlsVisible && !controlsLocked) || isAnyFunctionsMenuOpen || isFunctionsMenuPinned),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isSmallHud = maxWidth < 375.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isFlexTabletop) {
                                Modifier
                                    .fillMaxHeight(flexBottomFraction)
                                    .background(hudPanelBg)
                                    .padding(top = foldPosture.hingeGapDp.coerceAtLeast(8.dp))
                            } else {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f), hudPanelBg)
                                    )
                                )
                            }
                        )
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    if (isFlexTabletop) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                color = videoAccent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, videoAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "FLEX MODE • HANDS-FREE DECK",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                    color = videoAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    // Quick Utility Chips Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(functionsScrollState)
                            .padding(horizontal = if (isSmallHud) 8.dp else 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isSmallHud) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UtilityOverlayChip(
                            icon = if (isFunctionsMenuPinned) Icons.Rounded.PushPin else Icons.Rounded.Close,
                            label = if (isFunctionsMenuPinned) "Done" else "Keep Open",
                            active = isFunctionsMenuPinned,
                            accentColor = videoAccent,
                            onClick = {
                                if (isFunctionsMenuPinned) {
                                    isFunctionsMenuPinned = false
                                    controlsVisible = false
                                } else {
                                    isFunctionsMenuPinned = true
                                    bumpHud()
                                }
                            }
                        )
                        if (isSmallHud) {
                            UtilityOverlayChip(
                                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                label = if (isMuted) "Muted" else "Audio",
                                active = isMuted,
                                accentColor = videoAccent,
                                onClick = {
                                    val nextMuted = !isMuted
                                    isMuted = nextMuted
                                    exoPlayer.volume = if (nextMuted) 0f else 1f
                                    bumpHud()
                                }
                            )
                            UtilityOverlayChip(
                                icon = if (repeatMode == VideoRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                label = when (repeatMode) {
                                    VideoRepeatMode.OFF -> "Loop Off"
                                    VideoRepeatMode.ONE -> "Loop 1"
                                    VideoRepeatMode.ALL -> "Loop All"
                                },
                                active = repeatMode != VideoRepeatMode.OFF,
                                accentColor = videoAccent,
                                onClick = {
                                    val entries = VideoRepeatMode.entries
                                    repeatMode = entries[(repeatMode.ordinal + 1) % entries.size]
                                    bumpHud()
                                }
                            )
                        }
                        UtilityOverlayChip(
                        icon = Icons.Rounded.Audiotrack,
                        label = if (audioTracks.size > 1) "Tracks (${audioTracks.size})" else "Tracks",
                        active = audioTracks.size > 1 || textTracks.isNotEmpty(),
                        accentColor = videoAccent,
                        onClick = {
                            showTracksSheet = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = if (subtitlesEnabled) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff,
                        label = "Subs",
                        active = showSubtitleControls || subtitlesEnabled,
                        accentColor = videoAccent,
                        onClick = {
                            showSubtitleControls = !showSubtitleControls
                            if (showSubtitleControls) showTrimPanel = false
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.GraphicEq,
                        label = if (dspEnabled) "DSP: ${activeDsp.name.substringBefore(" ")}" else "DSP Off",
                        active = dspEnabled,
                        accentColor = videoAccent,
                        onClick = {
                            showDspSheet = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.MovieFilter,
                        label = when {
                            isFfmpegRendering -> "FFmpeg…"
                            ffmpegRenderActiveLabel != null -> "FFmpeg On"
                            appliedGpuTuning.hasVisualAdjustments -> "Render*"
                            else -> "FFmpeg Render"
                        },
                        active = isFfmpegRendering || ffmpegRenderActiveLabel != null || appliedGpuTuning.hasVisualAdjustments || decoderMode == DecoderMode.FFMPEG_ENGINE,
                        accentColor = videoAccent,
                        onClick = {
                            showRenderStudioSheet = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Frame",
                        active = false,
                        accentColor = videoAccent,
                        onClick = {
                            captureCurrentFramePng()
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Info,
                        label = if (streamInfo.isHdr) "${streamInfo.hdrLabel} • Info" else "Stream Info",
                        active = streamInfo.isHdr || decoderMode != DecoderMode.AUTO_FALLBACK || audioDelayMs > 0L,
                        accentColor = videoAccent,
                        onClick = {
                            showStreamInfoSheet = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Search,
                        label = "Find Subs",
                        active = false,
                        accentColor = videoAccent,
                        onClick = {
                            showSubtitleFinderDialog = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.ContentCut,
                        label = "Clip",
                        active = showTrimPanel,
                        accentColor = videoAccent,
                        onClick = {
                            showTrimPanel = !showTrimPanel
                            if (showTrimPanel) showSubtitleControls = false
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.AspectRatio,
                        label = aspectMode.label,
                        active = aspectMode != VideoAspectMode.FIT,
                        accentColor = videoAccent,
                        onClick = {
                            val entries = VideoAspectMode.entries
                            aspectMode = entries[(aspectMode.ordinal + 1) % entries.size]
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.ScreenRotation,
                        label = orientationPref.label,
                        active = orientationPref != OrientationPref.AUTO,
                        accentColor = videoAccent,
                        onClick = {
                            val entries = OrientationPref.entries
                            orientationPref = entries[(orientationPref.ordinal + 1) % entries.size]
                            activity?.requestedOrientation = orientationPref.androidMode
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Loop,
                        label = when {
                            abStartMs >= 0L && abEndMs > abStartMs -> "A-B On"
                            abStartMs >= 0L -> "Set B"
                            else -> "A-B"
                        },
                        active = abStartMs >= 0L,
                        accentColor = videoAccent,
                        onClick = {
                            when {
                                abStartMs < 0L -> abStartMs = positionMs
                                abEndMs < 0L && positionMs > abStartMs + 300L -> abEndMs = positionMs
                                else -> {
                                    abStartMs = -1L
                                    abEndMs = -1L
                                }
                            }
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Speed,
                        label = "${speed}x",
                        active = speed != 1f,
                        accentColor = videoAccent,
                        onClick = {
                            isFunctionsMenuPinned = true
                            showSpeedSheet = true
                            bumpHud()
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.LockOpen,
                        label = "Lock",
                        active = false,
                        accentColor = videoAccent,
                        onClick = {
                            controlsLocked = true
                            isFunctionsMenuPinned = false
                            showSubtitleControls = false
                            showTrimPanel = false
                            controlsVisible = false
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Edit,
                        label = "Tags",
                        active = false,
                        accentColor = videoAccent,
                        onClick = {
                            isFunctionsMenuPinned = true
                            bumpHud()
                            onEditMetadata(current)
                        }
                    )
                    UtilityOverlayChip(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        active = false,
                        accentColor = videoAccent,
                        onClick = {
                            isFunctionsMenuPinned = true
                            bumpHud()
                            onShare(current)
                        }
                    )
                }

                // Subtitle Controls Strip (up to 3.0x fine-grain scale + embedded/external track access)
                AnimatedVisibility(visible = showSubtitleControls) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(hudDrawerBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showSubtitleBrowser = true },
                                modifier = Modifier.testTag("load_subtitle_btn")
                            ) {
                                Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Load File", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showSubtitleFinderDialog = true },
                                modifier = Modifier.testTag("find_online_subtitle_btn")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Find Online / Match", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showTracksSheet = true },
                                modifier = Modifier.testTag("subtitle_tracks_btn")
                            ) {
                                Text("Embedded (${textTracks.size})", maxLines = 1)
                            }
                            FilterChip(
                                selected = subtitlesEnabled,
                                onClick = {
                                    val next = !subtitlesEnabled
                                    subtitlesEnabled = next
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !next)
                                        .build()
                                },
                                label = { Text(if (subtitlesEnabled) "On" else "Off") },
                                enabled = subtitleUri != null || textTracks.isNotEmpty()
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Subtitle Size (${String.format(Locale.US, "%.2fx", subtitleScale)})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = videoAccent
                            )
                            Text(
                                "Range 0.5x – 3.0x",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                        Slider(
                            value = subtitleScale.coerceIn(0.5f, 3.0f),
                            onValueChange = { onSubtitleScaleChange(it.coerceIn(0.5f, 3.0f)) },
                            valueRange = 0.5f..3.0f,
                            modifier = Modifier.testTag("subtitle_scale_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = videoAccent,
                                activeTrackColor = videoAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(0.75f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f).forEach { scale ->
                                FilterChip(
                                    selected = abs(subtitleScale - scale) < 0.06f,
                                    onClick = { onSubtitleScaleChange(scale) },
                                    label = { Text("${scale}x", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Subtitle Timing (${if (subtitleOffsetMs >= 0) "+" else ""}${subtitleOffsetMs} ms)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = videoAccent
                            )
                            subtitleShiftStatus?.let { msg ->
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NudgeChip("-1s") { applySubtitleShift(subtitleOffsetMs - 1000L) }
                            NudgeChip("-500ms") { applySubtitleShift(subtitleOffsetMs - 500L) }
                            NudgeChip("-100ms") { applySubtitleShift(subtitleOffsetMs - 100L) }
                            NudgeChip("Reset", accentColor = videoAccent) { applySubtitleShift(0L) }
                            NudgeChip("+100ms") { applySubtitleShift(subtitleOffsetMs + 100L) }
                            NudgeChip("+500ms") { applySubtitleShift(subtitleOffsetMs + 500L) }
                            NudgeChip("+1s") { applySubtitleShift(subtitleOffsetMs + 1000L) }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Subtitle Background Style",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = videoAccent
                            )
                            Text(
                                subtitleBgStyleState.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val bgStyles = listOf(
                                "GLASSY_DARK" to "Glassy Dark",
                                "GLASSY_LIGHT" to "Glassy Light",
                                "GLASSY_CYAN" to "Glassy Cyan",
                                "GLASSY_AMBER" to "Glassy Amber",
                                "SOLID_BLACK" to "Solid Black",
                                "TRANSLUCENT_BLACK" to "50% Black",
                                "TRANSPARENT" to "Transparent"
                            )
                            bgStyles.forEach { (key, label) ->
                                FilterChip(
                                    selected = subtitleBgStyleState == key,
                                    onClick = {
                                        subtitleBgStyleState = key
                                        onSubtitleBgStyleChange(key)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Subtitle Text Color",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = videoAccent
                            )
                            Text(
                                subtitleTextColorState.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val textColors = listOf(
                                "WHITE" to "White",
                                "YELLOW" to "Yellow",
                                "CYAN" to "Cyan",
                                "GREEN" to "Green",
                                "AMBER" to "Amber"
                            )
                            textColors.forEach { (key, label) ->
                                FilterChip(
                                    selected = subtitleTextColorState == key,
                                    onClick = {
                                        subtitleTextColorState = key
                                        onSubtitleTextColorChange(key)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        val previewBg = when (subtitleBgStyleState.uppercase()) {
                            "GLASSY_DARK" -> Color(15, 20, 28, 170)
                            "GLASSY_LIGHT" -> Color(240, 243, 250, 150)
                            "GLASSY_CYAN" -> Color(8, 30, 42, 165)
                            "GLASSY_AMBER" -> Color(42, 28, 10, 165)
                            "SOLID_BLACK" -> Color.Black
                            "TRANSLUCENT_BLACK" -> Color.Black.copy(alpha = 0.5f)
                            "TRANSPARENT" -> Color.Transparent
                            else -> Color(15, 20, 28, 170)
                        }
                        val previewText = when (subtitleTextColorState.uppercase()) {
                            "YELLOW" -> Color.Yellow
                            "CYAN" -> Color.Cyan
                            "GREEN" -> Color.Green
                            "AMBER" -> Color(0xFFFFBF00)
                            else -> Color.White
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(vertical = 8.dp, horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = previewBg,
                                shape = RoundedCornerShape(4.dp),
                                border = if (subtitleBgStyleState.startsWith("GLASSY")) BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)) else null
                            ) {
                                Text(
                                    text = "Preview: Subtitle text with editable background",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (15f * subtitleScale.coerceIn(0.7f, 1.5f)).sp
                                    ),
                                    color = previewText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Precision Video Clipping & Export Studio
                AnimatedVisibility(visible = showTrimPanel) {
                    val safeDurF = durationMs.coerceAtLeast(1000L).toFloat()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(hudDrawerBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "CLIP • ${formatPreciseTime(clipStartMs)} → ${formatPreciseTime(clipEndMs)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                color = badgeAccent
                            )
                            Text(
                                "Len: ${formatPreciseTime((clipEndMs - clipStartMs).coerceAtLeast(0L))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        RangeSlider(
                            value = clipStartMs.toFloat().coerceIn(0f, safeDurF)..clipEndMs.toFloat().coerceIn(0f, safeDurF),
                            onValueChange = { range ->
                                clipStartMs = range.start.toLong()
                                clipEndMs = range.endInclusive.toLong().coerceAtLeast(clipStartMs + 250L)
                                exoPlayer.seekTo(clipStartMs)
                            },
                            valueRange = 0f..safeDurF,
                            colors = SliderDefaults.colors(
                                thumbColor = videoAccent,
                                activeTrackColor = videoAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                            )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                NudgeChip("-0.5s") { clipStartMs = (clipStartMs - 500L).coerceAtLeast(0L) }
                                NudgeChip("IN", accentColor = videoAccent) { clipStartMs = positionMs.coerceAtMost((clipEndMs - 250L).coerceAtLeast(0L)) }
                                NudgeChip("+0.5s") { clipStartMs = (clipStartMs + 500L).coerceAtMost((clipEndMs - 250L).coerceAtLeast(0L)) }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                NudgeChip("-0.5s") { clipEndMs = (clipEndMs - 500L).coerceAtLeast(clipStartMs + 250L) }
                                NudgeChip("OUT", accentColor = videoAccent) { clipEndMs = positionMs.coerceAtLeast(clipStartMs + 250L) }
                                NudgeChip("+0.5s") { clipEndMs = (clipEndMs + 500L).coerceAtMost(durationMs) }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (isExporting) {
                            LinearProgressIndicator(
                                progress = { exportProgress },
                                color = progressAccent,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Exporting clip… ${(exportProgress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = badgeAccent)
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = loopClipPreview,
                                    onClick = {
                                        loopClipPreview = !loopClipPreview
                                        if (loopClipPreview) exoPlayer.seekTo(clipStartMs)
                                    },
                                    label = { Text("Loop", style = MaterialTheme.typography.labelSmall) }
                                )
                                Button(
                                    onClick = { startClipExport() },
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = videoAccent,
                                        contentColor = onVideoAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_clip_btn")
                                ) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export MP4 Clip")
                                }
                                exportedClipFile?.let { file ->
                                    OutlinedButton(onClick = { onShareFile(file) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share clip", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        exportError?.let { err ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        exportedClipFile?.let { file ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Saved: ${file.name}", style = MaterialTheme.typography.labelSmall, color = videoAccent)
                        }
                    }
                }

                // Scrubber & Transport Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isSmallHud) 10.dp else 14.dp, vertical = 6.dp)
                ) {
                    Slider(
                        value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = {
                            val target = (it * safeDuration).toLong()
                            positionMs = target
                            exoPlayer.seekTo(target)
                            bumpHud()
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = videoAccent,
                            activeTrackColor = progressAccent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            FileClassifier.formatDuration(positionMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Text(
                            "−${FileClassifier.formatDuration((durationMs - positionMs).coerceAtLeast(0L))} / ${FileClassifier.formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isSmallHud) {
                            IconButton(onClick = {
                                val nextMuted = !isMuted
                                isMuted = nextMuted
                                exoPlayer.volume = if (nextMuted) 0f else 1f
                                bumpHud()
                            }) {
                                Icon(
                                    if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_mute),
                                    tint = if (isMuted) videoAccent else Color.White
                                )
                            }
                        }
                        IconButton(onClick = { skipPrev() }, enabled = queue.size > 1 || positionMs > 4_000L) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous video", tint = Color.White)
                        }
                        IconButton(onClick = {
                            val next = (positionMs - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(next)
                            positionMs = next
                            bumpHud()
                        }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.cd_rewind), tint = Color.White)
                        }
                        IconButton(
                            onClick = { stepFrame(-1) },
                            modifier = Modifier.testTag("video_step_back_frame_btn")
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Previous frame", tint = videoAccent)
                        }
                        Surface(shape = CircleShape, color = videoAccent) {
                            IconButton(
                                onClick = {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    bumpHud()
                                },
                                modifier = Modifier
                                    .size(if (isSmallHud) 50.dp else 56.dp)
                                    .testTag("video_play_pause_btn")
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play_pause),
                                    tint = onVideoAccent,
                                    modifier = Modifier.size(if (isSmallHud) 26.dp else 30.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { stepFrame(1) },
                            modifier = Modifier.testTag("video_step_next_frame_btn")
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Next frame", tint = videoAccent)
                        }
                        IconButton(onClick = {
                            val next = (positionMs + 10_000L).coerceAtMost(safeDuration)
                            exoPlayer.seekTo(next)
                            positionMs = next
                            bumpHud()
                        }) {
                            Icon(Icons.Rounded.Forward10, contentDescription = stringResource(R.string.cd_forward), tint = Color.White)
                        }
                        IconButton(onClick = { skipNext() }, enabled = queue.size > 1) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next video", tint = Color.White)
                        }
                        if (!isSmallHud) {
                            IconButton(onClick = {
                                val entries = VideoRepeatMode.entries
                                repeatMode = entries[(repeatMode.ordinal + 1) % entries.size]
                                bumpHud()
                            }) {
                                Icon(
                                    if (repeatMode == VideoRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = "Repeat mode",
                                    tint = if (repeatMode == VideoRepeatMode.OFF) Color.White.copy(alpha = 0.55f) else videoAccent
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // Playback Speed Sheet
    if (showSpeedSheet) {
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Playback Speed", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f).forEach { s ->
                        FilterChip(
                            selected = speed == s,
                            onClick = {
                                speed = s
                                showSpeedSheet = false
                            },
                            label = { Text("${s}x") }
                        )
                    }
                }
            }
        }
    }

    // Video Playlist / Queue Sheet
    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Video Queue (${queue.size})", style = MaterialTheme.typography.headlineSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-next", style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = autoPlayNext, onCheckedChange = { autoPlayNext = it })
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        showQueueSheet = false
                        showAddToPlaylistSheet = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save Current Video to Playlist")
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    itemsIndexed(queue, key = { idx, item -> "${idx}_${item.id}" }) { idx, item ->
                        val active = idx == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    onSaveResumePosition(current.id, positionMs, durationMs)
                                    currentIndex = idx
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (active) Icons.Rounded.PlayArrow else Icons.Rounded.VideoFile,
                                contentDescription = null,
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    FileClassifier.formatBytes(item.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx > 0) {
                                IconButton(onClick = {
                                    val mutable = queue.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx - 1, moved)
                                    queue = mutable
                                    if (currentIndex == idx) currentIndex--
                                    else if (currentIndex == idx - 1) currentIndex++
                                }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < queue.lastIndex) {
                                IconButton(onClick = {
                                    val mutable = queue.toMutableList()
                                    val moved = mutable.removeAt(idx)
                                    mutable.add(idx + 1, moved)
                                    queue = mutable
                                    if (currentIndex == idx) currentIndex++
                                    else if (currentIndex == idx + 1) currentIndex--
                                }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (queue.size > 1) {
                                IconButton(onClick = {
                                    val mutable = queue.toMutableList()
                                    mutable.removeAt(idx)
                                    queue = mutable
                                    if (idx < currentIndex) currentIndex--
                                    else if (currentIndex >= mutable.size) currentIndex = mutable.lastIndex
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTracksSheet) {
        ModalBottomSheet(onDismissRequest = { showTracksSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Audio, Subtitles & Stream Info", style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "${current.extension.uppercase(Locale.ROOT).ifBlank { "MEDIA" }} • ${videoWidth}×${videoHeight} • ${FileClassifier.formatBytes(current.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            "Audio streams: ${audioTracks.size.coerceAtLeast(1)} • Embedded subs: ${textTracks.size} • Sidecar subs: ${siblingSubtitles.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("Audio Tracks & Languages", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                if (audioTracks.isEmpty()) {
                    Text("Default embedded audio stream", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    audioTracks.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val override = TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex)
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setOverrideForType(override)
                                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                        .build()
                                    showTracksSheet = false
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (option.isSelected) Icons.Rounded.Check else Icons.Rounded.Audiotrack,
                                contentDescription = null,
                                tint = if (option.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (option.isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                if (option.detail.isNotBlank()) {
                                    Text(
                                        option.detail,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Subtitle Tracks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            subtitlesEnabled = false
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                            showTracksSheet = false
                        }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (!subtitlesEnabled && textTracks.none { it.isSelected }) Icons.Rounded.Check else Icons.Rounded.SubtitlesOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Off", style = MaterialTheme.typography.bodyMedium)
                }
                textTracks.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val override = TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex)
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(override)
                                    .build()
                                subtitlesEnabled = true
                                showTracksSheet = false
                            }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (option.isSelected) Icons.Rounded.Check else Icons.Rounded.Subtitles,
                            contentDescription = null,
                            tint = if (option.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (option.isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (option.detail.isNotBlank()) {
                                Text(
                                    option.detail,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (siblingSubtitles.isNotEmpty()) {
                    siblingSubtitles.forEach { subFile ->
                        val activeSub = subtitlesEnabled && subtitleUri == Uri.fromFile(subFile)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    subtitleUri = Uri.fromFile(subFile)
                                    subtitleLabel = subFile.name
                                    subtitlesEnabled = true
                                    showTracksSheet = false
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (activeSub) Icons.Rounded.Check else Icons.Rounded.Subtitles,
                                contentDescription = null,
                                tint = if (activeSub) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Sidecar: ${subFile.name}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        showTracksSheet = false
                        showSubtitleBrowser = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Load External Subtitle (.srt / .vtt / .ass)")
                }
            }
        }
    }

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
                            "Audio DSP & Cinema Surround",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Synced with Music Player & Add-ons",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dspEnabled,
                        onCheckedChange = { AudioDspManager.toggleDsp(it) },
                        modifier = Modifier.testTag("video_dsp_master_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AudioDspManager.PRESETS, key = { it.id }) { preset ->
                        val isSelected = dspEnabled && activeDsp.id == preset.id
                        val badges = buildList {
                            if (preset.spatialStereoWidth > 1.01f) add("Spatial ${String.format(Locale.US, "%.0f%%", preset.spatialStereoWidth * 100)}")
                            if (preset.tubeHarmonics > 0.01f) add("Tube ${String.format(Locale.US, "%.0f%%", preset.tubeHarmonics * 100)}")
                            if (preset.preampDb != 0f) add("Preamp ${String.format(Locale.US, "%+.1fdB", preset.preampDb)}")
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
                                    showDspSheet = false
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
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

    if (showAddToPlaylistSheet) {
        AddToPlaylistSheet(
            title = "Add Video to Playlist",
            playlists = videoPlaylists,
            onSelectPlaylist = { pl ->
                onAddNodesToPlaylist(pl.id, listOf(current))
                showAddToPlaylistSheet = false
            },
            onCreateNew = { name ->
                onCreatePlaylist(name, listOf(current))
                showAddToPlaylistSheet = false
            },
            onDismiss = { showAddToPlaylistSheet = false }
        )
    }

    // Stream Info, HDR, Decoder Strategy & Audio Sync Delay Inspector
    if (showStreamInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showStreamInfoSheet = false }) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Stream Info & Decoder",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (streamInfo.isHdr) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                streamInfo.hdrLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (streamInfo.isHdr) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Video Stream", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text("MIME / Codec: ${streamInfo.videoMime} (${streamInfo.videoCodecs})", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                            Text("Resolution: ${streamInfo.width} × ${streamInfo.height} @ ${String.format(Locale.US, "%.2f", streamInfo.frameRate)} fps", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                            Text(
                                "Bitrate: ${if (streamInfo.videoBitrateBps > 0) "${streamInfo.videoBitrateBps / 1000} kbps" else "Variable / Unknown"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                            )
                            Text("Color Space / Range: ${streamInfo.colorSpace} • ${streamInfo.colorRange}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                            Text("Frames Rendered / Dropped: ${streamInfo.renderedFrames} / ${streamInfo.droppedFrames}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Audio Stream", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text("MIME / Codec: ${streamInfo.audioMime} (${streamInfo.audioCodecs})", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                            val chLabel = when (streamInfo.audioChannels) {
                                1 -> "Mono (1.0)"
                                2 -> "Stereo (2.0)"
                                6 -> "5.1 Surround"
                                8 -> "7.1 Surround"
                                0 -> "—"
                                else -> "${streamInfo.audioChannels} ch"
                            }
                            Text(
                                "Sample Rate / Channels: ${if (streamInfo.audioSampleRateHz > 0) "${streamInfo.audioSampleRateHz} Hz" else "—"} • $chLabel",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                            )
                            Text(
                                "Bitrate: ${if (streamInfo.audioBitrateBps > 0) "${streamInfo.audioBitrateBps / 1000} kbps" else "Variable / Unknown"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("FFmpeg 6.1 Engine (LGPL-3.0)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "Runtime: ${if (ffmpegRuntime.available) "Active (${ffmpegRuntime.ffmpegVersion})" else ffmpegRuntime.ffmpegVersion} • ${ffmpegRuntime.license}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                            )
                            ffprobeInfo?.let { probe ->
                                Text("Container: ${probe.formatName} • Video: ${probe.videoCodec}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                                Text(
                                    "Pixel Format: ${probe.pixelFormat} (${probe.bitDepth}-bit) • Scan: ${if (probe.isInterlaced) "Interlaced (${probe.fieldOrder})" else "Progressive"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                                )
                                Text("Audio: ${probe.audioCodec} • Sub Streams: ${probe.subtitleStreams}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono))
                                probe.compatibilityReason?.let { reason ->
                                    Text(reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                }
                            } ?: Text("Probing stream metadata via FFprobe…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ffmpegRenderActiveLabel?.let { activeLbl ->
                                Text("Active FFmpeg Render: $activeLbl", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Decoder Strategy", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                "Auto Fallback prefers hardware MediaCodec and recovers via Software or free-licensed LGPL FFmpeg if needed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DecoderMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = decoderMode == mode,
                                        onClick = { switchDecoderMode(mode, "Switched decoder to ${mode.label}") },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("decoder_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Audio Sync Delay", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(
                                    "+${audioDelayMs} ms",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Bold)
                                )
                            }
                            Slider(
                                value = audioDelayMs.toFloat(),
                                onValueChange = { audioDelayMs = it.toLong().coerceIn(0L, 2000L) },
                                valueRange = 0f..2000f,
                                modifier = Modifier.testTag("audio_delay_slider")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0L to "Reset", 50L to "+50ms", 100L to "+100ms", 250L to "+250ms", 500L to "+500ms", 1000L to "+1s").forEach { (ms, lbl) ->
                                    FilterChip(
                                        selected = audioDelayMs == ms,
                                        onClick = { audioDelayMs = ms },
                                        label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Text(
                                "Real-time PCM delay ring-buffer (0–2000 ms). Use Subtitle Timing in Subs drawer for negative audio offsets.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // FFmpeg Video Render & Enhancement Studio
    if (showRenderStudioSheet) {
        ModalBottomSheet(onDismissRequest = { showRenderStudioSheet = false }) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "FFmpeg Video Render Studio",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "${ffmpegRuntime.artifact} • ${ffmpegRuntime.license}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (ffmpegRenderActiveLabel != null || appliedGpuTuning.hasVisualAdjustments || renderTuning.hasVisualAdjustments) {
                            TextButton(
                                onClick = { restoreOriginalSource() },
                                modifier = Modifier.testTag("ffmpeg_reset_render_btn")
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }

                ffprobeInfo?.let { probe ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    "FFprobe: ${probe.formatName} • ${probe.videoCodec} (${probe.pixelFormat}, ${probe.bitDepth}-bit)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    "Audio: ${probe.audioCodec} • ${if (probe.isInterlaced) "Interlaced (${probe.fieldOrder})" else "Progressive"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                probe.compatibilityReason?.let { reason ->
                                    Text(reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Render Preset", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FfmpegRenderPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = renderTuning.preset == preset,
                                onClick = {
                                    val next = renderTuning.copy(
                                        preset = preset,
                                        deinterlace = preset == FfmpegRenderPreset.DEINTERLACE_YADIF || renderTuning.deinterlace
                                    )
                                    renderTuning = next
                                    if (preset == FfmpegRenderPreset.NATIVE_DIRECT && ffmpegRenderActiveLabel != null) {
                                        restoreOriginalSource()
                                    }
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("ffmpeg_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        renderTuning.preset.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Color, Contrast & Detail Tuning", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Brightness", style = MaterialTheme.typography.labelMedium)
                                Text(String.format(Locale.US, "%+.2f", renderTuning.brightness), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            }
                            Slider(
                                value = renderTuning.brightness,
                                onValueChange = { renderTuning = renderTuning.copy(brightness = it) },
                                onValueChangeFinished = { appliedGpuTuning = renderTuning },
                                valueRange = -0.35f..0.35f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Contrast", style = MaterialTheme.typography.labelMedium)
                                Text(String.format(Locale.US, "%.2fx", renderTuning.contrast), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            }
                            Slider(
                                value = renderTuning.contrast,
                                onValueChange = { renderTuning = renderTuning.copy(contrast = it) },
                                onValueChangeFinished = { appliedGpuTuning = renderTuning },
                                valueRange = 0.6f..1.6f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Saturation", style = MaterialTheme.typography.labelMedium)
                                Text(String.format(Locale.US, "%.2fx", renderTuning.saturation), style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            }
                            Slider(
                                value = renderTuning.saturation,
                                onValueChange = { renderTuning = renderTuning.copy(saturation = it) },
                                onValueChangeFinished = { appliedGpuTuning = renderTuning },
                                valueRange = 0.0f..1.8f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("FFmpeg Unsharp Detail", style = MaterialTheme.typography.labelMedium)
                                Text("${(renderTuning.sharpen * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono))
                            }
                            Slider(
                                value = renderTuning.sharpen,
                                onValueChange = { renderTuning = renderTuning.copy(sharpen = it) },
                                valueRange = 0f..1f
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("YADIF Field Deinterlace", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "Removes comb artifacts on interlaced streams via FFmpeg",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = renderTuning.deinterlace,
                                    onCheckedChange = { renderTuning = renderTuning.copy(deinterlace = it) }
                                )
                            }
                        }
                    }
                }

                item {
                    if (isFfmpegRendering) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { ffmpegRenderProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    ffmpegRenderStatus ?: "FFmpeg rendering…",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { cancelFfmpegRender() }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    appliedGpuTuning = renderTuning
                                    showRenderStudioSheet = false
                                    decoderFallbackNotice = "Applied live GPU color tuning"
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ffmpeg_gpu_preview_btn")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Live GPU", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val chosen = if (renderTuning.preset == FfmpegRenderPreset.NATIVE_DIRECT && !renderTuning.requiresFfmpegVideoTranscode) {
                                        renderTuning.copy(preset = FfmpegRenderPreset.COMPAT_REMUX)
                                    } else {
                                        renderTuning
                                    }
                                    showRenderStudioSheet = false
                                    launchFfmpegRenderPipeline(chosen, "FFmpeg Render")
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("ffmpeg_render_stream_btn")
                            ) {
                                Icon(Icons.Rounded.MovieFilter, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Render with FFmpeg", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    // Online Subtitle Search & Local Auto-Matching Dialog
    if (showSubtitleFinderDialog) {
        ModalBottomSheet(onDismissRequest = { showSubtitleFinderDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Find & Auto-Match Subtitles",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                OutlinedTextField(
                    value = subtitleSearchQuery,
                    onValueChange = { subtitleSearchQuery = it },
                    label = { Text("Title / Episode Query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = subtitleSearchLang,
                        onValueChange = { subtitleSearchLang = it.take(5) },
                        label = { Text("Lang") },
                        singleLine = true,
                        modifier = Modifier.width(88.dp)
                    )
                    OutlinedTextField(
                        value = openSubApiKey,
                        onValueChange = { openSubApiKey = it },
                        label = { Text("OpenSubtitles API Key (in-memory)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isSearchingSubtitles = true
                            subtitleSearchMessage = null
                            coroutineScope.launch {
                                val localFile = File(current.path)
                                val matches = if (localFile.exists()) {
                                    OnlineSubtitleClient.findBestLocalMatches(localFile)
                                } else emptyList()
                                subtitleSearchResults = matches
                                subtitleSearchMessage = if (matches.isEmpty()) {
                                    "No matching local subtitles found in sibling/Subtitles/Downloads folders."
                                } else {
                                    "Found ${matches.size} local match(es), sorted by score."
                                }
                                isSearchingSubtitles = false
                            }
                        },
                        enabled = !isSearchingSubtitles,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Auto-Match Local", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            isSearchingSubtitles = true
                            subtitleSearchMessage = null
                            coroutineScope.launch {
                                val res = OnlineSubtitleClient.searchOpenSubtitles(
                                    query = subtitleSearchQuery,
                                    language = subtitleSearchLang,
                                    apiKey = openSubApiKey,
                                    videoFile = File(current.path).takeIf { it.isFile }
                                )
                                res.onSuccess { list ->
                                    subtitleSearchResults = list
                                    subtitleSearchMessage = if (list.isEmpty()) "No online matches found." else "Found ${list.size} OpenSubtitles result(s)."
                                }.onFailure { err ->
                                    subtitleSearchMessage = err.message ?: "Online search failed."
                                }
                                isSearchingSubtitles = false
                            }
                        },
                        enabled = !isSearchingSubtitles,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Search Online", maxLines = 1)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = directSubtitleUrl,
                        onValueChange = { directSubtitleUrl = it },
                        label = { Text("Direct .srt / .vtt URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val url = directSubtitleUrl.trim()
                            if (url.isNotEmpty()) {
                                isSearchingSubtitles = true
                                coroutineScope.launch {
                                    val ext = url.substringAfterLast('.', "srt").takeWhile { it.isLetterOrDigit() }.ifBlank { "srt" }
                                    val dst = File(context.cacheDir, "sub_url_${System.currentTimeMillis()}.$ext")
                                    OnlineSubtitleClient.downloadSubtitleToFile(url, dst)
                                        .onSuccess { file ->
                                            rawSubtitleSourceFile = file
                                            subtitleOffsetMs = 0L
                                            subtitleUri = Uri.fromFile(file)
                                            subtitleLabel = url.substringAfterLast('/').ifBlank { file.name }
                                            subtitlesEnabled = true
                                            showSubtitleFinderDialog = false
                                        }
                                        .onFailure { err ->
                                            subtitleSearchMessage = err.message ?: "Download failed."
                                        }
                                    isSearchingSubtitles = false
                                }
                            }
                        },
                        enabled = !isSearchingSubtitles && directSubtitleUrl.isNotBlank()
                    ) {
                        Text("Load")
                    }
                }
                if (isSearchingSubtitles) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                subtitleSearchMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(subtitleSearchResults, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val local = item.localFile
                                    if (local != null) {
                                        rawSubtitleSourceFile = local
                                        subtitleOffsetMs = 0L
                                        subtitleUri = Uri.fromFile(local)
                                        subtitleLabel = local.name
                                        subtitlesEnabled = true
                                        showSubtitleFinderDialog = false
                                    } else if (item.fileId != null) {
                                        isSearchingSubtitles = true
                                        coroutineScope.launch {
                                            val dlUrlRes = OnlineSubtitleClient.requestOpenSubtitlesDownloadUrl(item.fileId, openSubApiKey)
                                            dlUrlRes.onSuccess { dlUrl ->
                                                val dst = File(context.cacheDir, "sub_os_${item.fileId}.srt")
                                                OnlineSubtitleClient.downloadSubtitleToFile(dlUrl, dst)
                                                    .onSuccess { file ->
                                                        rawSubtitleSourceFile = file
                                                        subtitleOffsetMs = 0L
                                                        subtitleUri = Uri.fromFile(file)
                                                        subtitleLabel = item.fileName
                                                        subtitlesEnabled = true
                                                        showSubtitleFinderDialog = false
                                                    }
                                                    .onFailure { subtitleSearchMessage = it.message ?: "Download failed." }
                                            }.onFailure { subtitleSearchMessage = it.message ?: "Failed to obtain download link." }
                                            isSearchingSubtitles = false
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.fileName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.source.label} • ${item.language} • ${item.format}" +
                                            if (item.releaseInfo.isNotBlank()) " • ${item.releaseInfo}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (item.matchScore >= 80) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        "${item.matchScore}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubtitleBrowser) {
        PaneVaultFileBrowserDialog(
            mode = PaneVaultBrowserMode.OPEN_FILE,
            title = "Load External Subtitle",
            subtitle = "Browse PaneVault storage for subtitle files",
            extensionFilter = listOf("srt", "ass", "ssa", "vtt", "sub"),
            filterLabel = "Subtitles",
            initialFolderPath = File(current.path).parent,
            onFilesSelected = { nodes ->
                showSubtitleBrowser = false
                val picked = nodes.firstOrNull() ?: return@PaneVaultFileBrowserDialog
                coroutineScope.launch {
                    val staged = stagePaneVaultNodeToFile(context, picked, "subtitles")
                    if (staged != null && staged.exists()) {
                        rawSubtitleSourceFile = staged
                        subtitleOffsetMs = 0L
                        subtitleUri = Uri.fromFile(staged)
                        subtitleLabel = picked.name
                        subtitlesEnabled = true
                        subtitleShiftStatus = null
                    }
                }
            },
            onDismiss = { showSubtitleBrowser = false }
        )
    }
}

@Composable
private fun UtilityOverlayChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = if (active) BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) accentColor else Color.White,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accentColor else Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GestureMeterPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    progress: Float,
    accentColor: Color
) {
    Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.width(64.dp),
                color = accentColor,
                trackColor = Color.White.copy(alpha = 0.25f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
private fun NudgeChip(
    label: String,
    accentColor: Color? = null,
    onClick: () -> Unit
) {
    val mono = LocalPaneVaultStyle.current.monoFontFamily
    Surface(
        color = accentColor?.copy(alpha = 0.24f) ?: Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono, fontWeight = if (accentColor != null) FontWeight.Bold else FontWeight.Normal),
            color = accentColor ?: Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
