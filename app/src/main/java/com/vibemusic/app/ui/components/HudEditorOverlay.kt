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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.prefs.HudElementLayout
import com.vibemusic.app.data.prefs.HudElements
import com.vibemusic.app.data.prefs.UserPreferencesState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private fun maxSize(a: Dp, b: Dp): Dp = if (a > b) a else b

private fun findFreeHudSpot(
    id: String,
    current: Map<String, HudElementLayout>,
    maxW: Float,
    maxH: Float,
    density: Density
): Pair<Float, Float> {
    val preferred = HudElements.defaultLayouts[id] ?: HudElementLayout(0.5f, 0.5f)
    if (id == HudElements.VISUALIZER_RING) {
        val artwork = current[HudElements.ARTWORK]
        if (artwork != null && artwork.visible) return artwork.xFraction to artwork.yFraction
        return preferred.xFraction to preferred.yFraction
    }
    fun halfSize(elementId: String, layout: HudElementLayout): Pair<Float, Float> {
        val base = hudElementBaseSize(elementId)
        val w = maxSize(base.first * layout.scale, HUD_MIN_TOUCH_DP)
        val h = maxSize(base.second * layout.scale, HUD_MIN_TOUCH_DP)
        val wpx = with(density) { w.toPx() }
        val hpx = with(density) { h.toPx() }
        return (wpx * 0.5f) to (hpx * 0.5f)
    }
    val myLayout = current[id] ?: preferred
    val (myHalfWpx, myHalfHpx) = halfSize(id, myLayout)
    val halfX = (myHalfWpx / maxW).coerceAtMost(0.49f)
    val halfY = (myHalfHpx / maxH).coerceAtMost(0.49f)
    val occupied = current.mapNotNull { (otherId, layout) ->
        if (otherId == id || !layout.visible || otherId == HudElements.VISUALIZER_RING) return@mapNotNull null
        val (owpx, ohpx) = halfSize(otherId, layout)
        floatArrayOf(
            layout.xFraction - owpx / maxW,
            layout.yFraction - ohpx / maxH,
            layout.xFraction + owpx / maxW,
            layout.yFraction + ohpx / maxH
        )
    }
    val marginPx = with(density) { 4.dp.toPx() }
    val marginX = marginPx / maxW
    val marginY = marginPx / maxH
    var bestX = preferred.xFraction.coerceIn(halfX, 1f - halfX)
    var bestY = preferred.yFraction.coerceIn(halfY, 1f - halfY)
    var bestScore = Float.MAX_VALUE
    fun isFree(cx: Float, cy: Float, mx: Float, my: Float): Boolean {
        val left = cx - halfX - mx
        val right = cx + halfX + mx
        val top = cy - halfY - my
        val bottom = cy + halfY + my
        for (o in occupied) {
            val overlapX = left < o[2] && right > o[0]
            val overlapY = top < o[3] && bottom > o[1]
            if (overlapX && overlapY) return false
        }
        return true
    }
    var found = false
    for (attempt in 0..1) {
        val mx = if (attempt == 0) marginX else -marginX
        val my = if (attempt == 0) marginY else -marginY
        var x = halfX
        while (x <= 1f - halfX + 0.0001f) {
            var y = halfY
            while (y <= 1f - halfY + 0.0001f) {
                if (isFree(x, y, mx, my)) {
                    val dx = x - preferred.xFraction
                    val dy = y - preferred.yFraction
                    val score = dx * dx + dy * dy
                    if (score < bestScore) {
                        bestScore = score
                        bestX = x
                        bestY = y
                        found = true
                    }
                }
                y += 0.035f
            }
            x += 0.035f
        }
        if (found) break
    }
    return bestX to bestY
}

