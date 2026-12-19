package com.vibemusic.app.data.repository

import androidx.room.withTransaction
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.LibrarySyncOutboxEntity
import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.remote.LibraryHistorySyncSnapshot
import com.vibemusic.app.data.remote.LibraryPlaylistItemSyncSnapshot
import com.vibemusic.app.data.remote.LibraryPlaylistSyncSnapshot
import com.vibemusic.app.data.remote.LibrarySyncSnapshotFactory
import com.vibemusic.app.data.remote.LibraryTrackSyncSnapshot
import org.json.JSONObject
import java.time.Instant

/**
 * Captures local library edits in the durable, account-scoped outbox.
 *
 * This class does not perform network requests. The outbox remains pending until
 * the server migration is deployed and a separately verified sync worker is enabled.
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
        val snapshot = LibrarySyncSnapshotFactory.track(track) ?: return
        val mapping = dao.getMapping(userId, snapshot.provider, snapshot.providerTrackId)
        val now = System.currentTimeMillis()

        val rows = mutableListOf<LibrarySyncOutboxEntity>()
        if (isFavorite) {
            rows += outbox(
                userId = userId,
                entityType = "track",
                entityId = snapshot.entityKey,
                operation = "upsert",
                payload = trackPayload(snapshot),
                createdAt = now,
                baseRevision = mapping?.serverRevision
            )
        }
        rows += outbox(
            userId = userId,
            entityType = "favorite",
            entityId = snapshot.entityKey,
            operation = if (isFavorite) "upsert" else "delete",
            payload = JSONObject()
                .put("provider", snapshot.provider)
                .put("provider_track_id", snapshot.providerTrackId),
            createdAt = now + if (isFavorite) 1L else 0L,
            baseRevision = mapping?.serverRevision
        )
        db.withTransaction { rows.forEach { dao.enqueue(it) } }
    }

    suspend fun playlist(
        playlist: PlaylistEntity,
        deleted: Boolean = false,
        previousName: String? = null
    ) {
        val userId = activeUserId() ?: return
        val snapshot = LibrarySyncSnapshotFactory.playlist(playlist) ?: return
        val payload = JSONObject()
            .put("id", snapshot.id)
            .put("name", snapshot.name)
        previousName?.trim()?.takeIf { it.isNotBlank() }?.let {
            payload.put("previous_name", it.take(80))
        }
        db.withTransaction {
            dao.enqueue(
                outbox(
                    userId = userId,
                    entityType = "playlist",
                    entityId = snapshot.id,
                    operation = if (deleted) "delete" else "upsert",
                    payload = payload,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun playlistItem(
        playlist: PlaylistEntity,
        item: PlaylistTrackCrossRef,
        track: TrackEntity,
        deleted: Boolean = false
    ) {
        val userId = activeUserId() ?: return
        val snapshot = LibrarySyncSnapshotFactory.playlistItem(playlist, item, track) ?: return
        val now = System.currentTimeMillis()
        val mapping = dao.getMapping(userId, snapshot.track.provider, snapshot.track.providerTrackId)
        val rows = mutableListOf<LibrarySyncOutboxEntity>()
        if (!deleted) {
            rows += outbox(
                userId = userId,
                entityType = "track",
                entityId = snapshot.track.entityKey,
                operation = "upsert",
                payload = trackPayload(snapshot.track),
                createdAt = now,
                baseRevision = mapping?.serverRevision
            )
            rows += outbox(
                userId = userId,
                entityType = "playlist",
                entityId = snapshot.playlistId,
                operation = "upsert",
                payload = JSONObject().put("id", snapshot.playlistId).put("name", playlist.name.trim().take(80)),
                createdAt = now + 1L
            )
        }
        val payload = JSONObject()
            .put("id", snapshot.id)
            .put("playlist_id", snapshot.playlistId)
            .put("provider", snapshot.track.provider)
            .put("provider_track_id", snapshot.track.providerTrackId)
            .put("position", snapshot.position)
        rows += outbox(
            userId = userId,
            entityType = "playlist_item",
            entityId = snapshot.id,
            operation = if (deleted) "delete" else "upsert",
            payload = payload,
            createdAt = now + if (deleted) 0L else 2L,
            baseRevision = mapping?.serverRevision
        )
        db.withTransaction { rows.forEach { dao.enqueue(it) } }
    }

    suspend fun history(event: PlayEventEntity, track: TrackEntity) {
        val userId = activeUserId() ?: return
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

        db.withTransaction {
            dao.enqueue(
                outbox(
                    userId = userId,
                    entityType = "track",
                    entityId = snapshot.track.entityKey,
                    operation = "upsert",
                    payload = trackPayload(snapshot.track),
                    createdAt = now,
                    baseRevision = mapping?.serverRevision
                )
            )
            dao.enqueue(
                outbox(
                    userId = userId,
                    entityType = "history_event",
                    entityId = snapshot.id,
                    operation = "upsert",
                    payload = historyPayload,
                    createdAt = now + 1L
                )
            )
        }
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
