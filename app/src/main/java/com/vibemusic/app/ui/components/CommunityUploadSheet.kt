package com.vibemusic.app.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityUploadSheet(
    account: SocialAccountState,
    pickedAudioUri: Uri?,
    pickedAudioLabel: String,
    pickedCoverUri: Uri?,
    isVerifying: Boolean = false,
    verificationError: String? = null,
    onPickAudioFile: () -> Unit,
    onPickCoverFile: () -> Unit,
    onOpenAccount: () -> Unit,
    onClearVerificationError: () -> Unit = {},
    onPublish: (title: String, artist: String, genre: String, description: String, socialLink: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    val defaultArtist = remember(account.userId, account.verifiedArtistName, account.displayName) {
        account.verifiedArtistName.ifBlank { account.displayName }
    }
    var artist by remember(defaultArtist) { mutableStateOf(defaultArtist) }
    var genre by remember { mutableStateOf("Хип-хоп") }
    var description by remember { mutableStateOf("") }
    var socialLink by remember { mutableStateOf("") }

    val genres = listOf(
        "Хип-хоп", "Поп", "Электроника", "Рок", "Фонк", "Бит / Инструментал", "Инди"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF171821)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SpotifyGreen.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text("Выложить свой трек", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                    Text(
                        "Защита авторства и уникальный ID публикации",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyTextSecondary
                    )
                }
            }

            if (!account.isSignedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, SpotifyGreen.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Требуется аккаунт с уникальным ID",
                        color = SpotifyTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Чтобы никто не мог публиковать треки анонимно от чужого имени, войдите через почту/Google или создайте профиль.",
                        color = SpotifyTextSecondary,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenAccount()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Login, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Войти или создать профиль", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // Bound account identity bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SpotifyGreen.copy(alpha = 0.12f))
                        .border(1.dp, SpotifyGreen.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Автор: ${account.displayName} • ${account.publicId}",
                            color = SpotifyGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Чужие имена артистов (madk1d, FACE и др.) и перезаливы блокируются автоматически.",
                            color = SpotifyTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                // Cover + Audio pickers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SpotifyCard)
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onPickCoverFile),
                        contentAlignment = Alignment.Center
                    ) {
                        if (pickedCoverUri != null) {
                            AsyncImage(
                                model = pickedCoverUri,
                                contentDescription = "Обложка",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(22.dp))
                                Text("Обложка", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onPickAudioFile,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (pickedAudioUri != null) pickedAudioLabel else "Выбрать аудио (.mp3 / .m4a / .wav)",
                                color = SpotifyTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (pickedAudioUri != null) "Аудио готово к проверке" else "Поддерживаются любые аудиофайлы с телефона",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (pickedAudioUri != null) SpotifyGreen else SpotifyTextSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        onClearVerificationError()
                    },
                    label = { Text("Название трека *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = artist,
                    onValueChange = {
                        artist = it
                        onClearVerificationError()
                    },
                    label = { Text("Ваш псевдоним (исполнитель) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!verificationError.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF3E161B))
                            .border(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF8A8A), modifier = Modifier.size(20.dp))
                        Text(
                            text = verificationError,
                            color = Color(0xFFFFC5C5),
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Column {
                    Text("Жанр", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genres.forEach { g ->
                            FilterChip(
                                selected = genre == g,
                                onClick = { genre = g },
                                label = { Text(g) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpotifyGreen,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("О треке (необязательно)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = socialLink,
                    onValueChange = { socialLink = it },
                    label = { Text("Ссылка на профиль / Telegram / VK (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    enabled = !isVerifying && pickedAudioUri != null && title.isNotBlank() && artist.isNotBlank(),
                    onClick = {
                        onPublish(
                            title.trim(),
                            artist.trim(),
                            genre,
                            description.trim(),
                            socialLink.trim()
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Проверка имени и каталога...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Проверить и выложить в чарт", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
