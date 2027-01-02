package com.vibemusic.app.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vibemusic.app.MainActivity
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.widget.VibeWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future

class PlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private lateinit var prefs: AppPreferences
    private lateinit var audioManager: AudioManager
    private lateinit var db: AppDatabase
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastConnectedExternalKey: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var transitionWakeLock: PowerManager.WakeLock? = null
    private val backgroundRecoveryPolicy = BackgroundPlaybackRecoveryPolicy()
    private var pendingErrorSkipRunnable: Runnable? = null

    private fun acquireTransitionWakeLock(timeoutMs: Long = 15_000L) {
        runCatching {
            val wl = transitionWakeLock ?: run {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VibeMusic::TrackTransition").apply {
                    setReferenceCounted(false)
                    transitionWakeLock = this
                }
            }
            wl.acquire(timeoutMs)
        }
    }

    private fun releaseTransitionWakeLock() {
        runCatching {
            val wl = transitionWakeLock ?: return
            if (wl.isHeld) wl.release()
        }
    }

    private fun cancelPendingErrorSkip() {
        pendingErrorSkipRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingErrorSkipRunnable = null
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val external = addedDevices?.firstOrNull { isExternalOutput(it) }
            detectAndApplyAudioDevice()
            if (external != null && prefs.state.value.autoPlayOnBluetooth) {
                val key = deviceKeyFor(external)
                if (key != lastConnectedExternalKey) {
                    lastConnectedExternalKey = key
                    exoPlayer?.let { p ->
                        if (p.mediaItemCount > 0 && !p.isPlaying) {
                            p.prepare()
                            p.play()
                        }
                    }
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val removedExternal = removedDevices?.any { isExternalOutput(it) } == true
            if (removedExternal) {
                lastConnectedExternalKey = null
            }
            detectAndApplyAudioDevice()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        prefs = AppPreferences(this)
        db = AppDatabase.getInstance(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val teeProcessor = TeeAudioProcessor(object : TeeAudioProcessor.AudioBufferSink {
            @Volatile private var sr = 44100
            @Volatile private var ch = 2
            @Volatile private var enc = C.ENCODING_PCM_16BIT

            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
                sr = sampleRateHz
                ch = channelCount
                enc = encoding
            }

            override fun handleBuffer(buffer: java.nio.ByteBuffer) {
                AudioVisualizerEngine.feedPcmBuffer(buffer, sr, ch, enc)
            }
        })

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(teeProcessor))
                    .build()
            }
        }

        val okHttpAudioFactory = OkHttpStreamDataSource.Factory(
            OkHttpStreamDataSource.createVideoOkHttpClient(),
            com.vibemusic.app.data.remote.StreamHttpConfig.USER_AGENT
        )
        val audioDataSourceFactory = DefaultDataSource.Factory(this, okHttpAudioFactory)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(audioDataSourceFactory, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.skipSilenceEnabled = prefs.state.value.skipSilence
        EqualizerManager.restoreGlobalFromPrefs(prefs)
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                EqualizerManager.attachToSession(audioSessionId)
                EqualizerManager.setNormalizeVolume(prefs.state.value.normalizeVolume)
                detectAndApplyAudioDevice()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> acquireTransitionWakeLock(20_000L)
                    Player.STATE_READY -> {
                        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                            EqualizerManager.attachToSession(player.audioSessionId)
                        }
                        if (player.isPlaying) {
                            cancelPendingErrorSkip()
                            backgroundRecoveryPolicy.onPlaybackActive()
                            releaseTransitionWakeLock()
                        }
                    }
                    Player.STATE_ENDED, Player.STATE_IDLE -> {
                        if (!player.playWhenReady) {
                            releaseTransitionWakeLock()
                        }
                    }
                }
                pushWidgetUpdate()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    cancelPendingErrorSkip()
                    backgroundRecoveryPolicy.onPlaybackActive()
                    releaseTransitionWakeLock()
                    if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                        EqualizerManager.attachToSession(player.audioSessionId)
                    }
                } else if (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING) {
                    acquireTransitionWakeLock(20_000L)
                }
                pushWidgetUpdate()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                cancelPendingErrorSkip()
                if (mediaItem != null && player.playWhenReady) {
                    // Hold a short CPU WakeLock across the track boundary so Android Doze / OEM
                    // battery savers cannot suspend the process before the next track starts.
                    acquireTransitionWakeLock(15_000L)
                }
                pushWidgetUpdate()
            }

            override fun onPlayerError(error: PlaybackException) {
                // Keep CPU awake briefly while UI/ViewModel attempts stream refresh; if UI is
                // detached or recovery fails in background, advance safely to the next track.
                if (!player.playWhenReady || player.mediaItemCount <= 1) return
                acquireTransitionWakeLock(15_000L)
                cancelPendingErrorSkip()
                val failedIndex = player.currentMediaItemIndex
                val failedUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
                val task = Runnable {
                    pendingErrorSkipRunnable = null
                    val p = exoPlayer ?: return@Runnable
                    val stillSameFailedItem = p.currentMediaItemIndex == failedIndex &&
                        p.currentMediaItem?.localConfiguration?.uri?.toString() == failedUri &&
                        p.playerError != null
                    if (!stillSameFailedItem || !p.playWhenReady) return@Runnable
                    val nextIdx = backgroundRecoveryPolicy.nextIndexAfterError(
                        currentIndex = p.currentMediaItemIndex,
                        queueSize = p.mediaItemCount,
                        hasNextItem = p.hasNextMediaItem(),
                        repeatAll = p.repeatMode == Player.REPEAT_MODE_ALL
                    )
                    if (nextIdx != null) {
                        acquireTransitionWakeLock(15_000L)
                        p.seekToDefaultPosition(nextIdx)
                        p.prepare()
                        p.play()
                    } else {
                        releaseTransitionWakeLock()
                    }
                }
                pendingErrorSkipRunnable = task
                mainHandler.postDelayed(task, 4_500L)
            }
        })

        runCatching {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
        }
        detectAndApplyAudioDevice()

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val callback = object : MediaLibrarySession.Callback {
            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_SYNC_PREFS) {
                    player.skipSilenceEnabled = args.getBoolean(EXTRA_SKIP_SILENCE, prefs.state.value.skipSilence)
                    EqualizerManager.setNormalizeVolume(
                        args.getBoolean(EXTRA_NORMALIZE_VOL, prefs.state.value.normalizeVolume)
                    )
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaItem.Builder()
                    .setMediaId(NODE_ROOT)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setTitle("VibeMusic")
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                return serviceScope.future {
                    val items = when (parentId) {
                        NODE_ROOT -> listOf(
                            browsableNode(NODE_FAVORITES, "Любимые"),
                            browsableNode(NODE_RECENT, "Недавние"),
                            browsableNode(NODE_PLAYLISTS, "Плейлисты"),
                            browsableNode(NODE_ALL, "Все треки")
                        )
                        NODE_FAVORITES -> db.trackDao().getAllTracksOnce().filter { it.isFavorite }.map { entityToMediaItem(it) }
                        NODE_RECENT -> db.trackDao().getAllTracksOnce().filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }.take(30).map { entityToMediaItem(it) }
                        NODE_PLAYLISTS -> db.playlistDao().getAllPlaylistsOnce().map { p -> browsableNode("pl_${p.id}", p.name) }
                        NODE_ALL -> db.trackDao().getAllTracksOnce().take(100).map { entityToMediaItem(it) }
                        else -> if (parentId.startsWith("pl_")) {
                            val pid = parentId.removePrefix("pl_").toLongOrNull() ?: 0L
                            val tracksById = db.trackDao().getAllTracksOnce().associateBy { it.id }
                            db.playlistDao().getAllCrossRefsOnce()
                                .filter { it.playlistId == pid }
                                .mapNotNull { tracksById[it.trackId]?.let(::entityToMediaItem) }
                        } else emptyList()
                    }
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
                }
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                return serviceScope.future {
                    val all = db.trackDao().getAllTracksOnce()
                    val byId = all.associateBy { "id_${it.id}" }
                    mediaItems.map { item ->
                        if (item.localConfiguration != null) item
                        else byId[item.mediaId]?.let(::entityToMediaItem) ?: item
                    }.toMutableList()
                }
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = exoPlayer
        when (intent?.action) {
            CMD_PLAY_PAUSE -> if (player != null && player.mediaItemCount > 0) {
                if (player.isPlaying) player.pause() else player.play()
            }
            CMD_NEXT -> if (player != null && player.mediaItemCount > 0) {
                if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekToDefaultPosition(0)
                player.play()
            }
            CMD_PREV -> if (player != null && player.mediaItemCount > 0) {
                if (player.currentPosition > 3500L) player.seekTo(0L)
                else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                player.play()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun browsableNode(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun entityToMediaItem(t: TrackEntity): MediaItem =
        MediaItem.Builder()
            .setMediaId("id_${t.id}")
            .setUri(t.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setArtist(t.artist)
                    .setAlbumTitle(t.album)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .apply {
                        t.artworkUri?.let { art -> runCatching { Uri.parse(art) }.getOrNull()?.let { setArtworkUri(it) } }
                    }
                    .build()
            )
            .build()

    private fun pushWidgetUpdate() {
        val p = exoPlayer ?: return
        val md = p.currentMediaItem?.mediaMetadata
        val title = md?.title?.toString() ?: "VibeMusic"
        val artist = md?.artist?.toString() ?: "Нажмите для запуска"
        VibeWidgetUpdater.saveAndRefresh(this, title, artist, p.isPlaying)
    }

    private fun isExternalOutput(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        return when (info.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE -> true
            else -> false
        }
    }

    private fun deviceKeyFor(info: AudioDeviceInfo): String {
        val addr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.address.orEmpty() else ""
        val product = info.productName?.toString().orEmpty().trim()
        return when {
            addr.isNotBlank() -> "dev_$addr"
            product.isNotBlank() -> "dev_${info.type}_$product"
            else -> "dev_${info.type}"
        }
    }

    private fun detectAndApplyAudioDevice() {
        runCatching {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val priority = outputs.firstOrNull {
                it.isSink && (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            } ?: outputs.firstOrNull {
                it.isSink && (it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            }
            if (priority != null) {
                val label = priority.productName?.toString()?.trim()?.takeIf { it.isNotBlank() }
                    ?: when (priority.type) {
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth"
                        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Аудио"
                        else -> "Наушники"
                    }
                EqualizerManager.applyAudioDeviceProfile(deviceKeyFor(priority), label, prefs)
            } else {
                EqualizerManager.applyAudioDeviceProfile("speaker", "Динамик", prefs)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        cancelPendingErrorSkip()
        releaseTransitionWakeLock()
        transitionWakeLock = null
        serviceScope.cancel()
        runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
        AudioVisualizerEngine.releaseVisualizer()
        EqualizerManager.release()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_SYNC_PREFS = "com.vibemusic.app.ACTION_SYNC_PREFS"
        const val EXTRA_SKIP_SILENCE = "skip_silence"
        const val EXTRA_NORMALIZE_VOL = "normalize_vol"
        const val CMD_PLAY_PAUSE = "com.vibemusic.app.CMD_PLAY_PAUSE"
        const val CMD_NEXT = "com.vibemusic.app.CMD_NEXT"
        const val CMD_PREV = "com.vibemusic.app.CMD_PREV"

        private const val NODE_ROOT = "root"
        private const val NODE_FAVORITES = "favorites"
        private const val NODE_RECENT = "recent"
        private const val NODE_PLAYLISTS = "playlists"
        private const val NODE_ALL = "all"
    }
}
