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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.ui.draw.clipToBounds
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
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.lerp(pal.cardColor, Color.White, 0.035f),
                        pal.cardColor
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f), shape)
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
fun FavoriteHeartButton(
    isFavorite: Boolean,
    pal: VibePalette,
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(size)) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (isFavorite) "Убрать из любимых" else "Добавить в любимые",
            tint = if (isFavorite) pal.accentColor else pal.textColor.copy(alpha = 0.45f),
            modifier = Modifier.size(iconSize)
        )
    }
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

private val navGroups = listOf(
    "ОБЗОР" to listOf(
        NavItem("home", "Главная", Icons.Default.Home),
        NavItem("charts", "Чарты", Icons.Default.BarChart),
        NavItem("search", "Поиск и загрузка", Icons.Default.Search)
    ),
    "МОЯ МУЗЫКА" to listOf(
        NavItem("library", "Библиотека", Icons.Default.LibraryMusic),
        NavItem("collection", "Коллекция", Icons.Default.LibraryMusic),
        NavItem("stats", "Статистика", Icons.Default.BarChart)
    ),
    "СООБЩЕСТВО" to listOf(
        NavItem("community", "Сообщество", Icons.Default.Cloud),
        NavItem("social", "Друзья и чат", Icons.Default.Groups)
    ),
    "НАСТРОЙКИ" to listOf(
        NavItem("account", "Аккаунт", Icons.Default.AccountCircle),
        NavItem("custom", "Оформление", Icons.Default.Palette),
        NavItem("settings", "Настройки", Icons.Default.Settings)
    )
)

