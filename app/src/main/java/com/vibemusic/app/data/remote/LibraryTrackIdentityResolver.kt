package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import java.util.UUID

/**
 * Converts only explicit, provider-backed Android IDs into cross-platform identities.
 * YouTube and YouTube Music share the same 11-character ID shape, so the provider must
 * come from the original search result and be persisted with the downloaded track.
 * Legacy iTunes IDs remain unambiguous because their local prefix is explicit.
 */
data class LibraryTrackIdentity(
    val provider: String,
    val providerTrackId: String
)

object LibraryTrackIdentityResolver {
    private val numericId = Regex("^[1-9][0-9]*$")
    private val youtubeVideoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val appleMusicCatalogId = Regex("^[A-Za-z0-9._-]{1,512}$")

    fun fromDownloadedTrack(track: TrackEntity): LibraryTrackIdentity? {
        if (track.source != TrackSource.DOWNLOADED && track.source != TrackSource.SYNCED) return null
        return fromDownloadedRemoteId(track.remoteProvider, track.remoteId)
    }

    /** Legacy helper: only the namespaced iTunes form is unambiguous without provider metadata. */
    fun fromDownloadedRemoteId(remoteId: String?): LibraryTrackIdentity? =
        fromDownloadedRemoteId(provider = "", remoteId = remoteId)

    fun fromDownloadedRemoteId(provider: String?, remoteId: String?): LibraryTrackIdentity? {
        val id = remoteId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val source = provider?.trim()?.lowercase().orEmpty()

        return when (source) {
            "itunes" -> {
                val numeric = id.removePrefix("itunes_")
                if (numericId.matches(numeric) && (id == numeric || id == "itunes_$numeric")) {
                    LibraryTrackIdentity("itunes", numeric)
                } else null
            }
            "apple_music" -> if (appleMusicCatalogId.matches(id)) LibraryTrackIdentity("apple_music", id) else null
            "youtube_music" -> if (youtubeVideoId.matches(id)) LibraryTrackIdentity("youtube_music", id) else null
            "youtube" -> if (youtubeVideoId.matches(id)) LibraryTrackIdentity("youtube", id) else null
            "community" -> fromCommunityTrackId(id)
            else -> Regex("^itunes_([1-9][0-9]*)$").matchEntire(id)
                ?.let { LibraryTrackIdentity("itunes", it.groupValues[1]) }
        }
    }

    fun fromCommunityTrackId(rawId: String?): LibraryTrackIdentity? {
        val id = rawId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uuid = runCatching { UUID.fromString(id) }.getOrNull() ?: return null
        if (!uuid.toString().equals(id, ignoreCase = true)) return null
        return LibraryTrackIdentity("community", uuid.toString())
    }
}
