package com.vibemusic.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ImportedPlaylistData(
    val name: String,
    val queries: List<String>,
    val truncatedAt100: Boolean = false
)

class PlaylistImporter {

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * Supports:
     * 1. Spotify playlist/album/track URL (open.spotify.com/...)
     * 2. YouTube / YouTube Music playlist URL (list=...)
     * 3. Plain text list of tracks (one "Artist - Title" per line)
     */
    suspend fun parseInput(input: String, soundCloudClient: SoundCloudClient? = null): Result<ImportedPlaylistData> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = input.trim()
            require(trimmed.isNotEmpty()) { "Вставьте ссылку на плейлист или список треков" }

            when {
                trimmed.contains("open.spotify.com/", ignoreCase = true) || trimmed.contains("spotify.link/", ignoreCase = true) ->
                    parseSpotifyUrl(trimmed)
                trimmed.contains("music.yandex.", ignoreCase = true) -> parseYandexMusicUrl(trimmed)
                trimmed.contains("soundcloud.com/", ignoreCase = true) && soundCloudClient != null -> {
                    val sc = soundCloudClient.resolvePlaylistSet(trimmed)
                        ?: error("Не удалось открыть плейлист SoundCloud")
                    ImportedPlaylistData(name = sc.first, queries = sc.second)
                }
                trimmed.contains("music.apple.com/", ignoreCase = true) -> parseAppleMusicUrl(trimmed)
                trimmed.contains("youtube.com/", ignoreCase = true) || trimmed.contains("youtu.be/", ignoreCase = true) ->
                    parseYouTubePlaylistUrl(trimmed)
                else -> parseTextList(trimmed)
            }
        }
    }

    private fun parseYandexMusicUrl(url: String): ImportedPlaylistData {
        val m = Regex("""music\.yandex\.[^/]+/users/([^/]+)/playlists/(\d+)""").find(url)
            ?: error("Поддерживаются публичные ссылки вида music.yandex.ru/users/.../playlists/...")
        val owner = m.groupValues[1]
        val kind = m.groupValues[2]
        val apiUrl = "https://api.music.yandex.net/users/$owner/playlists/$kind"
        val req = Request.Builder().url(apiUrl).header("User-Agent", "Mozilla/5.0").build()
        val json = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Плейлист Яндекс Музыки недоступен (HTTP ${resp.code})")
            JSONObject(resp.body?.string().orEmpty())
        }
        val result = json.optJSONObject("result") ?: error("Плейлист не найден")
        val name = result.optString("title").ifBlank { "Импорт из Яндекс Музыки" }
        val tracks = result.optJSONArray("tracks") ?: error("Треки в плейлисте не найдены")
        val queries = mutableListOf<String>()
        for (i in 0 until tracks.length()) {
            val t = tracks.optJSONObject(i)?.optJSONObject("track") ?: continue
            val title = t.optString("title").trim()
            val artist = t.optJSONArray("artists")?.optJSONObject(0)?.optString("name")?.trim().orEmpty()
            if (title.isNotBlank()) {
                queries.add(if (artist.isNotBlank()) "$artist - $title" else title)
            }
        }
        require(queries.isNotEmpty()) { "Плейлист пуст" }
        return ImportedPlaylistData(name = name, queries = queries.distinctBy { it.lowercase().trim() })
    }

    private fun parseAppleMusicUrl(url: String): ImportedPlaylistData {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()
        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Не удалось открыть Apple Music (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
        val titleMatch = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.getOrNull(1)?.substringBefore(" - ")?.trim()
            ?: "Импорт из Apple Music"

        val queries = mutableListOf<String>()
        // Apple Music embeds track JSON-LD or meta music:song tags
        val songMatches = Regex(""""@type":"MusicRecording","name":"([^"]+)".*?"byArtist":\[\{"@type":"MusicGroup","name":"([^"]+)"""").findAll(html)
        for (m in songMatches) {
            val t = m.groupValues[1].trim()
            val a = m.groupValues[2].trim()
            if (t.isNotBlank()) queries.add(if (a.isNotBlank()) "$a - $t" else t)
        }
        require(queries.isNotEmpty()) { "Не удалось прочитать треки из ссылки Apple Music. Попробуйте вставить список треков текстом." }
        return ImportedPlaylistData(name = titleMatch, queries = queries.distinct())
    }

    private fun parseSpotifyUrl(url: String): ImportedPlaylistData {
        var resolvedUrl = Regex("""https?://(?:open\.spotify\.com|spotify\.link)/[^\s]+""", RegexOption.IGNORE_CASE)
            .find(url)?.value ?: url
        if (resolvedUrl.contains("spotify.link/", ignoreCase = true)) {
            val redirectReq = Request.Builder().url(resolvedUrl).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(redirectReq).execute().use { resp ->
                resolvedUrl = resp.request.url.toString()
            }
        }
        val embedUrl = resolvedUrl
            .replace(Regex("open\\.spotify\\.com/intl-[a-z-]+/"), "open.spotify.com/")
            .replace("open.spotify.com/embed/", "open.spotify.com/")
            .replace("open.spotify.com/", "open.spotify.com/embed/")
            .substringBefore("?")

        val req = Request.Builder()
            .url(embedUrl)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Не удалось открыть ссылку Spotify (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }

        // Look for __NEXT_DATA__ JSON inside embed HTML
        val nextDataMatch = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
            .find(html)
            ?.groupValues?.getOrNull(1)
            ?: error("Не удалось прочитать треки из Spotify. Попробуйте скопировать список треков текстом.")

        val root = JSONObject(nextDataMatch)
        val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps")
        if (pageProps?.optInt("status", 200) == 451) {
            error("Spotify вернул 451 (регион РФ). Добавьте VibeMusic в настройки вашего VPN (если включён Split Tunneling) или вставьте список треков текстом.")
        }
        val entity = pageProps
            ?.optJSONObject("state")
            ?.optJSONObject("data")
            ?.optJSONObject("entity")
            ?: error("Плейлист Spotify недоступен или приватный (если вы в РФ — включите VPN)")

        val playlistName = entity.optString("name").ifBlank { "Импорт из Spotify" }
        val trackList = entity.optJSONArray("trackList") ?: error("В плейлисте не найдены треки")

        val queries = mutableListOf<String>()
        for (i in 0 until trackList.length()) {
            val item = trackList.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val artist = item.optString("subtitle").trim()
            if (title.isNotBlank()) {
                queries.add(if (artist.isNotBlank()) "$artist - $title" else title)
            }
        }
        require(queries.isNotEmpty()) { "Треки в плейлисте не найдены" }
        return ImportedPlaylistData(
            name = playlistName,
            queries = queries.distinctBy { it.lowercase().trim() },
            truncatedAt100 = trackList.length() >= 100
        )
    }

    private fun parseYouTubePlaylistUrl(url: String): ImportedPlaylistData {
        val listId = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.getOrNull(1)
            ?: error("В ссылке не найден ID плейлиста (list=...)")

        val playlistUrl = "https://www.youtube.com/playlist?list=$listId"
        val req = Request.Builder()
            .url(playlistUrl)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Не удалось открыть плейлист YouTube (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }

        val titleMatch = Regex("\"title\":\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
        val playlistName = titleMatch?.ifBlank { "Импорт из YouTube" } ?: "Импорт из YouTube"

        // Extract playlistVideoRenderer titles from ytInitialData
        val jsonStr = Regex("var ytInitialData = (\\{.*?\\});</script>", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.getOrNull(1)
            ?: error("Не удалось разобрать плейлист YouTube")

        val queries = mutableListOf<String>()
        val titleMatches = Regex("\"playlistVideoRenderer\":\\{.*?\"title\":\\{\"runs\":\\[\\{\"text\":\"([^\"]+)\"").findAll(jsonStr)
        for (m in titleMatches) {
            val t = m.groupValues[1].trim()
            if (t.isNotBlank() && !queries.contains(t)) {
                queries.add(t)
            }
        }
        require(queries.isNotEmpty()) { "Не удалось найти треки в плейлисте YouTube (возможно, он приватный)" }
        return ImportedPlaylistData(name = playlistName, queries = queries)
    }

    internal fun parseTextList(text: String): ImportedPlaylistData {
        val cleaned = text.removePrefix("\uFEFF")
        val rawLines = cleaned.lines().map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotEmpty() }
        // Support Exportify / Spotify CSV format ("Track Name", "Artist Name(s)")
        val header = rawLines.firstOrNull().orEmpty()
        if (header.contains("Track Name", ignoreCase = true) && header.contains("Artist", ignoreCase = true)) {
            val cols = parseCsvRow(header).map { it.trim().removePrefix("\uFEFF") }
            val trackIdx = cols.indexOfFirst { it.equals("Track Name", ignoreCase = true) }
            val artistIdx = cols.indexOfFirst { it.contains("Artist", ignoreCase = true) }
            if (trackIdx >= 0 && artistIdx >= 0) {
                val queries = rawLines.drop(1).mapNotNull { line ->
                    val row = parseCsvRow(line)
                    val title = row.getOrNull(trackIdx)?.trim().orEmpty()
                    val artist = row.getOrNull(artistIdx)?.trim().orEmpty()
                    when {
                        title.isNotBlank() && artist.isNotBlank() -> "$artist - $title"
                        title.isNotBlank() -> title
                        else -> null
                    }
                }.distinctBy { it.lowercase().trim() }
                require(queries.isNotEmpty()) { "В CSV не найдены треки" }
                return ImportedPlaylistData(name = "Импорт из CSV", queries = queries)
            }
        }

        val lines = rawLines
            .map { it.replace(Regex("^\\d+[.)]\\s*"), "").trim() }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase().trim() }
        require(lines.isNotEmpty()) { "Список треков пуст" }
        return ImportedPlaylistData(name = "Импорт плейлиста", queries = lines)
    }

    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(c)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }
}