@Composable
fun Sidebar(controller: AppController, pal: VibePalette) {
    Column(
        modifier = Modifier
            .width(232.dp)
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.lerp(pal.surfaceColor, pal.accentColor, 0.04f),
                        pal.surfaceColor,
                        pal.bgColor
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.05f))
            .padding(vertical = 16.dp, horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clickable { controller.navigate("home") },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(listOf(pal.accentColor, androidx.compose.ui.graphics.lerp(pal.accentColor, Color.White, 0.25f)))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("♪", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 21.sp)
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text("VibeMusic", color = pal.textColor, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("v${AppBuildInfo.version}", color = pal.textColor.copy(alpha = 0.45f), fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            navGroups.forEachIndexed { groupIdx, (header, items) ->
                if (groupIdx > 0) Spacer(Modifier.height(10.dp))
                Text(
                    header,
                    color = pal.textColor.copy(alpha = 0.36f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                items.forEach { item ->
                    val selected = controller.currentScreen == item.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) pal.accentColor.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { controller.navigate(item.id) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(if (selected) pal.accentColor else Color.Transparent)
                        )
                        Spacer(Modifier.width(9.dp))
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            tint = if (selected) pal.accentColor else pal.textColor.copy(alpha = 0.68f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            item.label,
                            color = if (selected) pal.textColor else pal.textColor.copy(alpha = 0.82f),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val session = controller.session
        if (session != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                    .clickable { controller.navigate("account") }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(pal.accentColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(session.displayName.take(1).uppercase(), color = pal.accentColor, fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(session.displayName, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(session.publicId.ifBlank { "Профиль" }, color = pal.accentColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = { controller.logout() }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Logout, "Выйти", tint = pal.textColor.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.accentColor.copy(alpha = 0.10f))
                    .border(1.dp, pal.accentColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .clickable { controller.navigate("account") }
                    .padding(12.dp)
            ) {
                Text("Войти в аккаунт", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Синхронизация и друзья", color = pal.accentColor, fontSize = 10.sp)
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
            .height(60.dp)
            .background(pal.bgColor.copy(alpha = 0.94f))
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            color = pal.textColor,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (controller.currentScreen != "search") {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                        .clickable { controller.navigate("search") }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Search, null, tint = pal.textColor.copy(alpha = 0.72f), modifier = Modifier.size(15.dp))
                        Text("Поиск", color = pal.textColor.copy(alpha = 0.82f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            val ambientActive = controller.ambientVolumes.values.any { it > 0.01f }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (ambientActive) pal.accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f))
                    .border(1.dp, if (ambientActive) pal.accentColor.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                    .clickable { controller.showAmbientDialog = true }
                    .padding(horizontal = 13.dp, vertical = 7.dp)
            ) {
                Text(
                    if (ambientActive) "Звуки ●" else "Звуки",
                    color = if (ambientActive) pal.accentColor else pal.textColor.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val s = controller.session
            if (s != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pal.accentColor.copy(alpha = 0.14f))
                        .border(1.dp, pal.accentColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .clickable { controller.navigate("account") }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        s.displayName.ifBlank { s.publicId },
                        color = pal.accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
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

    Canvas(modifier = modifier.clipToBounds()) {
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
                val effectiveCount = minOf(count, (size.width / 4.dp.toPx()).toInt().coerceAtLeast(6))
                val effectiveGap = gap.coerceAtMost((size.width / (effectiveCount * 3f)).coerceAtLeast(1f))
                val baseline = if (safe.mirrorReflection) top + visualHeight * 0.72f else bottom
                val reflected = bottom - baseline
                val slot = ((size.width - effectiveGap * (effectiveCount - 1)) / effectiveCount).coerceAtLeast(1.5f)
                val width = slot.coerceAtMost(thickness * 2.8f).coerceAtLeast(1.5f)
                val startX = (size.width - (effectiveCount * width + effectiveGap * (effectiveCount - 1))) / 2f
                for (i in 0 until effectiveCount) {
                    val sampleIdx = (i * count / effectiveCount).coerceIn(0, count - 1)
                    val x = startX + i * (width + effectiveGap)
                    val height = (baseline - top) * amps[sampleIdx] * 0.94f
                    val c = colorAt(sampleIdx)
                    if (glow > 0.05f && size.width > 120f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(c.copy(alpha = alpha * glow * 0.28f), topLeft = androidx.compose.ui.geometry.Offset(x - pad * 0.5f, baseline - height - pad * 0.35f), size = androidx.compose.ui.geometry.Size(width + pad, height + pad * 0.5f), cornerRadius = radius)
                    }
                    drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = alpha * 0.45f)), startY = baseline - height, endY = baseline), topLeft = androidx.compose.ui.geometry.Offset(x, baseline - height), size = androidx.compose.ui.geometry.Size(width, height), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val py = (baseline - (baseline - top) * dynamics.peaks[sampleIdx] * 0.94f - 3.dp.toPx()).coerceAtLeast(top)
                        drawRoundRect(Color.White.copy(alpha = alpha * 0.9f), topLeft = androidx.compose.ui.geometry.Offset(x, py), size = androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                    if (safe.mirrorReflection && reflected > 4f) {
                        val rh = reflected * amps[sampleIdx] * 0.88f
                        drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.36f), Color.Transparent), startY = baseline + 2f, endY = baseline + 2f + rh), topLeft = androidx.compose.ui.geometry.Offset(x, baseline + 2f), size = androidx.compose.ui.geometry.Size(width, rh), cornerRadius = radius)
                    }
                }
            }
            "MIRRORED_BARS" -> {
                val effectiveCount = minOf(count, (size.width / 4.dp.toPx()).toInt().coerceAtLeast(6))
                val effectiveGap = gap.coerceAtMost((size.width / (effectiveCount * 3f)).coerceAtLeast(1f))
                val slot = ((size.width - effectiveGap * (effectiveCount - 1)) / effectiveCount).coerceAtLeast(1.5f)
                val width = slot.coerceAtMost(thickness * 2.8f).coerceAtLeast(1.5f)
                val startX = (size.width - (effectiveCount * width + effectiveGap * (effectiveCount - 1))) / 2f
                for (i in 0 until effectiveCount) {
                    val sampleIdx = (i * count / effectiveCount).coerceIn(0, count - 1)
                    val x = startX + i * (width + effectiveGap)
                    val half = visualHeight * 0.46f * amps[sampleIdx]
                    val c = colorAt(sampleIdx)
                    if (glow > 0.05f && size.width > 120f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(c.copy(alpha = alpha * glow * 0.26f), topLeft = androidx.compose.ui.geometry.Offset(x - pad * 0.5f, mid - half - pad * 0.35f), size = androidx.compose.ui.geometry.Size(width + pad, half * 2f + pad * 0.7f), cornerRadius = radius)
                    }
                    drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.72f), Color.White.copy(alpha = alpha * 0.85f), c.copy(alpha = alpha * 0.72f)), startY = mid - half, endY = mid + half), topLeft = androidx.compose.ui.geometry.Offset(x, mid - half), size = androidx.compose.ui.geometry.Size(width, half * 2f), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val cap = (visualHeight * 0.46f * dynamics.peaks[sampleIdx] + 2.dp.toPx()).coerceAtMost(visualHeight * 0.46f)
                        drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(x, mid - cap), size = androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                        drawRoundRect(c.copy(alpha = alpha * 0.65f), topLeft = androidx.compose.ui.geometry.Offset(x, mid + cap - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(width, 2.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                }
            }
            "SOUNDCLOUD_WAVE" -> {
                val effectiveCount = minOf(count, (size.width / 3.5.dp.toPx()).toInt().coerceAtLeast(6))
                val effectiveGap = gap.coerceAtMost((size.width / (effectiveCount * 3f)).coerceAtLeast(1f))
                val splitY = top + visualHeight * 0.66f
                val slot = ((size.width - effectiveGap * (effectiveCount - 1)) / effectiveCount).coerceAtLeast(1.4f)
                val width = slot.coerceAtMost(thickness * 2.4f).coerceAtLeast(1.4f)
                val startX = (size.width - (effectiveCount * width + effectiveGap * (effectiveCount - 1))) / 2f
                for (i in 0 until effectiveCount) {
                    val sampleIdx = (i * count / effectiveCount).coerceIn(0, count - 1)
                    val x = startX + i * (width + effectiveGap)
                    val up = (splitY - top) * amps[sampleIdx] * 0.92f
                    val down = (bottom - splitY) * amps[sampleIdx] * 0.8f
                    val c = colorAt(sampleIdx).copy(alpha = if (i < effectiveCount / 2) alpha else alpha * 0.56f)
                    if (glow > 0.05f && size.width > 120f && i < effectiveCount / 2) drawRoundRect(c.copy(alpha = alpha * glow * 0.25f), topLeft = androidx.compose.ui.geometry.Offset(x - 1.5.dp.toPx(), splitY - up - 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(width + 3.dp.toPx(), up + 3.dp.toPx()), cornerRadius = radius)
                    drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(x, splitY - up), size = androidx.compose.ui.geometry.Size(width, up), cornerRadius = radius)
                    drawRoundRect(c.copy(alpha = c.alpha * 0.44f), topLeft = androidx.compose.ui.geometry.Offset(x, splitY + 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(width, down), cornerRadius = radius)
                    if (safe.peakCaps) {
                        val py = (splitY - (splitY - top) * dynamics.peaks[sampleIdx] * 0.92f - 3.dp.toPx()).coerceAtLeast(top)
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
    val currentItem = queue.getOrNull(idx)
    val hasTrack = st.currentUri != null || controller.resolvingId != null
    var dragPos by remember(st.currentUri) { mutableStateOf<Float?>(null) }
    var queueMenuExpanded by remember { mutableStateOf(false) }
    val duration = st.durationMs.coerceAtLeast(0L)
    val position = dragPos?.toLong() ?: st.positionMs.coerceAtLeast(0L)
    val isFav = currentItem != null && controller.isFavorite(currentItem)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .background(
                Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.lerp(pal.surfaceColor, pal.cardColor, 0.45f),
                        pal.bgColor
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.07f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // LEFT: Cover + Title/Artist + Heart
        Row(
            modifier = Modifier.weight(0.30f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Artwork(
                source = st.currentArtwork,
                size = 56.dp,
                pal = pal,
                cornerRadius = 10.dp,
                modifier = Modifier.clickable { controller.navigate("player") }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        controller.resolvingId != null -> controller.resolvingStatus.ifBlank { "Загружаем…" }
                        st.currentTitle.isNotBlank() -> st.currentTitle
                        else -> "Ничего не играет"
                    },
                    color = if (controller.resolvingId != null) pal.accentColor else pal.textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { if (hasTrack) controller.navigate("player") }
                )
                ClickableArtistsText(
                    rawArtist = st.currentArtist.ifBlank { "Выберите трек" },
                    color = pal.textColor.copy(alpha = 0.62f),
                    fontSize = 11.sp,
                    onArtistClick = { if (st.currentArtist.isNotBlank()) controller.openSingleArtist(it) }
                )
            }
            IconButton(
                onClick = { currentItem?.let { controller.toggleFavorite(it) } },
                enabled = currentItem != null,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFav) "Убрать из любимых" else "Добавить в любимые",
                    tint = if (isFav) pal.accentColor else pal.textColor.copy(alpha = 0.58f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // CENTER: Transport buttons neatly above seekbar (ZERO overlap!)
        Column(
            modifier = Modifier.weight(0.40f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = { controller.toggleShuffle() }, enabled = queue.size > 1, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Shuffle, "Перемешать", tint = if (controller.shuffle) pal.accentColor else pal.textColor.copy(alpha = 0.6f), modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = { controller.previous() }, enabled = queue.isNotEmpty(), modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Назад", tint = pal.textColor.copy(alpha = if (queue.isEmpty()) 0.3f else 0.9f), modifier = Modifier.size(22.dp))
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (hasTrack) pal.accentColor else pal.accentColor.copy(alpha = 0.4f))
                        .clickable(enabled = hasTrack) { controller.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    if (controller.resolvingId != null) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(if (st.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = Color.Black, modifier = Modifier.size(24.dp))
                    }
                }
                IconButton(onClick = { controller.next() }, enabled = queue.isNotEmpty(), modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.SkipNext, "Вперёд", tint = pal.textColor.copy(alpha = if (queue.isEmpty()) 0.3f else 0.9f), modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = { controller.cycleRepeat() }, enabled = queue.isNotEmpty(), modifier = Modifier.size(30.dp)) {
                    Icon(
                        if (controller.repeatMode == DesktopRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        "Повтор",
                        tint = if (controller.repeatMode == DesktopRepeatMode.OFF) pal.textColor.copy(alpha = 0.55f) else pal.accentColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(formatMs(position), color = pal.textColor.copy(alpha = 0.55f), fontSize = 10.sp, modifier = Modifier.width(34.dp))
                Slider(
                    value = position.coerceIn(0L, duration.coerceAtLeast(1L)).toFloat(),
                    onValueChange = { dragPos = it },
                    onValueChangeFinished = {
                        dragPos?.let { controller.audio.seekTo(it.toLong()) }
                        dragPos = null
                    },
                    enabled = duration > 0 && st.currentUri != null,
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    modifier = Modifier.weight(1f).height(18.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = pal.accentColor,
                        activeTrackColor = pal.accentColor,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        disabledThumbColor = pal.accentColor.copy(alpha = 0.28f),
                        disabledActiveTrackColor = pal.accentColor.copy(alpha = 0.28f),
                        disabledInactiveTrackColor = Color.White.copy(alpha = 0.08f)
                    )
                )
                Text(formatMs(duration), color = pal.textColor.copy(alpha = 0.55f), fontSize = 10.sp, modifier = Modifier.width(34.dp))
            }
        }

        // RIGHT: Properly clipped MiniVisualizer + compact tools + Volume
        Row(
            modifier = Modifier.weight(0.30f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            MiniVisualizer(pal, st, Modifier.size(52.dp, 24.dp), controller.visualizerConfig)
            Spacer(Modifier.width(8.dp))
            Box {
                Text(
                    "Очередь",
                    color = if (queue.isNotEmpty()) pal.textColor.copy(alpha = 0.78f) else pal.textColor.copy(alpha = 0.35f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = queue.isNotEmpty()) { queueMenuExpanded = true }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
                DropdownMenu(
                    expanded = queueMenuExpanded,
                    onDismissRequest = { queueMenuExpanded = false },
                    modifier = Modifier.background(pal.cardColor)
                ) {
                    Text("Очередь (${queue.size})", color = pal.textColor, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    queue.take(30).forEachIndexed { queueItemIndex, item ->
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
                            onClick = { queueMenuExpanded = false; controller.playFromQueue(queueItemIndex) }
                        )
                    }
                }
            }
            Text(
                "Текст",
                color = if (controller.showLyrics) pal.accentColor else pal.textColor.copy(alpha = if (hasTrack) 0.78f else 0.35f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = hasTrack) { if (controller.showLyrics) controller.showLyrics = false else controller.loadLyrics() }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            )
            Text(
                "${"%.2g".format(st.rate)}×",
                color = pal.textColor.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val seq = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                        controller.setRate(seq.firstOrNull { it > st.rate + 0.01f } ?: seq.first())
                    }
                    .padding(horizontal = 5.dp, vertical = 5.dp)
            )
            IconButton(onClick = { controller.toggleMute() }, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (st.volume == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Громкость",
                    tint = pal.textColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Slider(
                value = st.volume.toFloat(),
                onValueChange = { controller.setVolume(it.toInt()) },
                valueRange = 0f..100f,
                modifier = Modifier.width(82.dp).height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = pal.accentColor,
                    activeTrackColor = pal.accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                )
            )
        }
    }

    if (controller.showLyrics && controller.currentScreen != "player") {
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
fun ClickableArtistsText(
    rawArtist: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 12.sp,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    suffix: String = ""
) {
    val parts = remember(rawArtist) {
        com.vibemusic.desktop.core.DesktopStatsAggregator.splitArtists(rawArtist)
    }
    if (parts.isEmpty()) {
        Text(
            rawArtist + suffix,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        parts.forEachIndexed { idx, name ->
            Text(
                text = name,
                color = color,
                fontSize = fontSize,
                fontWeight = fontWeight,
                maxLines = 1,
                modifier = Modifier.clickable { onArtistClick(name) }
            )
            if (idx < parts.lastIndex) {
                Text(", ", color = color.copy(alpha = 0.72f), fontSize = fontSize, fontWeight = fontWeight)
            }
        }
        if (suffix.isNotBlank()) {
            Text(suffix, color = color.copy(alpha = 0.72f), fontSize = fontSize, maxLines = 1)
        }
    }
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
