package com.vibemusic.app.ui.screens

import com.vibemusic.app.data.prefs.AppStylePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLibraryStyleMapperTest {

    @Test
    fun everyPresetUsesItsExistingThemeColorTokens() {
        AppStylePreset.entries.forEach { preset ->
            val style = SearchLibraryStyleMapper.from(preset)
            assertEquals(preset.accentHex, style.accentHex)
            assertEquals(preset.bgHex, style.backgroundHex)
            assertEquals(preset.surfaceHex, style.surfaceHex)
            assertEquals(preset.cardHex, style.cardHex)
            assertEquals(preset.textHex, style.textHex)
        }
    }

    @Test
    fun spotifyUsesCompactSquareDiscoveryTiles() {
        val style = SearchLibraryStyleMapper.from(AppStylePreset.SPOTIFY)
        assertEquals(SearchLibraryLayout.SPOTIFY_SQUARES, style.layout)
        assertTrue(style.compact)
        assertTrue(style.squareCategoryTiles)
        assertEquals(0, style.borderAlpha.compareTo(0f))
        assertFalse(style.useAmbientBackdrop)
    }

    @Test
    fun appleUsesEditorialHeadersAndThinDividers() {
        val style = SearchLibraryStyleMapper.from(AppStylePreset.APPLE)
        assertEquals(SearchLibraryLayout.APPLE_EDITORIAL, style.layout)
        assertTrue(style.editorialHeader)
        assertTrue(style.thinDividers)
        assertTrue(style.cardCornerRadiusDp >= 20)
        assertFalse(style.keepCategoryPalette)
    }

    @Test
    fun soundCloudUsesOrangeDenseRowsAndWaveAccent() {
        val style = SearchLibraryStyleMapper.from(AppStylePreset.SOUNDCLOUD)
        assertEquals(0xFFFF5500L, style.accentHex)
        assertEquals(SearchLibraryLayout.SOUNDCLOUD_DENSE, style.layout)
        assertEquals(6, style.rowCornerRadiusDp)
        assertTrue(style.compact)
        assertTrue(style.waveAccent)
    }

    @Test
    fun yandexAndDeezerUseRoundedBentoCardsWithTheirOwnAccents() {
        val yandex = SearchLibraryStyleMapper.from(AppStylePreset.YANDEX)
        val deezer = SearchLibraryStyleMapper.from(AppStylePreset.DEEZER)

        assertEquals(SearchLibraryLayout.YANDEX_BENTO, yandex.layout)
        assertEquals(SearchLibraryLayout.DEEZER_BENTO, deezer.layout)
        assertTrue(yandex.bentoCards)
        assertTrue(deezer.bentoCards)
        assertTrue(yandex.cardCornerRadiusDp in 18..20)
        assertTrue(deezer.cardCornerRadiusDp in 18..20)
        assertEquals(AppStylePreset.YANDEX.accentHex, yandex.accentHex)
        assertEquals(AppStylePreset.DEEZER.accentHex, deezer.accentHex)
    }
}
