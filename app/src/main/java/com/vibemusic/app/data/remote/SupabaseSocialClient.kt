package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.ChatMessageEntity
import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.local.FriendEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

data class CloudAuthSession(
    val userId: String,
    val publicId: String,
    val email: String,
    val username: String,
    val displayName: String,
    val bio: String,
    val avatarUrl: String?,
    val role: String,
    val verifiedArtistName: String,
    val accessToken: String,
    val refreshToken: String,
    val shareListening: Boolean
)

data class PublishedCloudTrackMeta(
    val remoteId: String,
    val uploaderPublicId: String,
    val moderationStatus: String,
    val isArtistVerified: Boolean
)

sealed class CloudSignUpResult {
    data class SignedIn(val session: CloudAuthSession) : CloudSignUpResult()
    data class ConfirmationRequired(val email: String) : CloudSignUpResult()
}

class SupabaseSocialClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8")

    private fun baseUrl(url: String): String = url.trim().trimEnd('/')

    private fun parseIsoTimeMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return System.currentTimeMillis()
        return runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
    }

    private fun authHeaders(anonKey: String, bearer: String? = null): Request.Builder.() -> Unit = {
        val cleanKey = anonKey.trim()
        val cleanBearer = bearer?.trim()?.takeIf { it.isNotBlank() }
        header("apikey", cleanKey)
        if (cleanBearer != null) {
            header("Authorization", "Bearer $cleanBearer")
        } else if (!cleanKey.startsWith("sb_publishable_")) {
            header("Authorization", "Bearer $cleanKey")
        }
    }

    private fun extractError(bodyStr: String, code: Int): String {
        val parsed = runCatching {
            val obj = JSONObject(bodyStr)
            obj.optString("msg").takeIf { it.isNotBlank() }
                ?: obj.optString("error_description").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("error").takeIf { it.isNotBlank() }
        }.getOrNull() ?: return "HTTP $code"
        val marker = "ARTIST_IMPERSONATION:"
        val idx = parsed.indexOf(marker)
        val unwrapped = if (idx >= 0) parsed.substring(idx + marker.length).trim() else parsed
        return when {
            unwrapped.contains("Invalid login credentials", ignoreCase = true) -> "Неверный email или пароль"
            unwrapped.contains("Email not confirmed", ignoreCase = true) -> "Почта ещё не подтверждена — введите код из письма"
            unwrapped.contains("Signups not allowed for otp", ignoreCase = true) -> "Аккаунт с этим Email не найден"
            unwrapped.contains("Token has expired", ignoreCase = true) ||
                unwrapped.contains("otp_expired", ignoreCase = true) ||
                unwrapped.contains("is invalid", ignoreCase = true) ->
                "Код устарел или неверен. Введите самый последний код из письма или запросите новый."
            unwrapped.contains("only request this after", ignoreCase = true) ->
                "Подождите 60 секунд перед повторной отправкой кода."
            unwrapped.contains("rate limit", ignoreCase = true) || code == 429 ->
                "Превышен лимит отправки писем. Проверьте папку «Спам» или повторите чуть позже."
            else -> unwrapped
        }
    }

    fun buildGoogleOAuthUrl(url: String, codeChallenge: String): String {
        require(codeChallenge.matches(Regex("^[A-Za-z0-9_-]{43}$"))) {
            "Некорректный Google OAuth PKCE challenge"
        }
        val base = baseUrl(url)
        val redirect = enc("vibemusic://auth/callback")
        return "$base/auth/v1/authorize" +
            "?provider=google&redirect_to=$redirect" +
            "&code_challenge=$codeChallenge&code_challenge_method=s256" +
            "&prompt=select_account"
    }

    fun buildAppleOAuthUrl(url: String): String {
        val base = baseUrl(url)
        val redirect = enc("vibemusic://auth/callback")
        return "$base/auth/v1/authorize?provider=apple&redirect_to=$redirect"
    }

    suspend fun isGoogleProviderEnabled(url: String, anonKey: String): Boolean =
        checkOAuthProvider(url, anonKey, "google").getOrDefault(false)

    suspend fun isAppleProviderEnabled(url: String, anonKey: String): Boolean =
        checkOAuthProvider(url, anonKey, "apple").getOrDefault(false)

    /**
     * Checks provider configuration without treating network/HTTP/JSON errors
     * as "provider disabled". Callers that need to diagnose sign-in must use
     * this Result-returning method rather than the legacy Boolean helpers.
     */
    suspend fun checkOAuthProvider(
        url: String,
        anonKey: String,
        provider: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            require(provider.matches(Regex("^[a-z][a-z0-9_]{1,31}$"))) {
                "Некорректное имя OAuth-провайдера"
            }
            val base = baseUrl(url)
            require(base.startsWith("https://") || base.startsWith("http://")) {
                "Адрес Supabase не настроен"
            }
            require(anonKey.isNotBlank()) { "Ключ Supabase не настроен" }

            val req = Request.Builder()
                .url("$base/auth/v1/settings")
                .apply(authHeaders(anonKey))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val providerEnabled = if (resp.isSuccessful) {
                    runCatching {
                        val external = JSONObject(body).optJSONObject("external")
                        external?.opt(provider) as? Boolean
                    }.getOrNull()
                } else {
                    null
                }
                when (
                    val status = interpretOAuthProviderStatus(
                        httpCode = resp.code,
                        providerEnabled = providerEnabled,
                        responseError = if (resp.isSuccessful) null else extractError(body, resp.code)
                    )
                ) {
                    is OAuthProviderStatusResult.Available -> status.enabled
                    is OAuthProviderStatusResult.Failed -> error(status.reason)
                }
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
            }
        }
    }

    suspend fun resendConfirmationEmail(
        url: String,
        anonKey: String,
        email: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("type", "signup")
                put("email", email.trim())
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/resend?redirect_to=${enc("vibemusic://auth/callback")}")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun testConnection(url: String, anonKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            require(base.startsWith("http")) { "Сервер приложения не настроен в этой сборке" }
            require(anonKey.trim().length >= 20) { "Укажите корректный Anon Key" }
            val req = Request.Builder()
                .url("$base/rest/v1/community_tracks?select=id&limit=1")
                .apply(authHeaders(anonKey))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Ошибка сервера (${resp.code}): ${extractError(txt, resp.code)}")
                }
                "Подключение работает."
            }
        }
    }

    suspend fun signUp(
        url: String,
        anonKey: String,
        email: String,
        password: String,
        username: String,
        displayName: String
    ): Result<CloudSignUpResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
                put("data", JSONObject().apply {
                    put("username", username)
                    put("display_name", displayName)
                })
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/signup?redirect_to=${enc("vibemusic://auth/callback")}")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val respJson = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body)
            }
            val token = respJson.optString("access_token")
            val refresh = respJson.optString("refresh_token")
            val userObj = respJson.optJSONObject("user") ?: respJson
            val uid = userObj.optString("id")
            if (token.isBlank() || uid.isBlank()) {
                return@runCatching CloudSignUpResult.ConfirmationRequired(email.trim())
            }
            upsertProfile(
                url = base,
                anonKey = anonKey,
                accessToken = token,
                userId = uid,
                username = username,
                displayName = displayName,
                bio = "",
                avatarUrl = null,
                shareListening = true
            )
            val createdProf = fetchProfileById(base, anonKey, token, uid)
            CloudSignUpResult.SignedIn(
                CloudAuthSession(
                    userId = uid,
                    publicId = createdProf?.optString("public_id", "").orEmpty(),
                    email = email.trim(),
                    username = username,
                    displayName = displayName.ifBlank { username },
                    bio = "",
                    avatarUrl = null,
                    role = createdProf?.optString("role", "user").orEmpty().ifBlank { "user" },
                    verifiedArtistName = createdProf?.optString("verified_artist_name", "").orEmpty().takeIf { it != "null" }.orEmpty(),
                    accessToken = token,
                    refreshToken = refresh,
                    shareListening = true
                )
            )
        }
    }

    suspend fun verifyPasswordAndSendLoginOtp(
        url: String,
        anonKey: String,
        email: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val cleanEmail = email.trim()
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("password", password)
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/token?grant_type=password")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val preToken = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body).optString("access_token")
            }
            // Invalidate pre-2FA session token so user cannot bypass the email code
            if (preToken.isNotBlank()) {
                runCatching {
                    val logoutReq = Request.Builder()
                        .url("$base/auth/v1/logout")
                        .apply(authHeaders(anonKey, preToken))
                        .post("".toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(logoutReq).execute().close()
                }
            }
            sendLoginOtp(base, anonKey, cleanEmail).getOrThrow()
            cleanEmail
        }
    }

    suspend fun sendLoginOtp(
        url: String,
        anonKey: String,
        email: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("create_user", false)
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/otp")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun signIn(
        url: String,
        anonKey: String,
        email: String,
        password: String
    ): Result<CloudAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/token?grant_type=password")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val respJson = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body)
            }
            val token = respJson.optString("access_token")
            val refresh = respJson.optString("refresh_token")
            val userObj = respJson.optJSONObject("user") ?: JSONObject()
            val uid = userObj.optString("id")
            val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
            require(token.isNotBlank() && uid.isNotBlank()) { "Не удалось получить сессию" }

            hydrateSessionFromToken(
                base = base,
                anonKey = anonKey,
                token = token,
                refresh = refresh,
                uid = uid,
                email = email.trim(),
                meta = meta
            )
        }
    }

    suspend fun completeOAuthWithCode(
        url: String,
        anonKey: String,
        authCode: String,
        codeVerifier: String
    ): Result<CloudAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            require(authCode.isNotBlank() && authCode.length <= 2048) {
                "Google не вернул корректный код авторизации"
            }
            require(codeVerifier.matches(Regex("^[A-Za-z0-9_-]{43,128}$"))) {
                "Проверочный код OAuth отсутствует или устарел. Запустите вход ещё раз."
            }
            val payload = JSONObject()
                .put("auth_code", authCode)
                .put("code_verifier", codeVerifier)
                .toString()
            val req = Request.Builder()
                .url("$base/auth/v1/token?grant_type=pkce")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val tokenObj = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body)
            }
            val token = tokenObj.optString("access_token")
            val refresh = tokenObj.optString("refresh_token")
            require(token.isNotBlank() && refresh.isNotBlank()) {
                "Supabase не вернул сессию Google"
            }

            var userObj = tokenObj.optJSONObject("user") ?: JSONObject()
            if (userObj.optString("id").isBlank()) {
                val userReq = Request.Builder()
                    .url("$base/auth/v1/user")
                    .apply(authHeaders(anonKey, token))
                    .get()
                    .build()
                userObj = client.newCall(userReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(extractError(body, resp.code))
                    JSONObject(body)
                }
            }

            val uid = userObj.optString("id")
            val email = userObj.optString("email", "")
            val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
            require(uid.isNotBlank()) { "Не удалось получить профиль Google" }
            hydrateSessionFromToken(
                base = base,
                anonKey = anonKey,
                token = token,
                refresh = refresh,
                uid = uid,
                email = email,
                meta = meta
            )
        }
    }

    suspend fun completeOAuthWithTokens(
        url: String,
        anonKey: String,
        accessToken: String,
        refreshToken: String
    ): Result<CloudAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val req = Request.Builder()
                .url("$base/auth/v1/user")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            val userObj = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body)
            }
            val uid = userObj.optString("id")
            val email = userObj.optString("email", "")
            val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
            require(uid.isNotBlank()) { "Не удалось получить профиль Google" }
            hydrateSessionFromToken(
                base = base,
                anonKey = anonKey,
                token = accessToken,
                refresh = refreshToken,
                uid = uid,
                email = email,
                meta = meta
            )
        }
    }

    suspend fun verifyEmailOtp(
        url: String,
        anonKey: String,
        email: String,
        otpCode: String,
        isLogin: Boolean = false
    ): Result<CloudAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val code = otpCode.trim().filter { it.isDigit() }
            require(code.length in 6..8) { "Введите 6–8-значный код подтверждения из письма" }

            suspend fun attemptVerify(type: String): Result<JSONObject> = runCatching {
                val payload = JSONObject().apply {
                    put("email", email.trim())
                    put("token", code)
                    put("type", type)
                }.toString()
                val req = Request.Builder()
                    .url("$base/auth/v1/verify")
                    .apply(authHeaders(anonKey))
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(extractError(body, resp.code))
                    JSONObject(body)
                }
            }

            val types = if (isLogin) listOf("email", "magiclink", "signup") else listOf("signup", "email")
            var respJson: JSONObject? = null
            var lastError: Throwable? = null
            for (t in types) {
                val res = attemptVerify(t)
                if (res.isSuccess) {
                    respJson = res.getOrNull()
                    break
                } else {
                    lastError = res.exceptionOrNull()
                }
            }
            val validJson = respJson ?: throw (lastError ?: IllegalStateException("Неверный или устаревший код"))
            val token = validJson.optString("access_token")
            val refresh = validJson.optString("refresh_token")
            val userObj = validJson.optJSONObject("user") ?: JSONObject()
            val uid = userObj.optString("id")
            val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
            require(token.isNotBlank() && uid.isNotBlank()) { "Не удалось завершить подтверждение" }

            hydrateSessionFromToken(
                base = base,
                anonKey = anonKey,
                token = token,
                refresh = refresh,
                uid = uid,
                email = email.trim(),
                meta = meta
            )
        }
    }

    suspend fun signInWithGoogleIdToken(
        url: String,
        anonKey: String,
        idToken: String,
        nonce: String = ""
    ): Result<CloudAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("provider", "google")
                put("id_token", idToken)
                if (nonce.isNotBlank()) put("nonce", nonce)
            }.toString()
            val req = Request.Builder()
                .url("$base/auth/v1/token?grant_type=id_token")
                .apply(authHeaders(anonKey))
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            val respJson = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                JSONObject(body)
            }
            val token = respJson.optString("access_token")
            val refresh = respJson.optString("refresh_token")
            val userObj = respJson.optJSONObject("user") ?: JSONObject()
            val uid = userObj.optString("id")
            val email = userObj.optString("email", "")
            val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
            require(token.isNotBlank() && uid.isNotBlank()) { "Не удалось выполнить вход через Google" }

            hydrateSessionFromToken(
                base = base,
                anonKey = anonKey,
                token = token,
                refresh = refresh,
                uid = uid,
                email = email,
                meta = meta
            )
        }
    }

    suspend fun deleteAccount(
        url: String,
        anonKey: String,
        accessToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val req = Request.Builder()
                .url("$base/rest/v1/rpc/delete_my_account")
                .apply(authHeaders(anonKey, accessToken))
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    private suspend fun hydrateSessionFromToken(
        base: String,
        anonKey: String,
        token: String,
        refresh: String,
        uid: String,
        email: String,
        meta: JSONObject
    ): CloudAuthSession {
        var profile = fetchProfileById(base, anonKey, token, uid)
        val metaName = meta.optString("full_name").takeIf { it.isNotBlank() }
            ?: meta.optString("name").takeIf { it.isNotBlank() }
        val metaAvatar = meta.optString("avatar_url").takeIf { it.startsWith("http") }
            ?: meta.optString("picture").takeIf { it.startsWith("http") }
        val fallbackUname = email.substringBefore("@").ifBlank { "user_${uid.take(6)}" }
        val uname = profile?.optString("username")?.takeIf { it.isNotBlank() }
            ?: meta.optString("username").takeIf { it.isNotBlank() }
            ?: fallbackUname
        val dName = profile?.optString("display_name")?.takeIf { it.isNotBlank() }
            ?: meta.optString("display_name").takeIf { it.isNotBlank() }
            ?: metaName
            ?: uname
        val bio = profile?.optString("bio", "") ?: ""
        val avatar = profile?.optString("avatar_url", "")?.takeIf { it.startsWith("http") } ?: metaAvatar
        val share = profile?.optBoolean("share_listening", true) ?: true

        if (profile == null) {
            upsertProfile(base, anonKey, token, uid, uname, dName, bio, avatar, share)
            profile = fetchProfileById(base, anonKey, token, uid)
        }

        val verifiedName = profile?.optString("verified_artist_name", "")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        return CloudAuthSession(
            userId = uid,
            publicId = profile?.optString("public_id", "").orEmpty(),
            email = email,
            username = uname,
            displayName = dName,
            bio = bio,
            avatarUrl = avatar,
            role = profile?.optString("role", "user").orEmpty().ifBlank { "user" },
            verifiedArtistName = verifiedName,
            accessToken = token,
            refreshToken = refresh,
            shareListening = share
        )
    }

    suspend fun refreshSession(url: String, anonKey: String, refreshToken: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = baseUrl(url)
                val payload = JSONObject().put("refresh_token", refreshToken).toString()
                val req = Request.Builder()
                    .url("$base/auth/v1/token?grant_type=refresh_token")
                    .apply(authHeaders(anonKey))
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(extractError(body, resp.code))
                    val obj = JSONObject(body)
                    obj.getString("access_token") to obj.getString("refresh_token")
                }
            }
        }

    private fun fetchProfileById(base: String, anonKey: String, token: String, uid: String): JSONObject? {
        val req = Request.Builder()
            .url("$base/rest/v1/profiles?id=eq.${enc(uid)}&select=*&limit=1")
            .apply(authHeaders(anonKey, token))
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                arr.optJSONObject(0)
            }
        }.getOrNull()
    }

    suspend fun upsertProfile(
        url: String,
        anonKey: String,
        accessToken: String,
        userId: String,
        username: String,
        displayName: String,
        bio: String,
        avatarUrl: String?,
        shareListening: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("id", userId)
                put("username", username)
                put("display_name", displayName)
                put("bio", bio)
                put("avatar_url", avatarUrl ?: JSONObject.NULL)
                put("share_listening", shareListening)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/profiles")
                .apply(authHeaders(anonKey, accessToken))
                .header("Prefer", "resolution=merge-duplicates")
                .post(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun updateNowPlaying(
        url: String,
        anonKey: String,
        accessToken: String,
        userId: String,
        title: String,
        artist: String
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("now_playing_title", title)
                put("now_playing_artist", artist)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/profiles?id=eq.${enc(userId)}")
                .apply(authHeaders(anonKey, accessToken))
                .patch(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().close()
        }
    }

    suspend fun searchProfiles(
        url: String,
        anonKey: String,
        accessToken: String,
        query: String,
        excludeUserId: String
    ): Result<List<FriendEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val clean = query.trim().removePrefix("@")
            val filter = "or=(public_id.ilike.*${enc(clean)}*,username.ilike.*${enc(clean)}*,display_name.ilike.*${enc(clean)}*)&id=neq.${enc(excludeUserId)}&select=*&limit=20"
            val req = Request.Builder()
                .url("$base/rest/v1/profiles?$filter")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val share = o.optBoolean("share_listening", true)
                    FriendEntity(
                        id = o.optString("id"),
                        username = o.optString("username"),
                        displayName = o.optString("display_name").ifBlank { o.optString("username") },
                        bio = o.optString("bio", ""),
                        avatarUrl = o.optString("avatar_url", "").takeIf { it.startsWith("http") },
                        status = "SEARCH_RESULT",
                        nowPlayingTitle = if (share) o.optString("now_playing_title", "") else "",
                        nowPlayingArtist = if (share) o.optString("now_playing_artist", "") else "",
                        publicId = o.optString("public_id", "")
                    )
                }
            }
        }
    }

    suspend fun fetchFriends(
        url: String,
        anonKey: String,
        accessToken: String,
        myUserId: String
    ): Result<List<FriendEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val req = Request.Builder()
                .url("$base/rest/v1/friendships?or=(requester_id.eq.${enc(myUserId)},addressee_id.eq.${enc(myUserId)})&select=*")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            val edgeList = client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i) }
            }
            if (edgeList.isEmpty()) return@runCatching emptyList()

            val peerIds = edgeList.mapNotNull { edge ->
                val reqId = edge.optString("requester_id")
                val addId = edge.optString("addressee_id")
                if (reqId == myUserId) addId else reqId
            }.distinct()

            val inClause = peerIds.joinToString(",")
            val pReq = Request.Builder()
                .url("$base/rest/v1/profiles?id=in.($inClause)&select=*")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            val profilesMap = client.newCall(pReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@use emptyMap<String, JSONObject>()
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    o.optString("id") to o
                }.toMap()
            }

            edgeList.mapNotNull { edge ->
                val reqId = edge.optString("requester_id")
                val addId = edge.optString("addressee_id")
                val rawStatus = edge.optString("status", "PENDING")
                val peerId = if (reqId == myUserId) addId else reqId
                val status = when {
                    rawStatus == "ACCEPTED" -> "ACCEPTED"
                    addId == myUserId -> "PENDING_IN"
                    else -> "PENDING_OUT"
                }
                val prof = profilesMap[peerId] ?: return@mapNotNull null
                val share = prof.optBoolean("share_listening", true)
                FriendEntity(
                    id = peerId,
                    username = prof.optString("username"),
                    displayName = prof.optString("display_name").ifBlank { prof.optString("username") },
                    bio = prof.optString("bio", ""),
                    avatarUrl = prof.optString("avatar_url", "").takeIf { it.startsWith("http") },
                    status = status,
                    nowPlayingTitle = if (share && status == "ACCEPTED") prof.optString("now_playing_title", "") else "",
                    nowPlayingArtist = if (share && status == "ACCEPTED") prof.optString("now_playing_artist", "") else "",
                    updatedAt = parseIsoTimeMs(prof.optString("updated_at")),
                    publicId = prof.optString("public_id", "")
                )
            }
        }
    }

    suspend fun sendFriendRequest(
        url: String,
        anonKey: String,
        accessToken: String,
        myUserId: String,
        targetUserId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("requester_id", myUserId)
                put("addressee_id", targetUserId)
                put("status", "PENDING")
            }
            val req = Request.Builder()
                .url("$base/rest/v1/friendships")
                .apply(authHeaders(anonKey, accessToken))
                .header("Prefer", "resolution=merge-duplicates")
                .post(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun acceptFriendRequest(
        url: String,
        anonKey: String,
        accessToken: String,
        myUserId: String,
        requesterId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val patch = JSONObject().put("status", "ACCEPTED").toString()
            val req = Request.Builder()
                .url("$base/rest/v1/friendships?requester_id=eq.${enc(requesterId)}&addressee_id=eq.${enc(myUserId)}")
                .apply(authHeaders(anonKey, accessToken))
                .patch(patch.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun removeFriend(
        url: String,
        anonKey: String,
        accessToken: String,
        myUserId: String,
        peerId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val filter = "or=(and(requester_id.eq.${enc(myUserId)},addressee_id.eq.${enc(peerId)}),and(requester_id.eq.${enc(peerId)},addressee_id.eq.${enc(myUserId)}))"
            val req = Request.Builder()
                .url("$base/rest/v1/friendships?$filter")
                .apply(authHeaders(anonKey, accessToken))
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun sendMessage(
        url: String,
        anonKey: String,
        accessToken: String,
        senderId: String,
        receiverId: String,
        body: String,
        msgType: String,
        payloadJson: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("sender_id", senderId)
                put("receiver_id", receiverId)
                put("body", body)
                put("msg_type", msgType)
                put("payload_json", payloadJson)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/messages")
                .apply(authHeaders(anonKey, accessToken))
                .header("Prefer", "return=representation")
                .post(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(respBody, resp.code))
                val arr = runCatching { JSONArray(respBody) }.getOrNull()
                arr?.optJSONObject(0)?.optString("id").orEmpty()
            }
        }
    }

    suspend fun fetchMessages(
        url: String,
        anonKey: String,
        accessToken: String,
        myUserId: String,
        peerId: String
    ): Result<List<ChatMessageEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val filter = "or=(and(sender_id.eq.${enc(myUserId)},receiver_id.eq.${enc(peerId)}),and(sender_id.eq.${enc(peerId)},receiver_id.eq.${enc(myUserId)}))&order=created_at.asc&limit=150"
            val req = Request.Builder()
                .url("$base/rest/v1/messages?$filter")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val sender = o.optString("sender_id")
                    ChatMessageEntity(
                        remoteId = o.optString("id"),
                        peerId = peerId,
                        senderId = sender,
                        isMine = sender == myUserId,
                        body = o.optString("body"),
                        msgType = o.optString("msg_type", "TEXT"),
                        payloadJson = o.optString("payload_json", ""),
                        createdAt = parseIsoTimeMs(o.optString("created_at"))
                    )
                }
            }
        }
    }

    suspend fun uploadStorageFile(
        url: String,
        anonKey: String,
        accessToken: String,
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val cleanPath = objectPath.trimStart('/')
            val req = Request.Builder()
                .url("$base/storage/v1/object/$bucket/$cleanPath")
                .apply(authHeaders(anonKey, accessToken))
                .header("x-upsert", "true")
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
            "$base/storage/v1/object/public/$bucket/$cleanPath"
        }
    }

    suspend fun publishCloudCommunityTrack(
        url: String,
        anonKey: String,
        accessToken: String,
        title: String,
        artist: String,
        genre: String,
        description: String,
        socialLink: String,
        durationMs: Long,
        audioUrl: String,
        coverUrl: String?
    ): Result<PublishedCloudTrackMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("title", title)
                put("artist", artist)
                put("genre", genre)
                put("description", description)
                put("social_link", socialLink)
                put("duration_ms", durationMs)
                put("audio_url", audioUrl)
                put("cover_url", coverUrl ?: JSONObject.NULL)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/community_tracks")
                .apply(authHeaders(anonKey, accessToken))
                .header("Prefer", "return=representation")
                .post(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
                val arr = runCatching { JSONArray(body) }.getOrNull()
                val first = arr?.optJSONObject(0)
                PublishedCloudTrackMeta(
                    remoteId = first?.optString("id").orEmpty(),
                    uploaderPublicId = first?.optString("uploader_public_id", "").orEmpty(),
                    moderationStatus = first?.optString("moderation_status", "approved").orEmpty().ifBlank { "approved" },
                    isArtistVerified = first?.optBoolean("artist_verified", false) ?: false
                )
            }
        }
    }

    suspend fun fetchCloudCommunityTracks(
        url: String,
        anonKey: String,
        accessToken: String? = null,
        moderationFilter: String? = null
    ): Result<List<CommunityTrackEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val filter = if (!moderationFilter.isNullOrBlank()) {
                "moderation_status=eq.${enc(moderationFilter)}&select=*&order=created_at.desc&limit=100"
            } else {
                "select=*&order=likes_count.desc,plays_count.desc&limit=100"
            }
            val req = Request.Builder()
                .url("$base/rest/v1/community_tracks?$filter")
                .apply(authHeaders(anonKey, accessToken))
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))

                // Likes are fetched through a user-scoped RLS view of the like table.
                // Keep community browsing resilient while an older backend is awaiting migration.
                val likedRemoteIds = if (!accessToken.isNullOrBlank()) {
                    runCatching {
                        val likesReq = Request.Builder()
                            .url("$base/rest/v1/community_track_likes?select=track_id")
                            .apply(authHeaders(anonKey, accessToken))
                            .get()
                            .build()
                        client.newCall(likesReq).execute().use { likesResp ->
                            val likesBody = likesResp.body?.string().orEmpty()
                            if (!likesResp.isSuccessful) error(extractError(likesBody, likesResp.code))
                            val likes = JSONArray(likesBody)
                            buildSet {
                                for (i in 0 until likes.length()) {
                                    likes.optJSONObject(i)?.optString("track_id")
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { add(it) }
                                }
                            }
                        }
                    }.getOrDefault(emptySet())
                } else {
                    emptySet()
                }

                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val audio = o.optString("audio_url")
                    if (!audio.startsWith("http")) return@mapNotNull null
                    val remoteId = o.optString("id")
                    CommunityTrackEntity(
                        remoteId = remoteId,
                        title = o.optString("title"),
                        artist = o.optString("artist"),
                        genre = o.optString("genre", "Независимый"),
                        description = o.optString("description", ""),
                        socialLink = o.optString("social_link", ""),
                        durationMs = o.optLong("duration_ms", 0L),
                        uri = audio,
                        filePath = "",
                        artworkUri = o.optString("cover_url", "").takeIf { it.startsWith("http") },
                        playsCount = o.optInt("plays_count", 0),
                        likesCount = o.optInt("likes_count", 0),
                        isLikedByMe = remoteId in likedRemoteIds,
                        createdAt = parseIsoTimeMs(o.optString("created_at")),
                        uploaderId = o.optString("uploader_id", ""),
                        uploaderPublicId = o.optString("uploader_public_id", ""),
                        moderationStatus = o.optString("moderation_status", "approved").ifBlank { "approved" },
                        isArtistVerified = o.optBoolean("artist_verified", false),
                        reportsCount = o.optInt("reports_count", 0)
                    )
                }
            }
        }
    }

    suspend fun reportCloudCommunityTrack(
        url: String,
        anonKey: String,
        accessToken: String,
        trackRemoteId: String,
        reporterId: String,
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl(url)
            val obj = JSONObject().apply {
                put("track_id", trackRemoteId)
                put("reporter_id", reporterId)
                put("reason", reason)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/track_reports")
                .apply(authHeaders(anonKey, accessToken))
                .post(obj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun moderateCloudCommunityTrack(
        url: String,
        anonKey: String,
        accessToken: String,
        trackRemoteId: String,
        approve: Boolean,
        reason: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "Требуется активная сессия модератора" }
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("p_track_id", trackRemoteId)
                put("p_approve", approve)
                put("p_reason", reason)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/rpc/moderate_community_track")
                .apply(authHeaders(anonKey, accessToken))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun incrementCloudCommunityPlay(
        url: String,
        anonKey: String,
        accessToken: String?,
        remoteId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(remoteId.isNotBlank()) { "Не указан трек" }
            val base = baseUrl(url)
            val payload = JSONObject().put("p_track_id", remoteId)
            val req = Request.Builder()
                .url("$base/rest/v1/rpc/increment_community_track_play")
                .apply(authHeaders(anonKey, accessToken))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }

    suspend fun setCloudCommunityLike(
        url: String,
        anonKey: String,
        accessToken: String,
        remoteId: String,
        isLiked: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "Войдите в аккаунт, чтобы поставить отметку «Нравится»" }
            require(remoteId.isNotBlank()) { "Не указан трек" }
            val base = baseUrl(url)
            val payload = JSONObject().apply {
                put("p_track_id", remoteId)
                put("p_is_liked", isLiked)
            }
            val req = Request.Builder()
                .url("$base/rest/v1/rpc/set_community_track_like")
                .apply(authHeaders(anonKey, accessToken))
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(extractError(body, resp.code))
            }
        }
    }
}
