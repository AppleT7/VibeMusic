package com.vibemusic.desktop.core

import kotlin.random.Random

enum class DesktopWaveMood(val label: String, val keywords: List<String>) {
    ANY("Любое настроение", emptyList()),
    ENERGETIC("Бодрое", listOf("phonk", "electronic", "dance", "hyperpop")),
    HAPPY("Весёлое", listOf("pop", "summer", "dance")),
    CALM("Спокойное", listOf("chill", "lofi", "ambient", "acoustic")),
    SAD("Грустное", listOf("sad", "indie", "melancholy")),
    GYM("Для зала", listOf("phonk", "workout", "hardstyle", "trap"))
}

enum class DesktopWaveCharacter(val label: String, val terms: List<String>) {
    MIX("Микс", listOf("mix", "radio", "new", "playlist", "vibe")),
    FAVORITE("Любимое", listOf("best tracks", "favorites", "playlist", "mix")),
    DISCOVERY("Новое", listOf("new songs", "underrated", "similar artists", "mix")),
    POPULAR("Хиты", listOf("top hits", "popular", "chart", "best"))
}

enum class DesktopWaveLanguage(val label: String) {
    ALL("Все языки"), RUSSIAN("Русский"), FOREIGN("Зарубежный")
}

/** Правила подбора рекомендаций. Не содержит сетевого кода и зависит только от входных данных. */
object DesktopWaveFilterPolicy {
    const val MAX_HISTORY_KEYS = 200

    data class CandidateIndex(
        val ids: Set<String>,
        val coreTitles: Set<String>,
        val artistTitleKeys: Set<String>,
        val dislikedKeys: Set<String>
    )

