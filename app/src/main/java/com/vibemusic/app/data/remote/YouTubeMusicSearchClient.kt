package com.vibemusic.app.data.remote

import android.util.Log
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.optCleanString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OnlineTrackResult(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationText: String = "",
    val durationMs: Long = 0L,
    val thumbnailUrl: String = "",
    val watchUrl: String = "https://music.youtube.com/watch?v=$videoId",
    val fallbackPreviewUrl: String = "",
    // The provider must be carried from the source parser; raw video IDs are ambiguous.
    val provider: String = ""
)

data class ResolvedVideoStream(
    val url: String,
    val isHls: Boolean,
    val userAgent: String,
    val mimeType: String = "",
    val bitrate: Int = 0,
    val clientName: String = ""
)

class YouTubeMusicSearchClient {

    val soundCloud = SoundCloudClient()

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val probeClient = client.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun probeVideoStreamPlayable(url: String, userAgent: String = StreamHttpConfig.USER_AGENT): Boolean {
        if (!url.startsWith("http")) return false
        val isHls = StreamCandidatePolicy.isHlsUrl(url)
        repeat(2) { attempt ->
            val ok = runCatching {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", "*/*")
                if (!isHls) {
                    // Request 256KB+ offset so YouTube n-param / PO-token adaptive streams
                    // (which may answer 206 at byte 0 but 403 mid-file) fail immediately.
                    reqBuilder.header("Range", if (attempt == 0) "bytes=262144-262655" else "bytes=0-511")
                }
                probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 416 && attempt == 0) {
                        return@runCatching false // retry at byte 0-511 for tiny clips
                    }
                    val success = resp.code == 200 || resp.code == 206
                    Log.i("MusicVideo", "Probe code=${resp.code} hls=$isHls host=${resp.request.url.host}")
                    return success
                }
            }.getOrElse { e ->
                Log.w("MusicVideo", "Probe attempt ${attempt + 1} failed: ${e.message}")
                false
            }
            if (ok) return true
            if (attempt == 0) Thread.sleep(150L)
        }
        return false
    }

    private val resolvedAudioCache = StreamUrlCache<List<ResolvedVideoStream>>(ttlMs = 180_000L)
    private val resolvedPlaybackAudioCache = StreamUrlCache<List<ResolvedVideoStream>>(ttlMs = 180_000L)

    private val searchCache = object : LinkedHashMap<String, Pair<Long, List<OnlineTrackResult>>>(60, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, List<OnlineTrackResult>>>?): Boolean = size > 60
    }

    suspend fun searchSongs(query: String): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()

            val cacheKey = trimmed.lowercase()
            val now = System.currentTimeMillis()
            synchronized(searchCache) {
                searchCache[cacheKey]?.let { (ts, cached) ->
                    if (now - ts < 5 * 60_000L && cached.isNotEmpty()) {
                        Log.i("VibeSearch", "q='$trimmed' -> CACHE hit (${cached.size} items)")
                        return@runCatching cached
                    }
                }
            }

            val startMs = now
            val expanded = expandArtistAliases(trimmed)
            val translit = transliterateRuToEn(trimmed)
            val altQuery = when {
                expanded != trimmed.lowercase() -> expanded
                translit != trimmed.lowercase() -> translit
                else -> ""
            }
            coroutineScope {
                val ytmDeferred = async<List<OnlineTrackResult>> {
                    withTimeoutOrNull(2200L) {
                        runCatching { searchYtm(trimmed, withSongsFilter = true) }.getOrDefault(emptyList())
                    } ?: emptyList()
                }
                val scDeferred = async<List<OnlineTrackResult>> {
                    withTimeoutOrNull(2400L) {
                        runCatching { soundCloud.searchTracks(trimmed, limit = 15) }.getOrDefault(emptyList())
                    } ?: emptyList()
                }
                val scAltDeferred = if (altQuery.isNotBlank()) {
                    async<List<OnlineTrackResult>> {
                        withTimeoutOrNull(2000L) {
                            runCatching { soundCloud.searchTracks(altQuery, limit = 15) }.getOrDefault(emptyList())
                        } ?: emptyList()
                    }
                } else null
                val itunesDeferred = async<List<OnlineTrackResult>> {
                    withTimeoutOrNull(1800L) {
                        runCatching { searchItunes(trimmed) }.getOrDefault(emptyList())
                    } ?: emptyList()
                }

                val ytmSongs = ytmDeferred.await()
                val scDirect = scDeferred.await()
                val scAlt = scAltDeferred?.await() ?: emptyList()
                val itunesResults = itunesDeferred.await()

                val authoritativeArtistTokens = mutableSetOf<String>()
                ytmSongs.forEach { authoritativeArtistTokens.addAll(TrackMetadataCleaner.extractArtistTokens(it.artist)) }
                itunesResults.forEach { authoritativeArtistTokens.addAll(TrackMetadataCleaner.extractArtistTokens(it.artist)) }
                val scRaw = (scDirect + scAlt).distinctBy { it.videoId }
                scRaw.forEach { item ->
                    if (item.title.indexOfAny(charArrayOf('-', '—', '–')) < 0 &&
                        !TrackMetadataCleaner.isUnknownOrSpamArtist(item.artist)
                    ) {
                        authoritativeArtistTokens.addAll(TrackMetadataCleaner.extractArtistTokens(item.artist))
                    }
                }
                val scResults = scRaw.map { item ->
                    val (fixedTitle, fixedArtist) = TrackMetadataCleaner.normalizeSwappedTitleArtist(
                        item.title,
                        item.artist,
                        authoritativeArtistTokens
                    )
                    if (fixedTitle != item.title || fixedArtist != item.artist) {
                        item.copy(title = fixedTitle, artist = fixedArtist)
                    } else item
                }

                val combined = (scResults + ytmSongs + itunesResults)
                    .distinctBy { it.videoId }
                    .sortedByDescending { scoreSearchResult(it, trimmed) }

                if (combined.isNotEmpty()) {
                    val out = combined.take(30)
                    synchronized(searchCache) {
                        searchCache[cacheKey] = System.currentTimeMillis() to out
                    }
                    Log.i(
                        "VibeSearch",
                        "q='$trimmed' elapsed=${System.currentTimeMillis() - startMs}ms -> sc=${scResults.size}, ytm=${ytmSongs.size}, itunes=${itunesResults.size}, top=${out.firstOrNull()?.artist} - ${out.firstOrNull()?.title}"
                    )
                    return@coroutineScope out
                }

                val ytWeb = withTimeoutOrNull(2500L) {
                    runCatching { searchRegularYouTube(trimmed) }.getOrDefault(emptyList())
                } ?: emptyList()
                if (ytWeb.isNotEmpty()) {
                    val out = ytWeb
                        .distinctBy { it.videoId }
                        .sortedByDescending { scoreSearchResult(it, trimmed) }
                        .take(30)
                    synchronized(searchCache) {
                        searchCache[cacheKey] = System.currentTimeMillis() to out
                    }
                    Log.i("VibeSearch", "q='$trimmed' elapsed=${System.currentTimeMillis() - startMs}ms -> ytWeb=${out.size}")
                    return@coroutineScope out
                }

                searchPiped(trimmed)
            }
        }
    }

    /**
     * Sync-focused catalog search returning only canonical 11-char YouTube/YTM IDs.
     * Throws if both YouTube Music and regular YouTube fail with transport errors so callers
     * can distinguish transient network failures from genuine catalog misses.
     */
    suspend fun searchYouTubeCatalogForSync(query: String): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val ytIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
        val results = mutableListOf<OnlineTrackResult>()
        var ytmError: Throwable? = null
        var webError: Throwable? = null

        val ytmList = runCatching { searchYtm(trimmed, withSongsFilter = true) }
            .onFailure { ytmError = it }
            .getOrDefault(emptyList())
            .filter { ytIdRegex.matches(it.videoId) }
        results.addAll(ytmList)

        if (results.size < 2 || ytmError != null) {
            val webList = runCatching { searchRegularYouTube(trimmed) }
                .onFailure { webError = it }
                .getOrDefault(emptyList())
                .filter { ytIdRegex.matches(it.videoId) }
            results.addAll(webList)
        }

        if (results.isEmpty() && ytmError != null && webError != null) {
            throw (ytmError ?: webError ?: java.io.IOException("YouTube catalog search failed"))
        }
        results.distinctBy { it.videoId }
    }

    private fun expandArtistAliases(query: String): String {
        val aliases = mapOf(
            "фейс" to "face",
            "макан" to "macan",
            "кизару" to "kizaru",
            "фараон" to "pharaoh",
            "биг бейби тейп" to "big baby tape",
            "моргенштерн" to "morgenshtern",
            "обливион" to "obladaet",
            "обладает" to "obladaet",
            "маркул" to "markul",
            "фара" to "pharaoh",
            "ризза" to "rizza",
            "айспик" to "ic3peak",
            "дарьяна" to "daryana",
            "инстасамка" to "instasamka",
            "скриптонит" to "skryptonite",
            "земфира" to "zemfira",
            "баста" to "basta",
            "лсп" to "lsp",
            "токсис" to "toxis",
            "три дня дождя" to "tri dnya dozhdya",
            "пошлая молли" to "poshlaya molly",
            "мийаги" to "miyagi",
            "мияги" to "miyagi"
        )
        var out = query.lowercase()
        aliases.forEach { (ru, en) ->
            if (out.contains(ru)) {
                out = out.replace(ru, en)
            }
        }
        return out
    }

    internal fun transliterateRuToEn(text: String): String {
        val map = mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
            'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
            'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
            'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
            'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
            'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "",
            'э' to "e", 'ю' to "yu", 'я' to "ya"
        )
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            sb.append(map[ch] ?: ch)
        }
        return sb.toString()
    }

