package com.vibemusic.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vibemusic.app.BuildConfig
import com.vibemusic.app.data.prefs.AppLinks
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.vibemusic.app.data.prefs.SmartShuffleMode
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.update.AppUpdateInfo
import com.vibemusic.app.ui.theme.LocalCardCornerRadius
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: UserPreferencesState,
    isUpdatingYtDlp: Boolean,
    isScanning: Boolean,
    smartCacheSizeMb: Float = 0f,
    onBack: () -> Unit,
    onOpenCustomization: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenTravelPack: () -> Unit = {},
    onOpenWifiTransfer: () -> Unit = {},
    onOpenVibeJam: () -> Unit = {},
    onClearSmartCache: () -> Unit = {},
    onSmartCacheChange: (Boolean) -> Unit = {},
    onSmartShuffleChange: (Boolean) -> Unit = {},
    onSmartShuffleModeChange: (SmartShuffleMode) -> Unit = {},
    onAutoBtPlayChange: (Boolean) -> Unit = {},
    onShakeSkipChange: (Boolean) -> Unit = {},
    onVolumeSkipChange: (Boolean) -> Unit = {},
    onHideAiTracksChange: (Boolean) -> Unit = {},
    onUnblockArtist: (String) -> Unit = {},
    onClearBlockedArtists: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onAudioFormatChange: (String) -> Unit,
    onUpdateYtDlp: () -> Unit,
    onScanDevice: () -> Unit,
    onEnrichMetadata: () -> Unit,
    appVersion: String = BuildConfig.VERSION_NAME,
    isCheckingAppUpdate: Boolean = false,
    appUpdateStatus: String? = null,
    availableAppUpdate: AppUpdateInfo? = null,
    onCheckAppUpdate: () -> Unit = {},
    onInstallAppUpdate: (AppUpdateInfo) -> Unit = {}
) {
    val cardRadius = LocalCardCornerRadius.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 140.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
            }
            Text("Настройки", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Link to dedicated Customization tab
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .clickable(onClick = onOpenCustomization)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Кастомизация и оформление", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Стили плеера, визуализатор, коды тем, шрифты, обои",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SpotifyTextSecondary)
            }

            // Vibe Wrapped Stats shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .clickable(onClick = onOpenStats)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Vibe Wrapped • Статистика", style = MaterialTheme.typography.titleMedium)
                        Text("Топ артисты, треки, время прослушивания и Stories", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SpotifyTextSecondary)
            }

            // Offline, Smart Cache, Flight Pack, Wi-Fi Transfer & Vibe Jam
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Офлайн, передача и Vibe Jam", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Умный автокэш онлайн-треков", color = SpotifyTextPrimary)
                        Text("Занято: ${String.format("%.1f", smartCacheSizeMb)} МБ", style = MaterialTheme.typography.labelMedium)
                    }
                    Switch(checked = prefs.smartCacheEnabled, onCheckedChange = onSmartCacheChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onClearSmartCache, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CleaningServices, null, tint = SpotifyTextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Очистить кэш", color = SpotifyTextPrimary)
                    }
                    OutlinedButton(onClick = onOpenTravelPack, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.FlightTakeoff, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("В поездку", color = SpotifyTextPrimary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenWifiTransfer, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Laptop, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Wi-Fi с ПК", color = SpotifyTextPrimary)
                    }
                    OutlinedButton(onClick = onOpenVibeJam, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Group, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Vibe Jam", color = SpotifyTextPrimary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Backup, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Бэкап", color = SpotifyTextPrimary)
                    }
                    OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Restore, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Восстановить", color = SpotifyTextPrimary)
                    }
                }
            }

            // Automation & Hardware Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Автоматизация и жесты", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Режим перемешивания (Умный микс)", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartShuffleMode.entries.forEach { mode ->
                        val active = prefs.smartShuffleMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) SpotifyGreen else Color.White.copy(alpha = 0.08f))
                                .clickable { onSmartShuffleModeChange(mode) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) Color.Black else SpotifyTextPrimary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(prefs.smartShuffleMode.subtitle, style = MaterialTheme.typography.labelMedium, color = SpotifyGreen)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Автозапуск при подключении Bluetooth", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.autoPlayOnBluetooth, onCheckedChange = onAutoBtPlayChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Встряхнуть телефон — следующий трек", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.shakeToSkip, onCheckedChange = onShakeSkipChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Удержание громкости + / – для переключения", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = prefs.volumeLongPressSkip, onCheckedChange = onVolumeSkipChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
            }

            // Recommendation Filters: Hide AI + Blocked Artists
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Фильтры рекомендаций и чартов", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Скрывать ИИ-треки везде", color = SpotifyTextPrimary)
                        Text("Убирает Suno/Udio и ИИ-треки из чартов, Волны и поиска", style = MaterialTheme.typography.labelMedium)
                    }
                    Switch(checked = prefs.hideAiTracks, onCheckedChange = onHideAiTracksChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen))
                }
                if (prefs.blockedArtists.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Block, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(16.dp))
                            Text("Не рекомендуемые артисты (${prefs.blockedArtists.size})", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
                        }
                        androidx.compose.material3.TextButton(onClick = onClearBlockedArtists) {
                            Text("Очистить", color = SpotifyGreen)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        prefs.blockedArtists.sorted().forEach { artist ->
                            FilterChip(
                                selected = true,
                                onClick = { onUnblockArtist(artist) },
                                label = { Text(artist) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Убрать", modifier = Modifier.size(14.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF2E2318),
                                    selectedLabelColor = Color(0xFFFFCC80)
                                )
                            )
                        }
                    }
                } else {
                    Text(
                        "Чтобы скрыть исполнителя, выберите «Не рекомендовать» в меню любого трека.",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyTextSecondary
                    )
                }
            }

            // Audio format
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Формат скачивания треков", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "M4A быстрее качается и лучше сохраняет качество при меньшем размере. MP3 — максимальная совместимость.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("m4a" to "M4A (AAC)", "mp3" to "MP3").forEach { (fmt, label) ->
                        FilterChip(
                            selected = prefs.audioFormat == fmt,
                            onClick = { onAudioFormatChange(fmt) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
            }

            // Library & Downloader
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Медиатека и загрузчик", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onScanDevice,
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isScanning) "Сканирование..." else "Сканировать музыку на телефоне", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onEnrichMetadata,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Подтянуть обложки и авторов", color = SpotifyTextPrimary)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onUpdateYtDlp,
                    enabled = !isUpdatingYtDlp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isUpdatingYtDlp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Обновить движок загрузки (yt-dlp)", color = SpotifyTextPrimary)
                }
            }

            // Telegram Support
            val settingsCtx = LocalContext.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("Обращение в поддержку", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Есть вопрос, ошибка или идея для обновления? Напишите разработчику в Telegram.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpotifyTextSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        settingsCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.SUPPORT_TELEGRAM_URL)))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Написать в Telegram (${AppLinks.SUPPORT_TELEGRAM_HANDLE})", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        settingsCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.DONATE_URL)))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Поддержать автора", color = Color(0xFFF472B6), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text("Добровольная поддержка разработки VibeMusic", style = MaterialTheme.typography.labelSmall, color = SpotifyTextSecondary)
            }

            // About & App Updates
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(SpotifyCard)
                    .padding(16.dp)
            ) {
                Text("О приложении и обновления", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "VibeMusic • Версия $appVersion",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SpotifyTextPrimary
                )
                if (!appUpdateStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = appUpdateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (availableAppUpdate != null) SpotifyGreen else SpotifyTextSecondary
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (availableAppUpdate != null) {
                    Button(
                        onClick = { onInstallAppUpdate(availableAppUpdate) },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Установить ${availableAppUpdate.version}", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedButton(
                    onClick = onCheckAppUpdate,
                    enabled = !isCheckingAppUpdate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCheckingAppUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SpotifyGreen, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = SpotifyTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isCheckingAppUpdate) "Проверка..." else "Проверить обновления", color = SpotifyTextPrimary)
                }
            }
        }
    }
}
