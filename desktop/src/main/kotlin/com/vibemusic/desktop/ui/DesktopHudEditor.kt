package com.vibemusic.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.AudioState
import com.vibemusic.desktop.core.DESKTOP_HUD_ELEMENT_IDS
import com.vibemusic.desktop.core.DesktopHudConfig
import com.vibemusic.desktop.core.DesktopRepeatMode
import com.vibemusic.desktop.core.HudLayoutPayload
import com.vibemusic.desktop.core.PlayerLayoutStyle
import com.vibemusic.desktop.core.VibePalette
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DesktopCustomHudPlayer(
    c: AppController,
    pal: VibePalette,
    state: AudioState,
    onOpenEditor: () -> Unit
) {
    val layouts = remember(pal.hudLayouts) { DesktopHudConfig.normalize(pal.hudLayouts) }
    val currentItem = c.queue.getOrNull(c.queueIndex)
    val isFav = currentItem != null && c.isFavorite(currentItem.id)
    val duration = state.durationMs.coerceAtLeast(0L)
    val hasTrack = state.currentUri != null || c.resolvingId != null
    val density = LocalDensity.current

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionButton("← Назад", pal) { c.navigate("home") }
            Spacer(Modifier.weight(1f))
            ActionButton("Редактор HUD", pal, primary = true) { onOpenEditor() }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(16.dp)) {
            val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            DESKTOP_HUD_ELEMENT_IDS.forEach { id ->
                val cfg = layouts[id] ?: return@forEach
                if (!cfg.visible) return@forEach
                val estW = when (id) {
                    "SEEKBAR" -> 420.dp
                    "TITLE_ARTIST" -> 300.dp
                    "ARTWORK" -> 210.dp
                    "VISUALIZER_RING" -> 280.dp
                    else -> 88.dp
                }
                val estH = when (id) {
                    "ARTWORK" -> 210.dp
                    "VISUALIZER_RING" -> 120.dp
                    "SEEKBAR" -> 54.dp
                    "TITLE_ARTIST" -> 56.dp
                    "PLAY_PAUSE" -> 60.dp
                    else -> 40.dp
                }
                val xOff = (cfg.x * wPx - with(density) { estW.toPx() } / 2f).roundToInt()
                val yOff = (cfg.y * hPx - with(density) { estH.toPx() } / 2f).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(xOff, yOff) }
                        .width(estW)
                        .height(estH)
                        .scale(cfg.scale)
                        .alpha(cfg.alpha),
                    contentAlignment = Alignment.Center
                ) {
                    HudWidgetContent(
                        id = id,
                        c = c,
                        pal = pal,
                        state = state,
                        isFav = isFav,
                        duration = duration,
                        hasTrack = hasTrack,
                        interactive = true
                    )
                }
            }
        }
    }
}

