package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * User-owned media collection stored independently from settings and login state.
 * Local file paths are retained only on this device and are never uploaded.
 */
@Serializable
data class DesktopTrackRecord(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkSource: String? = null,
    val localPath: String? = null,
    val webpageUrl: String? = null,
    val source: String = "",
    val provider: String? = null,
    val providerTrackId: String? = null,
    val membershipId: String? = null,
    val eventId: String? = null,
    val playedAt: Long = 0L,
    val position: Long = 0L
) {
    val canReplay: Boolean
        get() = (!localPath.isNullOrBlank() && File(localPath).isFile) || !webpageUrl.isNullOrBlank()
}

@Serializable
data class DesktopPlaylist(
    val id: String,
    val name: String,
    val tracks: List<DesktopTrackRecord> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Whitelisted metadata that is safe to send to Supabase.
 *
 * Deliberately excludes localPath, webpageUrl, artwork file paths, stream URLs,
 * credentials and any local filesystem identifier.
 */
@Serializable
data class DesktopSyncTrackSnapshot(
    val provider: String,
    val providerTrackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val durationMs: Long = 0L
) {
    val localId: String
        get() = "$provider:$providerTrackId"

    companion object {
        fun from(record: DesktopTrackRecord): DesktopSyncTrackSnapshot? {
            val provider = record.provider?.trim()?.lowercase().orEmpty()
            val providerTrackId = record.providerTrackId?.trim().orEmpty()
            val valid = when (provider) {
                "itunes" -> Regex("^[1-9][0-9]*$").matches(providerTrackId)
                "apple_music" -> Regex("^[A-Za-z0-9._-]{1,512}$").matches(providerTrackId)
                "youtube", "youtube_music" -> Regex("^[A-Za-z0-9_-]{11}$").matches(providerTrackId)
                "community" -> DesktopLibraryIds.isUuid(providerTrackId)
                else -> false
            }
            if (!valid) return null
            val artwork = record.artworkSource.orEmpty().takeIf(::isSafeHttpsUrl).orEmpty()
            return DesktopSyncTrackSnapshot(
                provider = provider,
                providerTrackId = if (provider == "community") providerTrackId.lowercase() else providerTrackId,
                title = record.title.trim().take(300).ifBlank { "Без названия" },
                artist = record.artist.trim().take(300).ifBlank { "Неизвестный исполнитель" },
                album = record.album.trim().take(300),
                artworkUrl = artwork,
                durationMs = record.durationMs.coerceIn(0L, 86_400_000L)
            )
        }

        private fun isSafeHttpsUrl(raw: String): Boolean {
            val uri = runCatching { URI(raw) }.getOrNull() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() && uri.userInfo == null
        }
    }
}

@Serializable
data class DesktopSyncMutation(
    val operationId: String = UUID.randomUUID().toString(),
    val entityType: String,
    val operation: String,
    val track: DesktopSyncTrackSnapshot? = null,
    val playlistId: String? = null,
    val playlistName: String? = null,
    val previousName: String? = null,
    val itemId: String? = null,
    val position: Long? = null,
    val eventId: String? = null,
    val playedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val attemptCount: Int = 0,
    val lastError: String? = null
)

@Serializable
data class DesktopSyncChange(
    val serverRevision: Long,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String
)

/** Account state lives beside the local library, but is isolated by authenticated user ID. */
@Serializable
data class DesktopLibrarySyncState(
    val userId: String,
    val lastServerRevision: Long = 0L,
    val queue: List<DesktopSyncMutation> = emptyList(),
    val inbox: List<DesktopSyncChange> = emptyList(),
    val mappings: Map<String, String> = emptyMap(),
    val tracks: Map<String, DesktopSyncTrackSnapshot> = emptyMap(),
    val lastSyncAt: Long = 0L,
    val skippedLocalOnly: Long = 0L,
    val initialSnapshotQueued: Boolean = false
)

@Serializable
data class DesktopLibraryData(
    val favorites: List<DesktopTrackRecord> = emptyList(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val history: List<DesktopTrackRecord> = emptyList(),
    val syncStates: Map<String, DesktopLibrarySyncState> = emptyMap()
)

object DesktopLibraryIds {
    private val uuidPattern =
        Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$", RegexOption.IGNORE_CASE)

    fun newUuid(): String = UUID.randomUUID().toString()

    fun canonicalUuid(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (!uuidPattern.matches(raw)) return null
        return runCatching { UUID.fromString(raw).toString() }.getOrNull()
    }

    fun isUuid(value: String?): Boolean = canonicalUuid(value) != null

    fun providerKey(snapshot: DesktopSyncTrackSnapshot): String =
        snapshot.provider + "|" + snapshot.providerTrackId
}

/**
 * Builds an account-scoped durable outbox. Callers persist the returned library data
 * in the same atomic JSON save as their local collection mutation.
 */
object DesktopLibrarySyncQueue {
    fun enqueue(
        data: DesktopLibraryData,
        userId: String?,
        mutations: List<DesktopSyncMutation>
    ): DesktopLibraryData {
        val accountId = DesktopLibraryIds.canonicalUuid(userId) ?: return data
        val current = data.syncStates[accountId]?.takeIf { it.userId == accountId }
            ?: DesktopLibrarySyncState(userId = accountId)
        if (mutations.isEmpty()) return data
        val ids = current.queue.mapTo(mutableSetOf()) { it.operationId }
        val additions = mutations.filter {
            it.operationId !in ids &&
                DesktopLibraryIds.canonicalUuid(it.operationId) != null &&
                it.entityType in setOf("favorite", "playlist", "playlist_item", "history_event") &&
                it.operation in setOf("upsert", "delete")
        }
        if (additions.isEmpty()) return data
        val next = current.copy(queue = current.queue + additions)
        return data.copy(syncStates = data.syncStates + (accountId to next))
    }
}

/**
 * Enqueues the collection that already existed on this device when the account first
 * syncs. The flag and all initial operations are committed together, so retries never
 * create a second bootstrap batch. Only provider-backed rows are included.
 */
object DesktopLibrarySyncBootstrap {
    fun queueInitialSnapshot(data: DesktopLibraryData, userId: String): DesktopLibraryData {
        val accountId = DesktopLibraryIds.canonicalUuid(userId) ?: return data
        val current = data.syncStates[accountId]?.takeIf { it.userId == accountId }
            ?: DesktopLibrarySyncState(userId = accountId)
        if (current.initialSnapshotQueued) return data

        val mutations = mutableListOf<DesktopSyncMutation>()
        data.favorites.forEach { track ->
            DesktopSyncTrackSnapshot.from(track)?.let { snapshot ->
                mutations += DesktopSyncMutation(
                    entityType = "favorite",
                    operation = "upsert",
                    track = snapshot
                )
            }
        }
        data.playlists.forEach playlistLoop@ { playlist ->
            val playlistId = DesktopLibraryIds.canonicalUuid(playlist.id) ?: return@playlistLoop
            mutations += DesktopSyncMutation(
                entityType = "playlist",
                operation = "upsert",
                playlistId = playlistId,
                playlistName = playlist.name
            )
            playlist.tracks.forEach trackLoop@ { track ->
                val snapshot = DesktopSyncTrackSnapshot.from(track) ?: return@trackLoop
                val itemId = DesktopLibraryIds.canonicalUuid(track.membershipId) ?: return@trackLoop
                mutations += DesktopSyncMutation(
                    entityType = "playlist_item",
                    operation = "upsert",
                    track = snapshot,
                    playlistId = playlistId,
                    playlistName = playlist.name,
                    itemId = itemId,
                    position = track.position
                )
            }
        }
        data.history.forEach historyLoop@ { event ->
            val snapshot = DesktopSyncTrackSnapshot.from(event) ?: return@historyLoop
            val eventId = DesktopLibraryIds.canonicalUuid(event.eventId) ?: return@historyLoop
            mutations += DesktopSyncMutation(
                entityType = "history_event",
                operation = "upsert",
                track = snapshot,
                eventId = eventId,
                playedAt = event.playedAt
            )
        }

        val next = current.copy(
            queue = current.queue + mutations,
            initialSnapshotQueued = true
        )
        return data.copy(syncStates = data.syncStates + (accountId to next))
    }
}

class DesktopLibraryStore(
    private val file: File = File(System.getProperty("user.home"), ".vibemusic/library.json")
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun load(): DesktopLibraryData {
        if (!file.isFile) return DesktopLibraryData()
        val decoded = runCatching {
            json.decodeFromString<DesktopLibraryData>(file.readText(Charsets.UTF_8))
        }.getOrElse { return DesktopLibraryData() }
        val normalized = normalizeLegacyIds(decoded)
        if (normalized != decoded) {
            runCatching { save(normalized) }
        }
        return normalized
    }

    private fun normalizeLegacyIds(data: DesktopLibraryData): DesktopLibraryData {
        val playlists = data.playlists.map { playlist ->
            val oldId = playlist.id.removePrefix("playlist:")
            val stablePlaylistId = DesktopLibraryIds.canonicalUuid(oldId) ?: DesktopLibraryIds.newUuid()
            val stableTracks = playlist.tracks.mapIndexed { index, track ->
                track.copy(
                    membershipId = DesktopLibraryIds.canonicalUuid(track.membershipId)
                        ?: DesktopLibraryIds.newUuid(),
                    position = track.position.takeIf { it > 0L } ?: index * 1024L
                )
            }
            playlist.copy(id = stablePlaylistId, tracks = stableTracks)
        }
        val history = data.history.map { record ->
            val oldTimestamp = record.id.substringAfterLast('@', "").toLongOrNull() ?: 0L
            record.copy(
                eventId = DesktopLibraryIds.canonicalUuid(record.eventId) ?: DesktopLibraryIds.newUuid(),
                playedAt = record.playedAt.takeIf { it > 0L } ?: oldTimestamp
            )
        }
        val states = data.syncStates.mapNotNull { (key, value) ->
            val userId = DesktopLibraryIds.canonicalUuid(key)
            if (userId == null || value.userId != key) null
            else userId to value.copy(userId = userId)
        }.toMap()
        return data.copy(playlists = playlists, history = history, syncStates = states)
    }

    @Synchronized
    fun save(data: DesktopLibraryData): DesktopLibraryData {
        val temp = File(file.parentFile ?: File("."), file.name + ".tmp")
        file.parentFile?.mkdirs()
        temp.writeText(json.encodeToString(DesktopLibraryData.serializer(), data), Charsets.UTF_8)
        runCatching {
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.getOrElse {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        return data
    }
}
