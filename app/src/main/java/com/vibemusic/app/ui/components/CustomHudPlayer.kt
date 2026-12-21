package com.vibemusic.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.HudElements
import com.vibemusic.app.data.prefs.SeekbarStyle
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.data.remote.LyricsClient
import com.vibemusic.app.player.PlaybackUiState
import com.vibemusic.app.player.SleepTimerState
import com.vibemusic.app.ui.theme.SpotifyBlack
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Stable callback holder used by the top-level CUSTOM_HUD composable so that fast playback
 * state updates do not invalidate/recompose all 27 HUD widgets.
 */
class CustomHudActions {
    var onDismiss: () -> Unit = {}
    var onOpenQueue: () -> Unit = {}
    var onPlayPause: () -> Unit = {}
    var onNext: () -> Unit = {}
    var onPrevious: () -> Unit = {}
    var onSeekTo: (Long) -> Unit = {}
    var onToggleShuffle: () -> Unit = {}
    var onCycleRepeat: () -> Unit = {}
    var onToggleFavorite: () -> Unit = {}
    var onOpenEqualizer: () -> Unit = {}
    var onOpenSleepTimer: () -> Unit = {}
    var onOpenLyrics: () -> Unit = {}
    var onOpenSpeed: () -> Unit = {}
    var onOpenAudioOutput: () -> Unit = {}
    var onOpenShare: () -> Unit = {}
    var onClearLoop: () -> Unit = {}
    var onDownload: () -> Unit = {}
    var onAddToPlaylist: () -> Unit = {}
    var onOpenAmbient: () -> Unit = {}
    var onOpenCarMode: () -> Unit = {}
    var onStartRadio: () -> Unit = {}
    var onOpenTrackInfo: () -> Unit = {}
}

