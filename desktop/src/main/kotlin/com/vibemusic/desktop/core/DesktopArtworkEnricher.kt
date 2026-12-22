package com.vibemusic.desktop.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Finds and caches album artwork for local library tracks missing embedded covers.
 * Uses iTunes Search (RU + US) and Deezer Search with normalized title/artist/duration scoring.
 */
object DesktopArtworkEnricher {
    private val cacheDir: File by lazy {
        File(System.getProperty("user.home"), ".vibemusic/artwork").apply { mkdirs() }
    }
    private val indexFile: File by lazy {
        File(System.getProperty("user.home"), ".vibemusic/artwork-index.json")
    }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val siteAndTagNoiseRegex = Regex(
        """[\(\[]\s*(?:hitmo\.net|mp3party\.net|zaycev\.net|muzmo\.ru|muzofond\.[a-z]+|drivemusic\.[a-z]+|official\s+(?:video|audio|music\s+video|visualizer|lyric\s+video)|lyrics?|visualizer|audio|video|hd|hq|4k|prod\.?\s+[^)\]]+|feat\.?\s+[^)\]]+|ft\.?\s+[^)\]]+|featuring\s+[^)\]]+)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val suffixSiteNoiseRegex = Regex("""\s*(?:hitmo\.net|zaycev\.net|muzmo\.ru|mp3party\.net)\s*$""", RegexOption.IGNORE_CASE)

    @Volatile
    private var cacheMap: MutableMap<String, String>? = null
    private val cacheLock = Any()

    private fun loadCache(): MutableMap<String, String> {
        cacheMap?.let { return it }
        synchronized(cacheLock) {
            cacheMap?.let { return it }
            val loaded = runCatching {
                if (indexFile.isFile) {
                    json.decodeFromString<Map<String, String>>(indexFile.readText(Charsets.UTF_8)).toMutableMap()
                } else mutableMapOf()
            }.getOrDefault(mutableMapOf())
            cacheMap = loaded
            return loaded
        }
    }

    private fun saveCache(map: Map<String, String>) {
        synchronized(cacheLock) {
            runCatching {
                indexFile.parentFile?.mkdirs()
                indexFile.writeText(json.encodeToString(map), Charsets.UTF_8)
            }
        }
    }

    fun cleanQueryPart(raw: String): String =
        raw.replace(siteAndTagNoiseRegex, " ")
            .replace(suffixSiteNoiseRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun cacheKeyFor(track: LocalTrack): String {
        val cleanTitle = cleanQueryPart(track.title)
        val cleanArtist = if (isUnknownArtist(track.artist)) "" else cleanQueryPart(track.artist)
        return DesktopStatsAggregator.canonicalTrackKey(cleanTitle, cleanArtist)
    }

    private fun isUnknownArtist(artist: String): Boolean {
        val low = artist.trim().lowercase()
        return low.isBlank() ||
            low.contains("неизвестный") ||
            low == "unknown" ||
            low == "unknown artist"
    }

    fun cachedCoverFor(track: LocalTrack): String? {
        if (!track.artworkPath.isNullOrBlank() && File(track.artworkPath).isFile) return track.artworkPath
        val key = cacheKeyFor(track)
        if (key.isBlank() || key == "|") return null
        val path = synchronized(cacheLock) { loadCache()[key] } ?: return null
        if (path.isBlank()) return null
        return path.takeIf { File(it).isFile }
    }

    suspend fun fetchCoverFor(track: LocalTrack): String? = withContext(Dispatchers.IO) {
        if (!track.artworkPath.isNullOrBlank() && File(track.artworkPath).isFile) return@withContext track.artworkPath
        val key = cacheKeyFor(track)
        if (key.isBlank() || key == "|") return@withContext null

        val cachedEntry = synchronized(cacheLock) { loadCache()[key] }
        if (cachedEntry != null) {
            if (cachedEntry.isNotBlank() && File(cachedEntry).isFile) return@withContext cachedEntry
            if (cachedEntry.isBlank()) return@withContext null
        }

        val cleanTitle = cleanQueryPart(track.title)
        val hasArtist = !isUnknownArtist(track.artist)
        val cleanArtist = if (hasArtist) cleanQueryPart(track.artist) else ""
        val primaryArtist = if (hasArtist) {
            DesktopStatsAggregator.splitArtists(cleanArtist, cleanTitle).firstOrNull() ?: cleanArtist
        } else ""
        val query = listOf(primaryArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (query.length < 2) return@withContext null

        val candidates = mutableListOf<ArtworkCandidate>()
        candidates += queryItunes(query, "ru")
        if (candidates.size < 4) candidates += queryItunes(query, "us")
        candidates += queryDeezer(query)

        val scored = candidates.mapNotNull { cand ->
            val score = scoreCandidate(cand, cleanTitle, primaryArtist.takeIf { it.isNotBlank() }, track.durationMs)
            if (score >= (if (hasArtist || track.durationMs <= 0L) 35 else 65)) cand to score else null
        }.maxByOrNull { it.second }?.first

        if (scored == null || scored.artworkUrl.isBlank()) {
            synchronized(cacheLock) {
                val map = loadCache()
                map[key] = ""
                saveCache(map)
            }
            return@withContext null
        }

        val outFile = File(cacheDir, "enrich_${md5(key.toByteArray())}.jpg")
        val saved = downloadImage(scored.artworkUrl, outFile)
        synchronized(cacheLock) {
            val map = loadCache()
            map[key] = saved.orEmpty()
            saveCache(map)
        }
        saved
    }

    private data class ArtworkCandidate(
        val title: String,
        val artist: String,
        val durationMs: Long,
        val artworkUrl: String
    )

    private fun scoreCandidate(
        cand: ArtworkCandidate,
        targetTitle: String,
        targetArtist: String?,
        targetDurationMs: Long
    ): Int {
        var score = 0
        val normTarget = DesktopStatsAggregator.cleanTitleForKey(targetTitle, targetArtist.orEmpty())
        val normCand = DesktopStatsAggregator.cleanTitleForKey(cand.title, cand.artist)
        when {
            normCand.isNotBlank() && normCand == normTarget -> score += 60
            normCand.isNotBlank() && normTarget.isNotBlank() &&
                (normCand.contains(normTarget) || normTarget.contains(normCand)) -> score += 35
            else -> {
                val tWords = normTarget.split(" ").filter { it.length >= 2 }.toSet()
                val cWords = normCand.split(" ").filter { it.length >= 2 }.toSet()
                val overlap = tWords.intersect(cWords).size
                if (tWords.isNotEmpty() && overlap > 0) score += (25 * overlap) / tWords.size
                else score -= 35
            }
        }
        if (targetArtist != null) {
            val targetKey = DesktopStatsAggregator.normalizeArtistKey(targetArtist)
            val candKeys = DesktopStatsAggregator.splitArtists(cand.artist, cand.title)
                .map(DesktopStatsAggregator::normalizeArtistKey)
                .toSet()
            score += if (targetKey in candKeys) 55 else -35
        }
        if (targetDurationMs > 0L && cand.durationMs > 0L) {
            val diff = abs(targetDurationMs - cand.durationMs)
            score += when {
                diff <= 3_000L -> 70
                diff <= 8_000L -> 40
                diff <= 15_000L -> 15
                diff > 25_000L -> if (targetArtist == null) -80 else -40
                else -> -15
            }
        }
        return score
    }

    private fun queryItunes(query: String, country: String): List<ArtworkCandidate> = runCatching {
        val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=6&country=$country"
        val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return@runCatching emptyList()
            results.mapNotNull { el ->
                val obj = el.jsonObject
                val rawArt = obj["artworkUrl100"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (rawArt.isBlank()) return@mapNotNull null
                val hiArt = rawArt.replace(Regex("""\d+x\d+bb"""), "600x600bb")
                ArtworkCandidate(
                    title = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                    artworkUrl = hiArt
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun queryDeezer(query: String): List<ArtworkCandidate> = runCatching {
        val url = "https://api.deezer.com/search?q=${URLEncoder.encode(query, "UTF-8")}&limit=5"
        val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val body = resp.body?.string().orEmpty()
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return@runCatching emptyList()
            data.mapNotNull { el ->
                val obj = el.jsonObject
                val album = obj["album"]?.jsonObject
                val art = album?.get("cover_big")?.jsonPrimitive?.contentOrNull
                    ?: album?.get("cover_medium")?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val artistName = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val durSec = obj["duration"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                ArtworkCandidate(
                    title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artist = artistName,
                    durationMs = durSec * 1000L,
                    artworkUrl = art
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun downloadImage(url: String, target: File): String? = runCatching {
        if (target.isFile && target.length() > 1024L) return@runCatching target.absolutePath
        val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val bytes = resp.body?.bytes() ?: return@runCatching null
            if (bytes.size < 1024) return@runCatching null
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            target.absolutePath
        }
    }.getOrNull()

    private fun md5(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
}
