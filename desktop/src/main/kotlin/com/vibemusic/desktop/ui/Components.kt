package com.vibemusic.desktop.ui

import com.vibemusic.desktop.core.DesktopRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.AudioState
import com.vibemusic.desktop.core.StudioVisualizerConfig
import com.vibemusic.desktop.core.VibePalette
import com.vibemusic.desktop.net.LyricsClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.sin

// ---------- Artwork loader (URL + local file) ----------

object ArtworkCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun peek(source: String?): ImageBitmap? = if (source.isNullOrBlank()) null else cache[source]

    fun dominantColor(source: String?): Color? = runCatching {
        val bitmap = peek(source) ?: return@runCatching null
        val sampleWidth = bitmap.width.coerceAtMost(8)
        val sampleHeight = bitmap.height.coerceAtMost(8)
        val pixels = bitmap.toPixelMap(
            startX = ((bitmap.width - sampleWidth) / 2).coerceAtLeast(0),
            startY = ((bitmap.height - sampleHeight) / 2).coerceAtLeast(0),
            width = sampleWidth,
            height = sampleHeight
        )
        var red = 0f
        var green = 0f
        var blue = 0f
        var samples = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                val color = pixels[x, y]
                val luminance = color.red * 0.2126f + color.green * 0.7152f + color.blue * 0.0722f
                if (color.alpha > 0.5f && luminance in 0.04f..0.96f) {
                    red += color.red
                    green += color.green
                    blue += color.blue
                    samples++
                }
            }
        }
        if (samples == 0) null else Color(red / samples, green / samples, blue / samples)
    }.getOrNull()

    suspend fun load(source: String?): ImageBitmap? {
        if (source.isNullOrBlank()) return null
        cache[source]?.let { return it }
        if (source in failed) return null
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (source.startsWith("http://") || source.startsWith("https://")) {
                    val req = Request.Builder().url(source).header("User-Agent", "VibeMusic/1.0").build()
                    http.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        resp.body?.bytes()
                    }
                } else {
                    val f = File(source.removePrefix("file://"))
                    if (f.exists()) f.readBytes() else null
                } ?: return@runCatching null
                org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
            }.getOrNull()
        }
        if (cache.size > 300) cache.clear()
        if (failed.size > 300) failed.clear()
        if (bmp != null) {
            cache[source] = bmp
        } else {
            failed.add(source)
        }
        return bmp
    }
}

@Composable
fun Artwork(
    source: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    pal: VibePalette? = null
) {
    var bitmap by remember(source) { mutableStateOf<ImageBitmap?>(ArtworkCache.peek(source)) }
    LaunchedEffect(source) {
        if (bitmap == null) bitmap = ArtworkCache.load(source)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background((pal?.cardColor ?: Color(0xFF212121))),
        contentAlignment = Alignment.Center
    ) {
        val b = bitmap
        if (b != null) {
            Image(
                bitmap = b,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("♪", color = (pal?.accentColor ?: Color(0xFF1ED760)).copy(alpha = 0.85f), fontSize = (size.value * 0.42f).sp)
        }
    }
}

// ---------- Generic UI pieces ----------

@Composable
fun GlassCard(
    pal: VibePalette,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(pal.cardColor)
            .border(1.dp, pal.accentColor.copy(alpha = 0.10f), RoundedCornerShape(corner))
    ) {
        content()
    }
}

@Composable
fun SectionTitle(text: String, pal: VibePalette, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = pal.textColor,
        fontWeight = FontWeight.Bold,
        modifier = modifier
    )
}

