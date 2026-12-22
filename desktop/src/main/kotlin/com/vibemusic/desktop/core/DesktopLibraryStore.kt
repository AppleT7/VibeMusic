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
        get() = (!localPath.isNullOrBlank() && File(localPath).isFile) ||
            !webpageUrl.isNullOrBlank() ||
            (!provider.isNullOrBlank() && !providerTrackId.isNullOrBlank())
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
        private val youtubeIdFromPrefixRegex = Regex("""^(?:yt|ytm):([A-Za-z0-9_-]{11})(?:@\d+)*$""")
        private val youtubeIdFromUrlRegex = Regex("""(?:[?&]v=|youtu\.be/)([A-Za-z0-9_-]{11})""")

        fun from(record: DesktopTrackRecord): DesktopSyncTrackSnapshot? {
            var provider = record.provider?.trim()?.lowercase().orEmpty()
            var providerTrackId = record.providerTrackId?.trim().orEmpty()
            if (provider.isBlank() || providerTrackId.isBlank()) {
                val derivedYt = youtubeIdFromPrefixRegex.matchEntire(record.id.trim())?.groupValues?.getOrNull(1)
                    ?: record.webpageUrl?.let { youtubeIdFromUrlRegex.find(it)?.groupValues?.getOrNull(1) }
                if (!derivedYt.isNullOrBlank()) {
                    provider = "youtube"
                    providerTrackId = derivedYt
                }
            }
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
    private fun operationKey(mutation: DesktopSyncMutation): String? {
        val entityId = when (mutation.entityType) {
            "favorite" -> mutation.track?.let(DesktopLibraryIds::providerKey)
            "playlist" -> mutation.playlistId
            "playlist_item" -> mutation.itemId
            "history_event" -> mutation.eventId
            else -> null
        }?.takeIf { it.isNotBlank() } ?: return null
        return mutation.entityType + "|" + mutation.operation + "|" + entityId
    }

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

        val queuedKeys = current.queue.mapNotNullTo(mutableSetOf(), ::operationKey)
        val additions = mutations.filter { mutation ->
            val key = operationKey(mutation) ?: return@filter false
            queuedKeys.add(key)
        }
        val next = current.copy(
            queue = current.queue + additions,
            initialSnapshotQueued = true
        )
        return data.copy(syncStates = data.syncStates + (accountId to next))
    }
}

/**
 * Three-way merge for a Desktop sync that ran while the user kept editing or playing.
 * Remote results are applied to the baseline snapshot; local changes since that snapshot
 * are then overlaid without resurrecting remotely deleted entities.
 */
object DesktopLibraryDeduplicator {
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val parensRegex = Regex("""\([^)]*\)|\[[^\]]*]""")
    private val nonAlnumRegex = Regex("""[^\p{L}\p{N}]+""")
    private val dirtyTitleSuffixRegex = Regex("""(?i)\s*\((?:hitmo\.net|official[^)]*|премьера[^)]*)\)|\s*\[(?:official[^\]]*)\]""")
    private val genericArtists = setOf(
        "", "unknown", "unknown artist", "неизвестный исполнитель", "неизвестен", "various artists"
    )
    private val artistAliases = mapOf(
        "пятёрка" to "5opka",
        "пятерка" to "5opka",
        "5орка" to "5opka",
        "5opka" to "5opka",
        "меллшер" to "mellsher",
        "мелшер" to "mellsher",
        "mellsher" to "mellsher",
        "токсис" to "toxis",
        "toxi$" to "toxis",
        "моргенштерн" to "morgenshtern",
        "morgenstern" to "morgenshtern",
        "кизару" to "kizaru",
        "kizary" to "kizaru",
        "макан" to "macan",
        "мияги" to "miyagi",
        "мийаги" to "miyagi",
        "скриптонит" to "skryptonite",
        "баста" to "basta",
        "лсп" to "lsp",
        "фараон" to "pharaoh"
    )

    fun canonicalProviderKey(provider: String?, providerTrackId: String?): String? {
        val p = provider?.trim()?.lowercase().orEmpty()
        val id = providerTrackId?.trim().orEmpty()
        if (p.isBlank() || id.isBlank()) return null
        return when {
            (p == "youtube" || p == "youtube_music") && youtubeIdRegex.matches(id) -> "yt:$id"
            p == "community" -> "community:${id.lowercase()}"
            else -> "$p:$id"
        }
    }

    private fun normalizeUnicodePunct(raw: String): String =
        raw.replace('⧸', '/')
            .replace('／', '/')
            .replace('＊', '*')
            .replace('？', '?')
            .replace("\uFFFC", "")
            .replace("\u200B", "")

