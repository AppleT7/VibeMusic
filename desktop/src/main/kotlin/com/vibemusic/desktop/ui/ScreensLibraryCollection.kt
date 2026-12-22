package com.vibemusic.desktop.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.DesktopPlaylist
import com.vibemusic.desktop.core.DesktopStatsAggregator
import com.vibemusic.desktop.core.DesktopTrackRecord
import com.vibemusic.desktop.core.VibePalette

private const val FAVORITES_PLAYLIST_ID = "__favorites__"

@Composable
fun CollectionScreen(c: AppController, pal: VibePalette) {
    var tab by remember { mutableStateOf("favorites") }
    var selectedPlaylistId by remember { mutableStateOf<String?>(FAVORITES_PLAYLIST_ID) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showAddTrack by remember { mutableStateOf(false) }
    var showFavoritesPlaylistPicker by remember { mutableStateOf(false) }
    var selectedFavoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var addDialogSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var playlistName by remember { mutableStateOf("") }

    val uniqueHistory = remember(c.collection.history) {
        DesktopStatsAggregator.deduplicateHistory(c.collection.history)
    }

    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = tab == "favorites", onClick = { tab = "favorites" }, label = { Text("Избранное • ${c.collection.favorites.size}") })
            FilterChip(selected = tab == "playlists", onClick = { tab = "playlists" }, label = { Text("Плейлисты • ${c.collection.playlists.size}") })
            FilterChip(selected = tab == "history", onClick = { tab = "history" }, label = { Text("История • ${uniqueHistory.size}") })
            Spacer(Modifier.weight(1f))
            ActionButton(
                if (c.librarySyncBusy) "Синхронизация…" else "↻ Синхронизировать",
                pal,
                enabled = !c.librarySyncBusy
            ) { c.syncLibrary() }
        }
        Text(
            if (c.session != null) "Избранное, плейлисты и история синхронизируются автоматически с вашим аккаунтом."
            else "Войдите в аккаунт, чтобы синхронизировать избранное, плейлисты и историю.",
            color = pal.textColor.copy(alpha = 0.55f),
            fontSize = 11.sp
        )

        when (tab) {
            "favorites" -> {
                val favIds = remember(c.collection.favorites) { c.collection.favorites.map { it.id }.toSet() }
                val allFavSelected = favIds.isNotEmpty() && favIds.all { it in selectedFavoriteIds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitle("♥ Любимые", pal)
                    Spacer(Modifier.weight(1f))
                    if (c.collection.favorites.isNotEmpty()) {
                        ActionButton(if (allFavSelected) "Снять все" else "Выделить все", pal) {
                            selectedFavoriteIds = if (allFavSelected) emptySet() else favIds
                        }
                        if (selectedFavoriteIds.isNotEmpty()) {
                            ActionButton("В плейлист (${selectedFavoriteIds.size})", pal) {
                                showFavoritesPlaylistPicker = true
                            }
                        }
                    }
                    ActionButton("▶ Слушать всё", pal, primary = true, enabled = c.collection.favorites.isNotEmpty()) {
                        c.playSavedQueue(c.collection.favorites)
                    }
                }
                if (c.collection.favorites.isEmpty()) {
                    CollectionEmptyState(
                        title = "Здесь пока пусто",
                        subtitle = "Все лайкнутые треки автоматически попадают в плейлист «♥ Любимые» и синхронизируются между устройствами.",
                        pal = pal
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        itemsIndexed(c.collection.favorites, key = { idx, track -> "${idx}:${track.id}" }) { _, track ->
                            val isSelected = track.id in selectedFavoriteIds
                            CollectionTrackRow(
                                track = track,
                                c = c,
                                pal = pal,
                                primaryAction = "▶ Слушать",
                                onPrimary = { c.playSavedTrack(track) },
                                primaryEnabled = track.canReplay,
                                onQueue = { c.enqueueSavedTrack(track) },
                                secondaryAction = "Убрать",
                                onSecondary = { c.removeFavorite(track.id) },
                                selectable = true,
                                selected = isSelected,
                                onToggleSelect = {
                                    selectedFavoriteIds = if (isSelected) selectedFavoriteIds - track.id else selectedFavoriteIds + track.id
                                }
                            )
                        }
                    }
                }
            }

            "playlists" -> {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.width(270.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            SectionTitle("Мои плейлисты", pal)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                ActionButton("Импорт", pal) {
                                    chooseFileDialog("Импортировать плейлист .m3u8", listOf("m3u8", "m3u"))?.let(c::importPlaylistM3u8)
                                }
                                ActionButton("+ Создать", pal, primary = true) {
                                    playlistName = ""
                                    showCreatePlaylist = true
                                }
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .background(
                                    if (selectedPlaylistId == FAVORITES_PLAYLIST_ID) pal.accentColor.copy(alpha = 0.16f) else pal.cardColor,
                                    RoundedCornerShape(11.dp)
                                )
                                .clickable { selectedPlaylistId = FAVORITES_PLAYLIST_ID }
                                .padding(12.dp)
                        ) {
                            Text(
                                "♥ Любимые",
                                color = if (selectedPlaylistId == FAVORITES_PLAYLIST_ID) pal.accentColor else pal.textColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${c.collection.favorites.size} трек(ов) • автосинхронизация",
                                color = pal.textColor.copy(alpha = 0.58f),
                                fontSize = 11.sp
                            )
                        }
                        if (c.collection.playlists.isEmpty()) {
                            Text("Создайте свой плейлист или добавляйте лайки в «♥ Любимые».", color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(c.collection.playlists, key = { idx, playlist -> "${idx}:${playlist.id}" }) { _, playlist ->
                                    PlaylistListRow(
                                        playlist = playlist,
                                        selected = selectedPlaylistId == playlist.id,
                                        pal = pal,
                                        onClick = { selectedPlaylistId = playlist.id }
                                    )
                                }
                            }
                        }
                    }

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val isFavoritesPlaylist = selectedPlaylistId == FAVORITES_PLAYLIST_ID
                        val selected = if (isFavoritesPlaylist) null else c.collection.playlists.firstOrNull { it.id == selectedPlaylistId }
                        if (isFavoritesPlaylist) {
                            val favIds = remember(c.collection.favorites) { c.collection.favorites.map { it.id }.toSet() }
                            val allFavSelected = favIds.isNotEmpty() && favIds.all { it in selectedFavoriteIds }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    SectionTitle("♥ Любимые", pal)
                                    Text("${c.collection.favorites.size} трек(ов) • все лайкнутые треки • автосинхронизация", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                }
                                if (c.collection.favorites.isNotEmpty()) {
                                    ActionButton(if (allFavSelected) "Снять все" else "Выделить все", pal) {
                                        selectedFavoriteIds = if (allFavSelected) emptySet() else favIds
                                    }
                                    if (selectedFavoriteIds.isNotEmpty()) {
                                        ActionButton("В плейлист (${selectedFavoriteIds.size})", pal) {
                                            showFavoritesPlaylistPicker = true
                                        }
                                    }
                                }
                                ActionButton("▶ Слушать", pal, primary = true, enabled = c.collection.favorites.isNotEmpty()) {
                                    c.playSavedQueue(c.collection.favorites)
                                }
                            }
                            if (c.collection.favorites.isEmpty()) {
                                CollectionEmptyState(
                                    title = "В «Любимых» пока пусто",
                                    subtitle = "Ставьте ♥ на любом треке — он автоматически появится здесь и на всех устройствах.",
                                    pal = pal
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    itemsIndexed(c.collection.favorites, key = { idx, track -> "${idx}:${track.id}" }) { _, track ->
                                        val isSelected = track.id in selectedFavoriteIds
                                        CollectionTrackRow(
                                            track = track,
                                            c = c,
                                            pal = pal,
                                            primaryAction = "▶ Слушать",
                                            onPrimary = { c.playSavedTrack(track) },
                                            primaryEnabled = track.canReplay,
                                            onQueue = { c.enqueueSavedTrack(track) },
                                            secondaryAction = "Убрать",
                                            onSecondary = { c.removeFavorite(track.id) },
                                            selectable = true,
                                            selected = isSelected,
                                            onToggleSelect = {
                                                selectedFavoriteIds = if (isSelected) selectedFavoriteIds - track.id else selectedFavoriteIds + track.id
                                            }
                                        )
                                    }
                                }
                            }
                        } else if (selected == null) {
                            CollectionEmptyState(
                                title = "Выберите плейлист",
                                subtitle = "Плейлисты и «Любимые» синхронизируются с вашим аккаунтом.",
                                pal = pal
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    SectionTitle(selected.name, pal)
                                    Text("${selected.tracks.size} трек(ов)", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                                }
                                ActionButton("▶ Слушать", pal, primary = true, enabled = selected.tracks.isNotEmpty()) {
                                    c.playSavedQueue(selected.tracks)
                                }
                                Spacer(Modifier.width(6.dp))
                                ActionButton("+ Добавить треки", pal, primary = true) {
                                    addDialogSelectedIds = emptySet()
                                    showAddTrack = true
                                }
                                Spacer(Modifier.width(6.dp))
                                ActionButton("Экспорт .m3u8", pal, enabled = selected.tracks.isNotEmpty()) {
                                    val dir = java.io.File(c.settings.downloadDir.ifBlank { System.getProperty("user.home") }).apply { mkdirs() }
                                    val safeName = selected.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "playlist" }
                                    c.exportPlaylistM3u8(selected, java.io.File(dir, "$safeName.m3u8"))
                                }
                                Spacer(Modifier.width(6.dp))
                                ActionButton("Удалить плейлист", pal) {
                                    c.deletePlaylist(selected.id)
                                    selectedPlaylistId = FAVORITES_PLAYLIST_ID
                                }
                            }
                            if (selected.tracks.isEmpty()) {
                                CollectionEmptyState(
                                    title = "Плейлист пуст",
                                    subtitle = "Добавьте треки из локальной библиотеки или из «♥ Любимых».",
                                    pal = pal
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    itemsIndexed(selected.tracks, key = { idx, track -> "${idx}:${track.id}" }) { _, track ->
                                        CollectionTrackRow(
                                            track = track,
                                            c = c,
                                            pal = pal,
                                            primaryAction = "▶ Слушать",
                                            onPrimary = { c.playSavedTrack(track) },
                                            primaryEnabled = track.canReplay,
                                            onQueue = { c.enqueueSavedTrack(track) },
                                            secondaryAction = "Убрать",
                                            onSecondary = { c.removeTrackFromPlaylist(selected.id, track.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "history" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        SectionTitle("История прослушивания", pal)
                        Text("Уникальные треки без дубликатов (${uniqueHistory.size}).", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                    }
                    ActionButton("Очистить историю", pal, enabled = c.collection.history.isNotEmpty()) { c.clearHistory() }
                }
                if (uniqueHistory.isEmpty()) {
                    CollectionEmptyState(
                        title = "История пока пуста",
                        subtitle = "Здесь появятся треки после начала воспроизведения.",
                        pal = pal
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        itemsIndexed(uniqueHistory, key = { idx, item -> "${idx}:${item.record.id}" }) { _, item ->
                            val track = item.record
                            CollectionTrackRow(
                                track = track,
                                c = c,
                                pal = pal,
                                primaryAction = if (track.canReplay) "▶ Повторить" else "Недоступно",
                                onPrimary = { c.playSavedTrack(track) },
                                primaryEnabled = track.canReplay,
                                onQueue = { c.enqueueSavedTrack(track) },
                                secondaryAction = "",
                                onSecondary = {},
                                badgeText = if (item.playCount > 1) "${item.playCount}×" else null
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Новый плейлист") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = c.createPlaylist(playlistName)
                    if (id != null) {
                        selectedPlaylistId = id
                        tab = "playlists"
                        showCreatePlaylist = false
                    }
                }) { Text("Создать", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Отмена") } }
        )
    }

    if (showFavoritesPlaylistPicker) {
        val selectedTracks = c.collection.favorites.filter { it.id in selectedFavoriteIds }
        AlertDialog(
            onDismissRequest = { showFavoritesPlaylistPicker = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Добавить ${selectedTracks.size} трек(ов) в плейлист") },
            text = {
                if (c.collection.playlists.isEmpty()) {
                    Text("Сначала создайте плейлист кнопкой «+ Создать».", color = pal.textColor.copy(alpha = 0.7f))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        c.collection.playlists.forEach { playlist ->
                            TextButton(onClick = {
                                c.batchAddRecordsToPlaylist(playlist.id, selectedTracks)
                                selectedFavoriteIds = emptySet()
                                showFavoritesPlaylistPicker = false
                            }) { Text("${playlist.name} (${playlist.tracks.size})", color = pal.accentColor) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFavoritesPlaylistPicker = false }) { Text("Закрыть", color = pal.accentColor) }
            }
        )
    }

    if (showAddTrack) {
        val selected = c.collection.playlists.firstOrNull { it.id == selectedPlaylistId }
        val existingIds = remember(selected) { selected?.tracks?.mapTo(mutableSetOf()) { it.id } ?: emptySet() }
        val availableTracks = remember(c.library, existingIds) { c.library.filterNot { it.id in existingIds } }
        val availableIds = remember(availableTracks) { availableTracks.map { it.id }.toSet() }
        val allAvailSelected = availableIds.isNotEmpty() && availableIds.all { it in addDialogSelectedIds }
        AlertDialog(
            onDismissRequest = { showAddTrack = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Добавить треки в «${selected?.name.orEmpty()}»") },
            text = {
                if (c.library.isEmpty()) {
                    Text("Сначала добавьте папку с музыкой в разделе «Библиотека».", color = pal.textColor.copy(alpha = 0.7f))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (availableTracks.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ActionButton(if (allAvailSelected) "Снять все" else "Выделить все", pal) {
                                    addDialogSelectedIds = if (allAvailSelected) emptySet() else availableIds
                                }
                                ActionButton(
                                    "Добавить все (${availableTracks.size})",
                                    pal,
                                    primary = true
                                ) {
                                    selected?.let {
                                        c.batchAddLocalTracksToPlaylist(it.id, availableTracks)
                                        showAddTrack = false
                                    }
                                }
                            }
                        }
                        LazyColumn(Modifier.width(500.dp).height(340.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            itemsIndexed(c.library, key = { idx, track -> "${idx}:${track.id}" }) { _, track ->
                                val alreadyAdded = track.id in existingIds
                                val isChecked = track.id in addDialogSelectedIds
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(pal.surfaceColor, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !alreadyAdded) {
                                            addDialogSelectedIds = if (isChecked) addDialogSelectedIds - track.id else addDialogSelectedIds + track.id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!alreadyAdded) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                addDialogSelectedIds = if (checked) addDialogSelectedIds + track.id else addDialogSelectedIds - track.id
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = pal.accentColor, checkmarkColor = Color.Black),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Artwork(track.artworkPath, 38.dp, pal = pal)
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = pal.textColor, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                                        Text(track.artist, color = pal.textColor.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
                                    }
                                    ActionButton(if (alreadyAdded) "Добавлен" else "+ Добавить", pal, enabled = !alreadyAdded) {
                                        selected?.let { c.addTrackToPlaylist(it.id, track) }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (addDialogSelectedIds.isNotEmpty() && selected != null) {
                        TextButton(onClick = {
                            val chosen = availableTracks.filter { it.id in addDialogSelectedIds }
                            c.batchAddLocalTracksToPlaylist(selected.id, chosen)
                            addDialogSelectedIds = emptySet()
                            showAddTrack = false
                        }) { Text("Добавить выбранные (${addDialogSelectedIds.size})", color = pal.accentColor, fontWeight = FontWeight.Bold) }
                    }
                    TextButton(onClick = { showAddTrack = false }) { Text("Готово", color = pal.accentColor) }
                }
            }
        )
    }
}

@Composable
private fun PlaylistListRow(
    playlist: DesktopPlaylist,
    selected: Boolean,
    pal: VibePalette,
    onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .background(if (selected) pal.accentColor.copy(alpha = 0.13f) else pal.cardColor, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(playlist.name, color = if (selected) pal.accentColor else pal.textColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${playlist.tracks.size} трек(ов)", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
    }
}

@Composable
private fun CollectionTrackRow(
    track: DesktopTrackRecord,
    c: AppController,
    pal: VibePalette,
    primaryAction: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean,
    onQueue: () -> Unit,
    secondaryAction: String,
    onSecondary: () -> Unit,
    badgeText: String? = null,
    selectable: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) pal.accentColor.copy(alpha = 0.14f) else pal.cardColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectable) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(checkedColor = pal.accentColor, checkmarkColor = Color.Black),
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Artwork(track.artworkSource, 46.dp, pal = pal, cornerRadius = 9.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            ClickableArtistsText(
                rawArtist = track.artist,
                color = pal.textColor.copy(alpha = 0.62f),
                fontSize = 11.sp,
                onArtistClick = { c.openSingleArtist(it) },
                suffix = if (track.album.isNotBlank()) " • ${track.album}" else ""
            )
            if (!track.canReplay) {
                Text("Файл или источник недоступен", color = Color(0xFFFBBF24), fontSize = 10.sp)
            }
        }
        if (!badgeText.isNullOrBlank()) {
            PillBadge(badgeText, pal.accentColor)
            Spacer(Modifier.width(8.dp))
        }
        FavoriteHeartButton(c.isFavorite(track), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavorite(track) }
        Spacer(Modifier.width(4.dp))
        ActionButton("В очередь", pal, enabled = primaryEnabled, onClick = onQueue)
        Spacer(Modifier.width(6.dp))
        ActionButton(primaryAction, pal, enabled = primaryEnabled, primary = true, onClick = onPrimary)
        if (secondaryAction.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            ActionButton(secondaryAction, pal, onClick = onSecondary)
        }
    }
}

@Composable
private fun CollectionEmptyState(title: String, subtitle: String, pal: VibePalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(subtitle, color = pal.textColor.copy(alpha = 0.58f), fontSize = 12.sp)
        }
    }
}
