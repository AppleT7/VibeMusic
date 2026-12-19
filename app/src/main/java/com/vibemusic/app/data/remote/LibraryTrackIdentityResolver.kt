package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import java.util.UUID

/**
 * Converts only explicit, provider-backed Android IDs into cross-platform identities.
 * Local MediaStore URIs, file paths, titles, artists and direct playback URLs are never
 * used as identity keys. Unknown IDs deliberately remain local-only.
 */
data class LibraryTrackIdentity(
    val provider: String,
    val providerTrackId: String
)

object LibraryTrackIdentityResolver {
    private val itunesId = Regex("^itunes_([1-9][0-9]*)$")
    private val youtubeMusicVideoId = Regex("^[A-Za-z0-9_-]{11}$")

    fun fromDownloadedTrack(track: TrackEntity): LibraryTrackIdentity? {
        if (track.source != TrackSource.DOWNLOADED) return null
        return fromDownloadedRemoteId(track.remoteId)
    }

    fun fromDownloadedRemoteId(remoteId: String?): LibraryTrackIdentity? {
        val id = remoteId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val itunesMatch = itunesId.matchEntire(id)
        if (itunesMatch != null) {
            return LibraryTrackIdentity("itunes", itunesMatch.groupValues[1])
        }
        if (youtubeMusicVideoId.matches(id)) {
            return LibraryTrackIdentity("youtube_music", id)
        }
        return null
    }

    fun fromCommunityTrackId(rawId: String?): LibraryTrackIdentity? {
        val id = rawId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uuid = runCatching { UUID.fromString(id) }.getOrNull() ?: return null
        if (!uuid.toString().equals(id, ignoreCase = true)) return null
        return LibraryTrackIdentity("community", uuid.toString())
    }
}