    private fun cleanTitleForDisplay(raw: String): String =
        normalizeUnicodePunct(raw)
            .replace(dirtyTitleSuffixRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun normalizePart(raw: String): String {
        val normalized = normalizeUnicodePunct(raw).lowercase()
        val base = parensRegex.replace(normalized, " ")
        val compact = nonAlnumRegex.replace(base, "")
        return artistAliases[compact] ?: compact
    }

    private fun isGenericArtist(artist: String): Boolean {
        val clean = normalizeUnicodePunct(artist).trim().lowercase()
        return clean in genericArtists || normalizePart(clean).isBlank()
    }

    fun normalizedTitleKey(title: String, artist: String = ""): String {
        var working = normalizeUnicodePunct(title).trim()
        if (artist.isNotBlank() && !isGenericArtist(artist)) {
            val prefix = Regex("^" + Regex.escape(normalizeUnicodePunct(artist).trim()) + """\s*[-—–]\s*""", RegexOption.IGNORE_CASE)
            working = working.replace(prefix, "").trim()
        }
        return normalizePart(working)
    }

    fun normalizedMetaKey(title: String, artist: String): String {
        val normTitle = normalizedTitleKey(title, artist)
        if (normTitle.isBlank()) return ""
        val normArtist = normalizePart(artist)
        return "$normArtist|$normTitle"
    }

    private fun durationsCompatible(aMs: Long, bMs: Long): Boolean =
        aMs <= 0L || bMs <= 0L || kotlin.math.abs(aMs - bMs) <= 12_000L

    fun sameTrack(a: DesktopTrackRecord, b: DesktopTrackRecord): Boolean {
        if (a.id.isNotBlank() && a.id == b.id) return true
        val provA = canonicalProviderKey(a.provider, a.providerTrackId)
        val provB = canonicalProviderKey(b.provider, b.providerTrackId)
        if (provA != null && provB != null && provA == provB) return true
        val aGeneric = isGenericArtist(a.artist)
        val bGeneric = isGenericArtist(b.artist)
        if (!aGeneric && !bGeneric) {
            val metaA = normalizedMetaKey(a.title, a.artist)
            val metaB = normalizedMetaKey(b.title, b.artist)
            if (metaA.isNotBlank() && metaA == metaB) return true
        } else {
            val titleA = normalizedTitleKey(a.title, a.artist)
            val titleB = normalizedTitleKey(b.title, b.artist)
            if (titleA.isNotBlank() && titleA == titleB && durationsCompatible(a.durationMs, b.durationMs)) {
                return true
            }
        }
        return false
    }

    private fun titleDirtinessScore(title: String): Int {
        var score = 0
        if (dirtyTitleSuffixRegex.containsMatchIn(title)) score += 3
        if (title.contains('⧸') || title.contains('／') || title.contains('＊')) score += 2
        if (title.isBlank()) score += 10
        return score
    }

    private fun mergeTwo(primary: DesktopTrackRecord, secondary: DesktopTrackRecord): DesktopTrackRecord {
        val primaryLocalOk = !primary.localPath.isNullOrBlank() && File(primary.localPath).isFile
        val secondaryLocalOk = !secondary.localPath.isNullOrBlank() && File(secondary.localPath).isFile
        val chosenLocalPath = when {
            primaryLocalOk -> primary.localPath
            secondaryLocalOk -> secondary.localPath
            else -> primary.localPath ?: secondary.localPath
        }
        val chosenProvider = primary.provider?.takeIf { it.isNotBlank() } ?: secondary.provider
        val chosenProviderId = if (!primary.provider.isNullOrBlank() && !primary.providerTrackId.isNullOrBlank()) {
            primary.providerTrackId
        } else {
            secondary.providerTrackId ?: primary.providerTrackId
        }
        val chosenArt = primary.artworkSource?.takeIf { it.isNotBlank() } ?: secondary.artworkSource
        val chosenWeb = primary.webpageUrl?.takeIf { it.isNotBlank() } ?: secondary.webpageUrl
        val chosenSource = when {
            primary.source.isNotBlank() && primary.source != "Облачная библиотека" -> primary.source
            secondary.source.isNotBlank() && secondary.source != "Облачная библиотека" -> secondary.source
            else -> primary.source.ifBlank { secondary.source }
        }
        val chosenTitle = when {
            titleDirtinessScore(primary.title) <= titleDirtinessScore(secondary.title) ->
                primary.title.ifBlank { secondary.title }
            else -> secondary.title.ifBlank { primary.title }
        }.let(::cleanTitleForDisplay).ifBlank { primary.title.ifBlank { secondary.title } }
        val chosenArtist = if (!isGenericArtist(primary.artist)) primary.artist
            else secondary.artist.takeIf { !isGenericArtist(it) } ?: primary.artist.ifBlank { secondary.artist }
        return primary.copy(
            title = chosenTitle,
            artist = chosenArtist,
            album = primary.album.ifBlank { secondary.album },
            durationMs = if (primary.durationMs > 0L) primary.durationMs else secondary.durationMs,
            artworkSource = chosenArt,
            localPath = chosenLocalPath,
            webpageUrl = chosenWeb,
            source = chosenSource,
            provider = chosenProvider,
            providerTrackId = chosenProviderId,
            membershipId = primary.membershipId ?: secondary.membershipId,
            eventId = primary.eventId ?: secondary.eventId,
            playedAt = maxOf(primary.playedAt, secondary.playedAt),
            position = if (primary.position > 0L) primary.position else secondary.position
        )
    }

    private fun enrichWithLocal(
        record: DesktopTrackRecord,
        localByMeta: Map<String, LocalTrack>,
        localByTitle: Map<String, List<LocalTrack>>
    ): DesktopTrackRecord {
        if (!record.localPath.isNullOrBlank() && File(record.localPath).isFile) return record
        val metaMatch = if (!isGenericArtist(record.artist)) {
            localByMeta[normalizedMetaKey(record.title, record.artist)]
        } else null
        val match = metaMatch ?: localByTitle[normalizedTitleKey(record.title, record.artist)]
            ?.firstOrNull { durationsCompatible(record.durationMs, it.durationMs) }
            ?: return record
        return record.copy(
            localPath = match.path,
            artworkSource = record.artworkSource?.takeIf { it.isNotBlank() } ?: match.artworkPath,
            album = record.album.ifBlank { match.album },
            durationMs = if (record.durationMs > 0L) record.durationMs else match.durationMs
        )
    }

    fun deduplicateRecords(
        records: List<DesktopTrackRecord>,
        localTracks: List<LocalTrack> = emptyList()
    ): List<DesktopTrackRecord> {
        val localByMeta = localTracks
            .filterNot { isGenericArtist(it.artist) }
            .associateBy { normalizedMetaKey(it.title, it.artist) }
        val localByTitle = localTracks
            .filter { normalizedTitleKey(it.title, it.artist).isNotBlank() }
            .groupBy { normalizedTitleKey(it.title, it.artist) }
        val result = mutableListOf<DesktopTrackRecord>()
        for (raw in records) {
            val enriched = enrichWithLocal(raw, localByMeta, localByTitle)
            val idx = result.indexOfFirst { sameTrack(it, enriched) }
            if (idx >= 0) {
                result[idx] = mergeTwo(result[idx], enriched)
            } else {
                result.add(enriched)
            }
        }
        return result
    }

    fun deduplicate(
        data: DesktopLibraryData,
        localTracks: List<LocalTrack> = emptyList()
    ): DesktopLibraryData {
        val dedupFavorites = deduplicateRecords(data.favorites, localTracks)
        val dedupPlaylists = data.playlists.map { pl ->
            val tracks = deduplicateRecords(pl.tracks, localTracks)
                .sortedWith(compareBy<DesktopTrackRecord> { it.position }.thenBy { it.membershipId.orEmpty() })
            pl.copy(tracks = tracks)
        }
        return data.copy(favorites = dedupFavorites, playlists = dedupPlaylists)
    }
}

object DesktopLibrarySyncMerge {
    private fun trackKey(track: DesktopTrackRecord): String {
        val snapshot = DesktopSyncTrackSnapshot.from(track)
        val canonical = snapshot?.let { DesktopLibraryDeduplicator.canonicalProviderKey(it.provider, it.providerTrackId) }
        return if (canonical != null) {
            "provider|" + canonical
        } else {
            "local|" + track.id
        }
    }

