package com.vibemusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.remote.TrackSearchMatchValidator
import com.vibemusic.app.ui.components.PlaylistCoverCollage
import com.vibemusic.app.ui.components.TrackRow
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeCircleGlassButton
import com.vibemusic.app.ui.components.formatDuration
import com.vibemusic.app.ui.components.rememberArtworkDominantColor
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun PlaylistDetailScreen(
    playlistWithTracks: PlaylistWithTracks,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onRemoveFromPlaylist: (TrackEntity) -> Unit,
    onExportM3u8: () -> Unit = {},
    onShareText: () -> Unit = {},
    onShowTrackInfo: (TrackEntity) -> Unit = {},
    onBatchAddFavorite: (Set<Long>) -> Unit = {},
    onBatchAddToPlaylist: (Set<Long>) -> Unit = {},
    onBatchRemoveFromPlaylist: (Set<Long>) -> Unit = {},
    downloadProgress: Map<String, Float> = emptyMap(),
    onDownloadTrack: (TrackEntity) -> Unit = {},
    onDownloadAll: (List<TrackEntity>) -> Unit = {}
) {
    val tracks = playlistWithTracks.tracks
    var filterQuery by remember { mutableStateOf("") }
    var selectedTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val isSelectionMode = selectedTrackIds.isNotEmpty()
    val filteredTracks = remember(tracks, filterQuery) {
        if (filterQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(filterQuery, ignoreCase = true) ||
                it.artist.contains(filterQuery, ignoreCase = true)
        }
    }
    val visibleSelectableIds = remember(filteredTracks) {
        filteredTracks.mapNotNull { it.id.takeIf { id -> id > 0L } }.toSet()
    }
    val allVisibleSelected = visibleSelectableIds.isNotEmpty() && visibleSelectableIds.all { it in selectedTrackIds }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val accent = rememberArtworkDominantColor(
        artworkUri = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
        fallback = SpotifyGreen
    )

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = accent)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 165.dp)
        ) {
            item {
                if (isSelectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1A1B23))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedTrackIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = "Отмена", tint = SpotifyTextPrimary)
                            }
                            Text("Выбрано: ${selectedTrackIds.size}", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (visibleSelectableIds.isNotEmpty()) {
                                IconButton(onClick = {
                                    selectedTrackIds = if (allVisibleSelected) emptySet() else visibleSelectableIds
                                }) {
                                    Icon(
                                        Icons.Default.SelectAll,
                                        contentDescription = if (allVisibleSelected) "Снять все" else "Выбрать все",
                                        tint = if (allVisibleSelected) SpotifyGreen else SpotifyTextPrimary
                                    )
                                }
                            }
                            IconButton(onClick = {
                                val copy = selectedTrackIds
                                selectedTrackIds = emptySet()
                                onBatchAddFavorite(copy)
                            }) {
                                Icon(Icons.Default.Favorite, contentDescription = "В любимые", tint = SpotifyGreen)
                            }
                            IconButton(onClick = {
                                val copy = selectedTrackIds
                                selectedTrackIds = emptySet()
                                onBatchAddToPlaylist(copy)
                            }) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "В плейлист", tint = SpotifyTextPrimary)
                            }
                            IconButton(onClick = {
                                val copy = selectedTrackIds
                                selectedTrackIds = emptySet()
                                onBatchRemoveFromPlaylist(copy)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Убрать", tint = Color(0xFFFF7070))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VibeCircleGlassButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tracks.any { it.source == TrackSource.SYNCED }) {
                                VibeCircleGlassButton(onClick = { onDownloadAll(tracks) }) {
                                    Icon(Icons.Default.FileDownload, contentDescription = "Скачать всё", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                }
                            }
                            if (visibleSelectableIds.isNotEmpty()) {
                                VibeCircleGlassButton(onClick = { selectedTrackIds = visibleSelectableIds }) {
                                    Icon(Icons.Default.SelectAll, contentDescription = "Выбрать все", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                            VibeCircleGlassButton(onClick = onExportM3u8) {
                                Icon(Icons.Default.FileDownload, contentDescription = "Экспорт .m3u8", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                            }
                            VibeCircleGlassButton(onClick = onShareText) {
                                Icon(Icons.Default.Share, contentDescription = "Поделиться", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PlaylistCoverCollage(
                        artworkUris = tracks.map { it.artworkUri },
                        size = 168.dp,
                        cornerRadius = 22.dp,
                        modifier = Modifier.shadow(20.dp, RoundedCornerShape(22.dp))
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = playlistWithTracks.playlist.name,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${tracks.size} треков • ${formatDuration(totalDurationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyTextSecondary
                    )
                }

                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onPlayTracks(filteredTracks.ifEmpty { tracks }, 0) },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Играть", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onPlayTracks((filteredTracks.ifEmpty { tracks }).shuffled(), 0) },
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Умный микс", color = SpotifyTextPrimary)
                        }
                    }

                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Найти в плейлисте...", color = SpotifyTextSecondary) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SpotifyGreen) },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Очистить", tint = SpotifyTextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SpotifyGreen.copy(alpha = 0.7f),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.09f),
                            focusedContainerColor = Color(0xFF1A1B23),
                            unfocusedContainerColor = Color(0xFF16171E)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Плейлист пуст. Добавьте треки через меню «⋮».", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                    val isSelected = selectedTrackIds.contains(track.id)
                    TrackRow(
                        track = track,
                        isPlaying = track.uri == currentPlayingUri,
                        isPlaybackActive = isPlaybackPlaying,
                        onClick = {
                            if (isSelectionMode) {
                                selectedTrackIds = if (isSelected) selectedTrackIds - track.id else selectedTrackIds + track.id
                            } else {
                                onPlayTracks(filteredTracks, index)
                            }
                        },
                        onLongClick = {
                            if (track.id > 0L) selectedTrackIds = selectedTrackIds + track.id
                        },
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onToggleFavorite = { onToggleFavorite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onShowTrackInfo = { onShowTrackInfo(track) },
                        onRemoveFromPlaylist = { onRemoveFromPlaylist(track) },
                        downloadProgress = downloadProgress[TrackSearchMatchValidator.downloadProgressKey(track)],
                        onDownloadTrack = { onDownloadTrack(track) }
                    )
                }
            }
        }
    }
}
