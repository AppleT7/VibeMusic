package com.vibemusic.app.ui.components

import com.vibemusic.app.data.prefs.VisualizerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerStudioTest {

    @Test
    fun configEncodeDecodeRoundtripAndClamping() {
        val raw = VisualizerStudioConfig(
            mode = VisualizerStudioMode.SOUNDCLOUD_WAVE,
            barCount = 999,
            sensitivity = 9.0f,
            smoothing = -2.0f,
            thicknessDp = 20.0f,
            cornerRadiusDp = -1.0f,
            opacity = 0.01f,
            bassBoost = 5.0f,
            colorMode = VisualizerColorMode.GRADIENT,
            primaryHex = 0xFFFF5500,
            secondaryHex = 0xFF38BDF8
        )
        val decoded = VisualizerStudioConfig.decode(raw.encode())
        assertNotNull(decoded)
        assertEquals(VisualizerStudioMode.SOUNDCLOUD_WAVE, decoded!!.mode)
        assertEquals(64, decoded.barCount)
        assertEquals(2.5f, decoded.sensitivity, 0.001f)
        assertEquals(0.0f, decoded.smoothing, 0.001f)
        assertEquals(8.0f, decoded.thicknessDp, 0.001f)
        assertEquals(0.0f, decoded.cornerRadiusDp, 0.001f)
        assertEquals(0.18f, decoded.opacity, 0.001f)
        assertEquals(2.0f, decoded.bassBoost, 0.001f)
        assertEquals(VisualizerColorMode.GRADIENT, decoded.colorMode)
        assertEquals(0xFFFF5500, decoded.primaryHex)
        assertEquals(0xFF38BDF8, decoded.secondaryHex)
    }

    @Test
    fun userPresetsCrudAndPersistence() {
        val sc = VisualizerStudioPresets.builtIns.first { it.id == "bi_soundcloud" }
        var users = VisualizerStudioPresets.addUserPreset(emptyList(), "Ночной", sc.config, id = "u1")
        users = VisualizerStudioPresets.addUserPreset(users, "Ночной", sc.config.copy(barCount = 24), id = "u2")
        assertEquals(2, users.size)
        assertEquals("Ночной 2", users[1].name)

        users = VisualizerStudioPresets.renameUserPreset(users, "u1", "Мой SoundCloud")
        assertEquals("Мой SoundCloud", users[0].name)

        users = VisualizerStudioPresets.duplicateUserPreset(VisualizerStudioPresets.builtIns + users, "u1", newId = "u3")
        assertEquals(3, users.size)
        assertTrue(users[2].name.startsWith("Мой SoundCloud"))

        val encoded = VisualizerStudioPresets.encodeUserList(users)
        val decoded = VisualizerStudioPresets.decodeUserList(encoded)
        assertEquals(3, decoded.size)
        assertEquals("Мой SoundCloud", decoded[0].name)

        val afterDelete = VisualizerStudioPresets.deleteUserPreset(decoded, "u2")
        assertEquals(2, afterDelete.size)
        assertTrue(afterDelete.none { it.id == "u2" })

        val builtInSafe = VisualizerStudioPresets.deleteUserPreset(VisualizerStudioPresets.builtIns, "bi_soundcloud")
        assertEquals(VisualizerStudioPresets.builtIns.size, builtInSafe.size)
    }

    @Test
    fun legacyMappingMatchesAllModes() {
        assertEquals(VisualizerStudioMode.OFF, VisualizerStudioConfig.fromLegacy(VisualizerStyle.OFF).mode)
        assertEquals(VisualizerStudioMode.BARS, VisualizerStudioConfig.fromLegacy(VisualizerStyle.BARS).mode)
        assertEquals(VisualizerStudioMode.SMOOTH_WAVE, VisualizerStudioConfig.fromLegacy(VisualizerStyle.WAVE).mode)
        assertEquals(VisualizerStudioMode.RING, VisualizerStudioConfig.fromLegacy(VisualizerStyle.RING).mode)
    }

    @Test
    fun customColorModeRoundtripAndAllPlatformPresetsExist() {
        val cfg = VisualizerStudioConfig(
            mode = VisualizerStudioMode.BARS,
            colorMode = VisualizerColorMode.CUSTOM,
            primaryHex = 0xFFFF5500,
            secondaryHex = 0xFFFA243C
        )
        val decoded = VisualizerStudioConfig.decode(cfg.encode())
        assertNotNull(decoded)
        assertEquals(VisualizerColorMode.CUSTOM, decoded!!.colorMode)
        assertEquals(0xFFFF5500, decoded.primaryHex)

        val names = VisualizerStudioPresets.builtIns.map { it.name }.toSet()
        listOf("VibeMusic", "SoundCloud", "Spotify", "Яндекс Музыка", "Apple Music", "Deezer", "Клуб / Фон").forEach { required ->
            assertTrue("Missing built-in preset: $required", required in names)
        }
    }

    @Test
    fun vs2RoundtripAndLegacyVs1Decode() {
        val v2 = VisualizerStudioConfig(
            mode = VisualizerStudioMode.MIRRORED_BARS,
            colorMode = VisualizerColorMode.RAINBOW,
            placement = VisualizerPlacement.FULL_BACKGROUND,
            heightDp = 300,
            glowIntensity = 2.0f,
            barGapDp = 12.0f,
            mirrorReflection = false,
            symmetric = true,
            peakCaps = false,
            autoGain = true
        )
        val decodedV2 = VisualizerStudioConfig.decode(v2.encode())
        assertNotNull(decodedV2)
        assertEquals(VisualizerColorMode.RAINBOW, decodedV2!!.colorMode)
        assertEquals(VisualizerPlacement.FULL_BACKGROUND, decodedV2.placement)
        assertEquals(220, decodedV2.heightDp)
        assertEquals(1.0f, decodedV2.glowIntensity, 0.001f)
        assertEquals(8.0f, decodedV2.barGapDp, 0.001f)
        assertEquals(false, decodedV2.mirrorReflection)
        assertEquals(true, decodedV2.symmetric)
        assertEquals(false, decodedV2.peakCaps)
        assertEquals(true, decodedV2.autoGain)

        val legacyVs1 = "vs1|BARS|32|1.250|0.550|3.200|3.000|0.920|0.800|CUSTOM|ffff5500|ff38bdf8"
        val decodedV1 = VisualizerStudioConfig.decode(legacyVs1)
        assertNotNull(decodedV1)
        assertEquals(VisualizerStudioMode.BARS, decodedV1!!.mode)
        assertEquals(VisualizerColorMode.CUSTOM, decodedV1.colorMode)
        assertEquals(VisualizerPlacement.BELOW_COVER, decodedV1.placement)
        assertEquals(84, decodedV1.heightDp)
    }
}
