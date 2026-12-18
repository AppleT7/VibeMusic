package com.vibemusic.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.player.PlaybackUiState
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.formatDuration
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun CarModeScreen(
    state: PlaybackUiState,
    isFavorite: Boolean,
    swipeRightNext: Boolean = true,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenOutputPicker: () -> Unit = {},
    onExit: () -> Unit
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val track = state.currentTrack
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var dragSum by remember(track?.uri) { mutableFloatStateOf(0f) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(track?.uri, swipeRightNext) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragSum > 110f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (swipeRightNext) onNext() else onPrevious()
                        } else if (dragSum < -110f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (swipeRightNext) onPrevious() else onNext()
                        }
                        dragSum = 0f
                    },
                    onDragCancel = { dragSum = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragSum += dragAmount }
                )
            },
        color = Color(0xFF000000)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            val boxMaxHeight = maxHeight
            val isLandscape = maxWidth > boxMaxHeight

            if (isLandscape) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Compact Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Режим за рулём", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        IconButton(
                            onClick = onExit,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F1F1F))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Выйти", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // 2-Column Android-Auto / CarPlay Dashboard
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        // Left: Cover + Track Info
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (track != null) {
                                val artSize = minOf(boxMaxHeight * 0.44f, 165.dp)
                                ArtworkImage(
                                    artworkUri = track.artworkUri,
                                    contentDescription = track.title,
                                    size = artSize,
                                    cornerRadius = 18.dp
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = track.title,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist,
                                    fontSize = 15.sp,
                                    color = SpotifyTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Text("Нет активного трека", style = MaterialTheme.typography.titleMedium, color = SpotifyTextSecondary)
                            }
                        }

                        // Right: Progress + Huge Transport + Quick Actions
                        Column(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape),
                                    color = SpotifyGreen,
                                    trackColor = Color(0xFF282828)
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(formatDuration(state.positionMs), fontSize = 12.sp, color = SpotifyTextSecondary)
                                    Text(formatDuration(state.durationMs), fontSize = 12.sp, color = SpotifyTextSecondary)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onPrevious,
                                    modifier = Modifier
                                        .size(74.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1B1B1B))
                                ) {
                                    Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(40.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .size(90.dp)
                                        .clip(CircleShape)
                                        .background(SpotifyGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    IconButton(onClick = onPlayPause, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = "Пауза / Плей",
                                            tint = Color.Black,
                                            modifier = Modifier.size(48.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier
                                        .size(74.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1B1B1B))
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "Дальше", tint = Color.White, modifier = Modifier.size(40.dp))
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onToggleFavorite,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1B1B1B))
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Любимое",
                                        tint = if (isFavorite) SpotifyGreen else Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenOutputPicker,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1B1B1B))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SpeakerGroup,
                                        contentDescription = "Вывод звука",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Portrait Car Dashboard
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Режим за рулём", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        IconButton(
                            onClick = onExit,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F1F1F))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Выйти", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }

                    if (track != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ArtworkImage(
                                artworkUri = track.artworkUri,
                                contentDescription = track.title,
                                size = 200.dp,
                                cornerRadius = 20.dp
                            )
                            Spacer(Modifier.height(22.dp))
                            Text(
                                text = track.title,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.artist,
                                fontSize = 19.sp,
                                color = SpotifyTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Text("Нет активного трека", style = MaterialTheme.typography.titleLarge, color = SpotifyTextSecondary)
                    }

                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = SpotifyGreen,
                            trackColor = Color(0xFF282828)
                        )
                        Spacer(Modifier.height(28.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onPrevious,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1B1B1B))
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(48.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen),
                                contentAlignment = Alignment.Center
                            ) {
                                IconButton(onClick = onPlayPause, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Пауза / Плей",
                                        tint = Color.Black,
                                        modifier = Modifier.size(56.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onNext,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1B1B1B))
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Дальше", tint = Color.White, modifier = Modifier.size(48.dp))
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1B1B1B))
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Любимое",
                                    tint = if (isFavorite) SpotifyGreen else Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenOutputPicker,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1B1B1B))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SpeakerGroup,
                                    contentDescription = "Вывод звука",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
