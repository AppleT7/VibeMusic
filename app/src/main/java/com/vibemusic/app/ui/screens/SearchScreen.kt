package com.vibemusic.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.LayoutHeaderStyle
import com.vibemusic.app.data.prefs.LayoutCardStyle
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.orderedSections
import com.vibemusic.app.data.prefs.isSectionVisible
import com.vibemusic.app.data.prefs.rememberScreenLayoutConfig
import com.vibemusic.app.data.remote.DiscoveryCategory
import com.vibemusic.app.data.remote.OnlineTrackResult
import com.vibemusic.app.ui.components.AiTrackBadge
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.TrackListSkeleton
import com.vibemusic.app.ui.components.TrackRow
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeCircleGlassButton
import com.vibemusic.app.ui.components.VibePillSelector
import com.vibemusic.app.ui.components.vibePressScale
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

private data class DiscoveryTile(
    val category: DiscoveryCategory,
    val icon: ImageVector,
    val c1: Color,
    val c2: Color
)

private val DISCOVERY_TILES = listOf(
    DiscoveryTile(DiscoveryCategory.RUSSIAN_RAP, Icons.Default.Whatshot, Color(0xFFDC2626), Color(0xFF450A0A)),
    DiscoveryTile(DiscoveryCategory.PHONK, Icons.Default.Bolt, Color(0xFF9333EA), Color(0xFF3B0764)),
    DiscoveryTile(DiscoveryCategory.POP_HITS, Icons.Default.AutoAwesome, Color(0xFFEC4899), Color(0xFF500724)),
    DiscoveryTile(DiscoveryCategory.CHILL_LOFI, Icons.Default.Headphones, Color(0xFF06B6D4), Color(0xFF083344)),
    DiscoveryTile(DiscoveryCategory.WORKOUT, Icons.Default.FitnessCenter, Color(0xFFF59E0B), Color(0xFF451A03)),
    DiscoveryTile(DiscoveryCategory.NIGHT_DRIVE, Icons.Default.NightsStay, Color(0xFF4F46E5), Color(0xFF1E1B4B)),
    DiscoveryTile(DiscoveryCategory.ELECTRONIC, Icons.Default.GraphicEq, Color(0xFF10B981), Color(0xFF064E3B)),
    DiscoveryTile(DiscoveryCategory.ROCK, Icons.Default.Album, Color(0xFFEA580C), Color(0xFF431407)),
    DiscoveryTile(DiscoveryCategory.SAD_VIBE, Icons.Default.MusicNote, Color(0xFF475569), Color(0xFF0F172A)),
    DiscoveryTile(DiscoveryCategory.HITS_2000S, Icons.Default.History, Color(0xFF0284C7), Color(0xFF0C4A6E))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    isOnline: Boolean,
    onlineQuery: String,
    onlineResults: List<OnlineTrackResult>,
    isSearchingOnline: Boolean,
    onlineError: String?,
    downloadedRemoteIds: Set<String>,
    downloadProgress: Map<String, Float>,
    allLocalTracks: List<TrackEntity>,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    searchHistory: List<String> = emptyList(),
    onOnlineQueryChange: (String) -> Unit,
    onSearchOnline: () -> Unit,
    onCommitSearchHistory: (String) -> Unit = {},
    onVoiceOrLyricsRecognize: (String) -> Unit = {},
    onClearSearchHistory: () -> Unit = {},
    onPlayOnlineTrack: (OnlineTrackResult) -> Unit,
    onDownloadOnlineTrack: (OnlineTrackResult) -> Unit,
    onPlayLocalTracks: (List<TrackEntity>, Int) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onDeleteTrack: (TrackEntity) -> Unit,
    onDeleteFromDevice: (TrackEntity) -> Unit,
    onShowTrackInfo: (TrackEntity) -> Unit = {},
    selectedDiscoveryCategory: DiscoveryCategory? = null,
    discoveryTracks: List<OnlineTrackResult> = emptyList(),
    isLoadingDiscovery: Boolean = false,
    onOpenDiscoveryCategory: (DiscoveryCategory, Boolean) -> Unit = { _, _ -> },
    onCloseDiscoveryCategory: () -> Unit = {},
    onPlayDiscoveryAll: (List<OnlineTrackResult>, Boolean) -> Unit = { _, _ -> },
    hideAiTracks: Boolean = false,
    blockedArtists: Set<String> = emptySet(),
    onBlockArtist: (String) -> Unit = {}
) {
    var searchOnlineMode by remember { mutableStateOf(true) }
    var localQuery by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val layoutConfig = rememberScreenLayoutConfig()

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                onVoiceOrLyricsRecognize(spoken)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = SpotifyGreen.copy(alpha = 0.65f))

        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "Поиск",
                style = when (layoutConfig.headerStyle) {
                    LayoutHeaderStyle.LARGE -> MaterialTheme.typography.displaySmall
                    LayoutHeaderStyle.COMPACT -> MaterialTheme.typography.titleLarge
                    LayoutHeaderStyle.CENTERED -> MaterialTheme.typography.headlineSmall
                    LayoutHeaderStyle.MINIMAL -> MaterialTheme.typography.titleMedium
                },
                color = SpotifyTextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = if (layoutConfig.density == com.vibemusic.app.data.prefs.LayoutDensity.COMPACT) 8.dp else 14.dp)
            )

            VibePillSelector(
                items = listOf(true, false),
                selected = searchOnlineMode,
                label = { if (it) "Онлайн (найти и скачать)" else "В медиатеке (${allLocalTracks.size})" },
                onSelect = { searchOnlineMode = it }
            )

            Spacer(Modifier.height(12.dp))

            val activeQuery = if (searchOnlineMode) onlineQuery else localQuery
            if (layoutConfig.isSectionVisible("search_field")) OutlinedTextField(
                value = activeQuery,
                onValueChange = {
                    if (searchOnlineMode) onOnlineQueryChange(it) else localQuery = it
                },
                placeholder = {
                    Text(
                        text = if (searchOnlineMode) "Трек, автор или строчка..." else "Поиск в медиатеке...",
                        color = SpotifyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = SpotifyGreen)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (activeQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                if (searchOnlineMode) onOnlineQueryChange("") else localQuery = ""
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить", tint = SpotifyTextSecondary)
                            }
                        }
                        if (searchOnlineMode) {
                            IconButton(onClick = {
                                runCatching {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите трек, автора или строчку песни")
                                    }
                                    voiceLauncher.launch(intent)
                                }
                            }) {
                                Icon(Icons.Default.Mic, contentDescription = "Голос / распознать текст", tint = SpotifyTextPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen)
                                    .clickable {
                                        keyboard?.hide()
                                        onSearchOnline()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Найти", tint = Color.Black, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF1A1B23),
                    unfocusedContainerColor = Color(0xFF171820),
                    focusedBorderColor = SpotifyGreen.copy(alpha = 0.7f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                    focusedTextColor = SpotifyTextPrimary,
                    unfocusedTextColor = SpotifyTextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        if (searchOnlineMode) onSearchOnline()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(10.dp))

            if (searchOnlineMode) {
                if (!isOnline) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2B2020))
                            .border(1.dp, Color(0xFFFF7070).copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Нет подключения к интернету. Переключитесь на «В медиатеке» для поиска офлайн.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFB4B4)
                        )
                    }
                }

                if (isSearchingOnline) {
                    TrackListSkeleton(count = 7)
                } else if (selectedDiscoveryCategory != null && onlineQuery.isBlank()) {
                    val activeTile = DISCOVERY_TILES.firstOrNull { it.category == selectedDiscoveryCategory }
                    val c1 = activeTile?.c1 ?: SpotifyGreen
                    val c2 = activeTile?.c2 ?: Color(0xFF14151D)
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Brush.linearGradient(listOf(c1.copy(alpha = 0.85f), c2)))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VibeCircleGlassButton(onClick = onCloseDiscoveryCategory, size = 36.dp) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                VibeCircleGlassButton(
                                    onClick = { onOpenDiscoveryCategory(selectedDiscoveryCategory, true) },
                                    size = 36.dp
                                ) {
                                    if (isLoadingDiscovery) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = selectedDiscoveryCategory.title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White
                            )
                            Text(
                                text = selectedDiscoveryCategory.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.84f)
                            )
                            if (discoveryTracks.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onPlayDiscoveryAll(discoveryTracks, false) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Слушать", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onPlayDiscoveryAll(discoveryTracks, true) },
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Shuffle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Микс", color = Color.White)
                                    }
                                }
                            }
                        }

                        if (isLoadingDiscovery) {
                            TrackListSkeleton(count = 6)
                        } else if (discoveryTracks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Не удалось загрузить подборку. Проверьте интернет.", style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 6.dp, bottom = 165.dp)
                            ) {
                                val visibleDisc = discoveryTracks.filterNot { item ->
                                    (hideAiTracks && AiTrackDetector.isAiTrack(item.title, item.artist, item.album)) ||
                                        AppPreferences.isArtistBlocked(item.artist, blockedArtists)
                                }
                                items(visibleDisc, key = { it.videoId }) { item ->
                                    val isDownloaded = downloadedRemoteIds.contains(item.videoId)
                                    val progress = downloadProgress[item.videoId]
                                    OnlineTrackRow(
                                        item = item,
                                        isDownloaded = isDownloaded,
                                        downloadProgress = progress,
                                        onPlay = { onPlayOnlineTrack(item) },
                                        onDownload = { onDownloadOnlineTrack(item) }
                                    )
                                }
                            }
                        }
                    }
                } else if (onlineError != null && onlineResults.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(onlineError, style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (onlineResults.isEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        layoutConfig.orderedSections(LayoutScreen.SEARCH).forEach { sectionId ->
                            when (sectionId) {
                                "history" -> if (searchHistory.isNotEmpty()) item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.History, contentDescription = null, tint = SpotifyTextSecondary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("История поиска", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(onClick = onClearSearchHistory) {
                                            Text("Очистить", color = SpotifyTextSecondary)
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        searchHistory.forEach { q ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(Color.White.copy(alpha = 0.07f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                                                    .clickable {
                                                        onOnlineQueryChange(q)
                                                        onSearchOnline()
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text(q, style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
                                            }
                                        }
                                    }
                                }
                                "trending" -> item {
                                    Text(
                                        text = "Обзор по жанрам и настроению",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = SpotifyTextPrimary
                                    )
                                }
                                "categories" -> items(DISCOVERY_TILES.chunked(2)) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { tile ->
                                            val shape = RoundedCornerShape(when (layoutConfig.cardStyle) {
                                        LayoutCardStyle.ORIGINAL -> 8.dp
                                        LayoutCardStyle.FLAT -> 4.dp
                                        LayoutCardStyle.ROUNDED -> 16.dp
                                        LayoutCardStyle.COMPACT -> 8.dp
                                        LayoutCardStyle.COVER_FIRST -> 18.dp
                                    })
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(78.dp)
                                                    .vibePressScale()
                                                    .clip(shape)
                                                    .background(Brush.linearGradient(listOf(tile.c1, tile.c2)))
                                                    .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                                                    .clickable {
                                                        keyboard?.hide()
                                                        onOpenDiscoveryCategory(tile.category, false)
                                                    }
                                                    .padding(12.dp)
                                            ) {
                                                Text(
                                                    text = tile.category.title,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    modifier = Modifier.align(Alignment.TopStart)
                                                )
                                                Icon(
                                                    imageVector = tile.icon,
                                                    contentDescription = null,
                                                    tint = Color.White.copy(alpha = 0.34f),
                                                    modifier = Modifier.size(34.dp).align(Alignment.BottomEnd)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 165.dp)
                    ) {
                        val visibleOnline = if (hideAiTracks) {
                            onlineResults.filterNot { AiTrackDetector.isAiTrack(it.title, it.artist, it.album) }
                        } else onlineResults
                        if (layoutConfig.isSectionVisible("results")) items(visibleOnline, key = { it.videoId }) { item ->
                            val isDownloaded = downloadedRemoteIds.contains(item.videoId)
                            val progress = downloadProgress[item.videoId]

                            OnlineTrackRow(
                                item = item,
                                isDownloaded = isDownloaded,
                                downloadProgress = progress,
                                onPlay = {
                                    onCommitSearchHistory(onlineQuery)
                                    onPlayOnlineTrack(item)
                                },
                                onDownload = {
                                    onCommitSearchHistory(onlineQuery)
                                    onDownloadOnlineTrack(item)
                                }
                            )
                        }
                    }
                }
            } else {
                val filtered = remember(localQuery, allLocalTracks) {
                    val q = localQuery.trim()
                    if (q.isEmpty()) allLocalTracks
                    else allLocalTracks.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.artist.contains(q, ignoreCase = true) ||
                            it.album.contains(q, ignoreCase = true)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 165.dp)
                ) {
                    if (layoutConfig.isSectionVisible("results")) itemsIndexed(filtered, key = { _, t -> t.id }) { index, track ->
                        TrackRow(
                            track = track,
                            isPlaying = track.uri == currentPlayingUri && isPlaybackPlaying,
                            onClick = { onPlayLocalTracks(filtered, index) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onEditMetadata = { onEditMetadata(track) },
                            onShowTrackInfo = { onShowTrackInfo(track) },
                            onBlockArtist = { onBlockArtist(track.artist) },
                            onDelete = { onDeleteTrack(track) },
                            onDeleteFromDevice = { onDeleteFromDevice(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineTrackRow(
    item: OnlineTrackResult,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val sourceBadge = when {
        item.videoId.startsWith("sc_") || item.watchUrl.contains("soundcloud") -> "SC"
        item.videoId.startsWith("itunes_") -> "ТОП"
        else -> "YT"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            artworkUri = item.thumbnailUrl,
            contentDescription = item.title,
            size = 52.dp,
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val isAi = remember(item.title, item.artist, item.album) {
                AiTrackDetector.isAiTrack(item.title, item.artist, item.album)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SpotifyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isAi) {
                    AiTrackBadge(compact = true)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (sourceBadge == "SC") Color(0xFFFF5500).copy(alpha = 0.22f)
                            else SpotifyGreen.copy(alpha = 0.18f)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = sourceBadge,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = if (sourceBadge == "SC") Color(0xFFFF8844) else SpotifyGreen
                    )
                }
                Text(
                    text = buildString {
                        append(item.artist)
                        if (item.durationText.isNotBlank()) {
                            append(" • ")
                            append(item.durationText)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        when {
            isDownloaded -> {
                IconButton(onClick = onPlay) {
                    Icon(Icons.Default.DownloadDone, contentDescription = "Уже скачано", tint = SpotifyGreen)
                }
            }
            downloadProgress != null -> {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { downloadProgress.coerceIn(0.05f, 1f) },
                        color = SpotifyGreen,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            else -> {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Default.Download, contentDescription = "Скачать", tint = SpotifyTextPrimary)
                }
            }
        }
    }
}
