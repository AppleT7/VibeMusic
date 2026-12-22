package com.vibemusic.desktop.core

import com.vibemusic.desktop.net.isTrustedGoogleOAuthCallback
import com.vibemusic.desktop.net.newGoogleOAuthCallbackRoute
import java.net.InetAddress
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files

/**
 * Hardware- and network-independent checks for Desktop local collection persistence
 * and the durable, account-scoped sync metadata.
 */
fun main() {
    // Desktop Google OAuth uses a fresh loopback callback path per attempt. It must
    // reject a guessed base path, a different nonce, and requests from non-loopback hosts.
    val callbackRoute = newGoogleOAuthCallbackRoute()
    val secondCallbackRoute = newGoogleOAuthCallbackRoute()
    check(callbackRoute.path.startsWith("/auth/callback/"))
    check(callbackRoute.path != secondCallbackRoute.path)
    check(callbackRoute.redirectUri == "http://127.0.0.1:43821${callbackRoute.path}")
    check(isTrustedGoogleOAuthCallback(
        InetAddress.getByName("127.0.0.1"), callbackRoute.path, callbackRoute.path
    ))
    check(!isTrustedGoogleOAuthCallback(
        InetAddress.getByName("127.0.0.1"), "/auth/callback", callbackRoute.path
    ))
    check(!isTrustedGoogleOAuthCallback(
        InetAddress.getByName("127.0.0.1"), secondCallbackRoute.path, callbackRoute.path
    ))
    check(!isTrustedGoogleOAuthCallback(
        InetAddress.getByName("192.0.2.1"), callbackRoute.path, callbackRoute.path
    ))

    // Public community plays are counted once per playback attempt, not on resume.
    val playGate = CommunityPlayCountGate()
    val communityId = "550e8400-e29b-41d4-a716-446655440000"
    check(!playGate.shouldCount(0L, "community", communityId))
    check(!playGate.shouldCount(1L, "youtube", communityId))
    check(!playGate.shouldCount(1L, "community", "not-a-uuid"))
    check(playGate.shouldCount(1L, "community", communityId))
    check(!playGate.shouldCount(1L, "community", communityId))
    check(playGate.shouldCount(2L, "community", communityId))
    check(!playGate.shouldCount(1L, "community", communityId)) // ignore stale callback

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

        val cloudYt = DesktopTrackRecord(
            id = "youtube:dQw4w9WgXcQ",
            title = "Cloud track",
            artist = "Artist",
            provider = "youtube",
            providerTrackId = "dQw4w9WgXcQ"
        )
        check(cloudYt.canReplay) {
            "A cloud-synced track with provider+providerTrackId should be replayable"
        }
        val legacyYtId = DesktopTrackRecord(
            id = "ytm:gDGF0SE0aVk@1797896529863@1797896752481",
            title = "Алмазы",
            artist = "5opka"
        )
        val derivedSnapshot = DesktopSyncTrackSnapshot.from(legacyYtId)
            ?: error("YouTube ID prefix with stacked timestamps should derive sync identity")
        check(derivedSnapshot.provider == "youtube" && derivedSnapshot.providerTrackId == "gDGF0SE0aVk") {
            "Derived YouTube sync snapshot should strip stacked @timestamps"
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
        val pendingFavorite = DesktopSyncMutation(
            entityType = "favorite",
            operation = "upsert",
            track = snapshot
        )
        val withPendingFavorite = expected.copy(
            syncStates = mapOf(
                userA to DesktopLibrarySyncState(userId = userA, queue = listOf(pendingFavorite))
            )
        )
        val deduplicatedBootstrap = DesktopLibrarySyncBootstrap.queueInitialSnapshot(
            withPendingFavorite, userA
        ).syncStates.getValue(userA)
        check(deduplicatedBootstrap.queue.count {
            it.entityType == "favorite" && it.operation == "upsert"
        } == 1) {
            "The initial snapshot must not duplicate a favourite already waiting in the account outbox"
        }
        check(DesktopLibrarySyncBootstrap.queueInitialSnapshot(expected, "not-a-user") == expected) {
            "A signed-out/invalid account must not bootstrap a cloud outbox"
        }

        val originalMembership = "550e8400-e29b-41d4-a716-446655440030"
        val remoteMembership = "550e8400-e29b-41d4-a716-446655440031"
        val localMembership = "550e8400-e29b-41d4-a716-446655440032"
        val originalEventId = "550e8400-e29b-41d4-a716-446655440033"
        val remoteEventId = "550e8400-e29b-41d4-a716-446655440034"
        val localEventId = "550e8400-e29b-41d4-a716-446655440035"
        val baseTrack = DesktopTrackRecord(
            id = "itunes:111", title = "Base", artist = "Artist",
            provider = "itunes", providerTrackId = "111",
            localPath = "/music/base.mp3"
        )
        val basePlaylist = DesktopPlaylist(
            id = "550e8400-e29b-41d4-a716-446655440036",
            name = "Base playlist",
            tracks = listOf(baseTrack.copy(membershipId = originalMembership, position = 0))
        )
        val baseline = DesktopLibraryData(
            favorites = listOf(baseTrack),
            playlists = listOf(basePlaylist),
            history = listOf(baseTrack.copy(
                id = "itunes:111@1000", eventId = originalEventId, playedAt = 1000
            ))
        )
        val localAdded = DesktopTrackRecord(
            id = "itunes:222", title = "Local addition", artist = "Artist",
            provider = "itunes", providerTrackId = "222",
            localPath = "/music/local-added.mp3"
        )
        val remoteAdded = DesktopTrackRecord(
            id = "itunes:333", title = "Remote addition", artist = "Artist",
            provider = "itunes", providerTrackId = "333"
        )
        val localHistory = localAdded.copy(
            id = "itunes:222@3000", eventId = localEventId, playedAt = 3000
        )
        val remoteHistory = remoteAdded.copy(
            id = "itunes:333@2000", eventId = remoteEventId, playedAt = 2000
        )
        val latestLocal = baseline.copy(
            favorites = listOf(localAdded),
            playlists = listOf(basePlaylist.copy(
                tracks = listOf(localAdded.copy(membershipId = localMembership, position = 2048))
            )),
            history = listOf(localHistory) + baseline.history
        )
        val syncedRemote = baseline.copy(
            favorites = listOf(baseTrack, remoteAdded),
            playlists = listOf(basePlaylist.copy(
                name = "Renamed in cloud",
                tracks = listOf(
                    baseTrack.copy(membershipId = originalMembership, position = 0),
                    remoteAdded.copy(membershipId = remoteMembership, position = 1024)
                )
            )),
            history = listOf(remoteHistory) + baseline.history
        )
        val merged = DesktopLibrarySyncMerge.merge(baseline, latestLocal, syncedRemote)
        check(merged.favorites.map { it.providerTrackId }.toSet() == setOf("222", "333")) {
            "A local favourite removal and addition must survive concurrent cloud updates"
        }
        check(merged.favorites.first { it.providerTrackId == "222" }.localPath == "/music/local-added.mp3") {
            "Local playback paths must survive the concurrent merge"
        }
        val mergedPlaylist = merged.playlists.single()
        check(mergedPlaylist.name == "Renamed in cloud") {
            "A remote playlist rename must survive when the local name was not edited"
        }
        check(mergedPlaylist.tracks.mapNotNull { it.membershipId }.toSet() ==
            setOf(remoteMembership, localMembership)
        ) { "Local membership removal/addition must merge with remote playlist additions" }
        check(merged.history.mapNotNull { it.eventId }.toSet() ==
            setOf(originalEventId, remoteEventId, localEventId)
        ) { "Remote and concurrent local history events must both be retained" }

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
    // Playback queue policy: manual navigation, shuffle, repeat-one and repeat-all.
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 0, currentIndex = -1, shuffle = false,
        repeatMode = DesktopRepeatMode.ALL, manual = true
    ) == null) { "An empty queue must not produce a next index" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 1, shuffle = false,
        repeatMode = DesktopRepeatMode.ONE, manual = false
    ) == 1) { "Repeat-one must replay the current track on natural completion" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 1, shuffle = false,
        repeatMode = DesktopRepeatMode.ONE, manual = true
    ) == 2) { "Manual Next must advance even when repeat-one is enabled" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 2, shuffle = false,
        repeatMode = DesktopRepeatMode.ALL, manual = true
    ) == 0) { "Repeat-all must wrap from the last track to the first" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 2, shuffle = false,
        repeatMode = DesktopRepeatMode.OFF, manual = true
    ) == null) { "Repeat-off must stop at the end of the queue" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 2, shuffle = false,
        repeatMode = DesktopRepeatMode.ONE, manual = true
    ) == 0) { "Manual Next at the last track should wrap in repeat-one mode" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 3, currentIndex = 1, shuffle = true,
        repeatMode = DesktopRepeatMode.OFF, manual = true, randomIndex = 1
    ) == 2) { "Shuffle must avoid selecting the current track when alternatives exist" }
    check(DesktopPlaybackQueuePolicy.nextIndex(
        queueSize = 1, currentIndex = 0, shuffle = true,
        repeatMode = DesktopRepeatMode.OFF, manual = false, randomIndex = 0
    ) == 0) { "A one-item shuffled queue should retain the sole item" }
    check(DesktopPlaybackQueuePolicy.previousIndex(
        queueSize = 3, currentIndex = 0, shuffle = false
    ) == 2) { "Previous should wrap to the last item" }
    check(DesktopPlaybackQueuePolicy.previousIndex(
        queueSize = 3, currentIndex = 1, shuffle = true, randomIndex = 1
    ) == 0) { "Shuffle previous should avoid selecting the current track" }

    // Deduplication: youtube and youtube_music with the same video ID collapse to 1 record
    val ytTrack = DesktopTrackRecord(
        id = "youtube:gDGF0SE0aVk",
        title = "Алмазы",
        artist = "5opka",
        source = "Облачная библиотека",
        provider = "youtube",
        providerTrackId = "gDGF0SE0aVk"
    )
    val ytmTrack = DesktopTrackRecord(
        id = "youtube_music:gDGF0SE0aVk",
        title = "Алмазы",
        artist = "5opka",
        source = "Облачная библиотека",
        provider = "youtube_music",
        providerTrackId = "gDGF0SE0aVk"
    )
    val dedupData = DesktopLibraryDeduplicator.deduplicate(
        DesktopLibraryData(
            favorites = listOf(ytTrack, ytmTrack),
            playlists = listOf(DesktopPlaylist(id = DesktopLibraryIds.newUuid(), name = "трек", tracks = listOf(ytTrack, ytmTrack)))
        )
    )
    check(dedupData.favorites.size == 1) { "Same YouTube ID from youtube and youtube_music must deduplicate in favorites" }
    check(dedupData.playlists.first().tracks.size == 1) { "Same YouTube ID must deduplicate in playlists" }

    // Enriching cloud track with local file by normalized title+artist preserves both localPath and provider metadata
    val tmpLocal = java.io.File.createTempFile("vm_dedup_", ".mp3").apply { deleteOnExit(); writeText("x") }
    val localMatch = LocalTrack(id = "local:abc", title = "Алмазы (Official Audio)", artist = "Пятёрка", album = "Альбом", durationMs = 123000L, path = tmpLocal.absolutePath)
    val enrichedData = DesktopLibraryDeduplicator.deduplicate(
        DesktopLibraryData(favorites = listOf(ytmTrack)),
        listOf(localMatch)
    )
    val mergedFav = enrichedData.favorites.first()
    check(mergedFav.localPath == tmpLocal.absolutePath) { "Cloud favorite should link matching local file path" }
    check(mergedFav.provider == "youtube_music" && mergedFav.providerTrackId == "gDGF0SE0aVk") { "Cloud favorite must keep provider identity" }

    // Generic-artist local track merges with artist-enriched cloud track when normalized title & duration match
    val cloudAfterDark = DesktopTrackRecord(
        id = "youtube_music:Cl5Vkd4N03Q",
        title = "After Dark",
        artist = "Mr.Kitty",
        durationMs = 259_147L,
        source = "Облачная библиотека",
        provider = "youtube_music",
        providerTrackId = "Cl5Vkd4N03Q"
    )
    val localAfterDark = DesktopTrackRecord(
        id = "local:after-dark",
        title = "After Dark",
        artist = "Неизвестный исполнитель",
        durationMs = 259_000L,
        localPath = tmpLocal.absolutePath,
        source = "Локальная библиотека"
    )
    val mergedGeneric = DesktopLibraryDeduplicator.deduplicate(
        DesktopLibraryData(favorites = listOf(cloudAfterDark, localAfterDark))
    )
    check(mergedGeneric.favorites.size == 1) { "Generic-artist local duplicate must merge with cloud track" }
    check(mergedGeneric.favorites.first().artist == "Mr.Kitty") { "Merged track must keep real cloud artist" }
    check(mergedGeneric.favorites.first().localPath == tmpLocal.absolutePath) { "Merged track must preserve localPath" }
    check(mergedGeneric.favorites.first().providerTrackId == "Cl5Vkd4N03Q") { "Merged track must keep provider ID" }

    // Unicode slash normalization (Blood ⧸⧸ Water vs Blood // Water)
    val cloudBlood = DesktopTrackRecord(
        id = "youtube_music:fI69eQnMIvo",
        title = "Blood // Water",
        artist = "grandson",
        durationMs = 216_721L,
        provider = "youtube_music",
        providerTrackId = "fI69eQnMIvo"
    )
    val localBlood = DesktopTrackRecord(
        id = "local:blood",
        title = "Blood ⧸⧸ Water",
        artist = "Неизвестный исполнитель",
        durationMs = 217_000L,
        localPath = tmpLocal.absolutePath
    )
    val mergedBlood = DesktopLibraryDeduplicator.deduplicate(
        DesktopLibraryData(favorites = listOf(localBlood, cloudBlood))
    )
    check(mergedBlood.favorites.size == 1) { "Unicode slash duplicate must merge into 1 record" }
    check(mergedBlood.favorites.first().artist == "grandson") { "Merged Blood // Water must keep grandson" }
    check(mergedBlood.favorites.first().title == "Blood // Water") { "Merged Blood // Water must keep clean title" }

    // Different duration songs with same title and generic artist must NOT merge
    val shortSameTitle = DesktopTrackRecord(id = "local:s1", title = "Intro", artist = "Неизвестный исполнитель", durationMs = 120_000L)
    val longSameTitle = DesktopTrackRecord(id = "local:s2", title = "Intro", artist = "Some Artist", durationMs = 240_000L)
    val nonMerged = DesktopLibraryDeduplicator.deduplicate(
        DesktopLibraryData(favorites = listOf(shortSameTitle, longSameTitle))
    )
    check(nonMerged.favorites.size == 2) { "Tracks with same title but very different durations must not merge" }

    // DesktopCatalogMatcher: strips (hitmo.net), matches OG Buda & ROSE/Bruno Mars, rejects unrelated tracks
    val match101 = com.vibemusic.desktop.net.DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "101 причина (hitmo.net)",
        trackArtist = "VILLIAN, OG Buda",
        trackDurationMs = 148_000L,
        candidates = listOf(
            com.vibemusic.desktop.net.DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "abcdefghijk",
                title = "101 причина",
                artist = "VILLIAN, OG Buda",
                durationMs = 149_000L
            ),
            com.vibemusic.desktop.net.DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "12345678901",
                title = "Другой трек",
                artist = "Random Artist",
                durationMs = 149_000L
            )
        )
    )
    check(match101?.providerTrackId == "abcdefghijk") { "Matcher must match VILLIAN, OG Buda - 101 причина (hitmo.net)" }

    val matchApt = com.vibemusic.desktop.net.DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "APT",
        trackArtist = "ROSE & Bruno Mars",
        trackDurationMs = 170_000L,
        candidates = listOf(
            com.vibemusic.desktop.net.DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "ekr2nIex040",
                title = "APT.",
                artist = "ROSÉ & Bruno Mars",
                durationMs = 169_800L
            ),
            com.vibemusic.desktop.net.DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube",
                providerTrackId = "slowed12345",
                title = "APT. (slowed + reverb)",
                artist = "ROSÉ & Bruno Mars",
                durationMs = 210_000L
            )
        )
    )
    check(matchApt?.providerTrackId == "ekr2nIex040") { "Matcher must prefer canonical APT. over slowed version" }

    val rejectUnrelated = com.vibemusic.desktop.net.DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Double Cup",
        trackArtist = "Неизвестный исполнитель",
        trackDurationMs = 160_000L,
        candidates = listOf(
            com.vibemusic.desktop.net.DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "zzzzzzzzzzz",
                title = "Completely Different Song",
                artist = "Someone Else",
                durationMs = 160_000L
            )
        )
    )
    check(rejectUnrelated == null) { "Matcher must reject unrelated candidates" }

    println("DesktopLibraryStore and sync metadata checks passed.")
}
