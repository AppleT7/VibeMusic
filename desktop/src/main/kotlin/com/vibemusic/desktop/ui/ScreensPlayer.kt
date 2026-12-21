package com.vibemusic.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.VibePalette

@Composable
fun PlayerScreen(c: AppController, pal: VibePalette) {
    val state by c.audio.state.collectAsState()
    val hasTrack = state.currentUri != null || c.resolvingId != null
    val visualizerConfig = c.visualizerConfig.normalized()

    Box(Modifier.fillMaxSize()) {
        if (visualizerConfig.placement == "FULL_BACKGROUND") {
            StudioVisualizerCanvas(
                config = visualizerConfig,
                pal = pal,
                isPlaying = state.isPlaying,
                modifier = Modifier.fillMaxSize(),
                coverSource = state.currentArtwork
            )
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ActionButton("← Назад", pal) { c.navigate("home") }
                Spacer(Modifier.weight(1f))
                Text("СЕЙЧАС ИГРАЕТ", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                ActionButton("Оформление", pal) { c.navigate("custom") }
            }

            when (visualizerConfig.placement) {
                "BELOW_COVER" -> StudioVisualizerCanvas(
                    config = visualizerConfig,
                    pal = pal,
                    isPlaying = state.isPlaying,
                    modifier = Modifier.fillMaxWidth().height(visualizerConfig.heightDp.dp),
                    coverSource = state.currentArtwork
                )
                "BEHIND_COVER", "AROUND_COVER" -> Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                    StudioVisualizerCanvas(
                        config = visualizerConfig,
                        pal = pal,
                        isPlaying = state.isPlaying,
                        modifier = Modifier.fillMaxSize(),
                        coverSource = state.currentArtwork
                    )
                    Artwork(
                        source = state.currentArtwork,
                        size = 248.dp,
                        pal = pal,
                        cornerRadius = 22.dp
                    )
                }
            }

            if (visualizerConfig.placement != "BEHIND_COVER" && visualizerConfig.placement != "AROUND_COVER") {
                Artwork(
                    source = state.currentArtwork,
                    size = 248.dp,
                    pal = pal,
                    cornerRadius = 22.dp
                )
            }

            Text(
                text = state.currentTitle.ifBlank { if (c.resolvingId != null) "Подготавливаем трек…" else "Ничего не играет" },
                color = pal.textColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = state.currentArtist.ifBlank { "Выберите трек из библиотеки или поиска" },
                color = pal.textColor.copy(alpha = 0.62f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionButton("Предыдущий", pal, enabled = c.queue.isNotEmpty()) { c.previous() }
                Spacer(Modifier.width(10.dp))
                ActionButton(
                    if (state.isPlaying) "Пауза" else "Воспроизвести",
                    pal,
                    primary = true,
                    enabled = hasTrack
                ) { c.togglePlay() }
                Spacer(Modifier.width(10.dp))
                ActionButton("Следующий", pal, enabled = c.queue.isNotEmpty()) { c.next() }
            }

            Row(
                Modifier.fillMaxWidth(0.65f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Громкость", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp)
                Slider(
                    value = state.volume.toFloat().coerceIn(0f, 100f),
                    onValueChange = { c.setVolume(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                )
                Text("${state.volume}%", color = pal.textColor, fontSize = 12.sp)
            }
        }
    }
}
