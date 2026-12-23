package com.vibemusic.app.data.local

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackAvailabilityPolicyTest {

    @Test
    fun syncedMetadataIsNeverReportedAsOfflineEvenWhenItHasARowId() {
        val track = track(
            source = TrackSource.SYNCED,
            uri = "vibemusic-sync://youtube_music/abcdefghijk",
            filePath = ""
        )

        assertFalse(TrackAvailabilityPolicy.isAvailableOffline(track))
        assertFalse(TrackAvailabilityPolicy.isDownloaded(track))
    }

    @Test
    fun downloadedTrackIsAvailableOnlyWhileItsFileExists() {
        val file = File.createTempFile("vibemusic-availability-", ".m4a")
        try {
            val present = track(
                source = TrackSource.DOWNLOADED,
                uri = file.toURI().toString(),
                filePath = file.absolutePath
            )
            assertTrue(TrackAvailabilityPolicy.isAvailableOffline(present))
            assertTrue(TrackAvailabilityPolicy.isDownloaded(present))

            file.delete()
            assertFalse(TrackAvailabilityPolicy.isAvailableOffline(present))
            assertFalse(TrackAvailabilityPolicy.isDownloaded(present))
        } finally {
            file.delete()
        }
    }

    @Test
    fun localMediaStoreAudioRemainsPlayableOffline() {
        val local = track(
            source = TrackSource.LOCAL,
            uri = "content://media/external/audio/media/42",
            filePath = ""
        )

        assertTrue(TrackAvailabilityPolicy.isAvailableOffline(local))
        assertFalse(TrackAvailabilityPolicy.isDownloaded(local))
    }

    private fun track(source: TrackSource, uri: String, filePath: String) = TrackEntity(
        title = "Test track",
        artist = "Test artist",
        uri = uri,
        filePath = filePath,
        source = source
    )
}
