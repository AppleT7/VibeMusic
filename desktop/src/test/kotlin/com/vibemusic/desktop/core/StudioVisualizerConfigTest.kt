package com.vibemusic.desktop.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StudioVisualizerConfigTest {
    @Test fun allModesAndColorModesAreRepresented() {
        assertEquals(8, StudioVisualizerMode.entries.size)
        assertEquals(5, StudioVisualizerColorMode.entries.size)
    }

    @Test fun normalizationClampsAndRepairsInvalidValues() {
        val value = StudioVisualizerConfig(barCount = 100, sensitivity = Float.NaN, smoothing = -1f, opacity = 4f, bassBoost = 9f).normalized()
        assertEquals(64, value.barCount)
        assertEquals(1.2f, value.sensitivity)
        assertEquals(0f, value.smoothing)
        assertEquals(1f, value.opacity)
        assertEquals(2f, value.bassBoost)
    }

    @Test fun presetsAreSymmetricAndCustomizable() {
        assertEquals(6, StudioVisualizerPresets.builtIns.size)
        assertEquals(setOf("VibeMusic", "SoundCloud", "Spotify", "Яндекс Музыка", "Apple Music", "Deezer"), StudioVisualizerPresets.builtIns.map { it.name }.toSet())
        assertTrue(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "GRADIENT" })
        assertTrue(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "CUSTOM" })
    }

    @Test fun namedPresetCrudRoundTripsWithoutBuiltIns() {
        val saved = StudioVisualizerPresetStore.save(emptyList(), "  My Wave  ", StudioVisualizerConfig(mode = "RING"), "user-1")
        val encoded = StudioVisualizerPresetStore.encode(saved)
        val decoded = StudioVisualizerPresetStore.decode(encoded)
        assertEquals("My Wave", decoded.single().name)
        assertEquals("RING", decoded.single().config.mode)
        assertEquals("Renamed", StudioVisualizerPresetStore.rename(decoded, "user-1", "Renamed").single().name)
        assertTrue(StudioVisualizerPresetStore.delete(decoded, "user-1").isEmpty())
        assertFalse(StudioVisualizerPresetStore.delete(decoded, "missing").isNotEmpty())
    }

    @Test fun malformedStoredJsonFallsBackToEmpty() {
        assertTrue(StudioVisualizerPresetStore.decode("{bad").isEmpty())
    }
}
