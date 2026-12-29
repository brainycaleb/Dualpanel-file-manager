package com.example.ui.media

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BackendType
import com.example.data.FileClassifier
import com.example.data.FileNode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalPaneVaultColors
import com.example.ui.theme.LocalPaneVaultStyle
import com.example.ui.theme.contrastingInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageGalleryViewer(
    items: List<FileNode>,
    initialIndex: Int,
    onMaterialize: (FileNode, (File) -> Unit, (String) -> Unit) -> Unit,
    onShare: (FileNode) -> Unit,
    onOpenWith: (FileNode) -> Unit,
    onInspectInfo: (FileNode) -> Unit = {},
    onEditMetadata: (FileNode) -> Unit = {},
    onCopyToOpposite: (FileNode) -> Unit = {},
    onMoveToOpposite: (FileNode) -> Unit = {},
    onRename: (FileNode) -> Unit = {},
    onDelete: (FileNode) -> Unit = {},
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
    val current = items[index]
    val scaleAnim = remember(index) { Animatable(1f) }
    val offsetXAnim = remember(index) { Animatable(0f) }
    val offsetYAnim = remember(index) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var rotation by remember(index) { mutableFloatStateOf(0f) }
    var resolvedModel by remember(index) { mutableStateOf<Any?>(null) }
    var errorMsg by remember(index) { mutableStateOf<String?>(null) }
    var showImageOptionsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(current.id) {
        errorMsg = null
        when {
            current.backend == BackendType.SAF && current.uri != null -> resolvedModel = current.uri
            current.backend == BackendType.LOCAL -> resolvedModel = File(current.path)
            else -> {
                resolvedModel = null
                onMaterialize(current, { resolvedModel = it }, { errorMsg = it })
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalPaneVaultColors.current.isAmoled) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        // Smooth animated double-tap zoom + pinch/pan + long-press options
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it }
                .pointerInput(index, containerSize) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            scope.launch {
                                val zoomSpec = spring<Float>(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                                if (scaleAnim.value > 1.25f) {
                                    launch { scaleAnim.animateTo(1f, zoomSpec) }
                                    launch { offsetXAnim.animateTo(0f, zoomSpec) }
                                    launch { offsetYAnim.animateTo(0f, zoomSpec) }
                                } else {
                                    val targetScale = 2.6f
                                    val cx = containerSize.width / 2f
                                    val cy = containerSize.height / 2f
                                    val targetDx = ((cx - tapOffset.x) * (targetScale - 1f))
                                        .coerceIn(-cx * (targetScale - 1f), cx * (targetScale - 1f))
                                    val targetDy = ((cy - tapOffset.y) * (targetScale - 1f))
                                        .coerceIn(-cy * (targetScale - 1f), cy * (targetScale - 1f))
                                    launch { scaleAnim.animateTo(targetScale, zoomSpec) }
                                    launch { offsetXAnim.animateTo(targetDx, zoomSpec) }
                                    launch { offsetYAnim.animateTo(targetDy, zoomSpec) }
                                }
                            }
                        },
                        onLongPress = {
                            showImageOptionsSheet = true
                        }
                    )
                }
                .pointerInput(index) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scope.launch {
                            val nextScale = (scaleAnim.value * zoom).coerceIn(1f, 5f)
                            scaleAnim.snapTo(nextScale)
                            if (nextScale > 1f) {
                                offsetXAnim.snapTo(offsetXAnim.value + pan.x)
                                offsetYAnim.snapTo(offsetYAnim.value + pan.y)
                            } else {
                                offsetXAnim.snapTo(0f)
                                offsetYAnim.snapTo(0f)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> Text(text = errorMsg ?: "Failed to load image", color = Color.White)
                resolvedModel == null -> CircularProgressIndicator(color = Color.White)
                else -> AsyncImage(
                    model = resolvedModel,
                    contentDescription = current.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scaleAnim.value,
                            scaleY = scaleAnim.value,
                            translationX = offsetXAnim.value,
                            translationY = offsetYAnim.value,
                            rotationZ = rotation
                        )
                )
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${index + 1}/${items.size} • ${FileClassifier.formatBytes(current.sizeBytes)} • ${(scaleAnim.value * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
            }
            IconButton(onClick = { rotation = (rotation + 90f) % 360f }) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = stringResource(R.string.cd_rotate), tint = Color.White)
            }
            IconButton(onClick = { onShare(current) }) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), tint = Color.White)
            }
            IconButton(onClick = { onOpenWith(current) }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = stringResource(R.string.action_open_with), tint = Color.White)
            }
        }

        // Bottom Gallery Controls
        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    IconButton(
                        onClick = { index = (index - 1 + items.size) % items.size },
                        modifier = Modifier.testTag("gallery_prev_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_previous), tint = Color.White)
                    }
                }
                Text(
                    text = "Double-tap zoom • Hold for options",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    IconButton(
                        onClick = { index = (index + 1) % items.size },
                        modifier = Modifier.testTag("gallery_next_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.cd_next), tint = Color.White)
                    }
                }
            }
        }
    }

    if (showImageOptionsSheet) {
        ModalBottomSheet(onDismissRequest = { showImageOptionsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(current.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${current.extension.uppercase()} • ${FileClassifier.formatBytes(current.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))

                val actions = listOf(
                    Triple(Icons.Rounded.Info, "EXIF & File Properties") { onInspectInfo(current) },
                    Triple(Icons.Rounded.Edit, "Edit Image Tags / EXIF") { onEditMetadata(current) },
                    Triple(Icons.AutoMirrored.Rounded.RotateRight, "Rotate 90° Right") { rotation = (rotation + 90f) % 360f },
                    Triple(Icons.Rounded.ZoomOutMap, "Reset Zoom & Rotation") {
                        scope.launch {
                            scaleAnim.animateTo(1f)
                            offsetXAnim.animateTo(0f)
                            offsetYAnim.animateTo(0f)
                        }
                        rotation = 0f
                    },
                    Triple(Icons.Rounded.FileCopy, "Copy to Opposite Pane") { onCopyToOpposite(current) },
                    Triple(Icons.AutoMirrored.Rounded.DriveFileMove, "Move to Opposite Pane") { onMoveToOpposite(current) },
                    Triple(Icons.Rounded.DriveFileRenameOutline, "Rename Image") { onRename(current) },
                    Triple(Icons.Rounded.Share, "Share Image") { onShare(current) },
                    Triple(Icons.AutoMirrored.Rounded.OpenInNew, "Open With (Wallpapers / Editors)") { onOpenWith(current) },
                    Triple(Icons.Rounded.Delete, "Delete Image") { onDelete(current) }
                )

                actions.forEach { (icon, label, action) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showImageOptionsSheet = false
                                action()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (label.startsWith("Delete")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (label.startsWith("Delete")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoPlayerViewer(
    node: FileNode,
    onMaterialize: (FileNode, (File) -> Unit, (String) -> Unit) -> Unit,
    onShare: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var mediaUri by remember(node.id) { mutableStateOf<Uri?>(null) }
    var errorMsg by remember(node.id) { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(node.id) {
        when {
            node.backend == BackendType.SAF && node.uri != null -> mediaUri = node.uri
            node.backend == BackendType.LOCAL -> mediaUri = Uri.fromFile(File(node.path))
            else -> onMaterialize(node, { mediaUri = Uri.fromFile(it) }, { errorMsg = it })
        }
    }

    val exoPlayer = remember(mediaUri) {
        mediaUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (exoPlayer != null) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(250)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalPaneVaultColors.current.isAmoled) Color.Black else MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Header
        val videoInk = MaterialTheme.colorScheme.onBackground
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = videoInk)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = videoInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FileClassifier.formatBytes(node.sizeBytes)} • Media3 ExoPlayer",
                    style = MaterialTheme.typography.labelSmall,
                    color = videoInk.copy(alpha = 0.7f)
                )
            }
            IconButton(onClick = { onShare(node) }) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), tint = videoInk)
            }
        }

        // Video Surface
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> Text(errorMsg ?: "Playback error", color = Color.White)
                exoPlayer == null -> CircularProgressIndicator(color = Color.White)
                else -> AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { it.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Custom Transport Controls
        val videoAccent = LocalPaneVaultColors.current.videoControlsAccent
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val safeDuration = durationMs.coerceAtLeast(1L)
            Slider(
                value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                onValueChange = { fraction ->
                    exoPlayer?.seekTo((fraction * safeDuration).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = videoAccent,
                    activeTrackColor = videoAccent
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FileClassifier.formatDuration(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Text(
                    text = FileClassifier.formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val nextMuted = !isMuted
                    isMuted = nextMuted
                    exoPlayer?.volume = if (nextMuted) 0f else 1f
                }) {
                    Icon(
                        if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.cd_mute),
                        tint = Color.White
                    )
                }
                IconButton(onClick = { exoPlayer?.seekTo((positionMs - 10_000L).coerceAtLeast(0L)) }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.cd_rewind), tint = Color.White)
                }
                Surface(
                    shape = CircleShape,
                    color = videoAccent
                ) {
                    IconButton(
                        onClick = {
                            if (exoPlayer == null) return@IconButton
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = contrastingInk(videoAccent),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                IconButton(onClick = { exoPlayer?.seekTo((positionMs + 10_000L).coerceAtMost(safeDuration)) }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = stringResource(R.string.cd_forward), tint = Color.White)
                }
                FilterChip(
                    selected = speed != 1f,
                    onClick = {
                        speed = when (speed) {
                            1f -> 1.5f
                            1.5f -> 2f
                            2f -> 0.5f
                            else -> 1f
                        }
                        exoPlayer?.setPlaybackSpeed(speed)
                    },
                    label = { Text("${speed}x", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
    }
}

@Composable
fun AudioPlayerViewer(
    items: List<FileNode>,
    initialIndex: Int,
    onMaterialize: (FileNode, (File) -> Unit, (String) -> Unit) -> Unit,
    onShare: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    var trackIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
    val current = items[trackIndex]
    var mediaUri by remember(current.id) { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var loopEnabled by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(current.id) {
        when {
            current.backend == BackendType.SAF && current.uri != null -> mediaUri = current.uri
            current.backend == BackendType.LOCAL -> mediaUri = Uri.fromFile(File(current.path))
            else -> onMaterialize(current, { mediaUri = Uri.fromFile(it) }, { })
        }
    }

    val exoPlayer = remember(mediaUri) {
        mediaUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (exoPlayer != null) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(180)
        }
    }

    val audioAccent = LocalPaneVaultColors.current.musicPlayerAccent
    val barA: Float
    val barB: Float
    val barC: Float
    if (isPlaying) {
        val pulseTransition = rememberInfiniteTransition(label = "eqPulse")
        val a by pulseTransition.animateFloat(0.25f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "a")
        val b by pulseTransition.animateFloat(0.9f, 0.3f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse), label = "b")
        val c by pulseTransition.animateFloat(0.4f, 0.95f, infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse), label = "c")
        barA = a
        barB = b
        barC = c
    } else {
        barA = 0.18f
        barB = 0.18f
        barC = 0.18f
    }

    val isAmoled = LocalPaneVaultColors.current.isAmoled
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isAmoled) {
                    Brush.verticalGradient(listOf(Color.Black, Color(0xFF050508), Color.Black))
                } else {
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.background
                        )
                    )
                }
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val audioInk = MaterialTheme.colorScheme.onBackground
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = audioInk)
            }
            Text(
                text = "AUDIO DECK • ${trackIndex + 1}/${items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = audioAccent
            )
            IconButton(onClick = { onShare(current) }) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), tint = audioInk)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(1f),
            shape = RoundedCornerShape((LocalPaneVaultStyle.current.cornerRadius * 1.6f).coerceIn(14.dp, 28.dp)),
            shadowElevation = 18.dp,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Image(
                painter = painterResource(R.drawable.audio_cover_default_1798106329335),
                contentDescription = current.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Live visualizer bars
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.height(28.dp)
        ) {
            val weights = listOf(barA, barB, barC, barA * 0.8f, barB * 0.9f, barC * 0.7f, barA)
            weights.forEach { h ->
                val activeH = if (isPlaying) h else 0.18f
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height((28f * activeH).dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(audioAccent)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = current.name.substringBeforeLast('.'),
            style = MaterialTheme.typography.headlineSmall,
            color = audioInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${current.extension.uppercase()} • ${FileClassifier.formatBytes(current.sizeBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = audioInk.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        val safeDur = durationMs.coerceAtLeast(1L)
        Slider(
            value = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
            onValueChange = { exoPlayer?.seekTo((it * safeDur).toLong()) },
            colors = SliderDefaults.colors(
                thumbColor = audioAccent,
                activeTrackColor = audioAccent
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(FileClassifier.formatDuration(positionMs), style = MaterialTheme.typography.labelSmall, color = audioInk.copy(alpha = 0.75f))
            Text(FileClassifier.formatDuration(durationMs), style = MaterialTheme.typography.labelSmall, color = audioInk.copy(alpha = 0.75f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                loopEnabled = !loopEnabled
                exoPlayer?.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }) {
                Icon(
                    if (loopEnabled) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = stringResource(R.string.cd_loop),
                    tint = if (loopEnabled) audioAccent else audioInk.copy(alpha = 0.7f)
                )
            }
            IconButton(
                onClick = { if (items.size > 1) trackIndex = (trackIndex - 1 + items.size) % items.size },
                enabled = items.size > 1
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.cd_previous), tint = audioInk, modifier = Modifier.size(32.dp))
            }
            Surface(shape = CircleShape, color = audioAccent) {
                IconButton(
                    onClick = {
                        if (exoPlayer == null) return@IconButton
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        tint = contrastingInk(audioAccent),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            IconButton(
                onClick = { if (items.size > 1) trackIndex = (trackIndex + 1) % items.size },
                enabled = items.size > 1
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = audioInk, modifier = Modifier.size(32.dp))
            }
            FilterChip(
                selected = speed != 1f,
                onClick = {
                    speed = when (speed) {
                        1f -> 1.25f
                        1.25f -> 1.5f
                        1.5f -> 2f
                        else -> 1f
                    }
                    exoPlayer?.setPlaybackSpeed(speed)
                },
                label = { Text("${speed}x", style = MaterialTheme.typography.labelSmall) }
            )
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
fun PdfDocumentViewer(
    node: FileNode,
    onMaterialize: (FileNode, (File) -> Unit, (String) -> Unit) -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    var localFile by remember(node.id) { mutableStateOf<File?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scaleAnim = remember(pageIndex) { Animatable(1f) }
    val offsetXAnim = remember(pageIndex) { Animatable(0f) }
    val offsetYAnim = remember(pageIndex) { Animatable(0f) }
    val scope = rememberCoroutineScope()

    DisposableEffect(node.id) {
        onDispose { pageBitmap = null }
    }

    LaunchedEffect(node.id) {
        onMaterialize(node, { localFile = it }, { errorMsg = it })
    }

    LaunchedEffect(localFile, pageIndex) {
        val file = localFile ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        pageCount = renderer.pageCount
                        if (renderer.pageCount > 0) {
                            val clamped = pageIndex.coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(clamped).use { page ->
                                val maxEdge = 1440f
                                val rawW = (page.width * 2f).coerceAtLeast(1f)
                                val rawH = (page.height * 2f).coerceAtLeast(1f)
                                val scale = (maxEdge / maxOf(rawW, rawH)).coerceAtMost(1f)
                                val bmp = Bitmap.createBitmap(
                                    (rawW * scale).toInt().coerceAtLeast(1),
                                    (rawH * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                pageBitmap = bmp
                            }
                        }
                    }
                }
            }.onFailure { errorMsg = it.message ?: "Failed to render PDF" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("viewer_close_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(node.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (pageCount > 0) {
                        "Page ${pageIndex + 1} of $pageCount • ${(scaleAnim.value * 100).toInt()}%"
                    } else "PDF Document",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (scaleAnim.value > 1.05f) {
                IconButton(onClick = {
                    scope.launch {
                        scaleAnim.animateTo(1f)
                        offsetXAnim.animateTo(0f)
                        offsetYAnim.animateTo(0f)
                    }
                }) {
                    Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Reset zoom")
                }
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
                .pointerInput(pageIndex) {
                    detectTapGestures(
                        onDoubleTap = {
                            scope.launch {
                                val spec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                                if (scaleAnim.value > 1.25f) {
                                    launch { scaleAnim.animateTo(1f, spec) }
                                    launch { offsetXAnim.animateTo(0f, spec) }
                                    launch { offsetYAnim.animateTo(0f, spec) }
                                } else {
                                    launch { scaleAnim.animateTo(2.2f, spec) }
                                }
                            }
                        }
                    )
                }
                .pointerInput(pageIndex) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scope.launch {
                            val nextScale = (scaleAnim.value * zoom).coerceIn(1f, 5f)
                            scaleAnim.snapTo(nextScale)
                            if (nextScale > 1f) {
                                offsetXAnim.snapTo(offsetXAnim.value + pan.x)
                                offsetYAnim.snapTo(offsetYAnim.value + pan.y)
                            } else {
                                offsetXAnim.snapTo(0f)
                                offsetYAnim.snapTo(0f)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> Text(errorMsg ?: "PDF error", color = MaterialTheme.colorScheme.error)
                pageBitmap == null -> CircularProgressIndicator()
                else -> pageBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .graphicsLayer(
                                scaleX = scaleAnim.value,
                                scaleY = scaleAnim.value,
                                translationX = offsetXAnim.value,
                                translationY = offsetYAnim.value
                            )
                    )
                }
            }
        }

        if (pageCount > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                    enabled = pageIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_previous))
                }
                Text("Page ${pageIndex + 1} / $pageCount • Pinch to zoom", style = MaterialTheme.typography.labelLarge)
                IconButton(
                    onClick = { pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1) },
                    enabled = pageIndex < pageCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.cd_next))
                }
            }
        }
    }
}

