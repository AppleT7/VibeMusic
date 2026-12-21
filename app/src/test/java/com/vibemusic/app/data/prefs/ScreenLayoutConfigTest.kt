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
            actions = listOf(LayoutAction("custom", "Своя кнопка", "star", false, LayoutActionCommand.OPEN_EQUALIZER))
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

    @Test fun legacyV1ActionsRemainReadable() {
        val current = ScreenLayoutConfig().serialize().split("|")
        val encodedAction = listOf("shuffle", "Перемешать", "shuffle", "1")
            .joinToString(",") {
                java.util.Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(it.toByteArray(Charsets.UTF_8))
            }
        val legacy = (current.take(8) + encodedAction).joinToString("|").replaceFirst("v2", "v1")
        val restored = ScreenLayoutConfig.deserialize(legacy)
        assertEquals(LayoutActionCommand.SHUFFLE_LIBRARY, restored.actions.single().command)
    }

    @Test fun everyScreenKeepsAtLeastOneVisibleSection() {
        val everySection = ScreenLayoutCatalog.sections.values.flatten().map { it.id }.toSet()
        val config = ScreenLayoutConfig(hiddenSections = everySection).normalized()
        LayoutScreen.values().forEach { screen ->
            assertTrue(config.orderedSections(screen).isNotEmpty())
        }
    }

    @Test fun actionsAreClampedToSafeLimits() {
        val actions = (1..20).map { index ->
            LayoutAction("id_$index", "Кнопка $index".repeat(12), "icon".repeat(12))
        }
        val config = ScreenLayoutConfig(presetId = "p".repeat(100), actions = actions).normalized()
        assertEquals(48, config.presetId.length)
        assertEquals(12, config.actions.size)
        assertTrue(config.actions.all { it.id.length <= 40 && it.title.length <= 48 && it.icon.length <= 32 })
    }

    @Test fun malformedSerializationFallsBackSafely() {
        assertEquals(ScreenLayoutConfig(), ScreenLayoutConfig.deserialize("not a config"))
        assertEquals(ScreenLayoutConfig(), ScreenLayoutConfig.deserialize(null))
    }
}
