package com.vibemusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.ChartEntry
import com.vibemusic.desktop.core.DesktopStatsAggregator
import com.vibemusic.desktop.core.DesktopWaveMood
import com.vibemusic.desktop.core.DesktopWaveCharacter
import com.vibemusic.desktop.core.DesktopWaveLanguage
import com.vibemusic.desktop.core.CommunityTrack
import com.vibemusic.desktop.core.OnlineTrack
import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.DesktopSearchLibraryStyleMapper
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.VibePalette
import com.vibemusic.desktop.core.paletteFor

@Composable
fun HomeScreen(c: AppController, pal: VibePalette) {
    LaunchedEffect(Unit) {
        if (c.chartList.isEmpty()) c.loadCharts(c.chartsRegion)
        if (c.community.isEmpty()) c.loadCommunity()
    }
    val layout = c.homeLayoutConfig
    val cardRadius = when (layout.cardsStyle) {
        com.vibemusic.desktop.core.DesktopHomeCardsStyle.SPOTIFY_SQUARES -> 8.dp
        com.vibemusic.desktop.core.DesktopHomeCardsStyle.APPLE_SHOWCASE -> 22.dp
        com.vibemusic.desktop.core.DesktopHomeCardsStyle.SOUNDCLOUD_DENSE -> 6.dp
        com.vibemusic.desktop.core.DesktopHomeCardsStyle.YANDEX_BENTO -> 20.dp
        else -> pal.cardRadius.dp
    }

    var showWaveSettings by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Rich preset-specific Gradient Hero Banner
        val heroColors = when (pal.preset) {
            ShellPreset.SPOTIFY -> listOf(Color(0xFF1DB954).copy(alpha = 0.38f), pal.cardColor)
            ShellPreset.APPLE -> listOf(Color(0xFFFA243C).copy(alpha = 0.42f), Color(0xFF1C1C22))
            ShellPreset.SOUNDCLOUD -> listOf(Color(0xFFFF5500).copy(alpha = 0.40f), Color(0xFF1A1412))
            ShellPreset.YANDEX -> listOf(Color(0xFFFFCC00).copy(alpha = 0.28f), Color(0xFF5B21B6).copy(alpha = 0.24f), pal.cardColor)
            ShellPreset.DEEZER -> listOf(Color(0xFFA238FF).copy(alpha = 0.42f), pal.cardColor)
            ShellPreset.VIBEMUSIC -> listOf(pal.accentColor.copy(alpha = 0.32f), Color(0xFF0EA5E9).copy(alpha = 0.18f), pal.cardColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(cardRadius.coerceAtLeast(16.dp)))
                .background(Brush.horizontalGradient(heroColors))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(cardRadius.coerceAtLeast(16.dp)))
                .padding(horizontal = 26.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = if (layout.headerStyle == com.vibemusic.desktop.core.DesktopHomeHeaderStyle.YANDEX_MINIMAL) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val hour = remember { java.time.LocalTime.now().hour }
                val greeting = when (hour) {
                    in 5..11 -> "Доброе утро"
                    in 12..17 -> "Добрый день"
                    in 18..22 -> "Добрый вечер"
                    else -> "Доброй ночи"
                }
                val heading = when (layout.headerStyle) {
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.SPOTIFY_PILLS -> greeting
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.APPLE_EDITORIAL -> "Музыка для каждого момента"
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.SOUNDCLOUD_TABS -> "Что звучит сегодня"
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.YANDEX_MINIMAL -> "Моя волна"
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.MINIMAL -> "Главная"
                    com.vibemusic.desktop.core.DesktopHomeHeaderStyle.GREETING -> greeting
                }
                Text(
                    heading,
                    color = pal.textColor,
                    fontSize = if (layout.headerStyle == com.vibemusic.desktop.core.DesktopHomeHeaderStyle.APPLE_EDITORIAL) 34.sp else 30.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    when (layout.headerStyle) {
                        com.vibemusic.desktop.core.DesktopHomeHeaderStyle.YANDEX_MINIMAL -> "Бесконечный поток под ваше настроение"
                        com.vibemusic.desktop.core.DesktopHomeHeaderStyle.SOUNDCLOUD_TABS -> "Свежие релизы, артисты и полные потоки"
                        com.vibemusic.desktop.core.DesktopHomeHeaderStyle.APPLE_EDITORIAL -> "Подборки, любимые записи и новые открытия"
                        else -> "Включай любимые треки, персональные миксы и мировые чарты."
                    },
                    color = pal.textColor.copy(alpha = 0.78f), fontSize = 14.sp
                )
                if (layout.headerStyle == com.vibemusic.desktop.core.DesktopHomeHeaderStyle.SOUNDCLOUD_TABS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(8, 16, 24, 12, 28, 18, 10, 22, 14, 26, 11, 18, 7, 22, 13, 27, 9, 19).forEach { height ->
                            Box(Modifier.width(3.dp).height(height.dp).clip(CircleShape).background(Color(0xFFFF5500)))
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionButton("▶ Моя волна", pal, primary = true) { c.startMyWave() }
                    ActionButton(
                        if (c.waveSeedTrackIds.isEmpty()) "Настроить волну" else "Настроить волну (${c.waveSeedTrackIds.size})",
                        pal
                    ) { showWaveSettings = true }
                    ActionButton("Статистика", pal) { c.navigate("stats") }
                    ActionButton("Слушать библиотеку", pal) {
                        val first = c.library.firstOrNull()
                        if (first != null) c.playLocalQueue(first) else {
                            c.navigate("library")
                            c.notify("Добавьте папку с музыкой")
                        }
                    }
                    ActionButton("Найти музыку", pal) { c.navigate("search") }
                    ActionButton("Чарты", pal) { c.navigate("charts") }
                }
            }
        }

        // Compact single-row style switcher strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShellPreset.entries.forEach { preset ->
                val preview = paletteFor(preset)
                val active = pal.preset == preset
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) preview.accentColor.copy(alpha = 0.20f) else pal.cardColor)
                        .border(if (active) 1.5.dp else 1.dp, if (active) preview.accentColor else Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                        .clickable { c.applyShell(preset) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(preview.accentColor))
                    Text(
                        preset.label,
                        color = if (active) preview.accentColor else pal.textColor.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        layout.sectionOrder.filter { section ->
            layout.isVisible(section) &&
                !(section == com.vibemusic.desktop.core.DesktopHomeSection.WAVE && layout.waveStyle == com.vibemusic.desktop.core.DesktopHomeWaveStyle.HIDDEN) &&
                !(section == com.vibemusic.desktop.core.DesktopHomeSection.SHORTCUTS && layout.shortcutsStyle == com.vibemusic.desktop.core.DesktopHomeShortcutsStyle.HIDDEN)
        }.forEach { section ->
            when (section) {
                com.vibemusic.desktop.core.DesktopHomeSection.SHORTCUTS -> {
                    val quickTiles = listOf(
                        Triple("Избранное", listOf(Color(0xFF6366F1), Color(0xFF9333EA)), Icons.Default.Favorite) to { c.navigate("collection") },
                        Triple("Моя волна", listOf(pal.accentColor, Color(0xFF0EA5E9)), Icons.Default.GraphicEq) to { c.startMyWave() },
                        Triple("Чарты", listOf(Color(0xFFF97316), Color(0xFFEF4444)), Icons.Default.BarChart) to { c.navigate("charts") },
                        Triple("Медиатека", listOf(Color(0xFF10B981), Color(0xFF06B6D4)), Icons.Default.LibraryMusic) to { c.navigate("library") },
                        Triple("Поиск", listOf(Color(0xFF3B82F6), Color(0xFF6366F1)), Icons.Default.Search) to { c.navigate("search") },
                        Triple("Сообщество", listOf(Color(0xFFEC4899), Color(0xFFF43F5E)), Icons.Default.Cloud) to { c.navigate("community") }
                    )
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (layout.shortcutsStyle) {
                            com.vibemusic.desktop.core.DesktopHomeShortcutsStyle.HIDDEN -> Unit
                            com.vibemusic.desktop.core.DesktopHomeShortcutsStyle.PILL_STRIP -> {
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickTiles.forEach { (meta, action) ->
                                        ActionButton(meta.first, pal) { action() }
                                    }
                                }
                            }
                            else -> {
                                val perRow = if (layout.shortcutsStyle == com.vibemusic.desktop.core.DesktopHomeShortcutsStyle.TILES_2X2) 2 else 3
                                quickTiles.chunked(perRow).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        row.forEach { (meta, action) ->
                                            val (label, grad, ic) = meta
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(64.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(pal.cardColor)
                                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(10.dp))
                                                    .clickable { action() },
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .background(Brush.linearGradient(grad)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(ic, null, tint = Color.White, modifier = Modifier.size(26.dp))
                                                }
                                                Spacer(Modifier.width(14.dp))
                                                Text(
                                                    label,
                                                    color = pal.textColor,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(12.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.WAVE -> {
                    GlassCard(pal, Modifier.fillMaxWidth(), if (layout.waveStyle == com.vibemusic.desktop.core.DesktopHomeWaveStyle.YANDEX_HERO) 24.dp else cardRadius) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            when (layout.waveStyle) {
                                com.vibemusic.desktop.core.DesktopHomeWaveStyle.YANDEX_HERO -> Box(
                                    Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(20.dp))
                                        .background(pal.accentColor.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Музыка под ваше настроение", color = pal.textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                com.vibemusic.desktop.core.DesktopHomeWaveStyle.DEEZER_FLOW -> Row(
                                    Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp))
                                        .background(Brush.horizontalGradient(listOf(pal.accentColor.copy(alpha = 0.32f), pal.cardColor, pal.accentColor.copy(alpha = 0.12f))))
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("Поток", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Spacer(Modifier.width(10.dp))
                                    listOf(9, 20, 13, 27, 16, 23, 8, 18, 12, 24, 10, 17, 7, 21).forEach { height ->
                                        Box(Modifier.width(4.dp).height(height.dp).clip(CircleShape).background(pal.accentColor))
                                    }
                                }
                                else -> Unit
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    SectionTitle("Моя волна", pal)
                                    Text("Новые треки с учётом вашей медиатеки, избранного и истории.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ActionButton(
                                        if (c.waveSeedTrackIds.isEmpty()) "Настроить" else "Настроить (${c.waveSeedTrackIds.size})",
                                        pal
                                    ) { showWaveSettings = true }
                                    ActionButton(if (c.waveLoading) "Подбираем…" else "Слушать волну", pal, primary = true, enabled = !c.waveLoading) { c.startMyWave() }
                                }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DesktopWaveMood.entries.forEach { mood ->
                                    FilterChip(
                                        selected = c.settings.waveMood == mood.name,
                                        onClick = { c.updateWaveFilters(mood = mood) },
                                        label = { Text(mood.label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DesktopWaveCharacter.entries.forEach { character ->
                                    FilterChip(
                                        selected = c.settings.waveCharacter == character.name,
                                        onClick = { c.updateWaveFilters(character = character) },
                                        label = { Text(character.label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                                    )
                                }
                                DesktopWaveLanguage.entries.forEach { language ->
                                    FilterChip(
                                        selected = c.settings.waveLanguage == language.name,
                                        onClick = { c.updateWaveFilters(language = language) },
                                        label = { Text(language.label) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                                    )
                                }
                            }
                            if (c.waveRecommendations.isEmpty()) {
                                Text(if (c.waveLoading) "Подбираем музыку для вас…" else "Запустите волну, чтобы получить новые рекомендации.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                            } else {
                                c.waveRecommendations.take(8).forEach { track ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Artwork(track.artworkUrl, 42.dp, pal = pal, cornerRadius = if (layout.cardsStyle == com.vibemusic.desktop.core.DesktopHomeCardsStyle.SPOTIFY_SQUARES) 3.dp else 8.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(track.title, color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(track.artist, color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        ActionButton("Слушать", pal) { c.playWaveTrack(track) }
                                        Spacer(Modifier.width(4.dp))
                                        FavoriteHeartButton(c.isFavorite(track), pal, size = 30.dp, iconSize = 16.dp) { c.toggleFavorite(track) }
                                        Spacer(Modifier.width(4.dp))
                                        ActionButton("Не нравится", pal) { c.dislikeWaveTrack(track) }
                                    }
                                }
                                ActionButton(if (c.waveLoading) "Загружаем продолжение…" else "Ещё рекомендации", pal, enabled = !c.waveLoading) { c.loadMoreWave() }
                            }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.MIXES -> {
                    val dailyMixes = remember(c.library.size, c.collection.favorites.size, c.collection.history.size, c.chartList.size) {
                        c.dailyMixes()
                    }
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionTitle("Миксы дня", pal)
                            if (dailyMixes.isEmpty() && c.collection.playlists.isEmpty()) {
                                Text("Послушайте треки или добавьте папку с музыкой — миксы соберутся автоматически.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                            } else {
                                if (dailyMixes.isNotEmpty()) {
                                    Row(
                                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        dailyMixes.forEach { mix ->
                                            Column(
                                                modifier = Modifier
                                                    .width(205.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color(mix.accentHex).copy(alpha = 0.14f))
                                                    .border(1.dp, Color(mix.accentHex).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                                    .clickable { c.playDailyMix(mix) }
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(mix.title, color = pal.textColor, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(mix.subtitle, color = pal.textColor.copy(alpha = 0.68f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                ActionButton("▶ Слушать", pal, primary = true) { c.playDailyMix(mix) }
                                            }
                                        }
                                    }
                                }
                                c.collection.playlists.take(6).forEach { playlist ->
                                    Row(Modifier.fillMaxWidth().clickable { playlist.tracks.firstOrNull()?.let(c::playSavedTrack) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Artwork(playlist.tracks.firstOrNull()?.artworkSource, 46.dp, pal = pal, cornerRadius = 8.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(playlist.name, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Плейлист • ${playlist.tracks.size} треков", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                        }
                                        ActionButton("Слушать", pal) { playlist.tracks.firstOrNull()?.let(c::playSavedTrack) }
                                    }
                                }
                            }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.RECENT -> {
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionTitle("Недавно слушали", pal)
                            if (c.collection.history.isEmpty()) {
                                Text("Здесь появятся треки после прослушивания.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                            } else {
                                val uniqueRecent = remember(c.collection.history) {
                                    DesktopStatsAggregator.deduplicateHistory(c.collection.history).take(12)
                                }
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    uniqueRecent.forEach { entry ->
                                        val record = entry.record
                                        Column(
                                            modifier = Modifier
                                                .width(156.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.03f))
                                                .clickable(enabled = record.canReplay) { c.playSavedTrack(record) }
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Artwork(record.artworkSource, 136.dp, pal = pal, cornerRadius = 10.dp)
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(record.title, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        if (entry.playCount > 1) "${record.artist} • ${entry.playCount}×" else record.artist,
                                                        color = pal.textColor.copy(alpha = 0.58f),
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                FavoriteHeartButton(c.isFavorite(record), pal, size = 28.dp, iconSize = 15.dp) { c.toggleFavorite(record) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.DOWNLOADED -> {
                    val downloadedFiles = c.settings.downloadDir.takeIf { it.isNotBlank() }
                        ?.let { java.io.File(it).listFiles()?.filter { file -> file.isFile }?.take(8) }.orEmpty()
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            SectionTitle("Скачано для офлайна", pal)
                            if (downloadedFiles.isEmpty()) Text("Загруженные файлы появятся здесь.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                            downloadedFiles.forEach { file ->
                                Text(
                                    com.vibemusic.desktop.core.LibraryScanner.cleanFallbackFileName(file.nameWithoutExtension),
                                    color = pal.textColor,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ActionButton("Открыть папку загрузок", pal) { c.navigate("library") }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.ADDED -> {
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            SectionTitle("Недавно добавленные", pal)
                            if (c.library.isEmpty()) Text("Добавьте папку с музыкой в медиатеку.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                            c.library.takeLast(6).asReversed().forEach { track ->
                                Row(Modifier.fillMaxWidth().clickable { c.playLocalQueue(track) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Artwork(track.artworkPath, 38.dp, pal = pal, cornerRadius = 7.dp)
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                    }
                                    FavoriteHeartButton(c.isFavorite(track), pal, size = 30.dp, iconSize = 16.dp) { c.toggleFavorite(track) }
                                    Spacer(Modifier.width(4.dp))
                                    ActionButton("Слушать", pal) { c.playLocalQueue(track) }
                                }
                            }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.RECOMMENDATIONS -> {
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            SectionTitle("Новое по вкусу", pal)
                            if (c.community.isEmpty()) Text("Открывайте музыку независимых авторов в сообществе.", color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
                            c.community.take(5).forEach { track ->
                                Row(Modifier.fillMaxWidth().clickable { c.playCommunity(track) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Artwork(track.coverUrl, 38.dp, pal = pal, cornerRadius = 7.dp)
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                    }
                                    if (track.artistVerified) PillBadge("✓ Артист", pal.accentColor)
                                    FavoriteHeartButton(c.isFavorite(track), pal, size = 30.dp, iconSize = 16.dp) { c.toggleFavoriteCommunity(track) }
                                }
                            }
                            ActionButton("Открыть сообщество", pal) { c.navigate("community") }
                        }
                    }
                }
                com.vibemusic.desktop.core.DesktopHomeSection.CHARTS -> {
                    GlassCard(pal, Modifier.fillMaxWidth(), cardRadius) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectionTitle("Топ-чарты", pal)
                                    listOf(
                                        Triple("РФ", "all", "РФ"),
                                        Triple("Мир", "all", "Мир"),
                                        Triple("РФ", "yandex", "Яндекс")
                                    ).forEach { (reg, plat, label) ->
                                        val selected = c.chartsRegion == reg && c.chartsPlatform == plat
                                        FilterChip(
                                            selected = selected,
                                            onClick = { c.loadCharts(reg, plat) },
                                            label = { Text(label, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = pal.accentColor,
                                                selectedLabelColor = Color.Black
                                            )
                                        )
                                    }
                                }
                                ActionButton(
                                    if (c.chartList.isEmpty()) "Все" else "Все ${c.chartList.size}",
                                    pal
                                ) { c.navigate("charts") }
                            }
                            if (c.chartList.isEmpty()) {
                                Text(
                                    if (c.chartLoading) "Загружаем чарты…" else "Пока нет данных для этого региона.",
                                    color = pal.textColor.copy(alpha = 0.55f),
                                    fontSize = 12.sp
                                )
                            } else {
                                c.chartList.take(20).chunked(2).forEach { pair ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEach { entry ->
                                            HomeChartCard(entry, c, pal, Modifier.weight(1f))
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWaveSettings) {
        WaveSettingsDialog(c, pal) { showWaveSettings = false }
    }
}

@Composable
private fun WaveSettingsDialog(c: AppController, pal: VibePalette, onDismiss: () -> Unit) {
    var seedQuery by remember { mutableStateOf("") }
    val allCandidates = remember(c.collection.favorites, c.library) {
        (c.collection.favorites.map { Triple(it.id, it.title, it.artist) } +
            c.library.map { Triple(it.id, it.title, it.artist) }).distinctBy { it.first }
    }
    val candidates = remember(allCandidates, seedQuery) {
        val q = seedQuery.trim()
        if (q.isEmpty()) allCandidates
        else allCandidates.filter {
            it.second.contains(q, ignoreCase = true) || it.third.contains(q, ignoreCase = true)
        }
    }
    val (basisTitle, basisItems) = remember(c.waveSeedTrackIds, c.collection.history, c.collection.favorites, c.library) {
        c.waveBasisSummary()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.cardColor,
        titleContentColor = pal.textColor,
        textContentColor = pal.textColor,
        title = { Text("Настройки «Моей волны»", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.width(520.dp).height(470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.accentColor.copy(alpha = 0.10f))
                        .border(1.dp, pal.accentColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(basisTitle, color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        TextButton(onClick = { onDismiss(); c.navigate("stats") }) {
                            Text("Статистика →", color = pal.accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        basisItems.joinToString(" • ").ifBlank { "Любые популярные направления" },
                        color = pal.textColor.copy(alpha = 0.85f),
                        fontSize = 12.sp
                    )
                }

                Text("Настроение", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DesktopWaveMood.entries.forEach { mood ->
                        FilterChip(
                            selected = c.settings.waveMood == mood.name,
                            onClick = { c.updateWaveFilters(mood = mood) },
                            label = { Text(mood.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }

                Text("Характер", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DesktopWaveCharacter.entries.forEach { character ->
                        FilterChip(
                            selected = c.settings.waveCharacter == character.name,
                            onClick = { c.updateWaveFilters(character = character) },
                            label = { Text(character.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }

                Text("Язык", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DesktopWaveLanguage.entries.forEach { language ->
                        FilterChip(
                            selected = c.settings.waveLanguage == language.name,
                            onClick = { c.updateWaveFilters(language = language) },
                            label = { Text(language.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Опорные треки (${c.waveSeedTrackIds.size})", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    if (c.waveSeedTrackIds.isNotEmpty()) {
                        TextButton(onClick = { c.waveSeedTrackIds = emptyList() }) {
                            Text("Сбросить", color = Color(0xFFF87171), fontSize = 11.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = seedQuery,
                    onValueChange = { seedQuery = it },
                    placeholder = { Text("Поиск по библиотеке и избранному") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (candidates.isEmpty()) {
                    Text("Добавьте треки в медиатеку или избранное, чтобы задать основу волны.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        candidates.forEach { (id, title, artist) ->
                            val selected = id in c.waveSeedTrackIds
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) pal.accentColor.copy(alpha = 0.16f) else pal.surfaceColor)
                                    .clickable { c.toggleWaveSeedTrack(id) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = if (selected) pal.accentColor else pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(artist, color = pal.textColor.copy(alpha = 0.6f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(if (selected) "✓" else "+", color = pal.accentColor, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            ActionButton("▶ Запустить волну", pal, primary = true) {
                onDismiss()
                c.startMyWave()
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Готово", color = pal.accentColor) }
        }
    )
}

@Composable
private fun HomeChartCard(entry: ChartEntry, c: AppController, pal: VibePalette, modifier: Modifier = Modifier) {
    val isFav = c.isChartFavorite(entry)
    val rankColor = when (entry.rank) {
        1 -> pal.accentColor
        2 -> Color(0xFF38BDF8)
        3 -> Color(0xFFF59E0B)
        else -> pal.textColor.copy(alpha = 0.52f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
            .clickable { c.playChart(entry) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            entry.rank.toString().padStart(2, '0'),
            color = rankColor,
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            modifier = Modifier.width(26.dp)
        )
        Artwork(entry.artworkUrl, 52.dp, pal = pal, cornerRadius = 9.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                entry.title,
                color = pal.textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            ClickableArtistsText(
                rawArtist = entry.artist,
                color = pal.textColor.copy(alpha = 0.62f),
                fontSize = 11.sp,
                onArtistClick = { c.openSingleArtist(it) }
            )
        }
        FavoriteHeartButton(isFav, pal, size = 30.dp, iconSize = 16.dp) { c.toggleFavoriteChart(entry) }
        IconButton(onClick = { c.downloadChart(entry) }, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Default.Download,
                contentDescription = "Скачать",
                tint = pal.textColor.copy(alpha = 0.58f),
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(pal.accentColor)
                .clickable { c.playChart(entry) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, "Играть", tint = Color.Black, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
fun ChartsScreen(c: AppController, pal: VibePalette) {
    val regions = listOf("Мир + РФ", "Мир", "РФ", "США", "Великобритания", "Германия", "Казахстан")
    LaunchedEffect(Unit) {
        if (c.chartList.isEmpty()) c.loadCharts(c.chartsRegion)
    }
    Column(modifier = Modifier.fillMaxSize().padding(22.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                regions.forEach { region ->
                    FilterChip(
                        selected = c.chartsRegion == region,
                        onClick = { c.loadCharts(region, c.chartsPlatform) },
                        label = { Text(region) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = pal.accentColor,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            ActionButton(if (c.chartLoading) "Загрузка…" else "Обновить", pal, enabled = !c.chartLoading) {
                c.loadCharts(c.chartsRegion, c.chartsPlatform)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "all" to "Все площадки",
                "yandex" to "Яндекс Музыка",
                "apple" to "Apple Music",
                "spotify" to "Spotify",
                "deezer" to "Deezer"
            ).forEach { (id, label) ->
                FilterChip(
                    selected = c.chartsPlatform == id,
                    onClick = { c.loadCharts(c.chartsRegion, id) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = pal.accentColor,
                        selectedLabelColor = Color.Black
                    )
                )
            }
        }
        Text("Выберите регион и сервис, чтобы увидеть популярные треки. Доступность прослушивания и загрузки зависит от площадки.", color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        if (c.chartLoading && c.chartList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = pal.accentColor)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(c.chartList, key = { idx, entry -> "${idx}:${entry.rank}:${entry.title}:${entry.artist}" }) { _, entry ->
                    ChartRow(entry, c, pal)
                }
            }
        }
    }
}

@Composable
private fun ChartRow(entry: ChartEntry, c: AppController, pal: VibePalette) {
    GlassCard(pal, Modifier.fillMaxWidth(), 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${entry.rank}".padStart(2, '0'), color = pal.accentColor, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.width(34.dp))
            Artwork(entry.artworkUrl, 48.dp, pal = pal, cornerRadius = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.artist, color = pal.textColor.copy(alpha = 0.62f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PillBadge(entry.region, pal.accentColor)
            Spacer(Modifier.width(6.dp))
            FavoriteHeartButton(c.isChartFavorite(entry), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavoriteChart(entry) }
            Spacer(Modifier.width(6.dp))
            ActionButton("▶ Играть", pal, primary = true) { c.playChart(entry) }
            Spacer(Modifier.width(6.dp))
            if (!entry.webpageUrl.isNullOrBlank()) {
                ActionButton("Источник", pal) { c.openChartSource(entry) }
                Spacer(Modifier.width(6.dp))
            }
            ActionButton("Скачать", pal) { c.downloadChart(entry) }
        }
    }
}

@Composable
fun SearchScreen(c: AppController, pal: VibePalette) {
    val style = DesktopSearchLibraryStyleMapper.from(pal.preset)
    var query by remember(c.onlineQuery) { mutableStateOf(c.onlineQuery) }
    var provider by remember { mutableStateOf(SearchProviders.ALL) }

    fun runSearch() {
        if (query.trim().isBlank()) {
            c.notify("Введите название трека или исполнителя", true)
            return
        }
        c.searchOnline(query, useYtDlp = false, provider = provider)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = style.pagePadding.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                if (style.editorialHeader) "Откройте для себя музыку" else "Поиск музыки",
                color = pal.textColor, fontSize = if (style.editorialHeader) 30.sp else 28.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                "Находите музыку, слушайте онлайн и сохраняйте доступные для загрузки треки.",
                color = pal.textColor.copy(alpha = 0.62f), fontSize = 13.sp
            )
            if (style.waveAccent) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    listOf(5, 9, 14, 7, 18, 11, 6, 15, 8, 12, 4, 10).forEach { height ->
                        Box(Modifier.width(3.dp).height(height.dp).clip(CircleShape).background(Color(0xFFFF5500)))
                    }
                }
            }
        }

        GlassCard(pal, Modifier.fillMaxWidth(), style.cardRadius.dp) {
            Column(Modifier.padding(if (style.compact) 12.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                ) {
                                    runSearch()
                                    true
                                } else false
                            },
                        singleLine = true,
                        label = { Text("Трек, исполнитель или ссылка (Enter — поиск)") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        shape = RoundedCornerShape(style.searchRadius.dp)
                    )
                    ActionButton(
                        if (c.onlineSearching) "Ищу…" else "Найти",
                        pal, primary = true, enabled = !c.onlineSearching
                    ) { runSearch() }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(if (style.compact) 6.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchProviders.options.forEach { option ->
                        FilterChip(
                            selected = provider == option.id,
                            onClick = {
                                provider = option.id
                                if (query.isNotBlank()) c.searchOnline(query, useYtDlp = false, provider = option.id)
                            },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pal.accentColor,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
                Text(
                    if (provider == SearchProviders.ALL) "Поиск по всем музыкальным сервисам"
                    else "Сервис: ${SearchProviders.label(provider)}",
                    color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp
                )
                if (c.settings.recentSearches.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Недавние:", color = pal.textColor.copy(alpha = 0.52f), fontSize = 11.sp)
                        c.settings.recentSearches.take(8).forEach { hist ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    query = hist
                                    c.searchOnline(hist, useYtDlp = false, provider = provider)
                                },
                                label = { Text(hist.take(26), fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                        ActionButton("Очистить", pal) { c.clearRecentSearches() }
                    }
                }
            }
        }

        Text(
            if (c.onlineResults.isEmpty()) "Результаты" else "Найдено: ${c.onlineResults.size}",
            color = pal.textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold
        )

        when {
            c.onlineSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = pal.accentColor)
                    Text("Ищем совпадения на музыкальных площадках…", color = pal.textColor.copy(alpha = 0.7f))
                }
            }
            c.onlineResults.isEmpty() -> {
                val genres = listOf(
                    "Поп-хиты" to listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)),
                    "Русский рэп" to listOf(Color(0xFFEF4444), Color(0xFF7F1D1D)),
                    "Фонк" to listOf(Color(0xFF10B981), Color(0xFF064E3B)),
                    "Электроника" to listOf(Color(0xFF06B6D4), Color(0xFF1D4ED8)),
                    "Рок" to listOf(Color(0xFFF97316), Color(0xFF7C2D12)),
                    "Чилл / Lo-Fi" to listOf(Color(0xFF6366F1), Color(0xFF312E81)),
                    "Для зала" to listOf(Color(0xFFFACC15), Color(0xFFCA8A04)),
                    "Новинки" to listOf(Color(0xFFA855F7), Color(0xFF581C87))
                )
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Подборки и жанры", color = pal.textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    genres.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (label, grad) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(104.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.linearGradient(grad))
                                        .clickable {
                                            query = label
                                            c.searchOnline(label, useYtDlp = false, provider = provider)
                                        }
                                        .padding(16.dp),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (style.bentoCards) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(260.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        gridItemsIndexed(c.onlineResults, key = { _, track -> track.id }) { _, track ->
                            OnlineRow(track, c, pal, style)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(if (style.compact) 4.dp else 8.dp)
                    ) {
                        itemsIndexed(c.onlineResults, key = { index, track -> "${index}:${track.id}" }) { _, track ->
                            OnlineRow(track, c, pal, style)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineRow(
    track: OnlineTrack,
    c: AppController,
    pal: VibePalette,
    style: com.vibemusic.desktop.core.DesktopSearchLibraryStyle
) {
    val resolving = c.resolvingId == track.id
    var showPlaylistPicker by remember(track.id) { mutableStateOf(false) }
    if (style.bentoCards) {
        GlassCard(pal, Modifier.fillMaxWidth(), style.cardRadius.dp) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Artwork(track.artworkUrl, 112.dp, pal = pal, cornerRadius = 16.dp)
                Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                ClickableArtistsText(
                    rawArtist = track.artist,
                    color = pal.textColor.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    onArtistClick = { c.openSingleArtist(it) }
                )
                Text(track.source, color = pal.accentColor.copy(alpha = 0.85f), fontSize = 10.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ActionButton(if (resolving) "Готовим…" else "Слушать", pal, primary = true, enabled = !resolving) { c.playOnline(track) }
                    FavoriteHeartButton(c.isFavorite(track), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavorite(track) }
                    ActionButton("В очередь", pal) { c.enqueueOnlineTrack(track) }
                    ActionButton("В плейлист", pal) { showPlaylistPicker = true }
                    if (!track.webpageUrl.isNullOrBlank()) ActionButton("Источник", pal) { c.openSource(track) }
                    ActionButton("Скачать", pal) { c.downloadOnline(track) }
                }
            }
        }
    } else {
        GlassCard(pal, Modifier.fillMaxWidth(), style.rowRadius.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = style.rowVerticalPadding.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(track.artworkUrl, if (style.compact) 42.dp else 54.dp, pal = pal,
                    cornerRadius = if (style.squareArtwork) 3.dp else style.rowRadius.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    ClickableArtistsText(
                        rawArtist = track.artist,
                        color = pal.textColor.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        onArtistClick = { c.openSingleArtist(it) }
                    )
                    Text(track.source + if (track.durationMs > 0) " • ${formatMs(track.durationMs)}" else "", color = pal.accentColor.copy(alpha = 0.85f), fontSize = 10.sp)
                    if (style.waveAccent) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOf(4, 8, 12, 6, 10, 5, 9, 4, 7).forEach { height ->
                                Box(Modifier.width(2.dp).height(height.dp).clip(CircleShape).background(Color(0xFFFF5500)))
                            }
                        }
                    }
                }
                FavoriteHeartButton(c.isFavorite(track), pal, size = 34.dp, iconSize = 18.dp) { c.toggleFavorite(track) }
                IconButton(onClick = { c.enqueueOnlineTrack(track) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Add, contentDescription = "В очередь", tint = pal.textColor.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { showPlaylistPicker = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "В плейлист", tint = pal.textColor.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { c.downloadOnline(track) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Download, contentDescription = "Скачать", tint = pal.textColor.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(4.dp))
                ActionButton(if (resolving) "Загрузка…" else "▶", pal, primary = true, enabled = !resolving) { c.playOnline(track) }
            }
        }
    }
    if (showPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Добавить в плейлист") },
            text = {
                if (c.collection.playlists.isEmpty()) {
                    Text("Сначала создайте плейлист в разделе «Моя музыка».")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        c.collection.playlists.forEach { playlist ->
                            TextButton(onClick = {
                                c.addTrackToPlaylist(playlist.id, track)
                                showPlaylistPicker = false
                            }) { Text(playlist.name, color = pal.accentColor) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text("Закрыть", color = pal.accentColor) }
            }
        )
    }
}

@Composable
fun LibraryScreen(c: AppController, pal: VibePalette) {
    val style = DesktopSearchLibraryStyleMapper.from(pal.preset)
    var filter by remember { mutableStateOf("") }
    var editingTrack by remember { mutableStateOf<com.vibemusic.desktop.core.LocalTrack?>(null) }
    var infoTrack by remember { mutableStateOf<com.vibemusic.desktop.core.LocalTrack?>(null) }
    var trimTrack by remember { mutableStateOf<com.vibemusic.desktop.core.LocalTrack?>(null) }
    var trackToDelete by remember { mutableStateOf<com.vibemusic.desktop.core.LocalTrack?>(null) }
    var trimStart by remember { mutableStateOf(0f) }
    var trimEnd by remember { mutableStateOf(30f) }
    var editTitle by remember { mutableStateOf("") }
    var editArtist by remember { mutableStateOf("") }
    var editAlbum by remember { mutableStateOf("") }
    var showDuplicates by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var newBatchPlaylistName by remember { mutableStateOf("") }
    val filtered = remember(c.library, filter) {
        if (filter.isBlank()) c.library
        else c.library.filter {
            it.title.contains(filter, true) || it.artist.contains(filter, true) || it.album.contains(filter, true)
        }
    }
    val visibleIds = remember(filtered) { filtered.map { it.id }.toSet() }
    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
    Column(
        modifier = Modifier.fillMaxSize().padding(style.pagePadding.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (style.editorialHeader) "Ваша музыкальная коллекция" else "Медиатека",
            color = pal.textColor, fontSize = if (style.editorialHeader) 30.sp else 25.sp,
            fontWeight = FontWeight.Black
        )
        if (style.waveAccent) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                listOf(5, 9, 14, 7, 18, 11, 6, 15, 8, 12).forEach { height ->
                    Box(Modifier.width(3.dp).height(height.dp).clip(CircleShape).background(Color(0xFFFF5500)))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionButton("+ Добавить папку", pal, primary = true) {
                c.pickAndScanFolder { chooseDirectoryDialog() }
            }
            ActionButton("Импортировать файлы", pal) { c.importAudioFiles(chooseAudioFilesDialog()) }
            ActionButton("Найти дубликаты", pal, enabled = c.library.size >= 2) { showDuplicates = true }
            ActionButton(
                if (allVisibleSelected) "Снять выделение" else "Выделить все",
                pal,
                enabled = filtered.isNotEmpty()
            ) {
                selectedIds = if (allVisibleSelected) emptySet() else visibleIds
            }
            ActionButton("Обновить", pal) { c.scanLibrary() }
            if (c.settings.musicFolders.isNotEmpty()) {
                ActionButton("Очистить папки", pal) {
                    c.updateSettings { it.copy(musicFolders = emptyList()) }
                    c.library = emptyList()
                }
            }
        }
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Фильтр по названию, артисту или альбому") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(style.searchRadius.dp)
        )
        Text(
            "В медиатеке: ${filtered.size} из ${c.library.size} треков",
            color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp
        )
        if (selectedIds.isNotEmpty()) {
            val selectedTracks = c.library.filter { it.id in selectedIds }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(pal.accentColor.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Выбрано: ${selectedTracks.size}", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                ActionButton("В плейлист", pal, primary = true) { showBatchPlaylistPicker = true }
                ActionButton("♥ В любимые", pal) {
                    c.batchFavoriteLocalTracks(selectedTracks)
                    selectedIds = emptySet()
                }
                ActionButton("Снять выделение", pal) { selectedIds = emptySet() }
            }
        }
        if (c.library.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.LibraryMusic, null, tint = pal.accentColor.copy(alpha = 0.7f), modifier = Modifier.size(64.dp))
                    Text("Медиатека пуста", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Добавьте музыкальную папку или выберите аудиофайлы. Поддерживаются MP3, WAV, FLAC, M4A, AAC, OGG, OPUS и WebM.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 13.sp)
                }
            }
        } else if (style.bentoCards) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(220.dp),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                gridItemsIndexed(filtered, key = { _, track -> track.id }) { _, track ->
                    val playing = c.audio.state.value.currentUri == track.path
                    GlassCard(pal, Modifier.fillMaxWidth(), style.cardRadius.dp) {
                        Column(
                            Modifier.fillMaxWidth().clickable { c.playLocalQueue(track) }.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Artwork(track.artworkPath, 118.dp, pal = pal, cornerRadius = 15.dp)
                            Text(track.title, color = if (playing) pal.accentColor else pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                FavoriteHeartButton(c.isFavorite(track), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavorite(track) }
                                ActionButton("Слушать", pal, primary = true) { c.playLocalQueue(track) }
                                ActionButton("Удалить", pal) { trackToDelete = track }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (style.compact) 4.dp else 7.dp)
            ) {
                itemsIndexed(filtered, key = { _, track -> track.id }) { _, track ->
                    val playing = c.audio.state.value.currentUri == track.path
                    val isSelected = track.id in selectedIds
                    GlassCard(pal, Modifier.fillMaxWidth(), style.rowRadius.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(style.rowRadius.dp))
                                .background(
                                    when {
                                        isSelected -> pal.accentColor.copy(alpha = 0.14f)
                                        playing -> pal.accentColor.copy(alpha = 0.08f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable {
                                    if (selectedIds.isNotEmpty()) {
                                        selectedIds = if (isSelected) selectedIds - track.id else selectedIds + track.id
                                    } else {
                                        c.playLocalQueue(track)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = style.rowVerticalPadding.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) selectedIds + track.id else selectedIds - track.id
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = pal.accentColor,
                                    checkmarkColor = Color.Black
                                ),
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Artwork(track.artworkPath, if (style.compact) 40.dp else 50.dp, pal = pal,
                                cornerRadius = if (style.squareArtwork) 3.dp else style.rowRadius.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = if (playing) pal.accentColor else pal.textColor,
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ClickableArtistsText(
                                    rawArtist = track.artist,
                                    color = pal.accentColor.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    onArtistClick = { c.openSingleArtist(it) },
                                    suffix = if (track.album.isNotBlank()) " • ${track.album}" else ""
                                )
                            }
                            if (track.durationMs > 0) Text(formatMs(track.durationMs), color = pal.textColor.copy(alpha = 0.5f), fontSize = 12.sp)
                            Spacer(Modifier.width(8.dp))
                            ActionButton("Инфо", pal) { infoTrack = track }
                            Spacer(Modifier.width(6.dp))
                            ActionButton("Обрезать", pal) {
                                val totalSec = (track.durationMs / 1000f).coerceAtLeast(10f)
                                trimStart = 0f
                                trimEnd = totalSec.coerceAtMost(30f)
                                trimTrack = track
                            }
                            Spacer(Modifier.width(6.dp))
                            ActionButton("Теги", pal) {
                                editingTrack = track
                                editTitle = track.title
                                editArtist = track.artist
                                editAlbum = track.album
                            }
                            Spacer(Modifier.width(6.dp))
                            ActionButton("Удалить", pal) { trackToDelete = track }
                            Spacer(Modifier.width(6.dp))
                            FavoriteHeartButton(c.isFavorite(track), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavorite(track) }
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.PlayArrow, null, tint = pal.accentColor, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }

    trackToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { trackToDelete = null },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Удалить трек «${target.title}»?") },
            text = {
                Text(
                    "Можно просто скрыть трек из медиатеки или удалить файл с диска (${java.io.File(target.path).name}).",
                    color = pal.textColor.copy(alpha = 0.8f),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        c.hideLocalTrack(target)
                        trackToDelete = null
                    }) { Text("Скрыть из медиатеки", color = pal.accentColor) }
                    TextButton(onClick = {
                        c.deleteLocalTrackFile(target)
                        trackToDelete = null
                    }) { Text("Удалить файл с диска", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                TextButton(onClick = { trackToDelete = null }) { Text("Отмена") }
            }
        )
    }

    if (showBatchPlaylistPicker) {
        val selectedTracks = c.library.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showBatchPlaylistPicker = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Добавить ${selectedTracks.size} трек(ов) в плейлист") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newBatchPlaylistName,
                            onValueChange = { newBatchPlaylistName = it },
                            label = { Text("Новый плейлист") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        ActionButton("+ Создать", pal, primary = true) {
                            val newId = c.createPlaylist(newBatchPlaylistName)
                            if (newId != null) {
                                c.batchAddLocalTracksToPlaylist(newId, selectedTracks)
                                newBatchPlaylistName = ""
                                selectedIds = emptySet()
                                showBatchPlaylistPicker = false
                            }
                        }
                    }
                    if (c.collection.playlists.isNotEmpty()) {
                        LazyColumn(Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            itemsIndexed(c.collection.playlists, key = { idx, pl -> "${idx}:${pl.id}" }) { _, playlist ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(pal.surfaceColor)
                                        .clickable {
                                            c.batchAddLocalTracksToPlaylist(playlist.id, selectedTracks)
                                            selectedIds = emptySet()
                                            showBatchPlaylistPicker = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(playlist.name, color = pal.textColor, fontWeight = FontWeight.SemiBold)
                                    Text("${playlist.tracks.size} тр.", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchPlaylistPicker = false }) { Text("Закрыть", color = pal.accentColor) }
            }
        )
    }

    editingTrack?.let { target ->
        AlertDialog(
            onDismissRequest = { editingTrack = null },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Редактировать теги") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editTitle, onValueChange = { editTitle = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editArtist, onValueChange = { editArtist = it }, label = { Text("Исполнитель") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editAlbum, onValueChange = { editAlbum = it }, label = { Text("Альбом") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    c.editLocalTrackMetadata(target, editTitle, editArtist, editAlbum)
                    editingTrack = null
                }) { Text("Сохранить", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editingTrack = null }) { Text("Отмена") } }
        )
    }

    if (showDuplicates) {
        val groups = remember(c.library, c.settings.minTrackDurationSec) { c.findLocalDuplicates() }
        var confirmDeleteTrack by remember { mutableStateOf<com.vibemusic.desktop.core.LocalTrack?>(null) }
        AlertDialog(
            onDismissRequest = { showDuplicates = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Поиск дубликатов") },
            text = {
                if (groups.isEmpty()) {
                    Text("Дубликаты не найдены.", color = pal.textColor.copy(alpha = 0.72f))
                } else {
                    Column(Modifier.width(560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Найдено групп: ${groups.size}. Рекомендуем сначала «Скрыть» — файл останется на диске.",
                            color = pal.accentColor,
                            fontSize = 12.sp
                        )
                        groups.forEach { group ->
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.surfaceColor).padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text("${group.first().artist} — ${group.first().title}", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                group.forEachIndexed { idx, tr ->
                                    val file = java.io.File(tr.path)
                                    val sizeMb = if (file.isFile) "%.2f МБ".format(file.length() / 1048576.0) else "—"
                                    val durLabel = if (tr.durationMs > 0L) formatMs(tr.durationMs) else "—"
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            Text(file.name, color = pal.textColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${file.parent ?: ""} • $durLabel • $sizeMb",
                                                color = pal.textColor.copy(alpha = 0.56f),
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (idx > 0) {
                                            ActionButton("Скрыть", pal, primary = true) { c.hideLocalTrack(tr) }
                                            ActionButton("Удалить файл", pal) { confirmDeleteTrack = tr }
                                        } else {
                                            PillBadge("Оригинал", pal.accentColor)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDuplicates = false }) { Text("Закрыть", color = pal.accentColor) }
            }
        )
        confirmDeleteTrack?.let { doomed ->
            AlertDialog(
                onDismissRequest = { confirmDeleteTrack = null },
                containerColor = pal.cardColor,
                titleContentColor = pal.textColor,
                textContentColor = pal.textColor,
                title = { Text("Удалить файл с диска навсегда?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Файл будет безвозвратно удалён с компьютера:", fontSize = 12.sp)
                        Text(doomed.path, color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        c.deleteLocalTrackFile(doomed)
                        confirmDeleteTrack = null
                    }) { Text("Удалить навсегда", color = Color(0xFFF87171), fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteTrack = null }) { Text("Отмена") }
                }
            )
        }
    }

    infoTrack?.let { target ->
        val tech = remember(target.path) { c.inspectLocalTrack(target) }
        AlertDialog(
            onDismissRequest = { infoTrack = null },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Информация о файле") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${target.artist} — ${target.title}", fontWeight = FontWeight.Bold, color = pal.textColor)
                    Text("Формат: ${tech.format}", fontSize = 12.sp)
                    Text("Битрейт: ${if (tech.bitrateKbps > 0) "${tech.bitrateKbps} kbps" else "—"}", fontSize = 12.sp)
                    Text("Частота: ${if (tech.sampleRateHz > 0) "${tech.sampleRateHz} Hz" else "—"}", fontSize = 12.sp)
                    Text("Каналы: ${tech.channels}", fontSize = 12.sp)
                    Text("Размер: ${"%.2f".format(tech.fileSizeBytes / 1048576.0)} МБ", fontSize = 12.sp)
                    Text("Путь: ${tech.path}", fontSize = 11.sp, color = pal.textColor.copy(alpha = 0.65f))
                }
            },
            confirmButton = {
                TextButton(onClick = { infoTrack = null }) { Text("Закрыть", color = pal.accentColor) }
            }
        )
    }

    trimTrack?.let { target ->
        val totalSec = (target.durationMs / 1000f).coerceAtLeast(10f)
        AlertDialog(
            onDismissRequest = { trimTrack = null },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Обрезать трек") },
            text = {
                Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.artist} — ${target.title}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Начало: ${formatMs((trimStart * 1000).toLong())}", fontSize = 12.sp)
                    androidx.compose.material3.Slider(
                        value = trimStart.coerceIn(0f, (trimEnd - 1f).coerceAtLeast(0f)),
                        onValueChange = { trimStart = it.coerceAtMost((trimEnd - 1f).coerceAtLeast(0f)) },
                        valueRange = 0f..totalSec
                    )
                    Text("Конец: ${formatMs((trimEnd * 1000).toLong())}", fontSize = 12.sp)
                    androidx.compose.material3.Slider(
                        value = trimEnd.coerceIn((trimStart + 1f).coerceAtMost(totalSec), totalSec),
                        onValueChange = { trimEnd = it.coerceAtLeast((trimStart + 1f).coerceAtMost(totalSec)) },
                        valueRange = 0f..totalSec
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    c.trimLocalTrack(target, trimStart, trimEnd)
                    trimTrack = null
                }) { Text("Сохранить фрагмент", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { trimTrack = null }) { Text("Отмена") } }
        )
    }
}

