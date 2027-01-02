package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.AuthSession
import com.vibemusic.desktop.core.ChatMessage
import com.vibemusic.desktop.core.CommunityTrack
import com.vibemusic.desktop.core.FriendProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

sealed class SignUpResult {
    data class SignedIn(val session: AuthSession) : SignUpResult()
    data class ConfirmationRequired(val email: String) : SignUpResult()
}

class SupabaseClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8")
    private fun base(url: String): String = url.trim().trimEnd('/')

    private fun Request.Builder.auth(key: String, bearer: String? = null): Request.Builder {
        val cleanKey = key.trim()
        val cleanBearer = bearer?.trim()?.takeIf { it.isNotBlank() }
        header("apikey", cleanKey)
        if (cleanBearer != null) {
            header("Authorization", "Bearer $cleanBearer")
        } else if (!cleanKey.startsWith("sb_publishable_")) {
            header("Authorization", "Bearer $cleanKey")
        }
        return this
    }

    private fun friendlyError(raw: String, code: Int): String {
        val text = runCatching {
            val o = json.parseToJsonElement(raw).jsonObject
            listOf("msg", "error_description", "message", "error", "hint")
                .firstNotNullOfOrNull { k -> o[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } }
        }.getOrNull() ?: "HTTP $code"
        val marker = "ARTIST_IMPERSONATION:"
        val idx = text.indexOf(marker)
        val msg = if (idx >= 0) text.substring(idx + marker.length).trim() else text
        return when {
            msg.contains("Invalid login credentials", true) -> "Неверный email или пароль"
            msg.contains("Email not confirmed", true) -> "Почта не подтверждена — введите код из письма"
            msg.contains("Signups not allowed for otp", true) -> "Аккаунт с этим email не найден"
            msg.contains("Token has expired", true) || msg.contains("otp_expired", true) ||
                msg.contains("is invalid", true) -> "Код устарел или неверен. Запросите новый."
            msg.contains("only request this after", true) -> "Подождите 60 секунд перед повторной отправкой кода."
            msg.contains("rate limit", true) || code == 429 -> "Слишком много писем. Проверьте «Спам» или повторите позже."
            msg.contains("already registered", true) -> "Этот email уже зарегистрирован"
            msg.contains("duplicate key", true) -> "Такое имя пользователя уже занято"
            msg.contains("schema cache", true) &&
                (msg.contains("community_tracks", true) || msg.contains("comunity_tracks", true)) ->
                "Supabase не видит таблицу общего чарта в API-схеме выбранного проекта. Проверьте адрес сервера и применена ли на этом проекте базовая миграция VibeMusic. Не создавайте таблицу вручную."
            else -> msg
        }
    }

    private fun execute(request: Request): String = client.newCall(request).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error(friendlyError(body, resp.code))
        body
    }

    private fun obj(body: String): JsonObject =
        runCatching { json.parseToJsonElement(body).jsonObject }.getOrDefault(JsonObject(emptyMap()))

    private fun arr(body: String): JsonArray =
        runCatching { json.parseToJsonElement(body).jsonArray }.getOrDefault(JsonArray(emptyList()))

    private fun JsonObject.str(name: String, fallback: String = ""): String =
        this[name]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" } ?: fallback

    private fun JsonObject.bool(name: String, fallback: Boolean = false): Boolean =
        this[name]?.jsonPrimitive?.booleanOrNull ?: fallback

    private fun JsonObject.int(name: String, fallback: Int = 0): Int =
        this[name]?.jsonPrimitive?.intOrNull ?: fallback

    suspend fun testConnection(url: String, key: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(url.startsWith("http")) { "Укажите URL вида https://xxxx.supabase.co" }
            require(key.trim().length >= 20) { "Укажите корректный publishable/anon key" }
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/community_tracks?select=id&limit=1")
                .auth(key)
                .get()
                .build()
            execute(req)
            "Подключение работает."
        }
    }

    suspend fun signUp(
        url: String,
        key: String,
        email: String,
        password: String,
        username: String,
        displayName: String
    ): Result<SignUpResult> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("email", email.trim())
                put("password", password)
                putJsonObject("data") {
                    put("username", username)
                    put("display_name", displayName)
                }
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/auth/v1/signup?redirect_to=${enc("vibemusic://auth/callback")}")
                .auth(key)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            val response = obj(execute(req))
            val token = response.str("access_token")
            val refresh = response.str("refresh_token")
            val user = response["user"]?.jsonObject ?: response
            val uid = user.str("id")
            if (token.isBlank() || uid.isBlank()) {
                return@runCatching SignUpResult.ConfirmationRequired(email.trim())
            }
            upsertProfile(url, key, token, uid, username, displayName, "", null, true).getOrThrow()
            val profile = fetchProfileById(url, key, token, uid)
            SignUpResult.SignedIn(
                AuthSession(
                    userId = uid,
                    publicId = profile?.str("public_id").orEmpty(),
                    email = email.trim(),
                    username = username,
                    displayName = displayName.ifBlank { username },
                    bio = profile?.str("bio").orEmpty(),
                    avatarUrl = profile?.str("avatar_url")?.takeIf { it.startsWith("http") },
                    role = profile?.str("role", "user") ?: "user",
                    verifiedArtistName = profile?.str("verified_artist_name").orEmpty(),
                    accessToken = token,
                    refreshToken = refresh
                )
            )
        }
    }

    suspend fun verifyPasswordAndSendLoginOtp(
        url: String,
        key: String,
        email: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("email", email.trim())
                put("password", password)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/auth/v1/token?grant_type=password")
                .auth(key)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            val preToken = obj(execute(req)).str("access_token")
            if (preToken.isNotBlank()) {
                runCatching {
                    val logout = Request.Builder()
                        .url("${base(url)}/auth/v1/logout?scope=local")
                        .auth(key, preToken)
                        .post("".toRequestBody(jsonMedia))
                        .build()
                    client.newCall(logout).execute().close()
                }
            }
            sendLoginOtp(url, key, email).getOrThrow()
            email.trim()
        }
    }

    suspend fun sendLoginOtp(url: String, key: String, email: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("create_user", false)
                }.toString()
                val req = Request.Builder()
                    .url("${base(url)}/auth/v1/otp")
                    .auth(key)
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                execute(req)
                Unit
            }
        }

    suspend fun verifyEmailOtp(
        url: String,
        key: String,
        email: String,
        codeRaw: String,
        isLogin: Boolean = false
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val code = codeRaw.trim().filter { it.isDigit() }
            require(code.length in 6..8) { "Введите 6–8-значный код из письма" }
            val types = if (isLogin) listOf("email", "magiclink", "signup") else listOf("signup", "email")
            var lastError: Throwable? = null
            var response: JsonObject? = null
            for (type in types) {
                val attempt = runCatching {
                    val payload = buildJsonObject {
                        put("email", email.trim())
                        put("token", code)
                        put("type", type)
                    }.toString()
                    val req = Request.Builder()
                        .url("${base(url)}/auth/v1/verify")
                        .auth(key)
                        .post(payload.toRequestBody(jsonMedia))
                        .build()
                    obj(execute(req))
                }
                if (attempt.isSuccess) {
                    response = attempt.getOrNull()
                    break
                }
                lastError = attempt.exceptionOrNull()
            }
            val verified = response ?: throw (lastError ?: IllegalStateException("Неверный код"))
            val token = verified.str("access_token")
            val refresh = verified.str("refresh_token")
            val user = verified["user"]?.jsonObject ?: JsonObject(emptyMap())
            val uid = user.str("id")
            require(token.isNotBlank() && uid.isNotBlank()) { "Не удалось завершить вход" }
            val profile = fetchProfileById(url, key, token, uid)
            val meta = user["user_metadata"]?.jsonObject ?: JsonObject(emptyMap())
            val fallbackUsername = email.substringBefore("@").ifBlank { "user_${uid.take(6)}" }
            val username = profile?.str("username").orEmpty().ifBlank {
                meta.str("username").ifBlank { fallbackUsername }
            }
            AuthSession(
                userId = uid,
                publicId = profile?.str("public_id").orEmpty(),
                email = email.trim(),
                username = username,
                displayName = profile?.str("display_name").orEmpty().ifBlank {
                    meta.str("display_name").ifBlank { meta.str("full_name").ifBlank { username } }
                },
                bio = profile?.str("bio").orEmpty(),
                avatarUrl = profile?.str("avatar_url")?.takeIf { it.startsWith("http") },
                role = profile?.str("role", "user") ?: "user",
                verifiedArtistName = profile?.str("verified_artist_name").orEmpty(),
                accessToken = token,
                refreshToken = refresh,
                shareListening = profile?.bool("share_listening", true) ?: true
            )
        }
    }

    suspend fun exchangeGoogleOAuthCode(
        url: String,
        key: String,
        authCode: String,
        codeVerifier: String
    ): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            require(authCode.isNotBlank()) { "Google не вернул код авторизации" }
            require(codeVerifier.isNotBlank()) { "Потерян проверочный код OAuth. Запустите вход ещё раз." }
            val payload = buildJsonObject {
                put("auth_code", authCode)
                put("code_verifier", codeVerifier)
            }.toString()
            val tokenRequest = Request.Builder()
                .url("${base(url)}/auth/v1/token?grant_type=pkce")
                .auth(key)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            val tokens = obj(execute(tokenRequest))
            val accessToken = tokens.str("access_token")
            val refreshToken = tokens.str("refresh_token")
            require(accessToken.isNotBlank() && refreshToken.isNotBlank()) {
                "Supabase не вернул сессию Google"
            }

            val user = tokens["user"]?.jsonObject ?: run {
                val userRequest = Request.Builder()
                    .url("${base(url)}/auth/v1/user")
                    .auth(key, accessToken)
                    .get()
                    .build()
                obj(execute(userRequest))
            }
            val uid = user.str("id")
            require(uid.isNotBlank()) { "Не удалось подтвердить Google-аккаунт" }
            val email = user.str("email")
            val metadata = user["user_metadata"]?.jsonObject ?: JsonObject(emptyMap())
            var profile = fetchProfileById(url, key, accessToken, uid)

            if (profile == null) {
                val fallbackUsername = email.substringBefore("@").ifBlank { "user_${uid.take(6)}" }
                val username = metadata.str("username").ifBlank { fallbackUsername }
                val displayName = metadata.str("display_name")
                    .ifBlank { metadata.str("full_name").ifBlank { metadata.str("name").ifBlank { username } } }
                upsertProfile(url, key, accessToken, uid, username, displayName, "", null, true).getOrThrow()
                profile = fetchProfileById(url, key, accessToken, uid)
            }

            val fallbackUsername = email.substringBefore("@").ifBlank { "user_${uid.take(6)}" }
            val username = profile?.str("username").orEmpty().ifBlank {
                metadata.str("username").ifBlank { fallbackUsername }
            }
            AuthSession(
                userId = uid,
                publicId = profile?.str("public_id").orEmpty(),
                email = email,
                username = username,
                displayName = profile?.str("display_name").orEmpty().ifBlank {
                    metadata.str("display_name").ifBlank {
                        metadata.str("full_name").ifBlank { metadata.str("name").ifBlank { username } }
                    }
                },
                bio = profile?.str("bio").orEmpty(),
                avatarUrl = profile?.str("avatar_url")?.takeIf { it.startsWith("http") },
                role = profile?.str("role", "user") ?: "user",
                verifiedArtistName = profile?.str("verified_artist_name").orEmpty(),
                accessToken = accessToken,
                refreshToken = refreshToken,
                shareListening = profile?.bool("share_listening", true) ?: true
            )
        }
    }

    suspend fun refreshSession(url: String, key: String, refreshToken: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject { put("refresh_token", refreshToken) }.toString()
                val req = Request.Builder()
                    .url("${base(url)}/auth/v1/token?grant_type=refresh_token")
                    .auth(key)
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                val o = obj(execute(req))
                o.str("access_token") to o.str("refresh_token")
            }
        }

    suspend fun fetchProfileById(url: String, key: String, token: String, uid: String): JsonObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${base(url)}/rest/v1/profiles?id=eq.${enc(uid)}&select=*&limit=1")
                    .auth(key, token)
                    .get()
                    .build()
                arr(execute(req)).firstOrNull()?.jsonObject
            }.getOrNull()
        }

    suspend fun uploadStorageFile(
        url: String,
        key: String,
        token: String,
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.isNotEmpty()) { "Файл изображения пустой" }
            require(bytes.size <= 12 * 1024 * 1024) { "Размер аватара не должен превышать 12 МБ" }
            val safePath = objectPath.trimStart('/').split('/').joinToString("/") { enc(it) }
            val request = Request.Builder()
                .url("${base(url)}/storage/v1/object/$bucket/$safePath")
                .auth(key, token)
                .header("x-upsert", "true")
                .header("Cache-Control", "3600")
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()
            execute(request)
            "${base(url)}/storage/v1/object/public/$bucket/$safePath"
        }
    }

    suspend fun upsertProfile(
        url: String,
        key: String,
        token: String,
        userId: String,
        username: String,
        displayName: String,
        bio: String,
        avatarUrl: String?,
        shareListening: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("id", userId)
                put("username", username)
                put("display_name", displayName)
                put("bio", bio)
                if (avatarUrl != null) put("avatar_url", avatarUrl)
                put("share_listening", shareListening)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/profiles")
                .auth(key, token)
                .header("Prefer", "resolution=merge-duplicates")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun updateNowPlaying(
        url: String, key: String, token: String, userId: String, title: String, artist: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("now_playing_title", title)
                put("now_playing_artist", artist)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/profiles?id=eq.${enc(userId)}")
                .auth(key, token)
                .patch(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun searchProfiles(
        url: String, key: String, token: String, query: String, excludeId: String
    ): Result<List<FriendProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim().removePrefix("@")
            require(clean.length >= 2) { "Введите минимум 2 символа" }
            val filter = "or=(public_id.ilike.*${enc(clean)}*,username.ilike.*${enc(clean)}*,display_name.ilike.*${enc(clean)}*)&id=neq.${enc(excludeId)}&select=*&limit=20"
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/profiles?$filter")
                .auth(key, token)
                .get()
                .build()
            arr(execute(req)).mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                FriendProfile(
                    id = o.str("id"),
                    publicId = o.str("public_id"),
                    username = o.str("username"),
                    displayName = o.str("display_name").ifBlank { o.str("username") },
                    bio = o.str("bio"),
                    avatarUrl = o.str("avatar_url").takeIf { it.startsWith("http") },
                    status = "SEARCH_RESULT",
                    nowPlayingTitle = if (o.bool("share_listening", true)) o.str("now_playing_title") else "",
                    nowPlayingArtist = if (o.bool("share_listening", true)) o.str("now_playing_artist") else ""
                )
            }
        }
    }

    suspend fun fetchFriends(
        url: String, key: String, token: String, myUserId: String
    ): Result<List<FriendProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/friendships?or=(requester_id.eq.${enc(myUserId)},addressee_id.eq.${enc(myUserId)})&select=*")
                .auth(key, token)
                .get()
                .build()
            val edges = arr(execute(req)).mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            if (edges.isEmpty()) return@runCatching emptyList()
            val peerIds = edges.mapNotNull { edge ->
                val requester = edge.str("requester_id")
                val addressee = edge.str("addressee_id")
                when {
                    requester == myUserId -> addressee
                    addressee == myUserId -> requester
                    else -> null
                }
            }.distinct()
            if (peerIds.isEmpty()) return@runCatching emptyList()
            val inFilter = peerIds.joinToString(",") { enc(it) }
            val profilesReq = Request.Builder()
                .url("${base(url)}/rest/v1/profiles?id=in.($inFilter)&select=*")
                .auth(key, token)
                .get()
                .build()
            val profiles = arr(execute(profilesReq)).mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                .associateBy { it.str("id") }
            edges.mapNotNull { edge ->
                val requester = edge.str("requester_id")
                val addressee = edge.str("addressee_id")
                val peerId = if (requester == myUserId) addressee else requester
                val p = profiles[peerId] ?: return@mapNotNull null
                val edgeStatus = edge.str("status", "PENDING")
                val displayStatus = when {
                    edgeStatus == "ACCEPTED" -> "ACCEPTED"
                    addressee == myUserId -> "INCOMING"
                    else -> "OUTGOING"
                }
                FriendProfile(
                    id = peerId,
                    publicId = p.str("public_id"),
                    username = p.str("username"),
                    displayName = p.str("display_name").ifBlank { p.str("username") },
                    bio = p.str("bio"),
                    avatarUrl = p.str("avatar_url").takeIf { it.startsWith("http") },
                    status = displayStatus,
                    nowPlayingTitle = if (p.bool("share_listening", true)) p.str("now_playing_title") else "",
                    nowPlayingArtist = if (p.bool("share_listening", true)) p.str("now_playing_artist") else ""
                )
            }
        }
    }

    suspend fun sendFriendRequest(
        url: String, key: String, token: String, myId: String, peerId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("requester_id", myId)
                put("addressee_id", peerId)
                put("status", "PENDING")
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/friendships")
                .auth(key, token)
                .header("Prefer", "resolution=merge-duplicates")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun acceptFriendRequest(
        url: String, key: String, token: String, myId: String, peerId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("status", "ACCEPTED") }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/friendships?requester_id=eq.${enc(peerId)}&addressee_id=eq.${enc(myId)}")
                .auth(key, token)
                .patch(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun removeFriend(
        url: String, key: String, token: String, myId: String, peerId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val filter = "or=(and(requester_id.eq.${enc(myId)},addressee_id.eq.${enc(peerId)}),and(requester_id.eq.${enc(peerId)},addressee_id.eq.${enc(myId)}))"
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/friendships?$filter")
                .auth(key, token)
                .delete()
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun fetchMessages(
        url: String, key: String, token: String, myId: String, peerId: String
    ): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val filter = "or=(and(sender_id.eq.${enc(myId)},receiver_id.eq.${enc(peerId)}),and(sender_id.eq.${enc(peerId)},receiver_id.eq.${enc(myId)}))&order=created_at.asc&limit=200"
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/messages?$filter")
                .auth(key, token)
                .get()
                .build()
            arr(execute(req)).mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val sender = o.str("sender_id")
                ChatMessage(
                    id = o.str("id"),
                    senderId = sender,
                    isMine = sender == myId,
                    body = o.str("body"),
                    type = o.str("msg_type", "TEXT") ?: "TEXT",
                    payloadJson = o.str("payload_json"),
                    createdAt = parseTime(o.str("created_at"))
                )
            }
        }
    }

    suspend fun sendMessage(
        url: String, key: String, token: String, senderId: String, receiverId: String,
        body: String, type: String = "TEXT", payloadJson: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("sender_id", senderId)
                put("receiver_id", receiverId)
                put("body", body)
                put("msg_type", type)
                put("payload_json", payloadJson)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/messages")
                .auth(key, token)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun fetchCommunityTracks(url: String, key: String, limit: Int = 100): Result<List<CommunityTrack>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${base(url)}/rest/v1/community_tracks?moderation_status=eq.approved&order=created_at.desc&limit=$limit&select=*")
                    .auth(key)
                    .get()
                    .build()
                arr(execute(req)).mapNotNull { el ->
                    val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                    CommunityTrack(
                        id = o.str("id"),
                        uploaderId = o.str("uploader_id"),
                        uploaderPublicId = o.str("uploader_public_id"),
                        title = o.str("title"),
                        artist = o.str("artist"),
                        genre = o.str("genre"),
                        description = o.str("description"),
                        socialLink = o.str("social_link"),
                        audioUrl = o.str("audio_url"),
                        coverUrl = o.str("cover_url").takeIf { it.startsWith("http") },
                        plays = o.int("plays_count"),
                        likes = o.int("likes_count"),
                        artistVerified = o.bool("artist_verified"),
                        moderationStatus = o.str("moderation_status", "approved"),
                        reportsCount = o.int("reports_count"),
                        createdAt = o.str("created_at")
                    )
                }
            }
        }

    suspend fun incrementCommunityTrackPlay(
        url: String,
        key: String,
        trackId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = trackId.trim().lowercase()
            require(Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$").matches(cleanId)) {
                "Некорректный ID community-трека"
            }
            val payload = buildJsonObject { put("p_track_id", cleanId) }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/rpc/increment_community_track_play")
                .auth(key)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun publishCommunityTrack(
        url: String, key: String, token: String,
        title: String, artist: String, genre: String, description: String,
        socialLink: String, audioUrl: String, coverUrl: String?, durationMs: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ArtistVerificationGuard.check(title, artist)
            val payload = buildJsonObject {
                put("title", title.trim())
                put("artist", artist.trim())
                put("genre", genre.ifBlank { "Независимый" })
                put("description", description)
                put("social_link", socialLink)
                put("duration_ms", durationMs)
                put("audio_url", audioUrl)
                put("cover_url", coverUrl)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/community_tracks")
                .auth(key, token)
                .header("Prefer", "return=minimal")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun uploadStorageFile(
        url: String, key: String, token: String, bucket: String, objectPath: String,
        file: File, contentType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists()) { "Файл не найден" }
            val raw = file.readBytes().toRequestBody(contentType.toMediaType())
            val req = Request.Builder()
                .url("${base(url)}/storage/v1/object/$bucket/${enc(objectPath).replace("%2F", "/")}")
                .auth(key, token)
                .header("x-upsert", "true")
                .post(raw)
                .build()
            execute(req)
            "${base(url)}/storage/v1/object/public/$bucket/$objectPath"
        }
    }

    suspend fun reportTrack(
        url: String, key: String, token: String, trackId: String, reporterId: String, reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("track_id", trackId)
                put("reporter_id", reporterId)
                put("reason", reason)
            }.toString()
            val req = Request.Builder()
                .url("${base(url)}/rest/v1/track_reports")
                .auth(key, token)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            execute(req)
            Unit
        }
    }

    suspend fun deleteAccount(url: String, key: String, token: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${base(url)}/rest/v1/rpc/delete_my_account")
                    .auth(key, token)
                    .post("{}".toRequestBody(jsonMedia))
                    .build()
                execute(req)
                Unit
            }
        }

    private fun parseTime(raw: String): Long = runCatching {
        OffsetDateTime.parse(raw).toInstant().toEpochMilli()
    }.getOrDefault(System.currentTimeMillis())
}

