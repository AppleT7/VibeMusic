package com.vibemusic.app.ui.components

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VisualizerStudioMode(val label: String) {
    OFF("Выкл"),
    BARS("Полосы"),
    MIRRORED_BARS("Зеркало"),
    SOUNDCLOUD_WAVE("SoundCloud"),
    SMOOTH_WAVE("Волна"),
    RING("Кольцо"),
    GLOW_PULSE("Пульс"),
    DOTS("Точки")
}

enum class VisualizerColorMode(val label: String) {
    ACCENT("Акцент"),
    COVER("Обложка"),
    GRADIENT("Градиент"),
    WHITE("Белый"),
    CUSTOM("Свой цвет"),
    RAINBOW("Радуга")
}

enum class VisualizerPlacement(val label: String) {
    BELOW_COVER("Под обложкой"),
    BEHIND_COVER("За обложкой"),
    FULL_BACKGROUND("На весь фон"),
    AROUND_COVER("Вокруг обложки")
}

data class VisualizerStudioConfig(
    val mode: VisualizerStudioMode = VisualizerStudioMode.SOUNDCLOUD_WAVE,
    val barCount: Int = 40,
    val sensitivity: Float = 1.35f,
    val smoothing: Float = 0.55f,
    val thicknessDp: Float = 3.2f,
    val cornerRadiusDp: Float = 3.0f,
    val opacity: Float = 0.94f,
    val bassBoost: Float = 1.0f,
    val colorMode: VisualizerColorMode = VisualizerColorMode.ACCENT,
    val primaryHex: Long = 0xFF1ED760,
    val secondaryHex: Long = 0xFF38BDF8,
    // Studio 2.0 customization controls (all default-valued for source compatibility)
    val placement: VisualizerPlacement = VisualizerPlacement.BELOW_COVER,
    val heightDp: Int = 84,
    val glowIntensity: Float = 0.65f,
    val barGapDp: Float = 2.4f,
    val mirrorReflection: Boolean = true,
    val symmetric: Boolean = false,
    val peakCaps: Boolean = true,
    val autoGain: Boolean = true
) {
    fun clamped(): VisualizerStudioConfig = copy(
        barCount = barCount.coerceIn(12, 64),
        sensitivity = sensitivity.takeIf { it.isFinite() }?.coerceIn(0.4f, 2.5f) ?: 1.35f,
        smoothing = smoothing.takeIf { it.isFinite() }?.coerceIn(0.0f, 0.92f) ?: 0.55f,
        thicknessDp = thicknessDp.takeIf { it.isFinite() }?.coerceIn(1.5f, 8.0f) ?: 3.2f,
        cornerRadiusDp = cornerRadiusDp.takeIf { it.isFinite() }?.coerceIn(0.0f, 10.0f) ?: 3.0f,
        opacity = opacity.takeIf { it.isFinite() }?.coerceIn(0.18f, 1.0f) ?: 0.94f,
        bassBoost = bassBoost.takeIf { it.isFinite() }?.coerceIn(0.0f, 2.0f) ?: 1.0f,
        heightDp = heightDp.coerceIn(36, 220),
        glowIntensity = glowIntensity.takeIf { it.isFinite() }?.coerceIn(0.0f, 1.0f) ?: 0.65f,
        barGapDp = barGapDp.takeIf { it.isFinite() }?.coerceIn(0.0f, 8.0f) ?: 2.4f
    )

    fun toLegacyStyle(): VisualizerStyle = when (mode) {
        VisualizerStudioMode.OFF -> VisualizerStyle.OFF
        VisualizerStudioMode.RING -> VisualizerStyle.RING
        VisualizerStudioMode.SMOOTH_WAVE, VisualizerStudioMode.SOUNDCLOUD_WAVE -> VisualizerStyle.WAVE
        VisualizerStudioMode.BARS,
        VisualizerStudioMode.MIRRORED_BARS,
        VisualizerStudioMode.GLOW_PULSE,
        VisualizerStudioMode.DOTS -> VisualizerStyle.BARS
    }

    /** Compact pipe-delimited serialization (pure Kotlin, zero Android JSON dependency). */
    fun encode(): String {
        val c = clamped()
        return listOf(
            "vs2",
            c.mode.name,
            c.barCount.toString(),
            "%.3f".format(Locale.US, c.sensitivity),
            "%.3f".format(Locale.US, c.smoothing),
            "%.3f".format(Locale.US, c.thicknessDp),
            "%.3f".format(Locale.US, c.cornerRadiusDp),
            "%.3f".format(Locale.US, c.opacity),
            "%.3f".format(Locale.US, c.bassBoost),
            c.colorMode.name,
            c.primaryHex.toString(16),
            c.secondaryHex.toString(16),
            c.placement.name,
            c.heightDp.toString(),
            "%.3f".format(Locale.US, c.glowIntensity),
            "%.3f".format(Locale.US, c.barGapDp),
            if (c.mirrorReflection) "1" else "0",
            if (c.symmetric) "1" else "0",
            if (c.peakCaps) "1" else "0",
            if (c.autoGain) "1" else "0"
        ).joinToString("|")
    }

    companion object {
        fun decode(raw: String?): VisualizerStudioConfig? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split("|")
            if (parts.size < 12) return null
            val ver = parts[0]
            if (ver != "vs1" && ver != "vs2") return null
            val mode = runCatching { VisualizerStudioMode.valueOf(parts[1]) }.getOrNull() ?: return null
            val colorMode = runCatching { VisualizerColorMode.valueOf(parts[9]) }.getOrDefault(VisualizerColorMode.ACCENT)
            val placement = if (ver == "vs2" && parts.size >= 13) {
                runCatching { VisualizerPlacement.valueOf(parts[12]) }.getOrDefault(VisualizerPlacement.BELOW_COVER)
            } else VisualizerPlacement.BELOW_COVER
            return VisualizerStudioConfig(
                mode = mode,
                barCount = parts[2].toIntOrNull() ?: 40,
                sensitivity = parts[3].toFloatOrNull() ?: 1.35f,
                smoothing = parts[4].toFloatOrNull() ?: 0.55f,
                thicknessDp = parts[5].toFloatOrNull() ?: 3.2f,
                cornerRadiusDp = parts[6].toFloatOrNull() ?: 3.0f,
                opacity = parts[7].toFloatOrNull() ?: 0.94f,
                bassBoost = parts[8].toFloatOrNull() ?: 1.0f,
                colorMode = colorMode,
                primaryHex = parts[10].toLongOrNull(16) ?: 0xFF1ED760,
                secondaryHex = parts[11].toLongOrNull(16) ?: 0xFF38BDF8,
                placement = placement,
                heightDp = if (ver == "vs2" && parts.size >= 14) parts[13].toIntOrNull() ?: 84 else 84,
                glowIntensity = if (ver == "vs2" && parts.size >= 15) parts[14].toFloatOrNull() ?: 0.65f else 0.65f,
                barGapDp = if (ver == "vs2" && parts.size >= 16) parts[15].toFloatOrNull() ?: 2.4f else 2.4f,
                mirrorReflection = if (ver == "vs2" && parts.size >= 17) parts[16] == "1" else true,
                symmetric = if (ver == "vs2" && parts.size >= 18) parts[17] == "1" else false,
                peakCaps = if (ver == "vs2" && parts.size >= 19) parts[18] == "1" else true,
                autoGain = if (ver == "vs2" && parts.size >= 20) parts[19] == "1" else true
            ).clamped()
        }

        fun fromLegacy(style: VisualizerStyle): VisualizerStudioConfig = when (style) {
            VisualizerStyle.OFF -> VisualizerStudioConfig(mode = VisualizerStudioMode.OFF)
            VisualizerStyle.BARS -> VisualizerStudioConfig(mode = VisualizerStudioMode.BARS, barCount = 36, heightDp = 88)
            VisualizerStyle.WAVE -> VisualizerStudioConfig(mode = VisualizerStudioMode.SMOOTH_WAVE, barCount = 44, heightDp = 88)
            VisualizerStyle.RING -> VisualizerStudioConfig(mode = VisualizerStudioMode.RING, placement = VisualizerPlacement.AROUND_COVER, barCount = 40)
        }
    }
}