    internal fun scoreSearchResult(item: OnlineTrackResult, rawQuery: String): Int {
        val qLower = TrackMetadataCleaner.normalizeUnicode(rawQuery).lowercase()
        val parts = qLower.split(Regex("""\s+[-—–]\s+"""), limit = 2)
        val expectedArtist = if (parts.size == 2) parts[0].trim() else ""
        val expectedTitle = if (parts.size == 2) parts[1].trim() else qLower

        fun norm(s: String) = TrackMetadataCleaner.normalizeUnicode(s).lowercase()
            .replace(Regex("[^a-zа-яё0-9\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        fun normEn(s: String) = norm(TrackMetadataCleaner.transliterateRuToEn(s))

        val itemArtist = norm(item.artist)
        val itemArtistEn = normEn(item.artist)
        val itemTitle = norm(item.title)
        val itemTitleEn = normEn(item.title)

        var score = 0

        if (expectedArtist.isNotBlank()) {
            val expArt = norm(expectedArtist)
            val expArtEn = normEn(expectedArtist)
            val artistMatched = TrackMetadataCleaner.artistsMatch(expectedArtist, item.artist)
            val primaryArtEn = normEn(expectedArtist.substringBefore(","))
            val titleHasArtist = primaryArtEn.isNotBlank() && itemTitleEn.contains(primaryArtEn)

            if (artistMatched) {
                score += 150
                if (itemArtist == expArt || itemArtistEn == expArtEn) score += 30
            } else if (titleHasArtist) {
                score += 80
            } else {
                score -= 130
            }
        }

        val expCore = TrackMetadataCleaner.coreTitleKey(expectedTitle)
        val itemCore = TrackMetadataCleaner.coreTitleKey(item.title, item.artist)
        if (expCore.isNotBlank()) {
            when {
                itemCore == expCore -> score += 150
                itemCore.contains(expCore) || (expCore.contains(itemCore) && itemCore.length >= 4) -> score += 105
                else -> {
                    val words = normEn(expectedTitle).split(" ").filter { it.length >= 2 }
                    val matched = words.count { w -> itemTitleEn.contains(w) }
                    score += if (words.isNotEmpty()) (matched * 65 / words.size) else 0
                }
            }
        }

        val junkTags = listOf(
            "cover", "кавер", "remix", "ремикс", "slowed", "sped up", "speed up",
            "1.2x", "nightcore", "type beat", "instrumental", "минус", "karaoke",
            "8d", "hardstyle", "edit", "with beat", "flip", "bootleg", "mashup",
            "bass boosted", "reverb", "tiktok", "бит", "beat", "phonk",
            "orchestral", "acoustic", "piano version", "violin cover"
        )
        for (tag in junkTags) {
            if (!qLower.contains(tag) && (itemTitle.contains(tag) || itemArtist.contains(tag))) {
                score -= 75
            }
        }

        // Penalize short snippets (< 70s) and 8+ minute mix spam; reward full-length songs
        val asksForShort = listOf("snippet", "сниппет", "тизер", "teaser", "intro").any { qLower.contains(it) }
        if (!asksForShort && item.durationMs in 1L..70_000L) {
            score -= 120
        } else if (item.durationMs in 95_000L..360_000L) {
            score += 25
        }
        if (item.durationMs > 480_000L && !listOf("mix", "set", "live", "hour").any { qLower.contains(it) }) {
            score -= 130
        }
        if (TrackMetadataCleaner.isUnknownOrSpamArtist(item.artist)) {
            score -= 65
        }

        if (score > 0) {
            score += when {
                !item.videoId.startsWith("sc_") && !item.videoId.startsWith("itunes_") -> 30
                item.videoId.startsWith("sc_") -> 10
                else -> 0
            }
        }
        return score
    }

    private fun searchItunes(query: String): List<OnlineTrackResult> {
        val out = mutableListOf<OnlineTrackResult>()
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val country = if (Regex("[а-яА-ЯёЁ]").containsMatchIn(query)) "ru" else "us"

        runCatching {
            val req = Request.Builder()
                .url("https://itunes.apple.com/search?term=$encoded&entity=song&limit=15&country=$country")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@runCatching
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trackId = obj.optLong("trackId", 0L)
                    val title = obj.optCleanString("trackName")
                    if (title.isNotBlank()) {
                        val artist = obj.optCleanString("artistName").ifBlank { "Unknown" }
                        val album = obj.optCleanString("collectionName")
                        val durMs = obj.optLong("trackTimeMillis", 0L)
                        val art = obj.optCleanString("artworkUrl100").replace("100x100bb", "544x544bb")
                        val preview = obj.optCleanString("previewUrl")
                        out.add(
                            OnlineTrackResult(
                                videoId = "itunes_$trackId",
                                title = title,
                                artist = artist,
                                album = album,
                                durationText = if (durMs > 0) String.format("%d:%02d", (durMs / 1000) / 60, (durMs / 1000) % 60) else "",
                                durationMs = durMs,
                                thumbnailUrl = art,
                                fallbackPreviewUrl = preview,
                                provider = "itunes"
                            )
                        )
                    }
                }
            }
        }
        return out
    }

