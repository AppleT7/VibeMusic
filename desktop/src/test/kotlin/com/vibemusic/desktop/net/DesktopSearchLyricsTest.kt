package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.paletteFor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Network-independent checks for Desktop unified search sources and the
 * multi-source lyrics normalization, scoring and parsing helpers.
 */
fun main() {
    testSearchProviders()
    testDesktopThemePresets()
    testLyricsNormalization()
    testLyricsTransliterationAndQueries()
    testLyricsScoringAndSelection()
    testLyricsParsing()
    println("Desktop search provider and lyrics checks passed.")
}

private fun testDesktopThemePresets() {
    val expected = listOf(
        ShellPreset.VIBEMUSIC to 0xFF1ED760L,
        ShellPreset.SPOTIFY to 0xFF1DB954L,
        ShellPreset.APPLE to 0xFFFA243CL,
        ShellPreset.YANDEX to 0xFFFFCC00L,
        ShellPreset.DEEZER to 0xFFA238FFL,
        ShellPreset.SOUNDCLOUD to 0xFFFF5500L
    )
    check(ShellPreset.entries == expected.map { it.first }) {
        "Desktop must expose the six requested appearance presets in a stable order"
    }
    expected.forEach { (preset, accent) ->
        val palette = paletteFor(preset)
        check(palette.accent == accent) { "${preset.label} must use its own accent color" }
        check(palette.bg != palette.card && palette.surface != palette.card) {
            "${preset.label} must define distinct app, surface and card colors"
        }
    }
}

private fun testSearchProviders() {
    val youtubeOptions = SearchProviders.options.filter { it.id == SearchProviders.YOUTUBE }
    check(youtubeOptions.size == 1 && youtubeOptions.single().label == "YouTube") {
        "Search filters must expose exactly one clean YouTube source"
    }
    check(SearchProviders.options.none { it.id == "youtube_music" }) {
        "YouTube Music must not remain as a separate search source"
    }
    check(SearchProviders.normalizeId("youtube_music") == SearchProviders.YOUTUBE)
    check(SearchProviders.normalizeId("youtube") == SearchProviders.YOUTUBE)
    check(SearchProviders.normalizeId(" YouTube Music ") == SearchProviders.YOUTUBE)
    check(SearchProviders.normalizeId("all") == SearchProviders.ALL)
    check(SearchProviders.normalizeId("") == SearchProviders.ALL)

    check(SearchProviders.matches("youtube_music", "youtube"))
    check(SearchProviders.matches("youtube", "youtube"))
    check(SearchProviders.matches("YouTube Music", "youtube"))
    check(SearchProviders.matches("youtube_music", "all"))
    check(!SearchProviders.matches("youtube_music", "soundcloud"))
    check(SearchProviders.matches("soundcloud", "soundcloud"))

    check(SearchProviders.canonicalId("youtube_music") == "youtube")
    check(SearchProviders.canonicalId("youtube") == "youtube")
    check(SearchProviders.displaySource("YouTube Music", "youtube_music") == "YouTube")
    check(SearchProviders.displaySource("YouTube", "youtube") == "YouTube")
    check(SearchProviders.displaySource("SoundCloud", "soundcloud") == "SoundCloud")

    val json = Json { ignoreUnknownKeys = true; isLenient = true }
    val legacyMusic = json.parseToJsonElement(
        """{"id":"yt:abc","title":"Song","artist":"Artist","provider":"youtube_music",
           "source":"YouTube Music","providerTrackId":"dQw4w9WgXcQ","durationMs":120000}"""
    ).jsonObject
    val mappedMusic = parseDiscoveryTrack(legacyMusic, "youtube")
        ?: error("Legacy youtube_music backend item must match the unified YouTube source")
    check(mappedMusic.source == "YouTube")
    check(mappedMusic.provider == "youtube")
    check(mappedMusic.providerTrackId == "dQw4w9WgXcQ")

    val regularYoutube = json.parseToJsonElement(
        """{"id":"yt:def","title":"Song 2","artist":"Artist","provider":"youtube",
           "source":"YouTube","providerTrackId":"abcdefghijk"}"""
    ).jsonObject
    val mappedYoutube = parseDiscoveryTrack(regularYoutube, "youtube")
        ?: error("youtube backend item must match the unified YouTube source")
    check(mappedYoutube.source == "YouTube")
    check(mappedYoutube.provider == "youtube")

    check(parseDiscoveryTrack(legacyMusic, "soundcloud") == null) {
        "YouTube items must not appear under a different provider filter"
    }
}

