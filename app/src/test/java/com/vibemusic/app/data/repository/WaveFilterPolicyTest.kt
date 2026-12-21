package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.WaveCharacter
import com.vibemusic.app.data.prefs.WaveLanguage
import com.vibemusic.app.data.prefs.WaveMood
import com.vibemusic.app.data.remote.OnlineTrackResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WaveFilterPolicyTest {

    private fun track(
        id: Long,
        title: String,
        artist: String,
        remoteId: String? = null,
        isFavorite: Boolean = false
    ) = TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = "",
        durationMs = 180_000L,
        uri = "file:///music/$id.mp3",
        remoteId = remoteId,
        isFavorite = isFavorite
    )

    @Test
    fun libraryAndFavoritesTracksAreStrictlyExcludedEvenWithSuffixes() {
        val library = listOf(
            track(1, "Night Drive", "Kavinsky", remoteId = "vid_123", isFavorite = true),
            track(2, "Сияние (feat. Кто-то)", "Lizer")
        )
        val idx = WaveFilterPolicy.buildLibraryExclusionIndex(library)

        assertTrue(WaveFilterPolicy.isExcluded(OnlineTrackResult("vid_123", "Any", "Other"), idx))
        assertTrue(WaveFilterPolicy.isExcluded(OnlineTrackResult("new_id", "Night Drive (Official Audio)", "Kavinsky"), idx))
        assertTrue(WaveFilterPolicy.isExcluded(OnlineTrackResult("new_id2", "Сияние [Official Video]", "Lizer, Friend"), idx))
        assertFalse(WaveFilterPolicy.isExcluded(OnlineTrackResult("fresh_1", "Sunset Blvd", "Midnight"), idx))
    }

    @Test
    fun historyKeysPreventRepeatedRecommendations() {
        val idx = WaveFilterPolicy.buildLibraryExclusionIndex(emptyList())
        val cand = OnlineTrackResult("yt_99", "Fresh Song", "New Artist")
        val hist = setOf("yt_99")
        assertTrue(WaveFilterPolicy.isExcluded(cand, idx, excludeKeys = hist))

        val trimmed = WaveFilterPolicy.trimHistory((1..250).map { "k$it" }, maxSize = 200)
        assertEquals(200, trimmed.size)
        assertEquals("k250", trimmed.last())
    }

    @Test
    fun seedQueriesFocusOnSelectedTracksAndVaryByBatch() {
        val seed = listOf(track(10, "Blinding Lights", "The Weeknd"))
        val q0 = WaveFilterPolicy.buildWaveQueries(
            allTracks = emptyList(),
            seedTracks = seed,
            mood = WaveMood.ANY,
            character = WaveCharacter.MIX,
            language = WaveLanguage.ALL,
            batchIndex = 0,
            blockedArtists = emptySet(),
            hideAiTracks = false,
            random = Random(42)
        )
        val q1 = WaveFilterPolicy.buildWaveQueries(
            allTracks = emptyList(),
            seedTracks = seed,
            mood = WaveMood.ANY,
            character = WaveCharacter.MIX,
            language = WaveLanguage.ALL,
            batchIndex = 1,
            blockedArtists = emptySet(),
            hideAiTracks = false,
            random = Random(42)
        )
        assertTrue(q0.any { it.contains("The Weeknd", ignoreCase = true) })
        assertTrue(q1.any { it.contains("The Weeknd", ignoreCase = true) })
        assertTrue("Expected varied queries across batches", q0 != q1)
    }
}