    private fun searchPiped(query: String): List<OnlineTrackResult> {
        val hosts = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.r4fo.com"
        )
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        for (host in hosts) {
            val list = runCatching {
                val req = Request.Builder()
                    .url("$host/search?q=$encoded&filter=music_songs")
                    .header("User-Agent", "VibeMusic/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val arr = json.optJSONArray("items") ?: return@runCatching emptyList()
                    val out = mutableListOf<OnlineTrackResult>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val urlPath = obj.optString("url")
                        val vid = urlPath.substringAfter("v=", "").substringBefore("&")
                        val title = obj.optString("title")
                        if (vid.isBlank() || title.isBlank()) {
                            // skip invalid item
                        } else {
                            val artist = obj.optString("uploaderName").ifBlank { "Unknown" }
                            val durSec = obj.optLong("duration", 0L)
                            val thumb = obj.optString("thumbnail")
                            out.add(
                                OnlineTrackResult(
                                    videoId = vid,
                                    title = title,
                                    artist = artist,
                                    durationText = if (durSec > 0) String.format("%d:%02d", durSec / 60, durSec % 60) else "",
                                    durationMs = durSec * 1000L,
                                    thumbnailUrl = thumb,
                                    provider = "youtube_music"
                                )
                            )
                        }
                    }
                    out
                }
            }.getOrDefault(emptyList())
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    private fun searchYtm(query: String, withSongsFilter: Boolean): List<OnlineTrackResult> {
        val bodyJson = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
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

        val request = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            val raw = response.body?.string().orEmpty()
            val results = parseYtmResponse(raw)
            if (results.isEmpty() && withSongsFilter) {
                return searchYtm(query, withSongsFilter = false)
            }
            return results
        }
    }

    private fun searchRegularYouTube(query: String): List<OnlineTrackResult> {
        val bodyJson = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20241201.00.00")
                    put("hl", "ru")
                    put("gl", "US")
                })
            })
            put("query", query)
        }
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val raw = response.body?.string().orEmpty()
            return parseRegularYouTubeResponse(raw)
        }
    }

    suspend fun searchMusicVideos(artist: String, title: String, trackDurationMs: Long = 0L): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        val cleanArtist = TrackMetadataCleaner.normalizeUnicode(artist.substringBefore(","))
            .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .trim()
        val cleanTitle = TrackMetadataCleaner.normalizeUnicode(title)
            .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .trim()
        val queries = listOfNotNull(
            "$cleanArtist $cleanTitle official music video".takeIf { it.isNotBlank() },
            "$cleanArtist $cleanTitle клип".takeIf { it.isNotBlank() },
            "$cleanArtist $cleanTitle music video".takeIf { it.isNotBlank() }
        )

        val collected = coroutineScope {
            queries.map { q ->
                async {
                    withTimeoutOrNull(5000L) {
                        runCatching { searchRegularYouTube(q) }.getOrDefault(emptyList())
                    }.orEmpty()
                }
            }.awaitAll().flatten().toMutableList()
        }
        if (collected.isEmpty()) {
            val piped = withTimeoutOrNull(4000L) {
                runCatching { searchPiped("$cleanArtist $cleanTitle official video") }.getOrDefault(emptyList())
            }.orEmpty()
            collected.addAll(piped)
        }

        val filtered = collected
            .distinctBy { it.videoId }
            .mapNotNull { item ->
                if (item.videoId.isBlank() || item.videoId.startsWith("sc_") || item.videoId.startsWith("itunes_")) return@mapNotNull null
                val clipScore = MusicVideoResolver.scoreClipMatch(
                    trackArtist = artist,
                    trackTitle = title,
                    trackDurationMs = trackDurationMs,
                    videoTitle = item.title,
                    videoAuthor = item.artist,
                    videoDurationMs = item.durationMs,
                    isPreviewClip = false
                ) ?: return@mapNotNull null
                clipScore to item
            }
            .sortedByDescending { it.first }
            .take(4)

        filtered.forEachIndexed { idx, (clipScore, item) ->
            Log.i("MusicVideo", "YT[$idx] score=$clipScore id=${item.videoId} artist='${item.artist}' title='${item.title}' dur='${item.durationText}'")
        }
        filtered.map { it.second }
    }

    private data class InnertubeClient(
        val name: String,
        val version: String,
        val userAgent: String,
        val contextExtras: Map<String, Any>
    )

    private val innertubeClients = listOf(
        InnertubeClient(
            name = "IOS_PRODUCER",
            version = "0.147.945",
            userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            contextExtras = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "18.3.2.22D82"
            )
        ),
        InnertubeClient(
            name = "IOS",
            version = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            contextExtras = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "18.3.2.22D82"
            )
        ),
        InnertubeClient(
            name = "ANDROID_VR",
            version = "1.61.48",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            contextExtras = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "androidSdkVersion" to 32,
                "osName" to "Android",
                "osVersion" to "12L"
            )
        ),
        InnertubeClient(
            name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            version = "2.0",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
            contextExtras = mapOf(
                "thirdParty" to JSONObject().put("embedUrl", "https://www.youtube.com")
            )
        )
    )

    private fun buildInnertubePlayerRequest(videoId: String, clientConfig: InnertubeClient): Request {
        val clientJson = JSONObject().apply {
            put("clientName", clientConfig.name)
            put("clientVersion", clientConfig.version)
            put("hl", "ru")
            put("gl", "US")
            put("userAgent", clientConfig.userAgent)
            clientConfig.contextExtras.forEach { (key, value) ->
                if (key != "thirdParty") put(key, value)
            }
        }
        val bodyJson = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", clientJson)
                clientConfig.contextExtras["thirdParty"]?.let { put("thirdParty", it) }
            })
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        return Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", clientConfig.userAgent)
            .header("Content-Type", "application/json")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
            .header("Origin", "https://www.youtube.com")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    private fun fetchInnertubeStreamingData(videoId: String, clientConfig: InnertubeClient): JSONObject? {
        return try {
            client.newCall(buildInnertubePlayerRequest(videoId, clientConfig)).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("MusicVideo", "Innertube ${clientConfig.name} HTTP ${resp.code} for $videoId")
                    return null
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
                val reason = json.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
                val streamingData = json.optJSONObject("streamingData")
                if (streamingData == null) {
                    Log.w("MusicVideo", "Innertube ${clientConfig.name} no streamingData for $videoId status=$status reason=$reason")
                }
                streamingData
            }
        } catch (t: Throwable) {
            Log.w("MusicVideo", "Innertube ${clientConfig.name} request failed for $videoId: ${t.message}")
            null
        }
    }

    private fun queryInnertubeAudioCandidates(
        videoId: String,
        clientConfig: InnertubeClient,
        allowOpusAudio: Boolean = false
    ): List<ResolvedVideoStream> {
        val streamingData = fetchInnertubeStreamingData(videoId, clientConfig) ?: return emptyList()
        val scored = mutableListOf<Pair<Int, ResolvedVideoStream>>()
        val adaptive = streamingData.optJSONArray("adaptiveFormats")
        if (adaptive != null) {
            for (i in 0 until adaptive.length()) {
                val fmt = adaptive.optJSONObject(i) ?: continue
                val mime = fmt.optString("mimeType")
                val url = fmt.optString("url")
                val bitrate = fmt.optInt("bitrate", fmt.optInt("averageBitrate", 0))
                val score = (if (allowOpusAudio) {
                    StreamCandidatePolicy.scorePlaybackAudioCandidate(mime, url, bitrate)
                } else {
                    StreamCandidatePolicy.scoreAudioCandidate(mime, url, bitrate)
                }) ?: continue
                scored += score to ResolvedVideoStream(
                    url = url,
                    isHls = false,
                    userAgent = clientConfig.userAgent,
                    mimeType = mime,
                    bitrate = bitrate,
                    clientName = clientConfig.name
                )
            }
        }
        if (scored.isEmpty()) {
            val muxed = streamingData.optJSONArray("formats")
            if (muxed != null) {
                for (i in 0 until muxed.length()) {
                    val fmt = muxed.optJSONObject(i) ?: continue
                    val mime = fmt.optString("mimeType")
                    val url = fmt.optString("url")
                    val height = fmt.optInt("height", 0)
                    val score = StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, url, height) ?: continue
                    scored += score to ResolvedVideoStream(
                        url = url,
                        isHls = false,
                        userAgent = clientConfig.userAgent,
                        mimeType = mime,
                        bitrate = fmt.optInt("bitrate", 0),
                        clientName = clientConfig.name
                    )
                }
            }
        }
        if (scored.isEmpty()) {
            val hlsUrl = streamingData.optString("hlsManifestUrl")
            if (hlsUrl.startsWith("http")) {
                scored += 1 to ResolvedVideoStream(
                    url = hlsUrl,
                    isHls = true,
                    userAgent = clientConfig.userAgent,
                    mimeType = "application/vnd.apple.mpegurl",
                    clientName = clientConfig.name
                )
            }
        }
        return scored.sortedByDescending { it.first }.map { it.second }.distinctBy { it.url }
    }

    suspend fun resolvePlayableAudioStreams(
        videoId: String,
        maxStreams: Int = 1,
        forceRefresh: Boolean = false,
        allowOpusAudio: Boolean = false
    ): List<ResolvedVideoStream> = withContext(Dispatchers.IO) {
        val limit = maxStreams.coerceAtLeast(1)
        val cache = if (allowOpusAudio) resolvedPlaybackAudioCache else resolvedAudioCache
        if (!forceRefresh) {
            cache.get(videoId)?.takeIf { it.isNotEmpty() }?.let {
                return@withContext it.take(limit)
            }
            if (allowOpusAudio) {
                resolvedAudioCache.get(videoId)?.takeIf { it.isNotEmpty() }?.let {
                    return@withContext it.take(limit)
                }
            }
        } else {
            cache.remove(videoId)
            if (allowOpusAudio) resolvedAudioCache.remove(videoId)
        }
        val out = mutableListOf<ResolvedVideoStream>()
        val seen = mutableSetOf<String>()
        for (clientConfig in innertubeClients) {
            val candidates = queryInnertubeAudioCandidates(videoId, clientConfig, allowOpusAudio)
            for (cand in candidates) {
                if (out.size >= limit) break
                if (!seen.add(cand.url)) continue
                val okPrimary = cand.isHls || probeVideoStreamPlayable(cand.url, cand.userAgent)
                val okFallbackUa = !okPrimary && cand.userAgent != StreamHttpConfig.USER_AGENT &&
                    probeVideoStreamPlayable(cand.url, StreamHttpConfig.USER_AGENT)
                if (okPrimary || okFallbackUa) {
                    val chosen = if (okFallbackUa) cand.copy(userAgent = StreamHttpConfig.USER_AGENT) else cand
                    StreamHttpConfig.registerStreamUserAgent(chosen.url, chosen.userAgent)
                    Log.i(
                        "MusicVideo",
                        "Audio stream ${chosen.clientName} mime=${chosen.mimeType} bitrate=${chosen.bitrate} for $videoId"
                    )
                    out += chosen
                } else {
                    Log.w("MusicVideo", "Rejected audio candidate ${cand.clientName} for $videoId")
                }
            }
            if (out.size >= limit) break
        }
        // A force-refresh requested for download fallback should keep filling the list
        // across clients instead of stopping after the first playable URL.
        if (out.size < limit) {
            val piped = withTimeoutOrNull(3500L) { resolveAudioStreamsPiped(videoId) }.orEmpty()
            for (cand in piped) {
                if (out.size >= limit) break
                if (!seen.add(cand.url)) continue
                if (probeVideoStreamPlayable(cand.url, cand.userAgent)) {
                    StreamHttpConfig.registerStreamUserAgent(cand.url, cand.userAgent)
                    out += cand
                }
            }
        }
        if (out.isNotEmpty()) cache.put(videoId, out.toList())
        out
    }

    /** Resolve the next queue item in the background so playback can reuse its short-lived URL. */
    suspend fun prefetchAudioStream(videoId: String) {
        if (!Regex("^[A-Za-z0-9_-]{11}$").matches(videoId)) return
        if (resolvedAudioCache.get(videoId).isNullOrEmpty()) {
            resolvePlayableAudioStreams(videoId, maxStreams = 1)
        }
    }

    suspend fun resolveVideoStreamFast(videoId: String): ResolvedVideoStream? = withContext(Dispatchers.IO) {
        for (clientConfig in innertubeClients) {
            val res = queryInnertubeVideoStream(videoId, clientConfig)
            if (res != null) return@withContext res
        }
        withTimeoutOrNull(3500L) { resolveVideoStreamPiped(videoId) }
    }

    private fun queryInnertubeVideoStream(videoId: String, clientConfig: InnertubeClient): ResolvedVideoStream? {
        val streamingData = fetchInnertubeStreamingData(videoId, clientConfig) ?: return null

        val adaptiveScored = mutableListOf<Pair<Int, String>>()
        val adaptive = streamingData.optJSONArray("adaptiveFormats")
        if (adaptive != null) {
            for (i in 0 until adaptive.length()) {
                val fmt = adaptive.optJSONObject(i) ?: continue
                val mime = fmt.optString("mimeType")
                val url = fmt.optString("url")
                val height = fmt.optInt("height", 0)
                val score = StreamCandidatePolicy.scoreAdaptiveVideoCandidate(mime, url, height) ?: continue
                adaptiveScored += score to url
            }
        }
        val bestAdaptive = adaptiveScored.sortedByDescending { it.first }.map { it.second to false }.take(2)

        val muxedScored = mutableListOf<Pair<Int, String>>()
        val muxed = streamingData.optJSONArray("formats")
        if (muxed != null) {
            for (i in 0 until muxed.length()) {
                val fmt = muxed.optJSONObject(i) ?: continue
                val mime = fmt.optString("mimeType")
                val url = fmt.optString("url")
                val height = fmt.optInt("height", 0)
                val score = StreamCandidatePolicy.scoreMuxedVideoCandidate(mime, url, height) ?: continue
                muxedScored += score to url
            }
        }
        val bestMuxed = muxedScored.sortedByDescending { it.first }.map { it.second to false }.take(2)

        val hlsUrl = streamingData.optString("hlsManifestUrl")
        val hlsPair = if (hlsUrl.startsWith("http")) listOf(hlsUrl to true) else emptyList()

        val orderedCandidates = (bestAdaptive + bestMuxed + hlsPair)
            .distinctBy { it.first }
            .take(4)

        for ((streamUrl, isHls) in orderedCandidates) {
            if (probeVideoStreamPlayable(streamUrl, StreamHttpConfig.USER_AGENT)) {
                StreamHttpConfig.registerStreamUserAgent(streamUrl, StreamHttpConfig.USER_AGENT)
                Log.i("MusicVideo", "Innertube ${clientConfig.name} playable video stream for $videoId (hls=$isHls)")
                return ResolvedVideoStream(
                    url = streamUrl,
                    isHls = isHls,
                    userAgent = StreamHttpConfig.USER_AGENT,
                    clientName = clientConfig.name
                )
            }
        }
        return null
    }

    private suspend fun resolveVideoStreamPiped(videoId: String): ResolvedVideoStream? = coroutineScope {
        val hosts = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.r4fo.com"
        )
        val results = hosts.map { host ->
            async {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val req = Request.Builder()
                            .url("$host/streams/$videoId")
                            .header("User-Agent", StreamHttpConfig.USER_AGENT)
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@runCatching null
                            val json = JSONObject(resp.body?.string().orEmpty())
                            val videos = json.optJSONArray("videoStreams") ?: return@runCatching null
                            var bestUrl: String? = null
                            var bestScore = -1
                            for (i in 0 until videos.length()) {
                                val s = videos.optJSONObject(i) ?: continue
                                val u = s.optString("url")
                                val format = s.optString("format")
                                val quality = s.optString("quality").filter { it.isDigit() }.toIntOrNull() ?: 360
                                if (u.startsWith("http") && quality in 144..720) {
                                    val sc = quality + if (format.contains("MPEG_4", true) || format.contains("MP4", true)) 500 else 0
                                    if (sc > bestScore) {
                                        bestScore = sc
                                        bestUrl = u
                                    }
                                }
                            }
                            if (!bestUrl.isNullOrBlank() && probeVideoStreamPlayable(bestUrl, StreamHttpConfig.USER_AGENT)) {
                                ResolvedVideoStream(bestUrl, isHls = StreamCandidatePolicy.isHlsUrl(bestUrl), userAgent = StreamHttpConfig.USER_AGENT)
                            } else null
                        }
                    }.getOrNull()
                }
            }
        }.awaitAll()
        results.firstOrNull { it != null }
    }

    private suspend fun resolveAudioStreamsPiped(videoId: String): List<ResolvedVideoStream> = coroutineScope {
        val hosts = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.r4fo.com"
        )
        val results = hosts.map { host ->
            async {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val req = Request.Builder()
                            .url("$host/streams/$videoId")
                            .header("User-Agent", StreamHttpConfig.USER_AGENT)
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@runCatching emptyList()
                            val json = JSONObject(resp.body?.string().orEmpty())
                            val audioStreams = json.optJSONArray("audioStreams") ?: return@runCatching emptyList()
                            val scored = mutableListOf<Pair<Int, ResolvedVideoStream>>()
                            for (i in 0 until audioStreams.length()) {
                                val s = audioStreams.optJSONObject(i) ?: continue
                                val u = s.optString("url")
                                if (!u.startsWith("http")) continue
                                val br = s.optInt("bitrate", 0)
                                val mime = s.optString("mimeType")
                                val isM4a = mime.contains("mp4", true) ||
                                    s.optString("format").contains("MPEG_4", true) ||
                                    s.optString("format").contains("MP4", true)
                                if (!isM4a) continue
                                val score = br + 500_000
                                scored += score to ResolvedVideoStream(
                                    url = u,
                                    isHls = false,
                                    userAgent = StreamHttpConfig.USER_AGENT,
                                    mimeType = mime,
                                    bitrate = br,
                                    clientName = "PIPED"
                                )
                            }
                            scored.sortedByDescending { it.first }.map { it.second }.take(2)
                        }
                    }.getOrDefault(emptyList())
                } ?: emptyList()
            }
        }.awaitAll()
        results.flatten()
    }

    suspend fun resolveStreamFast(videoId: String): String? =
        resolvePlayableAudioStreams(videoId, maxStreams = 1).firstOrNull()?.url

    private fun parseYtmResponse(raw: String): List<OnlineTrackResult> {
        val root = JSONObject(raw)
        val items = mutableListOf<OnlineTrackResult>()

        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs") ?: return emptyList()

        for (t in 0 until tabs.length()) {
            val sectionList = tabs.optJSONObject(t)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: continue

            for (s in 0 until sectionList.length()) {
                val shelf = sectionList.optJSONObject(s)
                    ?.optJSONObject("musicShelfRenderer") ?: continue
                val contents = shelf.optJSONArray("contents") ?: continue

                for (i in 0 until contents.length()) {
                    val renderer = contents.optJSONObject(i)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseYtmItem(renderer)?.let { items.add(it) }
                }
            }
        }
        return items.distinctBy { it.videoId }
    }

    private fun parseYtmItem(renderer: JSONObject): OnlineTrackResult? {
        val videoId = renderer.optJSONObject("playlistItemData")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        val flexColumns = renderer.optJSONArray("flexColumns") ?: return null
        val title = extractColumnText(flexColumns, 0).ifBlank { return null }
        val metaLine = extractColumnText(flexColumns, 1)

        val parts = metaLine.split("•").map { it.trim() }.filter { it.isNotEmpty() }
        val durationPart = parts.lastOrNull { isDurationToken(it) }.orEmpty()
        val nonDurationParts = parts.filterNot {
            it == durationPart || it.equals("Song", true) || it.equals("Трек", true) ||
                it.equals("Video", true) || it.equals("Видео", true)
        }

        val artist = nonDurationParts.firstOrNull() ?: "Unknown Artist"
        val album = if (nonDurationParts.size > 1) nonDurationParts[1] else ""

        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumbUrl = pickBestThumbnail(thumbnails)

        return OnlineTrackResult(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationText = durationPart,
            durationMs = parseDurationMs(durationPart),
            thumbnailUrl = thumbUrl,
            provider = "youtube_music"
        )
    }

    private fun parseRegularYouTubeResponse(raw: String): List<OnlineTrackResult> {
        val root = JSONObject(raw)
        val items = mutableListOf<OnlineTrackResult>()
        val sections = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnSearchResultsRenderer")
            ?.optJSONObject("primaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return emptyList()

        for (s in 0 until sections.length()) {
            val list = sections.optJSONObject(s)
                ?.optJSONObject("itemSectionRenderer")
                ?.optJSONArray("contents") ?: continue
            for (i in 0 until list.length()) {
                val vr = list.optJSONObject(i)?.optJSONObject("videoRenderer") ?: continue
                val videoId = vr.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                val title = vr.optJSONObject("title")?.optJSONArray("runs")
                    ?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() } ?: continue
                val artist = vr.optJSONObject("ownerText")?.optJSONArray("runs")
                    ?.optJSONObject(0)?.optString("text").orEmpty().ifBlank { "YouTube" }
                val durationText = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
                val durationMs = parseDurationMs(durationText)
                // Skip super long mixes/podcasts (> 20 min) unless needed
                if (durationMs > 20 * 60_000L) continue
                val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                val thumbUrl = pickBestThumbnail(thumbs)

                items.add(
                    OnlineTrackResult(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                        durationText = durationText,
                        durationMs = durationMs,
                        thumbnailUrl = thumbUrl,
                        watchUrl = "https://www.youtube.com/watch?v=$videoId",
                        provider = "youtube"
                    )
                )
            }
        }
        return items
    }

    private fun extractColumnText(flexColumns: JSONArray, index: Int): String {
        val runs = flexColumns.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun pickBestThumbnail(thumbnails: JSONArray?): String {
        if (thumbnails == null || thumbnails.length() == 0) return ""
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val obj = thumbnails.optJSONObject(i) ?: continue
            val url = obj.optString("url")
            val width = obj.optInt("width", 0)
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = url
            }
        }
        return bestUrl.replace(Regex("w\\d+-h\\d+"), "w544-h544")
    }

    private fun isDurationToken(token: String): Boolean {
        return Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$").matches(token.trim())
    }

    private fun parseDurationMs(token: String): Long {
        if (token.isBlank()) return 0L
        val segments = token.split(":").mapNotNull { it.toLongOrNull() }
        return when (segments.size) {
            2 -> (segments[0] * 60 + segments[1]) * 1000L
            3 -> (segments[0] * 3600 + segments[1] * 60 + segments[2]) * 1000L
            else -> 0L
        }
    }
}
