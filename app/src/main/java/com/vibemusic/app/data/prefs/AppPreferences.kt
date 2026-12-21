package com.vibemusic.app.data.prefs

import android.content.Context
import android.util.Base64
import com.vibemusic.app.data.local.TrackMetadataCleaner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class AppFontStyle(val label: String) {
    SANS("Стандартный"),
    SANS_BOLD("Жирный"),
    SANS_LIGHT("Тонкий"),
    SERIF("Классика"),
    SERIF_BOLD("Журнальный"),
    MONO("Моно"),
    MONO_BOLD("Код Bold"),
    CURSIVE("Рукописный"),
    WIDE("Широкий"),
    COMPACT("Компактный"),
    CUSTOM("Свой шрифт")
}

enum class AppBgPreset(val label: String, val bgHex: Long, val surfaceHex: Long, val cardHex: Long) {
    SPOTIFY_DARK("По умолчанию", 0xFF121212, 0xFF181818, 0xFF212121),
    AMOLED_BLACK("AMOLED Чёрный", 0xFF000000, 0xFF0A0A0A, 0xFF141414),
    MIDNIGHT_BLUE("Ночной синий", 0xFF0B1120, 0xFF111827, 0xFF1E293B),
    DEEP_PLUM("Тёмный фиолет", 0xFF160D1C, 0xFF1F1327, 0xFF2D1C38),
    WARM_CHARCOAL("Тёплый графит", 0xFF181512, 0xFF211D19, 0xFF2B2621),
    FOREST_NIGHT("Лесная ночь", 0xFF091410, 0xFF0F1F19, 0xFF172E25),
    CRIMSON_DARK("Тёмный рубин", 0xFF1A0B0E, 0xFF241014, 0xFF33171D),
    SLATE_LIGHT("Светло-серый", 0xFF23272E, 0xFF2C313A, 0xFF363C47)
}

enum class LauncherIconStyle(val label: String, val aliasClass: String, val previewColorHex: Long) {
    GREEN("Волна", "com.vibemusic.app.LauncherGreen", 0xFF1ED760),
    AMOLED("Нота", "com.vibemusic.app.LauncherAmoled", 0xFFFFFFFF),
    PURPLE("Винил", "com.vibemusic.app.LauncherPurple", 0xFFA855F7),
    BLUE("Play", "com.vibemusic.app.LauncherBlue", 0xFF3B82F6),
    RED("Наушники", "com.vibemusic.app.LauncherRed", 0xFFEF4444),
    GOLD("Звезда", "com.vibemusic.app.LauncherGold", 0xFFFACC15)
}

enum class LogoShape(val label: String) {
    CIRCLE("Круг"),
    ROUNDED("Скруглённый"),
    SQUARE("Квадрат")
}

enum class PlayerLayoutStyle(val label: String) {
    CLASSIC("Классический"),
    FULLSCREEN("На весь экран"),
    VINYL("Винил"),
    MINIMAL("Минимализм"),
    CUSTOM_HUD("Кастомный HUD")
}

data class HudElementLayout(
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val visible: Boolean = true
)

data class HudPreset(
    val key: String,
    val name: String,
    val layouts: Map<String, HudElementLayout>
)

object HudElements {
    const val ARTWORK = "ARTWORK"
    const val TITLE_ARTIST = "TITLE_ARTIST"
    const val FAVORITE_BTN = "FAVORITE_BTN"
    const val SEEKBAR = "SEEKBAR"
    const val PLAY_PAUSE = "PLAY_PAUSE"
    const val PREV_BTN = "PREV_BTN"
    const val NEXT_BTN = "NEXT_BTN"
    const val SHUFFLE_BTN = "SHUFFLE_BTN"
    const val REPEAT_BTN = "REPEAT_BTN"
    const val LYRICS_PILL = "LYRICS_PILL"
    const val OUTPUT_BTN = "OUTPUT_BTN"
    const val SPEED_BTN = "SPEED_BTN"
    const val EQ_BTN = "EQ_BTN"
    const val TIMER_BTN = "TIMER_BTN"
    const val SHARE_BTN = "SHARE_BTN"
    const val VISUALIZER_RING = "VISUALIZER_RING"
    const val VISUALIZER_BAR = "VISUALIZER_BAR"
    const val VINYL_DISC = "VINYL_DISC"
    const val TIME_PILL = "TIME_PILL"
    const val LYRICS_CARD = "LYRICS_CARD"
    const val QUEUE_BTN = "QUEUE_BTN"
    const val PLAYLIST_BTN = "PLAYLIST_BTN"
    const val DOWNLOAD_BTN = "DOWNLOAD_BTN"
    const val AMBIENT_BTN = "AMBIENT_BTN"
    const val CAR_MODE_BTN = "CAR_MODE_BTN"
    const val RADIO_BTN = "RADIO_BTN"
    const val QUALITY_BADGE = "QUALITY_BADGE"
    const val VOLUME_SLIDER = "VOLUME_SLIDER"

    val allIds: List<String> = listOf(
        VISUALIZER_RING, VISUALIZER_BAR,
        ARTWORK, VINYL_DISC, TITLE_ARTIST, FAVORITE_BTN, OUTPUT_BTN, SEEKBAR, TIME_PILL, QUALITY_BADGE,
        SHUFFLE_BTN, PREV_BTN, PLAY_PAUSE, NEXT_BTN, REPEAT_BTN,
        VOLUME_SLIDER,
        LYRICS_PILL, LYRICS_CARD, EQ_BTN, SPEED_BTN, TIMER_BTN,
        QUEUE_BTN, PLAYLIST_BTN, DOWNLOAD_BTN, AMBIENT_BTN, CAR_MODE_BTN, RADIO_BTN, SHARE_BTN
    )

    val categories: List<Pair<String, List<String>>> = listOf(
        "Основа" to listOf(ARTWORK, VINYL_DISC, TITLE_ARTIST, SEEKBAR, TIME_PILL, QUALITY_BADGE),
        "Управление" to listOf(PLAY_PAUSE, PREV_BTN, NEXT_BTN, SHUFFLE_BTN, REPEAT_BTN, FAVORITE_BTN, VOLUME_SLIDER),
        "Функции" to listOf(
            LYRICS_PILL, LYRICS_CARD, EQ_BTN, SPEED_BTN, TIMER_BTN,
            QUEUE_BTN, PLAYLIST_BTN, DOWNLOAD_BTN, OUTPUT_BTN,
            AMBIENT_BTN, CAR_MODE_BTN, RADIO_BTN, SHARE_BTN
        ),
        "Визуал" to listOf(VISUALIZER_RING, VISUALIZER_BAR)
    )

    val labels: Map<String, String> = mapOf(
        ARTWORK to "Обложка",
        VINYL_DISC to "Винил",
        TITLE_ARTIST to "Название и исполнитель",
        FAVORITE_BTN to "Избранное",
        SEEKBAR to "Полоса перемотки",
        TIME_PILL to "Время трека",
        QUALITY_BADGE to "Качество звука",
        PLAY_PAUSE to "Play / Пауза",
        PREV_BTN to "Предыдущий трек",
        NEXT_BTN to "Следующий трек",
        SHUFFLE_BTN to "Перемешать",
        REPEAT_BTN to "Повтор",
        LYRICS_PILL to "Кнопка текста",
        LYRICS_CARD to "Живой текст",
        OUTPUT_BTN to "Вывод звука",
        SPEED_BTN to "Скорость",
        EQ_BTN to "Эквалайзер",
        TIMER_BTN to "Таймер сна",
        QUEUE_BTN to "Очередь",
        PLAYLIST_BTN to "В плейлист",
        DOWNLOAD_BTN to "Скачать",
        AMBIENT_BTN to "Фоновые звуки",
        CAR_MODE_BTN to "За рулём",
        RADIO_BTN to "Радио",
        SHARE_BTN to "Поделиться",
        VOLUME_SLIDER to "Громкость",
        VISUALIZER_RING to "Кольцо визуализатора",
        VISUALIZER_BAR to "Спектр визуализатора"
    )

    val defaultLayouts: Map<String, HudElementLayout> = mapOf(
        VISUALIZER_RING to HudElementLayout(0.5f, 0.255f, 1f, 0.9f, true),
        VISUALIZER_BAR to HudElementLayout(0.5f, 0.80f, 1f, 0.85f, false),
        ARTWORK to HudElementLayout(0.5f, 0.255f, 1f),
        VINYL_DISC to HudElementLayout(0.5f, 0.255f, 1f, 1f, false),
        TITLE_ARTIST to HudElementLayout(0.5f, 0.425f, 1f),
        FAVORITE_BTN to HudElementLayout(0.86f, 0.255f, 1f),
        OUTPUT_BTN to HudElementLayout(0.14f, 0.255f, 1f),
        SEEKBAR to HudElementLayout(0.5f, 0.515f, 1f),
        TIME_PILL to HudElementLayout(0.5f, 0.47f, 1f, 0.92f, false),
        QUALITY_BADGE to HudElementLayout(0.5f, 0.08f, 1f, 0.92f, false),
        SHUFFLE_BTN to HudElementLayout(0.115f, 0.62f, 1f),
        PREV_BTN to HudElementLayout(0.30f, 0.62f, 1f),
        PLAY_PAUSE to HudElementLayout(0.5f, 0.62f, 1f),
        NEXT_BTN to HudElementLayout(0.70f, 0.62f, 1f),
        REPEAT_BTN to HudElementLayout(0.885f, 0.62f, 1f),
        VOLUME_SLIDER to HudElementLayout(0.5f, 0.81f, 1f, 0.95f, false),
        LYRICS_PILL to HudElementLayout(0.20f, 0.80f, 1f, 1f, false),
        LYRICS_CARD to HudElementLayout(0.5f, 0.84f, 1f, 0.95f, false),
        EQ_BTN to HudElementLayout(0.35f, 0.88f, 1f, 1f, false),
        SPEED_BTN to HudElementLayout(0.80f, 0.80f, 1f, 1f, false),
        TIMER_BTN to HudElementLayout(0.65f, 0.88f, 1f, 1f, false),
        QUEUE_BTN to HudElementLayout(0.20f, 0.72f, 1f, 1f, false),
        PLAYLIST_BTN to HudElementLayout(0.35f, 0.72f, 1f, 1f, false),
        DOWNLOAD_BTN to HudElementLayout(0.65f, 0.72f, 1f, 1f, false),
        AMBIENT_BTN to HudElementLayout(0.20f, 0.88f, 1f, 1f, false),
        CAR_MODE_BTN to HudElementLayout(0.80f, 0.88f, 1f, 1f, false),
        RADIO_BTN to HudElementLayout(0.80f, 0.72f, 1f, 1f, false),
        SHARE_BTN to HudElementLayout(0.5f, 0.725f, 1f)
    )

