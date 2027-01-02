package com.vibemusic.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.DesktopAudioFxMode
import com.vibemusic.desktop.core.DesktopQuoteCardRenderer
import com.vibemusic.desktop.core.DesktopRepeatMode
import com.vibemusic.desktop.core.PlayerLayoutStyle
import com.vibemusic.desktop.core.SeekbarStyle
import com.vibemusic.desktop.core.VibePalette

@Composable
fun PlayerSeekbar(
    positionMs: Long,
    durationMs: Long,
    style: SeekbarStyle,
    pal: VibePalette,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragPos by remember { mutableStateOf<Float?>(null) }
    val safeDur = durationMs.coerceAtLeast(1L)
    val pos = (dragPos?.toLong() ?: positionMs).coerceIn(0L, safeDur)
    val fraction = if (durationMs > 0L) (pos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f

    Column(modifier.fillMaxWidth()) {
        when (style) {
            SeekbarStyle.SLIDER -> Slider(
                value = pos.toFloat(),
                onValueChange = { dragPos = it },
                onValueChangeFinished = {
                    dragPos?.let { onSeek(it.toLong()) }
                    dragPos = null
                },
                enabled = enabled,
                valueRange = 0f..safeDur.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = pal.accentColor,
                    activeTrackColor = pal.accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
            SeekbarStyle.WAVEFORM -> {
                val waveHeights = remember {
                    listOf(
                        0.28f, 0.52f, 0.40f, 0.78f, 0.46f, 0.65f, 0.34f, 0.90f, 0.60f, 0.42f,
                        0.72f, 0.38f, 0.58f, 0.84f, 0.48f, 0.32f, 0.68f, 0.50f, 0.80f, 0.44f,
                        0.55f, 0.30f, 0.70f, 0.52f, 0.88f, 0.36f, 0.62f, 0.48f, 0.76f, 0.40f,
                        0.58f, 0.82f, 0.45f, 0.34f, 0.66f, 0.50f, 0.74f, 0.38f, 0.60f, 0.44f,
                        0.52f, 0.30f, 0.46f, 0.25f
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .pointerInput(enabled, durationMs) {
                            if (!enabled) return@pointerInput
                            detectTapGestures { offset ->
                                val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onSeek((f * durationMs).toLong())
                            }
                        }
                        .pointerInput(enabled, durationMs) {
                            if (!enabled) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    dragPos?.let { onSeek(it.toLong()) }
                                    dragPos = null
                                }
                            ) { change, _ ->
                                change.consume()
                                val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragPos = f * durationMs
                            }
                        }
                ) {
                    val count = waveHeights.size
                    val gap = 3.dp.toPx()
                    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                    for (i in 0 until count) {
                        val played = i.toFloat() / count <= fraction
                        val h = (size.height * waveHeights[i]).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(
                            color = if (played) pal.accentColor else Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
            }
            SeekbarStyle.NEON -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(enabled, durationMs) {
                            if (!enabled) return@pointerInput
                            detectTapGestures { offset ->
                                val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onSeek((f * durationMs).toLong())
                            }
                        }
                        .pointerInput(enabled, durationMs) {
                            if (!enabled) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    dragPos?.let { onSeek(it.toLong()) }
                                    dragPos = null
                                }
                            ) { change, _ ->
                                change.consume()
                                val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragPos = f * durationMs
                            }
                        }
                ) {
                    val cy = size.height / 2f
                    val trackH = 6.dp.toPx()
                    drawRoundRect(Color.White.copy(alpha = 0.14f), Offset(0f, cy - trackH / 2f), Size(size.width, trackH), CornerRadius(trackH, trackH))
                    val activeW = size.width * fraction
                    if (activeW > 1f) {
                        drawRoundRect(pal.accentColor.copy(alpha = 0.28f), Offset(0f, cy - trackH * 1.4f), Size(activeW, trackH * 2.8f), CornerRadius(trackH * 2f, trackH * 2f))
                        drawRoundRect(pal.accentColor, Offset(0f, cy - trackH / 2f), Size(activeW, trackH), CornerRadius(trackH, trackH))
                        drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(activeW, cy))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMs(pos), color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp)
            Text(formatMs(durationMs), color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp)
        }
    }
}

@Composable
fun PlayerScreen(c: AppController, pal: VibePalette) {
    val state by c.audio.state.collectAsState()
    if (pal.playerLayout == PlayerLayoutStyle.CUSTOM_HUD) {
        DesktopCustomHudPlayer(c, pal, state) { c.showHudEditor = true }
        return
    }

    val hasTrack = state.currentUri != null || c.resolvingId != null
    val visualizerConfig = c.visualizerConfig.normalized()
    val currentItem = c.queue.getOrNull(c.queueIndex)
    var showQueue by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var saveQueueName by remember { mutableStateOf("") }
    var showQuoteCardDialog by remember { mutableStateOf(false) }

    val duration = state.durationMs.coerceAtLeast(0L)
    val playScale = pal.buttonScale.coerceIn(0.75f, 1.35f)
    val isFav = currentItem != null && c.isFavorite(currentItem)
    val isVinyl = pal.playerLayout == PlayerLayoutStyle.VINYL
    val isMinimal = pal.playerLayout == PlayerLayoutStyle.MINIMAL
    val isFullscreen = pal.playerLayout == PlayerLayoutStyle.FULLSCREEN

    val vinylTransition = rememberInfiniteTransition(label = "vinyl")
    val vinylAngle by vinylTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 12000, easing = LinearEasing)),
        label = "vinylAngle"
    )
    val dominant = remember(state.currentArtwork) { ArtworkCache.dominantColor(state.currentArtwork) } ?: pal.accentColor

    Box(Modifier.fillMaxSize()) {
        if (isFullscreen) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(dominant.copy(alpha = 0.42f), pal.bgColor, pal.bgColor))
                )
            )
        }
        if (visualizerConfig.placement == "FULL_BACKGROUND" && !isMinimal) {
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
                    ActionButton("HUD", pal) { c.showHudEditor = true }
                    ActionButton("Оформление", pal) { c.navigate("custom") }
                }
            }

            // Cover / Vinyl + Visualizer
            val coverContent: @Composable () -> Unit = {
                if (isVinyl) {
                    Box(
                        modifier = Modifier
                            .size(258.dp)
                            .graphicsLayer { rotationZ = if (state.isPlaying) vinylAngle else 0f }
                            .clip(CircleShape)
                            .background(Color(0xFF141416)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            for (r in listOf(0.46f, 0.40f, 0.34f, 0.28f)) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.06f),
                                    radius = size.minDimension * r,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f)
                                )
                            }
                        }
                        Artwork(source = state.currentArtwork, size = 114.dp, pal = pal, cornerRadius = 57.dp)
                        Box(Modifier.size(16.dp).clip(CircleShape).background(Color.Black))
                    }
                } else {
                    Artwork(source = state.currentArtwork, size = if (isMinimal) 208.dp else 248.dp, pal = pal, cornerRadius = 22.dp)
                }
            }

            if (!isMinimal) {
                when (visualizerConfig.placement) {
                    "BELOW_COVER" -> {
                        coverContent()
                        StudioVisualizerCanvas(
                            config = visualizerConfig,
                            pal = pal,
                            isPlaying = state.isPlaying,
                            modifier = Modifier.fillMaxWidth(0.76f).height(visualizerConfig.heightDp.dp),
                            coverSource = state.currentArtwork
                        )
                    }
                    "BEHIND_COVER", "AROUND_COVER" -> Box(Modifier.size(308.dp), contentAlignment = Alignment.Center) {
                        StudioVisualizerCanvas(
                            config = visualizerConfig,
                            pal = pal,
                            isPlaying = state.isPlaying,
                            modifier = Modifier.fillMaxSize(),
                            coverSource = state.currentArtwork
                        )
                        coverContent()
                    }
                    else -> coverContent()
                }
            } else {
                coverContent()
            }

            // Track Info (clickable artist -> ArtistDetailScreen)
            Text(
                text = state.currentTitle.ifBlank { if (c.resolvingId != null) "Подготавливаем трек…" else "Ничего не играет" },
                color = pal.textColor,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (state.currentArtist.isNotBlank()) {
                ClickableArtistsText(
                    rawArtist = state.currentArtist,
                    color = pal.accentColor.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    onArtistClick = { c.openSingleArtist(it) }
                )
            } else {
                Text(
                    text = "Выберите трек из библиотеки или поиска",
                    color = pal.accentColor.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Real Interactive Seekbar (SLIDER / WAVEFORM / NEON)
            PlayerSeekbar(
                positionMs = state.positionMs,
                durationMs = duration,
                style = pal.seekbar,
                pal = pal,
                enabled = duration > 0L && state.currentUri != null,
                onSeek = { c.audio.seekTo(it) },
                modifier = Modifier.fillMaxWidth(0.76f)
            )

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
                ActionButton("Радио", pal, enabled = currentItem != null) {
                    currentItem?.let { c.startTrackRadio(it) }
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
                        "EQUALIZER" -> ActionButton("EQ", pal, primary = c.settings.eqEnabled) { c.navigate("custom") }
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

            // Audio FX Studio Strip (Normal / Slowed / Nightcore / Bass+ / Vocal / 1.5x)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopAudioFxMode.entries.forEach { fx ->
                    val selected = c.activeAudioFxMode == fx
                    ActionButton(fx.label, pal, primary = selected) {
                        c.applyAudioFxMode(fx)
                    }
                }
            }

            // Volume + Mute
            Row(
                Modifier.fillMaxWidth(0.55f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionButton(if (state.volume == 0) "Звук ✕" else "Звук", pal) { c.toggleMute() }
                Slider(
                    value = state.volume.toFloat().coerceIn(0f, 100f),
                    onValueChange = { c.setVolume(it.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                )
                Text("${state.volume}%", color = pal.textColor, fontSize = 12.sp, modifier = Modifier.width(38.dp))
            }

            // Inline Synced Karaoke Lyrics Panel
            if (c.showLyrics) {
                GlassCard(pal, Modifier.fillMaxWidth(0.84f), pal.cardRadius.dp) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle(if (c.lyricsSyncedLines.isNotEmpty()) "Синхронизированный текст" else "Текст песни", pal)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val canExportCard = c.lyricsSyncedLines.isNotEmpty() || c.lyricsText.isNotBlank()
                                ActionButton(
                                    when {
                                        c.lyricsTranslating -> "Перевод…"
                                        c.lyricsShowTranslation -> "Оригинал"
                                        else -> "Перевести"
                                    },
                                    pal,
                                    primary = c.lyricsShowTranslation,
                                    enabled = canExportCard && !c.lyricsTranslating
                                ) {
                                    c.toggleLyricsTranslation()
                                }
                                ActionButton("Открытка", pal, enabled = canExportCard) {
                                    showQuoteCardDialog = true
                                }
                                ActionButton("Закрыть", pal) { c.showLyrics = false }
                            }
                        }
                        if (c.lyricsShowTranslation && c.lyricsTranslationError.isNotBlank()) {
                            Text(c.lyricsTranslationError, color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                        when {
                            c.lyricsLoading -> Text("Загружаем текст…", color = pal.textColor.copy(alpha = 0.65f), fontSize = 13.sp)
                            c.lyricsError.isNotBlank() -> Text(c.lyricsError, color = Color(0xFFF87171), fontSize = 13.sp)
                            c.lyricsSyncedLines.isNotEmpty() -> {
                                val activeIndex = c.lyricsSyncedLines.indexOfLast { state.positionMs >= it.timeMs }
                                c.lyricsSyncedLines.forEachIndexed { idx, line ->
                                    val isActive = idx == activeIndex
                                    val displayLine = if (c.lyricsShowTranslation) {
                                        c.lyricsTranslatedLines.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: line.text
                                    } else {
                                        line.text
                                    }
                                    Text(
                                        text = displayLine,
                                        color = if (isActive) pal.accentColor else pal.textColor.copy(alpha = if (idx < activeIndex) 0.42f else 0.72f),
                                        fontSize = if (isActive) 18.sp else 14.sp,
                                        fontWeight = if (isActive) FontWeight.Black else FontWeight.Medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isActive) pal.accentColor.copy(alpha = 0.12f) else Color.Transparent)
                                            .clickable { c.audio.seekTo(line.timeMs) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            c.lyricsText.isNotBlank() -> {
                                val plainDisplay = if (c.lyricsShowTranslation && c.lyricsTranslatedLines.isNotEmpty()) {
                                    c.lyricsTranslatedLines.joinToString("\n")
                                } else {
                                    c.lyricsText
                                }
                                Text(plainDisplay, color = pal.textColor.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 22.sp)
                            }
                            else -> Text("Текст не найден.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                    }
                }
            }

            // Upgraded Queue Panel (reorder, save as playlist, clear)
            if (showQueue && c.queue.isNotEmpty()) {
                GlassCard(pal, Modifier.fillMaxWidth(0.84f), pal.cardRadius.dp) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle("Очередь (${c.queue.size})", pal)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ActionButton("Сохранить в плейлист", pal) {
                                    saveQueueName = ""
                                    showSaveQueueDialog = true
                                }
                                ActionButton("Очистить", pal) { c.clearQueue() }
                                ActionButton("Скрыть", pal) { showQueue = false }
                            }
                        }
                        c.queue.take(50).forEachIndexed { idx, item ->
                            val isCurrent = idx == c.queueIndex
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) pal.accentColor.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable { c.playFromQueue(idx) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}", color = if (isCurrent) pal.accentColor else pal.textColor.copy(alpha = 0.45f), fontSize = 11.sp, modifier = Modifier.width(26.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, color = if (isCurrent) pal.accentColor else pal.textColor, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.artist, color = pal.textColor.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                FavoriteHeartButton(c.isFavorite(item), pal, size = 28.dp, iconSize = 15.dp) { c.toggleFavorite(item) }
                                if (idx > 0) TextButtonLite("↑", pal) { c.moveQueueItem(idx, idx - 1) }
                                if (idx < c.queue.lastIndex) TextButtonLite("↓", pal) { c.moveQueueItem(idx, idx + 1) }
                                if (!isCurrent) TextButtonLite("✕", pal) { c.removeQueueItem(idx) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuoteCardDialog) {
        val allLines = remember(c.lyricsSyncedLines, c.lyricsText) {
            if (c.lyricsSyncedLines.isNotEmpty()) c.lyricsSyncedLines.map { it.text.trim() }.filter { it.isNotEmpty() }
            else c.lyricsText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
        val activeStart = remember(allLines, state.positionMs) {
            if (c.lyricsSyncedLines.isNotEmpty()) c.lyricsSyncedLines.indexOfLast { state.positionMs >= it.timeMs }.coerceAtLeast(0)
            else 0
        }
        var selectedIndices by remember(showQuoteCardDialog) {
            mutableStateOf(
                (activeStart until (activeStart + 3).coerceAtMost(allLines.size)).toSet().ifEmpty { setOf(0) }
            )
        }
        data class QuoteTheme(val id: String, val label: String, val top: Int, val bot: Int, val accent: Int)
        val themes = remember(pal.accent) {
            listOf(
                QuoteTheme("vibe", "Vibe Dark", 0x0F172A, 0x090D16, (pal.accent and 0xFFFFFF).toInt()),
                QuoteTheme("neon", "Неон", 0x1E0B3A, 0x090D1F, 0xFF56B2),
                QuoteTheme("sunset", "Закат", 0x3B1518, 0x120A14, 0xFB923C),
                QuoteTheme("soundcloud", "SoundCloud", 0x2B1306, 0x0E0B0A, 0xFF5500),
                QuoteTheme("midnight", "Ночь", 0x0A192F, 0x020617, 0x38BDF8)
            )
        }
        var selectedTheme by remember(showQuoteCardDialog) { mutableStateOf(themes.first()) }
        val chosenQuote = selectedIndices.sorted().mapNotNull { allLines.getOrNull(it) }.joinToString("\n")

        AlertDialog(
            onDismissRequest = { showQuoteCardDialog = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Открытка с цитатой (1080×1350 PNG)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("Оформление карточки:", fontSize = 12.sp, color = pal.textColor.copy(alpha = 0.7f))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        themes.forEach { th ->
                            ActionButton(th.label, pal, primary = selectedTheme.id == th.id) { selectedTheme = th }
                        }
                    }
                    Text("Выберите до 4 строк (${selectedIndices.size}/4):", fontSize = 12.sp, color = pal.textColor.copy(alpha = 0.7f))
                    Column(
                        Modifier.fillMaxWidth().height(210.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        allLines.take(60).forEachIndexed { idx, line ->
                            val picked = idx in selectedIndices
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (picked) pal.accentColor.copy(alpha = 0.22f) else pal.surfaceColor.copy(alpha = 0.45f))
                                    .clickable {
                                        selectedIndices = if (picked) {
                                            if (selectedIndices.size > 1) selectedIndices - idx else selectedIndices
                                        } else if (selectedIndices.size < 4) {
                                            selectedIndices + idx
                                        } else {
                                            selectedIndices.drop(1).toSet() + idx
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line,
                                    color = if (picked) pal.accentColor else pal.textColor.copy(alpha = 0.85f),
                                    fontSize = 13.sp,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chosenQuote.isNotBlank(),
                    onClick = {
                        val safeTitle = state.currentTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").take(36).ifBlank { "quote" }
                        val defaultDir = java.io.File(System.getProperty("user.home"), "Pictures/VibeMusic")
                        val target = java.io.File(defaultDir, "quote_${safeTitle}_${selectedTheme.id}_${System.currentTimeMillis() / 1000}.png")
                        runCatching {
                            DesktopQuoteCardRenderer.exportPng(
                                outputFile = target,
                                quote = chosenQuote,
                                trackTitle = state.currentTitle,
                                artist = state.currentArtist,
                                accentHex = selectedTheme.accent,
                                bgTopHex = selectedTheme.top,
                                bgBottomHex = selectedTheme.bot
                            )
                        }.onSuccess { saved ->
                            c.notify("Открытка сохранена: ${saved.absolutePath}")
                        }.onFailure { err ->
                            c.notify("Не удалось сохранить открытку: ${err.message ?: "ошибка"}")
                        }
                        showQuoteCardDialog = false
                    }
                ) { Text("Сохранить PNG", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showQuoteCardDialog = false }) { Text("Закрыть") } }
        )
    }

    if (showSaveQueueDialog) {
        AlertDialog(
            onDismissRequest = { showSaveQueueDialog = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Сохранить очередь как плейлист") },
            text = {
                OutlinedTextField(
                    value = saveQueueName,
                    onValueChange = { saveQueueName = it },
                    label = { Text("Название плейлиста") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    c.saveQueueAsPlaylist(saveQueueName)
                    showSaveQueueDialog = false
                }) { Text("Сохранить", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showSaveQueueDialog = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun TextButtonLite(label: String, pal: VibePalette, onClick: () -> Unit) {
    Text(
        label,
        color = pal.textColor.copy(alpha = 0.6f),
        fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp)
    )
}
