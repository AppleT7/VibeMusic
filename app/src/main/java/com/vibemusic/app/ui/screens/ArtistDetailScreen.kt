package com.vibemusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.remote.OnlineTrackResult
import com.vibemusic.app.data.remote.TrackSearchMatchValidator
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.TrackRow
import com.vibemusic.app.ui.theme.SpotifyBlack
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun ArtistDetailScreen(
    artistName: String,
    allTracks: List<TrackEntity>,
    onlineTracks: List<OnlineTrackResult>,
    isLoadingOnline: Boolean,
    downloadedRemoteIds: Set<String>,
    downloadProgress: Map<String, Float>,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    onBack: () -> Unit,
    onLoadArtistOnline: (String) -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onShuffleTracks: (List<TrackEntity>) -> Unit,
    onPlayOnlineTrack: (OnlineTrackResult) -> Unit,
    onDownloadOnlineTrack: (OnlineTrackResult) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
    isBlocked: Boolean = false,
    onToggleBlockArtist: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onDownloadLibraryTrack: (TrackEntity) -> Unit = {}
) {
    val localArtistTracks = remember(allTracks, artistName) {
        allTracks.filter { track ->
            val parts = TrackMetadataCleaner.splitArtists(track.artist, track.title)
            parts.any { part ->
                part.equals(artistName, ignoreCase = true) ||
                    TrackMetadataCleaner.artistsMatch(part, artistName)
            } || track.artist.equals(artistName, ignoreCase = true)
        }
    }

    LaunchedEffect(artistName) {
        onLoadArtistOnline(artistName.trim())
    }

    val heroCover = localArtistTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
        ?: onlineTracks.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(SpotifyGreen.copy(alpha = 0.25f), SpotifyBlack)))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    ArtworkImage(artworkUri = heroCover, contentDescription = artistName, size = 88.dp, cornerRadius = 44.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artistName, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "В медиатеке: ${localArtistTracks.size} треков",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpotifyTextSecondary
                        )
                    }
                    IconButton(onClick = onToggleBlockArtist) {
                        Icon(
                            imageVector = if (isBlocked) Icons.Default.Check else Icons.Default.Block,
                            contentDescription = if (isBlocked) "Разблокировать" else "Не рекомендовать",
                            tint = if (isBlocked) SpotifyGreen else Color(0xFFFFB74D)
                        )
                    }
                }
                if (localArtistTracks.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onPlayTracks(localArtistTracks, 0) },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Слушать", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onShuffleTracks(localArtistTracks) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Shuffle, null, tint = SpotifyGreen)
                            Spacer(Modifier.width(6.dp))
                            Text("Умный микс", color = SpotifyTextPrimary)
                        }
                    }
                }
            }
        }

        if (localArtistTracks.isNotEmpty()) {
            item {
                Text(
                    "Ваши треки",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            itemsIndexed(localArtistTracks, key = { _, t -> "loc_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isPlaying = track.uri == currentPlayingUri,
                    isPlaybackActive = isPlaybackPlaying,
                    onClick = { onPlayTracks(localArtistTracks, index) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onEditMetadata = { onEditMetadata(track) },
                    onDelete = { onDeleteTrack(track) },
                    downloadProgress = downloadProgress[TrackSearchMatchValidator.downloadProgressKey(track)],
                    onDownloadTrack = { onDownloadLibraryTrack(track) }
                )
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Text(
                "Треки артиста онлайн",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        if (isLoadingOnline) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SpotifyGreen)
                }
            }
        } else {
            itemsIndexed(onlineTracks, key = { i, r -> "${r.videoId}_$i" }) { _, item ->
                val isDownloaded = downloadedRemoteIds.contains(item.videoId) ||
                    localArtistTracks.any { TrackMetadataCleaner.coreTitleKey(it.title) == TrackMetadataCleaner.coreTitleKey(item.title) }
                val progress = downloadProgress[item.videoId]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayOnlineTrack(item) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(artworkUri = item.thumbnailUrl, contentDescription = item.title, size = 48.dp, cornerRadius = 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${item.artist} ${if (item.durationText.isNotBlank()) "• ${item.durationText}" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onOpenArtist(item.artist) }
                        )
                    }
                    when {
                        isDownloaded -> Icon(Icons.Default.DownloadDone, "Скачано", tint = SpotifyGreen, modifier = Modifier.padding(10.dp).size(20.dp))
                        progress != null -> CircularProgressIndicator(progress = { progress.coerceIn(0.05f, 1f) }, color = SpotifyGreen, modifier = Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp)
                        else -> IconButton(onClick = { onDownloadOnlineTrack(item) }) {
                            Icon(Icons.Default.Download, "Скачать", tint = SpotifyGreen)
                        }
                    }
                }
            }
        }
    }
}
