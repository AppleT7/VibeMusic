package com.vibemusic.app.data.remote

import android.util.Log
import com.vibemusic.app.data.local.AiTrackDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit

enum class ChartRegion(val label: String) {
    ALL("Мир + РФ"),
    RU("РФ"),
    WORLD("Мир")
}

enum class ChartPlatform(val label: String) {
    ALL("Все площадки"),
    YANDEX("Яндекс Музыка"),
    APPLE("Apple Music"),
    SPOTIFY("Spotify"),
    DEEZER("Deezer"),
    COMMUNITY("Выложенные здесь")
}

data class ChartEntryRaw(
    val sourceName: String,
    val rank: Int,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val playCount: Long = 0L,
    val releaseYear: Int = 0,
    val releaseDate: String = "",
    val genre: String = "",
    val isHoliday: Boolean = false,
    val isAiGenerated: Boolean = false
)

data class AggregatedChartTrack(
    val consensusRank: Int,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val averageRank: Double,
    val sourceCount: Int,
    val sourcesSummary: String,
    val playCount: Long = 0L,
    val releaseYear: Int = 0,
    val releaseDate: String = "",
    val genre: String = "",
    val isHoliday: Boolean = false,
    val isAiGenerated: Boolean = false
)

class ChartsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun fetchAggregatedCharts(
        region: ChartRegion = ChartRegion.ALL,
        platform: ChartPlatform = ChartPlatform.ALL,
        fromDays: Int = 0,
        toDays: Int = 7
    ): Result<List<AggregatedChartTrack>> = withContext(Dispatchers.IO) {
        if (platform == ChartPlatform.COMMUNITY) {
            return@withContext Result.success(emptyList())
        }
        runCatching {
            val allEntries = coroutineScope {
                val tasks = mutableListOf<kotlinx.coroutines.Deferred<List<ChartEntryRaw>>>()

                val includeRu = region == ChartRegion.ALL || region == ChartRegion.RU
                val includeWorld = region == ChartRegion.ALL || region == ChartRegion.WORLD

                val useYandex = platform == ChartPlatform.ALL || platform == ChartPlatform.YANDEX
                val useApple = platform == ChartPlatform.ALL || platform == ChartPlatform.APPLE
                val useSpotify = platform == ChartPlatform.ALL || platform == ChartPlatform.SPOTIFY
                val useDeezer = platform == ChartPlatform.ALL || platform == ChartPlatform.DEEZER

                val maxDays = toDays
                val isHistorical = toDays > 90 || fromDays >= 30

                if (!isHistorical) {
                    if (platform == ChartPlatform.YANDEX || (useYandex && includeRu)) {
                        tasks += async { withTimeoutOrNull(7_500L) { fetchYandexChart() } ?: emptyList() }
                    }

                    if (useApple) {
                        if (includeRu) {
                            tasks += async {
                                withTimeoutOrNull(7_500L) {
                                    if (maxDays <= 14) fetchAppleRss("ru", "most-played", "Apple RU")
                                    else fetchItunesRss("ru", "iTunes RU")
                                } ?: emptyList()
                            }
                        }
                        if (includeWorld) {
                            tasks += async {
                                withTimeoutOrNull(7_500L) {
                                    if (maxDays <= 14) fetchAppleRss("us", "most-played", "Apple US")
                                    else fetchItunesRss("us", "iTunes US")
                                } ?: emptyList()
                            }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchAppleRss("gb", "most-played", "Apple UK") } ?: emptyList() }
                        }
                    }

                    if (useSpotify) {
                        if (includeWorld) {
                            tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPublicCharts() } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("global", "Spotify Мир") } ?: emptyList() }
                            when {
                                maxDays <= 3 -> tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZEVXbMDoHDwVN2tF", "Spotify Top 50") } ?: emptyList() }
                                maxDays <= 21 -> tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZEVXbLiRSasKsGH9", "Spotify Viral") } ?: emptyList() }
                                else -> tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZF1DX4JAvHpjipBk", "Spotify New") } ?: emptyList() }
                            }
                        }
                        if (includeRu) {
                            // CIS countries where Russian-speaking Spotify audience concentrates (since RU is restricted)
                            tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("kz", "Spotify СНГ (KZ)") } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("by", "Spotify СНГ (BY)") } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("ua", "Spotify СНГ (UA)") } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZEVXbM472oKxfKzS", "Spotify Казахстан") } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZEVXbIYfjSLbWr4V", "Spotify Беларусь") } ?: emptyList() }
                        }
                    }

                    if (useDeezer) {
                        if (includeWorld || platform == ChartPlatform.DEEZER) {
                            tasks += async { withTimeoutOrNull(7_500L) { fetchDeezerChart(index = 0) } ?: emptyList() }
                            tasks += async { withTimeoutOrNull(7_500L) { fetchDeezerChart(index = 100) } ?: emptyList() }
                        }
                        if (includeRu) {
                            tasks += async { withTimeoutOrNull(7_500L) { fetchDeezerPlaylist("1116189381", "Deezer Top") } ?: emptyList() }
                        }
                    }
                } else {
                    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                    val startYear = (currentYear - (toDays / 365)).coerceAtLeast(2010)
                    val endYear = (currentYear - (fromDays / 365)).coerceIn(startYear, currentYear)

                    if (includeRu && (useYandex || useApple || platform == ChartPlatform.ALL)) {
                        tasks += async { withTimeoutOrNull(7_500L) { fetchHistoricalHits("ru", startYear, endYear, "Топ РФ $startYear–$endYear") } ?: emptyList() }
                    }
                    if (includeWorld && (useApple || useSpotify || useDeezer || platform == ChartPlatform.ALL)) {
                        tasks += async { withTimeoutOrNull(7_500L) { fetchHistoricalHits("us", startYear, endYear, "Топ Мир $startYear–$endYear") } ?: emptyList() }
                    }
                    if (useSpotify && includeWorld) {
                        tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZF1DXcBWIGoYBM5M", "Spotify Hits") } ?: emptyList() }
                        tasks += async { withTimeoutOrNull(7_500L) { fetchSpotifyPlaylist("37i9dQZF1DX5Ejj0EkURtP", "Spotify 2010s") } ?: emptyList() }
                    }
                    if (useSpotify && includeRu) {
                        tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("kz", "Spotify СНГ (KZ)") } ?: emptyList() }
                        tasks += async { withTimeoutOrNull(7_500L) { fetchKworbSpotifyChart("by", "Spotify СНГ (BY)") } ?: emptyList() }
                    }
                }

                tasks.flatMap { it.await() }.ifEmpty {
                    if (platform == ChartPlatform.ALL || platform == ChartPlatform.APPLE) {
                        val fallbackCountry = if (region == ChartRegion.RU) "ru" else "us"
                        fetchItunesRss(fallbackCountry, "iTunes ${fallbackCountry.uppercase()}")
                    } else emptyList()
                }
            }

            // Enrich standalone Spotify charts (Kworb entries have blank covers/year/genre) using lightweight metadata lookup
            val enrichedEntries = if (platform == ChartPlatform.SPOTIFY && allEntries.any { it.artworkUrl.isBlank() }) {
                val metaPool = coroutineScope {
                    val m1 = async { if (platform == ChartPlatform.YANDEX || region != ChartRegion.WORLD) fetchYandexChart() else emptyList() }
                    val m2 = async { if (region != ChartRegion.WORLD) fetchAppleRss("ru", "most-played", "Apple RU") else fetchAppleRss("us", "most-played", "Apple US") }
                    val m3 = async { if (region != ChartRegion.RU) fetchDeezerChart(0) else emptyList() }
                    m1.await() + m2.await() + m3.await()
                }
                val metaByTitle = metaPool.groupBy { norm(it.title) }
                allEntries.map { entry ->
                    if (entry.artworkUrl.isNotBlank() && entry.releaseYear > 0 && entry.genre.isNotBlank()) entry
                    else {
                        val match = metaByTitle[norm(entry.title)]?.firstOrNull { m ->
                            norm(m.artist).startsWith(norm(entry.artist).take(5)) ||
                                norm(entry.artist).startsWith(norm(m.artist).take(5))
                        } ?: metaByTitle[norm(entry.title)]?.firstOrNull()
                        if (match != null) {
                            entry.copy(
                                artworkUrl = entry.artworkUrl.ifBlank { match.artworkUrl },
                                releaseYear = if (entry.releaseYear > 0) entry.releaseYear else match.releaseYear,
                                releaseDate = entry.releaseDate.ifBlank { match.releaseDate },
                                genre = entry.genre.ifBlank { match.genre },
                                isHoliday = entry.isHoliday || match.isHoliday
                            )
                        } else entry
                    }
                }
            } else {
                allEntries
            }

            Log.i("ChartsClient", "Fetched ${enrichedEntries.size} raw chart entries for region=$region platform=$platform")

            if (enrichedEntries.isEmpty()) {
                val hint = when (platform) {
                    ChartPlatform.SPOTIFY -> if (region == ChartRegion.RU) {
                        "Чарты Spotify СНГ (KZ/BY/UA) временно недоступны в вашей сети (проверьте интернет или VPN)"
                    } else {
                        "Spotify недоступен без VPN (ошибка 451)"
                    }
                    ChartPlatform.DEEZER -> "Deezer временно недоступен в вашей сети"
                    ChartPlatform.YANDEX -> if (region == ChartRegion.WORLD) "У Яндекс Музыки чарт доступен только для РФ" else "Не удалось загрузить Яндекс Музыку"
                    else -> "Не удалось загрузить чарты (проверьте интернет)"
                }
                error(hint)
            }

            val grouped = mutableMapOf<String, MutableList<ChartEntryRaw>>()
            for (entry in enrichedEntries) {
                val key = "${norm(entry.title)}|${norm(entry.artist).take(12)}"
                val existingKey = grouped.keys.firstOrNull { k ->
                    val (kt, ka) = k.split("|", limit = 2)
                    kt == norm(entry.title) && (ka.isBlank() || norm(entry.artist).startsWith(ka) || ka.startsWith(norm(entry.artist).take(6)))
                } ?: key
                grouped.getOrPut(existingKey) { mutableListOf() }.add(entry)
            }

            grouped.values.map { list ->
                val bestEntry = list.firstOrNull { it.artworkUrl.isNotBlank() } ?: list.first()
                val avgRank = list.map { it.rank }.average()
                val score = list.sumOf { (120 - it.rank).coerceAtLeast(1) } + (list.size - 1) * 45
                val summary = list.distinctBy { it.sourceName }
                    .sortedBy { it.rank }
                    .joinToString(" • ") { "${it.sourceName} #${it.rank}" }
                val maxPlayCount = list.maxOfOrNull { it.playCount } ?: 0L
                val bestYear = list.mapNotNull { it.releaseYear.takeIf { y -> y > 0 } }.maxOrNull() ?: 0
                val bestReleaseDate = list.firstOrNull { it.releaseDate.isNotBlank() }?.releaseDate.orEmpty()
                val bestGenre = list.firstOrNull { it.genre.isNotBlank() }?.genre.orEmpty()
                val holiday = list.any { it.isHoliday } || isHolidayTrack(bestEntry.title, bestGenre)
                val aiGen = list.any { it.isAiGenerated } ||
                    AiTrackDetector.isAiTrack(bestEntry.title, bestEntry.artist, extraMeta = bestGenre)
                Pair(
                    score,
                    AggregatedChartTrack(
                        consensusRank = 0,
                        title = bestEntry.title,
                        artist = bestEntry.artist,
                        artworkUrl = bestEntry.artworkUrl,
                        averageRank = avgRank,
                        sourceCount = list.distinctBy { it.sourceName }.size,
                        sourcesSummary = summary,
                        playCount = maxPlayCount,
                        releaseYear = bestYear,
                        releaseDate = bestReleaseDate,
                        genre = bestGenre,
                        isHoliday = holiday,
                        isAiGenerated = aiGen
                    )
                )
            }
                .sortedByDescending { it.first }
                .mapIndexed { idx, (_, item) -> item.copy(consensusRank = idx + 1) }
        }
    }

    private fun fetchYandexChart(): List<ChartEntryRaw> {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.music.yandex.net/landing3/chart")
                .header("User-Agent", "Mozilla/5.0")
                .header("Accept-Language", "ru-RU,ru;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val tracks = root.optJSONObject("result")
                    ?.optJSONObject("chart")
                    ?.optJSONArray("tracks") ?: return emptyList()
                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until tracks.length()) {
                    val item = tracks.optJSONObject(i) ?: continue
                    val chartMeta = item.optJSONObject("chart")
                    val pos = chartMeta?.optInt("position", i + 1) ?: (i + 1)
                    val listeners = chartMeta?.optLong("listeners", 0L) ?: 0L
                    val t = item.optJSONObject("track") ?: continue
                    val title = t.optString("title").trim()
                    val artistsArr = t.optJSONArray("artists")
                    val artist = buildString {
                        if (artistsArr != null) {
                            for (a in 0 until artistsArr.length()) {
                                val name = artistsArr.optJSONObject(a)?.optString("name").orEmpty()
                                if (name.isNotBlank()) {
                                    if (isNotEmpty()) append(", ")
                                    append(name)
                                }
                            }
                        }
                    }.trim()
                    val album0 = t.optJSONArray("albums")?.optJSONObject(0)
                    val releaseDate = album0?.optString("releaseDate").orEmpty().take(10)
                    val releaseYear = album0?.optInt("year", 0)?.takeIf { it > 1900 }
                        ?: releaseDate.take(4).toIntOrNull()
                        ?: 0
                    val genre = mapYandexGenre(album0?.optString("genre").orEmpty())
                    val coverUri = t.optString("coverUri")
                    val art = if (coverUri.isNotBlank()) "https://${coverUri.replace("%%", "400x400")}" else ""
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = "Яндекс",
                                rank = pos,
                                title = title,
                                artist = artist,
                                artworkUrl = art,
                                playCount = listeners,
                                releaseYear = releaseYear,
                                releaseDate = releaseDate,
                                genre = genre,
                                isHoliday = isHolidayTrack(title, genre),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist, extraMeta = genre)
                            )
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchAppleRss(country: String, feedType: String, label: String): List<ChartEntryRaw> {
        val primary = runCatching {
            val url = "https://rss.marketingtools.apple.com/api/v2/$country/music/$feedType/100/songs.json"
            val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val results = root.optJSONObject("feed")?.optJSONArray("results") ?: return@use emptyList()
                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until results.length()) {
                    val obj = results.optJSONObject(i) ?: continue
                    val title = obj.optString("name").trim()
                    val artist = obj.optString("artistName").trim()
                    val art = obj.optString("artworkUrl100").replace("100x100bb", "544x544bb")
                    val releaseDate = obj.optString("releaseDate").trim().take(10)
                    val releaseYear = releaseDate.take(4).toIntOrNull() ?: 0
                    val genresArr = obj.optJSONArray("genres")
                    val genre = buildString {
                        if (genresArr != null) {
                            for (g in 0 until genresArr.length()) {
                                val gName = genresArr.optJSONObject(g)?.optString("name").orEmpty().trim()
                                if (gName.isNotBlank() && !gName.equals("Music", true) && !gName.equals("Музыка", true)) {
                                    append(gName)
                                    break
                                }
                            }
                        }
                    }
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = label,
                                rank = i + 1,
                                title = title,
                                artist = artist,
                                artworkUrl = art,
                                releaseYear = releaseYear,
                                releaseDate = releaseDate,
                                genre = genre,
                                isHoliday = isHolidayTrack(title, genre),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist, extraMeta = genre)
                            )
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
        return primary.ifEmpty { fetchItunesRss(country, label) }
    }

    private fun fetchItunesRss(country: String, label: String): List<ChartEntryRaw> {
        return runCatching {
            val url = "https://itunes.apple.com/$country/rss/topsongs/limit=100/json"
            val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val entries = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("feed")?.optJSONArray("entry") ?: return emptyList()
                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until entries.length()) {
                    val obj = entries.optJSONObject(i) ?: continue
                    val title = obj.optJSONObject("im:name")?.optString("label")?.trim().orEmpty()
                    val artist = obj.optJSONObject("im:artist")?.optString("label")?.trim().orEmpty()
                    val images = obj.optJSONArray("im:image")
                    val art = images?.optJSONObject(images.length() - 1)?.optString("label")
                        ?.replace("170x170bb", "544x544bb").orEmpty()
                    val releaseDate = obj.optJSONObject("im:releaseDate")?.optString("label")?.trim()?.take(10).orEmpty()
                    val releaseYear = releaseDate.take(4).toIntOrNull() ?: 0
                    val genre = obj.optJSONObject("category")?.optJSONObject("attributes")?.optString("term")?.trim().orEmpty()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = label,
                                rank = i + 1,
                                title = title,
                                artist = artist,
                                artworkUrl = art,
                                releaseYear = releaseYear,
                                releaseDate = releaseDate,
                                genre = genre,
                                isHoliday = isHolidayTrack(title, genre),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist, extraMeta = genre)
                            )
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchHistoricalHits(country: String, startYear: Int, endYear: Int, label: String): List<ChartEntryRaw> {
        val queries = if (country == "ru") {
            listOf("хиты $startYear", "лучшее $endYear", "русские хиты", "топ чарт")
        } else {
            listOf("top hits $startYear", "biggest hits $endYear", "pop hits", "billboard hits")
        }
        val out = mutableListOf<ChartEntryRaw>()
        var rank = 1
        for (q in queries) {
            runCatching {
                val url = "https://itunes.apple.com/search?term=${java.net.URLEncoder.encode(q, "UTF-8")}&entity=song&limit=50&country=$country"
                val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@runCatching
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val releaseDate = obj.optString("releaseDate").take(10)
                        val year = releaseDate.take(4).toIntOrNull() ?: continue
                        if (year !in startYear..endYear) continue
                        val title = obj.optString("trackName").trim()
                        val artist = obj.optString("artistName").trim()
                        val genre = obj.optString("primaryGenreName").trim()
                        val art = obj.optString("artworkUrl100").replace("100x100bb", "544x544bb")
                        if (title.isNotBlank() && artist.isNotBlank()) {
                            out.add(
                                ChartEntryRaw(
                                    sourceName = label,
                                    rank = rank++,
                                    title = title,
                                    artist = artist,
                                    artworkUrl = art,
                                    releaseYear = year,
                                    releaseDate = releaseDate,
                                    genre = genre,
                                    isHoliday = isHolidayTrack(title, genre),
                                    isAiGenerated = AiTrackDetector.isAiTrack(title, artist, extraMeta = genre)
                                )
                            )
                        }
                    }
                }
            }
        }
        return out.distinctBy { "${norm(it.title)}|${norm(it.artist)}" }
    }

    private fun fetchSpotifyPublicCharts(): List<ChartEntryRaw> {
        return runCatching {
            val url = "https://charts-spotify-com-service.spotify.com/public/v0/charts"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val root = JSONObject(resp.body?.string().orEmpty())
                val views = root.optJSONArray("chartEntryViewResponses") ?: return emptyList()
                if (views.length() == 0) return emptyList()
                val entries = views.optJSONObject(0)?.optJSONArray("entries") ?: return emptyList()
                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until entries.length()) {
                    val item = entries.optJSONObject(i) ?: continue
                    val entryData = item.optJSONObject("chartEntryData")
                    val rank = entryData?.optInt("currentRank", i + 1) ?: (i + 1)
                    val streams = entryData?.optJSONObject("rankingMetric")?.optString("value")?.toLongOrNull() ?: 0L
                    val tm = item.optJSONObject("trackMetadata") ?: continue
                    val title = tm.optString("trackName").trim()
                    val art = tm.optString("displayImageUri")
                    val releaseDate = tm.optString("releaseDate").trim().take(10)
                    val releaseYear = releaseDate.take(4).toIntOrNull() ?: 0
                    val artistsArr = tm.optJSONArray("artists")
                    val artist = buildString {
                        if (artistsArr != null) {
                            for (a in 0 until artistsArr.length()) {
                                val name = artistsArr.optJSONObject(a)?.optString("name").orEmpty()
                                if (name.isNotBlank()) {
                                    if (isNotEmpty()) append(", ")
                                    append(name)
                                }
                            }
                        }
                    }.trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = "Spotify",
                                rank = rank,
                                title = title,
                                artist = artist,
                                artworkUrl = art,
                                playCount = streams,
                                releaseYear = releaseYear,
                                releaseDate = releaseDate,
                                isHoliday = isHolidayTrack(title, ""),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist)
                            )
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchKworbSpotifyChart(countryCode: String, label: String): List<ChartEntryRaw> {
        return runCatching {
            val url = "https://kworb.net/spotify/country/${countryCode}_daily.html"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("ChartsClient", "Kworb $countryCode HTTP ${resp.code}")
                    return emptyList()
                }
                val html = resp.body?.string().orEmpty()
                val tbody = Regex("""<tbody>(.*?)</tbody>""", RegexOption.DOT_MATCHES_ALL)
                    .find(html)?.groupValues?.getOrNull(1) ?: html
                val rowRegex = Regex("""<tr[^>]*>(.*?)</tr>""", RegexOption.DOT_MATCHES_ALL)
                val cellRegex = Regex("""<td[^>]*>(.*?)</td>""", RegexOption.DOT_MATCHES_ALL)
                val linkRegex = Regex("""<a[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                val tagStripRegex = Regex("""<[^>]+>""")

                val out = mutableListOf<ChartEntryRaw>()
                for (rowMatch in rowRegex.findAll(tbody)) {
                    if (out.size >= 100) break
                    val cells = cellRegex.findAll(rowMatch.groupValues[1]).map { it.groupValues[1] }.toList()
                    if (cells.size < 7) continue
                    val rank = cells[0].replace(tagStripRegex, "").trim().toIntOrNull() ?: (out.size + 1)
                    val links = linkRegex.findAll(cells[2]).map { unescapeHtml(it.groupValues[1].trim()) }.toList()
                    val artist = links.getOrNull(0).orEmpty().trim()
                    val title = links.getOrNull(1).orEmpty().trim()
                    val dailyStreams = cells[6].replace(tagStripRegex, "").replace(",", "").trim().toLongOrNull() ?: 0L
                    val totalStreams = cells.getOrNull(8)?.replace(tagStripRegex, "")?.replace(",", "")?.trim()?.toLongOrNull() ?: 0L
                    val streams = if (dailyStreams > 0L) dailyStreams else totalStreams
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = label,
                                rank = rank,
                                title = title,
                                artist = artist,
                                artworkUrl = "",
                                playCount = streams,
                                isHoliday = isHolidayTrack(title, ""),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist)
                            )
                        )
                    }
                }
                Log.i("ChartsClient", "Kworb $countryCode parsed=${out.size}")
                out
            }
        }.getOrElse { e ->
            Log.w("ChartsClient", "Kworb $countryCode failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchSpotifyPlaylist(playlistId: String, label: String): List<ChartEntryRaw> {
        return runCatching {
            val url = "https://open.spotify.com/embed/playlist/$playlistId"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                val jsonStr = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
                    .find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
                val root = JSONObject(jsonStr)
                val pageProps = root.optJSONObject("props")?.optJSONObject("pageProps")
                if (pageProps?.optInt("status", 200) == 451) return emptyList()
                val trackList = pageProps
                    ?.optJSONObject("state")
                    ?.optJSONObject("data")
                    ?.optJSONObject("entity")
                    ?.optJSONArray("trackList") ?: return emptyList()

                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until minOf(trackList.length(), 100)) {
                    val item = trackList.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val artist = item.optString("subtitle").trim()
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = label,
                                rank = i + 1,
                                title = title,
                                artist = artist,
                                artworkUrl = "",
                                isHoliday = isHolidayTrack(title, ""),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist)
                            )
                        )
                    }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchDeezerChart(index: Int = 0): List<ChartEntryRaw> {
        val urls = if (index == 0) {
            listOf(
                "https://api.deezer.com/chart/0/tracks?limit=100&index=0",
                "https://api.deezer.com/chart/0?limit=100",
                "https://api.deezer.com/playlist/3155776842/tracks?limit=100"
            )
        } else {
            listOf("https://api.deezer.com/chart/0/tracks?limit=100&index=$index")
        }
        for (url in urls) {
            val out = parseDeezerTrackListUrl(url, "Deezer", startOffset = index)
            if (out.isNotEmpty()) return out
        }
        return emptyList()
    }

    private fun fetchDeezerPlaylist(playlistId: String, label: String): List<ChartEntryRaw> {
        val out = parseDeezerTrackListUrl("https://api.deezer.com/playlist/$playlistId/tracks?limit=100", label, startOffset = 0)
        return if (out.isNotEmpty()) out else parseDeezerTrackListUrl("https://api.deezer.com/chart/0?limit=100", label, startOffset = 0)
    }

    private fun parseDeezerTrackListUrl(url: String, label: String, startOffset: Int): List<ChartEntryRaw> {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("ChartsClient", "Deezer HTTP ${resp.code} for $url")
                    return@runCatching emptyList()
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                if (root.has("error")) {
                    Log.w("ChartsClient", "Deezer API error for $url: ${root.opt("error")}")
                    return@runCatching emptyList()
                }
                // /chart/0 returns root.tracks.data, whereas /chart/0/tracks & /playlist/{id}/tracks return root.data!
                val arr = root.optJSONObject("tracks")?.optJSONArray("data")
                    ?: root.optJSONArray("data")
                    ?: return@runCatching emptyList()
                val out = mutableListOf<ChartEntryRaw>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    val artist = item.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                    val album = item.optJSONObject("album")
                    val art = album?.optString("cover_big").orEmpty()
                        .ifBlank { album?.optString("cover_medium").orEmpty() }
                    val rankMetric = item.optLong("rank", 0L)
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            ChartEntryRaw(
                                sourceName = label,
                                rank = startOffset + i + 1,
                                title = title,
                                artist = artist,
                                artworkUrl = art,
                                playCount = rankMetric,
                                isHoliday = isHolidayTrack(title, ""),
                                isAiGenerated = AiTrackDetector.isAiTrack(title, artist)
                            )
                        )
                    }
                }
                Log.i("ChartsClient", "Deezer parsed=${out.size} from $url")
                out
            }
        }.getOrElse { e ->
            Log.w("ChartsClient", "Deezer failed for $url: ${e.message}")
            emptyList()
        }
    }

    private fun mapYandexGenre(raw: String): String = when (raw.lowercase()) {
        "rusrap", "rap", "hiphop" -> "Хип-хоп"
        "pop", "ruspop", "kpop" -> "Поп"
        "rock", "rusrock", "alternative", "metal", "indie", "punk" -> "Рок"
        "electronics", "dance", "house", "techno", "edm" -> "Электроника"
        "rnb", "soul" -> "R&B"
        else -> raw.replaceFirstChar { it.uppercase() }
    }

    private fun isHolidayTrack(title: String, genre: String): Boolean {
        val lowGenre = genre.lowercase()
        val holidayGenres = listOf("holiday", "christmas", "праздник", "halloween", "seasonal", "children", "детск", "lullaby")
        if (holidayGenres.any { lowGenre.contains(it) }) {
            return true
        }
        val lowTitle = title.lowercase()
        val holidayKeywords = listOf(
            "christmas", "xmas", "jingle bell", "santa claus", "santa baby", "mistletoe",
            "silent night", "feliz navidad", "sleigh ride", "frosty the snowman", "rudolph",
            "winter wonderland", "last christmas", "snowed in", "let it snow",
            "happy xmas", "white christmas", "rockin' around", "auld lang syne", "carol of the bells",
            "nutcracker", "щелкунчик", "под новый год", "новый год", "с новым годом",
            "новогодн", "рождеств", "снежинк", "ёлочк", "в лесу родилась", "дед мороз",
            "halloween", "monster mash", "ghostbusters", "spooky scary skeletons", "this is halloween", "хэллоуин",
            "happy birthday", "с днем рождения", "с днём рождения", "день победы", "с 8 марта",
            "8 марта", "23 февраля", "маслениц", "пасх", "valentine's day", "свадебный марш",
            "мендельсон", "день защитника"
        )
        return holidayKeywords.any { lowTitle.contains(it) }
    }

    private fun unescapeHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")

    private fun norm(s: String): String = s.lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
        .replace(Regex("[^a-zа-яё0-9]+", RegexOption.IGNORE_CASE), "")
}
