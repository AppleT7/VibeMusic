package com.vibemusic.desktop.core

val DESKTOP_HUD_ELEMENT_IDS: List<String> = listOf(
    "VISUALIZER_RING",
    "ARTWORK",
    "TITLE_ARTIST",
    "FAVORITE_BTN",
    "SEEKBAR",
    "SHUFFLE_BTN",
    "PREV_BTN",
    "PLAY_PAUSE",
    "NEXT_BTN",
    "REPEAT_BTN",
    "LYRICS_PILL",
    "SPEED_BTN",
    "EQ_BTN",
    "TIMER_BTN",
    "DOWNLOAD_BTN",
    "AMBIENT_BTN"
)

object DesktopHudConfig {

    val elementLabels: Map<String, String> = mapOf(
        "VISUALIZER_RING" to "Визуализатор",
        "ARTWORK" to "Обложка",
        "TITLE_ARTIST" to "Название и артист",
        "FAVORITE_BTN" to "Избранное",
        "SEEKBAR" to "Перемотка",
        "SHUFFLE_BTN" to "Перемешать",
        "PREV_BTN" to "Предыдущий",
        "PLAY_PAUSE" to "Играть / пауза",
        "NEXT_BTN" to "Следующий",
        "REPEAT_BTN" to "Повтор",
        "LYRICS_PILL" to "Текст песни",
        "SPEED_BTN" to "Скорость",
        "EQ_BTN" to "Эквалайзер",
        "TIMER_BTN" to "Таймер сна",
        "DOWNLOAD_BTN" to "Скачать",
        "AMBIENT_BTN" to "Фоновые звуки"
    )

    fun defaultLayouts(): Map<String, HudLayoutPayload> = mapOf(
        "VISUALIZER_RING" to HudLayoutPayload(0.50f, 0.32f, 1.00f, 0.90f, true),
        "ARTWORK" to HudLayoutPayload(0.50f, 0.32f, 1.00f, 1.00f, true),
        "TITLE_ARTIST" to HudLayoutPayload(0.46f, 0.56f, 1.00f, 1.00f, true),
        "FAVORITE_BTN" to HudLayoutPayload(0.82f, 0.56f, 1.00f, 1.00f, true),
        "SEEKBAR" to HudLayoutPayload(0.50f, 0.67f, 1.00f, 1.00f, true),
        "SHUFFLE_BTN" to HudLayoutPayload(0.24f, 0.79f, 0.95f, 0.90f, true),
        "PREV_BTN" to HudLayoutPayload(0.37f, 0.79f, 1.00f, 1.00f, true),
        "PLAY_PAUSE" to HudLayoutPayload(0.50f, 0.79f, 1.10f, 1.00f, true),
        "NEXT_BTN" to HudLayoutPayload(0.63f, 0.79f, 1.00f, 1.00f, true),
        "REPEAT_BTN" to HudLayoutPayload(0.76f, 0.79f, 0.95f, 0.90f, true),
        "LYRICS_PILL" to HudLayoutPayload(0.20f, 0.91f, 0.95f, 1.00f, true),
        "SPEED_BTN" to HudLayoutPayload(0.33f, 0.91f, 0.95f, 1.00f, true),
        "EQ_BTN" to HudLayoutPayload(0.45f, 0.91f, 0.95f, 1.00f, true),
        "TIMER_BTN" to HudLayoutPayload(0.57f, 0.91f, 0.95f, 1.00f, true),
        "DOWNLOAD_BTN" to HudLayoutPayload(0.69f, 0.91f, 0.95f, 1.00f, true),
        "AMBIENT_BTN" to HudLayoutPayload(0.81f, 0.91f, 0.95f, 1.00f, true)
    )

    val presets: Map<String, Map<String, HudLayoutPayload>> = linkedMapOf(
        "Классика" to defaultLayouts(),
        "SoundCloud" to defaultLayouts() + mapOf(
            "ARTWORK" to HudLayoutPayload(0.50f, 0.28f, 1.10f, 1.00f, true),
            "TITLE_ARTIST" to HudLayoutPayload(0.28f, 0.14f, 0.95f, 1.00f, true),
            "VISUALIZER_RING" to HudLayoutPayload(0.50f, 0.56f, 1.15f, 0.95f, true),
            "SEEKBAR" to HudLayoutPayload(0.50f, 0.68f, 1.05f, 1.00f, true),
            "PLAY_PAUSE" to HudLayoutPayload(0.50f, 0.80f, 1.20f, 1.00f, true)
        ),
        "Винил" to defaultLayouts() + mapOf(
            "ARTWORK" to HudLayoutPayload(0.50f, 0.36f, 1.15f, 1.00f, true),
            "VISUALIZER_RING" to HudLayoutPayload(0.50f, 0.36f, 1.25f, 0.85f, true),
            "TITLE_ARTIST" to HudLayoutPayload(0.50f, 0.60f, 1.05f, 1.00f, true),
            "SEEKBAR" to HudLayoutPayload(0.50f, 0.71f, 0.95f, 0.95f, true),
            "SPEED_BTN" to HudLayoutPayload(0.33f, 0.91f, 0.95f, 1.00f, false),
            "AMBIENT_BTN" to HudLayoutPayload(0.81f, 0.91f, 0.95f, 1.00f, false)
        ),
        "Минимал" to defaultLayouts() + mapOf(
            "VISUALIZER_RING" to HudLayoutPayload(0.50f, 0.32f, 1.00f, 0.90f, false),
            "ARTWORK" to HudLayoutPayload(0.50f, 0.35f, 1.08f, 1.00f, true),
            "TITLE_ARTIST" to HudLayoutPayload(0.50f, 0.59f, 1.00f, 1.00f, true),
            "SHUFFLE_BTN" to HudLayoutPayload(0.24f, 0.79f, 0.95f, 0.90f, false),
            "REPEAT_BTN" to HudLayoutPayload(0.76f, 0.79f, 0.95f, 0.90f, false),
            "SPEED_BTN" to HudLayoutPayload(0.33f, 0.91f, 0.95f, 1.00f, false),
            "EQ_BTN" to HudLayoutPayload(0.45f, 0.91f, 0.95f, 1.00f, false),
            "TIMER_BTN" to HudLayoutPayload(0.57f, 0.91f, 0.95f, 1.00f, false),
            "AMBIENT_BTN" to HudLayoutPayload(0.81f, 0.91f, 0.95f, 1.00f, false)
        )
    )

    fun normalize(raw: Map<String, HudLayoutPayload>): Map<String, HudLayoutPayload> {
        val base = defaultLayouts()
        val out = LinkedHashMap<String, HudLayoutPayload>()
        for (id in DESKTOP_HUD_ELEMENT_IDS) {
            val src = raw[id] ?: base[id] ?: HudLayoutPayload()
            out[id] = HudLayoutPayload(
                x = src.x.coerceIn(0.06f, 0.94f),
                y = src.y.coerceIn(0.06f, 0.94f),
                scale = src.scale.coerceIn(0.50f, 2.00f),
                alpha = src.alpha.coerceIn(0.20f, 1.00f),
                visible = src.visible
            )
        }
        return out
    }
}
