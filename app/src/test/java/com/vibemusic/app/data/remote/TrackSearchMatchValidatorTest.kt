package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSearchMatchValidatorTest {

    @Test
    fun normalizesBareItunesAndSoundCloudIds() {
        assertEquals("itunes_123456789", TrackSearchMatchValidator.normalizeRemoteVideoId("itunes", "123456789"))
        assertEquals("sc_987654", TrackSearchMatchValidator.normalizeRemoteVideoId("soundcloud", "987654"))
        assertEquals("dQw4w9WgXcQ", TrackSearchMatchValidator.normalizeRemoteVideoId("youtube_music", "dQw4w9WgXcQ"))
        assertTrue(TrackSearchMatchValidator.isItunesTrack("123456789", "itunes"))
        assertTrue(TrackSearchMatchValidator.isSoundCloudTrack("987654", "soundcloud"))
        assertFalse(TrackSearchMatchValidator.isYouTubeVideoId("123456789"))
        assertFalse(TrackSearchMatchValidator.isYouTubeVideoId("sync_12"))
    }

    @Test
    fun offlinePlayableNeverReturnsTrueForSyncedOrMissingFile() {
        val synced = TrackEntity(
            id = 1L,
            title = "Song",
            artist = "Artist",
            uri = "vibemusic-sync://youtube_music/AAAAAAAAAAA",
            source = TrackSource.SYNCED,
            remoteId = "AAAAAAAAAAA",
            remoteProvider = "youtube_music"
        )
        assertFalse(TrackSearchMatchValidator.isOfflinePlayable(synced) { true })

        val missingDownload = TrackEntity(
            id = 2L,
            title = "Song",
            artist = "Artist",
            uri = "file:///missing.m4a",
            filePath = "/missing.m4a",
            source = TrackSource.DOWNLOADED
        )
        assertFalse(TrackSearchMatchValidator.isOfflinePlayable(missingDownload) { false })
        assertTrue(TrackSearchMatchValidator.isOfflinePlayable(missingDownload) { true })
    }

    @Test
    fun strictMatchRejectsWrongArtistRemixAndTruncatedCandidate() {
        val candidates = listOf(
            OnlineTrackResult(
                videoId = "AAAAAAAAAAA",
                title = "Алмазы",
                artist = "Чужой Артист",
                durationMs = 150_000L,
                provider = "youtube_music"
            ),
            OnlineTrackResult(
                videoId = "BBBBBBBBBBB",
                title = "Алмазы (Slowed + Reverb)",
                artist = "5opka",
                durationMs = 150_000L,
                provider = "youtube_music"
            ),
            OnlineTrackResult(
                videoId = "CCCCCCCCCCC",
                title = "Алмазы",
                artist = "5opka",
                durationMs = 45_000L,
                provider = "youtube_music"
            ),
            OnlineTrackResult(
                videoId = "DDDDDDDDDDD",
                title = "Алмазы",
                artist = "5opka",
                durationMs = 152_000L,
                provider = "youtube_music"
            )
        )
        val best = TrackSearchMatchValidator.pickBestStrictMatch(
            candidates = candidates,
            targetTitle = "Алмазы",
            targetArtist = "Пятёрка",
            targetDurationMs = 150_000L
        )
        assertNotNull(best)
        assertEquals("DDDDDDDDDDD", best!!.videoId)

        val rejected = TrackSearchMatchValidator.pickBestStrictMatch(
            candidates = candidates.take(3),
            targetTitle = "Алмазы",
            targetArtist = "Пятёрка",
            targetDurationMs = 150_000L
        )
        assertNull(rejected)
    }
}
