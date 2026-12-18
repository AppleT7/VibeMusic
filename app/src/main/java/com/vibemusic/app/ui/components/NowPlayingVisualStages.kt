package com.vibemusic.app.ui.components

import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.vibemusic.app.R
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.remote.LyricsClient
import com.vibemusic.app.data.remote.MusicVideoUiState
import com.vibemusic.app.player.OkHttpStreamDataSource
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

@Composable
fun InlineLiveLyricsStage(
    track: TrackEntity,
    lyricsText: String?,
    translatedLyrics: List<String>,
    showTranslation: Boolean,
    isTranslating: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1.0f,
    positionUpdatedElapsedMs: Long = 0L,
    hapticsEnabled: Boolean,
    onSeekTo: (Long) -> Unit,
    onToggleTranslation: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val raw = lyricsText ?: ""
    val syncedLines = remember(raw) {
        if (raw.isBlank()) emptyList() else LyricsClient.parseSyncedLines(raw)
    }
    var livePosMs by remember(track.uri) { mutableLongStateOf(positionMs) }
    LaunchedEffect(isPlaying, positionMs, positionUpdatedElapsedMs, playbackSpeed) {
        livePosMs = positionMs
        if (isPlaying && syncedLines.isNotEmpty() && positionUpdatedElapsedMs > 0L) {
            while (true) {
                withFrameMillis {
                    val elapsed = (SystemClock.elapsedRealtime() - positionUpdatedElapsedMs).coerceAtLeast(0L)
                    livePosMs = positionMs + (elapsed * playbackSpeed).toLong()
                }
            }
        }
    }
    val adjustedPos = (livePosMs + 140L + track.lyricsOffsetMs).coerceAtLeast(0L)
    val activeIdx = remember(syncedLines, adjustedPos) {
        if (syncedLines.isEmpty()) -1
        else syncedLines.indexOfLast { it.timeMs <= adjustedPos }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            runCatching {
                listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
            }
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.44f), Color(0xFF0E1016).copy(alpha = 0.62f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.13f), shape)
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    repeat(5) { idx ->
                        VibeShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(if (idx % 2 == 0) 0.85f else 0.65f)
                                .height(20.dp),
                            cornerRadius = 8.dp
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
            syncedLines.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(syncedLines) { idx, line ->
                        val isActive = idx == activeIdx
                        val nextTime = syncedLines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4500L)
                        val rawGap = (nextTime - line.timeMs).coerceAtLeast(700L)
                        val speechEst = (line.text.length * 64L).coerceIn(1300L, 4800L)
                        val lineDur = minOf(rawGap, speechEst).coerceAtLeast(650L)
                        val lineProgress = if (isActive) {
                            ((adjustedPos - line.timeMs).toFloat() / lineDur.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        val scale by animateFloatAsState(
                            targetValue = if (isActive) 1.03f else 0.97f,
                            animationSpec = tween(220),
                            label = "lyricScale"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSeekTo((line.timeMs - track.lyricsOffsetMs).coerceAtLeast(0L))
                                }
                                .padding(vertical = 3.dp)
                        ) {
                            if (isActive && line.text.isNotEmpty()) {
                                val splitIdx = (line.text.length * lineProgress).toInt().coerceIn(0, line.text.length)
                                val annotated = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                                        append(line.text.substring(0, splitIdx))
                                    }
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.62f), fontWeight = FontWeight.Bold)) {
                                        append(line.text.substring(splitIdx))
                                    }
                                }
                                Text(
                                    text = annotated,
                                    fontSize = 21.sp,
                                    lineHeight = 27.sp
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (idx < activeIdx) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.44f)
                                )
                            }

                            val trText = translatedLyrics.getOrNull(idx)
                            if (showTranslation && !trText.isNullOrBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = trText,
                                    fontSize = if (isActive) 14.sp else 12.sp,
                                    lineHeight = 18.sp,
                                    color = if (isActive) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
            raw.isNotBlank() && !raw.startsWith("Текст песни не найден") -> {
                val plainLines = remember(raw) { raw.lines().filter { it.isNotBlank() } }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 18.dp, end = 18.dp, top = 48.dp, bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    plainLines.forEachIndexed { idx, line ->
                        Text(
                            text = line,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        val trText = translatedLyrics.getOrNull(idx)
                        if (showTranslation && !trText.isNullOrBlank()) {
                            Text(
                                text = trText,
                                fontSize = 13.sp,
                                color = SpotifyGreen
                            )
                        }
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Lyrics, contentDescription = null, tint = SpotifyTextSecondary, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Текст для этого трека пока не найден",
                        style = MaterialTheme.typography.titleMedium,
                        color = SpotifyTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onOpenFullLyrics) {
                        Text("Ввести или найти текст", color = SpotifyGreen)
                    }
                }
            }
        }

        // Top & Bottom gradient edge fade
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f))))
        )

        // Floating Mini Controls top-right
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (showTranslation) SpotifyGreen else Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleTranslation)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isTranslating) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = if (showTranslation) Color.Black else SpotifyGreen)
                    } else {
                        Icon(
                            Icons.Default.Translate,
                            contentDescription = "Перевод",
                            tint = if (showTranslation) Color.Black else SpotifyTextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = "Перевод",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = if (showTranslation) Color.Black else SpotifyTextPrimary
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onOpenFullLyrics),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.OpenInFull, contentDescription = "Открыть полностью", tint = SpotifyTextPrimary, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun NowPlayingVideoStage(
    track: TrackEntity,
    videoState: MusicVideoUiState,
    isPlaying: Boolean,
    positionMs: Long,
    playbackSpeed: Float,
    positionUpdatedElapsedMs: Long = 0L,
    onRetry: () -> Unit,
    onNextVariant: () -> Unit,
    onSwitchToLyrics: () -> Unit,
    onTogglePlayPause: () -> Unit,
    immersiveCanvas: Boolean = false,
    isCleanFullscreen: Boolean = false,
    onToggleCleanFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var firstFrameRendered by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var failedAutoSkipCount by remember(track.uri) { mutableIntStateOf(0) }
    var lastVideoSeekElapsedMs by remember { mutableLongStateOf(0L) }
    var useWebFallback by remember(videoState.activeIndex, videoState.trackUri, videoState.fallbackYoutubeVideoId) {
        mutableStateOf(false)
    }
    val videoOkHttpClient = remember { OkHttpStreamDataSource.createVideoOkHttpClient() }
    val latestVideoState by rememberUpdatedState(videoState)
    val latestOnNextVariant by rememberUpdatedState(onNextVariant)
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestPosUpdatedAt by rememberUpdatedState(positionUpdatedElapsedMs)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    val streamUrl = videoState.activeVideoUrl
    val ytFallbackId = videoState.fallbackYoutubeVideoId
    val activeWebVideoId = if ((streamUrl.isNullOrBlank() || useWebFallback) && !ytFallbackId.isNullOrBlank()) ytFallbackId else null
    val hasAnyVideoSource = !streamUrl.isNullOrBlank() || !activeWebVideoId.isNullOrBlank()

    fun computeTargetVideoPosMs(): Long {
        val now = SystemClock.elapsedRealtime()
        val elapsed = if (latestIsPlaying && latestPosUpdatedAt > 0L) {
            (now - latestPosUpdatedAt).coerceIn(0L, 600L)
        } else 0L
        return (latestPositionMs + (elapsed * latestPlaybackSpeed).toLong()).coerceAtLeast(0L)
    }

    val videoPlayer = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context))
            .setAudioAttributes(AudioAttributes.DEFAULT, false)
            .build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setSeekParameters(SeekParameters(300_000L, 300_000L))
            }
    }

    DisposableEffect(videoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                Log.i("MusicVideo", "Rendered first frame ${videoPlayer.videoSize.width}x${videoPlayer.videoSize.height}")
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    Log.i("MusicVideo", "VideoSizeChanged ${videoSize.width}x${videoSize.height}")
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("MusicVideo", "ExoPlayer error: ${error.errorCodeName} ${error.cause?.message}")
                val curState = latestVideoState
                if (!curState.fallbackYoutubeVideoId.isNullOrBlank() && !useWebFallback) {
                    Log.i("MusicVideo", "Switching to YouTube WebView fallback for ${curState.fallbackYoutubeVideoId}")
                    useWebFallback = true
                    playbackError = null
                    return
                }
                val maxAutoSkips = minOf(curState.candidates.size - 1, 2)
                if (curState.candidates.size > 1 && failedAutoSkipCount < maxAutoSkips) {
                    failedAutoSkipCount += 1
                    playbackError = error.errorCodeName
                    latestOnNextVariant()
                } else {
                    playbackError = "Ошибка видеопотока (${error.errorCodeName})"
                }
            }
        }
        videoPlayer.addListener(listener)
        onDispose {
            videoPlayer.removeListener(listener)
            runCatching { videoPlayer.release() }
        }
    }

    LaunchedEffect(streamUrl, useWebFallback, videoState.isHls, videoState.activeUserAgent) {
        if (!streamUrl.isNullOrBlank() && !useWebFallback) {
            firstFrameRendered = false
            playbackError = null
            val effectiveUa = videoState.activeUserAgent
                ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
            val okHttpFactory = OkHttpStreamDataSource.Factory(videoOkHttpClient, effectiveUa)
            val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
            val builder = MediaItem.Builder().setUri(streamUrl)
            if (videoState.isHls) {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            val mediaSource = DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(builder.build())
            videoPlayer.setMediaSource(mediaSource)
            videoPlayer.prepare()
            videoPlayer.volume = 0f
            videoPlayer.playWhenReady = isPlaying
        } else {
            videoPlayer.stop()
            videoPlayer.clearMediaItems()
        }
    }

    // First-frame watchdog: switch to WebView or skip candidate after 10 seconds
    LaunchedEffect(streamUrl, activeWebVideoId, firstFrameRendered, playbackError, videoState.isLoading) {
        if (!videoState.isLoading && hasAnyVideoSource && !firstFrameRendered && playbackError == null) {
            delay(10_000L)
            if (!latestVideoState.isLoading && !firstFrameRendered && playbackError == null) {
                val curState = latestVideoState
                if (!useWebFallback && !curState.fallbackYoutubeVideoId.isNullOrBlank() && activeWebVideoId == null) {
                    Log.w("MusicVideo", "ExoPlayer timeout -> switching to YouTube WebView embed")
                    useWebFallback = true
                    return@LaunchedEffect
                }
                Log.w("MusicVideo", "First frame timeout after 10s for vid=${activeWebVideoId ?: streamUrl}")
                val maxAutoSkips = minOf(curState.candidates.size - 1, 2)
                if (curState.candidates.size > 1 && failedAutoSkipCount < maxAutoSkips) {
                    failedAutoSkipCount += 1
                    latestOnNextVariant()
                } else {
                    playbackError = "Видеопоток не отвечает"
                }
            }
        }
    }

    LaunchedEffect(isPlaying, playbackSpeed) {
        videoPlayer.volume = 0f
        videoPlayer.playWhenReady = isPlaying
        runCatching { videoPlayer.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.5f, 2.0f)) }
        videoPlayer.repeatMode = Player.REPEAT_MODE_ONE
    }

    // Initial automatic frame lock as soon as the first frame renders
    LaunchedEffect(firstFrameRendered, streamUrl) {
        if (firstFrameRendered && !streamUrl.isNullOrBlank()) {
            val vidDur = videoPlayer.duration
            val targetPos = computeTargetVideoPosMs()
            if (vidDur != C.TIME_UNSET && vidDur > 0L && targetPos < vidDur - 500L &&
                abs(videoPlayer.currentPosition - targetPos) > 150L
            ) {
                lastVideoSeekElapsedMs = SystemClock.elapsedRealtime()
                videoPlayer.seekTo(targetPos)
            }
        }
    }

    // Invisible 200ms automatic PLL lip-sync (<65ms convergence via smooth speed micro-drift, zero HLS stutter)
    LaunchedEffect(streamUrl, firstFrameRendered) {
        if (streamUrl.isNullOrBlank() || !firstFrameRendered) return@LaunchedEffect
        while (true) {
            delay(200L)
            if (!latestIsPlaying) {
                val base = latestPlaybackSpeed.coerceIn(0.5f, 2.0f)
                if (abs(videoPlayer.playbackParameters.speed - base) > 0.008f) {
                    runCatching { videoPlayer.playbackParameters = PlaybackParameters(base) }
                }
                continue
            }
            if (videoPlayer.playbackState == Player.STATE_BUFFERING) continue
            val vidDur = videoPlayer.duration
            if (vidDur == C.TIME_UNSET || vidDur <= 0L) continue
            val targetPos = computeTargetVideoPosMs()
            if (targetPos >= vidDur - 500L) continue

            val drift = targetPos - videoPlayer.currentPosition
            val absDrift = abs(drift)
            val now = SystemClock.elapsedRealtime()
            val baseSpeed = latestPlaybackSpeed.coerceIn(0.5f, 2.0f)

            when {
                absDrift > 1500L -> {
                    if (now - lastVideoSeekElapsedMs >= 1400L) {
                        lastVideoSeekElapsedMs = now
                        runCatching { videoPlayer.playbackParameters = PlaybackParameters(baseSpeed) }
                        videoPlayer.seekTo(targetPos)
                    }
                }
                absDrift >= 65L -> {
                    val factor = when {
                        drift > 500L -> 1.10f
                        drift > 180L -> 1.05f
                        drift > 65L -> 1.025f
                        drift < -500L -> 0.90f
                        drift < -180L -> 0.95f
                        else -> 0.975f
                    }
                    val desired = (baseSpeed * factor).coerceIn(0.5f, 2.0f)
                    if (abs(videoPlayer.playbackParameters.speed - desired) > 0.008f) {
                        runCatching { videoPlayer.playbackParameters = PlaybackParameters(desired) }
                    }
                }
                else -> {
                    if (abs(videoPlayer.playbackParameters.speed - baseSpeed) > 0.008f) {
                        runCatching { videoPlayer.playbackParameters = PlaybackParameters(baseSpeed) }
                    }
                }
            }
        }
    }

    val shape = if (immersiveCanvas) RectangleShape else RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(Color(0xFF0E0F14))
            .then(
                if (immersiveCanvas) Modifier
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            )
    ) {
        // Blurred / Dimmed cover backdrop underneath until video frame renders
        ArtworkImage(
            artworkUri = track.artworkUri,
            contentDescription = track.title,
            size = 340.dp,
            cornerRadius = if (immersiveCanvas) 0.dp else 22.dp,
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (firstFrameRendered && playbackError == null && hasAnyVideoSource) 0f else if (immersiveCanvas) 0.34f else 0.48f)
        )

        if (playbackError == null) {
            if (activeWebVideoId != null) {
                YouTubeClipWebView(
                    videoId = activeWebVideoId,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    syncMode = true,
                    playbackSpeed = playbackSpeed,
                    fillSquareCrop = !immersiveCanvas,
                    immersivePortrait = immersiveCanvas && !isLandscape,
                    onVideoPlaying = { firstFrameRendered = true },
                    onEmbedError = {
                        val curState = latestVideoState
                        val maxAutoSkips = minOf(curState.candidates.size - 1, 3)
                        if (curState.candidates.size > 1 && failedAutoSkipCount < maxAutoSkips) {
                            failedAutoSkipCount += 1
                            latestOnNextVariant()
                        } else {
                            playbackError = "Клип не встраивается (выберите другой вариант)"
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!streamUrl.isNullOrBlank()) {
                AndroidView(
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_canvas_video, null) as PlayerView).apply {
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = videoPlayer
                        }
                    },
                    update = { pv ->
                        pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        if (pv.player !== videoPlayer) pv.player = videoPlayer
                    },
                    onRelease = { pv ->
                        pv.player = null
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (immersiveCanvas) {
            // Smoothly hide dark scrims when Clean Fullscreen is active so full vertical video shines cleanly
            AnimatedVisibility(
                visible = !isCleanFullscreen,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.72f),
                                        Color.Black.copy(alpha = 0.28f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.55f)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.48f),
                                        Color.Black.copy(alpha = 0.88f),
                                        Color.Black.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )
                }
            }
        }

        // Loading / Error states & Video title pill
        if (firstFrameRendered && playbackError == null && videoState.activeVideoTitle.isNotBlank() && !immersiveCanvas) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = videoState.activeVideoTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val statusModifier = if (immersiveCanvas) Modifier.align(Alignment.Center).padding(bottom = 110.dp) else Modifier.align(Alignment.Center)
        when {
            videoState.isLoading -> {
                Box(
                    modifier = statusModifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                        Text("Ищу клип к треку...", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                }
            }
            hasAnyVideoSource && !firstFrameRendered && playbackError == null -> {
                Box(
                    modifier = statusModifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                        Text("Загружаю видео...", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                }
            }
            videoState.error != null || playbackError != null -> {
                Column(
                    modifier = statusModifier
                        .padding(20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.76f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = playbackError ?: videoState.error ?: "Клип недоступен",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (videoState.candidates.size > 1) onNextVariant() else onRetry()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (videoState.candidates.size > 1) "Другой" else "Повторить", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSwitchToLyrics,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("На текст", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }

        // Minimalist Floating Video Controls (rendered here only in non-immersive mode; NowPlayingSheet draws them in foreground)
        AnimatedVisibility(
            visible = !immersiveCanvas && !isCleanFullscreen && hasAnyVideoSource,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
            modifier = if (immersiveCanvas) {
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = if (isLandscape) 14.dp else 118.dp, end = 20.dp)
            } else {
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            }
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (videoState.candidates.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.52f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onNextVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(14.dp))
                            Text(
                                text = "${videoState.activeIndex + 1}/${videoState.candidates.size}",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable(onClick = onToggleCleanFullscreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "На весь экран", tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Clean Spotify-style fullscreen overlay: tap anywhere to return controls, tiny exit chip + subtle bottom title
        if (immersiveCanvas && isCleanFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleCleanFullscreen
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 14.dp, end = 18.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable(onClick = onToggleCleanFullscreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = "Вернуть управление", tint = Color.White, modifier = Modifier.size(20.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Column {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeClipWebView(
    videoId: String,
    isPlaying: Boolean,
    positionMs: Long,
    syncMode: Boolean,
    playbackSpeed: Float,
    fillSquareCrop: Boolean,
    immersivePortrait: Boolean = false,
    onVideoPlaying: () -> Unit,
    onEmbedError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnPlaying by rememberUpdatedState(onVideoPlaying)
    val latestOnError by rememberUpdatedState(onEmbedError)
    val latestSyncMode by rememberUpdatedState(syncMode)
    val webViewHolder = remember(videoId, fillSquareCrop, immersivePortrait) { mutableStateOf<WebView?>(null) }

    val frameCss = when {
        immersivePortrait -> "position:fixed;top:50%;left:50%;width:320vw;height:112vh;transform:translate(-50%,-50%);border:0;pointer-events:none;"
        fillSquareCrop -> "position:fixed;top:50%;left:50%;width:182vw;height:182vh;transform:translate(-50%,-50%);border:0;pointer-events:none;"
        else -> "position:fixed;inset:0;width:100vw;height:100vh;border:0;pointer-events:none;"
    }

    val html = remember(videoId, fillSquareCrop, immersivePortrait) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
          <style>
            html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:#0e0f14;}
            #player{${frameCss}}
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var ytPlayer = null;
            var vibePlaying = false;
            var tag = document.createElement('script');
            tag.src = 'https://www.youtube.com/iframe_api';
            document.head.appendChild(tag);
            function onYouTubeIframeAPIReady() {
              ytPlayer = new YT.Player('player', {
                videoId: '$videoId',
                playerVars: {
                  autoplay: 1, mute: 1, controls: 0, playsinline: 1,
                  loop: 1, playlist: '$videoId', rel: 0, modestbranding: 1,
                  iv_load_policy: 3, disablekb: 1, fs: 0, origin: 'https://www.youtube.com'
                },
                events: {
                  onReady: function(e) {
                    try { e.target.mute(); e.target.playVideo(); } catch(_) {}
                  },
                  onStateChange: function(e) {
                    if (e.data === 1) {
                      vibePlaying = true;
                      if (window.VibeClipBridge) window.VibeClipBridge.onPlaying();
                    }
                  },
                  onError: function(e) {
                    if (window.VibeClipBridge) window.VibeClipBridge.onError(e.data || -1);
                  }
                }
              });
            }
            window.vibeSetPlaying = function(p) {
              try {
                if (!ytPlayer) return;
                if (p && ytPlayer.playVideo) { ytPlayer.mute(); ytPlayer.playVideo(); }
                else if (!p && ytPlayer.pauseVideo) { ytPlayer.pauseVideo(); }
              } catch(_) {}
            };
            window.vibeSetRate = function(r) {
              try { if (ytPlayer && ytPlayer.setPlaybackRate) ytPlayer.setPlaybackRate(r); } catch(_) {}
            };
            window.vibeSyncTime = function(sec) {
              try {
                if (!ytPlayer || !ytPlayer.getCurrentTime || !ytPlayer.seekTo) return;
                var dur = ytPlayer.getDuration ? ytPlayer.getDuration() : 0;
                if (dur > 0 && sec >= dur - 2) return;
                var cur = ytPlayer.getCurrentTime();
                if (Math.abs(cur - sec) > 3.2) ytPlayer.seekTo(sec, true);
              } catch(_) {}
            };
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    LaunchedEffect(isPlaying, playbackSpeed) {
        val wv = webViewHolder.value ?: return@LaunchedEffect
        wv.evaluateJavascript("window.vibeSetPlaying && window.vibeSetPlaying($isPlaying);", null)
        wv.evaluateJavascript("window.vibeSetRate && window.vibeSetRate(${playbackSpeed.coerceIn(0.5f, 2.0f)});", null)
    }

    val syncBucket = positionMs / 3500L
    LaunchedEffect(syncBucket, syncMode) {
        if (latestSyncMode) {
            val wv = webViewHolder.value ?: return@LaunchedEffect
            val sec = positionMs / 1000.0
            wv.evaluateJavascript("window.vibeSyncTime && window.vibeSyncTime($sec);", null)
        }
    }

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                webChromeClient = WebChromeClient()
                val mainHandler = Handler(Looper.getMainLooper())
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onPlaying() {
                        mainHandler.post {
                            Log.i("MusicVideo", "YouTube WebView playing vid=$videoId")
                            latestOnPlaying()
                        }
                    }

                    @JavascriptInterface
                    fun onError(code: Int) {
                        mainHandler.post {
                            Log.w("MusicVideo", "YouTube WebView embed error code=$code vid=$videoId")
                            latestOnError()
                        }
                    }
                }, "VibeClipBridge")
                loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
                webViewHolder.value = this
            }
        },
        update = { wv ->
            webViewHolder.value = wv
        },
        onRelease = { wv ->
            runCatching {
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        },
        modifier = modifier
    )
}
