package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class LibrarySyncSnapshotFactoryTest {
    @Test
    fun createsProviderBackedTrackSnapshotWithoutLocalPathsOrStreamUrls() {
        val track = TrackEntity(
            title = "  Song title  ",
            artist = " Artist ",
            album = " Album ",
            durationMs = 180_000L,
            uri = "file:///private/device/music/song.mp3",
            filePath = "/private/device/music/song.mp3",
            artworkUri = "https://cdn.example.test/cover.jpg",
            source = TrackSource.DOWNLOADED,
            remoteId = "dQw4w9WgXcQ",
            remoteProvider = "youtube_music"
        )

        val snapshot = LibrarySyncSnapshotFactory.track(track)

        assertNotNull(snapshot)
        assertEquals("youtube_music", snapshot!!.provider)
        assertEquals("dQw4w9WgXcQ", snapshot.providerTrackId)
        assertEquals("Song title", snapshot.title)
        assertEquals("Artist", snapshot.artist)
        assertEquals("https://cdn.example.test/cover.jpg", snapshot.artworkUrl)
        assertEquals("youtube_music:dQw4w9WgXcQ", snapshot.entityKey)
    }

    @Test
    fun rejectsLocalFilesAndLegacyAmbiguousVideoIds() {
        val local = TrackEntity(
            title = "Local song",
            artist = "Artist",
            uri = "content://media/external/audio/1",
            filePath = "/private/device/music/local.mp3",
            source = TrackSource.LOCAL,
            remoteId = "dQw4w9WgXcQ",
            remoteProvider = "youtube"
        )
        val legacy = TrackEntity(
            title = "Old remote song",
            artist = "Artist",
            uri = "file:///private/device/music/old.mp3",
            filePath = "/private/device/music/old.mp3",
            source = TrackSource.DOWNLOADED,
            remoteId = "dQw4w9WgXcQ"
        )

        assertNull(LibrarySyncSnapshotFactory.track(local))
        assertNull(LibrarySyncSnapshotFactory.track(legacy))
    }

    @Test
    fun excludesNonPublicArtworkPathsAndCapsMetadata() {
        val track = TrackEntity(
            title = "Song",
            artist = "Artist",
            durationMs = Long.MAX_VALUE,
            uri = "file:///private/music/song.mp3",
            filePath = "/private/music/song.mp3",
            artworkUri = "file:///private/music/cover.jpg",
            source = TrackSource.DOWNLOADED,
            remoteId = "itunes_321",
            remoteProvider = "itunes"
        )

        val snapshot = LibrarySyncSnapshotFactory.track(track)

        assertNotNull(snapshot)
        assertNull(snapshot!!.artworkUrl)
        assertEquals(86_400_000L, snapshot.durationMs)
    }

    @Test
    fun playlistItemAndHistoryUseStableUuidReferences() {
        val playlist = PlaylistEntity(
            id = 4,
            name = "Road trip",
            syncId = "550e8400-e29b-41d4-a716-446655440000"
        )
        val item = PlaylistTrackCrossRef(
            playlistId = playlist.id,
            trackId = 9,
            position = 3,
            syncId = "550e8400-e29b-41d4-a716-446655440001"
        )
        val track = TrackEntity(
            id = 9,
            title = "Song",
            artist = "Artist",
            uri = "file:///private/music/song.mp3",
            source = TrackSource.DOWNLOADED,
            remoteId = "itunes_321",
            remoteProvider = "itunes"
        )
        val event = PlayEventEntity(
            id = 12,
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            startedAt = 1_700_000_000_000L,
            listenedMs = 42_000L,
            completed = false,
            syncId = "550e8400-e29b-41d4-a716-446655440002"
        )

        val playlistItem = LibrarySyncSnapshotFactory.playlistItem(playlist, item, track)
        val history = LibrarySyncSnapshotFactory.history(event, track)

        assertNotNull(playlistItem)
        assertEquals("550e8400-e29b-41d4-a716-446655440001", playlistItem!!.id)
        assertEquals(3, playlistItem.position)
        assertEquals(playlist.syncId, playlistItem.playlistId)
        assertNotNull(history)
        assertEquals(event.syncId, history!!.id)
        assertEquals(42_000L, history.listenedMs)
    }
}
