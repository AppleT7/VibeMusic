import Foundation
import CryptoKit

func vmError(_ message: String, code: Int = 1) -> NSError {
    NSError(domain: "VibeMusic", code: code, userInfo: [NSLocalizedDescriptionKey: message])
}

/// Converts raw Foundation/URLError/HTTP/JWT errors into concise natural Russian UI copy.
func vmFriendlyError(_ error: Error, fallback: String) -> String {
    if let urlErr = error as? URLError {
        switch urlErr.code {
        case .notConnectedToInternet, .networkConnectionLost, .dataNotAllowed:
            return "Нет подключения к интернету. Проверьте сеть и повторите."
        case .timedOut:
            return "Сервер не ответил вовремя. Попробуйте ещё раз."
        case .cannotFindHost, .cannotConnectToHost, .dnsLookupFailed:
            return "Не удалось подключиться к серверу. Попробуйте позже."
        default:
            return fallback
        }
    }
    let ns = error as NSError
    let raw = ns.localizedDescription.trimmingCharacters(in: .whitespacesAndNewlines)
    if ns.domain == "VibeMusic", !raw.isEmpty {
        let low = raw.lowercased()
        let hasLeak = low.contains("http ") || low.contains("eyj") || low.contains("jwt") ||
            low.contains("nsurlerrordomain") || low.contains("cfnetwork") || low.contains("bearer ")
        if !hasLeak {
            return raw
        }
    }
    return fallback
}

/// Supabase REST/Auth/Storage client.
/// Security contract: `apikey` header is always sent; `Authorization: Bearer` is used with a
/// real user access token and NEVER with a `sb_publishable_...` key for anonymous requests.
@MainActor
final class SupabaseService {
    static let shared = SupabaseService()

    private let sessionKey = "vm.session"
    private let profileKey = "vm.profile"
    var session: AuthSession?
    var cachedProfile: VMProfile?

    private let encCharset: CharacterSet = {
        var set = CharacterSet.alphanumerics
        set.insert(charactersIn: "-._~")
        return set
    }()

    nonisolated init() {
        if let data = UserDefaults.standard.data(forKey: "vm.session"),
           let s = try? JSONDecoder().decode(AuthSession.self, from: data),
           !s.accessToken.isEmpty {
            session = s
        }
        if let data = UserDefaults.standard.data(forKey: "vm.profile"),
           let p = try? JSONDecoder().decode(VMProfile.self, from: data) {
            cachedProfile = p
        }
    }

    // MARK: Session

    private func loadSession() {
        guard let data = UserDefaults.standard.data(forKey: sessionKey),
              let s = try? JSONDecoder().decode(AuthSession.self, from: data),
              !s.accessToken.isEmpty else {
            session = nil
            return
        }
        session = s
    }

    private func saveSession() {
        if let s = session, let data = try? JSONEncoder().encode(s) {
            UserDefaults.standard.set(data, forKey: sessionKey)
        } else {
            UserDefaults.standard.removeObject(forKey: sessionKey)
        }
    }

    private func cacheProfile() {
        if let p = cachedProfile, let data = try? JSONEncoder().encode(p) {
            UserDefaults.standard.set(data, forKey: profileKey)
        } else {
            UserDefaults.standard.removeObject(forKey: profileKey)
        }
    }

    var isLoggedIn: Bool {
        guard let s = session else { return false }
        return !s.accessToken.isEmpty && !s.userId.isEmpty
    }

    func clearSession() {
        session = nil
        cachedProfile = nil
        saveSession()
        cacheProfile()
    }

    // MARK: URL / encoding helpers

    private func enc(_ raw: String) -> String {
        raw.addingPercentEncoding(withAllowedCharacters: encCharset) ?? raw
    }

    private func baseURL() throws -> String {
        guard AppConfig.isConfigured else {
            throw vmError("Сервис временно недоступен. Проверьте интернет и повторите.")
        }
        return AppConfig.supabaseURL
    }

