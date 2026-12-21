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
    check(StudioVisualizerPlacement.entries.map { it.name }.toSet() == setOf(
        "BELOW_COVER", "BEHIND_COVER", "FULL_BACKGROUND", "AROUND_COVER"
    ))

    val clamped = StudioVisualizerConfig(
        barCount = 100, sensitivity = Float.NaN, smoothing = -1f,
        thicknessDp = Float.POSITIVE_INFINITY, opacity = 4f, bassBoost = 9f,
        placement = "UNKNOWN", heightDp = 500, glowIntensity = Float.NaN, barGapDp = -2f
    ).normalized()
    check(clamped.mode == "SOUNDCLOUD_WAVE")
    check(clamped.colorMode == "ACCENT")
    check(clamped.placement == "BELOW_COVER")
    check(clamped.barCount == 64)
    check(clamped.sensitivity == 1.35f)
    check(clamped.smoothing == 0f)
    check(clamped.thicknessDp == 3.2f)
    check(clamped.opacity == 1f)
    check(clamped.bassBoost == 2f)
    check(clamped.heightDp == 220)
    check(clamped.glowIntensity == 0.65f)
    check(clamped.barGapDp == 0f)

    val oldConfig = StudioVisualizerPresetStore.decodeConfig("""{"mode":"BARS","colorMode":"CUSTOM","barCount":36}""")
    check(oldConfig.mode == "BARS")
    check(oldConfig.colorMode == "CUSTOM")
    check(oldConfig.placement == "BELOW_COVER")
    check(oldConfig.heightDp == 84)
    check(oldConfig.glowIntensity == 0.65f)
    check(oldConfig.barGapDp == 2.4f)
    check(oldConfig.mirrorReflection && oldConfig.peakCaps && oldConfig.autoGain)
    check(StudioVisualizerConfig(mode = "NOT_A_MODE", colorMode = "NOT_A_COLOR", placement = "NOT_A_PLACEMENT").normalized().mode == "SOUNDCLOUD_WAVE")
    check(StudioVisualizerConfig(colorMode = "RAINBOW", placement = "AROUND_COVER").normalized().colorMode == "RAINBOW")

    check(StudioVisualizerPresets.builtIns.map { it.name }.toSet() == setOf(
        "VibeMusic", "SoundCloud", "Spotify", "Яндекс Музыка", "Apple Music", "Deezer", "Клуб / Фон"
    ))
    check(StudioVisualizerPresets.builtIns.size == 7)
    check(StudioVisualizerPresets.builtIns.first { it.name == "Клуб / Фон" }.config.let {
        it.placement == "FULL_BACKGROUND" && it.colorMode == "RAINBOW" && it.autoGain && it.symmetric
    })
    check(StudioVisualizerPresets.builtIns.first { it.name == "Яндекс Музыка" }.config.placement == "BEHIND_COVER")
    check(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "GRADIENT" })
    check(StudioVisualizerPresets.builtIns.any { it.config.colorMode == "CUSTOM" })

    val custom = StudioVisualizerConfig(
        mode = "RING", colorMode = "RAINBOW", placement = "AROUND_COVER",
        primaryHex = 0xFF123456, secondaryHex = 0xFFABCDEF, heightDp = 128,
        glowIntensity = 0.88f, barGapDp = 3.5f, mirrorReflection = false, symmetric = true,
        peakCaps = false, autoGain = false
    )
    val encodedConfig = StudioVisualizerPresetStore.encodeConfig(custom)
    check(StudioVisualizerPresetStore.decodeConfig(encodedConfig) == custom.normalized())
    check(StudioVisualizerPresetStore.decodeConfig("{broken").mode == StudioVisualizerMode.SOUNDCLOUD_WAVE.name)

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