data class VisualizerStudioPreset(
    val id: String,
    val name: String,
    val config: VisualizerStudioConfig,
    val isBuiltIn: Boolean = false
)

object VisualizerStudioPresets {
    val builtIns: List<VisualizerStudioPreset> = listOf(
        VisualizerStudioPreset(
            id = "bi_off",
            name = "Выкл",
            config = VisualizerStudioConfig(mode = VisualizerStudioMode.OFF),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_vibemusic",
            name = "VibeMusic",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.MIRRORED_BARS,
                barCount = 40,
                sensitivity = 1.4f,
                smoothing = 0.55f,
                thicknessDp = 3.6f,
                cornerRadiusDp = 4.0f,
                opacity = 0.96f,
                bassBoost = 1.15f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFF1ED760,
                secondaryHex = 0xFF38BDF8,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 96,
                glowIntensity = 0.78f,
                barGapDp = 2.4f,
                mirrorReflection = false,
                symmetric = true,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_soundcloud",
            name = "SoundCloud",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.SOUNDCLOUD_WAVE,
                barCount = 56,
                sensitivity = 1.4f,
                smoothing = 0.45f,
                thicknessDp = 2.8f,
                cornerRadiusDp = 2.0f,
                opacity = 0.96f,
                bassBoost = 1.05f,
                colorMode = VisualizerColorMode.CUSTOM,
                primaryHex = 0xFFFF5500,
                secondaryHex = 0xFFFF9A3C,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 88,
                glowIntensity = 0.62f,
                barGapDp = 1.8f,
                mirrorReflection = true,
                symmetric = false,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_spotify",
            name = "Spotify",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.BARS,
                barCount = 36,
                sensitivity = 1.35f,
                smoothing = 0.52f,
                thicknessDp = 4.0f,
                cornerRadiusDp = 3.5f,
                opacity = 0.96f,
                bassBoost = 1.1f,
                colorMode = VisualizerColorMode.CUSTOM,
                primaryHex = 0xFF1DB954,
                secondaryHex = 0xFF1ED760,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 92,
                glowIntensity = 0.72f,
                barGapDp = 2.6f,
                mirrorReflection = true,
                symmetric = true,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_yandex",
            name = "Яндекс Музыка",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.GLOW_PULSE,
                barCount = 32,
                sensitivity = 1.55f,
                smoothing = 0.60f,
                thicknessDp = 4.0f,
                cornerRadiusDp = 6.0f,
                opacity = 0.92f,
                bassBoost = 1.5f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFFFFCC00,
                secondaryHex = 0xFFFF6A00,
                placement = VisualizerPlacement.BEHIND_COVER,
                heightDp = 160,
                glowIntensity = 0.90f,
                barGapDp = 2.0f,
                mirrorReflection = false,
                symmetric = true,
                peakCaps = false,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_apple",
            name = "Apple Music",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.SMOOTH_WAVE,
                barCount = 48,
                sensitivity = 1.4f,
                smoothing = 0.68f,
                thicknessDp = 3.4f,
                cornerRadiusDp = 3.0f,
                opacity = 0.95f,
                bassBoost = 0.95f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFFFA243C,
                secondaryHex = 0xFFFF6B81,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 92,
                glowIntensity = 0.75f,
                barGapDp = 1.6f,
                mirrorReflection = true,
                symmetric = true,
                peakCaps = false,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_deezer",
            name = "Deezer",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.BARS,
                barCount = 44,
                sensitivity = 1.45f,
                smoothing = 0.50f,
                thicknessDp = 3.2f,
                cornerRadiusDp = 3.0f,
                opacity = 0.96f,
                bassBoost = 1.2f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFFA238FF,
                secondaryHex = 0xFFEC4899,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 96,
                glowIntensity = 0.85f,
                barGapDp = 2.2f,
                mirrorReflection = true,
                symmetric = false,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_club_bg",
            name = "Клуб / Фон",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.MIRRORED_BARS,
                barCount = 48,
                sensitivity = 1.6f,
                smoothing = 0.48f,
                thicknessDp = 4.2f,
                cornerRadiusDp = 4.0f,
                opacity = 0.55f,
                bassBoost = 1.45f,
                colorMode = VisualizerColorMode.RAINBOW,
                placement = VisualizerPlacement.FULL_BACKGROUND,
                heightDp = 180,
                glowIntensity = 0.95f,
                barGapDp = 2.8f,
                mirrorReflection = false,
                symmetric = true,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_mirror",
            name = "Зеркало",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.MIRRORED_BARS,
                barCount = 40,
                sensitivity = 1.4f,
                smoothing = 0.55f,
                thicknessDp = 3.6f,
                cornerRadiusDp = 4.0f,
                opacity = 0.95f,
                bassBoost = 1.2f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFF1ED760,
                secondaryHex = 0xFF38BDF8,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 100,
                glowIntensity = 0.80f,
                symmetric = true,
                peakCaps = true,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_neon",
            name = "Неон",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.SMOOTH_WAVE,
                barCount = 48,
                sensitivity = 1.5f,
                smoothing = 0.62f,
                thicknessDp = 3.6f,
                cornerRadiusDp = 3.0f,
                opacity = 0.97f,
                bassBoost = 1.0f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFFA238FF,
                secondaryHex = 0xFF38BDF8,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 104,
                glowIntensity = 0.92f,
                mirrorReflection = true,
                symmetric = false,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_ring",
            name = "Кольцо",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.RING,
                barCount = 44,
                sensitivity = 1.4f,
                smoothing = 0.52f,
                thicknessDp = 3.2f,
                cornerRadiusDp = 3.0f,
                opacity = 0.96f,
                bassBoost = 1.2f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFF1ED760,
                secondaryHex = 0xFF38BDF8,
                placement = VisualizerPlacement.AROUND_COVER,
                heightDp = 120,
                glowIntensity = 0.85f,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_pulse",
            name = "Пульс баса",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.GLOW_PULSE,
                barCount = 24,
                sensitivity = 1.65f,
                smoothing = 0.60f,
                thicknessDp = 4.2f,
                cornerRadiusDp = 6.0f,
                opacity = 0.88f,
                bassBoost = 1.7f,
                colorMode = VisualizerColorMode.COVER,
                placement = VisualizerPlacement.BEHIND_COVER,
                heightDp = 160,
                glowIntensity = 0.95f,
                autoGain = true
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_dots",
            name = "Точки",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.DOTS,
                barCount = 32,
                sensitivity = 1.35f,
                smoothing = 0.5f,
                thicknessDp = 4.8f,
                cornerRadiusDp = 8.0f,
                opacity = 0.95f,
                bassBoost = 0.85f,
                colorMode = VisualizerColorMode.WHITE,
                placement = VisualizerPlacement.BELOW_COVER,
                heightDp = 84,
                glowIntensity = 0.80f,
                mirrorReflection = true,
                autoGain = true
            ),
            isBuiltIn = true
        )
    )

    fun encodeUserList(list: List<VisualizerStudioPreset>): String =
        list.filterNot { it.isBuiltIn }.joinToString("\n") { p ->
            val safeName = p.name.trim().replace("\t", " ").replace("\n", " ").take(40)
            val safeId = p.id.replace("\t", "").replace("\n", "")
            "$safeId\t$safeName\t${p.config.encode()}"
        }

    fun decodeUserList(raw: String?): List<VisualizerStudioPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val cols = line.split("\t")
            if (cols.size < 3) return@mapNotNull null
            val id = cols[0].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = cols[1].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val cfg = VisualizerStudioConfig.decode(cols[2]) ?: return@mapNotNull null
            VisualizerStudioPreset(id = id, name = name, config = cfg, isBuiltIn = false)
        }
    }

    fun addUserPreset(
        existing: List<VisualizerStudioPreset>,
        name: String,
        config: VisualizerStudioConfig,
        id: String = "u_" + UUID.randomUUID().toString().take(8)
    ): List<VisualizerStudioPreset> {
        val cleanName = name.trim().take(40).ifEmpty { "Мой пресет" }
        val unique = deduplicateName(cleanName, existing.map { it.name })
        return existing.filterNot { it.isBuiltIn } + VisualizerStudioPreset(
            id = id,
            name = unique,
            config = config.clamped(),
            isBuiltIn = false
        )
    }

    fun renameUserPreset(
        existing: List<VisualizerStudioPreset>,
        id: String,
        newName: String
    ): List<VisualizerStudioPreset> {
        val clean = newName.trim().take(40).ifEmpty { return existing }
        return existing.map { p ->
            if (p.id == id && !p.isBuiltIn) {
                val others = existing.filter { it.id != id }.map { it.name }
                p.copy(name = deduplicateName(clean, others))
            } else p
        }
    }

    fun duplicateUserPreset(
        allPresets: List<VisualizerStudioPreset>,
        id: String,
        newId: String = "u_" + UUID.randomUUID().toString().take(8)
    ): List<VisualizerStudioPreset> {
        val source = allPresets.firstOrNull { it.id == id } ?: return allPresets.filterNot { it.isBuiltIn }
        val users = allPresets.filterNot { it.isBuiltIn }
        return addUserPreset(users, "${source.name} (копия)", source.config, id = newId)
    }

    fun deleteUserPreset(
        existing: List<VisualizerStudioPreset>,
        id: String
    ): List<VisualizerStudioPreset> = existing.filterNot { !it.isBuiltIn && it.id == id }

    private fun deduplicateName(base: String, taken: List<String>): String {
        val takenLow = taken.map { it.lowercase() }.toSet()
        if (base.lowercase() !in takenLow) return base
        var idx = 2
        while ("$base $idx".lowercase() in takenLow && idx < 200) idx++
        return "$base $idx"
    }
}

