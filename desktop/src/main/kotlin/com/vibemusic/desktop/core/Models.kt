package com.vibemusic.desktop.core

data class LocalTrack(
    val id: String,
    val path: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkPath: String? = null
)

data class ChartEntry(
    val rank: Int,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val previewUrl: String? = null,
    val source: String = "Apple Music",
    val region: String = "Мир",
    val provider: String? = null,
    val providerTrackId: String? = null,
    val webpageUrl: String? = null
)

data class OnlineTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String? = null,
    val streamUrl: String? = null,
    val durationMs: Long = 0L,
    val source: String = "YouTube",
    val webpageUrl: String? = null,
    val provider: String? = null,
    val providerTrackId: String? = null,
    val canDownload: Boolean = false,
    val downloadUrl: String? = null
)

data class CommunityTrack(
    val id: String,
    val uploaderId: String,
    val uploaderPublicId: String,
    val title: String,
    val artist: String,
    val genre: String = "",
    val description: String = "",
    val socialLink: String = "",
    val audioUrl: String,
    val coverUrl: String? = null,
    val plays: Int = 0,
    val likes: Int = 0,
    val artistVerified: Boolean = false,
    val moderationStatus: String = "approved",
    val reportsCount: Int = 0,
    val createdAt: String = ""
)

data class FriendProfile(
    val id: String,
    val publicId: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val status: String = "SEARCH_RESULT",
    val nowPlayingTitle: String = "",
    val nowPlayingArtist: String = ""
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val isMine: Boolean,
    val body: String,
    val type: String = "TEXT",
    val payloadJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@kotlinx.serialization.Serializable
data class AuthSession(
    val userId: String,
    val publicId: String,
    val email: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val role: String = "user",
    val verifiedArtistName: String = "",
    val accessToken: String,
    val refreshToken: String,
    val shareListening: Boolean = true
)

data class EqBand(val freq: Float, val gainDb: Float)

val defaultEqBands: List<EqBand> = listOf(
    EqBand(60f, 0f),
    EqBand(170f, 0f),
    EqBand(310f, 0f),
    EqBand(600f, 0f),
    EqBand(1000f, 0f),
    EqBand(3000f, 0f),
    EqBand(6000f, 0f),
    EqBand(12000f, 0f),
    EqBand(14000f, 0f),
    EqBand(16000f, 0f)
)

data class AudioState(
    val currentTitle: String = "",
    val currentArtist: String = "",
    val currentArtwork: String? = null,
    val currentUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Int = 80,
    val rate: Float = 1f,
    val error: String? = null,
    val engine: String = "VLC"
)

data class SupabaseConfig(val url: String, val anonKey: String) {
    val isConfigured: Boolean get() = url.startsWith("http") && anonKey.length >= 20
}

object AppBuildInfo {
    val supabaseUrl: String
    val supabaseAnonKey: String
    val version: String

    init {
        val props = java.util.Properties()
        runCatching {
            AppBuildInfo::class.java.getResourceAsStream("/vibemusic-desktop.properties")?.use {
                props.load(it)
            }
        }
        supabaseUrl = System.getenv("VIBEMUSIC_SUPABASE_URL")
            ?.takeIf { it.isNotBlank() }
            ?: props.getProperty("supabase.url", "").trim()
        supabaseAnonKey = System.getenv("VIBEMUSIC_SUPABASE_ANON_KEY")
            ?.takeIf { it.isNotBlank() }
            ?: props.getProperty("supabase.anonKey", "").trim()
        version = props.getProperty("app.version", "1.2.0")
    }

    /** Directory of bundled app resources (jpackage), used for VLC / yt-dlp / ffmpeg. */
    val appResourcesDir: java.io.File? by lazy {
        System.getProperty("compose.application.resources.dir")?.let { java.io.File(it) }
    }
}
