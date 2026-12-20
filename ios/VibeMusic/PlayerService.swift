import AVFoundation
import MediaPlayer
import SwiftUI
import UIKit

enum RepeatMode: String {
    case off
    case all
    case one
}

/// AVPlayer-based playback with background audio + lock-screen / Control Center controls
/// (MPNowPlayingInfoCenter + MPRemoteCommandCenter).
@MainActor
final class PlayerService: NSObject, ObservableObject {
    @Published var queue: [VMTrack] = []
    @Published var index: Int = -1
    @Published var current: VMTrack? = nil
    @Published var isPlaying = false
    @Published var isLoading = false
    @Published var shuffle = false
    @Published var repeatMode: RepeatMode = .all
    @Published var currentTime: Double = 0
    @Published var duration: Double = 0
    @Published var speed: Double = 1
    @Published var equalizerEnabled: Bool
    @Published var equalizerBands: [Float]
    @Published var equalizerMessage: String? = nil

    private var activeEqualizerStates: [VMAudioEQTapState] = []
    private let equalizerEnabledKey = "vibemusic.ios.equalizer.enabled"
    private let equalizerBandsKey = "vibemusic.ios.equalizer.bands"

    /// Called when the active track changes (used for now-playing sync with Supabase).
    var onTrackChanged: ((VMTrack?) -> Void)?
    var onPlaybackStarted: ((VMTrack) -> Void)?
    /// Fires once after AVPlayer confirms actual playback for each newly selected queue item.
    var onGenuinePlaybackStarted: ((VMTrack) -> Void)?

    private var playbackAttempt: Int = 0
    private var countedPlaybackAttempt: Int = -1
    /// Returns true when the current track must stop instead of advancing the queue.
    var onStopAtEndOfTrack: (() -> Bool)?

    private let player = AVPlayer()
    private var timeObserver: Any?
    private var endObserver: NSObjectProtocol?
    private var artworkTrackId: String = ""