/** Reactive lightweight preference store for the Visualizer Studio (zero AppPreferences bloat). */
object VisualizerStudioStore {
    private const val PREF_NAME = "vibemusic_visualizer_studio"
    private const val KEY_ACTIVE = "active_config"
    private const val KEY_PRESETS = "user_presets"

    private val _config = MutableStateFlow(VisualizerStudioConfig(mode = VisualizerStudioMode.OFF))
    val config: StateFlow<VisualizerStudioConfig> = _config.asStateFlow()

    private val _userPresets = MutableStateFlow<List<VisualizerStudioPreset>>(emptyList())
    val userPresets: StateFlow<List<VisualizerStudioPreset>> = _userPresets.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context, legacyStyle: VisualizerStyle = VisualizerStyle.OFF) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val cfg = VisualizerStudioConfig.decode(sp.getString(KEY_ACTIVE, null))
                ?: VisualizerStudioConfig.fromLegacy(legacyStyle)
            val presets = VisualizerStudioPresets.decodeUserList(sp.getString(KEY_PRESETS, null))
            _config.value = cfg
            _userPresets.value = presets
            loaded = true
        }
    }

    fun updateConfig(context: Context, config: VisualizerStudioConfig) {
        val clamped = config.clamped()
        _config.value = clamped
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ACTIVE, clamped.encode()).apply()
        loaded = true
    }

    fun savePreset(context: Context, name: String, config: VisualizerStudioConfig = _config.value) {
        val updated = VisualizerStudioPresets.addUserPreset(_userPresets.value, name, config)
        persistPresets(context, updated)
    }

    fun renamePreset(context: Context, id: String, newName: String) {
        val updated = VisualizerStudioPresets.renameUserPreset(_userPresets.value, id, newName)
        persistPresets(context, updated)
    }

    fun duplicatePreset(context: Context, id: String) {
        val all = VisualizerStudioPresets.builtIns + _userPresets.value
        val updated = VisualizerStudioPresets.duplicateUserPreset(all, id)
        persistPresets(context, updated)
    }

    fun deletePreset(context: Context, id: String) {
        val updated = VisualizerStudioPresets.deleteUserPreset(_userPresets.value, id)
        persistPresets(context, updated)
    }

    private fun persistPresets(context: Context, list: List<VisualizerStudioPreset>) {
        _userPresets.value = list
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PRESETS, VisualizerStudioPresets.encodeUserList(list)).apply()
        loaded = true
    }
}

