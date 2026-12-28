package com.vibemusic.app.data.repository

import android.content.Context
import android.util.Log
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Pure JVM matcher used by [LibrarySyncIdentityBackfill] and offline unit tests.
 */
internal object CatalogIdentityMatcher {
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val numericIdRegex = Regex("^[1-9][0-9]*$")
    private val wordSplitRegex = Regex("[^a-z0-9а-яё]+")
    private val allowedProviders = setOf("youtube_music", "youtube", "itunes")

    data class MatchCandidate(
        val provider: String,
        val providerTrackId: String,
        val title: String,
        val artist: String,
        val durationMs: Long = 0L,
        val artworkUrl: String? = null
    )

    fun pickBestMatch(
        trackTitle: String,
        trackArtist: String,
        trackDurationMs: Long,
        candidates: List<MatchCandidate>
    ): MatchCandidate? {
        if (candidates.isEmpty() || trackTitle.isBlank()) return null

        val (cleanedTitleRaw, cleanedArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(trackTitle, trackArtist)
        val cleanTitle = cleanedTitleRaw.ifBlank { trackTitle }.trim()
        val cleanArtist = cleanedArtistRaw.ifBlank { trackArtist }.trim()
        val artistUnknown = cleanArtist.isBlank() || TrackMetadataCleaner.isUnknownOrSpamArtist(cleanArtist)

        val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTitle, if (artistUnknown) "" else cleanArtist)
        val targetHasVariation = TrackMetadataCleaner.hasVariationTag(trackTitle)
        val targetWords = tokenizeWords(cleanTitle)
        if (targetCore.isBlank() && targetWords.isEmpty()) return null

        var bestCandidate: MatchCandidate? = null
        var bestScore = Int.MIN_VALUE
        var bestThreshold = 25

        for (cand in candidates) {
            if (cand.provider !in allowedProviders) continue
            val validId = when (cand.provider) {
                "itunes" -> numericIdRegex.matches(cand.providerTrackId)
                else -> youtubeIdRegex.matches(cand.providerTrackId)
            }
            if (!validId) continue
            if (cand.title.isBlank()) continue

            val (cTitleRaw, cArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(cand.title, cand.artist)
            val cTitle = cTitleRaw.ifBlank { cand.title }.trim()
            val cArtist = cArtistRaw.ifBlank { cand.artist }.trim()
            val candCore = TrackMetadataCleaner.coreTitleKey(cTitle, cArtist)
            val candRawCore = TrackMetadataCleaner.coreTitleKey(cand.title, "")
            val candEnCore = TrackMetadataCleaner.transliterateRuToEn(cTitle).replace(wordSplitRegex, "")
            val targetEnCore = TrackMetadataCleaner.transliterateRuToEn(cleanTitle).replace(wordSplitRegex, "")
            val candArtistUnknown = cArtist.isBlank() || TrackMetadataCleaner.isUnknownOrSpamArtist(cArtist)
            val candHasVariation = TrackMetadataCleaner.hasVariationTag(cand.title)

            // 1. Hard Artist Guard: when both artists are known, never match a different artist.
            val matchedArtist = if (!artistUnknown) {
                TrackMetadataCleaner.artistsMatch(cArtist, cleanArtist) ||
                    TrackMetadataCleaner.artistsMatch(cand.artist, cleanArtist)
            } else false
            if (!artistUnknown && !candArtistUnknown && !matchedArtist) {
                continue
            }

            // 2. Hard Duration Guard: reject wildly different lengths when both are known.
            val hasDurationDiff = trackDurationMs > 20_000L && cand.durationMs > 20_000L
            var durationClose20s = false
            var durationScore = 0
            if (hasDurationDiff) {
                val diffMs = abs(cand.durationMs - trackDurationMs)
                if (diffMs > 45_000L) continue
                when {
                    diffMs <= 8_000L -> {
                        durationScore = 30
                        durationClose20s = true
                    }
                    diffMs <= 20_000L -> {
                        durationScore = 15
                        durationClose20s = true
                    }
                    diffMs > 25_000L -> {
                        durationScore = -25
                    }
                }
            }

            // 3. Hard Title Guard: exact core match, word-aligned >=5-char substring, or strict title-only word overlap.
            var score = 0
            var titleMatched = false
            val candTitleWords = tokenizeWords(cTitle)
            val shorterCoreLen = minOf(targetCore.length, candCore.length)

            when {
                targetCore.isNotBlank() && (
                    candCore == targetCore ||
                        candRawCore == targetCore ||
                        (targetEnCore.length >= 3 && candEnCore == targetEnCore)
                    ) -> {
                    score += 60
                    titleMatched = true
                }
                shorterCoreLen >= 5 && (candCore.contains(targetCore) || targetCore.contains(candCore)) &&
                    targetWords.isNotEmpty() &&
                    targetWords.count { it in candTitleWords } * 5 >= targetWords.size * 3 -> {
                    score += 35
                    titleMatched = true
                }
                targetWords.isNotEmpty() && candTitleWords.isNotEmpty() -> {
                    val hits = targetWords.count { it in candTitleWords }
                    val enoughWords = if (targetWords.size <= 2) {
                        hits == targetWords.size
                    } else {
                        hits * 4 >= targetWords.size * 3
                    }
                    if (enoughWords) {
                        score += 25
                        titleMatched = true
                    }
                }
            }

            if (!titleMatched) continue

            if (matchedArtist) {
                score += 35
            }

            score += durationScore

            if (targetHasVariation && candHasVariation) {
                score += 20
            } else if (!targetHasVariation && candHasVariation) {
                score -= 15
            }

            score += when (cand.provider) {
                "youtube_music" -> 10
                "youtube" -> 5
                else -> 2
            }

            val threshold = if (artistUnknown) {
                if (durationClose20s) 55 else 75
            } else {
                45
            }
            if (score >= threshold && score > bestScore) {
                bestScore = score
                bestCandidate = cand
                bestThreshold = threshold
            }
        }

        return if (bestScore >= bestThreshold) bestCandidate else null
    }

    private fun tokenizeWords(raw: String): Set<String> {
        val norm = TrackMetadataCleaner.normalizeUnicode(raw).lowercase()
        return norm.split(wordSplitRegex)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
    }
}

/**
 * Ensures legacy downloaded tracks, SoundCloud tracks, and local playlist/favorite tracks
 * obtain canonical catalog provider identities (YouTube Music / YouTube / iTunes) before
 * syncing to Supabase, and reconciles any missing favorites/playlists/playlist_items into
 * the account outbox without resurrecting tombstones or uploading any local paths/audio.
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
        val artworkUrl: String?,
        val resolvedArtist: String?
    )

    private sealed interface LookupOutcome {
        data class Found(val identity: CachedIdentity) : LookupOutcome
        data object NotFound : LookupOutcome
        data object TransientError : LookupOutcome
    }

    suspend fun prepareAndReconcile(
        userId: String,
        forceRetryMisses: Boolean = false,
        onProgress: ((String) -> Unit)? = null
    ): Int = withContext(Dispatchers.IO) {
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

        // Pass 2: parallel catalog lookup (YouTube Music -> YouTube -> polite iTunes fallback)
        val resolvedCatalog = mutableMapOf<Long, CachedIdentity>()
        val needLookup = mutableListOf<TrackEntity>()
        val now = System.currentTimeMillis()
        for (trackId in referencedIds) {
            val track = tracksById[trackId] ?: continue
            if (LibraryTrackIdentityResolver.fromDownloadedTrack(track) != null) continue
            if (track.title.isBlank()) continue
            val cached = readCachedIdentity(track.id, now, forceRetryMisses)
            if (cached != null) {
                if (cached.provider.isNotBlank()) resolvedCatalog[track.id] = cached
            } else {
                needLookup += track
            }
        }

        Log.i(
            TAG,
            "backfill start: referenced=${referencedIds.size}, playlists=${playlists.size}, needLookup=${needLookup.size}, forceRetry=$forceRetryMisses"
        )

        val newlyFoundCount = AtomicInteger(0)
        val notFoundCount = AtomicInteger(0)
        val transientErrCount = AtomicInteger(0)
        val completedLookups = AtomicInteger(0)

        if (needLookup.isNotEmpty()) {
            val totalLookup = needLookup.size
            onProgress?.invoke("Поиск треков 0 / $totalLookup…")
            val semaphore = Semaphore(4)
            val lookups = coroutineScope {
                needLookup.map { track ->
                    async {
                        semaphore.withPermit {
                            try {
                                when (val outcome = lookupCatalogIdentity(track)) {
                                    is LookupOutcome.Found -> {
                                        writeCachedIdentity(track.id, outcome.identity, now)
                                        newlyFoundCount.incrementAndGet()
                                        track.id to outcome.identity
                                    }
                                    LookupOutcome.NotFound -> {
                                        writeCachedMiss(track.id, now)
                                        notFoundCount.incrementAndGet()
                                        null
                                    }
                                    LookupOutcome.TransientError -> {
                                        transientErrCount.incrementAndGet()
                                        null
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Throwable) {
                                transientErrCount.incrementAndGet()
                                null
                            } finally {
                                val done = completedLookups.incrementAndGet()
                                onProgress?.invoke("Поиск треков $done / $totalLookup…")
                            }
                        }
                    }
                }.awaitAll()
            }
            lookups.filterNotNull().forEach { (id, identity) ->
                resolvedCatalog[id] = identity
            }
        }

        Log.i(
            TAG,
            "backfill lookup: resolved=${resolvedCatalog.size}, newlyResolved=${newlyFoundCount.get()}, notFound=${notFoundCount.get()}, transientErr=${transientErrCount.get()}"
        )

        // Pass 3: reconcile missing favorites, playlists and playlist_items into outbox (v2 marker)
        val reconciledKey = "$RECONCILED_PREFIX$accountId"
        val alreadyReconciled = prefs.getStringSet(reconciledKey, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()
        val newlyQueuedKeys = mutableSetOf<String>()
        var newlyQueuedCount = 0

        fun buildSnapshot(track: TrackEntity): LibraryTrackSyncSnapshot? {
            LibrarySyncSnapshotFactory.track(track)?.let { return it }
            val catalog = resolvedCatalog[track.id] ?: return null
            val title = track.title.trim().take(250)
            val rawArtist = track.artist.trim()
            val artist = (if (TrackMetadataCleaner.isUnknownOrSpamArtist(rawArtist)) {
                catalog.resolvedArtist?.trim().takeIf { !it.isNullOrBlank() } ?: rawArtist
            } else {
                rawArtist
            }).ifBlank { "Неизвестный исполнитель" }.take(250)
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
            // Reconcile favorites regardless of whether a mapping already existed from playlists/history
            for (track in allTracks) {
                if (!track.isFavorite) continue
                val snapshot = buildSnapshot(track) ?: continue
                val favKey = "fav:${snapshot.provider}:${snapshot.providerTrackId}"
                if (favKey in alreadyReconciled) continue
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
                        entityType = "favorite",
                        entityId = snapshot.entityKey,
                        operation = "upsert",
                        payloadJson = JSONObject()
                            .put("provider", snapshot.provider)
                            .put("provider_track_id", snapshot.providerTrackId)
                            .toString(),
                        createdAt = ts + 1L,
                        baseServerRevision = mapping?.serverRevision
                    )
                )
                newlyQueuedKeys += favKey
                newlyQueuedCount++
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
                    if (mapping == null) {
                        enqueueDedup(
                            LibrarySyncOutboxEntity(
                                userId = accountId,
                                entityType = "track",
                                entityId = snapshot.entityKey,
                                operation = "upsert",
                                payloadJson = trackPayload(snapshot).toString(),
                                createdAt = ts,
                                baseServerRevision = null
                            )
                        )
                    }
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
        Log.i(TAG, "backfill done: queued=$newlyQueuedCount")
        newlyQueuedCount
    }

    private suspend fun lookupCatalogIdentity(track: TrackEntity): LookupOutcome {
        val (cleanedTitleRaw, cleanedArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(track.title, track.artist)
        val cleanTitle = cleanedTitleRaw.ifBlank { track.title }.trim()
        val cleanArtist = cleanedArtistRaw.ifBlank { track.artist }.trim()
        if (cleanTitle.isBlank()) return LookupOutcome.NotFound

        val artistUnknown = cleanArtist.isBlank() || TrackMetadataCleaner.isUnknownOrSpamArtist(cleanArtist)
        val primaryQuery = if (artistUnknown) cleanTitle else "$cleanArtist - $cleanTitle"
        var sawTransientError = false

        fun toMatchCandidates(list: List<com.vibemusic.app.data.remote.OnlineTrackResult>): List<CatalogIdentityMatcher.MatchCandidate> =
            list.map { item ->
                CatalogIdentityMatcher.MatchCandidate(
                    provider = if (item.provider == "youtube_music" || item.provider == "youtube") item.provider else "youtube",
                    providerTrackId = item.videoId,
                    title = item.title,
                    artist = item.artist,
                    durationMs = item.durationMs,
                    artworkUrl = safeHttpsUrl(item.thumbnailUrl)
                )
            }

        // 1. Primary: YouTube Music / YouTube canonical 11-char IDs
        val primaryResults = try {
            ytSearch.searchYouTubeCatalogForSync(primaryQuery)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            sawTransientError = true
            emptyList()
        }
        CatalogIdentityMatcher.pickBestMatch(
            trackTitle = track.title,
            trackArtist = track.artist,
            trackDurationMs = track.durationMs,
            candidates = toMatchCandidates(primaryResults)
        )?.let { best ->
            return LookupOutcome.Found(
                CachedIdentity(
                    provider = best.provider,
                    providerTrackId = best.providerTrackId,
                    artworkUrl = safeHttpsUrl(best.artworkUrl),
                    resolvedArtist = cleanResolvedArtist(best.artist)
                )
            )
        }

        // 2. Secondary YouTube retry when artist was unknown
        if (artistUnknown) {
            val altResults = try {
                ytSearch.searchYouTubeCatalogForSync("$cleanTitle audio")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                sawTransientError = true
                emptyList()
            }
            CatalogIdentityMatcher.pickBestMatch(
                trackTitle = track.title,
                trackArtist = track.artist,
                trackDurationMs = track.durationMs,
                candidates = toMatchCandidates(altResults)
            )?.let { best ->
                return LookupOutcome.Found(
                    CachedIdentity(
                        provider = best.provider,
                        providerTrackId = best.providerTrackId,
                        artworkUrl = safeHttpsUrl(best.artworkUrl),
                        resolvedArtist = cleanResolvedArtist(best.artist)
                    )
                )
            }
        }

        // 3. Polite single-region iTunes RU fallback for the rare tracks YouTube didn't match
        val itunesMatch = searchItunesRu(cleanArtist, cleanTitle, artistUnknown, track.title, track.artist, track.durationMs)
        if (itunesMatch != null) return LookupOutcome.Found(itunesMatch)

        return if (sawTransientError) LookupOutcome.TransientError else LookupOutcome.NotFound
    }

    private fun searchItunesRu(
        artist: String,
        title: String,
        artistUnknown: Boolean,
        rawTitle: String,
        rawArtist: String,
        durationMs: Long
    ): CachedIdentity? {
        val term = if (artistUnknown) title else "$artist $title"
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=6&country=RU"
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@use null
                val candidates = mutableListOf<CatalogIdentityMatcher.MatchCandidate>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optLong("trackId", 0L)
                    if (id <= 0L) continue
                    val rTitle = obj.optString("trackName").trim()
                    val rArtist = obj.optString("artistName").trim()
                    if (rTitle.isBlank()) continue
                    val art = obj.optString("artworkUrl100").replace("100x100bb", "544x544bb")
                    candidates += CatalogIdentityMatcher.MatchCandidate(
                        provider = "itunes",
                        providerTrackId = id.toString(),
                        title = rTitle,
                        artist = rArtist,
                        durationMs = obj.optLong("trackTimeMillis", 0L),
                        artworkUrl = safeHttpsUrl(art)
                    )
                }
                CatalogIdentityMatcher.pickBestMatch(rawTitle, rawArtist, durationMs, candidates)?.let { best ->
                    CachedIdentity(
                        provider = best.provider,
                        providerTrackId = best.providerTrackId,
                        artworkUrl = safeHttpsUrl(best.artworkUrl),
                        resolvedArtist = cleanResolvedArtist(best.artist)
                    )
                }
            }
        }.getOrNull()
    }

    private fun cleanResolvedArtist(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty().replace("|", " ").trim()
        if (cleaned.isBlank() || TrackMetadataCleaner.isUnknownOrSpamArtist(cleaned)) return null
        return cleaned.take(120)
    }

    private fun readCachedIdentity(trackId: Long, nowMs: Long, forceRetryMisses: Boolean): CachedIdentity? {
        val raw = prefs.getString("$CACHE_PREFIX$trackId", null) ?: return null
        if (raw.startsWith(MISS_PREFIX)) {
            if (forceRetryMisses) return null
            val ts = raw.removePrefix(MISS_PREFIX).toLongOrNull() ?: 0L
            return if (nowMs - ts < MISS_TTL_MS) CachedIdentity("", "", null, null) else null
        }
        val parts = raw.split("|", limit = 4)
        if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) return null
        return CachedIdentity(
            provider = parts[0],
            providerTrackId = parts[1],
            artworkUrl = parts.getOrNull(2)?.takeIf { it.isNotBlank() },
            resolvedArtist = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
        )
    }

    private fun writeCachedIdentity(trackId: Long, identity: CachedIdentity, nowMs: Long) {
        val safeArt = identity.artworkUrl.orEmpty().replace("|", "")
        val safeArtist = identity.resolvedArtist.orEmpty().replace("|", " ").trim()
        val value = "${identity.provider}|${identity.providerTrackId}|$safeArt|$safeArtist"
        prefs.edit().putString("$CACHE_PREFIX$trackId", value).apply()
    }

    private fun writeCachedMiss(trackId: Long, nowMs: Long) {
        prefs.edit().putString("$CACHE_PREFIX$trackId", "$MISS_PREFIX$nowMs").apply()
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
        private const val TAG = "LibrarySync"
        private const val PREFS_NAME = "vibemusic_sync_catalog_cache"
        private const val CACHE_PREFIX = "cat3_"
        private const val RECONCILED_PREFIX = "reconciled3_"
        private const val MISS_PREFIX = "MISS3|"
        private const val MISS_TTL_MS = 10L * 60L * 1000L
        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val ITUNES_PREFIX_REGEX = Regex("^itunes_([1-9][0-9]*)$")
    }
}
