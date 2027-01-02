import Foundation

/// Shared, server-backed catalogue search and charts for the iOS client.
enum MusicDiscoveryAPI {
    static let searchProviders: [(id: String, label: String)] = [
        ("all", "Все источники"),
        ("youtube_music", "YouTube Music"),
        ("youtube", "YouTube"),
        ("soundcloud", "SoundCloud"),
        ("itunes", "iTunes")
    ]

    static let chartPlatforms: [(id: String, label: String)] = [
        ("all", "Все площадки"),
        ("yandex", "Яндекс Музыка"),
        ("apple", "Apple Music"),
        ("spotify", "Spotify"),
        ("deezer", "Deezer")
    ]

    private static func post(_ payload: [String: Any]) async throws -> [String: Any] {
        guard AppConfig.isConfigured,
              let url = URL(string: AppConfig.supabaseURL + "/functions/v1/music-discovery") else {
            throw vmError("Сервис поиска VibeMusic не настроен.")
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 45
        request.setValue(AppConfig.supabaseAnonKey, forHTTPHeaderField: "apikey")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if !AppConfig.supabaseAnonKey.hasPrefix("sb_publishable_") {
            request.setValue("Bearer " + AppConfig.supabaseAnonKey, forHTTPHeaderField: "Authorization")
        }
        request.httpBody = try JSONSerialization.data(withJSONObject: payload)
        let (data, response) = try await URLSession.shared.data(for: request)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
        guard (200...299).contains(status) else {
            let serverMsg = (object["error"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            let safeMsg = serverMsg.isEmpty || serverMsg.lowercased().contains("http ")
                ? "Поиск VibeMusic временно недоступен. Попробуйте позже."
                : serverMsg
            throw vmError(safeMsg)
        }
        return object
    }

    static func search(query: String, provider: String = "all") async throws -> [VMTrack] {
        let response = try await post([
            "action": "search",
            "query": query.trimmingCharacters(in: .whitespacesAndNewlines),
            "provider": provider
        ])
        let items = response["results"] as? [[String: Any]] ?? []
        return items.compactMap { item in
            let title = item["title"] as? String ?? ""
            let artist = item["artist"] as? String ?? ""
            guard !title.isEmpty, !artist.isEmpty else { return nil }
            return VMTrack(
                id: item["id"] as? String ?? UUID().uuidString,
                title: title,
                artist: artist,
                album: item["album"] as? String ?? "",
                artworkUrl: item["artworkUrl"] as? String ?? "",
                streamUrl: item["streamUrl"] as? String ?? "",
                durationMs: (item["durationMs"] as? NSNumber)?.doubleValue ?? 0,
                source: item["source"] as? String ?? item["provider"] as? String ?? "Источник",
                webpageUrl: item["webpageUrl"] as? String ?? "",
                isPreview: item["isPreview"] as? Bool ?? false,
                provider: item["provider"] as? String,
                providerTrackId: item["providerTrackId"] as? String,
                canDownload: item["canDownload"] as? Bool ?? false,
                downloadUrl: item["downloadUrl"] as? String
            )
        }
    }

    static func charts(region: String, platform: String = "all") async throws -> [VMTrack] {
        let response = try await post([
            "action": "charts",
            "region": region,
            "platform": platform
        ])
        let items = response["items"] as? [[String: Any]] ?? []
        return items.enumerated().compactMap { index, item in
            let title = item["title"] as? String ?? ""
            let artist = item["artist"] as? String ?? ""
            guard !title.isEmpty, !artist.isEmpty else { return nil }
            return VMTrack(
                id: "chart:\(region):\(platform):\(index):\(title):\(artist)",
                title: title,
                artist: artist,
                artworkUrl: item["artworkUrl"] as? String ?? "",
                streamUrl: item["streamUrl"] as? String ?? "",
                durationMs: (item["durationMs"] as? NSNumber)?.doubleValue ?? 0,
                source: item["sourceSummary"] as? String ?? item["source"] as? String ?? "Чарт",
                webpageUrl: item["webpageUrl"] as? String ?? "",
                isPreview: item["isPreview"] as? Bool ?? false,
                provider: item["provider"] as? String,
                providerTrackId: item["providerTrackId"] as? String
            )
        }
    }
}