private class VisualizerDynamics {
    val smooth = FloatArray(64) { 0.08f }
    val peaks = FloatArray(64) { 0.10f }
    var rollingPeak = 0.35f
}

private fun rainbowColor(fraction: Float, phase: Float, alpha: Float): Color {
    val hue = (((fraction * 360f) + (phase / (2.0 * PI).toFloat()) * 360f) % 360f + 360f) % 360f
    return Color.hsv(hue = hue, saturation = 0.88f, value = 1.0f, alpha = alpha)
}

/** Studio-Grade draw-phase visualizer supporting all 8 modes, neon glow, auto-gain, symmetry, mirror reflection, peak caps & rainbow. */
@Composable
fun VisualizerStudioCanvas(
    config: VisualizerStudioConfig,
    barsState: State<FloatArray>,
    accentColor: Color,
    coverColor: Color = accentColor,
    previewAnimate: Boolean = false,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier
) {
    val dynamics = remember { VisualizerDynamics() }
    val shouldAnimate = previewAnimate || isPlaying
    val transition = if (shouldAnimate) rememberInfiniteTransition(label = "visPreview") else null
    val animPhase = transition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "visPreviewPhase"
    )

    Canvas(modifier = modifier) {
        if (config.mode == VisualizerStudioMode.OFF) return@Canvas
        val raw = barsState.value
        val rawHasSignal = raw.isNotEmpty() && raw.any { it > 0.07f }
        val count = config.barCount.coerceIn(12, 64)
        val phase = animPhase?.value ?: 0f
        val alpha = config.opacity.coerceIn(0.18f, 1f)
        val glow = config.glowIntensity.coerceIn(0f, 1f)
        val smoothFactor = config.smoothing.coerceIn(0f, 0.92f)

        val baseColor = when (config.colorMode) {
            VisualizerColorMode.ACCENT -> accentColor
            VisualizerColorMode.COVER -> coverColor
            VisualizerColorMode.GRADIENT, VisualizerColorMode.CUSTOM -> Color(config.primaryHex)
            VisualizerColorMode.WHITE -> Color.White
            VisualizerColorMode.RAINBOW -> rainbowColor(0.0f, phase, alpha)
        }
        val secondColor = when (config.colorMode) {
            VisualizerColorMode.GRADIENT -> Color(config.secondaryHex)
            VisualizerColorMode.COVER -> accentColor
            VisualizerColorMode.RAINBOW -> rainbowColor(0.45f, phase, alpha)
            VisualizerColorMode.CUSTOM -> Color(config.primaryHex).copy(alpha = (alpha * 0.45f).coerceIn(0.15f, 1f))
            else -> baseColor.copy(alpha = (alpha * 0.45f).coerceIn(0.15f, 1f))
        }

        fun colorForBar(i: Int, barAlpha: Float = alpha): Color = when (config.colorMode) {
            VisualizerColorMode.RAINBOW -> rainbowColor(i.toFloat() / count.coerceAtLeast(1), phase, barAlpha)
            VisualizerColorMode.GRADIENT -> {
                val t = i.toFloat() / (count - 1).coerceAtLeast(1)
                Color(
                    red = baseColor.red + (secondColor.red - baseColor.red) * t,
                    green = baseColor.green + (secondColor.green - baseColor.green) * t,
                    blue = baseColor.blue + (secondColor.blue - baseColor.blue) * t,
                    alpha = barAlpha
                )
            }
            else -> baseColor.copy(alpha = barAlpha)
        }

        // Dynamic auto-gain makes quiet streams hit like studio previews
        var frameMax = 0.08f
        if (rawHasSignal) {
            for (v in raw) if (v > frameMax) frameMax = v
            dynamics.rollingPeak = if (frameMax > dynamics.rollingPeak) {
                dynamics.rollingPeak * 0.65f + frameMax * 0.35f
            } else {
                max(0.22f, dynamics.rollingPeak * 0.992f)
            }
        }
        val gainBoost = if (config.autoGain && rawHasSignal) {
            (0.92f / dynamics.rollingPeak.coerceAtLeast(0.22f)).coerceIn(0.8f, 3.2f)
        } else 1f

        val amps = FloatArray(count) { i ->
            val mappedIdx = if (config.symmetric) {
                val half = (count - 1) / 2f
                (abs(i - half) / half.coerceAtLeast(1f) * (raw.size - 1).coerceAtLeast(1)).roundToInt()
            } else {
                (i.toFloat() / count * raw.size).toInt()
            }.coerceIn(0, (raw.size - 1).coerceAtLeast(0))

            val src = when {
                previewAnimate || (isPlaying && !rawHasSignal) -> {
                    val t = if (config.symmetric) abs(i - (count - 1) / 2f) / (count / 2f).coerceAtLeast(1f) else i.toFloat() / count
                    val envelope = 0.28f + 0.68f * abs(sin(t * PI * 3.0 + phase)).toFloat() *
                        (0.68f + 0.32f * cos(t * PI * 5.0 - phase * 1.4f).toFloat())
                    envelope
                }
                !isPlaying && !rawHasSignal -> 0.08f
                else -> raw[mappedIdx] * gainBoost
            }

            val isBass = if (config.symmetric) {
                abs(i - (count - 1) / 2f) < count * 0.16f
            } else {
                i < (count * 0.22f).coerceAtLeast(2f)
            }
            val bassFactor = if (isBass) (1f + config.bassBoost * 0.38f) else 1f
            val target = (src * config.sensitivity * bassFactor).coerceIn(0.06f, 1.0f)

            val prev = dynamics.smooth[i]
            val next = if (target > prev) {
                prev * (smoothFactor * 0.35f) + target * (1f - smoothFactor * 0.35f)
            } else {
                prev * (0.35f + smoothFactor * 0.56f) + target * (1f - (0.35f + smoothFactor * 0.56f))
            }
            dynamics.smooth[i] = next
            val peakPrev = dynamics.peaks[i]
            dynamics.peaks[i] = if (next >= peakPrev) next else max(next, peakPrev - 0.014f)
            next
        }

        val thickness = config.thicknessDp.dp.toPx()
        val gap = config.barGapDp.dp.toPx()
        val radius = CornerRadius(config.cornerRadiusDp.dp.toPx(), config.cornerRadiusDp.dp.toPx())

        when (config.mode) {
            VisualizerStudioMode.OFF -> Unit
            VisualizerStudioMode.BARS -> {
                val baseLine = if (config.mirrorReflection) size.height * 0.72f else size.height
                val reflSpace = size.height - baseLine
                val slotW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val barW = slotW.coerceAtMost(thickness * 2.8f).coerceAtLeast(2f)
                val startX = (size.width - (count * barW + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (barW + gap)
                    val h = (baseLine * amps[i] * 0.94f).coerceAtLeast(4.dp.toPx())
                    val c = colorForBar(i, alpha)
                    if (glow > 0.05f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(
                            color = c.copy(alpha = alpha * glow * 0.28f),
                            topLeft = Offset(x - pad * 0.5f, baseLine - h - pad * 0.35f),
                            size = Size(barW + pad, h + pad * 0.5f),
                            cornerRadius = radius
                        )
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(c, c.copy(alpha = alpha * 0.45f)), startY = baseLine - h, endY = baseLine),
                        topLeft = Offset(x, baseLine - h),
                        size = Size(barW, h),
                        cornerRadius = radius
                    )
                    if (config.peakCaps) {
                        val peakY = (baseLine - baseLine * dynamics.peaks[i] * 0.94f - 4.dp.toPx()).coerceAtLeast(0f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = alpha * 0.90f),
                            topLeft = Offset(x, peakY),
                            size = Size(barW, 2.4.dp.toPx()),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                        )
                    }
                    if (config.mirrorReflection && reflSpace > 4f) {
                        val rh = (reflSpace * amps[i] * 0.88f).coerceAtLeast(2f)
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.36f), Color.Transparent), startY = baseLine + 2f, endY = baseLine + 2f + rh),
                            topLeft = Offset(x, baseLine + 2f),
                            size = Size(barW, rh),
                            cornerRadius = radius
                        )
                    }
                }
            }
            VisualizerStudioMode.MIRRORED_BARS -> {
                val midY = size.height / 2f
                val slotW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val barW = slotW.coerceAtMost(thickness * 2.8f).coerceAtLeast(2f)
                val startX = (size.width - (count * barW + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (barW + gap)
                    val half = (midY * amps[i] * 0.92f).coerceAtLeast(3.dp.toPx())
                    val c = colorForBar(i, alpha)
                    if (glow > 0.05f) {
                        val pad = (2.5f + glow * 5f).dp.toPx()
                        drawRoundRect(
                            color = c.copy(alpha = alpha * glow * 0.26f),
                            topLeft = Offset(x - pad * 0.5f, midY - half - pad * 0.35f),
                            size = Size(barW + pad, half * 2f + pad * 0.7f),
                            cornerRadius = radius
                        )
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(c.copy(alpha = alpha * 0.72f), Color.White.copy(alpha = alpha * 0.85f), c.copy(alpha = alpha * 0.72f)), startY = midY - half, endY = midY + half),
                        topLeft = Offset(x, midY - half),
                        size = Size(barW, half * 2f),
                        cornerRadius = radius
                    )
                    if (config.peakCaps) {
                        val pHalf = (midY * dynamics.peaks[i] * 0.92f + 2.dp.toPx()).coerceAtMost(midY)
                        drawRoundRect(color = c.copy(alpha = alpha), topLeft = Offset(x, midY - pHalf), size = Size(barW, 2.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                        drawRoundRect(color = c.copy(alpha = alpha * 0.65f), topLeft = Offset(x, midY + pHalf - 2.dp.toPx()), size = Size(barW, 2.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                }
            }
            VisualizerStudioMode.SOUNDCLOUD_WAVE -> {
                val splitY = size.height * 0.66f
                val slotW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.8f)
                val barW = slotW.coerceAtMost(thickness * 2.4f).coerceAtLeast(1.8f)
                val startX = (size.width - (count * barW + gap * (count - 1))) / 2f
                for (i in 0 until count) {
                    val x = startX + i * (barW + gap)
                    val upH = (splitY * amps[i] * 0.92f).coerceAtLeast(2.5.dp.toPx())
                    val downH = ((size.height - splitY) * amps[i] * 0.80f).coerceAtLeast(2.dp.toPx())
                    val barAlpha = if (i < count / 2) alpha else alpha * 0.56f
                    val c = colorForBar(i, barAlpha)
                    if (glow > 0.05f && i < count / 2) {
                        drawRoundRect(
                            color = c.copy(alpha = barAlpha * glow * 0.25f),
                            topLeft = Offset(x - 1.5.dp.toPx(), splitY - upH - 1.5.dp.toPx()),
                            size = Size(barW + 3.dp.toPx(), upH + 3.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                    drawRoundRect(color = c, topLeft = Offset(x, splitY - upH), size = Size(barW, upH), cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx()))
                    if (config.peakCaps) {
                        val py = (splitY - splitY * dynamics.peaks[i] * 0.92f - 3.dp.toPx()).coerceAtLeast(0f)
                        drawRoundRect(color = Color.White.copy(alpha = barAlpha * 0.85f), topLeft = Offset(x, py), size = Size(barW, 1.8.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()))
                    }
                    drawRoundRect(color = c.copy(alpha = c.alpha * 0.44f), topLeft = Offset(x, splitY + 1.5.dp.toPx()), size = Size(barW, downH), cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx()))
                }
            }
            VisualizerStudioMode.SMOOTH_WAVE -> {
                val baseLine = if (config.mirrorReflection) size.height * 0.72f else size.height
                val strokePath = Path()
                val fillPath = Path()
                val pts = List(count) { i ->
                    val x = i.toFloat() / (count - 1).coerceAtLeast(1) * size.width
                    val y = baseLine * (1f - amps[i] * 0.88f)
                    Offset(x, y)
                }
                pts.forEachIndexed { i, p ->
                    if (i == 0) {
                        strokePath.moveTo(p.x, p.y)
                        fillPath.moveTo(p.x, baseLine)
                        fillPath.lineTo(p.x, p.y)
                    } else {
                        val prev = pts[i - 1]
                        val midX = (prev.x + p.x) / 2f
                        strokePath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                        fillPath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                    }
                }
                fillPath.lineTo(size.width, baseLine)
                fillPath.close()
                val lineBrush = if (config.colorMode == VisualizerColorMode.RAINBOW) {
                    Brush.horizontalGradient(List(6) { k -> rainbowColor(k / 5f, phase, alpha) })
                } else {
                    Brush.horizontalGradient(listOf(baseColor.copy(alpha = alpha), secondColor.copy(alpha = alpha)))
                }
                drawPath(path = fillPath, brush = Brush.verticalGradient(listOf(baseColor.copy(alpha = alpha * 0.45f), Color.Transparent), endY = baseLine))
                if (glow > 0.05f) {
                    drawPath(path = strokePath, brush = lineBrush, style = Stroke(width = thickness.coerceIn(2f, 6f) * (2.6f + glow * 2.2f), cap = StrokeCap.Round), alpha = glow * 0.28f)
                }
                drawPath(path = strokePath, brush = lineBrush, style = Stroke(width = thickness.coerceIn(2f, 6f), cap = StrokeCap.Round))
                if (config.mirrorReflection) {
                    val reflPath = Path()
                    pts.forEachIndexed { i, p ->
                        val ry = baseLine + (baseLine - p.y) * 0.34f
                        if (i == 0) reflPath.moveTo(p.x, ry)
                        else {
                            val prev = pts[i - 1]
                            val pry = baseLine + (baseLine - prev.y) * 0.34f
                            val midX = (prev.x + p.x) / 2f
                            reflPath.cubicTo(midX, pry, midX, ry, p.x, ry)
                        }
                    }
                    drawPath(path = reflPath, brush = lineBrush, style = Stroke(width = thickness.coerceIn(1.5f, 4f), cap = StrokeCap.Round), alpha = alpha * 0.32f)
                }
            }
            VisualizerStudioMode.RING -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val avg = amps.average().toFloat().coerceIn(0.08f, 1f)
                val r = size.minDimension * (0.34f + avg * 0.04f)
                if (glow > 0.05f) {
                    drawCircle(baseColor.copy(alpha = alpha * glow * 0.28f), radius = r + (4f + glow * 8f).dp.toPx(), center = Offset(cx, cy), style = Stroke((6f + glow * 10f).dp.toPx()))
                }
                drawCircle(baseColor.copy(alpha = alpha * 0.45f), radius = r, center = Offset(cx, cy), style = Stroke(2.2.dp.toPx()))
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i) / count - PI / 2.0
                    val ext = size.minDimension * 0.16f * amps[i]
                    val c = colorForBar(i, alpha)
                    drawLine(
                        color = c,
                        start = Offset(cx + cos(angle).toFloat() * r, cy + sin(angle).toFloat() * r),
                        end = Offset(cx + cos(angle).toFloat() * (r + ext), cy + sin(angle).toFloat() * (r + ext)),
                        strokeWidth = thickness.coerceIn(2f, 6f),
                        cap = StrokeCap.Round
                    )
                }
            }
            VisualizerStudioMode.GLOW_PULSE -> {
                val energy = amps.take((count / 3).coerceAtLeast(3)).average().toFloat().coerceIn(0.1f, 1f)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.minDimension * 0.50f
                val r = maxR * (0.50f + 0.50f * energy)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(baseColor.copy(alpha = alpha * (0.55f + glow * 0.35f)), secondColor.copy(alpha = alpha * 0.32f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = baseColor.copy(alpha = alpha * 0.85f),
                    radius = r * 0.62f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (2f + glow * 2f).dp.toPx())
                )
                drawCircle(
                    color = secondColor.copy(alpha = alpha * 0.55f),
                    radius = r * 0.38f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            VisualizerStudioMode.DOTS -> {
                val baseLine = if (config.mirrorReflection) size.height * 0.72f else size.height
                val step = size.width / count
                val dotR = (thickness * 0.95f).coerceIn(2.5.dp.toPx(), 7.dp.toPx())
                for (i in 0 until count) {
                    val x = i * step + step / 2f
                    val y = baseLine * (1f - amps[i] * 0.84f)
                    val c = colorForBar(i, alpha)
                    if (glow > 0.05f) {
                        drawCircle(color = c.copy(alpha = alpha * glow * 0.30f), radius = dotR * (1.8f + glow * 1.1f), center = Offset(x, y))
                    }
                    drawCircle(color = c, radius = dotR, center = Offset(x, y))
                    if (config.mirrorReflection) {
                        val ry = baseLine + (baseLine - y) * 0.32f
                        drawCircle(color = c.copy(alpha = alpha * 0.28f), radius = dotR * 0.8f, center = Offset(x, ry))
                    }
                }
            }
        }
    }
}

/** Studio card inside CustomizationScreen: live preview + fullscreen test + presets CRUD + full controls. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualizerStudioCard(
    config: VisualizerStudioConfig,
    userPresets: List<VisualizerStudioPreset>,
    barsState: State<FloatArray>,
    accentColor: Color,
    cardCornerDp: Int,
    onConfigChange: (VisualizerStudioConfig) -> Unit,
    onSavePreset: (String) -> Unit,
    onRenamePreset: (String, String) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VisualizerStudioPreset?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardCornerDp.dp))
            .background(SpotifyCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            Text("Студия визуализатора", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = { showSaveDialog = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Сохранить", color = SpotifyTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Tall live animated preview box with Fullscreen preview button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0A0B10))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (config.mode == VisualizerStudioMode.OFF) {
                Text("Выключен", color = SpotifyTextSecondary, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
            } else {
                VisualizerStudioCanvas(
                    config = config,
                    barsState = barsState,
                    accentColor = accentColor,
                    previewAnimate = true,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { showFullscreenPreview = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "На весь экран", tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }

        // Presets strip (built-in + user)
        Text("Пресеты", style = MaterialTheme.typography.labelMedium)
        val allPresets = VisualizerStudioPresets.builtIns + userPresets
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            allPresets.forEach { preset ->
                val colorMatches = if (preset.config.colorMode == VisualizerColorMode.CUSTOM || preset.config.colorMode == VisualizerColorMode.GRADIENT) {
                    preset.config.primaryHex == config.primaryHex
                } else true
                val active = preset.config.mode == config.mode &&
                    preset.config.placement == config.placement &&
                    preset.config.colorMode == config.colorMode &&
                    colorMatches &&
                    preset.config.barCount == config.barCount
                FilterChip(
                    selected = active,
                    onClick = { onConfigChange(preset.config) },
                    label = { Text(preset.name, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
            }
        }

        // User-saved visualizer presets management
        if (userPresets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                userPresets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .clickable { onConfigChange(preset.config) }
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(preset.config.primaryHex)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = preset.name,
                            color = SpotifyTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { renameTarget = preset }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Переименовать", tint = SpotifyTextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDuplicatePreset(preset.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Дублировать", tint = SpotifyTextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDeletePreset(preset.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Удалить", tint = Color(0xFFFF7070), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Mode picker
        Text("Режим", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VisualizerStudioMode.entries.forEach { m ->
                FilterChip(
                    selected = config.mode == m,
                    onClick = { onConfigChange(config.copy(mode = m)) },
                    label = { Text(m.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
            }
        }

        if (config.mode != VisualizerStudioMode.OFF) {
            // Placement picker
            Text("Расположение в плеере", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VisualizerPlacement.entries.forEach { pl ->
                    FilterChip(
                        selected = config.placement == pl,
                        onClick = { onConfigChange(config.copy(placement = pl)) },
                        label = { Text(pl.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                    )
                }
            }

            // Color mode picker
            Text("Цвет", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualizerColorMode.entries.forEach { cm ->
                    FilterChip(
                        selected = config.colorMode == cm,
                        onClick = { onConfigChange(config.copy(colorMode = cm)) },
                        label = { Text(cm.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                    )
                }
            }

            if (config.colorMode == VisualizerColorMode.CUSTOM || config.colorMode == VisualizerColorMode.GRADIENT) {
                var editingSecondary by remember { mutableStateOf(false) }
                val activeTargetSecondary = config.colorMode == VisualizerColorMode.GRADIENT && editingSecondary
                if (config.colorMode == VisualizerColorMode.GRADIENT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !editingSecondary,
                            onClick = { editingSecondary = false },
                            label = { Text("Основной цвет", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                        )
                        FilterChip(
                            selected = editingSecondary,
                            onClick = { editingSecondary = true },
                            label = { Text("Второй цвет", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                        )
                    }
                }
                val currentHex = if (activeTargetSecondary) config.secondaryHex else config.primaryHex
                val setHex: (Long) -> Unit = { hex ->
                    if (activeTargetSecondary) onConfigChange(config.copy(secondaryHex = hex))
                    else onConfigChange(config.copy(primaryHex = hex))
                }
                val swatches = remember {
                    listOf(
                        0xFF1ED760L, 0xFFFF5500L, 0xFFFFCC00L, 0xFFFA243CL,
                        0xFFA238FFL, 0xFF38BDF8L, 0xFFEC4899L, 0xFFFFFFFFL,
                        0xFFF97316L, 0xFF22C55EL, 0xFF6366F1L, 0xFFF43F5EL
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    swatches.forEach { hex ->
                        val selected = (currentHex and 0xFFFFFFL) == (hex and 0xFFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                                .clickable { setHex(hex) }
                        )
                    }
                }
                val r = ((currentHex shr 16) and 0xFF).toInt()
                val g = ((currentHex shr 8) and 0xFF).toInt()
                val b = (currentHex and 0xFF).toInt()
                val makeHex: (Int, Int, Int) -> Long = { nr, ng, nb ->
                    (0xFFL shl 24) or ((nr.coerceIn(0, 255).toLong()) shl 16) or ((ng.coerceIn(0, 255).toLong()) shl 8) or nb.coerceIn(0, 255).toLong()
                }
                StudioSlider("R", "$r", r.toFloat(), 0f..255f, Color(0xFFFF5A5F)) { setHex(makeHex(it.roundToInt(), g, b)) }
                StudioSlider("G", "$g", g.toFloat(), 0f..255f, Color(0xFF22C55E)) { setHex(makeHex(r, it.roundToInt(), b)) }
                StudioSlider("B", "$b", b.toFloat(), 0f..255f, Color(0xFF38BDF8)) { setHex(makeHex(r, g, it.roundToInt())) }
            }

            // Visual effect toggles
            Text("Эффекты", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = config.symmetric,
                    onClick = { onConfigChange(config.copy(symmetric = !config.symmetric)) },
                    label = { Text("Симметрия", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
                FilterChip(
                    selected = config.mirrorReflection,
                    onClick = { onConfigChange(config.copy(mirrorReflection = !config.mirrorReflection)) },
                    label = { Text("Отражение", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
                FilterChip(
                    selected = config.peakCaps,
                    onClick = { onConfigChange(config.copy(peakCaps = !config.peakCaps)) },
                    label = { Text("Пики", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
                FilterChip(
                    selected = config.autoGain,
                    onClick = { onConfigChange(config.copy(autoGain = !config.autoGain)) },
                    label = { Text("Авто-уровень", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.Black)
                )
            }

            StudioSlider("Высота в плеере", "${config.heightDp} dp", config.heightDp.toFloat(), 36f..220f, accentColor) {
                onConfigChange(config.copy(heightDp = it.roundToInt()))
            }
            StudioSlider("Свечение", "${(config.glowIntensity * 100).roundToInt()}%", config.glowIntensity, 0f..1f, accentColor) {
                onConfigChange(config.copy(glowIntensity = it))
            }
            StudioSlider("Полосы", "${config.barCount}", config.barCount.toFloat(), 12f..64f, accentColor) {
                onConfigChange(config.copy(barCount = it.roundToInt()))
            }
            StudioSlider("Интервал", "%.1f dp".format(config.barGapDp), config.barGapDp, 0f..8f, accentColor) {
                onConfigChange(config.copy(barGapDp = it))
            }
            StudioSlider("Чувствительность", "${(config.sensitivity * 100).roundToInt()}%", config.sensitivity, 0.4f..2.5f, accentColor) {
                onConfigChange(config.copy(sensitivity = it))
            }
            StudioSlider("Сглаживание", "${(config.smoothing * 100).roundToInt()}%", config.smoothing, 0f..0.92f, accentColor) {
                onConfigChange(config.copy(smoothing = it))
            }
            StudioSlider("Толщина", "%.1f dp".format(config.thicknessDp), config.thicknessDp, 1.5f..8f, accentColor) {
                onConfigChange(config.copy(thicknessDp = it))
            }
            StudioSlider("Скругление", "%.1f dp".format(config.cornerRadiusDp), config.cornerRadiusDp, 0f..10f, accentColor) {
                onConfigChange(config.copy(cornerRadiusDp = it))
            }
            StudioSlider("Прозрачность", "${(config.opacity * 100).roundToInt()}%", config.opacity, 0.18f..1f, accentColor) {
                onConfigChange(config.copy(opacity = it))
            }
            StudioSlider("Усиление баса", "${(config.bassBoost * 100).roundToInt()}%", config.bassBoost, 0f..2f, accentColor) {
                onConfigChange(config.copy(bassBoost = it))
            }
        }
    }

    if (showFullscreenPreview) {
        Dialog(
            onDismissRequest = { showFullscreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF07080D))
            ) {
                if (config.placement == VisualizerPlacement.FULL_BACKGROUND) {
                    VisualizerStudioCanvas(
                        config = config,
                        barsState = barsState,
                        accentColor = accentColor,
                        previewAnimate = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
                        if (config.placement == VisualizerPlacement.AROUND_COVER || config.mode == VisualizerStudioMode.RING) {
                            VisualizerStudioCanvas(
                                config = config.copy(mode = if (config.mode == VisualizerStudioMode.OFF) VisualizerStudioMode.RING else config.mode),
                                barsState = barsState,
                                accentColor = accentColor,
                                previewAnimate = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (config.placement == VisualizerPlacement.BEHIND_COVER) {
                            VisualizerStudioCanvas(
                                config = config,
                                barsState = barsState,
                                accentColor = accentColor,
                                previewAnimate = true,
                                modifier = Modifier.fillMaxWidth().height(config.heightDp.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(170.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Brush.linearGradient(listOf(accentColor.copy(alpha = 0.55f), Color(0xFF151621))))
                                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(56.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Предпросмотр в плеере", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${config.mode.label} • ${config.placement.label} • ${config.heightDp} dp", color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp)
                    Spacer(Modifier.height(22.dp))
                    if (config.placement == VisualizerPlacement.BELOW_COVER && config.mode != VisualizerStudioMode.RING) {
                        VisualizerStudioCanvas(
                            config = config,
                            barsState = barsState,
                            accentColor = accentColor,
                            previewAnimate = true,
                            modifier = Modifier.fillMaxWidth().height(config.heightDp.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showFullscreenPreview = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(20.dp).size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
                }
            }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF1D1E26),
            title = { Text("Сохранить пресет", color = SpotifyTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePreset(name.ifBlank { "Мой пресет" })
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Сохранить", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Отмена", color = SpotifyTextSecondary) }
            }
        )
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = Color(0xFF1D1E26),
            title = { Text("Переименовать", color = SpotifyTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePreset(target.id, name)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                ) {
                    Text("Готово", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Отмена", color = SpotifyTextSecondary) }
            }
        )
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = SpotifyTextPrimary.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.height(28.dp)
        )
    }
}
