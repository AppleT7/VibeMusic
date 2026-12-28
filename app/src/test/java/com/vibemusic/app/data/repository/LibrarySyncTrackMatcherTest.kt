package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.remote.LibraryTrackIdentity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySyncTrackMatcherTest {

    private val ytIdentity = LibraryTrackIdentity("youtube_music", "AAAAAAAAAAA")

    @Test
    fun genericArtistLocalTrackMatchesAtBoundaryAndRejectsOutside12s() {
        val local = TrackEntity(
            id = 1L,
            title = "Ночной город",
            artist = "<unknown>",
            durationMs = 180_000L,
            uri = "content://media/external/audio/media/1",
            source = TrackSource.LOCAL
        )
        assertTrue(
            LibrarySyncTrackMatcher.matchesFuzzyExisting(
                candidate = local,
                identity = ytIdentity,
                title = "Ночной город",
                artist = "Some Artist",
                durationMs = 192_000L,
                mappingCompatible = true
            )
        )
        assertFalse(
            LibrarySyncTrackMatcher.matchesFuzzyExisting(
                candidate = local,
                identity = ytIdentity,
                title = "Ночной город",
                artist = "Some Artist",
                durationMs = 192_001L,
                mappingCompatible = true
            )
        )
    }

    @Test
    fun genericArtistDoesNotMatchNonGenericLocalWithDifferentArtist() {
        val local = TrackEntity(
            id = 2L,
            title = "Домой",
            artist = "Real Local Artist",
            durationMs = 180_000L,
            uri = "content://media/external/audio/media/2",
            source = TrackSource.LOCAL
        )
        assertFalse(
            LibrarySyncTrackMatcher.matchesFuzzyExisting(
                candidate = local,
                identity = ytIdentity,
                title = "Домой",
                artist = "Cloud Artist",
                durationMs = 180_000L,
                mappingCompatible = true
            )
        )
    }

    @Test
    fun downloadedTrackMatchesByAliasAndCleanTitle() {
        val downloaded = TrackEntity(
            id = 3L,
            title = "Алмазы (Official Audio)",
            artist = "Пятёрка",
            durationMs = 152_000L,
            uri = "file:///music/almaz.m4a",
            filePath = "/music/almaz.m4a",
            source = TrackSource.DOWNLOADED
        )
        assertTrue(
            LibrarySyncTrackMatcher.matchesFuzzyExisting(
                candidate = downloaded,
                identity = ytIdentity,
                title = "Алмазы",
                artist = "5opka",
                durationMs = 154_000L,
                mappingCompatible = true
            )
        )
        // Incompatible existing mapping blocks merge
        assertFalse(
            LibrarySyncTrackMatcher.matchesFuzzyExisting(
                candidate = downloaded,
                identity = ytIdentity,
                title = "Алмазы",
                artist = "5opka",
                durationMs = 154_000L,
                mappingCompatible = false
            )
        )
    }

    @Test
    fun unknownDurationsStayCompatible() {
        assertTrue(LibrarySyncTrackMatcher.isDurationCompatible(0L, 200_000L))
        assertTrue(LibrarySyncTrackMatcher.isDurationCompatible(180_000L, 0L))
        assertTrue(LibrarySyncTrackMatcher.isDurationCompatible(180_000L, 180_000L))
    }
}
