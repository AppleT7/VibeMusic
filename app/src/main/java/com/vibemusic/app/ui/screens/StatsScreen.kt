package com.vibemusic.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.vibemusic.app.data.local.ArtistStatRow
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackStatRow
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class StatsSummary(
    val totalListenMs: Long = 0L,
    val totalPlays: Int = 0,
    val streakDays: Int = 0,
    val completionPct: Int = 0,
    val hourlyBuckets: IntArray = IntArray(24),
    val peakHour: Int = 20,
    val personaLabel: String = "Вечерний меломан",
    val topArtists: List<ArtistStatRow> = emptyList(),
    val topTracks: List<TrackStatRow> = emptyList()
)

@Composable
fun StatsScreen(
    stats: StatsSummary,
    allTracks: List<TrackEntity>,
    account: SocialAccountState = SocialAccountState(),
    onOpenAccount: () -> Unit = {},
    onBack: () -> Unit,
    onLoadPeriod: (Int) -> Unit,
    onPlayTrackByTitle: (String, String) -> Unit
) {
    if (!account.isSignedIn) {
        AccountGateScreen(
            title = "Vibe Wrapped • Статистика",
            message = "Войдите в аккаунт, чтобы вести статистику прослушиваний: часы в приложении, любимые треки, топ артистов и графики.",
            onBack = onBack,
            onOpenAccount = onOpenAccount
        )
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedDays by remember { mutableIntStateOf(30) }
    var showWrappedStories by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDays) {
        onLoadPeriod(selectedDays)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                    }
                    Text("Vibe Wrapped • Статистика", style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        // Period Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(7 to "7 дней", 30 to "30 дней", 365 to "Год", 0 to "Всё время").forEach { (days, label) ->
                    FilterChip(
                        selected = selectedDays == days,
                        onClick = { selectedDays = days },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SpotifyGreen,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Hero Wrapped Stories Button
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(SpotifyGreen, Color(0xFF14532D))))
                    .clickable { showWrappedStories = true }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Открыть Vibe Wrapped Stories", style = MaterialTheme.typography.titleMedium, color = Color.Black, fontWeight = FontWeight.ExtraBold)
                        Text("Красивые слайды с вашими итогами — можно сохранить и отправить", style = MaterialTheme.typography.labelMedium, color = Color.Black.copy(alpha = 0.8f))
                    }
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.Black, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Summary KPI Cards (2x2)
        item {
            val totalMin = (stats.totalListenMs / 60_000L).toInt()
            val hrs = totalMin / 60
            val remMin = totalMin % 60
            val timeStr = if (hrs > 0) "${hrs}ч ${remMin}м" else "${remMin} мин"

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiBox(title = "Время музыки", value = timeStr, modifier = Modifier.weight(1f))
                    KpiBox(title = "Прослушиваний", value = "${stats.totalPlays}", modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiBox(title = "Серия дней", value = "${stats.streakDays} дн.", modifier = Modifier.weight(1f))
                    KpiBox(title = "Дослушано", value = "${stats.completionPct}%", modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // 24-Hour Listening Activity Chart
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Активность по часам суток", style = MaterialTheme.typography.titleMedium)
                Text("${stats.personaLabel} • Пик в ${String.format("%02d:00", stats.peakHour)}", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen)
                Spacer(Modifier.height(12.dp))
                val maxVal = (stats.hourlyBuckets.maxOrNull() ?: 1).coerceAtLeast(1)
                Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                    val slotW = size.width / 24f
                    val barW = (slotW * 0.65f).coerceAtLeast(3f)
                    stats.hourlyBuckets.forEachIndexed { hr, cnt ->
                        val h = (cnt.toFloat() / maxVal.toFloat() * size.height).coerceAtLeast(4.dp.toPx())
                        val x = hr * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = if (hr == stats.peakHour) SpotifyGreen else SpotifyGreen.copy(alpha = 0.42f),
                            topLeft = Offset(x, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("00:00", style = MaterialTheme.typography.labelMedium)
                    Text("06:00", style = MaterialTheme.typography.labelMedium)
                    Text("12:00", style = MaterialTheme.typography.labelMedium)
                    Text("18:00", style = MaterialTheme.typography.labelMedium)
                    Text("23:00", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Top Artists
        if (stats.topArtists.isNotEmpty()) {
            item {
                Text("Топ исполнители", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            val topMax = stats.topArtists.firstOrNull()?.totalMs?.coerceAtLeast(1L) ?: 1L
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    stats.topArtists.forEachIndexed { idx, row ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SpotifyCard)
                                .padding(12.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${idx + 1}. ${row.artist}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${(row.totalMs / 60_000L).coerceAtLeast(1)} мин", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (row.totalMs.toFloat() / topMax.toFloat()).coerceIn(0.05f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                color = SpotifyGreen,
                                trackColor = Color(0xFF2D2D2D)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        // Top Tracks (fallback to TrackEntity playCount if play_events yet sparse)
        val fallbackTopTracks = allTracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(10)
        if (stats.topTracks.isNotEmpty() || fallbackTopTracks.isNotEmpty()) {
            item {
                Text("Топ треки", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (stats.topTracks.isNotEmpty()) {
                        stats.topTracks.forEachIndexed { idx, t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpotifyCard)
                                    .clickable { onPlayTrackByTitle(t.title, t.artist) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen, modifier = Modifier.width(34.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${t.plays}x", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                            }
                        }
                    } else {
                        fallbackTopTracks.forEachIndexed { idx, t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpotifyCard)
                                    .clickable { onPlayTrackByTitle(t.title, t.artist) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen, modifier = Modifier.width(34.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${t.playCount}x", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWrappedStories) {
        WrappedStoriesOverlay(
            stats = stats,
            onShareCard = { headline, subline, bodyLines ->
                scope.launch {
                    shareWrappedCard(context, headline, subline, bodyLines, SpotifyGreen.toArgb())
                }
            },
            onDismiss = { showWrappedStories = false }
        )
    }
}

@Composable
private fun KpiBox(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SpotifyCard)
            .padding(14.dp)
    ) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = SpotifyGreen, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(title, style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
    }
}

@Composable
private fun WrappedStoriesOverlay(
    stats: StatsSummary,
    onShareCard: (String, String, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val totalMin = (stats.totalListenMs / 60_000L).toInt()
    val slides = listOf(
        Triple(
            "Твой Vibe Wrapped",
            "За выбранный период",
            listOf("${totalMin} минут музыки", "${stats.totalPlays} включений", "Серия: ${stats.streakDays} дн. подряд")
        ),
        Triple(
            "Топ артист",
            stats.topArtists.firstOrNull()?.artist ?: "Пока мало данных",
            stats.topArtists.take(5).mapIndexed { i, a -> "${i + 1}. ${a.artist} (${(a.totalMs / 60_000L).coerceAtLeast(1)} мин)" }
        ),
        Triple(
            "Любимые треки",
            stats.topTracks.firstOrNull()?.title ?: "Запустите музыку",
            stats.topTracks.take(5).mapIndexed { i, t -> "${i + 1}. ${t.artist} — ${t.title}" }
        ),
        Triple(
            stats.personaLabel,
            "Пик активности: ${String.format("%02d:00", stats.peakHour)}",
            listOf("Дослушивания до конца: ${stats.completionPct}%", "VibeMusic Personal Stats")
        )
    )
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val gradients = listOf(
        listOf(Color(0xFF1DB954), Color(0xFF0A2E1A)),
        listOf(Color(0xFF8B5CF6), Color(0xFF1E103C)),
        listOf(Color(0xFFEC4899), Color(0xFF2D0A1D)),
        listOf(Color(0xFF0EA5E9), Color(0xFF0B1F33))
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val (head, sub, lines) = slides[page]
                val grad = gradients[page % gradients.size]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(grad))
                        .padding(28.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(head, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(sub, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))
                        lines.forEach { line ->
                            Text(line, fontSize = 17.sp, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }

                    Button(
                        onClick = { onShareCard(head, sub, lines) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)
                    ) {
                        Icon(Icons.Default.Share, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Поделиться карточкой", fontWeight = FontWeight.Bold)
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
    }
}

private suspend fun shareWrappedCard(
    context: Context,
    headline: String,
    subline: String,
    bodyLines: List<String>,
    accentInt: Int
) = withContext(Dispatchers.IO) {
    runCatching {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), accentInt, 0xFF0A0A0A.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 68f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE5FFE5.toInt()
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 40f
        }
        canvas.drawText(headline.take(28), 90f, 260f, headPaint)
        canvas.drawText(subline.take(32), 90f, 350f, subPaint)
        var y = 500f
        bodyLines.take(6).forEach { line ->
            canvas.drawText(line.take(36), 90f, y, bodyPaint)
            y += 80f
        }
        canvas.drawText("VibeMusic • Vibe Wrapped", 90f, h - 120f, subPaint)

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "wrapped_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()

        val uri = FileProvider.getUriForFile(context, "com.vibemusic.app.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(Intent.createChooser(intent, "Поделиться Vibe Wrapped").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}
