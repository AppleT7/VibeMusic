package com.vibemusic.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DailyMixGeneratorTest {

    @Test
    fun emptyLibraryReturnsNoMixes() {
        assertTrue(DailyMixGenerator.generate(emptyList()).isEmpty())
    }

    @Test
    fun splitsCollaborationArtistsIntoSeparateBuckets() {
        val tracks = listOf(
            TrackEntity(id = 1, title = "Track 1", artist = "ArtistA feat. ArtistB", uri = "u1", playCount = 5),
            TrackEntity(id = 2, title = "Track 2", artist = "ArtistA & ArtistC", uri = "u2", playCount = 4),
            TrackEntity(id = 3, title = "Track 3", artist = "ArtistA x ArtistD", uri = "u3", playCount = 3),
            TrackEntity(id = 4, title = "Track 4", artist = "ArtistB", uri = "u4", playCount = 2)
        )
        val mixes = DailyMixGenerator.generate(tracks, nowMs = 1_000_000_000L, hourOfDay = 10, random = Random(42))
        val spotlight = mixes.first { it.id == "mix_artist" }
        assertTrue(spotlight.subtitle.contains("ArtistA"))
        assertTrue(spotlight.subtitle.contains("ArtistB"))
        assertEquals("Утренний заряд", mixes.first { it.id == "mix_time" }.title)
    }
}
