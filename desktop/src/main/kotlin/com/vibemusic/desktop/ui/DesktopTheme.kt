package com.vibemusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.vibemusic.desktop.core.VibePalette

@Composable
fun VibeDesktopTheme(pal: VibePalette, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = pal.accentColor,
        onPrimary = Color.Black,
        secondary = pal.accentColor,
        onSecondary = Color.Black,
        background = pal.bgColor,
        onBackground = pal.textColor,
        surface = pal.surfaceColor,
        onSurface = pal.textColor,
        surfaceVariant = pal.cardColor,
        onSurfaceVariant = pal.textColor.copy(alpha = 0.72f),
        outline = Color.White.copy(alpha = 0.16f),
        error = Color(0xFFF87171)
    )
    val density = LocalDensity.current
    val scaledDensity = Density(density.density, pal.fontScale.coerceIn(0.85f, 1.25f))
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            content()
        }
    }
}

@Composable
fun DesktopRoot(controller: AppController) {
    val pal = controller.palette
    val title = when (controller.currentScreen) {
        "player" -> "Сейчас играет"
        "home" -> "Главная"
        "charts" -> "Чарты"
        "search" -> "Поиск музыки"
        "library" -> "Библиотека"
        "collection" -> "Моя музыка • избранное, плейлисты и история"
        "stats" -> "Статистика прослушиваний"
        "artist" -> controller.selectedArtist?.ifBlank { "Исполнитель" } ?: "Исполнитель"
        "community" -> "Сообщество"
        "social" -> "Друзья и чат"
        "account" -> "Аккаунт VibeMusic"
        "custom" -> "Оформление и плеер"
        "settings" -> "Настройки"
        else -> "VibeMusic"
    }
    Box(modifier = Modifier.fillMaxSize().background(pal.bgColor)) {
        Row(modifier = Modifier.fillMaxSize()) {
            Sidebar(controller, pal)
            Column(modifier = Modifier.weight(1f)) {
                TopBar(controller, pal, title)
                Box(modifier = Modifier.weight(1f)) {
                    when (controller.currentScreen) {
                        "player" -> PlayerScreen(controller, pal)
                        "home" -> HomeScreen(controller, pal)
                        "charts" -> ChartsScreen(controller, pal)
                        "search" -> SearchScreen(controller, pal)
                        "library" -> LibraryScreen(controller, pal)
                        "collection" -> CollectionScreen(controller, pal)
                        "stats" -> StatsScreen(controller, pal)
                        "artist" -> ArtistDetailScreen(controller, pal)
                        "community" -> CommunityScreen(controller, pal)
                        "social" -> SocialScreen(controller, pal)
                        "account" -> AccountScreen(controller, pal)
                        "custom" -> CustomizationScreen(controller, pal)
                        "settings" -> SettingsScreen(controller, pal)
                        else -> HomeScreen(controller, pal)
                    }
                }
                NowPlayingBar(controller, pal)
            }
        }
        ToastHost(controller, pal)
        BusyOverlay(controller, pal)

        if (controller.showAmbientDialog) {
            AmbientMixerDialog(controller, pal) { controller.showAmbientDialog = false }
        }
        if (controller.showHudEditor) {
            DesktopHudEditorOverlay(controller, pal) { controller.showHudEditor = false }
        }
        controller.artistPickerChoices?.let { choices ->
            AlertDialog(
                onDismissRequest = { controller.artistPickerChoices = null },
                containerColor = pal.cardColor,
                title = { Text("Выберите исполнителя", color = pal.textColor, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { artistName ->
                            ActionButton(artistName, pal, Modifier.fillMaxWidth()) {
                                controller.artistPickerChoices = null
                                controller.openSingleArtist(artistName)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { controller.artistPickerChoices = null }) {
                        Text("Закрыть", color = pal.accentColor)
                    }
                }
            )
        }

        controller.updateInfo?.let { update ->
            AlertDialog(
                onDismissRequest = { controller.dismissUpdateNotice() },
                containerColor = pal.cardColor,
                title = { Text("Вышло обновление VibeMusic", color = pal.textColor) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Доступна версия ${update.version}. Файл обновления будет загружен и проверен прямо в приложении.",
                            color = pal.textColor
                        )
                        Text(
                            "Windows установит обновление через системный установщик. Linux откроет установщик пакета или заменит AppImage и перезапустит приложение.",
                            color = pal.textColor.copy(alpha = 0.68f)
                        )
                        if (update.releaseNotes.isNotBlank()) {
                            Text(
                                update.releaseNotes.take(560),
                                color = pal.textColor.copy(alpha = 0.68f),
                                maxLines = 7
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { controller.downloadAndInstallUpdate() },
                        enabled = !controller.updateBusy
                    ) {
                        Text(if (controller.updateBusy) "Загрузка…" else "Обновить")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { controller.dismissUpdateNotice() }) {
                        Text("Позже")
                    }
                }
            )
        }
    }
}
