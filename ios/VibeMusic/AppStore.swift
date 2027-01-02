import AVFoundation
import Combine
import Foundation
import UIKit

private struct LRCLibSearchResult: Decodable {
    let trackName: String?
    let artistName: String?
    let syncedLyrics: String?
    let plainLyrics: String?
}

private enum LyricsLookupError: Error {
    case notFound
}

struct VMToast: Identifiable, Equatable {
    let id = UUID()
    let message: String
    let isError: Bool
}

struct VMAppUpdate: Identifiable {
    var id: String { version }
    let version: String
    let releaseNotes: String
    let releaseURL: URL
}

enum AuthStep: Equatable {
    case login
    case register
    case otp(email: String, mode: String)
}

@MainActor
final class AppStore: ObservableObject {
    let api: SupabaseService
    let player: PlayerService

    // Account
    @Published var isLoggedIn: Bool = false
    @Published var profile: VMProfile? = nil
    @Published var authStep: AuthStep? = nil
    @Published var authError: String = ""
    @Published var authBusy: Bool = false
    private var pendingUsername: String = ""
    private var pendingDisplayName: String = ""

    // Theme & preferences
    @Published var theme: VMTheme = VMTheme.fromPreset("VIBEMUSIC")
    @Published var favorites: Set<String> = []
    @Published var toast: VMToast? = nil
    @Published var availableAppUpdate: VMAppUpdate? = nil
    @Published var isCheckingAppUpdate: Bool = false
    @Published var appUpdateCheckMessage: String? = nil

    // Sleep timer is independent of the current track and can be changed or cancelled.
    @Published var sleepTimerMinutes: Int = 0
    @Published var sleepTimerRemainingSeconds: Int = 0
    @Published var sleepTimerStopAtEndOfTrack: Bool = false
    private var sleepTimerTask: Task<Void, Never>?

    // Cross-platform lyrics viewer backed by LRCLIB.
    @Published var showLyrics: Bool = false
    @Published var showEqualizer: Bool = false
    @Published var lyricsLoading: Bool = false
    @Published var lyricsText: String = ""
    @Published var lyricsError: String? = nil
    @Published var lyricsTrackTitle: String = ""
    @Published var lyricsTrackArtist: String = ""

    // Device-local collection. These records are never uploaded to the account.
    @Published var favoriteTracks: [VMTrack] = []
    @Published var playlists: [VMPlaylist] = []
    @Published var playHistory: [VMPlayHistoryEntry] = []
    // Imported audio is kept only in the app's local Application Support folder.
    // These records are deliberately separate from account-synced collection state.
    @Published var localAudioTracks: [VMTrack] = []
    @Published var librarySyncBusy: Bool = false
    @Published var librarySyncPending: Int = 0
    private var collectionRevision: Int = 0
    private var playerStateObserver: AnyCancellable?

    private var librarySyncEngine: LibrarySyncEngine { LibrarySyncEngine(api: api) }

    var legacyFavoriteCount: Int {
        favorites.subtracting(Set(favoriteTracks.map { $0.id })).count
    }

    private static func loadStored<T: Decodable>(_ type: T.Type, key: String) -> T? {
        guard let data = UserDefaults.standard.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }

    @discardableResult
    private func persistCollection(mutations: [VMCollectionSyncMutation] = []) -> Bool {
        let encoder = JSONEncoder()
        guard let favoriteData = try? encoder.encode(favoriteTracks),
              let playlistsData = try? encoder.encode(playlists),
              let historyData = try? encoder.encode(playHistory) else {
            return false
        }

        if let userId = api.session?.userId, !mutations.isEmpty {
            librarySyncEngine.enqueue(mutations, userId: userId)
            librarySyncPending = librarySyncEngine.pendingCount(userId: userId)
        }
        let defaults = UserDefaults.standard
        defaults.set(favoriteData, forKey: "vm.favoriteTracks")
        defaults.set(playlistsData, forKey: "vm.playlists")
        defaults.set(historyData, forKey: "vm.playHistory")
        defaults.set(Array(favorites).sorted(), forKey: "vm.favorites")
        collectionRevision += 1
        return true
    }

    private func favoriteMutation(_ track: VMTrack, operation: String) -> VMCollectionSyncMutation? {
        guard let snapshot = VMSyncTrackSnapshot.from(track) else { return nil }
        return VMCollectionSyncMutation(entityType: "favorite", operation: operation, track: snapshot)
    }

    private func playlistItemMutation(
        playlist: VMPlaylist, track: VMTrack, operation: String
    ) -> VMCollectionSyncMutation? {
        guard let snapshot = VMSyncTrackSnapshot.from(track),
              let membershipId = track.membershipId,
              UUID(uuidString: membershipId) != nil else { return nil }
        return VMCollectionSyncMutation(
            entityType: "playlist_item", operation: operation, track: snapshot,
            playlistId: playlist.id, playlistName: playlist.name,
            itemId: membershipId, position: track.position
        )
    }

    private func historyMutation(_ entry: VMPlayHistoryEntry, operation: String) -> VMCollectionSyncMutation? {
        guard let snapshot = VMSyncTrackSnapshot.from(entry.track),
              UUID(uuidString: entry.id) != nil else { return nil }
        return VMCollectionSyncMutation(
            entityType: "history_event", operation: operation, track: snapshot,
            eventId: entry.id, playedAt: entry.playedAt
        )
    }

    private func normalizeCollectionSyncIDs() {
        var changed = false
        for playlistIndex in playlists.indices {
            if UUID(uuidString: playlists[playlistIndex].id) != nil,
               playlists[playlistIndex].id != playlists[playlistIndex].id.lowercased() {
                playlists[playlistIndex].id = playlists[playlistIndex].id.lowercased()
                changed = true
            }
            for trackIndex in playlists[playlistIndex].tracks.indices {
                if let membershipId = playlists[playlistIndex].tracks[trackIndex].membershipId,
                   UUID(uuidString: membershipId) != nil {
                    let canonical = membershipId.lowercased()
                    if canonical != membershipId {
                        playlists[playlistIndex].tracks[trackIndex].membershipId = canonical
                        changed = true
                    }
                } else {
                    playlists[playlistIndex].tracks[trackIndex].membershipId = UUID().uuidString.lowercased()
                    changed = true
                }
                if playlists[playlistIndex].tracks[trackIndex].position == nil {
                    playlists[playlistIndex].tracks[trackIndex].position = trackIndex * 1024
                    changed = true
                }
            }
        }
        for index in playHistory.indices {
            if UUID(uuidString: playHistory[index].id) != nil {
                let canonical = playHistory[index].id.lowercased()
                if canonical != playHistory[index].id {
                    playHistory[index].id = canonical
                    changed = true
                }
            }
        }
        if changed { persistCollection() }
    }

