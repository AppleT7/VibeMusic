package com.vibemusic.app.data.prefs

import java.util.Base64

enum class LayoutScreen(val wireName: String, val title: String) {
    HOME("home", "Главная"), SEARCH("search", "Поиск"), LIBRARY("library", "Медиатека"),
    NAVIGATION("navigation", "Нижняя панель"), MINI_PLAYER("mini_player", "Мини-плеер")
}

enum class LayoutCardStyle { ORIGINAL, FLAT, ROUNDED, COMPACT, COVER_FIRST }
enum class LayoutDensity(val value: Int) { COMFORTABLE(0), STANDARD(1), COMPACT(2) }
enum class LayoutHeaderStyle { LARGE, COMPACT, CENTERED, MINIMAL }
enum class LayoutNavigationStyle { LABELS_AND_ICONS, ICONS_ONLY, PILL, FLOATING }

enum class LayoutActionCommand(val title: String, val icon: String) {
    TOGGLE_FAVORITE("Добавить в любимое", "heart"),
    SHUFFLE_LIBRARY("Перемешать медиатеку", "shuffle"),
    NEXT_TRACK("Следующий трек", "skip-forward"),
    PREVIOUS_TRACK("Предыдущий трек", "skip-back"),
    OPEN_HOME("Открыть главную", "home"),
    OPEN_SEARCH("Открыть поиск", "search"),
    OPEN_LIBRARY("Открыть медиатеку", "library"),
    OPEN_PLAYER("Открыть плеер", "play"),
    OPEN_EQUALIZER("Открыть эквалайзер", "sliders"),
    OPEN_AUDIO_OUTPUT("Вывод звука", "headphones"),
    OPEN_SLEEP_TIMER("Таймер сна", "timer")
}

data class LayoutAction(
    val id: String,
    val title: String,
    val icon: String,
    val enabled: Boolean = true,
    val command: LayoutActionCommand = LayoutActionCommand.TOGGLE_FAVORITE
)

