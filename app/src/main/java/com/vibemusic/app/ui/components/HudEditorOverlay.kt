package com.vibemusic.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.prefs.HudElementLayout
import com.vibemusic.app.data.prefs.HudElements
import com.vibemusic.app.data.prefs.UserPreferencesState
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private fun hudEditorElementSize(id: String, unit: Dp): Pair<Dp, Dp> = when (id) {
    HudElements.ARTWORK -> {
        val s = unit * 0.38f
        s to s
    }
    HudElements.VISUALIZER_RING -> {
        val s = unit * 0.52f
        s to s
    }
    HudElements.TITLE_ARTIST -> (unit * 0.90f) to 56.dp
    HudElements.SEEKBAR -> (unit * 0.92f) to 54.dp
    HudElements.PLAY_PAUSE -> 64.dp to 64.dp
    HudElements.LYRICS_PILL, HudElements.SPEED_BTN -> 108.dp to 40.dp
    else -> 46.dp to 46.dp
}

/**
 * Full-screen live custom HUD editor: 16 draggable elements over a snap grid,
 * bottom inspector (size / opacity / visibility / grid snap), HUD presets and reset.
 * Works on a local draft and commits with [onSave].
 */
@Composable
fun HudEditorOverlay(
    prefs: UserPreferencesState,
    initialLayouts: Map<String, HudElementLayout> = prefs.hudLayouts,
    onSave: (Map<String, HudElementLayout>) -> Unit,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    val accent = Color(prefs.accentColorHex)
    val textColor = Color(prefs.textColorHex)
    val cardColor = Color(prefs.cardColorHex)
    val surfaceColor = Color(prefs.surfaceColorHex)

    var layouts by remember { mutableStateOf(HudElements.normalize(initialLayouts)) }
    var selectedId by remember { mutableStateOf(HudElements.ARTWORK) }
    var snapToGrid by remember { mutableStateOf(true) }
    var activePreset by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) { onDismiss() }

    fun updateSelected(transform: (HudElementLayout) -> HudElementLayout) {
        val id = selectedId
        val current = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
        layouts = layouts + (id to HudElements.clamp(transform(current)))
        activePreset = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(prefs.bgColorHex))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть редактор", tint = textColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Редактор HUD",
                    color = textColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
                Text(
                    text = "Перетаскивайте элементы • видимы ${layouts.values.count { it.visible }} из ${HudElements.allIds.size}",
                    color = textColor.copy(alpha = 0.6f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = {
                layouts = HudElements.normalize(emptyMap())
                selectedId = HudElements.ARTWORK
                activePreset = "classic"
                onNotify("Раскладка сброшена к значениям по умолчанию")
            }) {
                Text("Сброс", color = accent, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudElements.presets.forEach { preset ->
                FilterChip(
                    selected = activePreset == preset.key,
                    onClick = {
                        layouts = HudElements.presetLayouts(preset.key)
                        activePreset = preset.key
                        selectedId = HudElements.ARTWORK
                        onNotify("HUD-пресет: ${preset.name}")
                    },
                    label = { Text(preset.name, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent,
                        selectedLabelColor = Color.Black,
                        labelColor = textColor
                    )
                )
            }
            FilterChip(
                selected = snapToGrid,
                onClick = { snapToGrid = !snapToGrid },
                label = { Text(if (snapToGrid) "Сетка: вкл" else "Сетка: выкл", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent,
                    selectedLabelColor = Color.Black,
                    labelColor = textColor
                )
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            val density = LocalDensity.current
            val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val unit = (maxWidth - 20.dp).coerceIn(200.dp, 400.dp)

            if (snapToGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cols = 12
                    val rows = 16
                    val lineColor = Color.White.copy(alpha = 0.07f)
                    for (i in 1 until cols) {
                        val x = size.width * i / cols
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f)
                    }
                    for (j in 1 until rows) {
                        val y = size.height * j / rows
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
                    }
                }
            }

            HudElements.allIds.forEach { id ->
                val layout = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
                val (w, h) = hudEditorElementSize(id, unit)
                val wPx = with(density) { w.toPx() }
                val hPx = with(density) { h.toPx() }
                val selected = selectedId == id
                val borderColor = if (selected) accent else Color.White.copy(alpha = if (layout.visible) 0.18f else 0.32f)

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (layout.xFraction * maxW - wPx / 2f).roundToInt(),
                                (layout.yFraction * maxH - hPx / 2f).roundToInt()
                            )
                        }
                        .size(w, h)
                        .graphicsLayer {
                            scaleX = layout.scale
                            scaleY = layout.scale
                            alpha = if (layout.visible) layout.alpha else 0.32f
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
                        .pointerInput(id, snapToGrid, maxW, maxH) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                selectedId = id
                                activePreset = null
                                val startLayout = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
                                var totalDx = 0f
                                var totalDy = 0f
                                var moved = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val delta = change.positionChange()
                                    if (delta.x != 0f || delta.y != 0f) {
                                        change.consume()
                                        moved = true
                                        totalDx += delta.x
                                        totalDy += delta.y
                                        var nx = (startLayout.xFraction + totalDx / maxW).coerceIn(0f, 1f)
                                        var ny = (startLayout.yFraction + totalDy / maxH).coerceIn(0f, 1f)
                                        if (snapToGrid) {
                                            nx = (nx * 12f).roundToInt().coerceIn(0, 12) / 12f
                                            ny = (ny * 16f).roundToInt().coerceIn(0, 16) / 16f
                                        }
                                        layouts = layouts + (id to startLayout.copy(xFraction = nx, yFraction = ny))
                                    }
                                }
                                if (!moved) selectedId = id
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    HudEditorDemoElement(
                        id = id,
                        width = w,
                        height = h,
                        accent = accent,
                        textColor = textColor,
                        cardColor = cardColor,
                        surfaceColor = surfaceColor
                    )
                    if (!layout.visible) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "скрыт",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        val selectedLayout = layouts[selectedId] ?: HudElements.defaultLayouts.getValue(selectedId)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(Color(0xFF16161C))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Элемент: ${HudElements.labels[selectedId] ?: selectedId}",
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "x ${"%.2f".format(selectedLayout.xFraction)} • y ${"%.2f".format(selectedLayout.yFraction)}",
                    color = textColor.copy(alpha = 0.55f),
                    fontSize = 11.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Размер", color = textColor.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("${(selectedLayout.scale * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = selectedLayout.scale.coerceIn(0.4f, 2.5f),
                onValueChange = { value -> updateSelected { it.copy(scale = value) } },
                valueRange = 0.4f..2.5f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Прозрачность", color = textColor.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("${(selectedLayout.alpha * 100).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = selectedLayout.alpha.coerceIn(0.05f, 1f),
                onValueChange = { value -> updateSelected { it.copy(alpha = value) } },
                valueRange = 0.05f..1f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Привязать к сетке (12×16)",
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = snapToGrid,
                    onCheckedChange = { snapToGrid = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = accent
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { updateSelected { it.copy(visible = !it.visible) } },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (selectedLayout.visible) "Скрыть" else "Показать",
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = {
                        layouts = HudElements.normalize(emptyMap())
                        selectedId = HudElements.ARTWORK
                        activePreset = "classic"
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Сброс", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Отмена", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onSave(HudElements.normalize(layouts)) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
                ) {
                    Text("Сохранить", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HudEditorDemoElement(
    id: String,
    width: Dp,
    height: Dp,
    accent: Color,
    textColor: Color,
    cardColor: Color,
    surfaceColor: Color
) {
    when (id) {
        HudElements.ARTWORK -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.9f), cardColor, Color(0xFF101014))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(width * 0.34f)
                )
            }
        }
        HudElements.VISUALIZER_RING -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension * 0.42f
                drawCircle(
                    color = accent.copy(alpha = 0.16f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.dp.toPx())
                )
                drawArc(
                    color = accent.copy(alpha = 0.85f),
                    startAngle = -90f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
                val ticks = 28
                for (i in 0 until ticks) {
                    val angle = (2.0 * Math.PI * i) / ticks
                    val amp = 0.06f + 0.12f * ((i * 37) % 11) / 11f
                    val r1 = radius * 1.02f
                    val r2 = radius * (1.02f + amp)
                    drawLine(
                        color = accent.copy(alpha = 0.75f),
                        start = Offset(cx + cos(angle).toFloat() * r1, cy + sin(angle).toFloat() * r1),
                        end = Offset(cx + cos(angle).toFloat() * r2, cy + sin(angle).toFloat() * r2),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        HudElements.TITLE_ARTIST -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = "VibeMusic HUD",
                    color = textColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Демо-трек • перетащите элемент",
                    color = textColor.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        HudElements.SEEKBAR -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accent)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("0:42", color = textColor.copy(alpha = 0.62f), fontSize = 10.sp)
                    Text("2:00", color = textColor.copy(alpha = 0.62f), fontSize = 10.sp)
                }
            }
        }
        HudElements.PLAY_PAUSE -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        HudElements.LYRICS_PILL -> {
            HudEditorPill(icon = Icons.Default.Lyrics, label = "Текст", accent = accent, textColor = textColor, cardColor = cardColor)
        }
        HudElements.SPEED_BTN -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardColor)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("1.0x", color = textColor, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
        }
        HudElements.EQ_BTN -> HudEditorIcon(Icons.Default.Equalizer, accent, textColor, cardColor)
        HudElements.TIMER_BTN -> HudEditorIcon(Icons.Default.NightsStay, accent, textColor, cardColor)
        HudElements.SHARE_BTN -> HudEditorIcon(Icons.Default.Share, accent, textColor, cardColor)
        HudElements.OUTPUT_BTN -> HudEditorIcon(Icons.Default.Headphones, accent, textColor, cardColor)
        HudElements.FAVORITE_BTN -> HudEditorIcon(Icons.Default.Favorite, accent, textColor, cardColor)
        HudElements.SHUFFLE_BTN -> HudEditorIcon(Icons.Default.Shuffle, accent, textColor, cardColor)
        HudElements.PREV_BTN -> HudEditorIcon(Icons.Default.SkipPrevious, accent, textColor, cardColor)
        HudElements.NEXT_BTN -> HudEditorIcon(Icons.Default.SkipNext, accent, textColor, cardColor)
        HudElements.REPEAT_BTN -> HudEditorIcon(Icons.Default.Repeat, accent, textColor, cardColor)
        else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(surfaceColor.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                Text(id.take(4), color = textColor, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun HudEditorIcon(
    icon: ImageVector,
    accent: Color,
    textColor: Color,
    cardColor: Color
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(cardColor)
            .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (icon == Icons.Default.Favorite) accent else textColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun HudEditorPill(
    icon: ImageVector,
    label: String,
    accent: Color,
    textColor: Color,
    cardColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(cardColor)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
