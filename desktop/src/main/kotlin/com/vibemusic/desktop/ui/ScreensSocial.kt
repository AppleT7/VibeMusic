package com.vibemusic.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.desktop.core.ChatMessage
import com.vibemusic.desktop.core.CommunityTrack
import com.vibemusic.desktop.core.FriendProfile
import com.vibemusic.desktop.core.VibePalette
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File

@Composable
fun CommunityScreen(c: AppController, pal: VibePalette) {
    var showUpload by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<CommunityTrack?>(null) }
    LaunchedEffect(Unit) { c.refreshCommunity() }

    Column(modifier = Modifier.fillMaxSize().padding(22.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                SectionTitle("Общий чарт «Выложенные здесь»", pal)
                Text(
                    "Защита авторства блокирует публикации под именами известных артистов и чужими псевдонимами. Жалобы помогают скрыть спорный трек до проверки.",
                    color = pal.textColor.copy(alpha = 0.58f),
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            ActionButton("Обновить", pal) { c.refreshCommunity() }
            Spacer(Modifier.width(8.dp))
            ActionButton("+ Выложить трек", pal, primary = true) {
                if (c.session == null) {
                    c.notify("Войдите в аккаунт, чтобы выложить трек", true)
                    c.navigate("account")
                } else showUpload = true
            }
        }
        Spacer(Modifier.height(12.dp))
        c.communityError?.let { error ->
            GlassCard(pal, Modifier.fillMaxWidth(), pal.cardRadius.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Не удалось загрузить общий чарт", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(error, color = pal.textColor.copy(alpha = 0.82f), fontSize = 12.sp)
                    c.communityEndpointHost?.let { host ->
                        Text("Сервер: $host", color = pal.textColor.copy(alpha = 0.52f), fontSize = 10.sp)
                    }
                    Text(
                        "Проверьте подключение в настройках. Если адрес сервера устарел, используйте «Восстановить сервер приложения», затем повторите загрузку.",
                        color = pal.textColor.copy(alpha = 0.58f),
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("Повторить загрузку", pal, primary = true) { c.refreshCommunity() }
                        ActionButton("Открыть настройки", pal) { c.navigate("settings") }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (c.communityLoading && c.community.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = pal.accentColor) }
        } else if (c.community.isEmpty() && c.communityError != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Не удалось получить список треков. Подробности и повторная попытка — выше.",
                    color = pal.textColor.copy(alpha = 0.55f)
                )
            }
        } else if (c.community.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (!c.prefs.supabaseConfig().isConfigured) "Проверьте подключение Supabase в настройках приложения."
                    else "Треков пока нет. Станьте первым автором!",
                    color = pal.textColor.copy(alpha = 0.55f)
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(c.community, key = { idx, track -> "${idx}:${track.id}" }) { _, track ->
                    CommunityCard(track, c, pal, onReport = { reportTarget = track })
                }
            }
        }
    }

    if (showUpload) {
        UploadCommunityDialog(c, pal, onClose = { showUpload = false })
    }
    reportTarget?.let { track ->
        var reason by remember(track.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            containerColor = pal.cardColor,
            titleContentColor = pal.textColor,
            textContentColor = pal.textColor,
            title = { Text("Жалоба на трек «${track.title}»") },
            text = {
                Column {
                    Text("Укажите причину: плагиат, фейк под чужое имя, неверный артист и т.д.", fontSize = 12.sp, color = pal.textColor.copy(alpha = 0.7f))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Причина") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    c.reportCommunityTrack(track, reason)
                    reportTarget = null
                }) { Text("Отправить жалобу", color = pal.accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun CommunityCard(track: CommunityTrack, c: AppController, pal: VibePalette, onReport: () -> Unit) {
    GlassCard(pal, Modifier.fillMaxWidth(), 14.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(track.coverUrl, 64.dp, pal = pal, cornerRadius = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(track.title, color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (track.artistVerified) PillBadge("✓ Подтверждённый артист", pal.accentColor)
                        if (track.moderationStatus != "approved") PillBadge("На модерации", Color(0xFFFFB020))
                        if (track.reportsCount > 0) PillBadge("Жалоб: ${track.reportsCount}", Color(0xFFF87171))
                    }
                    Text(track.artist, color = pal.textColor.copy(alpha = 0.7f), fontSize = 13.sp)
                    Text(
                        "Автор: ${track.uploaderPublicId.ifBlank { "VM------" }} • ${track.genre.ifBlank { "Независимый" }} • ▶ ${track.plays} • ♥ ${track.likes}",
                        color = pal.textColor.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
                FavoriteHeartButton(c.isFavorite(track), pal, size = 32.dp, iconSize = 18.dp) { c.toggleFavoriteCommunity(track) }
                Spacer(Modifier.width(6.dp))
                ActionButton("▶ Слушать", pal, primary = true) { c.playCommunity(track) }
                Spacer(Modifier.width(8.dp))
                ActionButton("Жалоба", pal) {
                    if (c.session == null) { c.notify("Войдите, чтобы отправить жалобу", true); c.navigate("account") }
                    else onReport()
                }
            }
            if (track.description.isNotBlank()) {
                Text(track.description, color = pal.textColor.copy(alpha = 0.72f), fontSize = 12.sp)
            }
            if (track.socialLink.isNotBlank()) {
                Text("Соцсеть автора: ${track.socialLink}", color = pal.accentColor.copy(alpha = 0.85f), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun UploadCommunityDialog(c: AppController, pal: VibePalette, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("Независимый") }
    var description by remember { mutableStateOf("") }
    var socialLink by remember { mutableStateOf("") }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var coverFile by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    val def = c.prefs.supabaseConfig()

    AlertDialog(
        onDismissRequest = { if (!uploading) onClose() },
        containerColor = pal.cardColor,
        titleContentColor = pal.textColor,
        textContentColor = pal.textColor,
        title = { Text("Выложить трек в общий чарт") },
        text = {
            Column(
                modifier = Modifier.width(560.dp).height(430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!def.isConfigured) {
                    Text("Войдите в аккаунт, чтобы выложить трек.", color = Color(0xFFF87171), fontSize = 12.sp)
                }
                if (c.session?.role == "user") {
                    Text("Трек обычного пользователя попадёт на модерацию (status=pending). Подтверждённые артисты публикуются сразу.", color = pal.textColor.copy(alpha = 0.6f), fontSize = 11.sp)
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Название трека *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Исполнитель *") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Жанр") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Описание") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = socialLink, onValueChange = { socialLink = it }, label = { Text("Ссылка на соцсеть/канал автора") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Выбрать аудио *", pal) {
                        audioFile = chooseFileDialog("Аудиофайл трека", listOf("mp3", "wav", "m4a", "flac", "ogg"))
                    }
                    Text(audioFile?.name ?: "не выбран", color = pal.textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Обложка (опц.)", pal) {
                        coverFile = chooseFileDialog("Обложка трека", listOf("jpg", "jpeg", "png", "webp"))
                    }
                    Text(coverFile?.name ?: "не выбрана", color = pal.textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                error?.let { Text(it, color = Color(0xFFF87171), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !uploading,
                onClick = {
                    if (title.trim().length < 2 || artist.trim().length < 2) { error = "Заполните название и исполнителя"; return@TextButton }
                    val file = audioFile
                    if (file == null || !file.exists()) { error = "Выберите аудиофайл"; return@TextButton }
                    uploading = true
                    error = null
                    c.uploadCommunityTrack(
                        title = title, artist = artist, genre = genre, description = description,
                        socialLink = socialLink, audioFile = file, coverFile = coverFile,
                        onDone = { err ->
                            uploading = false
                            if (err == null) onClose() else error = err
                        }
                    )
                }
            ) { Text(if (uploading) "Загрузка…" else "Опубликовать", color = pal.accentColor, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !uploading) { Text("Отмена") } }
    )
}

@Composable
fun SocialScreen(c: AppController, pal: VibePalette) {
    val session = c.session
    if (session == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GlassCard(pal, corner = 18.dp) {
                Column(Modifier.padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Друзья и чат VibeMusic", color = pal.textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Войдите в аккаунт (Email + пароль + обязательный код 2FA на почту), чтобы добавить друзей по ID VM-XXXXXX, делиться треками и HUD-темами VM2:.",
                        color = pal.textColor.copy(alpha = 0.65f), fontSize = 13.sp
                    )
                    ActionButton("Перейти ко входу", pal, primary = true) { c.navigate("account") }
                }
            }
        }
        return
    }
    LaunchedEffect(Unit) { if (c.friends.isEmpty()) c.refreshFriends() }
    var userQuery by remember { mutableStateOf("") }

    Row(modifier = Modifier.fillMaxSize().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Left: friends
        GlassCard(pal, Modifier.width(370.dp).fillMaxSize(), pal.cardRadius.dp) {
            Column(Modifier.padding(12.dp)) {
                SectionTitle("Друзья", pal)
                Text("Ваш ID: ${session.publicId.ifBlank { "VM------" }} • @${session.username}", color = pal.accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = userQuery,
                        onValueChange = { userQuery = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("VM-XXXXXX или @username") }
                    )
                    ActionButton("Найти", pal, primary = true) { c.searchUsers(userQuery) }
                }
                if (c.userSearch.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Результаты поиска", color = pal.textColor.copy(alpha = 0.6f), fontSize = 11.sp)
                    c.userSearch.take(5).forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(p.displayName, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${p.publicId} • @${p.username}", color = pal.textColor.copy(alpha = 0.55f), fontSize = 10.sp)
                            }
                            ActionButton("+ В друзья", pal) { c.sendFriendRequest(p) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Мои друзья (${c.friends.size})", color = pal.textColor.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    ActionButton("Обновить", pal) { c.refreshFriends() }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(c.friends, key = { idx, peer -> "${idx}:${peer.id}" }) { _, peer ->
                        val selected = c.selectedPeer?.id == peer.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) pal.accentColor.copy(alpha = 0.13f) else Color.Transparent)
                                .clickable(enabled = peer.status == "ACCEPTED") { c.openChat(peer) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(peer.avatarUrl, 36.dp, pal = pal, cornerRadius = 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(peer.displayName, color = pal.textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${peer.publicId} • @${peer.username}", color = pal.textColor.copy(alpha = 0.5f), fontSize = 10.sp)
                                if (peer.nowPlayingTitle.isNotBlank()) {
                                    Text("▶ ${peer.nowPlayingArtist} — ${peer.nowPlayingTitle}", color = pal.accentColor.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            when (peer.status) {
                                "INCOMING" -> ActionButton("Принять", pal, primary = true) { c.acceptFriend(peer) }
                                "OUTGOING" -> PillBadge("Ожидает", Color(0xFFFFB020))
                                "ACCEPTED" -> {
                                    ActionButton("Чат", pal) { c.openChat(peer) }
                                }
                                else -> ActionButton("+", pal) { c.sendFriendRequest(peer) }
                            }
                            Spacer(Modifier.width(4.dp))
                            ActionButton("×", pal) { c.removeFriend(peer) }
                        }
                    }
                }
            }
        }

        // Right: chat
        GlassCard(pal, Modifier.weight(1f).fillMaxSize(), pal.cardRadius.dp) {
            val peer = c.selectedPeer
            if (peer == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Выберите друга для чата", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("В чате можно отправлять текст, треки и готовые HUD-темы VM2: в один тап.", color = pal.textColor.copy(alpha = 0.55f), fontSize = 12.sp)
                    }
                }
            } else {
                ChatPane(c, pal, peer)
            }
        }
    }
}

@Composable
private fun ChatPane(c: AppController, pal: VibePalette, peer: FriendProfile) {
    var text by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val json = remember { Json { ignoreUnknownKeys = true } }

    LaunchedEffect(c.messages.size) {
        if (c.messages.isNotEmpty()) listState.animateScrollToItem(c.messages.lastIndex)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Чат с ${peer.displayName}", color = pal.textColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("${peer.publicId} • @${peer.username}", color = pal.textColor.copy(alpha = 0.55f), fontSize = 11.sp)
            }
            ActionButton("Поделиться HUD-темой VM2", pal) {
                c.sendChat("Тема VibeMusic (VM2)", "THEME", c.exportVm2())
            }
            Spacer(Modifier.width(6.dp))
            ActionButton("Поделиться треком", pal) {
                val st = c.audio.state.value
                if (st.currentTitle.isBlank()) {
                    c.notify("Сейчас ничего не играет", true)
                } else {
                    val payload = buildJsonObject {
                        put("title", st.currentTitle)
                        put("artist", st.currentArtist)
                        put("url", st.currentUri?.takeIf { it.startsWith("http") } ?: "")
                        put("source", "VibeMusic Desktop")
                    }.toString()
                    c.sendChat("${st.currentArtist} — ${st.currentTitle}", "TRACK", payload)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        if (c.messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Сообщений пока нет. Напишите первым!", color = pal.textColor.copy(alpha = 0.5f), fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(c.messages, key = { idx, msg -> "${idx}:${msg.id}" }) { _, msg ->
                    ChatBubble(msg, pal, json, onApplyTheme = { c.importVm2(it) }, onPlayUrl = { title, artist, url ->
                        c.playQueue(listOf(PlayItem(id = "shared:${msg.id}", title = title, artist = artist, streamUrl = url, source = "Из чата")), 0)
                    })
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Сообщение для @${peer.username}…") }
            )
            ActionButton("Отправить", pal, primary = true, enabled = text.isNotBlank()) {
                val body = text.trim()
                text = ""
                c.sendChat(body)
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    pal: VibePalette,
    json: Json,
    onApplyTheme: (String) -> Unit,
    onPlayUrl: (String, String, String) -> Unit
) {
    val bubbleColor = if (msg.isMine) pal.accentColor.copy(alpha = 0.22f) else pal.surfaceColor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bubbleColor)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (msg.type) {
                "THEME" -> {
                    Text("🎨 Тема VibeMusic (VM2)", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(msg.payloadJson.take(180) + if (msg.payloadJson.length > 180) "…" else "", color = pal.textColor.copy(alpha = 0.65f), fontSize = 10.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ActionButton("Применить тему в 1 клик", pal, primary = true) { onApplyTheme(msg.payloadJson) }
                        ActionButton("Копировать VM2", pal) {
                            runCatching {
                                val sel = java.awt.datatransfer.StringSelection(msg.payloadJson)
                                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, null)
                            }
                        }
                    }
                }
                "TRACK" -> {
                    val obj = runCatching { json.parseToJsonElement(msg.payloadJson).jsonObject }.getOrNull()
                    val title = obj?.get("title")?.jsonPrimitive?.contentOrNull ?: msg.body
                    val artist = obj?.get("artist")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val url = obj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                    val source = obj?.get("source")?.jsonPrimitive?.contentOrNull.orEmpty()
                    Text("🎵 Трек из VibeMusic", color = pal.accentColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(title, color = pal.textColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("$artist${if (source.isNotBlank()) " • $source" else ""}", color = pal.textColor.copy(alpha = 0.62f), fontSize = 11.sp)
                    if (url.startsWith("http")) {
                        ActionButton("▶ Слушать", pal, primary = true) { onPlayUrl(title, artist, url) }
                    } else {
                        Text("Ссылка на поток недоступна (локальный файл/поток истёк) — откройте трек в поиске.", color = pal.textColor.copy(alpha = 0.45f), fontSize = 10.sp)
                    }
                }
                else -> {
                    Text(msg.body, color = pal.textColor, fontSize = 13.sp)
                }
            }
            Text(if (msg.isMine) "Вы" else "Собеседник", color = pal.textColor.copy(alpha = 0.4f), fontSize = 9.sp)
        }
    }
}
