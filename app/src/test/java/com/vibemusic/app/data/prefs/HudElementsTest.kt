package com.vibemusic.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HudElementsTest {

    @Test
    fun allWidgetsHaveLabelsDefaultLayoutsAndCategory() {
        assertTrue("Expected at least 20 HUD widgets", HudElements.allIds.size >= 20)
        assertEquals(HudElements.allIds.size, HudElements.allIds.toSet().size)

        val categorized = HudElements.categories.flatMap { it.second }
        assertEquals(HudElements.allIds.toSet(), categorized.toSet())
        assertEquals(categorized.size, categorized.toSet().size)

        HudElements.allIds.forEach { id ->
            assertNotNull("Missing label for $id", HudElements.labels[id])
            assertTrue("Blank label for $id", HudElements.labels.getValue(id).isNotBlank())
            assertNotNull("Missing default layout for $id", HudElements.defaultLayouts[id])
        }
    }

    @Test
    fun normalizeClampsOutOfRangeValuesAndPreservesVisibility() {
        val raw = mapOf(
            HudElements.ARTWORK to HudElementLayout(xFraction = 1.5f, yFraction = -0.4f, scale = 4.0f, alpha = 0.01f, visible = true),
            HudElements.CAR_MODE_BTN to HudElementLayout(xFraction = 0.42f, yFraction = 0.61f, scale = 1.15f, alpha = 0.88f, visible = false),
            HudElements.LYRICS_CARD to HudElementLayout(xFraction = Float.NaN, yFraction = Float.POSITIVE_INFINITY, scale = 0.1f, alpha = 2.0f, visible = true)
        )

        val normalized = HudElements.normalize(raw)

        assertEquals(HudElements.allIds.size, normalized.size)
        assertEquals(1.0f, normalized.getValue(HudElements.ARTWORK).xFraction, 0.0001f)
        assertEquals(0.0f, normalized.getValue(HudElements.ARTWORK).yFraction, 0.0001f)
        assertEquals(2.5f, normalized.getValue(HudElements.ARTWORK).scale, 0.0001f)
        assertEquals(0.05f, normalized.getValue(HudElements.ARTWORK).alpha, 0.0001f)
        assertEquals(false, normalized.getValue(HudElements.CAR_MODE_BTN).visible)
        assertEquals(0.5f, normalized.getValue(HudElements.LYRICS_CARD).xFraction, 0.0001f)
        assertEquals(0.5f, normalized.getValue(HudElements.LYRICS_CARD).yFraction, 0.0001f)
        assertEquals(0.4f, normalized.getValue(HudElements.LYRICS_CARD).scale, 0.0001f)
        assertEquals(1.0f, normalized.getValue(HudElements.LYRICS_CARD).alpha, 0.0001f)
    }

    @Test
    fun allPresetsIncludingSoundCloudNormalizeCleanly() {
        val keys = HudElements.presets.map { it.key }.toSet()
        assertTrue(keys.contains("classic"))
        assertTrue(keys.contains("soundcloud"))
        assertTrue(keys.contains("bottom"))
        assertTrue(keys.contains("minimal"))
        assertTrue(keys.contains("cyber"))

        HudElements.presets.forEach { preset ->
            val layouts = HudElements.presetLayouts(preset.key)
            assertEquals(HudElements.allIds.toSet(), layouts.keys)
            layouts.values.forEach { l ->
                assertTrue(l.xFraction in 0f..1f)
                assertTrue(l.yFraction in 0f..1f)
                assertTrue(l.scale in 0.4f..2.5f)
                assertTrue(l.alpha in 0.05f..1f)
            }
        }
    }
}
