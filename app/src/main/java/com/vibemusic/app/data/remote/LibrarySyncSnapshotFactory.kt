package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.TrackEntity
import java.net.URI
import java.util.UUID

/**
 * The only Android-to-cloud data projection for the personal music library.
 *
 * It deliberately does not expose TrackEntity.uri, filePath, remote stream URLs,
 * playback headers, or authentication values. Local-only and ambiguous legacy
 * tracks return null and remain usable on this device.
 */
data class LibraryTrackSyncSnapshot(
    val provider: String,
    val providerTrackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val durationMs: Long
) {
    val entityKey: String
        get() = "$provider:$providerTrackId"
}

data class LibraryPlaylistSyncSnapshot(
    val id: String,
    val name: String
)

data class LibraryPlaylistItemSyncSnapshot(
    val id: String,
    val playlistId: String,
    val track: LibraryTrackSyncSnapshot,
    val position: Int
)

data class LibraryHistorySyncSnapshot(
    val id: String,
    val track: LibraryTrackSyncSnapshot,
    val playedAt: Long,
    val listenedMs: Long,
    val completed: Boolean
)

object LibrarySyncSnapshotFactory {
    private val uuidPattern = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$"
    )

    fun track(track: TrackEntity): LibraryTrackSyncSnapshot? {
        val identity = LibraryTrackIdentityResolver.fromDownloadedTrack(track) ?: return null
        val title = track.title.trim().take(250)
        val artist = track.artist.trim().take(250)
        if (title.isBlank() || artist.isBlank()) return null

        return LibraryTrackSyncSnapshot(
            provider = identity.provider,
            providerTrackId = identity.providerTrackId,
            title = title,
            artist = artist,
            album = track.album.trim().take(250),
            artworkUrl = publicHttpsUrl(track.artworkUri),
            durationMs = track.durationMs.coerceIn(0L, 86_400_000L)
        )
    }

    fun playlist(playlist: PlaylistEntity): LibraryPlaylistSyncSnapshot? {
        val id = validUuid(playlist.syncId) ?: return null
        val name = playlist.name.trim().take(80)
        if (name.isBlank()) return null
        return LibraryPlaylistSyncSnapshot(id = id, name = name)
    }

    fun playlistItem(
        playlist: PlaylistEntity,
        item: PlaylistTrackCrossRef,
        track: TrackEntity
    ): LibraryPlaylistItemSyncSnapshot? {
        val playlistSnapshot = playlist(playlist) ?: return null
        val itemId = validUuid(item.syncId) ?: return null
        if (item.playlistId != playlist.id || item.trackId != track.id) return null
        val trackSnapshot = track(track) ?: return null
        return LibraryPlaylistItemSyncSnapshot(
            id = itemId,
            playlistId = playlistSnapshot.id,
            track = trackSnapshot,
            position = item.position.coerceAtLeast(0)
        )
    }

    fun history(event: PlayEventEntity, track: TrackEntity): LibraryHistorySyncSnapshot? {
        val eventId = validUuid(event.syncId) ?: return null
        if (event.trackId != track.id) return null
        val trackSnapshot = track(track) ?: return null
        return LibraryHistorySyncSnapshot(
            id = eventId,
            track = trackSnapshot,
            playedAt = event.startedAt.coerceAtLeast(0L),
            listenedMs = event.listenedMs.coerceIn(0L, 86_400_000L),
            completed = event.completed
        )
    }

    private fun validUuid(raw: String): String? {
        val clean = raw.trim()
        if (!uuidPattern.matches(clean)) return null
        val parsed = runCatching { UUID.fromString(clean) }.getOrNull() ?: return null
        return parsed.toString()
    }

    private fun publicHttpsUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host.isNullOrBlank() || uri.userInfo != null) return null
        return value
    }
}
