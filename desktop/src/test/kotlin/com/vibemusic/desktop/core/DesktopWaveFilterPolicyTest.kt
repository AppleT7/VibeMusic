package com.vibemusic.desktop.core

import kotlin.random.Random

fun main() {
    fun local(id: String, title: String, artist: String) =
        LocalTrack(id, "/music/$id.mp3", title, artist)
    fun record(id: String, title: String, artist: String, providerTrackId: String? = null) =
        DesktopTrackRecord(id, title, artist, provider = "youtube", providerTrackId = providerTrackId)
    fun online(id: String, title: String, artist: String, providerId: String? = null) =
        OnlineTrack(id, title, artist, providerTrackId = providerId)

    check(DesktopWaveFilterPolicy.normalizeCoreTitle("Night Drive (Official Audio)") == "night drive")
    check(DesktopWaveFilterPolicy.canonicalKey("Artist feat. Guest", "Song [Official Video]") == "artist|song")

    val liked = record("like-id", "Favorite Song", "Loved Artist", "remote-like")
    val playlistTrack = record("playlist-id", "Playlist Song", "Playlist Artist")
    val recent = record("history-id", "Recent Song", "Recent Artist")
    val collection = DesktopLibraryData(
        favorites = listOf(liked),
        playlists = listOf(DesktopPlaylist("p1", "List", tracks = listOf(playlistTrack))),
        history = listOf(recent)
    )
    val index = DesktopWaveFilterPolicy.buildIndex(
        library = listOf(local("local-1", "Local Song", "Local Artist")),
        collection = collection,
        dislikedKeys = DesktopWaveFilterPolicy.candidateKeys(online("disliked-id", "Not For Me", "Artist"))
    )
    check(DesktopWaveFilterPolicy.isExcluded(online("another-id", "Favorite Song (Official Audio)", "Loved Artist"), index, emptySet()))
    check(DesktopWaveFilterPolicy.isExcluded(online("another-id", "Something Else", "Someone", "remote-like"), index, emptySet()))
    check(DesktopWaveFilterPolicy.isExcluded(online("playlist-id", "Different Song", "Someone"), index, emptySet()))
    check(DesktopWaveFilterPolicy.isExcluded(online("different-id", "Recent Song", "Recent Artist"), index, emptySet()))
    check(DesktopWaveFilterPolicy.isExcluded(online("disliked-id", "Not For Me", "Artist"), index, emptySet()))
    check(!DesktopWaveFilterPolicy.isExcluded(online("fresh-id", "New Song", "New Artist"), index, emptySet()))

    val history = (1..250).map { "track-$it" }
    val trimmed = DesktopWaveFilterPolicy.trimHistory(history)
    check(trimmed.size == 200)
    check(trimmed.first() == "track-51" && trimmed.last() == "track-250")

    val seed = listOf(local("seed", "Blinding Lights", "The Weeknd"))
    val first = DesktopWaveFilterPolicy.buildQueries(
        seed, listOf(liked), DesktopWaveMood.SAD, DesktopWaveCharacter.MIX,
        DesktopWaveLanguage.FOREIGN, 0, Random(42)
    )
    val second = DesktopWaveFilterPolicy.buildQueries(
        seed, listOf(liked), DesktopWaveMood.SAD, DesktopWaveCharacter.MIX,
        DesktopWaveLanguage.FOREIGN, 1, Random(42)
    )
    check(first.isNotEmpty() && first.size <= 6)
    check(first.any { it.contains("The Weeknd", ignoreCase = true) })
    check(first != second)

    check(DesktopWaveFilterPolicy.isExcluded(
        online("ru-track", "New Song", "New Artist"), index, emptySet(), DesktopWaveLanguage.RUSSIAN
    ))
    check(DesktopWaveFilterPolicy.isExcluded(
        online("en-track", "Новая песня", "Исполнитель"), index, emptySet(), DesktopWaveLanguage.FOREIGN
    ))
    check(!DesktopWaveFilterPolicy.isExcluded(
        online("ru-track", "Новая песня", "Исполнитель"), index, emptySet(), DesktopWaveLanguage.RUSSIAN
    ))

    // Multi-artist collab splitting & session nonce rotation
    val collabSeed = listOf(local("c1", "XXL", "5opka, MellSher"))
    val s1 = DesktopWaveFilterPolicy.buildQueries(
        collabSeed, emptyList(), DesktopWaveMood.ANY, DesktopWaveCharacter.MIX,
        DesktopWaveLanguage.ALL, 0, Random(7), sessionNonce = 1
    )
    val s2 = DesktopWaveFilterPolicy.buildQueries(
        collabSeed, emptyList(), DesktopWaveMood.ANY, DesktopWaveCharacter.MIX,
        DesktopWaveLanguage.ALL, 0, Random(7), sessionNonce = 4
    )
    check(s1.any { it.contains("5opka") } || s1.any { it.contains("MellSher") })
    check(s1 != s2)

    println("DesktopWaveFilterPolicy checks passed.")
}
