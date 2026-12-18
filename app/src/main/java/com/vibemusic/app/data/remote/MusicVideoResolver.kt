package com.vibemusic.app.data.remote

import android.util.Log
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.optCleanString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class MusicVideoUiState(
    val isLoading: Boolean = false,
    val trackUri: String = "",
    val candidates: List<OnlineTrackResult> = emptyList(),
    val activeIndex: Int = 0,
    val activeVideoUrl: String? = null,
    val activeUserAgent: String? = null,
    val fallbackYoutubeVideoId: String? = null,
    val activeVideoTitle: String = "",
    val isHls: Boolean = false,
    val error: String? = null
)

class MusicVideoResolver(
    private val searchClient: YouTubeMusicSearchClient,
    private val downloader: TrackDownloader
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val chromeUa =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val candidateCache = object : LinkedHashMap<String, List<OnlineTrackResult>>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<OnlineTrackResult>>?): Boolean = size > 40
    }

    private val streamCache = object : LinkedHashMap<String, ResolvedVideoStream>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedVideoStream>?): Boolean = size > 40
    }

    suspend fun resolveForTrack(track: TrackEntity, candidateIndex: Int = 0): MusicVideoUiState = coroutineScope {
        val trackKey = track.uri
        val candidates = synchronized(candidateCache) { candidateCache[trackKey] } ?: run {
            val appleDeferred = async {
                withTimeoutOrNull(5500L) {
                    searchItunesMusicVideos(track.artist, track.title)
                }.orEmpty()
            }
            val rutubeDeferred = async {
                withTimeoutOrNull(6500L) {
                    searchRutubeMusicVideos(track.artist, track.title, track.durationMs)
                }.orEmpty()
            }
            val ytDeferred = async {
                withTimeoutOrNull(6000L) {
                    searchClient.searchMusicVideos(track.artist, track.title, track.durationMs)
                }.orEmpty()
            }

            val appleMvs = appleDeferred.await()
            val rtMvs = rtMvsDeferredOrAwait(rutubeDeferred.await())
            val ytMvs = ytDeferred.await()

            val finalCandidates = (rtMvs.take(3) + ytMvs.take(2) + appleMvs.take(2)).distinctBy { it.videoId }
            Log.i(
                "MusicVideo",
                "Track='${track.artist} - ${track.title}' candidates=${finalCandidates.size} (rt=${rtMvs.size}, yt=${ytMvs.size}, apple=${appleMvs.size})"
            )
            if (finalCandidates.isNotEmpty()) {
                synchronized(candidateCache) { candidateCache[trackKey] = finalCandidates }
            }
            finalCandidates
        }

        if (candidates.isEmpty()) {
            return@coroutineScope MusicVideoUiState(
                isLoading = false,
                trackUri = track.uri,
                error = "Официальный клип к этому треку не найден"
            )
        }

        val startIdx = candidateIndex.mod(candidates.size)
        val maxAttempts = minOf(candidates.size, 3)

        for (offset in 0 until maxAttempts) {
            val idx = (startIdx + offset) % candidates.size
            val cand = candidates[idx]

            // 1. Apple Music Video direct .m4v (~0.3s, zero blocks)
            if (cand.videoId.startsWith("itunes_mv_") && cand.fallbackPreviewUrl.startsWith("http")) {
                return@coroutineScope MusicVideoUiState(
                    isLoading = false,
                    trackUri = track.uri,
                    candidates = candidates,
                    activeIndex = idx,
                    activeVideoUrl = cand.fallbackPreviewUrl,
                    activeUserAgent = "VibeMusic/1.0",
                    fallbackYoutubeVideoId = null,
                    activeVideoTitle = cand.title,
                    isHls = false,
                    error = null
                )
            }

            // 2. RuTube direct multi-bitrate HLS .m3u8 (~0.8s, works in RF & over VPN, zero PO-token!)
            if (cand.videoId.startsWith("rt_")) {
                val cached = synchronized(streamCache) { streamCache[cand.videoId] }
                val resolved = cached ?: withTimeoutOrNull(5000L) {
                    resolveRutubeHls(cand.videoId.removePrefix("rt_"))
                }
                if (resolved != null && resolved.url.startsWith("http")) {
                    synchronized(streamCache) { streamCache[cand.videoId] = resolved }
                    return@coroutineScope MusicVideoUiState(
                        isLoading = false,
                        trackUri = track.uri,
                        candidates = candidates,
                        activeIndex = idx,
                        activeVideoUrl = resolved.url,
                        activeUserAgent = resolved.userAgent,
                        fallbackYoutubeVideoId = null,
                        activeVideoTitle = cand.title,
                        isHls = true,
                        error = null
                    )
                }
                Log.w("MusicVideo", "RuTube candidate ${cand.videoId} failed, trying next")
                continue
            }

            // 3. YouTube fast direct HLS/muxed or WebView embed fallback
            val cachedStream = synchronized(streamCache) { streamCache[cand.videoId] }
            val resolved = cachedStream
                ?: withTimeoutOrNull(4500L) { searchClient.resolveVideoStreamFast(cand.videoId) }

            if (resolved != null && resolved.url.startsWith("http")) {
                synchronized(streamCache) { streamCache[cand.videoId] = resolved }
                return@coroutineScope MusicVideoUiState(
                    isLoading = false,
                    trackUri = track.uri,
                    candidates = candidates,
                    activeIndex = idx,
                    activeVideoUrl = resolved.url,
                    activeUserAgent = resolved.userAgent,
                    fallbackYoutubeVideoId = cand.videoId,
                    activeVideoTitle = cand.title,
                    isHls = resolved.isHls,
                    error = null
                )
            }

            Log.i("MusicVideo", "Using YouTube embed WebView player for candidate $idx (${cand.videoId})")
            return@coroutineScope MusicVideoUiState(
                isLoading = false,
                trackUri = track.uri,
                candidates = candidates,
                activeIndex = idx,
                activeVideoUrl = null,
                activeUserAgent = null,
                fallbackYoutubeVideoId = cand.videoId,
                activeVideoTitle = cand.title,
                isHls = false,
                error = null
            )
        }

        MusicVideoUiState(
            isLoading = false,
            trackUri = track.uri,
            candidates = candidates,
            activeIndex = startIdx,
            error = "Не удалось загрузить клип (попробуйте другой вариант)"
        )
    }

    private fun rtMvsDeferredOrAwait(list: List<OnlineTrackResult>): List<OnlineTrackResult> = list

    private suspend fun searchRutubeMusicVideos(
        artist: String,
        title: String,
        trackDurationMs: Long
    ): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        val cleanArtist = TrackMetadataCleaner.normalizeUnicode(artist.substringBefore(",").substringBefore("&"))
            .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\([^)]*\)"""), "").trim()
        val cleanTitle = TrackMetadataCleaner.normalizeUnicode(title)
            .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanArtist.isBlank() && cleanTitle.isBlank()) return@withContext emptyList()

        val primaryQueries = listOfNotNull(
            "$cleanArtist $cleanTitle официальный клип".trim().takeIf { it.isNotBlank() },
            "$cleanArtist $cleanTitle клип".trim().takeIf { it.isNotBlank() }
        )

        val scored = mutableListOf<Pair<Int, OnlineTrackResult>>()

        suspend fun queryRutube(q: String): List<Pair<Int, OnlineTrackResult>> {
            val found = mutableListOf<Pair<Int, OnlineTrackResult>>()
            runCatching {
                val url = "https://rutube.ru/api/search/video/?query=${URLEncoder.encode(q, "UTF-8")}&format=json"
                val req = Request.Builder().url(url).header("User-Agent", chromeUa).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching
                    val results = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@runCatching
                    for (i in 0 until results.length()) {
                        val obj = results.optJSONObject(i) ?: continue
                        val id = obj.optCleanString("id")
                        val rawTitle = obj.optCleanString("title")
                        val durSec = obj.optLong("duration", 0L)
                        if (id.isBlank() || rawTitle.isBlank() || durSec <= 0L) continue

                        val authorName = obj.optJSONObject("author")?.optCleanString("name").orEmpty().ifBlank { "RuTube" }
                        val clipScore = scoreClipMatch(
                            trackArtist = artist,
                            trackTitle = title,
                            trackDurationMs = trackDurationMs,
                            videoTitle = rawTitle,
                            videoAuthor = authorName,
                            videoDurationMs = durSec * 1000L,
                            isPreviewClip = false
                        ) ?: continue

                        val thumb = obj.optCleanString("thumbnail_url")
                        found += clipScore to OnlineTrackResult(
                            videoId = "rt_$id",
                            title = rawTitle,
                            artist = authorName,
                            durationMs = durSec * 1000L,
                            thumbnailUrl = thumb
                        )
                    }
                }
            }
            return found
        }

        val parallelHits = coroutineScope {
            primaryQueries.map { q -> async { queryRutube(q) } }.awaitAll().flatten()
        }
        scored.addAll(parallelHits)

        if (scored.isEmpty()) {
            val fallbackQuery = "$cleanArtist $cleanTitle".trim()
            if (fallbackQuery.isNotBlank()) {
                scored.addAll(queryRutube(fallbackQuery))
            }
        }

        val top = scored
            .sortedByDescending { it.first }
            .distinctBy { it.second.videoId }
            .take(3)
        top.forEachIndexed { idx, (clipScore, item) ->
            Log.i("MusicVideo", "RuTube[$idx] score=$clipScore id=${item.videoId} title='${item.title}' dur=${item.durationMs / 1000}s")
        }
        top.map { it.second }
    }

    private suspend fun resolveRutubeHls(rtId: String): ResolvedVideoStream? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://rutube.ru/api/play/options/$rtId/?format=json&no_404=true"
            val req = Request.Builder().url(url).header("User-Agent", chromeUa).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("MusicVideo", "RuTube play options HTTP ${resp.code} for $rtId")
                    return@runCatching null
                }
                val balancer = JSONObject(resp.body?.string().orEmpty()).optJSONObject("video_balancer")
                    ?: return@runCatching null
                val m3u8 = balancer.optString("m3u8").takeIf { it.startsWith("http") }
                    ?: balancer.optString("default").takeIf { it.startsWith("http") }
                    ?: return@runCatching null
                Log.i("MusicVideo", "RuTube HLS resolved for $rtId")
                ResolvedVideoStream(url = m3u8, isHls = true, userAgent = chromeUa)
            }
        }.getOrNull()
    }

    private suspend fun searchItunesMusicVideos(artist: String, title: String): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        val cleanArtist = TrackMetadataCleaner.normalizeUnicode(artist.substringBefore(","))
            .replace(Regex("""\([^)]*\)"""), "").trim()
        val cleanTitle = TrackMetadataCleaner.normalizeUnicode(title)
            .replace(Regex("""\([^)]*\)"""), "").trim()
        val query = "$cleanArtist $cleanTitle".trim().ifBlank { title }
        val country = if (Regex("[а-яА-ЯёЁ]").containsMatchIn(query)) "ru" else "us"
        val countries = if (country == "ru") listOf("ru", "us") else listOf("us")

        val collected = mutableListOf<Pair<Int, OnlineTrackResult>>()
        val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTitle, cleanArtist)

        for (cc in countries) {
            runCatching {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://itunes.apple.com/search?term=$encoded&entity=musicVideo&limit=6&country=$cc"
                val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@runCatching
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val preview = obj.optCleanString("previewUrl")
                        if (!preview.startsWith("http")) continue
                        val itemTitle = obj.optCleanString("trackName")
                        val itemArtist = obj.optCleanString("artistName")
                        val trackId = obj.optLong("trackId", 0L)
                        if (itemTitle.isBlank() || itemArtist.isBlank()) continue

                        val durMs = obj.optLong("trackTimeMillis", 0L)
                        val score = scoreClipMatch(
                            trackArtist = artist,
                            trackTitle = title,
                            trackDurationMs = 0L,
                            videoTitle = itemTitle,
                            videoAuthor = itemArtist,
                            videoDurationMs = durMs,
                            isPreviewClip = true
                        ) ?: continue

                        val art = obj.optCleanString("artworkUrl100").replace("100x100bb", "500x500bb")
                        collected += score to OnlineTrackResult(
                            videoId = "itunes_mv_$trackId",
                            title = "$itemArtist — $itemTitle (Apple MV)",
                            artist = itemArtist,
                            durationMs = durMs,
                            thumbnailUrl = art,
                            fallbackPreviewUrl = preview
                        )
                    }
                }
            }
            if (collected.isNotEmpty()) break
        }

        collected
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.videoId }
            .take(2)
    }

    companion object {
        private val shortJunkWordRegex = Regex(
            """(?<![a-zа-яё0-9])(gta|amv|амв|edit|эдит|эдиты|shorts|шортс|8d|бит|phonk|реакц\p{L}*|react\p{L}*|стрим\p{L}*|stream\p{L}*|обзор\p{L}*|разбор\p{L}*|кавер\p{L}*|cover)(?![a-zа-яё0-9])""",
            RegexOption.IGNORE_CASE
        )

        private val hardJunkPhrases = listOf(
            "gta 5", "gta v", "beam.ng", "beamng", "minecraft", "майнкрафт", "roblox", "роблокс",
            "fortnite", "standoff", "cs:go", "gameplay", "геймплей", "прохождение",
            "фан клип", "fan video", "fan clip", "машинима", "machinima", "gacha", "гача",
            "tik tok", "tiktok", "remix", "ремикс", "slowed", "sped up", "speed up",
            "reverb", "nightcore", "bass boosted", "bassboost", "бассбуст", "hardstyle",
            "cover", "кавер", "karaoke", "караоке", "минус", "instrumental", "type beat",
            "акапелла", "acapella", "mashup", "мэшап",
            "реакция", "реакции", "реагирует", "reaction", "reactions", "reacts", "reacting",
            "первый раз", "впервые слышит", "впервые слушает", "смотрит клип", "смотрим клип",
            "слушает", "слушаем", "оценка трека", "оценивает", "честная оценка", "мнение",
            "критика", "анализ", "обзор", "разбор", "разбирает", "стрим", "twitch", "твич",
            "нарезка", "нарезки", "дисс", "пародия", "parody", "прикол", "мем", "meme",
            "нейросеть", "нейросети", "ai cover", "ии кавер", "озвучка", "перевод на русский",
            "субтитры", "subtitles", "с текстом", "отрывок", "сцена из", "топ 10", "подборка",
            "акустика", "acoustic", "unplugged", "живьем", "живьём", "#shorts",
            "интервью", "interview", "подкаст", "podcast", "1 час", "1 hour",
            "10 hours", "текст песни", "lyrics", "lyric video", "сниппет", "snippet",
            "тизер", "teaser", "trailer", "трейлер", "official audio", "(audio)", "[audio]",
            "премьера трека", "репетиция", "за кадром", "backstage", "making of",
            "live at", "live performance", "live session", "выступление", "концерт",
            "фестиваль", "vk fest", "вечерний ургант", "полный альбом", "full album",
            "все треки", "сборник", "playlist"
        )

        private fun phoneticKey(raw: String): String {
            return TrackMetadataCleaner.transliterateRuToEn(raw)
                .lowercase()
                .replace("ph", "f")
                .replace("ck", "k")
                .replace("qu", "kv")
                .replace('w', 'v')
                .replace('y', 'i')
                .replace('j', 'i')
                .replace('c', 'k')
                .replace(Regex("[^a-z0-9]+"), "")
                .replace(Regex("(.)\\1+"), "$1")
        }

        fun scoreClipMatch(
            trackArtist: String,
            trackTitle: String,
            trackDurationMs: Long,
            videoTitle: String,
            videoAuthor: String,
            videoDurationMs: Long,
            isPreviewClip: Boolean = false
        ): Int? {
            if (!isPreviewClip && videoDurationMs > 0L && videoDurationMs !in 45_000L..600_000L) {
                return null
            }
            if (!isPreviewClip && trackDurationMs > 45_000L && videoDurationMs > 0L) {
                val minExpectedMs = (trackDurationMs * 0.62).toLong()
                val maxExpectedMs = maxOf(trackDurationMs + 95_000L, (trackDurationMs * 1.65).toLong())
                if (videoDurationMs < minExpectedMs || videoDurationMs > maxExpectedMs) {
                    return null
                }
            }

            val cleanArtist = TrackMetadataCleaner.normalizeUnicode(trackArtist)
                .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\[[^\]]*]"""), "")
                .trim()
            val cleanTitle = TrackMetadataCleaner.normalizeUnicode(trackTitle)
                .replace(Regex("""\([^)]*(feat|ft|prod)[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\[[^\]]*]"""), "")
                .trim()

            val lowAuthor = TrackMetadataCleaner.normalizeUnicode(videoAuthor).trim().lowercase()
            if (lowAuthor.endsWith("- topic") || lowAuthor == "topic") return null

            val lowVideoTitle = TrackMetadataCleaner.normalizeUnicode(videoTitle).lowercase()
            val lowCombined = "$lowVideoTitle $lowAuthor"
            val trackLower = "${cleanArtist.lowercase()} ${cleanTitle.lowercase()}"

            if (hardJunkPhrases.any { phrase -> lowCombined.contains(phrase) && !trackLower.contains(phrase) }) {
                return null
            }
            val shortMatches = shortJunkWordRegex.findAll(lowCombined).map { it.groupValues[1].lowercase() }.toList()
            if (shortMatches.any { tok -> !trackLower.contains(tok) }) {
                return null
            }

            val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTitle, cleanArtist)
            val videoTitleTr = TrackMetadataCleaner.transliterateRuToEn(videoTitle)
            val videoTitleCompact = videoTitleTr.replace(Regex("[^a-z0-9]+"), "")
            val videoTitleWords = videoTitleTr.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }

            val titleTokens = TrackMetadataCleaner.transliterateRuToEn(cleanTitle)
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotBlank() && it !in setOf("feat", "ft", "prod", "by") }

            // Guard digit tokens (e.g. "8" in "ASPHALT 8" or "52")
            val digitTokens = titleTokens.filter { tok -> tok.all { it.isDigit() } }
            if (digitTokens.any { d -> !videoTitleWords.contains(d) && !videoTitleCompact.contains(d) }) {
                return null
            }

            val cleanTitlePhonetic = phoneticKey(cleanTitle)
            val videoTitlePhonetic = phoneticKey(videoTitle)
            val coreMatched = targetCore.length >= 3 &&
                (videoTitleCompact.contains(targetCore) ||
                    (cleanTitlePhonetic.length >= 3 && videoTitlePhonetic.contains(cleanTitlePhonetic)))

            val sigTokens = titleTokens.filter { it.length >= 2 || it.all { ch -> ch.isDigit() } }
            val allTokensMatched = sigTokens.isNotEmpty() && sigTokens.all { tok ->
                val tokPhon = phoneticKey(tok)
                videoTitleWords.any { w ->
                    w == tok || (tok.length >= 4 && tokPhon.length >= 3 && phoneticKey(w) == tokPhon)
                }
            }
            val titleMatched = coreMatched || allTokensMatched
            if (!titleMatched) return null

            val artistTokens = TrackMetadataCleaner.extractArtistTokens(cleanArtist)
            if (artistTokens.isNotEmpty() && !TrackMetadataCleaner.isUnknownOrSpamArtist(cleanArtist)) {
                val combinedWords = (videoTitleWords + TrackMetadataCleaner.transliterateRuToEn(videoAuthor)
                    .split(Regex("[^a-z0-9]+")))
                    .filter { it.isNotBlank() }
                val combinedCompact = TrackMetadataCleaner.transliterateRuToEn("$videoTitle $videoAuthor")
                    .replace(Regex("[^a-z0-9]+"), "")
                val combinedPhonetic = phoneticKey("$videoTitle $videoAuthor")

                val artistMatched = TrackMetadataCleaner.artistsMatch(videoAuthor, cleanArtist) ||
                    artistTokens.any { tok ->
                        val tokPhon = phoneticKey(tok)
                        combinedWords.contains(tok) ||
                            (tok.length >= 4 && (combinedCompact.contains(tok) || (tokPhon.length >= 3 && combinedPhonetic.contains(tokPhon))))
                    }
                if (!artistMatched) return null
            } else if (targetCore.length < 5) {
                return null
            }

            var score = 200
            if (!isPreviewClip) score += 120

            score += when {
                listOf("official music video", "official video", "официальный клип", "премьера клипа", "официальное видео", "official mv")
                    .any { lowVideoTitle.contains(it) } -> 140
                listOf("видеоклип", "клип", "music video").any { lowVideoTitle.contains(it) } -> 85
                listOf("visualizer", "canvas", "mood video").any { lowVideoTitle.contains(it) } -> 30
                else -> 0
            }

            val officialLabels = listOf("vevo", "gazgolder", "black star", "effective", "melon music", "rndm", "warner", "sony", "universal", "atlantic", "music")
            if (TrackMetadataCleaner.artistsMatch(videoAuthor, cleanArtist) || officialLabels.any { lowAuthor.contains(it) }) {
                score += 65
            }

            if (!isPreviewClip && trackDurationMs > 30_000L && videoDurationMs > 0L) {
                val diffMs = abs(videoDurationMs - trackDurationMs)
                score += when {
                    diffMs <= 12_000L -> 140
                    diffMs <= 30_000L -> 80
                    diffMs <= 60_000L -> 20
                    diffMs > 120_000L -> -110
                    else -> 0
                }
            }
            return score
        }
    }
}
