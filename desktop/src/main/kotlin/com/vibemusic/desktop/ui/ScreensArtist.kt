package com.vibemusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.DesktopStatsAggregator
import com.vibemusic.desktop.core.VibePalette

@Composable
fun ArtistDetailScreen(c: AppController, pal: VibePalette) {
    val artistName = c.selectedArtist?.takeIf { it.isNotBlank() } ?: "Исполнитель"
    val targetKey = DesktopStatsAggregator.normalizeArtistKey(artistName)

    LaunchedEffect(artistName) {
        c.loadArtistOnline(artistName)
    }

    val matchingLocal = remember(c.library, targetKey) {
        c.library.filter { track ->
            DesktopStatsAggregator.splitArtists(track.artist, track.title)
                .any { DesktopStatsAggregator.normalizeArtistKey(it) == targetKey }
        }
    }
    val matchingFavs = remember(c.collection.favorites, targetKey) {
        c.collection.favorites.filter { rec ->
            DesktopStatsAggregator.splitArtists(rec.artist, rec.title)
                .any { DesktopStatsAggregator.normalizeArtistKey(it) == targetKey }
        }
    }
    val playCount = remember(c.collection.history, targetKey) {
        c.collection.history.count { rec ->
            DesktopStatsAggregator.splitArtists(rec.artist, rec.title)
                .any { DesktopStatsAggregator.normalizeArtistKey(it) == targetKey }
        }
    }
    val heroArtwork = remember(matchingLocal, matchingFavs, c.artistOnlineTracks) {
        matchingLocal.firstOrNull { !it.artworkPath.isNullOrBlank() }?.artworkPath
            ?: matchingFavs.firstOrNull { !it.artworkSource.isNullOrBlank() }?.artworkSource
            ?: c.artistOnlineTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Row(
                Modifier.fillMaxWidth().padding(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (!heroArtwork.isNullOrBlank()) {
                    Artwork(heroArtwork, 82.dp, pal = pal, cornerRadius = 41.dp)
                } else {
                    Box(
                        modifier = Modifier.size(82.dp).clip(CircleShape).background(pal.accentColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(artistName.take(1).uppercase(), color = pal.accentColor, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(artistName, color = pal.textColor, fontSize = 26.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "В медиатеке: ${matchingLocal.size} • В избранном: ${matchingFavs.size} • Прослушиваний: $playCount",
                        color = pal.textColor.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.size(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("← Назад", pal) { c.navigate("home") }
                        if (matchingLocal.isNotEmpty()) {
                            ActionButton("▶ Слушать все", pal, primary = true) {
                                c.playQueue(
                                    matchingLocal.map {
                                        PlayItem(it.id, it.title, it.artist, localPath = it.path, localArtworkPath = it.artworkPath, source = "Медиатека", durationMs = it.durationMs)
                                    },
                                    0
                                )
                            }
                        } else if (matchingFavs.isNotEmpty()) {
                            ActionButton("▶ Слушать избранное", pal, primary = true) {
                                c.playSavedQueue(matchingFavs)
                            }
                        }
                        ActionButton("Открыть в поиске", pal) {
                            c.onlineQuery = artistName
                            c.navigate("search")
                            c.searchOnline(artistName, false)
                        }
                    }
                }
            }
        }

        if (matchingLocal.isNotEmpty()) {
            GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    SectionTitle("В вашей медиатеке (${matchingLocal.size})", pal)
                    matchingLocal.forEach { track ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.03f))
                                .clickable { c.playLocalQueue(track) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(track.artworkPath, 42.dp, pal = pal, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ClickableArtistsText(
                                    rawArtist = track.artist,
                                    color = pal.textColor.copy(alpha = 0.58f),
                                    fontSize = 11.sp,
                                    onArtistClick = { c.openSingleArtist(it) },
                                    suffix = if (track.album.isNotBlank()) " • ${track.album}" else ""
                                )
                            }
                            if (track.durationMs > 0L) Text(formatMs(track.durationMs), color = pal.textColor.copy(alpha = 0.5f), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (matchingFavs.isNotEmpty()) {
            GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    SectionTitle("В избранном (${matchingFavs.size})", pal)
                    matchingFavs.forEach { rec ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.03f))
                                .clickable(enabled = rec.canReplay) { c.playSavedTrack(rec) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(rec.artworkSource, 42.dp, pal = pal, cornerRadius = 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rec.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ClickableArtistsText(
                                    rawArtist = rec.artist,
                                    color = pal.textColor.copy(alpha = 0.58f),
                                    fontSize = 11.sp,
                                    onArtistClick = { c.openSingleArtist(it) }
                                )
                            }
                            if (rec.canReplay) ActionButton("Слушать", pal) { c.playSavedTrack(rec) }
                        }
                    }
                }
            }
        }

        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(
                    if (c.artistOnlineLoading) "Треки онлайн…" else "Треки онлайн (${c.artistOnlineTracks.size})",
                    pal
                )
                when {
                    c.artistOnlineLoading -> {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = pal.accentColor, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Ищем треки «$artistName» на всех площадках…", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp)
                        }
                    }
                    c.artistOnlineTracks.isEmpty() -> {
                        Text(
                            "Онлайн-треки пока не найдены. Попробуйте найти треки в разделе «Поиск».",
                            color = pal.textColor.copy(alpha = 0.6f),
                            fontSize = 12.sp
                        )
                    }
                    else -> {
                        c.artistOnlineTracks.forEach { track ->
                            val isFav = c.isFavorite(track.id)
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.03f))
                                    .clickable { c.playOnline(track) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Artwork(track.artworkUrl, 44.dp, pal = pal, cornerRadius = 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    ClickableArtistsText(
                                        rawArtist = track.artist,
                                        color = pal.textColor.copy(alpha = 0.62f),
                                        fontSize = 11.sp,
                                        onArtistClick = { c.openSingleArtist(it) },
                                        suffix = if (track.source.isNotBlank()) " • ${track.source}" else ""
                                    )
                                }
                                if (track.durationMs > 0L) {
                                    Text(formatMs(track.durationMs), color = pal.textColor.copy(alpha = 0.5f), fontSize = 11.sp)
                                }
                                IconButton(onClick = { c.toggleFavorite(track) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = "Избранное",
                                        tint = if (isFav) pal.accentColor else pal.textColor.copy(alpha = 0.35f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { c.downloadOnline(track) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Download, contentDescription = "Скачать", tint = pal.textColor.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { c.playOnline(track) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = pal.accentColor, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