private fun testLyricsNormalization() {
    check(LyricsClient.normalizeTitle("Song (Official Video)") == "Song")
    check(LyricsClient.normalizeTitle("Song [Lyrics]") == "Song")
    check(LyricsClient.normalizeTitle("Song (Visualizer)") == "Song")
    check(LyricsClient.normalizeTitle("Song (Audio)") == "Song")
    check(LyricsClient.normalizeTitle("Song (Remastered 2024)") == "Song")
    check(LyricsClient.normalizeTitle("Song (Live)") == "Song")
    check(LyricsClient.normalizeTitle("Song feat. Guest Artist") == "Song")
    check(LyricsClient.normalizeTitle("Song ft. Guest Artist") == "Song")
    check(LyricsClient.normalizeTitle("Song prod. Some Producer") == "Song")
    check(LyricsClient.normalizeTitle("Song - Topic") == "Song")
    check(LyricsClient.normalizeTitle("Song  -  Official Audio") == "Song")

    check(LyricsClient.normalizeArtist("Artist - Topic") == "Artist")
    check(LyricsClient.normalizeArtist("ArtistVEVO") == "Artist")
    check(LyricsClient.normalizeArtist("Artist feat. Guest") == "Artist")
    check(LyricsClient.normalizeArtist("Artist (Official Video)") == "Artist")
    check(LyricsClient.primaryArtist("Drake feat. Rihanna") == "Drake")
    check(LyricsClient.primaryArtist("Drake, Rihanna & Future") == "Drake")
    check(LyricsClient.primaryArtist("Drake x Rihanna") == "Drake")
    check(LyricsClient.primaryArtist("Artist & Band") == "Artist")

    val blankArtist = LyricsClient.resolveTrack("Kino - Группа крови", "")
    check(blankArtist.title == "Группа крови" && blankArtist.artist == "Kino")
    check(blankArtist.primaryArtist == "Kino")

    val genericArtist = LyricsClient.resolveTrack("Miyagi — Captain", "Unknown Artist")
    check(genericArtist.title == "Captain" && genericArtist.artist == "Miyagi")

    val noDash = LyricsClient.resolveTrack("Song (Official Video)", "Various Artists")
    check(noDash.title == "Song" && noDash.artist.isEmpty() && noDash.primaryArtist.isEmpty())

    val existingArtist = LyricsClient.resolveTrack("Kino - Группа крови", "Kino")
    check(existingArtist.title == "Kino - Группа крови" && existingArtist.artist == "Kino")
}

private fun testLyricsTransliterationAndQueries() {
    check(LyricsClient.transliterateCyrillic("Группа крови") == "Gruppa krovi")
    check(LyricsClient.transliterateCyrillic("Земфира") == "Zemfira")
    check(LyricsClient.transliterateCyrillic("Хочешь?") == "Khochesh?")
    check(LyricsClient.transliterateCyrillic("Ё") == "Yo")
    check(LyricsClient.containsCyrillic("Привет"))
    check(!LyricsClient.containsCyrillic("Hello"))

    val track = LyricsClient.resolveTrack("Земфира - Хочешь?", "Неизвестный исполнитель")
    check(track.artistTransliterated == "Zemfira")
    check(track.titleTransliterated == "Khochesh?")
    val queries = LyricsClient.buildSearchQueries(track)
    check(queries.any { it == "Земфира Хочешь?" })
    check(queries.any { it == "Zemfira Khochesh?" })
    check(queries.any { it == "Хочешь?" })
}

