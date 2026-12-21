package com.vibemusic.desktop.core

fun main() {
    val spotify = DesktopSearchLibraryStyleMapper.from(ShellPreset.SPOTIFY)
    check(spotify.layout == DesktopSearchLibraryLayout.SPOTIFY_SQUARES && spotify.squareArtwork && spotify.compact)
    val soundCloud = DesktopSearchLibraryStyleMapper.from(ShellPreset.SOUNDCLOUD)
    check(soundCloud.layout == DesktopSearchLibraryLayout.SOUNDCLOUD_DENSE && soundCloud.waveAccent)
    val apple = DesktopSearchLibraryStyleMapper.from(ShellPreset.APPLE)
    check(apple.editorialHeader && apple.thinDividers)
    check(DesktopSearchLibraryStyleMapper.from(ShellPreset.YANDEX).bentoCards)
    check(DesktopSearchLibraryStyleMapper.from(ShellPreset.DEEZER).bentoCards)
    check(!DesktopSearchLibraryStyleMapper.from(ShellPreset.VIBEMUSIC).compact)
    println("DesktopSearchLibraryStyle checks passed.")
}
