package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.UUID

enum class StudioVisualizerMode { OFF, BARS, MIRRORED_BARS, SOUNDCLOUD_WAVE, SMOOTH_WAVE, RING, GLOW_PULSE, DOTS }
enum class StudioVisualizerColorMode { ACCENT, COVER, GRADIENT, WHITE, CUSTOM, RAINBOW }
enum class StudioVisualizerPlacement { BELOW_COVER, BEHIND_COVER, FULL_BACKGROUND, AROUND_COVER }

@Serializable
data class StudioVisualizerConfig(
    val mode: String = StudioVisualizerMode.SOUNDCLOUD_WAVE.name,
    val colorMode: String = StudioVisualizerColorMode.ACCENT.name,
    val barCount: Int = 40,
    val sensitivity: Float = 1.35f,
    val smoothing: Float = 0.55f,
    val thicknessDp: Float = 3.2f,
    val cornerRadiusDp: Float = 3f,
    val opacity: Float = 0.94f,
    val bassBoost: Float = 1f,
    val primaryHex: Long = 0xFF1ED760,
    val secondaryHex: Long = 0xFF38BDF8,
    val placement: String = StudioVisualizerPlacement.BELOW_COVER.name,
    val heightDp: Int = 84,
    val glowIntensity: Float = 0.65f,
    val barGapDp: Float = 2.4f,
    val mirrorReflection: Boolean = true,
    val symmetric: Boolean = false,
    val peakCaps: Boolean = true,
    val autoGain: Boolean = true
) {
    fun normalized() = copy(
        mode = runCatching { StudioVisualizerMode.valueOf(mode).name }.getOrDefault(StudioVisualizerMode.SOUNDCLOUD_WAVE.name),
        colorMode = runCatching { StudioVisualizerColorMode.valueOf(colorMode).name }.getOrDefault(StudioVisualizerColorMode.ACCENT.name),
        placement = runCatching { StudioVisualizerPlacement.valueOf(placement).name }.getOrDefault(StudioVisualizerPlacement.BELOW_COVER.name),
        barCount = barCount.coerceIn(12, 64),
        sensitivity = sensitivity.finite(1.35f, 0.4f, 2.5f),
        smoothing = smoothing.finite(0.55f, 0f, 0.92f),
        thicknessDp = thicknessDp.finite(3.2f, 1.5f, 8f),
        cornerRadiusDp = cornerRadiusDp.finite(3f, 0f, 10f),
        opacity = opacity.finite(0.94f, 0.18f, 1f),
        bassBoost = bassBoost.finite(1f, 0f, 2f),
        primaryHex = 0xFF000000L or (primaryHex and 0xFFFFFFL),
        secondaryHex = 0xFF000000L or (secondaryHex and 0xFFFFFFL),
        heightDp = heightDp.coerceIn(36, 220),
        glowIntensity = glowIntensity.finite(0.65f, 0f, 1f),
        barGapDp = barGapDp.finite(2.4f, 0f, 8f)
    )
    private fun Float.finite(fallback: Float, min: Float, max: Float) = (takeIf { it.isFinite() } ?: fallback).coerceIn(min, max)
}

@Serializable
data class StudioVisualizerPreset(val id: String, val name: String, val config: StudioVisualizerConfig, val builtIn: Boolean = false)

