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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import com.vibemusic.desktop.core.CommunityTrack
import com.vibemusic.desktop.core.OnlineTrack
import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.VibePalette
import com.vibemusic.desktop.core.paletteFor

@Composable
fun HomeScreen(c: AppController, pal: VibePalette) {
    LaunchedEffect(Unit) {
        if (c.chartList.isEmpty()) c.loadCharts(c.chartsRegion)
        if (c.community.isEmpty()) c.loadCommunity()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Hero
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pal.cardRadius.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(pal.accentColor.copy(alpha = 0.24f), pal.cardColor, pal.surfaceColor)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(pal.cardRadius.dp))
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "VibeMusic для Windows и Linux",
                    color = pal.textColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    "Бесплатный плеер: локальная библиотека, чарты, поиск и загрузка через yt-dlp, аккаунт с 2FA, друзья, чат, общий чарт с защитой авторства и 10-полосный эквалайзер.",
                    color = pal.textColor.copy(alpha = 0.78f),
                    fontSize = 14.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionButton("Слушать библиотеку", pal, primary = true) {
                        val first = c.library.firstOrNull()
                        if (first != null) c.playLocalQueue(first) else {
                            c.navigate("library"); c.notify("Добавьте папку с музыкой")
                        }
                    }
                    ActionButton("Найти и скачать", pal) { c.navigate("search") }
                    ActionButton("Чарты", pal) { c.navigate("charts") }
                    ActionButton("Облако и друзья", pal) {
                        c.navigate(if (c.session != null) "social" else "account")
                    }
                }
            }
        }

        // 5 shell presets
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(16.dp)) {
                SectionTitle("5 оболочек и стилей", pal)
                Spacer(Modifier.height(4.dp))
                Text("Мгновенное переключение дизайна всего приложения. Тема экспортируется в VM2: и передаётся друзьям в чате.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShellPreset.entries.forEach { preset ->
                        val p = paletteFor(preset)
                        val active = c.palette.preset == preset
                        Column(
                            modifier = Modifier
                                .width(178.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.bgColor)
                                .border(if (active) 2.dp else 1.dp, if (active) p.accentColor else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                .clickable { c.applyShell(preset) }
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(22.dp).clip(CircleShape).background(p.accentColor))
                                Spacer(Modifier.width(8.dp))
                                Text(preset.label, color = p.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(8.dp)).background(p.cardColor))
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.fillMaxWidth(0.65f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(p.surfaceColor))
                            Spacer(Modifier.height(6.dp))
                            Text(preset.subtitle, color = p.textColor.copy(alpha = 0.6f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Chart preview
            GlassCard(pal, Modifier.weight(1f), pal.cardRadius.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Топ чарта • ${c.chartsRegion}", pal)
                        ActionButton("Все чарты", pal) { c.navigate("charts") }
                    }
                    if (c.chartList.isEmpty()) {
                        Text(if (c.chartLoading) "Загружаю чарт…" else "Нажмите «Все чарты», чтобы загрузить", color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp)
                    } else {
                        c.chartList.take(6).forEach { entry ->
                            ChartCompactRow(entry, c, pal)
                        }
                    }
                }
            }
            // Community preview / quick actions
            GlassCard(pal, Modifier.weight(1f), pal.cardRadius.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Выложенные здесь", pal)
                        ActionButton("Открыть", pal) { c.navigate("community") }
                    }
                    if (c.community.isEmpty()) {
                        Text(
                            "Общий чарт независимых авторов. Сервер блокирует выдачу себя за защищённых артистов, а при 3 жалобах трек скрывается автоматически.",
                            color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp
                        )
                    } else {
                        c.community.take(5).forEach { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { c.playCommunity(track) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Artwork(track.coverUrl, 38.dp, pal = pal, cornerRadius = 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${track.artist} • ${track.uploaderPublicId.ifBlank { "VibeMusic" }}", color = pal.textColor.copy(alpha = 0.55f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (track.artistVerified) PillBadge("✓ Артист", pal.accentColor)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Локальная библиотека: ${c.library.size} треков", color = pal.textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Добавить папку", pal) { c.pickAndScanFolder { chooseDirectoryDialog() } }
                        if (c.settings.musicFolders.isNotEmpty()) ActionButton("Обновить", pal) { c.scanLibrary() }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCompactRow(entry: ChartEntry, c: AppController, pal: VibePalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { c.playChart(entry) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${entry.rank}", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(24.dp))
        Artwork(entry.artworkUrl, 38.dp, pal = pal, cornerRadius = 8.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.artist, color = pal.textColor.copy(alpha = 0.55f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.PlayArrow, "Играть", tint = pal.accentColor, modifier = Modifier.size(20.dp))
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
        Text("Выбирай источник и регион. Play находит доступный поток; «Скачать» появляется только для источников, которые разрешают загрузку.", color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp)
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
                items(c.chartList, key = { "${it.rank}:${it.title}:${it.artist}" }) { entry ->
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
            Spacer(Modifier.width(8.dp))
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
    var query by remember { mutableStateOf(c.onlineQuery) }
    var provider by remember { mutableStateOf(SearchProviders.ALL) }
    var useYtDlp by remember { mutableStateOf(false) }

    fun runSearch() {
        if (query.trim().isBlank()) {
            c.notify("Введите название трека или исполнителя", true)
            return
        }
        c.searchOnline(query, useYtDlp = useYtDlp, provider = provider)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Поиск музыки", color = pal.textColor, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text(
                "Находите музыку, слушайте онлайн и сохраняйте доступные для загрузки треки.",
                color = pal.textColor.copy(alpha = 0.62f), fontSize = 13.sp
            )
        }

        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Трек, исполнитель или ссылка") },
                        leadingIcon = { Icon(Icons.Default.Search, null) }
                    )
                    ActionButton(
                        if (c.onlineSearching) "Ищу…" else "Найти",
                        pal, primary = true, enabled = !c.onlineSearching
                    ) { runSearch() }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchProviders.options.forEach { option ->
                        FilterChip(
                            selected = !useYtDlp && provider == option.id,
                            onClick = {
                                provider = option.id
                                useYtDlp = false
                            },
                            label = { Text(option.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pal.accentColor,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                    FilterChip(
                        selected = useYtDlp,
                        onClick = { useYtDlp = true },
                        label = { Text("YouTube · yt-dlp") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = pal.accentColor,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
                Text(
                    when {
                        useYtDlp -> "Поиск YouTube через локальный yt-dlp"
                        provider == SearchProviders.ALL -> "Источники: YouTube · SoundCloud · iTunes (превью)"
                        else -> "Источник: ${SearchProviders.label(provider)}"
                    },
                    color = pal.textColor.copy(alpha = 0.58f), fontSize = 11.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (c.onlineResults.isEmpty()) "Результаты" else "Найдено: ${c.onlineResults.size}",
                color = pal.textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold
            )
            Text(
                "Загрузки: ${c.settings.downloadDir}",
                color = pal.textColor.copy(alpha = 0.5f), fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }

        when {
            c.onlineSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = pal.accentColor)
                    Text("Ищем совпадения на музыкальных площадках…", color = pal.textColor.copy(alpha = 0.7f))
                }
            }
            c.onlineResults.isEmpty() -> Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(pal.cardRadius.dp))
                    .background(pal.cardColor.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.LibraryMusic, null, tint = pal.accentColor, modifier = Modifier.size(46.dp))
                    Text("Начните с поиска", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "Введите название песни или имя исполнителя. Результаты появятся здесь.",
                        color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(c.onlineResults, key = { it.id }) { track -> OnlineRow(track, c, pal) }
            }
        }
    }
}

@Composable
private fun OnlineRow(track: OnlineTrack, c: AppController, pal: VibePalette) {
    val resolving = c.resolvingId == track.id
    var showPlaylistPicker by remember(track.id) { mutableStateOf(false) }
    GlassCard(pal, Modifier.fillMaxWidth(), 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(track.artworkUrl, 54.dp, pal = pal, cornerRadius = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = pal.textColor.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.source + if (track.durationMs > 0) " • ${formatMs(track.durationMs)}" else "", color = pal.accentColor.copy(alpha = 0.85f), fontSize = 10.sp)
            }
            ActionButton(if (resolving) "Поток…" else "▶ Играть", pal, primary = true, enabled = !resolving) {
                c.playOnline(track)
            }
            Spacer(Modifier.width(6.dp))
            ActionButton(if (c.isFavorite(track.id)) "♥" else "♡", pal) {
                c.toggleFavorite(track)
            }
            Spacer(Modifier.width(6.dp))
            ActionButton("В очередь", pal) { c.enqueueOnlineTrack(track) }
            Spacer(Modifier.width(6.dp))
            ActionButton("В плейлист", pal) { showPlaylistPicker = true }
            Spacer(Modifier.width(6.dp))
            if (!track.webpageUrl.isNullOrBlank()) {
                ActionButton("Источник", pal) { c.openSource(track) }
                Spacer(Modifier.width(6.dp))
            }
            if (track.canDownload) {
                ActionButton("Скачать", pal) { c.downloadOnline(track) }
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
    var filter by remember { mutableStateOf("") }
    val filtered = remember(c.library, filter) {
        if (filter.isBlank()) c.library
        else c.library.filter {
            it.title.contains(filter, true) || it.artist.contains(filter, true) || it.album.contains(filter, true)
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(22.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionButton("+ Добавить папку", pal, primary = true) {
                c.pickAndScanFolder { chooseDirectoryDialog() }
            }
            ActionButton("Импортировать файлы", pal) {
                c.importAudioFiles(chooseAudioFilesDialog())
            }
            ActionButton("Обновить", pal) { c.scanLibrary() }
            if (c.settings.musicFolders.isNotEmpty()) {
                ActionButton("Очистить папки", pal) {
                    c.updateSettings { it.copy(musicFolders = emptyList()) }
                    c.library = emptyList()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Фильтр по названию, артисту или альбому") },
            leadingIcon = { Icon(Icons.Default.Search, null) }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Папки: ${c.settings.musicFolders.joinToString(" • ").ifBlank { "не выбраны" }} • Найдено: ${c.library.size}",
            color = pal.textColor.copy(alpha = 0.55f),
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(12.dp))
        if (c.library.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.LibraryMusic, null, tint = pal.accentColor.copy(alpha = 0.7f), modifier = Modifier.size(64.dp))
                    Text("Библиотека пуста", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Добавьте папку или импортируйте аудиофайлы напрямую из Проводника Windows. Поддерживаются MP3, WAV, FLAC, M4A, AAC, OGG, OPUS и WebM.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(filtered, key = { _, t -> t.id }) { _, track ->
                    val playing = c.audio.state.value.currentUri == track.path
                    GlassCard(pal, Modifier.fillMaxWidth(), 12.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (playing) pal.accentColor.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable { c.playLocalQueue(track) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(track.artworkPath, 48.dp, pal = pal, cornerRadius = 9.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    color = if (playing) pal.accentColor else pal.textColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${track.artist}${if (track.album.isNotBlank()) " • ${track.album}" else ""}",
                                    color = pal.textColor.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (track.durationMs > 0) {
                                Text(formatMs(track.durationMs), color = pal.textColor.copy(alpha = 0.5f), fontSize = 12.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            ActionButton(if (c.isFavorite(track.id)) "♥" else "♡", pal) { c.toggleFavorite(track) }
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.PlayArrow, null, tint = pal.accentColor, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}
