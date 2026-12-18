package com.vibemusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import java.io.File

data class DuplicateGroup(
    val key: String,
    val title: String,
    val artist: String,
    val bestTrack: TrackEntity,
    val copies: List<TrackEntity>
)

fun findDuplicateTrackGroups(tracks: List<TrackEntity>): List<DuplicateGroup> {
    if (tracks.size < 2) return emptyList()
    return tracks.groupBy { t ->
        val normTitle = TrackMetadataCleaner.normalizeUnicode(t.title).lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), "")
            .replace(Regex("""[^a-zа-я0-9]"""), "")
        val normArtist = TrackMetadataCleaner.normalizeUnicode(t.artist.substringBefore(",")).lowercase()
            .replace(Regex("""[^a-zа-я0-9]"""), "")
        "${normArtist}__${normTitle}"
    }.entries
        .filter { it.key.length > 3 && it.value.size > 1 }
        .map { (key, list) ->
            val sorted = list.sortedByDescending { t ->
                val isDownloaded = if (t.source == TrackSource.DOWNLOADED) 100 else 0
                val hasArt = if (!t.artworkUri.isNullOrBlank()) 30 else 0
                val plays = t.playCount.coerceAtMost(50)
                val dur = (t.durationMs / 10000L).toInt().coerceAtMost(40)
                isDownloaded + hasArt + plays + dur
            }
            DuplicateGroup(
                key = key,
                title = sorted.first().title,
                artist = sorted.first().artist,
                bestTrack = sorted.first(),
                copies = sorted
            )
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateCleanerSheet(
    allTracks: List<TrackEntity>,
    onDeleteTrack: (TrackEntity) -> Unit,
    onDeleteAllDuplicates: (List<TrackEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val groups = remember(allTracks) { findDuplicateTrackGroups(allTracks) }
    val redundantTracks = remember(groups) {
        groups.flatMap { g -> g.copies.filter { it.id != g.bestTrack.id } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171821)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Поиск дубликатов", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                    Text(
                        text = if (groups.isEmpty()) "Дубликатов не найдено — библиотека чистая!"
                        else "Найдено групп: ${groups.size} • Лишних копий: ${redundantTracks.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (groups.isEmpty()) SpotifyGreen else SpotifyTextSecondary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (redundantTracks.isNotEmpty()) {
                Button(
                    onClick = {
                        onDeleteAllDuplicates(redundantTracks)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Удалить все дубликаты (${redundantTracks.size})", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
            }

            if (groups.isEmpty()) {
                VibeGlassCard(cornerRadius = 16.dp) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Все треки в вашей медиатеке уникальны.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpotifyTextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(groups, key = { it.key }) { group ->
                        VibeGlassCard(cornerRadius = 16.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${group.artist} — ${group.title}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                group.copies.forEach { copy ->
                                    val isBest = copy.id == group.bestTrack.id
                                    val ext = copy.filePath.takeIf { it.isNotBlank() }?.let { File(it).extension.uppercase() } ?: "AUDIO"
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isBest) SpotifyGreen.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
                                            .border(
                                                1.dp,
                                                if (isBest) SpotifyGreen.copy(alpha = 0.35f) else Color.Transparent,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isBest) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "$ext • ${formatDuration(copy.durationMs)} • ${copy.playCount} просл.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isBest) SpotifyGreen else SpotifyTextPrimary
                                            )
                                            Text(
                                                text = if (isBest) "Рекомендуем оставить" else copy.filePath.substringAfterLast('/'),
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                                                color = SpotifyTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!isBest) {
                                            IconButton(
                                                onClick = { onDeleteTrack(copy) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = Color(0xFFFF7070), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
