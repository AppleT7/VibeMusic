package com.vibemusic.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.AppLinks
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.player.AmbientSoundState
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.components.findDuplicateTrackGroups
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

private data class StudioTool(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
fun ProfileHubScreen(
    prefs: UserPreferencesState,
    allTracks: List<TrackEntity>,
    favoriteTracks: List<TrackEntity>,
    downloadedTracks: List<TrackEntity>,
    statsSummary: StatsSummary,
    smartCacheSizeMb: Float,
    ambientState: AmbientSoundState,
    onOpenStats: () -> Unit,
    onOpenAmbientMixer: () -> Unit,
    onOpenCustomization: () -> Unit,
    onOpenTravelPack: () -> Unit,
    onOpenWifiTransfer: () -> Unit,
    onOpenVibeJam: () -> Unit,
    onOpenDuplicateCleaner: () -> Unit,
    onEnrichMetadata: () -> Unit,
    onExportBackup: () -> Unit,
    onClearSmartCache: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUploadCommunityTrack: () -> Unit = {},
    account: SocialAccountState = SocialAccountState(),
    friendsCount: Int = 0,
    pendingRequestsCount: Int = 0,
    onOpenAccount: () -> Unit = {},
    onOpenSocialHub: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val totalHours = (statsSummary.totalListenMs / 3_600_000f).coerceAtLeast(0f)
    val rankLabel = when {
        totalHours >= 20f -> "Аудиофил Про"
        totalHours >= 5f -> "Ночной вайбер"
        allTracks.size >= 30 -> "Меломан"
        else -> "Исследователь"
    }
    val duplicateCopyCount = remember(allTracks) {
        findDuplicateTrackGroups(allTracks).sumOf { it.copies.size - 1 }
    }

    val socialSubtitle = when {
        !account.isSignedIn -> "Войдите, чтобы общаться"
        pendingRequestsCount > 0 -> "Новых заявок: $pendingRequestsCount"
        friendsCount > 0 -> "Друзей: $friendsCount • Чат и треки"
        else -> "Музыка и стили в чате"
    }
    val tools = listOf(
        StudioTool("Друзья и чат", socialSubtitle, Icons.AutoMirrored.Filled.Chat, SpotifyGreen, onOpenSocialHub),
        StudioTool("Выложить трек", "В чарт VibeMusic", Icons.Default.CloudUpload, SpotifyGreen, onOpenUploadCommunityTrack),
        StudioTool("Vibe Wrapped", if (account.isSignedIn) "Статистика и итоги" else "Войдите, чтобы смотреть", Icons.Default.BarChart, SpotifyGreen, onOpenStats),
        StudioTool("Фоновые звуки", if (ambientState.isActive) ambientState.type.label else "Дождь, винил, шум", Icons.Default.WaterDrop, Color(0xFF38BDF8), onOpenAmbientMixer),
        StudioTool("Кастомизация", "Темы, плеер, лого", Icons.Default.Palette, Color(0xFFA855F7), onOpenCustomization),
        StudioTool("Пакет в полёт", "Офлайн без сети", Icons.Default.FlightTakeoff, Color(0xFF3B82F6), onOpenTravelPack),
        StudioTool("Wi-Fi с ПК", "Передача без кабеля", Icons.Default.Laptop, Color(0xFF10B981), onOpenWifiTransfer),
        StudioTool("Vibe Jam", "Общая очередь Wi-Fi", Icons.Default.Groups, Color(0xFFEC4899), onOpenVibeJam),
        StudioTool("Дубликаты", if (duplicateCopyCount > 0) "Копий: $duplicateCopyCount" else "Библиотека чиста", Icons.Default.CleaningServices, Color(0xFFF59E0B), onOpenDuplicateCleaner),
        StudioTool("Обложки и теги", "Авто-поиск артворка", Icons.Default.AutoFixHigh, Color(0xFF06B6D4), onEnrichMetadata),
        StudioTool("Бэкап JSON", "Сохранить медиатеку", Icons.Default.Backup, Color(0xFF8B5CF6), onExportBackup),
        StudioTool("Настройки", "Звук, жесты, yt-dlp", Icons.Default.Settings, SpotifyTextPrimary, onOpenSettings)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = SpotifyGreen)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 165.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Профиль и студия", style = MaterialTheme.typography.displaySmall, color = SpotifyTextPrimary)
            }

            // Profile Hero Card
            item {
                VibeGlassCard(
                    cornerRadius = 22.dp,
                    borderAlpha = 0.16f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(SpotifyGreen.copy(alpha = 0.18f), Color.Transparent)
                                )
                            )
                            .clickable(onClick = onOpenAccount)
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val avatarModel = if (account.isSignedIn) {
                                account.avatarUri?.takeIf { it.isNotBlank() } ?: prefs.customLogoUri
                            } else {
                                null
                            }
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen.copy(alpha = 0.2f))
                                    .border(2.dp, SpotifyGreen, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!avatarModel.isNullOrBlank()) {
                                    AsyncImage(
                                        model = avatarModel,
                                        contentDescription = "Аватар",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(30.dp))
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (account.isSignedIn) account.displayName.ifBlank { account.username } else "Гостевой режим",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (account.isSignedIn) {
                                        val idPart = account.publicId.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                        "@${account.username}$idPart"
                                    } else {
                                        "Нажмите, чтобы войти (Почта / Google)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SpotifyGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (account.isSignedIn) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SpotifyGreen)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(rankLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp), color = Color.Black)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.1f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("${statsSummary.streakDays} дн.", style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp), color = SpotifyTextPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        if (account.isSignedIn) {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                HeroKpiItem("Треков", "${allTracks.size}", Modifier.weight(1f))
                                HeroKpiItem("Часов", String.format("%.1f", totalHours), Modifier.weight(1f))
                                HeroKpiItem("Любимых", "${favoriteTracks.size}", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (!account.isSignedIn) {
                item {
                    VibeGlassCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.BarChart, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                Text("Статистика прослушиваний", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            Text(
                                "Войдите в аккаунт, чтобы вести статистику прослушиваний: часы, любимые треки, топ артистов и графики.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SpotifyTextSecondary
                            )
                            Button(
                                onClick = onOpenAccount,
                                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Войти / Регистрация", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Offline & Storage Readiness Card
            item {
                VibeGlassCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Готовность к офлайну", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    text = "Скачано: ${downloadedTracks.size} • Умный кэш: ${String.format("%.1f", smartCacheSizeMb)} МБ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SpotifyTextSecondary
                                )
                            }
                            if (ambientState.isActive) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SpotifyGreen.copy(alpha = 0.2f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(ambientState.type.label, style = MaterialTheme.typography.labelMedium, color = SpotifyGreen)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenTravelPack,
                                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("В полёт", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onClearSmartCache,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Очистить кэш", color = SpotifyTextPrimary)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Все инструменты студии",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = SpotifyTextPrimary
                )
            }

            // 2-Column Studio Tools Grid
            tools.chunked(2).forEach { pair ->
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tool ->
                            VibeGlassCard(
                                modifier = Modifier.weight(1f),
                                cornerRadius = 18.dp,
                                onClick = tool.onClick
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tool.tint.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(tool.icon, contentDescription = null, tint = tool.tint, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SpotifyTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                VibeGlassCard(
                    cornerRadius = 18.dp,
                    onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.SUPPORT_TELEGRAM_URL)))
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF38BDF8).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Обращение в поддержку", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Telegram: ${AppLinks.SUPPORT_TELEGRAM_HANDLE}", style = MaterialTheme.typography.labelMedium, color = Color(0xFF38BDF8))
                        }
                    }
                }
            }

            item {
                VibeGlassCard(
                    cornerRadius = 18.dp,
                    onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.DONATE_URL)))
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF472B6).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFF472B6), modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Поддержать автора", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Добровольная поддержка разработки VibeMusic", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroKpiItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = SpotifyGreen)
        Text(label, style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
    }
}
