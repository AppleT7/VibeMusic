package com.vibemusic.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.local.DailyMix
import com.vibemusic.app.data.local.DailyMixGenerator
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.HomeCardsStyle
import com.vibemusic.app.data.prefs.HomeHeaderStyle
import com.vibemusic.app.data.prefs.HomeLayoutConfig
import com.vibemusic.app.data.prefs.HomeLayoutPresets
import com.vibemusic.app.data.prefs.HomeSectionId
import com.vibemusic.app.data.prefs.HomeShortcutsStyle
import com.vibemusic.app.data.prefs.HomeWaveStyle
import com.vibemusic.app.data.prefs.LogoShape
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.data.prefs.WaveCharacter
import com.vibemusic.app.data.prefs.WaveLanguage
import com.vibemusic.app.data.prefs.WaveMood
import com.vibemusic.app.data.remote.AggregatedChartTrack
import com.vibemusic.app.data.remote.ChartPlatform
import com.vibemusic.app.data.remote.ChartRegion
import com.vibemusic.app.data.remote.OnlineTrackResult
import com.vibemusic.app.ui.components.AiTrackBadge
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.PlayingEqualizerIndicator
import com.vibemusic.app.ui.components.PlaylistCoverCollage
import com.vibemusic.app.ui.components.TrackListSkeleton
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeCircleGlassButton
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.components.VibePillSelector
import com.vibemusic.app.ui.components.VibeSectionHeader
import com.vibemusic.app.ui.components.formatDuration
import com.vibemusic.app.ui.components.rememberArtworkDominantColor
import com.vibemusic.app.ui.components.vibePressScale
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import java.util.Calendar

private enum class ChartPeriodPreset(val label: String, val from: Int, val to: Int) {
    TODAY("Сегодня", 0, 1),
    WEEK("Неделя", 0, 7),
    MONTH("Месяц", 0, 30),
    YEAR("Год", 0, 365),
    ALL("Всё время", 0, 3650),
    CUSTOM("Свой", -1, -1)
}

private enum class ChartSortMode(val label: String) {
    POPULAR("По популярности"),
    NEWEST("Сначала новые"),
    STREAMS("По прослушиваниям")
}

