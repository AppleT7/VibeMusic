package com.vibemusic.desktop.core

/**
 * Offline checks for Desktop visualizer configuration and named preset persistence.
 */
fun main() {
    check(StudioVisualizerMode.entries.map { it.name }.toSet() == setOf(
        "OFF", "BARS", "MIRRORED_BARS", "SOUNDCLOUD_WAVE", "SMOOTH_WAVE", "RING", "GLOW_PULSE", "DOTS"
    ))
    check(StudioVisualizerColorMode.entries.map { it.name }.toSet() == setOf(
        "ACCENT", "COVER", "GRADIENT", "WHITE", "CUSTOM", "RAINBOW"
    ))

    val clamped = StudioVisualizerConfig(
        barCount = 100, sensitivity = Float.NaN, smoothing = -1f,
        thicknessDp = Float.POSITIVE_INFINITY, opacity = 4f, bassBoost = 9f
    ).normalized()
    check(StudioVisualizerConfig(mode = "NOT_A_MODE", colorMode = "NOT_A_COLOR").normalized().mode == "SOUNDCLOUD_WAVE")
    check(StudioVisualizerConfig(mode = "NOT_A_MODE", colorMode = "NOT_A_COLOR").normalized().colorMode == "ACCENT")
    check(clamped.barCount == 64)
    check(clamped.sensitivity == 1.2f)
    check(clamped.smoothing == 0f)
    check(clamped.thicknessDp == 3.2f)
    check(clamped.opacity == 1f)
    check(clamped.bassBoost == 2f)

    check(StudioVisualizerPresets.builtIns.map { it.name }.toSet() == setOf(
        "VibeMusic", "SoundCloud", "Spotify", "Яндекс Музыка", "Apple Music", "Deezer", "Клуб / Фон"
    ))
    check(StudioVisualizerPresets.builtIns.size == 7)
    check(StudioVisualizerPresets.builtIns.any { it.id == "club-background" && it.config.placement == "FULL_BACKGROUND" })
    check(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "GRADIENT" })
    check(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "CUSTOM" })

    val custom = StudioVisualizerConfig(
        mode = "RING", colorMode = "GRADIENT",
        primaryHex = 0xFF123456, secondaryHex = 0xFFABCDEF
    )
    val encodedConfig = StudioVisualizerPresetStore.encodeConfig(custom)
    check(StudioVisualizerPresetStore.decodeConfig(encodedConfig) == custom.normalized())
    check(StudioVisualizerPresetStore.decodeConfig("{broken").mode == StudioVisualizerMode.SOUNDCLOUD_WAVE.name)
    val studio2 = StudioVisualizerConfig(colorMode = "RAINBOW", placement = "AROUND_COVER", heightDp = 220f, barGapDp = 8f, autoGain = true, peakCaps = true, glow = true, mirrorReflection = true, centerOutSymmetry = true)
    check(StudioVisualizerPresetStore.decodeConfig(StudioVisualizerPresetStore.encodeConfig(studio2)) == studio2.normalized())
    check(StudioVisualizerConfig(heightDp = 999f, barGapDp = -4f).normalized().let { it.heightDp == 220f && it.barGapDp == 0f })

    val legacy = StudioVisualizerPresetStore.decodeConfig("{\"mode\":\"BARS\",\"barCount\":28}")
    check(legacy.mode == "BARS" && legacy.barCount == 28)
    check(legacy.placement == "BELOW_COVER" && legacy.heightDp == 120f && legacy.barGapDp == 2f)
    check(!legacy.autoGain && !legacy.peakCaps && !legacy.glow && !legacy.mirrorReflection && !legacy.centerOutSymmetry)

    val saved = StudioVisualizerPresetStore.save(emptyList(), "  My Wave  ", custom, "user-1")
    val decoded = StudioVisualizerPresetStore.decode(StudioVisualizerPresetStore.encode(saved))
    check(decoded.single().name == "My Wave")
    check(decoded.single().config == custom.normalized())
    check(StudioVisualizerPresetStore.rename(decoded, "user-1", "Renamed").single().name == "Renamed")
    check(StudioVisualizerPresetStore.rename(decoded, "user-1", "   ").single().name == "My Wave")
    check(StudioVisualizerPresetStore.delete(decoded, "user-1").isEmpty())
    check(StudioVisualizerPresetStore.delete(decoded, "missing").size == 1)
    check(StudioVisualizerPresetStore.decode("{bad").isEmpty())

    println("Desktop visualizer config and preset checks passed.")
}
