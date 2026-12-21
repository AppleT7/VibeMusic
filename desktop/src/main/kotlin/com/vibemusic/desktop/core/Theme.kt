package com.vibemusic.desktop.core

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.Base64

enum class ShellPreset(
    val label: String,
    val subtitle: String,
    val accent: Long,
    val bg: Long,
    val surface: Long,
    val card: Long,
    val text: Long,
    val radius: Int,
    val cardRadius: Int
) {
    VIBEMUSIC("VibeMusic", "Стекло и зелёный неон", 0xFF1ED760, 0xFF121212, 0xFF181818, 0xFF212121, 0xFFFFFFFF, 12, 16),
    SPOTIFY("Spotify", "Контрастный зелёный акцент", 0xFF1DB954, 0xFF121212, 0xFF181818, 0xFF242424, 0xFFFFFFFF, 8, 10),
    APPLE("Apple Music", "Чистый чёрный и коралловый", 0xFFFA243C, 0xFF000000, 0xFF0D0D0F, 0xFF1C1C22, 0xFFFFFFFF, 14, 16),
    YANDEX("Яндекс Музыка", "Тёплые тёмные оттенки и янтарь", 0xFFFFCC00, 0xFF0E0D0C, 0xFF171513, 0xFF221F1C, 0xFFFFFFFF, 18, 22),
    DEEZER("Deezer", "Глубокий фиолетовый Flow", 0xFFA238FF, 0xFF0B0712, 0xFF140D21, 0xFF1F1533, 0xFFFFFFFF, 14, 16),
    SOUNDCLOUD("SoundCloud", "Тёмные поверхности и оранжевый", 0xFFFF5500, 0xFF101010, 0xFF181818, 0xFF242424, 0xFFFFFFFF, 14, 16)
}

enum class PlayerLayoutStyle(val label: String) {
    CLASSIC("Классический"),
    FULLSCREEN("На весь экран"),
    VINYL("Винил"),
    MINIMAL("Минимализм"),
    CUSTOM_HUD("Свой HUD")
}

enum class VisualizerStyle(val label: String) {
    OFF("Выкл"), BARS("Полосы"), WAVE("Волна"), RING("Кольцо")
}

enum class SeekbarStyle(val label: String) {
    WAVEFORM("Волна"), SLIDER("Классика"), NEON("Неон")
}

@Serializable
data class HudLayoutPayload(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val visible: Boolean = true
)

data class VibePalette(
    val preset: ShellPreset,
    val accent: Long,
    val bg: Long,
    val surface: Long,
    val card: Long,
    val text: Long,
    val radius: Int,
    val cardRadius: Int,
    val fontScale: Float = 1f,
    val buttonScale: Float = 1f,
    val playerLayout: PlayerLayoutStyle = PlayerLayoutStyle.CLASSIC,
    val visualizer: VisualizerStyle = VisualizerStyle.BARS,
    val seekbar: SeekbarStyle = SeekbarStyle.SLIDER,
    val dockActions: List<String> = listOf("LYRICS", "SPEED", "EQUALIZER", "OUTPUT", "SLEEP", "MORE"),
    val hudLayouts: Map<String, HudLayoutPayload> = emptyMap()
) {
    val accentColor: Color get() = Color(accent)
    val bgColor: Color get() = Color(bg)
    val surfaceColor: Color get() = Color(surface)
    val cardColor: Color get() = Color(card)
    val textColor: Color get() = Color(text)
}

fun paletteFor(preset: ShellPreset): VibePalette = VibePalette(
    preset = preset,
    accent = preset.accent,
    bg = preset.bg,
    surface = preset.surface,
    card = preset.card,
    text = preset.text,
    radius = preset.radius,
    cardRadius = preset.cardRadius
)

/**
 * Cross-platform VibeMusic 2 theme codec. The same VM2: payload is used by Android,
 * desktop, PWA and iOS, so themes (including CUSTOM_HUD layouts) can be shared in chat.
 */