    private fun eventKey(track: DesktopTrackRecord): String =
        DesktopLibraryIds.canonicalUuid(track.eventId)?.let { "event|" + it } ?: "local|" + track.id

    private fun mergeRecord(remote: DesktopTrackRecord, local: DesktopTrackRecord): DesktopTrackRecord =
        remote.copy(
            localPath = local.localPath,
            webpageUrl = local.webpageUrl,
            artworkSource = local.artworkSource ?: remote.artworkSource,
            source = local.source.ifBlank { remote.source }
        )

    private fun mergeTrackRows(
        baseline: List<DesktopTrackRecord>,
        local: List<DesktopTrackRecord>,
        remote: List<DesktopTrackRecord>,
        key: (DesktopTrackRecord) -> String
    ): List<DesktopTrackRecord> {
        val baselineByKey = baseline.associateBy(key)
        val localByKey = local.associateBy(key)
        val removed = baselineByKey.keys - localByKey.keys
        val merged = remote.filterNot { key(it) in removed }.toMutableList()

        local.forEach { localRow ->
            val rowKey = key(localRow)
            val baselineRow = baselineByKey[rowKey]
            val remoteIndex = merged.indexOfFirst { key(it) == rowKey }
            when {
                baselineRow == null && remoteIndex < 0 -> merged.add(localRow)
                baselineRow != null && remoteIndex >= 0 ->
                    merged[remoteIndex] = mergeRecord(merged[remoteIndex], localRow)
                // A remotely deleted baseline row stays deleted. Do not resurrect it merely
                // because a stale local copy still exists at the end of the network request.
            }
        }
        return merged
    }