    func syncLibrary() {
        guard let userId = api.session?.userId, api.isLoggedIn else {
            showAuth(.login)
            return
        }
        guard !librarySyncBusy else { return }
        librarySyncBusy = true
        let baselineRevision = collectionRevision
        let baselineFavorites = favoriteTracks
        let baselinePlaylists = playlists
        let baselineHistory = playHistory
        Task { @MainActor in
            do {
                let result = try await librarySyncEngine.syncOnce(
                    userId: userId,
                    favorites: baselineFavorites,
                    playlists: baselinePlaylists,
                    history: baselineHistory
                )
                guard api.session?.userId.lowercased() == userId.lowercased() else {
                    throw vmError("Аккаунт изменился во время синхронизации. Облачные изменения не применены к текущей библиотеке.")
                }
                let concurrentChanges = collectionRevision != baselineRevision
                if concurrentChanges {
                    let merged = mergeConcurrentCollectionChanges(
                        baselineFavorites: baselineFavorites,
                        baselinePlaylists: baselinePlaylists,
                        baselineHistory: baselineHistory,
                        localFavorites: favoriteTracks,
                        localPlaylists: playlists,
                        localHistory: playHistory,
                        remoteFavorites: result.favorites,
                        remotePlaylists: result.playlists,
                        remoteHistory: result.history
                    )
                    favoriteTracks = merged.favorites
                    playlists = merged.playlists
                    playHistory = merged.history
                } else {
                    favoriteTracks = result.favorites
                    playlists = result.playlists
                    playHistory = result.history
                }
                let baselineFavoriteIDs = Set(baselineFavorites.map { $0.id })
                let currentLocalFavoriteIDs = Set(favoriteTracks.map { $0.id })
                let removedDuringSync = baselineFavoriteIDs.subtracting(currentLocalFavoriteIDs)
                let legacyOrNewIDs = favorites.subtracting(baselineFavoriteIDs)
                favorites = Set(favoriteTracks.map { $0.id })
                    .union(legacyOrNewIDs)
                    .subtracting(removedDuringSync)
                guard persistCollection() else {
                    throw vmError("Не удалось сохранить библиотеку. Входящие облачные изменения оставлены в очереди для повторного применения.")
                }
                if let inboxThroughRevision = result.inboxThroughRevision {
                    try librarySyncEngine.acknowledgeAppliedInbox(
                        userId: userId, throughRevision: inboxThroughRevision
                    )
                }
                librarySyncPending = librarySyncEngine.pendingCount(userId: userId)
                showToast(
                    "Синхронизация: отправлено \(result.outcome.pushed), получено \(result.outcome.applied), без provider ID: \(result.outcome.skippedLocalOnly)"
                )
            } catch {
                librarySyncPending = librarySyncEngine.pendingCount(userId: userId)
                showToast(vmFriendlyError(error, fallback: "Не удалось синхронизировать библиотеку. Попробуйте позже."), isError: true)
            }
            librarySyncBusy = false
        }
    }

    private func mergeConcurrentCollectionChanges(
        baselineFavorites: [VMTrack], baselinePlaylists: [VMPlaylist], baselineHistory: [VMPlayHistoryEntry],
        localFavorites: [VMTrack], localPlaylists: [VMPlaylist], localHistory: [VMPlayHistoryEntry],
        remoteFavorites: [VMTrack], remotePlaylists: [VMPlaylist], remoteHistory: [VMPlayHistoryEntry]
    ) -> (favorites: [VMTrack], playlists: [VMPlaylist], history: [VMPlayHistoryEntry]) {
        let baselineFavoriteIDs = Set(baselineFavorites.map(\.id))
        let localFavoriteIDs = Set(localFavorites.map(\.id))
        let removedFavorites = baselineFavoriteIDs.subtracting(localFavoriteIDs)
        let addedFavorites = localFavorites.filter { !baselineFavoriteIDs.contains($0.id) }
        var mergedFavorites = remoteFavorites.filter { !removedFavorites.contains($0.id) }
        for track in addedFavorites.reversed() where !mergedFavorites.contains(where: { $0.id == track.id }) {
            mergedFavorites.insert(track, at: 0)
        }

        let baselineByID = Dictionary(uniqueKeysWithValues: baselinePlaylists.map { ($0.id, $0) })
        let localByID = Dictionary(uniqueKeysWithValues: localPlaylists.map { ($0.id, $0) })
        let removedPlaylistIDs = Set(baselineByID.keys).subtracting(Set(localByID.keys))
        var mergedPlaylists = remotePlaylists.filter { !removedPlaylistIDs.contains($0.id) }
        for local in localPlaylists {
            guard let baseline = baselineByID[local.id] else {
                if !mergedPlaylists.contains(where: { $0.id == local.id }) { mergedPlaylists.append(local) }
                continue
            }
            guard let remoteIndex = mergedPlaylists.firstIndex(where: { $0.id == local.id }) else {
                mergedPlaylists.append(local)
                continue
            }
            var merged = mergedPlaylists[remoteIndex]
            if local.name != baseline.name { merged.name = local.name }
            let baseMemberships = Dictionary(uniqueKeysWithValues: baseline.tracks.compactMap { track in
                track.membershipId.map { ($0, track) }
            })
            let localMemberships = Dictionary(uniqueKeysWithValues: local.tracks.compactMap { track in
                track.membershipId.map { ($0, track) }
            })
            let removed = Set(baseMemberships.keys).subtracting(Set(localMemberships.keys))
            merged.tracks.removeAll { track in
                guard let id = track.membershipId else { return false }
                return removed.contains(id)
            }
            for (id, track) in localMemberships where baseMemberships[id] == nil ||
                baseMemberships[id] != track {
                if let index = merged.tracks.firstIndex(where: { $0.membershipId == id }) {
                    merged.tracks[index] = track
                } else {
                    merged.tracks.append(track)
                }
            }
            merged.tracks.sort { ($0.position ?? 0) < ($1.position ?? 0) }
            mergedPlaylists[remoteIndex] = merged
        }

        let baselineHistoryIDs = Set(baselineHistory.map { $0.id })
        let localHistoryIDs = Set(localHistory.map { $0.id })
        let removedHistoryIDs = baselineHistoryIDs.subtracting(localHistoryIDs)
        let addedHistory = localHistory.filter { !baselineHistoryIDs.contains($0.id) }
        var mergedHistory = remoteHistory.filter { !removedHistoryIDs.contains($0.id) }
        for entry in addedHistory.reversed() where !mergedHistory.contains(where: { $0.id == entry.id }) {
            mergedHistory.insert(entry, at: 0)
        }
        return (mergedFavorites, mergedPlaylists, Array(mergedHistory.prefix(100)))
    }

    // Charts
    @Published var chartRegion: String = "Мир"
    @Published var chartPlatform: String = "all"
    @Published var chartItems: [VMTrack] = []
    @Published var chartsLoading: Bool = false
    @Published var chartsError: String = ""

    // Search
    @Published var selectedTab: Int = 0
    @Published var searchQuery: String = ""
    @Published var searchProvider: String = "all"
    @Published var searchSourceNotice: String = ""
    @Published var searchItems: [VMTrack] = []
    @Published var searchLoading: Bool = false
    @Published var searchError: String = ""
    @Published var searchPerformed: Bool = false
    @Published var recentSearches: [String] = []
    private var searchSeq = 0
    private let recentSearchesKey = "vm_recent_searches_v1"