    val presets: List<HudPreset> = listOf(
        HudPreset("classic", "Классика", emptyMap()),
        HudPreset(
            "soundcloud", "SoundCloud",
            mapOf(
                VISUALIZER_RING to HudElementLayout(0.5f, 0.25f, 1f, 0.5f, false),
                VISUALIZER_BAR to HudElementLayout(0.5f, 0.52f, 1.0f, 0.92f, true),
                ARTWORK to HudElementLayout(0.5f, 0.26f, 1.38f, 1f, true),
                VINYL_DISC to HudElementLayout(0.5f, 0.26f, 1f, 1f, false),
                QUALITY_BADGE to HudElementLayout(0.5f, 0.075f, 0.95f, 0.9f, true),
                TITLE_ARTIST to HudElementLayout(0.5f, 0.435f, 1f, 1f, true),
                TIME_PILL to HudElementLayout(0.5f, 0.65f, 0.95f, 0.92f, true),
                SEEKBAR to HudElementLayout(0.5f, 0.595f, 1f, 1f, true),
                SHUFFLE_BTN to HudElementLayout(0.115f, 0.74f, 0.95f, 0.9f, true),
                PREV_BTN to HudElementLayout(0.30f, 0.74f, 1f, 1f, true),
                PLAY_PAUSE to HudElementLayout(0.5f, 0.74f, 1.12f, 1f, true),
                NEXT_BTN to HudElementLayout(0.70f, 0.74f, 1f, 1f, true),
                REPEAT_BTN to HudElementLayout(0.885f, 0.74f, 0.95f, 0.9f, true),
                FAVORITE_BTN to HudElementLayout(0.20f, 0.875f, 1f, 1f, true),
                QUEUE_BTN to HudElementLayout(0.40f, 0.875f, 1f, 1f, true),
                PLAYLIST_BTN to HudElementLayout(0.60f, 0.875f, 1f, 1f, true),
                SHARE_BTN to HudElementLayout(0.80f, 0.875f, 1f, 1f, true),
                OUTPUT_BTN to HudElementLayout(0.14f, 0.26f, 1f, 0.9f, false),
                LYRICS_PILL to HudElementLayout(0.20f, 0.80f, 1f, 1f, false),
                LYRICS_CARD to HudElementLayout(0.5f, 0.92f, 1f, 1f, false),
                EQ_BTN to HudElementLayout(0.35f, 0.88f, 1f, 1f, false),
                SPEED_BTN to HudElementLayout(0.80f, 0.80f, 1f, 1f, false),
                TIMER_BTN to HudElementLayout(0.65f, 0.88f, 1f, 1f, false),
                DOWNLOAD_BTN to HudElementLayout(0.65f, 0.72f, 1f, 1f, false),
                AMBIENT_BTN to HudElementLayout(0.20f, 0.88f, 1f, 1f, false),
                CAR_MODE_BTN to HudElementLayout(0.80f, 0.88f, 1f, 1f, false),
                RADIO_BTN to HudElementLayout(0.80f, 0.72f, 1f, 1f, false)
            )
        ),
        HudPreset(
            "bottom", "Одной рукой снизу",
            mapOf(
                VISUALIZER_RING to HudElementLayout(0.5f, 0.24f, 1f, 0.9f, true),
                ARTWORK to HudElementLayout(0.5f, 0.24f, 1f, 1f, true),
                FAVORITE_BTN to HudElementLayout(0.86f, 0.24f, 1f, 1f, true),
                OUTPUT_BTN to HudElementLayout(0.14f, 0.24f, 1f, 1f, true),
                TITLE_ARTIST to HudElementLayout(0.5f, 0.375f, 1f, 1f, true),
                SEEKBAR to HudElementLayout(0.5f, 0.465f, 1f, 1f, true),
                SHUFFLE_BTN to HudElementLayout(0.115f, 0.60f, 1f, 1f, true),
                PREV_BTN to HudElementLayout(0.30f, 0.60f, 1f, 1f, true),
                PLAY_PAUSE to HudElementLayout(0.5f, 0.60f, 1f, 1f, true),
                NEXT_BTN to HudElementLayout(0.70f, 0.60f, 1f, 1f, true),
                REPEAT_BTN to HudElementLayout(0.885f, 0.60f, 1f, 1f, true),
                SHARE_BTN to HudElementLayout(0.5f, 0.715f, 1f, 1f, true),
                LYRICS_PILL to HudElementLayout(0.20f, 0.80f, 1f, 1f, false),
                EQ_BTN to HudElementLayout(0.35f, 0.88f, 1f, 1f, false),
                SPEED_BTN to HudElementLayout(0.80f, 0.80f, 1f, 1f, false),
                TIMER_BTN to HudElementLayout(0.65f, 0.88f, 1f, 1f, false)
            )
        ),
        HudPreset(
            "minimal", "Минимал-клип",
            mapOf(
                VISUALIZER_RING to HudElementLayout(0.5f, 0.5f, 1f, 0.5f, false),
                ARTWORK to HudElementLayout(0.17f, 0.12f, 0.45f, 1f, true),
                TITLE_ARTIST to HudElementLayout(0.63f, 0.12f, 0.82f, 1f, true),
                SEEKBAR to HudElementLayout(0.5f, 0.78f, 1f, 0.9f, true),
                SHUFFLE_BTN to HudElementLayout(0.115f, 0.88f, 1f, 0.8f, false),
                PREV_BTN to HudElementLayout(0.30f, 0.88f, 1f, 1f, true),
                PLAY_PAUSE to HudElementLayout(0.5f, 0.88f, 1f, 1f, true),
                NEXT_BTN to HudElementLayout(0.70f, 0.88f, 1f, 1f, true),
                REPEAT_BTN to HudElementLayout(0.885f, 0.88f, 1f, 0.8f, false),
                FAVORITE_BTN to HudElementLayout(0.88f, 0.88f, 1f, 0.9f, true),
                OUTPUT_BTN to HudElementLayout(0.14f, 0.12f, 1f, 0.9f, false),
                LYRICS_PILL to HudElementLayout(0.20f, 0.80f, 1f, 0.9f, false),
                EQ_BTN to HudElementLayout(0.38f, 0.80f, 1f, 0.9f, false),
                SPEED_BTN to HudElementLayout(0.60f, 0.80f, 1f, 0.9f, false),
                TIMER_BTN to HudElementLayout(0.80f, 0.80f, 1f, 0.9f, false),
                SHARE_BTN to HudElementLayout(0.5f, 0.70f, 1f, 0.9f, false)
            )
        ),
        HudPreset(
            "cyber", "Кибер-HUD",
            mapOf(
                VISUALIZER_RING to HudElementLayout(0.5f, 0.30f, 1f, 0.9f, true),
                ARTWORK to HudElementLayout(0.5f, 0.30f, 1f, 1f, true),
                LYRICS_PILL to HudElementLayout(0.20f, 0.075f, 1f, 1f, true),
                SPEED_BTN to HudElementLayout(0.80f, 0.075f, 1f, 1f, true),
                OUTPUT_BTN to HudElementLayout(0.10f, 0.165f, 1f, 1f, true),
                FAVORITE_BTN to HudElementLayout(0.30f, 0.165f, 1f, 1f, true),
                EQ_BTN to HudElementLayout(0.50f, 0.165f, 1f, 1f, true),
                TIMER_BTN to HudElementLayout(0.70f, 0.165f, 1f, 1f, true),
                SHARE_BTN to HudElementLayout(0.90f, 0.165f, 1f, 1f, true),
                TITLE_ARTIST to HudElementLayout(0.5f, 0.43f, 1f, 1f, true),
                SEEKBAR to HudElementLayout(0.5f, 0.535f, 1f, 0.95f, true),
                SHUFFLE_BTN to HudElementLayout(0.10f, 0.67f, 1f, 0.95f, true),
                PREV_BTN to HudElementLayout(0.28f, 0.67f, 1f, 1f, true),
                PLAY_PAUSE to HudElementLayout(0.5f, 0.67f, 1f, 1f, true),
                NEXT_BTN to HudElementLayout(0.72f, 0.67f, 1f, 1f, true),
                REPEAT_BTN to HudElementLayout(0.90f, 0.67f, 1f, 0.95f, true)
            )
        )
    )

    fun clamp(layout: HudElementLayout): HudElementLayout = HudElementLayout(
        xFraction = layout.xFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f,
        yFraction = layout.yFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f,
        scale = layout.scale.takeIf { it.isFinite() }?.coerceIn(0.4f, 2.5f) ?: 1f,
        alpha = layout.alpha.takeIf { it.isFinite() }?.coerceIn(0.05f, 1f) ?: 1f,
        visible = layout.visible
    )

    fun isAllowedId(id: String): Boolean = id in allIds || id.startsWith("custom_")

    fun normalize(raw: Map<String, HudElementLayout>): Map<String, HudElementLayout> {
        val result = LinkedHashMap<String, HudElementLayout>()
        allIds.forEach { id ->
            result[id] = clamp(raw[id] ?: defaultLayouts.getValue(id))
        }
        raw.forEach { (id, layout) ->
            if (id.startsWith("custom_")) {
                result[id] = clamp(layout)
            }
        }
        return result
    }

    fun presetLayouts(key: String): Map<String, HudElementLayout> {
        val preset = presets.firstOrNull { it.key == key } ?: return normalize(emptyMap())
        return normalize(defaultLayouts + preset.layouts)
    }

    fun serialize(layouts: Map<String, HudElementLayout>): String {
        if (layouts.isEmpty()) return "{}"
        val obj = JSONObject()
        fun clean(v: Float): Double = ((v.coerceIn(-10f, 10f) * 10000f).roundToInt() / 10000f).toDouble()
        layouts.forEach { (id, layout) ->
            if (isAllowedId(id)) {
                val item = JSONObject()
                item.put("x", clean(layout.xFraction))
                item.put("y", clean(layout.yFraction))
                item.put("scale", clean(layout.scale))
                item.put("alpha", clean(layout.alpha))
                item.put("visible", layout.visible)
                obj.put(id, item)
            }
        }
        return obj.toString()
    }