/** Client-side mirror of the Android guard; the Supabase trigger remains the source of truth. */
object ArtistVerificationGuard {
    private val reserved = setOf(
        "madkid", "madk1d", "villian", "face", "macan", "egorkreed", "morgenshtern",
        "toxis", "miyagi", "scriptonite", "oxxxymiron", "kizaru", "bigbabytape",
        "friendlythug52ngg", "icegergert", "tfest", "pharaoh", "basta", "zivert",
        "instasamka", "dora", "thrillpill", "drake", "theweeknd", "travisscott",
        "kanyewest", "billieeilish", "taylorswift", "eminem", "playboicarti",
        "kendricklamar", "postmalone", "badbunny"
    )

    fun normalize(raw: String): String = raw.lowercase()
        .replace("ё", "е")
        .replace(" ", "")
        .replace("-", "")
        .replace("_", "")
        .replace(Regex("[^a-zа-я0-9]"), "")
        .let { s ->
            s.replace("а", "a").replace("е", "e").replace("о", "o").replace("р", "p")
                .replace("с", "c").replace("у", "y").replace("х", "x").replace("к", "k")
                .replace("м", "m").replace("т", "t").replace("в", "b").replace("н", "h")
                .replace("0", "o").replace("1", "i").replace("3", "e").replace("4", "a")
                .replace("5", "s").replace("7", "t")
        }

