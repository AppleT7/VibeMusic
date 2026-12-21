package com.vibemusic.app.data.prefs

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.UUID

/**
 * Portable theme-only snapshot. Device-local assets and paths are intentionally excluded.
 */
data class SavedUserThemeSnapshot(
    val stylePreset: AppStylePreset = AppStylePreset.VIBEMUSIC,
    val accentColorHex: Long = AppStylePreset.VIBEMUSIC.accentHex,
    val bgColorHex: Long = AppStylePreset.VIBEMUSIC.bgHex,
    val surfaceColorHex: Long = AppStylePreset.VIBEMUSIC.surfaceHex,
    val cardColorHex: Long = AppStylePreset.VIBEMUSIC.cardHex,
    val textColorHex: Long = AppStylePreset.VIBEMUSIC.textHex,
    val bgPreset: AppBgPreset = AppStylePreset.VIBEMUSIC.bgPreset,
    val fontStyle: AppFontStyle = AppStylePreset.VIBEMUSIC.fontStyle,
    val fontScale: Float = 1f,
    val cornerRadiusDp: Int = AppStylePreset.VIBEMUSIC.cornerRadiusDp,
    val cardCornerRadiusDp: Int = AppStylePreset.VIBEMUSIC.cardCornerRadiusDp,
    val compactMode: Boolean = AppStylePreset.VIBEMUSIC.compact,
    val playerLayout: PlayerLayoutStyle = AppStylePreset.VIBEMUSIC.playerLayout,
    val nowPlayingVisualMode: NowPlayingVisualMode = NowPlayingVisualMode.COVER,
    val visualizerStyle: VisualizerStyle = AppStylePreset.VIBEMUSIC.visualizerStyle,
    val seekbarStyle: SeekbarStyle = AppStylePreset.VIBEMUSIC.seekbarStyle,
    val showPlayerLyricsPill: Boolean = true,
    val keepScreenOnLyricsVideo: Boolean = true,
    val homeShowWave: Boolean = true,
    val homeShowMixes: Boolean = true,
    val homeShowRecent: Boolean = true,
    val homeShowCharts: Boolean = true,
    val meshGradientBg: Boolean = AppStylePreset.VIBEMUSIC.meshGradient,
    val materialYouDynamic: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val customLogoShape: LogoShape = LogoShape.CIRCLE,
    val customLogoBorderWidthDp: Int = 2,
    val hideAiTracks: Boolean = false,
    val navBarStyle: NavBarStyle = AppStylePreset.VIBEMUSIC.navBarStyle,
    val miniPlayerStyle: MiniPlayerStyle = AppStylePreset.VIBEMUSIC.miniPlayerStyle,
    val playButtonStyle: PlayButtonStyle = AppStylePreset.VIBEMUSIC.playButtonStyle,
    val playerButtonScale: Float = 1f,
    val playerSwipeRightNext: Boolean = true,
    val playerDockActions: List<PlayerDockAction> = PlayerDockAction.defaultDock,
    val hudLayouts: Map<String, HudElementLayout> = emptyMap()
) {
    fun applyTo(state: UserPreferencesState): UserPreferencesState = state.copy(
        stylePreset = stylePreset,
        accentColorHex = accentColorHex,
        bgColorHex = bgColorHex,
        surfaceColorHex = surfaceColorHex,
        cardColorHex = cardColorHex,
        textColorHex = textColorHex,
        bgPreset = bgPreset,
        fontStyle = fontStyle,
        fontScale = fontScale,
        cornerRadiusDp = cornerRadiusDp,
        cardCornerRadiusDp = cardCornerRadiusDp,
        compactMode = compactMode,
        playerLayout = playerLayout,
        nowPlayingVisualMode = nowPlayingVisualMode,
        visualizerStyle = visualizerStyle,
        seekbarStyle = seekbarStyle,
        showPlayerLyricsPill = showPlayerLyricsPill,
        keepScreenOnLyricsVideo = keepScreenOnLyricsVideo,
        homeShowWave = homeShowWave,
        homeShowMixes = homeShowMixes,
        homeShowRecent = homeShowRecent,
        homeShowCharts = homeShowCharts,
        meshGradientBg = meshGradientBg,
        materialYouDynamic = materialYouDynamic,
        hapticsEnabled = hapticsEnabled,
        customLogoShape = customLogoShape,
        customLogoBorderWidthDp = customLogoBorderWidthDp,
        hideAiTracks = hideAiTracks,
        navBarStyle = navBarStyle,
        miniPlayerStyle = miniPlayerStyle,
        playButtonStyle = playButtonStyle,
        playerButtonScale = playerButtonScale,
        playerSwipeRightNext = playerSwipeRightNext,
        playerDockActions = playerDockActions.toList(),
        hudLayouts = hudLayouts.toMap()
    )

    companion object {
        fun from(state: UserPreferencesState): SavedUserThemeSnapshot = SavedUserThemeSnapshot(
            stylePreset = state.stylePreset,
            accentColorHex = state.accentColorHex,
            bgColorHex = state.bgColorHex,
            surfaceColorHex = state.surfaceColorHex,
            cardColorHex = state.cardColorHex,
            textColorHex = state.textColorHex,
            bgPreset = state.bgPreset,
            fontStyle = state.fontStyle,
            fontScale = state.fontScale,
            cornerRadiusDp = state.cornerRadiusDp,
            cardCornerRadiusDp = state.cardCornerRadiusDp,
            compactMode = state.compactMode,
            playerLayout = state.playerLayout,
            nowPlayingVisualMode = state.nowPlayingVisualMode,
            visualizerStyle = state.visualizerStyle,
            seekbarStyle = state.seekbarStyle,
            showPlayerLyricsPill = state.showPlayerLyricsPill,
            keepScreenOnLyricsVideo = state.keepScreenOnLyricsVideo,
            homeShowWave = state.homeShowWave,
            homeShowMixes = state.homeShowMixes,
            homeShowRecent = state.homeShowRecent,
            homeShowCharts = state.homeShowCharts,
            meshGradientBg = state.meshGradientBg,
            materialYouDynamic = state.materialYouDynamic,
            hapticsEnabled = state.hapticsEnabled,
            customLogoShape = state.customLogoShape,
            customLogoBorderWidthDp = state.customLogoBorderWidthDp,
            hideAiTracks = state.hideAiTracks,
            navBarStyle = state.navBarStyle,
            miniPlayerStyle = state.miniPlayerStyle,
            playButtonStyle = state.playButtonStyle,
            playerButtonScale = state.playerButtonScale,
            playerSwipeRightNext = state.playerSwipeRightNext,
            playerDockActions = state.playerDockActions.toList(),
            hudLayouts = state.hudLayouts.toMap()
        )
    }
}

