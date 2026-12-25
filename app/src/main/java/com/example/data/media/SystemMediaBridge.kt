package com.example.data.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Native Android 9.0+ MediaSession, Lockscreen/Notification controls, AudioFocus,
 * and headphone-unplug (ACTION_AUDIO_BECOMING_NOISY) bridge with zero extra dependencies.
 */
class SystemMediaBridge(
    private val context: Context,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onStop: () -> Unit = {},
    private val onPauseForNoisyOrFocusLoss: () -> Unit,
    private val onDuckVolume: (Float) -> Unit
) {
    companion object {
        const val CHANNEL_ID = "panevault_media_playback"
        const val NOTIFICATION_ID = 4071
        private const val ACTION_PREV = "com.aistudio.panevault.xktqrm.ACTION_PREV"
        private const val ACTION_PLAY_PAUSE = "com.aistudio.panevault.xktqrm.ACTION_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.aistudio.panevault.xktqrm.ACTION_NEXT"
        private const val ACTION_STOP = "com.aistudio.panevault.xktqrm.ACTION_STOP"
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private var mediaSession: MediaSession? = null
    private var focusRequest: AudioFocusRequest? = null
    private var receiverRegistered = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onPauseForNoisyOrFocusLoss()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> onDuckVolume(0.25f)
            AudioManager.AUDIOFOCUS_GAIN -> onDuckVolume(1f)
        }
    }

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> onPauseForNoisyOrFocusLoss()
                ACTION_PREV -> onPrevious()
                ACTION_PLAY_PAUSE -> onPlayPause()
                ACTION_NEXT -> onNext()
                ACTION_STOP -> onStop()
            }
        }
    }

    fun start() {
        ensureNotificationChannel()
        if (mediaSession == null) {
            mediaSession = MediaSession(context, "PaneVaultMedia").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = onPlayPause()
                    override fun onPause() = onPlayPause()
                    override fun onSkipToNext() = onNext()
                    override fun onSkipToPrevious() = onPrevious()
                    override fun onSeekTo(pos: Long) = this@SystemMediaBridge.onSeekTo(pos)
                    override fun onStop() = this@SystemMediaBridge.onStop()
                })
                isActive = true
            }
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                addAction(ACTION_PREV)
                addAction(ACTION_PLAY_PAUSE)
                addAction(ACTION_NEXT)
                addAction(ACTION_STOP)
            }
            ContextCompat.registerReceiver(context, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        requestAudioFocus()
    }

    fun requestAudioFocus(): Boolean {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun updateState(
        title: String,
        artist: String,
        album: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        artwork: Bitmap?
    ): Notification? {
        ensureNotificationChannel()
        val session = mediaSession ?: return null
        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
        }
        session.setMetadata(metaBuilder.build())

        val actions = PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_STOP
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    positionMs.coerceAtLeast(0L),
                    if (isPlaying) 1f else 0f
                )
                .build()
        )
        val notification = buildNotification(session, title, artist, isPlaying, artwork)
        if (canPostNotifications()) {
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
        return notification
    }

    fun buildIdleNotification(title: String = "PaneVault Audio", artist: String = "Ready"): Notification {
        ensureNotificationChannel()
        val session = mediaSession
        return if (session != null) {
            buildNotification(session, title, artist, false, null)
        } else {
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(artist)
                .setOngoing(false)
                .build()
        }
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun buildNotification(
        session: MediaSession,
        title: String,
        artist: String,
        isPlaying: Boolean,
        artwork: Bitmap?
    ): Notification {
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(context, 0, openIntent, piFlags)
        val prevPi = PendingIntent.getBroadcast(context, 1, Intent(ACTION_PREV).setPackage(context.packageName), piFlags)
        val playPausePi = PendingIntent.getBroadcast(context, 2, Intent(ACTION_PLAY_PAUSE).setPackage(context.packageName), piFlags)
        val nextPi = PendingIntent.getBroadcast(context, 3, Intent(ACTION_NEXT).setPackage(context.packageName), piFlags)
        val stopPi = PendingIntent.getBroadcast(context, 4, Intent(ACTION_STOP).setPackage(context.packageName), piFlags)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(artist.ifBlank { "PaneVault Media" })
            .setContentIntent(contentPi)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setDeleteIntent(stopPi)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Previous", prevPi).build())
            .addAction(
                Notification.Action.Builder(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    playPausePi
                ).build()
            )
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Next", nextPi).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi).build())
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        if (artwork != null) builder.setLargeIcon(artwork)
        return builder.build()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Media Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Lockscreen and notification media controls"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun release() {
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(actionReceiver) }
            receiverRegistered = false
        }
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
    }
}
