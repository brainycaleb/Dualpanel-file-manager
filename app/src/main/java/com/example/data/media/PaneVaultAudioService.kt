package com.example.data.media

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.example.data.BackendType
import com.example.data.FileNode
import com.example.data.audio.AdvancedDspState
import com.example.data.audio.AudioDspManager
import com.example.data.audio.TenBandEqAudioProcessor
import com.example.data.ops.OperationLog
import java.util.ArrayDeque
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class RepeatCycle { OFF, ALL, ONE }

@Immutable
data class AudioPlaybackState(
    val hasActiveSession: Boolean = false,
    val queue: List<FileNode> = emptyList(),
    val trackIndex: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatCycle = RepeatCycle.ALL,
    val speed: Float = 1f,
    val playlistLabel: String = "",
    val crossfadeSeconds: Int = 0,
    val crossfadeActiveLabel: String? = null,
    val sleepRemainingLabel: String? = null,
    val sleepEndOfTrack: Boolean = false,
    val embeddedArt: Bitmap? = null,
    val currentTags: MediaTagData? = null,
    val gaplessEnabled: Boolean = true,
    val audioFormatInfo: String = ""
) {
    val currentTrack: FileNode?
        get() = queue.getOrNull(trackIndex) ?: queue.firstOrNull()

    fun toNowPlayingSnapshot(): NowPlayingSnapshot? {
        val current = currentTrack ?: return null
        if (!hasActiveSession) return null
        val title = currentTags?.title?.ifBlank { current.name.substringBeforeLast('.') }
            ?: current.name.substringBeforeLast('.')
        val subtitle = currentTags?.artist?.ifBlank { playlistLabel } ?: playlistLabel
        return NowPlayingSnapshot(
            title = title,
            subtitle = subtitle,
            items = queue,
            currentIndex = trackIndex,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            playlistLabel = playlistLabel
        )
    }
}

/**
 * Shared singleton controller that bridges ViewModel/Compose UI to the foreground
 * [PaneVaultAudioService] so music keeps playing with the screen off or while browsing files.
 */
object AudioPlaybackController {
    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    @Volatile
    private var activeService: PaneVaultAudioService? = null

    @Volatile
    var nodeMaterializer: (suspend (FileNode) -> Result<File>)? = null

    @Volatile
    var metadataReader: (suspend (FileNode) -> MediaTagData)? = null

    private val commandLock = Any()
    private val pendingCommands = ArrayDeque<PaneVaultAudioService.() -> Unit>()

    internal fun attachService(service: PaneVaultAudioService) {
        val toRun: List<PaneVaultAudioService.() -> Unit>
        synchronized(commandLock) {
            activeService = service
            toRun = pendingCommands.toList()
            pendingCommands.clear()
        }
        toRun.forEach { cmd ->
            runCatching { cmd.invoke(service) }
                .onFailure { OperationLog.error("AUDIO", "Failed running queued audio command", throwable = it, detail = it.message) }
        }
    }

    internal fun detachService(service: PaneVaultAudioService) {
        synchronized(commandLock) {
            if (activeService === service) activeService = null
        }
    }

    internal fun publish(transform: (AudioPlaybackState) -> AudioPlaybackState) {
        _state.update(transform)
    }

    private fun dispatch(context: Context, action: PaneVaultAudioService.() -> Unit) {
        val svc = synchronized(commandLock) {
            val current = activeService
            if (current == null) {
                pendingCommands.addLast(action)
                while (pendingCommands.size > 16) pendingCommands.removeFirst()
            }
            current
        }
        if (svc != null) {
            svc.action()
        } else {
            val intent = Intent(context.applicationContext, PaneVaultAudioService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                OperationLog.error("AUDIO", "Failed to start PaneVaultAudioService", throwable = err, detail = err.message)
            }
        }
    }

    fun playQueue(
        context: Context,
        items: List<FileNode>,
        initialIndex: Int,
        startShuffled: Boolean,
        playlistLabel: String,
        eqEnabled: Boolean,
        eqPreampDb: Float,
        eqBandsDb: List<Float>,
        crossfadeSeconds: Int,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f
    ) {
        if (items.isEmpty()) return
        dispatch(context) {
            applyEq(eqEnabled, eqPreampDb, eqBandsDb, stereoWidth, tubeHarmonics)
            setCrossfadeSeconds(crossfadeSeconds)
            startQueue(items, initialIndex, startShuffled, playlistLabel)
        }
    }

