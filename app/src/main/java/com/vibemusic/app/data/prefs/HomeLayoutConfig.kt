package com.vibemusic.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class HomeHeaderStyle(val label: String) {
    GREETING("Приветствие"),
    SPOTIFY_PILLS("Spotify"),
    APPLE_EDITORIAL("Apple Music"),
    SOUNDCLOUD_TABS("SoundCloud"),
    YANDEX_MINIMAL("Яндекс"),
    MINIMAL("Компактная")
}

enum class HomeWaveStyle(val label: String) {
    GLASS_CARD("Стекло"),
    YANDEX_HERO("Яндекс Волна"),
    DEEZER_FLOW("Deezer Flow"),
    COMPACT_BAR("Компактная"),
    HIDDEN("Скрыта")
}

enum class HomeShortcutsStyle(val label: String) {
    TILES_2X2("Плитки 2×2"),
    SPOTIFY_GRID_2X3("Сетка 2×3"),
    SOUNDCLOUD_FEED("Лента треков"),
    PILL_STRIP("Кнопки в ряд"),
    HIDDEN("Скрыт")
}

enum class HomeCardsStyle(val label: String) {
    STANDARD("Карточки"),
    SPOTIFY_SQUARES("Spotify"),
    APPLE_SHOWCASE("Apple витрина"),
    SOUNDCLOUD_DENSE("SoundCloud"),
    YANDEX_BENTO("Яндекс Bento")
}

enum class HomeSectionId(val label: String, val legacyKey: String? = null) {
    SHORTCUTS("Быстрый доступ"),
    WAVE("Моя волна", "wave"),
    MIXES("Миксы дня", "mixes"),
    RECENT("Недавно слушали", "recent"),
    DOWNLOADED("Скачано для офлайна"),
    ADDED("Недавно добавленные"),
    RECOMMENDATIONS("Новое по вкусу"),
    CHARTS("Чарты мира и РФ", "charts")
}

