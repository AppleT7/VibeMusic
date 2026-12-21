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
    val barCount: Int = 36,
    val sensitivity: Float = 1.2f,
    val smoothing: Float = 0.55f,
    val thicknessDp: Float = 3.2f,
    val cornerRadiusDp: Float = 3f,
    val opacity: Float = 0.92f,
    val bassBoost: Float = 0.8f,
    val primaryHex: Long = 0xFF1ED760,
    val secondaryHex: Long = 0xFF38BDF8,
    val placement: String = StudioVisualizerPlacement.BELOW_COVER.name,
    val heightDp: Float = 120f,
    val barGapDp: Float = 2f,
    val autoGain: Boolean = false,
    val peakCaps: Boolean = false,
    val glow: Boolean = false,
    val mirrorReflection: Boolean = false,
    val centerOutSymmetry: Boolean = false
) {
    fun normalized() = copy(
        mode = runCatching { StudioVisualizerMode.valueOf(mode).name }.getOrDefault(StudioVisualizerMode.SOUNDCLOUD_WAVE.name),
        colorMode = runCatching { StudioVisualizerColorMode.valueOf(colorMode).name }.getOrDefault(StudioVisualizerColorMode.ACCENT.name),
        placement = runCatching { StudioVisualizerPlacement.valueOf(placement).name }.getOrDefault(StudioVisualizerPlacement.BELOW_COVER.name),
        heightDp = heightDp.finite(120f, 36f, 220f),
        barGapDp = barGapDp.finite(2f, 0f, 8f),
        barCount = barCount.coerceIn(12, 64),
        sensitivity = sensitivity.finite(1.2f, 0.4f, 2.5f),
        smoothing = smoothing.finite(0.55f, 0f, 0.92f),
        thicknessDp = thicknessDp.finite(3.2f, 1.5f, 8f),
        cornerRadiusDp = cornerRadiusDp.finite(3f, 0f, 10f),
        opacity = opacity.finite(0.92f, 0.18f, 1f),
        bassBoost = bassBoost.finite(0.8f, 0f, 2f),
        primaryHex = 0xFF000000L or (primaryHex and 0xFFFFFFL),
        secondaryHex = 0xFF000000L or (secondaryHex and 0xFFFFFFL)
    )
    private fun Float.finite(fallback: Float, min: Float, max: Float) = (takeIf { it.isFinite() } ?: fallback).coerceIn(min, max)
}

@Serializable
data class StudioVisualizerPreset(val id: String, val name: String, val config: StudioVisualizerConfig, val builtIn: Boolean = false)

object StudioVisualizerPresets {
    val builtIns = listOf(
        StudioVisualizerPreset("vibemusic", "VibeMusic", StudioVisualizerConfig(), true),
        StudioVisualizerPreset("soundcloud", "SoundCloud", StudioVisualizerConfig(mode = "SOUNDCLOUD_WAVE", colorMode = "CUSTOM", primaryHex = 0xFFFF5500), true),
        StudioVisualizerPreset("spotify", "Spotify", StudioVisualizerConfig(mode = "BARS", colorMode = "CUSTOM", primaryHex = 0xFF1DB954), true),
        StudioVisualizerPreset("yandex", "Яндекс Музыка", StudioVisualizerConfig(mode = "SMOOTH_WAVE", colorMode = "GRADIENT", primaryHex = 0xFFFFCC00, secondaryHex = 0xFFFF5A1F), true),
        StudioVisualizerPreset("apple-music", "Apple Music", StudioVisualizerConfig(mode = "RING", colorMode = "CUSTOM", primaryHex = 0xFFFA243C), true),
        StudioVisualizerPreset("deezer", "Deezer", StudioVisualizerConfig(mode = "DOTS", colorMode = "GRADIENT", primaryHex = 0xFFA238FF, secondaryHex = 0xFF38BDF8), true),
        StudioVisualizerPreset("club-background", "Клуб / Фон", StudioVisualizerConfig(mode = "BARS", colorMode = "RAINBOW", placement = StudioVisualizerPlacement.FULL_BACKGROUND.name, heightDp = 180f, autoGain = true, peakCaps = true, glow = true, mirrorReflection = true, centerOutSymmetry = true, opacity = 0.82f), true)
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
