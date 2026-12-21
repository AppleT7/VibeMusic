package com.vibemusic.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.prefs.LayoutDensity
import com.vibemusic.app.data.prefs.LayoutAction
import com.vibemusic.app.data.prefs.LayoutActionCommand
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.LayoutCardStyle
import com.vibemusic.app.data.prefs.LayoutHeaderStyle
import com.vibemusic.app.data.prefs.LayoutNavigationStyle
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.ScreenLayoutCatalog
import com.vibemusic.app.data.prefs.ScreenLayoutConfig
import com.vibemusic.app.data.prefs.ScreenLayoutPreferences

@Composable
fun ScreenLayoutStudioSection(onApplyStylePreset: (AppStylePreset) -> Unit = {}) {
    val context = LocalContext.current
    val store = remember(context) { ScreenLayoutPreferences(context) }
    val config by store.config.collectAsState()
    var selectedScreen by remember { mutableStateOf(LayoutScreen.HOME) }
    var newActionTitle by remember { mutableStateOf("") }
    var selectedActionCommand by remember { mutableStateOf(LayoutActionCommand.TOGGLE_FAVORITE) }
    var showActionCommandMenu by remember { mutableStateOf(false) }
    fun update(next: ScreenLayoutConfig) {
        store.save(next.normalized())
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Макет приложения", style = MaterialTheme.typography.titleLarge)
            Text("Настройте расположение разделов на основных экранах.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Готовые стили", style = MaterialTheme.typography.titleMedium)
            ScreenLayoutCatalog.presets.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (name, preset) ->
                        FilterChip(selected = config.presetId == preset.presetId, onClick = {
                            update(preset)
                            onApplyStylePreset(
                                when (preset.presetId) {
                                    "spotify" -> AppStylePreset.SPOTIFY
                                    "soundcloud" -> AppStylePreset.SOUNDCLOUD
                                    "yandex" -> AppStylePreset.YANDEX
                                    "apple_music" -> AppStylePreset.APPLE
                                    "deezer" -> AppStylePreset.DEEZER
                                    else -> AppStylePreset.VIBEMUSIC
                                }
                            )
                        }, label = { Text(name) })
                    }
                }
            }
            Text("Плотность", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutDensity.values().forEach { density ->
                    FilterChip(
                        selected = config.density == density,
                        onClick = { update(config.copy(density = density, presetId = "custom")) },
                        label = { Text(when (density) { LayoutDensity.COMFORTABLE -> "Свободно"; LayoutDensity.STANDARD -> "Обычно"; LayoutDensity.COMPACT -> "Плотно" }) }
                    )
                }
            }
            Text("Вид карточек", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LayoutCardStyle.values().forEach { style ->
                    FilterChip(
                        selected = config.cardStyle == style,
                        onClick = { update(config.copy(presetId = "custom", cardStyle = style)) },
                        label = { Text(when (style) {
                            LayoutCardStyle.ORIGINAL -> "Оригинал"
                            LayoutCardStyle.FLAT -> "Плоские"
                            LayoutCardStyle.ROUNDED -> "Скруглённые"
                            LayoutCardStyle.COMPACT -> "Компактные"
                            LayoutCardStyle.COVER_FIRST -> "Обложки"
                        }) }
                    )
                }
            }
            Text("Стиль шапки", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LayoutHeaderStyle.values().forEach { style ->
                    FilterChip(
                        selected = config.headerStyle == style,
                        onClick = { update(config.copy(presetId = "custom", headerStyle = style)) },
                        label = { Text(when (style) {
                            LayoutHeaderStyle.LARGE -> "Крупная"
                            LayoutHeaderStyle.COMPACT -> "Компактная"
                            LayoutHeaderStyle.CENTERED -> "По центру"
                            LayoutHeaderStyle.MINIMAL -> "Минимальная"
                        }) }
                    )
                }
            }
            Text("Нижняя панель", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LayoutNavigationStyle.values().forEach { style ->
                    FilterChip(
                        selected = config.navigationStyle == style,
                        onClick = { update(config.copy(presetId = "custom", navigationStyle = style)) },
                        label = { Text(when (style) {
                            LayoutNavigationStyle.LABELS_AND_ICONS -> "Иконки и подписи"
                            LayoutNavigationStyle.ICONS_ONLY -> "Только иконки"
                            LayoutNavigationStyle.PILL -> "Плашка"
                            LayoutNavigationStyle.FLOATING -> "Плавающая"
                        }) }
                    )
                }
            }
            Text("Кнопки действий", style = MaterialTheme.typography.titleMedium)
            Text("Сохраните быстрые действия, которые хотите видеть в оформлении.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newActionTitle,
                    onValueChange = { newActionTitle = it.take(36) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Название кнопки") }
                )
                Box {
                    OutlinedButton(onClick = { showActionCommandMenu = true }) {
                        Text(selectedActionCommand.title.take(18))
                    }
                    DropdownMenu(
                        expanded = showActionCommandMenu,
                        onDismissRequest = { showActionCommandMenu = false }
                    ) {
                        LayoutActionCommand.values().forEach { command ->
                            DropdownMenuItem(
                                text = { Text(command.title) },
                                onClick = {
                                    selectedActionCommand = command
                                    showActionCommandMenu = false
                                }
                            )
                        }
                    }
                }
            }
            Button(
                enabled = newActionTitle.isNotBlank() && config.actions.size < 12,
                onClick = {
                    val id = "custom_" + java.util.UUID.randomUUID().toString().take(8)
                    update(config.copy(
                        presetId = "custom",
                        actions = config.actions + LayoutAction(
                            id = id,
                            title = newActionTitle.trim(),
                            icon = selectedActionCommand.icon,
                            command = selectedActionCommand
                        )
                    ))
                    newActionTitle = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Добавить кнопку") }
            config.actions.forEach { action ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(action.title, style = MaterialTheme.typography.bodyMedium)
                        Text(action.command.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = action.enabled,
                        onCheckedChange = { enabled ->
                            update(config.copy(presetId = "custom", actions = config.actions.map { if (it.id == action.id) it.copy(enabled = enabled) else it }))
                        }
                    )
                    TextButton(onClick = { update(config.copy(presetId = "custom", actions = config.actions.filterNot { it.id == action.id })) }) {
                        Text("Убрать")
                    }
                }
            }
            TextButton(onClick = { store.reset() }, modifier = Modifier.fillMaxWidth()) {
                Text("Вернуть исходный макет")
            }
            Text("Настройка экранов", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LayoutScreen.values().forEach { screen ->
                    FilterChip(selected = selectedScreen == screen, onClick = { selectedScreen = screen }, label = { Text(screen.title, style = MaterialTheme.typography.labelSmall) })
                }
            }
            val ordered = config.sectionOrder[selectedScreen].orEmpty()
            ordered.forEachIndexed { index, id ->
                val section = ScreenLayoutCatalog.sections.getValue(selectedScreen).first { it.id == id }
                val hidden = id in config.hiddenSections
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(section.title, style = MaterialTheme.typography.bodyMedium)
                        Text(if (hidden) "Скрыт" else "Показывается", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = !hidden, onCheckedChange = { visible ->
                        val hiddenIds = if (visible) config.hiddenSections - id else config.hiddenSections + id
                        update(config.copy(presetId = "custom", hiddenSections = hiddenIds))
                    })
                    androidx.compose.material3.IconButton(enabled = index > 0, onClick = {
                        val changed = ordered.toMutableList()
                        val value = changed.removeAt(index)
                        changed.add(index - 1, value)
                        update(config.copy(presetId = "custom", sectionOrder = config.sectionOrder + (selectedScreen to changed)))
                    }, modifier = Modifier.size(36.dp)) {
                        androidx.compose.material3.Icon(Icons.Default.ArrowUpward, contentDescription = "Выше")
                    }
                    androidx.compose.material3.IconButton(enabled = index < ordered.lastIndex, onClick = {
                        val changed = ordered.toMutableList()
                        val value = changed.removeAt(index)
                        changed.add(index + 1, value)
                        update(config.copy(presetId = "custom", sectionOrder = config.sectionOrder + (selectedScreen to changed)))
                    }, modifier = Modifier.size(36.dp)) {
                        androidx.compose.material3.Icon(Icons.Default.ArrowDownward, contentDescription = "Ниже")
                    }
                }
            }
        }
    }
}
