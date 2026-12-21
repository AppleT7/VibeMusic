package com.vibemusic.desktop.core

/** Настройки расположения восьми разделов Главной страницы. Не зависит от Compose. */
enum class DesktopHomeHeaderStyle(val label: String) {
    GREETING("Приветствие"),
    SPOTIFY_PILLS("Стиль Spotify"),
    APPLE_EDITORIAL("Стиль Apple Music"),
    SOUNDCLOUD_TABS("Стиль SoundCloud"),
    YANDEX_MINIMAL("Стиль Яндекс Музыки"),
    MINIMAL("Компактный")
}

enum class DesktopHomeWaveStyle(val label: String) {
    GLASS_CARD("Стеклянная карточка"),
    YANDEX_HERO("Большая «Моя волна»"),
    DEEZER_FLOW("Deezer Flow"),
    COMPACT_BAR("Компактная полоса"),
    HIDDEN("Скрыта")
}

enum class DesktopHomeShortcutsStyle(val label: String) {
    TILES_2X2("Плитки 2×2"),
    SPOTIFY_GRID_2X3("Сетка 2×3"),
    SOUNDCLOUD_FEED("Лента треков"),
    PILL_STRIP("Кнопки в ряд"),
    HIDDEN("Скрыты")
}

enum class DesktopHomeCardsStyle(val label: String) {
    STANDARD("Обычные карточки"),
    SPOTIFY_SQUARES("Квадратные карточки"),
    APPLE_SHOWCASE("Витрина Apple Music"),
    SOUNDCLOUD_DENSE("Плотная лента SoundCloud"),
    YANDEX_BENTO("Мозаика Яндекс Музыки")
}

enum class DesktopHomeSection(val label: String) {
    SHORTCUTS("Быстрый доступ"),
    WAVE("Моя волна"),
    MIXES("Миксы дня"),
    RECENT("Недавно слушали"),
    DOWNLOADED("Скачано для офлайна"),
    ADDED("Недавно добавленные"),
    RECOMMENDATIONS("Новое по вкусу"),
    CHARTS("Чарты мира и РФ")
}

data class DesktopHomeLayoutConfig(
    val headerStyle: DesktopHomeHeaderStyle = DesktopHomeHeaderStyle.GREETING,
    val waveStyle: DesktopHomeWaveStyle = DesktopHomeWaveStyle.GLASS_CARD,
    val shortcutsStyle: DesktopHomeShortcutsStyle = DesktopHomeShortcutsStyle.TILES_2X2,
    val cardsStyle: DesktopHomeCardsStyle = DesktopHomeCardsStyle.STANDARD,
    val sectionOrder: List<DesktopHomeSection> = defaultOrder,
    val hiddenSections: Set<DesktopHomeSection> = emptySet()
) {
    fun normalized(): DesktopHomeLayoutConfig {
        val complete = LinkedHashSet<DesktopHomeSection>()
        sectionOrder.forEach { complete.add(it) }
        defaultOrder.forEach { complete.add(it) }
        return copy(sectionOrder = complete.toList(), hiddenSections = hiddenSections intersect DesktopHomeSection.entries.toSet())
    }

    fun isVisible(section: DesktopHomeSection): Boolean = section !in hiddenSections

    fun withSectionVisible(section: DesktopHomeSection, visible: Boolean): DesktopHomeLayoutConfig =
        normalized().let { config ->
            config.copy(hiddenSections = if (visible) config.hiddenSections - section else config.hiddenSections + section)
        }

    fun moveSectionUp(section: DesktopHomeSection): DesktopHomeLayoutConfig = move(section, -1)

    fun moveSectionDown(section: DesktopHomeSection): DesktopHomeLayoutConfig = move(section, 1)

    private fun move(section: DesktopHomeSection, delta: Int): DesktopHomeLayoutConfig {
        val order = normalized().sectionOrder.toMutableList()
        val index = order.indexOf(section)
        val target = index + delta
        if (index !in order.indices || target !in order.indices) return normalized()
        val selected = order[index]
        order[index] = order[target]
        order[target] = selected
        return copy(sectionOrder = order)
    }

    /** Формат dhl1|заголовок|волна|кнопки|карточки|порядок|скрытые. */
    fun encode(): String {
        val value = normalized()
        val order = value.sectionOrder.joinToString(",") { it.name }
        val hidden = DesktopHomeSection.entries.filter { it in value.hiddenSections }.joinToString(",") { it.name }
        return listOf(CODEC_VERSION, value.headerStyle.name, value.waveStyle.name,
            value.shortcutsStyle.name, value.cardsStyle.name, order, hidden).joinToString("|")
    }

    companion object {
        private const val CODEC_VERSION = "dhl1"

        val defaultOrder = listOf(
            DesktopHomeSection.WAVE,
            DesktopHomeSection.SHORTCUTS,
            DesktopHomeSection.MIXES,
            DesktopHomeSection.RECENT,
            DesktopHomeSection.DOWNLOADED,
            DesktopHomeSection.ADDED,
            DesktopHomeSection.RECOMMENDATIONS,
            DesktopHomeSection.CHARTS
        )

        fun decode(raw: String?, fallback: DesktopHomeLayoutConfig = DesktopHomeLayoutConfig()): DesktopHomeLayoutConfig {
            if (raw.isNullOrBlank()) return fallback.normalized()
            val parts = raw.split("|")
            if (parts.size < 7 || parts[0] != CODEC_VERSION) return fallback.normalized()
            val header = enumOrNull<DesktopHomeHeaderStyle>(parts[1]) ?: return fallback.normalized()
            val wave = enumOrNull<DesktopHomeWaveStyle>(parts[2]) ?: return fallback.normalized()
            val shortcuts = enumOrNull<DesktopHomeShortcutsStyle>(parts[3]) ?: return fallback.normalized()
            val cards = enumOrNull<DesktopHomeCardsStyle>(parts[4]) ?: return fallback.normalized()
            val order = parts[5].split(",").mapNotNull { enumOrNull<DesktopHomeSection>(it) }
            val hidden = parts[6].split(",").mapNotNull { enumOrNull<DesktopHomeSection>(it) }.toSet()
            return DesktopHomeLayoutConfig(header, wave, shortcuts, cards, order, hidden).normalized()
        }

        private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
            enumValues<T>().firstOrNull { it.name == name }
    }
}