private fun testLyricsScoringAndSelection() {
    val target = LyricsClient.resolveTrack("Song (Official Video)", "Artist feat. Other")
    val synced = LyricsCandidate(
        trackName = "Song",
        artistName = "Artist",
        durationSeconds = 123.0,
        syncedLyrics = "[00:01.00] Line",
        plainLyrics = "Line"
    )
    val plainOnly = LyricsCandidate(
        trackName = "Song",
        artistName = "Artist",
        durationSeconds = 123.0,
        plainLyrics = "Line"
    )
    val wrongTitle = LyricsCandidate(
        trackName = "Different Song",
        artistName = "Artist",
        durationSeconds = 123.0,
        syncedLyrics = "[00:01.00] Line"
    )
    val wrongArtist = LyricsCandidate(
        trackName = "Song",
        artistName = "Someone Else",
        durationSeconds = 123.0,
        syncedLyrics = "[00:01.00] Line"
    )
    val nearDuration = LyricsCandidate(
        trackName = "Song",
        artistName = "Artist",
        durationSeconds = 124.0,
        syncedLyrics = "[00:01.00] Line"
    )
    val farDuration = LyricsCandidate(
        trackName = "Song",
        artistName = "Artist",
        durationSeconds = 240.0,
        syncedLyrics = "[00:01.00] Line"
    )

    val syncedScore = LyricsClient.scoreCandidate(synced, target, 123_000L)
    check(syncedScore > LyricsClient.scoreCandidate(plainOnly, target, 123_000L)) {
        "Synced lyrics must score higher than plain-only lyrics"
    }
    check(syncedScore > LyricsClient.scoreCandidate(wrongTitle, target, 123_000L))
    check(syncedScore > LyricsClient.scoreCandidate(wrongArtist, target, 123_000L))
    check(
        LyricsClient.scoreCandidate(nearDuration, target, 123_000L) >
            LyricsClient.scoreCandidate(farDuration, target, 123_000L)
    ) {
        "Closer track duration must score higher"
    }
    check(
        LyricsClient.chooseBestCandidate(listOf(plainOnly, wrongTitle, synced), target, 123_000L) == synced
    ) {
        "The best scored synced candidate must be selected"
    }

    val transliteratedTarget = LyricsClient.resolveTrack("Группа крови", "Кино")
    val transliteratedCandidate = LyricsCandidate(
        trackName = "Gruppa Krovi",
        artistName = "Kino",
        syncedLyrics = "[00:01.00] Line"
    )
    check(LyricsClient.scoreCandidate(transliteratedCandidate, transliteratedTarget) > 100) {
        "Cyrillic targets must match transliterated candidates"
    }
}

private fun testLyricsParsing() {
    val lrc = """
        [00:10.50] Second line
        [00:05.00] First line
        [00:12] No fraction
        [ar:Artist]
        [00:20.123]
        [00:30.5][00:35.25] Repeated line
    """.trimIndent()
    val parsedLines = LyricsClient.parseSyncedLines(lrc)
    check(
        parsedLines == listOf(
            SyncedLyricLine(5_000L, "First line"),
            SyncedLyricLine(10_500L, "Second line"),
            SyncedLyricLine(12_000L, "No fraction"),
            SyncedLyricLine(30_500L, "Repeated line"),
            SyncedLyricLine(35_250L, "Repeated line")
        )
    ) {
        "LRC timestamps must be parsed, expanded and sorted"
    }
    check(LyricsClient.activeLineIndex(parsedLines, 4_999L) == -1) {
        "No lyric line should be active before the first timestamp"
    }
    check(LyricsClient.activeLineIndex(parsedLines, 5_000L) == 0) {
        "The first line must become active at its exact timestamp"
    }
    check(LyricsClient.activeLineIndex(parsedLines, 20_000L) == 2) {
        "The current line must remain active until the next timestamp"
    }
    check(LyricsClient.activeLineIndex(parsedLines, 35_250L) == 4) {
        "The current line must advance at the next timestamp"
    }

    val ovh = """{"lyrics":"Line one\nLine two \"quoted\"\u041f"}"""
    check(LyricsClient.parseLyricsOvhResponse(ovh) == "Line one\nLine two \"quoted\"П")
    check(LyricsClient.parseLyricsOvhResponse("""{"error":"No lyrics found"}""") == null)
    check(LyricsClient.parseLyricsOvhResponse("") == null)
    check(LyricsClient.parseLyricsOvhResponse("""{"lyrics":"   "}""") == null)

    val lrclibBody = """
        [
          {"trackName":"Song","artistName":"Artist","duration":123.5,
           "syncedLyrics":"[00:01.00] Line","plainLyrics":"Line"},
          {"trackName":"No lyrics","artistName":"Artist","duration":10},
          {"trackName":"Plain","artistName":"Other","duration":42,"plainLyrics":"Plain text"}
        ]
    """.trimIndent()
    val candidates = LyricsClient.parseLrclibSearchResponse(lrclibBody)
    check(candidates.size == 2)
    check(candidates[0].hasSyncedLyrics && candidates[0].bestLyrics() == "[00:01.00] Line")
    check(candidates[0].durationSeconds == 123.5)
    check(candidates[1].hasPlainLyrics && !candidates[1].hasSyncedLyrics)
    check(candidates[1].bestLyrics() == "Plain text")
    check(LyricsClient.parseLrclibSearchResponse("not json").isEmpty())
}
