#!/usr/bin/env python3
"""Static integration guards for the native iOS 10-band player equalizer."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
eq = (ROOT / "ios/VibeMusic/VMAudioEqualizer.swift").read_text(encoding="utf-8")
service = (ROOT / "ios/VibeMusic/PlayerService.swift").read_text(encoding="utf-8")
player_view = (ROOT / "ios/VibeMusic/PlayerView.swift").read_text(encoding="utf-8")
ui = (ROOT / "ios/VibeMusic/VMAudioEqualizerView.swift").read_text(encoding="utf-8")


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"iOS equalizer check failed: {message}")


require(
    "[31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]" in eq,
    "the DSP must expose all ten expected frequency bands",
)
require("private struct VMBiquad" in eq and "mutating func process" in eq,
        "a real biquad DSP stage must process samples")
require("MTAudioProcessingTapCreate(" in eq and "MTAudioProcessingTapGetSourceAudio(" in eq,
        "the audio tap must retrieve and process decoded samples")
require("MTAudioProcessingTapCreate(" in eq,
        "file audio must use the stable AVFoundation tap API")
require("if url.pathExtension.lowercased() == \"m3u8\"" in eq
        and "Эквалайзер для HLS-потоков пока недоступен" in eq,
        "HLS must remain on the safe unprocessed playback path")
require("MTAudioProcessingTapCreateWithPreferredFormat" not in eq
        and "AVAudioMixInputParametersTrackID" not in eq,
        "the build must not reference APIs absent from the current Xcode SDK")
require("VMAudioEQTapState.normalized" in service,
        "stored gains must be normalized before configuring the player")
require("item.audioMix = equalizer.mix" in service,
        "the generated audio mix must be attached to the AVPlayerItem")
require("VMAudioEqualizer.makeAudioMix" in service,
        "the native player must create the EQ audio mix")
require("activeEqualizerStates.forEach { $0.update(gains:" in service,
 require(service.count("playbackAttempt == thisAttempt") >= 4,
        "every async stream/EQ preparation boundary must reject stale playback attempts, including reselecting the same track")
        "live UI changes must reach every audio-track processing state")
require("equalizer.states.forEach {" in service and "$0.update(gains: equalizerBands, enabled: equalizerEnabled)" in service,
        "EQ changes made during async audio-mix setup must be applied before attaching the new item")
require("states: [VMAudioEQTapState]" in eq and "let state = VMAudioEQTapState(gains: gains, enabled: enabled)" in eq,
        "each audio track must own an independent DSP state")
require("EQ failure must never prevent ordinary playback" in service,
        "EQ initialization errors must not block base playback")
require("player.current" in player_view and "showEqualizer" in player_view,
        "the player must expose the EQ sheet")
require("VMEQPreset.allCases" in ui and "setEqualizerBand" in ui,
        "the UI must expose presets and interactive band controls")
require("store.player.resetEqualizer()" in ui,
        "the UI must expose a reset action")

print("iOS equalizer integration checks passed")