@Composable
fun PillBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun ActionButton(
    text: String,
    pal: VibePalette,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = if (primary) pal.accentColor else pal.surfaceColor
    val fg = if (primary) Color.Black else pal.textColor
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(pal.radius.dp))
            .background(if (enabled) bg else bg.copy(alpha = 0.35f))
            .then(if (!primary) Modifier.border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(pal.radius.dp)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) fg else fg.copy(alpha = 0.5f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

// ---------- Sidebar ----------

private data class NavItem(val id: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val navItems = listOf(
    NavItem("home", "Главная", Icons.Default.Home),
    NavItem("charts", "Чарты", Icons.Default.BarChart),
    NavItem("search", "Поиск и загрузка", Icons.Default.Search),
    NavItem("library", "Библиотека", Icons.Default.LibraryMusic),
    NavItem("collection", "Моя музыка", Icons.Default.LibraryMusic),
    NavItem("stats", "Статистика", Icons.Default.BarChart),
    NavItem("community", "Сообщество", Icons.Default.Cloud),
    NavItem("social", "Друзья и чат", Icons.Default.Groups),
    NavItem("account", "Аккаунт", Icons.Default.AccountCircle),
    NavItem("custom", "Оформление", Icons.Default.Palette),
    NavItem("settings", "Настройки", Icons.Default.Settings)
)

@Composable
fun Sidebar(controller: AppController, pal: VibePalette) {
    Column(
        modifier = Modifier
            .width(216.dp)
            .fillMaxSize()
            .background(pal.surfaceColor)
            .border(1.dp, Color.White.copy(alpha = 0.05f))
            .padding(vertical = 16.dp, horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(pal.accentColor),
                contentAlignment = Alignment.Center
            ) {
                Text("♪", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("VibeMusic", color = pal.textColor, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text("Desktop ${AppBuildInfo.version}", color = pal.textColor.copy(alpha = 0.5f), fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        navItems.forEach { item ->
            val selected = controller.currentScreen == item.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(pal.radius.dp))
                    .background(if (selected) pal.accentColor.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { controller.navigate(item.id) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = if (selected) pal.accentColor else pal.textColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    item.label,
                    color = if (selected) pal.accentColor else pal.textColor.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.weight(1f))
        val session = controller.session
        if (session != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(pal.radius.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .padding(10.dp)
            ) {
                Text(session.displayName, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("ID: ${session.publicId.ifBlank { "VM------" }}", color = pal.accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { controller.logout() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, tint = pal.textColor.copy(alpha = 0.65f), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Выйти", color = pal.textColor.copy(alpha = 0.75f), fontSize = 12.sp)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(pal.radius.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .clickable { controller.navigate("account") }
                    .padding(10.dp)
            ) {
                Text("Гостевой режим", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("Войти или создать аккаунт", color = pal.accentColor, fontSize = 11.sp)
            }
        }
    }
}

// ---------- Top Bar ----------

@Composable
fun TopBar(controller: AppController, pal: VibePalette, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(pal.bgColor.copy(alpha = 0.92f))
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            color = pal.textColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val ambientActive = controller.ambientVolumes.values.any { it > 0.01f }
            ActionButton(
                if (ambientActive) "Звуки ●" else "Звуки",
                pal,
                primary = ambientActive
            ) { controller.showAmbientDialog = true }
            val s = controller.session
            if (s != null) {
                PillBadge("${s.publicId} • ${s.role}", pal.accentColor)
            }
        }
    }
}

// ---------- Visualizer Studio renderer ----------

private class StudioVisualizerDynamics {
    val smooth = FloatArray(64) { 0.08f }
    val peaks = FloatArray(64) { 0.10f }
    var rollingPeak = 0.35f
}

private fun studioRainbow(fraction: Float, phase: Float, alpha: Float): Color {
    val hue = (((fraction * 360f) + phase * 57.29578f) % 360f + 360f) % 360f
    return Color.hsv(hue, 0.88f, 1f, alpha)
}

@Composable
fun StudioVisualizerCanvas(
    config: StudioVisualizerConfig,
    pal: VibePalette,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    coverSource: String? = null
) {
    var coverColor by remember(coverSource, config.colorMode) { mutableStateOf(ArtworkCache.dominantColor(coverSource)) }
    LaunchedEffect(coverSource, config.colorMode) {
        if (config.colorMode != "COVER" || coverSource.isNullOrBlank()) coverColor = null
        else {
            ArtworkCache.load(coverSource)
            coverColor = ArtworkCache.dominantColor(coverSource)
        }
    }
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "studioVisualizer")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI.toFloat() * 2f),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(3600, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "studioVisualizerPhase"
    )
    val dynamics = remember { StudioVisualizerDynamics() }
    val safe = config.normalized()
    if (safe.mode == "OFF") return

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val count = safe.barCount
        val fullBackground = safe.placement == "FULL_BACKGROUND"
        val backgroundLayer = safe.placement == "BEHIND_COVER" || fullBackground
        val visualHeight = if (backgroundLayer || safe.placement == "AROUND_COVER") {
            size.height
        } else {
            safe.heightDp.dp.toPx().coerceAtMost(size.height)
        }
        val top = (size.height - visualHeight) / 2f
        val mid = top + visualHeight / 2f
        val alpha = safe.opacity * when (safe.placement) {
            "BEHIND_COVER" -> 0.46f
            "FULL_BACKGROUND" -> 0.34f
            else -> 1f
        }
        val glow = safe.glowIntensity
        val primary = when (safe.colorMode) {
            "WHITE" -> Color.White
            "COVER" -> coverColor ?: pal.accentColor
            "CUSTOM", "GRADIENT" -> Color(safe.primaryHex)
            else -> pal.accentColor
        }
        val secondary = when (safe.colorMode) {
            "GRADIENT" -> Color(safe.secondaryHex)
            "COVER" -> pal.accentColor
            "CUSTOM" -> primary.copy(alpha = alpha * 0.48f)
            else -> primary.copy(alpha = alpha * 0.45f)
        }
        val gradient = Brush.horizontalGradient(listOf(primary, secondary))
        fun colorAt(index: Int): Color {
            val fraction = index.toFloat() / (count - 1).coerceAtLeast(1)
            return when (safe.colorMode) {
                "RAINBOW" -> studioRainbow(fraction, phase, alpha)
                "GRADIENT" -> androidx.compose.ui.graphics.lerp(primary, secondary, fraction).copy(alpha = alpha)
                else -> primary.copy(alpha = alpha)
            }
        }

        // Desktop currently receives playback state but not a raw PCM array. The dynamics
        // envelope keeps the same studio response/peak behavior until a platform spectrum is available.
        val raw = FloatArray(count) { i ->
            val t = if (safe.symmetric) kotlin.math.abs(i - (count - 1) / 2f) / (count / 2f).coerceAtLeast(1f)
                else i.toFloat() / (count - 1).coerceAtLeast(1)
            (0.18f + 0.52f * kotlin.math.abs(kotlin.math.sin(t * Math.PI * 3.0 + phase)).toFloat() +
                0.30f * kotlin.math.abs(kotlin.math.cos(t * Math.PI * 5.0 - phase * 1.4f)).toFloat()) *
                if (isPlaying) 1f else 0.18f
        }
        val framePeak = raw.maxOrNull() ?: 0.08f
        dynamics.rollingPeak = if (framePeak > dynamics.rollingPeak) {
            dynamics.rollingPeak * 0.65f + framePeak * 0.35f
        } else {
            (dynamics.rollingPeak * 0.992f).coerceAtLeast(0.22f)
        }
        val gain = if (safe.autoGain && isPlaying) (0.92f / dynamics.rollingPeak.coerceAtLeast(0.22f)).coerceIn(0.8f, 3.2f) else 1f
        val amps = FloatArray(count) { i ->
            val isBass = if (safe.symmetric) kotlin.math.abs(i - (count - 1) / 2f) < count * 0.16f else i < count * 0.22f
            val target = (raw[i] * gain * safe.sensitivity * if (isBass) (1f + safe.bassBoost * 0.38f) else 1f).coerceIn(0.06f, 1f)
            val previous = dynamics.smooth[i]
            val smoothing = if (target > previous) safe.smoothing * 0.35f else 0.35f + safe.smoothing * 0.56f
            val next = previous * smoothing + target * (1f - smoothing)
            dynamics.smooth[i] = next
            dynamics.peaks[i] = if (next >= dynamics.peaks[i]) next else (dynamics.peaks[i] - 0.014f).coerceAtLeast(next)
            next
        }
        val thickness = safe.thicknessDp.dp.toPx().coerceAtLeast(1f)
        val gap = safe.barGapDp.dp.toPx()
        val radius = androidx.compose.ui.geometry.CornerRadius(safe.cornerRadiusDp.dp.toPx(), safe.cornerRadiusDp.dp.toPx())
        val bottom = top + visualHeight

        when (safe.mode) {
            "BARS" -> {
                val baseline = if (safe.mirrorReflection) top + visualHeight * 0.72f else bottom
                val reflected = bottom - baseline
                val slot = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val width = slot.coerceAtMost(thickness * 2.8f).coerceAtLeast(2f)
                val startX = (size.width - (count * width + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (width + gap)
                    val height = (baseline - top) * amps[i] * 0.94f
                    val c = colorAt(i)
                    if (glow > 0.05f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(c.copy(alpha = alpha * glow * 0.28f), topLeft = androidx.compose.ui.geometry.Offset(x - pad * 0.5f, baseline - height - pad * 0.35f), size = androidx.compose.ui.geometry.Size(width + pad, height + pad * 0.5f), cornerRadius = radius)
                    }
                    drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = alpha * 0.45f)), startY = baseline - height, endY = baseline), topLeft = androidx.compose.ui.geometry.Offset(x, baseline - height), size = androidx.compose.ui.geometry.Size(width, height), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val py = (baseline - (baseline - top) * dynamics.peaks[i] * 0.94f - 4.dp.toPx()).coerceAtLeast(top)
                        drawRoundRect(Color.White.copy(alpha = alpha * 0.9f), topLeft = androidx.compose.ui.geometry.Offset(x, py), size = androidx.compose.ui.geometry.Size(width, 2.4.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                    if (safe.mirrorReflection && reflected > 4f) {
                        val rh = reflected * amps[i] * 0.88f
                        drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.36f), Color.Transparent), startY = baseline + 2f, endY = baseline + 2f + rh), topLeft = androidx.compose.ui.geometry.Offset(x, baseline + 2f), size = androidx.compose.ui.geometry.Size(width, rh), cornerRadius = radius)
                    }
                }
            }
            "MIRRORED_BARS" -> {
                val slot = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val width = slot.coerceAtMost(thickness * 2.8f).coerceAtLeast(2f)
                val startX = (size.width - (count * width + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (width + gap)
                    val half = visualHeight * 0.46f * amps[i]
                    val c = colorAt(i)
                    if (glow > 0.05f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(c.copy(alpha = alpha * glow * 0.26f), topLeft = androidx.compose.ui.geometry.Offset(x - pad * 0.5f, mid - half - pad * 0.35f), size = androidx.compose.ui.geometry.Size(width + pad, half * 2f + pad * 0.7f), cornerRadius = radius)
                    }
                    drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.72f), Color.White.copy(alpha = alpha * 0.85f), c.copy(alpha = alpha * 0.72f)), startY = mid - half, endY = mid + half), topLeft = androidx.compose.ui.geometry.Offset(x, mid - half), size = androidx.compose.ui.geometry.Size(width, half * 2f), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val cap = (visualHeight * 0.46f * dynamics.peaks[i] + 2.dp.toPx()).coerceAtMost(visualHeight * 0.46f)
                        drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(x, mid - cap), size = androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                        drawRoundRect(c.copy(alpha = alpha * 0.65f), topLeft = androidx.compose.ui.geometry.Offset(x, mid + cap - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                }
            }
            "SOUNDCLOUD_WAVE" -> {
                val splitY = top + visualHeight * 0.66f
                val slot = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.8f)
                val width = slot.coerceAtMost(thickness * 2.4f).coerceAtLeast(1.8f)
                val startX = (size.width - (count * width + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (width + gap)
                    val up = (splitY - top) * amps[i] * 0.92f
                    val down = (bottom - splitY) * amps[i] * 0.8f
                    val c = colorAt(i).copy(alpha = if (i < count / 2) alpha else alpha * 0.56f)
                    if (glow > 0.05f && i < count / 2) drawRoundRect(c.copy(alpha = alpha * glow * 0.25f), topLeft = androidx.compose.ui.geometry.Offset(x - 1.5.dp.toPx(), splitY - up - 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(width + 3.dp.toPx(), up + 3.dp.toPx()), cornerRadius = radius)
                    drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(x, splitY - up), size = androidx.compose.ui.geometry.Size(width, up), cornerRadius = radius)
                    drawRoundRect(c.copy(alpha = c.alpha * 0.44f), topLeft = androidx.compose.ui.geometry.Offset(x, splitY + 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(width, down), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val py = (splitY - (splitY - top) * dynamics.peaks[i] * 0.92f - 3.dp.toPx()).coerceAtLeast(top)
                        drawRoundRect(Color.White.copy(alpha = alpha * 0.82f), topLeft = androidx.compose.ui.geometry.Offset(x, py), size = androidx.compose.ui.geometry.Size(width, 1.8.dp.toPx()), cornerRadius = radius)
                    }
                }
            }
            "SMOOTH_WAVE" -> {
                val baseline = if (safe.mirrorReflection) top + visualHeight * 0.72f else bottom
                val points = List(count) { i ->
                    val x = i.toFloat() / (count - 1).coerceAtLeast(1) * size.width
                    androidx.compose.ui.geometry.Offset(x, baseline - (baseline - top) * amps[i] * 0.88f)
                }
                val path = androidx.compose.ui.graphics.Path()
                val fill = androidx.compose.ui.graphics.Path()
                points.forEachIndexed { index, point ->
                    if (index == 0) {
                        path.moveTo(point.x, point.y)
                        fill.moveTo(point.x, baseline)
                        fill.lineTo(point.x, point.y)
                    } else {
                        val previous = points[index - 1]
                        val midX = (previous.x + point.x) / 2f
                        path.cubicTo(midX, previous.y, midX, point.y, point.x, point.y)
                        fill.cubicTo(midX, previous.y, midX, point.y, point.x, point.y)
                    }
                }
                fill.lineTo(size.width, baseline)
                fill.close()
                val lineBrush = if (safe.colorMode == "RAINBOW") Brush.horizontalGradient(List(6) { studioRainbow(it / 5f, phase, alpha) }) else gradient
                drawPath(fill, Brush.verticalGradient(listOf(primary.copy(alpha = alpha * 0.45f), Color.Transparent), endY = baseline))
                if (glow > 0.05f) drawPath(path, lineBrush, style = androidx.compose.ui.graphics.drawscope.Stroke(thickness * (2.6f + glow * 2.2f), cap = androidx.compose.ui.graphics.StrokeCap.Round), alpha = glow * 0.28f)
                drawPath(path, lineBrush, style = androidx.compose.ui.graphics.drawscope.Stroke(thickness, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                if (safe.mirrorReflection) {
                    val reflection = androidx.compose.ui.graphics.Path()
                    points.forEachIndexed { index, point ->
                        val y = baseline + (baseline - point.y) * 0.34f
                        if (index == 0) reflection.moveTo(point.x, y) else {
                            val previous = points[index - 1]
                            val previousY = baseline + (baseline - previous.y) * 0.34f
                            val midX = (previous.x + point.x) / 2f
                            reflection.cubicTo(midX, previousY, midX, y, point.x, y)
                        }
                    }
                    drawPath(reflection, lineBrush, style = androidx.compose.ui.graphics.drawscope.Stroke(thickness.coerceIn(1.5f, 4f), cap = androidx.compose.ui.graphics.StrokeCap.Round), alpha = alpha * 0.32f)
                }
            }
            "RING" -> {
                val cx = size.width / 2f
                val cy = mid
                val average = amps.average().toFloat().coerceIn(0.08f, 1f)
                val radiusValue = minOf(size.width, visualHeight) * (0.34f + average * 0.04f)
                if (glow > 0.05f) drawCircle(primary.copy(alpha = alpha * glow * 0.28f), radius = radiusValue + (4f + glow * 8f).dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke((6f + glow * 10f).dp.toPx()))
                drawCircle(primary.copy(alpha = alpha * 0.45f), radius = radiusValue, center = androidx.compose.ui.geometry.Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx()))
                for (i in 0 until count) {
                    val angle = (2.0 * Math.PI * i / count - Math.PI / 2.0).toFloat()
                    val length = minOf(size.width, visualHeight) * 0.16f * amps[i]
                    val c = colorAt(i)
                    drawLine(c, androidx.compose.ui.geometry.Offset(cx + kotlin.math.cos(angle) * radiusValue, cy + kotlin.math.sin(angle) * radiusValue), androidx.compose.ui.geometry.Offset(cx + kotlin.math.cos(angle) * (radiusValue + length), cy + kotlin.math.sin(angle) * (radiusValue + length)), thickness.coerceIn(2f, 6f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            "GLOW_PULSE" -> {
                val energy = amps.take((count / 3).coerceAtLeast(3)).average().toFloat().coerceIn(0.1f, 1f)
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, mid)
                val radiusValue = minOf(size.width, visualHeight) * (0.25f + 0.25f * energy)
                drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = alpha * (0.55f + glow * 0.35f)), secondary.copy(alpha = alpha * 0.32f), Color.Transparent), center = center, radius = radiusValue), radius = radiusValue, center = center)
                drawCircle(primary.copy(alpha = alpha * 0.85f), radius = radiusValue * 0.62f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke((2f + glow * 2f).dp.toPx()))
                drawCircle(secondary.copy(alpha = alpha * 0.55f), radius = radiusValue * 0.38f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
            }
            "DOTS" -> {
                val baseline = if (safe.mirrorReflection) top + visualHeight * 0.72f else bottom
                val step = size.width / count
                val dotRadius = (thickness * 0.95f).coerceIn(2.5.dp.toPx(), 7.dp.toPx())
                for (i in 0 until count) {
                    val x = step * (i + 0.5f)
                    val y = baseline - (baseline - top) * amps[i] * 0.84f
                    val c = colorAt(i)
                    if (glow > 0.05f) drawCircle(c.copy(alpha = alpha * glow * 0.3f), radius = dotRadius * (1.8f + glow * 1.1f), center = androidx.compose.ui.geometry.Offset(x, y))
                    drawCircle(c, radius = dotRadius, center = androidx.compose.ui.geometry.Offset(x, y))
                    if (safe.mirrorReflection) drawCircle(c.copy(alpha = alpha * 0.28f), radius = dotRadius * 0.8f, center = androidx.compose.ui.geometry.Offset(x, baseline + (baseline - y) * 0.32f))
                }
            }
        }
    }
}

@Composable
fun MiniVisualizer(
    pal: VibePalette,
    audio: AudioState,
    modifier: Modifier = Modifier,
    config: StudioVisualizerConfig = StudioVisualizerConfig()
) {
    StudioVisualizerCanvas(config = config, pal = pal, isPlaying = audio.isPlaying, modifier = modifier, coverSource = audio.currentArtwork)
}

// ---------- Now Playing Bar ----------

@Composable
fun NowPlayingBar(controller: AppController, pal: VibePalette) {
    val st by controller.audio.state.collectAsState()
    val lyricsListState = rememberLazyListState()
    val activeLyricsLine = LyricsClient.activeLineIndex(controller.lyricsSyncedLines, st.positionMs)
    LaunchedEffect(controller.showLyrics, controller.lyricsTrackId, activeLyricsLine) {
        if (controller.showLyrics && activeLyricsLine >= 0 && controller.lyricsSyncedLines.isNotEmpty()) {
            lyricsListState.animateScrollToItem(activeLyricsLine)
        }
    }
    val queue = controller.queue
    val idx = controller.queueIndex
    val hasTrack = st.currentUri != null || controller.resolvingId != null
    var dragPos by remember(st.currentUri) { mutableStateOf<Float?>(null) }
    var queueMenuExpanded by remember { mutableStateOf(false) }
    val duration = st.durationMs.coerceAtLeast(0L)
    val position = dragPos?.toLong() ?: st.positionMs.coerceAtLeast(0L)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(pal.surfaceColor, pal.cardColor.copy(alpha = 0.96f), pal.surfaceColor)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f))
    ) {
        val wide = maxWidth >= 820.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(
                    source = st.currentArtwork,
                    size = if (wide) 54.dp else 46.dp,
                    pal = pal,
                    cornerRadius = 10.dp,
                    modifier = Modifier.clickable { controller.navigate("player") }
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            controller.resolvingId != null -> "Подготавливаем трек…"
                            st.currentTitle.isNotBlank() -> st.currentTitle
                            else -> "Ничего не играет"
                        },
                        color = pal.textColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = st.currentArtist.ifBlank { "Выберите музыку для воспроизведения" },
                        color = pal.textColor.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!wide) {
                        MiniVisualizer(pal, st, Modifier.fillMaxWidth().height(20.dp), controller.visualizerConfig)
                    }
                    if (wide && queue.isNotEmpty() && idx in queue.indices) {
                        Text(
                            "Трек ${idx + 1} из ${queue.size}",
                            color = pal.accentColor.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { controller.previous() }, enabled = queue.isNotEmpty()) {
                    Icon(Icons.Default.SkipPrevious, "Назад", tint = pal.textColor.copy(alpha = if (queue.isEmpty()) 0.3f else 0.9f))
                }
                Box(
                    modifier = Modifier
                        .size(((if (wide) 52f else 44f) * pal.buttonScale).coerceIn(38f, 68f).dp)
                        .clip(CircleShape)
                        .background(if (hasTrack) pal.accentColor else pal.accentColor.copy(alpha = 0.45f))
                        .clickable(enabled = hasTrack) { controller.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    if (controller.resolvingId != null) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(
                            if (st.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(if (wide) 30.dp else 25.dp)
                        )
                    }
                }
                IconButton(onClick = { controller.next() }, enabled = queue.isNotEmpty()) {
                    Icon(Icons.Default.SkipNext, "Вперёд", tint = pal.textColor.copy(alpha = if (queue.isEmpty()) 0.3f else 0.9f))
                }
                if (wide) {
                    Spacer(Modifier.width(8.dp))
                    MiniVisualizer(pal, st, Modifier.size(78.dp, 38.dp), controller.visualizerConfig)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.VolumeUp, null, tint = pal.textColor.copy(alpha = 0.75f), modifier = Modifier.size(19.dp))
                    Slider(
                        value = st.volume.toFloat(),
                        onValueChange = { controller.setVolume(it.toInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.width(96.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = pal.accentColor,
                            activeTrackColor = pal.accentColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                        )
                    )
                    ActionButton(
                        text = "${"%.2g".format(st.rate)}x",
                        pal = pal,
                        modifier = Modifier.padding(start = 4.dp),
                        onClick = {
                            val seq = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                            val next = seq.firstOrNull { it > st.rate + 0.01f } ?: seq.first()
                            controller.setRate(next)
                        }
                    )
                    IconButton(
                        onClick = { controller.toggleShuffle() },
                        enabled = queue.size > 1
                    ) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Перемешивание",
                            tint = if (controller.shuffle) pal.accentColor else pal.textColor.copy(alpha = 0.75f)
                        )
                    }
                    IconButton(
                        onClick = { controller.cycleRepeat() },
                        enabled = queue.isNotEmpty()
                    ) {
                        Icon(
                            if (controller.repeatMode == DesktopRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = when (controller.repeatMode) {
                                DesktopRepeatMode.ALL -> "Повтор всей очереди"
                                DesktopRepeatMode.ONE -> "Повтор одного трека"
                                DesktopRepeatMode.OFF -> "Повтор выключен"
                            },
                            tint = if (controller.repeatMode == DesktopRepeatMode.OFF)
                                pal.textColor.copy(alpha = 0.55f) else pal.accentColor
                        )
                    }
                }
                Box {
                    ActionButton(
                        text = "Очередь",
                        pal = pal,
                        modifier = Modifier.padding(start = 6.dp),
                        enabled = queue.isNotEmpty(),
                        onClick = { queueMenuExpanded = true }
                    )
                    DropdownMenu(
                        expanded = queueMenuExpanded,
                        onDismissRequest = { queueMenuExpanded = false },
                        modifier = Modifier.background(pal.cardColor)
                    ) {
                        Text("Очередь воспроизведения", color = pal.textColor, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        queue.forEachIndexed { queueItemIndex, item ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(item.title, color = if (queueItemIndex == idx) pal.accentColor else pal.textColor,
                                            fontWeight = if (queueItemIndex == idx) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.artist, color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                },
                                onClick = { queueMenuExpanded = false; controller.playFromQueue(queueItemIndex) },
                                trailingIcon = {
                                    Text(if (queueItemIndex == idx) "Играет" else "Убрать",
                                        color = if (queueItemIndex == idx) pal.accentColor else pal.textColor.copy(alpha = 0.65f),
                                        fontSize = 10.sp,
                                        modifier = Modifier.clickable {
                                            if (queueItemIndex != idx) controller.removeQueueItem(queueItemIndex)
                                            queueMenuExpanded = false
                                        })
                                }
                            )
                        }
                    }
                }
                ActionButton(
                    text = "Текст",
                    pal = pal,
                    modifier = Modifier.padding(start = 6.dp),
                    enabled = hasTrack,
                    onClick = { controller.loadLyrics() }
                )
                ActionButton(
                    text = "EQ",
                    pal = pal,
                    modifier = Modifier.padding(start = 6.dp),
                    primary = controller.settings.eqEnabled,
                    onClick = { controller.navigate("custom") }
                )
                ActionButton(
                    text = when {
                        controller.sleepTimerStopAtEndOfTrack -> "До конца"
                        controller.sleepTimerMinutes > 0 -> "Сон ${controller.sleepTimerMinutes}м"
                        else -> "Сон"
                    },
                    pal = pal,
                    modifier = Modifier.padding(start = 6.dp),
                    primary = controller.sleepTimerMinutes > 0 || controller.sleepTimerStopAtEndOfTrack,
                    onClick = { controller.cycleSleepTimer() }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatMs(position), color = pal.textColor.copy(alpha = 0.6f), fontSize = 10.sp, modifier = Modifier.width(42.dp))
                Slider(
                    value = position.coerceIn(0L, duration.coerceAtLeast(1L)).toFloat(),
                    onValueChange = { dragPos = it },
                    onValueChangeFinished = {
                        dragPos?.let { controller.audio.seekTo(it.toLong()) }
                        dragPos = null
                    },
                    enabled = duration > 0 && st.currentUri != null,
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    modifier = Modifier.weight(1f).height(22.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = pal.accentColor,
                        activeTrackColor = pal.accentColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.12f),
                        disabledThumbColor = pal.accentColor.copy(alpha = 0.3f),
                        disabledActiveTrackColor = pal.accentColor.copy(alpha = 0.3f),
                        disabledInactiveTrackColor = Color.White.copy(alpha = 0.08f)
                    )
                )
                Text(formatMs(duration), color = pal.textColor.copy(alpha = 0.6f), fontSize = 10.sp, modifier = Modifier.width(42.dp))
            }
        }
    }

    if (controller.showLyrics) {
        AlertDialog(
            onDismissRequest = { controller.showLyrics = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Текст песни")
                    Text(
                        controller.lyricsTrackTitle,
                        color = pal.textColor.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (controller.lyricsTrackArtist.isNotBlank()) {
                        Text(
                            controller.lyricsTrackArtist,
                            color = pal.textColor.copy(alpha = 0.52f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.width(460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when {
                        controller.lyricsLoading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = pal.accentColor,
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("Ищем текст песни…", color = pal.textColor, fontWeight = FontWeight.SemiBold)
                                        Text("Проверяем доступные источники.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        controller.lyricsError.isNotBlank() -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    if (controller.lyricsError.contains("не найден", ignoreCase = true))
                                        "Для этой песни пока нет текста."
                                    else controller.lyricsError,
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 14.sp
                                )
                                Text(
                                    "Проверьте подключение и попробуйте ещё раз.",
                                    color = pal.textColor.copy(alpha = 0.56f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                        controller.lyricsSyncedLines.isNotEmpty() -> {
                            Text(
                                "Синхронизированный текст",
                                color = pal.accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            LazyColumn(
                                state = lyricsListState,
                                modifier = Modifier.heightIn(min = 180.dp, max = 480.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(
                                    controller.lyricsSyncedLines,
                                    key = { index, line -> "${line.timeMs}-$index" }
                                ) { index, line ->
                                    val active = index == activeLyricsLine
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (active) pal.accentColor.copy(alpha = 0.16f)
                                                else Color.Transparent
                                            )
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            formatMs(line.timeMs),
                                            color = if (active) pal.accentColor else pal.textColor.copy(alpha = 0.42f),
                                            fontSize = 10.sp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            line.text,
                                            color = if (active) pal.accentColor else pal.textColor.copy(alpha = 0.84f),
                                            fontSize = 14.sp,
                                            lineHeight = 22.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                        controller.lyricsText.isNotBlank() -> {
                            Text(
                                "Текст без синхронизации",
                                color = pal.textColor.copy(alpha = 0.58f),
                                fontSize = 11.sp
                            )
                            LazyColumn(
                                state = lyricsListState,
                                modifier = Modifier.heightIn(min = 180.dp, max = 480.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                itemsIndexed(controller.lyricsText.lines().filter { it.isNotBlank() }) { _, line ->
                                    Text(
                                        line,
                                        color = pal.textColor.copy(alpha = 0.9f),
                                        fontSize = 14.sp,
                                        lineHeight = 23.sp,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Текст пока не загружен.", color = pal.textColor.copy(alpha = 0.62f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (controller.lyricsError.isNotBlank()) {
                        TextButton(onClick = { controller.loadLyrics() }) {
                            Text("Повторить", color = pal.accentColor)
                        }
                    }
                    TextButton(onClick = { controller.showLyrics = false }) {
                        Text("Закрыть", color = pal.accentColor)
                    }
                }
            },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor
        )
    }
}

fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

@Composable
fun ToastHost(controller: AppController, pal: VibePalette) {
    val msg = controller.toast ?: return
    Box(modifier = Modifier.fillMaxSize().padding(bottom = 112.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
            color = if (controller.toastError) Color(0xFF7F1D1D) else pal.cardColor,
            contentColor = pal.textColor,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 12.dp
        ) {
            Text(msg, modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun BusyOverlay(controller: AppController, pal: VibePalette) {
    if (!controller.busy) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f)),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(pal, corner = 18.dp) {
            Row(
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(color = pal.accentColor, modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                Text(controller.busyLabel.ifBlank { "Подождите…" }, color = pal.textColor, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