@Composable
fun DesktopHudEditorOverlay(
    c: AppController,
    pal: VibePalette,
    onClose: () -> Unit
) {
    val state = c.audio.state.value
    var draft by remember(pal.hudLayouts) { mutableStateOf(DesktopHudConfig.normalize(pal.hudLayouts)) }
    var selectedId by remember { mutableStateOf("PLAY_PAUSE") }
    var draggingX by remember { mutableStateOf<Float?>(null) }
    var draggingY by remember { mutableStateOf<Float?>(null) }
    val density = LocalDensity.current
    val selectedCfg = draft[selectedId] ?: HudLayoutPayload()

    Box(Modifier.fillMaxSize().background(pal.bgColor.copy(alpha = 0.96f))) {
        Column(Modifier.fillMaxSize()) {
            // Top Toolbar
            Row(
                Modifier.fillMaxWidth().background(pal.surfaceColor).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Редактор HUD", color = pal.textColor, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Spacer(Modifier.weight(1f))
                DesktopHudConfig.presets.forEach { (name, preset) ->
                    ActionButton(name, pal) { draft = DesktopHudConfig.normalize(preset) }
                }
                ActionButton("Сброс", pal) { draft = DesktopHudConfig.defaultLayouts() }
                ActionButton("Отмена", pal) { onClose() }
                ActionButton("Сохранить", pal, primary = true) {
                    c.applyPalette(pal.copy(playerLayout = PlayerLayoutStyle.CUSTOM_HUD, hudLayouts = draft))
                    c.notify("Раскладка HUD сохранена")
                    onClose()
                }
            }

            Row(Modifier.fillMaxWidth().weight(1f)) {
                // Canvas
                BoxWithConstraints(Modifier.weight(1f).fillMaxSize().padding(18.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.28f))) {
                    val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                    // Grid & Magnetic center guides
                    Canvas(Modifier.fillMaxSize()) {
                        val stepX = size.width / 8f
                        val stepY = size.height / 8f
                        for (i in 1..7) {
                            drawLine(Color.White.copy(alpha = 0.05f), Offset(i * stepX, 0f), Offset(i * stepX, size.height), 1f)
                            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, i * stepY), Offset(size.width, i * stepY), 1f)
                        }
                        if (draggingX != null && abs(draggingX!! - 0.5f) < 0.025f) {
                            drawLine(pal.accentColor.copy(alpha = 0.85f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2f)
                        }
                        if (draggingY != null && abs(draggingY!! - 0.5f) < 0.025f) {
                            drawLine(pal.accentColor.copy(alpha = 0.85f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 2f)
                        }
                    }

                    DESKTOP_HUD_ELEMENT_IDS.forEach { id ->
                        val cfg = draft[id] ?: return@forEach
                        if (!cfg.visible) return@forEach
                        val isSelected = id == selectedId
                        val boxW = when (id) {
                            "SEEKBAR" -> 320.dp
                            "TITLE_ARTIST" -> 240.dp
                            "ARTWORK" -> 160.dp
                            "VISUALIZER_RING" -> 220.dp
                            else -> 88.dp
                        }
                        val boxH = when (id) {
                            "ARTWORK" -> 160.dp
                            "VISUALIZER_RING" -> 90.dp
                            "SEEKBAR" -> 48.dp
                            "TITLE_ARTIST" -> 48.dp
                            "PLAY_PAUSE" -> 54.dp
                            else -> 38.dp
                        }
                        val xOff = (cfg.x * wPx - with(density) { boxW.toPx() } / 2f).roundToInt()
                        val yOff = (cfg.y * hPx - with(density) { boxH.toPx() } / 2f).roundToInt()

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(xOff, yOff) }
                                .width(boxW)
                                .height(boxH)
                                .scale(cfg.scale)
                                .alpha(cfg.alpha)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) pal.accentColor.copy(alpha = 0.22f) else pal.cardColor.copy(alpha = 0.72f))
                                .border(if (isSelected) 2.dp else 1.dp, if (isSelected) pal.accentColor else Color.White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                                .clickable { selectedId = id }
                                .pointerInput(id, wPx, hPx) {
                                    detectDragGestures(
                                        onDragStart = { selectedId = id },
                                        onDragEnd = { draggingX = null; draggingY = null },
                                        onDragCancel = { draggingX = null; draggingY = null },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val cur = draft[id] ?: return@detectDragGestures
                                            var nx = (cur.x + dragAmount.x / wPx).coerceIn(0.06f, 0.94f)
                                            var ny = (cur.y + dragAmount.y / hPx).coerceIn(0.06f, 0.94f)
                                            if (abs(nx - 0.5f) < 0.015f) nx = 0.5f
                                            if (abs(ny - 0.5f) < 0.015f) ny = 0.5f
                                            draggingX = nx
                                            draggingY = ny
                                            draft = draft.toMutableMap().apply { put(id, cur.copy(x = nx, y = ny)) }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                DesktopHudConfig.elementLabels[id] ?: id,
                                color = if (isSelected) pal.accentColor else pal.textColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Inspector Sidebar
                Column(
                    Modifier.width(280.dp).fillMaxSize().background(pal.surfaceColor).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        DesktopHudConfig.elementLabels[selectedId] ?: selectedId,
                        color = pal.accentColor,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text("X: ${(selectedCfg.x * 100).roundToInt()}% • Y: ${(selectedCfg.y * 100).roundToInt()}%", color = pal.textColor.copy(alpha = 0.6f), fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Видимость", color = pal.textColor, fontSize = 12.sp)
                        Switch(
                            checked = selectedCfg.visible,
                            onCheckedChange = { vis ->
                                draft = draft.toMutableMap().apply { put(selectedId, selectedCfg.copy(visible = vis)) }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = pal.accentColor)
                        )
                    }
                    Text("Масштаб: ${(selectedCfg.scale * 100).roundToInt()}%", color = pal.textColor.copy(alpha = 0.78f), fontSize = 12.sp)
                    Slider(
                        value = selectedCfg.scale,
                        onValueChange = { s -> draft = draft.toMutableMap().apply { put(selectedId, selectedCfg.copy(scale = s)) } },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                    Text("Прозрачность: ${(selectedCfg.alpha * 100).roundToInt()}%", color = pal.textColor.copy(alpha = 0.78f), fontSize = 12.sp)
                    Slider(
                        value = selectedCfg.alpha,
                        onValueChange = { a -> draft = draft.toMutableMap().apply { put(selectedId, selectedCfg.copy(alpha = a)) } },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Элементы", color = pal.textColor.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DESKTOP_HUD_ELEMENT_IDS.forEach { id ->
                            val visible = draft[id]?.visible ?: true
                            ActionButton(
                                (if (visible) "" else "✕ ") + (DesktopHudConfig.elementLabels[id] ?: id),
                                pal,
                                primary = id == selectedId
                            ) { selectedId = id }
                        }
                    }
                    if (state.currentTitle.isNotBlank()) {
                        Spacer(Modifier.weight(1f))
                        Text("Трек: ${state.currentTitle}", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun HudWidgetContent(
    id: String,
    c: AppController,
    pal: VibePalette,
    state: AudioState,
    isFav: Boolean,
    duration: Long,
    hasTrack: Boolean,
    interactive: Boolean
) {
    when (id) {
        "VISUALIZER_RING" -> StudioVisualizerCanvas(
            config = c.visualizerConfig.normalized(),
            pal = pal,
            isPlaying = state.isPlaying,
            modifier = Modifier.fillMaxSize(),
            coverSource = state.currentArtwork
        )
        "ARTWORK" -> Artwork(state.currentArtwork, 196.dp, pal = pal, cornerRadius = 20.dp)
        "TITLE_ARTIST" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.currentTitle.ifBlank { "Ничего не играет" }, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (interactive && state.currentArtist.isNotBlank()) {
                ClickableArtistsText(
                    rawArtist = state.currentArtist,
                    color = pal.textColor.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    onArtistClick = { c.openSingleArtist(it) }
                )
            } else {
                Text(state.currentArtist.ifBlank { "—" }, color = pal.textColor.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        "FAVORITE_BTN" -> ActionButton(if (isFav) "♥" else "♡", pal, primary = isFav, enabled = interactive && c.queue.isNotEmpty()) {
            c.queue.getOrNull(c.queueIndex)?.let { c.toggleFavorite(it) }
        }
        "SEEKBAR" -> PlayerSeekbar(
            positionMs = state.positionMs,
            durationMs = duration,
            style = pal.seekbar,
            pal = pal,
            enabled = interactive && duration > 0L && state.currentUri != null,
            onSeek = { c.audio.seekTo(it) }
        )
        "SHUFFLE_BTN" -> Icon(
            Icons.Default.Shuffle, contentDescription = "Перемешать",
            tint = if (c.shuffle) pal.accentColor else pal.textColor.copy(alpha = 0.65f),
            modifier = Modifier.size(26.dp).clickable(enabled = interactive && c.queue.size > 1) { c.toggleShuffle() }
        )
        "PREV_BTN" -> Icon(
            Icons.Default.SkipPrevious, contentDescription = "Предыдущий",
            tint = pal.textColor,
            modifier = Modifier.size(30.dp).clickable(enabled = interactive && c.queue.isNotEmpty()) { c.previous() }
        )
        "PLAY_PAUSE" -> Box(
            modifier = Modifier.size(54.dp).clip(CircleShape).background(pal.accentColor).clickable(enabled = interactive && hasTrack) { c.togglePlay() },
            contentAlignment = Alignment.Center
        ) {
            Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(28.dp))
        }
        "NEXT_BTN" -> Icon(
            Icons.Default.SkipNext, contentDescription = "Следующий",
            tint = pal.textColor,
            modifier = Modifier.size(30.dp).clickable(enabled = interactive && c.queue.isNotEmpty()) { c.next() }
        )
        "REPEAT_BTN" -> Icon(
            if (c.repeatMode == DesktopRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
            contentDescription = "Повтор",
            tint = if (c.repeatMode == DesktopRepeatMode.OFF) pal.textColor.copy(alpha = 0.55f) else pal.accentColor,
            modifier = Modifier.size(26.dp).clickable(enabled = interactive && c.queue.isNotEmpty()) { c.cycleRepeat() }
        )
        "LYRICS_PILL" -> ActionButton("Текст", pal, primary = c.showLyrics, enabled = interactive && hasTrack) {
            if (c.showLyrics) c.showLyrics = false else c.loadLyrics()
        }
        "SPEED_BTN" -> ActionButton("${"%.2f".format(state.rate).trimEnd('0').trimEnd('.')}×", pal, enabled = interactive) {
            val seq = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
            c.setRate(seq.firstOrNull { it > state.rate + 0.01f } ?: seq.first())
        }
        "EQ_BTN" -> ActionButton("EQ", pal, primary = c.settings.eqEnabled, enabled = interactive) { c.navigate("custom") }
        "TIMER_BTN" -> ActionButton(if (c.sleepTimerMinutes > 0) "${c.sleepTimerMinutes}м" else "Сон", pal, primary = c.sleepTimerMinutes > 0 || c.sleepTimerStopAtEndOfTrack, enabled = interactive) { c.cycleSleepTimer() }
        "DOWNLOAD_BTN" -> ActionButton("↓", pal, enabled = interactive && c.queue.isNotEmpty()) { c.downloadCurrentTrack() }
        "AMBIENT_BTN" -> ActionButton("Фон", pal, primary = c.ambientVolumes.values.any { it > 0.01f }, enabled = interactive) { c.showAmbientDialog = true }
    }
}
