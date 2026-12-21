package com.vibemusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.DesktopRepeatMode
import com.vibemusic.desktop.core.VibePalette

@Composable
fun PlayerScreen(c: AppController, pal: VibePalette) {
    val state by c.audio.state.collectAsState()
    val hasTrack = state.currentUri != null || c.resolvingId != null
    val visualizerConfig = c.visualizerConfig.normalized()
    val currentItem = c.queue.getOrNull(c.queueIndex)
    var dragPos by remember { mutableStateOf<Float?>(null) }
    var showQueue by remember { mutableStateOf(false) }

    val duration = state.durationMs.coerceAtLeast(0L)
    val position = (dragPos?.toLong() ?: state.positionMs).coerceIn(0L, duration.coerceAtLeast(1L))
    val playScale = pal.buttonScale.coerceIn(0.75f, 1.35f)
    val isFav = currentItem != null && c.isFavorite(currentItem.id)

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
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ActionButton("← Назад", pal) { c.navigate("home") }
                Spacer(Modifier.weight(1f))
                Text("СЕЙЧАС ИГРАЕТ", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionButton("Звуки", pal, primary = c.ambientVolumes.values.any { it > 0.01f }) {
                        c.showAmbientDialog = true
                    }
                    ActionButton("Скачать", pal, enabled = currentItem != null) { c.downloadCurrentTrack() }
                    ActionButton("Оформление", pal) { c.navigate("custom") }
                }
            }

            // Visualizer & Cover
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
                    Artwork(source = state.currentArtwork, size = 244.dp, pal = pal, cornerRadius = 22.dp)
                }
            }

            if (visualizerConfig.placement != "BEHIND_COVER" && visualizerConfig.placement != "AROUND_COVER") {
                Artwork(source = state.currentArtwork, size = 244.dp, pal = pal, cornerRadius = 22.dp)
            }

            // Track Info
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

            // Interactive Seekbar
            Column(Modifier.fillMaxWidth(0.76f)) {
                Slider(
                    value = position.toFloat(),
                    onValueChange = { dragPos = it },
                    onValueChangeFinished = {
                        dragPos?.let { c.audio.seekTo(it.toLong()) }
                        dragPos = null
                    },
                    enabled = duration > 0L && state.currentUri != null,
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = pal.accentColor,
                        activeTrackColor = pal.accentColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatMs(position), color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp)
                    Text(formatMs(duration), color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp)
                }
            }

            // Main Transport Controls
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { c.toggleShuffle() }, enabled = c.queue.size > 1) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "Перемешать",
                        tint = if (c.shuffle) pal.accentColor else pal.textColor.copy(alpha = 0.65f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { c.previous() }, enabled = c.queue.isNotEmpty()) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Предыдущий", tint = pal.textColor, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size((58 * playScale).dp)
                        .clip(RoundedCornerShape(50))
                        .background(pal.accentColor)
                        .clickable(enabled = hasTrack) { c.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    if (c.resolvingId != null) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = Color.Black)
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Пауза" else "Играть",
                            tint = Color.Black,
                            modifier = Modifier.size((30 * playScale).dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                IconButton(onClick = { c.next() }, enabled = c.queue.isNotEmpty()) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Следующий", tint = pal.textColor, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { c.cycleRepeat() }, enabled = c.queue.isNotEmpty()) {
                    Icon(
                        if (c.repeatMode == DesktopRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Повтор",
                        tint = if (c.repeatMode == DesktopRepeatMode.OFF) pal.textColor.copy(alpha = 0.55f) else pal.accentColor
                    )
                }
            }

            // Customizable Dock Actions
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionButton(if (isFav) "♥ В избранном" else "♡ В избранное", pal, primary = isFav, enabled = currentItem != null) {
                    currentItem?.let { c.toggleFavorite(it) }
                }
                val actions = pal.dockActions.ifEmpty { listOf("LYRICS", "SPEED", "EQUALIZER", "SLEEP", "QUEUE") }
                actions.forEach { key ->
                    when (key) {
                        "LYRICS" -> ActionButton(if (c.showLyrics) "Скрыть текст" else "Текст", pal, primary = c.showLyrics, enabled = hasTrack) {
                            if (c.showLyrics) c.showLyrics = false else c.loadLyrics()
                        }
                        "SPEED" -> ActionButton("${"%.2f".format(state.rate).trimEnd('0').trimEnd('.')}×", pal) {
                            val seq = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                            val next = seq.firstOrNull { it > state.rate + 0.01f } ?: seq.first()
                            c.setRate(next)
                        }
                        "EQUALIZER" -> ActionButton("EQ", pal, primary = c.settings.eqEnabled) {
                            c.navigate("custom")
                        }
                        "SLEEP" -> ActionButton(
                            when {
                                c.sleepTimerStopAtEndOfTrack -> "До конца"
                                c.sleepTimerMinutes > 0 -> "Сон ${c.sleepTimerMinutes}м"
                                else -> "Сон"
                            },
                            pal,
                            primary = c.sleepTimerMinutes > 0 || c.sleepTimerStopAtEndOfTrack
                        ) { c.cycleSleepTimer() }
                        "AMBIENT" -> ActionButton("Фон", pal, primary = c.ambientVolumes.values.any { it > 0.01f }) {
                            c.showAmbientDialog = true
                        }
                        "DOWNLOAD" -> ActionButton("Скачать", pal, enabled = currentItem != null) {
                            c.downloadCurrentTrack()
                        }
                        "QUEUE", "MORE" -> ActionButton("Очередь (${c.queue.size})", pal, primary = showQueue, enabled = c.queue.isNotEmpty()) {
                            showQueue = !showQueue
                        }
                    }
                }
            }

            // Volume
            Row(
                Modifier.fillMaxWidth(0.55f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Громкость", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp)
                Slider(
                    value = state.volume.toFloat().coerceIn(0f, 100f),
                    onValueChange = { c.setVolume(it.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                )
                Text("${state.volume}%", color = pal.textColor, fontSize = 12.sp)
            }

            // Inline Lyrics Panel
            if (c.showLyrics) {
                GlassCard(pal, Modifier.fillMaxWidth(0.84f), pal.cardRadius.dp) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Текст песни", pal)
                            ActionButton("Закрыть", pal) { c.showLyrics = false }
                        }
                        when {
                            c.lyricsLoading -> Text("Загружаем текст…", color = pal.textColor.copy(alpha = 0.65f), fontSize = 13.sp)
                            c.lyricsError.isNotBlank() -> Text(c.lyricsError, color = Color(0xFFF87171), fontSize = 13.sp)
                            c.lyricsText.isNotBlank() -> Text(c.lyricsText, color = pal.textColor.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 22.sp)
                            else -> Text("Текст не найден.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                    }
                }
            }

            // Inline Queue Panel
            if (showQueue && c.queue.isNotEmpty()) {
                GlassCard(pal, Modifier.fillMaxWidth(0.84f), pal.cardRadius.dp) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Очередь (${c.queue.size})", pal)
                            ActionButton("Скрыть", pal) { showQueue = false }
                        }
                        c.queue.take(30).forEachIndexed { idx, item ->
                            val isCurrent = idx == c.queueIndex
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) pal.accentColor.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable { c.playFromQueue(idx) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}", color = if (isCurrent) pal.accentColor else pal.textColor.copy(alpha = 0.45f), fontSize = 11.sp, modifier = Modifier.width(26.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, color = if (isCurrent) pal.accentColor else pal.textColor, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.artist, color = pal.textColor.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (!isCurrent) {
                                    TextButtonLite("✕", pal) { c.removeQueueItem(idx) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextButtonLite(label: String, pal: VibePalette, onClick: () -> Unit) {
    Text(
        label,
        color = pal.textColor.copy(alpha = 0.55f),
        fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)
    )
}
