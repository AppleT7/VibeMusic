package com.vibemusic.app.data.remote

import androidx.room.withTransaction
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.LibrarySyncDao
import com.vibemusic.app.data.local.LibrarySyncInboxEntity
import com.vibemusic.app.data.local.LibrarySyncStateEntity
import com.vibemusic.app.data.local.LibrarySyncOutboxEntity
import com.vibemusic.app.data.local.LibraryTrackMappingEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Performs the Android side of manual account-scoped Supabase library sync.
 *
 * Outbox uploads and durable change-feed staging are separate from the Room inbox applier:
 * downloaded changes are not considered visible until that applier commits them locally.
 */
class SupabaseLibrarySyncClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private data class HttpResult(val code: Int, val body: String)

    private class HttpFailure(val code: Int, message: String) :
        IllegalStateException("HTTP $code: $message")

    suspend fun pushPending(
        baseUrl: String,
        anonKey: String,
        accessToken: String,
        userId: String,
        dao: LibrarySyncDao,
        limit: Int = 50,
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl.trim().trimEnd('/')
            val key = anonKey.trim()
            val token = accessToken.trim()
            val accountId = userId.trim()
            require(base.startsWith("https://")) { "A valid HTTPS Supabase URL is required" }
            require(key.length >= 20) { "Supabase public key is missing" }
            require(token.isNotBlank()) { "A signed-in access token is required" }
            require(isUuid(accountId)) { "The authenticated account ID is invalid" }

            val totalPending = dao.getPendingCount(accountId)
            val pending = dao.getPending(accountId, limit.coerceIn(1, 200))
            var acknowledged = 0

            for (operation in pending) {
                try {
                    require(operation.userId == accountId) { "Outbox account mismatch" }
                    pushOne(base, key, token, accountId, dao, operation)
                    val removed = dao.acknowledge(accountId, operation.operationId)
                    check(removed == 1) { "Outbox acknowledgement was not persisted" }
                    acknowledged++
                    onProgress?.invoke(acknowledged, totalPending.coerceAtLeast(acknowledged))
                } catch (failure: Throwable) {
                    if (failure is CancellationException) throw failure
                    val status = librarySyncFailureStatus(
                        failure = failure,
                        httpStatusCode = (failure as? HttpFailure)?.code
                    )
                    dao.recordAttempt(
                        userId = accountId,
                        operationId = operation.operationId,
                        error = failure.message?.take(500) ?: "Unknown sync error",
                        status = status
                    )
                    if (status == "blocked") {
                        continue
                    }
                    throw failure
                }
            }
            Result.success(acknowledged)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        }
    }

    /**
     * Fetches one ordered change-feed page and durably stages it in Room.
     *
     * The account cursor is advanced in the same Room transaction as the inbox inserts.
     * The app-level change applier must consume the inbox separately; this method never
     * pretends that downloaded changes have already been reflected in visible collections.
     */
    suspend fun pullAndStageChanges(
        baseUrl: String,
        anonKey: String,
        accessToken: String,
        userId: String,
        db: AppDatabase,
        limit: Int = 100
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val base = baseUrl.trim().trimEnd('/')
            val key = anonKey.trim()
            val token = accessToken.trim()
            val accountId = userId.trim()
            require(base.startsWith("https://")) { "A valid HTTPS Supabase URL is required" }
            require(key.length >= 20) { "Supabase public key is missing" }
            require(token.isNotBlank()) { "A signed-in access token is required" }
            require(isUuid(accountId)) { "The authenticated account ID is invalid" }

            val dao = db.librarySyncDao()
            db.withTransaction {
                dao.insertStateIfAbsent(LibrarySyncStateEntity(userId = accountId))
            }
            val cursor = dao.getState(accountId)?.lastServerRevision
                ?: error("Library sync cursor was not initialized")
            val pageSize = limit.coerceIn(1, 500)
            val query = "select=server_revision,entity_type,entity_id,operation,payload,created_at" +
                "&user_id=eq.${enc(accountId)}&server_revision=gt.$cursor" +
                "&order=server_revision.asc&limit=$pageSize"
            val response = request(base, key, token, "GET", "$base/rest/v1/user_library_changes?$query", null)
            if (response.code !in 200..299) throw failure(response)

            val rows = JSONArray(response.body)
            val staged = ArrayList<LibrarySyncInboxEntity>(rows.length())
            var previousRevision = cursor
            val allowedTypes = setOf("track", "favorite", "playlist", "playlist_item", "history_event")
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                val revision = row.optLong("server_revision", -1L)
                require(revision > previousRevision) { "Change feed revisions are not strictly increasing" }
                val entityType = row.optString("entity_type")
                require(entityType in allowedTypes) { "Unsupported change-feed entity type" }
                val entityId = row.optString("entity_id")
                require(isUuid(entityId)) { "Change feed contains an invalid entity UUID" }
                val operation = row.optString("operation")
                require(operation == "upsert" || operation == "delete") { "Unsupported change-feed operation" }
                val payload = row.optJSONObject("payload")
                    ?: error("Change feed row is missing its JSON snapshot")
                staged += LibrarySyncInboxEntity(
                    userId = accountId,
                    serverRevision = revision,
                    entityType = entityType,
                    entityId = entityId,
                    operation = operation,
                    payloadJson = payload.toString(),
                    receivedAt = System.currentTimeMillis()
                )
                previousRevision = revision
            }

            if (staged.isNotEmpty()) {
                db.withTransaction {
                    dao.stageChanges(staged)
                    // The inbox and cursor commit together. A process death cannot skip a page.
                    dao.advanceCursor(accountId, previousRevision, System.currentTimeMillis())
                }
            }
            Result.success(staged.size)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        }
    }

    private suspend fun pushOne(
        base: String,
        anonKey: String,
        token: String,
        userId: String,
        dao: LibrarySyncDao,
        operation: LibrarySyncOutboxEntity
    ) {
        val payload = JSONObject(operation.payloadJson)
        when (operation.entityType) {
            "track" -> {
                check(operation.operation == "upsert") { "Track tombstones are not supported by sync v1" }
                val provider = requiredText(payload, "provider")
                require(provider in setOf("itunes", "apple_music", "youtube_music", "youtube", "community")) {
                    "Unsupported provider identity"
                }
                val providerTrackId = requiredText(payload, "provider_track_id")
                val row = ensureTrack(base, anonKey, token, userId, dao, provider, providerTrackId, payload)
                saveMapping(dao, userId, provider, providerTrackId, row)
            }
            "favorite" -> {
                val provider = requiredText(payload, "provider")
                val providerTrackId = requiredText(payload, "provider_track_id")
                val track = if (operation.operation == "delete") {
                    findTrack(base, anonKey, token, userId, dao, provider, providerTrackId)
                } else {
                    resolveTrack(base, anonKey, token, userId, dao, provider, providerTrackId)
                }
                if (track != null) syncFavorite(base, anonKey, token, userId, track, operation.operation)
            }
            "playlist" -> syncPlaylist(
                base, anonKey, token, userId, operation.operation,
                requiredUuid(payload, "id"),
                requiredText(payload, "name"),
                payload.optString("previous_name").takeIf { it.isNotBlank() && it != "null" }
            )
            "playlist_item" -> {
                val trackId = if (operation.operation == "delete") {
                    null
                } else {
                    resolveTrack(
                        base, anonKey, token, userId, dao,
                        requiredText(payload, "provider"),
                        requiredText(payload, "provider_track_id")
                    ).getString("id")
                }
                syncPlaylistItem(
                    base = base,
                    anonKey = anonKey,
                    token = token,
                    userId = userId,
                    operation = operation.operation,
                    itemId = requiredUuid(payload, "id"),
                    playlistId = requiredUuid(payload, "playlist_id"),
                    trackId = trackId,
                    position = payload.optLong("position", 0L).coerceAtLeast(0L)
                )
            }
            "history_event" -> {
                val track = resolveTrack(
                    base, anonKey, token, userId, dao,
                    requiredText(payload, "provider"),
                    requiredText(payload, "provider_track_id")
                )
                syncHistory(base, anonKey, token, userId, operation.operation, payload, track.getString("id"))
            }
            else -> error("Unsupported sync entity: ${operation.entityType}")
        }
    }

    private suspend fun ensureTrack(
        base: String,
        anonKey: String,
        token: String,
        userId: String,
        dao: LibrarySyncDao,
        provider: String,
        providerTrackId: String,
        payload: JSONObject
    ): JSONObject {
        val title = requiredText(payload, "title")
        val artist = requiredText(payload, "artist")
        val album = payload.optString("album", "")
        val artworkUrl = payload.optString("artwork_url", "")
        val durationMs = payload.optLong("duration_ms", 0L).coerceIn(0L, 86_400_000L)
        val body = JSONObject()
            .put("title", title)
            .put("artist", artist)
            .put("album", album)
            .put("artwork_url", artworkUrl)
            .put("duration_ms", durationMs)

        val selectCols = "select=id,server_revision,deleted_at,title,artist,album,artwork_url,duration_ms"
        val mapping = dao.getMapping(userId, provider, providerTrackId)

        // For brand-new unmapped tracks try POST directly (1 HTTP roundtrip instead of 2).
        if (mapping == null) {
            val insertBody = JSONObject(body.toString())
                .put("provider", provider)
                .put("provider_track_id", providerTrackId)
            val response = request(base, anonKey, token, "POST", "$base/rest/v1/user_library_tracks", insertBody)
            if (response.code in 200..299) {
                return firstObject(response.body) ?: error("Supabase did not return the created track")
            }
            if (response.code != 409) {
                throw failure(response)
            }
        }

        val existing = getOne(
            base, anonKey, token, "user_library_tracks",
            "$selectCols&user_id=eq.${enc(userId)}" +
                "&provider=eq.${enc(provider)}&provider_track_id=eq.${enc(providerTrackId)}"
        ) ?: run {
            val insertBody = JSONObject(body.toString())
                .put("provider", provider)
                .put("provider_track_id", providerTrackId)
            val response = request(base, anonKey, token, "POST", "$base/rest/v1/user_library_tracks", insertBody)
            if (response.code in 200..299) {
                return firstObject(response.body) ?: error("Supabase did not return the created track")
            }
            throw failure(response)
        }

        check(existing.isNull("deleted_at")) {
            "Track was deleted in the cloud library; stale upload was blocked"
        }

        val unchanged = existing.optString("title") == title &&
            existing.optString("artist") == artist &&
            existing.optString("album") == album &&
            existing.optString("artwork_url") == artworkUrl &&
            existing.optLong("duration_ms", -1L) == durationMs
        if (unchanged) {
            return existing
        }

        val id = existing.getString("id")
        val patchResp = request(
            base, anonKey, token, "PATCH",
            "$base/rest/v1/user_library_tracks?user_id=eq.${enc(userId)}&id=eq.${enc(id)}",
            body
        )
        if (patchResp.code !in 200..299) throw failure(patchResp)
        return firstObject(patchResp.body)
            ?: getOne(
                base, anonKey, token, "user_library_tracks",
                "select=id,server_revision,deleted_at&user_id=eq.${enc(userId)}&id=eq.${enc(id)}"
            )
            ?: error("Track disappeared after update")
    }

    private suspend fun findTrack(
        base: String,
        anonKey: String,
        token: String,
        userId: String,
        dao: LibrarySyncDao,
        provider: String,
        providerTrackId: String
    ): JSONObject? {
        val mapping = dao.getMapping(userId, provider, providerTrackId)
        if (mapping != null && isUuid(mapping.cloudTrackId)) {
            return JSONObject()
                .put("id", mapping.cloudTrackId)
                .put("server_revision", mapping.serverRevision)
        }
        val row = getOne(
            base, anonKey, token, "user_library_tracks",
            "select=id,server_revision,deleted_at&user_id=eq.${enc(userId)}" +
                "&provider=eq.${enc(provider)}&provider_track_id=eq.${enc(providerTrackId)}"
        ) ?: return null
        saveMapping(dao, userId, provider, providerTrackId, row)
        return row
    }

    private suspend fun resolveTrack(
        base: String,
        anonKey: String,
        token: String,
        userId: String,
        dao: LibrarySyncDao,
        provider: String,
        providerTrackId: String
    ): JSONObject =
        findTrack(base, anonKey, token, userId, dao, provider, providerTrackId)
            ?: error("Track must be uploaded before its collection relation")

    private suspend fun saveMapping(
        dao: LibrarySyncDao,
        userId: String,
        provider: String,
        providerTrackId: String,
        row: JSONObject
    ) {
        val cloudId = row.getString("id")
        val revision = row.optLong("server_revision", 0L)
        val current = dao.getMapping(userId, provider, providerTrackId)
        if (current == null) {
            dao.insertMapping(LibraryTrackMappingEntity(
                userId = userId,
                provider = provider,
                providerTrackId = providerTrackId,
                cloudTrackId = cloudId,
                localTrackId = null,
                serverRevision = revision
            ))
            val saved = dao.getMapping(userId, provider, providerTrackId)
                ?: error("Track mapping was not persisted")
            if (saved.cloudTrackId != cloudId) {
                dao.updateMapping(saved.copy(cloudTrackId = cloudId, serverRevision = revision))
            }
        } else {
            dao.updateMapping(current.copy(
                cloudTrackId = cloudId,
                serverRevision = revision,
                updatedAt = System.currentTimeMillis()
            ))
        }
    }

    private fun syncFavorite(
        base: String, anonKey: String, token: String, userId: String,
        track: JSONObject, operation: String
    ) {
        require(operation == "upsert" || operation == "delete") { "Unsupported favorite operation" }
        val trackId = track.getString("id")
        val query = "select=track_id,deleted_at&user_id=eq.${enc(userId)}&track_id=eq.${enc(trackId)}"
        if (operation == "delete") {
            val existing = getOne(base, anonKey, token, "user_library_favorites", query)
            if (existing != null && existing.isNull("deleted_at")) {
                patch(base, anonKey, token, "user_library_favorites",
                    "user_id=eq.${enc(userId)}&track_id=eq.${enc(trackId)}",
                    JSONObject().put("deleted_at", Instant.now().toString()))
            }
            return
        }
        // Optimistic POST: 1 HTTP roundtrip for new favorites.
        val response = request(base, anonKey, token, "POST",
            "$base/rest/v1/user_library_favorites", JSONObject().put("track_id", trackId))
        if (response.code in 200..299) return
        if (response.code != 409) throw failure(response)
        val existing = getOne(base, anonKey, token, "user_library_favorites", query)
        if (existing != null && existing.isNull("deleted_at")) return
        patch(base, anonKey, token, "user_library_favorites",
            "user_id=eq.${enc(userId)}&track_id=eq.${enc(trackId)}",
            JSONObject().put("deleted_at", JSONObject.NULL))
    }

    private fun syncPlaylist(
        base: String, anonKey: String, token: String, userId: String,
        operation: String, playlistId: String, name: String, previousName: String?
    ) {
        require(operation == "upsert" || operation == "delete") { "Unsupported playlist operation" }
        val query = "select=id,name,deleted_at,server_revision&user_id=eq.${enc(userId)}&id=eq.${enc(playlistId)}"
        val existing = getOne(base, anonKey, token, "user_library_playlists", query)
        if (existing == null) {
            if (operation == "delete") return
            val response = request(base, anonKey, token, "POST",
                "$base/rest/v1/user_library_playlists",
                JSONObject().put("id", playlistId).put("name", name))
            if (response.code in 200..299) return
            if (response.code == 409) {
                val raced = getOne(base, anonKey, token, "user_library_playlists", query) ?: throw failure(response)
                check(raced.isNull("deleted_at")) { "Playlist was deleted remotely; stale upload was blocked" }
                val racedName = raced.optString("name")
                if (racedName != name) {
                    check(previousName != null && racedName == previousName) {
                        "Playlist name conflict; remote version was preserved"
                    }
                    patch(
                        base, anonKey, token, "user_library_playlists",
                        "user_id=eq.${enc(userId)}&id=eq.${enc(playlistId)}&name=eq.${enc(previousName)}",
                        JSONObject().put("name", name)
                    )
                    val after = getOne(base, anonKey, token, "user_library_playlists", query)
                    check(after?.optString("name") == name) {
                        "Playlist was renamed on another device; remote version was preserved"
                    }
                }
                return
            }
            throw failure(response)
        }

        if (operation == "delete") {
            if (existing.isNull("deleted_at")) {
                patch(base, anonKey, token, "user_library_playlists",
                    "user_id=eq.${enc(userId)}&id=eq.${enc(playlistId)}",
                    JSONObject().put("deleted_at", Instant.now().toString()))
            }
            return
        }
        check(existing.isNull("deleted_at")) { "Playlist was deleted remotely; stale upload was blocked" }
        val remoteName = existing.optString("name")
        if (remoteName != name) {
            check(previousName != null && remoteName == previousName) {
                "Playlist name conflict; remote version was preserved"
            }
            // Compare-and-swap on the last locally observed name. A concurrent rename wins safely.
            patch(
                base, anonKey, token, "user_library_playlists",
                "user_id=eq.${enc(userId)}&id=eq.${enc(playlistId)}&name=eq.${enc(previousName)}",
                JSONObject().put("name", name)
            )
            val after = getOne(base, anonKey, token, "user_library_playlists",
                "select=id,name,deleted_at,server_revision&user_id=eq.${enc(userId)}&id=eq.${enc(playlistId)}")
            check(after?.optString("name") == name) {
                "Playlist was renamed on another device; remote version was preserved"
            }
        }
    }

    private fun syncPlaylistItem(
        base: String, anonKey: String, token: String, userId: String,
        operation: String, itemId: String, playlistId: String, trackId: String?, position: Long
    ) {
        require(operation == "upsert" || operation == "delete") { "Unsupported playlist item operation" }
        val query = "select=id,playlist_id,track_id,position,deleted_at&user_id=eq.${enc(userId)}&id=eq.${enc(itemId)}"
        if (operation == "upsert") {
            check(trackId != null) { "A provider-resolved track is required for playlist items" }
            val response = request(base, anonKey, token, "POST",
                "$base/rest/v1/user_library_playlist_items",
                JSONObject().put("id", itemId).put("playlist_id", playlistId)
                    .put("track_id", trackId).put("position", position))
            if (response.code in 200..299) return
            if (response.code != 409) throw failure(response)
            val raced = getOne(base, anonKey, token, "user_library_playlist_items", query) ?: throw failure(response)
            check(raced.isNull("deleted_at")) { "Playlist item was deleted remotely; stale upload was blocked" }
            check(raced.optString("playlist_id") == playlistId && raced.optString("track_id") == trackId) {
                "Playlist item ID collision; remote row was preserved"
            }
            check(raced.optLong("position") == position) { "Playlist order conflict; remote order was preserved" }
            return
        }
        val existing = getOne(base, anonKey, token, "user_library_playlist_items", query) ?: return
        check(existing.optString("playlist_id") == playlistId &&
            (trackId == null || existing.optString("track_id") == trackId)
        ) { "Playlist item identity conflict; remote row was preserved" }
        if (existing.isNull("deleted_at")) {
            patch(base, anonKey, token, "user_library_playlist_items",
                "user_id=eq.${enc(userId)}&id=eq.${enc(itemId)}",
                JSONObject().put("deleted_at", Instant.now().toString()))
        }
    }

    private fun syncHistory(
        base: String, anonKey: String, token: String, userId: String,
        operation: String, payload: JSONObject, trackId: String
    ) {
        require(operation == "upsert" || operation == "delete") { "Unsupported history operation" }
        val eventId = requiredUuid(payload, "id")
        val query = "select=id,track_id,played_at,listened_ms,completed,deleted_at&user_id=eq.${enc(userId)}&id=eq.${enc(eventId)}"
        val existing = getOne(base, anonKey, token, "user_library_history", query)
        if (operation == "delete") {
            if (existing != null && existing.isNull("deleted_at")) {
                patch(base, anonKey, token, "user_library_history",
                    "user_id=eq.${enc(userId)}&id=eq.${enc(eventId)}",
                    JSONObject().put("deleted_at", Instant.now().toString()))
            }
            return
        }

        val playedAt = requiredText(payload, "played_at")
        val listenedMs = payload.optLong("listened_ms", 0L).coerceIn(0L, 86_400_000L)
        val completed = payload.optBoolean("completed", false)
        fun epochMillis(value: String): Long =
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        val expectedPlayedAt = epochMillis(playedAt)
        fun same(row: JSONObject): Boolean =
            row.optString("track_id") == trackId &&
                runCatching { epochMillis(row.optString("played_at")) }.getOrNull() == expectedPlayedAt &&
                row.optLong("listened_ms") == listenedMs &&
                row.optBoolean("completed") == completed

        if (existing != null) {
            check(same(existing)) { "History event UUID collision; remote event was preserved" }
            return
        }
        val response = request(base, anonKey, token, "POST",
            "$base/rest/v1/user_library_history",
            JSONObject().put("id", eventId).put("track_id", trackId).put("played_at", playedAt)
                .put("listened_ms", listenedMs).put("completed", completed))
        if (response.code in 200..299) return
        if (response.code == 409) {
            val raced = getOne(base, anonKey, token, "user_library_history", query) ?: throw failure(response)
            check(same(raced)) { "History event UUID collision; remote event was preserved" }
            return
        }
        throw failure(response)
    }

    private fun getOne(
        base: String, anonKey: String, token: String, table: String, query: String
    ): JSONObject? {
        val response = request(base, anonKey, token, "GET", "$base/rest/v1/$table?$query", null)
        if (response.code !in 200..299) throw failure(response)
        return JSONArray(response.body).optJSONObject(0)
    }

    private fun patch(
        base: String, anonKey: String, token: String, table: String, query: String, payload: JSONObject
    ) {
        val response = request(base, anonKey, token, "PATCH", "$base/rest/v1/$table?$query", payload)
        if (response.code !in 200..299) throw failure(response)
    }

    private fun request(
        base: String, anonKey: String, token: String, method: String, url: String, payload: JSONObject?
    ): HttpResult {
        val builder = Request.Builder().url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
        if (method == "GET") {
            builder.get()
        } else {
            builder.header("Content-Type", "application/json")
                .header("Prefer", "return=representation")
            val body = (payload ?: JSONObject()).toString().toRequestBody(jsonType)
            when (method) {
                "POST" -> builder.post(body)
                "PATCH" -> builder.patch(body)
                else -> error("Unsupported HTTP method: $method")
            }
        }
        http.newCall(builder.build()).execute().use { response ->
            return HttpResult(response.code, response.body?.string().orEmpty())
        }
    }

    private fun failure(response: HttpResult): HttpFailure {
        val detail = runCatching {
            val obj = JSONObject(response.body)
            obj.optString("message").ifBlank { obj.optString("details").ifBlank { obj.optString("hint") } }
        }.getOrNull().orEmpty().ifBlank {
            response.body.take(300).ifBlank { "Request failed" }
        }
        return HttpFailure(response.code, detail)
    }

    private fun firstObject(raw: String): JSONObject? =
        runCatching { JSONArray(raw).optJSONObject(0) }.getOrNull()

    private fun requiredText(payload: JSONObject, key: String): String =
        payload.optString(key).trim().also { require(it.isNotBlank()) { "Missing required field: $key" } }

    private fun requiredUuid(payload: JSONObject, key: String): String =
        requiredText(payload, key).also { require(isUuid(it)) { "Invalid UUID in $key" } }

    private fun isUuid(value: String): Boolean =
        runCatching { UUID.fromString(value).toString().equals(value, ignoreCase = true) }.getOrDefault(false)

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