    fun parse(raw: String?): Map<String, HudElementLayout> {
        if (raw.isNullOrBlank()) return emptyMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        return parseJson(obj)
    }

    fun parseJson(obj: JSONObject): Map<String, HudElementLayout> {
        val result = LinkedHashMap<String, HudElementLayout>()
        obj.keys().forEach { rawId ->
            val id = if (rawId.startsWith("custom_", ignoreCase = true)) {
                "custom_" + rawId.substring(7)
            } else {
                rawId.uppercase()
            }
            if (isAllowedId(id)) {
                val item = obj.optJSONObject(rawId) ?: return@forEach
                val x = item.optDouble("x", item.optDouble("xFraction", 0.5)).toFloat()
                val y = item.optDouble("y", item.optDouble("yFraction", 0.5)).toFloat()
                val scale = item.optDouble("scale", 1.0).toFloat()
                val alpha = item.optDouble("alpha", 1.0).toFloat()
                val visible = item.optBoolean("visible", true)
                result[id] = clamp(HudElementLayout(x, y, scale, alpha, visible))
            }
        }
        return result
    }
}

enum class NowPlayingVisualMode(val label: String) {
    COVER("Обложка"),
    LYRICS("Текст"),
    VIDEO("Клип")
}

enum class VisualizerStyle(val label: String) {
    OFF("Выкл"),
    BARS("Полосы"),
    WAVE("Волна"),
    RING("Кольцо")
}

enum class SeekbarStyle(val label: String) {
    WAVEFORM("Волна"),
    SLIDER("Классика"),
    NEON("Неон")
}

enum class NavBarStyle(val label: String) {
    PILL("Капсула (Vibe)"),
    MINIMAL("Минимал (Spotify/Apple)"),
    DOT("Точка (Яндекс)"),
    TOP_LINE("Полоска (Deezer)")
}

enum class MiniPlayerStyle(val label: String) {
    GLASS("Стекло (Vibe)"),
    SPOTIFY_BAR("Панель (Spotify)"),
    APPLE_FLOAT("Матовая капсула (Apple)"),
    YANDEX_PILL("Овал (Яндекс)"),
    DEEZER_TOP("Контраст (Deezer)")
}

enum class PlayButtonStyle(val label: String) {
    WHITE_CIRCLE("Белый круг"),
    ACCENT_CIRCLE("Цветной круг"),
    APPLE_BARE("Без круга (Apple)"),
    SQUIRCLE("Квадрат скругл.")
}

enum class SmartShuffleMode(val label: String, val subtitle: String) {
    RANDOM("Случайно", "Классический случайный порядок"),
    NO_REPEAT_ARTIST("Без повтора артиста", "Разводит треки одного исполнителя"),
    GENRE_FLOW("Плавный поток", "Плавные переходы по жанру и вайбу, как в Spotify")
}

enum class PlayerDockAction(val label: String) {
    LYRICS("Текст"),
    SPEED("Скорость"),
    EQUALIZER("Эквалайзер"),
    OUTPUT("Вывод звука"),
    AMBIENT("Фон"),
    SLEEP("Таймер"),
    CAR_MODE("За рулём"),
    TRIMMER("Рингтон"),
    RADIO("Радио"),
    ARTIST("Артист"),
    QUEUE("Очередь"),
    DOWNLOAD("Скачать"),
    SHARE("Поделиться"),
    MORE("Ещё");

    companion object {
        val defaultDock: List<PlayerDockAction> = listOf(LYRICS, SPEED, EQUALIZER, OUTPUT, SLEEP, MORE)

        fun serialize(list: List<PlayerDockAction>): String =
            list.distinct().joinToString(",") { it.name }

        fun deserialize(raw: String?): List<PlayerDockAction> {
            if (raw.isNullOrBlank()) return defaultDock
            val parsed = raw.split(",")
                .mapNotNull { tok -> runCatching { valueOf(tok.trim()) }.getOrNull() }
                .distinct()
            return parsed.ifEmpty { defaultDock }
        }
    }
}

enum class AppStylePreset(
    val label: String,
    val subtitle: String,
    val accentHex: Long,
    val bgHex: Long,
    val surfaceHex: Long,
    val cardHex: Long,
    val textHex: Long,
    val bgPreset: AppBgPreset,
    val fontStyle: AppFontStyle,
    val playerLayout: PlayerLayoutStyle,
    val visualizerStyle: VisualizerStyle,
    val seekbarStyle: SeekbarStyle,
    val navBarStyle: NavBarStyle,
    val miniPlayerStyle: MiniPlayerStyle,
    val playButtonStyle: PlayButtonStyle,
    val cornerRadiusDp: Int,
    val cardCornerRadiusDp: Int,
    val meshGradient: Boolean,
    val compact: Boolean
) {
    VIBEMUSIC(
        label = "VibeMusic",
        subtitle = "Стекло и неон (по умолчанию)",
        accentHex = 0xFF1ED760,
        bgHex = 0xFF121212,
        surfaceHex = 0xFF181818,
        cardHex = 0xFF212121,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.SPOTIFY_DARK,
        fontStyle = AppFontStyle.SANS,
        playerLayout = PlayerLayoutStyle.CLASSIC,
        visualizerStyle = VisualizerStyle.OFF,
        seekbarStyle = SeekbarStyle.WAVEFORM,
        navBarStyle = NavBarStyle.PILL,
        miniPlayerStyle = MiniPlayerStyle.GLASS,
        playButtonStyle = PlayButtonStyle.WHITE_CIRCLE,
        cornerRadiusDp = 12,
        cardCornerRadiusDp = 16,
        meshGradient = true,
        compact = false
    ),
    YANDEX(
        label = "Яндекс Музыка",
        subtitle = "Волна в центре, точка, янтарь",
        accentHex = 0xFFFFCC00,
        bgHex = 0xFF0E0D0C,
        surfaceHex = 0xFF171513,
        cardHex = 0xFF221F1C,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.WARM_CHARCOAL,
        fontStyle = AppFontStyle.SANS_BOLD,
        playerLayout = PlayerLayoutStyle.CLASSIC,
        visualizerStyle = VisualizerStyle.WAVE,
        seekbarStyle = SeekbarStyle.NEON,
        navBarStyle = NavBarStyle.DOT,
        miniPlayerStyle = MiniPlayerStyle.YANDEX_PILL,
        playButtonStyle = PlayButtonStyle.ACCENT_CIRCLE,
        cornerRadiusDp = 18,
        cardCornerRadiusDp = 22,
        meshGradient = true,
        compact = false
    ),
    APPLE(
        label = "Apple Music",
        subtitle = "Крупный iOS-стиль, стекло и алый",
        accentHex = 0xFFFA243C,
        bgHex = 0xFF000000,
        surfaceHex = 0xFF0D0D0F,
        cardHex = 0xFF1C1C22,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.AMOLED_BLACK,
        fontStyle = AppFontStyle.SANS,
        playerLayout = PlayerLayoutStyle.FULLSCREEN,
        visualizerStyle = VisualizerStyle.OFF,
        seekbarStyle = SeekbarStyle.SLIDER,
        navBarStyle = NavBarStyle.MINIMAL,
        miniPlayerStyle = MiniPlayerStyle.APPLE_FLOAT,
        playButtonStyle = PlayButtonStyle.APPLE_BARE,
        cornerRadiusDp = 14,
        cardCornerRadiusDp = 16,
        meshGradient = true,
        compact = false
    ),
    SPOTIFY(
        label = "Spotify",
        subtitle = "Сетка 2x3, плоский бар и минимал",
        accentHex = 0xFF1DB954,
        bgHex = 0xFF121212,
        surfaceHex = 0xFF181818,
        cardHex = 0xFF242424,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.SPOTIFY_DARK,
        fontStyle = AppFontStyle.SANS,
        playerLayout = PlayerLayoutStyle.CLASSIC,
        visualizerStyle = VisualizerStyle.OFF,
        seekbarStyle = SeekbarStyle.SLIDER,
        navBarStyle = NavBarStyle.MINIMAL,
        miniPlayerStyle = MiniPlayerStyle.SPOTIFY_BAR,
        playButtonStyle = PlayButtonStyle.WHITE_CIRCLE,
        cornerRadiusDp = 8,
        cardCornerRadiusDp = 10,
        meshGradient = false,
        compact = true
    ),
    DEEZER(
        label = "Deezer",
        subtitle = "Flow-кольцо, полоска и ультрафиолет",
        accentHex = 0xFFA238FF,
        bgHex = 0xFF0B0712,
        surfaceHex = 0xFF140D21,
        cardHex = 0xFF1F1533,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.DEEP_PLUM,
        fontStyle = AppFontStyle.SANS_BOLD,
        playerLayout = PlayerLayoutStyle.VINYL,
        visualizerStyle = VisualizerStyle.BARS,
        seekbarStyle = SeekbarStyle.NEON,
        navBarStyle = NavBarStyle.TOP_LINE,
        miniPlayerStyle = MiniPlayerStyle.DEEZER_TOP,
        playButtonStyle = PlayButtonStyle.ACCENT_CIRCLE,
        cornerRadiusDp = 14,
        cardCornerRadiusDp = 16,
        meshGradient = true,
        compact = false
    ),
    SOUNDCLOUD(
        label = "SoundCloud",
        subtitle = "Тёмная тема с оранжевым акцентом",
        accentHex = 0xFFFF5500,
        bgHex = 0xFF101010,
        surfaceHex = 0xFF181818,
        cardHex = 0xFF242424,
        textHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.SPOTIFY_DARK,
        fontStyle = AppFontStyle.SANS,
        playerLayout = PlayerLayoutStyle.CLASSIC,
        visualizerStyle = VisualizerStyle.WAVE,
        seekbarStyle = SeekbarStyle.WAVEFORM,
        navBarStyle = NavBarStyle.TOP_LINE,
        miniPlayerStyle = MiniPlayerStyle.DEEZER_TOP,
        playButtonStyle = PlayButtonStyle.ACCENT_CIRCLE,
        cornerRadiusDp = 12,
        cardCornerRadiusDp = 16,
        meshGradient = false,
        compact = false
    )
}

enum class WaveMood(val label: String, val keywords: List<String>) {
    ANY("Любое", emptyList()),
    ENERGETIC("Бодрое", listOf("phonk", "electronic", "dance", "hyperpop")),
    HAPPY("Весёлое", listOf("pop", "summer", "dance")),
    CALM("Спокойное", listOf("chill", "lofi", "ambient", "acoustic")),
    SAD("Грустное", listOf("sad", "indie", "melancholy")),
    GYM("Для зала", listOf("phonk", "workout", "hardstyle", "trap"))
}

