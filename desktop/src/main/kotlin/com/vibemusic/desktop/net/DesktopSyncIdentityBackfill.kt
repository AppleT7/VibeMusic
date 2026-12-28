package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.DesktopAppPaths
import com.vibemusic.desktop.core.DesktopLibraryData
import com.vibemusic.desktop.core.DesktopLibraryDeduplicator
import com.vibemusic.desktop.core.DesktopLibraryIds
import com.vibemusic.desktop.core.DesktopLibrarySyncQueue
import com.vibemusic.desktop.core.DesktopSyncMutation
import com.vibemusic.desktop.core.DesktopSyncTrackSnapshot
import com.vibemusic.desktop.core.DesktopTrackRecord
import com.vibemusic.desktop.core.LocalTrack
import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.SupabaseConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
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
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Pure JVM catalog matcher for resolving local PC tracks (without provider IDs)
 * to canonical YouTube Music / YouTube / iTunes identities for two-way sync.
 */
object DesktopCatalogMatcher {
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val numericIdRegex = Regex("^[1-9][0-9]*$")
    private val wordSplitRegex = Regex("[^a-z0-9а-я]+")
    private val dirtyTagRegex = Regex(
        """(?i)\s*\((?:hitmo\.net|zvuch\.com|muzmo\.ru|mp3party|sefon\.pro|official[^)]*|премьера[^)]*|audio|video|lyric[s]?[^)]*|visualizer|hd|hq|4k|explicit|clean|prod\.?[^)]*)\)|\s*\[(?:hitmo\.net|official[^\]]*|audio|video|lyric[s]?[^\]]*|visualizer|hd|hq|4k|explicit|clean|prod\.?[^\]]*)]"""
    )
    private val parensRegex = Regex("""\([^)]*\)|\[[^\]]*]""")
    private val featRegex = Regex("""(?i)\b(?:feat\.?|ft\.?|featuring|при уч\.?|х)\b""")
    private val variationRegex = Regex(
        """(?i)\b(?:slowed|reverb|sped\s*up|speed\s*up|nightcore|remix|edit|mashup|cover|acoustic|live|instrumental|karaoke|8d|bass\s*boosted|flip|bootleg|vip)\b"""
    )
    private val durationTokenRegex = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
    private val genericArtists = setOf(
        "", "unknown", "unknown artist", "<unknown>", "неизвестный исполнитель", "неизвестен", "various artists", "youtube"
    )
    private val allowedProviders = setOf("youtube_music", "youtube", "itunes")
    private val artistAliases = mapOf(
        "пятерка" to "5opka",
        "5орка" to "5opka",
        "меллшер" to "mellsher",
        "мелшер" to "mellsher",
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
        "фараон" to "pharaoh",
        "роуз" to "rose",
        "rose" to "rose",
        "бруно марс" to "bruno mars",
        "ог буда" to "og buda"
    )
    private val ruToEn = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya"
    )

    data class MatchCandidate(
        val provider: String,
        val providerTrackId: String,
        val title: String,
        val artist: String,
        val durationMs: Long = 0L,
        val artworkUrl: String? = null
    )

    fun normalizeUnicode(raw: String): String =
        raw.replace('⧸', '/')
            .replace('／', '/')
            .replace('＊', '*')
            .replace('？', '?')
            .replace('é', 'e')
            .replace('É', 'E')
            .replace('ё', 'е')
            .replace('Ё', 'Е')
            .replace("\uFFFC", "")
            .replace("\u200B", "")

    fun isGenericArtist(artist: String): Boolean {
        val clean = normalizeUnicode(artist).trim().lowercase()
        if (clean in genericArtists) return true
        return compactKey(clean).isBlank()
    }

    fun cleanTitleAndArtist(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = normalizeUnicode(rawTitle)
            .replace(dirtyTagRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        var artist = normalizeUnicode(rawArtist)
            .replace(dirtyTagRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Strip trailing file extension remnants if present
        title = title.replace(Regex("""(?i)\.(?:mp3|m4a|flac|ogg|opus|wav|webm)$"""), "").trim()

        // If artist is unknown and title looks like "Artist - Title", split it
        if (isGenericArtist(artist)) {
            val sep = Regex("""\s+[-—–]\s+""")
            val parts = title.split(sep, limit = 2)
            if (parts.size == 2 && parts[0].trim().length >= 2 && parts[1].trim().isNotEmpty()) {
                artist = parts[0].trim()
                title = parts[1].trim()
            }
        } else {
            val prefix = Regex("^" + Regex.escape(artist) + """\s*[-—–]\s*""", RegexOption.IGNORE_CASE)
            title = title.replace(prefix, "").trim()
        }
        return title to artist
    }

    private fun transliterateRuToEn(raw: String): String {
        val norm = normalizeUnicode(raw).lowercase()
        val sb = StringBuilder(norm.length)
        for (ch in norm) {
            sb.append(ruToEn[ch] ?: ch)
        }
        return sb.toString()
    }

    private fun compactKey(raw: String): String {
        var s = normalizeUnicode(raw).lowercase()
        s = parensRegex.replace(s, " ")
        s = featRegex.replace(s, " ")
        s = s.replace(wordSplitRegex, "")
        return artistAliases[s] ?: s
    }

    private fun coreTitleKey(title: String, artist: String): String {
        var working = normalizeUnicode(title).replace(dirtyTagRegex, " ").trim()
        if (artist.isNotBlank() && !isGenericArtist(artist)) {
            val prefix = Regex("^" + Regex.escape(normalizeUnicode(artist).trim()) + """\s*[-—–]\s*""", RegexOption.IGNORE_CASE)
            working = working.replace(prefix, "").trim()
        }
        val primary = compactKey(working)
        return primary.ifBlank { compactKey(title) }
    }

    private fun tokenizeWords(raw: String): Set<String> {
        val norm = normalizeUnicode(raw).replace(dirtyTagRegex, " ").lowercase()
        return norm.split(wordSplitRegex)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun artistTokens(raw: String): Set<String> {
        var norm = normalizeUnicode(raw).lowercase()
        norm = featRegex.replace(norm, ",")
        return norm.split(Regex("""[,&;/+|]+"""))
            .map { part ->
                val trimmed = part.trim()
                val compact = compactKey(trimmed)
                artistAliases[trimmed] ?: compact
            }
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun artistsMatch(a: String, b: String): Boolean {
        val compactA = compactKey(a)
        val compactB = compactKey(b)
        if (compactA.isBlank() || compactB.isBlank()) return false
        if (compactA == compactB) return true
        val enA = compactKey(transliterateRuToEn(a))
        val enB = compactKey(transliterateRuToEn(b))
        if (enA.isNotBlank() && enA == enB) return true
        val tokensA = artistTokens(a)
        val tokensB = artistTokens(b)
        if (tokensA.any { it in tokensB }) return true
        val tokensEnA = artistTokens(transliterateRuToEn(a))
        val tokensEnB = artistTokens(transliterateRuToEn(b))
        if (tokensEnA.any { it in tokensEnB }) return true
        return (compactA.length >= 4 && compactB.contains(compactA)) ||
            (compactB.length >= 4 && compactA.contains(compactB))
    }

    private fun hasVariationTag(raw: String): Boolean =
        variationRegex.containsMatchIn(normalizeUnicode(raw))

    fun pickBestMatch(
        trackTitle: String,
        trackArtist: String,
        trackDurationMs: Long,
        candidates: List<MatchCandidate>
    ): MatchCandidate? {
        if (candidates.isEmpty() || trackTitle.isBlank()) return null

        val (cleanedTitleRaw, cleanedArtistRaw) = cleanTitleAndArtist(trackTitle, trackArtist)
        val cleanTitle = cleanedTitleRaw.ifBlank { trackTitle }.trim()
        val cleanArtist = cleanedArtistRaw.ifBlank { trackArtist }.trim()
        val artistUnknown = isGenericArtist(cleanArtist)

        val targetCore = coreTitleKey(cleanTitle, if (artistUnknown) "" else cleanArtist)
        val targetEnCore = compactKey(transliterateRuToEn(cleanTitle))
        val targetHasVariation = hasVariationTag(trackTitle)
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
            if (!validId || cand.title.isBlank()) continue

            val (cTitleRaw, cArtistRaw) = cleanTitleAndArtist(cand.title, cand.artist)
            val cTitle = cTitleRaw.ifBlank { cand.title }.trim()
            val cArtist = cArtistRaw.ifBlank { cand.artist }.trim()
            val candCore = coreTitleKey(cTitle, cArtist)
            val candRawCore = coreTitleKey(cand.title, "")
            val candEnCore = compactKey(transliterateRuToEn(cTitle))
            val candArtistUnknown = isGenericArtist(cArtist)
            val candHasVariation = hasVariationTag(cand.title)

            // 1. Hard Artist Guard
            val matchedArtist = if (!artistUnknown) {
                artistsMatch(cArtist, cleanArtist) || artistsMatch(cand.artist, cleanArtist)
            } else false
            if (!artistUnknown && !candArtistUnknown && !matchedArtist) {
                continue
            }

            // 2. Hard Duration Guard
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

            // 3. Hard Title Guard (title-only word overlap, >=5-char word-aligned substring)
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

    internal fun isDurationToken(raw: String): Boolean = durationTokenRegex.matches(raw.trim())

    internal fun parseDurationMs(raw: String): Long {
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }
}

@Serializable
data class CachedCatalogIdentity(
    val provider: String = "",
    val providerTrackId: String = "",
    val artworkUrl: String? = null,
    val resolvedArtist: String? = null,
    val missAtMs: Long = 0L
)

@Serializable
data class SyncIdentityCache(
    val schemaVersion: Int = 3,
    val identities: Map<String, CachedCatalogIdentity> = emptyMap(),
    val reconciledByAccount: Map<String, Set<String>> = emptyMap()
)

/**
 * Resolves local PC favorites and playlist tracks (without provider IDs) to canonical
 * catalog identities (YouTube Music / YouTube / iTunes) and reconciles missing favorites,
 * playlists, and playlist items into the account sync outbox so PC -> Cloud -> Phone sync works.
 *
 * Local file paths, stream URLs, and credentials are never stored in cache or sync queues.
 */
class DesktopSyncIdentityBackfill(
    private val discovery: MusicDiscoveryClient,
    private val cacheFile: File = File(DesktopAppPaths.appDataDir, "sync-identity-cache.json")
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")

    private sealed interface LookupOutcome {
        data class Found(val identity: CachedCatalogIdentity) : LookupOutcome
        data object NotFound : LookupOutcome
        data object TransientError : LookupOutcome
    }

    suspend fun prepareAndReconcile(
        data: DesktopLibraryData,
        userId: String,
        localTracks: List<LocalTrack>,
        config: SupabaseConfig,
        forceRetryMisses: Boolean = false,
        onProgress: ((String) -> Unit)? = null
    ): DesktopLibraryData = withContext(Dispatchers.IO) {
        val accountId = DesktopLibraryIds.canonicalUuid(userId) ?: return@withContext data
        val dedupedInitial = DesktopLibraryDeduplicator.deduplicate(data, localTracks)

        val cache = loadCache()
        val identities = cache.identities.toMutableMap()
        val reconciledAll = cache.reconciledByAccount.toMutableMap()
        val reconciled = reconciledAll[accountId]?.toMutableSet() ?: mutableSetOf()
        val now = System.currentTimeMillis()

        // Collect all unresolved records in favorites & playlists
        val unresolvedRecords = mutableListOf<DesktopTrackRecord>()
        dedupedInitial.favorites.forEach { rec ->
            if (DesktopSyncTrackSnapshot.from(rec) == null && rec.title.isNotBlank()) {
                unresolvedRecords += rec
            }
        }
        dedupedInitial.playlists.forEach { pl ->
            pl.tracks.forEach { rec ->
                if (DesktopSyncTrackSnapshot.from(rec) == null && rec.title.isNotBlank()) {
                    unresolvedRecords += rec
                }
            }
        }

        // Group unique unresolved lookup keys
        val sampleByKey = linkedMapOf<String, DesktopTrackRecord>()
        for (rec in unresolvedRecords) {
            val key = cacheKeyFor(rec)
            if (key.isNotBlank() && key !in sampleByKey) {
                sampleByKey[key] = rec
            }
        }

        val resolvedMap = mutableMapOf<String, CachedCatalogIdentity>()
        val needLookup = mutableListOf<Pair<String, DesktopTrackRecord>>()
        for ((key, sample) in sampleByKey) {
            val cached = identities[key]
            when {
                cached != null && cached.provider.isNotBlank() && cached.providerTrackId.isNotBlank() -> {
                    resolvedMap[key] = cached
                }
                cached != null && cached.missAtMs > 0L && !forceRetryMisses && (now - cached.missAtMs) < MISS_TTL_MS -> {
                    // Skip recent genuine miss during silent background sync
                }
                else -> needLookup += (key to sample)
            }
        }

        var cacheDirty = false
        if (needLookup.isNotEmpty()) {
            val total = needLookup.size
            val completed = AtomicInteger(0)
            onProgress?.invoke("Подготовка треков 0 / $total…")
            val semaphore = Semaphore(4)
            val results = coroutineScope {
                needLookup.map { (key, rec) ->
                    async {
                        semaphore.withPermit {
                            try {
                                Triple(key, lookupCatalogIdentity(rec, config), now)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Throwable) {
                                Triple(key, LookupOutcome.TransientError, now)
                            } finally {
                                val done = completed.incrementAndGet()
                                onProgress?.invoke("Подготовка треков $done / $total…")
                            }
                        }
                    }
                }.awaitAll()
            }
            for ((key, outcome, ts) in results) {
                when (outcome) {
                    is LookupOutcome.Found -> {
                        identities[key] = outcome.identity
                        resolvedMap[key] = outcome.identity
                        cacheDirty = true
                    }
                    LookupOutcome.NotFound -> {
                        identities[key] = CachedCatalogIdentity(missAtMs = ts)
                        cacheDirty = true
                    }
                    LookupOutcome.TransientError -> {
                        // Never cache transient transport errors
                    }
                }
            }
        }

        // Enrich matching records with canonical provider identities
        fun enrichRecord(rec: DesktopTrackRecord): DesktopTrackRecord {
            if (DesktopSyncTrackSnapshot.from(rec) != null) return rec
            val match = resolvedMap[cacheKeyFor(rec)] ?: return rec
            val webUrl = rec.webpageUrl?.takeIf { it.isNotBlank() } ?: when (match.provider) {
                "youtube", "youtube_music" -> "https://www.youtube.com/watch?v=${match.providerTrackId}"
                else -> null
            }
            val art = rec.artworkSource?.takeIf { it.isNotBlank() } ?: safeHttpsUrl(match.artworkUrl)
            val artist = if (DesktopCatalogMatcher.isGenericArtist(rec.artist)) {
                match.resolvedArtist?.takeIf { !DesktopCatalogMatcher.isGenericArtist(it) } ?: rec.artist
            } else {
                rec.artist
            }
            return rec.copy(
                artist = artist,
                artworkSource = art,
                webpageUrl = webUrl,
                provider = match.provider,
                providerTrackId = match.providerTrackId
            )
        }

        val enrichedFavorites = dedupedInitial.favorites.map(::enrichRecord)
        val enrichedPlaylists = dedupedInitial.playlists.map { pl ->
            val plId = DesktopLibraryIds.canonicalUuid(pl.id) ?: DesktopLibraryIds.newUuid()
            pl.copy(
                id = plId,
                tracks = pl.tracks.mapIndexed { idx, rec ->
                    val enriched = enrichRecord(rec)
                    enriched.copy(
                        membershipId = DesktopLibraryIds.canonicalUuid(enriched.membershipId) ?: DesktopLibraryIds.newUuid(),
                        position = enriched.position.takeIf { it > 0L } ?: (idx * 1024L)
                    )
                }
            )
        }

        val dedupedAfter = DesktopLibraryDeduplicator.deduplicate(
            dedupedInitial.copy(favorites = enrichedFavorites, playlists = enrichedPlaylists),
            localTracks
        )

        // Reconcile favorites, playlists, and playlist items into account-scoped outbox
        val currentQueue = dedupedAfter.syncStates[accountId]?.queue.orEmpty()
        val existingQueueKeys = currentQueue.mapNotNullTo(mutableSetOf()) { mutation ->
            val entityId = when (mutation.entityType) {
                "favorite" -> mutation.track?.let(DesktopLibraryIds::providerKey)
                "playlist" -> mutation.playlistId
                "playlist_item" -> mutation.itemId
                else -> null
            } ?: return@mapNotNullTo null
            "${mutation.entityType}|${mutation.operation}|$entityId"
        }

        val mutations = mutableListOf<DesktopSyncMutation>()
        for (fav in dedupedAfter.favorites) {
            val snapshot = DesktopSyncTrackSnapshot.from(fav) ?: continue
            val favKey = "fav:${snapshot.provider}:${snapshot.providerTrackId}"
            if (favKey in reconciled) continue
            val qKey = "favorite|upsert|${DesktopLibraryIds.providerKey(snapshot)}"
            if (qKey !in existingQueueKeys) {
                mutations += DesktopSyncMutation(
                    entityType = "favorite",
                    operation = "upsert",
                    track = snapshot
                )
                existingQueueKeys += qKey
            }
            reconciled += favKey
            cacheDirty = true
        }

        for (pl in dedupedAfter.playlists) {
            val plId = DesktopLibraryIds.canonicalUuid(pl.id) ?: continue
            val plKey = "pl:$plId"
            if (plKey !in reconciled) {
                val qKey = "playlist|upsert|$plId"
                if (qKey !in existingQueueKeys) {
                    mutations += DesktopSyncMutation(
                        entityType = "playlist",
                        operation = "upsert",
                        playlistId = plId,
                        playlistName = pl.name
                    )
                    existingQueueKeys += qKey
                }
                reconciled += plKey
                cacheDirty = true
            }
            for (track in pl.tracks) {
                val snapshot = DesktopSyncTrackSnapshot.from(track) ?: continue
                val itemId = DesktopLibraryIds.canonicalUuid(track.membershipId) ?: continue
                val itemKey = "item:$itemId"
                if (itemKey in reconciled) continue
                val qKey = "playlist_item|upsert|$itemId"
                if (qKey !in existingQueueKeys) {
                    mutations += DesktopSyncMutation(
                        entityType = "playlist_item",
                        operation = "upsert",
                        track = snapshot,
                        playlistId = plId,
                        playlistName = pl.name,
                        itemId = itemId,
                        position = track.position
                    )
                    existingQueueKeys += qKey
                }
                reconciled += itemKey
                cacheDirty = true
            }
        }

        if (cacheDirty) {
            reconciledAll[accountId] = reconciled
            saveCache(SyncIdentityCache(identities = identities, reconciledByAccount = reconciledAll))
        }

        if (mutations.isEmpty()) dedupedAfter
        else DesktopLibrarySyncQueue.enqueue(dedupedAfter, accountId, mutations)
    }

    private fun cacheKeyFor(rec: DesktopTrackRecord): String {
        val (cleanTitle, cleanArtist) = DesktopCatalogMatcher.cleanTitleAndArtist(rec.title, rec.artist)
        val bucket = if (rec.durationMs > 0L) (rec.durationMs / 10_000L) else 0L
        val keyPart = if (DesktopCatalogMatcher.isGenericArtist(cleanArtist)) {
            "t:" + DesktopLibraryDeduplicator.normalizedTitleKey(cleanTitle)
        } else {
            "m:" + DesktopLibraryDeduplicator.normalizedMetaKey(cleanTitle, cleanArtist)
        }
        return if (keyPart.endsWith(":")) "" else "v1_${keyPart}_$bucket"
    }

    private suspend fun lookupCatalogIdentity(
        rec: DesktopTrackRecord,
        config: SupabaseConfig
    ): LookupOutcome {
        val (cleanedTitleRaw, cleanedArtistRaw) = DesktopCatalogMatcher.cleanTitleAndArtist(rec.title, rec.artist)
        val cleanTitle = cleanedTitleRaw.ifBlank { rec.title }.trim()
        val cleanArtist = cleanedArtistRaw.ifBlank { rec.artist }.trim()
        if (cleanTitle.isBlank()) return LookupOutcome.NotFound

        val artistUnknown = DesktopCatalogMatcher.isGenericArtist(cleanArtist)
        val primaryQuery = if (artistUnknown) cleanTitle else "$cleanArtist - $cleanTitle"
        var sawTransientError = false

        // 1. Primary: YouTube Music Innertube (WEB_REMIX)
        val ytmCandidates = runCatching { searchYtm(primaryQuery, withSongsFilter = true) }
            .onFailure { if (it is CancellationException) throw it; sawTransientError = true }
            .getOrDefault(emptyList())
        DesktopCatalogMatcher.pickBestMatch(rec.title, rec.artist, rec.durationMs, ytmCandidates)?.let {
            return LookupOutcome.Found(it.toCachedIdentity())
        }

        if (artistUnknown) {
            val ytmAlt = runCatching { searchYtm("$cleanTitle audio", withSongsFilter = false) }
                .onFailure { if (it is CancellationException) throw it; sawTransientError = true }
                .getOrDefault(emptyList())
            DesktopCatalogMatcher.pickBestMatch(rec.title, rec.artist, rec.durationMs, ytmAlt)?.let {
                return LookupOutcome.Found(it.toCachedIdentity())
            }
        }

        // 2. Fallback: VibeMusic MusicDiscoveryClient edge function
        if (config.isConfigured) {
            val discoveryResults = discovery.search(config, primaryQuery, SearchProviders.ALL)
                .onFailure { if (it is CancellationException) throw it; sawTransientError = true }
                .getOrDefault(emptyList())
            val discoveryCandidates = discoveryResults.mapNotNull { item ->
                val p = item.provider?.trim()?.lowercase().orEmpty()
                val pid = item.providerTrackId?.trim().orEmpty()
                if (p !in setOf("youtube_music", "youtube", "itunes") || pid.isBlank()) null
                else DesktopCatalogMatcher.MatchCandidate(
                    provider = p,
                    providerTrackId = pid,
                    title = item.title,
                    artist = item.artist,
                    durationMs = item.durationMs,
                    artworkUrl = safeHttpsUrl(item.artworkUrl)
                )
            }
            DesktopCatalogMatcher.pickBestMatch(rec.title, rec.artist, rec.durationMs, discoveryCandidates)?.let {
                return LookupOutcome.Found(it.toCachedIdentity())
            }
        }

        // 3. Polite single-region iTunes RU fallback
        val itunesMatch = searchItunesRu(cleanArtist, cleanTitle, artistUnknown, rec.title, rec.artist, rec.durationMs)
        if (itunesMatch != null) return LookupOutcome.Found(itunesMatch)

        return if (sawTransientError) LookupOutcome.TransientError else LookupOutcome.NotFound
    }

    private fun searchYtm(query: String, withSongsFilter: Boolean): List<DesktopCatalogMatcher.MatchCandidate> {
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", "1.20241201.01.00")
                    put("hl", "ru")
                    put("gl", "US")
                })
            })
            put("query", query)
            if (withSongsFilter) {
                put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ==")
            }
        }
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("YTM HTTP ${resp.code}")
            val raw = resp.body?.string().orEmpty()
            val parsed = parseYtmResponse(raw)
            if (parsed.isEmpty() && withSongsFilter) {
                return searchYtm(query, withSongsFilter = false)
            }
            return parsed
        }
    }

    private fun parseYtmResponse(raw: String): List<DesktopCatalogMatcher.MatchCandidate> {
        val root = json.parseToJsonElement(raw).jsonObject
        val out = mutableListOf<DesktopCatalogMatcher.MatchCandidate>()
        val tabs = root.obj("contents")
            ?.obj("tabbedSearchResultsRenderer")
            ?.arr("tabs") ?: return emptyList()

        for (tabEl in tabs) {
            val sections = tabEl.asObj()
                ?.obj("tabRenderer")
                ?.obj("content")
                ?.obj("sectionListRenderer")
                ?.arr("contents") ?: continue
            for (secEl in sections) {
                val contents = secEl.asObj()
                    ?.obj("musicShelfRenderer")
                    ?.arr("contents") ?: continue
                for (itemEl in contents) {
                    val renderer = itemEl.asObj()?.obj("musicResponsiveListItemRenderer") ?: continue
                    parseYtmItem(renderer)?.let(out::add)
                }
            }
        }
        return out.distinctBy { it.providerTrackId }
    }

    private fun parseYtmItem(renderer: JsonObject): DesktopCatalogMatcher.MatchCandidate? {
        val videoId = renderer.obj("playlistItemData")?.str("videoId")?.takeIf { it.isNotBlank() }
            ?: renderer.obj("overlay")
                ?.obj("musicItemThumbnailOverlayRenderer")
                ?.obj("content")
                ?.obj("musicPlayButtonRenderer")
                ?.obj("playNavigationEndpoint")
                ?.obj("watchEndpoint")
                ?.str("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null
        if (!youtubeIdRegex.matches(videoId)) return null

        val flexColumns = renderer.arr("flexColumns") ?: return null
        val title = extractColumnText(flexColumns, 0).ifBlank { return null }
        val metaLine = extractColumnText(flexColumns, 1)
        val parts = metaLine.split("•").map { it.trim() }.filter { it.isNotEmpty() }
        val durationPart = parts.lastOrNull { DesktopCatalogMatcher.isDurationToken(it) }.orEmpty()
        val nonDurationParts = parts.filterNot {
            it == durationPart || it.equals("Song", true) || it.equals("Трек", true) ||
                it.equals("Video", true) || it.equals("Видео", true)
        }
        val artist = nonDurationParts.firstOrNull().orEmpty().ifBlank { "Unknown Artist" }
        val thumbnails = renderer.obj("thumbnail")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
        val thumbUrl = thumbnails?.lastOrNull()?.asObj()?.str("url")?.let(::safeHttpsUrl)

        return DesktopCatalogMatcher.MatchCandidate(
            provider = "youtube_music",
            providerTrackId = videoId,
            title = title,
            artist = artist,
            durationMs = DesktopCatalogMatcher.parseDurationMs(durationPart),
            artworkUrl = thumbUrl
        )
    }

    private fun extractColumnText(flexColumns: JsonArray, index: Int): String {
        val runs = flexColumns.getOrNull(index)
            ?.asObj()
            ?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")
            ?.arr("runs") ?: return ""
        return runs.mapNotNull { it.asObj()?.str("text") }.joinToString("").trim()
    }

    private fun searchItunesRu(
        artist: String,
        title: String,
        artistUnknown: Boolean,
        rawTitle: String,
        rawArtist: String,
        durationMs: Long
    ): CachedCatalogIdentity? {
        val term = if (artistUnknown) title else "$artist $title"
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=6&country=RU"
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject.arr("results") ?: return@use null
                val candidates = arr.mapNotNull { el ->
                    val obj = el.asObj() ?: return@mapNotNull null
                    val id = obj["trackId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                    if (id <= 0L) return@mapNotNull null
                    val rTitle = obj.str("trackName").trim()
                    if (rTitle.isBlank()) return@mapNotNull null
                    val rArtist = obj.str("artistName").trim()
                    val art = obj.str("artworkUrl100").replace("100x100bb", "544x544bb")
                    DesktopCatalogMatcher.MatchCandidate(
                        provider = "itunes",
                        providerTrackId = id.toString(),
                        title = rTitle,
                        artist = rArtist,
                        durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 0L,
                        artworkUrl = safeHttpsUrl(art)
                    )
                }
                DesktopCatalogMatcher.pickBestMatch(rawTitle, rawArtist, durationMs, candidates)?.toCachedIdentity()
            }
        }.getOrNull()
    }

    private fun DesktopCatalogMatcher.MatchCandidate.toCachedIdentity(): CachedCatalogIdentity =
        CachedCatalogIdentity(
            provider = provider,
            providerTrackId = providerTrackId,
            artworkUrl = safeHttpsUrl(artworkUrl),
            resolvedArtist = artist.trim().takeIf { !DesktopCatalogMatcher.isGenericArtist(it) }
        )

    private fun loadCache(): SyncIdentityCache {
        if (!cacheFile.isFile) return SyncIdentityCache()
        val decoded = runCatching {
            json.decodeFromString(SyncIdentityCache.serializer(), cacheFile.readText(Charsets.UTF_8))
        }.getOrDefault(SyncIdentityCache())
        // Invalidate poisoned pre-v3 cache entries so wrong mappings are re-verified cleanly
        return if (decoded.schemaVersion < 3) SyncIdentityCache(schemaVersion = 3) else decoded
    }

    @Synchronized
    private fun saveCache(cache: SyncIdentityCache) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val temp = File(cacheFile.parentFile ?: File("."), cacheFile.name + ".tmp")
            temp.writeText(json.encodeToString(SyncIdentityCache.serializer(), cache), Charsets.UTF_8)
            runCatching {
                Files.move(temp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.getOrElse {
                Files.move(temp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private fun safeHttpsUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        return if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null) value else null
    }

    private fun JsonObject.obj(name: String): JsonObject? = runCatching { this[name]?.jsonObject }.getOrNull()
    private fun JsonObject.arr(name: String): JsonArray? = runCatching { this[name]?.jsonArray }.getOrNull()
    private fun JsonObject.str(name: String): String = runCatching { this[name]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")
    private fun kotlinx.serialization.json.JsonElement.asObj(): JsonObject? = runCatching { this.jsonObject }.getOrNull()

    companion object {
        private const val MISS_TTL_MS = 10 * 60_000L
    }
}
