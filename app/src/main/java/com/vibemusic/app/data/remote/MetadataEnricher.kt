package com.vibemusic.app.data.remote

import android.content.Context
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.optCleanString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class EnrichedMetadata(
    val artist: String?,
    val album: String?,
    val artworkUri: String?
)

private data class MetadataCandidate(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String,
    val sourceWeight: Int
)

class MetadataEnricher(
    private val context: Context,
    private val ytmClient: YouTubeMusicSearchClient
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun enrichTrack(
        trackId: Long,
        title: String,
        artist: String,
        durationMs: Long = 0L
    ): EnrichedMetadata? = withContext(Dispatchers.IO) {
        val hasArtist = artist.isNotBlank() &&
            !artist.equals("Неизвестный исполнитель", ignoreCase = true) &&
            !artist.equals("Unknown Artist", ignoreCase = true)

        val query = if (hasArtist) "$artist $title" else title
        if (query.isBlank()) return@withContext null

        val candidates = mutableListOf<MetadataCandidate>()

        // 1. YouTube Music (best for Russian rap, phonk, slowed/speed-up, SoundCloud-style tracks)
        ytmClient.searchSongs(query).getOrNull()?.take(6)?.forEach { r ->
            candidates.add(
                MetadataCandidate(
                    title = r.title,
                    artist = r.artist,
                    album = r.album,
                    durationMs = r.durationMs,
                    artworkUrl = r.thumbnailUrl,
                    sourceWeight = 10
                )
            )
        }

        // 2. Deezer (top 5)
        queryDeezer(query).forEach { candidates.add(it) }

        // 3. iTunes RU + US (top 8 each — crucial for Russian & global releases)
        queryItunes(query, "ru").forEach { candidates.add(it) }
        queryItunes(query, "us").forEach { candidates.add(it) }

        if (candidates.isEmpty()) return@withContext null

        val best = candidates.maxByOrNull { c ->
            scoreCandidate(c, title, if (hasArtist) artist else null, durationMs)
        } ?: return@withContext null

        val bestScore = scoreCandidate(best, title, if (hasArtist) artist else null, durationMs)
        val minRequired = if (hasArtist || durationMs <= 0L) 35 else 65
        if (bestScore < minRequired) return@withContext null

        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val coverFile = File(coversDir, "meta_${trackId}.jpg")
        val localCoverUri = if (best.artworkUrl.isNotBlank()) {
            downloadImage(best.artworkUrl, coverFile)
        } else null

        EnrichedMetadata(
            artist = best.artist.takeIf { it.isNotBlank() },
            album = best.album.takeIf { it.isNotBlank() },
            artworkUri = localCoverUri
        )
    }

    private fun scoreCandidate(
        c: MetadataCandidate,
        targetTitle: String,
        targetArtist: String?,
        targetDurationMs: Long
    ): Int {
        var score = c.sourceWeight
        val normTarget = norm(targetTitle)
        val normCand = norm(c.title)

        when {
            normCand == normTarget -> score += 60
            normCand.contains(normTarget) || normTarget.contains(normCand) -> score += 35
            else -> {
                val tWords = normTarget.split(" ").filter { it.length >= 2 }.toSet()
                val cWords = normCand.split(" ").filter { it.length >= 2 }.toSet()
                val overlap = tWords.intersect(cWords).size
                if (tWords.isNotEmpty() && overlap > 0) {
                    score += (25 * overlap) / tWords.size
                } else {
                    score -= 30
                }
            }
        }

        if (targetArtist != null) {
            if (TrackMetadataCleaner.artistsMatch(targetArtist, c.artist)) {
                score += 55
            } else {
                score -= 35
            }
        }

        if (TrackMetadataCleaner.isUnknownOrSpamArtist(c.artist)) {
            score -= 60
        }

        if (targetDurationMs > 0L && c.durationMs > 0L) {
            val diff = abs(targetDurationMs - c.durationMs)
            score += when {
                diff <= 2_500L -> 75
                diff <= 6_000L -> 45
                diff <= 12_000L -> 15
                diff > 20_000L -> if (targetArtist == null) -90 else -45
                else -> -25
            }
        }

        return score
    }

    private fun norm(s: String): String = s.lowercase()
        .replace(Regex("[^a-zа-яё0-9\\s]+", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun queryItunes(query: String, country: String = "ru"): List<MetadataCandidate> {
        return runCatching {
            val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(query, "UTF-8")}&entity=song&limit=8&country=$country"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("results") ?: return emptyList()
                val out = mutableListOf<MetadataCandidate>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optCleanString("trackName").takeIf { it.isNotBlank() } ?: continue
                    val artist = item.optCleanString("artistName").takeIf { it.isNotBlank() } ?: continue
                    val album = item.optCleanString("collectionName")
                    val dur = item.optLong("trackTimeMillis", 0L)
                    val art100 = item.optCleanString("artworkUrl100")
                    val art600 = art100.replace("100x100bb", "600x600bb")
                    out.add(MetadataCandidate(title, artist, album, dur, art600, sourceWeight = 12))
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun queryDeezer(query: String): List<MetadataCandidate> {
        return runCatching {
            val url = "https://api.deezer.com/search?q=${URLEncoder.encode(query, "UTF-8")}&limit=5"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("data") ?: return emptyList()
                val out = mutableListOf<MetadataCandidate>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title").takeIf { it.isNotBlank() } ?: continue
                    val artist = item.optJSONObject("artist")?.optString("name")?.takeIf { it.isNotBlank() } ?: continue
                    val albumObj = item.optJSONObject("album")
                    val album = albumObj?.optString("title").orEmpty()
                    val dur = item.optLong("duration", 0L) * 1000L
                    val art = albumObj?.optString("cover_big")?.takeIf { it.isNotBlank() }
                        ?: albumObj?.optString("cover_medium").orEmpty()
                    out.add(MetadataCandidate(title, artist, album, dur, art, sourceWeight = 8))
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun downloadImage(url: String, dest: File): String? {
        return runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.isEmpty()) return null
                dest.writeBytes(bytes)
                dest.toURI().toString()
            }
        }.getOrNull()
    }
}