enum class WaveCharacter(val label: String) {
    MIX("Микс"),
    FAVORITE("Любимое"),
    DISCOVERY("Новое"),
    POPULAR("Хиты")
}

enum class WaveLanguage(val label: String) {
    ALL("Все языки"),
    RUSSIAN("Русский"),
    FOREIGN("Зарубежный")
}

data class UserPreferencesState(
    val wallpaperUri: String? = null,
    val wallpaperAlpha: Float = 0.25f,
    val audioFormat: String = "m4a",
    val accentColorHex: Long = 0xFF1ED760,
    val bgColorHex: Long = 0xFF121212,
    val surfaceColorHex: Long = 0xFF181818,
    val cardColorHex: Long = 0xFF212121,
    val textColorHex: Long = 0xFFFFFFFF,
    val bgPreset: AppBgPreset = AppBgPreset.SPOTIFY_DARK,
    val fontStyle: AppFontStyle = AppFontStyle.SANS,
    val customFontPath: String? = null,
    val fontScale: Float = 1.0f,
    val cornerRadiusDp: Int = 8,
    val cardCornerRadiusDp: Int = 12,
    val compactMode: Boolean = false,
    val stylePreset: AppStylePreset = AppStylePreset.VIBEMUSIC,
    val launcherIcon: LauncherIconStyle = LauncherIconStyle.GREEN,
    val customLogoUri: String? = null,
    val customLogoShape: LogoShape = LogoShape.CIRCLE,
    val customLogoBorderWidthDp: Int = 2,
    // VibeMusic 2.0 Audio, Player & Smart Features
    val crossfadeSeconds: Int = 0,
    val skipSilence: Boolean = false,
    val normalizeVolume: Boolean = false,
    val autoDeviceEq: Boolean = true,
    val playerLayout: PlayerLayoutStyle = PlayerLayoutStyle.CLASSIC,
    val hudLayouts: Map<String, HudElementLayout> = emptyMap(),
    val nowPlayingVisualMode: NowPlayingVisualMode = NowPlayingVisualMode.COVER,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.OFF,
    val seekbarStyle: SeekbarStyle = SeekbarStyle.WAVEFORM,
    val showPlayerLyricsPill: Boolean = true,
    val keepScreenOnLyricsVideo: Boolean = true,
    val homeShowWave: Boolean = true,
    val homeShowMixes: Boolean = true,
    val homeShowRecent: Boolean = true,
    val homeShowCharts: Boolean = true,
    val meshGradientBg: Boolean = true,
    val materialYouDynamic: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val smartCacheEnabled: Boolean = true,
    val smartCacheLimitMb: Int = 2048,
    val autoPlayOnBluetooth: Boolean = false,
    val shakeToSkip: Boolean = false,
    val shakeSensitivity: Float = 1.0f,
    val volumeLongPressSkip: Boolean = false,
    val smartShuffle: Boolean = true,
    val waveMood: WaveMood = WaveMood.ANY,
    val waveCharacter: WaveCharacter = WaveCharacter.MIX,
    val waveLanguage: WaveLanguage = WaveLanguage.ALL,
    val searchHistory: List<String> = emptyList(),
    val perDeviceEqJson: String = "{}",
    val savedGlobalEqJson: String = "",
    val hideAiTracks: Boolean = false,
    val blockedArtists: Set<String> = emptySet(),
    val navBarStyle: NavBarStyle = NavBarStyle.PILL,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.GLASS,
    val playButtonStyle: PlayButtonStyle = PlayButtonStyle.WHITE_CIRCLE,
    val playerButtonScale: Float = 1.0f,
    val playerSwipeRightNext: Boolean = true,
    val playerDockActions: List<PlayerDockAction> = PlayerDockAction.defaultDock,
    val smartShuffleMode: SmartShuffleMode = SmartShuffleMode.GENRE_FLOW
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("vibemusic_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<UserPreferencesState> = _state.asStateFlow()

    private fun loadState(): UserPreferencesState {
        val bgName = prefs.getString(KEY_BG_PRESET, AppBgPreset.SPOTIFY_DARK.name)
        val bg = runCatching { AppBgPreset.valueOf(bgName ?: "") }.getOrDefault(AppBgPreset.SPOTIFY_DARK)
        val fontName = prefs.getString(KEY_FONT_STYLE, AppFontStyle.SANS.name)
        val font = runCatching { AppFontStyle.valueOf(fontName ?: "") }.getOrDefault(AppFontStyle.SANS)
        val iconName = prefs.getString(KEY_LAUNCHER_ICON, LauncherIconStyle.GREEN.name)
        val icon = runCatching { LauncherIconStyle.valueOf(iconName ?: "") }.getOrDefault(LauncherIconStyle.GREEN)
        val logoShapeName = prefs.getString(KEY_LOGO_SHAPE, LogoShape.CIRCLE.name)
        val logoShape = runCatching { LogoShape.valueOf(logoShapeName ?: "") }.getOrDefault(LogoShape.CIRCLE)
        val layoutName = prefs.getString(KEY_PLAYER_LAYOUT, PlayerLayoutStyle.CLASSIC.name)
        val layout = runCatching { PlayerLayoutStyle.valueOf(layoutName ?: "") }.getOrDefault(PlayerLayoutStyle.CLASSIC)
        val hudLayouts = HudElements.parse(prefs.getString(KEY_HUD_LAYOUTS, null))
        val npModeName = prefs.getString(KEY_NP_VISUAL_MODE, NowPlayingVisualMode.COVER.name)
        val npMode = runCatching { NowPlayingVisualMode.valueOf(npModeName ?: "") }.getOrDefault(NowPlayingVisualMode.COVER)
        val visName = prefs.getString(KEY_VISUALIZER_STYLE, VisualizerStyle.OFF.name)
        val vis = runCatching { VisualizerStyle.valueOf(visName ?: "") }.getOrDefault(VisualizerStyle.OFF)
        val sbName = prefs.getString(KEY_SEEKBAR_STYLE, SeekbarStyle.WAVEFORM.name)
        val sbStyle = runCatching { SeekbarStyle.valueOf(sbName ?: "") }.getOrDefault(SeekbarStyle.WAVEFORM)
        val stylePresetName = prefs.getString(KEY_STYLE_PRESET, AppStylePreset.VIBEMUSIC.name)
        val stylePreset = runCatching { AppStylePreset.valueOf(stylePresetName ?: "") }.getOrDefault(AppStylePreset.VIBEMUSIC)
        val blockedSet = (prefs.getStringSet(KEY_BLOCKED_ARTISTS, emptySet()) ?: emptySet())
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
        val navStyle = runCatching { NavBarStyle.valueOf(prefs.getString(KEY_NAV_BAR_STYLE, "") ?: "") }
            .getOrDefault(NavBarStyle.PILL)
        val miniStyle = runCatching { MiniPlayerStyle.valueOf(prefs.getString(KEY_MINI_PLAYER_STYLE, "") ?: "") }
            .getOrDefault(MiniPlayerStyle.GLASS)
        val playStyle = runCatching { PlayButtonStyle.valueOf(prefs.getString(KEY_PLAY_BTN_STYLE, "") ?: "") }
            .getOrDefault(PlayButtonStyle.WHITE_CIRCLE)
        val dockActions = PlayerDockAction.deserialize(prefs.getString(KEY_PLAYER_DOCK_ACTIONS, null))
        val legacySmart = prefs.getBoolean(KEY_SMART_SHUFFLE, true)
        val shuffleMode = runCatching { SmartShuffleMode.valueOf(prefs.getString(KEY_SMART_SHUFFLE_MODE, "") ?: "") }
            .getOrDefault(if (legacySmart) SmartShuffleMode.GENRE_FLOW else SmartShuffleMode.RANDOM)
        val mood = runCatching { WaveMood.valueOf(prefs.getString(KEY_WAVE_MOOD, "") ?: "") }.getOrDefault(WaveMood.ANY)
        val waveChar = runCatching { WaveCharacter.valueOf(prefs.getString(KEY_WAVE_CHAR, "") ?: "") }.getOrDefault(WaveCharacter.MIX)
        val waveLang = runCatching { WaveLanguage.valueOf(prefs.getString(KEY_WAVE_LANG, "") ?: "") }.getOrDefault(WaveLanguage.ALL)
        val historyRaw = prefs.getString(KEY_SEARCH_HISTORY, "[]") ?: "[]"
        val history = runCatching {
            val arr = JSONArray(historyRaw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())

        return UserPreferencesState(
            wallpaperUri = prefs.getString(KEY_WALLPAPER_URI, null),
            wallpaperAlpha = prefs.getFloat(KEY_WALLPAPER_ALPHA, 0.25f),
            audioFormat = prefs.getString(KEY_AUDIO_FORMAT, "m4a") ?: "m4a",
            accentColorHex = prefs.getLong(KEY_ACCENT_COLOR, 0xFF1ED760),
            bgColorHex = prefs.getLong(KEY_BG_COLOR, bg.bgHex),
            surfaceColorHex = prefs.getLong(KEY_SURFACE_COLOR, bg.surfaceHex),
            cardColorHex = prefs.getLong(KEY_CARD_COLOR, bg.cardHex),
            textColorHex = prefs.getLong(KEY_TEXT_COLOR, 0xFFFFFFFF),
            bgPreset = bg,
            fontStyle = font,
            customFontPath = prefs.getString(KEY_CUSTOM_FONT_PATH, null),
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f),
            cornerRadiusDp = prefs.getInt(KEY_CORNER_RADIUS, 8),
            cardCornerRadiusDp = prefs.getInt(KEY_CARD_CORNER_RADIUS, 12),
            compactMode = prefs.getBoolean(KEY_COMPACT_MODE, false),
            stylePreset = stylePreset,
            launcherIcon = icon,
            customLogoUri = prefs.getString(KEY_CUSTOM_LOGO_URI, null),
            customLogoShape = logoShape,
            customLogoBorderWidthDp = prefs.getInt(KEY_LOGO_BORDER_DP, 2),
            crossfadeSeconds = prefs.getInt(KEY_CROSSFADE_SEC, 0),
            skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false),
            normalizeVolume = prefs.getBoolean(KEY_NORMALIZE_VOL, false),
            autoDeviceEq = prefs.getBoolean(KEY_AUTO_DEVICE_EQ, true),
            playerLayout = layout,
            hudLayouts = hudLayouts,
            nowPlayingVisualMode = npMode,
            visualizerStyle = vis,
            seekbarStyle = sbStyle,
            showPlayerLyricsPill = prefs.getBoolean(KEY_SHOW_PLAYER_LYRICS_PILL, true),
            keepScreenOnLyricsVideo = prefs.getBoolean(KEY_KEEP_SCREEN_ON_LV, true),
            homeShowWave = prefs.getBoolean(KEY_HOME_SHOW_WAVE, true),
            homeShowMixes = prefs.getBoolean(KEY_HOME_SHOW_MIXES, true),
            homeShowRecent = prefs.getBoolean(KEY_HOME_SHOW_RECENT, true),
            homeShowCharts = prefs.getBoolean(KEY_HOME_SHOW_CHARTS, true),
            meshGradientBg = prefs.getBoolean(KEY_MESH_GRADIENT, true),
            materialYouDynamic = prefs.getBoolean(KEY_MATERIAL_YOU, false),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            smartCacheEnabled = prefs.getBoolean(KEY_SMART_CACHE, true),
            smartCacheLimitMb = prefs.getInt(KEY_SMART_CACHE_MB, 2048),
            autoPlayOnBluetooth = prefs.getBoolean(KEY_AUTO_BT_PLAY, false),
            shakeToSkip = prefs.getBoolean(KEY_SHAKE_SKIP, false),
            shakeSensitivity = prefs.getFloat(KEY_SHAKE_SENS, 1.0f),
            volumeLongPressSkip = prefs.getBoolean(KEY_VOL_LONG_SKIP, false),
            smartShuffle = prefs.getBoolean(KEY_SMART_SHUFFLE, true),
            waveMood = mood,
            waveCharacter = waveChar,
            waveLanguage = waveLang,
            searchHistory = history,
            perDeviceEqJson = prefs.getString(KEY_PER_DEVICE_EQ, "{}") ?: "{}",
            savedGlobalEqJson = prefs.getString(KEY_SAVED_GLOBAL_EQ, "") ?: "",
            hideAiTracks = prefs.getBoolean(KEY_HIDE_AI_TRACKS, false),
            blockedArtists = blockedSet,
            navBarStyle = navStyle,
            miniPlayerStyle = miniStyle,
            playButtonStyle = playStyle,
            playerButtonScale = prefs.getFloat(KEY_PLAYER_BTN_SCALE, 1.0f).coerceIn(0.75f, 1.35f),
            playerSwipeRightNext = prefs.getBoolean(KEY_PLAYER_SWIPE_RIGHT_NEXT, true),
            playerDockActions = dockActions,
            smartShuffleMode = shuffleMode
        )
    }

    fun setWallpaperUri(uri: String?) {
        prefs.edit().putString(KEY_WALLPAPER_URI, uri).apply()
        _state.value = _state.value.copy(wallpaperUri = uri)
    }

    fun setWallpaperAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0.05f, 0.75f)
        prefs.edit().putFloat(KEY_WALLPAPER_ALPHA, clamped).apply()
        _state.value = _state.value.copy(wallpaperAlpha = clamped)
    }

    fun setAudioFormat(format: String) {
        prefs.edit().putString(KEY_AUDIO_FORMAT, format).apply()
        _state.value = _state.value.copy(audioFormat = format)
    }

    fun setAccentColor(hex: Long) {
        prefs.edit().putLong(KEY_ACCENT_COLOR, hex).apply()
        _state.value = _state.value.copy(accentColorHex = hex)
    }

    fun setCustomBgColor(hex: Long) {
        prefs.edit().putLong(KEY_BG_COLOR, hex).apply()
        _state.value = _state.value.copy(bgColorHex = hex)
    }

    fun setCustomCardColor(hex: Long) {
        prefs.edit().putLong(KEY_CARD_COLOR, hex).apply()
        _state.value = _state.value.copy(cardColorHex = hex)
    }

    fun setCustomTextColor(hex: Long) {
        prefs.edit().putLong(KEY_TEXT_COLOR, hex).apply()
        _state.value = _state.value.copy(textColorHex = hex)
    }

    fun setBgPreset(preset: AppBgPreset) {
        prefs.edit()
            .putString(KEY_BG_PRESET, preset.name)
            .putLong(KEY_BG_COLOR, preset.bgHex)
            .putLong(KEY_SURFACE_COLOR, preset.surfaceHex)
            .putLong(KEY_CARD_COLOR, preset.cardHex)
            .apply()
        _state.value = _state.value.copy(
            bgPreset = preset,
            bgColorHex = preset.bgHex,
            surfaceColorHex = preset.surfaceHex,
            cardColorHex = preset.cardHex
        )
    }

    fun setFontStyle(style: AppFontStyle) {
        prefs.edit().putString(KEY_FONT_STYLE, style.name).apply()
        _state.value = _state.value.copy(fontStyle = style)
    }

    fun setCustomFontPath(path: String?) {
        prefs.edit()
            .putString(KEY_CUSTOM_FONT_PATH, path)
            .putString(KEY_FONT_STYLE, if (path != null) AppFontStyle.CUSTOM.name else AppFontStyle.SANS.name)
            .apply()
        _state.value = _state.value.copy(
            customFontPath = path,
            fontStyle = if (path != null) AppFontStyle.CUSTOM else AppFontStyle.SANS
        )
    }

    fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.80f, 1.35f)
        prefs.edit().putFloat(KEY_FONT_SCALE, clamped).apply()
        _state.value = _state.value.copy(fontScale = clamped)
    }

    fun setCornerRadiusDp(dp: Int) {
        val clamped = dp.coerceIn(0, 28)
        prefs.edit().putInt(KEY_CORNER_RADIUS, clamped).apply()
        _state.value = _state.value.copy(cornerRadiusDp = clamped)
    }

    fun setCardCornerRadiusDp(dp: Int) {
        val clamped = dp.coerceIn(0, 24)
        prefs.edit().putInt(KEY_CARD_CORNER_RADIUS, clamped).apply()
        _state.value = _state.value.copy(cardCornerRadiusDp = clamped)
    }

    fun setCompactMode(compact: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT_MODE, compact).apply()
        _state.value = _state.value.copy(compactMode = compact)
    }

    fun setLauncherIcon(icon: LauncherIconStyle) {
        prefs.edit().putString(KEY_LAUNCHER_ICON, icon.name).apply()
        _state.value = _state.value.copy(launcherIcon = icon)
    }

    fun setCustomLogoUri(uri: String?) {
        prefs.edit().putString(KEY_CUSTOM_LOGO_URI, uri).apply()
        _state.value = _state.value.copy(customLogoUri = uri)
    }

    fun setCustomLogoShape(shape: LogoShape) {
        prefs.edit().putString(KEY_LOGO_SHAPE, shape.name).apply()
        _state.value = _state.value.copy(customLogoShape = shape)
    }

    fun setCustomLogoBorderWidthDp(dp: Int) {
        val clamped = dp.coerceIn(0, 6)
        prefs.edit().putInt(KEY_LOGO_BORDER_DP, clamped).apply()
        _state.value = _state.value.copy(customLogoBorderWidthDp = clamped)
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        prefs.edit().putInt(KEY_CROSSFADE_SEC, clamped).apply()
        _state.value = _state.value.copy(crossfadeSeconds = clamped)
    }

    fun setSkipSilence(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
        _state.value = _state.value.copy(skipSilence = enabled)
    }

    fun setNormalizeVolume(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NORMALIZE_VOL, enabled).apply()
        _state.value = _state.value.copy(normalizeVolume = enabled)
    }

    fun setAutoDeviceEq(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DEVICE_EQ, enabled).apply()
        _state.value = _state.value.copy(autoDeviceEq = enabled)
    }

    fun setPlayerLayout(layout: PlayerLayoutStyle) {
        prefs.edit().putString(KEY_PLAYER_LAYOUT, layout.name).apply()
        _state.value = _state.value.copy(playerLayout = layout)
    }

    fun setHudLayouts(layouts: Map<String, HudElementLayout>) {
        val normalized = HudElements.normalize(layouts)
        prefs.edit().putString(KEY_HUD_LAYOUTS, HudElements.serialize(normalized)).apply()
        _state.value = _state.value.copy(hudLayouts = normalized)
    }

    fun resetHudLayouts() {
        prefs.edit().remove(KEY_HUD_LAYOUTS).apply()
        _state.value = _state.value.copy(hudLayouts = emptyMap())
    }

    fun applyHudPreset(key: String) {
        val normalized = HudElements.normalize(HudElements.presetLayouts(key))
        prefs.edit()
            .putString(KEY_HUD_LAYOUTS, HudElements.serialize(normalized))
            .putString(KEY_PLAYER_LAYOUT, PlayerLayoutStyle.CUSTOM_HUD.name)
            .apply()
        _state.value = _state.value.copy(
            hudLayouts = normalized,
            playerLayout = PlayerLayoutStyle.CUSTOM_HUD
        )
    }

    fun setNowPlayingVisualMode(mode: NowPlayingVisualMode) {
        prefs.edit().putString(KEY_NP_VISUAL_MODE, mode.name).apply()
        _state.value = _state.value.copy(nowPlayingVisualMode = mode)
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        prefs.edit().putString(KEY_VISUALIZER_STYLE, style.name).apply()
        _state.value = _state.value.copy(visualizerStyle = style)
    }

    fun setSeekbarStyle(style: SeekbarStyle) {
        prefs.edit().putString(KEY_SEEKBAR_STYLE, style.name).apply()
        _state.value = _state.value.copy(seekbarStyle = style)
    }

    fun setShowPlayerLyricsPill(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_PLAYER_LYRICS_PILL, enabled).apply()
        _state.value = _state.value.copy(showPlayerLyricsPill = enabled)
    }

    fun setKeepScreenOnLyricsVideo(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON_LV, enabled).apply()
        _state.value = _state.value.copy(keepScreenOnLyricsVideo = enabled)
    }

    fun setHomeSectionVisible(section: String, visible: Boolean) {
        when (section) {
            "wave" -> {
                prefs.edit().putBoolean(KEY_HOME_SHOW_WAVE, visible).apply()
                _state.value = _state.value.copy(homeShowWave = visible)
            }
            "mixes" -> {
                prefs.edit().putBoolean(KEY_HOME_SHOW_MIXES, visible).apply()
                _state.value = _state.value.copy(homeShowMixes = visible)
            }
            "recent" -> {
                prefs.edit().putBoolean(KEY_HOME_SHOW_RECENT, visible).apply()
                _state.value = _state.value.copy(homeShowRecent = visible)
            }
            "charts" -> {
                prefs.edit().putBoolean(KEY_HOME_SHOW_CHARTS, visible).apply()
                _state.value = _state.value.copy(homeShowCharts = visible)
            }
        }
    }

    fun setSavedGlobalEqJson(json: String) {
        prefs.edit().putString(KEY_SAVED_GLOBAL_EQ, json).apply()
        _state.value = _state.value.copy(savedGlobalEqJson = json)
    }

    fun setMeshGradientBg(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MESH_GRADIENT, enabled).apply()
        _state.value = _state.value.copy(meshGradientBg = enabled)
    }

    fun setMaterialYouDynamic(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MATERIAL_YOU, enabled).apply()
        _state.value = _state.value.copy(materialYouDynamic = enabled)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        _state.value = _state.value.copy(hapticsEnabled = enabled)
    }

    fun setSmartCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_CACHE, enabled).apply()
        _state.value = _state.value.copy(smartCacheEnabled = enabled)
    }

    fun setSmartCacheLimitMb(mb: Int) {
        val clamped = mb.coerceIn(256, 16384)
        prefs.edit().putInt(KEY_SMART_CACHE_MB, clamped).apply()
        _state.value = _state.value.copy(smartCacheLimitMb = clamped)
    }

    fun setAutoPlayOnBluetooth(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BT_PLAY, enabled).apply()
        _state.value = _state.value.copy(autoPlayOnBluetooth = enabled)
    }

    fun setShakeToSkip(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHAKE_SKIP, enabled).apply()
        _state.value = _state.value.copy(shakeToSkip = enabled)
    }

    fun setShakeSensitivity(sens: Float) {
        val clamped = sens.coerceIn(0.6f, 2.0f)
        prefs.edit().putFloat(KEY_SHAKE_SENS, clamped).apply()
        _state.value = _state.value.copy(shakeSensitivity = clamped)
    }

    fun setVolumeLongPressSkip(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOL_LONG_SKIP, enabled).apply()
        _state.value = _state.value.copy(volumeLongPressSkip = enabled)
    }

    fun setSmartShuffle(enabled: Boolean) {
        val nextMode = if (enabled) SmartShuffleMode.GENRE_FLOW else SmartShuffleMode.RANDOM
        setSmartShuffleMode(nextMode)
    }

    fun setSmartShuffleMode(mode: SmartShuffleMode) {
        prefs.edit()
            .putBoolean(KEY_SMART_SHUFFLE, mode != SmartShuffleMode.RANDOM)
            .putString(KEY_SMART_SHUFFLE_MODE, mode.name)
            .apply()
        _state.value = _state.value.copy(
            smartShuffle = mode != SmartShuffleMode.RANDOM,
            smartShuffleMode = mode
        )
    }

    fun setNavBarStyle(style: NavBarStyle) {
        prefs.edit().putString(KEY_NAV_BAR_STYLE, style.name).apply()
        _state.value = _state.value.copy(navBarStyle = style)
    }

    fun setMiniPlayerStyle(style: MiniPlayerStyle) {
        prefs.edit().putString(KEY_MINI_PLAYER_STYLE, style.name).apply()
        _state.value = _state.value.copy(miniPlayerStyle = style)
    }

    fun setPlayButtonStyle(style: PlayButtonStyle) {
        prefs.edit().putString(KEY_PLAY_BTN_STYLE, style.name).apply()
        _state.value = _state.value.copy(playButtonStyle = style)
    }

    fun setPlayerButtonScale(scale: Float) {
        val clamped = scale.coerceIn(0.75f, 1.35f)
        prefs.edit().putFloat(KEY_PLAYER_BTN_SCALE, clamped).apply()
        _state.value = _state.value.copy(playerButtonScale = clamped)
    }

    fun setPlayerSwipeRightNext(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_SWIPE_RIGHT_NEXT, enabled).apply()
        _state.value = _state.value.copy(playerSwipeRightNext = enabled)
    }

    fun setPlayerDockActions(actions: List<PlayerDockAction>) {
        val normalized = actions.distinct().ifEmpty { PlayerDockAction.defaultDock }
        prefs.edit().putString(KEY_PLAYER_DOCK_ACTIONS, PlayerDockAction.serialize(normalized)).apply()
        _state.value = _state.value.copy(playerDockActions = normalized)
    }

    fun setWaveFilters(mood: WaveMood, character: WaveCharacter, language: WaveLanguage) {
        prefs.edit()
            .putString(KEY_WAVE_MOOD, mood.name)
            .putString(KEY_WAVE_CHAR, character.name)
            .putString(KEY_WAVE_LANG, language.name)
            .apply()
        _state.value = _state.value.copy(waveMood = mood, waveCharacter = character, waveLanguage = language)
    }

    fun addSearchHistory(query: String) {
        val q = query.trim().replace(Regex("\\s+"), " ")
        if (q.length < 2) return
        val low = q.lowercase()
        // Drop exact duplicates AND earlier partial prefixes of this committed query (e.g., "лаб", "лабир" before "лабиринт")
        val cleaned = _state.value.searchHistory.filterNot { existing ->
            val exLow = existing.trim().lowercase()
            exLow == low || (low.startsWith(exLow) && exLow.length < low.length)
        }
        val updated = (listOf(q) + cleaned).take(15)
        val arr = JSONArray(updated)
        prefs.edit().putString(KEY_SEARCH_HISTORY, arr.toString()).apply()
        _state.value = _state.value.copy(searchHistory = updated)
    }

    fun clearSearchHistory() {
        prefs.edit().putString(KEY_SEARCH_HISTORY, "[]").apply()
        _state.value = _state.value.copy(searchHistory = emptyList())
    }

    fun setPerDeviceEqJson(json: String) {
        prefs.edit().putString(KEY_PER_DEVICE_EQ, json).apply()
        _state.value = _state.value.copy(perDeviceEqJson = json)
    }

    fun applyStylePreset(preset: AppStylePreset) {
        prefs.edit()
            .putString(KEY_STYLE_PRESET, preset.name)
            .putLong(KEY_ACCENT_COLOR, preset.accentHex)
            .putLong(KEY_BG_COLOR, preset.bgHex)
            .putLong(KEY_SURFACE_COLOR, preset.surfaceHex)
            .putLong(KEY_CARD_COLOR, preset.cardHex)
            .putLong(KEY_TEXT_COLOR, preset.textHex)
            .putString(KEY_BG_PRESET, preset.bgPreset.name)
            .putString(KEY_FONT_STYLE, preset.fontStyle.name)
            .putString(KEY_PLAYER_LAYOUT, preset.playerLayout.name)
            .putString(KEY_VISUALIZER_STYLE, preset.visualizerStyle.name)
            .putString(KEY_SEEKBAR_STYLE, preset.seekbarStyle.name)
            .putString(KEY_NAV_BAR_STYLE, preset.navBarStyle.name)
            .putString(KEY_MINI_PLAYER_STYLE, preset.miniPlayerStyle.name)
            .putString(KEY_PLAY_BTN_STYLE, preset.playButtonStyle.name)
            .putInt(KEY_CORNER_RADIUS, preset.cornerRadiusDp)
            .putInt(KEY_CARD_CORNER_RADIUS, preset.cardCornerRadiusDp)
            .putBoolean(KEY_MESH_GRADIENT, preset.meshGradient)
            .putBoolean(KEY_COMPACT_MODE, preset.compact)
            .apply()
        _state.value = loadState()
    }

    private fun savedUserThemePresetStore(): SavedUserThemePresetStore =
        SavedUserThemePresetStore(prefs.getString(KEY_SAVED_USER_THEME_PRESETS, "[]") ?: "[]")

    private fun persistSavedUserThemePresetStore(store: SavedUserThemePresetStore) {
        prefs.edit().putString(KEY_SAVED_USER_THEME_PRESETS, store.toJson()).apply()
    }

    fun getSavedUserThemePresets(): List<SavedUserThemePreset> =
        savedUserThemePresetStore().all()

    fun saveUserThemePreset(name: String): SavedUserThemePreset {
        val store = savedUserThemePresetStore()
        val saved = store.save(name, SavedUserThemeSnapshot.from(_state.value))
        persistSavedUserThemePresetStore(store)
        return saved
    }

    fun renameUserThemePreset(id: String, name: String): SavedUserThemePreset? {
        val store = savedUserThemePresetStore()
        val renamed = store.rename(id, name) ?: return null
        persistSavedUserThemePresetStore(store)
        return renamed
    }

    fun duplicateUserThemePreset(id: String, name: String? = null): SavedUserThemePreset? {
        val store = savedUserThemePresetStore()
        val duplicate = store.duplicate(id, name) ?: return null
        persistSavedUserThemePresetStore(store)
        return duplicate
    }

    fun deleteUserThemePreset(id: String): Boolean {
        val store = savedUserThemePresetStore()
        if (!store.delete(id)) return false
        persistSavedUserThemePresetStore(store)
        return true
    }

    fun exportUserThemePresetCode(id: String): String? =
        savedUserThemePresetStore().exportVm2Code(id)

    fun importUserThemePresetCode(code: String, name: String? = null): Result<SavedUserThemePreset> =
        runCatching {
            val store = savedUserThemePresetStore()
            val imported = store.importVm2Code(code, name)
            persistSavedUserThemePresetStore(store)
            imported
        }

    fun applySavedUserThemeSnapshot(snapshot: SavedUserThemeSnapshot) {
        prefs.edit()
            .putString(KEY_STYLE_PRESET, snapshot.stylePreset.name)
            .putLong(KEY_ACCENT_COLOR, snapshot.accentColorHex)
            .putLong(KEY_BG_COLOR, snapshot.bgColorHex)
            .putLong(KEY_SURFACE_COLOR, snapshot.surfaceColorHex)
            .putLong(KEY_CARD_COLOR, snapshot.cardColorHex)
            .putLong(KEY_TEXT_COLOR, snapshot.textColorHex)
            .putString(KEY_BG_PRESET, snapshot.bgPreset.name)
            .putString(KEY_FONT_STYLE, snapshot.fontStyle.name)
            .putFloat(KEY_FONT_SCALE, snapshot.fontScale)
            .putInt(KEY_CORNER_RADIUS, snapshot.cornerRadiusDp)
            .putInt(KEY_CARD_CORNER_RADIUS, snapshot.cardCornerRadiusDp)
            .putBoolean(KEY_COMPACT_MODE, snapshot.compactMode)
            .putString(KEY_PLAYER_LAYOUT, snapshot.playerLayout.name)
            .putString(KEY_NP_VISUAL_MODE, snapshot.nowPlayingVisualMode.name)
            .putString(KEY_VISUALIZER_STYLE, snapshot.visualizerStyle.name)
            .putString(KEY_SEEKBAR_STYLE, snapshot.seekbarStyle.name)
            .putBoolean(KEY_SHOW_PLAYER_LYRICS_PILL, snapshot.showPlayerLyricsPill)
            .putBoolean(KEY_KEEP_SCREEN_ON_LV, snapshot.keepScreenOnLyricsVideo)
            .putBoolean(KEY_HOME_SHOW_WAVE, snapshot.homeShowWave)
            .putBoolean(KEY_HOME_SHOW_MIXES, snapshot.homeShowMixes)
            .putBoolean(KEY_HOME_SHOW_RECENT, snapshot.homeShowRecent)
            .putBoolean(KEY_HOME_SHOW_CHARTS, snapshot.homeShowCharts)
            .putBoolean(KEY_MESH_GRADIENT, snapshot.meshGradientBg)
            .putBoolean(KEY_MATERIAL_YOU, snapshot.materialYouDynamic)
            .putBoolean(KEY_HAPTICS, snapshot.hapticsEnabled)
            .putString(KEY_LOGO_SHAPE, snapshot.customLogoShape.name)
            .putInt(KEY_LOGO_BORDER_DP, snapshot.customLogoBorderWidthDp)
            .putBoolean(KEY_HIDE_AI_TRACKS, snapshot.hideAiTracks)
            .putString(KEY_NAV_BAR_STYLE, snapshot.navBarStyle.name)
            .putString(KEY_MINI_PLAYER_STYLE, snapshot.miniPlayerStyle.name)
            .putString(KEY_PLAY_BTN_STYLE, snapshot.playButtonStyle.name)
            .putFloat(KEY_PLAYER_BTN_SCALE, snapshot.playerButtonScale)
            .putBoolean(KEY_PLAYER_SWIPE_RIGHT_NEXT, snapshot.playerSwipeRightNext)
            .putString(KEY_PLAYER_DOCK_ACTIONS, PlayerDockAction.serialize(snapshot.playerDockActions))
            .putString(KEY_HUD_LAYOUTS, HudElements.serialize(snapshot.hudLayouts))
            .apply()
        _state.value = loadState()
    }

    fun setHideAiTracks(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_AI_TRACKS, enabled).apply()
        _state.value = _state.value.copy(hideAiTracks = enabled)
    }

    fun blockArtist(artist: String) {
        val parts = TrackMetadataCleaner.splitArtists(artist)
            .ifEmpty { listOf(artist) }
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return
        val updated = (_state.value.blockedArtists + parts).toSet()
        prefs.edit().putStringSet(KEY_BLOCKED_ARTISTS, updated).apply()
        _state.value = _state.value.copy(blockedArtists = updated)
    }

    fun unblockArtist(artist: String) {
        val key = artist.trim().lowercase()
        val updated = (_state.value.blockedArtists - key).toSet()
        prefs.edit().putStringSet(KEY_BLOCKED_ARTISTS, updated).apply()
        _state.value = _state.value.copy(blockedArtists = updated)
    }

    fun clearBlockedArtists() {
        prefs.edit().remove(KEY_BLOCKED_ARTISTS).apply()
        _state.value = _state.value.copy(blockedArtists = emptySet())
    }

    private fun buildThemeJsonObject(profileName: String = "", author: String = ""): JSONObject {
        val s = _state.value
        return JSONObject().apply {
            put("version", 2)
            if (profileName.isNotBlank()) put("name", profileName.trim())
            if (author.isNotBlank()) put("author", author.trim())
            put("stylePreset", s.stylePreset.name)
            put("accent", s.accentColorHex)
            put("bg", s.bgColorHex)
            put("surface", s.surfaceColorHex)
            put("card", s.cardColorHex)
            put("text", s.textColorHex)
            put("preset", s.bgPreset.name)
            put("font", s.fontStyle.name)
            put("fontScale", s.fontScale.toDouble())
            put("radius", s.cornerRadiusDp)
            put("cardRadius", s.cardCornerRadiusDp)
            put("compact", s.compactMode)
            put("layout", s.playerLayout.name)
            put("nowPlayingMode", s.nowPlayingVisualMode.name)
            put("vis", s.visualizerStyle.name)
            put("seekbar", s.seekbarStyle.name)
            put("lyricsPill", s.showPlayerLyricsPill)
            put("keepScreenOn", s.keepScreenOnLyricsVideo)
            put("mesh", s.meshGradientBg)
            put("materialYou", s.materialYouDynamic)
            put("haptics", s.hapticsEnabled)
            put("homeWave", s.homeShowWave)
            put("homeMixes", s.homeShowMixes)
            put("homeRecent", s.homeShowRecent)
            put("homeCharts", s.homeShowCharts)
            put("logoShape", s.customLogoShape.name)
            put("logoBorder", s.customLogoBorderWidthDp)
            put("hideAi", s.hideAiTracks)
            put("navStyle", s.navBarStyle.name)
            put("miniStyle", s.miniPlayerStyle.name)
            put("playStyle", s.playButtonStyle.name)
            put("btnScale", s.playerButtonScale.toDouble())
            put("swipeRightNext", s.playerSwipeRightNext)
            put("dockActions", PlayerDockAction.serialize(s.playerDockActions))
            if (s.hudLayouts.isNotEmpty()) {
                fun clean(v: Float): Double = ((v.coerceIn(-10f, 10f) * 10000f).roundToInt() / 10000f).toDouble()
                val layoutsObj = JSONObject()
                s.hudLayouts.forEach { (id, layout) ->
                    if (id in HudElements.allIds) {
                        layoutsObj.put(id, JSONObject().apply {
                            put("x", clean(layout.xFraction))
                            put("y", clean(layout.yFraction))
                            put("scale", clean(layout.scale))
                            put("alpha", clean(layout.alpha))
                            put("visible", layout.visible)
                        })
                    }
                }
                put("hudLayouts", layoutsObj)
            }
        }
    }

    fun exportThemeJson(profileName: String = "", author: String = ""): String =
        buildThemeJsonObject(profileName, author).toString(2)

    fun exportThemeCode(profileName: String = "", author: String = ""): String {
        val obj = buildThemeJsonObject(profileName, author)
        return "VM2:" + Base64.encodeToString(obj.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun importThemeConfig(rawInput: String): Result<String> {
        return runCatching {
            val trimmed = rawInput.trim()
            val codeMatch = Regex("""(VM[12]:[A-Za-z0-9+/=_-]+)""").find(trimmed)?.groupValues?.getOrNull(1)
            val jsonStr = when {
                codeMatch != null -> {
                    val payload = codeMatch.substringAfter(":")
                    String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
                }
                trimmed.startsWith("{") -> trimmed
                else -> {
                    val jsonMatch = Regex("""\{[\s\S]*}""").find(trimmed)?.value
                        ?: error("Формат темы не распознан (нужен код VM2:/VM1: или JSON)")
                    jsonMatch
                }
            }
            val obj = JSONObject(jsonStr)
            val cur = _state.value
            val stylePreset = runCatching { AppStylePreset.valueOf(obj.optString("stylePreset")) }
                .getOrDefault(AppStylePreset.VIBEMUSIC)
            val bgPreset = runCatching { AppBgPreset.valueOf(obj.optString("preset")) }
                .getOrDefault(cur.bgPreset)
            val font = runCatching { AppFontStyle.valueOf(obj.optString("font")) }
                .getOrDefault(AppFontStyle.SANS)
            val layout = runCatching { PlayerLayoutStyle.valueOf(obj.optString("layout")) }
                .getOrDefault(PlayerLayoutStyle.CLASSIC)
            val vis = runCatching { VisualizerStyle.valueOf(obj.optString("vis")) }
                .getOrDefault(VisualizerStyle.OFF)
            val seekbar = runCatching { SeekbarStyle.valueOf(obj.optString("seekbar")) }
                .getOrDefault(SeekbarStyle.WAVEFORM)
            val logoShape = runCatching { LogoShape.valueOf(obj.optString("logoShape")) }
                .getOrDefault(cur.customLogoShape)

            val accent = obj.optLong("accent", cur.accentColorHex)
            val bg = obj.optLong("bg", bgPreset.bgHex)
            val surface = obj.optLong("surface", bgPreset.surfaceHex)
            val card = obj.optLong("card", bgPreset.cardHex)
            val text = obj.optLong("text", 0xFFFFFFFF)
            val fontScale = obj.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.35f)
            val radius = obj.optInt("radius", 8).coerceIn(0, 28)
            val cardRadius = obj.optInt("cardRadius", 12).coerceIn(0, 24)
            val compact = obj.optBoolean("compact", false)
            val lyricsPill = obj.optBoolean("lyricsPill", true)
            val keepScreenOn = obj.optBoolean("keepScreenOn", true)
            val mesh = obj.optBoolean("mesh", true)
            val materialYou = obj.optBoolean("materialYou", false)
            val haptics = obj.optBoolean("haptics", true)
            val homeWave = obj.optBoolean("homeWave", true)
            val homeMixes = obj.optBoolean("homeMixes", true)
            val homeRecent = obj.optBoolean("homeRecent", true)
            val homeCharts = obj.optBoolean("homeCharts", true)
            val logoBorder = obj.optInt("logoBorder", cur.customLogoBorderWidthDp).coerceIn(0, 6)
            val hideAi = obj.optBoolean("hideAi", cur.hideAiTracks)
            val navStyle = runCatching { NavBarStyle.valueOf(obj.optString("navStyle")) }.getOrDefault(stylePreset.navBarStyle)
            val miniStyle = runCatching { MiniPlayerStyle.valueOf(obj.optString("miniStyle")) }.getOrDefault(stylePreset.miniPlayerStyle)
            val playStyle = runCatching { PlayButtonStyle.valueOf(obj.optString("playStyle")) }.getOrDefault(stylePreset.playButtonStyle)
            val btnScale = obj.optDouble("btnScale", 1.0).toFloat().coerceIn(0.75f, 1.35f)
            val swipeRightNext = obj.optBoolean("swipeRightNext", true)
            val dockRaw = obj.optString("dockActions", "")
            val dockActions = if (dockRaw.isNotBlank()) PlayerDockAction.deserialize(dockRaw) else cur.playerDockActions
            val importedHud = if (obj.has("hudLayouts")) {
                obj.optJSONObject("hudLayouts")?.let { HudElements.parseJson(it) } ?: emptyMap()
            } else {
                cur.hudLayouts
            }

            val editor = prefs.edit()
                .putString(KEY_STYLE_PRESET, stylePreset.name)
                .putString(KEY_BG_PRESET, bgPreset.name)
                .putLong(KEY_ACCENT_COLOR, accent)
                .putLong(KEY_BG_COLOR, bg)
                .putLong(KEY_SURFACE_COLOR, surface)
                .putLong(KEY_CARD_COLOR, card)
                .putLong(KEY_TEXT_COLOR, text)
                .putString(KEY_FONT_STYLE, font.name)
                .putFloat(KEY_FONT_SCALE, fontScale)
                .putInt(KEY_CORNER_RADIUS, radius)
                .putInt(KEY_CARD_CORNER_RADIUS, cardRadius)
                .putBoolean(KEY_COMPACT_MODE, compact)
                .putString(KEY_PLAYER_LAYOUT, layout.name)
                .putString(KEY_VISUALIZER_STYLE, vis.name)
                .putString(KEY_SEEKBAR_STYLE, seekbar.name)
                .putBoolean(KEY_SHOW_PLAYER_LYRICS_PILL, lyricsPill)
                .putBoolean(KEY_KEEP_SCREEN_ON_LV, keepScreenOn)
                .putBoolean(KEY_MESH_GRADIENT, mesh)
                .putBoolean(KEY_MATERIAL_YOU, materialYou)
                .putBoolean(KEY_HAPTICS, haptics)
                .putBoolean(KEY_HOME_SHOW_WAVE, homeWave)
                .putBoolean(KEY_HOME_SHOW_MIXES, homeMixes)
                .putBoolean(KEY_HOME_SHOW_RECENT, homeRecent)
                .putBoolean(KEY_HOME_SHOW_CHARTS, homeCharts)
                .putString(KEY_LOGO_SHAPE, logoShape.name)
                .putInt(KEY_LOGO_BORDER_DP, logoBorder)
                .putBoolean(KEY_HIDE_AI_TRACKS, hideAi)
                .putString(KEY_NAV_BAR_STYLE, navStyle.name)
                .putString(KEY_MINI_PLAYER_STYLE, miniStyle.name)
                .putString(KEY_PLAY_BTN_STYLE, playStyle.name)
                .putFloat(KEY_PLAYER_BTN_SCALE, btnScale)
                .putBoolean(KEY_PLAYER_SWIPE_RIGHT_NEXT, swipeRightNext)
                .putString(KEY_PLAYER_DOCK_ACTIONS, PlayerDockAction.serialize(dockActions))
            if (importedHud.isEmpty()) {
                editor.remove(KEY_HUD_LAYOUTS)
            } else {
                editor.putString(KEY_HUD_LAYOUTS, HudElements.serialize(importedHud))
            }
            editor.apply()
            _state.value = loadState()
            obj.optString("name", "").trim().ifBlank { "Пользовательский стиль" }
        }
    }

    fun importThemeCode(rawCode: String): Boolean =
        importThemeConfig(rawCode).isSuccess

    fun resetTheme() {
        prefs.edit()
            .remove(KEY_STYLE_PRESET)
            .remove(KEY_ACCENT_COLOR)
            .remove(KEY_BG_PRESET)
            .remove(KEY_BG_COLOR)
            .remove(KEY_SURFACE_COLOR)
            .remove(KEY_CARD_COLOR)
            .remove(KEY_TEXT_COLOR)
            .remove(KEY_FONT_STYLE)
            .remove(KEY_CUSTOM_FONT_PATH)
            .remove(KEY_FONT_SCALE)
            .remove(KEY_CORNER_RADIUS)
            .remove(KEY_CARD_CORNER_RADIUS)
            .remove(KEY_COMPACT_MODE)
            .remove(KEY_WALLPAPER_URI)
            .remove(KEY_CUSTOM_LOGO_URI)
            .remove(KEY_LOGO_SHAPE)
            .remove(KEY_LOGO_BORDER_DP)
            .remove(KEY_PLAYER_LAYOUT)
            .remove(KEY_HUD_LAYOUTS)
            .remove(KEY_VISUALIZER_STYLE)
            .remove(KEY_SEEKBAR_STYLE)
            .remove(KEY_SHOW_PLAYER_LYRICS_PILL)
            .remove(KEY_KEEP_SCREEN_ON_LV)
            .remove(KEY_MESH_GRADIENT)
            .remove(KEY_MATERIAL_YOU)
            .remove(KEY_HOME_SHOW_WAVE)
            .remove(KEY_HOME_SHOW_MIXES)
            .remove(KEY_HOME_SHOW_RECENT)
            .remove(KEY_HOME_SHOW_CHARTS)
            .remove(KEY_NAV_BAR_STYLE)
            .remove(KEY_MINI_PLAYER_STYLE)
            .remove(KEY_PLAY_BTN_STYLE)
            .remove(KEY_PLAYER_BTN_SCALE)
            .remove(KEY_PLAYER_SWIPE_RIGHT_NEXT)
            .remove(KEY_PLAYER_DOCK_ACTIONS)
            .apply()
        _state.value = loadState()
    }

    fun hideUri(uri: String) {
        val updated = getHiddenUris() + uri
        prefs.edit().putStringSet(KEY_HIDDEN_URIS, updated).apply()
    }

    fun getHiddenUris(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_URIS, emptySet()) ?: emptySet()

    companion object {
        private const val KEY_WALLPAPER_URI = "wallpaper_uri"
        private const val KEY_WALLPAPER_ALPHA = "wallpaper_alpha"
        private const val KEY_AUDIO_FORMAT = "audio_format"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_BG_COLOR = "bg_color"
        private const val KEY_SURFACE_COLOR = "surface_color"
        private const val KEY_CARD_COLOR = "card_color"
        private const val KEY_TEXT_COLOR = "text_color"
        private const val KEY_BG_PRESET = "bg_preset"
        private const val KEY_FONT_STYLE = "font_style"
        private const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_CARD_CORNER_RADIUS = "card_corner_radius"
        private const val KEY_COMPACT_MODE = "compact_mode"
        private const val KEY_LAUNCHER_ICON = "launcher_icon"
        private const val KEY_CUSTOM_LOGO_URI = "custom_logo_uri"
        private const val KEY_LOGO_SHAPE = "logo_shape"
        private const val KEY_LOGO_BORDER_DP = "logo_border_dp"
        private const val KEY_HIDDEN_URIS = "hidden_uris"
        private const val KEY_CROSSFADE_SEC = "crossfade_sec"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_NORMALIZE_VOL = "normalize_vol"
        private const val KEY_AUTO_DEVICE_EQ = "auto_device_eq"
        private const val KEY_PLAYER_LAYOUT = "player_layout"
        private const val KEY_HUD_LAYOUTS = "hud_layouts"
        private const val KEY_NP_VISUAL_MODE = "now_playing_visual_mode"
        private const val KEY_VISUALIZER_STYLE = "visualizer_style"
        private const val KEY_MESH_GRADIENT = "mesh_gradient"
        private const val KEY_MATERIAL_YOU = "material_you"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_SMART_CACHE = "smart_cache"
        private const val KEY_SMART_CACHE_MB = "smart_cache_mb"
        private const val KEY_AUTO_BT_PLAY = "auto_bt_play"
        private const val KEY_SHAKE_SKIP = "shake_skip"
        private const val KEY_SHAKE_SENS = "shake_sens"
        private const val KEY_VOL_LONG_SKIP = "vol_long_skip"
        private const val KEY_SMART_SHUFFLE = "smart_shuffle"
        private const val KEY_WAVE_MOOD = "wave_mood"
        private const val KEY_WAVE_CHAR = "wave_char"
        private const val KEY_WAVE_LANG = "wave_lang"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_PER_DEVICE_EQ = "per_device_eq"
        private const val KEY_SAVED_GLOBAL_EQ = "saved_global_eq"
        private const val KEY_SAVED_USER_THEME_PRESETS = "saved_user_theme_presets"
        private const val KEY_SEEKBAR_STYLE = "seekbar_style"
        private const val KEY_SHOW_PLAYER_LYRICS_PILL = "show_player_lyrics_pill"
        private const val KEY_KEEP_SCREEN_ON_LV = "keep_screen_on_lv"
        private const val KEY_HOME_SHOW_WAVE = "home_show_wave"
        private const val KEY_HOME_SHOW_MIXES = "home_show_mixes"
        private const val KEY_HOME_SHOW_RECENT = "home_show_recent"
        private const val KEY_HOME_SHOW_CHARTS = "home_show_charts"
        private const val KEY_STYLE_PRESET = "style_preset"
        private const val KEY_HIDE_AI_TRACKS = "hide_ai_tracks"
        private const val KEY_BLOCKED_ARTISTS = "blocked_artists"
        private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
        private const val KEY_MINI_PLAYER_STYLE = "mini_player_style"
        private const val KEY_PLAY_BTN_STYLE = "play_btn_style"
        private const val KEY_PLAYER_BTN_SCALE = "player_btn_scale"
        private const val KEY_PLAYER_SWIPE_RIGHT_NEXT = "player_swipe_right_next"
        private const val KEY_PLAYER_DOCK_ACTIONS = "player_dock_actions"
        private const val KEY_SMART_SHUFFLE_MODE = "smart_shuffle_mode"

        fun isArtistBlocked(artist: String, blockedArtists: Set<String>): Boolean {
            if (blockedArtists.isEmpty() || artist.isBlank()) return false
            val lowFull = artist.trim().lowercase()
            if (blockedArtists.contains(lowFull)) return true
            val parts = TrackMetadataCleaner.splitArtists(artist)
            return parts.any { part ->
                val pLow = part.trim().lowercase()
                blockedArtists.contains(pLow) || blockedArtists.any { b -> TrackMetadataCleaner.artistsMatch(pLow, b) }
            }
        }
    }
}
