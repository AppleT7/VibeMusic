package com.vibemusic.desktop.core

fun main() {
    val presets = ShellPreset.entries.map(DesktopHomeLayoutPresets::forStylePreset)
    check(presets.map { it.encode() }.toSet().size == ShellPreset.entries.size)
    presets.forEach { config ->
        check(config.normalized().sectionOrder.size == 8)
        check(config.hiddenSections.isEmpty())
    }

    val spotify = DesktopHomeLayoutPresets.forStylePreset(ShellPreset.SPOTIFY)
    check(spotify.headerStyle == DesktopHomeHeaderStyle.SPOTIFY_PILLS)
    check(spotify.shortcutsStyle == DesktopHomeShortcutsStyle.SPOTIFY_GRID_2X3)
    check(spotify.cardsStyle == DesktopHomeCardsStyle.SPOTIFY_SQUARES)
    check(spotify.sectionOrder.first() == DesktopHomeSection.SHORTCUTS)

    val soundCloud = DesktopHomeLayoutPresets.forStylePreset(ShellPreset.SOUNDCLOUD)
    check(soundCloud.shortcutsStyle == DesktopHomeShortcutsStyle.SOUNDCLOUD_FEED)
    check(soundCloud.cardsStyle == DesktopHomeCardsStyle.SOUNDCLOUD_DENSE)

    val yandex = DesktopHomeLayoutPresets.forStylePreset(ShellPreset.YANDEX)
    check(yandex.waveStyle == DesktopHomeWaveStyle.YANDEX_HERO)
    check(yandex.sectionOrder.first() == DesktopHomeSection.WAVE)

    val apple = DesktopHomeLayoutPresets.forStylePreset(ShellPreset.APPLE)
    check(apple.headerStyle == DesktopHomeHeaderStyle.APPLE_EDITORIAL)
    check(apple.cardsStyle == DesktopHomeCardsStyle.APPLE_SHOWCASE)
    check(apple.sectionOrder.first() == DesktopHomeSection.MIXES)

    val deezer = DesktopHomeLayoutPresets.forStylePreset(ShellPreset.DEEZER)
    check(deezer.waveStyle == DesktopHomeWaveStyle.DEEZER_FLOW)

    val custom = DesktopHomeLayoutConfig(
        headerStyle = DesktopHomeHeaderStyle.APPLE_EDITORIAL,
        waveStyle = DesktopHomeWaveStyle.DEEZER_FLOW,
        sectionOrder = listOf(DesktopHomeSection.CHARTS, DesktopHomeSection.WAVE, DesktopHomeSection.WAVE),
        hiddenSections = setOf(DesktopHomeSection.RECENT)
    )
    val encoded = custom.encode()
    check(DesktopHomeLayoutConfig.decode(encoded) == custom.normalized())
    check(DesktopHomeLayoutConfig.decode("bad-layout", spotify) == spotify)
    val deduped = custom.normalized()
    check(deduped.sectionOrder.size == 8)
    check(deduped.sectionOrder.take(2) == listOf(DesktopHomeSection.CHARTS, DesktopHomeSection.WAVE))
    check(!deduped.isVisible(DesktopHomeSection.RECENT))
    check(deduped.withSectionVisible(DesktopHomeSection.RECENT, true).isVisible(DesktopHomeSection.RECENT))
    check(deduped.moveSectionDown(DesktopHomeSection.CHARTS).sectionOrder[1] == DesktopHomeSection.CHARTS)
    check(deduped.moveSectionUp(DesktopHomeSection.WAVE).sectionOrder.first() == DesktopHomeSection.WAVE)

    println("DesktopHomeLayoutConfig checks passed.")
}
