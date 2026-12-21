package com.vibemusic.app

import com.vibemusic.app.data.local.TrackMetadataCleaner
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMetadataCleanerTest {

    @Test
    fun fixesReversedSoundCloud5opkaReuploads() {
        assertEquals("Хайп" to "5opka", TrackMetadataCleaner.cleanTitleAndArtist("Хайп — 5opka", "whiterr33"))
        assertEquals("СЛАВА БОССУ" to "5opka", TrackMetadataCleaner.cleanTitleAndArtist("СЛАВА БОССУ — 5opka", "whiterr33"))
        assertEquals("Дай мне всё" to "5opka", TrackMetadataCleaner.cleanTitleAndArtist("Дай мне всё — 5opka", "whiterr33"))
        assertEquals("Киношка" to "MellSher, 5opka", TrackMetadataCleaner.cleanTitleAndArtist("Киношка - MellSher x 5opka", "alomori⁴²"))
        assertEquals("XXL" to "5opka, MellSher", TrackMetadataCleaner.cleanTitleAndArtist("XXL — 5opka, MellSher", "whiterr33"))
        assertEquals("42" to "5opka и 6055", TrackMetadataCleaner.cleanTitleAndArtist("42 — 5opka и 6055", "user"))
        assertEquals("Дай мне всё" to "Пятёрка", TrackMetadataCleaner.cleanTitleAndArtist("Дай мне всё - Пятёрка", "whiterr33"))
    }

    @Test
    fun preservesNormalArtistDashTitleOrder() {
        assertEquals(
            "ХЛАМИДИЯ (Хит 2022)" to "5opka, MellSher",
            TrackMetadataCleaner.cleanTitleAndArtist("5opka, MellSher - ХЛАМИДИЯ (Хит 2022)", "biVrotik")
        )
        assertEquals(
            "Гуманитарие" to "MellSher, 5opka",
            TrackMetadataCleaner.cleanTitleAndArtist("MellSher & 5opka — Гуманитарие", "Новая Школа")
        )
        assertEquals(
            "Lose Yourself" to "Eminem",
            TrackMetadataCleaner.cleanTitleAndArtist("Eminem - Lose Yourself", "RandomUploader")
        )
    }

    @Test
    fun swapsAlreadyParsedTitleAndArtistWhenAuthoritativeArtistIsInTitle() {
        assertEquals(
            "Хайп" to "5opka",
            TrackMetadataCleaner.normalizeSwappedTitleArtist("5opka", "Хайп", setOf("5opka"))
        )
        assertEquals(
            "Хайп (Remix)" to "5opka",
            TrackMetadataCleaner.normalizeSwappedTitleArtist("5opka (Remix)", "Хайп", setOf("5opka"))
        )
        assertEquals(
            "Lose Yourself" to "Eminem",
            TrackMetadataCleaner.normalizeSwappedTitleArtist("Lose Yourself", "Eminem", setOf("eminem"))
        )
    }
}
