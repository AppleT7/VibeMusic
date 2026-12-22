package com.vibemusic.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.DesktopHomeHeaderStyle
import com.vibemusic.desktop.core.DesktopHomeWaveStyle
import com.vibemusic.desktop.core.DesktopHomeShortcutsStyle
import com.vibemusic.desktop.core.DesktopHomeCardsStyle
import com.vibemusic.desktop.core.DesktopHomeLayoutPresets
import com.vibemusic.desktop.core.PlayerLayoutStyle
import com.vibemusic.desktop.core.SeekbarStyle
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.StudioVisualizerColorMode
import com.vibemusic.desktop.core.StudioVisualizerMode
import com.vibemusic.desktop.core.StudioVisualizerPlacement
import com.vibemusic.desktop.core.StudioVisualizerPreset
import com.vibemusic.desktop.core.StudioVisualizerPresets
import com.vibemusic.desktop.core.VibePalette
import com.vibemusic.desktop.core.VisualizerStyle
import com.vibemusic.desktop.core.paletteFor
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

fun copyText(text: String) {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
}

fun openUrl(url: String) {
    runCatching { Desktop.getDesktop().browse(URI(url)) }
}

val SUPPORT_TELEGRAM_URL = "https://t.me/VAYRO012"
val DONATE_URL = "https://boosty.to/vibemusic"

