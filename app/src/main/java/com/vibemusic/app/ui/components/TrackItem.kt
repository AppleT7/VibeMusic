package com.vibemusic.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackAvailabilityPolicy
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.ui.theme.LocalCompactMode
import com.vibemusic.app.ui.theme.LocalCornerRadius
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val hours = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%d:%02d", mins, secs)
    }
}

@Composable
fun ArtworkImage(
    artworkUri: String?,
    contentDescription: String?,
    size: Dp,
    cornerRadius: Dp? = null,
    modifier: Modifier = Modifier
) {
    val effectiveRadius = cornerRadius ?: LocalCornerRadius.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(effectiveRadius))
            .background(SpotifyElevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            tint = SpotifyTextSecondary,
            modifier = Modifier.size(size * 0.45f)
        )
        if (!artworkUri.isNullOrBlank()) {
            AsyncImage(
                model = artworkUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: TrackEntity,
    isPlaying: Boolean,
    isPlaybackActive: Boolean = true,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditMetadata: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onStartTrackRadio: (() -> Unit)? = null,
    onEditMoodTags: (() -> Unit)? = null,
    onTrimTrack: (() -> Unit)? = null,
    onShowTrackInfo: (() -> Unit)? = null,
    onBlockArtist: (() -> Unit)? = null,
    onShareToFriend: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onDeleteFromDevice: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    downloadProgress: Float? = null,
    onDownloadTrack: (() -> Unit)? = null
) {
    val isOfflineAvailable = remember(track.source, track.uri, track.filePath) {
        TrackAvailabilityPolicy.isAvailableOffline(track)
    }
    val isDownloaded = remember(track.source, track.uri, track.filePath) {
        TrackAvailabilityPolicy.isDownloaded(track)
    }
    var menuExpanded by remember { mutableStateOf(false) }
    val compact = LocalCompactMode.current
    val rowVPadding = if (compact) 5.dp else 8.dp
    val artSize = if (compact) 42.dp else 52.dp

    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipeOffsetX = remember(track.uri) { Animatable(0f) }
    val formatBadge = remember(track.filePath) {
        if (track.filePath.isBlank()) null
        else File(track.filePath).extension.uppercase().takeIf { it.length in 2..4 }
    }
    val moodPills = remember(track.moodTags) {
        track.moodTags.split(" ", ",").map { it.trim() }.filter { it.isNotBlank() }.take(2)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        // Reveal background on swipe
        if (swipeOffsetX.value > 18f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(SpotifyGreen.copy(alpha = 0.22f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Icon(Icons.Default.SkipNext, contentDescription = null, tint = SpotifyGreen)
                Spacer(Modifier.width(6.dp))
                Text("Следующим", color = SpotifyGreen, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        } else if (swipeOffsetX.value < -18f && track.id > 0) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFE91E63).copy(alpha = 0.22f))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text("Любимое", color = Color(0xFFFF80AB), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFFF80AB))
            }
        }

        val rowBg = when {
            isSelected -> SpotifyGreen.copy(alpha = 0.16f)
            isPlaying -> SpotifyGreen.copy(alpha = 0.09f)
            else -> Color.Transparent
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) }
                .clip(RoundedCornerShape(14.dp))
                .background(rowBg)
                .then(
                    if (isPlaying) Modifier.border(1.dp, SpotifyGreen.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    else Modifier
                )
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = !isSelectionMode,
                    state = rememberDraggableState { delta ->
                        val next = (swipeOffsetX.value + delta).coerceIn(-190f, 190f)
                        scope.launch { swipeOffsetX.snapTo(next) }
                    },
                    onDragStopped = {
                        val current = swipeOffsetX.value
                        if (current > 135f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayNext()
                        } else if (current < -135f && track.id > 0) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite()
                        }
                        scope.launch {
                            swipeOffsetX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                    }
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = 10.dp, vertical = rowVPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) SpotifyGreen else SpotifyTextSecondary,
                    modifier = Modifier.padding(end = 10.dp).size(22.dp)
                )
            }
            Box(contentAlignment = Alignment.Center) {
                ArtworkImage(
                    artworkUri = track.artworkUri,
                    contentDescription = track.title,
                    size = artSize,
                    cornerRadius = 10.dp
                )
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(artSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingEqualizerIndicator(isPlaying = isPlaybackActive, color = SpotifyGreen)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                val isAi = remember(track.title, track.artist, track.album, track.moodTags) {
                    AiTrackDetector.isAiTrack(track)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (isPlaying) SpotifyGreen else SpotifyTextPrimary,
                            fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isAi) {
                        AiTrackBadge(compact = true)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isOfflineAvailable) {
                        Icon(
                            imageVector = Icons.Default.DownloadDone,
                            contentDescription = "Офлайн",
                            tint = SpotifyGreen,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (track.source == TrackSource.SYNCED) {
                        Icon(
                            imageVector = Icons.Default.Cloud,
                            contentDescription = "В облаке",
                            tint = SpotifyTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            append(track.artist)
                            if (track.durationMs > 0) {
                                append(" • ")
                                append(formatDuration(track.durationMs))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (formatBadge != null && !compact) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = formatBadge,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = SpotifyTextSecondary
                            )
                        }
                    }
                    moodPills.forEach { tag ->
                        if (!compact) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(SpotifyGreen.copy(alpha = 0.14f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp),
                                    color = SpotifyGreen,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (!isOfflineAvailable && track.id > 0 && onDownloadTrack != null) {
                if (downloadProgress != null) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { downloadProgress.coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(20.dp),
                            color = SpotifyGreen,
                            strokeWidth = 2.dp
                        )
                    }
                } else {
                    IconButton(onClick = onDownloadTrack) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Скачать для офлайна",
                            tint = SpotifyGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (track.id > 0) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Любимое",
                        tint = if (track.isFavorite) SpotifyGreen else SpotifyTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Меню",
                        tint = SpotifyTextSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = Color(0xFF22232B)
                ) {
                    DropdownMenuItem(
                        text = { Text("Воспроизвести следующим", color = SpotifyTextPrimary) },
                        leadingIcon = { Icon(Icons.Default.SkipNext, null, tint = SpotifyTextPrimary) },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Добавить в очередь", color = SpotifyTextPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = SpotifyTextPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    if (track.id > 0) {
                        DropdownMenuItem(
                            text = { Text("Добавить в плейлист", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = SpotifyTextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            }
                        )
                    }
                    if (onOpenArtist != null) {
                        DropdownMenuItem(
                            text = { Text("Открыть артиста", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Person, null, tint = SpotifyTextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onOpenArtist()
                            }
                        )
                    }
                    if (onShareToFriend != null) {
                        DropdownMenuItem(
                            text = { Text("Отправить другу в чат", color = SpotifyGreen) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, null, tint = SpotifyGreen) },
                            onClick = {
                                menuExpanded = false
                                onShareToFriend()
                            }
                        )
                    }
                    if (onBlockArtist != null) {
                        DropdownMenuItem(
                            text = { Text("Не рекомендовать исполнителя", color = Color(0xFFFFB74D)) },
                            leadingIcon = { Icon(Icons.Default.Block, null, tint = Color(0xFFFFB74D)) },
                            onClick = {
                                menuExpanded = false
                                onBlockArtist()
                            }
                        )
                    }
                    if (onStartTrackRadio != null) {
                        DropdownMenuItem(
                            text = { Text("Радио по треку", color = SpotifyGreen) },
                            leadingIcon = { Icon(Icons.Default.Radio, null, tint = SpotifyGreen) },
                            onClick = {
                                menuExpanded = false
                                onStartTrackRadio()
                            }
                        )
                    }
                    if (onEditMoodTags != null && track.id > 0) {
                        DropdownMenuItem(
                            text = { Text("Теги настроения", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, tint = SpotifyTextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onEditMoodTags()
                            }
                        )
                    }
                    if (!isOfflineAvailable && track.id > 0 && onDownloadTrack != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (downloadProgress != null) "Скачивается…" else "Скачать для офлайна",
                                    color = SpotifyGreen
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Download, null, tint = SpotifyGreen) },
                            onClick = {
                                menuExpanded = false
                                onDownloadTrack()
                            }
                        )
                    }
                    if (onTrimTrack != null && track.id > 0 && isOfflineAvailable) {
                        DropdownMenuItem(
                            text = { Text("Вырезать рингтон", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.Default.ContentCut, null, tint = SpotifyTextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onTrimTrack()
                            }
                        )
                    }
                    if (onShowTrackInfo != null) {
                        DropdownMenuItem(
                            text = { Text("О файле и аудио", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Info, null, tint = SpotifyTextPrimary) },
                            onClick = {
                                menuExpanded = false
                                onShowTrackInfo()
                            }
                        )
                    }
                    if (onEditMetadata != null && track.id > 0) {
                        DropdownMenuItem(
                            text = { Text("Исправить автора / обложку", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = SpotifyGreen) },
                            onClick = {
                                menuExpanded = false
                                onEditMetadata()
                            }
                        )
                    }
                    if (onRemoveFromPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Убрать из плейлиста", color = Color(0xFFFF7070)) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF7070)) },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            }
                        )
                    }
                    if (onDelete != null && !isDownloaded) {
                        DropdownMenuItem(
                            text = { Text("Скрыть", color = SpotifyTextPrimary) },
                            leadingIcon = { Icon(Icons.Default.VisibilityOff, null, tint = SpotifyTextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                    if (isOfflineAvailable &&
                        (onDeleteFromDevice != null || (onDelete != null && isDownloaded))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Удалить с устройства", color = Color(0xFFFF7070)) },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = Color(0xFFFF7070)) },
                            onClick = {
                                menuExpanded = false
                                if (onDeleteFromDevice != null) onDeleteFromDevice() else onDelete?.invoke()
                            }
                        )
                    }
                }
            }
        }
    }
}
