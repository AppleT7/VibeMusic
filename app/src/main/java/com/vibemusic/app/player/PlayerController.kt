package com.vibemusic.app.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.PresetReverb
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.SmartShuffleMode
import com.vibemusic.app.data.remote.Mp4SidxMerger
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class PlaybackUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val positionUpdatedElapsedMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val dspMode: String = "Обычный",
    val loopPointAMs: Long? = null,
    val loopPointBMs: Long? = null
)

class PlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val prefs: AppPreferences,
    private val onTrackStarted: (TrackEntity) -> Unit,
    private val onGenuinePlayQualified: (TrackEntity) -> Unit = {},
    private val onTrackSessionFinished: (track: TrackEntity, listenedMs: Long, completed: Boolean) -> Unit = { _, _, _ -> },
    private val onNeedFallbackTrack: (current: TrackEntity?, forward: Boolean) -> Unit = { _, _ -> },
    private val onPlaybackConfirmed: (TrackEntity) -> Unit = {},
    private val onPlaybackError: (TrackEntity, PlaybackException) -> Unit = { _, _ -> }
) {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val trackMap = mutableMapOf<String, TrackEntity>()

    private var activeSessionTrack: TrackEntity? = null
    private var activeSessionMediaId: String? = null
    private var activeSessionQueueIndex: Int = -1
    private var nextPlaybackAttempt: Long = 0L
    private var activePlaybackAttempt: Long = 0L
    private val playbackStartGate = PlaybackStartGate()
    private var activeSessionPlayStartElapsedMs: Long = 0L
    private var activeSessionAccumulatedMs: Long = 0L
    private var activeSessionPlayCounted: Boolean = false
    @Volatile
    private var pendingSeekTargetMs: Long = -1L
    @Volatile
    private var seekGraceUntilElapsedMs: Long = 0L

    private fun resolvePositionWithSeekGrace(rawPos: Long): Long {
        val target = pendingSeekTargetMs
        if (target >= 0L) {
            if (abs(rawPos - target) <= 1500L || SystemClock.elapsedRealtime() >= seekGraceUntilElapsedMs) {
                pendingSeekTargetMs = -1L
                return rawPos
            }
            return target
        }
        return rawPos
    }

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    @Volatile
    private var sleepVolumeFactor: Float = 1.0f
    private val backgroundRecoveryPolicy = BackgroundPlaybackRecoveryPolicy()

    val sleepTimer = SleepTimerManager(
        scope = scope,
        onVolumeFactor = { factor ->
            sleepVolumeFactor = factor.coerceIn(0f, 1f)
            val mc = controller ?: return@SleepTimerManager
            val dur = resolveBestDuration(mc, _uiState.value.currentTrack)
            val pos = resolvePositionWithSeekGrace(mc.currentPosition.coerceAtLeast(0L))
            val targetVol = PlaybackVolumeEnvelope.effectiveVolume(
                positionMs = pos,
                durationMs = dur,
                crossfadeSeconds = prefs.state.value.crossfadeSeconds,
                hasNextItem = mc.hasNextMediaItem(),
                sleepFadeFactor = sleepVolumeFactor
            )
            mc.volume = targetVol
        },
        onTimerFinished = {
            controller?.pause()
        }
    )

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                setupPlayerListener(mc)
                syncFromPlayer(mc)
                syncServiceAudioPrefs()
                startProgressLoop()
            }
        }, MoreExecutors.directExecutor())
    }

    fun disconnect() {
        flushActiveListenSession(completed = false)
        progressJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    fun syncServiceAudioPrefs() {
        val mc = controller ?: return
        val s = prefs.state.value
        val args = Bundle().apply {
            putBoolean(PlaybackService.EXTRA_SKIP_SILENCE, s.skipSilence)
            putBoolean(PlaybackService.EXTRA_NORMALIZE_VOL, s.normalizeVolume)
        }
        runCatching {
            mc.sendCustomCommand(SessionCommand(PlaybackService.ACTION_SYNC_PREFS, Bundle.EMPTY), args)
        }
        EqualizerManager.setNormalizeVolume(s.normalizeVolume)
    }

    private fun setupPlayerListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val now = SystemClock.elapsedRealtime()
                if (isPlaying) {
                    backgroundRecoveryPolicy.onPlaybackActive()
                    if (activeSessionPlayStartElapsedMs == 0L) {
                        activeSessionPlayStartElapsedMs = now
                    }
                    reportPlaybackStartedIfNeeded(mc)
                } else {
                    if (activeSessionPlayStartElapsedMs > 0L) {
                        activeSessionAccumulatedMs += (now - activeSessionPlayStartElapsedMs).coerceAtLeast(0L)
                        activeSessionPlayStartElapsedMs = 0L
                    }
                }
                syncFromPlayer(mc)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val autoEnded = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                if (autoEnded) {
                    sleepTimer.onTrackEndedIfNeeded()
                }
                pendingSeekTargetMs = -1L
                _uiState.value = _uiState.value.copy(loopPointAMs = null, loopPointBMs = null)
                syncFromPlayer(mc)
                if (mediaItem == null) {
                    flushActiveListenSession(completed = autoEnded)
                } else {
                    val id = mediaItem.mediaId
                    val queueIndex = mc.currentMediaItemIndex
                    if (activeSessionMediaId != id || activeSessionQueueIndex != queueIndex) {
                        flushActiveListenSession(completed = autoEnded)
                        val tr = trackMap[id] ?: mediaItemToTrack(mediaItem)
                        startActiveListenSession(tr, mc.isPlaying, id, queueIndex)
                        onTrackStarted(tr)
                    }
                    reportPlaybackStartedIfNeeded(mc)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromPlayer(mc)
            }

            override fun onPlayerError(error: PlaybackException) {
                val failedTrack = activeSessionTrack ?: _uiState.value.currentTrack ?: return
                onPlaybackError(failedTrack, error)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                syncFromPlayer(mc)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                syncFromPlayer(mc)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncFromPlayer(mc)
            }
        })
    }

    private fun startActiveListenSession(
        track: TrackEntity,
        currentlyPlaying: Boolean,
        mediaId: String,
        queueIndex: Int
    ) {
        activeSessionTrack = track
        activeSessionMediaId = mediaId
        activeSessionQueueIndex = queueIndex
        activePlaybackAttempt = ++nextPlaybackAttempt
        activeSessionAccumulatedMs = 0L
        activeSessionPlayCounted = false
        activeSessionPlayStartElapsedMs = if (currentlyPlaying) SystemClock.elapsedRealtime() else 0L
    }

    private fun reportPlaybackStartedIfNeeded(mc: MediaController) {
        val track = activeSessionTrack ?: return
        val mediaId = activeSessionMediaId ?: return
        if (!mc.isPlaying || mc.currentMediaItem?.mediaId != mediaId || mc.currentMediaItemIndex != activeSessionQueueIndex) return
        if (playbackStartGate.shouldReport(activePlaybackAttempt, isPlaying = true)) {
            onPlaybackConfirmed(track)
        }
    }

    private fun flushActiveListenSession(completed: Boolean) {
        val prev = activeSessionTrack
        if (prev == null) {
            activeSessionMediaId = null
            activeSessionQueueIndex = -1
            activePlaybackAttempt = 0L
            activeSessionPlayStartElapsedMs = 0L
            activeSessionAccumulatedMs = 0L
            activeSessionPlayCounted = false
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (activeSessionPlayStartElapsedMs > 0L) {
            activeSessionAccumulatedMs += (now - activeSessionPlayStartElapsedMs).coerceAtLeast(0L)
            activeSessionPlayStartElapsedMs = 0L
        }
        val listened = activeSessionAccumulatedMs
        val wasQualified = activeSessionPlayCounted
        activeSessionTrack = null
        activeSessionMediaId = null
        activeSessionQueueIndex = -1
        activePlaybackAttempt = 0L
        activeSessionAccumulatedMs = 0L
        activeSessionPlayCounted = false
        val dur = prev.durationMs.coerceAtLeast(_uiState.value.durationMs)
        val genuineCompleted = wasQualified && (completed || (dur > 0L && listened >= (dur * 0.70).toLong()))
        if (listened >= 10_000L || genuineCompleted) {
            onTrackSessionFinished(prev, listened, genuineCompleted)
        }
    }

    private fun resolveBestDuration(mc: MediaController, fallbackTrack: TrackEntity?): Long {
        val rawPlayerDur = mc.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        val metaDur = fallbackTrack?.durationMs ?: 0L
        return if (rawPlayerDur > 0L && (metaDur <= 0L || rawPlayerDur >= (metaDur * 0.75).toLong())) {
            rawPlayerDur
        } else {
            maxOf(metaDur, rawPlayerDur)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    val pos = resolvePositionWithSeekGrace(mc.currentPosition.coerceAtLeast(0L))
                    val dur = resolveBestDuration(mc, _uiState.value.currentTrack)

                    // 1. A-B Loop enforcement
                    val loopA = _uiState.value.loopPointAMs
                    val loopB = _uiState.value.loopPointBMs
                    if (loopA != null && loopB != null && loopB > loopA + 400L && pos >= loopB) {
                        mc.seekTo(loopA)
                    }

                    // 2. Smooth Crossfade + Sleep Timer combined volume envelope
                    val targetVol = PlaybackVolumeEnvelope.effectiveVolume(
                        positionMs = pos,
                        durationMs = dur,
                        crossfadeSeconds = prefs.state.value.crossfadeSeconds,
                        hasNextItem = mc.hasNextMediaItem(),
                        sleepFadeFactor = sleepVolumeFactor
                    )
                    if (abs(mc.volume - targetVol) > 0.02f) {
                        mc.volume = targetVol
                    }

                    _uiState.value = _uiState.value.copy(
                        positionMs = pos,
                        positionUpdatedElapsedMs = SystemClock.elapsedRealtime(),
                        durationMs = dur
                    )

                    // 3. Qualify local listening history after a genuine listen; community analytics count at actual playback start.
                    val sTrack = activeSessionTrack
                    if (sTrack != null && !activeSessionPlayCounted) {
                        val liveExtra = if (activeSessionPlayStartElapsedMs > 0L) {
                            (SystemClock.elapsedRealtime() - activeSessionPlayStartElapsedMs).coerceAtLeast(0L)
                        } else 0L
                        val totalListened = activeSessionAccumulatedMs + liveExtra
                        val thresholdMs = when {
                            dur <= 0L -> 30_000L
                            dur < 30_000L -> (dur * 0.60).toLong().coerceAtLeast(8_000L)
                            else -> minOf(30_000L, (dur * 0.50).toLong()).coerceAtLeast(15_000L)
                        }
                        if (totalListened >= thresholdMs) {
                            activeSessionPlayCounted = true
                            onGenuinePlayQualified(sTrack)
                        }
                    }
                }
                delay(75L)
            }
        }
    }

    private fun syncFromPlayer(mc: MediaController) {
        val count = mc.mediaItemCount
        val queueList = (0 until count).mapNotNull { idx ->
            val item = mc.getMediaItemAt(idx)
            trackMap[item.mediaId] ?: mediaItemToTrack(item)
        }
        val currentIdx = mc.currentMediaItemIndex.takeIf { it in queueList.indices } ?: -1
        val current = queueList.getOrNull(currentIdx)
        val dur = resolveBestDuration(mc, current)

        _uiState.value = _uiState.value.copy(
            currentTrack = current,
            queue = queueList,
            currentIndex = currentIdx,
            isPlaying = mc.isPlaying,
            positionMs = resolvePositionWithSeekGrace(mc.currentPosition.coerceAtLeast(0L)),
            positionUpdatedElapsedMs = SystemClock.elapsedRealtime(),
            durationMs = dur,
            shuffleEnabled = mc.shuffleModeEnabled,
            repeatMode = mc.repeatMode,
            isBuffering = mc.playbackState == Player.STATE_BUFFERING
        )
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        val mc = controller ?: return
        val playable = tracks.withIndex().filter { it.value.source != com.vibemusic.app.data.local.TrackSource.SYNCED }
        if (playable.isEmpty()) return
        val selected = playable.firstOrNull { it.index >= startIndex } ?: playable.first()
        val playableTracks = playable.map { it.value }
        val safeIndex = playable.indexOf(selected)
        flushActiveListenSession(completed = false)
        val mediaItems = playableTracks.map { track ->
            val key = trackKey(track)
            trackMap[key] = track
            trackToMediaItem(key, track)
        }
        val selectedTrack = playableTracks[safeIndex]
        startActiveListenSession(
            track = selectedTrack,
            currentlyPlaying = false,
            mediaId = mediaItems[safeIndex].mediaId,
            queueIndex = safeIndex
        )
        mc.volume = 1.0f
        mc.setMediaItems(mediaItems, safeIndex, 0L)
        mc.prepare()
        _uiState.value = _uiState.value.copy(loopPointAMs = null, loopPointBMs = null)
        syncFromPlayer(mc)
        onTrackStarted(selectedTrack)
        mc.play()
        reportPlaybackStartedIfNeeded(mc)
    }

    /**
     * Replaces the currently playing item in-place (keeping the rest of the queue)
     * after a fresh stream URL has been resolved for an online track.
     */
    fun replaceCurrentTrack(expectedUri: String, track: TrackEntity): Boolean {
        val mc = controller ?: return false
        val idx = mc.currentMediaItemIndex
        if (idx !in 0 until mc.mediaItemCount) return false
        val currentItem = mc.getMediaItemAt(idx)
        if (currentItem.localConfiguration?.uri?.toString() != expectedUri) return false

        val oldKey = currentItem.mediaId
        val newKey = trackKey(track)
        trackMap[newKey] = track
        if (oldKey != newKey) trackMap.remove(oldKey)

        flushActiveListenSession(completed = false)
        startActiveListenSession(track, currentlyPlaying = false, mediaId = newKey, queueIndex = idx)
        mc.replaceMediaItem(idx, trackToMediaItem(newKey, track))
        mc.prepare()
        mc.play()
        syncFromPlayer(mc)
        onTrackStarted(track)
        return true
    }

    /**
     * Refreshes an upcoming queued item's stream URI in-place before ExoPlayer transitions
     * to it, preventing expired YouTube/SoundCloud URLs from stalling screen-off playback.
     */
    fun replaceQueueTrack(expectedUri: String, track: TrackEntity): Boolean {
        val mc = controller ?: return false
        val currentIdx = mc.currentMediaItemIndex
        for (idx in 0 until mc.mediaItemCount) {
            if (idx == currentIdx) continue
            val item = mc.getMediaItemAt(idx)
            if (item.localConfiguration?.uri?.toString() == expectedUri) {
                val oldKey = item.mediaId
                val newKey = trackKey(track)
                trackMap[newKey] = track
                if (oldKey != newKey) trackMap.remove(oldKey)
                mc.replaceMediaItem(idx, trackToMediaItem(newKey, track))
                syncFromPlayer(mc)
                return true
            }
        }
        return false
    }

    /**
     * Safely advances to the next queue item when the current item fails and cannot be
     * recovered, capped by [BackgroundPlaybackRecoveryPolicy] to prevent infinite skip loops.
     */
    fun skipToNextAfterError(failedUri: String? = null): Boolean {
        val mc = controller ?: return false
        val currentIdx = mc.currentMediaItemIndex
        if (currentIdx !in 0 until mc.mediaItemCount) return false
        if (!failedUri.isNullOrBlank()) {
            val currentUri = mc.getMediaItemAt(currentIdx).localConfiguration?.uri?.toString()
            if (currentUri != failedUri) return false
        }
        val nextIdx = backgroundRecoveryPolicy.nextIndexAfterError(
            currentIndex = currentIdx,
            queueSize = mc.mediaItemCount,
            hasNextItem = mc.hasNextMediaItem(),
            repeatAll = mc.repeatMode == Player.REPEAT_MODE_ALL
        ) ?: return false
        pendingSeekTargetMs = -1L
        mc.seekToDefaultPosition(nextIdx)
        mc.prepare()
        mc.play()
        syncFromPlayer(mc)
        return true
    }

    fun smartShufflePlay(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        val ordered = smartShuffleTracks(tracks)
        controller?.shuffleModeEnabled = false
        playQueue(ordered, 0)
    }

    fun smartShuffleTracks(
        tracks: List<TrackEntity>,
        mode: SmartShuffleMode = prefs.state.value.smartShuffleMode
    ): List<TrackEntity> {
        if (tracks.size <= 2) return tracks.shuffled()
        return when (mode) {
            SmartShuffleMode.RANDOM -> tracks.shuffled()
            SmartShuffleMode.NO_REPEAT_ARTIST -> noRepeatArtistShuffle(tracks)
            SmartShuffleMode.GENRE_FLOW -> genreFlowShuffleTracks(tracks)
        }
    }

    private fun noRepeatArtistShuffle(tracks: List<TrackEntity>): List<TrackEntity> {
        val byArtist = tracks.groupBy { it.artist.substringBefore(",").trim().lowercase() }
            .values
            .map { group -> group.sortedBy { it.lastPlayedAt }.shuffled().toMutableList() }
            .shuffled()
            .toMutableList()

        val result = ArrayList<TrackEntity>(tracks.size)
        var lastArtist = ""
        while (byArtist.isNotEmpty()) {
            val candidateIdx = byArtist.indexOfFirst { bucket ->
                bucket.firstOrNull()?.artist?.substringBefore(",")?.trim()?.lowercase() != lastArtist
            }.takeIf { it >= 0 } ?: 0
            val bucket = byArtist[candidateIdx]
            val pick = bucket.removeAt(0)
            result.add(pick)
            lastArtist = pick.artist.substringBefore(",").trim().lowercase()
            byArtist.removeAt(candidateIdx)
            if (bucket.isNotEmpty()) byArtist.add(bucket)
        }
        return result
    }

    fun genreFlowShuffleTracks(tracks: List<TrackEntity>, seedTrack: TrackEntity? = null): List<TrackEntity> {
        if (tracks.size <= 2) return tracks.shuffled()
        val remaining = tracks.shuffled().toMutableList()
        val start = seedTrack?.let { s ->
            val idx = remaining.indexOfFirst { it.uri == s.uri }
            if (idx >= 0) remaining.removeAt(idx) else null
        } ?: remaining.removeAt(0)

        fun inferVibeBucket(t: TrackEntity): String {
            val blob = "${t.moodTags} ${t.album} ${t.title} ${t.artist}".lowercase()
            return when {
                listOf("phonk", "фонк", "drift", "memphis").any { blob.contains(it) } -> "phonk"
                listOf("rock", "рок", "metal", "punk", "панк", "grunge").any { blob.contains(it) } -> "rock"
                listOf("electronic", "dance", "house", "techno", "edm", "club", "club", "электро").any { blob.contains(it) } -> "electronic"
                listOf("chill", "lofi", "ambient", "relax", "sad", "груз", "лирик", "спокой", "ноч").any { blob.contains(it) } -> "chill"
                listOf("rap", "hip-hop", "hiphop", "trap", "рэп", "хип").any { blob.contains(it) } -> "rap"
                listOf("pop", "поп", "summer", "хит").any { blob.contains(it) } -> "pop"
                Regex("[а-яА-ЯёЁ]").containsMatchIn("${t.title} ${t.artist}") -> "ru_main"
                else -> "intl_main"
            }
        }

        fun transitionScore(cur: TrackEntity, cand: TrackEntity, recentArtists: List<String>): Double {
            var score = kotlin.random.Random.nextDouble(0.0, 6.0)
            val curArtist = cur.artist.substringBefore(",").trim().lowercase()
            val candArtist = cand.artist.substringBefore(",").trim().lowercase()
            if (candArtist.isNotBlank() && candArtist == curArtist) score -= 50.0
            else if (candArtist in recentArtists) score -= 24.0

            val curTags = cur.moodTags.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            val candTags = cand.moodTags.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            if (curTags.isNotEmpty() && candTags.isNotEmpty()) {
                score += curTags.intersect(candTags).size * 18.0
            }
            if (inferVibeBucket(cur) == inferVibeBucket(cand)) score += 16.0
            val curRu = Regex("[а-яА-ЯёЁ]").containsMatchIn("${cur.title} ${cur.artist}")
            val candRu = Regex("[а-яА-ЯёЁ]").containsMatchIn("${cand.title} ${cand.artist}")
            if (curRu == candRu) score += 7.0
            if (cur.durationMs > 30_000L && cand.durationMs > 30_000L) {
                val durDiff = abs(cur.durationMs - cand.durationMs)
                if (durDiff < 35_000L) score += 6.0
                else if (durDiff > 150_000L) score -= 5.0
            }
            if (cand.isFavorite) score += 3.0
            return score
        }

        val ordered = ArrayList<TrackEntity>(tracks.size)
        ordered.add(start)
        val recentArtists = ArrayDeque<String>()
        recentArtists.addLast(start.artist.substringBefore(",").trim().lowercase())
        var cur = start
        while (remaining.isNotEmpty()) {
            val sampleCount = minOf(remaining.size, 36)
            var bestIdx = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for (i in 0 until sampleCount) {
                val s = transitionScore(cur, remaining[i], recentArtists.toList())
                if (s > bestScore) {
                    bestScore = s
                    bestIdx = i
                }
            }
            val next = remaining.removeAt(bestIdx)
            ordered.add(next)
            val artKey = next.artist.substringBefore(",").trim().lowercase()
            recentArtists.addLast(artKey)
            if (recentArtists.size > 3) recentArtists.removeFirst()
            cur = next
        }
        return ordered
    }

    fun playNext(track: TrackEntity) {
        if (track.source == com.vibemusic.app.data.local.TrackSource.SYNCED) return
        val mc = controller ?: return
        val key = trackKey(track)
        trackMap[key] = track
        val item = trackToMediaItem(key, track)
        if (mc.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
        } else {
            val insertIdx = (mc.currentMediaItemIndex + 1).coerceAtMost(mc.mediaItemCount)
            mc.addMediaItem(insertIdx, item)
            syncFromPlayer(mc)
        }
    }

    fun addToQueue(track: TrackEntity) {
        if (track.source == com.vibemusic.app.data.local.TrackSource.SYNCED) return
        val mc = controller ?: return
        val key = trackKey(track)
        trackMap[key] = track
        val item = trackToMediaItem(key, track)
        if (mc.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
        } else {
            mc.addMediaItem(item)
            syncFromPlayer(mc)
        }
    }

    fun ensureNotRepeatOne() {
        val mc = controller ?: return
        if (mc.repeatMode == Player.REPEAT_MODE_ONE) {
            mc.repeatMode = Player.REPEAT_MODE_OFF
            syncFromPlayer(mc)
        }
    }

    fun skipToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            pendingSeekTargetMs = -1L
            if (!sleepTimer.state.value.isActive) mc.volume = 1.0f
            mc.seekToDefaultPosition(index)
            mc.play()
            syncFromPlayer(mc)
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.removeMediaItem(index)
            syncFromPlayer(mc)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        if (fromIndex in 0 until mc.mediaItemCount && toIndex in 0 until mc.mediaItemCount && fromIndex != toIndex) {
            mc.moveMediaItem(fromIndex, toIndex)
            syncFromPlayer(mc)
        }
    }

    fun clearQueue() {
        val mc = controller ?: return
        flushActiveListenSession(completed = false)
        mc.clearMediaItems()
        syncFromPlayer(mc)
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (!sleepTimer.state.value.isActive) mc.volume = 1.0f
            mc.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val maxDur = _uiState.value.durationMs
        val clamped = if (maxDur > 1500L) {
            positionMs.coerceIn(0L, maxDur - 400L)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        pendingSeekTargetMs = clamped
        seekGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 750L
        if (!sleepTimer.state.value.isActive && prefs.state.value.crossfadeSeconds > 0) {
            mc.volume = 1.0f
        }
        mc.seekTo(clamped)
        _uiState.value = _uiState.value.copy(
            positionMs = clamped,
            positionUpdatedElapsedMs = SystemClock.elapsedRealtime()
        )
    }

    fun skipNext() {
        val mc = controller ?: return
        pendingSeekTargetMs = -1L
        if (!sleepTimer.state.value.isActive) mc.volume = 1.0f
        if (mc.mediaItemCount > 1) {
            if (mc.hasNextMediaItem() && mc.repeatMode != Player.REPEAT_MODE_ONE) {
                mc.seekToNextMediaItem()
            } else {
                val nextIdx = (mc.currentMediaItemIndex + 1) % mc.mediaItemCount
                mc.seekToDefaultPosition(nextIdx)
            }
            mc.play()
        } else {
            onNeedFallbackTrack(_uiState.value.currentTrack, true)
        }
    }

    fun skipPrevious(forceTrackSwitch: Boolean = true) {
        val mc = controller ?: return
        if (!sleepTimer.state.value.isActive) mc.volume = 1.0f
        if (!forceTrackSwitch && mc.currentPosition > 3500L) {
            seekTo(0L)
            return
        }
        if (mc.mediaItemCount > 1) {
            pendingSeekTargetMs = -1L
            if (mc.hasPreviousMediaItem() && mc.repeatMode != Player.REPEAT_MODE_ONE) {
                mc.seekToPreviousMediaItem()
            } else {
                val prevIdx = if (mc.currentMediaItemIndex > 0) mc.currentMediaItemIndex - 1 else mc.mediaItemCount - 1
                mc.seekToDefaultPosition(prevIdx)
            }
            mc.play()
        } else {
            onNeedFallbackTrack(_uiState.value.currentTrack, false)
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        val mode = prefs.state.value.smartShuffleMode
        val currentQueue = _uiState.value.queue
        val curIdx = _uiState.value.currentIndex
        if (!mc.shuffleModeEnabled && mode != SmartShuffleMode.RANDOM && currentQueue.size > 2 && curIdx in currentQueue.indices) {
            val current = currentQueue[curIdx]
            val rest = currentQueue.filterIndexed { i, _ -> i != curIdx }
            val reordered = smartShuffleTracks(rest, mode)
            val beforeCount = curIdx
            if (beforeCount > 0) mc.removeMediaItems(0, beforeCount)
            if (mc.mediaItemCount > 1) mc.removeMediaItems(1, mc.mediaItemCount)
            val newItems = reordered.map { tr ->
                val k = trackKey(tr)
                trackMap[k] = tr
                trackToMediaItem(k, tr)
            }
            mc.addMediaItems(newItems)
            mc.shuffleModeEnabled = true
            syncFromPlayer(mc)
        } else {
            mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 0.5f)
        val cur = _uiState.value.playbackSpeed
        val idx = speeds.indexOfFirst { abs(it - cur) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        setSpeedAndPitch(next, _uiState.value.pitch)
    }

    fun setSpeedAndPitch(speed: Float, pitch: Float, modeLabel: String = "Свой") {
        val mc = controller ?: return
        val s = speed.coerceIn(0.5f, 2.0f)
        val p = pitch.coerceIn(0.65f, 1.45f)
        mc.playbackParameters = PlaybackParameters(s, p)
        _uiState.value = _uiState.value.copy(
            playbackSpeed = s,
            pitch = p,
            dspMode = modeLabel
        )
    }

    fun applyDspMode(mode: String) {
        when (mode) {
            "Обычный" -> {
                setSpeedAndPitch(1.0f, 1.0f, "Обычный")
                EqualizerManager.setReverbPreset(PresetReverb.PRESET_NONE)
                EqualizerManager.setVirtualizer(0)
            }
            "Slowed + Reverb" -> {
                setSpeedAndPitch(0.84f, 0.90f, "Slowed + Reverb")
                EqualizerManager.setReverbPreset(PresetReverb.PRESET_LARGEHALL)
                EqualizerManager.setVirtualizer(350)
            }
            "Nightcore" -> {
                setSpeedAndPitch(1.22f, 1.14f, "Nightcore")
                EqualizerManager.setReverbPreset(PresetReverb.PRESET_NONE)
            }
            "1.2x" -> {
                setSpeedAndPitch(1.2f, 1.0f, "1.2x")
                EqualizerManager.setReverbPreset(PresetReverb.PRESET_NONE)
            }
            "3D Space" -> {
                setSpeedAndPitch(1.0f, 1.0f, "3D Space")
                EqualizerManager.setVirtualizer(900)
                EqualizerManager.setReverbPreset(PresetReverb.PRESET_SMALLROOM)
            }
        }
    }

    fun toggleLoopA() {
        val pos = _uiState.value.positionMs
        val curA = _uiState.value.loopPointAMs
        _uiState.value = if (curA == null) {
            _uiState.value.copy(loopPointAMs = pos, loopPointBMs = null)
        } else if (_uiState.value.loopPointBMs == null) {
            val a = minOf(curA, pos)
            val b = maxOf(curA, pos)
            if (b - a >= 500L) _uiState.value.copy(loopPointAMs = a, loopPointBMs = b)
            else _uiState.value.copy(loopPointAMs = null, loopPointBMs = null)
        } else {
            _uiState.value.copy(loopPointAMs = null, loopPointBMs = null)
        }
    }

    fun clearLoopPoints() {
        _uiState.value = _uiState.value.copy(loopPointAMs = null, loopPointBMs = null)
    }

    private fun trackKey(track: TrackEntity): String =
        if (track.id > 0) "id_${track.id}" else "uri_${track.uri}"

    private fun trackToMediaItem(key: String, track: TrackEntity): MediaItem {
        if (track.filePath.endsWith(".m4a", ignoreCase = true)) {
            runCatching { Mp4SidxMerger.repairIfNeeded(File(track.filePath)) }
        }
        val extras = Bundle().apply {
            putLong("track_id", track.id)
            putString("artwork_uri", track.artworkUri)
            putLong("duration_ms", track.durationMs)
            putString("remote_id", track.remoteId)
            putString("remote_provider", track.remoteProvider)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply {
                track.artworkUri?.let { art ->
                    runCatching { Uri.parse(art) }.getOrNull()?.let { setArtworkUri(it) }
                }
            }
            .setExtras(extras)
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(key)
            .setUri(track.uri)
            .setMediaMetadata(metadata)
        if (track.uri.startsWith("http", ignoreCase = true) &&
            (track.uri.contains(".m3u8", ignoreCase = true) || track.uri.contains("/playlist/", ignoreCase = true))
        ) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    private fun mediaItemToTrack(item: MediaItem): TrackEntity {
        val md = item.mediaMetadata
        val extras = md.extras
        return TrackEntity(
            id = extras?.getLong("track_id") ?: 0L,
            title = md.title?.toString() ?: "Unknown",
            artist = md.artist?.toString() ?: "Unknown Artist",
            album = md.albumTitle?.toString().orEmpty(),
            durationMs = extras?.getLong("duration_ms") ?: 0L,
            uri = item.localConfiguration?.uri?.toString().orEmpty(),
            artworkUri = extras?.getString("artwork_uri") ?: md.artworkUri?.toString(),
            remoteId = extras?.getString("remote_id"),
            remoteProvider = extras?.getString("remote_provider").orEmpty()
        )
    }
}
