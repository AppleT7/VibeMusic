import Foundation

/// Build/runtime configuration. Values come from Info.plist (injected at build time
/// from repository secrets) or from UserDefaults overrides set in-app.
enum AppConfig {
    static let appVersion = "1.0.0"
    static let supportTelegramURL = URL(string: "https://t.me/VAYRO012")!
    static let authCallback = "vibemusic://auth/callback"

    private static let urlOverrideKey = "vm.supabaseUrlOverride"
    private static let keyOverrideKey = "vm.supabaseKeyOverride"

    static var supabaseURL: String {
        let override = (UserDefaults.standard.string(forKey: urlOverrideKey) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !override.isEmpty { return override.trimmingCharacters(in: CharacterSet(charactersIn: "/")) }
        let fromPlist = (Bundle.main.object(forInfoDictionaryKey: "VM_SUPABASE_URL") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return fromPlist.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    }

    static var supabaseAnonKey: String {
        let override = (UserDefaults.standard.string(forKey: keyOverrideKey) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !override.isEmpty { return override }
        return (Bundle.main.object(forInfoDictionaryKey: "VM_SUPABASE_ANON_KEY") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var isConfigured: Bool {
        let url = supabaseURL
        let key = supabaseAnonKey
        guard url.hasPrefix("http://") || url.hasPrefix("https://"), key.count >= 20 else { return false }
        let all = url + key
        return !all.contains("YOUR_PROJECT") && !all.contains("YOUR_SUPABASE") && !all.contains("$(")
    }

    static func saveConnection(url: String, key: String) {
        UserDefaults.standard.set(url.trimmingCharacters(in: .whitespacesAndNewlines), forKey: urlOverrideKey)
        UserDefaults.standard.set(key.trimmingCharacters(in: .whitespacesAndNewlines), forKey: keyOverrideKey)
    }

    static func resetConnection() {
        UserDefaults.standard.removeObject(forKey: urlOverrideKey)
        UserDefaults.standard.removeObject(forKey: keyOverrideKey)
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

/// Offline/local profile ID (VM-XXXXXX) for guests.
enum OfflineIdentity {
    private static let key = "vm.offlineId"
    static var current: String {
        if let saved = UserDefaults.standard.string(forKey: key), saved.range(of: "^VM-[A-Z0-9]{6}$", options: .regularExpression) != nil {
            return saved
        }
        let generated = "VM-" + vmUid6()
        UserDefaults.standard.set(generated, forKey: key)
        return generated
    }
}
