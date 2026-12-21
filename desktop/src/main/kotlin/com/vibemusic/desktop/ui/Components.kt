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
            val s = controller.session
            if (s != null) {
                PillBadge("${s.publicId} • ${s.role}", pal.accentColor)
            }
        }
    }
}

// ---------- Visualizer Studio renderer ----------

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
        targetValue = (Math.PI.toFloat() * 8f),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(4200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "studioVisualizerPhase"
    )
    val safe = config.normalized()
    if (safe.mode == "OFF") return

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val primary = when (safe.colorMode) {
            "WHITE" -> Color.White
            "COVER" -> coverColor ?: pal.accentColor
            "ACCENT" -> pal.accentColor
            else -> Color(safe.primaryHex)
        }
        val secondary = when (safe.colorMode) {
            "WHITE" -> Color.White
            "ACCENT", "COVER", "CUSTOM" -> primary
            else -> Color(safe.secondaryHex)
        }
        val count = safe.barCount.coerceIn(12, 64)
        val rainbowStops = (0..6).map { Color.hsv((it * 60f + phase * 28f) % 360f, 0.92f, 1f) }
        val gradient = if (safe.colorMode == "RAINBOW") Brush.horizontalGradient(rainbowStops) else Brush.horizontalGradient(listOf(primary, secondary))
        val alpha = safe.opacity.coerceIn(0.18f, 1f)
        fun colorFor(index: Int): Color = if (safe.colorMode == "RAINBOW") Color.hsv((index.toFloat() / count * 360f + phase * 28f) % 360f, 0.92f, 1f) else androidx.compose.ui.graphics.lerp(primary, secondary, index.toFloat() / count.coerceAtLeast(1))
        val energy = if (isPlaying) 1f else 0.24f
        val stroke = safe.thicknessDp.dp.toPx().coerceAtLeast(1f)
        val corner = safe.cornerRadiusDp.dp.toPx()
        fun level(index: Int): Float {
            val sampleIndex = if (safe.centerOutSymmetry) minOf(index, count - 1 - index) else index
            val low = abs(sin(phase * 1.17f + sampleIndex * 0.59f))
            val high = abs(sin(phase * 0.71f + sampleIndex * 0.23f + 1.3f))
            val bass = abs(sin(phase * 0.43f + sampleIndex * 0.12f))
            val raw = 0.12f + low * 0.46f + high * 0.24f + bass * safe.bassBoost * 0.12f
            val softened = 0.28f + abs(sin(phase * 0.36f + sampleIndex * 0.17f)) * 0.72f
            val smoothed = raw * (1f - safe.smoothing * 0.42f) + softened * (safe.smoothing * 0.42f)
            val gained = if (safe.autoGain) (smoothed / 0.62f).coerceIn(0.035f, 1f) else smoothed
            return (gained * safe.sensitivity * energy).coerceIn(0.035f, 1f)
        }
        when (safe.mode) {
            "BARS" -> {
                val gap = safe.barGapDp.dp.toPx().coerceIn(0f, (size.width / count).coerceAtMost(8.dp.toPx()))
                val width = (size.width - gap * (count - 1)) / count
                for (i in 0 until count) {
                    val h = size.height * level(i)
                    val left = i * (width + gap)
                    val top = size.height - h
                    if (safe.glow) drawRoundRect(colorFor(i).copy(alpha = alpha * 0.18f), androidx.compose.ui.geometry.Offset(left - 2.dp.toPx(), top - 2.dp.toPx()), androidx.compose.ui.geometry.Size(width + 4.dp.toPx(), h + 4.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(corner + 3.dp.toPx()))
                    drawRoundRect(brush = gradient, topLeft = androidx.compose.ui.geometry.Offset(left, top), size = androidx.compose.ui.geometry.Size(width, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.coerceAtMost(width / 2f)), alpha = alpha)
                    if (safe.peakCaps) {
                        val peakLevel = (0.25f + 0.65f * abs(sin(phase * 0.38f + i * 0.29f))).coerceIn(0.12f, 0.96f)
                        val capY = size.height * (1f - peakLevel)
                        drawRoundRect(colorFor(i).copy(alpha = alpha), androidx.compose.ui.geometry.Offset(left, capY - 2.dp.toPx()), androidx.compose.ui.geometry.Size(width, 3.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                    if (safe.mirrorReflection) drawRoundRect(colorFor(i).copy(alpha = alpha * 0.12f), androidx.compose.ui.geometry.Offset(left, 0f), androidx.compose.ui.geometry.Size(width, h * 0.24f), androidx.compose.ui.geometry.CornerRadius(corner.coerceAtMost(width / 2f)))
                }
            }
            "MIRRORED_BARS" -> {
                val gap = safe.barGapDp.dp.toPx().coerceIn(0f, (size.width / count).coerceAtMost(8.dp.toPx()))
                val width = (size.width - gap * (count - 1)) / count
                for (i in 0 until count) {
                    val h = size.height * 0.48f * level(i)
                    val left = i * (width + gap)
                    if (safe.glow) drawRoundRect(colorFor(i).copy(alpha = alpha * 0.18f), androidx.compose.ui.geometry.Offset(left - 2.dp.toPx(), size.height / 2f - h - 2.dp.toPx()), androidx.compose.ui.geometry.Size(width + 4.dp.toPx(), h * 2f + 4.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(corner + 3.dp.toPx()))
                    drawRoundRect(brush = gradient, topLeft = androidx.compose.ui.geometry.Offset(left, size.height / 2f - h), size = androidx.compose.ui.geometry.Size(width, h * 2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.coerceAtMost(width / 2f)), alpha = alpha)
                    if (safe.peakCaps) {
                        drawLine(colorFor(i).copy(alpha = alpha), androidx.compose.ui.geometry.Offset(left, size.height / 2f - h - 2.dp.toPx()), androidx.compose.ui.geometry.Offset(left + width, size.height / 2f - h - 2.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(colorFor(i).copy(alpha = alpha), androidx.compose.ui.geometry.Offset(left, size.height / 2f + h + 2.dp.toPx()), androidx.compose.ui.geometry.Offset(left + width, size.height / 2f + h + 2.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
            "SOUNDCLOUD_WAVE" -> {
                val path = Path()
                val mid = size.height / 2f
                for (i in 0..count) {
                    val x = size.width * i / count
                    val value = level(i.coerceAtMost(count - 1))
                    val top = mid - size.height * 0.46f * value
                    val bottom = mid + size.height * 0.46f * value
                    if (i == 0) path.moveTo(x, top) else path.lineTo(x, top)
                    if (i == count) {
                        path.lineTo(x, bottom)
                    }
                }
                for (i in count downTo 0) {
                    val x = size.width * i / count
                    val value = level(i.coerceAtMost(count - 1))
                    path.lineTo(x, mid + size.height * 0.46f * value)
                }
                path.close()
                drawPath(path, brush = gradient, alpha = alpha * 0.76f)
            }
            "SMOOTH_WAVE" -> {
                val path = Path()
                var previousX = 0f
                var previousY = size.height / 2f
                path.moveTo(previousX, previousY)
                for (i in 0..count) {
                    val x = size.width * i / count
                    val y = size.height / 2f - (level(i.coerceAtMost(count - 1)) - 0.45f) * size.height * 0.82f
                    val midX = (previousX + x) / 2f
                    path.quadraticTo(midX, previousY, x, y)
                    previousX = x
                    previousY = y
                }
                drawPath(path, color = primary.copy(alpha = alpha), style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round))
                val secondPath = Path()
                previousX = 0f
                previousY = size.height / 2f
                secondPath.moveTo(previousX, previousY)
                for (i in 0..count) {
                    val x = size.width * i / count
                    val y = size.height / 2f + (level(i.coerceAtMost(count - 1)) - 0.45f) * size.height * 0.82f
                    secondPath.quadraticTo((previousX + x) / 2f, previousY, x, y)
                    previousX = x
                    previousY = y
                }
                drawPath(secondPath, color = secondary.copy(alpha = alpha * 0.78f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = (stroke * 0.78f).coerceAtLeast(1f), cap = StrokeCap.Round))
            }
            "RING" -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val baseRadius = size.minDimension * 0.22f
                val maxLength = size.minDimension * 0.24f
                for (i in 0 until count) {
                    val angle = (2.0 * Math.PI * i / count - Math.PI / 2.0).toFloat()
                    val length = maxLength * level(i)
                    val x1 = cx + kotlin.math.cos(angle) * baseRadius
                    val y1 = cy + kotlin.math.sin(angle) * baseRadius
                    val x2 = cx + kotlin.math.cos(angle) * (baseRadius + length)
                    val y2 = cy + kotlin.math.sin(angle) * (baseRadius + length)
                    drawLine(
                        color = colorFor(i).copy(alpha = alpha),
                        start = androidx.compose.ui.geometry.Offset(x1, y1),
                        end = androidx.compose.ui.geometry.Offset(x2, y2),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(primary.copy(alpha = alpha * 0.42f), radius = baseRadius * 0.72f, center = androidx.compose.ui.geometry.Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
            }
            "GLOW_PULSE" -> {
                val avg = (0 until count.coerceAtMost(16)).map { level(it) }.average().toFloat().coerceIn(0.05f, 1f)
                val radius = size.minDimension * (0.32f + avg * 0.16f)
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(listOf(primary.copy(alpha = alpha * 0.72f), secondary.copy(alpha = alpha * 0.3f), Color.Transparent), center = center, radius = radius * 1.65f),
                    radius = radius * 1.65f,
                    center = center
                )
                drawCircle(primary.copy(alpha = alpha * 0.85f), radius = radius * 0.62f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 1.5f))
            }
            "DOTS" -> {
                val step = size.width / count
                val radius = (stroke * 0.8f).coerceIn(2.dp.toPx(), 7.dp.toPx())
                for (i in 0 until count) {
                    val x = step * (i + 0.5f)
                    val y = size.height * (1f - level(i) * 0.86f)
                    val color = colorFor(i)
                    drawCircle(color.copy(alpha = alpha), radius, androidx.compose.ui.geometry.Offset(x, y))
                    drawCircle(color.copy(alpha = alpha * 0.18f), radius * 1.8f, androidx.compose.ui.geometry.Offset(x, y))
                }
            }
        }

        // Shared finishing passes keep the 2.0 effects available across wave, ring and dot modes.
        if (safe.glow && safe.mode != "BARS" && safe.mode != "MIRRORED_BARS" && safe.mode != "GLOW_PULSE") {
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.72f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(primary.copy(alpha = alpha * 0.20f), secondary.copy(alpha = alpha * 0.08f), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }
        if (safe.mirrorReflection && safe.mode != "BARS" && safe.mode != "MIRRORED_BARS" && safe.mode != "RING" && safe.mode != "GLOW_PULSE") {
            val reflection = Path()
            val baseline = size.height * 0.53f
            reflection.moveTo(0f, baseline)
            for (i in 0..count) {
                val x = size.width * i / count
                val y = baseline + level(i.coerceAtMost(count - 1)) * size.height * 0.28f
                reflection.lineTo(x, y)
            }
            reflection.lineTo(size.width, baseline)
            reflection.close()
            drawPath(
                reflection,
                brush = Brush.verticalGradient(
                    listOf(primary.copy(alpha = alpha * 0.18f), Color.Transparent),
                    startY = baseline,
                    endY = size.height
                )
            )
        }
        if (safe.peakCaps && safe.mode != "BARS" && safe.mode != "MIRRORED_BARS") {
            for (i in 0 until count step 3) {
                val x = size.width * (i + 0.5f) / count
                val y = size.height * (0.50f - level(i) * 0.30f)
                drawLine(
                    colorFor(i).copy(alpha = alpha),
                    androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), y),
                    androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), y),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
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
