package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.WaveCharacter
import com.vibemusic.app.data.prefs.WaveLanguage
import com.vibemusic.app.data.prefs.WaveMood
import com.vibemusic.app.data.remote.OnlineTrackResult
import kotlin.random.Random

/** Pure-Kotlin policy for infinite My Wave: strict library exclusion, history deduplication, and seed queries. */
object WaveFilterPolicy {
    const val MAX_HISTORY_KEYS = 200

    private val noiseParenRegex = Regex(
        """\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer)|lyrics?|audio|video|hd|4k|hq|explicit|clean|radio\s*edit|remaster(?:ed)?|prod\.?[^)\]]*|feat\.?[^)\]]*|ft\.?[^)\]]*)[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val featTailRegex = Regex("""\s+(?:feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE)
    private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
    private val artistSplitRegex = Regex("""[,&/]|(?:\b(?:feat\.?|ft\.?|x|with)\b)""", RegexOption.IGNORE_CASE)
    private val cyrillicRegex = Regex("[а-яА-ЯёЁ]")

    data class LibraryExclusionIndex(
        val remoteIds: Set<String>,
        val artistTitleKeys: Set<String>,
        val titlesByPrimaryArtist: Map<String, Set<String>>,
        val strictCoreTitles: Set<String>
    )

    fun normalizeCoreTitle(raw: String): String {
        var s = raw.trim()
        s = noiseParenRegex.replace(s, "")
        s = featTailRegex.replace(s, "")
        // Strip trailing " - Topic" or " - Official Audio"
        val dashIdx = s.indexOf(" - ")
        if (dashIdx > 0 && s.substring(dashIdx + 3).lowercase().let {
                it.contains("official") || it.contains("audio") || it.contains("video") || it.contains("lyric")
            }
        ) {
            s = s.substring(0, dashIdx)
        }
        return nonWordRegex.replace(s.lowercase(), " ").trim()
    }

    fun normalizeArtistTokens(raw: String): Set<String> =
        artistSplitRegex.split(raw.lowercase())
            .map { nonWordRegex.replace(it, " ").trim() }
            .filter { it.length >= 2 && it != "topic" && it != "vevo" && it != "official" }
            .toSet()

    fun canonicalKey(artist: String, title: String): String {
        val core = normalizeCoreTitle(title)
        val primary = normalizeArtistTokens(artist).firstOrNull().orEmpty()
        return "$primary|$core"
    }

    fun buildLibraryExclusionIndex(tracks: List<TrackEntity>): LibraryExclusionIndex {
        val remoteIds = HashSet<String>(tracks.size)
        val artistTitleKeys = HashSet<String>(tracks.size * 2)
        val titlesByArtist = HashMap<String, MutableSet<String>>()
        val strictTitles = HashSet<String>(tracks.size)

        for (track in tracks) {
            val rid = track.remoteId?.trim()
            if (!rid.isNullOrBlank()) remoteIds.add(rid)
            val core = normalizeCoreTitle(track.title)
            if (core.isEmpty()) continue
            strictTitles.add(core)
            val tokens = normalizeArtistTokens(track.artist)
            if (tokens.isEmpty()) {
                artistTitleKeys.add("|$core")
            } else {
                for (tok in tokens) {
                    artistTitleKeys.add("$tok|$core")
                    titlesByArtist.getOrPut(tok) { HashSet() }.add(core)
                }
            }
        }
        return LibraryExclusionIndex(
            remoteIds = remoteIds,
            artistTitleKeys = artistTitleKeys,
            titlesByPrimaryArtist = titlesByArtist,
            strictCoreTitles = strictTitles
        )
    }

    fun isExcluded(
        candidate: OnlineTrackResult,
        libraryIndex: LibraryExclusionIndex,
        excludeKeys: Set<String> = emptySet(),
        blockedArtists: Set<String> = emptySet(),
        hideAiTracks: Boolean = false,
        language: WaveLanguage = WaveLanguage.ALL
    ): Boolean {
        val vid = candidate.videoId.trim()
        if (vid.isEmpty()) return true
        if (vid in libraryIndex.remoteIds || vid in excludeKeys) return true
        if (AppPreferences.isArtistBlocked(candidate.artist, blockedArtists)) return true
        if (hideAiTracks && AiTrackDetector.isAiTrack(candidate.title, candidate.artist, candidate.album)) return true

        val combined = candidate.title + " " + candidate.artist
        when (language) {
            WaveLanguage.RUSSIAN -> if (!cyrillicRegex.containsMatchIn(combined)) return true
            WaveLanguage.FOREIGN -> if (cyrillicRegex.containsMatchIn(combined)) return true
            WaveLanguage.ALL -> Unit
        }

        val core = normalizeCoreTitle(candidate.title)
        if (core.isEmpty()) return true
        val candKey = canonicalKey(candidate.artist, candidate.title)
        if (candKey in excludeKeys || core in excludeKeys) return true

        // Strict exclusion: ANY match with library (local, downloaded, liked, playlists, disliked)
        if (core in libraryIndex.strictCoreTitles) return true
        val tokens = normalizeArtistTokens(candidate.artist)
        for (tok in tokens) {
            if ("$tok|$core" in libraryIndex.artistTitleKeys) return true
            if (libraryIndex.titlesByPrimaryArtist[tok]?.contains(core) == true) return true
        }
        return false
    }

    fun buildWaveQueries(
        allTracks: List<TrackEntity>,
        seedTracks: List<TrackEntity>,
        mood: WaveMood,
        character: WaveCharacter,
        language: WaveLanguage,
        batchIndex: Int,
        blockedArtists: Set<String>,
        hideAiTracks: Boolean,
        random: Random = Random.Default
    ): List<String> {
        val moodKw = mood.keywords.takeIf { it.isNotEmpty() }?.let { kws ->
            kws[(batchIndex + random.nextInt(kws.size)) % kws.size]
        }.orEmpty()
        val langHint = when (language) {
            WaveLanguage.RUSSIAN -> "русская музыка"
            WaveLanguage.FOREIGN -> "music"
            WaveLanguage.ALL -> ""
        }

        val queries = mutableListOf<String>()
        if (seedTracks.isNotEmpty()) {
            val shuffledSeeds = seedTracks.shuffled(random)
            val templates = listOf(
                { t: TrackEntity -> "${t.artist} ${t.title} mix" },
                { t: TrackEntity -> "similar to ${t.artist}" },
                { t: TrackEntity -> "${t.artist} tracks" },
                { t: TrackEntity -> "${t.artist} ${t.title} radio" },
                { t: TrackEntity -> if (moodKw.isNotBlank()) "${t.artist} $moodKw" else "${t.artist} new" }
            )
            for ((idx, track) in shuffledSeeds.withIndex()) {
                val tpl = templates[(batchIndex + idx) % templates.size]
                queries.add(tpl(track).trim())
                if (queries.size < 4 && langHint.isNotBlank()) {
                    queries.add("${track.artist} $langHint".trim())
                }
            }
            if (moodKw.isNotBlank()) queries.add("$moodKw $langHint".trim())
            return queries.distinct().filter { it.isNotBlank() }.take(6)
        }

        val artistWeights = allTracks
            .filter {
                it.artist.isNotBlank() &&
                    !it.artist.equals("Unknown Artist", ignoreCase = true) &&
                    !it.artist.equals("Неизвестный исполнитель", ignoreCase = true) &&
                    !it.dislikedInWave &&
                    !AppPreferences.isArtistBlocked(it.artist, blockedArtists) &&
                    !(hideAiTracks && AiTrackDetector.isAiTrack(it))
            }
            .groupBy { it.artist.trim() }
            .map { (artist, list) ->
                artist to list.sumOf { (if (it.isFavorite) 5 else 1) + it.playCount.coerceAtMost(20) }
            }
            .sortedByDescending { it.second }

        val pool = if (artistWeights.isNotEmpty()) {
            // Take top 24 artists weighted so every launch feels fresh instead of repeating the same 4
            val candidates = artistWeights.take(24).map { it.first }
            candidates.shuffled(random).take(4)
        } else {
            val fallbackGenres = when (language) {
                WaveLanguage.RUSSIAN -> listOf("русский рэп новинки", "инди поп россия", "фонк микс", "рок хиты")
                WaveLanguage.FOREIGN -> listOf("indie pop mix", "hip hop new", "electronic chill", "alternative rock")
                WaveLanguage.ALL -> listOf("pop hits", "hip hop mix", "indie chill", "phonk", "electronic vibe", "rock new")
            }
            fallbackGenres.shuffled(random).take(4)
        }

        val suffixes = when (character) {
            WaveCharacter.DISCOVERY -> listOf("new songs", "underrated", "type beat", "similar artists", "mix")
            WaveCharacter.FAVORITE -> listOf("best tracks", "favorites", "playlist", "mix")
            WaveCharacter.POPULAR -> listOf("top hits", "popular", "chart", "best")
            WaveCharacter.MIX -> listOf("mix", "radio", "new", "playlist", "vibe")
        }

        if (moodKw.isNotBlank()) {
            queries.add(listOf(moodKw, langHint).filter { it.isNotBlank() }.joinToString(" "))
            pool.firstOrNull()?.let { queries.add("$it $moodKw") }
        }
        for ((idx, artist) in pool.withIndex()) {
            val suffix = suffixes[(batchIndex + idx + random.nextInt(suffixes.size)) % suffixes.size]
            queries.add("$artist $suffix".trim())
        }
        if (batchIndex > 0 && langHint.isNotBlank()) {
            queries.add("новинки $langHint ${batchIndex + 1}".trim())
        }
        return queries.distinct().filter { it.isNotBlank() }.take(6)
    }

    fun trimHistory(history: List<String>, maxSize: Int = MAX_HISTORY_KEYS): List<String> =
        if (history.size <= maxSize) history else history.takeLast(maxSize)
}