    override init() {
        equalizerEnabled = UserDefaults.standard.bool(forKey: equalizerEnabledKey)
        let storedBands = (UserDefaults.standard.array(forKey: equalizerBandsKey) as? [NSNumber])?.map(\.floatValue) ?? Array(repeating: 0, count: 10)
        equalizerBands = VMAudioEQTapState.normalized(storedBands)
        super.init()
        configureAudioSession()
        configureRemoteCommands()
        let interval = CMTime(seconds: 0.5, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            Task { @MainActor [weak self] in
                self?.handleTick(time.seconds)
            }
        }
        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime, object: nil, queue: .main
        ) { [weak self] note in
            Task { @MainActor [weak self] in
                guard let self = self, let item = note.object as? AVPlayerItem, item === self.player.currentItem else { return }
                self.handleEnded()
            }
        }
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .default, options: [])
        try? session.setActive(true)
    }

    private var progressFraction: Double {
        get { duration > 0 ? min(1, max(0, currentTime / duration)) : 0 }
        set { seek(toFraction: newValue) }
    }

    var progressBinding: Binding<Double> {
        Binding(get: { self.progressFraction }, set: { self.progressFraction = $0 })
    }

    private func configureRemoteCommands() {
        let cc = MPRemoteCommandCenter.shared()
        cc.playCommand.isEnabled = true
        cc.pauseCommand.isEnabled = true
        cc.togglePlayPauseCommand.isEnabled = true
        cc.nextTrackCommand.isEnabled = true
        cc.previousTrackCommand.isEnabled = true
        cc.changePlaybackPositionCommand.isEnabled = true

        cc.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        cc.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        cc.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.togglePlay() }
            return .success
        }
        cc.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        cc.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.previous() }
            return .success
        }
        cc.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let posEvent = event as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }
            Task { @MainActor in self?.seekTo(seconds: posEvent.positionTime) }
            return .success
        }
    }

    // MARK: Queue controls

    func playQueue(_ tracks: [VMTrack], startAt: Int = 0) {
        let list = tracks.filter { !$0.title.isEmpty }
        guard !list.isEmpty else { return }
        queue = list
        let start = min(max(0, startAt), list.count - 1)
        Task { await playIndex(start) }
    }

    func playSingle(_ track: VMTrack) {
        playQueue([track], startAt: 0)
    }

    func removeTrackFromQueue(id: String) {
        guard let removedIndex = queue.firstIndex(where: { $0.id == id }) else { return }
        let wasCurrent = current?.id == id
        queue.remove(at: removedIndex)

        if wasCurrent {
            player.pause()
            player.replaceCurrentItem(with: nil)
            current = nil
            activeEqualizerStates = []
            equalizerMessage = nil
            isLoading = false
            isPlaying = false
            currentTime = 0
            duration = 0
            index = queue.isEmpty ? -1 : min(removedIndex, queue.count - 1)
            updateNowPlayingInfo()
            onTrackChanged?(nil)
        } else if removedIndex < index {
            index -= 1
        }
    }

    func playIndex(_ target: Int, autoplay: Bool = true) async {
        guard target >= 0, target < queue.count else { return }
        playbackAttempt += 1
        let thisAttempt = playbackAttempt
        countedPlaybackAttempt = -1
        index = target
        let track = queue[target]
        current = track
        isLoading = true
        currentTime = 0
        duration = track.durationMs > 0 ? track.durationMs / 1000 : 0
        do {
            let urlString = try await ITunesAPI.resolveStream(for: track)
            // Ignore resolution if user already selected another track.
            guard let cur = current, cur.id == track.id, playbackAttempt == thisAttempt else { return }
            guard let url = URL(string: urlString) else { throw vmError("Некорректная ссылка на аудио") }
            if target < queue.count && queue[target].id == track.id && queue[target].streamUrl.isEmpty {
                queue[target].streamUrl = urlString
            }
            current?.streamUrl = urlString
            let asset = AVURLAsset(url: url)
            let item = AVPlayerItem(asset: asset)
            do {
                let equalizer = try await VMAudioEqualizer.makeAudioMix(
                    for: asset,
                    url: url,
                    gains: equalizerBands,
                    enabled: equalizerEnabled
                )
                // Track selection or EQ controls may change while AVFoundation
                // loads the asset. Discard stale selections and apply the
                // latest user settings to every newly-created tap before attach.
                guard let selected = current, selected.id == track.id, playbackAttempt == thisAttempt else { return }
                equalizer.states.forEach {
                    $0.update(gains: equalizerBands, enabled: equalizerEnabled)
                }
                item.audioMix = equalizer.mix
                activeEqualizerStates = equalizer.mix == nil ? [] : equalizer.states
                equalizerMessage = equalizer.message
            } catch {
                // EQ failure must never prevent ordinary playback. Ignore a
                // failure that belongs to a track the user has already replaced.
                guard let selected = current, selected.id == track.id, playbackAttempt == thisAttempt else { return }
                activeEqualizerStates = []
                equalizerMessage = "Эквалайзер недоступен для этого аудио."
            }
            guard let selected = current, selected.id == track.id, playbackAttempt == thisAttempt else { return }
            player.replaceCurrentItem(with: item)
            player.defaultRate = Float(speed)
            isLoading = false
            if autoplay {
                player.playImmediately(atRate: Float(speed))
                isPlaying = true
                onPlaybackStarted?(current ?? track)
            }
            configureAudioSession()
            updateNowPlayingInfo(forceArtwork: true)
            onTrackChanged?(current)
        } catch {
            guard playbackAttempt == thisAttempt, current?.id == track.id else { return }
            isLoading = false
            isPlaying = false
            // Do not leave the previous queue item playing under the newly selected title.
            player.pause()
            updateNowPlayingInfo()
        }
    }

    func setEqualizerEnabled(_ enabled: Bool) {
        equalizerEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: equalizerEnabledKey)
        activeEqualizerStates.forEach { $0.update(gains: equalizerBands, enabled: enabled) }
    }

    func setEqualizerBand(_ value: Float, at index: Int) {
        guard (0..<10).contains(index) else { return }
        var updated = equalizerBands
        updated[index] = min(12, max(-12, value.isFinite ? value : 0))
        equalizerBands = updated
        UserDefaults.standard.set(updated.map { NSNumber(value: $0) }, forKey: equalizerBandsKey)
        activeEqualizerStates.forEach { $0.update(gains: updated, enabled: equalizerEnabled) }
    }

    func applyEqualizerPreset(_ preset: VMEQPreset) {
        equalizerBands = preset.gains
        UserDefaults.standard.set(equalizerBands.map { NSNumber(value: $0) }, forKey: equalizerBandsKey)
        activeEqualizerStates.forEach { $0.update(gains: equalizerBands, enabled: equalizerEnabled) }
    }

    func resetEqualizer() {
        applyEqualizerPreset(.flat)
    }

    func togglePlay() {
        if current == nil {
            if !queue.isEmpty { Task { await playIndex(max(0, index)) } }
            return
        }
        if player.timeControlStatus == .playing || isPlaying {
            pause()
        } else {
            resume()
        }
    }

    func resume() {
        guard current != nil else {
            if !queue.isEmpty { Task { await playIndex(max(0, index)) } }
            return
        }
        if player.currentItem == nil {
            Task { await playIndex(max(0, index)) }
            return
        }
        configureAudioSession()
        player.playImmediately(atRate: Float(speed))
        isPlaying = true
        if let current { onPlaybackStarted?(current) }
        updateNowPlayingInfo()
    }

    func pause() {
        player.pause()
        isPlaying = false
        updateNowPlayingInfo()
    }

    func next() {
        guard !queue.isEmpty else { return }
        if !shuffle && repeatMode == .off && index >= queue.count - 1 {
            pause()
            return
        }
        Task { await playIndex(pickNextIndex(step: 1)) }
    }

    func previous() {
        guard !queue.isEmpty else { return }
        if currentTime > 3 {
            seekTo(seconds: 0)
            return
        }
        Task { await playIndex(pickNextIndex(step: -1)) }
    }

    private func pickNextIndex(step: Int) -> Int {
        let count = queue.count
        guard count > 0 else { return 0 }
        if shuffle && count > 1 {
            var candidate = index
            for _ in 0..<8 where candidate == index {
                candidate = Int.random(in: 0..<count)
            }
            if candidate == index { candidate = (index + 1) % count }
            return candidate
        }
        return ((index + step) % count + count) % count
    }

    private func handleEnded() {
        if onStopAtEndOfTrack?() == true {
            pause()
            return
        }
        if repeatMode == .one {
            seekTo(seconds: 0)
            player.playImmediately(atRate: Float(speed))
            isPlaying = true
            updateNowPlayingInfo()
            return
        }
        if queue.isEmpty { return }
        if repeatMode == .off && !shuffle && index >= queue.count - 1 {
            isPlaying = false
            updateNowPlayingInfo()
            return
        }
        Task { await playIndex(pickNextIndex(step: 1)) }
    }

    // MARK: Modes & seeking

    func toggleShuffle() {
        shuffle.toggle()
    }

    func cycleRepeat() {
        switch repeatMode {
        case .all: repeatMode = .one
        case .one: repeatMode = .off
        case .off: repeatMode = .all
        }
    }

    func cycleSpeed() {
        let steps: [Double] = [1, 1.25, 1.5, 0.75]
        let idx = steps.firstIndex(of: speed) ?? 0
        speed = steps[(idx + 1) % steps.count]
        player.defaultRate = Float(speed)
        if player.timeControlStatus == .playing {
            player.playImmediately(atRate: Float(speed))
        }
        updateNowPlayingInfo()
    }

    func seekTo(seconds: Double) {
        let clamped = max(0, min(seconds, duration > 0 ? duration : seconds))
        player.seek(to: CMTime(seconds: clamped, preferredTimescale: 600))
        currentTime = clamped
        updateNowPlayingInfo()
    }

    func seek(toFraction fraction: Double) {
        guard duration > 0 else { return }
        seekTo(seconds: min(1, max(0, fraction)) * duration)
    }

    private func handleTick(_ seconds: Double) {
        guard seconds.isFinite, seconds >= 0 else { return }
        currentTime = seconds
        if let itemDuration = player.currentItem?.duration.seconds, itemDuration.isFinite, itemDuration > 0 {
            duration = itemDuration
        }
        let actuallyPlaying = player.timeControlStatus == .playing
        if actuallyPlaying {
            isPlaying = true
            if !isLoading, countedPlaybackAttempt != playbackAttempt, let current {
                // Count only after AVPlayer reports .playing. A pause/resume or repeat-one
                // remains in the same attempt and cannot increment the community counter again.
                countedPlaybackAttempt = playbackAttempt
                onGenuinePlaybackStarted?(current)
            }
        } else {
            isPlaying = false
        }
        updateNowPlayingInfo()
    }

    // MARK: Now Playing & lock screen

    private func updateNowPlayingInfo(forceArtwork: Bool = false) {
        guard let cur = current else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: cur.title,
            MPMediaItemPropertyArtist: cur.artist,
            MPMediaItemPropertyAlbumTitle: cur.album.isEmpty ? cur.source : cur.album,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: currentTime,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? speed : 0.0,
            MPNowPlayingInfoPropertyDefaultPlaybackRate: 1.0,
        ]
        if duration > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = duration
        }
        if let existing = MPNowPlayingInfoCenter.default().nowPlayingInfo,
           let artwork = existing[MPMediaItemPropertyArtwork], !forceArtwork {
            info[MPMediaItemPropertyArtwork] = artwork
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPNowPlayingInfoCenter.default().playbackState = isPlaying ? .playing : .paused

        if !cur.artworkUrl.isEmpty, let url = URL(string: cur.artworkUrl), (forceArtwork || artworkTrackId != cur.id) {
            artworkTrackId = cur.id
            let trackId = cur.id
            Task { [weak self] in
                guard let result = try? await URLSession.shared.data(from: url),
                      let image = UIImage(data: result.0) else { return }
                await MainActor.run {
                    guard let self = self, self.current?.id == trackId else { return }
                    let art = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
                    var updated = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
                    updated[MPMediaItemPropertyArtwork] = art
                    MPNowPlayingInfoCenter.default().nowPlayingInfo = updated
                }
            }
        }
    }

    /// JSON payload shared with friends in chat (TRACK message type).
    func sharePayload() -> (body: String, json: String)? {
        guard let cur = current else { return nil }
        let page = cur.webpageUrl.isEmpty ? (cur.communityId != nil ? "" : cur.streamUrl) : cur.webpageUrl
        let obj: [String: Any] = [
            "title": cur.title,
            "artist": cur.artist,
            "url": cur.streamUrl.isEmpty ? page : cur.streamUrl,
            "stream": cur.streamUrl,
            "artwork": cur.artworkUrl,
            "source": cur.source,
            "page": page,
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: obj),
              let json = String(data: data, encoding: .utf8) else { return nil }
        return (body: cur.artist + " — " + cur.title, json: json)
    }
}

/// Build a playable track from a chat TRACK message payload.
func vmBuildSharedTrack(message: ChatMessage) -> VMTrack {
    let payload = (message.payloadJson.data(using: .utf8))
        .flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] } ?? [:]
    let title = payload.str("title", message.body.isEmpty ? "Трек из чата" : message.body)
    let artist = payload.str("artist")
    let stream = payload.str("stream")
    let url = payload.str("url")
    let direct = !stream.isEmpty ? stream : (url.range(of: "\\.(m4a|mp3|aac|wav|ogg|flac|opus|mp4)(\\?|$)", options: [.regularExpression, .caseInsensitive]) != nil ? url : "")
    return VMTrack(
        id: "chat:" + message.id,
        title: title,
        artist: artist,
        album: "Поделились в чате",
        artworkUrl: payload.str("artwork"),
        streamUrl: direct,
        durationMs: 30000,
        source: payload.str("source", "Из чата VibeMusic"),
        webpageUrl: payload.str("page", direct.isEmpty ? url : ""),
        isPreview: direct.isEmpty
    )
}