data class HomeLayoutConfig(
    val headerStyle: HomeHeaderStyle = HomeHeaderStyle.GREETING,
    val waveStyle: HomeWaveStyle = HomeWaveStyle.GLASS_CARD,
    val shortcutsStyle: HomeShortcutsStyle = HomeShortcutsStyle.TILES_2X2,
    val cardsStyle: HomeCardsStyle = HomeCardsStyle.STANDARD,
    val sectionOrder: List<HomeSectionId> = defaultOrder,
    val hiddenSections: Set<HomeSectionId> = emptySet()
) {
    fun normalized(): HomeLayoutConfig {
        val seen = LinkedHashSet<HomeSectionId>()
        sectionOrder.forEach { seen.add(it) }
        defaultOrder.forEach { seen.add(it) }
        return copy(sectionOrder = seen.toList())
    }

    fun isVisible(id: HomeSectionId): Boolean = id !in hiddenSections

    fun withSectionVisible(id: HomeSectionId, visible: Boolean): HomeLayoutConfig {
        val updated = if (visible) hiddenSections - id else hiddenSections + id
        return normalized().copy(hiddenSections = updated)
    }

    fun moveSectionUp(id: HomeSectionId): HomeLayoutConfig {
        val list = normalized().sectionOrder.toMutableList()
        val idx = list.indexOf(id)
        if (idx <= 0) return normalized()
        val tmp = list[idx - 1]
        list[idx - 1] = list[idx]
        list[idx] = tmp
        return copy(sectionOrder = list)
    }

    fun moveSectionDown(id: HomeSectionId): HomeLayoutConfig {
        val list = normalized().sectionOrder.toMutableList()
        val idx = list.indexOf(id)
        if (idx < 0 || idx >= list.lastIndex) return normalized()
        val tmp = list[idx + 1]
        list[idx + 1] = list[idx]
        list[idx] = tmp
        return copy(sectionOrder = list)
    }

    /**
     * Pure-Kotlin pipe-delimited serialization so plain JVM unit tests run without org.json.
     * Format: hl1|<header>|<wave>|<shortcuts>|<cards>|<order_csv>|<hidden_csv>
     */
    fun encode(): String {
        val norm = normalized()
        val orderCsv = norm.sectionOrder.joinToString(",") { it.name }
        val hiddenCsv = HomeSectionId.entries.filter { it in norm.hiddenSections }.joinToString(",") { it.name }
        return listOf(
            CODEC_VERSION,
            norm.headerStyle.name,
            norm.waveStyle.name,
            norm.shortcutsStyle.name,
            norm.cardsStyle.name,
            orderCsv,
            hiddenCsv
        ).joinToString("|")
    }

    companion object {
        private const val CODEC_VERSION = "hl1"

        val defaultOrder: List<HomeSectionId> = listOf(
            HomeSectionId.WAVE,
            HomeSectionId.SHORTCUTS,
            HomeSectionId.MIXES,
            HomeSectionId.RECENT,
            HomeSectionId.DOWNLOADED,
            HomeSectionId.ADDED,
            HomeSectionId.RECOMMENDATIONS,
            HomeSectionId.CHARTS
        )

        fun decode(raw: String?, fallback: HomeLayoutConfig = HomeLayoutConfig()): HomeLayoutConfig {
            if (raw.isNullOrBlank()) return fallback.normalized()
            val parts = raw.split("|")
            if (parts.size < 7 || parts[0] != CODEC_VERSION) return fallback.normalized()

            val header = enumByNameOrNull<HomeHeaderStyle>(parts[1]) ?: return fallback.normalized()
            val wave = enumByNameOrNull<HomeWaveStyle>(parts[2]) ?: return fallback.normalized()
            val shortcuts = enumByNameOrNull<HomeShortcutsStyle>(parts[3]) ?: return fallback.normalized()
            val cards = enumByNameOrNull<HomeCardsStyle>(parts[4]) ?: return fallback.normalized()

            val order = parts[5]
                .split(",")
                .mapNotNull { token -> if (token.isBlank()) null else enumByNameOrNull<HomeSectionId>(token) }
            val hidden = parts[6]
                .split(",")
                .mapNotNull { token -> if (token.isBlank()) null else enumByNameOrNull<HomeSectionId>(token) }
                .toSet()

            return HomeLayoutConfig(
                headerStyle = header,
                waveStyle = wave,
                shortcutsStyle = shortcuts,
                cardsStyle = cards,
                sectionOrder = order,
                hiddenSections = hidden
            ).normalized()
        }

        private inline fun <reified T : Enum<T>> enumByNameOrNull(name: String): T? =
            enumValues<T>().firstOrNull { it.name == name }
    }
}

