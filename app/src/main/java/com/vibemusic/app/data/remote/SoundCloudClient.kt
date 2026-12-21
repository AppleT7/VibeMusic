package com.vibemusic.app.data.remote

import android.util.Log
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.optCleanString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SoundCloudClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val mutex = Mutex()
    @Volatile
    private var cachedClientId: String = FALLBACK_CLIENT_ID

    suspend fun getClientId(): String = cachedClientId

    private suspend fun refreshClientId(failedCid: String): String = mutex.withLock {
        if (cachedClientId != failedCid) return@withLock cachedClientId
        val found = fetchClientIdFromWeb() ?: FALLBACK_CLIENT_ID
        cachedClientId = found
        found
    }

    private fun fetchClientIdFromWeb(): String? {
        return runCatching {
            val htmlReq = Request.Builder()
                .url("https://soundcloud.com")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build()
            val html = client.newCall(htmlReq).execute().use { it.body?.string().orEmpty() }
            val scriptUrls = Regex("""src="(https://a-v2\.sndcdn\.com/assets/[^"]+\.js)"""").findAll(html)
                .map { it.groupValues[1] }
                .toList()
                .reversed()

            for (jsUrl in scriptUrls.take(4)) {
                val js = runCatching {
                    client.newCall(Request.Builder().url(jsUrl).build()).execute().use { it.body?.string().orEmpty() }
                }.getOrDefault("")
                val match = Regex("""client_id\s*:\s*"([a-zA-Z0-9]{32})"""").find(js)
                if (match != null) {
                    return@runCatching match.groupValues[1]
                }
            }
            null
        }.getOrNull()
    }

    suspend fun searchTracks(query: String, limit: Int = 20): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        var cid = getClientId()
        repeat(2) { attempt ->
            val result = runCatching {
                val url = "https://api-v2.soundcloud.com/search/tracks?q=${URLEncoder.encode(query, "UTF-8")}&client_id=$cid&limit=$limit"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        return@runCatching null
                    }
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val collection = JSONObject(resp.body?.string().orEmpty()).optJSONArray("collection")
                        ?: return@runCatching emptyList()
                    val batchKnownArtistTokens = mutableSetOf<String>()
                    for (i in 0 until collection.length()) {
                        val item = collection.optJSONObject(i) ?: continue
                        val rawTitle = item.optCleanString("title")
                        val pubArtist = item.optJSONObject("publisher_metadata")?.optCleanString("artist").orEmpty()
                        val uploader = item.optJSONObject("user")?.optCleanString("username").orEmpty()
                        if (pubArtist.isNotBlank() && !TrackMetadataCleaner.isUnknownOrSpamArtist(pubArtist)) {
                            batchKnownArtistTokens.addAll(TrackMetadataCleaner.extractArtistTokens(pubArtist))
                        } else if (rawTitle.isNotBlank() &&
                            rawTitle.indexOfAny(charArrayOf('-', '—', '–')) < 0 &&
                            !TrackMetadataCleaner.isUnknownOrSpamArtist(uploader)
                        ) {
                            batchKnownArtistTokens.addAll(TrackMetadataCleaner.extractArtistTokens(uploader))
                        }
                    }
                    val out = mutableListOf<OnlineTrackResult>()
                    for (i in 0 until collection.length()) {
                        val item = collection.optJSONObject(i) ?: continue
                        parseTrackJson(item, batchKnownArtistTokens)?.let { out.add(it) }
                    }
                    out
                }
            }.onFailure {
                Log.e("SoundCloudClient", "searchTracks failed for '$query'", it)
            }.getOrNull()

            if (result != null) return@withContext result
            if (attempt == 0) {
                cid = refreshClientId(cid)
            }
        }
        emptyList()
    }

    suspend fun fetchTrackById(trackId: Long): OnlineTrackResult? = withContext(Dispatchers.IO) {
        if (trackId <= 0L) return@withContext null
        val cid = getClientId()
        runCatching {
            val req = Request.Builder()
                .url("https://api-v2.soundcloud.com/tracks/$trackId?client_id=$cid")
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                parseTrackJson(JSONObject(body))
            }
        }.onFailure {
            Log.e("SoundCloudClient", "fetchTrackById failed for $trackId", it)
        }.getOrNull()
    }

    private fun parseTrackJson(item: JSONObject, knownArtistTokens: Set<String> = emptySet()): OnlineTrackResult? {
        val id = item.optLong("id", 0L)
        if (id <= 0L) return null
        val rawTitle = item.optCleanString("title")
        if (rawTitle.isBlank()) return null
        val pubArtist = item.optJSONObject("publisher_metadata")?.optCleanString("artist").orEmpty()
        val uploader = item.optJSONObject("user")?.optCleanString("username").orEmpty().ifBlank { "SoundCloud" }
        val effectiveArtist = pubArtist.ifBlank { uploader }

        val (title, artist) = TrackMetadataCleaner.cleanTitleAndArtist(rawTitle, effectiveArtist, knownArtistTokens)
        val durationMs = item.optLong("duration", 0L)
        val fullDurationMs = item.optLong("full_duration", durationMs)
        val policy = item.optCleanString("policy")
        val monetization = item.optCleanString("monetization_model")
        if (policy.equals("SNIP", ignoreCase = true) ||
            monetization.equals("SUB_HIGH_TIER", ignoreCase = true) ||
            (durationMs > 0L && fullDurationMs > durationMs + 15_000L)
        ) return null

        val art = item.optCleanString("artwork_url")
            .ifBlank { item.optJSONObject("user")?.optCleanString("avatar_url").orEmpty() }
            .replace("-large.", "-t500x500.")
        val permalink = item.optCleanString("permalink_url")

        val transcodings = item.optJSONObject("media")?.optJSONArray("transcodings")
        val orderedUrls = mutableListOf<String>()
        val hlsAac = mutableListOf<String>()
        val hlsMp3 = mutableListOf<String>()
        val progressive = mutableListOf<String>()

        if (transcodings != null) {
            for (t in 0 until transcodings.length()) {
                val tr = transcodings.optJSONObject(t) ?: continue
                if (tr.optBoolean("snipped", false)) continue
                val protocol = tr.optJSONObject("format")?.optString("protocol").orEmpty()
                val mime = tr.optJSONObject("format")?.optString("mime_type").orEmpty()
                val trUrl = tr.optString("url")
                if (trUrl.isBlank() || trUrl.contains("/preview/", ignoreCase = true)) continue
                when {
                    protocol == "hls" && mime.contains("mp4") -> hlsAac.add(trUrl)
                    protocol == "hls" -> hlsMp3.add(trUrl)
                    protocol == "progressive" -> progressive.add(trUrl)
                }
            }
        }
        orderedUrls.addAll(hlsAac)
        orderedUrls.addAll(hlsMp3)
        orderedUrls.addAll(progressive)
        if (orderedUrls.isEmpty()) return null

        return OnlineTrackResult(
            videoId = "sc_$id",
            title = title,
            artist = artist,
            durationText = if (durationMs > 0) String.format("%d:%02d", (durationMs / 1000) / 60, (durationMs / 1000) % 60) else "",
            durationMs = durationMs,
            thumbnailUrl = art,
            watchUrl = permalink,
            fallbackPreviewUrl = orderedUrls.joinToString("|"),
            provider = "soundcloud"
        )
    }

    suspend fun resolveStreamUrl(transcodingsJoined: String): String? = withContext(Dispatchers.IO) {
        if (transcodingsJoined.isBlank()) return@withContext null
        val cid = getClientId()
        val candidates = transcodingsJoined.split("|").filter { it.isNotBlank() }

        for (trUrl in candidates) {
            val resolved = runCatching {
                val sep = if (trUrl.contains("?")) "&" else "?"
                val req = Request.Builder()
                    .url("${trUrl}${sep}client_id=$cid")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val streamUrl = JSONObject(resp.body?.string().orEmpty()).optString("url")
                    if (streamUrl.isBlank()) return@runCatching null
                    // Skip DRM-encrypted SoundCloud streams (/cbcs/, /cenc/) that ExoPlayer cannot play
                    if (streamUrl.contains("/cbcs/", ignoreCase = true) ||
                        streamUrl.contains("/cenc/", ignoreCase = true)
                    ) {
                        return@runCatching null
                    }
                    // HLS playlists don't need an extra Range probe round-trip
                    if (streamUrl.contains(".m3u8") || streamUrl.contains("/playlist")) {
                        return@runCatching streamUrl
                    }
                    // Verify progressive stream URL does not 404
                    val probeReq = Request.Builder()
                        .url(streamUrl)
                        .header("User-Agent", StreamHttpConfig.USER_AGENT)
                        .header("Range", "bytes=0-255")
                        .build()
                    client.newCall(probeReq).execute().use { probeResp ->
                        if (probeResp.isSuccessful || probeResp.code == 206) streamUrl else null
                    }
                }
            }.getOrNull()
            if (!resolved.isNullOrBlank()) return@withContext resolved
        }
        null
    }

    suspend fun resolvePlaylistSet(setUrl: String): Pair<String, List<String>>? = withContext(Dispatchers.IO) {
        val cid = getClientId()
        runCatching {
            val url = "https://api-v2.soundcloud.com/resolve?url=${URLEncoder.encode(setUrl, "UTF-8")}&client_id=$cid"
            val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val json = JSONObject(resp.body?.string().orEmpty())
                val name = json.optString("title").ifBlank { "Импорт из SoundCloud" }
                val tracksArr = json.optJSONArray("tracks") ?: return@runCatching null
                val queries = mutableListOf<String>()
                for (i in 0 until tracksArr.length()) {
                    val t = tracksArr.optJSONObject(i) ?: continue
                    val title = t.optString("title").trim()
                    val artist = t.optJSONObject("user")?.optString("username")?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        queries.add(if (artist.isNotBlank()) "$artist - $title" else title)
                    }
                }
                if (queries.isEmpty()) null else (name to queries)
            }
        }.getOrNull()
    }

    companion object {
        private const val FALLBACK_CLIENT_ID = "7TU25ksePHAUljYcNwlDpH2HcSuW6ILQ"
    }
}
