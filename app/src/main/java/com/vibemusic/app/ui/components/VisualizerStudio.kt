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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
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
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
    WHITE("Белый")
}

data class VisualizerStudioConfig(
    val mode: VisualizerStudioMode = VisualizerStudioMode.SOUNDCLOUD_WAVE,
    val barCount: Int = 36,
    val sensitivity: Float = 1.2f,
    val smoothing: Float = 0.55f,
    val thicknessDp: Float = 3.2f,
    val cornerRadiusDp: Float = 3.0f,
    val opacity: Float = 0.92f,
    val bassBoost: Float = 0.8f,
    val colorMode: VisualizerColorMode = VisualizerColorMode.ACCENT,
    val primaryHex: Long = 0xFF1ED760,
    val secondaryHex: Long = 0xFF38BDF8
) {
    fun clamped(): VisualizerStudioConfig = copy(
        barCount = barCount.coerceIn(12, 64),
        sensitivity = sensitivity.takeIf { it.isFinite() }?.coerceIn(0.4f, 2.5f) ?: 1.2f,
        smoothing = smoothing.takeIf { it.isFinite() }?.coerceIn(0.0f, 0.92f) ?: 0.55f,
        thicknessDp = thicknessDp.takeIf { it.isFinite() }?.coerceIn(1.5f, 8.0f) ?: 3.2f,
        cornerRadiusDp = cornerRadiusDp.takeIf { it.isFinite() }?.coerceIn(0.0f, 10.0f) ?: 3.0f,
        opacity = opacity.takeIf { it.isFinite() }?.coerceIn(0.18f, 1.0f) ?: 0.92f,
        bassBoost = bassBoost.takeIf { it.isFinite() }?.coerceIn(0.0f, 2.0f) ?: 0.8f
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
            "vs1",
            c.mode.name,
            c.barCount.toString(),
            "%.3f".format(java.util.Locale.US, c.sensitivity),
            "%.3f".format(java.util.Locale.US, c.smoothing),
            "%.3f".format(java.util.Locale.US, c.thicknessDp),
            "%.3f".format(java.util.Locale.US, c.cornerRadiusDp),
            "%.3f".format(java.util.Locale.US, c.opacity),
            "%.3f".format(java.util.Locale.US, c.bassBoost),
            c.colorMode.name,
            c.primaryHex.toString(16),
            c.secondaryHex.toString(16)
        ).joinToString("|")
    }

    companion object {
        fun decode(raw: String?): VisualizerStudioConfig? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split("|")
            if (parts.size < 12 || parts[0] != "vs1") return null
            val mode = runCatching { VisualizerStudioMode.valueOf(parts[1]) }.getOrNull() ?: return null
            val colorMode = runCatching { VisualizerColorMode.valueOf(parts[9]) }.getOrDefault(VisualizerColorMode.ACCENT)
            return VisualizerStudioConfig(
                mode = mode,
                barCount = parts[2].toIntOrNull() ?: 36,
                sensitivity = parts[3].toFloatOrNull() ?: 1.2f,
                smoothing = parts[4].toFloatOrNull() ?: 0.55f,
                thicknessDp = parts[5].toFloatOrNull() ?: 3.2f,
                cornerRadiusDp = parts[6].toFloatOrNull() ?: 3.0f,
                opacity = parts[7].toFloatOrNull() ?: 0.92f,
                bassBoost = parts[8].toFloatOrNull() ?: 0.8f,
                colorMode = colorMode,
                primaryHex = parts[10].toLongOrNull(16) ?: 0xFF1ED760,
                secondaryHex = parts[11].toLongOrNull(16) ?: 0xFF38BDF8
            ).clamped()
        }

        fun fromLegacy(style: VisualizerStyle): VisualizerStudioConfig = when (style) {
            VisualizerStyle.OFF -> VisualizerStudioConfig(mode = VisualizerStudioMode.OFF)
            VisualizerStyle.BARS -> VisualizerStudioConfig(mode = VisualizerStudioMode.BARS, barCount = 32)
            VisualizerStyle.WAVE -> VisualizerStudioConfig(mode = VisualizerStudioMode.SMOOTH_WAVE, barCount = 40)
            VisualizerStyle.RING -> VisualizerStudioConfig(mode = VisualizerStudioMode.RING, barCount = 36)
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
            id = "bi_soundcloud",
            name = "SoundCloud",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.SOUNDCLOUD_WAVE,
                barCount = 48,
                sensitivity = 1.35f,
                smoothing = 0.45f,
                thicknessDp = 2.6f,
                cornerRadiusDp = 2.0f,
                opacity = 0.95f,
                bassBoost = 1.0f,
                colorMode = VisualizerColorMode.ACCENT,
                primaryHex = 0xFFFF5500,
                secondaryHex = 0xFFFF9A3C
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_mirror",
            name = "Зеркало",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.MIRRORED_BARS,
                barCount = 36,
                sensitivity = 1.3f,
                smoothing = 0.55f,
                thicknessDp = 3.4f,
                cornerRadiusDp = 4.0f,
                opacity = 0.94f,
                bassBoost = 1.1f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFF1ED760,
                secondaryHex = 0xFF38BDF8
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_neon",
            name = "Неон",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.SMOOTH_WAVE,
                barCount = 44,
                sensitivity = 1.4f,
                smoothing = 0.65f,
                thicknessDp = 3.0f,
                cornerRadiusDp = 3.0f,
                opacity = 0.96f,
                bassBoost = 0.9f,
                colorMode = VisualizerColorMode.GRADIENT,
                primaryHex = 0xFFA238FF,
                secondaryHex = 0xFFEC4899
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_ring",
            name = "Кольцо",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.RING,
                barCount = 36,
                sensitivity = 1.25f,
                smoothing = 0.55f,
                thicknessDp = 2.8f,
                cornerRadiusDp = 3.0f,
                opacity = 0.92f,
                bassBoost = 1.0f,
                colorMode = VisualizerColorMode.ACCENT
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_pulse",
            name = "Пульс баса",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.GLOW_PULSE,
                barCount = 24,
                sensitivity = 1.55f,
                smoothing = 0.62f,
                thicknessDp = 4.0f,
                cornerRadiusDp = 6.0f,
                opacity = 0.85f,
                bassBoost = 1.6f,
                colorMode = VisualizerColorMode.COVER
            ),
            isBuiltIn = true
        ),
        VisualizerStudioPreset(
            id = "bi_dots",
            name = "Точки",
            config = VisualizerStudioConfig(
                mode = VisualizerStudioMode.DOTS,
                barCount = 32,
                sensitivity = 1.2f,
                smoothing = 0.5f,
                thicknessDp = 4.2f,
                cornerRadiusDp = 8.0f,
                opacity = 0.92f,
                bassBoost = 0.7f,
                colorMode = VisualizerColorMode.WHITE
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

/** Shared draw-phase visualizer supporting all 8 studio modes. */
@Composable
fun VisualizerStudioCanvas(
    config: VisualizerStudioConfig,
    barsState: State<FloatArray>,
    accentColor: Color,
    coverColor: Color = accentColor,
    previewAnimate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "visPreview")
    val previewPhase = if (previewAnimate) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "visPreviewPhase"
        )
    } else null

    Canvas(modifier = modifier) {
        if (config.mode == VisualizerStudioMode.OFF) return@Canvas
        val raw = barsState.value
        val count = config.barCount.coerceIn(12, 64)
        val phase = previewPhase?.value ?: 0f

        val baseColor = when (config.colorMode) {
            VisualizerColorMode.ACCENT -> accentColor
            VisualizerColorMode.COVER -> coverColor
            VisualizerColorMode.GRADIENT -> Color(config.primaryHex)
            VisualizerColorMode.WHITE -> Color.White
        }
        val secondColor = when (config.colorMode) {
            VisualizerColorMode.GRADIENT -> Color(config.secondaryHex)
            VisualizerColorMode.COVER -> accentColor
            else -> baseColor.copy(alpha = (config.opacity * 0.45f).coerceIn(0.15f, 1f))
        }
        val alpha = config.opacity.coerceIn(0.18f, 1f)

        val amps = FloatArray(count) { i ->
            val src = if (previewAnimate || raw.isEmpty()) {
                val t = i.toFloat() / count
                0.22f + 0.58f * abs(sin(t * PI * 3.0 + phase)).toFloat() * (0.65f + 0.35f * cos(t * PI * 5.0 - phase * 1.4f).toFloat())
            } else {
                val mapped = (i.toFloat() / count * raw.size).toInt().coerceIn(0, raw.lastIndex)
                raw[mapped]
            }
            val isBass = i < (count * 0.22f).coerceAtLeast(2f)
            val bassFactor = if (isBass) (1f + config.bassBoost * 0.35f) else 1f
            (src * config.sensitivity * bassFactor).coerceIn(0.05f, 1f)
        }

        val thickness = config.thicknessDp.dp.toPx()
        val radius = CornerRadius(config.cornerRadiusDp.dp.toPx(), config.cornerRadiusDp.dp.toPx())

        when (config.mode) {
            VisualizerStudioMode.OFF -> Unit
            VisualizerStudioMode.BARS -> {
                val step = size.width / count
                val barW = (step * 0.65f).coerceAtMost(thickness * 2.2f).coerceAtLeast(2f)
                val brush = Brush.verticalGradient(listOf(baseColor.copy(alpha = alpha), secondColor.copy(alpha = alpha * 0.55f)))
                for (i in 0 until count) {
                    val h = (size.height * amps[i]).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(i * step + (step - barW) / 2f, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = radius
                    )
                }
            }
            VisualizerStudioMode.MIRRORED_BARS -> {
                val step = size.width / count
                val barW = (step * 0.64f).coerceAtMost(thickness * 2.0f).coerceAtLeast(2f)
                val midY = size.height / 2f
                val brush = Brush.verticalGradient(
                    listOf(secondColor.copy(alpha = alpha * 0.8f), baseColor.copy(alpha = alpha), secondColor.copy(alpha = alpha * 0.8f))
                )
                for (i in 0 until count) {
                    val half = (midY * amps[i] * 0.94f).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(i * step + (step - barW) / 2f, midY - half),
                        size = Size(barW, half * 2f),
                        cornerRadius = radius
                    )
                }
            }
            VisualizerStudioMode.SOUNDCLOUD_WAVE -> {
                val step = size.width / count
                val barW = (step * 0.62f).coerceAtLeast(1.8.dp.toPx())
                val splitY = size.height * 0.66f
                for (i in 0 until count) {
                    val upH = (splitY * amps[i] * 0.92f).coerceAtLeast(2.dp.toPx())
                    val downH = ((size.height - splitY) * amps[i] * 0.78f).coerceAtLeast(1.5.dp.toPx())
                    val x = i * step + (step - barW) / 2f
                    val barColor = if (i < (count * 0.42f).toInt() && previewAnimate) baseColor else baseColor.copy(alpha = if (i < count / 2) alpha else alpha * 0.50f)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, splitY - upH),
                        size = Size(barW, upH),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                    )
                    drawRoundRect(
                        color = barColor.copy(alpha = barColor.alpha * 0.42f),
                        topLeft = Offset(x, splitY + 1.5.dp.toPx()),
                        size = Size(barW, downH),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                    )
                }
            }
            VisualizerStudioMode.SMOOTH_WAVE -> {
                val strokePath = Path()
                val fillPath = Path()
                val pts = List(count) { i ->
                    val x = i.toFloat() / (count - 1).coerceAtLeast(1) * size.width
                    val y = size.height * (1f - amps[i] * 0.88f)
                    Offset(x, y)
                }
                pts.forEachIndexed { i, p ->
                    if (i == 0) {
                        strokePath.moveTo(p.x, p.y)
                        fillPath.moveTo(p.x, size.height)
                        fillPath.lineTo(p.x, p.y)
                    } else {
                        val prev = pts[i - 1]
                        val midX = (prev.x + p.x) / 2f
                        strokePath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                        fillPath.cubicTo(midX, prev.y, midX, p.y, p.x, p.y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(baseColor.copy(alpha = alpha * 0.40f), Color.Transparent))
                )
                drawPath(
                    path = strokePath,
                    brush = Brush.horizontalGradient(listOf(baseColor.copy(alpha = alpha), secondColor.copy(alpha = alpha))),
                    style = Stroke(width = thickness.coerceIn(1.8f, 6f), cap = StrokeCap.Round)
                )
            }
            VisualizerStudioMode.RING -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.34f
                drawCircle(baseColor.copy(alpha = alpha * 0.22f), radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i) / count
                    val ext = size.minDimension * 0.16f * amps[i]
                    drawLine(
                        color = if (i % 2 == 0) baseColor.copy(alpha = alpha) else secondColor.copy(alpha = alpha),
                        start = Offset(cx + cos(angle).toFloat() * r, cy + sin(angle).toFloat() * r),
                        end = Offset(cx + cos(angle).toFloat() * (r + ext), cy + sin(angle).toFloat() * (r + ext)),
                        strokeWidth = thickness.coerceIn(2f, 5.5f),
                        cap = StrokeCap.Round
                    )
                }
            }
            VisualizerStudioMode.GLOW_PULSE -> {
                val energy = amps.take((count / 4).coerceAtLeast(3)).average().toFloat().coerceIn(0.1f, 1f)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.minDimension * 0.48f
                val r = maxR * (0.55f + 0.45f * energy)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(baseColor.copy(alpha = alpha * 0.72f), secondColor.copy(alpha = alpha * 0.26f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = baseColor.copy(alpha = alpha * 0.75f),
                    radius = r * 0.58f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            VisualizerStudioMode.DOTS -> {
                val step = size.width / count
                val dotR = (thickness * 0.85f).coerceIn(2.dp.toPx(), 6.dp.toPx())
                for (i in 0 until count) {
                    val x = i * step + step / 2f
                    val y = size.height * (1f - amps[i] * 0.82f)
                    drawCircle(
                        color = if (i % 2 == 0) baseColor.copy(alpha = alpha) else secondColor.copy(alpha = alpha),
                        radius = dotR,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = alpha * 0.22f),
                        radius = dotR * 1.9f,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

/** Studio card inside CustomizationScreen: live preview + presets CRUD + fine controls. */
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

        // Live animated preview box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E0F14))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (config.mode == VisualizerStudioMode.OFF) {
                Text(
                    "Выключен",
                    color = SpotifyTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                VisualizerStudioCanvas(
                    config = config,
                    barsState = barsState,
                    accentColor = accentColor,
                    previewAnimate = true,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        // Presets strip (built-in + user)
        val allPresets = VisualizerStudioPresets.builtIns + userPresets
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            allPresets.forEach { preset ->
                val active = preset.config.mode == config.mode &&
                    preset.config.barCount == config.barCount &&
                    preset.config.colorMode == config.colorMode &&
                    abs(preset.config.sensitivity - config.sensitivity) < 0.05f
                FilterChip(
                    selected = active,
                    onClick = { onConfigChange(preset.config) },
                    label = { Text(preset.name, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = Color.Black
                    )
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
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(preset.config.primaryHex))
                        )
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
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = Color.Black
                    )
                )
            }
        }

        if (config.mode != VisualizerStudioMode.OFF) {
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
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }

            StudioSlider("Полосы", "${config.barCount}", config.barCount.toFloat(), 12f..64f, accentColor) {
                onConfigChange(config.copy(barCount = it.roundToInt()))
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
