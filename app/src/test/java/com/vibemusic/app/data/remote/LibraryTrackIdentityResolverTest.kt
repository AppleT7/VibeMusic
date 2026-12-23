package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryTrackIdentityResolverTest {
    @Test
    fun mapsAndroidItunesRemoteIdsToSharedItunesIdentity() {
        assertEquals(
            LibraryTrackIdentity("itunes", "123456789"),
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("itunes_123456789")
        )
        assertEquals(
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("itunes", "123456789"),
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("itunes", "itunes_123456789")
        )
    }

    @Test
    fun mapsAppleMusicCatalogueIdsFromOtherPlatforms() {
        assertEquals(
            LibraryTrackIdentity("apple_music", "1234567890"),
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("apple_music", "1234567890")
        )
        assertNull(LibraryTrackIdentityResolver.fromDownloadedRemoteId("apple_music", "https://music.example/track/1"))
    }

    @Test
    fun resolvesMetadataOnlyRowsWithoutTreatingThemAsDownloads() {
        val synced = TrackEntity(
            title = "Cloud metadata",
            artist = "Artist",
            uri = "vibemusic-sync://apple_music/1234567890",
            filePath = "",
            source = TrackSource.SYNCED,
            remoteId = "1234567890",
            remoteProvider = "apple_music"
        )
        assertEquals(
            LibraryTrackIdentity("apple_music", "1234567890"),
            LibraryTrackIdentityResolver.fromDownloadedTrack(synced)
        )
    }

    @Test
    fun mapsYoutubeMusicIdsOnlyWhenTheProviderIsExplicit() {
        assertEquals(
            LibraryTrackIdentity("youtube_music", "dQw4w9WgXcQ"),
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("youtube_music", "dQw4w9WgXcQ")
        )
    }

    @Test
    fun mapsOrdinaryYoutubeIdsToTheSeparateYoutubeProvider() {
        assertEquals(
            LibraryTrackIdentity("youtube", "dQw4w9WgXcQ"),
            LibraryTrackIdentityResolver.fromDownloadedRemoteId("youtube", "dQw4w9WgXcQ")
        )
    }

    @Test
    fun rejectsAmbiguousYoutubeIdsWithoutAProvider() {
        assertNull(LibraryTrackIdentityResolver.fromDownloadedRemoteId("dQw4w9WgXcQ"))
    }

    @Test
    fun rejectsInvalidOrTemporaryRemoteIds() {
        listOf(null, "", "itunes_0", "itunes_not-a-number", "https://cdn.example/audio.mp3", "local:abcdef", "12345")
            .forEach { assertNull(LibraryTrackIdentityResolver.fromDownloadedRemoteId(it)) }
    }

    @Test
    fun doesNotPromoteLocalFilesystemTracksEvenIfRemoteIdLooksValid() {
        val track = TrackEntity(
            title = "Local file",
            artist = "Local artist",
            uri = "content://media/external/audio/1",
            filePath = "/music/local.mp3",
            source = TrackSource.LOCAL,
            remoteId = "dQw4w9WgXcQ"
        )
        assertNull(LibraryTrackIdentityResolver.fromDownloadedTrack(track))
    }

    @Test
    fun downloadedTracksUseOnlyKnownStableProviderIds() {
        val track = TrackEntity(
            title = "Downloaded",
            artist = "Artist",
            uri = "file:///data/music/song.mp3",
            filePath = "/data/music/song.mp3",
            source = TrackSource.DOWNLOADED,
            remoteId = "itunes_321",
            remoteProvider = "itunes"
        )
        assertEquals(
            LibraryTrackIdentity("itunes", "321"),
            LibraryTrackIdentityResolver.fromDownloadedTrack(track)
        )
    }

    @Test
    fun normalizesCommunityUuidIdentity() {
        assertEquals(
            LibraryTrackIdentity("community", "550e8400-e29b-41d4-a716-446655440000"),
            LibraryTrackIdentityResolver.fromCommunityTrackId("550E8400-E29B-41D4-A716-446655440000")
        )
        assertNull(LibraryTrackIdentityResolver.fromCommunityTrackId("community:not-a-uuid"))
    }
}