data class SavedUserThemePreset(
    val id: String,
    val name: String,
    val snapshot: SavedUserThemeSnapshot,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
)

/**
 * In-memory repository whose JSON representation can be stored in SharedPreferences.
 * Import accepts only a bounded, strict VM2 payload and never applies arbitrary JSON or paths.
 */
class SavedUserThemePresetStore(
    serializedPresets: String = "[]",
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val presets = SavedUserThemePresetCodec.decodeStoredPresets(serializedPresets).toMutableList()

    fun all(): List<SavedUserThemePreset> = presets.toList()

    fun find(id: String): SavedUserThemePreset? = presets.firstOrNull { it.id == id }

    fun save(name: String, snapshot: SavedUserThemeSnapshot): SavedUserThemePreset {
        val safeName = validateName(name)
        require(presets.none { it.name.equals(safeName, ignoreCase = true) }) {
            "Пресет с таким названием уже существует"
        }
        require(presets.size < MAX_PRESETS) { "Достигнут лимит сохранённых тем" }

        val now = clock().coerceAtLeast(0L)
        val id = idFactory().also { require(isValidId(it) && presets.none { item -> item.id == it }) }
        val preset = SavedUserThemePreset(
            id = id,
            name = safeName,
            snapshot = snapshot.copy(
                playerDockActions = snapshot.playerDockActions.toList(),
                hudLayouts = snapshot.hudLayouts.toMap()
            ),
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now
        )
        presets.add(0, preset)
        return preset
    }

    fun rename(id: String, newName: String): SavedUserThemePreset? {
        val index = presets.indexOfFirst { it.id == id }
        if (index < 0) return null
        val safeName = validateName(newName)
        require(presets.withIndex().none { it.index != index && it.value.name.equals(safeName, ignoreCase = true) }) {
            "Пресет с таким названием уже существует"
        }
        val updated = presets[index].copy(
            name = safeName,
            updatedAtEpochMillis = clock().coerceAtLeast(0L)
        )
        presets[index] = updated
        return updated
    }

    fun duplicate(id: String, newName: String? = null): SavedUserThemePreset? {
        val source = find(id) ?: return null
        val name = newName?.let(::validateName) ?: uniqueCopyName(source.name)
        return save(name, source.snapshot)
    }

    fun delete(id: String): Boolean {
        val index = presets.indexOfFirst { it.id == id }
        if (index < 0) return false
        presets.removeAt(index)
        return true
    }

    fun exportVm2Code(id: String): String? =
        find(id)?.let { SavedUserThemePresetCodec.exportVm2Code(it.name, it.snapshot) }

    fun importVm2Code(rawCode: String, nameOverride: String? = null): SavedUserThemePreset {
        val imported = SavedUserThemePresetCodec.decodeVm2Code(rawCode)
        val name = nameOverride?.let(::validateName)
            ?: imported.name?.let(::validateName)
            ?: "Импортированная тема"
        return save(name, imported.snapshot)
    }

    fun toJson(): String = SavedUserThemePresetCodec.encodeStoredPresets(presets)

    private fun uniqueCopyName(base: String): String {
        val first = base + " (копия)"
        if (presets.none { it.name.equals(first, ignoreCase = true) }) return first
        var suffix = 2
        while (true) {
            val candidate = base + " (копия " + suffix + ")"
            if (presets.none { it.name.equals(candidate, ignoreCase = true) }) return candidate
            suffix++
        }
    }

    private fun validateName(raw: String): String {
        val name = raw.trim().replace(Regex("\\s+"), " ")
        require(name.isNotEmpty()) { "Название не может быть пустым" }
        require(name.length <= MAX_NAME_LENGTH) { "Название слишком длинное" }
        require(name.none { it.isISOControl() }) { "Название содержит недопустимые символы" }
        return name
    }

    private fun isValidId(id: String): Boolean =
        id.length in 1..64 && id.matches(Regex("[A-Za-z0-9_-]+"))

    companion object {
        const val MAX_PRESETS = 100
        const val MAX_NAME_LENGTH = 48
    }
}

