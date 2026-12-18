package com.vibemusic.app.ui.components

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.SavedQueueEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.HudElements
import com.vibemusic.app.data.prefs.NowPlayingVisualMode
import com.vibemusic.app.data.prefs.PlayButtonStyle
import com.vibemusic.app.data.prefs.PlayerDockAction
import com.vibemusic.app.data.prefs.PlayerLayoutStyle
import com.vibemusic.app.data.prefs.SeekbarStyle
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.data.remote.LyricsClient
import com.vibemusic.app.data.remote.MusicVideoUiState
import com.vibemusic.app.player.PlaybackUiState
import com.vibemusic.app.player.SleepTimerState
import com.vibemusic.app.player.WaveformExtractor
import com.vibemusic.app.ui.theme.SpotifyBlack
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    prefs: UserPreferencesState = UserPreferencesState(),
    sleepTimerState: SleepTimerState,
    isFavorite: Boolean,
    lyricsText: String?,
    translatedLyrics: List<String>,
    showTranslation: Boolean,
    isTranslatingLyrics: Boolean,
    isLoadingLyrics: Boolean,
    waveformBars: List<Float> = emptyList(),
    visualizerBars: FloatArray = FloatArray(0),
    savedQueues: List<SavedQueueEntity> = emptyList(),
    isDownloadingCurrentTrack: Boolean = false,
    isCurrentTrackDownloaded: Boolean = false,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onLoadLyrics: (TrackEntity) -> Unit,
    onToggleLyricsTranslation: () -> Unit,
    onAdjustLyricsOffset: (TrackEntity, Long) -> Unit = { _, _ -> },
    onSaveCustomLyrics: (TrackEntity, String) -> Unit = { _, _ -> },
    onToggleLoopA: () -> Unit = {},
    onClearLoop: () -> Unit = {},
    onOpenCarMode: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onStartTrackRadio: (TrackEntity) -> Unit = {},
    onOpenMoodTags: (TrackEntity) -> Unit = {},
    onOpenTrimmer: (TrackEntity) -> Unit = {},
    onDownloadCurrentTrack: (TrackEntity) -> Unit,
    onDeleteCurrentTrack: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearQueue: () -> Unit = {},
    onSaveCurrentQueue: (String) -> Unit = {},
    onLoadSavedQueue: (SavedQueueEntity) -> Unit = {},
    onDeleteSavedQueue: (SavedQueueEntity) -> Unit = {},
    audioTechBadge: String? = null,
    isAmbientActive: Boolean = false,
    musicVideoState: MusicVideoUiState = MusicVideoUiState(),
    onOpenAmbientMixer: () -> Unit = {},
    onOpenTrackInfo: () -> Unit = {},
    onSelectVisualMode: (NowPlayingVisualMode) -> Unit = {},
    onLoadMusicVideo: (TrackEntity, Boolean) -> Unit = { _, _ -> },
    onSetSpeed: (Float) -> Unit = {},
    onBlockArtist: (String) -> Unit = {},
    onOpenAudioOutput: () -> Unit = {},
    onShareToFriend: (TrackEntity) -> Unit = {}
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var dominantColor by remember { mutableStateOf(Color(0xFF2B2B3A)) }
    var secondaryColor by remember { mutableStateOf(Color(0xFF1A2A24)) }
    var tertiaryColor by remember { mutableStateOf(Color(0xFF1A162B)) }

    LaunchedEffect(track.artworkUri) {
        val art = track.artworkUri
        if (art.isNullOrBlank()) {
            dominantColor = Color(0xFF2B2B3A)
            secondaryColor = Color(0xFF192420)
            tertiaryColor = Color(0xFF1B1626)
            return@LaunchedEffect
        }
        runCatching {
            val loader = ImageLoader(context)
            val req = ImageRequest.Builder(context)
                .data(art)
                .allowHardware(false)
                .build()
            val result = loader.execute(req)
            if (result is SuccessResult) {
                val bmp = (result.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) {
                    val palette = Palette.from(bmp).generate()
                    val c1 = palette.getDarkVibrantColor(palette.getVibrantColor(0xFF2B2B3A.toInt()))
                    val c2 = palette.getMutedColor(palette.getDarkMutedColor(0xFF18221D.toInt()))
                    val c3 = palette.getVibrantColor(palette.getLightVibrantColor(c1))
                    dominantColor = Color(c1)
                    secondaryColor = Color(c2)
                    tertiaryColor = Color(c3).copy(alpha = 0.88f)
                }
            }
        }
    }

    val animatedTopColor by animateColorAsState(targetValue = dominantColor, animationSpec = tween(550), label = "c1")
    val animatedMidColor by animateColorAsState(targetValue = secondaryColor, animationSpec = tween(550), label = "c2")
    val animatedGlowColor by animateColorAsState(targetValue = tertiaryColor, animationSpec = tween(650), label = "c3")

    val meshTransition = rememberInfiniteTransition(label = "mesh")
    val meshShift by meshTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
        label = "meshShift"
    )
    val auraPhase by meshTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(8500, easing = LinearEasing), RepeatMode.Restart),
        label = "auraPhase"
    )

    val vinylTransition = rememberInfiniteTransition(label = "vinyl")
    val vinylAngle by vinylTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "vinylAngle"
    )

    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showDoubleTapHeart by remember { mutableStateOf(false) }
    var isCleanCanvasMode by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = dismissDragY.coerceAtLeast(0f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "sheetDismissY"
    )
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val currentView = LocalView.current

    BackHandler(enabled = true) {
        if (prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO && isCleanCanvasMode) {
            isCleanCanvasMode = false
        } else {
            onDismiss()
        }
    }

    DisposableEffect(prefs.nowPlayingVisualMode, prefs.keepScreenOnLyricsVideo, state.isPlaying) {
        val keepAwake = prefs.keepScreenOnLyricsVideo &&
            state.isPlaying &&
            (prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO || prefs.nowPlayingVisualMode == NowPlayingVisualMode.LYRICS)
        currentView.keepScreenOn = keepAwake
        onDispose {
            currentView.keepScreenOn = false
        }
    }

    LaunchedEffect(prefs.nowPlayingVisualMode) {
        if (prefs.nowPlayingVisualMode != NowPlayingVisualMode.VIDEO) {
            isCleanCanvasMode = false
        }
    }

    LaunchedEffect(showDoubleTapHeart) {
        if (showDoubleTapHeart) {
            delay(750L)
            showDoubleTapHeart = false
        }
    }

    LaunchedEffect(track.uri, prefs.nowPlayingVisualMode) {
        if (prefs.showPlayerLyricsPill || prefs.nowPlayingVisualMode == NowPlayingVisualMode.LYRICS) {
            onLoadLyrics(track)
        }
        if (prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO) {
            onLoadMusicVideo(track, false)
        }
    }

    val activeWaveform = remember(waveformBars, track.title) {
        if (waveformBars.size == WaveformExtractor.BUCKETS) waveformBars
        else WaveformExtractor.deterministicWaveform("${track.artist}_${track.title}")
    }

    val bgBrush = if (prefs.meshGradientBg) {
        Brush.linearGradient(
            colors = listOf(
                animatedTopColor.copy(alpha = 0.9f),
                animatedMidColor.copy(alpha = 0.7f),
                SpotifyBlack,
                SpotifyBlack
            ),
            start = Offset(0f, 300f * meshShift),
            end = Offset(900f, 1800f - 300f * meshShift)
        )
    } else {
        Brush.verticalGradient(listOf(animatedTopColor.copy(alpha = 0.85f), SpotifyBlack, SpotifyBlack))
    }

    val bassEnergy = remember(state.isPlaying, visualizerBars) {
        if (state.isPlaying && visualizerBars.isNotEmpty()) {
            visualizerBars.take(6).average().toFloat().coerceIn(0.12f, 1f)
        } else 0.18f
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDismissOffsetY.roundToInt()) },
        color = SpotifyBlack
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO) {
                // Spotify Canvas full-bleed video clip behind translucent top/bottom player controls
                NowPlayingVideoStage(
                    track = track,
                    videoState = musicVideoState,
                    isPlaying = state.isPlaying,
                    positionMs = state.positionMs,
                    playbackSpeed = state.playbackSpeed,
                    positionUpdatedElapsedMs = state.positionUpdatedElapsedMs,
                    onRetry = { onLoadMusicVideo(track, false) },
                    onNextVariant = { onLoadMusicVideo(track, true) },
                    onSwitchToLyrics = { onSelectVisualMode(NowPlayingVisualMode.LYRICS) },
                    onTogglePlayPause = onPlayPause,
                    immersiveCanvas = true,
                    isCleanFullscreen = isCleanCanvasMode,
                    onToggleCleanFullscreen = { isCleanCanvasMode = !isCleanCanvasMode },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Living shimmering glow emanating outward from the artwork theme palette
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val originY = size.height * 0.36f
                        val c1Center = Offset(
                            x = size.width * (0.50f + 0.16f * cos(auraPhase)),
                            y = originY + size.height * 0.05f * sin(auraPhase)
                        )
                        val r1 = size.width * (0.76f + 0.16f * bassEnergy)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedTopColor.copy(alpha = 0.72f + 0.16f * bassEnergy),
                                    animatedTopColor.copy(alpha = 0.28f),
                                    Color.Transparent
                                ),
                                center = c1Center,
                                radius = r1
                            ),
                            radius = r1,
                            center = c1Center
                        )

                        val c2Center = Offset(
                            x = size.width * (0.50f - 0.18f * cos(auraPhase * 0.85f)),
                            y = originY - size.height * 0.06f * cos(auraPhase)
                        )
                        val r2 = size.width * (0.64f + 0.14f * bassEnergy)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedGlowColor.copy(alpha = 0.56f + 0.20f * bassEnergy),
                                    animatedGlowColor.copy(alpha = 0.18f),
                                    Color.Transparent
                                ),
                                center = c2Center,
                                radius = r2
                            ),
                            radius = r2,
                            center = c2Center
                        )

                        val c3Center = Offset(
                            x = size.width * (0.50f + 0.10f * sin(auraPhase * 1.2f)),
                            y = originY + size.height * 0.10f
                        )
                        val r3 = size.width * 0.85f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedMidColor.copy(alpha = 0.45f),
                                    Color.Transparent
                                ),
                                center = c3Center,
                                radius = r3
                            ),
                            radius = r3,
                            center = c3Center
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !(prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO && isCleanCanvasMode),
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                val coverScale by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1.0f else if (prefs.stylePreset == AppStylePreset.APPLE) 0.85f else 0.91f,
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 260f),
                    label = "coverScale"
                )

                val swipeDownDismissModifier = Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dismissDragY > 135f) {
                                dismissDragY = 0f
                                onDismiss()
                            } else {
                                dismissDragY = 0f
                            }
                        },
                        onDragCancel = { dismissDragY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            if (dragAmount > 0f || dismissDragY > 0f) {
                                change.consume()
                                dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
                            }
                        }
                    )
                }

                @Composable
                fun ModeSwitcherPill() {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(22.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NowPlayingVisualMode.entries.forEach { mode ->
                            val active = prefs.nowPlayingVisualMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (active) SpotifyGreen else Color.Transparent)
                                    .clickable {
                                        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectVisualMode(mode)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (active) Color.Black else SpotifyTextPrimary
                                )
                            }
                        }
                    }
                }

                @Composable
                fun StageContent(modifier: Modifier = Modifier) {
                    val coverMaxSize = when (prefs.playerLayout) {
                        PlayerLayoutStyle.FULLSCREEN -> 372.dp
                        PlayerLayoutStyle.MINIMAL -> 250.dp
                        else -> 332.dp
                    }
                    Box(
                        modifier = modifier,
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = prefs.nowPlayingVisualMode,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "npStage",
                            modifier = Modifier.fillMaxSize()
                        ) { mode ->
                            when (mode) {
                                NowPlayingVisualMode.LYRICS -> {
                                    InlineLiveLyricsStage(
                                        track = track,
                                        lyricsText = lyricsText,
                                        translatedLyrics = translatedLyrics,
                                        showTranslation = showTranslation,
                                        isTranslating = isTranslatingLyrics,
                                        isLoading = isLoadingLyrics,
                                        positionMs = state.positionMs,
                                        isPlaying = state.isPlaying,
                                        playbackSpeed = state.playbackSpeed,
                                        positionUpdatedElapsedMs = state.positionUpdatedElapsedMs,
                                        hapticsEnabled = prefs.hapticsEnabled,
                                        onSeekTo = onSeekTo,
                                        onToggleTranslation = onToggleLyricsTranslation,
                                        onOpenFullLyrics = { showLyrics = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                NowPlayingVisualMode.VIDEO -> {
                                    var videoSwipeX by remember { mutableFloatStateOf(0f) }
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(swipeDownDismissModifier)
                                                .pointerInput(track.uri) {
                                                    detectHorizontalDragGestures(
                                                        onDragEnd = {
                                                            if (videoSwipeX < -100f) {
                                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                onNext()
                                                            } else if (videoSwipeX > 100f) {
                                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                onPrevious()
                                                            }
                                                            videoSwipeX = 0f
                                                        },
                                                        onDragCancel = { videoSwipeX = 0f },
                                                        onHorizontalDrag = { _, d -> videoSwipeX += d }
                                                    )
                                                }
                                                .pointerInput(track.uri, "videoTap") {
                                                    detectTapGestures(
                                                        onTap = { isCleanCanvasMode = true },
                                                        onDoubleTap = {
                                                            if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onToggleFavorite()
                                                            showDoubleTapHeart = true
                                                        }
                                                    )
                                                }
                                        )

                                        val hasVideoSource = !musicVideoState.activeVideoUrl.isNullOrBlank() ||
                                            !musicVideoState.fallbackYoutubeVideoId.isNullOrBlank()
                                        if (hasVideoSource) {
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (musicVideoState.candidates.size > 1) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(Color.Black.copy(alpha = 0.58f))
                                                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                                                            .clickable {
                                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                onLoadMusicVideo(track, true)
                                                            }
                                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Icon(Icons.Default.SwapHoriz, contentDescription = "Сменить клип", tint = SpotifyGreen, modifier = Modifier.size(15.dp))
                                                            Text(
                                                                text = "Клип ${musicVideoState.activeIndex + 1}/${musicVideoState.candidates.size}",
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
                                                        .background(Color.Black.copy(alpha = 0.58f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                                                        .clickable { isCleanCanvasMode = true },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.Fullscreen, contentDescription = "На весь экран", tint = Color.White, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                        }

                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = showDoubleTapHeart,
                                            enter = scaleIn() + fadeIn(),
                                            exit = scaleOut() + fadeOut(),
                                            modifier = Modifier.align(Alignment.Center)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Favorite,
                                                contentDescription = null,
                                                tint = SpotifyGreen,
                                                modifier = Modifier.size(92.dp)
                                            )
                                        }
                                    }
                                }
                                NowPlayingVisualMode.COVER -> {
                                    var swipeTotal by remember(track.uri) { mutableFloatStateOf(0f) }
                                    val animatedDragX by animateFloatAsState(
                                        targetValue = swipeTotal.coerceIn(-160f, 160f),
                                        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
                                        label = "coverDragX"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(swipeDownDismissModifier),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .sizeIn(maxWidth = coverMaxSize, maxHeight = coverMaxSize)
                                                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                                                .graphicsLayer {
                                                    scaleX = coverScale
                                                    scaleY = coverScale
                                                    translationX = animatedDragX * 0.45f
                                                }
                                                .pointerInput(track.uri, prefs.playerSwipeRightNext) {
                                                    detectHorizontalDragGestures(
                                                        onDragEnd = {
                                                            if (swipeTotal > 85f) {
                                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                if (prefs.playerSwipeRightNext) onNext() else onPrevious()
                                                            } else if (swipeTotal < -85f) {
                                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                if (prefs.playerSwipeRightNext) onPrevious() else onNext()
                                                            }
                                                            swipeTotal = 0f
                                                        },
                                                        onDragCancel = { swipeTotal = 0f },
                                                        onHorizontalDrag = { _, d -> swipeTotal += d }
                                                    )
                                                }
                                                .pointerInput(track.uri, "coverDoubleTap") {
                                                    detectTapGestures(
                                                        onDoubleTap = {
                                                            if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onToggleFavorite()
                                                            showDoubleTapHeart = true
                                                        }
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val isRing = prefs.visualizerStyle == VisualizerStyle.RING
                                            val coverSquareRadius = if (prefs.playerLayout == PlayerLayoutStyle.FULLSCREEN) 22.dp else 18.dp
                                            if (isRing) {
                                                Canvas(modifier = Modifier.fillMaxSize()) {
                                                    val bars = if (visualizerBars.isNotEmpty()) visualizerBars else FloatArray(24) { if (state.isPlaying) 0.16f else 0.08f }
                                                    val avg = bars.average().toFloat().coerceIn(0f, 1f)
                                                    if (prefs.playerLayout == PlayerLayoutStyle.VINYL) {
                                                        val baseR = (size.minDimension / 2f) * (0.84f + avg * 0.05f)
                                                        drawCircle(
                                                            color = SpotifyGreen.copy(alpha = 0.22f + avg * 0.35f),
                                                            radius = baseR + 4.dp.toPx(),
                                                            style = Stroke(width = 8.dp.toPx())
                                                        )
                                                        drawCircle(
                                                            color = SpotifyGreen.copy(alpha = 0.78f),
                                                            radius = baseR,
                                                            style = Stroke(width = 2.5.dp.toPx())
                                                        )
                                                        val count = 32
                                                        val cx = size.width / 2f
                                                        val cy = size.height / 2f
                                                        val innerR = (size.minDimension / 2f) * 0.85f
                                                        val maxExtend = (size.minDimension / 2f) * 0.14f
                                                        for (i in 0 until count) {
                                                            val amp = bars[i % bars.size].coerceIn(0.05f, 1f)
                                                            val angle = (2.0 * PI * i) / count
                                                            val x1 = cx + cos(angle).toFloat() * innerR
                                                            val y1 = cy + sin(angle).toFloat() * innerR
                                                            val outerR = innerR + maxExtend * amp
                                                            val x2 = cx + cos(angle).toFloat() * outerR
                                                            val y2 = cy + sin(angle).toFloat() * outerR
                                                            drawLine(
                                                                color = SpotifyGreen.copy(alpha = 0.45f + amp * 0.55f),
                                                                start = Offset(x1, y1),
                                                                end = Offset(x2, y2),
                                                                strokeWidth = 3.dp.toPx(),
                                                                cap = StrokeCap.Round
                                                            )
                                                        }
                                                    } else {
                                                        val inset = size.minDimension * 0.065f
                                                        val glowExpand = avg * 7.dp.toPx()
                                                        val cr = (coverSquareRadius + 4.dp).toPx()
                                                        drawRoundRect(
                                                            color = SpotifyGreen.copy(alpha = 0.22f + avg * 0.38f),
                                                            topLeft = Offset(inset - glowExpand, inset - glowExpand),
                                                            size = Size(size.width - (inset - glowExpand) * 2f, size.height - (inset - glowExpand) * 2f),
                                                            cornerRadius = CornerRadius(cr + glowExpand, cr + glowExpand),
                                                            style = Stroke(width = 7.dp.toPx())
                                                        )
                                                        drawRoundRect(
                                                            color = SpotifyGreen.copy(alpha = 0.85f),
                                                            topLeft = Offset(inset, inset),
                                                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                                                            cornerRadius = CornerRadius(cr, cr),
                                                            style = Stroke(width = 2.5.dp.toPx())
                                                        )
                                                        val perSide = 7
                                                        val usable = size.width - inset * 2f - cr * 0.9f
                                                        val startOffset = inset + cr * 0.45f
                                                        val maxBar = (inset * 0.78f).coerceAtLeast(6.dp.toPx())
                                                        for (k in 0 until perSide) {
                                                            val frac = (k + 0.5f) / perSide
                                                            val p = startOffset + usable * frac
                                                            val ampTop = bars[k % bars.size].coerceIn(0.08f, 1f) * maxBar
                                                            val ampRight = bars[(k + 7) % bars.size].coerceIn(0.08f, 1f) * maxBar
                                                            val ampBot = bars[(k + 14) % bars.size].coerceIn(0.08f, 1f) * maxBar
                                                            val ampLeft = bars[(k + 19) % bars.size].coerceIn(0.08f, 1f) * maxBar
                                                            val strokeW = 3.dp.toPx()
                                                            drawLine(SpotifyGreen.copy(alpha = 0.85f), Offset(p, inset), Offset(p, inset - ampTop), strokeW, StrokeCap.Round)
                                                            drawLine(SpotifyGreen.copy(alpha = 0.85f), Offset(size.width - inset, p), Offset(size.width - inset + ampRight, p), strokeW, StrokeCap.Round)
                                                            drawLine(SpotifyGreen.copy(alpha = 0.85f), Offset(size.width - p, size.height - inset), Offset(size.width - p, size.height - inset + ampBot), strokeW, StrokeCap.Round)
                                                            drawLine(SpotifyGreen.copy(alpha = 0.85f), Offset(inset, size.height - p), Offset(inset - ampLeft, size.height - p), strokeW, StrokeCap.Round)
                                                        }
                                                    }
                                                }
                                            }

                                            when (prefs.playerLayout) {
                                                PlayerLayoutStyle.VINYL -> {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize(if (isRing) 0.82f else 0.92f)
                                                            .rotate(if (state.isPlaying) vinylAngle else 0f)
                                                            .clip(CircleShape)
                                                            .background(
                                                                Brush.radialGradient(
                                                                    listOf(Color(0xFF282828), Color(0xFF0E0E0E), Color(0xFF1F1F1F), Color(0xFF080808))
                                                                )
                                                            )
                                                            .border(2.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        ArtworkImage(
                                                            artworkUri = track.artworkUri,
                                                            contentDescription = track.title,
                                                            size = 150.dp,
                                                            cornerRadius = 75.dp,
                                                            modifier = Modifier
                                                                .fillMaxSize(0.48f)
                                                                .clip(CircleShape)
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .clip(CircleShape)
                                                                .background(SpotifyBlack)
                                                                .border(2.dp, SpotifyTextSecondary.copy(alpha = 0.5f), CircleShape)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    ArtworkImage(
                                                        artworkUri = track.artworkUri,
                                                        contentDescription = track.title,
                                                        size = 340.dp,
                                                        cornerRadius = coverSquareRadius,
                                                        modifier = Modifier
                                                            .fillMaxSize(if (isRing) 0.86f else 1f)
                                                            .shadow(24.dp, RoundedCornerShape(coverSquareRadius))
                                                    )
                                                }
                                            }

                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = showDoubleTapHeart,
                                                enter = scaleIn() + fadeIn(),
                                                exit = scaleOut() + fadeOut()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Favorite,
                                                    contentDescription = null,
                                                    tint = SpotifyGreen,
                                                    modifier = Modifier.size(92.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                @Composable
                fun BottomPlayerControls(compact: Boolean = false) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Live Audio Visualizer (BARS / WAVE) — ONLY in COVER mode so it never blocks video or squeezes lyrics
                        if (!compact &&
                            prefs.nowPlayingVisualMode == NowPlayingVisualMode.COVER &&
                            (prefs.visualizerStyle == VisualizerStyle.BARS || prefs.visualizerStyle == VisualizerStyle.WAVE) &&
                            visualizerBars.isNotEmpty()
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .padding(bottom = 6.dp)
                            ) {
                                if (prefs.visualizerStyle == VisualizerStyle.BARS) {
                                    val barW = size.width / (visualizerBars.size * 1.45f)
                                    val gap = barW * 0.45f
                                    val barBrush = Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.92f), SpotifyGreen, SpotifyGreen.copy(alpha = 0.35f))
                                    )
                                    visualizerBars.forEachIndexed { idx, amp ->
                                        val h = (size.height * amp).coerceAtLeast(3.dp.toPx())
                                        val x = idx * (barW + gap)
                                        drawRoundRect(
                                            brush = barBrush,
                                            topLeft = Offset(x, size.height - h),
                                            size = Size(barW, h),
                                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                        )
                                    }
                                } else {
                                    val n = visualizerBars.size
                                    val pts = List(n) { idx ->
                                        val x = idx.toFloat() / (n - 1).coerceAtLeast(1) * size.width
                                        val amp = visualizerBars[idx].coerceIn(0.05f, 1f)
                                        val y = size.height * (1f - amp * 0.90f)
                                        Offset(x, y)
                                    }
                                    val strokePath = Path()
                                    val fillPath = Path()
                                    pts.forEachIndexed { i, p ->
                                        if (i == 0) {
                                            strokePath.moveTo(p.x, p.y)
                                            fillPath.moveTo(p.x, size.height)
                                            fillPath.lineTo(p.x, p.y)
                                        } else {
                                            val prev = pts[i - 1]
                                            val midX = (prev.x + p.x) / 2f
                                            strokePath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                                            fillPath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                                        }
                                    }
                                    fillPath.lineTo(size.width, size.height)
                                    fillPath.close()
                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(listOf(SpotifyGreen.copy(alpha = 0.38f), Color.Transparent))
                                    )
                                    drawPath(
                                        path = strokePath,
                                        color = SpotifyGreen,
                                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }

                        // Live 1-line synced lyrics subtitle (clean cinema subtitle in VIDEO mode, subtle glass pill in COVER mode)
                        val miniSyncedLine = if (prefs.showPlayerLyricsPill && prefs.nowPlayingVisualMode != NowPlayingVisualMode.LYRICS) {
                            remember(lyricsText, state.positionMs, track.lyricsOffsetMs) {
                                val raw = lyricsText ?: return@remember null
                                if (raw.startsWith("Текст песни не найден")) return@remember null
                                val parsed = LyricsClient.parseSyncedLines(raw)
                                if (parsed.isEmpty()) return@remember null
                                val adj = state.positionMs + 140L + track.lyricsOffsetMs
                                parsed.lastOrNull { it.timeMs <= adj }?.text
                            }
                        } else null

                        if (!miniSyncedLine.isNullOrBlank()) {
                            if (prefs.nowPlayingVisualMode == NowPlayingVisualMode.VIDEO) {
                                Text(
                                    text = miniSyncedLine,
                                    style = TextStyle(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.9f),
                                            offset = Offset(0f, 2f),
                                            blurRadius = 8f
                                        )
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectVisualMode(NowPlayingVisualMode.LYRICS) }
                                        .padding(bottom = 8.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.07f))
                                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
                                        .clickable { showLyrics = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = miniSyncedLine,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = SpotifyGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Title, Artist, 1-Tap Offline Download & Favorite Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val isAiTrack = remember(track.title, track.artist, track.album, track.moodTags) {
                                    AiTrackDetector.isAiTrack(track)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = track.title,
                                        style = if (compact) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                                        else MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                                        color = SpotifyTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isAiTrack) {
                                        AiTrackBadge(compact = false)
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = SpotifyTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        val combined = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                                            .joinToString(", ")
                                            .ifBlank { track.artist }
                                        onOpenArtist(combined)
                                    }
                                )
                            }

                            // 1-Tap Offline Download / Saved indicator
                            when {
                                isDownloadingCurrentTrack -> {
                                    Box(
                                        modifier = Modifier.size(40.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = SpotifyGreen,
                                            strokeWidth = 2.2.dp
                                        )
                                    }
                                }
                                !isCurrentTrackDownloaded -> {
                                    IconButton(
                                        onClick = {
                                            if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDownloadCurrentTrack(track)
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = "Скачать офлайн",
                                            tint = SpotifyTextSecondary,
                                            modifier = Modifier.size(23.dp)
                                        )
                                    }
                                }
                                else -> {
                                    IconButton(
                                        onClick = onOpenTrackInfo,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DownloadDone,
                                            contentDescription = "Скачано на устройство",
                                            tint = SpotifyGreen.copy(alpha = 0.85f),
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }

                            // Favorite Heart (always available — saves online tracks to Favorites too!)
                            val favScale by animateFloatAsState(
                                targetValue = if (isFavorite) 1.12f else 1.0f,
                                animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
                                label = "favBounce"
                            )
                            IconButton(
                                onClick = {
                                    if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavorite()
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .graphicsLayer {
                                        scaleX = favScale
                                        scaleY = favScale
                                    }
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Любимое",
                                    tint = if (isFavorite) SpotifyGreen else SpotifyTextPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

                        // Rock-Solid Customizable Seekbar (WAVEFORM / SLIDER / NEON)
                        VibePlayerSeekbar(
                            trackUri = track.uri,
                            style = prefs.seekbarStyle,
                            waveform = activeWaveform,
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            loopPointAMs = state.loopPointAMs,
                            loopPointBMs = state.loopPointBMs,
                            hapticsEnabled = prefs.hapticsEnabled,
                            onSeekTo = onSeekTo,
                            onClearLoop = onClearLoop
                        )

                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

                        // Main Playback Transport Controls (scaled + customizable Play button shell)
                        val btnScale = prefs.playerButtonScale.coerceIn(0.75f, 1.35f)
                        val playBtnSize = (if (compact) 56f else 66f).times(btnScale).dp
                        val skipIconSize = (if (compact) 32f else 36f).times(btnScale).dp
                        val sideIconSize = (23f * btnScale).dp
                        val skipBoxSize = (50f * btnScale).dp
                        val playShape = when (prefs.playButtonStyle) {
                            PlayButtonStyle.SQUIRCLE -> RoundedCornerShape(18.dp)
                            else -> CircleShape
                        }
                        val playBg = when (prefs.playButtonStyle) {
                            PlayButtonStyle.WHITE_CIRCLE -> Color.White
                            PlayButtonStyle.ACCENT_CIRCLE, PlayButtonStyle.SQUIRCLE -> SpotifyGreen
                            PlayButtonStyle.APPLE_BARE -> Color.Transparent
                        }
                        val playTint = when (prefs.playButtonStyle) {
                            PlayButtonStyle.APPLE_BARE -> Color.White
                            else -> Color.Black
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = onToggleShuffle, modifier = Modifier.size((42f * btnScale).dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = "Перемешать",
                                        tint = if (state.shuffleEnabled) SpotifyGreen else SpotifyTextSecondary,
                                        modifier = Modifier.size(sideIconSize)
                                    )
                                }
                                if (state.shuffleEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(SpotifyGreen)
                                    )
                                }
                            }

                            IconButton(onClick = onPrevious, modifier = Modifier.size(skipBoxSize)) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = SpotifyTextPrimary, modifier = Modifier.size(skipIconSize))
                            }

                            Box(
                                modifier = Modifier
                                    .size(playBtnSize)
                                    .then(if (prefs.playButtonStyle != PlayButtonStyle.APPLE_BARE) Modifier.shadow(16.dp, playShape) else Modifier)
                                    .clip(playShape)
                                    .background(playBg)
                                    .clickable {
                                        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPlayPause()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = playTint,
                                    modifier = Modifier.size(
                                        (if (prefs.playButtonStyle == PlayButtonStyle.APPLE_BARE) 46f else if (compact) 30f else 36f).times(btnScale).dp
                                    )
                                )
                            }

                            IconButton(onClick = onNext, modifier = Modifier.size(skipBoxSize)) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Вперёд", tint = SpotifyTextPrimary, modifier = Modifier.size(skipIconSize))
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val repeatActive = state.repeatMode != Player.REPEAT_MODE_OFF
                                IconButton(onClick = onCycleRepeat, modifier = Modifier.size((42f * btnScale).dp)) {
                                    val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = "Повтор",
                                        tint = if (repeatActive) SpotifyGreen else SpotifyTextSecondary,
                                        modifier = Modifier.size(sideIconSize)
                                    )
                                }
                                if (repeatActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(SpotifyGreen)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))

                        // Customizable Player Bottom Dock (actions, order, & scale configurable in Customization)
                        val dockActions = prefs.playerDockActions.ifEmpty { PlayerDockAction.defaultDock }
                        val outputIcon = rememberActiveAudioOutputIcon()
                        val isApplePlayer = prefs.stylePreset == AppStylePreset.APPLE
                        val isSpotifyPlayer = prefs.stylePreset == AppStylePreset.SPOTIFY
                        val dockIconSize = (20f * btnScale.coerceAtMost(1.22f)).dp
                        val dockSlotSize = (42f * btnScale.coerceAtMost(1.2f)).dp
                        val scrollDock = dockActions.size > 6

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(if (isSpotifyPlayer) 10.dp else 22.dp))
                                .background(
                                    when {
                                        isApplePlayer -> Color.Transparent
                                        isSpotifyPlayer -> Color.White.copy(alpha = 0.04f)
                                        else -> Color.White.copy(alpha = 0.08f)
                                    }
                                )
                                .then(
                                    if (isApplePlayer || isSpotifyPlayer) Modifier
                                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(22.dp))
                                )
                                .then(if (scrollDock) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = if (scrollDock) Arrangement.spacedBy(6.dp) else Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            dockActions.forEach { action ->
                                when (action) {
                                    PlayerDockAction.LYRICS -> {
                                        IconButton(
                                            onClick = {
                                                onLoadLyrics(track)
                                                showLyrics = true
                                            },
                                            modifier = Modifier.size(dockSlotSize)
                                        ) {
                                            Icon(Icons.Default.Lyrics, contentDescription = "Текст песни", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.SPEED -> {
                                        val speedModified = abs(state.playbackSpeed - 1.0f) >= 0.03f
                                        val speedText = if (abs(state.playbackSpeed - state.playbackSpeed.roundToInt()) < 0.03f) {
                                            "${state.playbackSpeed.roundToInt()}x"
                                        } else {
                                            String.format("%.2gx", state.playbackSpeed)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (speedModified) SpotifyGreen.copy(alpha = 0.2f) else Color.Transparent)
                                                .clickable { showSpeedSheet = true }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = speedText,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = (12f * btnScale.coerceAtMost(1.2f)).sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = if (speedModified) SpotifyGreen else SpotifyTextSecondary
                                            )
                                        }
                                    }
                                    PlayerDockAction.EQUALIZER -> {
                                        IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(
                                                imageVector = Icons.Default.Equalizer,
                                                contentDescription = "Эквалайзер и DSP",
                                                tint = if (state.dspMode != "Обычный") SpotifyGreen else SpotifyTextPrimary,
                                                modifier = Modifier.size(dockIconSize)
                                            )
                                        }
                                    }
                                    PlayerDockAction.OUTPUT -> {
                                        IconButton(onClick = onOpenAudioOutput, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(
                                                imageVector = outputIcon,
                                                contentDescription = "Вывод звука",
                                                tint = SpotifyGreen,
                                                modifier = Modifier.size(dockIconSize)
                                            )
                                        }
                                    }
                                    PlayerDockAction.AMBIENT -> {
                                        IconButton(onClick = onOpenAmbientMixer, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(
                                                imageVector = Icons.Default.WaterDrop,
                                                contentDescription = "Фоновые звуки",
                                                tint = if (isAmbientActive) SpotifyGreen else SpotifyTextSecondary,
                                                modifier = Modifier.size(dockIconSize)
                                            )
                                        }
                                    }
                                    PlayerDockAction.SLEEP -> {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable(onClick = onOpenSleepTimer)
                                                .padding(horizontal = 6.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.NightsStay,
                                                contentDescription = "Таймер сна",
                                                tint = if (sleepTimerState.isActive) SpotifyGreen else SpotifyTextSecondary,
                                                modifier = Modifier.size(dockIconSize)
                                            )
                                            if (sleepTimerState.isActive) {
                                                Spacer(Modifier.width(3.dp))
                                                val label = if (sleepTimerState.stopAtEndOfTrack) "Конец"
                                                else formatDuration(sleepTimerState.remainingSeconds * 1000L)
                                                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), color = SpotifyGreen)
                                            }
                                        }
                                    }
                                    PlayerDockAction.CAR_MODE -> {
                                        IconButton(onClick = onOpenCarMode, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(Icons.Default.DirectionsCar, contentDescription = "Режим за рулём", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.TRIMMER -> {
                                        IconButton(onClick = { onOpenTrimmer(track) }, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(Icons.Default.ContentCut, contentDescription = "Вырезать рингтон", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.RADIO -> {
                                        IconButton(onClick = { onStartTrackRadio(track) }, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(Icons.Default.Radio, contentDescription = "Радио по треку", tint = SpotifyGreen, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.ARTIST -> {
                                        IconButton(
                                            onClick = {
                                                val combined = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                                                    .joinToString(", ")
                                                    .ifBlank { track.artist }
                                                onOpenArtist(combined)
                                            },
                                            modifier = Modifier.size(dockSlotSize)
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = "Артист", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.QUEUE -> {
                                        IconButton(onClick = { showQueue = true }, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Очередь", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.DOWNLOAD -> {
                                        IconButton(
                                            onClick = { if (!isCurrentTrackDownloaded) onDownloadCurrentTrack(track) },
                                            modifier = Modifier.size(dockSlotSize)
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentTrackDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                                contentDescription = "Скачать",
                                                tint = if (isCurrentTrackDownloaded) SpotifyGreen else SpotifyTextPrimary,
                                                modifier = Modifier.size(dockIconSize)
                                            )
                                        }
                                    }
                                    PlayerDockAction.SHARE -> {
                                        IconButton(
                                            onClick = {
                                                val send = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, "Слушаю сейчас: ${track.artist} — ${track.title}")
                                                }
                                                context.startActivity(Intent.createChooser(send, "Поделиться треком"))
                                            },
                                            modifier = Modifier.size(dockSlotSize)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "Поделиться", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                    PlayerDockAction.MORE -> {
                                        IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(dockSlotSize)) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "Ещё", tint = SpotifyTextPrimary, modifier = Modifier.size(dockIconSize))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                @Composable
                fun HudPill(
                    label: String,
                    icon: ImageVector? = null,
                    active: Boolean = false,
                    onClick: () -> Unit
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (active) SpotifyGreen.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                            .clickable(onClick = onClick)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (icon != null) {
                            Icon(icon, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = label,
                            color = if (active) SpotifyGreen else SpotifyTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                @Composable
                fun CustomHudPlayer(modifier: Modifier = Modifier) {
                    val hudLayouts = prefs.hudLayouts
                    val outputIcon = rememberActiveAudioOutputIcon()

                    BoxWithConstraints(modifier = modifier) {
                        val density = LocalDensity.current
                        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val unit = (maxWidth - 24.dp).coerceIn(220.dp, 400.dp)

                        fun elemSize(id: String): Pair<Dp, Dp> = when (id) {
                            HudElements.ARTWORK -> {
                                val s = unit * 0.38f
                                s to s
                            }
                            HudElements.VISUALIZER_RING -> {
                                val s = unit * 0.54f
                                s to s
                            }
                            HudElements.TITLE_ARTIST -> unit to 56.dp
                            HudElements.SEEKBAR -> unit to 52.dp
                            HudElements.PLAY_PAUSE -> 64.dp to 64.dp
                            HudElements.LYRICS_PILL, HudElements.SPEED_BTN -> 108.dp to 40.dp
                            else -> 46.dp to 46.dp
                        }

                        HudElements.allIds.forEach { id ->
                            val l = hudLayouts[id] ?: HudElements.defaultLayouts.getValue(id)
                            if (l.visible) {
                                val (w, h) = elemSize(id)
                                val wPx = with(density) { w.toPx() }
                                val hPx = with(density) { h.toPx() }
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                (l.xFraction * maxW - wPx / 2f).roundToInt(),
                                                (l.yFraction * maxH - hPx / 2f).roundToInt()
                                            )
                                        }
                                        .size(w, h)
                                        .graphicsLayer {
                                            scaleX = l.scale
                                            scaleY = l.scale
                                            alpha = l.alpha
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (id) {
                                        HudElements.ARTWORK -> ArtworkImage(
                                            artworkUri = track.artworkUri,
                                            contentDescription = track.title,
                                            size = w,
                                            cornerRadius = 18.dp,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .shadow(18.dp, RoundedCornerShape(18.dp))
                                        )
                                        HudElements.VISUALIZER_RING -> Canvas(modifier = Modifier.fillMaxSize()) {
                                            val cx = size.width / 2f
                                            val cy = size.height / 2f
                                            val r = size.minDimension * 0.40f
                                            drawCircle(
                                                color = SpotifyGreen.copy(alpha = 0.18f),
                                                radius = r,
                                                center = Offset(cx, cy),
                                                style = Stroke(width = 4.dp.toPx())
                                            )
                                            val bars = if (visualizerBars.isNotEmpty()) visualizerBars else activeWaveform.toFloatArray()
                                            val count = 36
                                            for (i in 0 until count) {
                                                val amp = if (bars.isNotEmpty()) {
                                                    bars[i % bars.size].coerceIn(0.08f, 1f)
                                                } else 0.15f
                                                val angle = (2.0 * PI * i) / count
                                                val outer = r + size.minDimension * 0.14f * amp * (if (state.isPlaying) 1f else 0.55f)
                                                drawLine(
                                                    color = SpotifyGreen.copy(alpha = 0.45f + amp * 0.5f),
                                                    start = Offset(cx + cos(angle).toFloat() * r, cy + sin(angle).toFloat() * r),
                                                    end = Offset(cx + cos(angle).toFloat() * outer, cy + sin(angle).toFloat() * outer),
                                                    strokeWidth = 2.5.dp.toPx(),
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                            drawCircle(
                                                color = SpotifyGreen.copy(alpha = 0.85f),
                                                radius = r * 0.92f,
                                                center = Offset(cx, cy),
                                                style = Stroke(width = 2.dp.toPx())
                                            )
                                        }
                                        HudElements.TITLE_ARTIST -> Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                color = SpotifyTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = track.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SpotifyTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        HudElements.SEEKBAR -> VibePlayerSeekbar(
                                            trackUri = track.uri,
                                            style = prefs.seekbarStyle,
                                            waveform = activeWaveform,
                                            positionMs = state.positionMs,
                                            durationMs = state.durationMs,
                                            loopPointAMs = state.loopPointAMs,
                                            loopPointBMs = state.loopPointBMs,
                                            hapticsEnabled = prefs.hapticsEnabled,
                                            onSeekTo = onSeekTo,
                                            onClearLoop = onClearLoop
                                        )
                                        HudElements.FAVORITE_BTN -> IconButton(
                                            onClick = {
                                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onToggleFavorite()
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Любимое",
                                                tint = if (isFavorite) SpotifyGreen else SpotifyTextPrimary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        HudElements.OUTPUT_BTN -> IconButton(
                                            onClick = onOpenAudioOutput,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(outputIcon, contentDescription = "Вывод звука", tint = SpotifyGreen, modifier = Modifier.size(23.dp))
                                        }
                                        HudElements.SHUFFLE_BTN -> IconButton(
                                            onClick = onToggleShuffle,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Перемешать",
                                                tint = if (state.shuffleEnabled) SpotifyGreen else SpotifyTextSecondary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        HudElements.PREV_BTN -> IconButton(onClick = onPrevious, modifier = Modifier.fillMaxSize()) {
                                            Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = SpotifyTextPrimary, modifier = Modifier.size(28.dp))
                                        }
                                        HudElements.PLAY_PAUSE -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .shadow(14.dp, CircleShape)
                                                .clip(CircleShape)
                                                .background(SpotifyGreen)
                                                .clickable {
                                                    if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onPlayPause()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = "Play/Pause",
                                                tint = Color.Black,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                        HudElements.NEXT_BTN -> IconButton(onClick = onNext, modifier = Modifier.fillMaxSize()) {
                                            Icon(Icons.Default.SkipNext, contentDescription = "Вперёд", tint = SpotifyTextPrimary, modifier = Modifier.size(28.dp))
                                        }
                                        HudElements.REPEAT_BTN -> IconButton(onClick = onCycleRepeat, modifier = Modifier.fillMaxSize()) {
                                            val repeatActive = state.repeatMode != Player.REPEAT_MODE_OFF
                                            val icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                                            Icon(icon, contentDescription = "Повтор", tint = if (repeatActive) SpotifyGreen else SpotifyTextSecondary, modifier = Modifier.size(22.dp))
                                        }
                                        HudElements.LYRICS_PILL -> HudPill(
                                            label = "Текст",
                                            icon = Icons.Default.Lyrics,
                                            onClick = {
                                                onLoadLyrics(track)
                                                showLyrics = true
                                            }
                                        )
                                        HudElements.EQ_BTN -> IconButton(onClick = onOpenEqualizer, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Default.Equalizer,
                                                contentDescription = "Эквалайзер",
                                                tint = if (state.dspMode != "Обычный") SpotifyGreen else SpotifyTextPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        HudElements.SPEED_BTN -> {
                                            val speedModified = abs(state.playbackSpeed - 1f) >= 0.03f
                                            val speedText = if (abs(state.playbackSpeed - state.playbackSpeed.roundToInt()) < 0.03f) {
                                                "${state.playbackSpeed.roundToInt()}.0x"
                                            } else {
                                                String.format("%.2gx", state.playbackSpeed)
                                            }
                                            HudPill(
                                                label = speedText,
                                                active = speedModified,
                                                onClick = { showSpeedSheet = true }
                                            )
                                        }
                                        HudElements.TIMER_BTN -> IconButton(onClick = onOpenSleepTimer, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Default.NightsStay,
                                                contentDescription = "Таймер сна",
                                                tint = if (sleepTimerState.isActive) SpotifyGreen else SpotifyTextSecondary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        HudElements.SHARE_BTN -> IconButton(
                                            onClick = {
                                                val send = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, "Слушаю сейчас: ${track.artist} — ${track.title}")
                                                }
                                                context.startActivity(Intent.createChooser(send, "Поделиться треком"))
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "Поделиться", tint = SpotifyTextPrimary, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Свернуть",
                                    tint = SpotifyTextPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            IconButton(onClick = { showQueue = true }, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Очередь",
                                    tint = SpotifyTextPrimary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    if (prefs.playerLayout == PlayerLayoutStyle.CUSTOM_HUD) {
                        CustomHudPlayer(modifier = Modifier.fillMaxSize())
                    } else if (isLandscape) {
                        // Flagship 2-Column Landscape Split Layout (100% visible without scrolling!)
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StageContent(
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxHeight()
                            )

                            Column(
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Свернуть", tint = SpotifyTextPrimary, modifier = Modifier.size(28.dp))
                                    }
                                    ModeSwitcherPill()
                                    IconButton(onClick = { showQueue = true }, modifier = Modifier.size(38.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Очередь", tint = SpotifyTextPrimary)
                                    }
                                }

                                BottomPlayerControls(compact = true)
                            }
                        }
                    } else {
                        // Flagship Responsive Portrait Layout (flex-weighted stage prevents any collision or clipping!)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 22.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Top Swipe Handle Pill + Header
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(swipeDownDismissModifier),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp, bottom = 4.dp)
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.24f))
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = onDismiss) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Свернуть",
                                            tint = SpotifyTextPrimary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (state.dspMode != "Обычный") "DSP: ${state.dspMode}" else "СЕЙЧАС ИГРАЕТ",
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                            color = if (state.dspMode != "Обычный") SpotifyGreen else SpotifyTextSecondary
                                        )
                                        val badgeLabel = audioTechBadge ?: track.album.takeIf { it.isNotBlank() }
                                        if (!badgeLabel.isNullOrBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(12.dp))
                                                    .clickable(onClick = onOpenTrackInfo)
                                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                                    color = SpotifyTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { showQueue = true }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                            contentDescription = "Очередь",
                                            tint = SpotifyTextPrimary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            ModeSwitcherPill()

                            StageContent(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp)
                            )

                            BottomPlayerControls(compact = false)
                        }
                    }
                }
            }
        }
    }

    if (showMoreMenu) {
        ModalBottomSheet(
            onDismissRequest = { showMoreMenu = false },
            containerColor = Color(0xFF171821)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Действия с треком", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                Spacer(Modifier.height(2.dp))
                NowPlayingActionItem(
                    icon = Icons.Default.Info,
                    label = "О файле и качестве аудио",
                    tint = SpotifyGreen,
                    onClick = { showMoreMenu = false; onOpenTrackInfo() }
                )
                if (track.id > 0) {
                    NowPlayingActionItem(
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        label = "Добавить в плейлист",
                        tint = SpotifyTextPrimary,
                        onClick = { showMoreMenu = false; onAddToPlaylist(track) }
                    )
                } else if (!isCurrentTrackDownloaded && !isDownloadingCurrentTrack) {
                    NowPlayingActionItem(
                        icon = Icons.Default.Download,
                        label = "Скачать для офлайна",
                        tint = SpotifyGreen,
                        onClick = { showMoreMenu = false; onDownloadCurrentTrack(track) }
                    )
                }
                NowPlayingActionItem(
                    icon = Icons.Default.Loop,
                    label = when {
                        state.loopPointAMs == null -> "A–B петля: поставить A"
                        state.loopPointBMs == null -> "A–B петля: поставить B"
                        else -> "A–B петля: сбросить"
                    },
                    tint = if (state.loopPointAMs != null) SpotifyGreen else SpotifyTextPrimary,
                    onClick = { showMoreMenu = false; onToggleLoopA() }
                )
                NowPlayingActionItem(
                    icon = Icons.Default.Equalizer,
                    label = "Скорость (${String.format("%.2gx", state.playbackSpeed)})",
                    tint = SpotifyTextPrimary,
                    onClick = { showMoreMenu = false; showSpeedSheet = true }
                )
                NowPlayingActionItem(
                    icon = Icons.Default.Radio,
                    label = "Запустить радио по треку",
                    tint = SpotifyGreen,
                    onClick = { showMoreMenu = false; onStartTrackRadio(track) }
                )
                NowPlayingActionItem(
                    icon = Icons.Default.Person,
                    label = "Открыть страницу артиста",
                    tint = SpotifyTextPrimary,
                    onClick = {
                        showMoreMenu = false
                        val combined = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                            .joinToString(", ")
                            .ifBlank { track.artist }
                        onOpenArtist(combined)
                    }
                )
                val primaryArt = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                    .firstOrNull()
                    ?.takeIf { it.isNotBlank() && !TrackMetadataCleaner.isUnknownArtist(it) }
                if (primaryArt != null) {
                    NowPlayingActionItem(
                        icon = Icons.Default.Block,
                        label = "Не рекомендовать «$primaryArt»",
                        tint = Color(0xFFFFB74D),
                        onClick = { showMoreMenu = false; onBlockArtist(primaryArt) }
                    )
                }
                NowPlayingActionItem(
                    icon = rememberActiveAudioOutputIcon(),
                    label = "Вывод звука (наушники / динамик)",
                    tint = SpotifyGreen,
                    onClick = { showMoreMenu = false; onOpenAudioOutput() }
                )
                NowPlayingActionItem(
                    icon = Icons.AutoMirrored.Filled.Send,
                    label = "Отправить другу в чат",
                    tint = SpotifyGreen,
                    onClick = { showMoreMenu = false; onShareToFriend(track) }
                )
                NowPlayingActionItem(
                    icon = Icons.Default.DirectionsCar,
                    label = "Авто-режим (крупные кнопки)",
                    tint = SpotifyTextPrimary,
                    onClick = { showMoreMenu = false; onOpenCarMode() }
                )
                if (track.id > 0) {
                    NowPlayingActionItem(
                        icon = Icons.AutoMirrored.Filled.Label,
                        label = "Теги настроения",
                        tint = SpotifyTextPrimary,
                        onClick = { showMoreMenu = false; onOpenMoodTags(track) }
                    )
                    NowPlayingActionItem(
                        icon = Icons.Default.ContentCut,
                        label = "Вырезать рингтон",
                        tint = SpotifyTextPrimary,
                        onClick = { showMoreMenu = false; onOpenTrimmer(track) }
                    )
                    NowPlayingActionItem(
                        icon = Icons.Default.DeleteOutline,
                        label = "Удалить трек",
                        tint = Color(0xFFFF7070),
                        onClick = { showMoreMenu = false; onDeleteCurrentTrack(track) }
                    )
                }
            }
        }
    }

    // Speed Picker Bottom Sheet with glowing indicator dots
    if (showSpeedSheet) {
        val speedSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val presets = listOf(
            0.5f to "Очень медленно",
            0.75f to "Медленно",
            0.85f to "Slowed вайб",
            1.0f to "Обычная",
            1.15f to "Чуть быстрее",
            1.25f to "Быстро",
            1.5f to "Очень быстро",
            1.75f to "Ускоренная",
            2.0f to "Максимум"
        )
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            sheetState = speedSheetState,
            containerColor = Color(0xFF171821)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Скорость", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(SpotifyGreen.copy(alpha = 0.22f))
                                .border(1.dp, SpotifyGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = String.format("%.2gx", state.playbackSpeed),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = SpotifyGreen
                            )
                        }
                    }
                    TextButton(onClick = {
                        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetSpeed(1.0f)
                    }) {
                        Text("Сброс", color = SpotifyGreen)
                    }
                }

                Slider(
                    value = state.playbackSpeed.coerceIn(0.5f, 2.0f),
                    onValueChange = { raw ->
                        val snapped = (kotlin.math.round(raw * 20f) / 20f).coerceIn(0.5f, 2.0f)
                        onSetSpeed(snapped)
                    },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = SpotifyGreen,
                        activeTrackColor = SpotifyGreen
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                presets.forEach { (spd, desc) ->
                    val isSelected = abs(state.playbackSpeed - spd) < 0.03f
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) SpotifyGreen.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
                            .border(
                                1.dp,
                                if (isSelected) SpotifyGreen.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetSpeed(spd)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = String.format("%.2gx", spd),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) SpotifyGreen else SpotifyTextPrimary
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) SpotifyTextPrimary else SpotifyTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) SpotifyGreen.copy(alpha = 0.28f) else Color.Transparent)
                                .border(
                                    width = if (isSelected) 0.dp else 1.5.dp,
                                    color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(SpotifyGreen)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Lyrics Bottom Sheet (with sync timing offset, edit lyrics, and Share Quote Card!)
    if (showLyrics) {
        val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var quoteSelectMode by remember { mutableStateOf(false) }
        val selectedQuoteLines = remember { mutableStateListOf<Int>() }
        var showEditLyrics by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showLyrics = false },
            sheetState = lyricsSheetState,
            containerColor = Color(0xFF1E1E1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { showEditLyrics = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Редактировать", tint = SpotifyTextSecondary)
                        }
                        IconButton(onClick = {
                            quoteSelectMode = !quoteSelectMode
                            selectedQuoteLines.clear()
                        }) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Цитата",
                                tint = if (quoteSelectMode) SpotifyGreen else SpotifyTextSecondary
                            )
                        }
                        FilterChip(
                            selected = showTranslation,
                            onClick = onToggleLyricsTranslation,
                            leadingIcon = {
                                if (isTranslatingLyrics) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = SpotifyGreen)
                                } else {
                                    Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            },
                            label = { Text("Перевод") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black,
                                selectedLeadingIconColor = Color.Black
                            )
                        )
                    }
                }

                val rawLyrics = lyricsText ?: "Текст песни не найден."
                val syncedLines = remember(rawLyrics) { LyricsClient.parseSyncedLines(rawLyrics) }

                // LRC timing fine-adjustment
                if (syncedLines.isNotEmpty() && !quoteSelectMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Синхр.: ${if (track.lyricsOffsetMs >= 0) "+" else ""}${String.format("%.1f", track.lyricsOffsetMs / 1000.0)}с",
                            style = MaterialTheme.typography.labelMedium,
                            color = SpotifyTextSecondary
                        )
                        listOf(-500L to "-0.5с", -100L to "-0.1с", 100L to "+0.1с", 500L to "+0.5с").forEach { (delta, lbl) ->
                            OutlinedButton(
                                onClick = { onAdjustLyricsOffset(track, track.lyricsOffsetMs + delta) },
                                modifier = Modifier.height(30.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
                            }
                        }
                    }
                }

                if (quoteSelectMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Выберите до 4 строк (${selectedQuoteLines.size}/4)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpotifyGreen
                        )
                        Button(
                            enabled = selectedQuoteLines.isNotEmpty(),
                            onClick = {
                                val linesPool = if (syncedLines.isNotEmpty()) syncedLines.map { it.text }
                                else rawLyrics.lines().filter { it.isNotBlank() }
                                val chosen = selectedQuoteLines.sorted().mapNotNull { linesPool.getOrNull(it) }
                                scope.launch {
                                    LyricsCardGenerator.shareLyricsCard(
                                        context = context,
                                        title = track.title,
                                        artist = track.artist,
                                        artworkUri = track.artworkUri,
                                        lines = chosen,
                                        accentColor = SpotifyGreen.toArgb(),
                                        bgColor = dominantColor.toArgb()
                                    )
                                }
                                quoteSelectMode = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                        ) {
                            Text("Карточка", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (isLoadingLyrics) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = SpotifyGreen)
                    }
                } else if (syncedLines.isNotEmpty()) {
                    var liveModalPosMs by remember(track.uri) { mutableLongStateOf(state.positionMs) }
                    LaunchedEffect(state.isPlaying, state.positionMs, state.positionUpdatedElapsedMs, state.playbackSpeed) {
                        liveModalPosMs = state.positionMs
                        if (state.isPlaying && state.positionUpdatedElapsedMs > 0L) {
                            while (true) {
                                withFrameMillis {
                                    val elapsed = (SystemClock.elapsedRealtime() - state.positionUpdatedElapsedMs).coerceAtLeast(0L)
                                    liveModalPosMs = state.positionMs + (elapsed * state.playbackSpeed).toLong()
                                }
                            }
                        }
                    }
                    val effectivePos = (liveModalPosMs + 140L + track.lyricsOffsetMs).coerceAtLeast(0L)
                    val activeIndex = syncedLines.indexOfLast { it.timeMs <= effectivePos }.coerceAtLeast(0)
                    val listState = rememberLazyListState()
                    LaunchedEffect(activeIndex, quoteSelectMode) {
                        if (!quoteSelectMode && activeIndex >= 0) {
                            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().height(420.dp)
                    ) {
                        itemsIndexed(syncedLines) { idx, line ->
                            val isActive = idx == activeIndex
                            val isPicked = selectedQuoteLines.contains(idx)
                            val nextTime = syncedLines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4000L)
                            val rawGap = (nextTime - line.timeMs).coerceAtLeast(700L)
                            val speechEst = (line.text.length * 64L).coerceIn(1300L, 4800L)
                            val lineDur = minOf(rawGap, speechEst).coerceAtLeast(650L)
                            val progress = if (isActive) {
                                ((effectivePos - line.timeMs).toFloat() / lineDur.toFloat()).coerceIn(0f, 1f)
                            } else if (idx < activeIndex) 1f else 0f

                            val scale by animateFloatAsState(
                                targetValue = if (isActive && !quoteSelectMode) 1.07f else 0.97f,
                                animationSpec = tween(250),
                                label = "lyricScale"
                            )
                            val baseColor by animateColorAsState(
                                targetValue = if (isActive) Color.White else SpotifyTextSecondary.copy(alpha = 0.55f),
                                animationSpec = tween(250),
                                label = "lyricColor"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isPicked) SpotifyGreen.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable {
                                        if (quoteSelectMode) {
                                            if (isPicked) selectedQuoteLines.remove(idx)
                                            else if (selectedQuoteLines.size < 4) selectedQuoteLines.add(idx)
                                        } else {
                                            onSeekTo((line.timeMs - track.lyricsOffsetMs).coerceAtLeast(0L))
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (quoteSelectMode) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isPicked) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.padding(end = 10.dp).size(20.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                ) {
                                    if (isActive && !quoteSelectMode) {
                                        val splitPos = (line.text.length * progress).toInt().coerceIn(0, line.text.length)
                                        Text(
                                            text = buildAnnotatedString {
                                                withStyle(SpanStyle(color = SpotifyGreen, fontWeight = FontWeight.ExtraBold)) {
                                                    append(line.text.substring(0, splitPos))
                                                }
                                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Bold)) {
                                                    append(line.text.substring(splitPos))
                                                }
                                            },
                                            fontSize = 20.sp,
                                            lineHeight = 26.sp
                                        )
                                    } else {
                                        Text(
                                            text = line.text,
                                            fontSize = 17.sp,
                                            lineHeight = 23.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = baseColor
                                        )
                                    }
                                    if (showTranslation) {
                                        val trans = translatedLyrics.getOrNull(idx)
                                        if (!trans.isNullOrBlank()) {
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                text = trans,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isActive) SpotifyGreen.copy(alpha = 0.9f) else SpotifyTextSecondary.copy(alpha = 0.65f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val plainLines = remember(rawLyrics) { rawLyrics.lines().filter { it.isNotBlank() } }
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                        itemsIndexed(plainLines) { idx, line ->
                            val isPicked = selectedQuoteLines.contains(idx)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isPicked) SpotifyGreen.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable(enabled = quoteSelectMode) {
                                        if (isPicked) selectedQuoteLines.remove(idx)
                                        else if (selectedQuoteLines.size < 4) selectedQuoteLines.add(idx)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (quoteSelectMode) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isPicked) SpotifyGreen else SpotifyTextSecondary.copy(alpha = 0.35f),
                                        modifier = Modifier.padding(end = 10.dp).size(20.dp)
                                    )
                                }
                                Column {
                                    Text(text = line, style = MaterialTheme.typography.titleMedium, color = SpotifyTextPrimary)
                                    if (showTranslation) {
                                        val trans = translatedLyrics.getOrNull(idx)
                                        if (!trans.isNullOrBlank()) {
                                            Text(text = trans, style = MaterialTheme.typography.bodyMedium, color = SpotifyGreen.copy(alpha = 0.9f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showEditLyrics) {
            var editedText by remember(lyricsText) { mutableStateOf(lyricsText.orEmpty()) }
            AlertDialog(
                onDismissRequest = { showEditLyrics = false },
                containerColor = SpotifyElevated,
                title = { Text("Редактировать текст", color = SpotifyTextPrimary) },
                text = {
                    OutlinedTextField(
                        value = editedText,
                        onValueChange = { editedText = it },
                        label = { Text("Текст или LRC ([00:12.00] Строка)") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onSaveCustomLyrics(track, editedText)
                        showEditLyrics = false
                    }) { Text("Сохранить", color = SpotifyGreen) }
                },
                dismissButton = {
                    TextButton(onClick = { showEditLyrics = false }) { Text("Отмена", color = SpotifyTextSecondary) }
                }
            )
        }
    }

    // Queue & Multi-Queues Bottom Sheet
    if (showQueue) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var showSaveQueueDialog by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = sheetState,
            containerColor = Color(0xFF1E1E1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Очередь (${state.queue.size})", style = MaterialTheme.typography.titleLarge)
                    Row {
                        IconButton(onClick = { showSaveQueueDialog = true }) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Сохранить очередь", tint = SpotifyGreen)
                        }
                        IconButton(onClick = { onClearQueue() }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить", tint = Color(0xFFFF7070))
                        }
                    }
                }

                // Multi-Queues Bar
                if (savedQueues.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        savedQueues.forEach { sq ->
                            FilterChip(
                                selected = false,
                                onClick = { onLoadSavedQueue(sq) },
                                label = { Text(sq.name) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Удалить",
                                        modifier = Modifier.size(15.dp).clickable { onDeleteSavedQueue(sq) }
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(containerColor = SpotifyCard, labelColor = SpotifyTextPrimary)
                            )
                        }
                    }
                }

                LazyColumn(modifier = Modifier.height(380.dp)) {
                    itemsIndexed(state.queue) { index, qTrack ->
                        val active = index == state.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSkipToQueueIndex(index) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(artworkUri = qTrack.artworkUri, contentDescription = qTrack.title, size = 44.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qTrack.title,
                                    color = if (active) SpotifyGreen else SpotifyTextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = qTrack.artist,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveQueueItem(index, index - 1) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Вверх", tint = SpotifyTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < state.queue.lastIndex) {
                                IconButton(onClick = { onMoveQueueItem(index, index + 1) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Вниз", tint = SpotifyTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (!active) {
                                IconButton(onClick = { onRemoveFromQueue(index) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Убрать", tint = SpotifyTextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSaveQueueDialog) {
            var qName by remember { mutableStateOf("Очередь ${savedQueues.size + 1}") }
            AlertDialog(
                onDismissRequest = { showSaveQueueDialog = false },
                containerColor = SpotifyElevated,
                title = { Text("Сохранить очередь", color = SpotifyTextPrimary) },
                text = {
                    OutlinedTextField(
                        value = qName,
                        onValueChange = { qName = it },
                        label = { Text("Название (напр. Дорога / Зал)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (qName.isNotBlank()) {
                            onSaveCurrentQueue(qName.trim())
                            showSaveQueueDialog = false
                        }
                    }) { Text("Сохранить", color = SpotifyGreen) }
                },
                dismissButton = {
                    TextButton(onClick = { showSaveQueueDialog = false }) { Text("Отмена", color = SpotifyTextSecondary) }
                }
            )
        }
    }
}

@Composable
private fun VibePlayerSeekbar(
    trackUri: String,
    style: SeekbarStyle,
    waveform: List<Float>,
    positionMs: Long,
    durationMs: Long,
    loopPointAMs: Long?,
    loopPointBMs: Long?,
    hapticsEnabled: Boolean,
    onSeekTo: (Long) -> Unit,
    onClearLoop: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var isDragging by remember(trackUri) { mutableStateOf(false) }
    var dragFraction by remember(trackUri) { mutableFloatStateOf(0f) }
    var seekHoldTargetMs by remember(trackUri) { mutableLongStateOf(-1L) }
    var seekHoldUntilElapsed by remember(trackUri) { mutableLongStateOf(0L) }

    val totalMs = durationMs.coerceAtLeast(1L)
    val latestTotalMs by rememberUpdatedState(totalMs)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    val nowElapsed = SystemClock.elapsedRealtime()
    val effectivePosMs = when {
        isDragging -> (dragFraction * totalMs).toLong()
        seekHoldTargetMs >= 0L && nowElapsed < seekHoldUntilElapsed && abs(positionMs - seekHoldTargetMs) > 1200L -> seekHoldTargetMs
        else -> {
            if (seekHoldTargetMs >= 0L) seekHoldTargetMs = -1L
            positionMs
        }
    }
    val currentFraction = if (isDragging) {
        dragFraction
    } else {
        (effectivePosMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    fun commitSeek(frac: Float) {
        val clampedFrac = frac.coerceIn(0f, 1f)
        val target = (clampedFrac * latestTotalMs).toLong()
        seekHoldTargetMs = target
        seekHoldUntilElapsed = SystemClock.elapsedRealtime() + 850L
        latestOnSeekTo(target)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isDragging || loopPointAMs != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDragging) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SpotifyGreen)
                            .padding(horizontal = 9.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${formatDuration((dragFraction * totalMs).toLong())} / ${formatDuration(durationMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
                            color = Color.Black
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (loopPointAMs != null) {
                    val aStr = formatDuration(loopPointAMs)
                    val bStr = loopPointBMs?.let { formatDuration(it) } ?: "..."
                    Text(
                        text = "A–B: $aStr – $bStr ✕",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = SpotifyGreen,
                        modifier = Modifier.clickable { onClearLoop() }
                    )
                }
            }
        }

        val barHeight = when (style) {
            SeekbarStyle.WAVEFORM -> 38.dp
            SeekbarStyle.SLIDER -> 26.dp
            SeekbarStyle.NEON -> 28.dp
        }
        val activeThumbScale by animateFloatAsState(
            targetValue = if (isDragging) 1.35f else 1.0f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
            label = "thumbScale"
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .pointerInput(trackUri, "tap") {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        commitSeek(frac)
                    }
                }
                .pointerInput(trackUri, "drag") {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaFrac = dragAmount / size.width.coerceAtLeast(1).toFloat()
                            dragFraction = (dragFraction + deltaFrac).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val finalFrac = dragFraction
                            commitSeek(finalFrac)
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
        ) {
            val loopAFrac = loopPointAMs?.let { (it.toFloat() / totalMs).coerceIn(0f, 1f) }
            val loopBFrac = loopPointBMs?.let { (it.toFloat() / totalMs).coerceIn(0f, 1f) }
            val px = (currentFraction * size.width).coerceIn(0f, size.width)

            when (style) {
                SeekbarStyle.WAVEFORM -> {
                    val count = waveform.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.60f).coerceAtLeast(2.dp.toPx())
                    waveform.forEachIndexed { idx, amp ->
                        val frac = idx.toFloat() / count.toFloat()
                        val h = (size.height * amp.coerceIn(0.14f, 1f)).coerceAtLeast(4.dp.toPx())
                        val x = idx * slotW + (slotW - barW) / 2f
                        val y = (size.height - h) / 2f
                        val inLoop = loopAFrac != null && loopBFrac != null && frac in loopAFrac..loopBFrac
                        val color = when {
                            frac <= currentFraction -> SpotifyGreen
                            inLoop -> SpotifyGreen.copy(alpha = 0.55f)
                            else -> Color.White.copy(alpha = 0.24f)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, y),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                    drawLine(
                        color = Color.White,
                        start = Offset(px, 1.dp.toPx()),
                        end = Offset(px, size.height - 1.dp.toPx()),
                        strokeWidth = (if (isDragging) 3.5.dp else 2.5.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                }
                SeekbarStyle.SLIDER -> {
                    val trackH = (if (isDragging) 7.dp else 4.5.dp).toPx()
                    val cy = size.height / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    if (loopAFrac != null && loopBFrac != null && loopBFrac > loopAFrac) {
                        drawRoundRect(
                            color = SpotifyGreen.copy(alpha = 0.45f),
                            topLeft = Offset(loopAFrac * size.width, cy - trackH / 2f),
                            size = Size((loopBFrac - loopAFrac) * size.width, trackH),
                            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                        )
                    }
                    drawRoundRect(
                        color = if (isDragging) SpotifyGreen else Color.White,
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(px, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 6.5.dp.toPx() * activeThumbScale,
                        center = Offset(px, cy)
                    )
                }
                SeekbarStyle.NEON -> {
                    val trackH = (if (isDragging) 8.dp else 5.5.dp).toPx()
                    val cy = size.height / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    drawRoundRect(
                        color = SpotifyGreen.copy(alpha = 0.30f),
                        topLeft = Offset(0f, cy - trackH),
                        size = Size(px, trackH * 2f),
                        cornerRadius = CornerRadius(trackH, trackH)
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(SpotifyGreen.copy(alpha = 0.78f), SpotifyGreen, Color.White)
                        ),
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(px, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    drawCircle(
                        color = SpotifyGreen.copy(alpha = 0.36f),
                        radius = 11.dp.toPx() * activeThumbScale,
                        center = Offset(px, cy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 5.5.dp.toPx() * activeThumbScale,
                        center = Offset(px, cy)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(effectivePosMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = if (isDragging) SpotifyGreen else SpotifyTextSecondary
            )
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                color = SpotifyTextSecondary
            )
        }
    }
}

@Composable
private fun NowPlayingActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    VibeGlassCard(onClick = onClick, cornerRadius = 14.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (tint == Color(0xFFFF7070)) tint else SpotifyTextPrimary
            )
        }
    }
}