object DesktopHomeLayoutPresets {
    fun forStylePreset(preset: ShellPreset): DesktopHomeLayoutConfig = when (preset) {
        ShellPreset.VIBEMUSIC -> DesktopHomeLayoutConfig()
        ShellPreset.SPOTIFY -> DesktopHomeLayoutConfig(
            headerStyle = DesktopHomeHeaderStyle.SPOTIFY_PILLS,
            waveStyle = DesktopHomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = DesktopHomeShortcutsStyle.SPOTIFY_GRID_2X3,
            cardsStyle = DesktopHomeCardsStyle.SPOTIFY_SQUARES,
            sectionOrder = listOf(DesktopHomeSection.SHORTCUTS, DesktopHomeSection.MIXES,
                DesktopHomeSection.RECENT, DesktopHomeSection.WAVE, DesktopHomeSection.RECOMMENDATIONS,
                DesktopHomeSection.DOWNLOADED, DesktopHomeSection.ADDED, DesktopHomeSection.CHARTS)
        )
        ShellPreset.SOUNDCLOUD -> DesktopHomeLayoutConfig(
            headerStyle = DesktopHomeHeaderStyle.SOUNDCLOUD_TABS,
            waveStyle = DesktopHomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = DesktopHomeShortcutsStyle.SOUNDCLOUD_FEED,
            cardsStyle = DesktopHomeCardsStyle.SOUNDCLOUD_DENSE,
            sectionOrder = listOf(DesktopHomeSection.SHORTCUTS, DesktopHomeSection.CHARTS,
                DesktopHomeSection.RECENT, DesktopHomeSection.MIXES, DesktopHomeSection.WAVE,
                DesktopHomeSection.RECOMMENDATIONS, DesktopHomeSection.DOWNLOADED, DesktopHomeSection.ADDED)
        )
        ShellPreset.YANDEX -> DesktopHomeLayoutConfig(
            headerStyle = DesktopHomeHeaderStyle.YANDEX_MINIMAL,
            waveStyle = DesktopHomeWaveStyle.YANDEX_HERO,
            shortcutsStyle = DesktopHomeShortcutsStyle.PILL_STRIP,
            cardsStyle = DesktopHomeCardsStyle.YANDEX_BENTO,
            sectionOrder = listOf(DesktopHomeSection.WAVE, DesktopHomeSection.SHORTCUTS,
                DesktopHomeSection.MIXES, DesktopHomeSection.RECENT, DesktopHomeSection.CHARTS,
                DesktopHomeSection.RECOMMENDATIONS, DesktopHomeSection.DOWNLOADED, DesktopHomeSection.ADDED)
        )
        ShellPreset.APPLE -> DesktopHomeLayoutConfig(
            headerStyle = DesktopHomeHeaderStyle.APPLE_EDITORIAL,
            waveStyle = DesktopHomeWaveStyle.COMPACT_BAR,
            shortcutsStyle = DesktopHomeShortcutsStyle.PILL_STRIP,
            cardsStyle = DesktopHomeCardsStyle.APPLE_SHOWCASE,
            sectionOrder = listOf(DesktopHomeSection.MIXES, DesktopHomeSection.RECENT,
                DesktopHomeSection.SHORTCUTS, DesktopHomeSection.RECOMMENDATIONS,
                DesktopHomeSection.DOWNLOADED, DesktopHomeSection.ADDED, DesktopHomeSection.WAVE, DesktopHomeSection.CHARTS)
        )
        ShellPreset.DEEZER -> DesktopHomeLayoutConfig(
            headerStyle = DesktopHomeHeaderStyle.GREETING,
            waveStyle = DesktopHomeWaveStyle.DEEZER_FLOW,
            shortcutsStyle = DesktopHomeShortcutsStyle.PILL_STRIP,
            cardsStyle = DesktopHomeCardsStyle.YANDEX_BENTO,
            sectionOrder = listOf(DesktopHomeSection.WAVE, DesktopHomeSection.MIXES,
                DesktopHomeSection.SHORTCUTS, DesktopHomeSection.RECENT, DesktopHomeSection.CHARTS,
                DesktopHomeSection.RECOMMENDATIONS, DesktopHomeSection.DOWNLOADED, DesktopHomeSection.ADDED)
        )
    }
}
