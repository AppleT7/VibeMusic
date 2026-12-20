package com.vibemusic.app.data.prefs

import android.content.Context
import android.util.Base64
import com.vibemusic.app.BuildConfig
import com.vibemusic.app.data.local.FriendEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

data class SocialAccountState(
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val userId: String = "",
    val publicId: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarUri: String? = null,
    val role: String = "user",
    val verifiedArtistName: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val shareListeningStatus: Boolean = true,
    val isCloudAccount: Boolean = false,
    val hasBuiltInCloud: Boolean = false
) {
    val isCloudConfigured: Boolean
        get() = supabaseUrl.trim().startsWith("http") && supabaseAnonKey.trim().length >= 20

    val isSignedIn: Boolean
        get() = isCloudAccount && userId.isNotBlank() && username.isNotBlank()

    val isModeratorOrAdmin: Boolean
        get() = role.equals("admin", ignoreCase = true) || role.equals("moderator", ignoreCase = true)

    val isVerifiedArtistAccount: Boolean
        get() = isModeratorOrAdmin || role.equals("verified_artist", ignoreCase = true) || verifiedArtistName.isNotBlank()
}

class SocialPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("vibemusic_social", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<SocialAccountState> = _state.asStateFlow()

    private fun loadState(): SocialAccountState {
        val builtInUrl = BuildConfig.DEFAULT_SUPABASE_URL.trim().trimEnd('/')
        val builtInKey = BuildConfig.DEFAULT_SUPABASE_ANON_KEY.trim()
        val hasBuiltIn = builtInUrl.startsWith("http") && builtInKey.length >= 20

        val savedUrl = prefs.getString(KEY_SB_URL, "")?.trim()?.trimEnd('/').orEmpty()
        val savedKey = prefs.getString(KEY_SB_KEY, "")?.trim().orEmpty()

        val isCloud = prefs.getBoolean(KEY_IS_CLOUD, false)
        // Legacy offline local profiles are no longer supported: without a cloud account
        // the user is simply a guest without a profile.
        val uid = if (isCloud) prefs.getString(KEY_USER_ID, "") ?: "" else ""
        val username = if (isCloud) prefs.getString(KEY_USERNAME, "") ?: "" else ""
        var pubId = if (isCloud) prefs.getString(KEY_PUBLIC_ID, "") ?: "" else ""
        if (uid.isNotBlank() && pubId.isBlank()) {
            pubId = generateLocalPublicId(uid)
            prefs.edit().putString(KEY_PUBLIC_ID, pubId).apply()
        }

        return SocialAccountState(
            supabaseUrl = savedUrl.ifBlank { builtInUrl },
            supabaseAnonKey = savedKey.ifBlank { builtInKey },
            userId = uid,
            publicId = pubId,
            email = if (isCloud) prefs.getString(KEY_EMAIL, "") ?: "" else "",
            username = username,
            displayName = if (isCloud) prefs.getString(KEY_DISPLAY_NAME, "") ?: "" else "",
            bio = if (isCloud) prefs.getString(KEY_BIO, "") ?: "" else "",
            avatarUri = if (isCloud) prefs.getString(KEY_AVATAR_URI, null) else null,
            role = if (isCloud) prefs.getString(KEY_ROLE, "user") ?: "user" else "user",
            verifiedArtistName = if (isCloud) prefs.getString(KEY_VERIFIED_ARTIST, "") ?: "" else "",
            accessToken = if (isCloud) prefs.getString(KEY_ACCESS_TOKEN, "") ?: "" else "",
            refreshToken = if (isCloud) prefs.getString(KEY_REFRESH_TOKEN, "") ?: "" else "",
            shareListeningStatus = prefs.getBoolean(KEY_SHARE_STATUS, true),
            isCloudAccount = isCloud,
            hasBuiltInCloud = hasBuiltIn
        )
    }

    fun saveSupabaseConfig(url: String, anonKey: String) {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = anonKey.trim()
        prefs.edit()
            .putString(KEY_SB_URL, cleanUrl)
            .putString(KEY_SB_KEY, cleanKey)
            .apply()
        _state.value = loadState()
    }

    /**
     * Persists the PKCE verifier only while the external browser is open.
     * It is single-use and expires after ten minutes.
     */
    fun saveGoogleOAuthVerifier(verifier: String) {
        require(verifier.matches(Regex("^[A-Za-z0-9_-]{43,128}$"))) {
            "Некорректный Google OAuth verifier"
        }
        prefs.edit()
            .putString(KEY_GOOGLE_PKCE_VERIFIER, verifier)
            .putLong(KEY_GOOGLE_PKCE_CREATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun consumeGoogleOAuthVerifier(nowMillis: Long = System.currentTimeMillis()): String? {
        val verifier = prefs.getString(KEY_GOOGLE_PKCE_VERIFIER, null)
        val createdAt = prefs.getLong(KEY_GOOGLE_PKCE_CREATED_AT, 0L)
        clearGoogleOAuthVerifier()
        if (verifier.isNullOrBlank() ||
            !verifier.matches(Regex("^[A-Za-z0-9_-]{43,128}$")) ||
            createdAt <= 0L ||
            nowMillis - createdAt !in 0L..GOOGLE_PKCE_MAX_AGE_MS
        ) return null
        return verifier
    }

    fun clearGoogleOAuthVerifier() {
        prefs.edit()
            .remove(KEY_GOOGLE_PKCE_VERIFIER)
            .remove(KEY_GOOGLE_PKCE_CREATED_AT)
            .apply()
    }

    fun saveCloudSession(
        userId: String,
        publicId: String,
        email: String,
        username: String,
        displayName: String,
        bio: String,
        avatarUrl: String?,
        role: String,
        verifiedArtistName: String,
        accessToken: String,
        refreshToken: String,
        shareListening: Boolean
    ) {
        val cleanUser = normalizeUsername(username).ifBlank { email.substringBefore("@").ifBlank { "vibe_user" } }
        val finalPubId = publicId.trim().ifBlank { generateLocalPublicId(userId) }
        prefs.edit()
            .putString(KEY_USER_ID, userId)
            .putString(KEY_PUBLIC_ID, finalPubId)
            .putString(KEY_EMAIL, email.trim())
            .putString(KEY_USERNAME, cleanUser)
            .putString(KEY_DISPLAY_NAME, displayName.trim().ifBlank { cleanUser })
            .putString(KEY_BIO, bio.trim())
            .putString(KEY_AVATAR_URI, avatarUrl?.takeIf { it.isNotBlank() })
            .putString(KEY_ROLE, role.ifBlank { "user" })
            .putString(KEY_VERIFIED_ARTIST, verifiedArtistName.trim())
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putBoolean(KEY_SHARE_STATUS, shareListening)
            .putBoolean(KEY_IS_CLOUD, true)
            .apply()
        _state.value = loadState()
    }

    fun updateTokens(accessToken: String, refreshToken: String) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .apply()
        _state.value = _state.value.copy(accessToken = accessToken, refreshToken = refreshToken)
    }

    fun updateProfileFields(displayName: String, bio: String, avatarUri: String? = _state.value.avatarUri) {
        val cleanName = displayName.trim().ifBlank { _state.value.username }
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, cleanName)
            .putString(KEY_BIO, bio.trim())
            .putString(KEY_AVATAR_URI, avatarUri?.takeIf { it.isNotBlank() })
            .apply()
        _state.value = loadState()
    }

    fun setShareListeningStatus(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHARE_STATUS, enabled).apply()
        _state.value = _state.value.copy(shareListeningStatus = enabled)
    }

    fun signOut() {
        clearGoogleOAuthVerifier()
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_PUBLIC_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_USERNAME)
            .remove(KEY_DISPLAY_NAME)
            .remove(KEY_BIO)
            .remove(KEY_AVATAR_URI)
            .remove(KEY_ROLE)
            .remove(KEY_VERIFIED_ARTIST)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .putBoolean(KEY_IS_CLOUD, false)
            .apply()
        _state.value = loadState()
    }

    fun exportProfileCode(): String {
        val s = _state.value
        val uid = s.userId.ifBlank { "local_${UUID.randomUUID().toString().take(8)}" }
        val pubId = s.publicId.ifBlank { generateLocalPublicId(uid) }
        val obj = JSONObject().apply {
            put("v", 2)
            put("id", uid)
            put("publicId", pubId)
            put("username", s.username.ifBlank { "vibemusic_user" })
            put("displayName", s.displayName.ifBlank { "VibeMusic User" })
            put("bio", s.bio)
            if (!s.avatarUri.isNullOrBlank() && s.avatarUri.startsWith("http")) {
                put("avatarUrl", s.avatarUri)
            }
        }
        return "VMU:" + Base64.encodeToString(obj.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun parseProfileCode(rawInput: String): Result<FriendEntity> = runCatching {
        val trimmed = rawInput.trim()
        val match = Regex("""(VMU:[A-Za-z0-9+/=_-]+)""").find(trimmed)?.groupValues?.getOrNull(1)
            ?: error("Нужен код визитки вида VMU:... или ID вида VM-123456")
        val payload = match.removePrefix("VMU:")
        val json = String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
        val obj = JSONObject(json)
        val id = obj.optString("id").trim()
        val username = obj.optString("username").trim()
        val displayName = obj.optString("displayName").trim().ifBlank { username }
        val pubId = obj.optString("publicId", "").trim().ifBlank { generateLocalPublicId(id) }
        require(id.isNotBlank() && username.isNotBlank()) { "Некорректная визитка" }
        require(id != _state.value.userId) { "Нельзя добавить самого себя" }
        FriendEntity(
            id = id,
            username = username,
            displayName = displayName,
            bio = obj.optString("bio", ""),
            avatarUrl = obj.optString("avatarUrl", "").takeIf { it.startsWith("http") },
            status = "ACCEPTED",
            publicId = pubId
        )
    }

    companion object {
        private const val KEY_SB_URL = "sb_url"
        private const val KEY_SB_KEY = "sb_key"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_PUBLIC_ID = "public_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_BIO = "bio"
        private const val KEY_AVATAR_URI = "avatar_uri"
        private const val KEY_ROLE = "role"
        private const val KEY_VERIFIED_ARTIST = "verified_artist_name"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_SHARE_STATUS = "share_status"
        private const val KEY_IS_CLOUD = "is_cloud"
        private const val KEY_GOOGLE_PKCE_VERIFIER = "google_pkce_verifier"
        private const val KEY_GOOGLE_PKCE_CREATED_AT = "google_pkce_created_at"
        private const val GOOGLE_PKCE_MAX_AGE_MS = 10 * 60 * 1000L

        fun generateLocalPublicId(seed: String): String {
            val num = (seed.hashCode().toLong() and 0x7fffffffL) % 900000L + 100000L
            return "VM-$num"
        }

        fun normalizeUsername(raw: String): String =
            raw.trim()
                .lowercase()
                .removePrefix("@")
                .replace(Regex("[^a-z0-9_.-]"), "_")
                .trim('_')
                .take(28)
    }
}
