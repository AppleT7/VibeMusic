package com.vibemusic.app.data.repository

import androidx.room.withTransaction
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.LibrarySyncInboxEntity
import com.vibemusic.app.data.local.LibraryTrackMappingEntity
import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.remote.LibraryTrackIdentity
import com.vibemusic.app.data.remote.LibraryTrackIdentityResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.math.abs

/**
 * Pure JVM track-matching helper used by [LibrarySyncInboxApplier] and offline unit tests.
 */
internal object LibrarySyncTrackMatcher {
    private val genericArtists = setOf(
        "", "неизвестный исполнитель", "<unknown>", "unknown", "unknown artist"
    )

    fun isGenericArtist(rawArtist: String): Boolean =
        rawArtist.trim().lowercase() in genericArtists

    fun isDurationCompatible(localDurationMs: Long, cloudDurationMs: Long, maxDiffMs: Long = 12_000L): Boolean {
        if (localDurationMs <= 0L || cloudDurationMs <= 0L) return true
        return abs(localDurationMs - cloudDurationMs) <= maxDiffMs
    }

    fun matchesFuzzyExisting(
        candidate: TrackEntity,
        identity: LibraryTrackIdentity,
        title: String,
        artist: String,
        durationMs: Long,
        mappingCompatible: Boolean
    ): Boolean {
        if (!mappingCompatible) return false
        val sameYtVideoId = identity.provider in setOf("youtube", "youtube_music") &&
            candidate.source != TrackSource.LOCAL &&
            candidate.remoteId?.trim() == identity.providerTrackId
        if (sameYtVideoId) return true

        if (candidate.source != TrackSource.DOWNLOADED && candidate.source != TrackSource.LOCAL) {
            return false
        }

        val exactTitle = candidate.title.trim().equals(title.trim(), ignoreCase = true)
        val exactArtist = candidate.artist.trim().equals(artist.trim(), ignoreCase = true)
        if (exactTitle && exactArtist && isDurationCompatible(candidate.durationMs, durationMs, maxDiffMs = 15_000L)) {
            return true
        }

        // Generic-artist local track matched by exact title + ±12s duration
        if (candidate.source == TrackSource.LOCAL &&
            isGenericArtist(candidate.artist) &&
            exactTitle &&
            isDurationCompatible(candidate.durationMs, durationMs, maxDiffMs = 12_000L)
        ) {
            return true
        }

        // Normalized exact title + artist alias match (e.g. Пятёрка <-> 5opka, clean vs [Official Audio])
        // Uses strict tag stripping instead of fuzzy title keys so distinct tracks never collide.
        val stripTags = { raw: String ->
            TrackMetadataCleaner.normalizeUnicode(raw)
                .replace(Regex("""\s*\([^)]*\)|\s*\[[^\]]*]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .lowercase()
        }
        val candCleanTitle = stripTags(candidate.title)
        val cloudCleanTitle = stripTags(title)
        if (candCleanTitle.isNotBlank() && candCleanTitle == cloudCleanTitle &&
            TrackMetadataCleaner.artistsMatch(candidate.artist, artist) &&
            isDurationCompatible(candidate.durationMs, durationMs, maxDiffMs = 15_000L)
        ) {
            return true
        }

        return false
    }
}

class LibrarySyncInboxApplier(private val db: AppDatabase) {
    private val syncDao = db.librarySyncDao()
    private val trackDao = db.trackDao()
    private val playlistDao = db.playlistDao()
    private val statsDao = db.statsDao()

    suspend fun applyPending(userId: String, limit: Int = 200): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val accountId = canonicalUuid(userId)
            val pageSize = limit.coerceIn(1, 500)
            val applied = db.withTransaction {
                val pending = syncDao.getUnappliedChanges(accountId, pageSize)
                var count = 0
                for (change in pending) {
                    require(change.userId == accountId) { "Sync inbox account mismatch" }
                    applyOne(accountId, change)
                    check(syncDao.markChangeApplied(accountId, change.serverRevision, System.currentTimeMillis()) == 1) {
                        "Sync inbox acknowledgement was not persisted"
                    }
                    count++
                }
                count
            }
            Result.success(applied)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        }
    }

    private suspend fun applyOne(userId: String, change: LibrarySyncInboxEntity) {
        val payload = JSONObject(change.payloadJson)
        require(payload.optString("user_id") == userId) { "Cloud row belongs to another account" }
        val entityId = canonicalUuid(change.entityId)
        require(change.operation == "upsert" || change.operation == "delete") { "Unsupported sync operation" }
        when (change.entityType) {
            "track" -> applyTrack(userId, change, payload, entityId)
            "favorite" -> applyFavorite(userId, change, payload, entityId)
            "playlist" -> applyPlaylist(change, payload, entityId)
            "playlist_item" -> applyPlaylistItem(userId, change, payload, entityId)
            "history_event" -> applyHistory(userId, change, payload, entityId)
            else -> error("Unsupported sync entity type")
        }
    }

    private suspend fun applyTrack(userId: String, change: LibrarySyncInboxEntity, payload: JSONObject, entityId: String) {
        require(canonicalUuid(requiredText(payload, "id")) == entityId) { "Track change ID mismatch" }
        if (change.operation == "delete") return
        val provider = requiredText(payload, "provider").lowercase()
        val providerTrackId = requiredText(payload, "provider_track_id")
        val identity = LibraryTrackIdentityResolver.fromDownloadedRemoteId(provider, providerTrackId)
            ?: error("Cloud track has an invalid provider identity")
        require(identity.provider == provider) { "Cloud provider identity was not canonical" }
        val title = payload.optString("title").trim().take(300).ifBlank { "Без названия" }
        val artist = payload.optString("artist").trim().take(300).ifBlank { "Неизвестный исполнитель" }
        val album = payload.optString("album").trim().take(300)
        val artwork = safeHttpsUrl(payload.optString("artwork_url"))
        val duration = payload.optLong("duration_ms", 0L).coerceIn(0L, 86_400_000L)
        val allTracks = trackDao.getAllTracksOnce()
        val exactMatch = allTracks.firstOrNull {
            LibraryTrackIdentityResolver.fromDownloadedTrack(it) == identity
        }
        val fuzzyExisting = if (exactMatch == null) {
            allTracks.firstOrNull { candidate ->
                val existingMap = syncDao.getMappingForLocalTrack(userId, candidate.id)
                val mappingCompatible = existingMap == null ||
                    (existingMap.provider == identity.provider && existingMap.providerTrackId == identity.providerTrackId)
                LibrarySyncTrackMatcher.matchesFuzzyExisting(
                    candidate = candidate,
                    identity = identity,
                    title = title,
                    artist = artist,
                    durationMs = duration,
                    mappingCompatible = mappingCompatible
                )
            }
        } else null
        val matchedExisting = exactMatch ?: fuzzyExisting
        val localTrack = if (matchedExisting != null) {
            if (matchedExisting.source == TrackSource.LOCAL || matchedExisting.source == TrackSource.DOWNLOADED) {
                // Never overwrite/downgrade an already-offline track's source, uri, filePath, title, artist, or duration!
                // Only enrich missing artwork, album, or blank remoteProvider.
                val updated = matchedExisting.copy(
                    artworkUri = matchedExisting.artworkUri?.takeIf { it.isNotBlank() } ?: artwork,
                    album = matchedExisting.album.ifBlank { album },
                    remoteProvider = if (matchedExisting.source == TrackSource.DOWNLOADED && matchedExisting.remoteProvider.isBlank()) {
                        identity.provider
                    } else {
                        matchedExisting.remoteProvider
                    }
                )
                if (updated != matchedExisting) trackDao.update(updated)
                updated
            } else {
                // Existing TrackSource.SYNCED placeholder: safe to refresh cloud metadata
                val updated = matchedExisting.copy(
                    title = title,
                    artist = artist,
                    album = album,
                    artworkUri = artwork ?: matchedExisting.artworkUri,
                    durationMs = duration,
                    remoteProvider = identity.provider
                )
                if (updated != matchedExisting) trackDao.update(updated)
                updated
            }
        } else {
            val placeholder = TrackEntity(title = title, artist = artist, album = album, durationMs = duration,
                uri = "vibemusic-sync://" + identity.provider + "/" + identity.providerTrackId,
                filePath = "", artworkUri = artwork, source = TrackSource.SYNCED,
                remoteId = identity.providerTrackId, remoteProvider = identity.provider)
            val localId = trackDao.insert(placeholder)
            placeholder.copy(id = localId)
        }
        val current = syncDao.getMapping(userId, identity.provider, identity.providerTrackId)
        if (current == null) {
            syncDao.insertMapping(LibraryTrackMappingEntity(userId = userId, provider = identity.provider,
                providerTrackId = identity.providerTrackId, cloudTrackId = entityId,
                localTrackId = localTrack.id, serverRevision = change.serverRevision))
            val saved = syncDao.getMapping(userId, identity.provider, identity.providerTrackId)
                ?: error("Cloud track mapping was not saved")
            check(saved.cloudTrackId == entityId && saved.localTrackId == localTrack.id) {
                "Cloud track mapping collided with another local identity"
            }
        } else {
            syncDao.updateMapping(current.copy(cloudTrackId = entityId, localTrackId = localTrack.id,
                serverRevision = change.serverRevision, updatedAt = System.currentTimeMillis()))
        }
    }

    private suspend fun applyFavorite(userId: String, change: LibrarySyncInboxEntity, payload: JSONObject, entityId: String) {
        val cloudTrackId = canonicalUuid(requiredText(payload, "track_id"))
        require(cloudTrackId == entityId) { "Favourite change ID mismatch" }
        val mapping = syncDao.getMappingByCloudTrackId(userId, cloudTrackId)
            ?: error("Favourite references a track that has not been applied")
        val localId = mapping.localTrackId ?: error("Favourite has no local track mapping")
        check(trackDao.getById(localId) != null) { "Favourite local track mapping is stale" }
        trackDao.setFavorite(localId, change.operation == "upsert")
    }

    private suspend fun applyPlaylist(change: LibrarySyncInboxEntity, payload: JSONObject, entityId: String) {
        val id = canonicalUuid(requiredText(payload, "id"))
        require(id == entityId) { "Playlist change ID mismatch" }
        val existing = playlistDao.getPlaylistBySyncId(id)
        if (change.operation == "delete") { if (existing != null) playlistDao.deletePlaylist(existing); return }
        val name = requiredText(payload, "name").take(80)
        if (existing == null) playlistDao.insertPlaylist(PlaylistEntity(name = name, syncId = id))
        else if (existing.name != name) playlistDao.updatePlaylist(existing.copy(name = name))
    }

    private suspend fun applyPlaylistItem(userId: String, change: LibrarySyncInboxEntity, payload: JSONObject, entityId: String) {
        val itemId = canonicalUuid(requiredText(payload, "id"))
        require(itemId == entityId) { "Playlist item ID mismatch" }
        val playlistId = canonicalUuid(requiredText(payload, "playlist_id"))
        val playlist = playlistDao.getPlaylistBySyncId(playlistId)
        if (change.operation == "delete") {
            val byId = playlistDao.getCrossRefBySyncId(itemId)
            if (byId != null) playlistDao.removeTrackFromPlaylist(byId.playlistId, byId.trackId)
            else if (playlist != null) {
                val map = syncDao.getMappingByCloudTrackId(userId, canonicalUuid(requiredText(payload, "track_id")))
                map?.localTrackId?.let { playlistDao.removeTrackFromPlaylist(playlist.id, it) }
            }
            return
        }
        val target = playlist ?: error("Playlist item references a playlist not yet applied")
        val cloudTrackId = canonicalUuid(requiredText(payload, "track_id"))
        val map = syncDao.getMappingByCloudTrackId(userId, cloudTrackId)
            ?: error("Playlist item references a track not yet applied")
        val localTrackId = map.localTrackId ?: error("Playlist item has no local track mapping")
        val position = payload.optLong("position", 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val existingId = playlistDao.getCrossRefBySyncId(itemId)
        if (existingId != null) {
            check(existingId.playlistId == target.id && existingId.trackId == localTrackId) { "Playlist item ID collision" }
            if (existingId.position != position) playlistDao.updateCrossRef(existingId.copy(position = position))
            return
        }
        val existingMembership = playlistDao.getCrossRef(target.id, localTrackId)
        if (existingMembership != null) {
            syncDao.discardPendingEntity(userId, "playlist_item", existingMembership.syncId)
            playlistDao.updateCrossRef(existingMembership.copy(syncId = itemId, position = position))
        } else {
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId = target.id, trackId = localTrackId,
                position = position, syncId = itemId))
            check(playlistDao.getCrossRefBySyncId(itemId) != null) { "Playlist membership was not persisted" }
        }
    }

    private suspend fun applyHistory(userId: String, change: LibrarySyncInboxEntity, payload: JSONObject, entityId: String) {
        val eventId = canonicalUuid(requiredText(payload, "id"))
        require(eventId == entityId) { "History event ID mismatch" }
        val existing = statsDao.getEventBySyncId(eventId)
        if (change.operation == "delete") { if (existing != null) statsDao.deleteEvent(existing); return }
        val cloudTrackId = canonicalUuid(requiredText(payload, "track_id"))
        val map = syncDao.getMappingByCloudTrackId(userId, cloudTrackId)
            ?: error("History event references a track not yet applied")
        val trackId = map.localTrackId ?: error("History event has no local track mapping")
        val track = trackDao.getById(trackId) ?: error("History local track mapping is stale")
        val startedAt = OffsetDateTime.parse(requiredText(payload, "played_at")).toInstant().toEpochMilli()
        val event = PlayEventEntity(id = existing?.id ?: 0L, trackId = track.id, title = track.title, artist = track.artist,
            startedAt = startedAt, listenedMs = payload.optLong("listened_ms", 0L).coerceIn(0L, 86_400_000L),
            completed = payload.optBoolean("completed", false), syncId = eventId)
        if (existing == null) statsDao.insertEvent(event)
        else if (existing != event) statsDao.updateEvent(event)
    }

    private fun requiredText(payload: JSONObject, field: String): String = payload.optString(field).trim().also {
        require(it.isNotBlank() && it != "null") { "Missing required field: " + field }
    }

    private fun canonicalUuid(value: String): String {
        val clean = value.trim()
        val parsed = UUID.fromString(clean)
        require(parsed.toString().equals(clean, ignoreCase = true)) { "Invalid UUID value" }
        return parsed.toString()
    }

    private fun safeHttpsUrl(raw: String): String? {
        val value = raw.trim().takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.userInfo != null) return null
        return value
    }
}