object HomeLayoutPresets {
    fun forStylePreset(preset: AppStylePreset): HomeLayoutConfig = when (preset) {
        AppStylePreset.VIBEMUSIC -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.GREETING,
            waveStyle = HomeWaveStyle.GLASS_CARD,
            shortcutsStyle = HomeShortcutsStyle.TILES_2X2,
            cardsStyle = HomeCardsStyle.STANDARD,
            sectionOrder = listOf(
                HomeSectionId.WAVE,
                HomeSectionId.SHORTCUTS,
                HomeSectionId.MIXES,
                HomeSectionId.RECENT,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.CHARTS
            )
        )
        AppStylePreset.SPOTIFY -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.SPOTIFY_PILLS,
            waveStyle = HomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = HomeShortcutsStyle.SPOTIFY_GRID_2X3,
            cardsStyle = HomeCardsStyle.SPOTIFY_SQUARES,
            sectionOrder = listOf(
                HomeSectionId.SHORTCUTS,
                HomeSectionId.MIXES,
                HomeSectionId.RECENT,
                HomeSectionId.WAVE,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED,
                HomeSectionId.CHARTS
            )
        )
        AppStylePreset.SOUNDCLOUD -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.SOUNDCLOUD_TABS,
            waveStyle = HomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = HomeShortcutsStyle.SOUNDCLOUD_FEED,
            cardsStyle = HomeCardsStyle.SOUNDCLOUD_DENSE,
            sectionOrder = listOf(
                HomeSectionId.SHORTCUTS,
                HomeSectionId.CHARTS,
                HomeSectionId.RECENT,
                HomeSectionId.MIXES,
                HomeSectionId.WAVE,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED
            )
        )
        AppStylePreset.YANDEX -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.YANDEX_MINIMAL,
            waveStyle = HomeWaveStyle.YANDEX_HERO,
            shortcutsStyle = HomeShortcutsStyle.PILL_STRIP,
            cardsStyle = HomeCardsStyle.YANDEX_BENTO,
            sectionOrder = listOf(
                HomeSectionId.WAVE,
                HomeSectionId.SHORTCUTS,
                HomeSectionId.MIXES,
                HomeSectionId.RECENT,
                HomeSectionId.CHARTS,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED
            )
        )
        AppStylePreset.APPLE -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.APPLE_EDITORIAL,
            waveStyle = HomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = HomeShortcutsStyle.PILL_STRIP,
            cardsStyle = HomeCardsStyle.APPLE_SHOWCASE,
            sectionOrder = listOf(
                HomeSectionId.MIXES,
                HomeSectionId.RECENT,
                HomeSectionId.SHORTCUTS,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED,
                HomeSectionId.WAVE,
                HomeSectionId.CHARTS
            )
        )
        AppStylePreset.DEEZER -> HomeLayoutConfig(
            headerStyle = HomeHeaderStyle.GREETING,
            waveStyle = HomeWaveStyle.DEEZER_FLOW,
            shortcutsStyle = HomeShortcutsStyle.PILL_STRIP,
            cardsStyle = HomeCardsStyle.YANDEX_BENTO,
            sectionOrder = listOf(
                HomeSectionId.WAVE,
                HomeSectionId.MIXES,
                HomeSectionId.SHORTCUTS,
                HomeSectionId.RECENT,
                HomeSectionId.CHARTS,
                HomeSectionId.RECOMMENDATIONS,
                HomeSectionId.DOWNLOADED,
                HomeSectionId.ADDED
            )
        )
    }
}

object HomeLayoutStore {
    private const val PREFS_NAME = "vibemusic_home_layout"
    private const val KEY_ACTIVE = "active_layout_hl1"
    private const val KEY_USER_PRESET_PREFIX = "user_preset_"

    private val _config = MutableStateFlow(HomeLayoutConfig())
    val config: StateFlow<HomeLayoutConfig> = _config.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context, fallbackPreset: AppStylePreset = AppStylePreset.VIBEMUSIC) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fallback = HomeLayoutPresets.forStylePreset(fallbackPreset)
            val decoded = HomeLayoutConfig.decode(sp.getString(KEY_ACTIVE, null), fallback)
            _config.value = decoded
            loaded = true
        }
    }

    fun update(context: Context, newConfig: HomeLayoutConfig) {
        val norm = newConfig.normalized()
        _config.value = norm
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE, norm.encode())
            .apply()
    }

    fun applyPreset(context: Context, preset: AppStylePreset): HomeLayoutConfig {
        val target = HomeLayoutPresets.forStylePreset(preset)
        update(context, target)
        return target
    }

    fun saveForUserPreset(context: Context, presetId: String, layoutConfig: HomeLayoutConfig) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_PRESET_PREFIX + presetId, layoutConfig.normalized().encode())
            .apply()
    }

    fun loadForUserPreset(context: Context, presetId: String): HomeLayoutConfig? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_USER_PRESET_PREFIX + presetId, null)
        if (raw.isNullOrBlank()) return null
        return HomeLayoutConfig.decode(raw, HomeLayoutConfig())
    }

    fun deleteForUserPreset(context: Context, presetId: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_USER_PRESET_PREFIX + presetId)
            .apply()
    }
}
