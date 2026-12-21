package com.vibemusic.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.ScreenLayoutCatalog
import com.vibemusic.app.data.prefs.ScreenLayoutConfig
import com.vibemusic.app.data.prefs.ScreenLayoutPreferences

@Composable
fun ScreenLayoutStudioSection() {
    val context = LocalContext.current
    val store = remember(context) { ScreenLayoutPreferences(context) }
    var config by remember { mutableStateOf(store.load()) }
    var selectedScreen by remember { mutableStateOf(LayoutScreen.HOME) }
    fun update(next: ScreenLayoutConfig) {
        config = next.normalized()
        store.save(config)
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
                        FilterChip(selected = config.presetId == preset.presetId, onClick = { update(preset) }, label = { Text(name) })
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
            Text("Настройка экранов", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
