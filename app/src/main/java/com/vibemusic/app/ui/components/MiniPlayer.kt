package com.vibemusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.prefs.LayoutCardStyle
import com.vibemusic.app.data.prefs.LayoutAction
import com.vibemusic.app.data.prefs.LayoutActionCommand
import com.vibemusic.app.data.prefs.LayoutDensity
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.isSectionVisible
import com.vibemusic.app.data.prefs.orderedSections
import com.vibemusic.app.data.prefs.rememberScreenLayoutConfig
import com.vibemusic.app.data.prefs.MiniPlayerStyle
import com.vibemusic.app.player.PlaybackUiState
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun MiniPlayer(
    state: PlaybackUiState,
    style: MiniPlayerStyle = MiniPlayerStyle.GLASS,
    swipeRightNext: Boolean = true,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenAudioOutput: (() -> Unit)? = null,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    customActions: List<LayoutAction> = emptyList(),
    onCustomAction: (LayoutActionCommand) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val layoutConfig = rememberScreenLayoutConfig()
    val haptics = LocalHapticFeedback.current
    var dragOffset by remember(track.uri) { mutableFloatStateOf(0f) }
    var vDragOffset by remember(track.uri) { mutableFloatStateOf(0f) }
    val tintColor = rememberArtworkDominantColor(track.artworkUri, fallback = Color(0xFF1F2A24))
    val outputIcon = rememberActiveAudioOutputIcon()

    val outerHPad = when (style) {
        MiniPlayerStyle.SPOTIFY_BAR -> 6.dp
        MiniPlayerStyle.APPLE_FLOAT -> 14.dp
        MiniPlayerStyle.YANDEX_PILL -> 12.dp
        MiniPlayerStyle.DEEZER_TOP -> 8.dp
        MiniPlayerStyle.GLASS -> 10.dp
    }
    val cornerDp = if (layoutConfig.presetId == "vibemusic") when (style) {
        MiniPlayerStyle.SPOTIFY_BAR -> 8.dp
        MiniPlayerStyle.APPLE_FLOAT -> 16.dp
        MiniPlayerStyle.YANDEX_PILL -> 26.dp
        MiniPlayerStyle.DEEZER_TOP -> 12.dp
        MiniPlayerStyle.GLASS -> 18.dp
    } else when (layoutConfig.cardStyle) {
        LayoutCardStyle.ORIGINAL -> 10.dp
        LayoutCardStyle.FLAT -> 4.dp
        LayoutCardStyle.ROUNDED -> 24.dp
        LayoutCardStyle.COMPACT -> 8.dp
        LayoutCardStyle.COVER_FIRST -> 16.dp
    }
    val shape = RoundedCornerShape(cornerDp)

    val containerBgBrush = when (style) {
        MiniPlayerStyle.SPOTIFY_BAR -> Brush.horizontalGradient(
            listOf(tintColor.copy(alpha = 0.72f), tintColor.copy(alpha = 0.56f))
        )
        MiniPlayerStyle.APPLE_FLOAT -> Brush.horizontalGradient(
            listOf(Color(0xFF25252B).copy(alpha = 0.96f), Color(0xFF1D1D23).copy(alpha = 0.97f))
        )
        MiniPlayerStyle.YANDEX_PILL -> Brush.horizontalGradient(
            listOf(Color(0xFF24201B).copy(alpha = 0.96f), tintColor.copy(alpha = 0.35f), Color(0xFF1B1916))
        )
        MiniPlayerStyle.DEEZER_TOP -> Brush.horizontalGradient(
            listOf(Color(0xFF1C132D).copy(alpha = 0.96f), Color(0xFF130D20).copy(alpha = 0.98f))
        )
        MiniPlayerStyle.GLASS -> Brush.horizontalGradient(
            listOf(tintColor.copy(alpha = 0.42f), Color(0xFF1B1C23).copy(alpha = 0.94f), Color(0xFF15161C).copy(alpha = 0.96f))
        )
    }

    val progress = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = outerHPad, vertical = 5.dp)
            .shadow(if (style == MiniPlayerStyle.SPOTIFY_BAR) 6.dp else 14.dp, shape)
            .clip(shape)
            .background(Color(0xFF15161C))
            .background(containerBgBrush)
            .border(
                width = if (style == MiniPlayerStyle.APPLE_FLOAT) 0.5.dp else 1.dp,
                color = if (style == MiniPlayerStyle.DEEZER_TOP) SpotifyGreen.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .pointerInput(track.uri, swipeRightNext) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffset > 80f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (swipeRightNext) onNext() else onPrevious()
                        } else if (dragOffset < -80f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (swipeRightNext) onPrevious() else onNext()
                        }
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragOffset += dragAmount }
                )
            }
            .pointerInput(track.uri, "up") {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (vDragOffset < -60f) onClick()
                        vDragOffset = 0f
                    },
                    onDragCancel = { vDragOffset = 0f },
                    onVerticalDrag = { _, dragAmount -> vDragOffset += dragAmount }
                )
            }
            .clickable(onClick = onClick)
    ) {
        if (layoutConfig.isSectionVisible("progress") && style == MiniPlayerStyle.DEEZER_TOP) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.5.dp)
                        .background(SpotifyGreen)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (style == MiniPlayerStyle.APPLE_FLOAT) 12.dp else 10.dp,
                    end = 6.dp,
                    top = if (style == MiniPlayerStyle.SPOTIFY_BAR) 6.dp else 8.dp,
                    bottom = if (style == MiniPlayerStyle.APPLE_FLOAT) 8.dp else 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val artCorner = when (style) {
                MiniPlayerStyle.SPOTIFY_BAR -> 4.dp
                MiniPlayerStyle.YANDEX_PILL -> 18.dp
                else -> 10.dp
            }
            layoutConfig.orderedSections(LayoutScreen.MINI_PLAYER)
                .filterNot { it == "progress" }
                .forEach { part ->
                    when (part) {
                        "cover" -> {
                            Box(contentAlignment = Alignment.Center) {
                                ArtworkImage(
                                    artworkUri = track.artworkUri,
                                    contentDescription = track.title,
                                    size = if (layoutConfig.density == LayoutDensity.COMPACT) 38.dp else 44.dp,
                                    cornerRadius = artCorner
                                )
                                if (state.isPlaying && style != MiniPlayerStyle.APPLE_FLOAT) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (layoutConfig.density == LayoutDensity.COMPACT) 38.dp else 44.dp)
                                            .clip(RoundedCornerShape(artCorner))
                                            .background(Color.Black.copy(alpha = 0.36f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PlayingEqualizerIndicator(isPlaying = true, color = SpotifyGreen)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        "track_info" -> {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = SpotifyTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (style != MiniPlayerStyle.APPLE_FLOAT || track.artist.isNotBlank()) {
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SpotifyTextSecondary.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        "output" -> if (layoutConfig.isSectionVisible("output") && onOpenAudioOutput != null &&
                            (style == MiniPlayerStyle.SPOTIFY_BAR || style == MiniPlayerStyle.GLASS)
                        ) {
                            IconButton(onClick = onOpenAudioOutput, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = outputIcon,
                                    contentDescription = "Вывод звука",
                                    tint = SpotifyGreen.copy(alpha = 0.9f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        "favorite" -> if (onToggleFavorite != null && style != MiniPlayerStyle.APPLE_FLOAT) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleFavorite()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Любимое",
                                    tint = if (isFavorite) SpotifyGreen else SpotifyTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        "play_pause" -> if (state.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(horizontal = 8.dp).size(22.dp),
                                color = SpotifyGreen,
                                strokeWidth = 2.dp
                            )
                        } else {
                            val playBg = when (style) {
                                MiniPlayerStyle.YANDEX_PILL -> SpotifyGreen
                                MiniPlayerStyle.APPLE_FLOAT, MiniPlayerStyle.SPOTIFY_BAR -> Color.Transparent
                                else -> Color.White.copy(alpha = 0.14f)
                            }
                            val playTint = if (style == MiniPlayerStyle.YANDEX_PILL) Color.Black else SpotifyTextPrimary
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(playBg)
                                    .clickable(onClick = onPlayPause),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = playTint,
                                    modifier = Modifier.size(if (style == MiniPlayerStyle.APPLE_FLOAT) 26.dp else 22.dp)
                                )
                            }
                        }
                        "next" -> if (style != MiniPlayerStyle.SPOTIFY_BAR) {
                            IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Следующий",
                                    tint = SpotifyTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        "custom_actions" -> {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                customActions.filter { it.enabled }.forEach { action ->
                                    val image = when (action.command) {
                                        LayoutActionCommand.TOGGLE_FAVORITE -> if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder
                                        LayoutActionCommand.SHUFFLE_LIBRARY -> Icons.Default.Shuffle
                                        LayoutActionCommand.NEXT_TRACK -> Icons.Default.SkipNext
                                        LayoutActionCommand.PREVIOUS_TRACK -> Icons.Default.SkipPrevious
                                        LayoutActionCommand.OPEN_HOME -> Icons.Default.Home
                                        LayoutActionCommand.OPEN_SEARCH -> Icons.Default.Search
                                        LayoutActionCommand.OPEN_LIBRARY -> Icons.Default.LibraryMusic
                                        LayoutActionCommand.OPEN_PLAYER -> Icons.Default.PlayCircle
                                        LayoutActionCommand.OPEN_EQUALIZER -> Icons.Default.GraphicEq
                                        LayoutActionCommand.OPEN_AUDIO_OUTPUT -> Icons.Default.Headphones
                                        LayoutActionCommand.OPEN_SLEEP_TIMER -> Icons.Default.Timer
                                    }
                                    IconButton(onClick = { onCustomAction(action.command) }, modifier = Modifier.size(32.dp)) {
                                        Icon(
                                            imageVector = image,
                                            contentDescription = action.title,
                                            tint = if (action.command == LayoutActionCommand.TOGGLE_FAVORITE && isFavorite) SpotifyGreen else SpotifyTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
        }

        if (layoutConfig.isSectionVisible("progress") && style != MiniPlayerStyle.APPLE_FLOAT && style != MiniPlayerStyle.DEEZER_TOP) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (style == MiniPlayerStyle.SPOTIFY_BAR) 8.dp else 12.dp)
                    .padding(bottom = if (style == MiniPlayerStyle.SPOTIFY_BAR) 0.dp else 2.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (style == MiniPlayerStyle.SPOTIFY_BAR) Color.White else SpotifyGreen)
                )
            }
        }
    }
}
