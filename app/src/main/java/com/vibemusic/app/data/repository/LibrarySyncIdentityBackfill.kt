package com.vibemusic.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.LibrarySyncOutboxEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.remote.LibrarySyncSnapshotFactory
import com.vibemusic.app.data.remote.LibraryTrackIdentityResolver
import com.vibemusic.app.data.remote.LibraryTrackSyncSnapshot
import com.vibemusic.app.data.remote.YouTubeMusicSearchClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Ensures legacy downloaded tracks, SoundCloud tracks, and local playlist/favorite tracks
 * obtain canonical catalog provider identities (iTunes / YouTube) before syncing to Supabase,
 * and reconciles any missing favorites/playlists/playlist_items into the account outbox
 * without resurrecting tombstones or uploading any local paths/audio.
 */
class LibrarySyncIdentityBackfill(
    private val appContext: Context,
    private val db: AppDatabase
) {
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }
    private val ytSearch by lazy {
        YouTubeMusicSearchClient()
    }

    private data class CachedIdentity(
        val provider: String,
        val providerTrackId: String,
        val artworkUrl: String?
    )

    suspend fun prepareAndReconcile(userId: String): Int = withContext(Dispatchers.IO) {
        val accountId = userId.trim().takeIf { it.isNotBlank() } ?: return@withContext 0
        val trackDao = db.trackDao()
        val playlistDao = db.playlistDao()
        val syncDao = db.librarySyncDao()

        val allTracksInitial = trackDao.getAllTracksOnce()
        val playlists = playlistDao.getAllPlaylistsOnce()
        val memberships = playlistDao.getAllCrossRefsOnce()
        val playlistTrackIds = memberships.mapTo(mutableSetOf()) { it.trackId }
        val referencedIds = allTracksInitial.asSequence()
            .filter { it.isFavorite || it.id in playlistTrackIds }
            .mapTo(mutableSetOf()) { it.id }

        if (referencedIds.isEmpty() && playlists.isEmpty()) return@withContext 0

        // Pass 1: instant offline Room backfill for legacy downloads with blank remoteProvider
        val updatedTracks = mutableMapOf<Long, TrackEntity>()
        for (track in allTracksInitial) {
            if (track.id !in referencedIds) continue
            if (track.source == TrackSource.DOWNLOADED && track.remoteProvider.isBlank()) {
                val rid = track.remoteId?.trim().orEmpty()
                val inferred = when {
                    YOUTUBE_ID_REGEX.matches(rid) -> "youtube"
                    ITUNES_PREFIX_REGEX.matches(rid) -> "itunes"
                    else -> ""
                }
                if (inferred.isNotBlank()) {
                    val fixed = track.copy(remoteProvider = inferred)
                    trackDao.update(fixed)
                    updatedTracks[track.id] = fixed
                }
            }
        }

        val allTracks = allTracksInitial.map { updatedTracks[it.id] ?: it }
        val tracksById = allTracks.associateBy { it.id }

        // Pass 2: parallel catalog lookup (iTunes first, YouTube fallback) for remaining unmapped tracks
        val resolvedCatalog = mutableMapOf<Long, CachedIdentity>()
        val needLookup = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        for (trackId in referencedIds) {
            val track = tracksById[trackId] ?: continue
            if (LibraryTrackIdentityResolver.fromDownloadedTrack(track) != null) continue
            if (track.title.isBlank()) continue
            val cached = readCachedIdentity(track.id, now)
            if (cached != null) {
                if (cached.provider.isNotBlank()) resolvedCatalog[track.id] = cached
            } else {
                needLookup += track
            }
        }

        if (needLookup.isNotEmpty()) {
            val semaphore = Semaphore(6)
            val lookups = coroutineScope {
                needLookup.map { track ->
                    async {
                        semaphore.withPermit {
                            try {
                                val found = lookupCatalogIdentity(track)
                                writeCachedIdentity(track.id, found, now)
                                if (found != null) track.id to found else null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    }
                }.awaitAll()
            }
            lookups.filterNotNull().forEach { (id, identity) ->
                resolvedCatalog[id] = identity
            }
        }

        // Pass 3: reconcile missing favorites, playlists and playlist_items into outbox
        val reconciledKey = "reconciled_$accountId"
        val alreadyReconciled = prefs.getStringSet(reconciledKey, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()
        val newlyQueuedKeys = mutableSetOf<String>()
        var newlyQueuedCount = 0

        fun buildSnapshot(track: TrackEntity): LibraryTrackSyncSnapshot? {
            LibrarySyncSnapshotFactory.track(track)?.let { return it }
            val catalog = resolvedCatalog[track.id] ?: return null
            val title = track.title.trim().take(250)
            val artist = track.artist.trim().take(250)
            if (title.isBlank() || artist.isBlank()) return null
            val art = safeHttpsUrl(track.artworkUri) ?: safeHttpsUrl(catalog.artworkUrl)
            return LibraryTrackSyncSnapshot(
                provider = catalog.provider,
                providerTrackId = catalog.providerTrackId,
                title = title,
                artist = artist,
                album = track.album.trim().take(250),
                artworkUrl = art,
                durationMs = track.durationMs.coerceIn(0L, 86_400_000L)
            )
        }

        suspend fun enqueueDedup(op: LibrarySyncOutboxEntity) {
            if (!syncDao.hasUnacknowledgedOperation(op.userId, op.entityType, op.entityId, op.operation)) {
                syncDao.enqueue(op)
            }
        }

        db.withTransaction {
            val ts = System.currentTimeMillis()
            // Reconcile favorites
            for (track in allTracks) {
                if (!track.isFavorite) continue
                val snapshot = buildSnapshot(track) ?: continue
                val favKey = "fav:${snapshot.provider}:${snapshot.providerTrackId}"
                if (favKey in alreadyReconciled) continue
                val mapping = syncDao.getMapping(accountId, snapshot.provider, snapshot.providerTrackId)
                if (mapping == null) {
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "track",
                            entityId = snapshot.entityKey,
                            operation = "upsert",
                            payloadJson = trackPayload(snapshot).toString(),
                            createdAt = ts
                        )
                    )
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "favorite",
                            entityId = snapshot.entityKey,
                            operation = "upsert",
                            payloadJson = JSONObject()
                                .put("provider", snapshot.provider)
                                .put("provider_track_id", snapshot.providerTrackId)
                                .toString(),
                            createdAt = ts + 1L
                        )
                    )
                    newlyQueuedCount++
                }
                newlyQueuedKeys += favKey
            }

            // Reconcile playlists & playlist items
            for (playlist in playlists) {
                val plSnapshot = LibrarySyncSnapshotFactory.playlist(playlist) ?: continue
                val plKey = "pl:${plSnapshot.id}"
                val items = memberships.filter { it.playlistId == playlist.id }
                if (plKey !in alreadyReconciled) {
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "playlist",
                            entityId = plSnapshot.id,
                            operation = "upsert",
                            payloadJson = JSONObject()
                                .put("id", plSnapshot.id)
                                .put("name", plSnapshot.name)
                                .toString(),
                            createdAt = ts
                        )
                    )
                    newlyQueuedKeys += plKey
                }
                for (ref in items) {
                    val itemUuid = validUuid(ref.syncId) ?: continue
                    val itemKey = "item:$itemUuid"
                    if (itemKey in alreadyReconciled) continue
                    val track = tracksById[ref.trackId] ?: continue
                    val snapshot = buildSnapshot(track) ?: continue
                    val mapping = syncDao.getMapping(accountId, snapshot.provider, snapshot.providerTrackId)
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "track",
                            entityId = snapshot.entityKey,
                            operation = "upsert",
                            payloadJson = trackPayload(snapshot).toString(),
                            createdAt = ts,
                            baseServerRevision = mapping?.serverRevision
                        )
                    )
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "playlist",
                            entityId = plSnapshot.id,
                            operation = "upsert",
                            payloadJson = JSONObject()
                                .put("id", plSnapshot.id)
                                .put("name", plSnapshot.name)
                                .toString(),
                            createdAt = ts + 1L
                        )
                    )
                    enqueueDedup(
                        LibrarySyncOutboxEntity(
                            userId = accountId,
                            entityType = "playlist_item",
                            entityId = itemUuid,
                            operation = "upsert",
                            payloadJson = JSONObject()
                                .put("id", itemUuid)
                                .put("playlist_id", plSnapshot.id)
                                .put("provider", snapshot.provider)
                                .put("provider_track_id", snapshot.providerTrackId)
                                .put("position", ref.position.coerceAtLeast(0))
                                .toString(),
                            createdAt = ts + 2L,
                            baseServerRevision = mapping?.serverRevision
                        )
                    )
                    newlyQueuedKeys += itemKey
                    newlyQueuedCount++
                }
            }
        }

        if (newlyQueuedKeys.isNotEmpty()) {
            alreadyReconciled.addAll(newlyQueuedKeys)
            prefs.edit().putStringSet(reconciledKey, alreadyReconciled).apply()
        }
        newlyQueuedCount
    }

    private suspend fun lookupCatalogIdentity(track: TrackEntity): CachedIdentity? {
        val (cleanedTitleRaw, cleanedArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(track.title, track.artist)
        val cleanTitle = cleanedTitleRaw.ifBlank { track.title }.trim()
        val cleanArtist = cleanedArtistRaw.ifBlank { track.artist }.trim()
        if (cleanTitle.isBlank()) return null

        val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTitle, cleanArtist)
        val artistUnknown = cleanArtist.isBlank() || TrackMetadataCleaner.isUnknownOrSpamArtist(cleanArtist)

        // 1. iTunes Search API (RU first, then default)
        val itunesFound = searchItunes(cleanArtist, cleanTitle, targetCore, artistUnknown, "RU")
            ?: searchItunes(cleanArtist, cleanTitle, targetCore, artistUnknown, null)
        if (itunesFound != null) return itunesFound

        // 2. Fallback: YouTube search
        val query = if (artistUnknown) cleanTitle else "$cleanArtist - $cleanTitle"
        val ytResults = runCatching { ytSearch.searchSongs(query).getOrDefault(emptyList()) }.getOrDefault(emptyList())
        val ytMatch = ytResults.firstOrNull { cand ->
            YOUTUBE_ID_REGEX.matches(cand.videoId) &&
                TrackMetadataCleaner.coreTitleKey(cand.title, cand.artist) == targetCore &&
                (artistUnknown || TrackMetadataCleaner.artistsMatch(cand.artist, cleanArtist))
        }
        if (ytMatch != null) {
            return CachedIdentity("youtube", ytMatch.videoId, safeHttpsUrl(ytMatch.thumbnailUrl))
        }
        return null
    }

    private fun searchItunes(
        artist: String,
        title: String,
        targetCore: String,
        artistUnknown: Boolean,
        country: String?
    ): CachedIdentity? {
        val term = if (artistUnknown) title else "$artist $title"
        val encoded = URLEncoder.encode(term, "UTF-8")
        val countryParam = country?.let { "&country=$it" }.orEmpty()
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=6$countryParam"
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optLong("trackId", 0L)
                    if (id <= 0L) continue
                    val rTitle = obj.optString("trackName").trim()
                    val rArtist = obj.optString("artistName").trim()
                    if (rTitle.isBlank()) continue
                    if (TrackMetadataCleaner.coreTitleKey(rTitle, rArtist) != targetCore) continue
                    if (!artistUnknown && !TrackMetadataCleaner.artistsMatch(rArtist, artist)) continue
                    val art = obj.optString("artworkUrl100").replace("100x100bb", "544x544bb")
                    return@use CachedIdentity("itunes", id.toString(), safeHttpsUrl(art))
                }
                null
            }
        }.getOrNull()
    }

    private fun readCachedIdentity(trackId: Long, nowMs: Long): CachedIdentity? {
        val raw = prefs.getString("cat_$trackId", null) ?: return null
        if (raw.startsWith("MISS|")) {
            val ts = raw.removePrefix("MISS|").toLongOrNull() ?: 0L
            return if (nowMs - ts < MISS_TTL_MS) CachedIdentity("", "", null) else null
        }
        val parts = raw.split("|", limit = 3)
        if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return CachedIdentity(parts[0], parts[1], parts.getOrNull(2)?.takeIf { it.isNotBlank() })
    }

    private fun writeCachedIdentity(trackId: Long, identity: CachedIdentity?, nowMs: Long) {
        val value = if (identity != null) {
            "${identity.provider}|${identity.providerTrackId}|${identity.artworkUrl.orEmpty()}"
        } else {
            "MISS|$nowMs"
        }
        prefs.edit().putString("cat_$trackId", value).apply()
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

    private fun validUuid(raw: String): String? {
        val clean = raw.trim()
        val parsed = runCatching { UUID.fromString(clean) }.getOrNull() ?: return null
        return parsed.toString().takeIf { it.equals(clean, ignoreCase = true) }
    }

    private fun safeHttpsUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.userInfo != null) return null
        return value
    }

    companion object {
        private const val PREFS_NAME = "vibemusic_sync_catalog_cache"
        private const val MISS_TTL_MS = 24L * 60L * 60L * 1000L
        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val ITUNES_PREFIX_REGEX = Regex("^itunes_([1-9][0-9]*)$")
    }
}
