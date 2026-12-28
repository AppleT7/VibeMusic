import SwiftUI

extension Color {
    init(argb: UInt32) {
        let a = Double((argb >> 24) & 0xFF) / 255.0
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

struct HudElementLayout: Equatable {
    var x: Double
    var y: Double
    var scale: Double
    var alpha: Double
    var visible: Bool

    init(x: Double, y: Double, scale: Double = 1, alpha: Double = 1, visible: Bool = true) {
        self.x = x
        self.y = y
        self.scale = scale
        self.alpha = alpha
        self.visible = visible
    }
}

struct VMTheme: Equatable {
    var preset: String
    var accent: UInt32
    var bg: UInt32
    var surface: UInt32
    var card: UInt32
    var text: UInt32
    var radius: Double
    var cardRadius: Double
    var fontScale: Double
    var buttonScale: Double
    var playerLayout: String
    var visualizer: String
    var seekbar: String
    var dockActions: [String]
    var hudLayouts: [String: HudElementLayout]

    struct PresetInfo {
        let label: String
        let sub: String
        let accent: UInt32
        let bg: UInt32
        let surface: UInt32
        let card: UInt32
        let text: UInt32
        let radius: Double
        let cardRadius: Double
    }

    static let presets: [(key: String, info: PresetInfo)] = [
        ("VIBEMUSIC", PresetInfo(label: "VibeMusic", sub: "Стекло и неон", accent: 0xFF1ED760, bg: 0xFF121212, surface: 0xFF181818, card: 0xFF212121, text: 0xFFFFFFFF, radius: 12, cardRadius: 16)),
        ("YANDEX", PresetInfo(label: "Яндекс Музыка", sub: "Волна, янтарь, точка", accent: 0xFFFFCC00, bg: 0xFF0E0D0C, surface: 0xFF171513, card: 0xFF221F1C, text: 0xFFFFFFFF, radius: 18, cardRadius: 22)),
        ("APPLE", PresetInfo(label: "Apple Music", sub: "Крупный iOS-стиль", accent: 0xFFFA243C, bg: 0xFF000000, surface: 0xFF0D0D0F, card: 0xFF1C1C22, text: 0xFFFFFFFF, radius: 14, cardRadius: 16)),
        ("SPOTIFY", PresetInfo(label: "Spotify", sub: "Плоский минимал", accent: 0xFF1DB954, bg: 0xFF121212, surface: 0xFF181818, card: 0xFF242424, text: 0xFFFFFFFF, radius: 8, cardRadius: 10)),
        ("SOUNDCLOUD", PresetInfo(label: "SoundCloud", sub: "Оранжевая волна", accent: 0xFFFF5500, bg: 0xFF111111, surface: 0xFF1A1A1A, card: 0xFF242424, text: 0xFFFFFFFF, radius: 6, cardRadius: 8)),
        ("DEEZER", PresetInfo(label: "Deezer", sub: "Flow-кольцо, ультрафиолет", accent: 0xFFA238FF, bg: 0xFF0B0712, surface: 0xFF140D21, card: 0xFF1F1533, text: 0xFFFFFFFF, radius: 14, cardRadius: 16)),
    ]

    static var defaultPalette: [(name: String, label: String)] {
        presets.map { (name: $0.key, label: $0.info.label) }
    }

    static func fromPreset(_ name: String) -> VMTheme {
        let key = presets.contains(where: { $0.key == name }) ? name : "VIBEMUSIC"
        let info = presets.first(where: { $0.key == key })?.info ?? presets[0].info
        return VMTheme(
            preset: key,
            accent: info.accent, bg: info.bg, surface: info.surface, card: info.card, text: info.text,
            radius: info.radius, cardRadius: info.cardRadius,
            fontScale: 1, buttonScale: 1,
            playerLayout: "CLASSIC", visualizer: "BARS", seekbar: "SLIDER",
            dockActions: ["LYRICS", "SPEED", "EQUALIZER", "OUTPUT", "SLEEP", "MORE"],
            hudLayouts: [:]
        )
    }

    static func info(forPreset key: String) -> PresetInfo? {
        presets.first(where: { $0.key == key })?.info
    }

    static let defaultHudLayouts: [String: HudElementLayout] = [
        "VISUALIZER_RING": HudElementLayout(x: 0.5, y: 0.12, scale: 1, alpha: 0.85, visible: false),
        "ARTWORK": HudElementLayout(x: 0.5, y: 0.28, scale: 1),
        "TITLE_ARTIST": HudElementLayout(x: 0.5, y: 0.47, scale: 1),
        "FAVORITE_BTN": HudElementLayout(x: 0.82, y: 0.47, scale: 0.9),
        "OUTPUT_BTN": HudElementLayout(x: 0.18, y: 0.47, scale: 0.9),
        "SEEKBAR": HudElementLayout(x: 0.5, y: 0.54, scale: 1),
        "SHUFFLE_BTN": HudElementLayout(x: 0.14, y: 0.63, scale: 0.9),
        "PREV_BTN": HudElementLayout(x: 0.34, y: 0.63, scale: 1),
        "PLAY_PAUSE": HudElementLayout(x: 0.5, y: 0.63, scale: 1.15),
        "NEXT_BTN": HudElementLayout(x: 0.66, y: 0.63, scale: 1),
        "REPEAT_BTN": HudElementLayout(x: 0.86, y: 0.63, scale: 0.9),
        "LYRICS_PILL": HudElementLayout(x: 0.2, y: 0.73, scale: 0.9, visible: false),
        "EQ_BTN": HudElementLayout(x: 0.38, y: 0.73, scale: 0.9, visible: false),
        "SPEED_BTN": HudElementLayout(x: 0.56, y: 0.73, scale: 0.9, visible: false),
        "TIMER_BTN": HudElementLayout(x: 0.74, y: 0.73, scale: 0.9, visible: false),
        "SHARE_BTN": HudElementLayout(x: 0.9, y: 0.73, scale: 0.9),
    ]

    static let hudPresets: [(key: String, name: String, layouts: [String: HudElementLayout])] = [
        ("classic", "Классика", [:]),
        ("bottom", "Одной рукой снизу", [
            "ARTWORK": HudElementLayout(x: 0.5, y: 0.30, scale: 1, alpha: 1, visible: true),
            "TITLE_ARTIST": HudElementLayout(x: 0.5, y: 0.66, scale: 1, alpha: 1, visible: true),
            "SEEKBAR": HudElementLayout(x: 0.5, y: 0.75, scale: 1, alpha: 1, visible: true),
            "SHUFFLE_BTN": HudElementLayout(x: 0.12, y: 0.86, scale: 0.8, alpha: 0.9, visible: true),
            "PREV_BTN": HudElementLayout(x: 0.24, y: 0.86, scale: 1, alpha: 1, visible: true),
            "PLAY_PAUSE": HudElementLayout(x: 0.5, y: 0.86, scale: 1.12, alpha: 1, visible: true),
            "NEXT_BTN": HudElementLayout(x: 0.76, y: 0.86, scale: 1, alpha: 1, visible: true),
            "REPEAT_BTN": HudElementLayout(x: 0.88, y: 0.86, scale: 0.8, alpha: 0.9, visible: true),
            "FAVORITE_BTN": HudElementLayout(x: 0.84, y: 0.58, scale: 0.9, alpha: 1, visible: true),
            "OUTPUT_BTN": HudElementLayout(x: 0.16, y: 0.58, scale: 0.8, alpha: 0.85, visible: false),
        ]),
        ("minimal", "Минимал-клип", [
            "ARTWORK": HudElementLayout(x: 0.16, y: 0.14, scale: 0.4, alpha: 1, visible: true),
            "TITLE_ARTIST": HudElementLayout(x: 0.56, y: 0.13, scale: 0.85, alpha: 1, visible: true),
            "SEEKBAR": HudElementLayout(x: 0.5, y: 0.78, scale: 1, alpha: 0.85, visible: true),
            "PREV_BTN": HudElementLayout(x: 0.28, y: 0.88, scale: 0.85, alpha: 1, visible: true),
            "PLAY_PAUSE": HudElementLayout(x: 0.5, y: 0.88, scale: 1.05, alpha: 1, visible: true),
            "NEXT_BTN": HudElementLayout(x: 0.72, y: 0.88, scale: 0.85, alpha: 1, visible: true),
            "FAVORITE_BTN": HudElementLayout(x: 0.87, y: 0.88, scale: 0.9, alpha: 0.9, visible: true),
            "SHUFFLE_BTN": HudElementLayout(x: 0.5, y: 0.5, scale: 0.8, alpha: 0.7, visible: false),
            "REPEAT_BTN": HudElementLayout(x: 0.5, y: 0.5, scale: 0.8, alpha: 0.7, visible: false),
            "VISUALIZER_RING": HudElementLayout(x: 0.5, y: 0.5, scale: 0.6, alpha: 0.5, visible: false),
        ]),
        ("cyber", "Кибер-HUD", [
            "VISUALIZER_RING": HudElementLayout(x: 0.5, y: 0.30, scale: 1.15, alpha: 0.9, visible: true),
            "ARTWORK": HudElementLayout(x: 0.5, y: 0.30, scale: 0.72, alpha: 1, visible: true),
            "TITLE_ARTIST": HudElementLayout(x: 0.5, y: 0.52, scale: 1, alpha: 1, visible: true),
            "SEEKBAR": HudElementLayout(x: 0.5, y: 0.58, scale: 1, alpha: 0.95, visible: true),
            "SHUFFLE_BTN": HudElementLayout(x: 0.14, y: 0.68, scale: 0.85, alpha: 0.9, visible: true),
            "PREV_BTN": HudElementLayout(x: 0.32, y: 0.68, scale: 0.9, alpha: 0.9, visible: true),
            "PLAY_PAUSE": HudElementLayout(x: 0.5, y: 0.68, scale: 1.15, alpha: 1, visible: true),
            "NEXT_BTN": HudElementLayout(x: 0.68, y: 0.68, scale: 0.9, alpha: 0.9, visible: true),
            "REPEAT_BTN": HudElementLayout(x: 0.86, y: 0.68, scale: 0.85, alpha: 0.9, visible: true),
            "FAVORITE_BTN": HudElementLayout(x: 0.82, y: 0.44, scale: 0.95, alpha: 1, visible: true),
            "OUTPUT_BTN": HudElementLayout(x: 0.18, y: 0.44, scale: 0.95, alpha: 1, visible: true),
            "LYRICS_PILL": HudElementLayout(x: 0.2, y: 0.82, scale: 0.9, alpha: 1, visible: true),
            "EQ_BTN": HudElementLayout(x: 0.38, y: 0.82, scale: 0.9, alpha: 1, visible: true),
            "SPEED_BTN": HudElementLayout(x: 0.56, y: 0.82, scale: 0.9, alpha: 1, visible: true),
            "TIMER_BTN": HudElementLayout(x: 0.74, y: 0.82, scale: 0.9, alpha: 1, visible: true),
            "SHARE_BTN": HudElementLayout(x: 0.9, y: 0.82, scale: 0.9, alpha: 1, visible: true),
        ]),
    ]

    func hudLayout(_ id: String) -> HudElementLayout {
        if let l = hudLayouts[id] { return l }
        return VMTheme.defaultHudLayouts[id] ?? HudElementLayout(x: 0.5, y: 0.5, scale: 1, alpha: 1, visible: true)
    }

    var accentColor: Color { Color(argb: accent) }
    var bgColor: Color { Color(argb: bg) }
    var surfaceColor: Color { Color(argb: surface) }
    var cardColor: Color { Color(argb: card) }
    var textColor: Color { Color(argb: text) }

    func exportVm2() -> String {
        var obj: [String: Any] = [
            "version": 2,
            "stylePreset": preset,
            "accent": NSNumber(value: accent),
            "bg": NSNumber(value: bg),
            "surface": NSNumber(value: surface),
            "card": NSNumber(value: card),
            "text": NSNumber(value: text),
            "preset": preset,
            "fontScale": fontScale,
            "radius": radius,
            "cardRadius": cardRadius,
            "layout": playerLayout,
            "vis": visualizer,
            "seekbar": seekbar,
            "btnScale": buttonScale,
            "dockActions": dockActions.joined(separator: ","),
        ]
        if !hudLayouts.isEmpty {
            var layouts: [String: Any] = [:]
            for (id, l) in hudLayouts {
                layouts[id] = [
                    "x": l.x, "y": l.y, "scale": l.scale, "alpha": l.alpha, "visible": l.visible,
                ]
            }
            obj["hudLayouts"] = layouts
        }
        guard let data = try? JSONSerialization.data(withJSONObject: obj, options: [.sortedKeys]),
              let json = String(data: data, encoding: .utf8) else {
            return "VM2:" + vmBase64Encode("{}")
        }
        return "VM2:" + vmBase64Encode(json)
    }

    static func importVm(_ raw: String) throws -> VMTheme {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            throw NSError(domain: "VibeMusic", code: 1, userInfo: [NSLocalizedDescriptionKey: "Вставьте код VM2:/VM1: или JSON темы"])
        }
        var jsonStr: String
        if let range = trimmed.range(of: "VM[12]:[A-Za-z0-9+/=_-]+", options: .regularExpression) {
            let code = String(trimmed[range])
            guard let colon = code.firstIndex(of: ":"),
                  let decoded = vmBase64Decode(String(code[code.index(after: colon)...])) else {
                throw NSError(domain: "VibeMusic", code: 1, userInfo: [NSLocalizedDescriptionKey: "Повреждённый код темы"])
            }
            jsonStr = decoded
        } else if trimmed.hasPrefix("{") {
            jsonStr = trimmed
        } else {
            throw NSError(domain: "VibeMusic", code: 1, userInfo: [NSLocalizedDescriptionKey: "Формат темы не распознан: нужен код VM2:/VM1: или JSON"])
        }
        guard let data = jsonStr.data(using: .utf8),
              let parsed = try? JSONSerialization.jsonObject(with: data),
              let o = parsed as? [String: Any] else {
            throw NSError(domain: "VibeMusic", code: 1, userInfo: [NSLocalizedDescriptionKey: "Повреждённый код темы"])
        }
        let presetName = o.str("stylePreset", o.str("preset", "VIBEMUSIC"))
        var theme = VMTheme.fromPreset(presetName)
        if presetName != theme.preset { theme.preset = "VIBEMUSIC" }

        func num(_ any: Any?) -> Double? {
            if let n = any as? NSNumber { return n.doubleValue }
            if let s = any as? String, let d = Double(s) { return d }
            return nil
        }
        func argb(_ key: String, _ fallback: UInt32) -> UInt32 {
            guard let d = num(o[key]), d.isFinite, d >= 0 else { return fallback }
            return UInt32(truncatingIfNeeded: Int64(d))
        }
        theme.accent = argb("accent", theme.accent)
        theme.bg = argb("bg", theme.bg)
        theme.surface = argb("surface", theme.surface)
        theme.card = argb("card", theme.card)
        theme.text = argb("text", theme.text)
        if let v = num(o["radius"]) { theme.radius = min(28, max(0, v.rounded())) }
        if let v = num(o["cardRadius"]) { theme.cardRadius = min(28, max(0, v.rounded())) }
        if let v = num(o["fontScale"]) { theme.fontScale = min(1.35, max(0.8, v)) }
        if let v = num(o["btnScale"]) { theme.buttonScale = min(1.35, max(0.75, v)) }
        let layouts = ["CLASSIC", "FULLSCREEN", "VINYL", "MINIMAL", "CUSTOM_HUD"]
        if let l = o["layout"] as? String, layouts.contains(l) { theme.playerLayout = l }
        let visList = ["OFF", "BARS", "WAVE", "RING"]
        if let v = o["vis"] as? String, visList.contains(v) { theme.visualizer = v }
        let seekList = ["WAVEFORM", "SLIDER", "NEON"]
        if let s = o["seekbar"] as? String, seekList.contains(s) { theme.seekbar = s }
        if let dock = o["dockActions"] as? String, !dock.trimmingCharacters(in: .whitespaces).isEmpty {
            let parts = dock.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
            if !parts.isEmpty { theme.dockActions = parts }
        }
        if let rawLayouts = o["hudLayouts"] as? [String: Any] {
            var result: [String: HudElementLayout] = [:]
            for (id, value) in rawLayouts {
                guard let l = value as? [String: Any] else { continue }
                let x = min(1, max(0, num(l["x"]) ?? num(l["xFraction"]) ?? 0.5))
                let y = min(1, max(0, num(l["y"]) ?? num(l["yFraction"]) ?? 0.5))
                let scale = min(2.5, max(0.4, num(l["scale"]) ?? 1))
                let alpha = min(1, max(0.1, num(l["alpha"]) ?? 1))
                let visible = l["visible"] as? Bool ?? true
                result[id] = HudElementLayout(x: x, y: y, scale: scale, alpha: alpha, visible: visible)
            }
            theme.hudLayouts = result
        }
        return theme
    }
}
