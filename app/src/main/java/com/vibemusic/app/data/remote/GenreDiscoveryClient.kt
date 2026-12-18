package com.vibemusic.app.data.remote

import android.util.Log
import com.vibemusic.app.data.local.TrackMetadataCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class DiscoveryCategory(
    val title: String,
    val subtitle: String,
    val itunesFeeds: List<Pair<String, Int>>,
    val artistSeeds: List<String>
) {
    RUSSIAN_RAP(
        title = "Русский рэп",
        subtitle = "Главные треки русскоязычного хип-хопа",
        itunesFeeds = listOf("ru" to 18),
        artistSeeds = listOf(
            "MACAN", "Big Baby Tape", "Kizaru", "Pharaoh", "Miyagi",
            "Скриптонит", "Morgenshtern", "FRIENDLY THUG 52 NGG", "ICEGERGERT", "Toxi$", "Баста", "Saluki"
        )
    ),
    PHONK(
        title = "Фонк & Дрифт",
        subtitle = "Агрессивный бас и дрифт-фонк",
        itunesFeeds = emptyList(),
        artistSeeds = listOf(
            "Kordhell", "DVRST", "INTERWORLD", "KSLV Noh", "Ghostface Playa",
            "SXMPRA", "MoonDeity", "Hensonn", "LXST CXNTURY", "Pharmacist"
        )
    ),
    POP_HITS(
        title = "Поп-хиты",
        subtitle = "Топовые поп-треки РФ и мира",
        itunesFeeds = listOf("ru" to 14, "us" to 14),
        artistSeeds = listOf(
            "The Weeknd", "Dua Lipa", "Zivert", "Anna Asti", "JONY",
            "МОТ", "Billie Eilish", "Sabrina Carpenter", "Егор Крид"
        )
    ),
    CHILL_LOFI(
        title = "Чилл и Lo-Fi",
        subtitle = "Расслабляющая атмосфера и мягкий бит",
        itunesFeeds = emptyList(),
        artistSeeds = listOf(
            "Joji", "Cigarettes After Sex", "Mac DeMarco", "Frank Ocean",
            "ЛСП", "Miyagi", "Billie Eilish", "SZA", "Lofi Girl"
        )
    ),
    WORKOUT(
        title = "Тренировка",
        subtitle = "Максимальный драйв и энергия для зала",
        itunesFeeds = listOf("us" to 18),
        artistSeeds = listOf(
            "Eminem", "Travis Scott", "Playboi Carti", "Kanye West", "DVRST",
            "Skrillex", "The Prodigy", "Big Baby Tape", "Linkin Park"
        )
    ),
    NIGHT_DRIVE(
        title = "Ночной драйв",
        subtitle = "Синтвейв, постпанк и ночная дорога",
        itunesFeeds = emptyList(),
        artistSeeds = listOf(
            "Kavinsky", "Molchat Doma", "Mr.Kitty", "Mareux",
            "Pastel Ghost", "Crystal Castles", "The Weeknd", "Gesaffelstein"
        )
    ),
    ELECTRONIC(
        title = "Электроника",
        subtitle = "Хаус, техно и танцевальные хиты",
        itunesFeeds = listOf("ru" to 7, "us" to 17),
        artistSeeds = listOf(
            "Calvin Harris", "Fred again..", "David Guetta", "Daft Punk",
            "Peggy Gou", "Anyma", "Martin Garrix", "Disclosure"
        )
    ),
    ROCK(
        title = "Рок",
        subtitle = "Легенды рока и альтернативный звук",
        itunesFeeds = listOf("ru" to 21, "us" to 21),
        artistSeeds = listOf(
            "Linkin Park", "Кино", "Король и Шут", "Земфира", "Три дня дождя",
            "Би-2", "Сплин", "Nirvana", "Arctic Monkeys", "Rammstein", "Imagine Dragons"
        )
    ),
    SAD_VIBE(
        title = "Грустный вайб",
        subtitle = "Лирика, инди и треки под настроение",
        itunesFeeds = listOf("ru" to 20),
        artistSeeds = listOf(
            "Три дня дождя", "ЛСП", "Pyrokinesis", "Joji", "XXXTENTACION",
            "Lil Peep", "Lana Del Rey", "Radiohead", "Billie Eilish"
        )
    ),
    HITS_2000S(
        title = "Хиты 2000-х",
        subtitle = "Проверенные временем хиты нулевых",
        itunesFeeds = emptyList(),
        artistSeeds = listOf(
            "50 Cent", "Eminem", "Rihanna", "Linkin Park", "Timbaland",
            "Nelly Furtado", "Akon", "МакSим", "Звери", "Бумбокс", "Город 312"
        )
    )
}

