package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.optCleanString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SyncedLyricLine(
    val timeMs: Long,
    val text: String
)

class LyricsClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanTitle = title
                .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
                .trim()
            val cleanArtist = artist
                .takeIf { !it.equals("Неизвестный исполнитель", ignoreCase = true) && !it.equals("Unknown Artist", ignoreCase = true) }
                ?.trim()
                .orEmpty()

            if (cleanArtist.isNotBlank()) {
                val url = "https://lrclib.net/api/get?artist_name=${enc(cleanArtist)}&track_name=${enc(cleanTitle)}"
                val direct = querySingle(url)
                if (!direct.isNullOrBlank()) return@runCatching direct
            }

            val q = if (cleanArtist.isNotBlank()) "$cleanArtist $cleanTitle" else cleanTitle
            val searchUrl = "https://lrclib.net/api/search?q=${enc(q)}"
            val req = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "VibeMusic/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optCleanString("syncedLyrics").takeIf { it.isNotBlank() }
                    if (synced != null) return@runCatching synced
                    val plain = obj.optCleanString("plainLyrics").takeIf { it.isNotBlank() }
                    if (plain != null) return@runCatching plain
                }
                error("Текст песни не найден")
            }
        }
    }

    private fun querySingle(url: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "VibeMusic/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val obj = JSONObject(resp.body?.string().orEmpty())
                obj.optCleanString("syncedLyrics").takeIf { it.isNotBlank() }
                    ?: obj.optCleanString("plainLyrics").takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    suspend fun translateLinesToRussian(lines: List<String>): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (lines.isEmpty()) return@runCatching emptyList()
            val out = MutableList(lines.size) { "" }
            // Batch lines in chunks of 18 separated by newline so line alignment is preserved
            val chunkSize = 18
            for (start in lines.indices step chunkSize) {
                val end = minOf(start + chunkSize, lines.size)
                val joined = lines.subList(start, end).joinToString("\n")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ru&dt=t&q=${enc(joined)}"
                val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
                val translatedJoined = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Translate HTTP ${resp.code}")
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    val sentences = arr.optJSONArray(0) ?: return@use joined
                    buildString {
                        for (i in 0 until sentences.length()) {
                            append(sentences.optJSONArray(i)?.optString(0).orEmpty())
                        }
                    }
                }
                val split = translatedJoined.split("\n")
                for (offset in 0 until (end - start)) {
                    out[start + offset] = split.getOrNull(offset)?.trim().orEmpty()
                }
            }
            out
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        private val LRC_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]\s*(.*)""")

        fun parseSyncedLines(raw: String): List<SyncedLyricLine> {
            val out = mutableListOf<SyncedLyricLine>()
            raw.lines().forEach { line ->
                val match = LRC_REGEX.matchEntire(line.trim()) ?: return@forEach
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = match.groupValues[3]
                val msPart = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isNotBlank()) {
                    out.add(SyncedLyricLine(timeMs = (min * 60 + sec) * 1000L + msPart, text = text))
                }
            }
            return out.sortedBy { it.timeMs }
        }
    }
}
