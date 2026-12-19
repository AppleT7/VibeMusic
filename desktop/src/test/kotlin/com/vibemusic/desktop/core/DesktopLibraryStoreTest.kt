package com.vibemusic.desktop.core

import java.nio.file.Files

/**
 * A hardware- and network-independent check for the device-local collection store.
 * Executed by the Gradle collectionTest task.
 */
fun main() {
    val directory = Files.createTempDirectory("vibemusic-library-test")
    try {
        val file = directory.resolve("library.json").toFile()
        val store = DesktopLibraryStore(file)
        check(store.load() == DesktopLibraryData()) {
            "A missing collection file should load as an empty collection"
        }

        val track = DesktopTrackRecord(
            id = "provider:test-track-1",
            title = "Persistence regression track",
            artist = "VibeMusic test",
            album = "Collection test",
            durationMs = 180_000L,
            webpageUrl = "https://example.test/track/1",
            source = "test",
            provider = "itunes",
            providerTrackId = "123456"
        )
        val playlist = DesktopPlaylist(
            id = "playlist-regression",
            name = "Persistence regression",
            tracks = listOf(track),
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_100L
        )
        val expected = DesktopLibraryData(
            favorites = listOf(track),
            playlists = listOf(playlist),
            history = listOf(track)
        )

        store.save(expected)
        check(file.isFile) { "Saving the collection should create the JSON file" }
        check(store.load() == expected) {
            "Favourites, playlist order and history should survive a save/load round trip"
        }
        check(!directory.resolve("library.json.tmp").toFile().exists()) {
            "Successful atomic save should not leave a temporary file"
        }

        file.writeText("{ this is not valid JSON")
        check(store.load() == DesktopLibraryData()) {
            "A malformed collection file should fail safely to an empty collection"
        }
    } finally {
        directory.toFile().deleteRecursively()
    }
    println("DesktopLibraryStore persistence checks passed.")
}