class GenreDiscoveryClient(
    private val searchClient: YouTubeMusicSearchClient
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(11, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCategoryTracks(category: DiscoveryCategory): List<OnlineTrackResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            val itunesJobs = category.itunesFeeds.map { (cc, genreId) ->
                async { fetchItunesGenreRss(cc, genreId) }
            }

            val chosenSeeds = category.artistSeeds.shuffled().take(5)
            val seedJobs = chosenSeeds.map { seedArtist ->
                async {
                    val sc = runCatching {
                        searchClient.soundCloud.searchTracks(seedArtist, limit = 8)
                            .filter { item ->
                                TrackMetadataCleaner.artistsMatch(item.artist, seedArtist) ||
                                    item.artist.contains(seedArtist, ignoreCase = true) ||
                                    item.title.contains(seedArtist, ignoreCase = true)
                            }.take(4)
                    }.getOrDefault(emptyList())
                    if (sc.isNotEmpty()) sc else searchItunesArtistSongs(seedArtist)
                }
            }

            val itunesTracks = itunesJobs.awaitAll().flatten()
            val seedTracks = seedJobs.awaitAll().flatten().shuffled()
            Log.i("GenreDiscovery", "${category.name}: itunes=${itunesTracks.size}, seeds=${seedTracks.size}")

            // Interleave authentic artist tracks and official iTunes genre hits
            val merged = mutableListOf<OnlineTrackResult>()
            val maxLen = maxOf(itunesTracks.size, seedTracks.size)
            for (i in 0 until maxLen) {
                seedTracks.getOrNull(i)?.let { merged.add(it) }
                itunesTracks.getOrNull(i)?.let { merged.add(it) }
            }

            val seen = HashSet<String>()
            merged.filter { t ->
                val key = "${TrackMetadataCleaner.coreTitleKey(t.title)}|${TrackMetadataCleaner.normalizeUnicode(t.artist.substringBefore(",")).lowercase()}"
                key.isNotBlank() && seen.add(key)
            }.take(36)
        }
    }

    private fun fetchItunesGenreRss(country: String, genreId: Int): List<OnlineTrackResult> {
        val url = "https://itunes.apple.com/$country/rss/topsongs/limit=25/genre=$genreId/json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VibeMusic/1.0")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("GenreDiscovery", "iTunes RSS $country/$genreId HTTP ${resp.code}")
                    return@runCatching emptyList()
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val entries = root.optJSONObject("feed")?.optJSONArray("entry") ?: return@runCatching emptyList()
                val out = mutableListOf<OnlineTrackResult>()
                for (i in 0 until entries.length()) {
                    val e = entries.optJSONObject(i) ?: continue
                    val title = e.optJSONObject("im:name")?.optString("label")?.trim().orEmpty()
                    val artist = e.optJSONObject("im:artist")?.optString("label")?.trim().orEmpty()
                    val idStr = e.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")
                        ?.takeIf { it.isNotBlank() } ?: "${country}_${genreId}_$i"
                    val imgs = e.optJSONArray("im:image")
                    val rawThumb = if (imgs != null && imgs.length() > 0) {
                        imgs.optJSONObject(imgs.length() - 1)?.optString("label").orEmpty()
                    } else ""
                    val hdThumb = rawThumb.replace(Regex("\\d+x\\d+bb"), "500x500bb")
                    if (title.isNotBlank() && artist.isNotBlank()) {
                        out.add(
                            OnlineTrackResult(
                                videoId = "itunes_$idStr",
                                title = title,
                                artist = artist,
                                album = e.optJSONObject("im:collection")?.optJSONObject("im:name")?.optString("label").orEmpty(),
                                thumbnailUrl = hdThumb
                            )
                        )
                    }
                }
                out
            }
        }.onFailure {
            Log.w("GenreDiscovery", "iTunes RSS failed $country/$genreId: ${it.message}")
        }.getOrDefault(emptyList())
    }

    private fun searchItunesArtistSongs(artist: String): List<OnlineTrackResult> {
        val country = if (Regex("[а-яА-ЯёЁ]").containsMatchIn(artist)) "ru" else "us"
        val encoded = URLEncoder.encode(artist, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&entity=song&attribute=artistTerm&limit=6&country=$country"
        val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: return@runCatching emptyList()
                val out = mutableListOf<OnlineTrackResult>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trackId = obj.optLong("trackId", 0L)
                    val title = obj.optString("trackName", "").trim()
                    val itemArtist = obj.optString("artistName", "").trim()
                    if (title.isBlank() || itemArtist.isBlank()) continue
                    if (!TrackMetadataCleaner.artistsMatch(itemArtist, artist) &&
                        !itemArtist.contains(artist, ignoreCase = true)
                    ) continue
                    val durMs = obj.optLong("trackTimeMillis", 0L)
                    val art = obj.optString("artworkUrl100", "").replace("100x100bb", "500x500bb")
                    out.add(
                        OnlineTrackResult(
                            videoId = "itunes_$trackId",
                            title = title,
                            artist = itemArtist,
                            album = obj.optString("collectionName", "").trim(),
                            durationText = if (durMs > 0) String.format("%d:%02d", (durMs / 1000) / 60, (durMs / 1000) % 60) else "",
                            durationMs = durMs,
                            thumbnailUrl = art
                        )
                    )
                }
                out.take(4)
            }
        }.getOrDefault(emptyList())
    }
}