    private val noiseRegex = Regex(
        """\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer)|lyrics?|audio|video|hd|4k|hq|explicit|clean|radio\s*edit|remaster(?:ed)?|prod\.?[^)\]]*|feat\.?[^)\]]*|ft\.?[^)\]]*)[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val featTailRegex = Regex("""\s+(?:feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE)
    private val nonWordRegex = Regex("""[^\p{L}\p{N}]+""")
    private val artistSplitRegex = Regex("""[,&/]|(?:\b(?:feat\.?|ft\.?)|\bx\b|\bwith\b)""", RegexOption.IGNORE_CASE)
    private val cyrillicRegex = Regex("[а-яА-ЯёЁ]")

    fun normalizeCoreTitle(raw: String): String {
        var title = noiseRegex.replace(raw.trim(), "")
        title = featTailRegex.replace(title, "")
        val suffix = title.indexOf(" - ")
        if (suffix > 0 && title.substring(suffix + 3).lowercase().let {
                it.contains("official") || it.contains("audio") || it.contains("video") || it.contains("lyric")
            }
        ) title = title.substring(0, suffix)
        return nonWordRegex.replace(title.lowercase(), " ").trim()
    }

    fun artistTokens(raw: String): Set<String> = artistSplitRegex.split(raw.lowercase())
        .map { nonWordRegex.replace(it, " ").trim() }
        .filter { it.length >= 2 && it !in setOf("topic", "vevo", "official") }
        .toSet()

    fun canonicalKey(artist: String, title: String): String =
        "${artistTokens(artist).firstOrNull().orEmpty()}|${normalizeCoreTitle(title)}"

    fun candidateKeys(track: OnlineTrack): Set<String> = buildSet {
        add("id:${track.id.trim()}")
        track.providerTrackId?.trim()?.takeIf(String::isNotBlank)?.let { add("provider:$it") }
        add("track:${canonicalKey(track.artist, track.title)}")
        val core = normalizeCoreTitle(track.title)
        if (core.isNotBlank()) add("title:$core")
    }

    fun buildIndex(
        library: List<LocalTrack>,
        collection: DesktopLibraryData,
        dislikedKeys: Set<String>
    ): CandidateIndex {
        val records = buildList {
            addAll(library.map { Triple(it.id, it.title, it.artist) })
            addAll(collection.favorites.map { Triple(it.id, it.title, it.artist) })
            collection.playlists.forEach { playlist ->
                addAll(playlist.tracks.map { Triple(it.id, it.title, it.artist) })
            }
            addAll(collection.history.take(MAX_HISTORY_KEYS).map { Triple(it.id, it.title, it.artist) })
        }
        val savedRecords = buildList {
            addAll(collection.favorites)
            collection.playlists.forEach { addAll(it.tracks) }
            addAll(collection.history.take(MAX_HISTORY_KEYS))
        }
        val ids = LinkedHashSet<String>()
        savedRecords.mapNotNull { it.providerTrackId?.takeIf(String::isNotBlank) }
            .forEach { ids += "provider:$it" }
        val titles = LinkedHashSet<String>()
        val artistTitles = LinkedHashSet<String>()
        for ((id, title, artist) in records) {
            if (id.isNotBlank()) ids += "id:$id"
            val core = normalizeCoreTitle(title)
            if (core.isBlank()) continue
            titles += "title:$core"
            artistTokens(artist).forEach { artistTitles += "artist:$it|$core" }
        }
        return CandidateIndex(ids, titles, artistTitles, dislikedKeys)
    }

    fun isExcluded(
        candidate: OnlineTrack,
        index: CandidateIndex,
        historyKeys: Set<String>,
        language: DesktopWaveLanguage = DesktopWaveLanguage.ALL
    ): Boolean {
        val core = normalizeCoreTitle(candidate.title)
        if (candidate.id.isBlank() || core.isBlank()) return true
        val keys = candidateKeys(candidate)
        if (keys.any { it in index.dislikedKeys || it in historyKeys }) return true
        if ("id:${candidate.id}" in index.ids) return true
        if (candidate.providerTrackId?.let { "provider:$it" in index.ids } == true) return true
        if ("title:$core" in index.coreTitles) return true
        if (artistTokens(candidate.artist).any { "artist:$it|$core" in index.artistTitleKeys }) return true
        val text = candidate.title + " " + candidate.artist
        return when (language) {
            DesktopWaveLanguage.ALL -> false
            DesktopWaveLanguage.RUSSIAN -> !cyrillicRegex.containsMatchIn(text)
            DesktopWaveLanguage.FOREIGN -> cyrillicRegex.containsMatchIn(text)
        }
    }

    fun buildQueries(
        library: List<LocalTrack>,
        favorites: List<DesktopTrackRecord>,
        mood: DesktopWaveMood,
        character: DesktopWaveCharacter,
        language: DesktopWaveLanguage,
        batchIndex: Int,
        random: Random = Random.Default,
        seedTracks: List<Pair<String, String>> = emptyList(),
        sessionNonce: Int = 0
    ): List<String> {
        val moodWord = mood.keywords.takeIf { it.isNotEmpty() }?.let {
            it[(batchIndex + sessionNonce + random.nextInt(it.size)) % it.size]
        }.orEmpty()
        val languageHint = when (language) {
            DesktopWaveLanguage.ALL -> ""
            DesktopWaveLanguage.RUSSIAN -> "русская музыка"
            DesktopWaveLanguage.FOREIGN -> "music"
        }
        val seedArtists = seedTracks.flatMap { DesktopStatsAggregator.splitArtists(it.first) }
            .map(String::trim).filter(String::isNotBlank)
        val rawArtists = (seedArtists +
            favorites.flatMap { DesktopStatsAggregator.splitArtists(it.artist) } +
            library.flatMap { DesktopStatsAggregator.splitArtists(it.artist) })
            .map(String::trim)
            .filter {
                it.isNotBlank() &&
                    !it.equals("Unknown Artist", true) &&
                    !it.equals("Неизвестный исполнитель", true)
            }
            .distinctBy { DesktopStatsAggregator.normalizeArtistKey(it) }
        val pool = if (rawArtists.isNotEmpty()) {
            val shuffledSeeds = seedArtists.distinctBy { DesktopStatsAggregator.normalizeArtistKey(it) }.shuffled(random)
            val seedKeys = shuffledSeeds.map(DesktopStatsAggregator::normalizeArtistKey).toSet()
            val restShuffled = rawArtists.filterNot { DesktopStatsAggregator.normalizeArtistKey(it) in seedKeys }.shuffled(random)
            val rotatedOffset = if (restShuffled.isEmpty()) 0 else ((batchIndex + sessionNonce) * 2) % restShuffled.size
            val rotatedRest = if (rotatedOffset == 0) restShuffled else restShuffled.drop(rotatedOffset) + restShuffled.take(rotatedOffset)
            (shuffledSeeds + rotatedRest).take(10)
        } else {
            when (language) {
                DesktopWaveLanguage.RUSSIAN -> listOf("русский рэп", "инди поп Россия", "фонк", "рок", "поп новинки")
                DesktopWaveLanguage.FOREIGN -> listOf("indie pop", "hip hop", "electronic chill", "alternative rock", "pop new")
                DesktopWaveLanguage.ALL -> listOf("pop hits", "hip hop", "indie chill", "phonk", "electronic", "rock")
            }.shuffled(random).take(4)
        }

        val discoveryTerms = listOf(
            "similar artists", "похожие треки", "radio", "подборка",
            "vibe", "underrated", "new tracks", "mix"
        )
        val suffixes = (character.terms + discoveryTerms).distinct()
        val queries = mutableListOf<String>()
        if (seedTracks.isNotEmpty()) {
            seedTracks.shuffled(random).take(3).forEachIndexed { idx, (artist, title) ->
                val primaryArtist = DesktopStatsAggregator.splitArtists(artist).firstOrNull() ?: artist.trim()
                val clean = listOf(primaryArtist, normalizeCoreTitle(title)).filter(String::isNotBlank).joinToString(" ")
                val term = suffixes[(batchIndex + sessionNonce + idx + random.nextInt(suffixes.size)) % suffixes.size]
                if (clean.isNotBlank()) queries += "$clean $term"
            }
        }
        if (moodWord.isNotBlank()) {
            queries += listOf(moodWord, languageHint).filter(String::isNotBlank).joinToString(" ")
            pool.firstOrNull()?.let { queries += "$it $moodWord" }
        }
        pool.shuffled(random).take(6).forEachIndexed { index, artist ->
            val term = suffixes[(batchIndex + sessionNonce + index + random.nextInt(suffixes.size)) % suffixes.size]
            queries += "$artist $term"
        }
        if (batchIndex > 0 || sessionNonce > 0) {
            val tag = (batchIndex + sessionNonce) % 5 + 2
            if (languageHint.isNotBlank()) queries += "новинки $languageHint $tag"
        }
        return queries.filter(String::isNotBlank).distinct().shuffled(random).take(6)
    }

    fun trimHistory(history: List<String>, maxSize: Int = MAX_HISTORY_KEYS): List<String> =
        if (history.size <= maxSize) history else history.takeLast(maxSize)
}
