package com.vibemusic.desktop.core

/** Общие правила оформления Поиска и Медиатеки для выбранного стиля приложения. */
enum class DesktopSearchLibraryLayout {
    VIBEMUSIC, SPOTIFY_SQUARES, APPLE_EDITORIAL, SOUNDCLOUD_DENSE, YANDEX_BENTO, DEEZER_BENTO
}

data class DesktopSearchLibraryStyle(
    val layout: DesktopSearchLibraryLayout,
    val pagePadding: Int,
    val cardRadius: Int,
    val rowRadius: Int,
    val searchRadius: Int,
    val rowVerticalPadding: Int,
    val compact: Boolean,
    val squareArtwork: Boolean,
    val editorialHeader: Boolean,
    val thinDividers: Boolean,
    val waveAccent: Boolean,
    val bentoCards: Boolean
)

object DesktopSearchLibraryStyleMapper {
    fun from(preset: ShellPreset): DesktopSearchLibraryStyle = when (preset) {
        ShellPreset.VIBEMUSIC -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.VIBEMUSIC, 22, 16, 14, 24, 8,
            compact = false, squareArtwork = false, editorialHeader = false,
            thinDividers = false, waveAccent = false, bentoCards = false
        )
        ShellPreset.SPOTIFY -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.SPOTIFY_SQUARES, 12, 10, 8, 12, 5,
            compact = true, squareArtwork = true, editorialHeader = false,
            thinDividers = false, waveAccent = false, bentoCards = false
        )
        ShellPreset.APPLE -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.APPLE_EDITORIAL, 18, 22, 16, 20, 10,
            compact = false, squareArtwork = false, editorialHeader = true,
            thinDividers = true, waveAccent = false, bentoCards = false
        )
        ShellPreset.SOUNDCLOUD -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.SOUNDCLOUD_DENSE, 12, 6, 6, 8, 5,
            compact = true, squareArtwork = false, editorialHeader = false,
            thinDividers = false, waveAccent = true, bentoCards = false
        )
        ShellPreset.YANDEX -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.YANDEX_BENTO, 16, 20, 18, 20, 9,
            compact = false, squareArtwork = false, editorialHeader = false,
            thinDividers = false, waveAccent = false, bentoCards = true
        )
        ShellPreset.DEEZER -> DesktopSearchLibraryStyle(
            DesktopSearchLibraryLayout.DEEZER_BENTO, 16, 20, 18, 20, 9,
            compact = false, squareArtwork = false, editorialHeader = false,
            thinDividers = false, waveAccent = false, bentoCards = true
        )
    }
}