object Vm2ThemeCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    fun export(
        palette: VibePalette,
        profileName: String = "",
        author: String = "",
        extra: Map<String, String> = emptyMap()
    ): String {
        val obj = buildJsonObject {
            put("version", 2)
            if (profileName.isNotBlank()) put("name", profileName.trim())
            if (author.isNotBlank()) put("author", author.trim())
            put("stylePreset", palette.preset.name)
            put("accent", palette.accent)
            put("bg", palette.bg)
            put("surface", palette.surface)
            put("card", palette.card)
            put("text", palette.text)
            put("preset", palette.preset.name)
            put("fontScale", palette.fontScale.toDouble())
            put("radius", palette.radius)
            put("cardRadius", palette.cardRadius)
            put("layout", palette.playerLayout.name)
            put("vis", palette.visualizer.name)
            put("seekbar", palette.seekbar.name)
            put("btnScale", palette.buttonScale.toDouble())
            put("dockActions", palette.dockActions.joinToString(","))
            if (palette.hudLayouts.isNotEmpty()) {
                put("hudLayouts", json.encodeToJsonElement(
                    MapSerializer(String.serializer(), HudLayoutPayload.serializer()),
                    palette.hudLayouts
                ))
            }
            extra.forEach { (k, v) -> put(k, v) }
        }
        val raw = obj.toString()
        return "VM2:" + Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))
    }

    fun decode(rawInput: String): Result<VibePalette> = runCatching {
        val trimmed = rawInput.trim()
        val codeMatch = Regex("""VM[12]:[A-Za-z0-9+/=_-]+""").find(trimmed)?.value
        val jsonText = when {
            codeMatch != null -> {
                val payload = codeMatch.substringAfter(":")
                String(Base64.getDecoder().decode(payload), Charsets.UTF_8)
            }
            trimmed.startsWith("{") -> trimmed
            else -> Regex("""\{[\s\S]*}""").find(trimmed)?.value
                ?: error("Формат не распознан: нужен VM2:/VM1: код или JSON")
        }
        val obj = json.parseToJsonElement(jsonText).jsonObject
        fun str(name: String, fallback: String = "") =
            obj[name]?.jsonPrimitive?.contentOrNull ?: fallback
        fun long(name: String, fallback: Long) =
            obj[name]?.jsonPrimitive?.longOrNull ?: fallback
        fun int(name: String, fallback: Int) =
            obj[name]?.jsonPrimitive?.intOrNull ?: fallback
        fun float(name: String, fallback: Float) =
            obj[name]?.jsonPrimitive?.floatOrNull ?: fallback
        fun bool(name: String, fallback: Boolean) =
            obj[name]?.jsonPrimitive?.booleanOrNull ?: fallback

        val preset = runCatching { ShellPreset.valueOf(str("stylePreset", str("preset", "VIBEMUSIC"))) }
            .getOrDefault(ShellPreset.VIBEMUSIC)
        val base = paletteFor(preset)
        val hud: Map<String, HudLayoutPayload> = obj["hudLayouts"]?.let { el ->
            runCatching {
                json.decodeFromJsonElement(
                    MapSerializer(String.serializer(), HudLayoutPayload.serializer()),
                    el
                )
            }.getOrDefault(emptyMap())
        } ?: emptyMap()
        VibePalette(
            preset = preset,
            accent = long("accent", base.accent),
            bg = long("bg", base.bg),
            surface = long("surface", base.surface),
            card = long("card", base.card),
            text = long("text", base.text),
            radius = int("radius", base.radius).coerceIn(0, 28),
            cardRadius = int("cardRadius", base.cardRadius).coerceIn(0, 28),
            fontScale = float("fontScale", 1f).coerceIn(0.8f, 1.35f),
            buttonScale = float("btnScale", 1f).coerceIn(0.75f, 1.35f),
            playerLayout = runCatching { PlayerLayoutStyle.valueOf(str("layout", "CLASSIC")) }
                .getOrDefault(PlayerLayoutStyle.CLASSIC),
            visualizer = runCatching { VisualizerStyle.valueOf(str("vis", "BARS")) }
                .getOrDefault(VisualizerStyle.BARS),
            seekbar = runCatching { SeekbarStyle.valueOf(str("seekbar", "SLIDER")) }
                .getOrDefault(SeekbarStyle.SLIDER),
            dockActions = str("dockActions", "LYRICS,SPEED,EQUALIZER,OUTPUT,SLEEP,MORE")
                .split(",").map { it.trim() }.filter { it.isNotBlank() },
            hudLayouts = hud
        )
    }
}

fun Long.toHexColor(): String = "#%08X".format(this)