    fun check(title: String, artist: String) {
        require(title.trim().length >= 2) { "Название трека слишком короткое" }
        val parts = artist.split(Regex("(?i)\\s*(?:,|&|feat\\.?|ft\\.?|\\sx\\s|\\sи\\s)\\s*"))
        for (part in parts) {
            val slug = normalize(part)
            if (slug.length >= 2 && slug in reserved) {
                throw IllegalArgumentException(
                    "Имя артиста «${part.trim()}» защищено. Подтвердите авторство в профиле или используйте свой псевдоним."
                )
            }
        }
    }
}

/** Email typo / disposable / MX guard, mirroring the Android EmailDomainValidator. */
object EmailDomainValidator {
    private val popular = mapOf(
        "gmail.com" to "gmail.com", "googlemail.com" to "googlemail.com",
        "yandex.ru" to "yandex.ru", "yandex.com" to "yandex.com", "ya.ru" to "ya.ru",
        "mail.ru" to "mail.ru", "mail.com" to "mail.com",
        "bk.ru" to "bk.ru", "list.ru" to "list.ru", "inbox.ru" to "inbox.ru",
        "rambler.ru" to "rambler.ru", "icloud.com" to "icloud.com",
        "outlook.com" to "outlook.com", "hotmail.com" to "hotmail.com",
        "yahoo.com" to "yahoo.com", "proton.me" to "proton.me",
        "protonmail.com" to "protonmail.com", "vk.com" to "vk.com"
    )
    private val disposableRoots = setOf(
        "tempmail", "temp-mail", "10minutemail", "guerrillamail", "mailinator", "yopmail",
        "sharklasers", "trashmail", "dispostable", "fakeinbox", "getnada", "maildrop",
        "mohmal", "emailondeck", "throwawaymail", "mintemail", "dropmail", "tempr",
        "spambox", "mailnesia"
    )
    private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).build()
    private val regex = Regex("^[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})$")

    /**
     * Pure offline syntax, disposable-root, and provider-typo check.
     * Returns null when syntax/domain checks pass, or a user-facing Russian error message.
     */
    fun validateSyntaxAndDomain(email: String): String? {
        val raw = email.trim()
        if (raw.contains("..")) return "Введите корректный адрес почты (например, name@gmail.com)."
        val domain = regex.find(raw)?.groupValues?.getOrNull(1)?.lowercase()
            ?: return "Введите корректный адрес почты (например, name@gmail.com)."
        val parts = domain.split('.')
        val firstLabel = parts.firstOrNull().orEmpty()
        if (parts.any { it.isBlank() } || firstLabel.isBlank()) {
            return "Введите корректный адрес почты (например, name@gmail.com)."
        }
        val isDisposable = disposableRoots.any { root ->
            firstLabel == root || firstLabel.startsWith("$root-") || domain == root || domain.startsWith("$root.")
        }
        if (isDisposable) return "Одноразовые и временные почты не поддерживаются."

        if (domain in popular) return null
        val tld = parts.lastOrNull().orEmpty()
        val providerTypo = if (parts.size == 2) {
            when (firstLabel) {
                "gmail" -> "gmail.com"
                "gamil", "gmial", "gmai", "gnail", "gmaill", "gimail", "gmsil", "gmal", "gmaiil" -> "gmail.com"
                "googlemail" -> "googlemail.com"
                "yandex" -> if (domain !in setOf("yandex.ru", "yandex.com", "yandex.by", "yandex.kz", "yandex.ua")) "yandex.ru" else null
                "yande", "yadnex", "yndex", "yamdex" -> "yandex.ru"
                "ya" -> "ya.ru"
                "mail" -> if (domain !in setOf("mail.ru", "mail.com")) "mail.ru" else null
                "maill", "mial", "mal" -> if (tld == "ru") "mail.ru" else null
                "bk" -> "bk.ru"
                "list" -> "list.ru"
                "inbox" -> "inbox.ru"
                "rambler" -> "rambler.ru"
                "icloud" -> "icloud.com"
                "outlook" -> "outlook.com"
                "hotmail" -> "hotmail.com"
                "proton" -> "proton.me"
                "protonmail" -> "protonmail.com"
                "vk" -> "vk.com"
                else -> null
            }
        } else null
        if (providerTypo != null) return "Похоже на опечатку: вы имели в виду @$providerTypo?"

        val levenshteinTypo = popular.keys.firstOrNull { known ->
            known != domain && levenshtein(known, domain) == 1
        }
        if (levenshteinTypo != null) return "Похоже на опечатку: вы имели в виду @$levenshteinTypo?"
        return null
    }

    suspend fun validate(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val offlineErr = validateSyntaxAndDomain(email)
            require(offlineErr == null) { offlineErr ?: "Введите корректный email" }
            val domain = regex.find(email.trim())!!.groupValues[1].lowercase()
            if (domain !in popular) {
                val url = "https://cloudflare-dns.com/dns-query?name=${URLEncoder.encode(domain, "UTF-8")}&type=MX"
                val req = Request.Builder().url(url).header("Accept", "application/dns-json").get().build()
                val body = http.newCall(req).execute().use { it.body?.string().orEmpty() }
                val answer = runCatching {
                    Json.parseToJsonElement(body).jsonObject["Answer"]?.jsonArray
                }.getOrNull()
                require(!answer.isNullOrEmpty()) { "У домена @$domain нет MX-записей — проверьте адрес" }
            }
        }
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            dp[i][j] = minOf(
                dp[i - 1][j] + 1,
                dp[i][j - 1] + 1,
                dp[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
            )
        }
        return dp[a.length][b.length]
    }
}