private enum class ChartCategoryFilter(val label: String) {
    ALL("Все жанры"),
    FRESH_2025("Новинки 2025–26"),
    ERA_2020S("2020-е"),
    HIPHOP("Хип-хоп"),
    POP("Поп"),
    ROCK("Рок"),
    ELECTRONIC("Электроника")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    prefs: UserPreferencesState,
    homeLayout: HomeLayoutConfig = HomeLayoutPresets.forStylePreset(prefs.stylePreset),
    isOnline: Boolean,
    allTracks: List<TrackEntity>,
    recentTracks: List<TrackEntity>,
    downloadedTracks: List<TrackEntity>,
    favoriteTracks: List<TrackEntity>,
    mostPlayedTracks: List<TrackEntity>,
    charts: List<AggregatedChartTrack>,
    chartRegion: ChartRegion,
    chartPlatform: ChartPlatform,
    chartFromDays: Int,
    chartToDays: Int,
    chartsError: String?,
    isLoadingCharts: Boolean,
    downloadingChartKeys: Set<String> = emptySet(),
    waveRecommendations: List<OnlineTrackResult>,
    waveSeedTracks: List<TrackEntity> = emptyList(),
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPlayMyWave: () -> Unit,
    onSelectChartRegion: (ChartRegion) -> Unit,
    onSelectChartPlatform: (ChartPlatform) -> Unit,
    onSelectChartRange: (Int, Int) -> Unit,
    onRefreshCharts: () -> Unit,
    onPlayChartTrack: (AggregatedChartTrack) -> Unit,
    onDownloadChartTrack: (AggregatedChartTrack) -> Unit,
    onDeleteLocalTrack: (TrackEntity) -> Unit,
    onPlayOnlineTrack: (OnlineTrackResult) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDownloaded: () -> Unit,
    onGoToSearch: () -> Unit,
    onScanDevice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenTravelPack: () -> Unit = {},
    onSelectWaveFilters: (WaveMood, WaveCharacter, WaveLanguage) -> Unit = { _, _, _ -> },
    onSetWaveSeedTracks: (List<TrackEntity>) -> Unit = {},
    onClearWaveSeedTracks: () -> Unit = {},
    onDislikeWaveItem: (OnlineTrackResult) -> Unit = {},
    dailyMixes: List<DailyMix> = remember(allTracks) { DailyMixGenerator.generate(allTracks) },
    communityTracks: List<CommunityTrackEntity> = emptyList(),
    onOpenUploadCommunityTrack: () -> Unit = {},
    onPlayCommunityTrack: (CommunityTrackEntity) -> Unit = {},
    onToggleCommunityLike: (CommunityTrackEntity) -> Unit = {},
    onDeleteCommunityTrack: (CommunityTrackEntity) -> Unit = {},
    onReportCommunityTrack: (CommunityTrackEntity, String) -> Unit = { _, _ -> },
    onBlockArtist: (String) -> Unit = {},
    onToggleHideAiTracks: (Boolean) -> Unit = {},
    onSyncCloudCommunityTracks: () -> Unit = {}
) {
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }

    val currentPlayingTrack = remember(allTracks, currentPlayingUri) {
        allTracks.firstOrNull { it.uri == currentPlayingUri }
    }
    val ambientAccent = rememberArtworkDominantColor(
        artworkUri = currentPlayingTrack?.artworkUri,
        fallback = SpotifyGreen
    )

    var visibleChartCount by remember(charts) { mutableIntStateOf(20) }
    var sliderRange by remember(chartFromDays, chartToDays) {
        mutableStateOf(chartFromDays.toFloat()..chartToDays.toFloat())
    }
    var showCustomChartSlider by remember { mutableStateOf(false) }
    var inspectedMix by remember { mutableStateOf<DailyMix?>(null) }
    var chartSortMode by remember { mutableStateOf(ChartSortMode.POPULAR) }
    var chartCategory by remember { mutableStateOf(ChartCategoryFilter.ALL) }
    var hideHolidayAndRetro by remember { mutableStateOf(true) }

    val displayedCharts = remember(charts, chartSortMode, chartCategory, hideHolidayAndRetro, prefs.hideAiTracks, prefs.blockedArtists) {
        charts
            .filter { item ->
                if (hideHolidayAndRetro && (item.isHoliday || item.releaseYear in 1901..2012)) {
                    false
                } else if (prefs.hideAiTracks && item.isAiGenerated) {
                    false
                } else if (AppPreferences.isArtistBlocked(item.artist, prefs.blockedArtists)) {
                    false
                } else {
                    when (chartCategory) {
                        ChartCategoryFilter.ALL -> true
                        ChartCategoryFilter.FRESH_2025 -> item.releaseYear >= 2025 || item.releaseYear == 0 && item.consensusRank <= 25
                        ChartCategoryFilter.ERA_2020S -> item.releaseYear >= 2020 || item.releaseYear == 0
                        ChartCategoryFilter.HIPHOP -> item.genre.contains("хип", true) || item.genre.contains("hip", true) || item.genre.contains("rap", true) || item.genre.contains("рэп", true)
                        ChartCategoryFilter.POP -> item.genre.contains("поп", true) || item.genre.contains("pop", true)
                        ChartCategoryFilter.ROCK -> item.genre.contains("рок", true) || item.genre.contains("rock", true) || item.genre.contains("alt", true)
                        ChartCategoryFilter.ELECTRONIC -> item.genre.contains("электр", true) || item.genre.contains("dance", true) || item.genre.contains("electr", true) || item.genre.contains("house", true)
                    }
                }
            }
            .let { list ->
                when (chartSortMode) {
                    ChartSortMode.POPULAR -> list
                    ChartSortMode.NEWEST -> list.sortedWith(
                        compareByDescending<AggregatedChartTrack> { it.releaseDate }
                            .thenByDescending { it.releaseYear }
                            .thenBy { it.consensusRank }
                    )
                    ChartSortMode.STREAMS -> list.sortedWith(
                        compareByDescending<AggregatedChartTrack> { it.playCount }
                            .thenBy { it.consensusRank }
                    )
                }
            }
            .mapIndexed { idx, item -> item.copy(consensusRank = idx + 1) }
    }

    val activeChartPreset = remember(chartFromDays, chartToDays, showCustomChartSlider) {
        if (showCustomChartSlider) ChartPeriodPreset.CUSTOM
        else ChartPeriodPreset.entries.firstOrNull { it.from == chartFromDays && it.to == chartToDays } ?: ChartPeriodPreset.CUSTOM
    }

    val filteredMixes = remember(dailyMixes, prefs.blockedArtists, prefs.hideAiTracks) {
        dailyMixes.mapNotNull { mix ->
            val cleanedTracks = mix.tracks.filterNot { tr ->
                AppPreferences.isArtistBlocked(tr.artist, prefs.blockedArtists) ||
                    (prefs.hideAiTracks && AiTrackDetector.isAiTrack(tr))
            }
            if (cleanedTracks.isEmpty()) null else mix.copy(tracks = cleanedTracks)
        }
    }

    val visibleWaveRecs = remember(waveRecommendations, prefs.blockedArtists, prefs.hideAiTracks) {
        waveRecommendations.filterNot { item ->
            AppPreferences.isArtistBlocked(item.artist, prefs.blockedArtists) ||
                (prefs.hideAiTracks && AiTrackDetector.isAiTrack(item.title, item.artist, item.album))
        }
    }
    val normalizedHomeLayout = remember(homeLayout) { homeLayout.normalized() }
    var showWaveCustomize by remember { mutableStateOf(false) }
    var showWaveStats by remember { mutableStateOf(false) }
    var spotifyFilterTab by remember { mutableIntStateOf(0) }
    var scFilterTab by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = ambientAccent)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 165.dp)
        ) {
            // Header driven by HomeLayoutConfig.headerStyle
            item(key = "home_header") {
                val logoShape = when (prefs.customLogoShape) {
                    LogoShape.CIRCLE -> CircleShape
                    LogoShape.ROUNDED -> RoundedCornerShape(12.dp)
                    LogoShape.SQUARE -> RoundedCornerShape(0.dp)
                }
                when (normalizedHomeLayout.headerStyle) {
                    HomeHeaderStyle.SPOTIFY_PILLS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!prefs.customLogoUri.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, SpotifyGreen, CircleShape)
                                        .clickable(onClick = onOpenSettings)
                                ) {
                                    AsyncImage(
                                        model = prefs.customLogoUri,
                                        contentDescription = "Профиль",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                VibeCircleGlassButton(onClick = onOpenSettings, size = 34.dp, tint = SpotifyGreen.copy(alpha = 0.2f)) {
                                    Text("V", color = SpotifyGreen, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf("Все", "Музыка", "Волна", "Офлайн").forEachIndexed { idx, lbl ->
                                    val active = spotifyFilterTab == idx
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (active) SpotifyGreen else Color(0xFF282828))
                                            .clickable {
                                                spotifyFilterTab = idx
                                                when (idx) {
                                                    2 -> onPlayMyWave()
                                                    3 -> onOpenDownloaded()
                                                }
                                            }
                                            .padding(horizontal = 13.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (active) Color.Black else SpotifyTextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            VibeCircleGlassButton(onClick = onOpenStats, size = 34.dp) {
                                Icon(Icons.Default.BarChart, contentDescription = "Статистика", tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    HomeHeaderStyle.APPLE_EDITORIAL -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Слушать сейчас",
                                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 28.sp, fontWeight = FontWeight.Black),
                                    color = SpotifyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VibeCircleGlassButton(onClick = onOpenStats, size = 36.dp) {
                                        Icon(Icons.Default.BarChart, contentDescription = "Статистика", tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                    }
                                    VibeCircleGlassButton(onClick = onOpenSettings, size = 36.dp) {
                                        Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 12.dp)
                                    .height(0.6.dp)
                                    .background(Color.White.copy(alpha = 0.16f))
                            )
                        }
                    }
                    HomeHeaderStyle.SOUNDCLOUD_TABS -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Главная",
                                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp, fontWeight = FontWeight.Black),
                                        color = SpotifyTextPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isOnline) Color(0xFFFF5500) else SpotifyTextSecondary)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VibeCircleGlassButton(onClick = onOpenStats, size = 36.dp) {
                                        Icon(Icons.Default.BarChart, contentDescription = "Статистика", tint = Color(0xFFFF5500), modifier = Modifier.size(18.dp))
                                    }
                                    VibeCircleGlassButton(onClick = onOpenSettings, size = 36.dp) {
                                        Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Лента", "В тренде", "Волна", "Офлайн").forEachIndexed { idx, lbl ->
                                    val active = scFilterTab == idx
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (active) Color(0xFFFF5500) else Color(0xFF1F1F1F))
                                            .border(1.dp, if (active) Color(0xFFFF5500) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                            .clickable {
                                                scFilterTab = idx
                                                when (idx) {
                                                    2 -> onPlayMyWave()
                                                    3 -> onOpenDownloaded()
                                                }
                                            }
                                            .padding(horizontal = 13.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = if (active) Color.White else SpotifyTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HomeHeaderStyle.YANDEX_MINIMAL, HomeHeaderStyle.MINIMAL -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!prefs.customLogoUri.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(logoShape)
                                            .border(prefs.customLogoBorderWidthDp.dp, SpotifyGreen, logoShape)
                                    ) {
                                        AsyncImage(
                                            model = prefs.customLogoUri,
                                            contentDescription = "Логотип",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Text(
                                    text = "Главная",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = SpotifyTextPrimary
                                )
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isOnline) SpotifyGreen else SpotifyTextSecondary)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VibeCircleGlassButton(onClick = onOpenStats, size = 34.dp) {
                                    Icon(Icons.Default.BarChart, contentDescription = "Статистика", tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                }
                                VibeCircleGlassButton(onClick = onOpenSettings, size = 34.dp) {
                                    Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HomeHeaderStyle.GREETING -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (!prefs.customLogoUri.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(logoShape)
                                            .border(prefs.customLogoBorderWidthDp.dp, SpotifyGreen, logoShape)
                                    ) {
                                        AsyncImage(
                                            model = prefs.customLogoUri,
                                            contentDescription = "Логотип",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column {
                                    Text(
                                        text = greeting,
                                        style = MaterialTheme.typography.displaySmall,
                                        color = SpotifyTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (isOnline) SpotifyGreen else SpotifyTextSecondary)
                                        )
                                        Text(
                                            text = if (isOnline) "Онлайн • ${allTracks.size} треков" else "Офлайн • ${allTracks.size} треков",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isOnline) SpotifyGreen else SpotifyTextSecondary
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VibeCircleGlassButton(onClick = onOpenStats) {
                                    Icon(Icons.Default.BarChart, contentDescription = "Статистика", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                }
                                VibeCircleGlassButton(onClick = onOpenSettings) {
                                    Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (allTracks.isEmpty()) {
                item(key = "empty_library") {
                    VibeGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        cornerRadius = 22.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Твоя медиатека пока пуста", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Найди и скачай любимые треки для поездок или просканируй музыку на телефоне.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = onGoToSearch,
                                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Найти и скачать музыку", fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onScanDevice,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = SpotifyTextPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("Сканировать память телефона", color = SpotifyTextPrimary)
                            }
                        }
                    }
                }
            }

            // Dynamic Ordered Sections driven by HomeLayoutConfig
            normalizedHomeLayout.sectionOrder.forEach { sectionId ->
                if (!normalizedHomeLayout.isVisible(sectionId)) return@forEach

                when (sectionId) {
                    HomeSectionId.WAVE -> {
                        if (normalizedHomeLayout.waveStyle == HomeWaveStyle.HIDDEN) return@forEach
                        item(key = "sec_wave") {
                            val auroraTransition = rememberInfiniteTransition(label = "aurora")
                            val rawDrift by auroraTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(tween(7500, easing = LinearEasing), RepeatMode.Reverse),
                                label = "drift"
                            )
                            val drift = if (currentPlayingUri != null && !isPlaybackPlaying) 0.5f else rawDrift
                            val waveStyle = normalizedHomeLayout.waveStyle
                            val isYandexHero = waveStyle == HomeWaveStyle.YANDEX_HERO
                            val isDeezerFlow = waveStyle == HomeWaveStyle.DEEZER_FLOW
                            val isCompactBar = waveStyle == HomeWaveStyle.COMPACT_BAR
                            val heroShape = RoundedCornerShape(
                                when {
                                    isCompactBar -> 14.dp
                                    isYandexHero -> 28.dp
                                    normalizedHomeLayout.cardsStyle == HomeCardsStyle.SOUNDCLOUD_DENSE -> 10.dp
                                    else -> 24.dp
                                }
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .shadow(if (isCompactBar) 4.dp else 18.dp, heroShape)
                                    .clip(heroShape)
                                    .background(
                                        when {
                                            isYandexHero -> Color(0xFF1A140B)
                                            isDeezerFlow -> Color(0xFF1A0D2E)
                                            normalizedHomeLayout.cardsStyle == HomeCardsStyle.SOUNDCLOUD_DENSE -> Color(0xFF181412)
                                            else -> Color(0xFF101916)
                                        }
                                    )
                                    .border(1.dp, Color.White.copy(alpha = if (isCompactBar) 0.08f else 0.14f), heroShape)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onPlayMyWave)
                                ) {
                                    if (!isCompactBar) {
                                        Canvas(modifier = Modifier.matchParentSize()) {
                                            val orb1 = if (isYandexHero) Color(0xFFFFCC00) else SpotifyGreen
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    listOf(orb1.copy(alpha = if (isYandexHero) 0.55f else 0.48f), Color.Transparent),
                                                    center = Offset(size.width * (0.20f + 0.30f * drift), size.height * if (isYandexHero) 0.30f else 0.35f),
                                                    radius = size.width * 0.72f
                                                ),
                                                radius = size.width * 0.72f,
                                                center = Offset(size.width * (0.20f + 0.30f * drift), size.height * if (isYandexHero) 0.30f else 0.35f)
                                            )
                                            val orb2 = when {
                                                isYandexHero -> Color(0xFFFF6D00)
                                                isDeezerFlow -> Color(0xFFEC4899)
                                                else -> Color(0xFF0EA5E9)
                                            }
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    listOf(orb2.copy(alpha = 0.44f), Color.Transparent),
                                                    center = Offset(size.width * (0.85f - 0.25f * drift), size.height * 0.80f),
                                                    radius = size.width * 0.58f
                                                ),
                                                radius = size.width * 0.58f,
                                                center = Offset(size.width * (0.85f - 0.25f * drift), size.height * 0.80f)
                                            )
                                        }
                                    }

                                    when {
                                        isYandexHero -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 20.dp, vertical = 32.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
                                                    Text(
                                                        text = "БЕСКОНЕЧНЫЙ ПОТОК",
                                                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                                                        color = Color(0xFFFFD54F)
                                                    )
                                                }
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    text = "Моя волна",
                                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, fontWeight = FontWeight.Black),
                                                    color = Color.White
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = if (waveSeedTracks.isNotEmpty()) {
                                                        "По трекам: " + waveSeedTracks.joinToString(", ") { it.title }
                                                    } else {
                                                        "${prefs.waveMood.label} • ${prefs.waveCharacter.label} • ${prefs.waveLanguage.label}"
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color.White.copy(alpha = 0.82f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(22.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(76.dp)
                                                        .vibePressScale()
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.16f))
                                                        .border(2.dp, SpotifyGreen.copy(alpha = 0.85f), CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(62.dp)
                                                            .clip(CircleShape)
                                                            .background(SpotifyGreen),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PlayArrow,
                                                            contentDescription = "Запустить волну",
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(36.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(20.dp))
                                                Row(
                                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    VibeCircleGlassButton(onClick = { showWaveStats = true }, size = 36.dp, tint = Color.Black.copy(alpha = 0.42f)) {
                                                        Icon(Icons.Default.Insights, contentDescription = "Статистика волны", tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                                    }
                                                    VibeCircleGlassButton(onClick = { showWaveCustomize = !showWaveCustomize }, size = 36.dp, tint = Color.Black.copy(alpha = 0.42f)) {
                                                        Icon(Icons.Default.Tune, contentDescription = "Настроить волну", tint = Color.White, modifier = Modifier.size(18.dp))
                                                    }
                                                    listOf(WaveMood.ENERGETIC, WaveMood.CALM, WaveMood.GYM).forEach { m ->
                                                        val active = prefs.waveMood == m
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(18.dp))
                                                                .background(if (active) SpotifyGreen else Color.Black.copy(alpha = 0.4f))
                                                                .clickable { onSelectWaveFilters(m, prefs.waveCharacter, prefs.waveLanguage) }
                                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                                        ) {
                                                            Text(m.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (active) Color.Black else Color.White, maxLines = 1, softWrap = false)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        isDeezerFlow -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp, vertical = 22.dp),
                                                verticalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(72.dp)
                                                            .vibePressScale()
                                                            .clip(CircleShape)
                                                            .background(Brush.radialGradient(listOf(Color(0xFFA238FF), Color(0xFFEC4899))))
                                                            .border(3.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Default.PlayArrow, contentDescription = "Запустить Flow", tint = Color.White, modifier = Modifier.size(36.dp))
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text("FLOW", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.ExtraBold), color = Color(0xFFE9D5FF))
                                                        Text("Моя волна", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = Color.White)
                                                        Text("${prefs.waveMood.label} • ${prefs.waveCharacter.label}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.78f))
                                                    }
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        VibeCircleGlassButton(onClick = { showWaveStats = true }, size = 34.dp, tint = Color.Black.copy(alpha = 0.35f)) {
                                                            Icon(Icons.Default.Insights, contentDescription = "Статистика волны", tint = SpotifyGreen, modifier = Modifier.size(17.dp))
                                                        }
                                                        VibeCircleGlassButton(onClick = { showWaveCustomize = !showWaveCustomize }, size = 34.dp, tint = Color.Black.copy(alpha = 0.35f)) {
                                                            Icon(Icons.Default.Tune, contentDescription = "Настроить волну", tint = Color.White, modifier = Modifier.size(17.dp))
                                                        }
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    listOf(WaveMood.ENERGETIC, WaveMood.CALM, WaveMood.SAD, WaveMood.GYM).forEach { m ->
                                                        val active = prefs.waveMood == m
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(16.dp))
                                                                .background(if (active) Color(0xFFA238FF) else Color.White.copy(alpha = 0.1f))
                                                                .clickable { onSelectWaveFilters(m, prefs.waveCharacter, prefs.waveLanguage) }
                                                                .padding(horizontal = 11.dp, vertical = 6.dp)
                                                        ) {
                                                            Text(m.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        isCompactBar -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .vibePressScale()
                                                        .clip(CircleShape)
                                                        .background(SpotifyGreen),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.PlayArrow, contentDescription = "Запустить волну", tint = Color.Black, modifier = Modifier.size(24.dp))
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Моя волна",
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (waveSeedTracks.isNotEmpty()) {
                                                            "По трекам (${waveSeedTracks.size})"
                                                        } else {
                                                            "${prefs.waveMood.label} • ${prefs.waveCharacter.label}"
                                                        },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White.copy(alpha = 0.72f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                VibeCircleGlassButton(onClick = { showWaveStats = true }, size = 34.dp, tint = Color.White.copy(alpha = 0.08f)) {
                                                    Icon(Icons.Default.Insights, contentDescription = "Статистика волны", tint = SpotifyGreen, modifier = Modifier.size(17.dp))
                                                }
                                                VibeCircleGlassButton(onClick = { showWaveCustomize = !showWaveCustomize }, size = 34.dp, tint = Color.White.copy(alpha = 0.08f)) {
                                                    Icon(Icons.Default.Tune, contentDescription = "Настроить волну", tint = Color.White, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                        else -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = "ПОТОК ПОД ВКУС",
                                                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                                                            color = SpotifyGreen
                                                        )
                                                    }
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = "Моя волна",
                                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                                        color = Color.White
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = if (waveSeedTracks.isNotEmpty()) {
                                                            "По трекам: " + waveSeedTracks.joinToString(", ") { it.title }
                                                        } else {
                                                            "${prefs.waveMood.label} • ${prefs.waveCharacter.label} • ${prefs.waveLanguage.label}"
                                                        },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White.copy(alpha = 0.8f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    VibeCircleGlassButton(
                                                        onClick = { showWaveStats = true },
                                                        size = 38.dp,
                                                        tint = Color.Black.copy(alpha = 0.35f)
                                                    ) {
                                                        Icon(Icons.Default.Insights, contentDescription = "Статистика волны", tint = SpotifyGreen, modifier = Modifier.size(19.dp))
                                                    }
                                                    VibeCircleGlassButton(
                                                        onClick = { showWaveCustomize = !showWaveCustomize },
                                                        size = 38.dp,
                                                        tint = Color.Black.copy(alpha = 0.35f)
                                                    ) {
                                                        Icon(Icons.Default.Tune, contentDescription = "Настроить волну", tint = Color.White, modifier = Modifier.size(19.dp))
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .size(50.dp)
                                                            .vibePressScale()
                                                            .clip(CircleShape)
                                                            .background(SpotifyGreen),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PlayArrow,
                                                            contentDescription = "Запустить волну",
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(30.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = showWaveCustomize) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.36f))
                                            .padding(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        VibePillSelector(
                                            items = WaveMood.entries,
                                            selected = prefs.waveMood,
                                            label = { it.label },
                                            onSelect = { onSelectWaveFilters(it, prefs.waveCharacter, prefs.waveLanguage) }
                                        )
                                        VibePillSelector(
                                            items = WaveCharacter.entries,
                                            selected = prefs.waveCharacter,
                                            label = { it.label },
                                            onSelect = { onSelectWaveFilters(prefs.waveMood, it, prefs.waveLanguage) }
                                        )
                                        VibePillSelector(
                                            items = WaveLanguage.entries,
                                            selected = prefs.waveLanguage,
                                            label = { it.label },
                                            onSelect = { onSelectWaveFilters(prefs.waveMood, prefs.waveCharacter, it) }
                                        )
                                        var showSeedPicker by remember { mutableStateOf(false) }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (waveSeedTracks.isEmpty()) "Опорные треки волны (до 5)" else "По трекам (${waveSeedTracks.size}/5)",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = Color.White.copy(alpha = 0.9f)
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (waveSeedTracks.isNotEmpty()) {
                                                        Text(
                                                            text = "Сбросить",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = Color(0xFFFF8A8A),
                                                            modifier = Modifier.clickable { onClearWaveSeedTracks() }
                                                        )
                                                    }
                                                    Text(
                                                        text = "Выбрать треки",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = SpotifyGreen,
                                                        modifier = Modifier.clickable { showSeedPicker = true }
                                                    )
                                                }
                                            }
                                            if (waveSeedTracks.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    waveSeedTracks.forEach { st ->
                                                        Row(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .background(SpotifyGreen.copy(alpha = 0.18f))
                                                                .clickable {
                                                                    onSetWaveSeedTracks(waveSeedTracks.filterNot { it.id == st.id && it.uri == st.uri })
                                                                }
                                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Text(
                                                                text = st.title,
                                                                color = Color.White,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Icon(Icons.Default.Close, contentDescription = "Убрать", tint = SpotifyGreen, modifier = Modifier.size(13.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (showSeedPicker) {
                                            var seedQuery by remember { mutableStateOf("") }
                                            var selectedSet by remember(waveSeedTracks) { mutableStateOf(waveSeedTracks.map { it.uri }.toSet()) }
                                            val filtered = remember(allTracks, seedQuery) {
                                                val q = seedQuery.trim().lowercase()
                                                if (q.isEmpty()) allTracks.take(40)
                                                else allTracks.filter {
                                                    it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                                                }.take(40)
                                            }
                                            AlertDialog(
                                                onDismissRequest = { showSeedPicker = false },
                                                containerColor = Color(0xFF1A1B23),
                                                title = {
                                                    Text("Выберите треки для волны (до 5)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                                },
                                                text = {
                                                    Column(
                                                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedTextField(
                                                            value = seedQuery,
                                                            onValueChange = { seedQuery = it },
                                                            label = { Text("Поиск по библиотеке") },
                                                            singleLine = true,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                                                            items(filtered, key = { it.uri }) { tr ->
                                                                val checked = tr.uri in selectedSet
                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .clip(RoundedCornerShape(10.dp))
                                                                        .background(if (checked) SpotifyGreen.copy(alpha = 0.16f) else Color.Transparent)
                                                                        .clickable {
                                                                            selectedSet = if (checked) {
                                                                                selectedSet - tr.uri
                                                                            } else if (selectedSet.size < 5) {
                                                                                selectedSet + tr.uri
                                                                            } else selectedSet
                                                                        }
                                                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Column(modifier = Modifier.weight(1f)) {
                                                                        Text(tr.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                        Text(tr.artist, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                    }
                                                                    if (checked) {
                                                                        Icon(Icons.Default.Check, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                },
                                                confirmButton = {
                                                    Button(
                                                        onClick = {
                                                            val chosen = allTracks.filter { it.uri in selectedSet }.take(5)
                                                            onSetWaveSeedTracks(chosen)
                                                            showSeedPicker = false
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                                                    ) {
                                                        Text("Применить", fontWeight = FontWeight.Bold)
                                                    }
                                                },
                                                dismissButton = {
                                                    TextButton(onClick = { showSeedPicker = false }) {
                                                        Text("Отмена", color = Color.White.copy(alpha = 0.7f))
                                                    }
                                                }
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(SpotifyGreen.copy(alpha = 0.14f))
                                                .clickable { showWaveStats = true }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Посмотреть, по каким трекам собрана волна →",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = SpotifyGreen
                                            )
                                            Icon(Icons.Default.Insights, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }

                                if (showWaveStats) {
                                    WaveStatsSheet(
                                        allTracks = allTracks,
                                        prefs = prefs,
                                        currentPlayingUri = currentPlayingUri,
                                        onDismiss = { showWaveStats = false },
                                        onStartWave = {
                                            showWaveStats = false
                                            onPlayMyWave()
                                        },
                                        onPlayTrack = { queue, idx ->
                                            showWaveStats = false
                                            onPlayTracks(queue, idx)
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }

                    HomeSectionId.SHORTCUTS -> {
                        if (allTracks.isEmpty() || normalizedHomeLayout.shortcutsStyle == HomeShortcutsStyle.HIDDEN) return@forEach
                        item(key = "sec_shortcuts") {
                            when (normalizedHomeLayout.shortcutsStyle) {
                                HomeShortcutsStyle.TILES_2X2 -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            LushQuickTile(
                                                title = "Любимые",
                                                subtitle = "${favoriteTracks.size} треков",
                                                icon = Icons.Default.Favorite,
                                                colors = listOf(Color(0xFF9D174D), Color(0xFF4C0519)),
                                                modifier = Modifier.weight(1f),
                                                onClick = onOpenFavorites
                                            )
                                            LushQuickTile(
                                                title = "Скачано",
                                                subtitle = "${downloadedTracks.size.coerceAtLeast(allTracks.size)} офлайн",
                                                icon = Icons.Default.DownloadDone,
                                                colors = listOf(Color(0xFF065F46), Color(0xFF022C22)),
                                                modifier = Modifier.weight(1f),
                                                onClick = onOpenDownloaded
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            val topPool = mostPlayedTracks.ifEmpty { allTracks }
                                            LushQuickTile(
                                                title = "Ваши хиты",
                                                subtitle = if (mostPlayedTracks.isNotEmpty()) "Топ ротации" else "Вся музыка",
                                                icon = Icons.Default.Whatshot,
                                                colors = listOf(Color(0xFF7C2D12), Color(0xFF431407)),
                                                modifier = Modifier.weight(1f),
                                                onClick = { if (topPool.isNotEmpty()) onPlayTracks(topPool, 0) }
                                            )
                                            LushQuickTile(
                                                title = "В полёт",
                                                subtitle = "Пакет без сети",
                                                icon = Icons.Default.FlightTakeoff,
                                                colors = listOf(Color(0xFF1E3A8A), Color(0xFF172554)),
                                                modifier = Modifier.weight(1f),
                                                onClick = onOpenTravelPack
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(18.dp))
                                }
                                HomeShortcutsStyle.SPOTIFY_GRID_2X3 -> {
                                    val gridTracks = remember(recentTracks, allTracks) {
                                        (recentTracks + allTracks).distinctBy { it.id }.take(5)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(top = 2.dp, bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 6 slots: Favorite tile + up to 5 recent tracks
                                        val slots: List<TrackEntity?> = listOf(null) + gridTracks
                                        slots.chunked(2).forEach { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                pair.forEach { tr ->
                                                    if (tr == null) {
                                                        Row(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(54.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(Color(0xFF282828))
                                                                .clickable(onClick = onOpenFavorites),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(54.dp)
                                                                    .background(Brush.linearGradient(listOf(Color(0xFF450AF5), Color(0xFFC4EFD9)))),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                                            }
                                                            Spacer(Modifier.width(9.dp))
                                                            Text(
                                                                text = "Любимые треки",
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                                                                color = SpotifyTextPrimary,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                            )
                                                        }
                                                    } else {
                                                        val isCurrent = tr.uri == currentPlayingUri && currentPlayingUri != null
                                                        Row(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(54.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (isCurrent) SpotifyGreen.copy(alpha = 0.22f) else Color(0xFF282828))
                                                                .clickable { onPlayTracks(gridTracks, gridTracks.indexOf(tr)) },
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            ArtworkImage(
                                                                artworkUri = tr.artworkUri,
                                                                contentDescription = tr.title,
                                                                size = 54.dp,
                                                                cornerRadius = 0.dp
                                                            )
                                                            Spacer(Modifier.width(9.dp))
                                                            Text(
                                                                text = tr.title,
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                                                                color = if (isCurrent) SpotifyGreen else SpotifyTextPrimary,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                            )
                                                            if (isCurrent) {
                                                                PlayingEqualizerIndicator(isPlaying = isPlaybackPlaying, color = SpotifyGreen)
                                                                Spacer(Modifier.width(6.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                                HomeShortcutsStyle.SOUNDCLOUD_FEED -> {
                                    val feedTracks = remember(recentTracks, allTracks) {
                                        (recentTracks + allTracks).distinctBy { it.id }.take(3)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        feedTracks.forEachIndexed { idx, tr ->
                                            val isCurrent = tr.uri == currentPlayingUri && currentPlayingUri != null
                                            SoundCloudFeedCard(
                                                track = tr,
                                                seed = idx + 1,
                                                isCurrent = isCurrent,
                                                isPlaying = isPlaybackPlaying,
                                                onClick = { onPlayTracks(feedTracks, idx) }
                                            )
                                        }
                                    }
                                }
                                HomeShortcutsStyle.PILL_STRIP -> {
                                    val topPool = mostPlayedTracks.ifEmpty { allTracks }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp)
                                            .padding(top = 2.dp, bottom = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        QuickPillChip("Любимые (${favoriteTracks.size})", Icons.Default.Favorite, Color(0xFFEC4899), onOpenFavorites)
                                        QuickPillChip("Скачано", Icons.Default.DownloadDone, SpotifyGreen, onOpenDownloaded)
                                        QuickPillChip("Ваши хиты", Icons.Default.Whatshot, Color(0xFFF97316)) {
                                            if (topPool.isNotEmpty()) onPlayTracks(topPool, 0)
                                        }
                                        QuickPillChip("В полёт", Icons.Default.FlightTakeoff, Color(0xFF60A5FA), onOpenTravelPack)
                                    }
                                }
                                HomeShortcutsStyle.HIDDEN -> Unit
                            }
                        }
                    }

                    HomeSectionId.MIXES -> {
                        if (allTracks.isEmpty() || filteredMixes.isEmpty()) return@forEach
                        item(key = "sec_mixes") {
                            val mixesTitle = if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.APPLE_SHOWCASE) {
                                "Топ-подборки для вас"
                            } else {
                                "Миксы дня"
                            }
                            VibeSectionHeader(
                                title = mixesTitle,
                                subtitle = if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.APPLE_SHOWCASE) null else "Собрано специально под ваш вкус"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.SOUNDCLOUD_DENSE) 10.dp else 14.dp)
                            ) {
                                items(filteredMixes, key = { "mix_${it.id}" }) { mix ->
                                    DailyMixCard(
                                        mix = mix,
                                        cardsStyle = normalizedHomeLayout.cardsStyle,
                                        onOpenDetails = { inspectedMix = mix },
                                        onQuickPlay = { onPlayTracks(mix.tracks, 0) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                        }
                    }

                    HomeSectionId.RECENT -> {
                        if (allTracks.isEmpty() || recentTracks.isEmpty()) return@forEach
                        item(key = "sec_recent") {
                            SectionCarousel(
                                title = if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.APPLE_SHOWCASE) "Недавно слушали" else "Недавно слушали",
                                subtitle = if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.SPOTIFY_SQUARES) null else "Быстрый возврат к трекам",
                                tracks = recentTracks,
                                currentPlayingUri = currentPlayingUri,
                                isPlaybackPlaying = isPlaybackPlaying,
                                cardsStyle = normalizedHomeLayout.cardsStyle,
                                onPlayTracks = onPlayTracks
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    HomeSectionId.DOWNLOADED -> {
                        if (allTracks.isEmpty() || downloadedTracks.isEmpty()) return@forEach
                        item(key = "sec_downloaded") {
                            SectionCarousel(
                                title = "Скачано для офлайна",
                                subtitle = "${downloadedTracks.size} треков без интернета",
                                tracks = downloadedTracks,
                                currentPlayingUri = currentPlayingUri,
                                isPlaybackPlaying = isPlaybackPlaying,
                                cardsStyle = normalizedHomeLayout.cardsStyle,
                                onPlayTracks = onPlayTracks
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    HomeSectionId.ADDED -> {
                        if (allTracks.isEmpty()) return@forEach
                        item(key = "sec_added") {
                            SectionCarousel(
                                title = "Недавно добавленные",
                                subtitle = "Свежие поступления в медиатеке",
                                tracks = allTracks.take(15),
                                currentPlayingUri = currentPlayingUri,
                                isPlaybackPlaying = isPlaybackPlaying,
                                cardsStyle = normalizedHomeLayout.cardsStyle,
                                onPlayTracks = onPlayTracks
                            )
                            Spacer(Modifier.height(20.dp))
                        }
                    }

                    HomeSectionId.RECOMMENDATIONS -> {
                        if (visibleWaveRecs.isEmpty()) return@forEach
                        item(key = "sec_recs") {
                            val cardW = when (normalizedHomeLayout.cardsStyle) {
                                HomeCardsStyle.SPOTIFY_SQUARES -> 150.dp
                                HomeCardsStyle.APPLE_SHOWCASE -> 166.dp
                                HomeCardsStyle.SOUNDCLOUD_DENSE -> 136.dp
                                else -> 146.dp
                            }
                            val artCorner = when (normalizedHomeLayout.cardsStyle) {
                                HomeCardsStyle.SPOTIFY_SQUARES -> 4.dp
                                HomeCardsStyle.SOUNDCLOUD_DENSE -> 6.dp
                                HomeCardsStyle.YANDEX_BENTO -> 18.dp
                                else -> 10.dp
                            }
                            val cardCorner = when (normalizedHomeLayout.cardsStyle) {
                                HomeCardsStyle.SPOTIFY_SQUARES -> 6.dp
                                HomeCardsStyle.SOUNDCLOUD_DENSE -> 8.dp
                                HomeCardsStyle.YANDEX_BENTO -> 20.dp
                                else -> 14.dp
                            }
                            val pad = if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.SPOTIFY_SQUARES) 0.dp else 8.dp
                            VibeSectionHeader(
                                title = "Новое по вашему вкусу",
                                subtitle = "Подборка с YouTube и SoundCloud"
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(visibleWaveRecs, key = { idx, item -> "rec_${idx}_${item.videoId}" }) { _, item ->
                                    Column(
                                        modifier = Modifier
                                            .width(cardW)
                                            .vibePressScale()
                                            .clip(RoundedCornerShape(cardCorner))
                                            .background(
                                                if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.SPOTIFY_SQUARES) Color.Transparent
                                                else Color.White.copy(alpha = 0.04f)
                                            )
                                            .then(
                                                if (normalizedHomeLayout.cardsStyle == HomeCardsStyle.SPOTIFY_SQUARES || normalizedHomeLayout.cardsStyle == HomeCardsStyle.APPLE_SHOWCASE) {
                                                    Modifier
                                                } else {
                                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(cardCorner))
                                                }
                                            )
                                            .clickable { onPlayOnlineTrack(item) }
                                            .padding(pad)
                                    ) {
                                        Box {
                                            ArtworkImage(
                                                artworkUri = item.thumbnailUrl,
                                                contentDescription = item.title,
                                                size = cardW - pad * 2,
                                                cornerRadius = artCorner
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(5.dp)
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.7f))
                                                    .clickable { onDislikeWaveItem(item) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Не предлагать",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = SpotifyTextPrimary,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.artist,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                        }
                    }

                    HomeSectionId.CHARTS -> {
                        if (!(isOnline || chartPlatform == ChartPlatform.COMMUNITY)) return@forEach
                        item(key = "charts_header") {
                            Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (chartPlatform == ChartPlatform.COMMUNITY) "Выложенные в приложении" else "Чарты мира и РФ",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (chartPlatform == ChartPlatform.COMMUNITY) {
                                    "Треков авторов VibeMusic: ${communityTracks.size}"
                                } else {
                                    "Топ-${displayedCharts.size} • ${chartPlatform.label} • ${if (chartPlatform == ChartPlatform.SPOTIFY && chartRegion == ChartRegion.RU) "РФ (СНГ)" else chartRegion.label}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyGreen
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VibeCircleGlassButton(onClick = onOpenUploadCommunityTrack, tint = SpotifyGreen.copy(alpha = 0.20f)) {
                                Icon(Icons.Default.CloudUpload, contentDescription = "Выложить трек", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                            }
                            if (chartPlatform == ChartPlatform.COMMUNITY) {
                                VibeCircleGlassButton(onClick = onSyncCloudCommunityTracks) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Синхронизировать чарт", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                }
                            } else {
                                VibeCircleGlassButton(onClick = { if (!isLoadingCharts) onRefreshCharts() }) {
                                    if (isLoadingCharts) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = "Обновить чарты", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Platform + Community 1-tap pill + Region pills
                    var showPlatformMenu by remember { mutableStateOf(false) }
                    var showRegionMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box {
                            FilterChip(
                                selected = chartPlatform != ChartPlatform.COMMUNITY,
                                onClick = { showPlatformMenu = true },
                                label = { Text("${chartPlatform.label} ▾") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpotifyElevated,
                                    selectedLabelColor = SpotifyTextPrimary
                                )
                            )
                            DropdownMenu(
                                expanded = showPlatformMenu,
                                onDismissRequest = { showPlatformMenu = false },
                                containerColor = Color(0xFF22232B)
                            ) {
                                ChartPlatform.entries.forEach { plat ->
                                    DropdownMenuItem(
                                        text = { Text(plat.label, color = if (plat == chartPlatform) SpotifyGreen else SpotifyTextPrimary) },
                                        onClick = {
                                            showPlatformMenu = false
                                            onSelectChartPlatform(plat)
                                        }
                                    )
                                }
                            }
                        }

                        FilterChip(
                            selected = chartPlatform == ChartPlatform.COMMUNITY,
                            onClick = {
                                onSelectChartPlatform(
                                    if (chartPlatform == ChartPlatform.COMMUNITY) ChartPlatform.ALL else ChartPlatform.COMMUNITY
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text("Выложенные здесь", fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black,
                                selectedLeadingIconColor = Color.Black
                            )
                        )

                        if (chartPlatform != ChartPlatform.COMMUNITY) {
                            Box {
                                FilterChip(
                                    selected = true,
                                    onClick = { showRegionMenu = true },
                                    label = { Text("${chartRegion.label} ▾") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SpotifyElevated,
                                        selectedLabelColor = SpotifyTextPrimary
                                    )
                                )
                                DropdownMenu(
                                    expanded = showRegionMenu,
                                    onDismissRequest = { showRegionMenu = false },
                                    containerColor = Color(0xFF22232B)
                                ) {
                                    ChartRegion.entries.forEach { reg ->
                                        DropdownMenuItem(
                                            text = { Text(reg.label, color = if (reg == chartRegion) SpotifyGreen else SpotifyTextPrimary) },
                                            onClick = {
                                                showRegionMenu = false
                                                onSelectChartRegion(reg)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (chartPlatform != ChartPlatform.COMMUNITY) {
                    // Quick period preset pills + expandable range slider
                    Spacer(Modifier.height(4.dp))
                    VibePillSelector(
                        items = ChartPeriodPreset.entries,
                        selected = activeChartPreset,
                        label = { it.label },
                        onSelect = { preset ->
                            if (preset == ChartPeriodPreset.CUSTOM) {
                                showCustomChartSlider = !showCustomChartSlider
                            } else {
                                showCustomChartSlider = false
                                sliderRange = preset.from.toFloat()..preset.to.toFloat()
                                onSelectChartRange(preset.from, preset.to)
                            }
                        }
                    )

                    AnimatedVisibility(visible = showCustomChartSlider) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Период (от — до):", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${formatDaysLabel(sliderRange.start.toInt())} — ${formatDaysLabel(sliderRange.endInclusive.toInt())}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SpotifyGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            RangeSlider(
                                value = sliderRange,
                                onValueChange = { sliderRange = it },
                                onValueChangeFinished = {
                                    onSelectChartRange(
                                        sliderRange.start.toInt().coerceIn(0, 3650),
                                        sliderRange.endInclusive.toInt().coerceIn(0, 3650)
                                    )
                                },
                                valueRange = 0f..3650f,
                                colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
                            )
                        }
                    }

                    // Quick sort + anti-Christmas + category filter pills
                    var showSortMenu by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            FilterChip(
                                selected = chartSortMode != ChartSortMode.POPULAR,
                                onClick = { showSortMenu = true },
                                leadingIcon = {
                                    Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("${chartSortMode.label} ▾", fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpotifyGreen.copy(alpha = 0.2f),
                                    selectedLabelColor = SpotifyGreen,
                                    selectedLeadingIconColor = SpotifyGreen
                                )
                            )
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = Color(0xFF22232B)
                            ) {
                                ChartSortMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(mode.label, color = if (mode == chartSortMode) SpotifyGreen else SpotifyTextPrimary) },
                                        onClick = {
                                            showSortMenu = false
                                            chartSortMode = mode
                                        }
                                    )
                                }
                            }
                        }

                        FilterChip(
                            selected = hideHolidayAndRetro,
                            onClick = { hideHolidayAndRetro = !hideHolidayAndRetro },
                            label = { Text("Без праздничных", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen.copy(alpha = 0.2f),
                                selectedLabelColor = SpotifyGreen
                            )
                        )

                        FilterChip(
                            selected = prefs.hideAiTracks,
                            onClick = { onToggleHideAiTracks(!prefs.hideAiTracks) },
                            label = { Text("Без ИИ", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen.copy(alpha = 0.22f),
                                selectedLabelColor = SpotifyGreen
                            )
                        )

                        ChartCategoryFilter.entries.forEach { cat ->
                            FilterChip(
                                selected = chartCategory == cat,
                                onClick = { chartCategory = cat },
                                label = { Text(cat.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpotifyGreen.copy(alpha = 0.22f),
                                    selectedLabelColor = SpotifyGreen
                                )
                            )
                        }
                    }

                    if (chartsError != null && charts.isEmpty() && !isLoadingCharts) {
                        Text(
                            text = chartsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFB4B4),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    if (isLoadingCharts && charts.isEmpty()) {
                        TrackListSkeleton(count = 6)
                    }
                    } else {
                        Button(
                            onClick = onOpenUploadCommunityTrack,
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("+ Выложить свой трек для продвижения", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (chartPlatform == ChartPlatform.COMMUNITY) {
                    if (communityTracks.isEmpty()) {
                        item(key = "comm_empty") {
                            VibeGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                cornerRadius = 18.dp,
                                onClick = onOpenUploadCommunityTrack
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(34.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Здесь появятся выложенные треки", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Выложите свой бит, демку или релиз — они попадут в этот чарт с продвижением по лайкам и прослушиваниям",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SpotifyTextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(communityTracks, key = { _, c -> "comm_${c.id}" }) { index, cTrack ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 3.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .clickable { onPlayCommunityTrack(cTrack) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (index < 3) SpotifyGreen else SpotifyTextSecondary,
                                    modifier = Modifier.width(26.dp)
                                )
                                ArtworkImage(
                                    artworkUri = cTrack.artworkUri,
                                    contentDescription = cTrack.title,
                                    size = 48.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = cTrack.title,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (currentPlayingUri == cTrack.uri) SpotifyGreen else SpotifyTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (cTrack.isArtistVerified) {
                                            Icon(Icons.Default.Verified, contentDescription = "Подтверждён", tint = SpotifyGreen, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    val pubTag = cTrack.uploaderPublicId.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                    val statusTag = if (cTrack.moderationStatus == "pending") " • На проверке" else ""
                                    Text(
                                        text = "${cTrack.artist} • ${cTrack.genre}$pubTag$statusTag",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "▶ ${cTrack.playsCount} просл. • ♥ ${cTrack.likesCount}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SpotifyGreen
                                    )
                                }
                                var reportDialogOpen by remember { mutableStateOf(false) }
                                IconButton(onClick = { onToggleCommunityLike(cTrack) }) {
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = "Поддержать",
                                        tint = if (cTrack.isLikedByMe) SpotifyGreen else SpotifyTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { reportDialogOpen = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Flag,
                                        contentDescription = "Пожаловаться",
                                        tint = SpotifyTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onDeleteCommunityTrack(cTrack) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = "Удалить",
                                        tint = Color(0xFFFF7070),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (reportDialogOpen) {
                                    AlertDialog(
                                        onDismissRequest = { reportDialogOpen = false },
                                        containerColor = Color(0xFF22232D),
                                        title = { Text("Пожаловаться на трек", color = SpotifyTextPrimary) },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                listOf(
                                                    "Чужое имя артиста / фейк",
                                                    "Перезалив чужого релиза",
                                                    "Спам или дубликат"
                                                ).forEach { reason ->
                                                    OutlinedButton(
                                                        onClick = {
                                                            onReportCommunityTrack(cTrack, reason)
                                                            reportDialogOpen = false
                                                        },
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(reason, color = SpotifyTextPrimary)
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {},
                                        dismissButton = {
                                            TextButton(onClick = { reportDialogOpen = false }) {
                                                Text("Отмена", color = SpotifyTextSecondary)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                val visibleCharts = displayedCharts.take(visibleChartCount)
                itemsIndexed(visibleCharts, key = { index, _ -> "chart_item_$index" }) { index, chart ->
                    if (index >= visibleCharts.lastIndex - 3 && visibleChartCount < displayedCharts.size) {
                        LaunchedEffect(visibleChartCount, displayedCharts.size) {
                            visibleChartCount = (visibleChartCount + 20).coerceAtMost(displayedCharts.size)
                        }
                    }
                    val chartKey = "${chart.artist.lowercase().trim()}|${chart.title.lowercase().trim()}"
                    val isDownloading = downloadingChartKeys.contains(chartKey)
                    val downloadedMatch = remember(allTracks, chart.title, chart.artist) {
                        val primaryArtist = chart.artist.substringBefore(",").trim()
                        allTracks.firstOrNull {
                            (it.title.equals(chart.title, ignoreCase = true) ||
                                it.title.contains(chart.title, ignoreCase = true)) &&
                                (it.artist.equals(chart.artist, ignoreCase = true) ||
                                    it.artist.contains(primaryArtist, ignoreCase = true) ||
                                    it.title.contains(primaryArtist, ignoreCase = true))
                        }
                    }
                    var chartMenuExpanded by remember { mutableStateOf(false) }

                    val rankBadgeColor = when (chart.consensusRank) {
                        1 -> Color(0xFFFFD700)
                        2 -> Color(0xFFC0C0C0)
                        3 -> Color(0xFFCD7F32)
                        else -> Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.03f))
                            .clickable {
                                if (downloadedMatch != null) onPlayTracks(listOf(downloadedMatch), 0)
                                else onPlayChartTrack(chart)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (chart.consensusRank <= 3) rankBadgeColor.copy(alpha = 0.18f)
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${chart.consensusRank}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (chart.consensusRank <= 3) rankBadgeColor else SpotifyTextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        ArtworkImage(
                            artworkUri = chart.artworkUrl,
                            contentDescription = chart.title,
                            size = 48.dp,
                            cornerRadius = 10.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = chart.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (downloadedMatch?.uri == currentPlayingUri && currentPlayingUri != null) SpotifyGreen else SpotifyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (chart.isAiGenerated) {
                                    AiTrackBadge(compact = true)
                                }
                            }
                            val metaLine = buildString {
                                append(chart.artist)
                                val streamsText = formatStreamsCompact(chart.playCount)
                                if (streamsText != null) {
                                    append(" • ")
                                    append(streamsText)
                                } else {
                                    append(" • ср. #${String.format("%.1f", chart.averageRank)}")
                                }
                                if (chart.releaseYear > 0) {
                                    append(" • ${chart.releaseYear}")
                                }
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(chart.sourcesSummary)
                                    if (chart.genre.isNotBlank()) {
                                        append(" • ")
                                        append(chart.genre)
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (downloadedMatch != null) {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = "Скачано",
                                tint = SpotifyGreen,
                                modifier = Modifier.padding(horizontal = 8.dp).size(20.dp)
                            )
                        } else if (isDownloading) {
                            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                            }
                        } else {
                            IconButton(onClick = { onDownloadChartTrack(chart) }) {
                                Icon(Icons.Default.Download, contentDescription = "Скачать", tint = SpotifyTextPrimary)
                            }
                        }
                        Box {
                            IconButton(onClick = { chartMenuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Меню", tint = SpotifyTextSecondary)
                            }
                            DropdownMenu(
                                expanded = chartMenuExpanded,
                                onDismissRequest = { chartMenuExpanded = false },
                                containerColor = Color(0xFF22232B)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Воспроизвести", color = SpotifyTextPrimary) },
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = SpotifyTextPrimary) },
                                    onClick = {
                                        chartMenuExpanded = false
                                        if (downloadedMatch != null) onPlayTracks(listOf(downloadedMatch), 0)
                                        else onPlayChartTrack(chart)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Не рекомендовать исполнителя", color = Color(0xFFFFB74D)) },
                                    leadingIcon = { Icon(Icons.Default.Block, null, tint = Color(0xFFFFB74D)) },
                                    onClick = {
                                        chartMenuExpanded = false
                                        onBlockArtist(chart.artist.substringBefore(",").trim())
                                    }
                                )
                                if (downloadedMatch == null) {
                                    DropdownMenuItem(
                                        text = { Text("Скачать для офлайна", color = SpotifyGreen) },
                                        leadingIcon = { Icon(Icons.Default.Download, null, tint = SpotifyGreen) },
                                        onClick = {
                                            chartMenuExpanded = false
                                            onDownloadChartTrack(chart)
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("Удалить с устройства", color = Color(0xFFFF7070)) },
                                        leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = Color(0xFFFF7070)) },
                                        onClick = {
                                            chartMenuExpanded = false
                                            onDeleteLocalTrack(downloadedMatch)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                        }
                    }
                }
            }
        }

        val selectedMix = inspectedMix
        if (selectedMix != null) {
            DailyMixDetailSheet(
                mix = selectedMix,
                currentPlayingUri = currentPlayingUri,
                isPlaybackPlaying = isPlaybackPlaying,
                onDismiss = { inspectedMix = null },
                onPlayMix = { tracks, startIndex ->
                    inspectedMix = null
                    onPlayTracks(tracks, startIndex)
                }
            )
        }
    }
}

@Composable
private fun LushQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(66.dp)
            .vibePressScale()
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickPillChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = SpotifyTextPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SoundCloudFeedCard(
    track: TrackEntity,
    seed: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val scOrange = Color(0xFFFF5500)
    val bars = remember(track.id, seed) {
        List(44) { idx ->
            val raw = kotlin.math.sin((idx + seed * 3) * 0.48) * 0.35 +
                kotlin.math.cos((idx * 1.13 + seed) * 0.31) * 0.25 + 0.52
            raw.toFloat().coerceIn(0.18f, 0.98f)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .vibePressScale()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF181818))
            .border(1.dp, if (isCurrent) scOrange.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.07f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArtworkImage(
                artworkUri = track.artworkUri,
                contentDescription = track.title,
                size = 56.dp,
                cornerRadius = 6.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                    color = if (isCurrent) scOrange else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatDuration(track.durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.5f)
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(scOrange),
                contentAlignment = Alignment.Center
            ) {
                if (isCurrent && isPlaying) {
                    PlayingEqualizerIndicator(isPlaying = true, color = Color.White)
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            val count = bars.size
            val step = size.width / count
            val barW = (step * 0.62f).coerceAtLeast(2f)
            val playedRatio = if (isCurrent) 0.42f else 0.18f
            bars.forEachIndexed { idx, amp ->
                val h = (size.height * amp).coerceAtLeast(4f)
                val x = idx * step + (step - barW) / 2f
                val y = (size.height - h) / 2f
                val isPlayed = idx.toFloat() / count <= playedRatio
                drawRoundRect(
                    color = if (isPlayed) scOrange else Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
        }
    }
}

@Composable
private fun DailyMixCard(
    mix: DailyMix,
    cardsStyle: HomeCardsStyle = HomeCardsStyle.STANDARD,
    onOpenDetails: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val c1 = Color(mix.accentHex)
    val c2 = Color(mix.secondaryHex)
    when (cardsStyle) {
        HomeCardsStyle.APPLE_SHOWCASE -> {
            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .width(204.dp)
                    .height(256.dp)
                    .vibePressScale()
                    .clip(shape)
                    .background(Color(0xFF1C1C1E))
                    .clickable(onClick = onOpenDetails)
            ) {
                PlaylistCoverCollage(
                    artworkUris = mix.tracks.map { it.artworkUri },
                    size = 204.dp,
                    cornerRadius = 0.dp
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.52f to Color.Black.copy(alpha = 0.15f),
                                0.78f to c2.copy(alpha = 0.92f),
                                1f to Color(0xFF0E0E10).copy(alpha = 0.96f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "ПОДБОРКА",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable(onClick = onQuickPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        HomeCardsStyle.SPOTIFY_SQUARES -> {
            Column(
                modifier = Modifier
                    .width(148.dp)
                    .vibePressScale()
                    .clickable(onClick = onOpenDetails),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box {
                    PlaylistCoverCollage(
                        artworkUris = mix.tracks.map { it.artworkUri },
                        size = 148.dp,
                        cornerRadius = 4.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen)
                            .clickable(onClick = onQuickPlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.Black, modifier = Modifier.size(20.dp))
                    }
                }
                Column {
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = SpotifyTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HomeCardsStyle.SOUNDCLOUD_DENSE -> {
            val shape = RoundedCornerShape(8.dp)
            Column(
                modifier = Modifier
                    .width(144.dp)
                    .vibePressScale()
                    .clip(shape)
                    .background(Color(0xFF181818))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                    .clickable(onClick = onOpenDetails)
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    PlaylistCoverCollage(
                        artworkUris = mix.tracks.map { it.artworkUri },
                        size = 130.dp,
                        cornerRadius = 5.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF5500))
                            .clickable(onClick = onQuickPlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color.White),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                    color = SpotifyTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HomeCardsStyle.YANDEX_BENTO -> {
            val shape = RoundedCornerShape(22.dp)
            Box(
                modifier = Modifier
                    .width(168.dp)
                    .height(216.dp)
                    .vibePressScale()
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(c2.copy(alpha = 0.85f), Color(0xFF17171B))))
                    .clickable(onClick = onOpenDetails)
                    .padding(10.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box {
                        PlaylistCoverCollage(
                            artworkUris = mix.tracks.map { it.artworkUri },
                            size = 148.dp,
                            cornerRadius = 16.dp
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(c1)
                                .clickable(onClick = onQuickPlay),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.Black, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold, color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = SpotifyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HomeCardsStyle.STANDARD -> {
            val shape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .width(164.dp)
                    .height(212.dp)
                    .vibePressScale()
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(c2, Color(0xFF121318))))
                    .border(1.dp, c1.copy(alpha = 0.35f), shape)
                    .clickable(onClick = onOpenDetails)
                    .padding(10.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box {
                        PlaylistCoverCollage(
                            artworkUris = mix.tracks.map { it.artworkUri },
                            size = 144.dp,
                            cornerRadius = 12.dp
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c1)
                                .clickable(onClick = onQuickPlay),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = Color.Black, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = SpotifyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyMixDetailSheet(
    mix: DailyMix,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    onDismiss: () -> Unit,
    onPlayMix: (List<TrackEntity>, Int) -> Unit
) {
    val accent = Color(mix.accentHex)
    val totalMinutes = (mix.tracks.sumOf { it.durationMs } / 60_000L).coerceAtLeast(1)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14151C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlaylistCoverCollage(
                    artworkUris = mix.tracks.map { it.artworkUri },
                    size = 76.dp,
                    cornerRadius = 14.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpotifyTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${mix.tracks.size} треков • ~$totalMinutes мин",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onPlayMix(mix.tracks, 0) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Слушать", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { onPlayMix(mix.tracks.shuffled(), 0) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Перемешать", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(mix.tracks, key = { idx, tr -> "${tr.id}_$idx" }) { idx, track ->
                    val isPlaying = track.uri == currentPlayingUri && currentPlayingUri != null
                    val isAi = remember(track.title, track.artist, track.album) { AiTrackDetector.isAiTrack(track) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPlaying) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                            .clickable { onPlayMix(mix.tracks, idx) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isPlaying) accent else SpotifyTextSecondary,
                            modifier = Modifier.width(24.dp)
                        )
                        ArtworkImage(
                            artworkUri = track.artworkUri,
                            contentDescription = track.title,
                            size = 44.dp,
                            cornerRadius = 8.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isPlaying) accent else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isAi) {
                                    AiTrackBadge(compact = true)
                                }
                            }
                            Text(
                                text = "${track.artist} • ${formatDuration(track.durationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isPlaying) {
                            PlayingEqualizerIndicator(isPlaying = isPlaybackPlaying, color = accent)
                        }
                    }
                }
            }
        }
    }
}

private fun formatStreamsCompact(count: Long): String? {
    if (count <= 0L) return null
    return when {
        count >= 1_000_000L -> String.format("%.1fM просл.", count / 1_000_000.0)
        count >= 1_000L -> "${count / 1_000L}K просл."
        else -> "$count просл."
    }
}

@Composable
private fun SectionCarousel(
    title: String,
    subtitle: String? = null,
    tracks: List<TrackEntity>,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    cardsStyle: HomeCardsStyle = HomeCardsStyle.STANDARD,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit
) {
    val cardWidth = when (cardsStyle) {
        HomeCardsStyle.SPOTIFY_SQUARES -> 148.dp
        HomeCardsStyle.APPLE_SHOWCASE -> 170.dp
        HomeCardsStyle.SOUNDCLOUD_DENSE -> 136.dp
        HomeCardsStyle.YANDEX_BENTO -> 146.dp
        HomeCardsStyle.STANDARD -> 142.dp
    }
    val innerPad = when (cardsStyle) {
        HomeCardsStyle.SPOTIFY_SQUARES, HomeCardsStyle.APPLE_SHOWCASE -> 0.dp
        HomeCardsStyle.SOUNDCLOUD_DENSE -> 6.dp
        else -> 7.dp
    }
    val artCorner = when (cardsStyle) {
        HomeCardsStyle.SPOTIFY_SQUARES -> 4.dp
        HomeCardsStyle.SOUNDCLOUD_DENSE -> 5.dp
        HomeCardsStyle.YANDEX_BENTO -> 16.dp
        HomeCardsStyle.APPLE_SHOWCASE -> 12.dp
        HomeCardsStyle.STANDARD -> 10.dp
    }
    val cardCorner = when (cardsStyle) {
        HomeCardsStyle.SPOTIFY_SQUARES -> 6.dp
        HomeCardsStyle.SOUNDCLOUD_DENSE -> 8.dp
        HomeCardsStyle.YANDEX_BENTO -> 20.dp
        HomeCardsStyle.APPLE_SHOWCASE -> 12.dp
        HomeCardsStyle.STANDARD -> 14.dp
    }
    val artSize = cardWidth - innerPad * 2
    Column {
        VibeSectionHeader(title = title, subtitle = subtitle)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (cardsStyle == HomeCardsStyle.SOUNDCLOUD_DENSE) 10.dp else 12.dp)
        ) {
            itemsIndexed(tracks, key = { idx, tr -> "${title}_${idx}_${tr.id}" }) { index, track ->
                val isPlaying = track.uri == currentPlayingUri && currentPlayingUri != null
                val cardBg = when {
                    cardsStyle == HomeCardsStyle.SPOTIFY_SQUARES || cardsStyle == HomeCardsStyle.APPLE_SHOWCASE -> Color.Transparent
                    isPlaying -> SpotifyGreen.copy(alpha = 0.14f)
                    cardsStyle == HomeCardsStyle.SOUNDCLOUD_DENSE -> Color(0xFF181818)
                    else -> Color.White.copy(alpha = 0.03f)
                }
                val showBorder = cardsStyle != HomeCardsStyle.SPOTIFY_SQUARES && cardsStyle != HomeCardsStyle.APPLE_SHOWCASE
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .vibePressScale()
                        .clip(RoundedCornerShape(cardCorner))
                        .background(cardBg)
                        .then(
                            if (showBorder) {
                                Modifier.border(
                                    1.dp,
                                    if (isPlaying) SpotifyGreen.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.06f),
                                    RoundedCornerShape(cardCorner)
                                )
                            } else Modifier
                        )
                        .clickable { onPlayTracks(tracks, index) }
                        .padding(innerPad)
                ) {
                    Box {
                        ArtworkImage(
                            artworkUri = track.artworkUri,
                            contentDescription = track.title,
                            size = artSize,
                            cornerRadius = artCorner
                        )
                        if (isPlaying) {
                            Box(
                                modifier = Modifier
                                    .size(artSize)
                                    .clip(RoundedCornerShape(artCorner))
                                    .background(Color.Black.copy(alpha = 0.42f)),
                                contentAlignment = Alignment.Center
                            ) {
                                PlayingEqualizerIndicator(isPlaying = isPlaybackPlaying, color = SpotifyGreen)
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (isPlaying) SpotifyGreen else SpotifyTextPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatDaysLabel(days: Int): String {
    if (days <= 0) return "Сегодня"
    if (days < 30) return "$days дн."
    if (days < 365) {
        val months = days / 30
        return "$days дн. ($months мес.)"
    }
    val years = days / 365
    val unit = when {
        years % 10 == 1 && years % 100 != 11 -> "год"
        years % 10 in 2..4 && years % 100 !in 12..14 -> "года"
        else -> "лет"
    }
    return "$days дн. ($years $unit)"
}

private data class WaveSeedEntry(
    val track: TrackEntity,
    val score: Int,
    val reasons: List<String>
)

private data class WaveArtistWeight(
    val name: String,
    val weight: Int,
    val trackCount: Int,
    val sharePercent: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaveStatsSheet(
    allTracks: List<TrackEntity>,
    prefs: UserPreferencesState,
    currentPlayingUri: String?,
    onDismiss: () -> Unit,
    onStartWave: () -> Unit,
    onPlayTrack: (List<TrackEntity>, Int) -> Unit
) {
    val analytics = remember(allTracks, prefs.waveMood, prefs.waveCharacter, prefs.waveLanguage) {
        val eligible = allTracks.filterNot { it.dislikedInWave }
        val hasCyrillicRegex = Regex("[а-яА-ЯёЁ]")
        val langFiltered = when (prefs.waveLanguage) {
            WaveLanguage.ALL -> eligible
            WaveLanguage.RUSSIAN -> eligible.filter {
                hasCyrillicRegex.containsMatchIn(it.title) || hasCyrillicRegex.containsMatchIn(it.artist)
            }.ifEmpty { eligible }
            WaveLanguage.FOREIGN -> eligible.filterNot {
                hasCyrillicRegex.containsMatchIn(it.title) || hasCyrillicRegex.containsMatchIn(it.artist)
            }.ifEmpty { eligible }
        }

        val artistMap = mutableMapOf<String, Pair<Int, Int>>() // name -> (weight, trackCount)
        for (t in langFiltered) {
            val parts = TrackMetadataCleaner.splitArtists(t.artist, t.title).ifEmpty { listOf(t.artist) }
            val w = (if (t.isFavorite) 5 else 1) + t.playCount.coerceAtMost(10)
            parts.forEach { rawName ->
                val name = rawName.trim()
                if (name.isNotBlank() && !name.contains("неизвест", true) && !name.contains("unknown", true)) {
                    val prev = artistMap[name] ?: (0 to 0)
                    artistMap[name] = (prev.first + w) to (prev.second + 1)
                }
            }
        }
        val totalArtistWeight = artistMap.values.sumOf { it.first }.coerceAtLeast(1)
        val topArtists = artistMap.entries
            .sortedByDescending { it.value.first }
            .take(6)
            .map { (name, pair) ->
                WaveArtistWeight(
                    name = name,
                    weight = pair.first,
                    trackCount = pair.second,
                    sharePercent = ((pair.first * 100f) / totalArtistWeight).toInt().coerceAtLeast(1)
                )
            }

        val topArtistNames = topArtists.take(3).map { it.name.lowercase() }.toSet()
        val seeded = langFiltered.map { t ->
            val parts = TrackMetadataCleaner.splitArtists(t.artist, t.title).ifEmpty { listOf(t.artist) }
            val aScore = parts.maxOfOrNull { p -> artistMap[p.trim()]?.first ?: 0 } ?: 0
            val favScore = when (prefs.waveCharacter) {
                WaveCharacter.FAVORITE -> if (t.isFavorite) 60 else -10
                WaveCharacter.DISCOVERY -> if (t.playCount == 0) 45 else -t.playCount * 3
                WaveCharacter.POPULAR -> (t.playCount * 8).coerceAtMost(60)
                WaveCharacter.MIX -> (if (t.isFavorite) 25 else 0) + (t.playCount * 4).coerceAtMost(24)
            }
            val moodHit = prefs.waveMood != WaveMood.ANY && prefs.waveMood.keywords.any { kw ->
                t.moodTags.contains(kw, true) || t.title.contains(kw, true)
            }
            val moodScore = if (moodHit) 35 else 0
            val reasons = buildList {
                if (t.isFavorite) add("♥ Любимое")
                if (t.playCount > 0) add("${t.playCount} просл.")
                else if (prefs.waveCharacter == WaveCharacter.DISCOVERY) add("Открытие")
                if (parts.any { it.trim().lowercase() in topArtistNames }) add("Топ-артист")
                if (moodHit) add(prefs.waveMood.label)
            }
            WaveSeedEntry(t, (aScore + favScore + moodScore).coerceAtLeast(0), reasons.take(3))
        }.sortedByDescending { it.score }

        val ruCount = langFiltered.count { hasCyrillicRegex.containsMatchIn(it.title) || hasCyrillicRegex.containsMatchIn(it.artist) }
        val ruPct = if (langFiltered.isNotEmpty()) (ruCount * 100) / langFiltered.size else 0
        Triple(topArtists, seeded.take(12), Triple(langFiltered.size, langFiltered.count { it.isFavorite }, ruPct))
    }

    val topArtists = analytics.first
    val topTracks = analytics.second
    val (poolCount, favCount, ruPct) = analytics.third
    val hiddenCount = allTracks.count { it.dislikedInWave }
    val unplayedCount = allTracks.count { !it.dislikedInWave && it.playCount == 0 }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14151C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ДНК Моей волны",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    Text(
                        text = "${prefs.waveMood.label} • ${prefs.waveCharacter.label} • ${prefs.waveLanguage.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyGreen
                    )
                }
                Button(
                    onClick = onStartWave,
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Запустить", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(12.dp))

            // KPI Summary Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WaveKpiCard("В волне", "$poolCount", "треков", SpotifyGreen, Modifier.weight(1f))
                WaveKpiCard("Любимые", "$favCount", "опора", Color(0xFFEC4899), Modifier.weight(1f))
                WaveKpiCard("Открытия", "$unplayedCount", if (hiddenCount > 0) "скрыто $hiddenCount" else "новых", Color(0xFF38BDF8), Modifier.weight(1f))
            }

            Spacer(Modifier.height(10.dp))

            // Language & Focus Split Bar
            VibeGlassCard(cornerRadius = 14.dp) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Баланс языка в выборке", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text(
                            text = "RU $ruPct% • EN/др. ${100 - ruPct}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = SpotifyGreen
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8).copy(alpha = 0.55f))
                    ) {
                        if (ruPct > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ruPct / 100f)
                                    .height(7.dp)
                                    .background(SpotifyGreen)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(410.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (topArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = "На кого опирается волна (влияние артистов)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        val maxW = topArtists.maxOf { it.weight }.coerceAtLeast(1)
                        VibeGlassCard(cornerRadius = 14.dp) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                topArtists.forEach { art ->
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = art.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${art.sharePercent}% • ${art.trackCount} тр.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SpotifyGreen
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.08f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth((art.weight.toFloat() / maxW.toFloat()).coerceIn(0.08f, 1f))
                                                    .height(6.dp)
                                                    .clip(CircleShape)
                                                    .background(Brush.horizontalGradient(listOf(SpotifyGreen, Color(0xFF0EA5E9))))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                item {
                    Text(
                        text = "Топ треков сортировки волны",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                        color = Color.White
                    )
                }

                val queue = topTracks.map { it.track }
                itemsIndexed(topTracks, key = { idx, item -> "${item.track.id}_$idx" }) { idx, entry ->
                    val tr = entry.track
                    val isPlaying = tr.uri == currentPlayingUri && currentPlayingUri != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPlaying) SpotifyGreen.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                            .clickable { onPlayTrack(queue, idx) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (idx < 3) SpotifyGreen else SpotifyTextSecondary,
                            modifier = Modifier.width(24.dp)
                        )
                        ArtworkImage(
                            artworkUri = tr.artworkUri,
                            contentDescription = tr.title,
                            size = 44.dp,
                            cornerRadius = 8.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isPlaying) SpotifyGreen else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tr.artist,
                                style = MaterialTheme.typography.labelMedium,
                                color = SpotifyTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.reasons.isNotEmpty()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = entry.reasons.joinToString(" • "),
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                                    color = SpotifyGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(SpotifyGreen.copy(alpha = 0.18f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "+${entry.score}",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = SpotifyGreen
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaveKpiCard(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    VibeGlassCard(modifier = modifier, cornerRadius = 14.dp) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), color = SpotifyTextSecondary)
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = accent)
            Text(sub, style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp), color = Color.White.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}