private data class DecodedVm2Theme(
    val name: String?,
    val snapshot: SavedUserThemeSnapshot
)

private object SavedUserThemePresetCodec {
    private const val STORE_VERSION = 1
    private const val VM2_VERSION = 2
    private const val VM2_PREFIX = "VM2:"
    private const val MAX_JSON_CHARS = 64 * 1024
    private const val MAX_STORE_JSON_CHARS = 2 * 1024 * 1024
    private const val MAX_VM2_CHARS = 96 * 1024

    fun encodeStoredPresets(presets: List<SavedUserThemePreset>): String = PresetJson.stringify(
        linkedMapOf(
            "version" to STORE_VERSION,
            "presets" to presets.take(SavedUserThemePresetStore.MAX_PRESETS).map { preset ->
                linkedMapOf(
                    "id" to preset.id,
                    "name" to preset.name,
                    "createdAt" to preset.createdAtEpochMillis,
                    "updatedAt" to preset.updatedAtEpochMillis,
                    "snapshot" to snapshotToMap(preset.snapshot)
                )
            }
        )
    )

    fun decodeStoredPresets(raw: String): List<SavedUserThemePreset> = runCatching {
        require(raw.length <= MAX_STORE_JSON_CHARS)
        val root = PresetJson.parse(raw, MAX_STORE_JSON_CHARS) as? Map<*, *> ?: error("Некорректное хранилище тем")
        require(root["version"].asLong() == STORE_VERSION.toLong())
        val rawItems = root["presets"] as? List<*> ?: error("Не найден список тем")
        require(rawItems.size <= SavedUserThemePresetStore.MAX_PRESETS)
        val ids = HashSet<String>()
        val names = HashSet<String>()
        rawItems.mapNotNull { item ->
            runCatching {
                val map = item.asStringMap()
                val id = map.requiredString("id")
                require(id.matches(Regex("[A-Za-z0-9_-]{1,64}")))
                val name = normalizeStoredName(map.requiredString("name"))
                require(ids.add(id))
                require(names.add(name.lowercase(Locale.ROOT)))
                SavedUserThemePreset(
                    id = id,
                    name = name,
                    snapshot = snapshotFromMap(map["snapshot"].asStringMap()),
                    createdAtEpochMillis = map["createdAt"].asLong().coerceAtLeast(0L),
                    updatedAtEpochMillis = map["updatedAt"].asLong().coerceAtLeast(0L)
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun exportVm2Code(name: String, snapshot: SavedUserThemeSnapshot): String {
        val payload = linkedMapOf<String, Any?>(
            "version" to VM2_VERSION,
            "name" to name,
            "nowPlayingMode" to snapshot.nowPlayingVisualMode.name
        ).apply { putAll(snapshotToMap(snapshot)) }
        val bytes = PresetJson.stringify(payload).toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= MAX_JSON_CHARS)
        return VM2_PREFIX + Base64.getEncoder().encodeToString(bytes)
    }

    fun decodeVm2Code(rawCode: String): DecodedVm2Theme {
        val code = rawCode.trim()
        require(code.length in (VM2_PREFIX.length + 4)..MAX_VM2_CHARS) { "Неверная длина кода темы" }
        require(code.startsWith(VM2_PREFIX)) { "Поддерживается только код VM2" }
        val payload = code.substring(VM2_PREFIX.length)
        require(payload.matches(Regex("[A-Za-z0-9+/]+={0,2}"))) { "Код VM2 содержит недопустимые символы" }
        val bytes = Base64.getDecoder().decode(payload)
        require(bytes.isNotEmpty() && bytes.size <= MAX_JSON_CHARS) { "Размер темы превышает допустимый" }
        val json = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
        val root = PresetJson.parse(json, MAX_JSON_CHARS).asStringMap()
        require(root["version"].asLong() == VM2_VERSION.toLong()) { "Поддерживается формат VM2" }
        val name = root["name"]?.let {
            require(it is String) { "Некорректное название темы" }
            normalizeStoredName(it)
        }
        return DecodedVm2Theme(name, snapshotFromMap(root))
    }

    private fun snapshotToMap(snapshot: SavedUserThemeSnapshot): Map<String, Any?> = linkedMapOf(
        "stylePreset" to snapshot.stylePreset.name,
        "accent" to snapshot.accentColorHex,
        "bg" to snapshot.bgColorHex,
        "surface" to snapshot.surfaceColorHex,
        "card" to snapshot.cardColorHex,
        "text" to snapshot.textColorHex,
        "preset" to snapshot.bgPreset.name,
        "font" to snapshot.fontStyle.name,
        "fontScale" to snapshot.fontScale.toDouble(),
        "radius" to snapshot.cornerRadiusDp,
        "cardRadius" to snapshot.cardCornerRadiusDp,
        "compact" to snapshot.compactMode,
        "layout" to snapshot.playerLayout.name,
        "nowPlayingMode" to snapshot.nowPlayingVisualMode.name,
        "vis" to snapshot.visualizerStyle.name,
        "seekbar" to snapshot.seekbarStyle.name,
        "lyricsPill" to snapshot.showPlayerLyricsPill,
        "keepScreenOn" to snapshot.keepScreenOnLyricsVideo,
        "mesh" to snapshot.meshGradientBg,
        "materialYou" to snapshot.materialYouDynamic,
        "haptics" to snapshot.hapticsEnabled,
        "homeWave" to snapshot.homeShowWave,
        "homeMixes" to snapshot.homeShowMixes,
        "homeRecent" to snapshot.homeShowRecent,
        "homeCharts" to snapshot.homeShowCharts,
        "logoShape" to snapshot.customLogoShape.name,
        "logoBorder" to snapshot.customLogoBorderWidthDp,
        "hideAi" to snapshot.hideAiTracks,
        "navStyle" to snapshot.navBarStyle.name,
        "miniStyle" to snapshot.miniPlayerStyle.name,
        "playStyle" to snapshot.playButtonStyle.name,
        "btnScale" to snapshot.playerButtonScale.toDouble(),
        "swipeRightNext" to snapshot.playerSwipeRightNext,
        "dockActions" to PlayerDockAction.serialize(snapshot.playerDockActions),
        "hudLayouts" to snapshot.hudLayouts.filterKeys { it in HudElements.allIds }.mapValues { (_, layout) ->
            linkedMapOf(
                "x" to layout.xFraction.toDouble(),
                "y" to layout.yFraction.toDouble(),
                "scale" to layout.scale.toDouble(),
                "alpha" to layout.alpha.toDouble(),
                "visible" to layout.visible
            )
        }
    )

    private fun snapshotFromMap(map: Map<String, Any?>): SavedUserThemeSnapshot {
        val style = map.enumValue("stylePreset", AppStylePreset.VIBEMUSIC)
        val background = map.enumValue("preset", style.bgPreset)
        val hud = when (val rawHud = map["hudLayouts"]) {
            null -> emptyMap()
            is Map<*, *> -> rawHud.entries.mapNotNull { (rawId, rawLayout) ->
                val id = rawId as? String ?: return@mapNotNull null
                if (id !in HudElements.allIds) return@mapNotNull null
                val layout = rawLayout.asStringMap()
                val defaults = HudElements.defaultLayouts.getValue(id)
                val parsed = HudElementLayout(
                    xFraction = layout.numberOr("x", defaults.xFraction.toDouble()).toFloat(),
                    yFraction = layout.numberOr("y", defaults.yFraction.toDouble()).toFloat(),
                    scale = layout.numberOr("scale", defaults.scale.toDouble()).toFloat(),
                    alpha = layout.numberOr("alpha", defaults.alpha.toDouble()).toFloat(),
                    visible = layout.booleanOr("visible", defaults.visible)
                )
                id to HudElements.clamp(parsed)
            }.toMap()
            else -> error("Некорректная раскладка HUD")
        }
        val dockActions = map.stringOr("dockActions", "")
            .split(",")
            .mapNotNull { token -> runCatching { PlayerDockAction.valueOf(token.trim()) }.getOrNull() }
            .distinct()
            .ifEmpty { PlayerDockAction.defaultDock }

        return SavedUserThemeSnapshot(
            stylePreset = style,
            accentColorHex = map.colorOr("accent", style.accentHex),
            bgColorHex = map.colorOr("bg", background.bgHex),
            surfaceColorHex = map.colorOr("surface", background.surfaceHex),
            cardColorHex = map.colorOr("card", background.cardHex),
            textColorHex = map.colorOr("text", style.textHex),
            bgPreset = background,
            fontStyle = map.enumValue("font", style.fontStyle),
            fontScale = map.numberOr("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.35f),
            cornerRadiusDp = map.intOr("radius", style.cornerRadiusDp).coerceIn(0, 28),
            cardCornerRadiusDp = map.intOr("cardRadius", style.cardCornerRadiusDp).coerceIn(0, 24),
            compactMode = map.booleanOr("compact", style.compact),
            playerLayout = map.enumValue("layout", style.playerLayout),
            nowPlayingVisualMode = map.enumValue("nowPlayingMode", NowPlayingVisualMode.COVER),
            visualizerStyle = map.enumValue("vis", style.visualizerStyle),
            seekbarStyle = map.enumValue("seekbar", style.seekbarStyle),
            showPlayerLyricsPill = map.booleanOr("lyricsPill", true),
            keepScreenOnLyricsVideo = map.booleanOr("keepScreenOn", true),
            homeShowWave = map.booleanOr("homeWave", true),
            homeShowMixes = map.booleanOr("homeMixes", true),
            homeShowRecent = map.booleanOr("homeRecent", true),
            homeShowCharts = map.booleanOr("homeCharts", true),
            meshGradientBg = map.booleanOr("mesh", style.meshGradient),
            materialYouDynamic = map.booleanOr("materialYou", false),
            hapticsEnabled = map.booleanOr("haptics", true),
            customLogoShape = map.enumValue("logoShape", LogoShape.CIRCLE),
            customLogoBorderWidthDp = map.intOr("logoBorder", 2).coerceIn(0, 6),
            hideAiTracks = map.booleanOr("hideAi", false),
            navBarStyle = map.enumValue("navStyle", style.navBarStyle),
            miniPlayerStyle = map.enumValue("miniStyle", style.miniPlayerStyle),
            playButtonStyle = map.enumValue("playStyle", style.playButtonStyle),
            playerButtonScale = map.numberOr("btnScale", 1.0).toFloat().coerceIn(0.75f, 1.35f),
            playerSwipeRightNext = map.booleanOr("swipeRightNext", true),
            playerDockActions = dockActions,
            hudLayouts = hud
        )
    }

    private fun normalizeStoredName(raw: String): String {
        val name = raw.trim().replace(Regex("\\s+"), " ")
        require(name.isNotEmpty() && name.length <= SavedUserThemePresetStore.MAX_NAME_LENGTH)
        require(name.none { it.isISOControl() })
        return name
    }

    private fun Any?.asLong(): Long {
        require(this is Number) { "Ожидалось число" }
        val value = toDouble()
        require(value.isFinite() && value % 1.0 == 0.0 && value >= Long.MIN_VALUE.toDouble() && value <= Long.MAX_VALUE.toDouble())
        return toLong()
    }

    private fun Any?.asStringMap(): Map<String, Any?> {
        val raw = this as? Map<*, *> ?: error("Ожидался JSON-объект")
        return raw.entries.associate { (key, value) ->
            (key as? String ?: error("Некорректный ключ JSON")) to value
        }
    }

    private fun Map<String, Any?>.requiredString(key: String): String =
        this[key] as? String ?: error("Не найдено поле " + key)

    private fun Map<String, Any?>.stringOr(key: String, default: String): String {
        val value = this[key] ?: return default
        return value as? String ?: error("Некорректное поле " + key)
    }

    private fun Map<String, Any?>.booleanOr(key: String, default: Boolean): Boolean {
        val value = this[key] ?: return default
        return value as? Boolean ?: error("Некорректное поле " + key)
    }

    private fun Map<String, Any?>.numberOr(key: String, default: Double): Double {
        val value = this[key] ?: return default
        require(value is Number) { "Некорректное поле " + key }
        val number = value.toDouble()
        require(number.isFinite()) { "Недопустимое число в поле " + key }
        return number
    }

    private fun Map<String, Any?>.intOr(key: String, default: Int): Int {
        val value = numberOr(key, default.toDouble())
        return value.toInt()
    }

    private fun Map<String, Any?>.colorOr(key: String, default: Long): Long {
        val value = this[key] ?: return default
        require(value is Number) { "Некорректный цвет " + key }
        val number = value.toDouble()
        require(number.isFinite() && number >= 0.0 && number <= 4294967295.0 && number % 1.0 == 0.0) {
            "Недопустимый цвет " + key
        }
        return number.toLong()
    }

    private inline fun <reified T : Enum<T>> Map<String, Any?>.enumValue(key: String, default: T): T {
        val raw = stringOr(key, "")
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }
}

/** Small bounded JSON reader/writer so this model and its tests do not depend on Android or networking. */
private object PresetJson {
    fun parse(raw: String, maxChars: Int = 1024 * 1024): Any? {
        require(raw.length <= maxChars) { "JSON слишком большой" }
        return Parser(raw).parse()
    }

    fun stringify(value: Any?): String = buildString { appendValue(value, 0) }

    private fun StringBuilder.appendValue(value: Any?, depth: Int) {
        require(depth <= 16) { "Слишком глубокий JSON" }
        when (value) {
            null -> append("null")
            is String -> appendString(value)
            is Boolean -> append(value)
            is Byte, is Short, is Int, is Long -> append(value.toString())
            is Float -> {
                require(value.isFinite())
                append(value.toString())
            }
            is Double -> {
                require(value.isFinite())
                append(value.toString())
            }
            is Map<*, *> -> {
                append('{')
                value.entries.forEachIndexed { index, entry ->
                    require(entry.key is String) { "Ключ JSON должен быть строкой" }
                    if (index > 0) append(',')
                    appendString(entry.key as String)
                    append(':')
                    appendValue(entry.value, depth + 1)
                }
                append('}')
            }
            is Iterable<*> -> {
                append('[')
                value.forEachIndexed { index, item ->
                    if (index > 0) append(',')
                    appendValue(item, depth + 1)
                }
                append(']')
            }
            else -> error("Неподдерживаемое значение JSON")
        }
    }

    private fun StringBuilder.appendString(value: String) {
        require(value.length <= 8192)
        append('"')
        value.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char.code < 0x20) {
                    append("\\u")
                    append(char.code.toString(16).padStart(4, '0'))
                } else append(char)
            }
        }
        append('"')
    }

    private class Parser(private val input: String) {
        private var position = 0
        private var valueCount = 0

        fun parse(): Any? {
            val result = parseValue(0)
            skipWhitespace()
            require(position == input.length) { "Лишние данные после JSON" }
            return result
        }

        private fun parseValue(depth: Int): Any? {
            require(depth <= 16) { "Слишком глубокий JSON" }
            valueCount++
            require(valueCount <= 65536) { "Слишком много значений JSON" }
            skipWhitespace()
            require(position < input.length) { "Неожиданный конец JSON" }
            return when (input[position]) {
                '{' -> parseObject(depth)
                '[' -> parseArray(depth)
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Некорректный JSON")
            }
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            position++
            skipWhitespace()
            val result = LinkedHashMap<String, Any?>()
            if (consume('}')) return result
            while (true) {
                skipWhitespace()
                require(position < input.length && input[position] == '"') { "Ожидался ключ JSON" }
                val key = parseString()
                require(!result.containsKey(key)) { "Повторяющийся ключ JSON" }
                skipWhitespace()
                require(consume(':')) { "Ожидалось двоеточие" }
                result[key] = parseValue(depth + 1)
                require(result.size <= 1024) { "Слишком много полей JSON" }
                skipWhitespace()
                if (consume('}')) return result
                require(consume(',')) { "Ожидалась запятая" }
            }
        }

        private fun parseArray(depth: Int): List<Any?> {
            position++
            skipWhitespace()
            val result = ArrayList<Any?>()
            if (consume(']')) return result
            while (true) {
                result.add(parseValue(depth + 1))
                require(result.size <= 1024) { "Слишком много элементов JSON" }
                skipWhitespace()
                if (consume(']')) return result
                require(consume(',')) { "Ожидалась запятая" }
            }
        }

        private fun parseString(): String {
            require(consume('"')) { "Ожидалась строка" }
            val result = StringBuilder()
            while (position < input.length) {
                val char = input[position++]
                when {
                    char == '"' -> return result.toString()
                    char == '\\' -> {
                        require(position < input.length) { "Незавершённая escape-последовательность" }
                        when (val escaped = input[position++]) {
                            '"' -> result.append('"')
                            '\\' -> result.append('\\')
                            '/' -> result.append('/')
                            'b' -> result.append('\b')
                            'f' -> result.append('\u000C')
                            'n' -> result.append('\n')
                            'r' -> result.append('\r')
                            't' -> result.append('\t')
                            'u' -> {
                                require(position + 4 <= input.length) { "Некорректный Unicode escape" }
                                val hex = input.substring(position, position + 4)
                                val code = hex.toIntOrNull(16) ?: error("Некорректный Unicode escape")
                                result.append(code.toChar())
                                position += 4
                            }
                            else -> error("Некорректная escape-последовательность: " + escaped)
                        }
                    }
                    char.code < 0x20 -> error("Управляющий символ в строке JSON")
                    else -> result.append(char)
                }
                require(result.length <= 8192) { "Строка JSON слишком длинная" }
            }
            error("Незакрытая строка JSON")
        }

        private fun parseNumber(): Number {
            val start = position
            consume('-')
            if (consume('0')) {
                require(position >= input.length || input[position] !in '0'..'9') { "Некорректное число" }
            } else {
                require(position < input.length && input[position] in '1'..'9') { "Некорректное число" }
                while (position < input.length && input[position] in '0'..'9') position++
            }
            var decimal = false
            if (consume('.')) {
                decimal = true
                require(position < input.length && input[position] in '0'..'9') { "Некорректное число" }
                while (position < input.length && input[position] in '0'..'9') position++
            }
            if (position < input.length && input[position] in "eE") {
                decimal = true
                position++
                if (position < input.length && input[position] in "+-") position++
                require(position < input.length && input[position] in '0'..'9') { "Некорректное число" }
                while (position < input.length && input[position] in '0'..'9') position++
            }
            val text = input.substring(start, position)
            if (!decimal) text.toLongOrNull()?.let { return it }
            val parsed = text.toDoubleOrNull() ?: error("Некорректное число")
            require(parsed.isFinite()) { "Недопустимое число" }
            return parsed
        }

        private fun parseLiteral(literal: String, value: Any?): Any? {
            require(input.regionMatches(position, literal, 0, literal.length)) { "Некорректный JSON" }
            position += literal.length
            return value
        }

        private fun skipWhitespace() {
            while (position < input.length && input[position] in charArrayOf(' ', '\n', '\r', '\t')) position++
        }

        private fun consume(char: Char): Boolean {
            if (position >= input.length || input[position] != char) return false
            position++
            return true
        }
    }
}
