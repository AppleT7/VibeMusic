package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.ChartEntry
import com.vibemusic.desktop.core.OnlineTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ChartsClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val regionCodes = mapOf(
        "Мир" to "us",
        "РФ" to "ru",
        "США" to "us",
        "Великобритания" to "gb",
        "Германия" to "de",
        "Казахстан" to "kz"
    )

    suspend fun fetchYandexChart(region: String = "РФ"): Result<List<ChartEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("https://api.music.yandex.net/landing3/chart")
            val tracks = json.parseToJsonElement(body).jsonObject["result"]
                ?.jsonObject?.get("chart")?.jsonObject?.get("tracks")?.jsonArray
                ?: error("Пустой чарт Яндекс Музыки")
            tracks.mapIndexedNotNull { idx, el ->
                val entry = runCatching { el.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
                val track = entry["track"]?.jsonObject ?: return@mapIndexedNotNull null
                val title = track["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val artists = track["artists"]?.jsonArray?.mapNotNull {
                    runCatching { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim() }.getOrNull()
                }?.filter { it.isNotBlank() }.orEmpty()
                if (title.isBlank() || artists.isEmpty()) return@mapIndexedNotNull null
                val rank = entry["chart"]?.jsonObject?.get("position")?.jsonPrimitive?.longOrNull?.toInt()
                    ?.takeIf { it > 0 } ?: (idx + 1)
                val cover = track["coverUri"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.isNotBlank() }?.let { "https://" + it.replace("%%", "400x400") }
                val trackId = track["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val albumId = track["albums"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
                val pageUrl = if (trackId.isNotBlank() && albumId.isNotBlank()) {
                    "https://music.yandex.ru/album/$albumId/track/$trackId"
                } else {
                    "https://music.yandex.ru/search?text=" + URLEncoder.encode("${artists.first()} $title", "UTF-8")
                }
                ChartEntry(
                    rank = rank,
                    title = title,
                    artist = artists.joinToString(", "),
                    artworkUrl = cover,
                    source = "Яндекс Музыка",
                    region = region,
                    provider = "yandex",
                    providerTrackId = trackId.ifBlank { null },
                    webpageUrl = pageUrl
                )
            }
        }
    }

    suspend fun fetchCharts(region: String): Result<List<ChartEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val code = regionCodes[region] ?: "us"
            // Primary: iTunes RSS (same CORS-friendly public feed as PWA/mobile).
            val itunes = runCatching { fetchItunesRss(code, region) }.getOrDefault(emptyList())
            if (itunes.isNotEmpty()) return@runCatching itunes
            fetchAppleMarketing(code, region)
        }
    }

    private fun fetchItunesRss(code: String, region: String): List<ChartEntry> {
        val body = get("https://itunes.apple.com/$code/rss/topsongs/limit=50/json")
        val feed = json.parseToJsonElement(body).jsonObject["feed"]?.jsonObject ?: error("Пустой ответ чарта")
        val entries = feed["entry"]?.let { el ->
            runCatching { el.jsonArray }.getOrElse { listOf(el) }
        } ?: error("Пустой список чарта")
        return entries.mapIndexedNotNull { idx, el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val name = o["im:name"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull.orEmpty()
            val artist = o["im:artist"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.isBlank() || artist.isBlank()) return@mapIndexedNotNull null
            val images = o["im:image"]?.let { img ->
                runCatching { img.jsonArray }.getOrElse { listOf(img) }
            } ?: emptyList()
            val art = images.lastOrNull()?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
                ?.replace(Regex("""/\d+x\d+bb\.(png|jpg|jpeg|webp)$"""), "/400x400bb.$1")
            val links = o["link"]?.let { l ->
                runCatching { l.jsonArray }.getOrElse { listOf(l) }
            } ?: emptyList()
            val rawItunesId = o["id"]?.jsonObject
                ?.get("attributes")?.jsonObject
                ?.get("im:id")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.toLongOrNull()?.let { id -> id > 0L } == true }
            val preview = links.firstNotNullOfOrNull { link ->
                val at = link.jsonObject["attributes"]?.jsonObject ?: return@firstNotNullOfOrNull null
                val href = at["href"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val type = at["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                href.takeIf {
                    it.isNotBlank() && (type.startsWith("audio/") || Regex("""\.(m4a|mp3|aac)(\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(it))
                }
            }
            ChartEntry(
                rank = idx + 1,
                title = name,
                artist = artist,
                artworkUrl = art,
                previewUrl = preview,
                source = "iTunes Charts",
                region = region,
                provider = rawItunesId?.let { "itunes" },
                providerTrackId = rawItunesId
            )
        }
    }

    private fun fetchAppleMarketing(code: String, region: String): List<ChartEntry> {
        val body = get("https://rss.applemarketingtools.com/api/v2/$code/music/most-played/50/songs.json")
        val results = json.parseToJsonElement(body).jsonObject["feed"]
            ?.jsonObject?.get("results")?.jsonArray ?: error("Пустой ответ чарта")
        return results.mapIndexedNotNull { idx, el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val artist = o["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val art = o["artworkUrl100"]?.jsonPrimitive?.contentOrNull
                ?.replace("100x100", "400x400")
            if (name.isBlank() || artist.isBlank()) return@mapIndexedNotNull null
            val appleId = o["id"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.matches(Regex("^[A-Za-z0-9._-]{1,512}$")) }
            ChartEntry(
                rank = idx + 1,
                title = name,
                artist = artist,
                artworkUrl = art,
                source = "Apple Music RSS",
                region = region,
                provider = appleId?.let { "apple_music" },
                providerTrackId = appleId
            )
        }
    }

    suspend fun searchItunes(query: String): Result<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val term = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://itunes.apple.com/search?term=$term&media=music&entity=song&limit=25"
            val body = get(url)
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
                ?: return@runCatching emptyList()
            results.mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val preview = o["previewUrl"]?.jsonPrimitive?.contentOrNull
                val rawTrackId = o["trackId"]?.jsonPrimitive?.contentOrNull
                val stableTrackId = rawTrackId?.takeIf { it.toLongOrNull()?.let { id -> id > 0L } == true }
                OnlineTrack(
                    id = "itunes:" + (rawTrackId ?: preview.orEmpty()),
                    title = o["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artist = o["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    album = o["collectionName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artworkUrl = o["artworkUrl100"]?.jsonPrimitive?.contentOrNull?.replace("100x100", "400x400"),
                    streamUrl = preview,
                    durationMs = o["trackTimeMillis"]?.jsonPrimitive?.longOrNull ?: 30000L,
                    source = "iTunes (превью 30с)",
                    webpageUrl = o["trackViewUrl"]?.jsonPrimitive?.contentOrNull,
                    provider = stableTrackId?.let { "itunes" },
                    providerTrackId = stableTrackId
                ).takeIf { it.title.isNotBlank() && it.artist.isNotBlank() }
            }
        }
    }

    private fun get(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VibeMusic/1.0 (desktop)")
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${text.take(160)}")
            return text
        }
    }
}