data class ScreenLayoutConfig(
    val presetId: String = "vibemusic",
    val sectionOrder: Map<LayoutScreen, List<String>> = defaultSectionOrder(),
    val hiddenSections: Set<String> = emptySet(),
    val cardStyle: LayoutCardStyle = LayoutCardStyle.ROUNDED,
    val density: LayoutDensity = LayoutDensity.STANDARD,
    val headerStyle: LayoutHeaderStyle = LayoutHeaderStyle.LARGE,
    val navigationStyle: LayoutNavigationStyle = LayoutNavigationStyle.LABELS_AND_ICONS,
    val actions: List<LayoutAction> = defaultActions()
) {
    fun normalized(): ScreenLayoutConfig {
        val order = LayoutScreen.values().associateWith { screen ->
            val allowed = ScreenLayoutCatalog.sections.getValue(screen).map { it.id }
            val supplied = sectionOrder[screen].orEmpty().filter { it in allowed }.distinct()
            supplied + allowed.filterNot { it in supplied }
        }
        val allowedIds = ScreenLayoutCatalog.sections.values.flatten().map { it.id }.toSet()
        val sanitizedHidden = hiddenSections.intersect(allowedIds)
        val safeHidden = LayoutScreen.values().fold(sanitizedHidden) { current, screen ->
            val ids = ScreenLayoutCatalog.sections.getValue(screen).map { it.id }
            if (ids.isNotEmpty() && ids.all { it in current }) current - ids.first() else current
        }
        return copy(
            presetId = presetId.take(48).ifBlank { "custom" },
            sectionOrder = order,
            hiddenSections = safeHidden,
            actions = actions.take(12).mapIndexedNotNull { index, action ->
                val id = action.id.trim().take(40)
                if (id.isBlank()) null else action.copy(id = id, title = action.title.trim().take(48), icon = action.icon.trim().take(32))
            }.distinctBy { it.id },
        )
    }

    fun serialize(): String {
        val c = normalized()
        val order = LayoutScreen.values().joinToString(";") { screen ->
            screen.wireName + "=" + c.sectionOrder.getValue(screen).joinToString(",")
        }
        val actions = c.actions.joinToString(";") { a ->
            listOf(a.id, a.title, a.icon, a.command.name, if (a.enabled) "1" else "0").joinToString(",") { encode(it) }
        }
        return listOf(
            "v2", encode(c.presetId), order, c.hiddenSections.sorted().joinToString(","),
            c.cardStyle.name, c.density.value.toString(), c.headerStyle.name, c.navigationStyle.name, actions
        ).joinToString("|")
    }

    companion object {
        fun deserialize(raw: String?): ScreenLayoutConfig {
            if (raw.isNullOrBlank()) return ScreenLayoutConfig()
            return runCatching {
                val parts = raw.split("|")
                require(parts.size == 9 && parts[0] in setOf("v1", "v2"))
                val order = parts[2].split(";").mapNotNull { entry ->
                    val pair = entry.split("=", limit = 2)
                    val screen = LayoutScreen.values().firstOrNull { it.wireName == pair.firstOrNull() }
                    if (screen == null || pair.size != 2) null else screen to pair[1].split(",").filter(String::isNotBlank)
                }.toMap()
                val legacy = parts[0] == "v1"
                val actions = parts[8].split(";").filter(String::isNotBlank).mapNotNull { row ->
                    val fields = row.split(",").map(::decode)
                    when {
                        legacy && fields.size == 4 -> LayoutAction(
                            id = fields[0], title = fields[1], icon = fields[2],
                            enabled = fields[3] == "1",
                            command = legacyCommand(fields[0])
                        )
                        !legacy && fields.size == 5 -> LayoutAction(
                            id = fields[0], title = fields[1], icon = fields[2],
                            enabled = fields[4] == "1",
                            command = runCatching { LayoutActionCommand.valueOf(fields[3]) }.getOrDefault(LayoutActionCommand.TOGGLE_FAVORITE)
                        )
                        else -> null
                    }
                }
                ScreenLayoutConfig(
                    presetId = decode(parts[1]), sectionOrder = order,
                    hiddenSections = parts[3].split(",").filter(String::isNotBlank).toSet(),
                    cardStyle = enumValueOr(parts[4], LayoutCardStyle.ROUNDED),
                    density = LayoutDensity.values().firstOrNull { it.value == parts[5].toIntOrNull() } ?: LayoutDensity.STANDARD,
                    headerStyle = enumValueOr(parts[6], LayoutHeaderStyle.LARGE),
                    navigationStyle = enumValueOr(parts[7], LayoutNavigationStyle.LABELS_AND_ICONS),
                    actions = actions
                ).normalized()
            }.getOrElse { ScreenLayoutConfig() }
        }

        private fun legacyCommand(id: String): LayoutActionCommand = when (id) {
            "shuffle" -> LayoutActionCommand.SHUFFLE_LIBRARY
            "next" -> LayoutActionCommand.NEXT_TRACK
            "previous" -> LayoutActionCommand.PREVIOUS_TRACK
            "home" -> LayoutActionCommand.OPEN_HOME
            "search" -> LayoutActionCommand.OPEN_SEARCH
            "library" -> LayoutActionCommand.OPEN_LIBRARY
            "player" -> LayoutActionCommand.OPEN_PLAYER
            "equalizer" -> LayoutActionCommand.OPEN_EQUALIZER
            "output" -> LayoutActionCommand.OPEN_AUDIO_OUTPUT
            "timer" -> LayoutActionCommand.OPEN_SLEEP_TIMER
            else -> LayoutActionCommand.TOGGLE_FAVORITE
        }

        private inline fun <reified T : Enum<T>> enumValueOr(value: String, fallback: T): T =
            enumValues<T>().firstOrNull { it.name == value } ?: fallback

        private fun encode(value: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
        private fun decode(value: String): String = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }
}

data class LayoutSection(val id: String, val title: String)

object ScreenLayoutCatalog {
    val sections: Map<LayoutScreen, List<LayoutSection>> = mapOf(
        LayoutScreen.HOME to listOf("greeting" to "Приветствие", "quick_actions" to "Быстрые действия", "my_wave" to "Моя волна", "recent" to "Недавно слушали", "mixes" to "Подборки", "recommendations" to "Рекомендации", "charts" to "Чарты").map { LayoutSection(it.first, it.second) },
        LayoutScreen.SEARCH to listOf("search_field" to "Строка поиска", "categories" to "Жанры и настроения", "history" to "История", "trending" to "Популярное", "results" to "Результаты").map { LayoutSection(it.first, it.second) },
        LayoutScreen.LIBRARY to listOf("library_header" to "Шапка медиатеки", "filters" to "Фильтры", "all_tracks" to "Все треки", "downloads" to "Загрузки", "local_tracks" to "С устройства", "favorites" to "Избранное", "playlists" to "Плейлисты", "albums" to "Альбомы", "smart" to "Умные подборки", "artists" to "Исполнители", "folders" to "Папки").map { LayoutSection(it.first, it.second) },
        LayoutScreen.NAVIGATION to listOf("home_tab" to "Главная", "search_tab" to "Поиск", "library_tab" to "Медиатека", "profile_tab" to "Профиль").map { LayoutSection(it.first, it.second) },
        LayoutScreen.MINI_PLAYER to listOf("cover" to "Обложка", "track_info" to "Название и исполнитель", "output" to "Вывод звука", "favorite" to "Избранное", "custom_actions" to "Свои кнопки", "play_pause" to "Воспроизведение", "next" to "Следующий трек", "progress" to "Полоса прогресса").map { LayoutSection(it.first, it.second) }
    )

    val presets: List<Pair<String, ScreenLayoutConfig>> = listOf(
        "VibeMusic" to preset("vibemusic", LayoutCardStyle.ROUNDED, LayoutDensity.STANDARD, LayoutHeaderStyle.LARGE, LayoutNavigationStyle.LABELS_AND_ICONS, mapOf(LayoutScreen.HOME to listOf("greeting", "quick_actions", "my_wave", "recent", "mixes", "recommendations", "charts"))),
        "Spotify" to preset("spotify", LayoutCardStyle.ROUNDED, LayoutDensity.COMPACT, LayoutHeaderStyle.LARGE, LayoutNavigationStyle.LABELS_AND_ICONS, mapOf(LayoutScreen.HOME to listOf("greeting", "recent", "mixes", "charts", "my_wave", "quick_actions"), LayoutScreen.LIBRARY to listOf("library_header", "filters", "playlists", "artists", "albums", "downloads"))),
        "SoundCloud" to preset("soundcloud", LayoutCardStyle.FLAT, LayoutDensity.COMFORTABLE, LayoutHeaderStyle.COMPACT, LayoutNavigationStyle.PILL, mapOf(LayoutScreen.HOME to listOf("greeting", "my_wave", "recent", "charts", "mixes", "quick_actions"), LayoutScreen.SEARCH to listOf("search_field", "trending", "categories", "history", "results"))),
        "Яндекс Музыка" to preset("yandex", LayoutCardStyle.COVER_FIRST, LayoutDensity.STANDARD, LayoutHeaderStyle.LARGE, LayoutNavigationStyle.FLOATING, mapOf(LayoutScreen.HOME to listOf("greeting", "my_wave", "mixes", "recent", "charts", "quick_actions"))),
        "Apple Music" to preset("apple_music", LayoutCardStyle.FLAT, LayoutDensity.COMFORTABLE, LayoutHeaderStyle.CENTERED, LayoutNavigationStyle.LABELS_AND_ICONS, mapOf(LayoutScreen.HOME to listOf("greeting", "recent", "mixes", "charts", "my_wave", "quick_actions"), LayoutScreen.LIBRARY to listOf("library_header", "filters", "artists", "albums", "playlists", "downloads"))),
        "Deezer" to preset("deezer", LayoutCardStyle.ROUNDED, LayoutDensity.COMPACT, LayoutHeaderStyle.MINIMAL, LayoutNavigationStyle.ICONS_ONLY, mapOf(LayoutScreen.HOME to listOf("greeting", "mixes", "my_wave", "charts", "recent", "quick_actions")))
    )

    private fun preset(id: String, cards: LayoutCardStyle, density: LayoutDensity, header: LayoutHeaderStyle, nav: LayoutNavigationStyle, orders: Map<LayoutScreen, List<String>>) =
        ScreenLayoutConfig(presetId = id, sectionOrder = defaultSectionOrder() + orders, cardStyle = cards, density = density, headerStyle = header, navigationStyle = nav).normalized()
}

fun defaultSectionOrder(): Map<LayoutScreen, List<String>> =
    ScreenLayoutCatalog.sections.mapValues { (_, sections) -> sections.map { it.id } }

fun defaultActions(): List<LayoutAction> = listOf(
    LayoutAction("shuffle", "Перемешать", "shuffle", command = LayoutActionCommand.SHUFFLE_LIBRARY),
    LayoutAction("equalizer", "Эквалайзер", "sliders", command = LayoutActionCommand.OPEN_EQUALIZER),
    LayoutAction("timer", "Таймер сна", "timer", command = LayoutActionCommand.OPEN_SLEEP_TIMER)
)

fun ScreenLayoutConfig.isSectionVisible(sectionId: String): Boolean = sectionId !in hiddenSections

fun ScreenLayoutConfig.orderedSections(screen: LayoutScreen): List<String> =
    sectionOrder[screen].orEmpty().filter { isSectionVisible(it) }
