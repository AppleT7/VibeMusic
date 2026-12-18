package com.vibemusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TravelPackSheet(
    allTracks: List<TrackEntity>,
    favoriteTracks: List<TrackEntity>,
    travelStatus: String?,
    onPrepareFlightPack: () -> Unit,
    onDismiss: () -> Unit
) {
    val withLocalAudio = allTracks.count { t ->
        t.uri.startsWith("content://") || (t.filePath.isNotBlank() && File(t.filePath).exists())
    }
    val withLocalCovers = allTracks.count { t ->
        !t.artworkUri.isNullOrBlank() && !t.artworkUri.startsWith("http", ignoreCase = true)
    }
    val withLyrics = allTracks.count { !it.lyrics.isNullOrBlank() }
    val readinessPct = if (allTracks.isEmpty()) 100 else ((withLocalAudio * 100) / allTracks.size).coerceIn(0, 100)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FlightTakeoff, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Подготовка к поездке", style = MaterialTheme.typography.titleLarge)
                    Text("Полная готовность к полёту и офлайну без сети", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SpotifyCard)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Готовность треков офлайн", style = MaterialTheme.typography.titleMedium)
                    Text("$readinessPct%", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { readinessPct / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = SpotifyGreen,
                    trackColor = Color(0xFF2E2E2E)
                )
                Text("Всего треков: ${allTracks.size} • В «Любимом»: ${favoriteTracks.size}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                Text("Локальных обложек: $withLocalCovers / ${allTracks.size}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                Text("Текстов песен в кэше: $withLyrics / ${allTracks.size}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
            }

            Spacer(Modifier.height(14.dp))

            if (travelStatus != null) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = SpotifyGreen
                )
                Spacer(Modifier.height(8.dp))
                Text(travelStatus, style = MaterialTheme.typography.bodyMedium, color = SpotifyGreen)
                Spacer(Modifier.height(12.dp))
            } else if (withLocalCovers == allTracks.size && readinessPct == 100 && withLyrics > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Все обложки и файлы готовы. Можно догрузить тексты песен!", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
                }
            }

            Button(
                onClick = onPrepareFlightPack,
                enabled = travelStatus == null,
                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (travelStatus != null) "Идёт подготовка..." else "Кэшировать обложки и тексты в офлайн",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
