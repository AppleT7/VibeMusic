import Foundation

/// Build/runtime configuration. Values come from Info.plist (injected at build time
/// from repository secrets) or from UserDefaults overrides set in-app.
enum AppConfig {
    static let appVersion = "1.3.5"
    static let latestReleaseURL = URL(string: "https://github.com/AppleT7/VibeMusic/releases/latest")!
    static let supportTelegramURL = URL(string: "https://t.me/VAYRO012")!
    static let donateURL = URL(string: "https://boosty.to/vibemusic")!
    static let authCallback = "vibemusic://auth/callback"

    static var supabaseURL: String {
        let fromPlist = (Bundle.main.object(forInfoDictionaryKey: "VM_SUPABASE_URL") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return fromPlist.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    }

    static var supabaseAnonKey: String {
        (Bundle.main.object(forInfoDictionaryKey: "VM_SUPABASE_ANON_KEY") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var isConfigured: Bool {
        let url = supabaseURL
        let key = supabaseAnonKey
        guard url.hasPrefix("http://") || url.hasPrefix("https://"), key.count >= 20 else { return false }
        let all = url + key
        return !all.contains("YOUR_PROJECT") && !all.contains("YOUR_SUPABASE") && !all.contains("$(")
    }

}

struct AuthSession: Codable {
    var accessToken: String
    var refreshToken: String
    var userId: String
    var email: String
    var expiresAt: Double
}

func vmUid6() -> String {
    let chars = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
    var out = ""
    for _ in 0..<6 {
        out.append(chars[Int.random(in: 0..<chars.count)])
    }
    return out
}

func vmBase64Encode(_ string: String) -> String {
    Data(string.utf8).base64EncodedString()
}

func vmBase64Decode(_ base64: String) -> String? {
    var norm = base64.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
    while norm.count % 4 != 0 { norm.append("=") }
    guard let data = Data(base64Encoded: norm, options: [.ignoreUnknownCharacters]) else { return nil }
    return String(data: data, encoding: .utf8)
}

func vmFmtTime(_ seconds: Double) -> String {
    guard seconds.isFinite, seconds >= 0 else { return "0:00" }
    let total = Int(seconds)
    return "\(total / 60):" + String(format: "%02d", total % 60)
}
