package com.vibemusic.app

import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.HomeCardsStyle
import com.vibemusic.app.data.prefs.HomeHeaderStyle
import com.vibemusic.app.data.prefs.HomeLayoutConfig
import com.vibemusic.app.data.prefs.HomeLayoutPresets
import com.vibemusic.app.data.prefs.HomeSectionId
import com.vibemusic.app.data.prefs.HomeShortcutsStyle
import com.vibemusic.app.data.prefs.HomeWaveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutConfigTest {

    @Test
    fun allStylePresetsProduceDistinctLayouts() {
        val configs = AppStylePreset.entries.map { HomeLayoutPresets.forStylePreset(it) }
        val encoded = configs.map { it.encode() }.toSet()
        assertEquals(AppStylePreset.entries.size, encoded.size)
        configs.forEach { cfg ->
            assertEquals(HomeSectionId.entries.size, cfg.normalized().sectionOrder.size)
            assertTrue(cfg.hiddenSections.isEmpty())
        }
    }

    @Test
    fun spotifyAndAppleAndYandexAndSoundCloudHaveAuthenticShapes() {
        val spotify = HomeLayoutPresets.forStylePreset(AppStylePreset.SPOTIFY)
        assertEquals(HomeHeaderStyle.SPOTIFY_PILLS, spotify.headerStyle)
        assertEquals(HomeShortcutsStyle.SPOTIFY_GRID_2X3, spotify.shortcutsStyle)
        assertEquals(HomeCardsStyle.SPOTIFY_SQUARES, spotify.cardsStyle)
        assertEquals(HomeSectionId.SHORTCUTS, spotify.sectionOrder.first())

        val yandex = HomeLayoutPresets.forStylePreset(AppStylePreset.YANDEX)
        assertEquals(HomeWaveStyle.YANDEX_HERO, yandex.waveStyle)
        assertEquals(HomeSectionId.WAVE, yandex.sectionOrder.first())

        val apple = HomeLayoutPresets.forStylePreset(AppStylePreset.APPLE)
        assertEquals(HomeHeaderStyle.APPLE_EDITORIAL, apple.headerStyle)
        assertEquals(HomeCardsStyle.APPLE_SHOWCASE, apple.cardsStyle)
        assertEquals(HomeSectionId.MIXES, apple.sectionOrder.first())

        val sc = HomeLayoutPresets.forStylePreset(AppStylePreset.SOUNDCLOUD)
        assertEquals(HomeHeaderStyle.SOUNDCLOUD_TABS, sc.headerStyle)
        assertEquals(HomeShortcutsStyle.SOUNDCLOUD_FEED, sc.shortcutsStyle)
        assertEquals(HomeCardsStyle.SOUNDCLOUD_DENSE, sc.cardsStyle)
    }

    @Test
    fun encodeDecodeRoundtripPreservesOrderAndHiddenSections() {
        val original = HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.APPLE_EDITORIAL,
            waveStyle = HomeWaveStyle.DEEZER_FLOW,
            shortcutsStyle = HomeShortcutsStyle.SOUNDCLOUD_FEED,
            cardsStyle = HomeCardsStyle.YANDEX_BENTO,
            sectionOrder = listOf(
                HomeSectionId.CHARTS,
                HomeSectionId.MIXES,
                HomeSectionId.WAVE,
                HomeSectionId.SHORTCUTS,
                HomeSectionId.ADDED,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.RECENT,
                HomeSectionId.RECOMMENDATIONS
            ),
            hiddenSections = setOf(HomeSectionId.RECOMMENDATIONS, HomeSectionId.ADDED)
        )
        val decoded = HomeLayoutConfig.decode(original.encode())
        assertEquals(original, decoded)
    }

    @Test
    fun decodeMalformedOrEmptyReturnsFallback() {
        val fallback = HomeLayoutPresets.forStylePreset(AppStylePreset.SPOTIFY)
        assertEquals(fallback, HomeLayoutConfig.decode(null, fallback))
        assertEquals(fallback, HomeLayoutConfig.decode("", fallback))
        assertEquals(fallback, HomeLayoutConfig.decode("hl0|bad|data", fallback))
        assertEquals(fallback, HomeLayoutConfig.decode("hl1|NO_SUCH|NO_SUCH|NO_SUCH|NO_SUCH||", fallback))
    }

    @Test
    fun normalizedDeduplicatesAndCompletesMissingSections() {
        val partial = HomeLayoutConfig(
            sectionOrder = listOf(HomeSectionId.CHARTS, HomeSectionId.CHARTS, HomeSectionId.MIXES)
        ).normalized()
        assertEquals(HomeSectionId.entries.size, partial.sectionOrder.size)
        assertEquals(HomeSectionId.CHARTS, partial.sectionOrder[0])
        assertEquals(HomeSectionId.MIXES, partial.sectionOrder[1])
        assertEquals(HomeSectionId.entries.toSet(), partial.sectionOrder.toSet())
    }

    @Test
    fun moveAndToggleHelpersWorkCorrectly() {
        val base = HomeLayoutPresets.forStylePreset(AppStylePreset.VIBEMUSIC)
        val movedDown = base.moveSectionDown(HomeSectionId.WAVE)
        assertEquals(HomeSectionId.SHORTCUTS, movedDown.sectionOrder[0])
        assertEquals(HomeSectionId.WAVE, movedDown.sectionOrder[1])

        val movedBackUp = movedDown.moveSectionUp(HomeSectionId.WAVE)
        assertEquals(base.sectionOrder, movedBackUp.sectionOrder)

        val cannotMoveTopUp = base.moveSectionUp(base.sectionOrder.first())
        assertEquals(base.sectionOrder, cannotMoveTopUp.sectionOrder)

        val hidden = base.withSectionVisible(HomeSectionId.CHARTS, false)
        assertFalse(hidden.isVisible(HomeSectionId.CHARTS))
        val shown = hidden.withSectionVisible(HomeSectionId.CHARTS, true)
        assertTrue(shown.isVisible(HomeSectionId.CHARTS))
    }
}
