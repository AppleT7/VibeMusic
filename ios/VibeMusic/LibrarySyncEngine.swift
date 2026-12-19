import Foundation

struct VMSyncTrackSnapshot: Codable, Equatable {
    let provider: String
    let providerTrackId: String
    let title: String
    let artist: String
    let album: String
    let artworkUrl: String
    let durationMs: Double

    var identityKey: String { provider + "|" + providerTrackId }
    var localId: String {
        switch provider {
        case "itunes": return "itunes:" + providerTrackId
        case "apple_music": return "chart-am:" + providerTrackId
        case "community": return "community:" + providerTrackId
        default: return provider + ":" + providerTrackId
        }
    }

    static func from(_ track: VMTrack) -> VMSyncTrackSnapshot? {
        let provider = (track.provider ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let rawID = (track.providerTrackId ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let valid: Bool
        switch provider {
        case "itunes":
            valid = rawID.range(of: "^[1-9][0-9]*$", options: .regularExpression) != nil
        case "apple_music":
            valid = !rawID.isEmpty && rawID.count <= 512 &&
                rawID.range(of: "^[A-Za-z0-9._-]+$", options: .regularExpression) != nil
        case "youtube", "youtube_music":
            valid = rawID.range(of: "^[A-Za-z0-9_-]{11}$", options: .regularExpression) != nil
        case "community":
            valid = UUID(uuidString: rawID) != nil
        default:
            valid = false
        }
        guard valid else { return nil }
        return VMSyncTrackSnapshot(
            provider: provider,
            providerTrackId: provider == "community" ? rawID.lowercased() : rawID,
            title: String(track.title.trimmingCharacters(in: .whitespacesAndNewlines).prefix(300)),
            artist: String(track.artist.trimmingCharacters(in: .whitespacesAndNewlines).prefix(300)),
            album: String(track.album.trimmingCharacters(in: .whitespacesAndNewlines).prefix(300)),
            artworkUrl: Self.safeArtwork(track.artworkUrl),
            durationMs: min(max(track.durationMs, 0), 86_400_000)
        )
    }

    func makeTrack() -> VMTrack {
        VMTrack(
            id: localId,
            title: title.isEmpty ? "Без названия" : title,
            artist: artist.isEmpty ? "Неизвестный исполнитель" : artist,
            album: album,
            artworkUrl: artworkUrl,
            streamUrl: "",
            durationMs: durationMs,
            source: "Облачная библиотека",
            webpageUrl: "",
            isPreview: false,
            communityId: provider == "community" ? providerTrackId : nil,
            provider: provider,
            providerTrackId: providerTrackId
        )
    }

    private static func safeArtwork(_ raw: String) -> String {
        guard let url = URL(string: raw),
              url.scheme?.lowercased() == "https",
              url.host != nil,
              url.user == nil,
              url.password == nil else { return "" }
        return raw
    }
}

struct VMCollectionSyncMutation: Codable, Identifiable {
    var id: String = UUID().uuidString.lowercased()
    var entityType: String
    var operation: String
    var track: VMSyncTrackSnapshot? = nil
    var playlistId: String? = nil
    var playlistName: String? = nil
    var previousName: String? = nil
    var itemId: String? = nil
    var position: Int? = nil
    var eventId: String? = nil
    var playedAt: Date? = nil
    var attemptCount: Int = 0
    var lastError: String? = nil
}

struct VMCollectionSyncChange: Codable {
    var serverRevision: Int64
    var entityType: String
    var entityId: String
    var operation: String
    var payloadJson: String
}

struct VMCollectionSyncState: Codable {
    var userId: String
    var lastServerRevision: Int64 = 0
    var queue: [VMCollectionSyncMutation] = []
    var inbox: [VMCollectionSyncChange] = []
    var mappings: [String: String] = [:]
    var tracks: [String: VMSyncTrackSnapshot] = [:]
    var lastSyncAt: Date? = nil
    var skippedLocalOnly: Int = 0
    var initialSnapshotQueued: Bool? = nil
}

struct VMCollectionSyncOutcome {
    var pushed: Int
    var skippedLocalOnly: Int
    var pulled: Int
    var applied: Int
    var pending: Int
}

struct VMCollectionSyncResult {
    var favorites: [VMTrack]
    var playlists: [VMPlaylist]
    var history: [VMPlayHistoryEntry]
    var inboxThroughRevision: Int64?
    var outcome: VMCollectionSyncOutcome
}

@MainActor
final class LibrarySyncEngine {
    private let api: SupabaseService
    private let defaults = UserDefaults.standard
    private let maxInbox = 2_000
    private var activeQueueBaselines: [String: Set<String>] = [:]

    init(api: SupabaseService) {
        self.api = api
    }

    private func stateKey(_ userId: String) -> String {
        "vm.librarySync." + userId.lowercased()
    }

    private func loadState(_ userId: String) -> VMCollectionSyncState {
        guard let data = defaults.data(forKey: stateKey(userId)),
              let state = try? JSONDecoder().decode(VMCollectionSyncState.self, from: data),
              state.userId.lowercased() == userId.lowercased() else {
            return VMCollectionSyncState(userId: userId.lowercased())
        }
        return state
    }

    private func saveState(_ state: VMCollectionSyncState) {
        var merged = state
        if let baselineIDs = activeQueueBaselines[state.userId],
           let storedData = defaults.data(forKey: stateKey(state.userId)),
           let latest = try? JSONDecoder().decode(VMCollectionSyncState.self, from: storedData),
           latest.userId == state.userId {
            let currentIDs = Set(merged.queue.map { $0.id })
            let additionsDuringSync = latest.queue.filter {
                !baselineIDs.contains($0.id) && !currentIDs.contains($0.id)
            }
            merged.queue.append(contentsOf: additionsDuringSync)
        }
        guard let data = try? JSONEncoder().encode(merged) else { return }
        defaults.set(data, forKey: stateKey(state.userId))
    }

    func enqueue(_ mutations: [VMCollectionSyncMutation], userId: String?) {
        guard let userId, UUID(uuidString: userId) != nil else { return }
        var state = loadState(userId)
        let existing = Set(state.queue.map(\.id))
        let allowed = mutations.filter {
            UUID(uuidString: $0.id) != nil &&
                ["favorite", "playlist", "playlist_item", "history_event"].contains($0.entityType) &&
                ["upsert", "delete"].contains($0.operation)
        }.filter { !existing.contains($0.id) }
        guard !allowed.isEmpty else { return }
        // Do not discard pending user operations if a queue cap is reached.
        state.queue.append(contentsOf: allowed)
        saveState(state)
    }

    func pendingCount(userId: String?) -> Int {
        guard let userId, UUID(uuidString: userId) != nil else { return 0 }
        return loadState(userId).queue.count
    }

    // The inbox is acknowledged only after AppStore has persisted the resulting collection.
    // If the app exits before that point, the same changes remain available for replay.
    func acknowledgeAppliedInbox(userId: String, throughRevision: Int64) throws {
        guard UUID(uuidString: userId) != nil,
              api.session?.userId.lowercased() == userId.lowercased() else {
            throw vmError("Аккаунт изменился до подтверждения входящих изменений.")
        }
        var state = loadState(userId)
        let retainedInbox = state.inbox.filter { $0.serverRevision > throughRevision }
        guard retainedInbox.count != state.inbox.count else { return }
        state.inbox = retainedInbox

        let data: Data
        do {
            data = try JSONEncoder().encode(state)
        } catch {
            throw vmError("Не удалось сохранить состояние входящей очереди.")
        }
        defaults.set(data, forKey: stateKey(userId))
    }

    private func bootstrapOperationKey(_ mutation: VMCollectionSyncMutation) -> String? {
        let entityId: String?
        switch mutation.entityType {
        case "favorite":
            entityId = mutation.track?.identityKey
        case "playlist":
            entityId = mutation.playlistId?.lowercased()
        case "playlist_item":
            entityId = mutation.itemId?.lowercased()
        case "history_event":
            entityId = mutation.eventId?.lowercased()
        default:
            entityId = nil
        }
        guard let entityId, !entityId.isEmpty else { return nil }
        return mutation.entityType + "|" + mutation.operation + "|" + entityId
    }

    private func initialSnapshotMutations(
        favorites: [VMTrack], playlists: [VMPlaylist], history: [VMPlayHistoryEntry]
    ) -> [VMCollectionSyncMutation] {
        var mutations: [VMCollectionSyncMutation] = []
        favorites.forEach { track in
            guard let snapshot = VMSyncTrackSnapshot.from(track) else { return }
            mutations.append(VMCollectionSyncMutation(
                entityType: "favorite", operation: "upsert", track: snapshot
            ))
        }
        playlists.forEach { playlist in
            guard UUID(uuidString: playlist.id) != nil else { return }
            mutations.append(VMCollectionSyncMutation(
                entityType: "playlist", operation: "upsert",
                playlistId: playlist.id.lowercased(), playlistName: playlist.name
            ))
            playlist.tracks.forEach { track in
                guard let snapshot = VMSyncTrackSnapshot.from(track),
                      let membershipId = track.membershipId,
                      UUID(uuidString: membershipId) != nil else { return }
                mutations.append(VMCollectionSyncMutation(
                    entityType: "playlist_item", operation: "upsert", track: snapshot,
                    playlistId: playlist.id.lowercased(), playlistName: playlist.name,
                    itemId: membershipId.lowercased(), position: track.position ?? 0
                ))
            }
        }
        history.sorted { $0.playedAt > $1.playedAt }.prefix(100).forEach { entry in
            guard let snapshot = VMSyncTrackSnapshot.from(entry.track),
                  UUID(uuidString: entry.id) != nil else { return }
            mutations.append(VMCollectionSyncMutation(
                entityType: "history_event", operation: "upsert", track: snapshot,
                eventId: entry.id.lowercased(), playedAt: entry.playedAt
            ))
        }
        return mutations
    }

    func syncOnce(
        userId: String,
        favorites: [VMTrack],
        playlists: [VMPlaylist],
        history: [VMPlayHistoryEntry],
        pageSize: Int = 100,
        maxPages: Int = 10
    ) async throws -> VMCollectionSyncResult {
        guard UUID(uuidString: userId) != nil,
              api.session?.userId.lowercased() == userId.lowercased() else {
            throw vmError("Аккаунт изменился. Войдите снова и повторите синхронизацию.")
        }
        var state = loadState(userId)
        if state.initialSnapshotQueued != true {
            var queuedKeys = Set(state.queue.compactMap(bootstrapOperationKey))
            let snapshotMutations = initialSnapshotMutations(
                favorites: favorites, playlists: playlists, history: history
            ).filter { mutation in
                guard let key = bootstrapOperationKey(mutation) else { return false }
                return queuedKeys.insert(key).inserted
            }
            state.queue.append(contentsOf: snapshotMutations)
            state.initialSnapshotQueued = true
            saveState(state)
        }
        activeQueueBaselines[userId] = Set(state.queue.map { $0.id })
        defer { activeQueueBaselines.removeValue(forKey: userId) }
        var nextFavorites = favorites
        var nextPlaylists = playlists
        var nextHistory = history
        var pushed = 0
        var skipped = 0
        var pulled = 0
        var applied = try await applyInbox(
            userId: userId, state: &state,
            favorites: &nextFavorites, playlists: &nextPlaylists, history: &nextHistory
        )

        while !state.queue.isEmpty {
            try assertAccount(userId)
            var mutation = state.queue[0]
            do {
                let sent = try await pushOne(userId: userId, mutation: mutation, state: &state)
                if sent { pushed += 1 } else { skipped += 1; state.skippedLocalOnly += 1 }
                state.queue.removeFirst()
                saveState(state)
            } catch {
                mutation.attemptCount += 1
                mutation.lastError = String(error.localizedDescription.prefix(500))
                state.queue[0] = mutation
                saveState(state)
                throw error
            }
        }

        var appliedThroughRevision = state.inbox.map { $0.serverRevision }.max()
        for _ in 0..<max(1, min(maxPages, 20)) {
            let count = try await pullPage(userId: userId, state: &state, limit: max(1, min(pageSize, 500)))
            if count == 0 { break }
            pulled += count
            // Apply only newly pulled revisions; keep earlier inbox rows durable until AppStore acknowledges.
            _ = try await applyInbox(
                userId: userId, state: &state,
                favorites: &nextFavorites, playlists: &nextPlaylists, history: &nextHistory,
                afterRevision: appliedThroughRevision
            )
            appliedThroughRevision = state.inbox.map { $0.serverRevision }.max() ?? appliedThroughRevision
            applied += count
            if count < max(1, min(pageSize, 500)) { break }
        }
        state.lastSyncAt = Date()
        saveState(state)
        return VMCollectionSyncResult(
            favorites: nextFavorites,
            playlists: nextPlaylists,
            history: nextHistory,
            inboxThroughRevision: state.inbox.map { $0.serverRevision }.max(),
            outcome: VMCollectionSyncOutcome(
                pushed: pushed,
                skippedLocalOnly: skipped,
                pulled: pulled,
                applied: applied,
                pending: loadState(userId).queue.count
            )
        )
    }

    private func assertAccount(_ userId: String) throws {
        guard api.session?.userId.lowercased() == userId.lowercased() else {
            throw vmError("Аккаунт изменился во время синхронизации. Повторите операцию.")
        }
    }

    private func identityKey(_ snapshot: VMSyncTrackSnapshot) -> String {
        snapshot.provider + "|" + snapshot.providerTrackId
    }

    private func enc(_ value: String) -> String {
        var allowed = CharacterSet.alphanumerics
        allowed.insert(charactersIn: "-._~")
        return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
    }

    private func queryPath(
        _ table: String,
        select: String,
        filters: [String: String],
        extra: [String: String] = [:]
    ) -> String {
        var items: [(String, String)] = [("select", select)]
        items.append(contentsOf: filters.sorted { $0.key < $1.key })
        items.append(contentsOf: extra.sorted { $0.key < $1.key })
        let query = items.map { enc($0.0) + "=" + enc($0.1) }.joined(separator: "&")
        return "/rest/v1/" + table + "?" + query
    }

    private func rows(_ value: Any?) -> [[String: Any]] {
        value as? [[String: Any]] ?? []
    }

    private func getRows(
        _ table: String, select: String, filters: [String: String],
        extra: [String: String] = [:], userId: String
    ) async throws -> [[String: Any]] {
        try assertAccount(userId)
        let response = try await api.request(queryPath(table, select: select, filters: filters, extra: extra))
        guard let result = response as? [[String: Any]] else {
            if response == nil { return [] }
            throw vmError("Supabase вернул некорректный ответ для " + table)
        }
        return result
    }

    private func getOne(
        _ table: String, select: String, filters: [String: String], userId: String
    ) async throws -> [String: Any]? {
        let result = try await getRows(
            table, select: select, filters: filters, extra: ["limit": "1"], userId: userId
        )
        return result.first
    }

    private func post(_ table: String, body: [String: Any], userId: String) async throws -> [String: Any]? {
        try assertAccount(userId)
        let response = try await api.request(
            "/rest/v1/" + table, method: "POST", body: body, prefer: "return=representation"
        )
        return rows(response).first
    }

    private func patch(
        _ table: String, filters: [String: String], body: [String: Any], userId: String
    ) async throws -> [[String: Any]] {
        try assertAccount(userId)
        let response = try await api.request(
            queryPath(table, select: "*", filters: filters),
            method: "PATCH", body: body, prefer: "return=representation"
        )
        return rows(response)
    }

    private func isNull(_ value: Any?) -> Bool {
        value == nil || value is NSNull
    }

    private func dateString(_ date: Date) -> String {
        ISO8601DateFormatter().string(from: date)
    }

    private func parseDate(_ value: Any?) -> Date? {
        guard let string = value as? String else { return nil }
        return ISO8601DateFormatter().date(from: string)
    }

    private func findTrack(_ snapshot: VMSyncTrackSnapshot, userId: String) async throws -> [String: Any]? {
        try await getOne(
            "user_library_tracks",
            select: "id,provider,provider_track_id,deleted_at,server_revision",
            filters: [
                "user_id": "eq." + userId,
                "provider": "eq." + snapshot.provider,
                "provider_track_id": "eq." + snapshot.providerTrackId
            ],
            userId: userId
        )
    }

    private func ensureTrack(
        _ snapshot: VMSyncTrackSnapshot, userId: String, state: inout VMCollectionSyncState
    ) async throws -> [String: Any] {
        let key = identityKey(snapshot)
        var row: [String: Any]?
        if let mapped = state.mappings[key], UUID(uuidString: mapped) != nil {
            row = try await getOne(
                "user_library_tracks", select: "id,provider,provider_track_id,deleted_at,server_revision",
                filters: ["user_id": "eq." + userId, "id": "eq." + mapped], userId: userId
            )
            if let row = row,
               (row.str("provider") != snapshot.provider || row.str("provider_track_id") != snapshot.providerTrackId) {
                throw vmError("Несовпадение облачной привязки трека; удалённая запись сохранена.")
            }
        }
        if row == nil { row = try await findTrack(snapshot, userId: userId) }
        if row == nil {
            do {
                row = try await post("user_library_tracks", body: trackPayload(snapshot), userId: userId)
            } catch {
                if (error as NSError).code != 409 { throw error }
                row = try await findTrack(snapshot, userId: userId)
                if row == nil { throw error }
            }
        }
        guard let saved = row, let cloudId = saved.str("id").nilIfEmpty,
              UUID(uuidString: cloudId) != nil else {
            throw vmError("Supabase не вернул UUID облачного трека.")
        }
        guard isNull(saved["deleted_at"]) else {
            throw vmError("Трек удалён в облачной библиотеке; устаревшая запись заблокирована.")
        }
        state.mappings[key] = cloudId.lowercased()
        state.tracks[cloudId.lowercased()] = snapshot
        saveState(state)
        return saved
    }

    private func resolveTrack(
        _ snapshot: VMSyncTrackSnapshot, userId: String, state: inout VMCollectionSyncState
    ) async throws -> [String: Any]? {
        let key = identityKey(snapshot)
        if let mapped = state.mappings[key] {
            let row = try await getOne(
                "user_library_tracks", select: "id,provider,provider_track_id,deleted_at,server_revision",
                filters: ["user_id": "eq." + userId, "id": "eq." + mapped], userId: userId
            )
            if let row = row,
               row.str("provider") == snapshot.provider,
               row.str("provider_track_id") == snapshot.providerTrackId,
               isNull(row["deleted_at"]) { return row }
        }
        guard let row = try await findTrack(snapshot, userId: userId) else { return nil }
        if let id = row.str("id").nilIfEmpty {
            state.mappings[key] = id.lowercased()
            state.tracks[id.lowercased()] = snapshot
            saveState(state)
        }
        return row
    }

    private func trackPayload(_ snapshot: VMSyncTrackSnapshot) -> [String: Any] {
        [
            "provider": snapshot.provider,
            "provider_track_id": snapshot.providerTrackId,
            "title": snapshot.title,
            "artist": snapshot.artist,
            "album": snapshot.album,
            "artwork_url": snapshot.artworkUrl,
            "duration_ms": Int64(snapshot.durationMs)
        ]
    }

    private func pushOne(
        userId: String, mutation: VMCollectionSyncMutation,
        state: inout VMCollectionSyncState
    ) async throws -> Bool {
        switch mutation.entityType {
        case "favorite":
            guard let snapshot = mutation.track else { return false }
            if mutation.operation == "upsert" {
                let track = try await ensureTrack(snapshot, userId: userId, state: &state)
                let trackID = track.str("id")
                let filters = ["user_id": "eq." + userId, "track_id": "eq." + trackID]
                let existing = try await getOne(
                    "user_library_favorites", select: "track_id,deleted_at",
                    filters: filters, userId: userId
                )
                if existing == nil {
                    do {
                        _ = try await post("user_library_favorites", body: ["track_id": trackID], userId: userId)
                    } catch {
                        if (error as NSError).code != 409 { throw error }
                        let raced = try await getOne(
                            "user_library_favorites", select: "track_id,deleted_at",
                            filters: filters, userId: userId
                        )
                        if let raced = raced, !isNull(raced["deleted_at"]) {
                            _ = try await patch("user_library_favorites", filters: filters, body: ["deleted_at": NSNull()], userId: userId)
                        }
                    }
                } else if let existing = existing, !isNull(existing["deleted_at"]) {
                    _ = try await patch("user_library_favorites", filters: filters, body: ["deleted_at": NSNull()], userId: userId)
                }
                return true
            }
            guard let track = try await resolveTrack(snapshot, userId: userId, state: &state) else { return false }
            _ = try await patch(
                "user_library_favorites",
                filters: [
                    "user_id": "eq." + userId,
                    "track_id": "eq." + track.str("id"),
                    "deleted_at": "is.null"
                ],
                body: ["deleted_at": dateString(Date())],
                userId: userId
            )
            return true

        case "playlist":
            guard let playlistId = mutation.playlistId, UUID(uuidString: playlistId) != nil else { return false }
            let filters = ["user_id": "eq." + userId, "id": "eq." + playlistId]
            if mutation.operation == "delete" {
                if let row = try await getOne("user_library_playlists", select: "id,deleted_at", filters: filters, userId: userId),
                   isNull(row["deleted_at"]) {
                    _ = try await patch(
                        "user_library_playlists", filters: filters.merging(["deleted_at": "is.null"]) { _, rhs in rhs },
                        body: ["deleted_at": dateString(Date())], userId: userId
                    )
                }
                return true
            }
            try await ensurePlaylist(
                id: playlistId, name: mutation.playlistName ?? "",
                previousName: mutation.previousName, userId: userId
            )
            return true

        case "playlist_item":
            guard let snapshot = mutation.track,
                  let playlistId = mutation.playlistId, UUID(uuidString: playlistId) != nil,
                  let itemId = mutation.itemId, UUID(uuidString: itemId) != nil else { return false }
            if mutation.operation == "upsert" {
                let parent = try await getOne(
                    "user_library_playlists", select: "id,deleted_at",
                    filters: ["user_id": "eq." + userId, "id": "eq." + playlistId], userId: userId
                )
                guard let parent = parent, isNull(parent["deleted_at"]) else {
                    throw vmError("Плейлист удалён или ещё не создан в облаке.")
                }
                let track = try await ensureTrack(snapshot, userId: userId, state: &state)
                let filters = ["user_id": "eq." + userId, "id": "eq." + itemId]
                var row = try await getOne(
                    "user_library_playlist_items", select: "id,playlist_id,track_id,position,deleted_at",
                    filters: filters, userId: userId
                )
                if row == nil {
                    do {
                        _ = try await post("user_library_playlist_items", body: [
                            "id": itemId, "playlist_id": playlistId, "track_id": track.str("id"),
                            "position": mutation.position ?? 0
                        ], userId: userId)
                        row = try await getOne(
                            "user_library_playlist_items", select: "id,playlist_id,track_id,position,deleted_at",
                            filters: filters, userId: userId
                        )
                    } catch {
                        if (error as NSError).code != 409 { throw error }
                        row = try await getOne(
                            "user_library_playlist_items", select: "id,playlist_id,track_id,position,deleted_at",
                            filters: filters, userId: userId
                        )
                    }
                }
                if let row = row {
                    guard row.str("playlist_id") == playlistId, row.str("track_id") == track.str("id"),
                          isNull(row["deleted_at"]), row.int("position") == (mutation.position ?? 0) else {
                        throw vmError("Конфликт состава или порядка плейлиста; удалённая версия сохранена.")
                    }
                }
                return true
            }
            guard let track = try await resolveTrack(snapshot, userId: userId, state: &state) else { return false }
            let filters = [
                "user_id": "eq." + userId, "id": "eq." + itemId,
                "playlist_id": "eq." + playlistId, "track_id": "eq." + track.str("id")
            ]
            if let row = try await getOne(
                "user_library_playlist_items", select: "id,deleted_at", filters: filters, userId: userId
            ), isNull(row["deleted_at"]) {
                _ = try await patch(
                    "user_library_playlist_items", filters: filters.merging(["deleted_at": "is.null"]) { _, rhs in rhs },
                    body: ["deleted_at": dateString(Date())], userId: userId
                )
            }
            return true

        case "history_event":
            guard let snapshot = mutation.track,
                  let eventId = mutation.eventId, UUID(uuidString: eventId) != nil else { return false }
            if mutation.operation == "delete" {
                let filters = ["user_id": "eq." + userId, "id": "eq." + eventId]
                if let row = try await getOne("user_library_history", select: "id,deleted_at", filters: filters, userId: userId),
                   isNull(row["deleted_at"]) {
                    _ = try await patch(
                        "user_library_history", filters: filters.merging(["deleted_at": "is.null"]) { _, rhs in rhs },
                        body: ["deleted_at": dateString(Date())], userId: userId
                    )
                }
                return true
            }
            let track = try await ensureTrack(snapshot, userId: userId, state: &state)
            let playedAt = mutation.playedAt ?? Date()
            let body: [String: Any] = [
                "id": eventId, "track_id": track.str("id"), "played_at": dateString(playedAt),
                "listened_ms": 0, "completed": false
            ]
            do {
                _ = try await post("user_library_history", body: body, userId: userId)
            } catch {
                if (error as NSError).code != 409 { throw error }
                guard let row = try await getOne(
                    "user_library_history", select: "id,track_id,played_at,listened_ms,completed",
                    filters: ["user_id": "eq." + userId, "id": "eq." + eventId], userId: userId
                ), row.str("track_id") == track.str("id"),
                   parseDate(row["played_at"]) == playedAt,
                   row.int("listened_ms") == 0, !row.bool("completed") else {
                    throw vmError("UUID события истории уже используется другой записью.")
                }
            }
            return true

        default:
            throw vmError("Неподдерживаемый тип синхронизации iOS.")
        }
    }

    private func ensurePlaylist(
        id: String, name: String, previousName: String?, userId: String
    ) async throws {
        let filters = ["user_id": "eq." + userId, "id": "eq." + id]
        var row = try await getOne(
            "user_library_playlists", select: "id,name,deleted_at,server_revision",
            filters: filters, userId: userId
        )
        if row == nil {
            do {
                row = try await post("user_library_playlists", body: ["id": id, "name": String(name.prefix(80))], userId: userId)
            } catch {
                if (error as NSError).code != 409 { throw error }
                row = try await getOne(
                    "user_library_playlists", select: "id,name,deleted_at,server_revision",
                    filters: filters, userId: userId
                )
            }
        }
        guard let existing = row, existing.str("id") == id, isNull(existing["deleted_at"]) else {
            throw vmError("Плейлист удалён в облаке; устаревшая запись заблокирована.")
        }
        let desired = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(80))
        if existing.str("name") != desired {
            guard let previousName, existing.str("name") == previousName else {
                throw vmError("Имя плейлиста изменено на другом устройстве; удалённая версия сохранена.")
            }
            let patchFilters = filters.merging(["name": "eq." + previousName, "deleted_at": "is.null"]) { _, rhs in rhs }
            let changed = try await patch(
                "user_library_playlists", filters: patchFilters, body: ["name": desired], userId: userId
            ).first
            guard changed?.str("name") == desired else {
                throw vmError("Параллельное переименование плейлиста; удалённая версия сохранена.")
            }
        }
    }

    private func pullPage(
        userId: String, state: inout VMCollectionSyncState, limit: Int
    ) async throws -> Int {
        // Leave room for the incoming page; a full durable inbox is returned to AppStore
        // for persistence/acknowledgement instead of failing before it can be drained.
        let availableCapacity = maxInbox - state.inbox.count
        guard availableCapacity > 0 else { return 0 }
        let boundedLimit = max(1, min(limit, availableCapacity))
        let result = try await getRows(
            "user_library_changes",
            select: "server_revision,entity_type,entity_id,operation,payload,created_at",
            filters: ["user_id": "eq." + userId, "server_revision": "gt." + String(state.lastServerRevision)],
            extra: ["order": "server_revision.asc", "limit": String(boundedLimit)],
            userId: userId
        )
        var previous = state.lastServerRevision
        var page: [VMCollectionSyncChange] = []
        for row in result {
            let revision = Int64(row.int("server_revision"))
            guard revision > previous else { throw vmError("Нарушен порядок ревизий облачной библиотеки.") }
            let type = row.str("entity_type")
            guard ["track", "favorite", "playlist", "playlist_item", "history_event"].contains(type) else {
                throw vmError("Облако вернуло неизвестный тип изменения.")
            }
            let id = row.str("entity_id")
            guard UUID(uuidString: id) != nil else { throw vmError("Некорректный ID изменения.") }
            let operation = row.str("operation")
            guard operation == "upsert" || operation == "delete" else {
                throw vmError("Некорректная операция изменения.")
            }
            guard let payload = row["payload"], JSONSerialization.isValidJSONObject(payload),
                  let data = try? JSONSerialization.data(withJSONObject: payload),
                  let payloadObject = payload as? [String: Any],
                  payloadObject.str("user_id").lowercased() == userId.lowercased(),
                  let json = String(data: data, encoding: .utf8) else {
                throw vmError("Облачная запись принадлежит другому аккаунту или повреждена.")
            }
            page.append(VMCollectionSyncChange(
                serverRevision: revision, entityType: type, entityId: id,
                operation: operation, payloadJson: json
            ))
            previous = revision
        }
        guard !page.isEmpty else { return 0 }
        guard state.inbox.count + page.count <= maxInbox else {
            throw vmError("Входящая очередь переполнена; синхронизация остановлена для сохранения ожидающих изменений.")
        }
        state.inbox.append(contentsOf: page)
        state.lastServerRevision = previous
        saveState(state)
        return page.count
    }

    private func applyInbox(
        userId: String, state: inout VMCollectionSyncState,
        favorites: inout [VMTrack], playlists: inout [VMPlaylist],
        history: inout [VMPlayHistoryEntry],
        afterRevision: Int64? = nil
    ) async throws -> Int {
        let pending = state.inbox
            .filter { afterRevision == nil || $0.serverRevision > afterRevision! }
            .sorted { $0.serverRevision < $1.serverRevision }
        guard !pending.isEmpty else { return 0 }
        var nextFavorites = favorites
        var nextPlaylists = playlists
        var nextHistory = history
        var nextState = state
        for change in pending {
            guard let data = change.payloadJson.data(using: .utf8),
                  let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
                  payload.str("user_id").lowercased() == userId.lowercased() else {
                throw vmError("Повреждённая или чужая запись во входящей очереди.")
            }
            let deleted = change.operation == "delete" || !isNull(payload["deleted_at"])
            switch change.entityType {
            case "track":
                guard payload.str("id") == change.entityId else { throw vmError("ID трека не совпадает с change feed.") }
                if !deleted {
                    let snapshot = try snapshotFromPayload(payload)
                    nextState.tracks[change.entityId.lowercased()] = snapshot
                    nextState.mappings[identityKey(snapshot)] = change.entityId.lowercased()
                }
            case "favorite":
                let cloudTrackId = payload.str("track_id")
                guard cloudTrackId.lowercased() == change.entityId.lowercased(),
                      let snapshot = nextState.tracks[cloudTrackId.lowercased()] else {
                    throw vmError("Избранное ссылается на ещё не полученный трек.")
                }
                let remote = snapshot.makeTrack()
                if deleted {
                    nextFavorites.removeAll { identityKey($0) == identityKey(snapshot) }
                } else if let idx = nextFavorites.firstIndex(where: { identityKey($0) == identityKey(snapshot) }) {
                    nextFavorites[idx] = mergeRemote(remote, into: nextFavorites[idx])
                } else {
                    nextFavorites.insert(remote, at: 0)
                }
            case "playlist":
                let playlistId = payload.str("id")
                guard UUID(uuidString: playlistId) != nil, playlistId.lowercased() == change.entityId.lowercased() else {
                    throw vmError("Некорректный UUID плейлиста.")
                }
                if deleted {
                    nextPlaylists.removeAll { $0.id.lowercased() == playlistId.lowercased() }
                } else {
                    let name = String(payload.str("name").prefix(80))
                    if let idx = nextPlaylists.firstIndex(where: { $0.id.lowercased() == playlistId.lowercased() }) {
                        nextPlaylists[idx].name = name
                        nextPlaylists[idx].updatedAt = parseDate(payload["updated_at"]) ?? Date()
                    } else {
                        nextPlaylists.append(VMPlaylist(
                            id: playlistId.lowercased(), name: name, tracks: [],
                            createdAt: parseDate(payload["created_at"]) ?? Date(),
                            updatedAt: parseDate(payload["updated_at"]) ?? Date()
                        ))
                    }
                }
            case "playlist_item":
                let itemId = payload.str("id")
                let playlistId = payload.str("playlist_id")
                let cloudTrackId = payload.str("track_id")
                guard itemId.lowercased() == change.entityId.lowercased(),
                      UUID(uuidString: itemId) != nil,
                      UUID(uuidString: playlistId) != nil,
                      UUID(uuidString: cloudTrackId) != nil else {
                    throw vmError("Элемент плейлиста содержит некорректные идентификаторы.")
                }
                if deleted {
                    // A membership tombstone is already satisfied if its playlist was deleted.
                    if let idx = nextPlaylists.firstIndex(where: { $0.id.lowercased() == playlistId.lowercased() }) {
                        nextPlaylists[idx].tracks.removeAll { $0.membershipId?.lowercased() == itemId.lowercased() }
                    }
                } else {
                    guard let idx = nextPlaylists.firstIndex(where: { $0.id.lowercased() == playlistId.lowercased() }),
                          let snapshot = nextState.tracks[cloudTrackId.lowercased()] else {
                        throw vmError("Элемент плейлиста ссылается на отсутствующий плейлист или трек.")
                    }
                    let remote = snapshot.makeTrack()
                    let local = nextPlaylists[idx].tracks.first(where: { identityKey($0) == identityKey(snapshot) })
                        ?? nextFavorites.first(where: { identityKey($0) == identityKey(snapshot) })
                    var item = local.map { mergeRemote(remote, into: $0) } ?? remote
                    item.membershipId = itemId.lowercased()
                    item.position = payload.int("position")
                    if let existing = nextPlaylists[idx].tracks.firstIndex(where: {
                        $0.membershipId?.lowercased() == itemId.lowercased() || identityKey($0) == identityKey(snapshot)
                    }) {
                        nextPlaylists[idx].tracks[existing] = item
                    } else {
                        nextPlaylists[idx].tracks.append(item)
                    }
                    nextPlaylists[idx].tracks.sort { ($0.position ?? 0) < ($1.position ?? 0) }
                }
            case "history_event":
                let eventId = payload.str("id")
                let cloudTrackId = payload.str("track_id")
                guard eventId.lowercased() == change.entityId.lowercased(),
                      UUID(uuidString: eventId) != nil,
                      let snapshot = nextState.tracks[cloudTrackId.lowercased()] else {
                    throw vmError("Событие истории ссылается на отсутствующий трек.")
                }
                if deleted {
                    nextHistory.removeAll { $0.id.lowercased() == eventId.lowercased() }
                } else {
                    let remote = snapshot.makeTrack()
                    let local = nextFavorites.first(where: { identityKey($0) == identityKey(snapshot) })
                        ?? nextPlaylists.lazy.flatMap(\.tracks).first(where: { identityKey($0) == identityKey(snapshot) })
                    let played = parseDate(payload["played_at"]) ?? Date()
                    let track = local.map { mergeRemote(remote, into: $0) } ?? remote
                    let entry = VMPlayHistoryEntry(id: eventId.lowercased(), track: track, playedAt: played)
                    nextHistory.removeAll { $0.id.lowercased() == eventId.lowercased() }
                    nextHistory.insert(entry, at: 0)
                    if nextHistory.count > 100 { nextHistory = Array(nextHistory.prefix(100)) }
                }
            default:
                throw vmError("Неизвестный тип входящего изменения.")
            }
        }
        // Keep the durable inbox until AppStore confirms collection persistence.
        state = nextState
        favorites = nextFavorites
        playlists = nextPlaylists
        history = nextHistory
        saveState(state)
        return pending.count
    }

    private func snapshotFromPayload(_ payload: [String: Any]) throws -> VMSyncTrackSnapshot {
        let track = VMTrack(
            id: payload.str("provider_track_id"),
            title: payload.str("title"),
            artist: payload.str("artist"),
            album: payload.str("album"),
            artworkUrl: payload.str("artwork_url"),
            provider: payload.str("provider"),
            providerTrackId: payload.str("provider_track_id")
        )
        guard let snapshot = VMSyncTrackSnapshot.from(track) else {
            throw vmError("Облачный трек имеет неподдерживаемый provider ID.")
        }
        return snapshot
    }

    private func mergeRemote(_ remote: VMTrack, into local: VMTrack) -> VMTrack {
        var result = remote
        result.streamUrl = local.streamUrl
        result.webpageUrl = local.webpageUrl
        result.isPreview = local.isPreview
        result.source = local.source
        return result
    }

    private func identityKey(_ track: VMTrack) -> String {
        guard let snapshot = VMSyncTrackSnapshot.from(track) else { return track.id }
        return identityKey(snapshot)
    }

}


private extension String {
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
