package com.vibemusic.desktop.core

/** One search source option shown in the Desktop search screen. */
data class SearchProviderOption(val id: String, val label: String)

/**
 * Unified search sources shared by the search screen and discovery client.
 *
 * Android and the PWA expose a single YouTube source. The backend may still
 * return legacy "youtube_music" items, so both legacy ids normalize and match
 * under the single "youtube" source.
 */
object SearchProviders {
    const val ALL = "all"
    const val YOUTUBE = "youtube"
    const val SOUNDCLOUD = "soundcloud"
    const val ITUNES = "itunes"

    private const val LEGACY_YOUTUBE_MUSIC = "youtube_music"

    val options: List<SearchProviderOption> = listOf(
        SearchProviderOption(ALL, "Все источники"),
        SearchProviderOption(YOUTUBE, "YouTube"),
        SearchProviderOption(SOUNDCLOUD, "SoundCloud"),
        SearchProviderOption(ITUNES, "iTunes")
    )

    fun normalizeId(raw: String?): String {
        val value = raw.orEmpty()
            .trim()
            .lowercase()
            .replace('-', '_')
            .replace(' ', '_')
            .replace(Regex("_+"), "_")
        return when {
            value.isBlank() || value == ALL -> ALL
            value == YOUTUBE || value == LEGACY_YOUTUBE_MUSIC -> YOUTUBE
            else -> value
        }
    }

    fun canonicalId(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val normalized = normalizeId(trimmed)
        return if (normalized == ALL) trimmed.lowercase() else normalized
    }

    fun label(raw: String?): String {
        val id = normalizeId(raw)
        options.firstOrNull { it.id == id }?.let { return it.label }
        return raw?.trim().orEmpty().ifBlank { "Источник" }
    }

    fun matches(itemProvider: String?, selectedProvider: String?): Boolean {
        val selected = normalizeId(selectedProvider)
        if (selected == ALL) return true
        return normalizeId(itemProvider) == selected
    }

    fun isYouTube(raw: String?): Boolean = normalizeId(raw) == YOUTUBE

    fun displaySource(rawSource: String?, rawProvider: String?): String {
        if (isYouTube(rawProvider) || isYouTube(rawSource)) return label(YOUTUBE)
        val source = rawSource.orEmpty().trim()
        if (source.isNotBlank()) return source
        return label(rawProvider)
    }
}
