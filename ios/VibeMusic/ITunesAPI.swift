import Foundation

/// iTunes Search / RSS charts (CORS-friendly public endpoints used by all VibeMusic clients).
enum ITunesAPI {
    static let regions: [(label: String, code: String)] = [
        ("Мир + РФ", "us"),
        ("Мир", "us"),
        ("РФ", "ru"),
        ("США", "us"),
        ("Великобритания", "gb"),
        ("Германия", "de"),
        ("Казахстан", "kz"),
    ]

    private static func upsampleArt(_ url: String) -> String {
        guard let range = url.range(of: "/\\d+x\\d+bb\\.(png|jpg|jpeg|webp)", options: [.regularExpression, .caseInsensitive]) else {
            return url
        }
        let ext = url[range].split(separator: ".").last.map { String($0) } ?? "jpg"
        return url.replacingCharacters(in: range, with: "/400x400bb." + ext)
    }

    private static func fetchJson(_ urlString: String, timeout: TimeInterval = 12) async throws -> Any {
        guard let url = URL(string: urlString) else { throw vmError("Некорректный URL каталога") }
        var req = URLRequest(url: url)
        req.timeoutInterval = timeout
        req.cachePolicy = .reloadIgnoringLocalCacheData
        let (data, response) = try await URLSession.shared.data(for: req)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(status) else { throw vmError("Каталог временно недоступен. Попробуйте позже.") }
        return try JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed])
    }

    static func regionCode(for label: String) -> String {
        regions.first(where: { $0.label == label })?.code ?? "us"
    }

    /// Primary: iTunes RSS top songs (has 30s preview links). Fallback: Apple Marketing RSS.
    static func fetchChart(regionLabel: String) async throws -> [VMTrack] {
        let code = regionCode(for: regionLabel)
        do {
            let json = try await fetchJson("https://itunes.apple.com/\(code)/rss/topsongs/limit=50/json")
            let obj = json as? [String: Any] ?? [:]
            let feed = obj["feed"] as? [String: Any] ?? [:]
            var entries: [[String: Any]] = []
            if let list = feed["entry"] as? [[String: Any]] {
                entries = list
            } else if let single = feed["entry"] as? [String: Any] {
                entries = [single]
            }
            var items: [VMTrack] = []
            for (i, e) in entries.enumerated() {
                let name = (e["im:name"] as? [String: Any])?.str("label") ?? ""
                let artist = (e["im:artist"] as? [String: Any])?.str("label") ?? ""
                guard !name.isEmpty, !artist.isEmpty else { continue }
                let images = e["im:image"] as? [[String: Any]] ?? []
                let art = images.last?.str("label") ?? ""
                let collection = ((e["im:collection"] as? [String: Any])?["im:name"] as? [String: Any])?.str("label") ?? ""
                let links = e["link"] as? [[String: Any]] ?? []
                var preview = ""
                var page = ""
                for l in links {
                    let at = l["attributes"] as? [String: Any] ?? [:]
                    let href = at.str("href")
                    let type = at.str("type")
                    if preview.isEmpty && (type.hasPrefix("audio/") || href.range(of: "\\.(m4a|mp3|aac)(\\?|$)", options: [.regularExpression, .caseInsensitive]) != nil) {
                        preview = href
                    }
                    if page.isEmpty && href.lowercased().contains("music.apple.com") { page = href }
                }
                let idObj = e["id"] as? [String: Any] ?? [:]
                let rawId = ((idObj["attributes"] as? [String: Any])?.str("im:id")).flatMap { $0.isEmpty ? nil : $0 }
                    ?? (idObj["label"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                    ?? String(i)
                let rawImId = (idObj["attributes"] as? [String: Any])?.str("im:id") ?? ""
                let stableItunesId = rawImId.range(of: "^[1-9][0-9]*$", options: .regularExpression) == nil ? nil : rawImId
                items.append(VMTrack(
                    id: "chart:" + rawId,
                    title: name,
                    artist: artist,
                    album: collection,
                    artworkUrl: upsampleArt(art),
                    streamUrl: preview,
                    durationMs: 30000,
                    source: "iTunes Charts",
                    webpageUrl: page,
                    isPreview: true,
                    provider: stableItunesId == nil ? nil : "itunes",
                    providerTrackId: stableItunesId
                ))
            }
            if !items.isEmpty { return items }
        } catch {
            // fall through to Apple Marketing RSS
        }

        let json = try await fetchJson("https://rss.marketingtools.apple.com/api/v2/\(code)/music/most-played/50/songs.json")
        let obj = json as? [String: Any] ?? [:]
        let feed = obj["feed"] as? [String: Any] ?? [:]
        let results = feed["results"] as? [[String: Any]] ?? []
        let items = results.enumerated().compactMap { pair -> VMTrack? in
            let i = pair.offset
            let o = pair.element
            let title = o.str("name")
            let artist = o.str("artistName")
            guard !title.isEmpty, !artist.isEmpty else { return nil }
            let rawAppleId = o.str("id")
            let stableAppleId = rawAppleId.range(of: "^[A-Za-z0-9._-]{1,512}$", options: .regularExpression) == nil ? nil : rawAppleId
            return VMTrack(
                id: "chart-am:" + (stableAppleId ?? String(i)),
                title: title,
                artist: artist,
                album: o.str("collectionName"),
                artworkUrl: upsampleArt(o.str("artworkUrl100")),
                streamUrl: "",
                durationMs: 30000,
                source: "Apple Music Charts",
                webpageUrl: o.str("url"),
                isPreview: true,
                provider: stableAppleId == nil ? nil : "apple_music",
                providerTrackId: stableAppleId
            )
        }
        if items.isEmpty { throw vmError("Не удалось загрузить чарт") }
        return items
    }

    static func search(term: String) async throws -> [VMTrack] {
        let q = term.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        let query = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? q
        let json = try await fetchJson("https://itunes.apple.com/search?term=\(query)&media=music&entity=song&limit=25")
        let obj = json as? [String: Any] ?? [:]
        let results = obj["results"] as? [[String: Any]] ?? []
        return results.compactMap { r in
            let title = r.str("trackName")
            let artist = r.str("artistName")
            let preview = r.str("previewUrl")
            guard !title.isEmpty, !artist.isEmpty, !preview.isEmpty else { return nil }
            let rawTrackId = r.str("trackId")
            let stableTrackId = rawTrackId.range(of: "^[1-9][0-9]*$", options: .regularExpression) == nil ? nil : rawTrackId
            let id = rawTrackId.isEmpty ? preview : rawTrackId
            return VMTrack(
                id: "itunes:" + id,
                title: title,
                artist: artist,
                album: r.str("collectionName"),
                artworkUrl: upsampleArt(r.str("artworkUrl100")),
                streamUrl: preview,
                durationMs: r.double("trackTimeMillis", 30000),
                source: "iTunes (превью 30с)",
                webpageUrl: r.str("trackViewUrl"),
                isPreview: true,
                provider: stableTrackId == nil ? nil : "itunes",
                providerTrackId: stableTrackId
            )
        }
    }

    static func resolveStream(for track: VMTrack) async throws -> String {
        if !track.streamUrl.isEmpty { return track.streamUrl }
        let results = try await search(term: track.title + " " + track.artist)
        guard let match = results.first(where: { !$0.streamUrl.isEmpty }) else {
            throw vmError("Не удалось найти аудио для трека «\(track.title)»")
        }
        return match.streamUrl
    }
}
