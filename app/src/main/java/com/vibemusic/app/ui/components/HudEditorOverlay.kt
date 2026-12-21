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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.platform.LocalContext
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
import kotlin.math.hypot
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
        return (with(density) { w.toPx() } * 0.5f) to (with(density) { h.toPx() } * 0.5f)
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
    val marginPx = with(density) { 6.dp.toPx() }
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
            if (left < o[2] && right > o[0] && top < o[3] && bottom > o[1]) return false
        }
        return true
    }
    var found = false
    for (attempt in 0..1) {
        val mx = if (attempt == 0) marginX else -marginX
        val my = if (attempt == 0) marginY else -marginY
        var x = halfX
        while (x <= 1f - halfX + 0.0001f) {
            var y = (0.10f).coerceAtLeast(halfY)
            while (y <= (0.90f).coerceAtMost(1f - halfY) + 0.0001f) {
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
                y += 0.04f
            }
            x += 0.04f
        }
        if (found) break
    }
    return bestX to bestY
}

private const val MAX_UNDO_STEPS = 40

/**
 * Full-screen 1:1 HUD Editor 2.0.
 * Direct drag-to-move and corner drag-to-resize handles, Undo/Redo, single clear
 * inspector toggle, safe Exit confirmation, and categorized 27-widget picker.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        HudCustomButtonStore.ensureLoaded(context)
    }
    val customWidgets by HudCustomButtonStore.widgets.collectAsState()
    val allElementIds = HudElements.allIds + customWidgets.map { it.id }

    fun labelForElement(id: String): String =
        HudElements.labels[id] ?: customWidgets.firstOrNull { it.id == id }?.label ?: id

    fun defaultLayoutFor(id: String): HudElementLayout =
        HudElements.defaultLayouts[id] ?: HudElementLayout(0.5f, 0.75f, 1f, 1f, true)

    val baseline = remember(initialLayouts) { HudElements.normalize(initialLayouts) }
    var savedBaseline by remember { mutableStateOf(baseline) }
    var layouts by remember { mutableStateOf(baseline) }
    val undoStack = remember { mutableStateListOf<Map<String, HudElementLayout>>() }
    val redoStack = remember { mutableStateListOf<Map<String, HudElementLayout>>() }

    var selectedId by remember { mutableStateOf(HudElements.ARTWORK) }
    var snapToGrid by remember { mutableStateOf(true) }
    var activePreset by remember { mutableStateOf<String?>(null) }
    var inspectorOpen by remember { mutableStateOf(false) }
    var showWidgetPicker by remember { mutableStateOf(false) }
    var showCustomBuilder by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var isDraggingElement by remember { mutableStateOf(false) }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }

    val hasUnsavedChanges = layouts != savedBaseline

    fun pushUndo(snapshot: Map<String, HudElementLayout>) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.add(snapshot)
        if (undoStack.size > MAX_UNDO_STEPS) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(layouts)
        layouts = undoStack.removeAt(undoStack.lastIndex)
        activePreset = null
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(layouts)
        layouts = redoStack.removeAt(redoStack.lastIndex)
        activePreset = null
    }

    fun requestExit() {
        when {
            showWidgetPicker -> showWidgetPicker = false
            hasUnsavedChanges -> showExitConfirm = true
            else -> onDismiss()
        }
    }

    fun commitSave(closeAfter: Boolean) {
        val normalized = HudElements.normalize(layouts)
        onSave(normalized)
        savedBaseline = normalized
        onNotify("Раскладка сохранена")
        if (closeAfter) onDismiss()
    }

    fun updateSelected(recordUndo: Boolean = true, transform: (HudElementLayout) -> HudElementLayout) {
        val id = selectedId
        val current = layouts[id] ?: defaultLayoutFor(id)
        val next = HudElements.clamp(transform(current))
        if (next != current) {
            if (recordUndo) pushUndo(layouts)
            layouts = layouts + (id to next)
            activePreset = null
        }
    }

    fun hideElement(id: String) {
        val current = layouts[id] ?: defaultLayoutFor(id)
        if (!current.visible) return
        pushUndo(layouts)
        layouts = layouts + (id to current.copy(visible = false))
        activePreset = null
        if (selectedId == id) {
            allElementIds.firstOrNull { it != id && (layouts[it]?.visible == true) }?.let {
                selectedId = it
            }
        }
    }

    fun toggleWidget(id: String) {
        val current = layouts[id] ?: defaultLayoutFor(id)
        if (current.visible) {
            hideElement(id)
        } else {
            pushUndo(layouts)
            val (fx, fy) = findFreeHudSpot(
                id,
                layouts,
                canvasW.coerceAtLeast(1f),
                canvasH.coerceAtLeast(1f),
                density
            )
            layouts = layouts + (id to current.copy(xFraction = fx, yFraction = fy, visible = true))
            selectedId = id
            activePreset = null
            inspectorOpen = true
        }
    }

    BackHandler(enabled = true) { requestExit() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        // Full-screen 1:1 HUD canvas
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

            // Ambient aura background
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.27f),
                        radius = size.width * 0.95f
                    )
                )
            }

            // Optional grid & magnetic center guides
            val selectedLayout = layouts[selectedId] ?: defaultLayoutFor(selectedId)
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (snapToGrid && (isDraggingElement || inspectorOpen)) {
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
                if (isDraggingElement && abs(selectedLayout.xFraction - 0.5f) <= 0.03f) {
                    val x = size.width * 0.5f
                    drawLine(
                        color = accent.copy(alpha = 0.92f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                if (isDraggingElement && abs(selectedLayout.yFraction - 0.5f) <= 0.03f) {
                    val y = size.height * 0.5f
                    drawLine(
                        color = accent.copy(alpha = 0.92f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Render visible elements
            allElementIds.forEach { id ->
                val layout = layouts[id] ?: defaultLayoutFor(id)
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
                                    val startSnapshot = layouts
                                    val startLayout = startSnapshot[id] ?: defaultLayoutFor(id)
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    var pushed = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val delta = change.positionChange()
                                        if (delta.x != 0f || delta.y != 0f) {
                                            change.consume()
                                            if (!pushed) {
                                                pushUndo(startSnapshot)
                                                pushed = true
                                                isDraggingElement = true
                                                activePreset = null
                                            }
                                            totalDx += delta.x
                                            totalDy += delta.y
                                            var nx = (startLayout.xFraction + totalDx / maxW).coerceIn(0f, 1f)
                                            var ny = (startLayout.yFraction + totalDy / maxH).coerceIn(0f, 1f)
                                            if (abs(nx - 0.5f) <= 0.025f) nx = 0.5f
                                            if (abs(ny - 0.5f) <= 0.025f) ny = 0.5f
                                            if (snapToGrid) {
                                                if (nx != 0.5f) nx = (nx * 12f).roundToInt().coerceIn(0, 12) / 12f
                                                if (ny != 0.5f) ny = (ny * 16f).roundToInt().coerceIn(0, 16) / 16f
                                            }
                                            layouts = layouts + (id to startLayout.copy(xFraction = nx, yFraction = ny))
                                        }
                                    }
                                    isDraggingElement = false
                                }
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, accent, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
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

            // Direct selection overlay: 4 corner drag-to-resize handles + compact label pill
            if (selectedLayout.visible) {
                val base = hudElementBaseSize(selectedId)
                val hitW = maxSize(base.first * selectedLayout.scale, HUD_MIN_TOUCH_DP)
                val hitH = maxSize(base.second * selectedLayout.scale, HUD_MIN_TOUCH_DP)
                val hitWpx = with(density) { hitW.toPx() }
                val hitHpx = with(density) { hitH.toPx() }
                val centerX = selectedLayout.xFraction * maxW
                val centerY = selectedLayout.yFraction * maxH
                val handleTouch = 28.dp
                val handleHalfPx = with(density) { handleTouch.toPx() / 2f }

                // Floating size badge above (or below if near top edge)
                val pillOffsetY = if (centerY - hitHpx / 2f > with(density) { 86.dp.toPx() }) {
                    (centerY - hitHpx / 2f - with(density) { 30.dp.toPx() }).roundToInt()
                } else {
                    (centerY + hitHpx / 2f + with(density) { 8.dp.toPx() }).roundToInt()
                }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (centerX - with(density) { 90.dp.toPx() }).roundToInt().coerceIn(8, (maxW - with(density) { 180.dp.toPx() }).roundToInt().coerceAtLeast(8)),
                                pillOffsetY
                            )
                        }
                        .width(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${labelForElement(selectedId)} · ${(selectedLayout.scale * 100).roundToInt()}%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF121319).copy(alpha = 0.88f))
                            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                // 4 corner resize handles
                val corners = listOf(
                    -1f to -1f,
                    1f to -1f,
                    -1f to 1f,
                    1f to 1f
                )
                corners.forEachIndexed { idx, (sx, sy) ->
                    val hx = centerX + sx * (hitWpx / 2f)
                    val hy = centerY + sy * (hitHpx / 2f)
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (hx - handleHalfPx).roundToInt(),
                                    (hy - handleHalfPx).roundToInt()
                                )
                            }
                            .size(handleTouch)
                            .pointerInput(selectedId, idx, maxW, maxH) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    val startSnapshot = layouts
                                    val startLayout = startSnapshot[selectedId] ?: return@awaitEachGesture
                                    val baseSz = hudElementBaseSize(selectedId)
                                    val baseHitW = maxSize(baseSz.first * startLayout.scale, HUD_MIN_TOUCH_DP)
                                    val baseHitH = maxSize(baseSz.second * startLayout.scale, HUD_MIN_TOUCH_DP)
                                    val initDx = sx * with(density) { baseHitW.toPx() / 2f }
                                    val initDy = sy * with(density) { baseHitH.toPx() / 2f }
                                    val startDist = hypot(initDx, initDy).coerceAtLeast(18f)
                                    var curX = initDx
                                    var curY = initDy
                                    var pushed = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val delta = change.positionChange()
                                        if (delta.x != 0f || delta.y != 0f) {
                                            change.consume()
                                            if (!pushed) {
                                                pushUndo(startSnapshot)
                                                pushed = true
                                                activePreset = null
                                                isDraggingElement = true
                                            }
                                            curX += delta.x
                                            curY += delta.y
                                            val curDist = hypot(curX, curY).coerceAtLeast(10f)
                                            val nextScale = (startLayout.scale * (curDist / startDist)).coerceIn(0.4f, 2.5f)
                                            layouts = layouts + (selectedId to startLayout.copy(scale = nextScale))
                                        }
                                    }
                                    isDraggingElement = false
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(2.2.dp, accent, CircleShape)
                        )
                    }
                }
            }
        }

        // Clean top control bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF15161C).copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = ::requestExit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Выйти", tint = textColor, modifier = Modifier.size(19.dp))
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = ::undo,
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Отменить",
                        tint = if (undoStack.isNotEmpty()) textColor else textColor.copy(alpha = 0.28f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = ::redo,
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Повторить",
                        tint = if (redoStack.isNotEmpty()) textColor else textColor.copy(alpha = 0.28f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                    .clickable { showWidgetPicker = true }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text("Виджеты", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (hasUnsavedChanges) accent else accent.copy(alpha = 0.82f))
                    .clickable { commitSave(closeAfter = false) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Text("Сохранить", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Bottom inspector: collapsed pill OR clean compact card with single close button
        if (!inspectorOpen) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.90f))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                    .clickable { inspectorOpen = true }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text("Настроить элемент", color = textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        } else {
            val selectedLayout = layouts[selectedId] ?: defaultLayoutFor(selectedId)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF15161C).copy(alpha = 0.93f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row 1: element title + Hide + single collapse X button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = labelForElement(selectedId),
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { hideElement(selectedId) },
                        enabled = selectedLayout.visible,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = textColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Скрыть", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { inspectorOpen = false },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Свернуть", tint = textColor, modifier = Modifier.size(18.dp))
                    }
                }

                // Row 2: fine-tune sliders for scale & opacity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Размер", color = textColor.copy(alpha = 0.78f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(selectedLayout.scale * 100).roundToInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = selectedLayout.scale.coerceIn(0.4f, 2.5f),
                            onValueChange = { value -> updateSelected(recordUndo = false) { it.copy(scale = value) } },
                            valueRange = 0.4f..2.5f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Прозрачность", color = textColor.copy(alpha = 0.78f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text("${(selectedLayout.alpha * 100).roundToInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = selectedLayout.alpha.coerceIn(0.05f, 1f),
                            onValueChange = { value -> updateSelected(recordUndo = false) { it.copy(alpha = value) } },
                            valueRange = 0.05f..1f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }

                // Row 3: presets + grid + reset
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
                                pushUndo(layouts)
                                layouts = HudElements.presetLayouts(preset.key)
                                activePreset = preset.key
                                selectedId = HudElements.ARTWORK
                                onNotify("Пресет: ${preset.name}")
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
                        leadingIcon = {
                            Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        label = { Text("Сетка", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.Black,
                            selectedLeadingIconColor = Color.Black,
                            labelColor = textColor
                        )
                    )
                    TextButton(onClick = {
                        pushUndo(layouts)
                        layouts = HudElements.normalize(emptyMap())
                        selectedId = HudElements.ARTWORK
                        activePreset = "classic"
                    }) {
                        Text("Сброс", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Categorized 27-widget picker sheet
        if (showWidgetPicker) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showWidgetPicker = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .heightIn(max = 520.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF171820))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                        .clickable(enabled = false) {}
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Виджеты (${layouts.values.count { it.visible }}/${allElementIds.size})",
                            color = textColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showWidgetPicker = false }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = textColor)
                        }
                    }

                    Button(
                        onClick = { showCustomBuilder = true },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Создать свою кнопку", fontWeight = FontWeight.Bold)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (customWidgets.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Мои кнопки",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                customWidgets.forEach { cw ->
                                    val isVisible = layouts[cw.id]?.visible == true
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .clickable { toggleWidget(cw.id) }
                                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isVisible) Icons.Default.Check else Icons.Default.Add,
                                            contentDescription = null,
                                            tint = if (isVisible) accent else textColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "${cw.label} · ${cw.action.label}",
                                            color = textColor,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                pushUndo(layouts)
                                                HudCustomButtonStore.delete(context, cw.id)
                                                layouts = layouts - cw.id
                                                if (selectedId == cw.id) selectedId = HudElements.ARTWORK
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = Color(0xFFFF7070), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        HudElements.categories.forEach { (category, ids) ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = category,
                                    color = textColor.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ids.forEach { wid ->
                                        val isVisible = layouts[wid]?.visible == true
                                        FilterChip(
                                            selected = isVisible,
                                            onClick = { toggleWidget(wid) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isVisible) Icons.Default.Check else Icons.Default.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            },
                                            label = { Text(HudElements.labels[wid] ?: wid, fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accent,
                                                selectedLabelColor = Color.Black,
                                                selectedLeadingIconColor = Color.Black,
                                                labelColor = textColor
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCustomBuilder) {
            HudCustomWidgetBuilderDialog(
                accent = accent,
                onDismiss = { showCustomBuilder = false },
                onSave = { widget ->
                    val saved = HudCustomButtonStore.save(context, widget)
                    pushUndo(layouts)
                    val (fx, fy) = findFreeHudSpot(
                        saved.id,
                        layouts,
                        canvasW.coerceAtLeast(1f),
                        canvasH.coerceAtLeast(1f),
                        density
                    )
                    layouts = layouts + (saved.id to HudElementLayout(fx, fy, 1f, 1f, true))
                    selectedId = saved.id
                    activePreset = null
                    showCustomBuilder = false
                    showWidgetPicker = false
                    inspectorOpen = true
                    onNotify("Добавлена кнопка «${saved.label}»")
                }
            )
        }

        // Safe exit confirmation when there are unsaved edits
        if (showExitConfirm) {
            AlertDialog(
                onDismissRequest = { showExitConfirm = false },
                containerColor = Color(0xFF1A1B22),
                title = { Text("Сохранить изменения?", color = textColor, fontWeight = FontWeight.Bold) },
                confirmButton = {
                    Button(
                        onClick = {
                            showExitConfirm = false
                            commitSave(closeAfter = true)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
                    ) {
                        Text("Сохранить и выйти", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            showExitConfirm = false
                            onDismiss()
                        }) {
                            Text("Не сохранять", color = Color(0xFFFF6B6B))
                        }
                        TextButton(onClick = { showExitConfirm = false }) {
                            Text("Остаться", color = textColor)
                        }
                    }
                }
            )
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
        HudElements.VINYL_DISC -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(Color(0xFF121216), radius = r, center = c)
                drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.86f, center = c, style = Stroke(1.5.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.70f, center = c, style = Stroke(1.2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.54f, center = c, style = Stroke(1.2.dp.toPx()))
                drawCircle(accent, radius = r * 0.34f, center = c)
                drawCircle(Color(0xFF121216), radius = r * 0.08f, center = c)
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
                val ticks = 32
                for (i in 0 until ticks) {
                    val angle = (2.0 * Math.PI * i) / ticks
                    val amp = 0.06f + 0.12f * ((i * 37) % 11) / 11f
                    val r1 = radius * 1.02f
                    val r2 = radius * (1.02f + amp)
                    drawLine(
                        color = accent.copy(alpha = 0.78f),
                        start = Offset(cx + cos(angle).toFloat() * r1, cy + sin(angle).toFloat() * r1),
                        end = Offset(cx + cos(angle).toFloat() * r2, cy + sin(angle).toFloat() * r2),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        HudElements.VISUALIZER_BAR -> {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = 28
                val barW = size.width / (count * 1.45f)
                val gap = barW * 0.45f
                for (i in 0 until count) {
                    val amp = 0.22f + 0.72f * (((i * 29) % 13) / 13f)
                    val h = (size.height * amp).coerceAtLeast(4.dp.toPx())
                    drawRoundRect(
                        color = accent.copy(alpha = 0.35f + amp * 0.58f),
                        topLeft = Offset(i * (barW + gap), size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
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
                    text = "Ночной город",
                    color = textColor,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "VibeMusic",
                    color = textColor.copy(alpha = 0.65f),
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
                            .fillMaxWidth(0.42f)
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
                    Text("1:12", color = textColor.copy(alpha = 0.62f), fontSize = 10.sp)
                    Text("3:04", color = textColor.copy(alpha = 0.62f), fontSize = 10.sp)
                }
            }
        }
        HudElements.TIME_PILL -> Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .background(cardColor.copy(alpha = 0.9f))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("1:12 / 3:04", color = textColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        HudElements.QUALITY_BADGE -> Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("HI-FI", color = accent, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp)
        }
        HudElements.LYRICS_CARD -> Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .background(cardColor.copy(alpha = 0.88f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Огни ночного города зовут за собой",
                color = textColor,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
        HudElements.PLAY_PAUSE -> {
            Box(
                modifier = Modifier
                    .size(62.dp)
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
        HudElements.VOLUME_SLIDER -> HudLiveVolumeSlider(
            accent = accent,
            vertical = false,
            interactive = false
        )
        HudElements.LYRICS_PILL -> HudEditorPill(Icons.Default.Lyrics, "Текст", accent, textColor, cardColor)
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
        HudElements.QUEUE_BTN -> HudEditorIcon(Icons.AutoMirrored.Filled.QueueMusic, accent, textColor, cardColor)
        HudElements.PLAYLIST_BTN -> HudEditorIcon(Icons.AutoMirrored.Filled.PlaylistAdd, accent, textColor, cardColor)
        HudElements.DOWNLOAD_BTN -> HudEditorIcon(Icons.Default.Download, accent, textColor, cardColor)
        HudElements.AMBIENT_BTN -> HudEditorIcon(Icons.Default.Spa, accent, textColor, cardColor)
        HudElements.CAR_MODE_BTN -> HudEditorIcon(Icons.Default.DirectionsCar, accent, textColor, cardColor)
        HudElements.RADIO_BTN -> HudEditorIcon(Icons.Default.Radio, accent, textColor, cardColor)
        else -> {
            val custom = HudCustomButtonStore.getById(id)
            if (custom != null) {
                val wColor = custom.colorHex?.let { Color(it) } ?: accent
                when (custom.style) {
                    HudCustomWidgetStyle.SLIDER_H -> HudLiveVolumeSlider(accent = wColor, vertical = false, interactive = false)
                    HudCustomWidgetStyle.SLIDER_V -> HudLiveVolumeSlider(accent = wColor, vertical = true, interactive = false)
                    HudCustomWidgetStyle.PILL -> HudEditorPill(hudCustomIconForKey(custom.iconKey), custom.label, wColor, textColor, cardColor)
                    HudCustomWidgetStyle.CIRCLE -> HudEditorIcon(hudCustomIconForKey(custom.iconKey), wColor, textColor, cardColor)
                }
            } else {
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
