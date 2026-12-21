package com.vibemusic.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.LayoutCardStyle
import com.vibemusic.app.data.prefs.LayoutDensity
import com.vibemusic.app.data.prefs.LayoutHeaderStyle
import com.vibemusic.app.data.prefs.isSectionVisible
import com.vibemusic.app.data.prefs.rememberScreenLayoutConfig
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.PlaylistCoverCollage
import com.vibemusic.app.ui.components.TrackRow
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeCircleGlassButton
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.components.VibePillSelector
import com.vibemusic.app.ui.components.vibePressScale
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import java.io.File

enum class LibraryFilter(val label: String) {
    ALL("Все"),
    DOWNLOADED("Скачанные"),
    LOCAL("С устройства"),
    FAVORITES("Любимые"),
    PLAYLISTS("Плейлисты"),
    ALBUMS("Альбомы"),
    SMART("Умные"),
    ARTISTS("Артисты"),
    FOLDERS("Папки")
}

enum class LibrarySort(val label: String) {
    RECENT("По дате"),
    TITLE("По названию (А–Я)"),
    ARTIST("По исполнителю"),
    MOST_PLAYED("По популярности")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    selectedFilter: LibraryFilter,
    onFilterChange: (LibraryFilter) -> Unit,
    importStatus: String?,
    allTracks: List<TrackEntity>,
    downloadedTracks: List<TrackEntity>,
    localTracks: List<TrackEntity>,
    favoriteTracks: List<TrackEntity>,
    playlists: List<PlaylistWithTracks>,
    currentPlayingUri: String?,
    isPlaybackPlaying: Boolean = true,
    isScanning: Boolean,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onSmartShuffle: (List<TrackEntity>) -> Unit = { onPlayTracks(it.shuffled(), 0) },
    onToggleFavorite: (TrackEntity) -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAddToQueue: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onEditMetadata: (TrackEntity) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onStartTrackRadio: (TrackEntity) -> Unit = {},
    onEditMoodTags: (TrackEntity) -> Unit = {},
    onTrimTrack: (TrackEntity) -> Unit = {},
    onShowTrackInfo: (TrackEntity) -> Unit = {},
    onBatchAddFavorite: (Set<Long>) -> Unit = {},
    onBatchAddToPlaylist: (Set<Long>) -> Unit = {},
    onBatchEditMoodTags: (Set<Long>) -> Unit = {},
    onBatchDelete: (Set<Long>) -> Unit = {},
    onDeleteTrack: (TrackEntity) -> Unit,
    onDeleteFromDevice: (TrackEntity) -> Unit,
    onMarkAllFavorites: () -> Unit,
    onDownloadAll: (List<TrackEntity>) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenImportPlaylist: () -> Unit,
    onOpenPlaylist: (PlaylistWithTracks) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onOpenTravelPack: () -> Unit = {},
    onOpenWifiTransfer: () -> Unit = {},
    onOpenDuplicateCleaner: () -> Unit = {},
    onScanDevice: () -> Unit,
    onBlockArtist: (String) -> Unit = {},
    canSyncLibrary: Boolean = false,
    isLibrarySyncing: Boolean = false,
    onSyncLibrary: () -> Unit = {}
) {
    val filter = selectedFilter
    val layoutConfig = rememberScreenLayoutConfig()
    val layoutCardCornerRadius = when (layoutConfig.cardStyle) {
        LayoutCardStyle.ORIGINAL -> 8.dp
        LayoutCardStyle.FLAT -> 4.dp
        LayoutCardStyle.ROUNDED -> 16.dp
        LayoutCardStyle.COMPACT -> 8.dp
        LayoutCardStyle.COVER_FIRST -> 18.dp
    }
    val filterSectionIds = mapOf(
        LibraryFilter.ALL to "all_tracks",
        LibraryFilter.DOWNLOADED to "downloads",
        LibraryFilter.LOCAL to "local_tracks",
        LibraryFilter.FAVORITES to "favorites",
        LibraryFilter.PLAYLISTS to "playlists",
        LibraryFilter.ALBUMS to "albums",
        LibraryFilter.SMART to "smart",
        LibraryFilter.ARTISTS to "artists",
        LibraryFilter.FOLDERS to "folders"
    )
    val orderedLibraryFilters = layoutConfig.sectionOrder[LayoutScreen.LIBRARY].orEmpty()
        .mapNotNull { id -> filterSectionIds.entries.firstOrNull { it.value == id }?.key }
        .filter { layoutConfig.isSectionVisible(filterSectionIds.getValue(it)) || it == filter }
        .distinct()
    var sortBy by remember { mutableStateOf(LibrarySort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showActionsSheet by remember { mutableStateOf(false) }
    var libraryQuery by remember { mutableStateOf("") }
    var selectedMoodTag by remember { mutableStateOf<String?>(null) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedSmartTitle by remember { mutableStateOf<String?>(null) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val isSelectionMode = selectedTrackIds.isNotEmpty()

    val availableMoodTags = remember(allTracks) {
        val base = listOf("#зал", "#машина", "#ночь", "#грусть", "#кач")
        val used = allTracks.flatMap { t ->
            t.moodTags.split(" ", ",").map { it.trim() }.filter { it.isNotBlank() }
        }.distinct()
        (used + base).distinct()
    }

    val smartPlaylists = remember(allTracks) {
        val now = System.currentTimeMillis()
        val monthAgo = now - 30L * 24 * 60 * 60 * 1000L
        listOf(
            "Топ за месяц" to allTracks.filter { it.lastPlayedAt >= monthAgo && it.playCount > 0 }.sortedByDescending { it.playCount },
            "Недавно добавленные" to allTracks.sortedByDescending { it.addedAt }.take(40),
            "Забытые хиты" to allTracks.filter { it.playCount >= 2 && it.lastPlayedAt in 1 until monthAgo }.sortedBy { it.lastPlayedAt },
            "Ни разу не слушал" to allTracks.filter { it.playCount == 0 }
        )
    }

    val artistGroups = remember(allTracks) {
        val map = linkedMapOf<String, MutableList<TrackEntity>>()
        allTracks.forEach { track ->
            val artists = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                .ifEmpty { listOf(track.artist.trim().ifBlank { "Неизвестный исполнитель" }) }
            artists.forEach { artist ->
                val existingKey = map.keys.firstOrNull { it.equals(artist, ignoreCase = true) } ?: artist
                map.getOrPut(existingKey) { mutableListOf() }.add(track)
            }
        }
        map.entries.sortedByDescending { it.value.size }
    }

    val albumGroups = remember(allTracks) {
        allTracks.groupBy { it.album.trim().ifBlank { "Синглы" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    val folderGroups = remember(allTracks) {
        allTracks.groupBy { t ->
            val p = t.filePath
            if (p.isNotBlank()) File(p).parentFile?.name ?: "Память" else "Устройство"
        }.entries.sortedByDescending { it.value.size }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = SpotifyGreen.copy(alpha = 0.5f))

        Column(modifier = Modifier.fillMaxSize()) {
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SpotifyElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTrackIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Отмена", tint = SpotifyTextPrimary)
                        }
                        Text("Выбрано: ${selectedTrackIds.size}", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                    }
                    Row {
                        IconButton(onClick = {
                            onBatchAddFavorite(selectedTrackIds)
                            selectedTrackIds = emptySet()
                        }) {
                            Icon(Icons.Default.Favorite, contentDescription = "В любимые", tint = SpotifyGreen)
                        }
                        IconButton(onClick = {
                            val copy = selectedTrackIds
                            selectedTrackIds = emptySet()
                            onBatchAddToPlaylist(copy)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "В плейлист", tint = SpotifyTextPrimary)
                        }
                        IconButton(onClick = {
                            val copy = selectedTrackIds
                            selectedTrackIds = emptySet()
                            onBatchEditMoodTags(copy)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Label, contentDescription = "Теги", tint = SpotifyTextPrimary)
                        }
                        IconButton(onClick = {
                            val copy = selectedTrackIds
                            selectedTrackIds = emptySet()
                            onBatchDelete(copy)
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color(0xFFFF7070))
                        }
                    }
                }
            } else if (layoutConfig.isSectionVisible("library_header")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (layoutConfig.density == LayoutDensity.COMPACT) 8.dp else 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Медиатека",
                            style = when (layoutConfig.headerStyle) {
                                LayoutHeaderStyle.LARGE -> MaterialTheme.typography.displaySmall
                                LayoutHeaderStyle.COMPACT -> MaterialTheme.typography.titleLarge
                                LayoutHeaderStyle.CENTERED -> MaterialTheme.typography.headlineSmall
                                LayoutHeaderStyle.MINIMAL -> MaterialTheme.typography.titleMedium
                            },
                            color = SpotifyTextPrimary
                        )
                        Text(
                            "${allTracks.size} треков • ${playlists.size} плейлистов",
                            style = MaterialTheme.typography.labelMedium,
                            color = SpotifyTextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canSyncLibrary) {
                            VibeCircleGlassButton(
                                onClick = { if (!isLibrarySyncing) onSyncLibrary() },
                                tint = SpotifyGreen.copy(alpha = 0.22f)
                            ) {
                                if (isLibrarySyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = SpotifyGreen,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.CloudDownload,
                                        contentDescription = "Синхронизировать медиатеку",
                                        tint = SpotifyGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Box {
                            VibeCircleGlassButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировка", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = Color(0xFF22232B)
                            ) {
                                LibrarySort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label, color = if (s == sortBy) SpotifyGreen else SpotifyTextPrimary) },
                                        onClick = {
                                            sortBy = s
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        VibeCircleGlassButton(onClick = { if (!isScanning) onScanDevice() }) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Сканировать", tint = SpotifyTextPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                        VibeCircleGlassButton(
                            onClick = { showActionsSheet = true },
                            tint = SpotifyGreen.copy(alpha = 0.22f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Действия", tint = SpotifyGreen, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }

            if (importStatus != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SpotifyElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(importStatus, style = MaterialTheme.typography.bodyMedium, color = SpotifyTextPrimary)
                }
            }

            if (layoutConfig.isSectionVisible("filters")) VibePillSelector(
                items = orderedLibraryFilters,
                selected = filter,
                label = { it.label },
                onSelect = { tab ->
                    selectedFolder = null
                    selectedSmartTitle = null
                    selectedAlbum = null
                    onFilterChange(tab)
                }
            )

            if (layoutConfig.isSectionVisible("filters")) Spacer(Modifier.height(if (layoutConfig.density == LayoutDensity.COMPACT) 4.dp else 10.dp))

            val isTrackListMode = filter in listOf(LibraryFilter.ALL, LibraryFilter.DOWNLOADED, LibraryFilter.LOCAL, LibraryFilter.FAVORITES) ||
                (filter == LibraryFilter.FOLDERS && selectedFolder != null) ||
                (filter == LibraryFilter.SMART && selectedSmartTitle != null) ||
                (filter == LibraryFilter.ALBUMS && selectedAlbum != null)

            if (isTrackListMode && allTracks.isNotEmpty()) {
                OutlinedTextField(
                    value = libraryQuery,
                    onValueChange = { libraryQuery = it },
                    placeholder = {
                        Text(
                            "Поиск по медиатеке...",
                            color = SpotifyTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = SpotifyGreen) },
                    trailingIcon = {
                        if (libraryQuery.isNotEmpty()) {
                            IconButton(onClick = { libraryQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить", tint = SpotifyTextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpotifyGreen.copy(alpha = 0.7f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.09f),
                        focusedContainerColor = Color(0xFF1A1B23),
                        unfocusedContainerColor = Color(0xFF16171E)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                )

                // Mood Tag Pills
                if (layoutConfig.isSectionVisible("filters")) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableMoodTags.forEach { tag ->
                        val active = selectedMoodTag == tag
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) SpotifyGreen else Color.White.copy(alpha = 0.07f))
                                .border(1.dp, if (active) SpotifyGreen else Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                .clickable { selectedMoodTag = if (active) null else tag }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) Color.Black else SpotifyTextPrimary
                            )
                        }
                    }
                }
            }

            when {
                filter == LibraryFilter.PLAYLISTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            VibeGlassCard(
                                onClick = onCreatePlaylist,
                                tint = SpotifyGreen.copy(alpha = 0.14f),
                                borderAlpha = 0.25f,
                                cornerRadius = layoutCardCornerRadius
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = SpotifyGreen)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Создать новый плейлист", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                                        Text("Или импортировать по ссылке через меню «+»", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        items(playlists, key = { it.playlist.id }) { pw ->
                            VibeGlassCard(
                                onClick = { onOpenPlaylist(pw) },
                                cornerRadius = layoutCardCornerRadius
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlaylistCoverCollage(
                                        artworkUris = pw.tracks.map { it.artworkUri },
                                        size = 58.dp,
                                        cornerRadius = 12.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pw.playlist.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("${pw.tracks.size} треков", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (pw.tracks.isNotEmpty()) {
                                        IconButton(onClick = { onPlayTracks(pw.tracks, 0) }) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = SpotifyGreen)
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pw.playlist) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = SpotifyTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                filter == LibraryFilter.ALBUMS && selectedAlbum == null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albumGroups.chunked(2)) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { (albumName, tracks) ->
                                    VibeGlassCard(
                                        modifier = Modifier.weight(1f),
                                        cornerRadius = layoutCardCornerRadius,
                                        onClick = { selectedAlbum = albumName }
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            PlaylistCoverCollage(
                                                artworkUris = tracks.map { it.artworkUri },
                                                size = 148.dp,
                                                cornerRadius = 12.dp,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = albumName,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val artistLabel = tracks.firstOrNull()?.artist.orEmpty()
                                            Text(
                                                text = "$artistLabel • ${tracks.size} тр.",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                filter == LibraryFilter.SMART && selectedSmartTitle == null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 165.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(smartPlaylists, key = { it.first }) { (name, list) ->
                            VibeGlassCard(
                                onClick = { selectedSmartTitle = name },
                                cornerRadius = layoutCardCornerRadius
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SpotifyGreen)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        Text("${list.size} треков", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextSecondary)
                                    }
                                    if (list.isNotEmpty()) {
                                        IconButton(onClick = { onSmartShuffle(list) }) {
                                            Icon(Icons.Default.Shuffle, contentDescription = "Играть", tint = SpotifyGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                filter == LibraryFilter.ARTISTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 165.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(artistGroups, key = { it.key }) { (artist, tracks) ->
                            val cover = tracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                            VibeGlassCard(
                                onClick = { onOpenArtist(artist) },
                                cornerRadius = layoutCardCornerRadius
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (cover != null) {
                                        ArtworkImage(artworkUri = cover, contentDescription = artist, size = 54.dp, cornerRadius = 27.dp)
                                    } else {
                                        Box(
                                            modifier = Modifier.size(54.dp).clip(CircleShape).background(SpotifyElevated),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = SpotifyTextSecondary)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(artist, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${tracks.size} треков", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                filter == LibraryFilter.FOLDERS && selectedFolder == null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 165.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(folderGroups, key = { it.key }) { (folder, tracks) ->
                            VibeGlassCard(
                                onClick = { selectedFolder = folder },
                                cornerRadius = layoutCardCornerRadius
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        Text("${tracks.size} треков", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val rawTracks = when {
                        filter == LibraryFilter.ALL -> allTracks
                        filter == LibraryFilter.DOWNLOADED -> downloadedTracks
                        filter == LibraryFilter.LOCAL -> localTracks
                        filter == LibraryFilter.FAVORITES -> favoriteTracks
                        filter == LibraryFilter.SMART && selectedSmartTitle != null ->
                            smartPlaylists.firstOrNull { it.first == selectedSmartTitle }?.second.orEmpty()
                        filter == LibraryFilter.ALBUMS && selectedAlbum != null ->
                            albumGroups.firstOrNull { it.key == selectedAlbum }?.value.orEmpty()
                        filter == LibraryFilter.FOLDERS && selectedFolder != null ->
                            folderGroups.firstOrNull { it.key == selectedFolder }?.value.orEmpty()
                        else -> emptyList()
                    }
                    val activeTracks = remember(rawTracks, sortBy, libraryQuery, selectedMoodTag) {
                        val byMood = if (selectedMoodTag == null) rawTracks else rawTracks.filter {
                            it.moodTags.contains(selectedMoodTag!!, ignoreCase = true)
                        }
                        val filtered = if (libraryQuery.isBlank()) {
                            byMood
                        } else {
                            val q = libraryQuery.trim().lowercase()
                            val qEn = TrackMetadataCleaner.transliterateRuToEn(q)
                            byMood.filter { t ->
                                t.title.lowercase().contains(q) ||
                                    t.artist.lowercase().contains(q) ||
                                    TrackMetadataCleaner.transliterateRuToEn(t.title).contains(qEn) ||
                                    TrackMetadataCleaner.transliterateRuToEn(t.artist).contains(qEn)
                            }
                        }
                        when (sortBy) {
                            LibrarySort.RECENT -> filtered
                            LibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                            LibrarySort.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
                            LibrarySort.MOST_PLAYED -> filtered.sortedByDescending { it.playCount }
                        }
                    }

                    if (selectedFolder != null || selectedSmartTitle != null || selectedAlbum != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                selectedFolder = null
                                selectedSmartTitle = null
                                selectedAlbum = null
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                            }
                            Text(
                                text = selectedSmartTitle ?: selectedAlbum ?: selectedFolder.orEmpty(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SpotifyGreen
                            )
                        }
                    }

                    if (activeTracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${activeTracks.size} треков • свайп для действий", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (filter == LibraryFilter.ALL) {
                                    IconButton(onClick = onMarkAllFavorites, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Favorite, contentDescription = "Все в любимые", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                    }
                                }
                                if (filter == LibraryFilter.FAVORITES) {
                                    IconButton(onClick = { onDownloadAll(activeTracks) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Download, contentDescription = "Скачать все любимые", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Button(
                                    onClick = { onSmartShuffle(activeTracks) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Микс", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (activeTracks.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("В этом разделе пока нет треков.", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 165.dp)
                        ) {
                            itemsIndexed(activeTracks, key = { _, t -> t.id }) { index, track ->
                                val isSelected = selectedTrackIds.contains(track.id)
                                TrackRow(
                                    track = track,
                                    isPlaying = track.uri == currentPlayingUri,
                                    isPlaybackActive = isPlaybackPlaying,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedTrackIds = if (isSelected) selectedTrackIds - track.id else selectedTrackIds + track.id
                                        } else {
                                            onPlayTracks(activeTracks, index)
                                        }
                                    },
                                    onLongClick = {
                                        if (track.id > 0L) {
                                            selectedTrackIds = selectedTrackIds + track.id
                                        }
                                    },
                                    isSelectionMode = isSelectionMode,
                                    isSelected = isSelected,
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onEditMetadata = { onEditMetadata(track) },
                                    onOpenArtist = {
                                        val combined = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                                            .joinToString(", ")
                                            .ifBlank { track.artist }
                                        onOpenArtist(combined)
                                    },
                                    onStartTrackRadio = { onStartTrackRadio(track) },
                                    onEditMoodTags = { onEditMoodTags(track) },
                                    onTrimTrack = { onTrimTrack(track) },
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
    }

    if (showActionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionsSheet = false },
            containerColor = Color(0xFF171821)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Инструменты медиатеки", style = MaterialTheme.typography.titleLarge, color = Color.White)
                LibraryActionSheetRow(
                    icon = Icons.Default.Add,
                    title = "Новый плейлист",
                    subtitle = "Создать свою подборку треков",
                    tint = SpotifyGreen,
                    onClick = { showActionsSheet = false; onCreatePlaylist() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.CloudDownload,
                    title = "Импорт плейлиста",
                    subtitle = "Из Spotify, Яндекс, YouTube или CSV",
                    tint = SpotifyGreen,
                    onClick = { showActionsSheet = false; onOpenImportPlaylist() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.CleaningServices,
                    title = "Поиск и очистка дубликатов",
                    subtitle = "Найти повторяющиеся треки на устройстве",
                    tint = Color(0xFFF59E0B),
                    onClick = { showActionsSheet = false; onOpenDuplicateCleaner() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.FlightTakeoff,
                    title = "Пакет в полёт",
                    subtitle = "Быстро подготовить офлайн-треки",
                    tint = Color(0xFF38BDF8),
                    onClick = { showActionsSheet = false; onOpenTravelPack() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.Laptop,
                    title = "Wi-Fi перенос с ПК",
                    subtitle = "Загрузить музыку через браузер без кабеля",
                    tint = Color(0xFFA855F7),
                    onClick = { showActionsSheet = false; onOpenWifiTransfer() }
                )
            }
        }
    }
}

@Composable
private fun LibraryActionSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit
) {
    VibeGlassCard(onClick = onClick, cornerRadius = layoutCardCornerRadius) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = SpotifyTextPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
            }
        }
    }
}