/**
 * Full-screen 1:1 HUD editor. The coordinate space matches the real NowPlaying CUSTOM_HUD canvas
 * exactly (full safe area); tools/inspector are floating translucent panels that never shrink
 * the canvas, can be collapsed to a single "Настройки HUD" button and moved to top/bottom.
 * Hidden elements are not drawn on the canvas at all and are revealed from a floating list
 * into the nearest free non-overlapping spot.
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
    val bgColor = Color(prefs.bgColorHex)
    val density = LocalDensity.current

    var layouts by remember { mutableStateOf(HudElements.normalize(initialLayouts)) }
    var selectedId by remember { mutableStateOf(HudElements.ARTWORK) }
    var snapToGrid by remember { mutableStateOf(true) }
    var activePreset by remember { mutableStateOf<String?>("classic") }
    var panelCollapsed by remember { mutableStateOf(true) }
    var panelAtBottom by remember { mutableStateOf(true) }
    var showHiddenList by remember { mutableStateOf(false) }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = true) {
        if (panelCollapsed) panelCollapsed = false else onDismiss()
    }

    fun updateSelected(transform: (HudElementLayout) -> HudElementLayout) {
        val id = selectedId
        val current = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
        layouts = layouts + (id to HudElements.clamp(transform(current)))
        activePreset = null
    }

    fun hideSelected() {
        val id = selectedId
        val current = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
        layouts = layouts + (id to current.copy(visible = false))
        activePreset = null
        val nextVisible = HudElements.allIds.firstOrNull { it != id && (layouts[it]?.visible == true) }
        if (nextVisible != null) selectedId = nextVisible
    }

    fun revealHidden(id: String) {
        val current = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
        val (fx, fy) = findFreeHudSpot(id, layouts, canvasW.coerceAtLeast(1f), canvasH.coerceAtLeast(1f), density)
        layouts = layouts + (id to current.copy(xFraction = fx, yFraction = fy, visible = true))
        selectedId = id
        activePreset = null
        showHiddenList = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        // Full-screen 1:1 HUD coordinate canvas (never shrunk by panels)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            SideEffect {
                canvasW = maxW
                canvasH = maxH
            }

            // Background aura similar to the real player
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.27f),
                        radius = size.width * 0.95f
                    )
                )
            }

            // Snap grid + magnetic center guides (draw phase only)
            val selectedLayout = layouts[selectedId] ?: HudElements.defaultLayouts.getValue(selectedId)
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (snapToGrid) {
                    val cols = 12
                    val rows = 16
                    val lineColor = Color.White.copy(alpha = 0.08f)
                    for (i in 1 until cols) {
                        val x = size.width * i / cols
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f)
                    }
                    for (j in 1 until rows) {
                        val y = size.height * j / rows
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f)
                    }
                }
                if (abs(selectedLayout.xFraction - 0.5f) <= 0.031f) {
                    val x = size.width * 0.5f
                    drawLine(
                        color = accent.copy(alpha = 0.9f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                if (abs(selectedLayout.yFraction - 0.5f) <= 0.031f) {
                    val y = size.height * 0.5f
                    drawLine(
                        color = accent.copy(alpha = 0.9f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Visible elements only (ring first = lower z, never intercepts artwork touches)
            HudElements.allIds.forEach { id ->
                val layout = layouts[id] ?: HudElements.defaultLayouts.getValue(id)
                if (layout.visible) {
                    val base = hudElementBaseSize(id)
                    val visualW = base.first * layout.scale
                    val visualH = base.second * layout.scale
                    val hitW = maxSize(visualW, HUD_MIN_TOUCH_DP)
                    val hitH = maxSize(visualH, HUD_MIN_TOUCH_DP)
                    val hitWpx = with(density) { hitW.toPx() }
                    val hitHpx = with(density) { hitH.toPx() }
                    val selected = selectedId == id

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (layout.xFraction * maxW - hitWpx / 2f).roundToInt(),
                                    (layout.yFraction * maxH - hitHpx / 2f).roundToInt()
                                )
                            }
                            .size(hitW, hitH)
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
                                            // Magnetic center guides first (always available near 0.5)
                                            if (abs(nx - 0.5f) <= 0.025f) nx = 0.5f
                                            if (abs(ny - 0.5f) <= 0.025f) ny = 0.5f
                                            if (snapToGrid) {
                                                if (nx != 0.5f) nx = (nx * 12f).roundToInt().coerceIn(0, 12) / 12f
                                                if (ny != 0.5f) ny = (ny * 16f).roundToInt().coerceIn(0, 16) / 16f
                                            }
                                            layouts = layouts + (id to startLayout.copy(xFraction = nx, yFraction = ny))
                                        }
                                    }
                                    if (!moved) selectedId = id
                                }
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, accent, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(base.first, base.second)
                                .graphicsLayer {
                                    scaleX = layout.scale
                                    scaleY = layout.scale
                                    alpha = layout.alpha
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            HudEditorDemoElement(
                                id = id,
                                accent = accent,
                                textColor = textColor,
                                cardColor = cardColor,
                                surfaceColor = surfaceColor
                            )
                        }
                    }
                }
            }
        }

        // Floating hidden-elements list (opposite side of the main panel)
        val hiddenIds = HudElements.allIds.filter { (layouts[it] ?: HudElements.defaultLayouts.getValue(it)).visible == false }
        if (showHiddenList && hiddenIds.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(if (panelAtBottom) Alignment.TopCenter else Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .then(if (panelAtBottom) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.92f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Скрытые элементы — нажмите, чтобы добавить",
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showHiddenList = false }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть список", tint = textColor, modifier = Modifier.size(16.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    hiddenIds.forEach { hid ->
                        val label = HudElements.labels[hid] ?: hid
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(surfaceColor.copy(alpha = 0.92f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                                .clickable { revealHidden(hid) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            Text(label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Collapsed floating button
        if (panelCollapsed) {
            Row(
                modifier = Modifier
                    .align(if (panelAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .then(if (panelAtBottom) Modifier.navigationBarsPadding() else Modifier.statusBarsPadding())
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.88f))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                    .clickable { panelCollapsed = false }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text("Настройки HUD", color = textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else {
            // Floating translucent settings/inspector panel (does not shrink canvas)
            Column(
                modifier = Modifier
                    .align(if (panelAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .then(if (panelAtBottom) Modifier.navigationBarsPadding() else Modifier.statusBarsPadding())
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Настройки HUD", color = textColor, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text(
                            text = "Видимы ${layouts.values.count { it.visible }} из ${HudElements.allIds.size} • перетаскивайте элементы",
                            color = textColor.copy(alpha = 0.6f),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { panelAtBottom = !panelAtBottom },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (panelAtBottom) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (panelAtBottom) "Переместить панель вверх" else "Переместить панель вниз",
                            tint = textColor
                        )
                    }
                    IconButton(
                        onClick = { panelCollapsed = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (panelAtBottom) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = "Свернуть настройки HUD",
                            tint = textColor
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudElements.presets.forEach { preset ->
                        FilterChip(
                            selected = activePreset == preset.key,
                            onClick = {
                                layouts = HudElements.presetLayouts(preset.key)
                                activePreset = preset.key
                                selectedId = HudElements.ARTWORK
                                showHiddenList = false
                                onNotify("HUD-пресет: ${preset.name}")
                            },
                            label = { Text(preset.name, fontSize = 11.sp) },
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
                        label = { Text(if (snapToGrid) "Сетка: вкл" else "Сетка: выкл", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.Black,
                            labelColor = textColor
                        )
                    )
                }

                val selectedLayout = layouts[selectedId] ?: HudElements.defaultLayouts.getValue(selectedId)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Выбран: ${HudElements.labels[selectedId] ?: selectedId}",
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "x ${"%.2f".format(selectedLayout.xFraction)} • y ${"%.2f".format(selectedLayout.yFraction)}",
                        color = textColor.copy(alpha = 0.6f),
                        fontSize = 10.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Размер", color = textColor.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(selectedLayout.scale * 100).roundToInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = selectedLayout.scale.coerceIn(0.4f, 2.5f),
                            onValueChange = { value -> updateSelected { it.copy(scale = value) } },
                            valueRange = 0.4f..2.5f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Прозрачность", color = textColor.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(selectedLayout.alpha * 100).roundToInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = selectedLayout.alpha.coerceIn(0.05f, 1f),
                            onValueChange = { value -> updateSelected { it.copy(alpha = value) } },
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Сетка 12×16",
                        color = textColor,
                        fontSize = 11.sp,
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
                    OutlinedButton(
                        onClick = {
                            if (selectedLayout.visible) hideSelected() else updateSelected { it.copy(visible = true) }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (selectedLayout.visible) "Скрыть" else "Показать",
                            color = textColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { showHiddenList = !showHiddenList },
                        enabled = hiddenIds.isNotEmpty(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+ Элементы (${hiddenIds.size})",
                            color = if (hiddenIds.isNotEmpty()) accent else textColor.copy(alpha = 0.4f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        layouts = HudElements.normalize(emptyMap())
                        selectedId = HudElements.ARTWORK
                        activePreset = "classic"
                        showHiddenList = false
                        onNotify("Раскладка сброшена к значениям по умолчанию")
                    }) {
                        Text("Сброс", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onDismiss,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Отмена", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            onSave(HudElements.normalize(layouts))
                            panelCollapsed = false
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
                    ) {
                        Text("Сохранить", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.HudEditorDemoElement(
    id: String,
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
                    modifier = Modifier.size(46.dp)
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
        HudElements.LYRICS_PILL -> HudEditorPill(
            icon = Icons.Default.Lyrics,
            label = "Текст",
            accent = accent,
            textColor = textColor,
            cardColor = cardColor
        )
        HudElements.SPEED_BTN -> Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(cardColor)
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("1.0x", color = textColor, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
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
        else -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surfaceColor.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center
        ) {
            Text(id.take(4), color = textColor, fontSize = 9.sp)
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
            .size(42.dp)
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
