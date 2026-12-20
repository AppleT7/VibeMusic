#!/usr/bin/env python3
"""Verify the six user-facing VLC EQ presets match the PWA/iOS preset curves."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
desktop = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/ScreensAccountSettings.kt").read_text(encoding="utf-8")
ios = (ROOT / "ios/VibeMusic/VMAudioEqualizer.swift").read_text(encoding="utf-8")
pwa = (ROOT / "web-pwa/js/music.js").read_text(encoding="utf-8")

checks = {
    "flat": ("Ровный", "flat: { title: 'Ровный', gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] }", "case .flat: return Array(repeating: 0, count: 10)", '"Ровный" to List(10) { 0f }'),
    "bass": ("Бас", "bass: { title: 'Бас', gains: [5, 4, 3, 1, 0, 0, 0, 0, 1, 1] }", "case .bass: return [5, 4, 3, 1, 0, 0, 0, 0, 1, 1]", '"Бас" to listOf(5f, 4f, 3f, 1f, 0f, 0f, 0f, 0f, 1f, 1f)'),
    "bass cut": ("Меньше баса", "bassCut: { title: 'Меньше баса', gains: [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0] }", "case .bassCut: return [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0]", '"Меньше баса" to listOf(-5f, -4f, -3f, -1f, 0f, 0f, 0f, 0f, 0f, 0f)'),
    "vocal": ("Вокал", "vocal: { title: 'Вокал', gains: [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2] }", "case .vocal: return [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2]", '"Вокал" to listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f)'),
    "rock": ("Рок", "rock: { title: 'Рок', gains: [4, 3, -1, -3, -1, 2, 4, 4, 2, 2] }", "case .rock: return [4, 3, -1, -3, -1, 2, 4, 4, 2, 2]", '"Рок" to listOf(4f, 3f, -1f, -3f, -1f, 2f, 4f, 4f, 2f, 2f)'),
    "treble": ("Высокие", "treble: { title: 'Высокие', gains: [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5] }", "case .treble: return [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5]", '"Высокие" to listOf(-1f, -1f, -1f, 0f, 0f, 1f, 2f, 3f, 4f, 5f)'),
}

for name, (label, pwa_curve, ios_curve, desktop_curve) in checks.items():
    missing = []
    if pwa_curve not in pwa:
        missing.append("PWA")
    if ios_curve not in ios:
        missing.append("iOS")
    if desktop_curve not in desktop:
        missing.append("Desktop/VLC")
    if missing:
        raise SystemExit(f"EQ preset '{name}' does not match across: {', '.join(missing)}")
    print(f"PASS: {name} preset matches across PWA, iOS and Desktop")

print("Cross-platform EQ preset parity checks passed.")
