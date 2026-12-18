package com.vibemusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibemusic.app.player.AmbientSoundState
import com.vibemusic.app.player.AmbientSoundType
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientSoundSheet(
    state: AmbientSoundState,
    onSelectSound: (AmbientSoundType) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF171821)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Фоновые звуки (Микшер)", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Работает 100% офлайн поверх любого трека — для полётов, учёбы и сна",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyTextSecondary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val types = AmbientSoundType.entries
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                types.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { sound ->
                            val selected = state.type == sound
                            val icon = when (sound) {
                                AmbientSoundType.OFF -> Icons.Default.VolumeOff
                                AmbientSoundType.RAIN -> Icons.Default.WaterDrop
                                AmbientSoundType.VINYL -> Icons.Default.Album
                                AmbientSoundType.BROWN_NOISE -> Icons.Default.GraphicEq
                                AmbientSoundType.WIND -> Icons.Default.Air
                                AmbientSoundType.FIREPLACE -> Icons.Default.LocalFireDepartment
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .vibePressScale()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) SpotifyGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
                                    .border(
                                        1.dp,
                                        if (selected) SpotifyGreen else Color.White.copy(alpha = 0.09f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onSelectSound(sound) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SpotifyGreen else Color.White.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.Black else SpotifyTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sound.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) SpotifyGreen else SpotifyTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = sound.subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SpotifyTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Громкость фона", style = MaterialTheme.typography.titleMedium, color = SpotifyTextPrimary)
                Text("${(state.volume * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
            }
            Slider(
                value = state.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = SpotifyGreen,
                    activeTrackColor = SpotifyGreen
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