object StudioVisualizerPresets {
    val builtIns = listOf(
        StudioVisualizerPreset("vibemusic", "VibeMusic", StudioVisualizerConfig(
            mode = "MIRRORED_BARS", colorMode = "GRADIENT", barCount = 40, sensitivity = 1.4f,
            smoothing = 0.55f, thicknessDp = 3.6f, cornerRadiusDp = 4f, opacity = 0.96f,
            bassBoost = 1.15f, primaryHex = 0xFF1ED760, secondaryHex = 0xFF38BDF8,
            heightDp = 96, glowIntensity = 0.78f, barGapDp = 2.4f,
            mirrorReflection = false, symmetric = true, peakCaps = true
        ), true),
        StudioVisualizerPreset("soundcloud", "SoundCloud", StudioVisualizerConfig(
            mode = "SOUNDCLOUD_WAVE", colorMode = "CUSTOM", barCount = 56, sensitivity = 1.4f,
            smoothing = 0.45f, thicknessDp = 2.8f, cornerRadiusDp = 2f, opacity = 0.96f,
            bassBoost = 1.05f, primaryHex = 0xFFFF5500, secondaryHex = 0xFFFF9A3C,
            heightDp = 88, glowIntensity = 0.62f, barGapDp = 1.8f
        ), true),
        StudioVisualizerPreset("spotify", "Spotify", StudioVisualizerConfig(
            mode = "BARS", colorMode = "CUSTOM", barCount = 36, sensitivity = 1.35f,
            smoothing = 0.52f, thicknessDp = 4f, cornerRadiusDp = 3.5f, opacity = 0.96f,
            bassBoost = 1.1f, primaryHex = 0xFF1DB954, secondaryHex = 0xFF1ED760,
            heightDp = 92, glowIntensity = 0.72f, barGapDp = 2.6f,
            mirrorReflection = true, symmetric = true
        ), true),
        StudioVisualizerPreset("yandex", "Яндекс Музыка", StudioVisualizerConfig(
            mode = "GLOW_PULSE", colorMode = "GRADIENT", barCount = 32, sensitivity = 1.55f,
            smoothing = 0.6f, thicknessDp = 4f, cornerRadiusDp = 6f, opacity = 0.92f,
            bassBoost = 1.5f, primaryHex = 0xFFFFCC00, secondaryHex = 0xFFFF6A00,
            placement = "BEHIND_COVER", heightDp = 160, glowIntensity = 0.9f, barGapDp = 2f,
            symmetric = true, peakCaps = false
        ), true),
        StudioVisualizerPreset("apple-music", "Apple Music", StudioVisualizerConfig(
            mode = "SMOOTH_WAVE", colorMode = "GRADIENT", barCount = 48, sensitivity = 1.4f,
            smoothing = 0.68f, thicknessDp = 3.4f, cornerRadiusDp = 3f, opacity = 0.95f,
            bassBoost = 0.95f, primaryHex = 0xFFFA243C, secondaryHex = 0xFFFF6B81,
            heightDp = 92, glowIntensity = 0.75f, barGapDp = 1.6f,
            mirrorReflection = true, symmetric = true, peakCaps = false
        ), true),
        StudioVisualizerPreset("deezer", "Deezer", StudioVisualizerConfig(
            mode = "BARS", colorMode = "GRADIENT", barCount = 44, sensitivity = 1.45f,
            smoothing = 0.5f, thicknessDp = 3.2f, cornerRadiusDp = 3f, opacity = 0.96f,
            bassBoost = 1.2f, primaryHex = 0xFFA238FF, secondaryHex = 0xFFEC4899,
            heightDp = 96, glowIntensity = 0.85f, barGapDp = 2.2f, mirrorReflection = true
        ), true),
        StudioVisualizerPreset("club-background", "Клуб / Фон", StudioVisualizerConfig(
            mode = "MIRRORED_BARS", colorMode = "RAINBOW", barCount = 48, sensitivity = 1.6f,
            smoothing = 0.48f, thicknessDp = 4.2f, cornerRadiusDp = 4f, opacity = 0.55f,
            bassBoost = 1.45f, placement = "FULL_BACKGROUND", heightDp = 180,
            glowIntensity = 0.95f, barGapDp = 2.8f, mirrorReflection = false,
            symmetric = true, peakCaps = true, autoGain = true
        ), true)
    )
}

object StudioVisualizerPresetStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun decodeConfig(raw: String): StudioVisualizerConfig = runCatching {
        if (raw.isBlank()) StudioVisualizerConfig() else json.decodeFromString<StudioVisualizerConfig>(raw).normalized()
    }.getOrDefault(StudioVisualizerConfig())

    fun encodeConfig(config: StudioVisualizerConfig): String = json.encodeToString(config.normalized())

    fun decode(raw: String): List<StudioVisualizerPreset> = runCatching {
        json.decodeFromString<List<StudioVisualizerPreset>>(raw)
            .filterNot { it.builtIn }
            .map { it.copy(name = it.name.trim().take(48)).takeIf { p -> p.name.isNotBlank() } }
            .filterNotNull()
    }.getOrDefault(emptyList())

    fun encode(presets: List<StudioVisualizerPreset>): String = json.encodeToString(
        presets.filterNot { it.builtIn }.distinctBy { it.id }.map { it.copy(name = it.name.trim().take(48), config = it.config.normalized()) }
    )

    fun save(presets: List<StudioVisualizerPreset>, name: String, config: StudioVisualizerConfig, id: String = UUID.randomUUID().toString()) =
        (presets.filterNot { it.id == id || it.builtIn } + StudioVisualizerPreset(id, name.trim().take(48).ifBlank { "Мой пресет" }, config.normalized()))

    fun rename(presets: List<StudioVisualizerPreset>, id: String, name: String) =
        presets.map { if (it.id == id && !it.builtIn) it.copy(name = name.trim().take(48).ifBlank { it.name }) else it }

    fun delete(presets: List<StudioVisualizerPreset>, id: String) = presets.filterNot { it.id == id || it.builtIn }
}
