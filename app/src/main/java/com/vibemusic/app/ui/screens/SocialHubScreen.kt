package com.vibemusic.app.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.vibemusic.app.data.local.ChatMessageEntity
import com.vibemusic.app.data.local.FriendEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.data.repository.SocialRepository
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.VibeAmbientBackdrop
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialHubScreen(
    account: SocialAccountState,
    friends: List<FriendEntity>,
    cloudSearchResults: List<FriendEntity>,
    allTracks: List<TrackEntity>,
    currentPlayingTrack: TrackEntity?,
    profileCode: String,
    observeMessages: (String) -> Flow<List<ChatMessageEntity>>,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    onRefreshFriends: () -> Unit,
    onSearchCloudUsers: (String) -> Unit,
    onAddFriendByCode: (String) -> Unit,
    onSendFriendRequest: (FriendEntity) -> Unit,
    onAcceptFriend: (FriendEntity) -> Unit,
    onRemoveFriend: (FriendEntity) -> Unit,
    onSyncMessages: (String) -> Unit,
    onSendTextMessage: (peerId: String, text: String) -> Unit,
    onSendTrackToFriend: (peerId: String, TrackEntity) -> Unit,
    onSendThemeToFriend: (peerId: String, themeName: String) -> Unit,
    onPlaySharedTrack: (title: String, artist: String, artworkUri: String?, remoteId: String, uri: String) -> Unit,
    onApplySharedTheme: (code: String) -> Unit,
    onNotify: (String) -> Unit
) {
    if (!account.isSignedIn) {
        AccountGateScreen(
            title = "Друзья и чат",
            message = "Войдите в аккаунт, чтобы добавлять друзей и общаться в чате.",
            onBack = onBack,
            onOpenAccount = onOpenAccount
        )
        return
    }

    val clipboard = LocalClipboardManager.current
    var activePeer by remember { mutableStateOf<FriendEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddCodeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshFriends()
    }

    val liveActivePeer = activePeer?.let { p -> friends.firstOrNull { it.id == p.id } ?: p }

    Box(modifier = Modifier.fillMaxSize()) {
        VibeAmbientBackdrop(accentColor = SpotifyGreen)

        if (liveActivePeer == null) {
            // Friends & Discovery Hub
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = SpotifyTextPrimary)
                        }
                        Text("Друзья и чат", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onOpenAccount) {
                            Text(if (account.isSignedIn) "@${account.username}" else "Войти", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onRefreshFriends) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить", tint = SpotifyTextPrimary)
                        }
                    }
                }

                // Quick actions: Add by VMU code & Copy own code
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showAddCodeDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PersonAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("+ По коду VMU", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(profileCode))
                            onNotify("Ваша визитка VMU скопирована!")
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.QrCode2, null, tint = SpotifyGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Моя визитка", fontSize = 13.sp, color = SpotifyTextPrimary, maxLines = 1, softWrap = false)
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (account.isCloudAccount) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            onSearchCloudUsers(it)
                        },
                        placeholder = { Text("Поиск по ID (VM-...), @нику или имени...") },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = SpotifyGreen) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    onSearchCloudUsers("")
                                }) {
                                    Icon(Icons.Default.Close, null, tint = SpotifyTextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }

                val pendingIn = friends.filter { it.status == "PENDING_IN" }
                val chatPeers = friends.filter { it.status == "SELF_NOTES" || it.status == "ACCEPTED" }
                val pendingOut = friends.filter { it.status == "PENDING_OUT" }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 155.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (searchQuery.trim().length >= 2 && cloudSearchResults.isNotEmpty()) {
                        item {
                            Text("Результаты поиска", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                        }
                        items(cloudSearchResults, key = { "srch_${it.id}" }) { user ->
                            FriendRowCard(
                                friend = user,
                                trailing = {
                                    Button(
                                        onClick = { onSendFriendRequest(user) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Добавить", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                },
                                onClick = { onSendFriendRequest(user) }
                            )
                        }
                    }

                    if (pendingIn.isNotEmpty()) {
                        item {
                            Text("Входящие заявки (${pendingIn.size})", style = MaterialTheme.typography.titleMedium, color = SpotifyGreen)
                        }
                        items(pendingIn, key = { "in_${it.id}" }) { req ->
                            FriendRowCard(
                                friend = req,
                                trailing = {
                                    Row {
                                        IconButton(onClick = { onAcceptFriend(req) }) {
                                            Icon(Icons.Default.Check, "Принять", tint = SpotifyGreen)
                                        }
                                        IconButton(onClick = { onRemoveFriend(req) }) {
                                            Icon(Icons.Default.Close, "Отклонить", tint = Color(0xFFFF7070))
                                        }
                                    }
                                },
                                onClick = { onAcceptFriend(req) }
                            )
                        }
                    }

                    item {
                        Text(
                            text = "Чаты и друзья",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SpotifyTextPrimary
                        )
                    }

                    items(chatPeers, key = { it.id }) { friend ->
                        FriendRowCard(
                            friend = friend,
                            onClick = { activePeer = friend }
                        )
                    }

                    if (pendingOut.isNotEmpty()) {
                        item {
                            Text("Отправленные заявки", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                        }
                        items(pendingOut, key = { "out_${it.id}" }) { req ->
                            FriendRowCard(
                                friend = req,
                                trailing = {
                                    Text("Ожидает", fontSize = 12.sp, color = SpotifyTextSecondary)
                                },
                                onClick = {}
                            )
                        }
                    }
                }
            }
        } else {
            // Active Chat Conversation Screen
            val messages by observeMessages(liveActivePeer.id).collectAsState(initial = emptyList())
            var textInput by remember(liveActivePeer.id) { mutableStateOf("") }
            var showTrackPicker by remember { mutableStateOf(false) }
            var showThemeSendDialog by remember { mutableStateOf(false) }
            val listState = rememberLazyListState()

            LaunchedEffect(liveActivePeer.id) {
                while (true) {
                    onSyncMessages(liveActivePeer.id)
                    delay(3500L)
                }
            }

            LaunchedEffect(messages.size) {
                if (messages.isNotEmpty()) {
                    runCatching { listState.animateScrollToItem(messages.lastIndex) }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
            ) {
                // Chat Top Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF14151D).copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { activePeer = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "К списку друзей", tint = SpotifyTextPrimary)
                    }
                    PeerAvatar(liveActivePeer, size = 40)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = liveActivePeer.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = when {
                            liveActivePeer.nowPlayingTitle.isNotBlank() ->
                                "♪ ${liveActivePeer.nowPlayingArtist} — ${liveActivePeer.nowPlayingTitle}"
                            liveActivePeer.status == "SELF_NOTES" -> "Сохраняйте любимые треки и стили"
                            else -> "@${liveActivePeer.username}"
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (liveActivePeer.nowPlayingTitle.isNotBlank()) SpotifyGreen else SpotifyTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (liveActivePeer.id != SocialRepository.SELF_NOTES_ID) {
                        IconButton(onClick = {
                            onRemoveFriend(liveActivePeer)
                            activePeer = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Удалить из друзей", tint = SpotifyTextSecondary)
                        }
                    }
                }

                // Messages Feed
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Отправьте сообщение, трек (♪) или стиль (🎨)!",
                                    color = SpotifyTextSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            ChatMessageBubble(
                                msg = msg,
                                onPlayTrack = onPlaySharedTrack,
                                onApplyTheme = onApplySharedTheme
                            )
                        }
                    }
                }

                // Bottom Composer Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF14151D).copy(alpha = 0.96f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.1f))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showTrackPicker = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen.copy(alpha = 0.16f))
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = "Отправить трек", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { showThemeSendDialog = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFA855F7).copy(alpha = 0.18f))
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = "Отправить стиль", tint = Color(0xFFD8B4FE), modifier = Modifier.size(20.dp))
                    }
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        placeholder = { Text("Сообщение...", maxLines = 1) },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (textInput.isNotBlank()) {
                                onSendTextMessage(liveActivePeer.id, textInput)
                                textInput = ""
                            }
                        },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(SpotifyGreen)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить", tint = Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (showTrackPicker) {
                var trSearch by remember { mutableStateOf("") }
                val filteredTracks = remember(allTracks, trSearch) {
                    val q = trSearch.trim()
                    if (q.isEmpty()) allTracks.take(25)
                    else allTracks.filter {
                        it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
                    }.take(25)
                }
                ModalBottomSheet(
                    onDismissRequest = { showTrackPicker = false },
                    containerColor = Color(0xFF1A1B24)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Отправить трек в чат", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                        if (currentPlayingTrack != null) {
                            VibeGlassCard(
                                onClick = {
                                    onSendTrackToFriend(liveActivePeer.id, currentPlayingTrack)
                                    showTrackPicker = false
                                },
                                cornerRadius = 14.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkImage(currentPlayingTrack.artworkUri, currentPlayingTrack.title, 44.dp, 8.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Сейчас играет", fontSize = 11.sp, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                                        Text(currentPlayingTrack.title, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(currentPlayingTrack.artist, color = SpotifyTextSecondary, fontSize = 12.sp, maxLines = 1)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = SpotifyGreen)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = trSearch,
                            onValueChange = { trSearch = it },
                            label = { Text("Поиск по вашей медиатеке") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredTracks, key = { it.id }) { tr ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.04f))
                                        .clickable {
                                            onSendTrackToFriend(liveActivePeer.id, tr)
                                            showTrackPicker = false
                                        }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkImage(tr.artworkUri, tr.title, 38.dp, 8.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tr.title, color = SpotifyTextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(tr.artist, color = SpotifyTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.Send, null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (showThemeSendDialog) {
                var themeName by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showThemeSendDialog = false },
                    containerColor = Color(0xFF22232D),
                    title = { Text("Поделиться текущим стилем", color = SpotifyTextPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Друг сможет применить ваши цвета, шрифты, оболочку и кнопки плеера в 1 нажатие прямо из чата.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SpotifyTextSecondary
                            )
                            OutlinedTextField(
                                value = themeName,
                                onValueChange = { themeName = it },
                                label = { Text("Название темы (необязательно)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            onSendThemeToFriend(liveActivePeer.id, themeName.ifBlank { "Мой стиль VibeMusic" })
                            showThemeSendDialog = false
                        }) {
                            Text("Отправить стиль", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showThemeSendDialog = false }) {
                            Text("Отмена", color = SpotifyTextSecondary)
                        }
                    }
                )
            }
        }
    }

    if (showAddCodeDialog) {
        var codeInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCodeDialog = false },
            containerColor = Color(0xFF22232D),
            title = { Text("Добавить по ID или визитке", color = SpotifyTextPrimary) },
            text = {
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Введите ID (VM-123456), @ник или код VMU:...") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (codeInput.isNotBlank()) {
                        onAddFriendByCode(codeInput)
                        showAddCodeDialog = false
                    }
                }) {
                    Text("Добавить", color = SpotifyGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCodeDialog = false }) {
                    Text("Отмена", color = SpotifyTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PeerAvatar(friend: FriendEntity, size: Int = 46) {
    val isSelf = friend.id == SocialRepository.SELF_NOTES_ID
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(if (isSelf) SpotifyGreen.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.1f))
            .border(1.dp, if (isSelf) SpotifyGreen else Color.White.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            isSelf -> Icon(Icons.Default.Bookmark, null, tint = SpotifyGreen, modifier = Modifier.size((size * 0.5f).dp))
            !friend.avatarUrl.isNullOrBlank() -> AsyncImage(
                model = friend.avatarUrl,
                contentDescription = friend.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> Icon(Icons.Default.Person, null, tint = SpotifyTextPrimary, modifier = Modifier.size((size * 0.52f).dp))
        }
    }
}

@Composable
private fun FriendRowCard(
    friend: FriendEntity,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    VibeGlassCard(onClick = onClick, cornerRadius = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PeerAvatar(friend)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SpotifyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (friend.nowPlayingTitle.isNotBlank()) {
                    Text(
                        text = "♪ Слушает: ${friend.nowPlayingArtist} — ${friend.nowPlayingTitle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val sub = if (friend.id == SocialRepository.SELF_NOTES_ID) {
                        friend.bio
                    } else {
                        val idTag = friend.publicId.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                        "@${friend.username}$idTag"
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelMedium,
                        color = SpotifyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    msg: ChatMessageEntity,
    onPlayTrack: (title: String, artist: String, artworkUri: String?, remoteId: String, uri: String) -> Unit,
    onApplyTheme: (String) -> Unit
) {
    val timeText = remember(msg.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.createdAt))
    }
    val payload = remember(msg.payloadJson) {
        runCatching { JSONObject(msg.payloadJson) }.getOrNull()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 295.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (msg.isMine) 18.dp else 4.dp,
                        bottomEnd = if (msg.isMine) 4.dp else 18.dp
                    )
                )
                .background(
                    if (msg.isMine) SpotifyGreen.copy(alpha = 0.22f)
                    else Color.White.copy(alpha = 0.09f)
                )
                .border(
                    1.dp,
                    if (msg.isMine) SpotifyGreen.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f),
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (msg.isMine) 18.dp else 4.dp,
                        bottomEnd = if (msg.isMine) 4.dp else 18.dp
                    )
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (msg.msgType) {
                "TRACK" -> {
                    val tTitle = payload?.optString("title").orEmpty().ifBlank { msg.body }
                    val tArtist = payload?.optString("artist").orEmpty()
                    val tArt = payload?.optString("artworkUri").orEmpty().takeIf { it.isNotBlank() }
                    val tRemoteId = payload?.optString("remoteId").orEmpty()
                    val tUri = payload?.optString("uri").orEmpty()

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(tArt, tTitle, 44.dp, 8.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Трек от друга", fontSize = 10.sp, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                            Text(tTitle, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (tArtist.isNotBlank()) {
                                Text(tArtist, color = SpotifyTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Button(
                        onClick = { onPlayTrack(tTitle, tArtist, tArt, tRemoteId, tUri) },
                        colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Слушать", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                "THEME" -> {
                    val themeName = payload?.optString("name").orEmpty().ifBlank { msg.body }
                    val code = payload?.optString("code").orEmpty()

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SpotifyGreen.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Palette, null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Стиль оформления", fontSize = 10.sp, color = SpotifyGreen, fontWeight = FontWeight.Bold)
                            Text(themeName, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (code.isNotBlank()) {
                        Button(
                            onClick = { onApplyTheme(code) },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Применить стиль", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    Text(msg.body, color = SpotifyTextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                text = timeText,
                fontSize = 10.sp,
                color = SpotifyTextSecondary,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareTrackToFriendSheet(
    track: TrackEntity,
    friends: List<FriendEntity>,
    onSelectFriend: (FriendEntity) -> Unit,
    onOpenSocialHub: () -> Unit,
    onDismiss: () -> Unit
) {
    val chatPeers = friends.filter { it.status == "SELF_NOTES" || it.status == "ACCEPTED" }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1B24)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Отправить трек другу в чат", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(track.artworkUri, track.title, 44.dp, 8.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = SpotifyTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (chatPeers.isEmpty()) {
                Text("Пока нет добавленных друзей — откройте «Друзья и чат», чтобы создать профиль или добавить друга.", color = SpotifyTextSecondary)
                Button(
                    onClick = {
                        onDismiss()
                        onOpenSocialHub()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Открыть «Друзья и чат»", fontWeight = FontWeight.Bold)
                }
            } else {
                chatPeers.forEach { peer ->
                    FriendRowCard(
                        friend = peer,
                        trailing = {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить", tint = SpotifyGreen)
                        },
                        onClick = {
                            onSelectFriend(peer)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}
