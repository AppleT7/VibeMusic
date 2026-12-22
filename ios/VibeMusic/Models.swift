import Foundation

extension Dictionary where Key == String, Value == Any {
    func str(_ key: String, _ fallback: String = "") -> String {
        guard let value = self[key], !(value is NSNull) else { return fallback }
        if let s = value as? String { return s }
        if let n = value as? NSNumber { return n.stringValue }
        return fallback
    }

    func int(_ key: String, _ fallback: Int = 0) -> Int {
        guard let value = self[key], !(value is NSNull) else { return fallback }
        if let n = value as? NSNumber { return n.intValue }
        if let s = value as? String, let n = Int(s) { return n }
        return fallback
    }

    func double(_ key: String, _ fallback: Double = 0) -> Double {
        guard let value = self[key], !(value is NSNull) else { return fallback }
        if let n = value as? NSNumber { return n.doubleValue }
        if let s = value as? String, let n = Double(s) { return n }
        return fallback
    }

    func bool(_ key: String, _ fallback: Bool = false) -> Bool {
        guard let value = self[key], !(value is NSNull) else { return fallback }
        if let n = value as? NSNumber { return n.boolValue }
        if let b = value as? Bool { return b }
        if let s = value as? String { return s == "true" || s == "1" }
        return fallback
    }
}

struct VMTrack: Identifiable, Equatable, Codable {
    var id: String
    var title: String
    var artist: String
    var album: String = ""
    var artworkUrl: String = ""
    var streamUrl: String = ""
    var durationMs: Double = 30000
    var source: String = "VibeMusic"
    var webpageUrl: String = ""
    var isPreview: Bool = true
    var communityId: String? = nil
    var provider: String? = nil
    var providerTrackId: String? = nil
    var canDownload: Bool? = nil
    var downloadUrl: String? = nil
    // Stable cloud membership identity; nil for tracks not stored in a playlist.
    var membershipId: String? = nil
    var position: Int? = nil
}

struct VMPlaylist: Identifiable, Codable, Equatable {
    var id: String
    var name: String
    var tracks: [VMTrack]
    var createdAt: Date
    var updatedAt: Date
}

struct VMPlayHistoryEntry: Identifiable, Codable, Equatable {
    var id: String
    var track: VMTrack
    var playedAt: Date
}

struct VMProfile: Identifiable, Equatable, Codable {
    var id: String
    var publicId: String
    var username: String
    var displayName: String
    var bio: String
    var avatarUrl: String
    var role: String
    var verifiedArtistName: String
    var shareListening: Bool
    var nowPlayingTitle: String
    var nowPlayingArtist: String
    var email: String

    static func from(_ row: [String: Any], email: String = "") -> VMProfile {
        let share = row.bool("share_listening", true)
        let avatar = row.str("avatar_url")
        return VMProfile(
            id: row.str("id"),
            publicId: row.str("public_id"),
            username: row.str("username"),
            displayName: {
                let d = row.str("display_name")
                return d.isEmpty ? row.str("username", "Пользователь") : d
            }(),
            bio: row.str("bio"),
            avatarUrl: (avatar.hasPrefix("http://") || avatar.hasPrefix("https://")) ? avatar : "",
            role: row.str("role", "user"),
            verifiedArtistName: row.str("verified_artist_name"),
            shareListening: share,
            nowPlayingTitle: share ? row.str("now_playing_title") : "",
            nowPlayingArtist: share ? row.str("now_playing_artist") : "",
            email: email
        )
    }
}

enum FriendStatus: String {
    case accepted = "ACCEPTED"
    case incoming = "INCOMING"
    case outgoing = "OUTGOING"
}

struct FriendEdge: Identifiable, Equatable {
    var id: String { peer.id }
    var peer: VMProfile
    var status: FriendStatus
    var edgeId: String
}

struct ChatMessage: Identifiable, Equatable {
    var id: String
    var senderId: String
    var receiverId: String
    var body: String
    var msgType: String
    var payloadJson: String
    var createdAt: String

    func isMine(_ myId: String) -> Bool { senderId == myId }
}

struct CommunityTrack: Identifiable, Equatable {
    var id: String
    var uploaderId: String
    var uploaderPublicId: String
    var title: String
    var artist: String
    var genre: String
    var description: String
    var socialLink: String
    var audioUrl: String
    var coverUrl: String
    var plays: Int
    var likes: Int
    var artistVerified: Bool
    var durationMs: Double
    var createdAt: String

    static func from(_ row: [String: Any]) -> CommunityTrack {
        let cover = row.str("cover_url")
        return CommunityTrack(
            id: row.str("id"),
            uploaderId: row.str("uploader_id"),
            uploaderPublicId: row.str("uploader_public_id"),
            title: row.str("title"),
            artist: row.str("artist"),
            genre: row.str("genre"),
            description: row.str("description"),
            socialLink: row.str("social_link"),
            audioUrl: row.str("audio_url"),
            coverUrl: (cover.hasPrefix("http://") || cover.hasPrefix("https://")) ? cover : "",
            plays: row.int("plays_count"),
            likes: row.int("likes_count"),
            artistVerified: row.bool("artist_verified"),
            durationMs: row.double("duration_ms"),
            createdAt: row.str("created_at")
        )
    }

    func asTrack() -> VMTrack {
        VMTrack(
            id: "community:" + id,
            title: title.isEmpty ? "Без названия" : title,
            artist: artist.isEmpty ? "Неизвестный автор" : artist,
            album: genre.isEmpty ? "Общий чарт" : genre,
            artworkUrl: coverUrl,
            streamUrl: audioUrl,
            durationMs: durationMs > 0 ? durationMs : 0,
            source: "Общий чарт VibeMusic",
            webpageUrl: socialLink,
            isPreview: false,
            communityId: id,
            provider: UUID(uuidString: id) == nil ? nil : "community",
            providerTrackId: UUID(uuidString: id)?.uuidString.lowercased()
        )
    }
}

enum VMArtistSplitter {
    private static let singleBandWhitelist: Set<String> = [
        "король и шут", "simon & garfunkel", "florence + the machine",
        "above & beyond", "chase & status", "hall & oates",
        "earth, wind & fire", "kool & the gang", "brooks & dunn",
        "angus & julia stone", "mumford & sons", "of monsters and men",
        "каспийский груз", "время и стекло", "пошлая молли", "мария и медведи"
    ]

    static func split(_ raw: String) -> [String] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        if singleBandWhitelist.contains(trimmed.lowercased()) {
            return [trimmed]
        }
        let pattern = "\\s*(?:,|;|/|&|\\+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\band\\b|\\s+x\\s+|\\s+и\\s+)\\s*"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return [trimmed]
        }
        let ns = trimmed as NSString
        let replaced = regex.stringByReplacingMatches(in: trimmed, range: NSRange(location: 0, length: ns.length), withTemplate: "\u{001F}")
        var seen = Set<String>()
        var result: [String] = []
        for part in replaced.split(separator: "\u{001F}") {
            let cleaned = part.trimmingCharacters(in: CharacterSet.whitespacesAndNewlines.union(CharacterSet(charactersIn: "()[],;&+/")))
            guard !cleaned.isEmpty else { continue }
            let low = cleaned.lowercased()
            guard low != "unknown" && low != "unknown artist" && !low.contains("неизвестный") else { continue }
            if seen.insert(low).inserted {
                result.append(cleaned)
            }
        }
        return result.isEmpty ? [trimmed] : result
    }
}