/** Draw-phase-only glowing aura background: never recomposes NowPlayingSheet at 60 fps. */
@Composable
internal fun NowPlayingGlowBackground(
    meshGradient: Boolean,
    topColor: Color,
    midColor: Color,
    glowColor: Color,
    barsState: State<FloatArray>,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "bgMesh")
    val meshShiftState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "meshShift"
    )
    val auraState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auraPhase"
    )
    Canvas(modifier = modifier) {
        val meshShift = meshShiftState.value
        val auraPhase = auraState.value
        val bars = barsState.value
        val bassEnergy = if (bars.isNotEmpty()) bars.take(6).average().toFloat().coerceIn(0.12f, 1f) else 0.18f
        val bgBrush = if (meshGradient) {
            Brush.linearGradient(
                colors = listOf(
                    topColor.copy(alpha = 0.9f),
                    midColor.copy(alpha = 0.7f),
                    SpotifyBlack,
                    SpotifyBlack
                ),
                start = Offset(0f, 300f * meshShift),
                end = Offset(900f, 1800f - 300f * meshShift)
            )
        } else {
            Brush.verticalGradient(listOf(topColor.copy(alpha = 0.85f), SpotifyBlack, SpotifyBlack))
        }
        drawRect(brush = bgBrush)

        val originY = size.height * 0.36f
        val c1Center = Offset(
            x = size.width * (0.50f + 0.16f * cos(auraPhase)),
            y = originY + size.height * 0.05f * sin(auraPhase)
        )
        val r1 = size.width * (0.76f + 0.16f * bassEnergy)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    topColor.copy(alpha = 0.72f + 0.16f * bassEnergy),
                    topColor.copy(alpha = 0.28f),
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
                    glowColor.copy(alpha = 0.56f + 0.20f * bassEnergy),
                    glowColor.copy(alpha = 0.18f),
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
                    midColor.copy(alpha = 0.45f),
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

/** Live bars/wave strip for regular player layouts — redraws in draw phase only. */
@Composable
internal fun LiveVisualizerStrip(
    style: VisualizerStyle,
    barsState: State<FloatArray>,
    accentColor: Color = SpotifyGreen,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bars = barsState.value
        if (bars.isEmpty()) return@Canvas
        if (style == VisualizerStyle.BARS) {
            val barW = size.width / (bars.size * 1.45f)
            val gap = barW * 0.45f
            val barBrush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.92f), accentColor, accentColor.copy(alpha = 0.35f))
            )
            bars.forEachIndexed { idx, amp ->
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
            val n = bars.size
            val pts = List(n) { idx ->
                val x = idx.toFloat() / (n - 1).coerceAtLeast(1) * size.width
                val amp = bars[idx].coerceIn(0.05f, 1f)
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
                brush = Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.38f), Color.Transparent))
            )
            drawPath(
                path = strokePath,
                color = accentColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Top-level CUSTOM_HUD player. Stable inputs allow Compose to skip the whole canvas
 * on 75 ms position ticks; only tiny leaf composables/draw phases observe
 * playbackState/visualizerBars.
 */
@Composable
fun CustomHudPlayer(
    modifier: Modifier = Modifier,
    prefs: UserPreferencesState,
    track: TrackEntity,
    isFavorite: Boolean,
    sleepTimerState: State<SleepTimerState>,
    waveform: List<Float>,
    playbackState: State<PlaybackUiState>,
    visualizerBars: State<FloatArray>,
    actions: CustomHudActions,
    lyricsText: String? = null,
    audioTechBadge: String? = null,
    isAmbientActive: Boolean = false,
    isCurrentTrackDownloaded: Boolean = false,
    isDownloadingCurrentTrack: Boolean = false
) {
    val hudLayouts = prefs.hudLayouts
    val density = LocalDensity.current
    val accent = Color(prefs.accentColorHex)
    val visContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        VisualizerStudioStore.ensureLoaded(visContext, prefs.visualizerStyle)
        HudCustomButtonStore.ensureLoaded(visContext)
    }
    val studioVisConfig = VisualizerStudioStore.config.collectAsState()
    val customWidgets = HudCustomButtonStore.widgets.collectAsState()
    val isCurrentlyPlaying = playbackState.value.isPlaying

    BoxWithConstraints(modifier = modifier) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val renderIds = HudElements.allIds + customWidgets.value.map { it.id }

        renderIds.forEach { id ->
            val layout = hudLayouts[id] ?: HudElements.defaultLayouts[id] ?: return@forEach
            if (layout.visible) {
                val base = hudElementBaseSize(id)
                val visualW = base.first * layout.scale
                val visualH = base.second * layout.scale
                val hitW = if (visualW > HUD_MIN_TOUCH_DP) visualW else HUD_MIN_TOUCH_DP
                val hitH = if (visualH > HUD_MIN_TOUCH_DP) visualH else HUD_MIN_TOUCH_DP
                val hitWpx = with(density) { hitW.toPx() }
                val hitHpx = with(density) { hitH.toPx() }

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (layout.xFraction * maxW - hitWpx / 2f).roundToInt(),
                                (layout.yFraction * maxH - hitHpx / 2f).roundToInt()
                            )
                        }
                        .size(hitW, hitH),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(base.first, base.second)
                            .graphicsLayer {
                                scaleX = layout.scale
                                scaleY = layout.scale
                                alpha = layout.alpha
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (id) {
                            HudElements.VISUALIZER_RING -> {
                                val ringCfg = if (studioVisConfig.value.mode == VisualizerStudioMode.OFF) {
                                    VisualizerStudioConfig(mode = VisualizerStudioMode.RING)
                                } else {
                                    studioVisConfig.value.copy(mode = VisualizerStudioMode.RING)
                                }
                                VisualizerStudioCanvas(
                                    config = ringCfg,
                                    barsState = visualizerBars,
                                    accentColor = accent,
                                    isPlaying = isCurrentlyPlaying,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            HudElements.VISUALIZER_BAR -> {
                                val barCfg = if (studioVisConfig.value.mode == VisualizerStudioMode.OFF || studioVisConfig.value.mode == VisualizerStudioMode.RING) {
                                    studioVisConfig.value.copy(mode = VisualizerStudioMode.SOUNDCLOUD_WAVE)
                                } else {
                                    studioVisConfig.value
                                }
                                VisualizerStudioCanvas(
                                    config = barCfg,
                                    barsState = visualizerBars,
                                    accentColor = accent,
                                    isPlaying = isCurrentlyPlaying,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            HudElements.VOLUME_SLIDER -> HudLiveVolumeSlider(
                                accent = accent,
                                vertical = false,
                                interactive = true
                            )
                            HudElements.ARTWORK -> ArtworkImage(
                                artworkUri = track.artworkUri,
                                contentDescription = track.title,
                                size = 128.dp,
                                cornerRadius = 18.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(18.dp, RoundedCornerShape(18.dp))
                            )
                            HudElements.VINYL_DISC -> HudVinylDisc(
                                artworkUri = track.artworkUri,
                                title = track.title,
                                accent = accent,
                                playbackState = playbackState
                            )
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
                            HudElements.SEEKBAR -> HudLiveSeekbar(
                                playbackState = playbackState,
                                trackUri = track.uri,
                                style = prefs.seekbarStyle,
                                waveform = waveform,
                                hapticsEnabled = prefs.hapticsEnabled,
                                actions = actions
                            )
                            HudElements.TIME_PILL -> HudTimePill(playbackState = playbackState)
                            HudElements.QUALITY_BADGE -> HudQualityBadge(
                                badge = audioTechBadge ?: "HI-FI",
                                accent = accent,
                                onClick = { actions.onOpenTrackInfo() }
                            )
                            HudElements.FAVORITE_BTN -> HudFavoriteButton(
                                isFavorite = isFavorite,
                                accent = accent,
                                hapticsEnabled = prefs.hapticsEnabled,
                                onClick = { actions.onToggleFavorite() }
                            )
                            HudElements.OUTPUT_BTN -> HudOutputButton(
                                accent = accent,
                                onClick = { actions.onOpenAudioOutput() }
                            )
                            HudElements.SHUFFLE_BTN -> HudShuffleButton(
                                accent = accent,
                                playbackState = playbackState,
                                onClick = { actions.onToggleShuffle() }
                            )
                            HudElements.PREV_BTN -> IconButton(
                                onClick = { actions.onPrevious() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipPrevious,
                                    contentDescription = "Назад",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            HudElements.PLAY_PAUSE -> HudPlayPauseButton(
                                accent = accent,
                                playbackState = playbackState,
                                onClick = { actions.onPlayPause() }
                            )
                            HudElements.NEXT_BTN -> IconButton(
                                onClick = { actions.onNext() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Вперёд",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            HudElements.REPEAT_BTN -> HudRepeatButton(
                                accent = accent,
                                playbackState = playbackState,
                                onClick = { actions.onCycleRepeat() }
                            )
                            HudElements.LYRICS_PILL -> HudPill(
                                label = "Текст",
                                accent = accent,
                                icon = Icons.Default.Lyrics,
                                onClick = { actions.onOpenLyrics() }
                            )
                            HudElements.LYRICS_CARD -> HudLyricsCard(
                                lyricsText = lyricsText,
                                playbackState = playbackState,
                                accent = accent,
                                onClick = { actions.onOpenLyrics() }
                            )
                            HudElements.EQ_BTN -> HudEqualizerButton(
                                accent = accent,
                                playbackState = playbackState,
                                onClick = { actions.onOpenEqualizer() }
                            )
                            HudElements.SPEED_BTN -> HudSpeedButton(
                                accent = accent,
                                playbackState = playbackState,
                                onClick = { actions.onOpenSpeed() }
                            )
                            HudElements.TIMER_BTN -> HudTimerButton(
                                accent = accent,
                                sleepTimerState = sleepTimerState,
                                onClick = { actions.onOpenSleepTimer() }
                            )
                            HudElements.QUEUE_BTN -> IconButton(
                                onClick = { actions.onOpenQueue() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = "Очередь",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            HudElements.PLAYLIST_BTN -> IconButton(
                                onClick = { actions.onAddToPlaylist() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = "В плейлист",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            HudElements.DOWNLOAD_BTN -> IconButton(
                                onClick = { actions.onDownload() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (isDownloadingCurrentTrack) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = accent
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isCurrentTrackDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                        contentDescription = "Скачать",
                                        tint = if (isCurrentTrackDownloaded) accent else SpotifyTextPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            HudElements.AMBIENT_BTN -> IconButton(
                                onClick = { actions.onOpenAmbient() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Spa,
                                    contentDescription = "Фоновые звуки",
                                    tint = if (isAmbientActive) accent else SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            HudElements.CAR_MODE_BTN -> IconButton(
                                onClick = { actions.onOpenCarMode() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = "За рулём",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            HudElements.RADIO_BTN -> IconButton(
                                onClick = { actions.onStartRadio() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Radio,
                                    contentDescription = "Радио",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            HudElements.SHARE_BTN -> IconButton(
                                onClick = { actions.onOpenShare() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Поделиться",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            else -> {
                                val custom = customWidgets.value.firstOrNull { it.id == id }
                                if (custom != null) {
                                    val wColor = custom.colorHex?.let { Color(it) } ?: accent
                                    val trigger: () -> Unit = {
                                        when (custom.action) {
                                            HudCustomAction.VOLUME_SLIDER -> Unit
                                            HudCustomAction.VOLUME_UP -> adjustMediaVolume(visContext, 1)
                                            HudCustomAction.VOLUME_DOWN -> adjustMediaVolume(visContext, -1)
                                            HudCustomAction.SEEK_FWD_15 -> actions.onSeekTo((playbackState.value.positionMs + 15_000L).coerceAtMost(playbackState.value.durationMs.coerceAtLeast(0L)))
                                            HudCustomAction.SEEK_BACK_15 -> actions.onSeekTo((playbackState.value.positionMs - 15_000L).coerceAtLeast(0L))
                                            HudCustomAction.TOGGLE_FAVORITE -> actions.onToggleFavorite()
                                            HudCustomAction.OPEN_EQUALIZER -> actions.onOpenEqualizer()
                                            HudCustomAction.OPEN_LYRICS -> actions.onOpenLyrics()
                                            HudCustomAction.OPEN_QUEUE -> actions.onOpenQueue()
                                            HudCustomAction.OPEN_TIMER -> actions.onOpenSleepTimer()
                                            HudCustomAction.OPEN_AUDIO_OUTPUT -> actions.onOpenAudioOutput()
                                            HudCustomAction.START_MY_WAVE -> actions.onStartRadio()
                                            HudCustomAction.DOWNLOAD_TRACK -> actions.onDownload()
                                            HudCustomAction.SHARE_TRACK -> actions.onOpenShare()
                                            HudCustomAction.CYCLE_SPEED -> actions.onOpenSpeed()
                                            HudCustomAction.OPEN_CAR_MODE -> actions.onOpenCarMode()
                                            HudCustomAction.OPEN_AMBIENT -> actions.onOpenAmbient()
                                        }
                                    }
                                    when (custom.style) {
                                        HudCustomWidgetStyle.SLIDER_H -> HudLiveVolumeSlider(accent = wColor, vertical = false, interactive = true)
                                        HudCustomWidgetStyle.SLIDER_V -> HudLiveVolumeSlider(accent = wColor, vertical = true, interactive = true)
                                        HudCustomWidgetStyle.PILL -> HudPill(
                                            label = custom.label,
                                            accent = wColor,
                                            icon = hudCustomIconForKey(custom.iconKey),
                                            onClick = trigger
                                        )
                                        HudCustomWidgetStyle.CIRCLE -> Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.12f))
                                                .border(1.dp, wColor.copy(alpha = 0.55f), CircleShape)
                                                .clickable(onClick = trigger),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = hudCustomIconForKey(custom.iconKey),
                                                contentDescription = custom.label,
                                                tint = wColor,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Minimal always-accessible corner controls
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { actions.onDismiss() },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Свернуть",
                    tint = SpotifyTextPrimary.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { actions.onOpenQueue() },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Очередь",
                    tint = SpotifyTextPrimary.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ---- Small isolated leaf composables/draw scopes ----

@Composable
private fun HudVinylDisc(
    artworkUri: String?,
    title: String,
    accent: Color,
    playbackState: State<PlaybackUiState>
) {
    val transition = rememberInfiniteTransition(label = "hudVinyl")
    val angle = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "hudVinylAngle"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationZ = if (playbackState.value.isPlaying) angle.value else 0f
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0xFF101014), radius = r, center = c)
            drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.88f, center = c, style = Stroke(1.4.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.06f), radius = r * 0.74f, center = c, style = Stroke(1.2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.06f), radius = r * 0.60f, center = c, style = Stroke(1.2.dp.toPx()))
            drawCircle(accent.copy(alpha = 0.55f), radius = r * 0.44f, center = c, style = Stroke(2.dp.toPx()))
        }
        ArtworkImage(
            artworkUri = artworkUri,
            contentDescription = title,
            size = 64.dp,
            cornerRadius = 32.dp
        )
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(0xFF101014))
        )
    }
}

@Composable
private fun HudVisualizerRing(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    visualizerBars: State<FloatArray>
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val playing = playbackState.value.isPlaying
        val bars = visualizerBars.value
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.36f
        drawCircle(
            color = accent.copy(alpha = 0.16f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 4.dp.toPx())
        )
        val count = 36
        for (i in 0 until count) {
            val raw = if (bars.isNotEmpty()) bars[i % bars.size] else 0.08f
            val amp = raw.coerceIn(0.06f, 1f) * (if (playing) 1f else 0.25f)
            val angle = (2.0 * PI * i) / count
            val inner = r * 1.02f
            val outer = inner + size.minDimension * 0.15f * amp
            drawLine(
                color = accent.copy(alpha = if (playing) 0.45f + amp * 0.5f else 0.22f),
                start = Offset(cx + cos(angle).toFloat() * inner, cy + sin(angle).toFloat() * inner),
                end = Offset(cx + cos(angle).toFloat() * outer, cy + sin(angle).toFloat() * outer),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        drawCircle(
            color = accent.copy(alpha = if (playing) 0.85f else 0.35f),
            radius = r * 0.92f,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

@Composable
private fun HudTimePill(playbackState: State<PlaybackUiState>) {
    val st = playbackState.value
    val cur = formatHudTime(st.positionMs)
    val total = formatHudTime(st.durationMs)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$cur / $total",
            color = SpotifyTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

private fun formatHudTime(ms: Long): String {
    val sec = (ms.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(sec / 60, sec % 60)
}

@Composable
private fun HudQualityBadge(
    badge: String,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = badge.take(10),
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun HudLyricsCard(
    lyricsText: String?,
    playbackState: State<PlaybackUiState>,
    accent: Color,
    onClick: () -> Unit
) {
    val synced = remember(lyricsText) {
        if (lyricsText.isNullOrBlank()) emptyList() else LyricsClient.parseSyncedLines(lyricsText)
    }
    val plainFirst = remember(lyricsText) {
        lyricsText?.lines()?.firstOrNull { it.isNotBlank() && !it.trim().startsWith("[") }?.trim().orEmpty()
    }
    val posMs = playbackState.value.positionMs
    val activeLine = if (synced.isNotEmpty()) {
        synced.lastOrNull { it.timeMs <= posMs }?.text ?: synced.first().text
    } else {
        plainFirst.ifBlank { "Открыть текст песни" }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = activeLine,
            color = SpotifyTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HudLiveSeekbar(
    playbackState: State<PlaybackUiState>,
    trackUri: String,
    style: SeekbarStyle,
    waveform: List<Float>,
    hapticsEnabled: Boolean,
    actions: CustomHudActions
) {
    val st = playbackState.value
    VibePlayerSeekbar(
        trackUri = trackUri,
        style = style,
        waveform = waveform,
        positionMs = st.positionMs,
        durationMs = st.durationMs,
        loopPointAMs = st.loopPointAMs,
        loopPointBMs = st.loopPointBMs,
        hapticsEnabled = hapticsEnabled,
        onSeekTo = { actions.onSeekTo(it) },
        onClearLoop = { actions.onClearLoop() }
    )
}

@Composable
private fun HudFavoriteButton(
    isFavorite: Boolean,
    accent: Color,
    hapticsEnabled: Boolean,
    onClick: () -> Unit
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    IconButton(onClick = {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        }
        onClick()
    }, modifier = Modifier.fillMaxSize()) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "Любимое",
            tint = if (isFavorite) accent else SpotifyTextPrimary,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun HudOutputButton(
    accent: Color,
    onClick: () -> Unit
) {
    val outputIcon = rememberActiveAudioOutputIcon()
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Icon(outputIcon, contentDescription = "Вывод звука", tint = accent, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun HudShuffleButton(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    onClick: () -> Unit
) {
    val enabled = playbackState.value.shuffleEnabled
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Icon(
            imageVector = Icons.Default.Shuffle,
            contentDescription = "Перемешать",
            tint = if (enabled) accent else SpotifyTextSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun HudPlayPauseButton(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    onClick: () -> Unit
) {
    val playing = playbackState.value.isPlaying
    Box(
        modifier = Modifier
            .size(62.dp)
            .shadow(14.dp, CircleShape)
            .clip(CircleShape)
            .background(accent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = "Play/Pause",
            tint = Color.Black,
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun HudRepeatButton(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    onClick: () -> Unit
) {
    val repeatMode = playbackState.value.repeatMode
    val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
    val icon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Icon(
            imageVector = icon,
            contentDescription = "Повтор",
            tint = if (repeatActive) accent else SpotifyTextSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun HudEqualizerButton(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    onClick: () -> Unit
) {
    val dspMode = playbackState.value.dspMode
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Icon(
            imageVector = Icons.Default.Equalizer,
            contentDescription = "Эквалайзер",
            tint = if (dspMode != "Обычный") accent else SpotifyTextPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun HudSpeedButton(
    accent: Color,
    playbackState: State<PlaybackUiState>,
    onClick: () -> Unit
) {
    val speed = playbackState.value.playbackSpeed
    val speedModified = abs(speed - 1f) >= 0.03f
    val speedText = if (abs(speed - speed.roundToInt()) < 0.03f) {
        "${speed.roundToInt()}.0x"
    } else {
        String.format("%.2gx", speed)
    }
    HudPill(label = speedText, accent = accent, active = speedModified, onClick = onClick)
}

@Composable
private fun HudTimerButton(
    accent: Color,
    sleepTimerState: State<SleepTimerState>,
    onClick: () -> Unit
) {
    val active = sleepTimerState.value.isActive
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Icon(
            imageVector = Icons.Default.NightsStay,
            contentDescription = "Таймер сна",
            tint = if (active) accent else SpotifyTextSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun HudPill(
    label: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            color = if (active) accent else SpotifyTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Helper to keep state flows usable in fallback mode when previews/tests omit them. */
@Composable
internal fun rememberFlowStateFallback(
    flow: StateFlow<FloatArray>?,
    fallback: FloatArray
): StateFlow<FloatArray> = remember(flow) { flow ?: MutableStateFlow(fallback) }