    // Community
    @Published var communityItems: [CommunityTrack] = []
    @Published var communityLoading: Bool = false
    @Published var communityError: String = ""
    @Published var communityLoaded: Bool = false

    // Social
    @Published var friends: [FriendEdge] = []
    @Published var friendsLoading: Bool = false
    @Published var friendsError: String = ""
    @Published var friendsLoaded: Bool = false
    @Published var peopleQuery: String = ""
    @Published var peopleResults: [VMProfile] = []
    @Published var peopleSearching: Bool = false
    @Published var peopleSearched: Bool = false
    @Published var peopleError: String = ""
    @Published var activePeer: VMProfile? = nil
    @Published var messages: [ChatMessage] = []
    @Published var messagesLoading: Bool = false
    @Published var messagesError: String = ""
    private var chatTimer: Timer? = nil
    private var messagesSignature: String = ""

    init() {
        let api = SupabaseService.shared
        let player = PlayerService()
        self.api = api
        self.player = player
        playerStateObserver = player.objectWillChange.sink { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.objectWillChange.send()
            }
        }
        if let saved = UserDefaults.standard.string(forKey: "vm.theme"),
           let t = try? VMTheme.importVm(saved) {
            theme = t
        }
        let defaults = UserDefaults.standard
        if let favs = defaults.stringArray(forKey: "vm.favorites") { favorites = Set(favs) }
        favoriteTracks = Self.loadStored([VMTrack].self, key: "vm.favoriteTracks") ?? []
        playlists = Self.loadStored([VMPlaylist].self, key: "vm.playlists") ?? []
        playHistory = Self.loadStored([VMPlayHistoryEntry].self, key: "vm.playHistory") ?? []
        recentSearches = (UserDefaults.standard.stringArray(forKey: recentSearchesKey) ?? [])
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { $0.count >= 2 }
            .prefix(8)
            .map { String($0.prefix(80)) }
        let savedLocalTracks = Self.loadStored([VMTrack].self, key: "vm.localAudioTracks") ?? []
        localAudioTracks = savedLocalTracks.filter { track in
            guard let url = URL(string: track.streamUrl), url.isFileURL else { return false }
            return FileManager.default.fileExists(atPath: url.path)
        }
        if localAudioTracks.count != savedLocalTracks.count { persistLocalAudioTracks() }
        normalizeCollectionSyncIDs()
        librarySyncPending = librarySyncEngine.pendingCount(userId: api.session?.userId)
        favorites.formUnion(favoriteTracks.map { $0.id })
        isLoggedIn = api.isLoggedIn
        profile = api.cachedProfile
        player.onTrackChanged = { [weak self] track in
            guard let self = self, let track = track else { return }
            Task { @MainActor in
                await self.api.syncNowPlaying(title: track.title, artist: track.artist)
            }
        }
        player.onPlaybackStarted = { [weak self] track in
            Task { @MainActor in self?.recordPlayback(track) }
        }
        player.onGenuinePlaybackStarted = { [weak self] track in
            guard track.provider == "community",
                  let trackId = track.providerTrackId,
                  UUID(uuidString: trackId) != nil else { return }
            Task { @MainActor [weak self] in
                guard let self else { return }
                do {
                    try await self.api.incrementCommunityPlay(trackId: trackId)
                    if let index = self.communityItems.firstIndex(where: { $0.id == trackId }) {
                        self.communityItems[index].plays += 1
                    }
                } catch {
                    // Aggregate analytics must never interrupt audio playback.
                }
            }
        }
        player.onStopAtEndOfTrack = { [weak self] in
            guard let self, self.sleepTimerStopAtEndOfTrack else { return false }
            self.sleepTimerTask?.cancel()
            self.sleepTimerTask = nil
            self.sleepTimerStopAtEndOfTrack = false
            self.sleepTimerMinutes = 0
            self.sleepTimerRemainingSeconds = 0
            self.showToast("Таймер сна: остановлено в конце трека")
            return true
        }
        if isLoggedIn {
            Task { await restoreAuth() }
        }
        Task { await checkForAppUpdate() }
    }

    // MARK: App updates

    func checkForAppUpdate(showResult: Bool = false) async {
        guard !isCheckingAppUpdate else { return }
        isCheckingAppUpdate = true
        defer { isCheckingAppUpdate = false }

        do {
            var request = URLRequest(url: URL(string: "https://api.github.com/repos/AppleT7/VibeMusic/releases/latest")!)
            request.cachePolicy = .reloadIgnoringLocalCacheData
            request.timeoutInterval = 12
            request.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
            request.setValue("VibeMusic-iOS", forHTTPHeaderField: "User-Agent")

            let (data, response) = try await URLSession.shared.data(for: request)
            guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                throw URLError(.badServerResponse)
            }
            guard let release = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                throw URLError(.cannotParseResponse)
            }
            guard release["draft"] as? Bool != true, release["prerelease"] as? Bool != true else {
                throw URLError(.cannotParseResponse)
            }

            let tag = (release["tag_name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let latestVersion = tag.hasPrefix("v") ? String(tag.dropFirst()) : tag
            guard Self.isNewerAppVersion(latestVersion, than: AppConfig.appVersion) else {
                availableAppUpdate = nil
                appUpdateCheckMessage = "Установлена последняя версия VibeMusic."
                if showResult { showToast(appUpdateCheckMessage ?? "Обновлений нет") }
                return
            }

            let releaseNotes = (release["body"] as? String ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            availableAppUpdate = VMAppUpdate(
                version: latestVersion,
                releaseNotes: String(releaseNotes.prefix(1200)),
                releaseURL: AppConfig.latestReleaseURL
            )
            appUpdateCheckMessage = "Доступно обновление VibeMusic \(latestVersion)."
            if showResult { showToast(appUpdateCheckMessage ?? "Доступно обновление") }
        } catch {
            appUpdateCheckMessage = "Не удалось проверить обновления. Проверьте подключение к интернету."
            if showResult { showToast(appUpdateCheckMessage ?? "Ошибка проверки обновлений", isError: true) }
        }
    }

    private static func isNewerAppVersion(_ candidate: String, than current: String) -> Bool {
        func parts(_ value: String) -> [Int]? {
            var cleaned = value.trimmingCharacters(in: .whitespacesAndNewlines)
            if cleaned.hasPrefix("v") || cleaned.hasPrefix("V") {
                cleaned = String(cleaned.dropFirst())
            }
            let components = cleaned.split(separator: ".", omittingEmptySubsequences: false)
            guard (2...4).contains(components.count) else { return nil }
            var values: [Int] = []
            for component in components {
                guard !component.isEmpty, component.allSatisfy(\.isNumber), let num = Int(component), num >= 0 else {
                    return nil
                }
                values.append(num)
            }
            return values
        }

        guard let next = parts(candidate), let installed = parts(current) else { return false }
        let count = max(next.count, installed.count)
        for index in 0..<count {
            let a = index < next.count ? next[index] : 0
            let b = index < installed.count ? installed[index] : 0
            if a != b { return a > b }
        }
        return false
    }

    // MARK: Toast

    func showToast(_ message: String, isError: Bool = false) {
        let item = VMToast(message: message, isError: isError)
        toast = item
        Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 3_200_000_000)
            if self?.toast?.id == item.id { self?.toast = nil }
        }
    }

    // MARK: Auth

    func showAuth(_ step: AuthStep) {
        authError = ""
        authStep = step
    }

    func closeAuth() {
        authStep = nil
        authError = ""
    }

    func googleOAuthURL() -> URL? {
        do {
            authError = ""
            return try api.googleOAuthURL()
        } catch {
            authError = error.localizedDescription
            showToast(error.localizedDescription, isError: true)
            return nil
        }
    }

    func failGoogleOAuth(_ message: String) {
        let clean = message.trimmingCharacters(in: .whitespacesAndNewlines)
        let readable = clean.isEmpty ? "Не удалось выполнить вход через Google" : clean
        authError = readable
        showToast(readable, isError: true)
        if authStep == nil { authStep = .login }
    }

    func completeGoogleOAuth(code: String) async {
        authBusy = true
        authError = ""
        defer { authBusy = false }
        do {
            profile = try await api.completeGoogleOAuth(code: code)
            completeLogin()
        } catch {
            failGoogleOAuth(error.localizedDescription)
        }
    }


    func restoreAuth() async {
        guard api.isLoggedIn else {
            isLoggedIn = false
            return
        }
        isLoggedIn = true
        do {
            if let p = try await api.restoreProfile() {
                profile = p
                isLoggedIn = true
            }
        } catch {
            if profile == nil {
                api.clearSession()
                isLoggedIn = false
            }
        }
    }

    func login(email: String, password: String) async {
        authBusy = true
        authError = ""
        defer { authBusy = false }
        do {
            try await api.login(email: email, password: password)
            let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
            authStep = .otp(email: cleanEmail, mode: "login")
            showToast("Код подтверждения отправлен на \(cleanEmail)")
        } catch {
            authError = error.localizedDescription
        }
    }

    func register(email: String, password: String, username: String, displayName: String) async {
        authBusy = true
        authError = ""
        defer { authBusy = false }
        do {
            let needsOtp = try await api.signUp(email: email, password: password, username: username, displayName: displayName)
            let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
            pendingUsername = username
            pendingDisplayName = displayName
            if needsOtp {
                authStep = .otp(email: cleanEmail, mode: "signup")
                showToast("Код подтверждения отправлен на \(cleanEmail)")
            } else {
                completeLogin()
            }
        } catch {
            authError = error.localizedDescription
        }
    }

    func verifyOtp(email: String, code: String, mode: String) async {
        authBusy = true
        authError = ""
        defer { authBusy = false }
        do {
            let p = try await api.verifyOtp(
                email: email, code: code, mode: mode,
                username: mode == "signup" ? pendingUsername : "",
                displayName: mode == "signup" ? pendingDisplayName : ""
            )
            profile = p
            completeLogin()
        } catch {
            authError = error.localizedDescription
        }
    }

    func resendOtp(email: String, isSignup: Bool) async {
        do {
            try await api.resendOtp(email: email, isSignup: isSignup)
            showToast("Код отправлен повторно на \(email)")
        } catch {
            authError = error.localizedDescription
            showToast(error.localizedDescription, isError: true)
        }
    }

    private func completeLogin() {
        isLoggedIn = api.isLoggedIn
        authStep = nil
        authError = ""
        pendingUsername = ""
        pendingDisplayName = ""
        resetSocial()
        showToast("Добро пожаловать, \(profile?.displayName ?? "")! ID: \(profile?.publicId ?? "VM-...")")
        Task { await loadFriends() }
    }

    func logout() async {
        await api.logout()
        isLoggedIn = false
        profile = nil
        resetSocial()
        showToast("Вы вышли из аккаунта")
    }

    func deleteAccount() async {
        do {
            try await api.deleteAccount()
            isLoggedIn = false
            profile = nil
            resetSocial()
            showToast("Аккаунт удалён")
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func updateProfile(username: String, displayName: String, bio: String, shareListening: Bool, avatarData: Data?, avatarExt: String) async throws {
        if let data = avatarData, !data.isEmpty {
            profile = try await api.uploadAvatar(data: data, ext: avatarExt)
        }
        let p = try await api.updateProfile(
            username: username, displayName: displayName, bio: bio, shareListening: shareListening
        )
        profile = p
        showToast("Профиль сохранён")
    }

    func vmuCard() -> String {
        var obj: [String: Any] = ["v": 2]
        if let p = profile, isLoggedIn {
            obj["id"] = p.id
            obj["publicId"] = p.publicId
            obj["username"] = p.username
            obj["displayName"] = p.displayName
            obj["bio"] = p.bio
            if !p.avatarUrl.isEmpty { obj["avatarUrl"] = p.avatarUrl }
        } else {
            obj["id"] = "local_guest"
            obj["username"] = "vibemusic_guest"
            obj["displayName"] = "Гость VibeMusic"
            obj["bio"] = ""
        }
        guard let data = try? JSONSerialization.data(withJSONObject: obj),
              let json = String(data: data, encoding: .utf8) else { return "" }
        return "VMU:" + vmBase64Encode(json)
    }

    func copyToPasteboard(_ text: String, label: String = "Скопировано") {
        UIPasteboard.general.string = text
        showToast(label)
    }



    // MARK: Charts & search

    func loadCharts(region: String? = nil, platform: String? = nil) async {
        if let region = region { chartRegion = region }
        if let platform = platform { chartPlatform = platform }
        let requestedRegion = chartRegion
        let requestedPlatform = chartPlatform
        chartsLoading = true
        chartsError = ""
        do {
            let items = try await MusicDiscoveryAPI.charts(region: requestedRegion, platform: requestedPlatform)
            guard requestedRegion == chartRegion && requestedPlatform == chartPlatform else { return }
            chartItems = items
            chartsLoading = false
        } catch {
            guard requestedRegion == chartRegion && requestedPlatform == chartPlatform else { return }
            if requestedPlatform == "all" || requestedPlatform == "apple" {
                do {
                    let fallback = try await ITunesAPI.fetchChart(regionLabel: requestedRegion)
                    guard requestedRegion == chartRegion && requestedPlatform == chartPlatform else { return }
                    chartItems = fallback
                    chartsError = "Мульти-чарты временно недоступны; показан резервный чарт Apple Music."
                } catch {
                    chartsError = vmFriendlyError(error, fallback: "Не удалось загрузить чарт. Проверьте интернет и повторите.")
                }
            } else {
                chartsError = vmFriendlyError(error, fallback: "Источник чартов временно недоступен. Попробуйте позже.")
            }
            chartsLoading = false
        }
    }

    func recordRecentSearch(_ raw: String) {
        let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .prefix(80)
        let normalized = String(clean)
        guard normalized.count >= 2 else { return }
        var next = recentSearches.filter { $0.caseInsensitiveCompare(normalized) != .orderedSame }
        next.insert(normalized, at: 0)
        recentSearches = Array(next.prefix(8))
        UserDefaults.standard.set(recentSearches, forKey: recentSearchesKey)
    }

    func clearRecentSearches() {
        recentSearches = []
        UserDefaults.standard.removeObject(forKey: recentSearchesKey)
    }

    func runSearch() async {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        searchSeq += 1
        let seq = searchSeq
        if q.isEmpty {
            searchItems = []
            searchError = ""
            searchSourceNotice = ""
            searchLoading = false
            searchPerformed = false
            return
        }
        recordRecentSearch(q)
        searchPerformed = true
        searchLoading = true
        searchError = ""
        searchSourceNotice = ""
        do {
            let items = try await MusicDiscoveryAPI.search(query: q, provider: searchProvider)
            guard seq == searchSeq else { return }
            searchItems = items
            searchLoading = false
        } catch {
            guard seq == searchSeq else { return }
            if searchProvider == "all" || searchProvider == "itunes" {
                do {
                    let fallback = try await ITunesAPI.search(term: q)
                    guard seq == searchSeq else { return }
                    searchItems = fallback
                    searchSourceNotice = "Мульти-поиск временно недоступен; показан резервный каталог iTunes."
                    searchLoading = false
                } catch {
                    searchItems = []
                    searchLoading = false
                    searchError = vmFriendlyError(error, fallback: "Не удалось выполнить поиск. Проверьте интернет и повторите.")
                }
            } else {
                searchItems = []
                searchLoading = false
                searchError = vmFriendlyError(error, fallback: "Источник поиска временно недоступен. Попробуйте другой источник.")
            }
        }
    }

    func downloadTrack(_ track: VMTrack) {
        guard track.canDownload == true,
              let raw = track.downloadUrl,
              let url = URL(string: raw),
              url.scheme == "https" else {
            showToast("Источник не разрешил скачивание этого трека", isError: true)
            return
        }
        Task {
            do {
                let (temporaryURL, response) = try await URLSession.shared.download(from: url)
                if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    throw vmError("Не удалось скачать трек. Попробуйте позже.")
                }
                let allowed = Set(["mp3", "m4a", "aac", "wav", "aif", "aiff", "caf", "flac"])
                let responseExtension = response.suggestedFilename?
                    .split(separator: ".").last.map(String.init)?.lowercased()
                let urlExtension = url.pathExtension.lowercased()
                let mime = response.mimeType?.lowercased() ?? ""
                let mimeExtension: String
                switch mime {
                case "audio/mpeg", "audio/mp3": mimeExtension = "mp3"
                case "audio/mp4", "audio/x-m4a": mimeExtension = "m4a"
                case "audio/aac": mimeExtension = "aac"
                case "audio/wav", "audio/x-wav", "audio/wave": mimeExtension = "wav"
                case "audio/aiff", "audio/x-aiff": mimeExtension = "aiff"
                case "audio/flac", "audio/x-flac": mimeExtension = "flac"
                default: mimeExtension = ""
                }
                let ext = [responseExtension, urlExtension, mimeExtension]
                    .compactMap { $0 }
                    .first(where: { allowed.contains($0) }) ?? ""
                guard !ext.isEmpty else { throw vmError("Источник вернул неизвестный или неподдерживаемый аудиоформат") }
                let values = try temporaryURL.resourceValues(forKeys: [.fileSizeKey])
                guard (values.fileSize ?? 0) > 0, (values.fileSize ?? 0) <= 500 * 1024 * 1024 else {
                    throw vmError("Файл пустой или превышает 500 МБ")
                }
                let directory = try localAudioDirectory()
                let localId = UUID().uuidString.lowercased()
                let destination = directory.appendingPathComponent(localId + "." + ext)
                try FileManager.default.copyItem(at: temporaryURL, to: destination)
                let downloaded = VMTrack(
                    id: "local-file:" + localId,
                    title: track.title,
                    artist: track.artist,
                    album: track.album,
                    artworkUrl: track.artworkUrl,
                    streamUrl: destination.absoluteString,
                    durationMs: track.durationMs,
                    source: "Скачано из SoundCloud",
                    webpageUrl: track.webpageUrl,
                    isPreview: false
                )
                localAudioTracks.insert(downloaded, at: 0)
                persistLocalAudioTracks()
                showToast("Сохранено в «Моя музыка»")
            } catch {
                showToast(error.localizedDescription, isError: true)
            }
        }
    }

    private func localAudioDirectory() throws -> URL {
        let support = try FileManager.default.url(
            for: .applicationSupportDirectory,
            in: .userDomainMask,
            appropriateFor: nil,
            create: true
        )
        let directory = support
            .appendingPathComponent("VibeMusic", isDirectory: true)
            .appendingPathComponent("ImportedAudio", isDirectory: true)
        try FileManager.default.createDirectory(
            at: directory,
            withIntermediateDirectories: true,
            attributes: nil
        )
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        var mutableDirectory = directory
        try? mutableDirectory.setResourceValues(values)
        return directory
    }

    private func persistLocalAudioTracks() {
        guard let data = try? JSONEncoder().encode(localAudioTracks) else { return }
        UserDefaults.standard.set(data, forKey: "vm.localAudioTracks")
    }

    /// Copies selected files into this app's sandbox. Audio bytes and file URLs
    /// are never sent through the collection-sync outbox.
    @discardableResult
    func importLocalAudioFiles(_ urls: [URL]) async -> Int {
        let supportedExtensions: Set<String> = ["mp3", "m4a", "aac", "wav", "aif", "aiff", "caf", "flac"]
        var imported: [VMTrack] = []
        var failures = 0

        for source in urls {
            let hasScopedAccess = source.startAccessingSecurityScopedResource()
            defer {
                if hasScopedAccess { source.stopAccessingSecurityScopedResource() }
            }

            let fileExtension = source.pathExtension.lowercased()
            guard supportedExtensions.contains(fileExtension) else {
                failures += 1
                continue
            }
            let fileSize = (try? source.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
            guard fileSize > 0, fileSize <= 500 * 1024 * 1024 else {
                failures += 1
                continue
            }

            do {
                let folder = try localAudioDirectory()
                let destination = folder.appendingPathComponent(
                    UUID().uuidString.lowercased() + "." + fileExtension,
                    isDirectory: false
                )
                try FileManager.default.copyItem(at: source, to: destination)

                let asset = AVURLAsset(url: destination)
                let mediaDuration = try? await asset.load(.duration)
                let seconds = mediaDuration?.seconds ?? 0
                let durationMs = seconds.isFinite && seconds > 0 ? seconds * 1000 : 0

                let filename = source.deletingPathExtension().lastPathComponent
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                let pieces = filename.components(separatedBy: " - ")
                let artist = pieces.count > 1 ? pieces[0] : "Локальный файл"
                let title = pieces.count > 1
                    ? pieces.dropFirst().joined(separator: " - ")
                    : filename

                imported.append(VMTrack(
                    id: "local-file:" + UUID().uuidString.lowercased(),
                    title: title.isEmpty ? "Без названия" : title,
                    artist: artist.isEmpty ? "Локальный файл" : artist,
                    album: "",
                    artworkUrl: "",
                    streamUrl: destination.absoluteString,
                    durationMs: durationMs,
                    source: "Файл на устройстве",
                    webpageUrl: "",
                    isPreview: false,
                    provider: nil,
                    providerTrackId: nil
                ))
            } catch {
                failures += 1
            }
        }

        guard !imported.isEmpty else {
            showToast(
                failures > 0 ? "Не удалось импортировать файлы. Поддерживаются MP3, M4A, AAC, WAV, AIFF и CAF до 500 МБ." : "Файлы не выбраны",
                isError: failures > 0
            )
            return 0
        }

        localAudioTracks.insert(contentsOf: imported, at: 0)
        persistLocalAudioTracks()
        let suffix = failures > 0 ? "; ошибок: \(failures)" : ""
        showToast("Импортировано файлов: \(imported.count)\(suffix)")
        return imported.count
    }

    func removeLocalAudioFile(id: String) {
        guard let index = localAudioTracks.firstIndex(where: { $0.id == id }) else { return }
        let track = localAudioTracks[index]
        localAudioTracks.remove(at: index)

        if let url = URL(string: track.streamUrl), url.isFileURL,
           let folder = try? localAudioDirectory(),
           url.standardizedFileURL.path.hasPrefix(folder.standardizedFileURL.path + "/") {
            player.removeTrackFromQueue(id: id)
            try? FileManager.default.removeItem(at: url)
        }

        // Remove local-only references from the visible collection too. The
        // resulting persistCollection call has no sync mutations: this file
        // never had a provider ID and is not part of cloud library sync.
        favorites.remove(id)
        favoriteTracks.removeAll { $0.id == id }
        for playlistIndex in playlists.indices {
            playlists[playlistIndex].tracks.removeAll { $0.id == id }
        }
        playHistory.removeAll { $0.track.id == id }
        _ = persistCollection()
        persistLocalAudioTracks()
        showToast("Локальный файл удалён")
    }

    func openSource(_ track: VMTrack) {
        guard let url = URL(string: track.webpageUrl),
              ["http", "https"].contains(url.scheme?.lowercased() ?? "") else {
            showToast("Ссылка источника недоступна", isError: true)
            return
        }
        UIApplication.shared.open(url)
    }

    func playTracks(_ tracks: [VMTrack], at index: Int = 0) {
        guard !tracks.isEmpty else { return }
        let idx = min(max(0, index), tracks.count - 1)
        let selected = tracks[idx]
        if let cur = player.current, cur.id == selected.id {
            player.togglePlay()
            return
        }
        if selected.streamUrl.isEmpty,
           let url = URL(string: selected.webpageUrl),
           ["http", "https"].contains(url.scheme?.lowercased() ?? "") {
            UIApplication.shared.open(url)
            showToast("Открываю трек на исходной площадке")
            return
        }
        player.playQueue(tracks, startAt: idx)
    }

    func isCurrent(_ trackId: String) -> Bool {
        player.current?.id == trackId
    }

    func toggleFavorite() {
        guard let cur = player.current else { return }
        let wasFavorite = favorites.contains(cur.id)
        if wasFavorite {
            favorites.remove(cur.id)
            favoriteTracks.removeAll { $0.id == cur.id }
            showToast("Удалено из избранного")
        } else {
            favorites.insert(cur.id)
            favoriteTracks.removeAll { $0.id == cur.id }
            favoriteTracks.insert(cur, at: 0)
            if favoriteTracks.count > 500 { favoriteTracks = Array(favoriteTracks.prefix(500)) }
            showToast("Добавлено в избранное")
        }
        persistCollection(mutations: [favoriteMutation(cur, operation: wasFavorite ? "delete" : "upsert")].compactMap { $0 })
    }

    func removeFavorite(trackID: String) {
        let removed = favoriteTracks.first { $0.id == trackID }
        favorites.remove(trackID)
        favoriteTracks.removeAll { $0.id == trackID }
        let mutations = removed.flatMap { favoriteMutation($0, operation: "delete") }.map { [$0] } ?? []
        persistCollection(mutations: mutations)
    }

    @discardableResult
    func createPlaylist(name: String) -> Bool {
        let cleanName = String(name.trimmingCharacters(in: .whitespacesAndNewlines).prefix(60))
        guard !cleanName.isEmpty, playlists.count < 50 else { return false }
        let now = Date()
        let playlist = VMPlaylist(id: UUID().uuidString.lowercased(), name: cleanName, tracks: [], createdAt: now, updatedAt: now)
        playlists.append(playlist)
        persistCollection(mutations: [
            VMCollectionSyncMutation(entityType: "playlist", operation: "upsert", playlistId: playlist.id, playlistName: playlist.name)
        ])
        return true
    }

    func deletePlaylist(id: String) {
        guard let playlist = playlists.first(where: { $0.id == id }) else { return }
        let itemMutations = playlist.tracks.compactMap {
            playlistItemMutation(playlist: playlist, track: $0, operation: "delete")
        }
        playlists.removeAll { $0.id == id }
        persistCollection(mutations: itemMutations + [
            VMCollectionSyncMutation(entityType: "playlist", operation: "delete", playlistId: playlist.id, playlistName: playlist.name)
        ])
    }

    @discardableResult
    func addCurrentTrack(to playlistID: String) -> Bool {
        guard let current = player.current,
              let index = playlists.firstIndex(where: { $0.id == playlistID }),
              playlists[index].tracks.count < 500,
              !playlists[index].tracks.contains(where: { $0.id == current.id }) else { return false }
        let position = playlists[index].tracks.count * 1024
        var item = current
        item.membershipId = UUID().uuidString.lowercased()
        item.position = position
        playlists[index].tracks.append(item)
        playlists[index].updatedAt = Date()
        let playlist = playlists[index]
        let mutation = playlistItemMutation(playlist: playlist, track: item, operation: "upsert")
        persistCollection(mutations: mutation.map { [$0] } ?? [])
        return true
    }

    @discardableResult
    func addTracks(_ tracks: [VMTrack], to playlistID: String) -> Int {
        guard let index = playlists.firstIndex(where: { $0.id == playlistID }) else { return 0 }
        var existingIDs = Set(playlists[index].tracks.map(\.id))
        var mutations: [VMCollectionSyncMutation] = []
        var added = 0
        for track in tracks {
            if playlists[index].tracks.count >= 500 { break }
            if existingIDs.contains(track.id) { continue }
            var item = track
            item.membershipId = UUID().uuidString.lowercased()
            item.position = playlists[index].tracks.count * 1024
            playlists[index].tracks.append(item)
            existingIDs.insert(track.id)
            if let mutation = playlistItemMutation(playlist: playlists[index], track: item, operation: "upsert") {
                mutations.append(mutation)
            }
            added += 1
        }
        if added > 0 {
            playlists[index].updatedAt = Date()
            persistCollection(mutations: mutations)
        }
        return added
    }

    func removeTrack(trackID: String, from playlistID: String) {
        guard let index = playlists.firstIndex(where: { $0.id == playlistID }),
              let removed = playlists[index].tracks.first(where: { $0.id == trackID }) else { return }
        let playlist = playlists[index]
        playlists[index].tracks.removeAll { $0.id == trackID }
        playlists[index].updatedAt = Date()
        let mutation = playlistItemMutation(playlist: playlist, track: removed, operation: "delete")
        persistCollection(mutations: mutation.map { [$0] } ?? [])
    }

    func clearPlayHistory() {
        let mutations = playHistory.compactMap { historyMutation($0, operation: "delete") }
        playHistory = []
        persistCollection(mutations: mutations)
    }

    private func recordPlayback(_ track: VMTrack) {
        let now = Date()
        if let latest = playHistory.first,
           latest.track.id == track.id,
           now.timeIntervalSince(latest.playedAt) >= 0,
           now.timeIntervalSince(latest.playedAt) < 60 { return }
        playHistory.removeAll {
            $0.track.id == track.id && now.timeIntervalSince($0.playedAt) >= 0 && now.timeIntervalSince($0.playedAt) < 60
        }
        let entry = VMPlayHistoryEntry(id: UUID().uuidString.lowercased(), track: track, playedAt: now)
        playHistory.insert(entry, at: 0)
        if playHistory.count > 100 { playHistory = Array(playHistory.prefix(100)) }
        let mutation = historyMutation(entry, operation: "upsert")
        persistCollection(mutations: mutation.map { [$0] } ?? [])
    }

    // MARK: Community

    func loadCommunity() async {
        communityLoading = true
        communityError = ""
        do {
            communityItems = try await api.fetchCommunity()
            communityLoaded = true
            communityLoading = false
        } catch {
            communityLoading = false
            communityLoaded = true
            communityError = error.localizedDescription
        }
    }

    func playCommunity(at index: Int) {
        let tracks = communityItems.map { $0.asTrack() }
        guard index >= 0, index < tracks.count else { return }
        playTracks(tracks, at: index)
    }

    func publishCommunity(
        title: String, artist: String, genre: String, description: String, socialLink: String,
        audioData: Data, audioExt: String, audioMime: String,
        coverData: Data?, coverExt: String, coverMime: String, durationMs: Double
    ) async throws {
        try await api.publishTrack(
            title: title, artist: artist, genre: genre, description: description, socialLink: socialLink,
            audioData: audioData, audioExt: audioExt, audioMime: audioMime,
            coverData: coverData, coverExt: coverExt, coverMime: coverMime, durationMs: durationMs
        )
        showToast("Трек отправлен на модерацию")
        await loadCommunity()
    }

    func reportCommunity(trackId: String, reason: String) async throws {
        try await api.reportTrack(trackId: trackId, reason: reason)
        showToast("Жалоба отправлена")
    }

    // MARK: Social / friends / chat

    private func resetSocial() {
        chatTimer?.invalidate()
        chatTimer = nil
        friends = []
        friendsLoading = false
        friendsError = ""
        friendsLoaded = false
        peopleResults = []
        peopleSearched = false
        peopleError = ""
        activePeer = nil
        messages = []
        messagesLoading = false
        messagesError = ""
        messagesSignature = ""
    }

    func loadFriends() async {
        guard isLoggedIn else {
            friends = []
            return
        }
        friendsLoading = friends.isEmpty
        friendsError = ""
        do {
            friends = try await api.fetchFriends()
            friendsLoaded = true
            friendsLoading = false
        } catch {
            friendsLoading = false
            friendsLoaded = true
            friendsError = error.localizedDescription
        }
    }

    func searchPeople() async {
        guard isLoggedIn else {
            showAuth(.login)
            return
        }
        let q = peopleQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        peopleSearched = true
        peopleError = ""
        peopleSearching = true
        do {
            peopleResults = try await api.searchPeople(q)
            peopleSearching = false
        } catch {
            peopleResults = []
            peopleSearching = false
            peopleError = error.localizedDescription
        }
    }

    func addFriend(_ peerId: String) async {
        do {
            try await api.sendFriendRequest(peerId: peerId)
            showToast("Заявка в друзья отправлена")
            await loadFriends()
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func acceptFriend(_ peerId: String) async {
        do {
            try await api.acceptFriendRequest(peerId: peerId)
            showToast("Теперь вы друзья!")
            await loadFriends()
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func removeFriend(_ peerId: String) async {
        do {
            try await api.removeFriend(peerId: peerId)
            showToast("Удалено из друзей")
            await loadFriends()
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func status(for peerId: String) -> FriendStatus? {
        friends.first(where: { $0.peer.id == peerId })?.status
    }

    func openChat(with peer: VMProfile) {
        activePeer = peer
        messages = []
        messagesSignature = ""
        messagesError = ""
        messagesLoading = true
        chatTimer?.invalidate()
        Task { await loadMessages(silent: false) }
        chatTimer = Timer.scheduledTimer(withTimeInterval: 4.0, repeats: true) { [weak self] _ in
            Task { @MainActor in
                await self?.loadMessages(silent: true)
            }
        }
    }

    func leaveChat() {
        chatTimer?.invalidate()
        chatTimer = nil
        activePeer = nil
        messages = []
        messagesSignature = ""
    }

    func loadMessages(silent: Bool) async {
        guard let peer = activePeer, isLoggedIn else { return }
        if !silent { messagesLoading = messages.isEmpty }
        do {
            let msgs = try await api.fetchMessages(peerId: peer.id)
            guard activePeer?.id == peer.id else { return }
            let last = msgs.last
            let sig = "\(msgs.count)|\(last?.id ?? "")|\(last?.body.count ?? 0)|\(last?.payloadJson.count ?? 0)"
            messagesLoading = false
            messagesError = ""
            if silent && sig == messagesSignature { return }
            messagesSignature = sig
            messages = msgs
        } catch {
            guard activePeer?.id == peer.id else { return }
            messagesLoading = false
            messagesError = error.localizedDescription
        }
    }

    func sendChatText(_ text: String) async {
        guard let peer = activePeer else { return }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        do {
            try await api.sendMessage(peerId: peer.id, body: trimmed, msgType: "TEXT", payloadJson: "")
            await loadMessages(silent: false)
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func shareCurrentTrackToChat() async {
        guard let peer = activePeer else { return }
        guard let payload = player.sharePayload() else {
            showToast("Сейчас ничего не играет — включите трек, чтобы поделиться", isError: true)
            return
        }
        do {
            try await api.sendMessage(peerId: peer.id, body: payload.body, msgType: "TRACK", payloadJson: payload.json)
            showToast("Трек отправлен в чат")
            await loadMessages(silent: false)
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func shareThemeToChat() async {
        guard let peer = activePeer else { return }
        do {
            try await api.sendMessage(peerId: peer.id, body: "Тема VibeMusic (VM2)", msgType: "THEME", payloadJson: theme.exportVm2())
            showToast("Тема VM2 отправлена в чат")
            await loadMessages(silent: false)
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func sendTrackToFriend(peerId: String, track: VMTrack) async {
        let obj: [String: Any] = [
            "title": track.title, "artist": track.artist, "url": track.streamUrl.isEmpty ? track.webpageUrl : track.streamUrl,
            "stream": track.streamUrl, "artwork": track.artworkUrl, "source": track.source, "page": track.webpageUrl,
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: obj),
              let json = String(data: data, encoding: .utf8) else { return }
        do {
            try await api.sendMessage(peerId: peerId, body: track.artist + " — " + track.title, msgType: "TRACK", payloadJson: json)
            showToast("Трек отправлен в чат")
            if activePeer?.id == peerId { await loadMessages(silent: false) }
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    func sendThemeToFriend(peerId: String) async {
        do {
            try await api.sendMessage(peerId: peerId, body: "Тема VibeMusic (VM2)", msgType: "THEME", payloadJson: theme.exportVm2())
            showToast("Тема VM2 отправлена в чат")
            if activePeer?.id == peerId { await loadMessages(silent: false) }
        } catch {
            showToast(error.localizedDescription, isError: true)
        }
    }

    // MARK: Themes

    func applyTheme(_ newTheme: VMTheme, notify: Bool = true) {
        theme = newTheme
        UserDefaults.standard.set(newTheme.exportVm2(), forKey: "vm.theme")
        if notify { showToast("Тема применена") }
    }

    func applyPreset(_ key: String) {
        var next = VMTheme.fromPreset(key)
        next.hudLayouts = theme.hudLayouts
        next.playerLayout = theme.playerLayout
        applyTheme(next, notify: false)
        let label = VMTheme.info(forPreset: next.preset)?.label ?? key
        showToast("Оболочка: \(label)")
    }

    func applyHudPreset(_ key: String) {
        guard let preset = VMTheme.hudPresets.first(where: { $0.key == key }) else { return }
        var next = theme
        next.hudLayouts = preset.layouts
        next.playerLayout = "CUSTOM_HUD"
        applyTheme(next, notify: false)
        showToast("HUD-раскладка: \(preset.name)")
    }

    /// Shared player dock actions (LYRICS / SPEED / EQUALIZER / OUTPUT / SLEEP / MORE).
    func dockAction(_ key: String, onShare: () -> Void) {
        switch key {
        case "LYRICS":
            openLyrics()
        case "SPEED":
            player.cycleSpeed()
            showToast("Скорость: \(vmSpeedText(player.speed))")
        case "EQUALIZER":
            guard player.current != nil else {
                showToast("Сначала запустите трек")
                return
            }
            showEqualizer = true
        case "OUTPUT":
            showToast("Вывод звука: наушники / AirPlay через Пункт управления")
        case "SLEEP":
            cycleSleepTimer()
        case "MORE":
            onShare()
        default:
            break
        }
    }

    func openLyrics() {
        guard let track = player.current else {
            showToast("Сначала выберите трек", isError: true)
            return
        }
        lyricsTrackTitle = track.title
        lyricsTrackArtist = track.artist
        lyricsText = ""
        lyricsError = nil
        lyricsLoading = true
        showLyrics = true

        let title = track.title
        let artist = track.artist
        Task {
            defer { lyricsLoading = false }
            do {
                var components = URLComponents(string: "https://lrclib.net/api/search")
                components?.queryItems = [
                    URLQueryItem(name: "q", value: "\(artist) \(title)")
                ]
                guard let url = components?.url else {
                    throw URLError(.badURL)
                }
                var request = URLRequest(url: url)
                request.setValue("VibeMusic/1.0", forHTTPHeaderField: "User-Agent")
                request.timeoutInterval = 15
                let (data, response) = try await URLSession.shared.data(for: request)
                guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                    throw URLError(.badServerResponse)
                }
                let results = try JSONDecoder().decode([LRCLibSearchResult].self, from: data)
                let candidates = results.filter {
                    !($0.syncedLyrics ?? "").isEmpty || !($0.plainLyrics ?? "").isEmpty
                }
                let normalizedTitle = title.lowercased().trimmingCharacters(in: .whitespacesAndNewlines)
                let normalizedArtist = artist.lowercased().trimmingCharacters(in: .whitespacesAndNewlines)
                let chosen = candidates.max { lhs, rhs in
                    func score(_ item: LRCLibSearchResult) -> Int {
                        let titleMatch = (item.trackName ?? "").lowercased()
                            .trimmingCharacters(in: .whitespacesAndNewlines) == normalizedTitle
                        let artistMatch = (item.artistName ?? "").lowercased()
                            .trimmingCharacters(in: .whitespacesAndNewlines) == normalizedArtist
                        return (titleMatch ? 2 : 0) + (artistMatch ? 2 : 0) + ((item.syncedLyrics?.isEmpty == false) ? 1 : 0)
                    }
                    return score(lhs) < score(rhs)
                }
                guard let raw = chosen?.syncedLyrics ?? chosen?.plainLyrics, !raw.isEmpty else {
                    throw LyricsLookupError.notFound
                }
                lyricsText = raw.replacingOccurrences(
                    of: "\\[\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?\\]",
                    with: "",
                    options: .regularExpression
                ).trimmingCharacters(in: .whitespacesAndNewlines)
            } catch LyricsLookupError.notFound {
                lyricsError = "Текст песни не найден"
            } catch {
                lyricsError = "Не удалось загрузить текст. Проверьте подключение к интернету."
            }
        }
    }

    func cycleSleepTimer() {
        // Tap cycle: off → 15 → 30 → 60 → stop at end of current track → off.
        let presets = [0, 15, 30, 60, -1]
        let current = sleepTimerStopAtEndOfTrack ? -1 : sleepTimerMinutes
        let currentIndex = presets.firstIndex(of: current) ?? 0
        let next = presets[(currentIndex + 1) % presets.count]

        sleepTimerTask?.cancel()
        sleepTimerTask = nil
        sleepTimerRemainingSeconds = 0
        sleepTimerStopAtEndOfTrack = next == -1
        sleepTimerMinutes = next == -1 ? 0 : next

        if next == -1 {
            showToast("Воспроизведение остановится в конце текущего трека")
            return
        }
        guard next > 0 else {
            showToast("Таймер сна выключен")
            return
        }

        let deadline = Date().addingTimeInterval(TimeInterval(next * 60))
        sleepTimerRemainingSeconds = next * 60
        showToast("Таймер сна: \(next) мин")

        sleepTimerTask = Task { @MainActor [weak self] in
            guard let self else { return }
            while !Task.isCancelled {
                let left = max(0, Int(ceil(deadline.timeIntervalSinceNow)))
                self.sleepTimerRemainingSeconds = left
                if left == 0 {
                    self.player.pause()
                    self.sleepTimerMinutes = 0
                    self.sleepTimerRemainingSeconds = 0
                    self.sleepTimerTask = nil
                    self.showToast("Таймер сна: воспроизведение остановлено")
                    return
                }
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
    }

    func cancelSleepTimer() {
        sleepTimerTask?.cancel()
        sleepTimerTask = nil
        sleepTimerMinutes = 0
        sleepTimerRemainingSeconds = 0
        sleepTimerStopAtEndOfTrack = false
    }

    func resetTheme() {
        applyTheme(VMTheme.fromPreset("VIBEMUSIC"), notify: false)
        showToast("Оформление сброшено к VibeMusic")
    }

    @discardableResult
    func applyVm2(_ raw: String) throws -> VMTheme {
        let t = try VMTheme.importVm(raw)
        applyTheme(t, notify: false)
        let extra = t.hudLayouts.isEmpty ? "" : " (HUD-элементов: \(t.hudLayouts.count))"
        showToast("Тема применена" + extra)
        return t
    }
}