    private func friendlyError(_ raw: String, status: Int) -> String {
        var text = ""
        if let data = raw.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            for key in ["msg", "error_description", "message", "error", "hint", "error_code"] {
                if let s = obj[key] as? String, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    text = s
                    break
                }
            }
        }
        if text.isEmpty {
            text = status >= 500 ? "Сервис временно недоступен. Попробуйте позже." : "Не удалось выполнить запрос. Попробуйте ещё раз."
        }
        if let range = text.range(of: "ARTIST_IMPERSONATION:") {
            text = String(text[range.upperBound...]).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let low = text.lowercased()
        if low.contains("invalid login credentials") { return "Неверный email или пароль" }
        if low.contains("email not confirmed") { return "Почта не подтверждена — введите код из письма" }
        if low.contains("signups not allowed for otp") { return "Аккаунт с этим email не найден" }
        if low.contains("token has expired") || low.contains("otp_expired") || low.contains("is invalid") || low.contains("invalid otp") {
            return "Код устарел или неверен. Запросите новый."
        }
        if low.contains("only request this after") { return "Подождите 60 секунд перед повторной отправкой кода." }
        if low.contains("rate limit") || status == 429 { return "Слишком много попыток. Проверьте «Спам» или повторите позже." }
        if low.contains("already registered") { return "Этот email уже зарегистрирован" }
        if low.contains("duplicate key") || low.contains("profiles_username_key") { return "Такое имя пользователя уже занято" }
        return text
    }

    private func perform(
        path: String,
        method: String,
        bodyData: Data?,
        bearer: String?,
        useSession: Bool,
        prefer: String?,
        contentType: String?
    ) async throws -> Any? {
        let base = try baseURL()
        guard let url = URL(string: base + path) else {
            throw vmError("Некорректный URL запроса")
        }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.cachePolicy = .reloadIgnoringLocalCacheData
        let key = AppConfig.supabaseAnonKey
        req.setValue(key, forHTTPHeaderField: "apikey")
        if let b = bearer, !b.isEmpty {
            req.setValue("Bearer " + b, forHTTPHeaderField: "Authorization")
        } else if useSession, let token = session?.accessToken, !token.isEmpty {
            req.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        } else if !key.hasPrefix("sb_publishable_") {
            // Legacy anon JWT keys are accepted as Bearer; publishable keys are never used as Bearer.
            req.setValue("Bearer " + key, forHTTPHeaderField: "Authorization")
        }
        if let prefer = prefer { req.setValue(prefer, forHTTPHeaderField: "Prefer") }
        if let data = bodyData {
            req.httpBody = data
            if let ct = contentType {
                req.setValue(ct, forHTTPHeaderField: "Content-Type")
            } else if req.value(forHTTPHeaderField: "Content-Type") == nil {
                req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            }
        }
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await URLSession.shared.data(for: req)
        } catch {
            throw vmError("Нет соединения с сервером. Проверьте интернет и повторите.")
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let text = String(data: data, encoding: .utf8) ?? ""
        guard (200...299).contains(status) else {
            throw vmError(friendlyError(text, status: status), code: status)
        }
        if text.isEmpty { return nil }
        return try? JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed])
    }

    func request(
        _ path: String,
        method: String = "GET",
        body: [String: Any]? = nil,
        bearer: String? = nil,
        useSession: Bool = true,
        prefer: String? = nil,
        _retried: Bool = false
    ) async throws -> Any? {
        let bodyData: Data?
        if let body = body {
            bodyData = try JSONSerialization.data(withJSONObject: body, options: [])
        } else {
            bodyData = nil
        }
        let usedSessionToken: String? = (bearer == nil && useSession) ? session?.accessToken : nil
        do {
            return try await perform(
                path: path, method: method, bodyData: bodyData, bearer: bearer,
                useSession: useSession, prefer: prefer, contentType: body != nil ? "application/json" : nil
            )
        } catch {
            let ns = error as NSError
            // On 401-like auth errors, try one refresh and repeat.
            if !_retried, usedSessionToken != nil, session?.refreshToken.isEmpty == false,
               ns.localizedDescription.contains("JWT") || ns.localizedDescription.contains("401") || ns.localizedDescription.contains("token") {
                if await refreshSession() {
                    return try await request(path, method: method, body: body, bearer: nil, useSession: true, prefer: prefer, _retried: true)
                }
            }
            throw error
        }
    }

    func testConnection() async throws {
        _ = try await request("/rest/v1/community_tracks?select=id&limit=1", useSession: false)
    }

    // MARK: Email guard (mirrors Android EmailDomainValidator)

    private let disposableRoots: [String] = [
        "tempmail", "temp-mail", "10minutemail", "guerrillamail", "mailinator", "yopmail", "sharklasers",
        "trashmail", "dispostable", "fakeinbox", "getnada", "maildrop", "mohmal", "emailondeck",
        "throwawaymail", "mintemail", "dropmail", "tempr", "spambox", "mailnesia",
    ]

    private func providerTypoSuggestion(domain: String, firstLabel: String, tld: String, parts: [String]) -> String? {
        guard parts.count == 2 else { return nil }
        switch firstLabel {
        case "gmail": return domain != "gmail.com" ? "gmail.com" : nil
        case "gamil", "gmial", "gmai", "gnail", "gmaill", "gimail", "gmsil", "gmal", "gmaiil": return "gmail.com"
        case "googlemail": return domain != "googlemail.com" ? "googlemail.com" : nil
        case "yandex": return !["yandex.ru", "yandex.com", "yandex.by", "yandex.kz", "yandex.ua"].contains(domain) ? "yandex.ru" : nil
        case "yande", "yadnex", "yndex", "yamdex": return "yandex.ru"
        case "ya": return domain != "ya.ru" ? "ya.ru" : nil
        case "mail": return !["mail.ru", "mail.com"].contains(domain) ? "mail.ru" : nil
        case "maill", "mial", "mal": return tld == "ru" ? "mail.ru" : nil
        case "bk": return domain != "bk.ru" ? "bk.ru" : nil
        case "list": return domain != "list.ru" ? "list.ru" : nil
        case "inbox": return domain != "inbox.ru" ? "inbox.ru" : nil
        case "rambler": return domain != "rambler.ru" ? "rambler.ru" : nil
        case "icloud": return domain != "icloud.com" ? "icloud.com" : nil
        case "outlook": return domain != "outlook.com" ? "outlook.com" : nil
        case "hotmail": return domain != "hotmail.com" ? "hotmail.com" : nil
        case "proton": return domain != "proton.me" ? "proton.me" : nil
        case "protonmail": return domain != "protonmail.com" ? "protonmail.com" : nil
        case "vk": return domain != "vk.com" ? "vk.com" : nil
        default: return nil
        }
    }

    private enum MxStatus { case valid, invalid, unavailable }

    private func queryDoh(_ urlString: String, jsonHeader: Bool) async -> MxStatus {
        guard let url = URL(string: urlString) else { return .unavailable }
        var req = URLRequest(url: url)
        req.timeoutInterval = 4
        if jsonHeader { req.setValue("application/dns-json", forHTTPHeaderField: "Accept") }
        do {
            let (data, response) = try await URLSession.shared.data(for: req)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else { return .unavailable }
            guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return .unavailable }
            let status = obj.int("Status", -1)
            if status == 3 || status != 0 { return .invalid }
            let answers = obj["Answer"] as? [[String: Any]] ?? []
            let hasMx = answers.contains { a in
                guard a.int("type", 0) == 15 else { return false }
                let dataStr = a.str("data").trimmingCharacters(in: .whitespacesAndNewlines)
                return !dataStr.isEmpty && dataStr != "0 ."
            }
            return hasMx ? .valid : .invalid
        } catch {
            return .unavailable
        }
    }

    func validateEmail(_ email: String) async throws {
        let raw = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let pattern = "^[A-Za-z0-9][A-Za-z0-9._%+-]{0,62}[A-Za-z0-9_%+-]?@[A-Za-z0-9][A-Za-z0-9.-]{0,250}\\.[A-Za-z]{2,24}$"
        let valid = raw.range(of: pattern, options: .regularExpression) != nil && !raw.contains("..")
        guard valid, let at = raw.lastIndex(of: "@") else {
            throw vmError("Введите корректный адрес почты (например, name@gmail.com).")
        }
        let domain = raw[raw.index(after: at)...].lowercased()
        let parts = domain.split(separator: ".").map(String.init)
        guard parts.count >= 2, !parts.contains(where: { $0.isEmpty }) else {
            throw vmError("Некорректный домен почты «\(domain)».")
        }
        let firstLabel = parts[0]
        let tld = parts[parts.count - 1]
        if let suggestion = providerTypoSuggestion(domain: domain, firstLabel: firstLabel, tld: tld, parts: parts) {
            throw vmError("Неверный домен «\(domain)» — похоже на опечатку (возможно, вы имели в виду \(suggestion)?)")
        }
        if disposableRoots.contains(where: { firstLabel == $0 || domain == $0 || domain.contains("." + $0 + ".") || domain.hasPrefix($0 + ".") }) {
            throw vmError("Временные почтовые сервисы («\(domain)») запрещены. Используйте постоянную почту.")
        }
        var status = await queryDoh("https://dns.google/resolve?name=\(enc(domain))&type=MX", jsonHeader: false)
        if status == .unavailable {
            status = await queryDoh("https://cloudflare-dns.com/dns-query?name=\(enc(domain))&type=MX", jsonHeader: true)
        }
        if status == .invalid {
            throw vmError("Домен «\(domain)» не существует или не принимает письма (нет MX-записи). Проверьте адрес.")
        }
        // .unavailable (offline / DoH blocked) — do not block registration.
    }

    // MARK: Artist anti-impersonation guard

    private let reservedArtistSlugs: Set<String> = [
        "madkid", "madk1d", "villian", "face", "macan", "egorkreed", "morgenshtern", "toxis", "miyagi",
        "scriptonite", "oxxxymiron", "kizaru", "bigbabytape", "friendlythug52ngg", "icegergert", "tfest",
        "pharaoh", "basta", "zivert", "instasamka", "dora", "thrillpill", "drake", "theweeknd", "travisscott",
        "kanyewest", "billieeilish", "taylorswift", "eminem", "playboicarti", "kendricklamar", "postmalone", "badbunny",
    ]

    func normalizeArtist(_ raw: String) -> String {
        let lower = raw.lowercased().replacingOccurrences(of: "ё", with: "е")
        let map: [Character: Character] = [
            "а": "a", "е": "e", "о": "o", "р": "p", "с": "c", "у": "y", "х": "x", "к": "k",
            "м": "m", "т": "t", "в": "b", "н": "h", "0": "o", "1": "i", "3": "e", "4": "a", "5": "s", "7": "t",
        ]
        var out = ""
        for ch in lower {
            if ch == " " || ch == "-" || ch == "_" || ch == "\t" || ch == "\n" { continue }
            let mapped = map[ch] ?? ch
            if mapped.isLetter || mapped.isNumber { out.append(mapped) }
        }
        return out
    }

    func checkArtistGuard(title: String, artist: String, extraSlugs: [String] = []) throws {
        guard title.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 else {
            throw vmError("Название трека слишком короткое")
        }
        var reserved = reservedArtistSlugs
        for s in extraSlugs where !s.isEmpty { reserved.insert(normalizeArtist(s)) }
        let pieces = artist.components(separatedBy: CharacterSet(charactersIn: ",&"))
        var parts: [String] = []
        for piece in pieces {
            if let regex = try? NSRegularExpression(pattern: "(?i)\\s+(?:feat\\.?|ft\\.?|x|и)\\s+") {
                let ns = piece as NSString
                let replaced = regex.stringByReplacingMatches(in: piece, range: NSRange(location: 0, length: ns.length), withTemplate: "|")
                parts.append(contentsOf: replaced.components(separatedBy: "|"))
            } else {
                parts.append(piece)
            }
        }
        for part in parts {
            let slug = normalizeArtist(part)
            if slug.count >= 2 && reserved.contains(slug) {
                let display = part.trimmingCharacters(in: .whitespacesAndNewlines)
                throw vmError("Имя артиста «\(display)» защищено. Подтвердите авторство в профиле или используйте свой псевдоним.")
            }
        }
    }

    // MARK: Auth (Email + Password with mandatory 2FA OTP)

    private func decodeJwtSub(_ token: String) -> String {
        let parts = token.split(separator: ".")
        guard parts.count >= 2, let payload = vmBase64Decode(String(parts[1])),
              let data = payload.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return "" }
        return obj.str("sub")
    }

    private func applyAuthPayload(_ data: [String: Any], email: String) throws {
        let token = data.str("access_token")
        guard !token.isEmpty else { throw vmError("Сервер не вернул сессию") }
        let user = data["user"] as? [String: Any] ?? [:]
        var uid = user.str("id")
        if uid.isEmpty { uid = decodeJwtSub(token) }
        guard !uid.isEmpty else { throw vmError("Не удалось определить ID пользователя") }
        let expiresIn = data.double("expires_in", 3600)
        let userEmail = user.str("email", email)
        session = AuthSession(
            accessToken: token,
            refreshToken: data.str("refresh_token"),
            userId: uid,
            email: userEmail,
            expiresAt: Date().timeIntervalSince1970 * 1000 + expiresIn * 1000
        )
        saveSession()
    }

    func googleOAuthURL() throws -> URL {
        let base = try baseURL()
        let verifierBytes = Data((0..<32).map { _ in UInt8.random(in: 0...255) })
        let verifier = verifierBytes.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        let digest = Data(SHA256.hash(data: Data(verifier.utf8)))
        let challenge = digest.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        UserDefaults.standard.set(verifier, forKey: "vm.google.oauth.pkce.verifier")

        // Start on the branded VibeMusic web bridge. Supabase redirects back to
        // the canonical app origin, then the bridge opens vibemusic://auth/callback.
        var components = URLComponents(string: "https://applet7.github.io/VibeMusic/")
        components?.queryItems = [
            URLQueryItem(name: "vm_ios_callback", value: AppConfig.authCallback),
            URLQueryItem(name: "vm_ios_challenge", value: challenge),
        ]
        guard let url = components?.url else {
            UserDefaults.standard.removeObject(forKey: "vm.google.oauth.pkce.verifier")
            throw vmError("Не удалось подготовить вход через Google")
        }
        return url
    }

    func completeGoogleOAuth(code: String) async throws -> VMProfile {
        let verifier = UserDefaults.standard.string(forKey: "vm.google.oauth.pkce.verifier") ?? ""
        UserDefaults.standard.removeObject(forKey: "vm.google.oauth.pkce.verifier")
        guard !code.isEmpty, !verifier.isEmpty else {
            throw vmError("Не найден код проверки OAuth. Запустите вход через Google ещё раз.")
        }
        let tokens = try await request(
            "/auth/v1/token?grant_type=pkce",
            method: "POST",
            body: ["auth_code": code, "code_verifier": verifier],
            useSession: false
        ) as? [String: Any] ?? [:]
        let accessToken = tokens.str("access_token")
        let refreshToken = tokens.str("refresh_token")
        guard !accessToken.isEmpty, !refreshToken.isEmpty else {
            throw vmError("Supabase не вернул сессию Google")
        }

        var user = tokens["user"] as? [String: Any] ?? [:]
        if user.str("id").isEmpty {
            user = try await request(
                "/auth/v1/user",
                bearer: accessToken,
                useSession: false
            ) as? [String: Any] ?? [:]
        }
        guard !user.str("id").isEmpty else {
            throw vmError("Не удалось подтвердить Google-аккаунт")
        }
        let email = user.str("email")
        var authPayload = tokens
        authPayload["user"] = user
        try applyAuthPayload(authPayload, email: email)

        let metadata = user["user_metadata"] as? [String: Any] ?? [:]
        let username = metadata.str("username", email.split(separator: "@").first.map(String.init) ?? "user")
        let displayName = metadata.str("display_name", metadata.str("full_name", metadata.str("name", username)))
        do {
            return try await ensureProfile(username: username, displayName: displayName)
        } catch {
            clearSession()
            throw error
        }
    }

    func refreshSession() async -> Bool {
        guard let s = session, !s.refreshToken.isEmpty else { return false }
        do {
            let data = try await request(
                "/auth/v1/token?grant_type=refresh_token",
                method: "POST",
                body: ["refresh_token": s.refreshToken],
                useSession: false
            ) as? [String: Any] ?? [:]
            try applyAuthPayload(data, email: s.email)
            return true
        } catch {
            return false
        }
    }

    func signUp(email: String, password: String, username: String, displayName: String) async throws -> Bool {
        _ = try baseURL()
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        try await validateEmail(cleanEmail)
        guard password.count >= 6 else { throw vmError("Пароль должен быть не короче 6 символов") }
        let cleanUser = username.trimmingCharacters(in: .whitespacesAndNewlines)
        let userPattern = "^[a-zA-Z0-9_.]{3,24}$"
        guard cleanUser.range(of: userPattern, options: .regularExpression) != nil else {
            throw vmError("Логин: 3–24 символа (латиница, цифры, _ и .)")
        }
        let cleanName = String(displayName.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
        let data = try await request(
            "/auth/v1/signup?redirect_to=\(enc(AppConfig.authCallback))",
            method: "POST",
            body: [
                "email": cleanEmail,
                "password": password,
                "data": ["username": cleanUser, "display_name": cleanName.isEmpty ? cleanUser : cleanName],
            ],
            useSession: false
        ) as? [String: Any] ?? [:]
        if !data.str("access_token").isEmpty {
            try applyAuthPayload(data, email: cleanEmail)
            _ = try await ensureProfile(username: cleanUser, displayName: cleanName.isEmpty ? cleanUser : cleanName)
            return false
        }
        return true
    }

    func login(email: String, password: String) async throws {
        _ = try baseURL()
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        try await validateEmail(cleanEmail)
        guard !password.isEmpty else { throw vmError("Введите пароль") }
        // Step 1: verify password without keeping the pre-2FA session.
        let pre = try await request(
            "/auth/v1/token?grant_type=password",
            method: "POST",
            body: ["email": cleanEmail, "password": password],
            useSession: false
        ) as? [String: Any] ?? [:]
        let preToken = pre.str("access_token")
        if !preToken.isEmpty {
            // Best-effort logout of the pre-2FA session.
            if let url = URL(string: AppConfig.supabaseURL + "/auth/v1/logout?scope=local") {
                var req = URLRequest(url: url)
                req.httpMethod = "POST"
                req.setValue(AppConfig.supabaseAnonKey, forHTTPHeaderField: "apikey")
                req.setValue("Bearer " + preToken, forHTTPHeaderField: "Authorization")
                req.setValue("application/json", forHTTPHeaderField: "Content-Type")
                req.httpBody = Data("{}".utf8)
                _ = try? await URLSession.shared.data(for: req)
            }
        }
        // Step 2: mandatory email OTP for login (create_user=false).
        _ = try await request(
            "/auth/v1/otp",
            method: "POST",
            body: ["email": cleanEmail, "create_user": false],
            useSession: false
        )
    }

    func resendOtp(email: String, isSignup: Bool) async throws {
        _ = try await request(
            "/auth/v1/otp",
            method: "POST",
            body: ["email": email, "create_user": isSignup],
            useSession: false
        )
    }

    func verifyOtp(email: String, code: String, mode: String, username: String = "", displayName: String = "") async throws -> VMProfile {
        _ = try baseURL()
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let digits = String(code.filter { $0.isNumber })
        guard digits.count >= 6 && digits.count <= 8 else {
            throw vmError("Введите 6–8-значный код из письма")
        }
        let types = mode == "login" ? ["email", "magiclink", "signup"] : ["signup", "email"]
        var verified: [String: Any]? = nil
        var lastMessage = "Не удалось подтвердить код"
        for type in types {
            do {
                let res = try await request(
                    "/auth/v1/verify",
                    method: "POST",
                    body: ["email": cleanEmail, "token": digits, "type": type],
                    useSession: false
                ) as? [String: Any] ?? [:]
                if !res.str("access_token").isEmpty {
                    verified = res
                    break
                }
            } catch {
                lastMessage = error.localizedDescription
            }
        }
        guard let payload = verified else { throw vmError(lastMessage) }
        try applyAuthPayload(payload, email: cleanEmail)
        let user = payload["user"] as? [String: Any] ?? [:]
        let meta = user["user_metadata"] as? [String: Any] ?? [:]
        var userFinal = username
        if userFinal.isEmpty { userFinal = meta.str("username") }
        if userFinal.isEmpty { userFinal = String(cleanEmail.split(separator: "@").first ?? "user") }
        var displayFinal = displayName
        if displayFinal.isEmpty { displayFinal = meta.str("display_name", meta.str("full_name", userFinal)) }
        return try await ensureProfile(username: userFinal, displayName: displayFinal)
    }

    func logout() async {
        if let s = session, !s.accessToken.isEmpty, AppConfig.isConfigured,
           let url = URL(string: AppConfig.supabaseURL + "/auth/v1/logout?scope=local") {
            var req = URLRequest(url: url)
            req.httpMethod = "POST"
            req.setValue(AppConfig.supabaseAnonKey, forHTTPHeaderField: "apikey")
            req.setValue("Bearer " + s.accessToken, forHTTPHeaderField: "Authorization")
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = Data("{}".utf8)
            _ = try? await URLSession.shared.data(for: req)
        }
        clearSession()
    }

    func deleteAccount() async throws {
        guard isLoggedIn else { throw vmError("Вы не вошли в аккаунт") }
        _ = try await request("/rest/v1/rpc/delete_my_account", method: "POST", body: [:])
        clearSession()
    }

    // MARK: Profile

    private func fetchProfileRow() async throws -> [String: Any]? {
        guard let uid = session?.userId else { return nil }
        let res = try await request("/rest/v1/profiles?id=eq.\(enc(uid))&select=*&limit=1")
        let rows = res as? [[String: Any]] ?? []
        return rows.first
    }

    private func ensureProfile(username: String, displayName: String) async throws -> VMProfile {
        guard let uid = session?.userId else { throw vmError("Вы не вошли в аккаунт") }
        if let row = try await fetchProfileRow() {
            let p = VMProfile.from(row, email: session?.email ?? "")
            cachedProfile = p
            cacheProfile()
            return p
        }
        let email = session?.email ?? ""
        let rawBase = username.isEmpty ? String(email.split(separator: "@").first ?? "user") : username
        var base = ""
        for ch in rawBase where ch.isLetter || ch.isNumber || ch == "_" || ch == "." {
            base.append(ch)
        }
        base = String(base.prefix(20))
        if base.count < 3 { base = "user_" + vmUid6().lowercased() }
        let display = String((displayName.isEmpty ? base : displayName).prefix(40))
        var lastError: Error = vmError("Не удалось создать профиль")
        for attempt in 0..<4 {
            let candidate = attempt == 0 ? base : String(base.prefix(16)) + "_" + String(Int.random(in: 1000...9999))
            do {
                _ = try await request(
                    "/rest/v1/profiles",
                    method: "POST",
                    body: [
                        "id": uid,
                        "username": candidate,
                        "display_name": display,
                        "bio": "",
                        "share_listening": true,
                    ],
                    prefer: "resolution=merge-duplicates,return=representation"
                )
                if let row = try await fetchProfileRow() {
                    let p = VMProfile.from(row, email: email)
                    cachedProfile = p
                    cacheProfile()
                    return p
                }
            } catch {
                lastError = error
            }
        }
        throw lastError
    }

    /// Restores the profile from server using the stored session (refreshing token if needed).
    func restoreProfile() async throws -> VMProfile? {
        guard isLoggedIn, AppConfig.isConfigured else { return cachedProfile }
        do {
            let email = session?.email ?? ""
            let row = try await fetchProfileRow()
            if let row = row {
                let p = VMProfile.from(row, email: email)
                cachedProfile = p
                cacheProfile()
                return p
            }
            return cachedProfile
        } catch {
            if await refreshSession() {
                if let row = try? await fetchProfileRow() {
                    let p = VMProfile.from(row, email: session?.email ?? "")
                    cachedProfile = p
                    cacheProfile()
                    return p
                }
            }
            if let cached = cachedProfile { return cached }
            throw error
        }
    }

    func updateProfile(username: String? = nil, displayName: String? = nil, bio: String? = nil, shareListening: Bool? = nil, avatarUrl: String? = nil) async throws -> VMProfile {
        guard let uid = session?.userId else { throw vmError("Войдите в аккаунт") }
        var clean: [String: Any] = [:]
        if let u = username {
            let t = u.trimmingCharacters(in: .whitespacesAndNewlines)
            guard t.range(of: "^[a-zA-Z0-9_.]{3,24}$", options: .regularExpression) != nil else {
                throw vmError("Логин: 3–24 символа (латиница, цифры, _ и .)")
            }
            clean["username"] = t
        }
        if let d = displayName {
            let t = String(d.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40))
            guard !t.isEmpty else { throw vmError("Введите отображаемое имя") }
            clean["display_name"] = t
        }
        if let b = bio { clean["bio"] = String(b.prefix(200)) }
        if let share = shareListening { clean["share_listening"] = share }
        if let av = avatarUrl, !av.isEmpty { clean["avatar_url"] = av }
        if clean.isEmpty, let cached = cachedProfile { return cached }
        _ = try await request("/rest/v1/profiles?id=eq.\(enc(uid))", method: "PATCH", body: clean)
        if let row = try await fetchProfileRow() {
            let p = VMProfile.from(row, email: session?.email ?? "")
            cachedProfile = p
            cacheProfile()
            return p
        }
        return cachedProfile ?? VMProfile(
            id: uid, publicId: "", username: clean["username"] as? String ?? "",
            displayName: clean["display_name"] as? String ?? "", bio: clean["bio"] as? String ?? "",
            avatarUrl: avatarUrl ?? "", role: "user", verifiedArtistName: "",
            shareListening: shareListening ?? true, nowPlayingTitle: "", nowPlayingArtist: "",
            email: session?.email ?? ""
        )
    }

    func syncNowPlaying(title: String, artist: String) async {
        guard let uid = session?.userId, isLoggedIn, AppConfig.isConfigured else { return }
        if cachedProfile?.shareListening == false { return }
        _ = try? await request(
            "/rest/v1/profiles?id=eq.\(enc(uid))",
            method: "PATCH",
            body: [
                "now_playing_title": String(title.prefix(100)),
                "now_playing_artist": String(artist.prefix(100)),
            ]
        )
    }

    // MARK: Storage

    func uploadObject(bucket: String, objectPath: String, data: Data, contentType: String) async throws -> String {
        guard let token = session?.accessToken, !token.isEmpty else { throw vmError("Войдите в аккаунт") }
        let base = try baseURL()
        let encodedPath = objectPath.split(separator: "/").map { enc(String($0)) }.joined(separator: "/")
        guard let url = URL(string: base + "/storage/v1/object/" + bucket + "/" + encodedPath) else {
            throw vmError("Некорректный путь загрузки")
        }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue(AppConfig.supabaseAnonKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        req.setValue(contentType, forHTTPHeaderField: "Content-Type")
        req.setValue("true", forHTTPHeaderField: "x-upsert")
        req.httpBody = data
        let responseData: Data
        let response: URLResponse
        do {
            (responseData, response) = try await URLSession.shared.data(for: req)
        } catch {
            throw vmError("Нет соединения при загрузке файла")
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        if !(200...299).contains(status) {
            let text = String(data: responseData, encoding: .utf8) ?? ""
            throw vmError(friendlyError(text, status: status))
        }
        return base + "/storage/v1/object/public/" + bucket + "/" + encodedPath
    }

    func uploadAvatar(data: Data, ext: String) async throws -> VMProfile {
        guard let uid = session?.userId else { throw vmError("Войдите в аккаунт") }
        guard data.count <= 5 * 1024 * 1024 else { throw vmError("Аватар максимум 5 МБ") }
        let cleanExt = ext.lowercased().filter { $0.isLetter || $0.isNumber }
        let extFinal = cleanExt.isEmpty ? "jpg" : String(cleanExt.prefix(5))
        let path = uid + "/avatar-" + String(Int(Date().timeIntervalSince1970 * 1000)) + "." + extFinal
        let mime = extFinal == "png" ? "image/png" : "image/jpeg"
        let url = try await uploadObject(bucket: "avatars", objectPath: path, data: data, contentType: mime)
        return try await updateProfile(avatarUrl: url)
    }

    // MARK: Friends & chat

    func parseVmuCard(_ raw: String) -> [String: Any]? {
        guard let range = raw.range(of: "VMU:[A-Za-z0-9+/=_-]+", options: .regularExpression) else { return nil }
        let code = String(raw[range])
        guard let colon = code.firstIndex(of: ":") else { return nil }
        guard let decoded = vmBase64Decode(String(code[code.index(after: colon)...])),
              let data = decoded.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        if obj.str("publicId").isEmpty && obj.str("username").isEmpty && obj.str("id").isEmpty { return nil }
        return obj
    }

    func searchPeople(_ query: String) async throws -> [VMProfile] {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт") }
        var q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        if let card = parseVmuCard(q) {
            q = card.str("publicId", card.str("username"))
            if q.isEmpty { throw vmError("В визитке VMU нет ID или логина") }
            if card.str("id") == myId { throw vmError("Это ваша собственная визитка") }
        } else {
            if q.hasPrefix("@") { q.removeFirst() }
        }
        guard q.count >= 2 else { throw vmError("Введите минимум 2 символа (или вставьте VMU: визитку)") }
        let pct = enc(q)
        let filter = "or=(public_id.ilike.*\(pct)*,username.ilike.*\(pct)*,display_name.ilike.*\(pct)*)&id=neq.\(enc(myId))&select=*&limit=20"
        let res = try await request("/rest/v1/profiles?" + filter)
        let rows = res as? [[String: Any]] ?? []
        return rows.map { VMProfile.from($0) }
    }

    func fetchFriends() async throws -> [FriendEdge] {
        guard let myId = session?.userId else { return [] }
        let res = try await request("/rest/v1/friendships?or=(requester_id.eq.\(enc(myId)),addressee_id.eq.\(enc(myId)))&select=*")
        let edges = res as? [[String: Any]] ?? []
        if edges.isEmpty { return [] }
        var peerIds: [String] = []
        var seen = Set<String>()
        for e in edges {
            let peerId = e.str("requester_id") == myId ? e.str("addressee_id") : e.str("requester_id")
            if !peerId.isEmpty && !seen.contains(peerId) { seen.insert(peerId); peerIds.append(peerId) }
        }
        if peerIds.isEmpty { return [] }
        let inList = peerIds.map { enc($0) }.joined(separator: ",")
        let profilesRes = try await request("/rest/v1/profiles?id=in.(\(inList))&select=*")
        let rows = profilesRes as? [[String: Any]] ?? []
        var byId: [String: VMProfile] = [:]
        for r in rows { let p = VMProfile.from(r); byId[p.id] = p }
        var result: [FriendEdge] = []
        for e in edges {
            let requester = e.str("requester_id")
            let addressee = e.str("addressee_id")
            let peerId = requester == myId ? addressee : requester
            guard let row = byId[peerId] else { continue }
            let edgeStatus = e.str("status", "PENDING")
            let status: FriendStatus = edgeStatus == "ACCEPTED" ? .accepted : (addressee == myId ? .incoming : .outgoing)
            result.append(FriendEdge(peer: row, status: status, edgeId: e.str("id")))
        }
        let order: [FriendStatus: Int] = [.incoming: 0, .accepted: 1, .outgoing: 2]
        result.sort { a, b in
            let oa = order[a.status] ?? 3
            let ob = order[b.status] ?? 3
            if oa != ob { return oa < ob }
            return a.peer.displayName.localizedCaseInsensitiveCompare(b.peer.displayName) == .orderedAscending
        }
        return result
    }

    func sendFriendRequest(peerId: String) async throws {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт") }
        if peerId == myId { throw vmError("Нельзя добавить самого себя") }
        _ = try await request(
            "/rest/v1/friendships",
            method: "POST",
            body: ["requester_id": myId, "addressee_id": peerId, "status": "PENDING"],
            prefer: "resolution=merge-duplicates"
        )
    }

    func acceptFriendRequest(peerId: String) async throws {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт") }
        _ = try await request(
            "/rest/v1/friendships?requester_id=eq.\(enc(peerId))&addressee_id=eq.\(enc(myId))",
            method: "PATCH",
            body: ["status": "ACCEPTED"]
        )
    }

    func removeFriend(peerId: String) async throws {
        guard let myId = session?.userId else { return }
        let filter = "or=(and(requester_id.eq.\(enc(myId)),addressee_id.eq.\(enc(peerId))),and(requester_id.eq.\(enc(peerId)),addressee_id.eq.\(enc(myId))))"
        _ = try await request("/rest/v1/friendships?" + filter, method: "DELETE")
    }

    func fetchMessages(peerId: String) async throws -> [ChatMessage] {
        guard let myId = session?.userId else { return [] }
        let filter = "or=(and(sender_id.eq.\(enc(myId)),receiver_id.eq.\(enc(peerId))),and(sender_id.eq.\(enc(peerId)),receiver_id.eq.\(enc(myId))))&order=created_at.asc&limit=200"
        let res = try await request("/rest/v1/messages?" + filter)
        let rows = res as? [[String: Any]] ?? []
        return rows.map {
            ChatMessage(
                id: $0.str("id"),
                senderId: $0.str("sender_id"),
                receiverId: $0.str("receiver_id"),
                body: $0.str("body"),
                msgType: $0.str("msg_type", "TEXT"),
                payloadJson: $0.str("payload_json"),
                createdAt: $0.str("created_at")
            )
        }
    }

    func sendMessage(peerId: String, body: String, msgType: String = "TEXT", payloadJson: String = "") async throws {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт") }
        _ = try await request(
            "/rest/v1/messages",
            method: "POST",
            body: [
                "sender_id": myId,
                "receiver_id": peerId,
                "body": body,
                "msg_type": msgType,
                "payload_json": payloadJson,
            ]
        )
    }

    // MARK: Community shared chart

    func incrementCommunityPlay(trackId: String) async throws {
        let cleanId = trackId.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard UUID(uuidString: cleanId) != nil else { return }
        _ = try await request(
            "/rest/v1/rpc/increment_community_track_play",
            method: "POST",
            body: ["p_track_id": cleanId],
            useSession: false
        )
    }

    func fetchCommunity() async throws -> [CommunityTrack] {
        guard AppConfig.isConfigured else { return [] }
        let res = try await request(
            "/rest/v1/community_tracks?moderation_status=eq.approved&order=created_at.desc&limit=100&select=*",
            useSession: false
        )
        let rows = res as? [[String: Any]] ?? []
        return rows.map(CommunityTrack.from)
    }

    func publishTrack(
        title: String,
        artist: String,
        genre: String,
        description: String,
        socialLink: String,
        audioData: Data,
        audioExt: String,
        audioMime: String,
        coverData: Data?,
        coverExt: String,
        coverMime: String,
        durationMs: Double
    ) async throws {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт, чтобы выложить трек") }
        let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanArtist = artist.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !audioData.isEmpty else { throw vmError("Аудиофайл пустой") }
        guard audioData.count <= 60 * 1024 * 1024 else { throw vmError("Аудиофайл больше 60 МБ") }
        var extraSlugs: [String] = []
        if let reservedRes = try? await request("/rest/v1/reserved_artists?select=slug,display_name&limit=200", useSession: false),
           let rows = reservedRes as? [[String: Any]] {
            extraSlugs = rows.map { normalizeArtist($0.str("slug", $0.str("display_name"))) }.filter { !$0.isEmpty }
        }
        try checkArtistGuard(title: cleanTitle, artist: cleanArtist, extraSlugs: extraSlugs)
        let cleanAudioExt = sanitizeExt(audioExt, fallback: "mp3")
        let audioPath = myId + "/" + UUID().uuidString.lowercased() + "." + cleanAudioExt
        let audioUrl = try await uploadObject(bucket: "community-audio", objectPath: audioPath, data: audioData, contentType: audioMime)
        var coverUrl = ""
        if let cover = coverData, !cover.isEmpty {
            guard cover.count <= 8 * 1024 * 1024 else { throw vmError("Обложка больше 8 МБ") }
            let cleanCoverExt = sanitizeExt(coverExt, fallback: "jpg")
            let coverPath = myId + "/" + UUID().uuidString.lowercased() + "." + cleanCoverExt
            coverUrl = try await uploadObject(bucket: "community-covers", objectPath: coverPath, data: cover, contentType: coverMime)
        }
        _ = try await request(
            "/rest/v1/community_tracks",
            method: "POST",
            body: [
                "title": cleanTitle,
                "artist": cleanArtist,
                "genre": genre.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Независимый" : genre.trimmingCharacters(in: .whitespacesAndNewlines),
                "description": String(description.prefix(500)),
                "social_link": socialLink.trimmingCharacters(in: .whitespacesAndNewlines),
                "duration_ms": max(0, Int(durationMs.rounded())),
                "audio_url": audioUrl,
                "cover_url": coverUrl.isEmpty ? (NSNull() as Any) : (coverUrl as Any),
            ],
            prefer: "return=minimal"
        )
    }

    private func sanitizeExt(_ raw: String, fallback: String) -> String {
        let clean = raw.lowercased().filter { $0.isLetter || $0.isNumber }
        if clean.isEmpty || clean.count > 5 { return fallback }
        return clean
    }

    func reportTrack(trackId: String, reason: String) async throws {
        guard let myId = session?.userId else { throw vmError("Войдите в аккаунт, чтобы отправить жалобу") }
        _ = try await request(
            "/rest/v1/track_reports",
            method: "POST",
            body: [
                "track_id": trackId,
                "reporter_id": myId,
                "reason": reason.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Жалоба на трек" : reason,
            ]
        )
    }
}