    fun togglePlayPause() = activeService?.togglePlayPause()
    fun skipNext() = activeService?.skipNext()
    fun skipPrevious() = activeService?.skipPrevious()
    fun seekTo(positionMs: Long) = activeService?.seekTo(positionMs)
    fun jumpTo(index: Int) = activeService?.jumpTo(index)
    fun moveQueueItem(from: Int, to: Int) = activeService?.moveQueueItem(from, to)
    fun moveToPlayNext(index: Int) = activeService?.moveToPlayNext(index)
    fun moveToEndOfQueue(index: Int) = activeService?.moveToEndOfQueue(index)
    fun removeQueueItem(index: Int) = activeService?.removeQueueItem(index)
    fun shuffleUpcoming() = activeService?.shuffleUpcoming()
    fun clearUpcoming() = activeService?.clearUpcoming()
    fun dedupeQueue() = activeService?.dedupeQueue()
    fun enqueueNext(
        context: Context,
        nodes: List<FileNode>,
        playlistLabel: String,
        eqEnabled: Boolean,
        eqPreampDb: Float,
        eqBandsDb: List<Float>,
        crossfadeSeconds: Int,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f
    ) {
        if (nodes.isEmpty()) return
        val current = _state.value
        if (!current.hasActiveSession || current.queue.isEmpty()) {
            playQueue(context, nodes, 0, false, playlistLabel, eqEnabled, eqPreampDb, eqBandsDb, crossfadeSeconds, stereoWidth, tubeHarmonics)
        } else {
            dispatch(context) { insertPlayNext(nodes) }
        }
    }
    fun enqueueLast(
        context: Context,
        nodes: List<FileNode>,
        playlistLabel: String,
        eqEnabled: Boolean,
        eqPreampDb: Float,
        eqBandsDb: List<Float>,
        crossfadeSeconds: Int,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f
    ) {
        if (nodes.isEmpty()) return
        val current = _state.value
        if (!current.hasActiveSession || current.queue.isEmpty()) {
            playQueue(context, nodes, 0, false, playlistLabel, eqEnabled, eqPreampDb, eqBandsDb, crossfadeSeconds, stereoWidth, tubeHarmonics)
        } else {
            dispatch(context) { appendToQueue(nodes) }
        }
    }
    fun toggleShuffle() = activeService?.toggleShuffle()
    fun cycleRepeat() = activeService?.cycleRepeat()
    fun setSpeed(speed: Float) = activeService?.setSpeed(speed)
    fun setSleepMinutes(minutes: Int) = activeService?.setSleepMinutes(minutes)
    fun setSleepEndOfTrack() = activeService?.setSleepEndOfTrack()
    fun updateEq(
        enabled: Boolean,
        preampDb: Float,
        bandsDb: List<Float>,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f
    ) = activeService?.applyEq(enabled, preampDb, bandsDb, stereoWidth, tubeHarmonics)
    fun updateCrossfade(seconds: Int) = activeService?.setCrossfadeSeconds(seconds)
    fun setGapless(enabled: Boolean) = activeService?.setGaplessEnabled(enabled)
    fun applyAdvancedDsp(adv: AdvancedDspState) = activeService?.applyAdvancedDsp(adv)
    fun refreshCurrentTags() = activeService?.reloadCurrentTrackTags()
    fun refreshCurrentArtwork() = activeService?.reloadCurrentArtwork()
    fun stopAndDismiss() = activeService?.stopPlaybackAndSelf()
}

