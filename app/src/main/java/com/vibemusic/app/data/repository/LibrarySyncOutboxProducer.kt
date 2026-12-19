package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.AppDatabase
import androidx.room.withTransaction
import com.vibemusic.app.data.local.LibrarySyncOutboxEntity
import com.vibemusic.app.data.local.LibrarySyncStateEntity
import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.remote.LibrarySyncSnapshotFactory
import com.vibemusic.app.data.remote.LibraryTrackSyncSnapshot
import org.json.JSONObject
import java.time.Instant

/**
 * Captures local library edits in the durable, account-scoped outbox.
 *
 * This class does not perform network requests. The caller must invoke each method
 * inside the same Room transaction as the corresponding local library mutation.
 * The manual sync flow drains this outbox only after the server acknowledges each operation.
 */
class LibrarySyncOutboxProducer(
    private val db: AppDatabase,
    private val currentUserId: () -> String?
) {
    private val dao = db.librarySyncDao()

    private fun activeUserId(): String? =
        currentUserId()?.trim()?.takeIf { it.isNotBlank() }

    suspend fun favorite(track: TrackEntity, isFavorite: Boolean) {
        val userId = activeUserId() ?: return
        favoriteForUser(userId, track, isFavorite)
    }

    private suspend fun favoriteForUser(
        userId: String,
        track: TrackEntity,
        isFavorite: Boolean,
        deduplicateExisting: Boolean = false
    ) {
        val snapshot = LibrarySyncSnapshotFactory.track(track) ?: return
        val mapping = dao.getMapping(userId, snapshot.provider, snapshot.providerTrackId)
        val now = System.currentTimeMillis()

        if (isFavorite) {
            enqueueOperation(
                outbox(
                    userId = userId,
                    entityType = "track",
                    entityId = snapshot.entityKey,
                    operation = "upsert",
                    payload = trackPayload(snapshot),
                    createdAt = now,
                    baseRevision = mapping?.serverRevision
                ),
                deduplicateExisting = deduplicateExisting
            )
        }
        enqueueOperation(
            outbox(
                userId = userId,
                entityType = "favorite",
                entityId = snapshot.entityKey,
                operation = if (isFavorite) "upsert" else "delete",
                payload = JSONObject()
                    .put("provider", snapshot.provider)
                    .put("provider_track_id", snapshot.providerTrackId),
                createdAt = now + if (isFavorite) 1L else 0L,
                baseRevision = mapping?.serverRevision
            ),
            deduplicateExisting = deduplicateExisting
        )
    }

    suspend fun playlist(
        playlist: PlaylistEntity,
        deleted: Boolean = false,
        previousName: String? = null
    ) {
        val userId = activeUserId() ?: return
        playlistForUser(userId, playlist, deleted, previousName)
    }

    private suspend fun playlistForUser(
        userId: String,
        playlist: PlaylistEntity,
        deleted: Boolean = false,
        previousName: String? = null,
        deduplicateExisting: Boolean = false
    ) {
        val snapshot = LibrarySyncSnapshotFactory.playlist(playlist) ?: return
        val payload = JSONObject()
            .put("id", snapshot.id)
            .put("name", snapshot.name)
        previousName?.trim()?.takeIf { it.isNotBlank() }?.let {
            payload.put("previous_name", it.take(80))
        }
        enqueueOperation(
            outbox(
                userId = userId,
                entityType = "playlist",
                entityId = snapshot.id,
                operation = if (deleted) "delete" else "upsert",
                payload = payload,
                createdAt = System.currentTimeMillis() + if (deleted) 1L else 0L
            ),
            deduplicateExisting = deduplicateExisting
        )
    }

    suspend fun playlistItem(
        playlist: PlaylistEntity,
        item: PlaylistTrackCrossRef,
        track: TrackEntity,
        deleted: Boolean = false
    ) {
        val userId = activeUserId() ?: return
        playlistItemForUser(userId, playlist, item, track, deleted)
    }

    private suspend fun playlistItemForUser(
        userId: String,
        playlist: PlaylistEntity,
        item: PlaylistTrackCrossRef,
        track: TrackEntity,
        deleted: Boolean = false,
        deduplicateExisting: Boolean = false
    ) {
        val snapshot = LibrarySyncSnapshotFactory.playlistItem(playlist, item, track) ?: return
        val now = System.currentTimeMillis()
        val mapping = dao.getMapping(userId, snapshot.track.provider, snapshot.track.providerTrackId)

        if (!deleted) {
            enqueueOperation(
                outbox(
                    userId = userId,
                    entityType = "track",
                    entityId = snapshot.track.entityKey,
                    operation = "upsert",
                    payload = trackPayload(snapshot.track),
                    createdAt = now,
                    baseRevision = mapping?.serverRevision
                ),
                deduplicateExisting = deduplicateExisting
            )
            enqueueOperation(
                outbox(
                    userId = userId,
                    entityType = "playlist",
                    entityId = snapshot.playlistId,
                    operation = "upsert",
                    payload = JSONObject()
                        .put("id", snapshot.playlistId)
                        .put("name", playlist.name.trim().take(80)),
                    createdAt = now + 1L
                ),
                deduplicateExisting = deduplicateExisting
            )
        }
        val payload = JSONObject()
            .put("id", snapshot.id)
            .put("playlist_id", snapshot.playlistId)
            .put("provider", snapshot.track.provider)
            .put("provider_track_id", snapshot.track.providerTrackId)
            .put("position", snapshot.position)
        enqueueOperation(
            outbox(
                userId = userId,
                entityType = "playlist_item",
                entityId = snapshot.id,
                operation = if (deleted) "delete" else "upsert",
                payload = payload,
                createdAt = now + if (deleted) 0L else 2L,
                baseRevision = mapping?.serverRevision
            ),
            deduplicateExisting = deduplicateExisting
        )
    }

    suspend fun history(event: PlayEventEntity, track: TrackEntity) {
        val userId = activeUserId() ?: return
        historyForUser(userId, event, track)
    }

    private suspend fun historyForUser(
        userId: String,
        event: PlayEventEntity,
        track: TrackEntity,
        deduplicateExisting: Boolean = false
    ) {
        val snapshot = LibrarySyncSnapshotFactory.history(event, track) ?: return
        val mapping = dao.getMapping(userId, snapshot.track.provider, snapshot.track.providerTrackId)
        val now = System.currentTimeMillis()
        val historyPayload = JSONObject()
            .put("id", snapshot.id)
            .put("provider", snapshot.track.provider)
            .put("provider_track_id", snapshot.track.providerTrackId)
            .put("played_at", Instant.ofEpochMilli(snapshot.playedAt).toString())
            .put("listened_ms", snapshot.listenedMs)
            .put("completed", snapshot.completed)

        enqueueOperation(
            outbox(
                userId = userId,
                entityType = "track",
                entityId = snapshot.track.entityKey,
                operation = "upsert",
                payload = trackPayload(snapshot.track),
                createdAt = now,
                baseRevision = mapping?.serverRevision
            ),
            deduplicateExisting = deduplicateExisting
        )
        enqueueOperation(
            outbox(
                userId = userId,
                entityType = "history_event",
                entityId = snapshot.id,
                operation = "upsert",
                payload = historyPayload,
                createdAt = now + 1L
            ),
            deduplicateExisting = deduplicateExisting
        )
    }

    /**
     * Queues one provider-backed snapshot of the collection that existed before this
     * account's first manual sync. The account marker and all outbox rows are committed
     * in one Room transaction, so retries cannot repeat a partial bootstrap.
     */
    suspend fun bootstrapExistingLibrary(userId: String): Int {
        val accountId = userId.trim().takeIf { it.isNotBlank() } ?: return 0
        check(activeUserId()?.trim() == accountId) {
            "Account changed before the initial library snapshot was queued"
        }
        return db.withTransaction {
            val syncUserId = accountId
            val syncDao = db.librarySyncDao()
            syncDao.insertStateIfAbsent(LibrarySyncStateEntity(userId = syncUserId))
            val currentState = syncDao.getState(syncUserId)
            if (currentState?.initialSnapshotQueued == true) return@withTransaction 0

            var queuedRecords = 0
            val tracks = db.trackDao().getAllTracksOnce()
            tracks.filter { it.isFavorite }.forEach { track ->
                if (LibrarySyncSnapshotFactory.track(track) != null) {
                    favoriteForUser(syncUserId, track, isFavorite = true, deduplicateExisting = true)
                    queuedRecords++
                }
            }

            val playlists = db.playlistDao().getAllPlaylistsOnce()
            val memberships = db.playlistDao().getAllCrossRefsOnce()
            val tracksById = tracks.associateBy { it.id }
            playlists.forEach playlistLoop@ { playlist ->
                if (LibrarySyncSnapshotFactory.playlist(playlist) == null) return@playlistLoop
                playlistForUser(syncUserId, playlist, deduplicateExisting = true)
                memberships.asSequence()
                    .filter { it.playlistId == playlist.id }
                    .forEach membershipLoop@ { membership ->
                        val track = tracksById[membership.trackId] ?: return@membershipLoop
                        if (LibrarySyncSnapshotFactory.playlistItem(playlist, membership, track) != null) {
                            playlistItemForUser(syncUserId, playlist, membership, track, deduplicateExisting = true)
                            queuedRecords++
                        }
                    }
                queuedRecords++
            }

            val events = db.statsDao().getEligibleEventsForLibrarySync()
            events.forEach eventLoop@ { event ->
                val track = tracksById[event.trackId] ?: db.trackDao().getById(event.trackId) ?: return@eventLoop
                if (LibrarySyncSnapshotFactory.history(event, track) != null) {
                    historyForUser(syncUserId, event, track, deduplicateExisting = true)
                    queuedRecords++
                }
            }

            val marked = syncDao.markInitialSnapshotQueued(syncUserId, System.currentTimeMillis())
            check(marked == 1) {
                "Could not atomically mark the initial Android library snapshot as queued"
            }
            queuedRecords
        }
    }

    private suspend fun enqueueOperation(
        operation: LibrarySyncOutboxEntity,
        deduplicateExisting: Boolean
    ) {
        if (deduplicateExisting && dao.hasUnacknowledgedOperation(
                userId = operation.userId,
                entityType = operation.entityType,
                entityId = operation.entityId,
                operation = operation.operation
            )
        ) return
        dao.enqueue(operation)
    }

    private fun trackPayload(snapshot: LibraryTrackSyncSnapshot): JSONObject =
        JSONObject()
            .put("provider", snapshot.provider)
            .put("provider_track_id", snapshot.providerTrackId)
            .put("title", snapshot.title)
            .put("artist", snapshot.artist)
            .put("album", snapshot.album)
            .put("artwork_url", snapshot.artworkUrl.orEmpty())
            .put("duration_ms", snapshot.durationMs)

    private fun outbox(
        userId: String,
        entityType: String,
        entityId: String,
        operation: String,
        payload: JSONObject,
        createdAt: Long,
        baseRevision: Long? = null
    ) = LibrarySyncOutboxEntity(
        userId = userId,
        entityType = entityType,
        entityId = entityId,
        operation = operation,
        payloadJson = payload.toString(),
        createdAt = createdAt,
        baseServerRevision = baseRevision
    )
}
