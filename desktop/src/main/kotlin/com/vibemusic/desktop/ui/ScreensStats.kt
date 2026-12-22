package com.vibemusic.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.audio.AmbientSound
import com.vibemusic.desktop.core.DesktopStatsAggregator
import com.vibemusic.desktop.core.StatsPeriod
import com.vibemusic.desktop.core.VibePalette

@Composable
fun StatsScreen(c: AppController, pal: VibePalette) {
    var period by remember { mutableStateOf(StatsPeriod.DAYS_30) }
    val snapshot = remember(c.collection.history, period) {
        DesktopStatsAggregator.compute(c.collection.history, period)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = pal.accentColor,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            ActionButton(
                "▶ Моя волна по топ-трекам",
                pal,
                primary = true,
                enabled = snapshot.topTracks.isNotEmpty()
            ) {
                c.startWaveFromTopTracks(snapshot.topTracks.map { it.sampleRecord })
                c.navigate("home")
            }
        }

        // KPI Row
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard("Прослушивания", snapshot.totalPlays.toString(), pal, Modifier.weight(1f))
            val hours = snapshot.totalDurationMs / 3_600_000L
            val mins = (snapshot.totalDurationMs % 3_600_000L) / 60_000L
            KpiCard("Время", if (hours > 0) "${hours}ч ${mins}м" else "${mins} мин", pal, Modifier.weight(1f))
            KpiCard("Исполнители", snapshot.uniqueArtists.toString(), pal, Modifier.weight(1f))
            KpiCard("Серия дней", "${snapshot.streakDays} дн.", pal, Modifier.weight(1f))
        }

        // 24-hour Activity Chart
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Активность по часам", pal)
                val maxVal = (snapshot.hourlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
                    val barCount = 24
                    val gap = 5.dp.toPx()
                    val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
                    for (g in 1..3) {
                        val gy = size.height * (g / 4f)
                        drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, gy), Offset(size.width, gy), 1f)
                    }
                    for (h in 0 until barCount) {
                        val v = snapshot.hourlyCounts.getOrElse(h) { 0 }
                        val ratio = v.toFloat() / maxVal.toFloat()
                        val barH = (size.height * ratio).coerceAtLeast(if (v > 0) 6.dp.toPx() else 2.dp.toPx())
                        drawRoundRect(
                            color = if (v > 0) pal.accentColor else Color.White.copy(alpha = 0.08f),
                            topLeft = Offset(h * (barW + gap), size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { label ->
                        Text(label, color = pal.textColor.copy(alpha = 0.5f), fontSize = 10.sp)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Top Artists (deduplicated)
            GlassCard(pal, Modifier.weight(1f), pal.cardRadius.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Топ исполнителей", pal)
                    if (snapshot.topArtists.isEmpty()) {
                        Text("Пока нет данных за выбранный период.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                    } else {
                        snapshot.topArtists.forEachIndexed { idx, stat ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.03f))
                                    .clickable { c.openArtist(stat.artist) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}", color = pal.accentColor, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
                                Text(stat.artist, color = pal.textColor, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${stat.plays}×", color = pal.textColor.copy(alpha = 0.65f), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Top Tracks
            GlassCard(pal, Modifier.weight(1f), pal.cardRadius.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Топ треков", pal)
                    if (snapshot.topTracks.isEmpty()) {
                        Text("Пока нет данных за выбранный период.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                    } else {
                        snapshot.topTracks.forEachIndexed { idx, stat ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.03f))
                                    .clickable { if (stat.sampleRecord.canReplay) c.playSavedTrack(stat.sampleRecord) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}", color = pal.accentColor, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
                                Artwork(stat.artworkSource, 34.dp, pal = pal, cornerRadius = 6.dp)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(stat.title, color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(stat.artist, color = pal.textColor.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${stat.plays}×", color = pal.textColor.copy(alpha = 0.65f), fontSize = 12.sp)
                                Spacer(Modifier.width(4.dp))
                                FavoriteHeartButton(c.isFavorite(stat.sampleRecord), pal, size = 28.dp, iconSize = 16.dp) { c.toggleFavorite(stat.sampleRecord) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, pal: VibePalette, modifier: Modifier = Modifier) {
    GlassCard(pal, modifier, pal.cardRadius.dp) {
        Column {
            Box(Modifier.fillMaxWidth().height(3.dp).background(pal.accentColor.copy(alpha = 0.75f)))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(value, color = pal.textColor, fontSize = 26.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun AmbientMixerDialog(c: AppController, pal: VibePalette, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.cardColor,
        titleContentColor = pal.textColor,
        textContentColor = pal.textColor,
        title = { Text("Фоновые звуки", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AmbientSound.entries.forEach { sound ->
                    val vol = c.ambientVolumes[sound] ?: 0f
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sound.label, color = pal.textColor, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            Text("${(vol * 100).toInt()}%", color = pal.accentColor, fontSize = 12.sp)
                        }
                        Slider(
                            value = vol,
                            onValueChange = { c.setAmbientVolume(sound, it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = pal.accentColor,
                                activeTrackColor = pal.accentColor
                            )
                        )
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    ActionButton("Выключить все", pal) { c.stopAllAmbient() }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Готово", color = pal.accentColor, fontWeight = FontWeight.Bold)
            }
        }
    )
}
