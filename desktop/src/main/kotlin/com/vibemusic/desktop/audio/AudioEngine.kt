package com.vibemusic.desktop.audio

import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.DesktopAppPaths
import com.vibemusic.desktop.core.DesktopAudioOutputOption
import com.vibemusic.desktop.core.DesktopAudioOutputSelector
import com.vibemusic.desktop.core.AudioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uk.co.caprica.vlcj.binding.lib.LibC
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import uk.co.caprica.vlcj.player.base.Equalizer
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File

/**
 * Desktop audio engine backed by libVLC (vlcj).
 * Gives cross-format playback (MP3/M4A/FLAC/streams) and a real 10-band equalizer.
 * On Windows CI the VLC runtime is bundled into the app resources; on Linux the system VLC is used.
 */
class DesktopAudioEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(AudioState())
    val state: StateFlow<AudioState> = _state.asStateFlow()

    private var factory: MediaPlayerFactory? = null
    private var player: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var gains: FloatArray = FloatArray(10)
    private var preamp: Float = 0f
    private var volume: Int = 80
    private var lastNonZeroVolume: Int = 80
    @Volatile var muted: Boolean = false
        private set
    @Volatile private var crossfadeSeconds: Int = 0
    @Volatile private var sleepFadeFactor: Float = 1f
    private var rate: Float = 1f
    private var audioOutputDeviceId: String = ""

    private var trackFinishedListener: (() -> Unit)? = null
    private var trackStartedListener: (() -> Unit)? = null
    private var appliedForUri: String? = null

    private data class PendingPlayback(
        val uri: String,
        val title: String,
        val artist: String,
        val artworkUrl: String?,
        val durationHintMs: Long
    )
    private val pendingPlaybackLock = Any()
    @Volatile private var initializationComplete = false
    private var pendingPlayback: PendingPlayback? = null

    val isAvailable: Boolean get() = player != null

    init {
        scope.launch {
            if (isWindows() && findBundledVlcDir() == null) {
                val systemVlcAvailable = runCatching { NativeDiscovery().discover() }.getOrDefault(false)
                if (!systemVlcAvailable) {
                    _state.update { it.copy(engine = "Подготавливаем аудиодвижок…", error = null) }
                    val installError = runCatching { BundledVlcInstaller.ensureInstalled() }.exceptionOrNull()
                    initVlc()
                    if (player == null && installError != null) {
                        _state.update {
                            it.copy(
                                engine = "VLC недоступен",
                                error = "Не удалось автоматически подготовить аудиодвижок: ${installError.message ?: "ошибка загрузки"}"
                            )
                        }
                    }
                } else {
                    initVlc()
                }
            } else {
                initVlc()
            }
        }
        pollLoop()
    }

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("win")

    private fun findBundledVlcDir(): File? {
        val candidates = buildList {
            AppBuildInfo.appResourcesDir?.let { res ->
                add(File(res, "vlc/win64"))
                add(File(res, "vlc/linux"))
                add(File(res, "vlc"))
            }
            add(File(DesktopAppPaths.toolsDir, "vlc/win64"))
            add(File("resources/vlc/win64"))
            add(File("resources/vlc/linux"))
        }
        return candidates.firstOrNull { dir ->
            listOf("libvlc.dll", "libvlc.so", "libvlc.so.5", "libvlc.dylib").any { File(dir, it).exists() }
        }
    }

    private fun discoverVlc(bundledDir: File?): Boolean {
        if (bundledDir != null) {
            val strategy = object : NativeDiscoveryStrategy {
                override fun supported(): Boolean = true
                override fun discover(): String = bundledDir.absolutePath
                override fun onFound(path: String): Boolean = true
                override fun onSetPluginPath(path: String): Boolean {
                    val plugins = File(path, "plugins")
                    return runCatching {
                        LibC.INSTANCE._putenv("VLC_PLUGIN_PATH=${plugins.absolutePath}") == 0
                    }.getOrDefault(false)
                }
            }
            if (runCatching { NativeDiscovery(strategy).discover() }.getOrDefault(false)) return true
        }
        return runCatching { NativeDiscovery().discover() }.getOrDefault(false)
    }

    private fun initVlc() {
        runCatching {
            val bundledVlc = findBundledVlcDir()
            discoverVlc(bundledVlc)
            val vlcArgs = mutableListOf("--no-video", "--quiet", "--no-metadata-network-access")
            if (bundledVlc != null) {
                val plugins = File(bundledVlc, "plugins")
                if (plugins.isDirectory) vlcArgs += "--plugin-path=${plugins.absolutePath}"
            }
            val f = MediaPlayerFactory(*vlcArgs.toTypedArray())
            val p = f.mediaPlayers().newMediaPlayer()
            factory = f
            player = p
            equalizer = runCatching { f.equalizer().newEqualizer() }.getOrNull()
            p.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                override fun playing(mediaPlayer: MediaPlayer) {
                    _state.update { it.copy(isPlaying = true, error = null) }
                    trackStartedListener?.invoke()
                }

                override fun paused(mediaPlayer: MediaPlayer) {
                    _state.update { it.copy(isPlaying = false) }
                }

                override fun stopped(mediaPlayer: MediaPlayer) {
                    _state.update { it.copy(isPlaying = false) }
                }

                override fun finished(mediaPlayer: MediaPlayer) {
                    _state.update { it.copy(isPlaying = false) }
                    trackFinishedListener?.invoke()
                }

                override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
                    _state.update { it.copy(durationMs = newLength.coerceAtLeast(0L)) }
                }

                override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
                    val pos = newTime.coerceAtLeast(0L)
                    val dur = _state.value.durationMs
                    if (!muted) {
                        val cfVol = if (crossfadeSeconds > 0 && dur > 0L) {
                            com.vibemusic.desktop.core.DesktopCrossfadeCurve.effectiveVolume(
                                volume, pos, dur, crossfadeSeconds
                            )
                        } else {
                            volume
                        }
                        if (crossfadeSeconds > 0 || sleepFadeFactor < 0.999f) {
                            val eff = com.vibemusic.desktop.core.DesktopSleepTimerPolicy.applyFadeToVolume(
                                cfVol, sleepFadeFactor
                            )
                            runCatching { mediaPlayer.audio().setVolume(eff) }
                        }
                    }
                    _state.update { it.copy(positionMs = pos) }
                }

                override fun error(mediaPlayer: MediaPlayer) {
                    _state.update {
                        it.copy(isPlaying = false, error = "Не удалось воспроизвести трек (проверьте ссылку/файл)")
                    }
                }
            })
            p.audio().setVolume(volume)
            if (audioOutputDeviceId.isNotBlank()) {
                runCatching { p.audio().setOutputDevice(null, audioOutputDeviceId) }
            }
            _state.update { it.copy(engine = "VLC", volume = volume, error = null) }
            val pending = synchronized(pendingPlaybackLock) {
                initializationComplete = true
                pendingPlayback.also { pendingPlayback = null }
            }
            if (pending != null) {
                play(pending.uri, pending.title, pending.artist, pending.artworkUrl, pending.durationHintMs)
            }
        }.onFailure {
            factory = null
            player = null
            synchronized(pendingPlaybackLock) {
                initializationComplete = true
                pendingPlayback = null
            }
            _state.update {
                it.copy(
                    engine = "VLC не найден",
                    error = "libVLC не найден. Установите VLC или используйте сборку с встроенным VLC."
                )
            }
        }
    }

    fun setOnTrackFinished(listener: (() -> Unit)?) {
        trackFinishedListener = listener
    }

    fun setOnTrackStarted(listener: (() -> Unit)?) {
        trackStartedListener = listener
    }

    fun play(uri: String, title: String, artist: String, artworkUrl: String? = null, durationHintMs: Long = 0L) {
        var p = player
        val mrl = if (uri.startsWith("http://") || uri.startsWith("https://") || uri.startsWith("file:")) uri
        else File(uri).absolutePath
        if (p == null) {
            val queued = synchronized(pendingPlaybackLock) {
                if (player == null && !initializationComplete) {
                    pendingPlayback = PendingPlayback(mrl, title, artist, artworkUrl, durationHintMs)
                    true
                } else false
            }
            if (queued) {
                _state.update {
                    it.copy(
                        currentUri = mrl,
                        currentTitle = title,
                        currentArtist = artist,
                        currentArtwork = artworkUrl,
                        isPlaying = false,
                        positionMs = 0L,
                        durationMs = durationHintMs,
                        engine = "Подготавливаем аудиодвижок…",
                        error = null
                    )
                }
                return
            }
            p = player
            if (p == null) {
                _state.update { it.copy(error = "Аудиодвижок VLC недоступен", isPlaying = false) }
                return
            }
        }
        _state.update {
            it.copy(
                currentUri = mrl,
                currentTitle = title,
                currentArtist = artist,
                currentArtwork = artworkUrl,
                isPlaying = false,
                positionMs = 0L,
                durationMs = durationHintMs,
                error = null
            )
        }
        runCatching {
            appliedForUri = null
            p.media().play(mrl)
            val eff = if (muted) 0 else com.vibemusic.desktop.core.DesktopSleepTimerPolicy.applyFadeToVolume(volume, sleepFadeFactor)
            p.audio().setVolume(eff)
        }.onFailure { err ->
            _state.update { it.copy(error = "Ошибка запуска: ${err.message?.take(140)}", isPlaying = false) }
        }
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (_state.value.currentUri == null) return
        runCatching {
            if (p.status().isPlaying()) {
                p.controls().setPause(true)
                _state.update { it.copy(isPlaying = false) }
            } else {
                p.controls().setPause(false)
                if (_state.value.positionMs == 0L && p.status().time() == 0L) {
                    p.controls().play()
                }
                _state.update { it.copy(isPlaying = true) }
            }
        }
    }

    fun pause() {
        val p = player ?: return
        runCatching { p.controls().setPause(true) }
        _state.update { it.copy(isPlaying = false) }
    }

    fun stop() {
        val p = player ?: return
        runCatching { p.controls().stop() }
        _state.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    fun seekTo(positionMs: Long) {
        val p = player ?: return
        runCatching { p.controls().setTime(positionMs.coerceAtLeast(0L)) }
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun setVolume(value: Int) {
        volume = value.coerceIn(0, 100)
        if (volume > 0) {
            lastNonZeroVolume = volume
            muted = false
        } else {
            muted = true
        }
        val eff = if (muted) 0 else com.vibemusic.desktop.core.DesktopSleepTimerPolicy.applyFadeToVolume(volume, sleepFadeFactor)
        runCatching { player?.audio()?.setVolume(eff) }
        _state.update { it.copy(volume = volume) }
    }

    fun setSleepFadeFactor(factor: Float) {
        sleepFadeFactor = factor.coerceIn(0f, 1f)
        if (!muted) {
            val st = _state.value
            val cfVol = if (crossfadeSeconds > 0 && st.durationMs > 0L) {
                com.vibemusic.desktop.core.DesktopCrossfadeCurve.effectiveVolume(
                    volume, st.positionMs, st.durationMs, crossfadeSeconds
                )
            } else {
                volume
            }
            val eff = com.vibemusic.desktop.core.DesktopSleepTimerPolicy.applyFadeToVolume(cfVol, sleepFadeFactor)
            runCatching { player?.audio()?.setVolume(eff) }
        }
    }

    fun toggleMute(): Boolean {
        return if (muted || volume == 0) {
            muted = false
            val restore = lastNonZeroVolume.coerceIn(10, 100)
            setVolume(restore)
            false
        } else {
            lastNonZeroVolume = volume.coerceIn(10, 100)
            muted = true
            volume = 0
            runCatching { player?.audio()?.setVolume(0) }
            _state.update { it.copy(volume = 0) }
            true
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        crossfadeSeconds = seconds.coerceIn(0, 12)
        if (crossfadeSeconds == 0 && !muted) {
            val eff = com.vibemusic.desktop.core.DesktopSleepTimerPolicy.applyFadeToVolume(volume, sleepFadeFactor)
            runCatching { player?.audio()?.setVolume(eff) }
        }
    }

    fun setRate(value: Float) {
        rate = value.coerceIn(0.5f, 2.0f)
        runCatching { player?.controls()?.setRate(rate) }
        _state.update { it.copy(rate = rate) }
    }

    fun setEqualizer(bands: List<Float>, preampDb: Float = 0f, enabled: Boolean = true) {
        gains = FloatArray(10) { i -> if (enabled) (bands.getOrNull(i) ?: 0f).coerceIn(-12f, 12f) else 0f }
        preamp = if (enabled) preampDb.coerceIn(-12f, 12f) else 0f
        applyEqualizer()
    }

    fun listAudioOutputDevices(): List<DesktopAudioOutputOption> {
        val raw = runCatching {
            val devices = player?.audio()?.outputDevices().orEmpty()
            devices.map { d -> (d.deviceId ?: "") to (d.longName ?: d.deviceId ?: "") }
        }.getOrDefault(emptyList())
        return DesktopAudioOutputSelector.normalize(raw)
    }

    fun getSelectedAudioOutputDeviceId(): String = audioOutputDeviceId

    fun setAudioOutputDevice(deviceId: String): Boolean {
        val clean = deviceId.trim()
        audioOutputDeviceId = clean
        val p = player ?: return false
        return runCatching {
            p.audio().setOutputDevice(null, clean.ifBlank { null })
            true
        }.getOrDefault(false)
    }

    private fun applyEqualizer() {
        val p = player ?: return
        val eq = equalizer ?: return
        runCatching {
            eq.setPreamp(preamp)
            val bandCount = minOf(10, eq.bandCount())
            for (i in 0 until minOf(bandCount, gains.size)) {
                eq.setAmp(i, gains[i])
            }
            p.audio().setEqualizer(eq)
        }
    }

    private fun pollLoop() {
        scope.launch {
            while (isActive) {
                val p = player
                if (p != null && _state.value.currentUri != null) {
                    runCatching {
                        val playing = p.status().isPlaying()
                        val time = p.status().time().coerceAtLeast(0L)
                        val length = p.status().length().coerceAtLeast(0L)
                        if (playing && appliedForUri != _state.value.currentUri) {
                            appliedForUri = _state.value.currentUri
                            if (rate != 1f) p.controls().setRate(rate)
                            applyEqualizer()
                        }
                        _state.update { s ->
                            if (s.isPlaying == playing && s.positionMs == time &&
                                (length <= 0L || s.durationMs == length)
                            ) s
                            else s.copy(
                                isPlaying = playing,
                                positionMs = time,
                                durationMs = if (length > 0L) length else s.durationMs
                            )
                        }
                    }
                }
                delay(400)
            }
        }
    }

    fun release() {
        runCatching { player?.controls()?.stop() }
        runCatching { player?.release() }
        runCatching { factory?.release() }
        player = null
        factory = null
        scope.cancel()
    }
}

internal val MP3_TRANSCODE_CONTAINER_EXTENSIONS = setOf("m4a", "mp4", "webm")

/**
 * VLC on some Linux/Windows setups hangs on network streams and on M4A/WebM decoding.
 * Crash fix kept: those containers are transcoded to a local MP3 first. Safe MP3 files
 * (local or downloaded) are handed to VLC directly without any re-encoding.
 */
internal fun needsMp3Conversion(file: File): Boolean =
    file.extension.lowercase() in MP3_TRANSCODE_CONTAINER_EXTENSIONS

/** True only for regular files directly inside the dedicated stream-cache directory. */
internal fun isOwnedStreamCacheFile(file: File, cacheDir: File): Boolean = runCatching {
    val cache = cacheDir.canonicalFile
    val candidate = file.canonicalFile
    candidate.parentFile == cache && candidate.isFile
}.getOrDefault(false)

/** Deletes a cache-owned temp file and never touches local/user media or directories. */
internal fun deleteStreamCacheFile(file: File, cacheDir: File): Boolean {
    if (!isOwnedStreamCacheFile(file, cacheDir)) return false
    return runCatching { file.delete() }.getOrDefault(false)
}

/** Deletes the previous prepared file on a track switch only if it is an owned cache file. */
internal fun cleanupPreviousPreparedFile(previous: File?, current: File, cacheDir: File): Boolean {
    if (previous == null || previous == current) return false
    return deleteStreamCacheFile(previous, cacheDir)
}

/** Deletes all direct temp files in the stream-cache directory (track switch/shutdown). */
internal fun purgeStreamCacheDir(cacheDir: File): Int =
    cacheDir.listFiles()?.count { deleteStreamCacheFile(it, cacheDir) } ?: 0
