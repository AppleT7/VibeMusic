package com.vibemusic.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.ui.theme.SpotifyElevated
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpotifyElevated,
        title = { Text("Новый плейлист", color = SpotifyTextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название плейлиста") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name)
                        onDismiss()
                    }
                }
            ) {
                Text("Создать", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = SpotifyTextSecondary)
            }
        }
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistWithTracks>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNew: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpotifyElevated,
        title = { Text("Добавить в плейлист", color = SpotifyTextPrimary) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onCreateNew()
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = SpotifyGreen)
                    Spacer(Modifier.width(12.dp))
                    Text("Создать новый плейлист", color = SpotifyGreen, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn {
                    items(playlists, key = { it.playlist.id }) { pw ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectPlaylist(pw.playlist.id)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = SpotifyTextSecondary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(pw.playlist.name, color = SpotifyTextPrimary)
                                Text("${pw.tracks.size} треков", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = SpotifyTextSecondary)
            }
        }
    )
}

@Composable
fun ImportPlaylistDialog(
    onDismiss: () -> Unit,
    onImport: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var toFavorites by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { content ->
                input = content
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpotifyElevated,
        title = { Text("Импорт треков и плейлистов", color = SpotifyTextPrimary) },
        text = {
            Column {
                Text(
                    "Вставьте ссылку (Spotify, Яндекс Музыка, SoundCloud, Apple Music, YouTube) или список треков. Для плейлистов Spotify больше 100 треков можно загрузить CSV/TXT файл (например, из Exportify).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("text/*", "application/csv", "application/octet-stream", "*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = SpotifyGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Выбрать CSV / TXT файл (без лимита 100)", color = SpotifyGreen)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Ссылка или список треков") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toFavorites = !toFavorites },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = toFavorites,
                        onCheckedChange = { toFavorites = it },
                        colors = CheckboxDefaults.colors(checkedColor = SpotifyGreen, checkmarkColor = androidx.compose.ui.graphics.Color.Black)
                    )
                    Text(
                        text = "Добавить сразу в «Любимые» (без плейлиста)",
                        color = SpotifyTextPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onImport(input, toFavorites)
                        onDismiss()
                    }
                }
            ) {
                Text("Импортировать и скачать", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = SpotifyTextSecondary)
            }
        }
    )
}

@Composable
fun EditTrackMetadataDialog(
    initialTitle: String,
    initialArtist: String,
    onDismiss: () -> Unit,
    onSave: (title: String, artist: String, findCoverOnline: Boolean, autoCorrectArtist: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var artist by remember { mutableStateOf(initialArtist) }
    var findCover by remember { mutableStateOf(true) }
    var autoCorrectArtist by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpotifyElevated,
        title = { Text("Исправить автора / обложку", color = SpotifyTextPrimary) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название трека") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Исполнитель") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoCorrectArtist = !autoCorrectArtist },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = autoCorrectArtist,
                        onCheckedChange = { autoCorrectArtist = it },
                        colors = CheckboxDefaults.colors(checkedColor = SpotifyGreen, checkmarkColor = androidx.compose.ui.graphics.Color.Black)
                    )
                    Text(
                        text = "Автоисправление имени автора",
                        color = SpotifyTextPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { findCover = !findCover },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = findCover,
                        onCheckedChange = { findCover = it },
                        colors = CheckboxDefaults.colors(checkedColor = SpotifyGreen, checkmarkColor = androidx.compose.ui.graphics.Color.Black)
                    )
                    Text(
                        text = "Найти обложку",
                        color = SpotifyTextPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title.trim(), artist.trim().ifBlank { "Неизвестный исполнитель" }, findCover, autoCorrectArtist)
                        onDismiss()
                    }
                }
            ) {
                Text("Сохранить", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = SpotifyTextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodTagsDialog(
    initialTags: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val presetTags = listOf("#зал", "#машина", "#ночь", "#грусть", "#кач", "#фокус", "#тусовка")
    var selectedTags by remember(initialTags) {
        mutableStateOf(
            initialTags.split(",", " ").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        )
    }
    var customTag by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpotifyElevated,
        title = { Text("Теги настроения", color = SpotifyTextPrimary) },
        text = {
            Column {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presetTags.forEach { tag ->
                        val active = selectedTags.contains(tag)
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTags = if (active) selectedTags - tag else selectedTags + tag
                            },
                            label = { Text(tag) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = androidx.compose.ui.graphics.Color.Black
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customTag,
                        onValueChange = { customTag = it },
                        label = { Text("Свой тег") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        val clean = customTag.trim().let { if (it.startsWith("#")) it else "#$it" }
                        if (clean.length > 1) {
                            selectedTags = selectedTags + clean
                            customTag = ""
                        }
                    }) {
                        Text("+", color = SpotifyGreen)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(selectedTags.joinToString(" "))
                onDismiss()
            }) {
                Text("Сохранить", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = SpotifyTextSecondary)
            }
        }
    )
}

@Composable
fun WifiTransferDialog(
    isRunning: Boolean,
    serverUrl: String,
    uploadedCount: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            onStop()
            onDismiss()
        },
        containerColor = SpotifyElevated,
        title = { Text("Wi-Fi передача с ПК", color = SpotifyTextPrimary) },
        text = {
            Column {
                Text(
                    "Откройте этот адрес в браузере на компьютере (телефон и ПК должны быть в одном Wi-Fi или точке доступа):",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isRunning && serverUrl.isNotBlank()) serverUrl else "Сервер остановлен",
                    style = MaterialTheme.typography.titleMedium,
                    color = SpotifyGreen
                )
                if (isRunning) {
                    Spacer(Modifier.height(8.dp))
                    Text("Загружено файлов: $uploadedCount", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (isRunning) onStop() else onStart() }) {
                Text(if (isRunning) "Остановить" else "Запустить", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onStop()
                onDismiss()
            }) {
                Text("Закрыть", color = SpotifyTextSecondary)
            }
        }
    )
}

@Composable
fun VibeJamDialog(
    isRunning: Boolean,
    jamUrl: String,
    guestCount: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            onDismiss()
        },
        containerColor = SpotifyElevated,
        title = { Text("Vibe Jam • Общая очередь", color = SpotifyTextPrimary) },
        text = {
            Column {
                Text(
                    "Друзья в вашем Wi-Fi или точке доступа могут открыть этот адрес в браузере и добавлять треки в очередь без интернета:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isRunning && jamUrl.isNotBlank()) jamUrl else "Сессия остановлена",
                    style = MaterialTheme.typography.titleMedium,
                    color = SpotifyGreen
                )
                if (isRunning) {
                    Spacer(Modifier.height(8.dp))
                    Text("Добавлено гостями: $guestCount треков", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (isRunning) onStop() else onStart() }) {
                Text(if (isRunning) "Остановить" else "Запустить Jam", color = SpotifyGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onStop()
                onDismiss()
            }) {
                Text("Закрыть", color = SpotifyTextSecondary)
            }
        }
    )
}
