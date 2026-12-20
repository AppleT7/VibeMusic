#!/usr/bin/env python3
"""Verify common EQ target curves are mapped to VLC's fixed band centres."""

import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
desktop = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/ScreensAccountSettings.kt").read_text(encoding="utf-8")
ios = (ROOT / "ios/VibeMusic/VMAudioEqualizer.swift").read_text(encoding="utf-8")
pwa = (ROOT / "web-pwa/js/music.js").read_text(encoding="utf-8")
android = (ROOT / "app/src/main/java/com/vibemusic/app/player/SharedEqPresets.kt").read_text(encoding="utf-8")
android_ui = (ROOT / "app/src/main/java/com/vibemusic/app/ui/components/EqualizerSheet.kt").read_text(encoding="utf-8")
android_manager = (ROOT / "app/src/main/java/com/vibemusic/app/player/EqualizerManager.kt").read_text(encoding="utf-8")

source_freqs = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]
profiles = {
    "Ровный": {
        "key": "flat",
        "values": [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
        "swift": "case .flat: return Array(repeating: 0, count: 10)",
        "pwa": "flat: { title: 'Ровный', gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] }",
    },
    "Бас": {
        "key": "bass",
        "values": [5, 4, 3, 1, 0, 0, 0, 0, 1, 1],
        "swift": "case .bass: return [5, 4, 3, 1, 0, 0, 0, 0, 1, 1]",
        "pwa": "bass: { title: 'Бас', gains: [5, 4, 3, 1, 0, 0, 0, 0, 1, 1] }",
    },
    "Меньше баса": {
        "key": "bassCut",
        "values": [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0],
        "swift": "case .bassCut: return [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0]",
        "pwa": "bassCut: { title: 'Меньше баса', gains: [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0] }",
    },
    "Вокал": {
        "key": "vocal",
        "values": [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2],
        "swift": "case .vocal: return [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2]",
        "pwa": "vocal: { title: 'Вокал', gains: [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2] }",
    },
    "Рок": {
        "key": "rock",
        "values": [4, 3, -1, -3, -1, 2, 4, 4, 2, 2],
        "swift": "case .rock: return [4, 3, -1, -3, -1, 2, 4, 4, 2, 2]",
        "pwa": "rock: { title: 'Рок', gains: [4, 3, -1, -3, -1, 2, 4, 4, 2, 2] }",
    },
    "Высокие": {
        "key": "treble",
        "values": [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5],
        "swift": "case .treble: return [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5]",
        "pwa": "treble: { title: 'Высокие', gains: [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5] }",
    },
}


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"Cross-platform EQ preset check failed: {message}")


# VLC exposes fixed band centres. Parse the labels used by the Desktop UI and
# interpolate the common 31–16000 Hz target curves in log-frequency space.
freq_match = re.search(r"val eqFreqs = listOf\((.*?)\)", desktop, re.S)
require(freq_match is not None, "Desktop EQ centre frequencies are not declared")
labels = re.findall(r'"([^"]+)"', freq_match.group(1))
require(len(labels) == 10, "Desktop VLC UI must expose ten frequency labels")


def parse_frequency(label: str) -> float:
    return float(label[:-1]) * 1000 if label.lower().endswith("k") else float(label)


vlc_freqs = [parse_frequency(label) for label in labels]
require("const EQ_FREQUENCIES = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]" in pwa,
        "PWA target frequency grid changed unexpectedly")
require("private static let frequencies: [Double] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]" in ios,
        "iOS target frequency grid changed unexpectedly")
require(vlc_freqs == [60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000],
        f"Unexpected VLC band centres: {vlc_freqs}")


def interpolate_log_frequency(values: list[float], target_hz: float) -> float:
    x = math.log2(target_hz)
    if target_hz <= source_freqs[0]:
        return float(values[0])
    if target_hz >= source_freqs[-1]:
        return float(values[-1])
    for index in range(len(source_freqs) - 1):
        left = source_freqs[index]
        right = source_freqs[index + 1]
        if left <= target_hz <= right:
            t = (x - math.log2(left)) / (math.log2(right) - math.log2(left))
            return round(values[index] + (values[index + 1] - values[index]) * t, 1)
    raise AssertionError("Target frequency was not bracketed")


for label, profile in profiles.items():
    require(profile["pwa"] in pwa, f"PWA preset '{label}' is missing or changed")
    require(profile["swift"] in ios, f"iOS preset '{label}' is missing or changed")

    android_values = "SharedEqPreset(\"" + profile["key"] + "\", \"" + label + "\", listOf(" + ", ".join(f"{value:.1f}f" if value % 1 else f"{value:.0f}f" for value in profile["values"]) + "))"
    require(android_values in android, f"Android target curve '{label}' is missing or changed")
    match = re.search(
        rf'"{re.escape(label)}" to listOf\(([^)]*)\)',
        desktop,
    )
    require(match is not None, f"Desktop preset '{label}' is missing")
    actual = [float(token.strip().removesuffix("f")) for token in match.group(1).split(",")]
    expected = [interpolate_log_frequency(profile["values"], freq) for freq in vlc_freqs]
    require(len(actual) == 10, f"Desktop preset '{label}' does not contain ten bands")
    require(actual == expected,
            f"Desktop preset '{label}' is not mapped to VLC's band centres: expected {expected}, got {actual}")
    print(f"PASS: {label} target curve is mapped to Desktop/VLC band centres")


require("SharedEqPresets.all.forEach" in android_ui and "EqualizerManager.applySharedEqPreset(preset)" in android_ui,
        "Android UI must expose the shared profiles without removing its device-specific rows")
require('selected = state.dspPresetName == "VibeMusic: ${preset.name}"' in android_ui,
        "Android shared-profile selection must not collide with AutoEQ profile names")
require('currentDspPresetName = "VibeMusic: ${preset.name}"' in android_manager,
        "Android shared-profile state must use a distinct identifier from device AutoEQ")
require("SharedEqPresets.mapToFrequencies(preset, frequenciesHz)" in android_manager,
        "Android must map common profiles to the active hardware band centres")
print("Cross-platform EQ preset mapping checks passed.")
