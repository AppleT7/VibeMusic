package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.DesktopLibraryData
import com.vibemusic.desktop.core.DesktopLibraryIds
import com.vibemusic.desktop.core.DesktopLibrarySyncState
import com.vibemusic.desktop.core.DesktopSyncChange
import com.vibemusic.desktop.core.DesktopSyncMutation
import com.vibemusic.desktop.core.DesktopSyncTrackSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

data class DesktopSyncOutcome(
    val data: DesktopLibraryData,
    val pushed: Int,
    val skippedLocalOnly: Int,
    val pulled: Int,
    val applied: Int,
    val pending: Int
)

/**
 * Manual Supabase sync for the Desktop collection.
 *
 * The account queue, cursor, mappings and inbox are saved inside the existing atomic
 * library.json file. All network payloads are explicit metadata DTOs; Desktop paths,
 * webpage URLs, stream URLs, credentials and local hashes are never serialized.
 */
class DesktopLibrarySyncClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private data class HttpResult(val status: Int, val body: String)

    private class HttpFailure(val status: Int, message: String) :
        IllegalStateException("HTTP " + status + ": " + message)

    suspend fun syncOnce(
        url: String,
        anonKey: String,
        userId: String,
        accessToken: String,
        initial: DesktopLibraryData,
        persist: (DesktopLibraryData) -> Unit,
        pageSize: Int = 100,
        maxPages: Int = 30
    ): DesktopSyncOutcome = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = anonKey.trim()
        val cleanUser = DesktopLibraryIds.canonicalUuid(userId)
            ?: error("Invalid authenticated Desktop account ID")
        val cleanToken = accessToken.trim()
        require(cleanUrl.startsWith("https://")) { "A valid HTTPS Supabase URL is required" }
        require(cleanKey.length >= 20) { "Supabase public key is missing" }
        require(cleanToken.isNotBlank()) { "A signed-in access token is required" }
        SyncRun(
            base = cleanUrl,
            anonKey = cleanKey,
            token = cleanToken,
            userId = cleanUser,
            initial = initial,
            persist = persist,
            pageSize = pageSize.coerceIn(1, 500),
            maxPages = maxPages.coerceIn(1, 50)
        ).execute()
    }

    private inner class SyncRun(
        private val base: String,
        private val anonKey: String,
        private val token: String,
        private val userId: String,
        initial: DesktopLibraryData,
        private val persist: (DesktopLibraryData) -> Unit,
        private val pageSize: Int,
        private val maxPages: Int
    ) {
        private var data = initial
        private var state = initial.syncStates[userId]
            ?.takeIf { it.userId == userId }
            ?: DesktopLibrarySyncState(userId = userId)

        private fun commit() {
            data = data.copy(syncStates = data.syncStates + (userId to state))
            persist(data)
        }

        suspend fun execute(): DesktopSyncOutcome {
            data = com.vibemusic.desktop.core.DesktopLibrarySyncBootstrap.queueInitialSnapshot(data, userId)
            state = data.syncStates[userId]
                ?.takeIf { it.userId == userId }
                ?: DesktopLibrarySyncState(userId = userId)
            commit()
            var pushed = 0
            var skipped = 0
            var pulled = 0
            var applied = applyInbox()

            while (state.queue.isNotEmpty()) {
                val mutation = state.queue.first()
                try {
                    val sent = pushOne(mutation)
                    if (sent) pushed++ else skipped++
                    state = state.copy(
                        queue = state.queue.drop(1),
                        skippedLocalOnly = state.skippedLocalOnly + if (sent) 0 else 1
                    )
                    commit()
                } catch (failure: Throwable) {
                    val failed = mutation.copy(
                        attemptCount = mutation.attemptCount + 1,
                        lastError = failure.message.orEmpty().take(500)
                    )
                    state = state.copy(queue = listOf(failed) + state.queue.drop(1))
                    commit()
                    throw failure
                }
            }

            for (page in 0 until maxPages) {
                val count = pullPage(pageSize)
                if (count == 0) break
                pulled += count
                applied += applyInbox()
                if (count < pageSize) break
            }

            state = state.copy(lastSyncAt = System.currentTimeMillis())
            commit()
            return DesktopSyncOutcome(
                data = data,
                pushed = pushed,
                skippedLocalOnly = skipped,
                pulled = pulled,
                applied = applied,
                pending = state.queue.size
            )
        }

        private suspend fun pushOne(mutation: DesktopSyncMutation): Boolean =
            when (mutation.entityType) {
                "favorite" -> pushFavorite(mutation)
                "playlist" -> pushPlaylist(mutation)
                "playlist_item" -> pushPlaylistItem(mutation)
                "history_event" -> pushHistory(mutation)
                else -> error("Unsupported Desktop sync entity: " + mutation.entityType)
            }

        private suspend fun pushFavorite(mutation: DesktopSyncMutation): Boolean {
            val snapshot = mutation.track ?: return false
            if (mutation.operation == "upsert") {
                val track = ensureTrack(snapshot)
                val filters = mapOf(
                    "user_id" to ("eq." + userId),
                    "track_id" to ("eq." + track.str("id"))
                )
                val existing = getOne("user_library_favorites", "track_id,deleted_at", filters)
                if (existing == null) {
                    try {
                        post("user_library_favorites", buildJsonObject { put("track_id", track.str("id")) })
                    } catch (failure: HttpFailure) {
                        if (failure.status != 409) throw failure
                        val raced = getOne("user_library_favorites", "track_id,deleted_at", filters)
                            ?: throw failure
                        if (!raced.isNull("deleted_at")) {
                            patch("user_library_favorites", filters, buildJsonObject { put("deleted_at", JsonNull) })
                        }
                    }
                } else if (!existing.isNull("deleted_at")) {
                    patch("user_library_favorites", filters, buildJsonObject { put("deleted_at", JsonNull) })
                }
                return true
            }

            val track = resolveTrack(snapshot) ?: return false
            val filters = mapOf(
                "user_id" to ("eq." + userId),
                "track_id" to ("eq." + track.str("id")),
                "deleted_at" to "is.null"
            )
            patch("user_library_favorites", filters, buildJsonObject {
                put("deleted_at", Instant.now().toString())
            })
            return true
        }

        private suspend fun pushPlaylist(mutation: DesktopSyncMutation): Boolean {
            val playlistId = DesktopLibraryIds.canonicalUuid(mutation.playlistId) ?: return false
            if (mutation.operation == "delete") {
                val row = getOne(
                    "user_library_playlists", "id,deleted_at",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + playlistId))
                ) ?: return true
                if (row.isNull("deleted_at")) {
                    patch(
                        "user_library_playlists",
                        mapOf("user_id" to ("eq." + userId), "id" to ("eq." + playlistId), "deleted_at" to "is.null"),
                        buildJsonObject { put("deleted_at", Instant.now().toString()) }
                    )
                }
                return true
            }
            ensurePlaylist(playlistId, mutation.playlistName.orEmpty(), mutation.previousName)
            return true
        }

        private suspend fun pushPlaylistItem(mutation: DesktopSyncMutation): Boolean {
            val playlistId = DesktopLibraryIds.canonicalUuid(mutation.playlistId) ?: return false
            val itemId = DesktopLibraryIds.canonicalUuid(mutation.itemId) ?: return false
            val trackSnapshot = mutation.track ?: return false
            if (mutation.operation == "upsert") {
                // Membership changes must not be blocked by a concurrent remote rename.
                // The playlist row is already queued before this operation; only verify
                // that the remote parent exists and is still active.
                val parent = getOne(
                    "user_library_playlists",
                    "id,name,deleted_at",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + playlistId))
                ) ?: error("Playlist must be created before its membership")
                check(parent.isNull("deleted_at")) {
                    "Playlist was deleted remotely; stale membership upload was blocked"
                }
                val track = ensureTrack(trackSnapshot)
                val position = (mutation.position ?: 0L).coerceAtLeast(0L)
                val filters = mapOf("user_id" to ("eq." + userId), "id" to ("eq." + itemId))
                var row = getOne(
                    "user_library_playlist_items",
                    "id,playlist_id,track_id,position,deleted_at",
                    filters
                )
                if (row == null) {
                    try {
                        post("user_library_playlist_items", buildJsonObject {
                            put("id", itemId)
                            put("playlist_id", playlistId)
                            put("track_id", track.str("id"))
                            put("position", position)
                        })
                        row = getOne(
                            "user_library_playlist_items",
                            "id,playlist_id,track_id,position,deleted_at",
                            filters
                        )
                    } catch (failure: HttpFailure) {
                        if (failure.status != 409) throw failure
                        row = getOne(
                            "user_library_playlist_items",
                            "id,playlist_id,track_id,position,deleted_at",
                            filters
                        ) ?: throw failure
                    }
                }
                if (row != null) {
                    check(row.str("playlist_id") == playlistId && row.str("track_id") == track.str("id")) {
                        "Playlist item UUID collision; remote row was preserved"
                    }
                    check(row.isNull("deleted_at")) {
                        "Playlist item was deleted remotely; stale upload was blocked"
                    }
                    check(row.long("position") == position) {
                        "Playlist order conflict; remote order was preserved"
                    }
                }
                return true
            }

            val track = resolveTrack(trackSnapshot) ?: return false
            val filters = mapOf(
                "user_id" to ("eq." + userId),
                "id" to ("eq." + itemId),
                "playlist_id" to ("eq." + playlistId)
            )
            val row = getOne(
                "user_library_playlist_items",
                "id,playlist_id,track_id,deleted_at",
                filters
            ) ?: return true
            check(row.str("track_id") == track.str("id")) {
                "Playlist item identity conflict; remote row was preserved"
            }
            if (row.isNull("deleted_at")) {
                patch(
                    "user_library_playlist_items",
                    filters + ("deleted_at" to "is.null"),
                    buildJsonObject { put("deleted_at", Instant.now().toString()) }
                )
            }
            return true
        }

        private suspend fun pushHistory(mutation: DesktopSyncMutation): Boolean {
            val eventId = DesktopLibraryIds.canonicalUuid(mutation.eventId) ?: return false
            val trackSnapshot = mutation.track ?: return false
            if (mutation.operation == "delete") {
                val row = getOne(
                    "user_library_history", "id,deleted_at",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + eventId))
                ) ?: return true
                if (row.isNull("deleted_at")) {
                    patch(
                        "user_library_history",
                        mapOf("user_id" to ("eq." + userId), "id" to ("eq." + eventId), "deleted_at" to "is.null"),
                        buildJsonObject { put("deleted_at", Instant.now().toString()) }
                    )
                }
                return true
            }

            val track = ensureTrack(trackSnapshot)
            val playedAt = Instant.ofEpochMilli((mutation.playedAt ?: 0L).coerceAtLeast(0L)).toString()
            val payload = buildJsonObject {
                put("id", eventId)
                put("track_id", track.str("id"))
                put("played_at", playedAt)
                put("listened_ms", 0L)
                put("completed", false)
            }
            try {
                post("user_library_history", payload)
            } catch (failure: HttpFailure) {
                if (failure.status != 409) throw failure
                val row = getOne(
                    "user_library_history", "id,track_id,played_at,listened_ms,completed",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + eventId))
                ) ?: throw failure
                check(row.str("track_id") == track.str("id") &&
                    parseInstant(row.str("played_at")) == parseInstant(playedAt) &&
                    row.long("listened_ms") == 0L && !row.bool("completed")
                ) { "History event UUID conflict; remote event was preserved" }
            }
            return true
        }

        private suspend fun ensureTrack(snapshot: DesktopSyncTrackSnapshot): JsonObject {
            val identity = DesktopLibraryIds.providerKey(snapshot)
            val mappedId = state.mappings[identity]
            var row: JsonObject? = null
            if (DesktopLibraryIds.canonicalUuid(mappedId) != null) {
                row = getOne(
                    "user_library_tracks", "id,provider,provider_track_id,deleted_at,server_revision",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + mappedId))
                )
                if (row != null) {
                    check(row.str("provider") == snapshot.provider &&
                        row.str("provider_track_id") == snapshot.providerTrackId
                    ) { "Cloud track mapping identity mismatch; remote row was preserved" }
                }
            }
            if (row == null) row = findTrack(snapshot)
            if (row == null) {
                try {
                    row = post("user_library_tracks", trackPayload(snapshot))
                } catch (failure: HttpFailure) {
                    if (failure.status != 409) throw failure
                    row = findTrack(snapshot) ?: throw failure
                }
            }
            val saved = row ?: error("Supabase did not return a cloud track")
            val cloudId = DesktopLibraryIds.canonicalUuid(saved.str("id"))
                ?: error("Supabase returned an invalid cloud track UUID")
            check(saved.isNull("deleted_at")) {
                "Track was deleted in the cloud library; stale upload was blocked"
            }
            state = state.copy(
                mappings = state.mappings + (identity to cloudId),
                tracks = state.tracks + (cloudId to snapshot)
            )
            commit()
            return saved
        }

        private suspend fun resolveTrack(snapshot: DesktopSyncTrackSnapshot): JsonObject? {
            val identity = DesktopLibraryIds.providerKey(snapshot)
            val mappedId = state.mappings[identity]
            if (DesktopLibraryIds.canonicalUuid(mappedId) != null) {
                val mapped = getOne(
                    "user_library_tracks", "id,provider,provider_track_id,deleted_at,server_revision",
                    mapOf("user_id" to ("eq." + userId), "id" to ("eq." + mappedId))
                )
                if (mapped != null &&
                    mapped.str("provider") == snapshot.provider &&
                    mapped.str("provider_track_id") == snapshot.providerTrackId
                ) return mapped
            }
            val row = findTrack(snapshot)
            if (row != null) {
                val cloudId = DesktopLibraryIds.canonicalUuid(row.str("id"))
                    ?: error("Supabase returned an invalid cloud track UUID")
                state = state.copy(mappings = state.mappings + (identity to cloudId))
                commit()
            }
            return row
        }

        private suspend fun findTrack(snapshot: DesktopSyncTrackSnapshot): JsonObject? =
            getOne(
                "user_library_tracks",
                "id,provider,provider_track_id,deleted_at,server_revision",
                mapOf(
                    "user_id" to ("eq." + userId),
                    "provider" to ("eq." + snapshot.provider),
                    "provider_track_id" to ("eq." + snapshot.providerTrackId)
                )
            )

        private suspend fun ensurePlaylist(
            playlistId: String,
            name: String,
            previousName: String?
        ): JsonObject {
            val filters = mapOf("user_id" to ("eq." + userId), "id" to ("eq." + playlistId))
            var row = getOne("user_library_playlists", "id,name,deleted_at,server_revision", filters)
            if (row == null) {
                try {
                    row = post("user_library_playlists", buildJsonObject {
                        put("id", playlistId)
                        put("name", name.trim().take(80))
                    })
                } catch (failure: HttpFailure) {
                    if (failure.status != 409) throw failure
                    row = getOne("user_library_playlists", "id,name,deleted_at,server_revision", filters)
                        ?: throw failure
                }
            }
            val existing = row ?: error("Supabase did not return the playlist")
            check(existing.str("id") == playlistId) { "Playlist ID mismatch" }
            check(existing.isNull("deleted_at")) {
                "Playlist was deleted remotely; stale upload was blocked"
            }
            val desiredName = name.trim().take(80)
            if (existing.str("name") != desiredName) {
                check(!previousName.isNullOrBlank() && existing.str("name") == previousName) {
                    "Playlist name conflict; remote version was preserved"
                }
                val patchFilters = filters + mapOf(
                    "name" to ("eq." + previousName),
                    "deleted_at" to "is.null"
                )
                val changed = patch(
                    "user_library_playlists",
                    patchFilters,
                    buildJsonObject { put("name", desiredName) }
                ).firstOrNull()
                check(changed != null && changed.str("name") == desiredName) {
                    "Playlist was renamed on another device; remote version was preserved"
                }
                return changed
            }
            return existing
        }

        private suspend fun pullPage(limit: Int): Int {
            if (state.inbox.isNotEmpty()) return 0
            val rows = getRows(
                "user_library_changes",
                "server_revision,entity_type,entity_id,operation,payload,created_at",
                mapOf(
                    "user_id" to ("eq." + userId),
                    "server_revision" to ("gt." + state.lastServerRevision)
                ),
                mapOf("order" to "server_revision.asc", "limit" to limit.toString())
            )
            var previous = state.lastServerRevision
            val changes = rows.map { row ->
                val revision = row.long("server_revision")
                require(revision > previous) { "Server revisions are not strictly increasing" }
                val type = row.str("entity_type")
                require(type in setOf("track", "favorite", "playlist", "playlist_item", "history_event")) {
                    "Unsupported cloud change type: " + type
                }
                val entityId = DesktopLibraryIds.canonicalUuid(row.str("entity_id"))
                    ?: error("Cloud change has an invalid entity UUID")
                val operation = row.str("operation")
                require(operation == "upsert" || operation == "delete") {
                    "Cloud change has an invalid operation"
                }
                val payload = row["payload"]?.jsonObject
                    ?: error("Cloud change is missing its row snapshot")
                require(payload.str("user_id") == userId) { "Cloud change belongs to another account" }
                previous = revision
                DesktopSyncChange(
                    serverRevision = revision,
                    entityType = type,
                    entityId = entityId,
                    operation = operation,
                    payloadJson = payload.toString()
                )
            }
            if (changes.isEmpty()) return 0
            require(state.inbox.size + changes.size <= 2_000) {
                "Desktop sync inbox is full; apply pending changes before pulling more"
            }
            state = state.copy(inbox = state.inbox + changes, lastServerRevision = previous)
            commit()
            return changes.size
        }

        private suspend fun applyInbox(): Int {
            if (state.inbox.isEmpty()) return 0
            var nextData = data
            var nextState = state
            val pending = state.inbox.sortedBy { it.serverRevision }
            for (change in pending) {
                val payload = json.parseToJsonElement(change.payloadJson).jsonObject
                require(payload.str("user_id") == userId) { "Cloud inbox account mismatch" }
                when (change.entityType) {
                    "track" -> {
                        if (change.operation == "upsert") {
                            require(payload.str("id") == change.entityId) { "Cloud track ID mismatch" }
                            val snapshot = snapshotFromPayload(payload)
                            nextState = nextState.copy(
                                tracks = nextState.tracks + (change.entityId to snapshot),
                                mappings = nextState.mappings + (DesktopLibraryIds.providerKey(snapshot) to change.entityId)
                            )
                        }
                    }
                    "favorite" -> {
                        val cloudTrackId = DesktopLibraryIds.canonicalUuid(payload.str("track_id"))
                            ?: error("Cloud favourite has an invalid track UUID")
                        require(cloudTrackId == change.entityId) { "Cloud favourite ID mismatch" }
                        val snapshot = nextState.tracks[cloudTrackId]
                            ?: error("Cloud favourite references a track not yet applied")
                        val record = snapshot.toRecord()
                        val has = nextData.favorites.any { sameProviderIdentity(it, snapshot) }
                        val active = change.operation == "upsert" && payload.isNull("deleted_at")
                        val favorites = when {
                            active && !has -> listOf(record) + nextData.favorites
                            active -> nextData.favorites.map {
                                if (sameProviderIdentity(it, snapshot)) mergeRemoteRecord(it, record) else it
                            }
                            else -> nextData.favorites.filterNot { sameProviderIdentity(it, snapshot) }
                        }
                        nextData = nextData.copy(favorites = favorites)
                    }
                    "playlist" -> {
                        val playlistId = DesktopLibraryIds.canonicalUuid(payload.str("id"))
                            ?: error("Cloud playlist has an invalid UUID")
                        require(playlistId == change.entityId) { "Cloud playlist ID mismatch" }
                        val existing = nextData.playlists.firstOrNull { it.id == playlistId }
                        val deleted = change.operation == "delete" || !payload.isNull("deleted_at")
                        val playlists = when {
                            deleted -> nextData.playlists.filterNot { it.id == playlistId }
                            existing == null -> nextData.playlists + com.vibemusic.desktop.core.DesktopPlaylist(
                                id = playlistId,
                                name = payload.str("name").take(80),
                                createdAt = parseInstant(payload.str("created_at")),
                                updatedAt = parseInstant(payload.str("updated_at"))
                            )
                            else -> nextData.playlists.map {
                                if (it.id == playlistId) it.copy(
                                    name = payload.str("name").take(80),
                                    updatedAt = parseInstant(payload.str("updated_at"))
                                ) else it
                            }
                        }
                        nextData = nextData.copy(playlists = playlists)
                    }
                    "playlist_item" -> {
                        val itemId = DesktopLibraryIds.canonicalUuid(payload.str("id"))
                            ?: error("Cloud playlist item has an invalid UUID")
                        require(itemId == change.entityId) { "Cloud playlist item ID mismatch" }
                        val playlistId = DesktopLibraryIds.canonicalUuid(payload.str("playlist_id"))
                            ?: error("Cloud playlist item has an invalid playlist UUID")
                        val cloudTrackId = DesktopLibraryIds.canonicalUuid(payload.str("track_id"))
                            ?: error("Cloud playlist item has an invalid track UUID")
                        val snapshot = nextState.tracks[cloudTrackId]
                            ?: error("Cloud playlist item references a track not yet applied")
                        val deleted = change.operation == "delete" || !payload.isNull("deleted_at")
                        if (!deleted && nextData.playlists.none { it.id == playlistId }) {
                            error("Cloud playlist item references a playlist not yet applied")
                        }
                        nextData = nextData.copy(playlists = nextData.playlists.map { playlist ->
                            if (playlist.id != playlistId) playlist
                            else if (deleted) playlist.copy(tracks = playlist.tracks.filterNot { it.membershipId == itemId })
                            else {
                                val remoteRecord = snapshot.toRecord().copy(
                                    membershipId = itemId,
                                    position = payload.long("position").coerceAtLeast(0L)
                                )
                                val existingLocal = playlist.tracks.firstOrNull {
                                    sameProviderIdentity(it, snapshot)
                                }
                                val record = existingLocal?.let { mergeRemoteRecord(it, remoteRecord) } ?: remoteRecord
                                val withoutOld = playlist.tracks.filterNot {
                                    it.membershipId == itemId || sameProviderIdentity(it, snapshot)
                                }
                                playlist.copy(
                                    tracks = (withoutOld + record).sortedBy { it.position },
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                        })
                    }
                    "history_event" -> {
                        val eventId = DesktopLibraryIds.canonicalUuid(payload.str("id"))
                            ?: error("Cloud history event has an invalid UUID")
                        require(eventId == change.entityId) { "Cloud history event ID mismatch" }
                        val cloudTrackId = DesktopLibraryIds.canonicalUuid(payload.str("track_id"))
                            ?: error("Cloud history event has an invalid track UUID")
                        val snapshot = nextState.tracks[cloudTrackId]
                            ?: error("Cloud history event references a track not yet applied")
                        val deleted = change.operation == "delete" || !payload.isNull("deleted_at")
                        val history = if (deleted) {
                            nextData.history.filterNot { it.eventId == eventId }
                        } else {
                            val playedAt = parseInstant(payload.str("played_at"))
                            val remoteRecord = snapshot.toRecord().copy(
                                id = snapshot.localId + "@" + playedAt,
                                eventId = eventId,
                                playedAt = playedAt
                            )
                            val existingLocal = (nextData.favorites + nextData.playlists.flatMap { it.tracks })
                                .firstOrNull { sameProviderIdentity(it, snapshot) }
                            val record = existingLocal?.let { mergeRemoteRecord(it, remoteRecord) } ?: remoteRecord
                            listOf(record) + nextData.history.filterNot { it.eventId == eventId }
                        }
                        nextData = nextData.copy(history = history.take(200))
                    }
                    else -> error("Unsupported Desktop sync entity: " + change.entityType)
                }
            }
            nextState = nextState.copy(inbox = emptyList())
            data = nextData
            state = nextState
            commit()
            return pending.size
        }

        private fun snapshotFromPayload(payload: JsonObject): DesktopSyncTrackSnapshot {
            val snapshot = DesktopSyncTrackSnapshot(
                provider = payload.str("provider"),
                providerTrackId = payload.str("provider_track_id"),
                title = payload.str("title"),
                artist = payload.str("artist"),
                album = payload.str("album"),
                artworkUrl = payload.str("artwork_url"),
                durationMs = payload.long("duration_ms").coerceIn(0L, 86_400_000L)
            )
            check(DesktopSyncTrackSnapshot.from(snapshot.toRecord()) != null) {
                "Cloud track has an invalid provider identity"
            }
            return snapshot
        }

        private fun DesktopSyncTrackSnapshot.toRecord(): com.vibemusic.desktop.core.DesktopTrackRecord {
            val playableUrl = when (provider) {
                "youtube", "youtube_music" -> "https://www.youtube.com/watch?v=$providerTrackId"
                "itunes", "apple_music" -> "ytsearch1:${artist} ${title}".trim()
                else -> null
            }
            return com.vibemusic.desktop.core.DesktopTrackRecord(
                id = localId,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                artworkSource = artworkUrl.ifBlank { null },
                webpageUrl = playableUrl,
                source = "Облачная библиотека",
                provider = provider,
                providerTrackId = providerTrackId
            )
        }

        private fun sameProviderIdentity(
            record: com.vibemusic.desktop.core.DesktopTrackRecord,
            snapshot: DesktopSyncTrackSnapshot
        ): Boolean {
            val recKey = com.vibemusic.desktop.core.DesktopLibraryDeduplicator
                .canonicalProviderKey(record.provider, record.providerTrackId)
            val snapKey = com.vibemusic.desktop.core.DesktopLibraryDeduplicator
                .canonicalProviderKey(snapshot.provider, snapshot.providerTrackId)
            return recKey != null && recKey == snapKey
        }

        private fun mergeRemoteRecord(
            local: com.vibemusic.desktop.core.DesktopTrackRecord,
            remote: com.vibemusic.desktop.core.DesktopTrackRecord
        ) = remote.copy(
            localPath = local.localPath,
            webpageUrl = local.webpageUrl,
            artworkSource = local.artworkSource ?: remote.artworkSource,
            source = local.source.ifBlank { remote.source }
        )

        private fun parseInstant(value: String): Long =
            runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrDefault(0L)

        private fun trackPayload(snapshot: DesktopSyncTrackSnapshot): JsonObject = buildJsonObject {
            put("provider", snapshot.provider)
            put("provider_track_id", snapshot.providerTrackId)
            put("title", snapshot.title)
            put("artist", snapshot.artist)
            put("album", snapshot.album)
            put("artwork_url", snapshot.artworkUrl)
            put("duration_ms", snapshot.durationMs)
        }

        private suspend fun getRows(
            table: String,
            select: String,
            filters: Map<String, String>,
            extra: Map<String, String> = emptyMap()
        ): List<JsonObject> {
            val response = request("GET", tableQuery(table, select, filters, extra), null)
            if (response.status !in 200..299) throw failure(response)
            val parsed = json.parseToJsonElement(response.body.ifBlank { "[]" })
            return parsed.jsonArray.map { it.jsonObject }
        }

        private suspend fun getOne(
            table: String,
            select: String,
            filters: Map<String, String>
        ): JsonObject? = getRows(table, select, filters, mapOf("limit" to "1")).firstOrNull()

        private suspend fun post(table: String, payload: JsonObject): JsonObject? {
            val response = request("POST", "/rest/v1/" + table, payload)
            if (response.status !in 200..299) throw failure(response)
            return firstObject(response.body)
        }

        private suspend fun patch(
            table: String,
            filters: Map<String, String>,
            payload: JsonObject
        ): List<JsonObject> {
            val response = request("PATCH", tableQuery(table, "*", filters), payload)
            if (response.status !in 200..299) throw failure(response)
            return json.parseToJsonElement(response.body.ifBlank { "[] " }).jsonArray.map { it.jsonObject }
        }

        private fun firstObject(raw: String): JsonObject? {
            if (raw.isBlank()) return null
            val parsed = json.parseToJsonElement(raw)
            return when (parsed) {
                is JsonArray -> parsed.firstOrNull()?.jsonObject
                is JsonObject -> parsed
                else -> null
            }
        }

        private fun tableQuery(
            table: String,
            select: String,
            filters: Map<String, String>,
            extra: Map<String, String> = emptyMap()
        ): String {
            val values = mutableListOf("select" to select)
            values += filters.entries.map { it.key to it.value }
            values += extra.entries.map { it.key to it.value }
            return "/rest/v1/" + table + "?" + values.joinToString("&") { (key, value) ->
                enc(key) + "=" + enc(value)
            }
        }

        private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

        private fun request(method: String, path: String, payload: JsonObject?): HttpResult {
            val builder = Request.Builder()
                .url(base + path)
                .header("apikey", anonKey)
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder
                    .header("Content-Type", "application/json")
                    .header("Prefer", "return=representation")
                    .post((payload ?: JsonObject(emptyMap())).toString().toRequestBody(jsonType))
                "PATCH" -> builder
                    .header("Content-Type", "application/json")
                    .header("Prefer", "return=representation")
                    .patch((payload ?: JsonObject(emptyMap())).toString().toRequestBody(jsonType))
                else -> error("Unsupported Desktop sync HTTP method")
            }
            http.newCall(builder.build()).execute().use { response ->
                return HttpResult(response.code, response.body?.string().orEmpty())
            }
        }

        private fun failure(response: HttpResult): HttpFailure {
            val detail = runCatching {
                val obj = json.parseToJsonElement(response.body).jsonObject
                listOf("message", "details", "hint").firstNotNullOfOrNull { key ->
                    obj[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                }
            }.getOrNull().orEmpty().ifBlank {
                response.body.take(300).ifBlank { "Request failed" }
            }
            return HttpFailure(response.status, detail)
        }
    }
}

private fun JsonObject.str(name: String): String =
    this[name]?.jsonPrimitive?.contentOrNull?.takeIf { it != "null" }.orEmpty()

private fun JsonObject.long(name: String): Long =
    this[name]?.jsonPrimitive?.longOrNull ?: 0L

private fun JsonObject.bool(name: String): Boolean =
    this[name]?.jsonPrimitive?.booleanOrNull ?: false

private fun JsonObject.isNull(name: String): Boolean =
    this[name] == null || this[name] === JsonNull
