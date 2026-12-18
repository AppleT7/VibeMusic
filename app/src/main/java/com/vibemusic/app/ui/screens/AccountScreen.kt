package com.vibemusic.app.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GTranslate
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.prefs.AppLinks
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.delay

@Composable
fun AccountScreen(
    account: SocialAccountState,
    isLoading: Boolean,
    errorText: String?,
    pendingConfirmationEmail: String? = null,
    pendingOtpIsLogin: Boolean = false,
    profileCode: String,
    onBack: () -> Unit,
    onPickAvatar: () -> Unit,
    onCreateLocalProfile: (username: String, displayName: String, bio: String) -> Unit,
    onUpdateProfile: (displayName: String, bio: String) -> Unit,
    onSetShareListening: (Boolean) -> Unit,
    onSignUpCloud: (email: String, password: String, username: String, displayName: String) -> Unit,
    onResendConfirmation: (String) -> Unit = {},
    onVerifyOtp: (email: String, code: String) -> Unit = { _, _ -> },
    onCancelPendingOtp: () -> Unit = {},
    onSignInCloud: (email: String, password: String) -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignInWithApple: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    onConfigureSupabase: (url: String, anonKey: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // Default to Cloud Login if server is configured, else Offline/Local first
    var authMode by remember(account.isCloudConfigured) {
        mutableIntStateOf(if (account.isCloudConfigured) 0 else 2)
    } // 0 = Email SignIn, 1 = Email SignUp, 2 = Offline Profile
    var usernameInput by remember(account.username) { mutableStateOf(account.username) }
    var displayNameInput by remember(account.displayName) { mutableStateOf(account.displayName) }
    var bioInput by remember(account.bio) { mutableStateOf(account.bio) }
    var emailInput by remember(account.email) { mutableStateOf(account.email) }
    var passwordInput by remember { mutableStateOf("") }

    var showCloudConfig by remember { mutableStateOf(false) }
    var sbUrlInput by remember(account.supabaseUrl) { mutableStateOf(account.supabaseUrl) }
    var sbKeyInput by remember(account.supabaseAnonKey) { mutableStateOf(account.supabaseAnonKey) }
    var otpCodeInput by remember(pendingConfirmationEmail) { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = SpotifyGreen)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                    }
                    Text("Аккаунт и профиль", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (account.isCloudAccount) SpotifyGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (account.isCloudAccount) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                        contentDescription = null,
                        tint = if (account.isCloudAccount) SpotifyGreen else SpotifyTextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (account.isCloudAccount) "Облако" else "Офлайн ID",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (account.isCloudAccount) SpotifyGreen else SpotifyTextSecondary
                    )
                }
            }

            if (!errorText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF3A1619))
                        .border(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(errorText, color = Color(0xFFFFB4B4), fontSize = 13.sp)
                }
            }

            if (!pendingConfirmationEmail.isNullOrBlank() && !account.isSignedIn) {
                var resendCooldownSec by remember(pendingConfirmationEmail) { mutableIntStateOf(60) }
                LaunchedEffect(pendingConfirmationEmail, resendCooldownSec) {
                    if (resendCooldownSec > 0) {
                        delay(1000L)
                        resendCooldownSec--
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SpotifyGreen.copy(alpha = 0.14f))
                        .border(1.dp, SpotifyGreen.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (pendingOtpIsLogin) {
                                "Защита входа (2FA): $pendingConfirmationEmail"
                            } else {
                                "Подтвердите почту: $pendingConfirmationEmail"
                            },
                            color = SpotifyGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancelPendingOtp) {
                            Text("Отмена", color = SpotifyTextSecondary, fontSize = 12.sp)
                        }
                    }
                    Text(
                        text = if (pendingOtpIsLogin) {
                            "Пароль верный! Для защиты аккаунта от взлома введите код входа из письма VibeMusic."
                        } else {
                            "Мы отправили письмо VibeMusic с кодом подтверждения на ваш Email. Введите код из письма ниже."
                        },
                        color = SpotifyTextPrimary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = otpCodeInput,
                        onValueChange = { ch -> otpCodeInput = ch.filter { it.isDigit() }.take(8) },
                        label = { Text("Код из письма (цифры)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Если письма нет во «Входящих», проверьте папку «Спам» и вводите последний код.",
                        color = SpotifyTextSecondary,
                        fontSize = 11.sp
                    )
                    Button(
                        enabled = !isLoading && otpCodeInput.length >= 6,
                        onClick = { onVerifyOtp(pendingConfirmationEmail, otpCodeInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Подтвердить и войти", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        enabled = !isLoading && resendCooldownSec == 0,
                        onClick = {
                            resendCooldownSec = 60
                            onResendConfirmation(pendingConfirmationEmail)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val resendText = if (resendCooldownSec > 0) {
                            "Отправить код ещё раз (через $resendCooldownSec с)"
                        } else {
                            "Отправить код ещё раз"
                        }
                        Text(
                            text = resendText,
                            color = if (resendCooldownSec > 0) SpotifyTextSecondary else SpotifyGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!account.isSignedIn) {
                // Google 1-Tap Sign In Card
                VibeGlassCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isLoading,
                            onClick = onSignInWithGoogle,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF141414)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Войти через Google", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            enabled = !isLoading,
                            onClick = onSignInWithApple,
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF0C0C0E), contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("  Войти через Apple", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        if (!account.isCloudConfigured) {
                            Text(
                                text = "Для облачного входа через Google или почту нужен Supabase в проекте или в настройках ниже. Можно сразу создать Офлайн-профиль с личным ID.",
                                fontSize = 11.sp,
                                color = SpotifyTextSecondary
                            )
                        }
                    }
                }

                // Auth Switcher: Email Login / Register / Offline Profile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Вход (Почта)", "Регистрация", "Офлайн ID").forEachIndexed { idx, label ->
                        val active = authMode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) SpotifyGreen else Color.White.copy(alpha = 0.08f))
                                .clickable { authMode = idx }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.Black else SpotifyTextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                VibeGlassCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (authMode) {
                            0 -> {
                                Text("Вход по почте и паролю", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Email") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Пароль") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = !isLoading && emailInput.isNotBlank() && passwordInput.length >= 6,
                                    onClick = { onSignInCloud(emailInput, passwordInput) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                                    else Text("Войти", fontWeight = FontWeight.Bold)
                                }
                            }
                            1 -> {
                                Text("Создать облачный аккаунт", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "После регистрации вы сразу получите уникальный ID (VM-XXXXXX) для добавления в друзья.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SpotifyTextSecondary
                                )
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = { Text("Никнейм (@...)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = displayNameInput,
                                    onValueChange = { displayNameInput = it },
                                    label = { Text("Имя / Псевдоним") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Email") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Пароль (минимум 6 символов)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = !isLoading && emailInput.isNotBlank() && passwordInput.length >= 6,
                                    onClick = { onSignUpCloud(emailInput, passwordInput, usernameInput, displayNameInput) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                                    else Text("Зарегистрироваться", fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> {
                                Text("Быстрый профиль без сервера", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Создайте имя и никнейм сразу — вы получите личный ID (VM-XXXXXX), работают друзья по визитке и заметки треков/стилей.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SpotifyTextSecondary
                                )
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = { Text("Никнейм (латиницей, без @)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = displayNameInput,
                                    onValueChange = { displayNameInput = it },
                                    label = { Text("Имя в профиле") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = bioInput,
                                    onValueChange = { bioInput = it },
                                    label = { Text("Статус / О себе (необязательно)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = !isLoading,
                                    onClick = { onCreateLocalProfile(usernameInput, displayNameInput, bioInput) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Создать профиль", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                // Signed-In Profile Card
                VibeGlassCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(CircleShape)
                                    .background(SpotifyGreen.copy(alpha = 0.2f))
                                    .border(2.dp, SpotifyGreen, CircleShape)
                                    .clickable(onClick = onPickAvatar),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!account.avatarUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = account.avatarUri,
                                        contentDescription = "Аватар",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(34.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(SpotifyGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Сменить фото", tint = Color.Black, modifier = Modifier.size(13.dp))
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = account.displayName.ifBlank { account.username },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (account.isVerifiedArtistAccount) {
                                        Icon(Icons.Default.Verified, contentDescription = "Проверенный артист", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Text(
                                    text = "@${account.username}" + if (account.email.isNotBlank()) " • ${account.email}" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SpotifyTextSecondary
                                )
                                // Unique ID Badge + 1-tap Copy
                                if (account.publicId.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SpotifyGreen.copy(alpha = 0.16f))
                                            .border(1.dp, SpotifyGreen.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                clipboard.setText(AnnotatedString(account.publicId))
                                                onNotify("Ваш ID ${account.publicId} скопирован!")
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "ID: ${account.publicId}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SpotifyGreen
                                        )
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Копировать ID", tint = SpotifyGreen, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }

                        // Verification & Safety Status Banner
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                            val roleDesc = when {
                                account.role.equals("admin", true) -> "Администратор • Полная модерация чарта"
                                account.isVerifiedArtistAccount -> "Подтверждённый артист${account.verifiedArtistName.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
                                else -> "Защита авторства включена: чужие имена артистов блокируются"
                            }
                            Text(roleDesc, fontSize = 12.sp, color = SpotifyTextSecondary, modifier = Modifier.weight(1f))
                        }

                        OutlinedTextField(
                            value = displayNameInput,
                            onValueChange = { displayNameInput = it },
                            label = { Text("Отображаемое имя") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bioInput,
                            onValueChange = { bioInput = it },
                            label = { Text("О себе / Статус") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Показывать друзьям, что я слушаю", color = SpotifyTextPrimary, modifier = Modifier.weight(1f))
                            Switch(
                                checked = account.shareListeningStatus,
                                onCheckedChange = onSetShareListening,
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                            )
                        }

                        Button(
                            enabled = !isLoading,
                            onClick = { onUpdateProfile(displayNameInput, bioInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Сохранить профиль", fontWeight = FontWeight.Bold)
                        }

                        // Invite Code Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Быстрое добавление в друзья (ID или визитка VMU):", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(profileCode))
                                        onNotify("Визитка VMU скопирована!")
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Скопировать", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Добавь меня в VibeMusic! Мой ID: ${account.publicId} (@${account.username})\n$profileCode")
                                        }
                                        context.startActivity(Intent.createChooser(send, "Поделиться визиткой"))
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Поделиться", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Logout, null, tint = Color(0xFFFF7070), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Выйти из аккаунта", color = Color(0xFFFF7070))
                        }

                        OutlinedButton(
                            enabled = !isLoading,
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, null, tint = Color(0xFFFF4D4D), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Удалить аккаунт навсегда", color = Color(0xFFFF4D4D), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (showDeleteConfirm) {
                AlertDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    containerColor = Color(0xFF22232D),
                    title = { Text("Удалить аккаунт навсегда?", color = SpotifyTextPrimary) },
                    text = {
                        Text(
                            "Профиль @${account.username} (${account.publicId}), друзья и переписка будут удалены без возможности восстановления. Ваши скачанные треки на телефоне останутся нетронутыми.",
                            color = SpotifyTextSecondary,
                            fontSize = 13.sp
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showDeleteConfirm = false
                            onDeleteAccount()
                        }) {
                            Text("Удалить", color = Color(0xFFFF4D4D), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteConfirm = false }) {
                            Text("Отмена", color = SpotifyTextSecondary)
                        }
                    }
                )
            }

            // Show manual server setup only when owner hasn't baked credentials into BuildConfig
            if (!account.hasBuiltInCloud) {
                VibeGlassCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCloudConfig = !showCloudConfig },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Сервер приложения (для владельца)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (account.isCloudConfigured) "Сервер подключён: ${account.supabaseUrl}"
                                    else "По умолчанию выключено — вшейте ключ в local.properties перед сборкой APK",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (account.isCloudConfigured) SpotifyGreen else SpotifyTextSecondary
                                )
                            }
                            Icon(
                                imageVector = if (showCloudConfig) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = SpotifyTextPrimary
                            )
                        }

                        AnimatedVisibility(visible = showCloudConfig) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = sbUrlInput,
                                    onValueChange = { sbUrlInput = it },
                                    label = { Text("Supabase Project URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = sbKeyInput,
                                    onValueChange = { sbKeyInput = it },
                                    label = { Text("Supabase Anon Public Key") },
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = !isLoading && sbUrlInput.isNotBlank() && sbKeyInput.isNotBlank(),
                                    onClick = { onConfigureSupabase(sbUrlInput, sbKeyInput) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (isLoading) "Проверка..." else "Проверить и подключить", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            // Telegram Support Card
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(AppLinks.SUPPORT_TELEGRAM_URL))
                    context.startActivity(intent)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Обращение в поддержку • Telegram (${AppLinks.SUPPORT_TELEGRAM_HANDLE})", color = SpotifyTextPrimary, fontSize = 13.sp)
            }
        }
    }
}
