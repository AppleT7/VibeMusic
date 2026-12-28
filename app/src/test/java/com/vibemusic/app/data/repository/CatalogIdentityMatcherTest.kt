package com.vibemusic.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogIdentityMatcherTest {

    @Test
    fun unknownArtistPicksClosestDurationMatch() {
        val candidates = listOf(
            CatalogIdentityMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "AAAAAAAAAAA",
                title = "Падаю вниз",
                artist = "Другой артист",
                durationMs = 215_000L
            ),
            CatalogIdentityMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "BBBBBBBBBBB",
                title = "Падаю вниз",
                artist = "passmurny",
                durationMs = 122_000L
            )
        )
        val matched = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "падаю вниз",
            trackArtist = "Неизвестный исполнитель",
            trackDurationMs = 122_307L,
            candidates = candidates
        )
        assertNotNull(matched)
        assertEquals("BBBBBBBBBBB", matched!!.providerTrackId)
        assertEquals("passmurny", matched.artist)
    }

    @Test
    fun matchesRussianCoverRemixAndSpeedUpTitles() {
        val coverMatch = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Баста - На заре («Альянс» Cover)",
            trackArtist = "Неизвестный исполнитель",
            trackDurationMs = 310_799L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube",
                    providerTrackId = "CCCCCCCCCCC",
                    title = "Баста - На заре (Cover)",
                    artist = "Баста",
                    durationMs = 311_000L
                )
            )
        )
        assertNotNull(coverMatch)
        assertEquals("CCCCCCCCCCC", coverMatch!!.providerTrackId)

        val speedUpMatch = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Рич Форевер 2 (Speed Up)",
            trackArtist = "Неизвестный исполнитель",
            trackDurationMs = 137_135L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube",
                    providerTrackId = "DDDDDDDDDDD",
                    title = "Рич Форевер 2 (Speed Up)",
                    artist = "Some Channel",
                    durationMs = 137_000L
                ),
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "EEEEEEEEEEE",
                    title = "Рич Форевер 2",
                    artist = "Original Artist",
                    durationMs = 165_000L
                )
            )
        )
        assertNotNull(speedUpMatch)
        assertEquals("DDDDDDDDDDD", speedUpMatch!!.providerTrackId)

        val remixMatch = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "rizza - шепчет память (remix)",
            trackArtist = "Неизвестный исполнитель",
            trackDurationMs = 125_016L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "FFFFFFFFFFF",
                    title = "шепчет память",
                    artist = "rizza",
                    durationMs = 126_000L
                )
            )
        )
        assertNotNull(remixMatch)
        assertEquals("FFFFFFFFFFF", remixMatch!!.providerTrackId)
    }

    @Test
    fun rejectsUnrelatedTrackEvenWhenArtistIsUnknown() {
        val result = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Гос. Подряд",
            trackArtist = "Неизвестный исполнитель",
            trackDurationMs = 174_684L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "itunes",
                    providerTrackId = "6791205804",
                    title = "Порш",
                    artist = "Vet Cheba",
                    durationMs = 175_000L
                ),
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "GGGGGGGGGGG",
                    title = "Completely Different Song",
                    artist = "Random Artist",
                    durationMs = 174_500L
                )
            )
        )
        assertNull(result)
    }

    @Test
    fun rejectsSoundCloudIdsForCatalogSync() {
        val result = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Алмазы",
            trackArtist = "5opka",
            trackDurationMs = 150_000L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "soundcloud",
                    providerTrackId = "123456",
                    title = "Алмазы",
                    artist = "5opka",
                    durationMs = 150_000L
                )
            )
        )
        assertNull(result)
    }

    @Test
    fun hardArtistGuardRejectsDifferentArtistWithSameTitle() {
        val result = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Домой",
            trackArtist = "5opka",
            trackDurationMs = 155_000L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "HHHHHHHHHHH",
                    title = "Домой",
                    artist = "Completely Different Band",
                    durationMs = 155_000L
                )
            )
        )
        assertNull(result)
    }

    @Test
    fun rejectsShortTitleSubstringTrapAndHugeDurationMismatch() {
        val substringTrap = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Сон",
            trackArtist = "ArtistA",
            trackDurationMs = 180_000L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "IIIIIIIIIII",
                    title = "Персона",
                    artist = "ArtistA",
                    durationMs = 180_000L
                )
            )
        )
        assertNull(substringTrap)

        val durationTrap = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Звезда",
            trackArtist = "ArtistB",
            trackDurationMs = 180_000L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "JJJJJJJJJJJ",
                    title = "Звезда",
                    artist = "ArtistB",
                    durationMs = 260_000L
                )
            )
        )
        assertNull(durationTrap)
    }

    @Test
    fun acceptsArtistAliasCyrillicAndLatin() {
        val result = CatalogIdentityMatcher.pickBestMatch(
            trackTitle = "Алмазы",
            trackArtist = "Пятёрка",
            trackDurationMs = 150_000L,
            candidates = listOf(
                CatalogIdentityMatcher.MatchCandidate(
                    provider = "youtube_music",
                    providerTrackId = "KKKKKKKKKKK",
                    title = "Алмазы",
                    artist = "5opka",
                    durationMs = 151_000L
                )
            )
        )
        assertNotNull(result)
        assertEquals("KKKKKKKKKKK", result!!.providerTrackId)
    }
}