@OptIn(UnstableApi::class)
class PaneVaultAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var eqProcessorA: TenBandEqAudioProcessor
    private lateinit var eqProcessorB: TenBandEqAudioProcessor
    private lateinit var playerA: ExoPlayer
    private lateinit var playerB: ExoPlayer
    private lateinit var mediaBridge: SystemMediaBridge

    private var activeDeckIsA = true
    private var isCrossfading = false
    private var crossfadeStartedAtMs = 0L
    private var duckScale = 1f
    private var crossfadeSeconds = 0
    private var gaplessEnabled = true
    private var isUsingGaplessQueue = false
    private var lastEqEnabled = true
    private var lastPreampDb = 0f
    private var lastBandsDb: List<Float> = List(10) { 0f }

    private var sleepEndAtMs = 0L
    private var sleepEndOfTrack = false
    private var pollJob: Job? = null
    private var loadTrackJob: Job? = null
    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        eqProcessorA = TenBandEqAudioProcessor()
        eqProcessorB = TenBandEqAudioProcessor()
        playerA = buildEqExoPlayer(this, eqProcessorA)
        playerB = buildEqExoPlayer(this, eqProcessorB)

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                val anyPlaying = playerA.isPlaying || playerB.isPlaying
                AudioPlaybackController.publish { it.copy(isPlaying = anyPlaying) }
                syncNotification()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    publishAudioFormat(activePlayer())
                }
                if (playbackState == Player.STATE_ENDED && !isCrossfading) {
                    if (sleepEndOfTrack) {
                        sleepEndOfTrack = false
                        pauseAll()
                        AudioPlaybackController.publish {
                            it.copy(sleepEndOfTrack = false, sleepRemainingLabel = null, isPlaying = false)
                        }
                        return
                    }
                    val snap = AudioPlaybackController.state.value
                    when (snap.repeatMode) {
                        RepeatCycle.ONE -> {
                            activePlayer().seekTo(0L)
                            activePlayer().play()
                        }
                        RepeatCycle.ALL -> if (snap.queue.size > 1 && !isUsingGaplessQueue) skipNext()
                        RepeatCycle.OFF -> if (snap.trackIndex < snap.queue.lastIndex && !isUsingGaplessQueue) skipNext()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val trackName = AudioPlaybackController.state.value.currentTrack?.name ?: "unknown"
                OperationLog.error(
                    "AUDIO",
                    "Playback error on $trackName",
                    throwable = error,
                    detail = "code=${error.errorCodeName} msg=${error.message.orEmpty()}"
                )
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    if (sleepEndOfTrack) {
                        sleepEndOfTrack = false
                        pauseAll()
                        AudioPlaybackController.publish {
                            it.copy(sleepEndOfTrack = false, sleepRemainingLabel = null, isPlaying = false)
                        }
                        return
                    }
                    AudioPlaybackController.publish { it.copy(positionMs = 0L) }
                } else if (isUsingGaplessQueue && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    if (sleepEndOfTrack) {
                        sleepEndOfTrack = false
                        pauseAll()
                        AudioPlaybackController.publish {
                            it.copy(sleepEndOfTrack = false, sleepRemainingLabel = null, isPlaying = false)
                        }
                        return
                    }
                    val nextIdx = activePlayer().currentMediaItemIndex
                    val snap = AudioPlaybackController.state.value
                    if (nextIdx in snap.queue.indices && nextIdx != snap.trackIndex) {
                        AudioPlaybackController.publish { it.copy(trackIndex = nextIdx, positionMs = 0L) }
                        reloadCurrentTrackTags()
                        reloadCurrentArtwork()
                    }
                }
                publishAudioFormat(activePlayer())
            }
        }
        playerA.addListener(listener)
        playerB.addListener(listener)

        mediaBridge = SystemMediaBridge(
            context = this,
            onPlayPause = { togglePlayPause() },
            onNext = { skipNext() },
            onPrevious = { skipPrevious() },
            onSeekTo = { seekTo(it) },
            onStop = { stopPlaybackAndSelf() },
            onPauseForNoisyOrFocusLoss = { pauseAll() },
            onDuckVolume = { scale ->
                duckScale = scale
                if (!isCrossfading) activePlayer().volume = scale
            }
        )
        mediaBridge.start()
        promoteForeground(mediaBridge.buildIdleNotification())
        AudioPlaybackController.attachService(this)
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isForegroundStarted) {
            promoteForeground(mediaBridge.buildIdleNotification())
        }
        return START_NOT_STICKY
    }

    private fun promoteForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    SystemMediaBridge.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(SystemMediaBridge.NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
        }.onFailure { err ->
            OperationLog.error("AUDIO", "startForeground failed in audio service", throwable = err, detail = err.message)
        }
    }

    private fun activePlayer(): ExoPlayer = if (activeDeckIsA) playerA else playerB
    private fun standbyPlayer(): ExoPlayer = if (activeDeckIsA) playerB else playerA

    fun applyEq(
        enabled: Boolean,
        preampDb: Float,
        bandsDb: List<Float>,
        stereoWidth: Float = 1.0f,
        tubeHarmonics: Float = 0.0f
    ) {
        lastEqEnabled = enabled
        lastPreampDb = preampDb
        lastBandsDb = bandsDb
        val adv = AudioDspManager.advanced.value
        eqProcessorA.updateSettings(
            enabled = enabled,
            preampDb = preampDb,
            gainsDb = bandsDb,
            stereoWidth = stereoWidth,
            tubeHarmonics = tubeHarmonics,
            bassBoost = adv.bassBoost,
            reverbMix = adv.reverbMix,
            compressorAmount = adv.compressorAmount,
            crossfeedAmount = adv.crossfeedAmount,
            replayGainLinear = adv.replayGainLinear,
            loudnessNormEnabled = adv.loudnessNormEnabled,
            loudnessTargetLufs = adv.loudnessTargetLufs,
            monoFold = adv.monoFold,
            limiterEnabled = adv.limiterEnabled
        )
        eqProcessorB.updateSettings(
            enabled = enabled,
            preampDb = preampDb,
            gainsDb = bandsDb,
            stereoWidth = stereoWidth,
            tubeHarmonics = tubeHarmonics,
            bassBoost = adv.bassBoost,
            reverbMix = adv.reverbMix,
            compressorAmount = adv.compressorAmount,
            crossfeedAmount = adv.crossfeedAmount,
            replayGainLinear = adv.replayGainLinear,
            loudnessNormEnabled = adv.loudnessNormEnabled,
            loudnessTargetLufs = adv.loudnessTargetLufs,
            monoFold = adv.monoFold,
            limiterEnabled = adv.limiterEnabled
        )
    }

    fun applyAdvancedDsp(adv: AdvancedDspState) {
        applyEq(lastEqEnabled, lastPreampDb, lastBandsDb, adv.stereoWidth, adv.tubeHarmonics)
    }

    fun setGaplessEnabled(enabled: Boolean) {
        gaplessEnabled = enabled
        AudioPlaybackController.publish { it.copy(gaplessEnabled = enabled) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        crossfadeSeconds = seconds.coerceIn(0, 30)
        AudioPlaybackController.publish { it.copy(crossfadeSeconds = crossfadeSeconds) }
    }

    private fun publishAudioFormat(player: ExoPlayer) {
        val fmt = player.audioFormat ?: return
        val codec = (fmt.sampleMimeType?.substringAfterLast('/') ?: fmt.codecs ?: "PCM")
            .uppercase(Locale.ROOT)
        val sr = if (fmt.sampleRate > 0) String.format(Locale.US, "%.1f kHz", fmt.sampleRate / 1000f) else null
        val ch = when (fmt.channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else null
        }
        val br = if (fmt.bitrate > 0) "${fmt.bitrate / 1000} kbps" else null
        val bitDepth = when (fmt.pcmEncoding) {
            androidx.media3.common.C.ENCODING_PCM_16BIT -> "16-bit"
            androidx.media3.common.C.ENCODING_PCM_24BIT -> "24-bit"
            androidx.media3.common.C.ENCODING_PCM_32BIT -> "32-bit"
            androidx.media3.common.C.ENCODING_PCM_FLOAT -> "32f"
            else -> null
        }
        val info = listOfNotNull(codec, sr, bitDepth, ch, br).joinToString(" • ")
        AudioPlaybackController.publish { it.copy(audioFormatInfo = info) }
    }

    fun startQueue(
        items: List<FileNode>,
        initialIndex: Int,
        startShuffled: Boolean,
        playlistLabel: String
    ) {
        val safeIdx = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val arranged = if (startShuffled && items.size > 1) {
            val picked = items[safeIdx]
            listOf(picked) + items.filterIndexed { i, _ -> i != safeIdx }.shuffled()
        } else {
            items
        }
        val startIndex = if (startShuffled) 0 else safeIdx
        isCrossfading = false
        standbyPlayer().stop()
        mediaBridge.requestAudioFocus()
        AudioPlaybackController.publish {
            it.copy(
                hasActiveSession = true,
                queue = arranged,
                trackIndex = startIndex,
                shuffleEnabled = startShuffled,
                playlistLabel = playlistLabel,
                crossfadeActiveLabel = null,
                positionMs = 0L,
                durationMs = 0L
            )
        }
        OperationLog.action(
            "AUDIO",
            "Started audio queue: $playlistLabel",
            "tracks=${arranged.size} startIndex=$startIndex shuffle=$startShuffled"
        )
        loadAndPlayCurrent()
    }

    private fun loadAndPlayCurrent() {
        val track = AudioPlaybackController.state.value.currentTrack ?: return
        loadTrackJob?.cancel()
        loadTrackJob = serviceScope.launch {
            val tags = AudioPlaybackController.metadataReader?.invoke(track)
            val art = withContext(Dispatchers.IO) { extractEmbeddedArt(this@PaneVaultAudioService, track) }
            AudioPlaybackController.publish {
                it.copy(currentTags = tags, embeddedArt = art)
            }
            val uri = resolveAudioUri(track) ?: run {
                AudioPlaybackController.nodeMaterializer?.invoke(track)?.getOrNull()?.let { Uri.fromFile(it) }
            }
            if (uri != null && !isCrossfading) {
                val active = activePlayer()
                val snap = AudioPlaybackController.state.value
                val useGapless = gaplessEnabled && crossfadeSeconds == 0 && snap.queue.size > 1
                if (useGapless) {
                    val mediaItems = snap.queue.mapNotNull { item ->
                        resolveAudioUri(item)?.let { MediaItem.fromUri(it) }
                    }
                    if (mediaItems.size == snap.queue.size) {
                        isUsingGaplessQueue = true
                        active.setMediaItems(mediaItems, snap.trackIndex.coerceIn(0, mediaItems.lastIndex), 0L)
                    } else {
                        isUsingGaplessQueue = false
                        active.setMediaItem(MediaItem.fromUri(uri))
                    }
                } else {
                    isUsingGaplessQueue = false
                    active.setMediaItem(MediaItem.fromUri(uri))
                }
                active.volume = duckScale
                active.repeatMode = when (snap.repeatMode) {
                    RepeatCycle.ONE -> Player.REPEAT_MODE_ONE
                    RepeatCycle.ALL -> if (isUsingGaplessQueue) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                    RepeatCycle.OFF -> Player.REPEAT_MODE_OFF
                }
                active.setPlaybackSpeed(snap.speed)
                active.prepare()
                active.playWhenReady = true
                syncNotification()
            }
        }
    }

    fun reloadCurrentTrackTags() {
        val track = AudioPlaybackController.state.value.currentTrack ?: return
        serviceScope.launch {
            val tags = AudioPlaybackController.metadataReader?.invoke(track)
            AudioPlaybackController.publish { it.copy(currentTags = tags) }
            syncNotification()
        }
    }

    fun reloadCurrentArtwork() {
        val track = AudioPlaybackController.state.value.currentTrack ?: return
        serviceScope.launch {
            val art = withContext(Dispatchers.IO) { extractEmbeddedArt(this@PaneVaultAudioService, track) }
            AudioPlaybackController.publish { it.copy(embeddedArt = art) }
            syncNotification()
        }
    }

    private fun pauseAll() {
        playerA.pause()
        playerB.pause()
        AudioPlaybackController.publish { it.copy(isPlaying = false) }
        syncNotification()
    }

    fun togglePlayPause() {
        val active = activePlayer()
        if (active.isPlaying || standbyPlayer().isPlaying) {
            pauseAll()
        } else {
            mediaBridge.requestAudioFocus()
            active.play()
            syncNotification()
        }
    }

    fun skipNext() {
        val snap = AudioPlaybackController.state.value
        if (snap.queue.isEmpty()) return
        isCrossfading = false
        standbyPlayer().stop()
        val nextIdx = (snap.trackIndex + 1) % snap.queue.size
        AudioPlaybackController.publish { it.copy(trackIndex = nextIdx, crossfadeActiveLabel = null) }
        loadAndPlayCurrent()
    }

    fun skipPrevious() {
        val snap = AudioPlaybackController.state.value
        if (activePlayer().currentPosition > 4_000L) {
            activePlayer().seekTo(0L)
            AudioPlaybackController.publish { it.copy(positionMs = 0L) }
            syncNotification()
            return
        }
        if (snap.queue.isEmpty()) return
        isCrossfading = false
        standbyPlayer().stop()
        val prevIdx = if (snap.trackIndex > 0) snap.trackIndex - 1 else snap.queue.lastIndex
        AudioPlaybackController.publish { it.copy(trackIndex = prevIdx, crossfadeActiveLabel = null) }
        loadAndPlayCurrent()
    }

    fun seekTo(positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        activePlayer().seekTo(safe)
        AudioPlaybackController.publish { it.copy(positionMs = safe) }
        syncNotification()
    }

    fun jumpTo(index: Int) {
        val snap = AudioPlaybackController.state.value
        if (index !in snap.queue.indices) return
        isCrossfading = false
        standbyPlayer().stop()
        AudioPlaybackController.publish { it.copy(trackIndex = index, crossfadeActiveLabel = null) }
        loadAndPlayCurrent()
    }

    fun moveQueueItem(from: Int, to: Int) {
        val prev = AudioPlaybackController.state.value
        if (from !in prev.queue.indices || to !in prev.queue.indices || from == to) return
        val mutable = prev.queue.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        val nextIdx = when (prev.trackIndex) {
            from -> to
            in (from + 1)..to -> prev.trackIndex - 1
            in to until from -> prev.trackIndex + 1
            else -> prev.trackIndex
        }
        AudioPlaybackController.publish { it.copy(queue = mutable, trackIndex = nextIdx) }
        if (isUsingGaplessQueue) {
            runCatching { activePlayer().moveMediaItem(from, to) }
                .onFailure { OperationLog.warn("AUDIO", "Gapless moveMediaItem fallback: ${it.message}") }
        }
    }

    fun removeQueueItem(index: Int) {
        val snap = AudioPlaybackController.state.value
        if (snap.queue.size <= 1 || index !in snap.queue.indices) return
        val removedCurrent = index == snap.trackIndex
        val mutable = snap.queue.toMutableList()
        mutable.removeAt(index)
        val nextIdx = when {
            index < snap.trackIndex -> snap.trackIndex - 1
            snap.trackIndex >= mutable.size -> mutable.lastIndex
            else -> snap.trackIndex
        }
        AudioPlaybackController.publish { it.copy(queue = mutable, trackIndex = nextIdx) }
        if (isUsingGaplessQueue && !removedCurrent) {
            runCatching { activePlayer().removeMediaItem(index) }
                .onFailure { OperationLog.warn("AUDIO", "Gapless removeMediaItem fallback: ${it.message}") }
        } else if (removedCurrent) {
            loadAndPlayCurrent()
        }
    }

    fun insertPlayNext(nodes: List<FileNode>) {
        if (nodes.isEmpty()) return
        val snap = AudioPlaybackController.state.value
        val insertAt = (snap.trackIndex + 1).coerceIn(0, snap.queue.size)
        val mutable = snap.queue.toMutableList()
        mutable.addAll(insertAt, nodes)
        AudioPlaybackController.publish { it.copy(queue = mutable) }
        if (isUsingGaplessQueue) {
            val items = nodes.mapNotNull { resolveAudioUri(it)?.let { u -> MediaItem.fromUri(u) } }
            if (items.size == nodes.size) {
                runCatching { activePlayer().addMediaItems(insertAt, items) }
                    .onFailure { isUsingGaplessQueue = false }
            } else {
                isUsingGaplessQueue = false
            }
        }
    }

    fun appendToQueue(nodes: List<FileNode>) {
        if (nodes.isEmpty()) return
        val snap = AudioPlaybackController.state.value
        val mutable = snap.queue + nodes
        AudioPlaybackController.publish { it.copy(queue = mutable) }
        if (isUsingGaplessQueue) {
            val items = nodes.mapNotNull { resolveAudioUri(it)?.let { u -> MediaItem.fromUri(u) } }
            if (items.size == nodes.size) {
                runCatching { activePlayer().addMediaItems(items) }
                    .onFailure { isUsingGaplessQueue = false }
            } else {
                isUsingGaplessQueue = false
            }
        }
    }

    fun moveToPlayNext(index: Int) {
        val snap = AudioPlaybackController.state.value
        if (index !in snap.queue.indices || index == snap.trackIndex) return
        val target = if (index < snap.trackIndex) snap.trackIndex else (snap.trackIndex + 1).coerceAtMost(snap.queue.lastIndex)
        moveQueueItem(index, target)
    }

    fun moveToEndOfQueue(index: Int) {
        val snap = AudioPlaybackController.state.value
        if (index !in snap.queue.indices || index == snap.queue.lastIndex) return
        moveQueueItem(index, snap.queue.lastIndex)
    }

    fun shuffleUpcoming() {
        val snap = AudioPlaybackController.state.value
        val split = snap.trackIndex + 1
        if (split >= snap.queue.lastIndex) return
        val head = snap.queue.take(split)
        val tail = snap.queue.drop(split).shuffled()
        val updated = head + tail
        AudioPlaybackController.publish { it.copy(queue = updated) }
        if (isUsingGaplessQueue) {
            syncActiveGaplessOrder(updated, snap.trackIndex)
        }
    }

    fun clearUpcoming() {
        val snap = AudioPlaybackController.state.value
        val split = (snap.trackIndex + 1).coerceAtMost(snap.queue.size)
        if (split >= snap.queue.size) return
        val kept = snap.queue.take(split)
        AudioPlaybackController.publish { it.copy(queue = kept) }
        if (isUsingGaplessQueue) {
            runCatching { activePlayer().removeMediaItems(split, activePlayer().mediaItemCount) }
                .onFailure { isUsingGaplessQueue = false }
        }
    }

    fun dedupeQueue() {
        val snap = AudioPlaybackController.state.value
        if (snap.queue.size <= 1) return
        val current = snap.currentTrack
        val seen = HashSet<String>()
        val result = ArrayList<FileNode>(snap.queue.size)
        var newIdx = 0
        snap.queue.forEachIndexed { idx, item ->
            if (idx == snap.trackIndex) {
                if (seen.add(item.id) || result.none { it.id == item.id }) {
                    newIdx = result.size
                    result.add(item)
                } else {
                    newIdx = result.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                }
            } else if (seen.add(item.id)) {
                result.add(item)
            }
        }
        if (result.size == snap.queue.size && current != null) return
        AudioPlaybackController.publish { it.copy(queue = result, trackIndex = newIdx.coerceIn(0, result.lastIndex)) }
        if (isUsingGaplessQueue) {
            syncActiveGaplessOrder(result, newIdx)
        }
    }

    fun toggleShuffle() {
        val snap = AudioPlaybackController.state.value
        if (snap.queue.size <= 1) {
            AudioPlaybackController.publish { it.copy(shuffleEnabled = !it.shuffleEnabled) }
            return
        }
        val current = snap.currentTrack ?: return
        val nextShuffled = !snap.shuffleEnabled
        val newQueue = if (nextShuffled) {
            val rest = snap.queue.filterIndexed { i, _ -> i != snap.trackIndex }.shuffled()
            listOf(current) + rest
        } else {
            snap.queue
        }
        val newIdx = if (nextShuffled) 0 else snap.trackIndex
        AudioPlaybackController.publish { it.copy(queue = newQueue, trackIndex = newIdx, shuffleEnabled = nextShuffled) }
        if (isUsingGaplessQueue && nextShuffled) {
            syncActiveGaplessOrder(newQueue, newIdx)
        }
    }

    private fun syncActiveGaplessOrder(queue: List<FileNode>, currentIndex: Int) {
        val active = activePlayer()
        val pos = active.currentPosition.coerceAtLeast(0L)
        val wasPlaying = active.playWhenReady
        val mediaItems = queue.mapNotNull { resolveAudioUri(it)?.let { u -> MediaItem.fromUri(u) } }
        if (mediaItems.size == queue.size) {
            runCatching {
                active.setMediaItems(mediaItems, currentIndex.coerceIn(0, mediaItems.lastIndex), pos)
                active.prepare()
                active.playWhenReady = wasPlaying
            }.onFailure {
                OperationLog.warn("AUDIO", "Failed syncing gapless queue after shuffle: ${it.message}")
            }
        } else {
            isUsingGaplessQueue = false
        }
    }

    fun cycleRepeat() {
        val currentMode = AudioPlaybackController.state.value.repeatMode
        val next = when (currentMode) {
            RepeatCycle.OFF -> RepeatCycle.ALL
            RepeatCycle.ALL -> RepeatCycle.ONE
            RepeatCycle.ONE -> RepeatCycle.OFF
        }
        activePlayer().repeatMode = when (next) {
            RepeatCycle.ONE -> Player.REPEAT_MODE_ONE
            RepeatCycle.ALL -> if (isUsingGaplessQueue) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            RepeatCycle.OFF -> Player.REPEAT_MODE_OFF
        }
        AudioPlaybackController.publish { it.copy(repeatMode = next) }
        OperationLog.info("AUDIO", "Repeat mode set to ${next.name}")
    }

    fun setSpeed(speed: Float) {
        activePlayer().setPlaybackSpeed(speed)
        standbyPlayer().setPlaybackSpeed(speed)
        AudioPlaybackController.publish { it.copy(speed = speed) }
    }

    fun setSleepMinutes(minutes: Int) {
        sleepEndOfTrack = false
        sleepEndAtMs = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        AudioPlaybackController.publish {
            it.copy(
                sleepEndOfTrack = false,
                sleepRemainingLabel = if (minutes > 0) "${minutes}m" else null
            )
        }
    }

    fun setSleepEndOfTrack() {
        sleepEndAtMs = 0L
        sleepEndOfTrack = true
        AudioPlaybackController.publish {
            it.copy(sleepEndOfTrack = true, sleepRemainingLabel = "End of track")
        }
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            var tick = 0
            while (true) {
                val snap = AudioPlaybackController.state.value
                val primary = activePlayer()
                val pos = primary.currentPosition.coerceAtLeast(0L)
                val dur = primary.duration.coerceAtLeast(0L)
                val playing = playerA.isPlaying || playerB.isPlaying

                // Sleep timer countdown
                var sleepLabel = snap.sleepRemainingLabel
                if (sleepEndAtMs > 0L) {
                    val left = sleepEndAtMs - System.currentTimeMillis()
                    if (left <= 0L) {
                        sleepEndAtMs = 0L
                        sleepLabel = null
                        pauseAll()
                    } else {
                        val min = left / 60_000L
                        val sec = (left % 60_000L) / 1000L
                        sleepLabel = "${min}:${sec.toString().padStart(2, '0')}"
                    }
                } else if (!sleepEndOfTrack) {
                    sleepLabel = null
                }

                // Dual-deck equal-power crossfade
                var cfLabel = snap.crossfadeActiveLabel
                val cfSec = crossfadeSeconds
                val hasNext = snap.queue.size > 1 && (snap.trackIndex < snap.queue.lastIndex || snap.repeatMode == RepeatCycle.ALL)
                if (cfSec > 0 && snap.repeatMode != RepeatCycle.ONE && hasNext && dur > (cfSec * 1000L + 4000L)) {
                    val remainingMs = dur - pos
                    if (!isCrossfading && primary.isPlaying && remainingMs in 300L..(cfSec * 1000L)) {
                        val nextIdx = (snap.trackIndex + 1) % snap.queue.size
                        val nextTrack = snap.queue[nextIdx]
                        val nextUri = resolveAudioUri(nextTrack)
                        if (nextUri != null) {
                            val secondary = standbyPlayer()
                            secondary.setMediaItem(MediaItem.fromUri(nextUri))
                            secondary.volume = 0f
                            secondary.setPlaybackSpeed(snap.speed)
                            secondary.prepare()
                            secondary.playWhenReady = true
                            isCrossfading = true
                            crossfadeStartedAtMs = System.currentTimeMillis()
                            cfLabel = "Crossfading → ${nextTrack.name.substringBeforeLast('.')}"
                        }
                    }
                }

                if (isCrossfading && cfSec > 0) {
                    val elapsed = (System.currentTimeMillis() - crossfadeStartedAtMs).toFloat()
                    val t = (elapsed / (cfSec * 1000f)).coerceIn(0f, 1f)
                    primary.volume = cos(t * PI / 2.0).toFloat() * duckScale
                    standbyPlayer().volume = sin(t * PI / 2.0).toFloat() * duckScale
                    if (t >= 1f) {
                        primary.stop()
                        primary.volume = duckScale
                        activeDeckIsA = !activeDeckIsA
                        isCrossfading = false
                        cfLabel = null
                        val nextIdx = (snap.trackIndex + 1) % snap.queue.size
                        AudioPlaybackController.publish { it.copy(trackIndex = nextIdx, crossfadeActiveLabel = null) }
                        reloadCurrentTrackTags()
                        reloadCurrentArtwork()
                        publishAudioFormat(activePlayer())
                    }
                }

                AudioPlaybackController.publish {
                    it.copy(
                        isPlaying = playing,
                        positionMs = pos,
                        durationMs = dur,
                        sleepRemainingLabel = sleepLabel,
                        crossfadeActiveLabel = cfLabel
                    )
                }

                tick++
                if (snap.hasActiveSession && tick % 5 == 0) {
                    syncNotification()
                }
                delay(160)
            }
        }
    }

    private fun syncNotification() {
        val snap = AudioPlaybackController.state.value
        val current = snap.currentTrack ?: return
        val displayTitle = snap.currentTags?.title?.ifBlank { current.name.substringBeforeLast('.') }
            ?: current.name.substringBeforeLast('.')
        val displayArtist = snap.currentTags?.artist?.ifBlank { snap.playlistLabel.ifBlank { "PaneVault Music" } }
            ?: snap.playlistLabel.ifBlank { "PaneVault Music" }
        val displayAlbum = snap.currentTags?.album.orEmpty()
        mediaBridge.updateState(
            title = displayTitle,
            artist = displayArtist,
            album = displayAlbum,
            isPlaying = snap.isPlaying,
            positionMs = snap.positionMs,
            durationMs = snap.durationMs,
            artwork = snap.embeddedArt
        )
    }

    fun stopPlaybackAndSelf() {
        loadTrackJob?.cancel()
        pollJob?.cancel()
        playerA.stop()
        playerB.stop()
        isCrossfading = false
        AudioPlaybackController.publish { AudioPlaybackState() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        loadTrackJob?.cancel()
        AudioPlaybackController.detachService(this)
        mediaBridge.release()
        playerA.release()
        playerB.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        @OptIn(UnstableApi::class)
        private fun buildEqExoPlayer(context: Context, processor: TenBandEqAudioProcessor): ExoPlayer {
            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    ctx: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink = DefaultAudioSink.Builder(ctx)
                    .setAudioProcessors(arrayOf(processor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .build()
            }
            return ExoPlayer.Builder(context, renderersFactory).build()
        }

        private fun resolveAudioUri(node: FileNode): Uri? = when {
            node.uri?.scheme?.equals("http", ignoreCase = true) == true ||
                node.uri?.scheme?.equals("https", ignoreCase = true) == true -> node.uri
            node.path.startsWith("http://", ignoreCase = true) ||
                node.path.startsWith("https://", ignoreCase = true) -> Uri.parse(node.path)
            node.backend == BackendType.SAF && node.uri != null -> node.uri
            node.backend == BackendType.LOCAL && File(node.path).exists() -> Uri.fromFile(File(node.path))
            else -> null
        }

        private fun extractEmbeddedArt(context: Context, node: FileNode): Bitmap? = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                when {
                    node.backend == BackendType.SAF && node.uri != null -> retriever.setDataSource(context, node.uri)
                    node.backend == BackendType.LOCAL && File(node.path).exists() -> retriever.setDataSource(node.path)
                    else -> return null
                }
                val bytes = retriever.embeddedPicture ?: return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sampleSize = 1
                val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxEdge / sampleSize > 512) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize.coerceAtLeast(1)
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }
}
