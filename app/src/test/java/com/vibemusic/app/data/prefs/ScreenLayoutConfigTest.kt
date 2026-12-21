package com.vibemusic.app.data.prefs

import org.junit.Assert.*
import org.junit.Test

class ScreenLayoutConfigTest {
    @Test fun serializationRoundTripPreservesAllSettings() {
        val original = ScreenLayoutConfig(
            presetId = "custom test",
            hiddenSections = setOf("charts", "history"),
            cardStyle = LayoutCardStyle.COVER_FIRST,
            density = LayoutDensity.COMPACT,
            headerStyle = LayoutHeaderStyle.CENTERED,
            navigationStyle = LayoutNavigationStyle.FLOATING,
            actions = listOf(LayoutAction("custom", "Своя кнопка", "star", false))
        ).normalized()
        assertEquals(original, ScreenLayoutConfig.deserialize(original.serialize()))
    }

    @Test fun clampsUnknownAndDuplicateSectionsAndActions() {
        val config = ScreenLayoutConfig(
            sectionOrder = mapOf(LayoutScreen.HOME to listOf("recent", "recent", "unknown")),
            hiddenSections = setOf("not-a-section", "recent"),
            actions = listOf(LayoutAction("same", "Первая", "star"), LayoutAction("same", "Вторая", "heart"))
        ).normalized()
        assertEquals(config.sectionOrder.getValue(LayoutScreen.HOME).size, config.sectionOrder.getValue(LayoutScreen.HOME).distinct().size)
        assertFalse(config.hiddenSections.contains("not-a-section"))
        assertEquals(1, config.actions.size)
        assertEquals("Первая", config.actions.single().title)
    }

    @Test fun presetsAreUniqueAndComplete() {
        val presets = ScreenLayoutCatalog.presets
        assertEquals(6, presets.size)
        assertEquals(6, presets.map { it.second.presetId }.distinct().size)
        assertEquals(6, presets.map { it.first }.distinct().size)
        presets.forEach { (_, config) ->
            assertEquals(LayoutScreen.values().toSet(), config.sectionOrder.keys)
            config.sectionOrder.forEach { (screen, ids) ->
                assertEquals(ScreenLayoutCatalog.sections.getValue(screen).map { it.id }.toSet(), ids.toSet())
            }
        }
    }

    @Test fun everyScreenHasValidSectionsAndDefaultActions() {
        assertEquals(LayoutScreen.values().toSet(), defaultSectionOrder().keys)
        ScreenLayoutCatalog.sections.forEach { (_, sections) ->
            assertTrue(sections.isNotEmpty())
            assertEquals(sections.map { it.id }.size, sections.map { it.id }.distinct().size)
        }
        assertTrue(defaultActions().isNotEmpty())
    }

    @Test fun malformedSerializationFallsBackSafely() {
        assertEquals(ScreenLayoutConfig(), ScreenLayoutConfig.deserialize("not a config"))
        assertEquals(ScreenLayoutConfig(), ScreenLayoutConfig.deserialize(null))
    }
}