@Composable
fun AccountScreen(c: AppController, pal: VibePalette) {
    val session = c.session
    if (session != null) {
        SignedInAccount(c, pal)
        return
    }
    var mode by remember { mutableIntStateOf(0) } // 0 login, 1 register
    var otpStep by remember { mutableStateOf(false) }
    var otpEmail by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassCard(pal, Modifier.width(640.dp), pal.cardRadius.dp) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Аккаунт VibeMusic", color = pal.textColor, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(
                    "Вход через Google или почту с обязательным кодом подтверждения. Пароль — не короче 6 символов.",
                    color = pal.textColor.copy(alpha = 0.62f), fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == 0 && !otpStep,
                        onClick = { mode = 0; otpStep = false; error = null; info = null },
                        label = { Text("Вход с 2FA") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                    )
                    FilterChip(
                        selected = mode == 1 && !otpStep,
                        onClick = { mode = 1; otpStep = false; error = null; info = null },
                        label = { Text("Регистрация") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                    )
                }


                if (otpStep) {
                    Text("Код подтверждения отправлен на $otpEmail", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { v -> otpCode = v.filter { it.isDigit() }.take(8) },
                        label = { Text("6–8-значный код из письма") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ActionButton(if (c.busy) "Проверяю…" else "Подтвердить", pal, primary = true, enabled = !c.busy && otpCode.length >= 6) {
                            error = null
                            c.verifyLoginOtp(otpEmail, otpCode, isLogin = mode == 0) { err ->
                                if (err != null) error = err else { otpStep = false; otpCode = "" }
                            }
                        }
                        ActionButton("Отправить код ещё раз", pal) { c.resendOtp(otpEmail) }
                        ActionButton("Назад", pal) { otpStep = false; error = null; otpCode = "" }
                    }
                } else if (mode == 0) {
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    ActionButton(if (c.busy) "Проверяю пароль…" else "Войти и получить код 2FA", pal, primary = true, enabled = !c.busy) {
                        error = null; info = null
                        c.loginStart(email.trim(), password) { err ->
                            if (err != null) error = err
                            else {
                                otpEmail = email.trim()
                                otpStep = true
                                info = "Код 2FA отправлен на ${email.trim()}. Проверьте почту и папку «Спам»."
                            }
                        }
                    }
                } else {
                    OutlinedTextField(value = username, onValueChange = { username = it.trim().lowercase() }, label = { Text("Имя пользователя (латиница)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Отображаемое имя") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль (минимум 6 символов)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    ActionButton(if (c.busy) "Регистрирую…" else "Создать аккаунт", pal, primary = true, enabled = !c.busy) {
                        error = null; info = null
                        when {
                            username.length < 3 -> error = "Имя пользователя минимум 3 символа"
                            displayName.trim().length < 2 -> error = "Введите отображаемое имя"
                            password.length < 6 -> error = "Пароль минимум 6 символов"
                            else -> {
                                c.signUp(email.trim(), password, username, displayName.trim()) { res ->
                                    when {
                                        res == null -> Unit
                                        res.startsWith("CONFIRM:") -> {
                                            otpEmail = res.removePrefix("CONFIRM:")
                                            mode = 0
                                            otpStep = true
                                            info = "Аккаунт создан. На почту отправлен код подтверждения."
                                        }
                                        else -> error = res
                                    }
                                }
                            }
                        }
                    }
                    Text("Ваш публичный ID вида VM-XXXXXX создаётся автоматически.", color = pal.textColor.copy(alpha = 0.5f), fontSize = 11.sp)
                }

                if (!otpStep) {
                    ActionButton(
                        if (c.busy) "Открываем Google…" else "Продолжить с Google",
                        pal,
                        enabled = !c.busy
                    ) { c.startGoogleOAuth() }
                }

                info?.let { Text(it, color = pal.accentColor, fontSize = 12.sp) }
                error?.let { Text(it, color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Поддержка в Telegram", pal) { openUrl(SUPPORT_TELEGRAM_URL) }
                    ActionButton("Поддержать автора", pal) { openUrl(DONATE_URL) }
                }
            }
        }
    }
}

@Composable
private fun SignedInAccount(c: AppController, pal: VibePalette) {
    val session = c.session ?: return
    var username by remember(session.userId) { mutableStateOf(session.username) }
    var displayName by remember(session.userId) { mutableStateOf(session.displayName) }
    var bio by remember(session.userId) { mutableStateOf(session.bio) }
    var shareListening by remember(session.userId) { mutableStateOf(session.shareListening) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(session.userId) {
        while (true) {
            c.refreshProfile(silent = true)
            kotlinx.coroutines.delay(30_000)
        }
    }
    LaunchedEffect(session.username, session.displayName, session.bio, session.shareListening) {
        username = session.username
        displayName = session.displayName
        bio = session.bio
        shareListening = session.shareListening
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GlassCard(pal, Modifier.width(720.dp), pal.cardRadius.dp) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Artwork(session.avatarUrl, 78.dp, pal = pal, cornerRadius = 39.dp)
                        ActionButton("Изменить фото", pal) {
                            chooseFileDialog("Выберите аватар VibeMusic", listOf("png", "jpg", "jpeg", "bmp", "gif"))
                                ?.let { c.uploadAvatar(it) }
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session.displayName, color = pal.textColor, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        Text("@${session.username} • ${session.email}", color = pal.textColor.copy(alpha = 0.62f), fontSize = 12.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PillBadge("Уникальный ID: ${session.publicId.ifBlank { "VM------" }}", pal.accentColor)
                            PillBadge(
                                when (session.role) {
                                    "verified_artist" -> "✓ Подтверждённый артист"
                                    "moderator" -> "Модератор"
                                    "admin" -> "Администратор"
                                    else -> "Пользователь"
                                },
                                if (session.role == "user") Color(0xFF93C5FD) else pal.accentColor
                            )
                        }
                        if (session.verifiedArtistName.isNotBlank()) {
                            Text("Подтверждённый псевдоним: ${session.verifiedArtistName}", color = pal.accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActionButton("Копировать ID", pal) {
                            copyText(session.publicId)
                            c.notify("ID скопирован: ${session.publicId}")
                        }
                        ActionButton("Обновить профиль", pal) { c.refreshProfile() }
                    }
                }
                Text(
                    "Аккаунт защищён кодом подтверждения с почты при каждом входе. Публикации под именами известных артистов блокируются автоматически.",
                    color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp
                )
                Spacer(Modifier.height(4.dp))
                SectionTitle("Редактирование профиля", pal)
                OutlinedTextField(value = username, onValueChange = { username = it.trim().lowercase() }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Отображаемое имя") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("О себе") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = shareListening,
                        onCheckedChange = { shareListening = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = pal.accentColor)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Показывать друзьям, что я слушаю", color = pal.textColor, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Сохранить профиль", pal, primary = true) {
                        c.updateProfile(displayName.trim(), bio.trim(), username.trim(), shareListening)
                    }
                    ActionButton("Друзья и чат", pal) { c.navigate("social") }
                    ActionButton("Выложить трек", pal) { c.navigate("community") }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        GlassCard(pal, Modifier.width(720.dp), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Безопасность и поддержка", pal)
                Text("Вход: Google OAuth или почта + пароль и код подтверждения.\nОдин аккаунт VibeMusic работает на всех платформах.\nУдаление аккаунта безвозвратно удаляет профиль и данные.", color = pal.textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionButton("Telegram @VAYRO012", pal) { openUrl(SUPPORT_TELEGRAM_URL) }
                    ActionButton("Поддержать автора", pal) { openUrl(DONATE_URL) }
                    ActionButton("Выйти из аккаунта", pal) { c.logout() }
                    ActionButton("Удалить аккаунт", pal) { confirmDelete = true }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Удалить аккаунт навсегда?") },
            text = { Text("Будут удалены профиль, друзья, сообщения и привязки. Это действие необратимо.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; c.deleteAccount() }) {
                    Text("Удалить навсегда", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun SettingsScreen(c: AppController, pal: VibePalette) {
    var downloadDir by remember { mutableStateOf(c.settings.downloadDir) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Аудио и папки", pal)
                val st = c.audio.state.value
                Text(
                    "Воспроизведение: ${if (c.audio.isAvailable) "готово" else "недоступно"} • MP3, M4A, FLAC, WAV, AAC, OGG • 10-полосный эквалайзер",
                    color = pal.textColor.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
                Text("Папка загрузок: $downloadDir", color = pal.textColor.copy(alpha = 0.75f), fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionButton("Выбрать папку загрузок", pal) {
                        chooseDirectoryDialog()?.let {
                            downloadDir = it
                            c.updateSettings { s -> s.copy(downloadDir = it) }
                            c.notify("Папка загрузок: $it")
                        }
                    }
                    ActionButton("Добавить музыкальную папку", pal) {
                        c.pickAndScanFolder { chooseDirectoryDialog() }
                    }
                    ActionButton("Сканировать библиотеку", pal) { c.scanLibrary() }
                    ActionButton("+ Исключить папку", pal) {
                        chooseDirectoryDialog()?.let { c.addExcludedFolder(it) }
                    }
                    if (c.settings.hiddenTrackPaths.isNotEmpty()) {
                        ActionButton("Показать скрытые (${c.settings.hiddenTrackPaths.size})", pal) {
                            c.clearHiddenTracks()
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Исключать папки битов, китов, сэмплов и DAW (FL Studio, стемы, SFX)",
                        color = pal.textColor.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = c.settings.excludeProductionFolders,
                        onCheckedChange = { c.setExcludeProductionFolders(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = pal.accentColor
                        )
                    )
                }
                if (c.settings.excludedFolders.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        c.settings.excludedFolders.forEach { folder ->
                            FilterChip(
                                selected = false,
                                onClick = { c.removeExcludedFolder(folder) },
                                label = { Text("${java.io.File(folder).name} ×", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Фильтр коротких звуков (сэмплы, FX, лупы)",
                    color = pal.textColor.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0 to "Все файлы",
                        30 to "От 30 сек",
                        35 to "От 35 сек",
                        45 to "От 45 сек",
                        60 to "От 60 сек"
                    ).forEach { (sec, label) ->
                        FilterChip(
                            selected = c.settings.minTrackDurationSec == sec,
                            onClick = { c.setMinTrackDurationSec(sec) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pal.accentColor,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
                Text("Музыкальные папки: ${c.settings.musicFolders.joinToString(" • ").ifBlank { "не выбраны" }}", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                if (st.error != null) Text(st.error, color = Color(0xFFF87171), fontSize = 12.sp)
            }
        }

        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Внешний вид и поддержка", pal)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Оформление и темы", pal, primary = true) { c.navigate("custom") }
                    ActionButton("Telegram @VAYRO012", pal) { openUrl(SUPPORT_TELEGRAM_URL) }
                    ActionButton("Поддержать автора", pal) { openUrl(DONATE_URL) }
                }
            }
        }

        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("О приложении и обновления", pal)
                Text(
                    "VibeMusic Desktop • Версия ${AppBuildInfo.version}",
                    color = pal.textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                c.updateCheckMessage?.let { msg ->
                    Text(
                        msg,
                        color = if (c.updateInfo != null) pal.accentColor else pal.textColor.copy(alpha = 0.65f),
                        fontSize = 11.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        if (c.isCheckingUpdates) "Проверка…" else "Проверить обновления",
                        pal,
                        enabled = !c.isCheckingUpdates
                    ) {
                        c.checkForUpdates(manual = true)
                    }
                    c.updateInfo?.let { update ->
                        ActionButton(
                            if (c.updateBusy) "Загрузка…" else "Установить ${update.version}",
                            pal,
                            primary = true,
                            enabled = !c.updateBusy
                        ) {
                            c.downloadAndInstallUpdate()
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun VisualizerStudioSection(c: AppController, pal: VibePalette) {
    val config = c.visualizerConfig
    val userPresets = c.visualizerPresets
    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StudioVisualizerPreset?>(null) }
    var selectedGradientColor by remember { mutableStateOf(false) }
    val swatches = listOf(
        0xFF1ED760L, 0xFFFF5500L, 0xFFFFCC00L, 0xFFFA243CL,
        0xFFA238FFL, 0xFF38BDF8L, 0xFFEC4899L, 0xFFFFFFFFL,
        0xFFF97316L, 0xFF22C55EL, 0xFF6366F1L, 0xFFF43F5EL
    )

    GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Студия визуализатора", pal)
                ActionButton("Сохранить пресет", pal, onClick = { showSaveDialog = true })
            }
            Box(
                Modifier.fillMaxWidth().height(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D0F14))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (config.mode == StudioVisualizerMode.OFF.name) {
                    Text("Визуализатор выключен", color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp)
                } else {
                    StudioVisualizerCanvas(config, pal, isPlaying = true, modifier = Modifier.fillMaxSize(), coverSource = c.audio.state.value.currentArtwork)
                }
            }

            Text("Встроенные и мои пресеты", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (StudioVisualizerPresets.builtIns + userPresets).forEach { preset ->
                    FilterChip(
                        selected = preset.config.normalized() == config.normalized(),
                        onClick = { c.applyVisualizerConfig(preset.config) },
                        label = { Text(preset.name, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = pal.accentColor,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            if (userPresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    userPresets.forEach { preset ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pal.cardColor).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(preset.config.primaryHex)))
                            Spacer(Modifier.width(8.dp))
                            Text(preset.name, color = pal.textColor, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { renameTarget = preset }) { Text("Переименовать", color = pal.accentColor, fontSize = 11.sp) }
                            TextButton(onClick = { c.deleteVisualizerPreset(preset.id) }) { Text("Удалить", color = Color(0xFFFF7777), fontSize = 11.sp) }
                        }
                    }
                }
            }

            Text("Режим отображения", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                StudioVisualizerMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.mode == mode.name,
                        onClick = { c.applyVisualizerConfig(config.copy(mode = mode.name)) },
                        label = { Text(mode.name.replace('_', ' '), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                    )
                }
            }

            Text("Размещение визуализатора", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                StudioVisualizerPlacement.entries.forEach { placement ->
                    FilterChip(
                        selected = config.placement == placement.name,
                        onClick = { c.applyVisualizerConfig(config.copy(placement = placement.name)) },
                        label = {
                            Text(when (placement) {
                                StudioVisualizerPlacement.BELOW_COVER -> "Под обложкой"
                                StudioVisualizerPlacement.BEHIND_COVER -> "За обложкой"
                                StudioVisualizerPlacement.FULL_BACKGROUND -> "На весь фон"
                                StudioVisualizerPlacement.AROUND_COVER -> "Вокруг обложки"
                            }, fontSize = 11.sp)
                        },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                    )
                }
            }

            Text("Цветовая схема", color = pal.textColor.copy(alpha = 0.68f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                StudioVisualizerColorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.colorMode == mode.name,
                        onClick = {
                            selectedGradientColor = false
                            c.applyVisualizerConfig(config.copy(colorMode = mode.name))
                        },
                        label = { Text(when (mode) {
                            StudioVisualizerColorMode.ACCENT -> "Акцент"
                            StudioVisualizerColorMode.COVER -> "Обложка"
                            StudioVisualizerColorMode.GRADIENT -> "Градиент"
                            StudioVisualizerColorMode.WHITE -> "Белый"
                            StudioVisualizerColorMode.CUSTOM -> "Свой цвет"
                            StudioVisualizerColorMode.RAINBOW -> "Радуга"
                        }, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                    )
                }
            }

            if (config.colorMode == StudioVisualizerColorMode.CUSTOM.name || config.colorMode == StudioVisualizerColorMode.GRADIENT.name) {
                if (config.colorMode == StudioVisualizerColorMode.GRADIENT.name) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !selectedGradientColor, onClick = { selectedGradientColor = false }, label = { Text("Первый цвет", fontSize = 11.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black))
                        FilterChip(selected = selectedGradientColor, onClick = { selectedGradientColor = true }, label = { Text("Второй цвет", fontSize = 11.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black))
                    }
                }
                val editingSecondary = config.colorMode == StudioVisualizerColorMode.GRADIENT.name && selectedGradientColor
                val hex = if (editingSecondary) config.secondaryHex else config.primaryHex
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    swatches.forEach { swatch ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(swatch))
                                .border(if ((hex and 0xFFFFFFL) == (swatch and 0xFFFFFFL)) 2.dp else 1.dp, if ((hex and 0xFFFFFFL) == (swatch and 0xFFFFFFL)) Color.White else Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable {
                                    c.applyVisualizerConfig(if (editingSecondary) config.copy(secondaryHex = swatch) else config.copy(primaryHex = swatch))
                                }
                        )
                    }
                }
                val red = ((hex shr 16) and 0xFF).toInt()
                val green = ((hex shr 8) and 0xFF).toInt()
                val blue = (hex and 0xFF).toInt()
                fun changeRgb(r: Int = red, g: Int = green, b: Int = blue) {
                    val value = 0xFF000000L or (r.coerceIn(0, 255).toLong() shl 16) or
                        (g.coerceIn(0, 255).toLong() shl 8) or b.coerceIn(0, 255).toLong()
                    c.applyVisualizerConfig(if (editingSecondary) config.copy(secondaryHex = value) else config.copy(primaryHex = value))
                }
                SliderRow("Красный: $red", pal) { Slider(value = red.toFloat(), onValueChange = { changeRgb(r = it.toInt()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color(0xFFFF5A5F), activeTrackColor = Color(0xFFFF5A5F))) }
                SliderRow("Зелёный: $green", pal) { Slider(value = green.toFloat(), onValueChange = { changeRgb(g = it.toInt()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color(0xFF22C55E), activeTrackColor = Color(0xFF22C55E))) }
                SliderRow("Синий: $blue", pal) { Slider(value = blue.toFloat(), onValueChange = { changeRgb(b = it.toInt()) }, valueRange = 0f..255f, colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))) }
            }

            VisualizerSettingSlider("Количество элементов: ${config.barCount}", config.barCount.toFloat(), 12f..64f, pal) { c.applyVisualizerConfig(config.copy(barCount = it.toInt())) }
            VisualizerSettingSlider("Чувствительность", config.sensitivity, 0.4f..2.5f, pal) { c.applyVisualizerConfig(config.copy(sensitivity = it)) }
            VisualizerSettingSlider("Сглаживание", config.smoothing, 0f..0.92f, pal) { c.applyVisualizerConfig(config.copy(smoothing = it)) }
            VisualizerSettingSlider("Толщина", config.thicknessDp, 1.5f..8f, pal) { c.applyVisualizerConfig(config.copy(thicknessDp = it)) }
            VisualizerSettingSlider("Скругление", config.cornerRadiusDp, 0f..10f, pal) { c.applyVisualizerConfig(config.copy(cornerRadiusDp = it)) }
            VisualizerSettingSlider("Прозрачность", config.opacity, 0.18f..1f, pal) { c.applyVisualizerConfig(config.copy(opacity = it)) }
            VisualizerSettingSlider("Усиление баса", config.bassBoost, 0f..2f, pal) { c.applyVisualizerConfig(config.copy(bassBoost = it)) }
            VisualizerSettingSlider("Высота визуализатора: ${config.heightDp} dp", config.heightDp.toFloat(), 36f..220f, pal) {
                c.applyVisualizerConfig(config.copy(heightDp = it.toInt()))
            }
            VisualizerSettingSlider("Интенсивность свечения", config.glowIntensity, 0f..1f, pal) {
                c.applyVisualizerConfig(config.copy(glowIntensity = it))
            }
            VisualizerSettingSlider("Зазор между полосами: ${"%.1f".format(config.barGapDp)} dp", config.barGapDp, 0f..8f, pal) {
                c.applyVisualizerConfig(config.copy(barGapDp = it))
            }

            @Composable
            fun studioToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = pal.textColor, fontSize = 13.sp)
                    Switch(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = pal.accentColor)
                    )
                }
            }
            studioToggle("Зеркальное отражение", config.mirrorReflection) { c.applyVisualizerConfig(config.copy(mirrorReflection = it)) }
            studioToggle("Симметричный спектр", config.symmetric) { c.applyVisualizerConfig(config.copy(symmetric = it)) }
            studioToggle("Маркеры пиков", config.peakCaps) { c.applyVisualizerConfig(config.copy(peakCaps = it)) }
            studioToggle("Автоусиление", config.autoGain) { c.applyVisualizerConfig(config.copy(autoGain = it)) }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Сохранить пресет визуализатора") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { c.saveVisualizerPreset(name); showSaveDialog = false }) { Text("Сохранить", color = pal.accentColor) }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Отмена", color = pal.textColor.copy(alpha = 0.7f)) } }
        )
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Переименовать пресет") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { c.renameVisualizerPreset(target.id, name); renameTarget = null }) { Text("Сохранить", color = pal.accentColor) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Отмена", color = pal.textColor.copy(alpha = 0.7f)) } }
        )
    }
}

private fun parseHexColor(raw: String): Long? {
    val hex = raw.trim().removePrefix("#")
    return runCatching {
        when (hex.length) {
            6 -> 0xFF000000L or hex.toLong(16)
            8 -> hex.toLong(16)
            else -> null
        }
    }.getOrNull()
}

@Composable
fun CustomizationScreen(c: AppController, pal: VibePalette) {
    var accentHexText by remember(pal.accent) { mutableStateOf("#%06X".format(pal.accent and 0xFFFFFF)) }
    var bgHexText by remember(pal.bg) { mutableStateOf("#%06X".format(pal.bg and 0xFFFFFF)) }
    var bands by remember { mutableStateOf(c.settings.eqBands) }
    var themeName by remember { mutableStateOf("") }
    var exported by remember { mutableStateOf("") }
    var importInput by remember { mutableStateOf("") }

    val accentSwatches = listOf(
        0xFF1ED760L, 0xFFA855F7L, 0xFF3B82F6L, 0xFFEF4444L, 0xFFF97316L,
        0xFFEC4899L, 0xFFFACC15L, 0xFF06B6D4L, 0xFFFFFFFFL, 0xFFFFCC00L
    )
    val bgSwatches = listOf(
        0xFF121212L, 0xFF000000L, 0xFF0B1120L, 0xFF160D1CL,
        0xFF181512L, 0xFF091410L, 0xFF1A0B0EL, 0xFF23272EL
    )
    val eqFreqs = listOf("60", "170", "310", "600", "1k", "3k", "6k", "12k", "14k", "16k")

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Presets
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Темы оформления", pal)
                    ActionButton("Сбросить стиль", pal) { c.resetStyle() }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShellPreset.entries.forEach { preset ->
                        val p = paletteFor(preset)
                        val active = c.palette.preset == preset
                        Column(
                            modifier = Modifier
                                .width(176.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.bgColor)
                                .border(if (active) 2.dp else 1.dp, if (active) p.accentColor else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                .clickable { c.applyShell(preset) }
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(20.dp).clip(CircleShape).background(p.accentColor))
                                Spacer(Modifier.width(8.dp))
                                Text(preset.label, color = p.textColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(7.dp)).background(p.cardColor))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(p.surfaceColor)) {
                                Box(Modifier.fillMaxWidth(0.62f).height(5.dp).clip(CircleShape).background(p.accentColor))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(preset.subtitle, color = p.textColor.copy(alpha = 0.6f), fontSize = 10.sp)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                SectionTitle("Мои оформления", pal)
                var savedPresetName by remember { mutableStateOf("") }
                var renamingPresetId by remember { mutableStateOf<String?>(null) }
                var renamingPresetName by remember { mutableStateOf("") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = savedPresetName,
                        onValueChange = { savedPresetName = it },
                        label = { Text("Название оформления") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ActionButton("Сохранить текущее", pal, primary = true) {
                        c.saveCurrentThemePreset(savedPresetName.ifBlank { pal.preset.label })
                        savedPresetName = ""
                    }
                }
                val savedList = c.savedThemePresets
                if (savedList.isEmpty()) {
                    Text("Сохраните свои настройки цветов, раскладки главной и визуализатора.", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
                } else {
                    savedList.forEach { preset ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (renamingPresetId == preset.id) {
                                OutlinedTextField(
                                    value = renamingPresetName,
                                    onValueChange = { renamingPresetName = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                ActionButton("ОК", pal, primary = true) {
                                    c.renameSavedThemePreset(preset.id, renamingPresetName)
                                    renamingPresetId = null
                                }
                                ActionButton("Отмена", pal) { renamingPresetId = null }
                            } else {
                                Text(preset.name, color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ActionButton("Применить", pal, primary = true) { c.applySavedThemePreset(preset) }
                                ActionButton("Имя", pal) {
                                    renamingPresetId = preset.id
                                    renamingPresetName = preset.name
                                }
                                ActionButton("Копия", pal) { c.duplicateSavedThemePreset(preset.id) }
                                ActionButton("Удалить", pal) { c.deleteSavedThemePreset(preset.id) }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                SectionTitle("Конструктор главной страницы", pal)
                Text(
                    "Выберите расположение элементов и настройте порядок восьми разделов.",
                    color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DesktopHomeHeaderStyle.entries.forEach { style ->
                        FilterChip(
                            selected = c.homeLayoutConfig.headerStyle == style,
                            onClick = { c.updateHomeLayout(c.homeLayoutConfig.copy(headerStyle = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Text("Вид раздела «Моя волна»", color = pal.textColor.copy(alpha = 0.65f), fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DesktopHomeWaveStyle.entries.forEach { style ->
                        FilterChip(
                            selected = c.homeLayoutConfig.waveStyle == style,
                            onClick = { c.updateHomeLayout(c.homeLayoutConfig.copy(waveStyle = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Text("Быстрый доступ", color = pal.textColor.copy(alpha = 0.65f), fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DesktopHomeShortcutsStyle.entries.forEach { style ->
                        FilterChip(
                            selected = c.homeLayoutConfig.shortcutsStyle == style,
                            onClick = { c.updateHomeLayout(c.homeLayoutConfig.copy(shortcutsStyle = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Text("Вид карточек", color = pal.textColor.copy(alpha = 0.65f), fontSize = 11.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    DesktopHomeCardsStyle.entries.forEach { style ->
                        FilterChip(
                            selected = c.homeLayoutConfig.cardsStyle == style,
                            onClick = { c.updateHomeLayout(c.homeLayoutConfig.copy(cardsStyle = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Порядок и видимость разделов", color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    ActionButton("Вернуть расположение темы", pal) {
                        c.updateHomeLayout(DesktopHomeLayoutPresets.forStylePreset(pal.preset))
                    }
                }
                c.homeLayoutConfig.sectionOrder.forEachIndexed { index, section ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(section.label, color = pal.textColor, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ActionButton("↑", pal, enabled = index > 0) {
                            c.updateHomeLayout(c.homeLayoutConfig.moveSectionUp(section))
                        }
                        ActionButton("↓", pal, enabled = index < c.homeLayoutConfig.sectionOrder.lastIndex) {
                            c.updateHomeLayout(c.homeLayoutConfig.moveSectionDown(section))
                        }
                        Switch(
                            checked = c.homeLayoutConfig.isVisible(section),
                            onCheckedChange = { visible ->
                                c.updateHomeLayout(c.homeLayoutConfig.withSectionVisible(section, visible))
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = pal.accentColor)
                        )
                    }
                }

            }
        }

        // Colors and geometry
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Цвета и геометрия", pal)
                Text("Акцент", color = pal.textColor.copy(alpha = 0.62f), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    accentSwatches.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .border(if (pal.accent == color) 2.dp else 1.dp, if (pal.accent == color) Color.White else Color.White.copy(alpha = 0.2f), CircleShape)
                                .clickable { c.applyPalette(pal.copy(accent = color)) }
                        )
                    }
                    OutlinedTextField(value = accentHexText, onValueChange = { accentHexText = it }, label = { Text("#hex акцента") }, modifier = Modifier.width(140.dp), singleLine = true)
                    ActionButton("Применить", pal) {
                        parseHexColor(accentHexText)?.let { c.applyPalette(pal.copy(accent = it)) } ?: c.notify("Введите #RRGGBB", true)
                    }
                }
                Text("Фон", color = pal.textColor.copy(alpha = 0.62f), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    bgSwatches.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(color))
                                .border(if (pal.bg == color) 2.dp else 1.dp, if (pal.bg == color) pal.accentColor else Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .clickable {
                                    val surface = lerpColor(color, 0xFFFFFFFFL, 0.06f)
                                    val card = lerpColor(color, 0xFFFFFFFFL, 0.12f)
                                    c.applyPalette(pal.copy(bg = color, surface = surface, card = card))
                                }
                        )
                    }
                    OutlinedTextField(value = bgHexText, onValueChange = { bgHexText = it }, label = { Text("#hex фона") }, modifier = Modifier.width(140.dp), singleLine = true)
                    ActionButton("Применить фон", pal) {
                        parseHexColor(bgHexText)?.let { color ->
                            c.applyPalette(pal.copy(
                                bg = color,
                                surface = lerpColor(color, 0xFFFFFFFFL, 0.06f),
                                card = lerpColor(color, 0xFFFFFFFFL, 0.12f)
                            ))
                        } ?: c.notify("Введите #RRGGBB", true)
                    }
                }
                SliderRow("Скругление элементов: ${pal.radius}dp", pal) {
                    Slider(
                        value = pal.radius.toFloat(),
                        onValueChange = { c.applyPalette(pal.copy(radius = it.toInt())) },
                        valueRange = 0f..28f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                }
                SliderRow("Скругление карточек: ${pal.cardRadius}dp", pal) {
                    Slider(
                        value = pal.cardRadius.toFloat(),
                        onValueChange = { c.applyPalette(pal.copy(cardRadius = it.toInt())) },
                        valueRange = 0f..28f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                }
                SliderRow("Масштаб шрифта: ${"%.2f".format(pal.fontScale)}x", pal) {
                    Slider(
                        value = pal.fontScale,
                        onValueChange = { c.applyPalette(pal.copy(fontScale = it)) },
                        valueRange = 0.85f..1.25f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                }
                SliderRow("Масштаб кнопки Play: ${"%.2f".format(pal.buttonScale)}x", pal) {
                    Slider(
                        value = pal.buttonScale,
                        onValueChange = { c.applyPalette(pal.copy(buttonScale = it)) },
                        valueRange = 0.75f..1.35f,
                        colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
                    )
                }
            }
        }

        // Player modes
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Экран плеера и полоса перемотки", pal)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerLayoutStyle.entries.forEach { style ->
                        FilterChip(
                            selected = pal.playerLayout == style,
                            onClick = { c.applyPalette(pal.copy(playerLayout = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                ActionButton("Открыть редактор HUD", pal, primary = pal.playerLayout == PlayerLayoutStyle.CUSTOM_HUD) {
                    c.showHudEditor = true
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeekbarStyle.entries.forEach { style ->
                        FilterChip(
                            selected = pal.seekbar == style,
                            onClick = { c.applyPalette(pal.copy(seekbar = style)) },
                            label = { Text(style.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Кнопки плеера", color = pal.textColor.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                val availableDock = listOf(
                    "LYRICS" to "Текст",
                    "SPEED" to "Скорость",
                    "EQUALIZER" to "Эквалайзер",
                    "SLEEP" to "Таймер сна",
                    "AMBIENT" to "Фоновые звуки",
                    "DOWNLOAD" to "Скачать",
                    "QUEUE" to "Очередь"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    availableDock.forEach { (id, label) ->
                        val enabled = id in pal.dockActions
                        FilterChip(
                            selected = enabled,
                            onClick = {
                                val next = if (enabled) pal.dockActions.filterNot { it == id } else pal.dockActions + id
                                c.updateDockActions(next)
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = pal.accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
            }
        }


        // Declarative Desktop visualizer studio, shared by the large preview and mini-player.
        VisualizerStudioSection(c, pal)

        // Equalizer (FL Studio / Yandex Music Parametric Curve)
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        SectionTitle("Эквалайзер", pal)
                        Text(
                            "10-полосный параметрический график • изменения применяются сразу",
                            color = pal.textColor.copy(alpha = 0.56f),
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = c.settings.eqEnabled,
                        onCheckedChange = { c.applyEq(bands, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = pal.accentColor)
                    )
                }
                // The shared profile curves use 31–16000 Hz. VLC has fixed
                // centres at 60, 170, 310, 600, 1000, 3000, 6000, 12000,
                // 14000 and 16000 Hz, so these values are log-frequency
                // interpolations of the same target curves used by PWA/iOS.
                val presets = mapOf(
                    "Ровный" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                    "Бас" to listOf(4f, 2.1f, 0.7f, 0f, 0f, 0f, 0.6f, 1f, 1f, 1f),
                    "Меньше баса" to listOf(-4f, -2.1f, -0.7f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                    "Вокал" to listOf(-1f, 0.9f, 2.6f, 4f, 4f, 0.8f, -0.6f, -1.6f, -1.8f, -2f),
                    "Рок" to listOf(3f, -1.9f, -2.4f, -0.2f, 2f, 4f, 2.8f, 2f, 2f, 2f),
                    "Высокие" to listOf(-1f, -0.6f, 0f, 0.3f, 1f, 2.6f, 3.6f, 4.6f, 4.8f, 5f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    presets.forEach { (name, values) ->
                        val isMatch = values.indices.all { i -> abs(bands.getOrElse(i) { 0f } - values[i]) < 0.08f }
                        FilterChip(
                            selected = isMatch && c.settings.eqEnabled,
                            onClick = {
                                bands = values
                                c.applyEq(values, true)
                            },
                            label = { Text(name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pal.accentColor,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
                DesktopParametricEqCurveEditor(
                    bands = bands,
                    freqs = eqFreqs,
                    enabled = c.settings.eqEnabled,
                    pal = pal,
                    onBandChange = { idx, value ->
                        val next = List(10) { i -> if (i == idx) value else bands.getOrElse(i) { 0f } }
                        bands = next
                        c.applyEq(next, true)
                    },
                    onResetFlat = {
                        val flat = List(10) { 0f }
                        bands = flat
                        c.applyEq(flat, c.settings.eqEnabled)
                    }
                )
            }
        }

        // VM2 export/import
        GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Экспорт / импорт темы VM2: (совместимо с Android, iOS, PWA)", pal)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = themeName, onValueChange = { themeName = it }, label = { Text("Название темы") }, modifier = Modifier.weight(1f), singleLine = true)
                    ActionButton("Экспортировать VM2", pal, primary = true) {
                        exported = c.exportVm2(themeName)
                        c.notify("Код VM2 сформирован (включая HUD-раскладки при наличии)")
                    }
                }
                if (exported.isNotBlank()) {
                    OutlinedTextField(value = exported, onValueChange = {}, modifier = Modifier.fillMaxWidth(), maxLines = 4, label = { Text("Готовый код VM2: (можно отправить в чат)") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Копировать VM2", pal) { copyText(exported); c.notify("VM2 скопирован в буфер") }
                        ActionButton("Открыть чат с друзьями", pal) { c.navigate("social") }
                        ActionButton("Скрыть", pal) { exported = "" }
                    }
                }
                Text("Вставьте VM2:/VM1: код или JSON темы для импорта:", color = pal.textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                OutlinedTextField(value = importInput, onValueChange = { importInput = it }, modifier = Modifier.fillMaxWidth().height(90.dp), placeholder = { Text("VM2:... или JSON") })
                ActionButton("Импортировать тему", pal, enabled = importInput.isNotBlank()) {
                    c.importVm2(importInput)
                }
            }
        }
    }
}

@Composable
private fun VisualizerSettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    pal: VibePalette,
    onValueChange: (Float) -> Unit
) {
    SliderRow(label, pal) {
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = pal.accentColor, activeTrackColor = pal.accentColor)
        )
    }
}

@Composable
private fun SliderRow(label: String, pal: VibePalette, content: @Composable () -> Unit) {
    Column {
        Text(label, color = pal.textColor.copy(alpha = 0.72f), fontSize = 12.sp)
        content()
    }
}

private fun lerpColor(base: Long, toward: Long, fraction: Float): Long {
    val a0 = ((base shr 24) and 0xFF).toInt()
    val r0 = ((base shr 16) and 0xFF).toInt()
    val g0 = ((base shr 8) and 0xFF).toInt()
    val b0 = (base and 0xFF).toInt()
    val r1 = ((toward shr 16) and 0xFF).toInt()
    val g1 = ((toward shr 8) and 0xFF).toInt()
    val b1 = (toward and 0xFF).toInt()
    val r = (r0 + (r1 - r0) * fraction).toInt().coerceIn(0, 255)
    val g = (g0 + (g1 - g0) * fraction).toInt().coerceIn(0, 255)
    val b = (b0 + (b1 - b0) * fraction).toInt().coerceIn(0, 255)
    return (a0.toLong() shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
}

@Composable
private fun DesktopParametricEqCurveEditor(
    bands: List<Float>,
    freqs: List<String>,
    enabled: Boolean,
    pal: VibePalette,
    onBandChange: (Int, Float) -> Unit,
    onResetFlat: () -> Unit
) {
    if (freqs.isEmpty()) return
    var activeIdx by remember { mutableIntStateOf(-1) }
    val latestBands by rememberUpdatedState(bands)
    val latestOnChange by rememberUpdatedState(onBandChange)
    val textMeasurer = rememberTextMeasurer()

    val nodeColors = listOf(
        Color(0xFFFF4D6D),
        Color(0xFFFF7B3D),
        Color(0xFFFFB703),
        Color(0xFFD4E157),
        Color(0xFF1ED760),
        Color(0xFF2DD4BF),
        Color(0xFF38BDF8),
        Color(0xFF60A5FA),
        Color(0xFFA855F7),
        Color(0xFFEC4899)
    )

    val curveColor = if (enabled) pal.accentColor else Color(0xFF64748B)
    val activeReadout = if (activeIdx in freqs.indices) {
        val label = freqs[activeIdx].let { if (it.endsWith("k")) "${it}Hz" else "$it Гц" }
        "%s • %+.1f дБ".format(label, bands.getOrElse(activeIdx) { 0f })
    } else if (!enabled) {
        "Выключен • потяните любую точку, чтобы включить"
    } else {
        "Потяните точки или проведите линию по графику"
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = activeReadout,
                color = if (activeIdx >= 0 && enabled) pal.accentColor else pal.textColor.copy(alpha = 0.68f),
                fontSize = 12.sp,
                fontWeight = if (activeIdx >= 0) FontWeight.SemiBold else FontWeight.Normal
            )
            TextButton(onClick = onResetFlat) {
                Text("Сброс 0 дБ", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        val axisStyle = remember {
            TextStyle(color = Color(0xAA94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        val freqStyle = remember {
            TextStyle(color = Color(0xCCCBD5E1), fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        val nodeNumStyle = remember {
            TextStyle(color = Color(0xFF0A0D12), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
        val dbBadgeStyle = remember {
            TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF11151E), Color(0xFF0B0E14))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                .pointerInput(freqs.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()

                        val padLeft = 42.dp.toPx()
                        val padRight = 24.dp.toPx()
                        val padTop = 28.dp.toPx()
                        val padBot = 30.dp.toPx()
                        val usableW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                        val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)
                        val stepX = if (freqs.size > 1) usableW / (freqs.size - 1) else 0f

                        fun applyAt(pos: Offset) {
                            val idx = if (freqs.size <= 1 || stepX <= 0f) 0
                            else (((pos.x - padLeft) / stepX).roundToInt()).coerceIn(0, freqs.lastIndex)
                            activeIdx = idx
                            val frac = ((pos.y - padTop) / usableH).coerceIn(0f, 1f)
                            var db = 12f - frac * 24f
                            if (abs(db) <= 0.45f) db = 0f
                            val rounded = ((db * 10f).roundToInt() / 10f).coerceIn(-12f, 12f)
                            if (abs(latestBands.getOrElse(idx) { 0f } - rounded) >= 0.05f || !enabled) {
                                latestOnChange(idx, rounded)
                            }
                        }

                        applyAt(down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                change.consume()
                                activeIdx = -1
                                break
                            }
                            change.consume()
                            applyAt(change.position)
                        }
                    }
                }
        ) {
            val padLeft = 42.dp.toPx()
            val padRight = 24.dp.toPx()
            val padTop = 28.dp.toPx()
            val padBot = 30.dp.toPx()
            val usableW = (size.width - padLeft - padRight).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)
            val zeroY = padTop + usableH * 0.5f

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            val dbMarks = listOf(12f to "+12", 6f to "+6", 0f to "0", -6f to "-6", -12f to "-12")
            dbMarks.forEach { (dbVal, label) ->
                val y = padTop + ((12f - dbVal) / 24f) * usableH
                val isZero = dbVal == 0f
                drawLine(
                    color = if (isZero) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f),
                    start = Offset(padLeft - 6.dp.toPx(), y),
                    end = Offset(size.width - 12.dp.toPx(), y),
                    strokeWidth = if (isZero) 1.5.dp.toPx() else 1.dp.toPx(),
                    pathEffect = if (isZero) null else dash
                )
                val layout = textMeasurer.measure(label, axisStyle)
                drawText(
                    layout,
                    topLeft = Offset(
                        (padLeft - 10.dp.toPx() - layout.size.width).coerceAtLeast(4.dp.toPx()),
                        y - layout.size.height / 2f
                    )
                )
            }

            val pts = freqs.indices.map { idx ->
                val x = if (freqs.size == 1) padLeft + usableW / 2f
                else padLeft + idx * (usableW / (freqs.size - 1))
                val valDb = bands.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
                val y = padTop + ((12f - valDb) / 24f) * usableH
                Offset(x, y)
            }

            pts.forEach { p ->
                drawLine(
                    color = Color.White.copy(alpha = 0.055f),
                    start = Offset(p.x, padTop),
                    end = Offset(p.x, padTop + usableH),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Smooth cubic spline response curve + gradient fill to 0 dB
            val curvePath = Path()
            val fillPath = Path()
            val first = pts.first()
            val last = pts.last()

            curvePath.moveTo(padLeft - 6.dp.toPx(), first.y)
            curvePath.lineTo(first.x, first.y)
            fillPath.moveTo(padLeft - 6.dp.toPx(), zeroY)
            fillPath.lineTo(padLeft - 6.dp.toPx(), first.y)
            fillPath.lineTo(first.x, first.y)

            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val midX = (prev.x + cur.x) / 2f
                curvePath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                fillPath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
            }
            val rightEdge = size.width - 12.dp.toPx()
            curvePath.lineTo(rightEdge, last.y)
            fillPath.lineTo(rightEdge, last.y)
            fillPath.lineTo(rightEdge, zeroY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        curveColor.copy(alpha = if (enabled) 0.34f else 0.14f),
                        curveColor.copy(alpha = if (enabled) 0.08f else 0.03f),
                        Color.Transparent
                    ),
                    startY = padTop,
                    endY = padTop + usableH
                )
            )
            drawPath(
                path = curvePath,
                color = curveColor.copy(alpha = if (enabled) 0.25f else 0.12f),
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = curvePath,
                color = curveColor,
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // Frequency axis labels + interactive color-coded band nodes
            pts.forEachIndexed { idx, p ->
                val isSelected = idx == activeIdx
                val baseColor = if (enabled) nodeColors[idx % nodeColors.size] else Color(0xFF64748B)
                val nodeRadius = if (isSelected) 13.dp.toPx() else 10.dp.toPx()

                // Soft stem glow from zero line when boosted/cut
                val valDb = bands.getOrElse(idx) { 0f }
                if (abs(valDb) >= 0.2f) {
                    drawLine(
                        color = baseColor.copy(alpha = if (isSelected) 0.55f else 0.22f),
                        start = Offset(p.x, zeroY),
                        end = p,
                        strokeWidth = 2.dp.toPx()
                    )
                }

                if (isSelected) {
                    drawCircle(
                        color = baseColor.copy(alpha = 0.35f),
                        radius = 22.dp.toPx(),
                        center = p
                    )
                }
                drawCircle(color = baseColor, radius = nodeRadius, center = p)
                drawCircle(
                    color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.45f),
                    radius = nodeRadius,
                    center = p,
                    style = Stroke(width = 1.8.dp.toPx())
                )

                val numLayout = textMeasurer.measure("${idx + 1}", nodeNumStyle)
                drawText(
                    numLayout,
                    topLeft = Offset(p.x - numLayout.size.width / 2f, p.y - numLayout.size.height / 2f)
                )

                val freqLayout = textMeasurer.measure(freqs[idx], freqStyle)
                drawText(
                    freqLayout,
                    topLeft = Offset(p.x - freqLayout.size.width / 2f, size.height - 20.dp.toPx())
                )

                if (isSelected || abs(valDb) >= 0.5f) {
                    val dbText = if (valDb > 0f) "+%.1f".format(valDb) else "%.1f".format(valDb)
                    val cleanDbText = dbText.removeSuffix(".0")
                    val dbLayout = textMeasurer.measure(cleanDbText, dbBadgeStyle)
                    drawText(
                        dbLayout,
                        topLeft = Offset(
                            p.x - dbLayout.size.width / 2f,
                            (p.y - nodeRadius - dbLayout.size.height - 4.dp.toPx()).coerceAtLeast(4.dp.toPx())
                        )
                    )
                }
            }
        }
    }
}
