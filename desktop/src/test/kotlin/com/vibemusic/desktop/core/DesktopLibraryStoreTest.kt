package com.vibemusic.desktop.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files

/**
 * Hardware- and network-independent checks for Desktop local collection persistence
 * and the durable, account-scoped sync metadata.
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
            artworkSource = "https://images.example.test/cover.jpg",
            localPath = "/private/music/local-copy.mp3",
            webpageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            source = "test",
            provider = "itunes",
            providerTrackId = "123456",
            membershipId = "550e8400-e29b-41d4-a716-446655440010",
            position = 1024L
        )
        val playlist = DesktopPlaylist(
            id = "550e8400-e29b-41d4-a716-446655440011",
            name = "Persistence regression",
            tracks = listOf(track),
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_100L
        )
        val historyRecord = track.copy(
            eventId = "550e8400-e29b-41d4-a716-446655440012",
            playedAt = 1_700_000_000_200L
        )
        val expected = DesktopLibraryData(
            favorites = listOf(track),
            playlists = listOf(playlist),
            history = listOf(historyRecord)
        )

        store.save(expected)
        check(file.isFile) { "Saving the collection should create the JSON file" }
        check(store.load() == expected) {
            "Favourites, stable playlist/membership IDs and history events should survive save/load"
        }
        check(!directory.resolve("library.json.tmp").toFile().exists()) {
            "Successful atomic save should not leave a temporary file"
        }

        val snapshot = DesktopSyncTrackSnapshot.from(track)
            ?: error("A verified iTunes track should produce a sync snapshot")
        val wireJson = Json.encodeToString(DesktopSyncTrackSnapshot.serializer(), snapshot)
        check(!wireJson.contains("/private/music/local-copy.mp3")) {
            "Local paths must never enter the serialized sync snapshot"
        }
        check(!wireJson.contains("youtube.com/watch")) {
            "Webpage/playback URLs must never enter the serialized sync snapshot"
        }
        check(!wireJson.contains("streamUrl")) {
            "Temporary stream URL fields must never enter the serialized sync snapshot"
        }

        val localOnly = DesktopTrackRecord(
            id = "local:/private/music/local-file.mp3",
            title = "Local only",
            artist = "Local artist",
            localPath = "/private/music/local-file.mp3"
        )
        check(DesktopSyncTrackSnapshot.from(localOnly) == null) {
            "A local file without explicit provider identity must stay device-local"
        }

        val userA = "11111111-1111-4111-8111-111111111111"
        val userB = "22222222-2222-4222-8222-222222222222"
        val bootstrap = DesktopLibrarySyncBootstrap.queueInitialSnapshot(expected, userA)
        val bootstrapState = bootstrap.syncStates.getValue(userA)
        check(bootstrapState.initialSnapshotQueued) {
            "The first account sync should mark its local snapshot as queued"
        }
        check(bootstrapState.queue.map { it.entityType }.toSet() ==
            setOf("favorite", "playlist", "playlist_item", "history_event")
        ) { "Existing provider-backed favourites, playlists, memberships and history should be queued" }
        val bootstrapCount = bootstrapState.queue.size
        val repeatedBootstrap = DesktopLibrarySyncBootstrap.queueInitialSnapshot(bootstrap, userA)
        check(repeatedBootstrap.syncStates.getValue(userA).queue.size == bootstrapCount) {
            "The first-sync snapshot must not be queued twice"
        }
        val bootstrapWire = Json.encodeToString(
            DesktopLibrarySyncState.serializer(),
            bootstrapState
        )
        check(!bootstrapWire.contains("/private/music/local-copy.mp3")) {
            "The durable first-sync outbox must not contain local file paths"
        }
        check(DesktopLibrarySyncBootstrap.queueInitialSnapshot(expected, "not-a-user") == expected) {
            "A signed-out/invalid account must not bootstrap a cloud outbox"
        }

        val mutationA = DesktopSyncMutation(
            entityType = "favorite",
            operation = "upsert",
            track = snapshot
        )
        val dataA = DesktopLibrarySyncQueue.enqueue(expected, userA, listOf(mutationA))
        check(dataA.syncStates.keys == setOf(userA)) {
            "The outbox should be stored only under the authenticated account"
        }
        val mutationB = mutationA.copy(operationId = DesktopLibraryIds.newUuid())
        val dataBoth = DesktopLibrarySyncQueue.enqueue(dataA, userB, listOf(mutationB))
        check(dataBoth.syncStates.keys == setOf(userA, userB)) {
            "Two users must receive separate sync state entries"
        }
        check(dataBoth.syncStates.getValue(userA).queue.single().operationId == mutationA.operationId) {
            "Adding an operation for a second user must not modify the first user's queue"
        }

        val legacyFile = directory.resolve("legacy-library.json").toFile()
        val legacyStore = DesktopLibraryStore(legacyFile)
        val legacy = DesktopLibraryData(
            playlists = listOf(
                DesktopPlaylist(
                    id = "playlist:550e8400-e29b-41d4-a716-446655440020",
                    name = "Legacy playlist",
                    tracks = listOf(
                        DesktopTrackRecord(
                            id = "legacy-track",
                            title = "Legacy",
                            artist = "Artist"
                        )
                    )
                )
            ),
            history = listOf(
                DesktopTrackRecord(
                    id = "legacy-track@1700000000300",
                    title = "Legacy",
                    artist = "Artist"
                )
            )
        )
        legacyStore.save(legacy)
        val migrated = legacyStore.load()
        val migratedPlaylist = migrated.playlists.single()
        val playlistId = migratedPlaylist.id
        val membershipId = migratedPlaylist.tracks.single().membershipId
        val eventId = migrated.history.single().eventId
        check(DesktopLibraryIds.canonicalUuid(playlistId) != null) {
            "Legacy playlist IDs should be migrated to UUIDs"
        }
        check(DesktopLibraryIds.canonicalUuid(membershipId) != null) {
            "Legacy playlist memberships should receive stable UUIDs"
        }
        check(DesktopLibraryIds.canonicalUuid(eventId) != null) {
            "Legacy history rows should receive stable event UUIDs"
        }
        val reloaded = legacyStore.load()
        check(reloaded.playlists.single().id == playlistId &&
            reloaded.playlists.single().tracks.single().membershipId == membershipId &&
            reloaded.history.single().eventId == eventId
        ) { "Migrated UUIDs must remain stable after another process reload" }
        check(reloaded.history.single().playedAt == 1_700_000_000_300L) {
            "Legacy history timestamps should be recovered from their old event key"
        }

        file.writeText("{ this is not valid JSON")
        check(store.load() == DesktopLibraryData()) {
            "A malformed collection file should fail safely to an empty collection"
        }
    } finally {
        directory.toFile().deleteRecursively()
    }
    println("DesktopLibraryStore and sync metadata checks passed.")
}
