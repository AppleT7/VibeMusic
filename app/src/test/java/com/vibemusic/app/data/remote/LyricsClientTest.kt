package com.vibemusic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsClientTest {
    @Test
    fun normalizesTitleAndStripsNoiseTags() {
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Official Video)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song [Lyrics]"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Visualizer)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Audio)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Remastered 2024)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Live)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Explicit)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song (Slowed + Reverb)"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song feat. Guest Artist"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song ft. Guest Artist"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song prod. Some Producer"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song - Topic"))
        assertEquals("Song", LyricsClient.normalizeTitle("Song  -  Official Audio"))
    }

    @Test
    fun normalizesArtistTagsAndExtractsPrimaryArtist() {
        assertEquals("Artist", LyricsClient.normalizeArtist("Artist - Topic"))
        assertEquals("Artist", LyricsClient.normalizeArtist("ArtistVEVO"))
        assertEquals("Artist", LyricsClient.normalizeArtist("Artist feat. Guest"))
        assertEquals("Artist", LyricsClient.normalizeArtist("Artist (Official Video)"))
        assertEquals("Drake", LyricsClient.primaryArtist("Drake feat. Rihanna"))
        assertEquals("Drake", LyricsClient.primaryArtist("Drake, Rihanna & Future"))
        assertEquals("Drake", LyricsClient.primaryArtist("Drake x Rihanna"))
        assertEquals("Artist", LyricsClient.primaryArtist("Artist & Band"))
    }

    @Test
    fun splitsArtistTitleWhenArtistMissingOrGeneric() {
        val blankArtist = LyricsClient.resolveTrack("Kino - Группа крови", "")
        assertEquals("Группа крови", blankArtist.title)
        assertEquals("Kino", blankArtist.artist)
        assertEquals("Kino", blankArtist.primaryArtist)

        val genericArtist = LyricsClient.resolveTrack("Miyagi — Captain", "Unknown Artist")
        assertEquals("Captain", genericArtist.title)
        assertEquals("Miyagi", genericArtist.artist)

        val dashArtist = LyricsClient.resolveTrack("Zemfira – Хочешь?", "Неизвестный исполнитель")
        assertEquals("Хочешь?", dashArtist.title)
        assertEquals("Zemfira", dashArtist.artist)

        val noDash = LyricsClient.resolveTrack("Song (Official Video)", "Various Artists")
        assertEquals("Song", noDash.title)
        assertEquals("", noDash.artist)
        assertEquals("", noDash.primaryArtist)

        val existingArtist = LyricsClient.resolveTrack("Kino - Группа крови", "Kino")
        assertEquals("Kino - Группа крови", existingArtist.title)
        assertEquals("Kino", existingArtist.artist)
    }

    @Test
    fun transliteratesCyrillicToLatin() {
        assertEquals("Gruppa krovi", LyricsClient.transliterateCyrillic("Группа крови"))
        assertEquals("Zemfira", LyricsClient.transliterateCyrillic("Земфира"))
        assertEquals("Khochesh?", LyricsClient.transliterateCyrillic("Хочешь?"))
        assertEquals("Yo", LyricsClient.transliterateCyrillic("Ё"))
        assertTrue(LyricsClient.containsCyrillic("Привет"))
        assertFalse(LyricsClient.containsCyrillic("Hello"))

        val track = LyricsClient.resolveTrack("Земфира - Хочешь?", "Неизвестный исполнитель")
        assertEquals("Zemfira", track.artistTransliterated)
        assertEquals("Khochesh?", track.titleTransliterated)
        val queries = LyricsClient.buildSearchQueries(track)
        assertTrue(queries.any { it == "Земфира Хочешь?" })
        assertTrue(queries.any { it == "Zemfira Khochesh?" })
        assertTrue(queries.any { it == "Хочешь?" })
    }

    @Test
    fun scoresCandidatesByMetadataDurationAndSyncedLyrics() {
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
        assertTrue(syncedScore > LyricsClient.scoreCandidate(plainOnly, target, 123_000L))
        assertTrue(syncedScore > LyricsClient.scoreCandidate(wrongTitle, target, 123_000L))
        assertTrue(syncedScore > LyricsClient.scoreCandidate(wrongArtist, target, 123_000L))
        assertTrue(
            LyricsClient.scoreCandidate(nearDuration, target, 123_000L) >
                LyricsClient.scoreCandidate(farDuration, target, 123_000L)
        )
        assertEquals(
            synced,
            LyricsClient.chooseBestCandidate(listOf(plainOnly, wrongTitle, synced), target, 123_000L)
        )

        val transliteratedTarget = LyricsClient.resolveTrack("Группа крови", "Кино")
        val transliteratedCandidate = LyricsCandidate(
            trackName = "Gruppa Krovi",
            artistName = "Kino",
            syncedLyrics = "[00:01.00] Line"
        )
        assertTrue(LyricsClient.scoreCandidate(transliteratedCandidate, transliteratedTarget) > 100)
    }

    @Test
    fun parsesLrcTimestampsInOrder() {
        val raw = """
            [00:10.50] Second line
            [00:05.00] First line
            [00:12] No fraction
            [ar:Artist]
            [00:20.123]
            [00:30.5][00:35.25] Repeated line
        """.trimIndent()
        val parsed = LyricsClient.parseSyncedLines(raw)
        assertEquals(
            listOf(
                SyncedLyricLine(5_000L, "First line"),
                SyncedLyricLine(10_500L, "Second line"),
                SyncedLyricLine(12_000L, "No fraction"),
                SyncedLyricLine(30_500L, "Repeated line"),
                SyncedLyricLine(35_250L, "Repeated line")
            ),
            parsed
        )
    }

    @Test
    fun parsesLyricsOvhResponse() {
        val body = """{"lyrics":"Line one\nLine two \"quoted\"\u041f"}"""
        assertEquals("Line one\nLine two \"quoted\"П", LyricsClient.parseLyricsOvhResponse(body))
        assertNull(LyricsClient.parseLyricsOvhResponse("""{"error":"No lyrics found"}"""))
        assertNull(LyricsClient.parseLyricsOvhResponse(""))
        assertNull(LyricsClient.parseLyricsOvhResponse("""{"lyrics":"   "}"""))
    }
}
