package com.vibemusic.app.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.player.AudioTechInfo
import com.vibemusic.app.player.AudioTechInspector
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackInfoSheet(
    track: TrackEntity,
    initialTechInfo: AudioTechInfo? = null,
    onEditMetadata: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var techInfo by remember(track.uri, initialTechInfo) { mutableStateOf(initialTechInfo) }

    LaunchedEffect(track.uri) {
        if (techInfo == null) {
            techInfo = AudioTechInspector.inspect(context, track)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171821)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(
                    artworkUri = track.artworkUri,
                    contentDescription = track.title,
                    size = 64.dp,
                    cornerRadius = 14.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpotifyGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (track.album.isNotBlank()) {
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.labelMedium,
                            color = SpotifyTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            VibeGlassCard(cornerRadius = 16.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Аудио-характеристики", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                    SpecRow("Формат", techInfo?.formatLabel ?: "...")
                    SpecRow("Битрейт", techInfo?.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" } ?: "Поток / авто")
                    SpecRow("Частота", techInfo?.sampleRateHz?.takeIf { it > 0 }?.let { "${it} Hz" } ?: "44100 Hz")
                    SpecRow("Размер файла", techInfo?.fileSizeMb?.takeIf { it > 0f }?.let { String.format("%.2f МБ", it) } ?: "В памяти / сети")
                }
            }

            VibeGlassCard(cornerRadius = 16.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Ваша статистика по треку", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                    SpecRow("Прослушиваний", "${track.playCount}")
                    SpecRow("Общее время", formatDuration(track.totalListenMs))
                    SpecRow("Пропусков", "${track.skipCount}")
                    if (track.addedAt > 0L) {
                        val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(track.addedAt))
                        SpecRow("Добавлен", dateStr)
                    }
                    if (track.filePath.isNotBlank()) {
                        Text(
                            text = "Путь: ${track.filePath}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SpotifyTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        runCatching {
                            val file = track.filePath.takeIf { it.isNotBlank() }?.let(::File)
                            if (file != null && file.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/*"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Поделиться треком"))
                            } else {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "${track.artist} — ${track.title} (VibeMusic)")
                                }
                                context.startActivity(Intent.createChooser(intent, "Поделиться треком"))
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Поделиться", fontWeight = FontWeight.Bold)
                }
                if (track.id > 0) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onEditMetadata()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Теги", color = SpotifyTextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SpotifyTextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = SpotifyTextPrimary)
    }
}
