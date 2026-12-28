package com.vibemusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material.icons.filled.SelectAll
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
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.remote.TrackSearchMatchValidator
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.PlaylistCoverCollage
import com.vibemusic.app.ui.components.TrackRow
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.vibePressScale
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
    onDownloadTrack: (TrackEntity) -> Unit = {},
    onMarkAllFavorites: () -> Unit,
    onDownloadAll: (List<TrackEntity>) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenImportPlaylist: () -> Unit,
    onOpenPlaylist: (PlaylistWithTracks) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onOpenTravelPack: () -> Unit = {},
    onOpenWifiTransfer: () -> Unit = {},
    onOpenDuplicateCleaner: () -> Unit = {},
    onVerifyFiles: () -> Unit = {},
    onScanDevice: () -> Unit,
    onBlockArtist: (String) -> Unit = {},
    canSyncLibrary: Boolean = false,
    isLibrarySyncing: Boolean = false,
    librarySyncStatus: String? = null,
    onSyncLibrary: () -> Unit = {},
    stylePreset: AppStylePreset = AppStylePreset.VIBEMUSIC,
    downloadProgress: Map<String, Float> = emptyMap()
) {
    val screenStyle = remember(stylePreset) { SearchLibraryStyleMapper.from(stylePreset) }
    val accent = Color(screenStyle.accentHex)
    val accentText = Color(screenStyle.accentTextHex)
    val primaryText = Color(screenStyle.textHex)
    val secondaryText = Color(screenStyle.secondaryTextHex)
    val surface = Color(screenStyle.surfaceHex)
    val elevatedSurface = Color(screenStyle.elevatedHex)
    val screenBackground = Color(screenStyle.backgroundHex)
    val filter = selectedFilter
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

    val isTrackListView = filter != LibraryFilter.PLAYLISTS &&
        filter != LibraryFilter.ARTISTS &&
        !(filter == LibraryFilter.ALBUMS && selectedAlbum == null) &&
        !(filter == LibraryFilter.SMART && selectedSmartTitle == null) &&
        !(filter == LibraryFilter.FOLDERS && selectedFolder == null)

    val rawTracks = remember(filter, allTracks, downloadedTracks, localTracks, favoriteTracks, selectedSmartTitle, selectedAlbum, selectedFolder, smartPlaylists, albumGroups, folderGroups) {
        when {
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
    val visibleSelectableIds = remember(activeTracks, isTrackListView) {
        if (!isTrackListView) emptySet()
        else activeTracks.mapNotNull { it.id.takeIf { id -> id > 0L } }.toSet()
    }
    val allVisibleSelected = visibleSelectableIds.isNotEmpty() && visibleSelectableIds.all { it in selectedTrackIds }

    Box(modifier = Modifier.fillMaxSize().background(screenBackground)) {
        if (screenStyle.useAmbientBackdrop) {
            VibeAmbientBackdrop(accentColor = accent.copy(alpha = 0.5f))
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(elevatedSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTrackIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Отмена", tint = primaryText)
                        }
                        Text("Выбрано: ${selectedTrackIds.size}", style = MaterialTheme.typography.titleMedium, color = accent)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (visibleSelectableIds.isNotEmpty()) {
                            IconButton(onClick = {
                                selectedTrackIds = if (allVisibleSelected) emptySet() else visibleSelectableIds
                            }) {
                                Icon(
                                    Icons.Default.SelectAll,
                                    contentDescription = if (allVisibleSelected) "Снять все" else "Выбрать все",
                                    tint = if (allVisibleSelected) accent else primaryText
                                )
                            }
                        }
                        IconButton(onClick = {
                            onBatchAddFavorite(selectedTrackIds)
                            selectedTrackIds = emptySet()
                        }) {
                            Icon(Icons.Default.Favorite, contentDescription = "В любимые", tint = accent)
                        }
                        IconButton(onClick = {
                            val copy = selectedTrackIds
                            selectedTrackIds = emptySet()
                            onBatchAddToPlaylist(copy)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "В плейлист", tint = primaryText)
                        }
                        IconButton(onClick = {
                            val copy = selectedTrackIds
                            selectedTrackIds = emptySet()
                            onBatchEditMoodTags(copy)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Label, contentDescription = "Теги", tint = primaryText)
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
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = screenStyle.pagePaddingDp.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Медиатека", style = if (screenStyle.editorialHeader) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displaySmall, color = primaryText)
                        Text(
                            "${allTracks.size} треков • ${playlists.size} плейлистов",
                            style = MaterialTheme.typography.labelMedium,
                            color = secondaryText
                        )
                        if (isLibrarySyncing) {
                            Text(
                                librarySyncStatus ?: "Синхронизация…",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (screenStyle.waveAccent) {
                            PresetWaveAccent(accent, Modifier.padding(top = 4.dp))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canSyncLibrary) {
                            PresetCircleButton(
                                onClick = { if (!isLibrarySyncing) onSyncLibrary() },
                                accent = accent,
                                tint = accent.copy(alpha = 0.22f)
                            ) {
                                if (isLibrarySyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = accent,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.CloudDownload,
                                        contentDescription = "Синхронизировать медиатеку",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Box {
                            PresetCircleButton(onClick = { showSortMenu = true }, accent = accent) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировка", tint = primaryText, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = elevatedSurface
                            ) {
                                LibrarySort.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.label, color = if (s == sortBy) accent else primaryText) },
                                        onClick = {
                                            sortBy = s
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        PresetCircleButton(onClick = { if (!isScanning) onScanDevice() }, accent = accent) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Сканировать", tint = primaryText, modifier = Modifier.size(20.dp))
                            }
                        }
                        PresetCircleButton(
                            onClick = { showActionsSheet = true },
                            accent = accent,
                            tint = accent.copy(alpha = 0.22f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Действия", tint = accent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
            if (screenStyle.thinDividers) {
                Box(Modifier.fillMaxWidth().padding(horizontal = screenStyle.pagePaddingDp.dp).height(1.dp).background(Color.White.copy(alpha = 0.12f)))
            }

            if (importStatus != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(elevatedSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(importStatus, style = MaterialTheme.typography.bodyMedium, color = primaryText)
                }
            }

            LibraryFilterSelector(
                selected = filter,
                style = screenStyle,
                onSelect = { tab ->
                    selectedFolder = null
                    selectedSmartTitle = null
                    selectedAlbum = null
                    onFilterChange(tab)
                }
            )

            Spacer(Modifier.height(10.dp))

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
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
                    trailingIcon = {
                        if (libraryQuery.isNotEmpty()) {
                            IconButton(onClick = { libraryQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Очистить", tint = secondaryText)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(screenStyle.searchFieldCornerRadiusDp.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.copy(alpha = 0.7f),
                        unfocusedBorderColor = Color.White.copy(alpha = if (screenStyle.thinDividers) 0.08f else 0.05f),
                        focusedContainerColor = elevatedSurface,
                        unfocusedContainerColor = surface,
                        focusedTextColor = primaryText,
                        unfocusedTextColor = primaryText,
                        cursorColor = accent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = screenStyle.pagePaddingDp.dp, vertical = 2.dp)
                )

                // Mood Tag Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = screenStyle.pagePaddingDp.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableMoodTags.forEach { tag ->
                        val active = selectedMoodTag == tag
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(screenStyle.rowCornerRadiusDp.dp))
                                .background(if (active) accent else surface)
                                .then(if (screenStyle.borderAlpha > 0f) Modifier.border(1.dp, if (active) accent else Color.White.copy(alpha = screenStyle.borderAlpha), RoundedCornerShape(screenStyle.rowCornerRadiusDp.dp)) else Modifier)
                                .clickable { selectedMoodTag = if (active) null else tag }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                                color = if (active) accentText else primaryText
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
                            LibraryStyleCard(
                                onClick = onCreatePlaylist,
                                style = screenStyle,
                                containerColor = accent.copy(alpha = 0.14f)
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
                                            .background(accent.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = accent)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Создать новый плейлист", style = MaterialTheme.typography.titleMedium, color = accent)
                                        Text("Или импортировать по ссылке через меню «+»", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        item {
                            LibraryStyleCard(
                                onClick = { onFilterChange(LibraryFilter.FAVORITES) },
                                style = screenStyle,
                                containerColor = accent.copy(alpha = 0.12f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(accent.copy(alpha = 0.24f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Favorite, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Любимые",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${favoriteTracks.size} треков • автообновление",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = secondaryText
                                        )
                                    }
                                    if (favoriteTracks.isNotEmpty()) {
                                        IconButton(onClick = { onPlayTracks(favoriteTracks, 0) }) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = accent)
                                        }
                                    }
                                }
                            }
                        }

                        items(playlists, key = { it.playlist.id }) { pw ->
                            LibraryStyleCard(
                                onClick = { onOpenPlaylist(pw) },
                                style = screenStyle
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
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Играть", tint = accent)
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pw.playlist) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = secondaryText)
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
                                    LibraryStyleCard(
                                        modifier = Modifier.weight(1f),
                                        onClick = { selectedAlbum = albumName },
                                        style = screenStyle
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
                            LibraryStyleCard(
                                onClick = { selectedSmartTitle = name },
                                style = screenStyle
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
                                            .background(accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        Text("${list.size} треков", style = MaterialTheme.typography.bodyMedium, color = secondaryText)
                                    }
                                    if (list.isNotEmpty()) {
                                        IconButton(onClick = { onSmartShuffle(list) }) {
                                            Icon(Icons.Default.Shuffle, contentDescription = "Играть", tint = accent)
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
                            LibraryStyleCard(
                                onClick = { onOpenArtist(artist) },
                                style = screenStyle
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
                                            modifier = Modifier.size(54.dp).clip(CircleShape).background(elevatedSurface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = secondaryText)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(artist, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${tracks.size} треков", style = MaterialTheme.typography.bodyMedium, color = secondaryText)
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
                            LibraryStyleCard(
                                onClick = { selectedFolder = folder },
                                style = screenStyle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        Text("${tracks.size} треков", style = MaterialTheme.typography.bodyMedium, color = secondaryText)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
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
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = primaryText)
                            }
                            Text(
                                text = selectedSmartTitle ?: selectedAlbum ?: selectedFolder.orEmpty(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = accent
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
                                if (!isSelectionMode && visibleSelectableIds.isNotEmpty()) {
                                    IconButton(
                                        onClick = { selectedTrackIds = visibleSelectableIds },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.SelectAll,
                                            contentDescription = "Выбрать все",
                                            tint = primaryText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (filter == LibraryFilter.ALL) {
                                    IconButton(onClick = onMarkAllFavorites, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Favorite, contentDescription = "Все в любимые", tint = accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                                if (filter == LibraryFilter.FAVORITES || activeTracks.any { it.source == TrackSource.SYNCED }) {
                                    IconButton(onClick = { onDownloadAll(activeTracks) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Download, contentDescription = "Скачать все", tint = accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Button(
                                    onClick = { onSmartShuffle(activeTracks) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accentText),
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
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = screenStyle.rowHorizontalPaddingDp.dp, vertical = screenStyle.rowVerticalSpacingDp.dp)
                                        .background(surface.copy(alpha = screenStyle.rowBackgroundAlpha), RoundedCornerShape(screenStyle.rowCornerRadiusDp.dp))
                                ) {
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
                                    onDeleteFromDevice = { onDeleteFromDevice(track) },
                                    downloadProgress = downloadProgress[TrackSearchMatchValidator.downloadProgressKey(track)],
                                    onDownloadTrack = { onDownloadTrack(track) }
                                )
                                }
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
            containerColor = surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Инструменты медиатеки", style = MaterialTheme.typography.titleLarge, color = primaryText)
                LibraryActionSheetRow(
                    icon = Icons.Default.Add,
                    title = "Новый плейлист",
                    subtitle = "Создать свою подборку треков",
                    style = screenStyle,
                    tint = accent,
                    onClick = { showActionsSheet = false; onCreatePlaylist() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.CloudDownload,
                    title = "Импорт плейлиста",
                    subtitle = "Из Spotify, Яндекс, YouTube или CSV",
                    style = screenStyle,
                    tint = accent,
                    onClick = { showActionsSheet = false; onOpenImportPlaylist() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.CleaningServices,
                    title = "Поиск и очистка дубликатов",
                    subtitle = "Найти повторяющиеся треки на устройстве",
                    style = screenStyle,
                    tint = Color(0xFFF59E0B),
                    onClick = { showActionsSheet = false; onOpenDuplicateCleaner() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.CheckCircle,
                    title = "Проверить файлы",
                    subtitle = "Найти пропавшие загрузки и восстановить статус",
                    style = screenStyle,
                    tint = Color(0xFF10B981),
                    onClick = { showActionsSheet = false; onVerifyFiles() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.FlightTakeoff,
                    title = "Пакет в полёт",
                    subtitle = "Быстро подготовить офлайн-треки",
                    style = screenStyle,
                    tint = Color(0xFF38BDF8),
                    onClick = { showActionsSheet = false; onOpenTravelPack() }
                )
                LibraryActionSheetRow(
                    icon = Icons.Default.Laptop,
                    title = "Wi-Fi перенос с ПК",
                    subtitle = "Загрузить музыку через браузер без кабеля",
                    style = screenStyle,
                    tint = Color(0xFFA855F7),
                    onClick = { showActionsSheet = false; onOpenWifiTransfer() }
                )
            }
        }
    }
}

@Composable
private fun LibraryFilterSelector(
    selected: LibraryFilter,
    style: SearchLibraryStyleSpec,
    onSelect: (LibraryFilter) -> Unit
) {
    val accent = Color(style.accentHex)
    val selectedText = Color(style.accentTextHex)
    val textColor = Color(style.textHex)
    val surface = Color(style.surfaceHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = style.pagePaddingDp.dp),
        horizontalArrangement = Arrangement.spacedBy(if (style.compact) 6.dp else 8.dp)
    ) {
        LibraryFilter.entries.forEach { filter ->
            val active = filter == selected
            val shape = RoundedCornerShape(style.rowCornerRadiusDp.dp)
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (active) accent else surface)
                    .then(if (style.borderAlpha > 0f && !active) Modifier.border(1.dp, Color.White.copy(alpha = style.borderAlpha), shape) else Modifier)
                    .clickable { onSelect(filter) }
                    .padding(horizontal = if (style.compact) 11.dp else 13.dp, vertical = 8.dp)
            ) {
                Text(
                    text = filter.label,
                    color = if (active) selectedText else textColor,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LibraryStyleCard(
    onClick: () -> Unit,
    style: SearchLibraryStyleSpec,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(style.cardHex),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(style.cardCornerRadiusDp.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .then(if (style.borderAlpha > 0f) Modifier.border(0.7.dp, Color.White.copy(alpha = style.borderAlpha), shape) else Modifier)
            .clickable(onClick = onClick),
        content = content
    )
}

@Composable
private fun LibraryActionSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
    style: SearchLibraryStyleSpec
) {
    val primaryText = Color(style.textHex)
    val secondaryText = Color(style.secondaryTextHex)
    LibraryStyleCard(onClick = onClick, style = style) {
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
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = primaryText)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = secondaryText)
            }
        }
    }
}