    private fun membershipKey(track: DesktopTrackRecord): String =
        DesktopLibraryIds.canonicalUuid(track.membershipId)?.let { "membership|" + it }
            ?: "track|" + trackKey(track)

    private fun mergePlaylists(
        baseline: List<DesktopPlaylist>,
        local: List<DesktopPlaylist>,
        remote: List<DesktopPlaylist>
    ): List<DesktopPlaylist> {
        val baselineById = baseline.associateBy { it.id }
        val localById = local.associateBy { it.id }
        val removed = baselineById.keys - localById.keys
        val merged = remote.filterNot { it.id in removed }.toMutableList()

        local.forEach { localPlaylist ->
            val baselinePlaylist = baselineById[localPlaylist.id]
            val remoteIndex = merged.indexOfFirst { it.id == localPlaylist.id }
            if (baselinePlaylist == null) {
                if (remoteIndex < 0) merged.add(localPlaylist)
                return@forEach
            }
            if (remoteIndex < 0) return@forEach

            val remotePlaylist = merged[remoteIndex]
            val baselineItems = baselinePlaylist.tracks.associateBy(::membershipKey)
            val localItems = localPlaylist.tracks.associateBy(::membershipKey)
            val removedItems = baselineItems.keys - localItems.keys
            val tracks = remotePlaylist.tracks.filterNot { membershipKey(it) in removedItems }.toMutableList()

            localPlaylist.tracks.forEach { localTrack ->
                val itemKey = membershipKey(localTrack)
                val baselineTrack = baselineItems[itemKey]
                val remoteItemIndex = tracks.indexOfFirst { membershipKey(it) == itemKey }
                when {
                    baselineTrack == null && remoteItemIndex < 0 -> tracks.add(localTrack)
                    baselineTrack != null && remoteItemIndex >= 0 ->
                        tracks[remoteItemIndex] = mergeRecord(tracks[remoteItemIndex], localTrack)
                }
            }
            tracks.sortWith(compareBy<DesktopTrackRecord> { it.position }.thenBy { it.membershipId.orEmpty() })
            merged[remoteIndex] = remotePlaylist.copy(
                name = if (localPlaylist.name != baselinePlaylist.name) localPlaylist.name else remotePlaylist.name,
                tracks = tracks,
                updatedAt = maxOf(remotePlaylist.updatedAt, localPlaylist.updatedAt)
            )
        }
        return merged
    }

    fun merge(
        baseline: DesktopLibraryData,
        latestLocal: DesktopLibraryData,
        syncedRemote: DesktopLibraryData
    ): DesktopLibraryData {
        val favorites = mergeTrackRows(
            baseline.favorites, latestLocal.favorites, syncedRemote.favorites, ::trackKey
        )
        val playlists = mergePlaylists(
            baseline.playlists, latestLocal.playlists, syncedRemote.playlists
        )
        val history = mergeTrackRows(
            baseline.history, latestLocal.history, syncedRemote.history, ::eventKey
        ).sortedByDescending { it.playedAt }.take(200)
        return syncedRemote.copy(
            favorites = favorites,
            playlists = playlists,
            history = history,
            syncStates = latestLocal.syncStates
        )
    }
}

class DesktopLibraryStore(
    private val file: File = DesktopAppPaths.libraryFile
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
        val normalized = DesktopLibraryDeduplicator.deduplicate(normalizeLegacyIds(decoded))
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
