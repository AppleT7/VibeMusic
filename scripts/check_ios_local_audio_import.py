#!/usr/bin/env python3
"""Static safeguards for the device-local iOS audio importer."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP_STORE = (ROOT / "ios/VibeMusic/AppStore.swift").read_text(encoding="utf-8")
LIBRARY = (ROOT / "ios/VibeMusic/LibraryCollectionView.swift").read_text(encoding="utf-8")

def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(message)

require("import AVFoundation" in APP_STORE, "iOS local audio importer must use AVFoundation")
require("@Published var localAudioTracks: [VMTrack] = []" in APP_STORE, "local audio list must be device-local state")
require('key: "vm.localAudioTracks"' in APP_STORE, "local audio metadata must persist separately")
require(".applicationSupportDirectory" in APP_STORE, "audio bytes must be copied into app-local storage")
require("ImportedAudio" in APP_STORE, "audio files must use a dedicated local folder")
require("isExcludedFromBackup = true" in APP_STORE, "imported audio folder must be excluded from device cloud backup")
require("startAccessingSecurityScopedResource()" in APP_STORE, "file-provider access must be acquired")
require("stopAccessingSecurityScopedResource()" in APP_STORE, "file-provider access must be released")
require("FileManager.default.copyItem(at: source, to: destination)" in APP_STORE, "selected files must be copied into app storage")

persist_start = APP_STORE.find("func persistCollection(")
persist_end = APP_STORE.find("private func favoriteMutation", persist_start)
require(persist_start >= 0 and persist_end > persist_start, "could not locate cloud collection persistence boundary")
persist_body = APP_STORE[persist_start:persist_end]
require("localAudioTracks" not in persist_body, "local audio files must not be added to account collection sync")

import_start = APP_STORE.find("func importLocalAudioFiles(")
import_end = APP_STORE.find("func removeLocalAudioFile(", import_start)
require(import_start >= 0 and import_end > import_start, "local audio import method is missing")
import_body = APP_STORE[import_start:import_end]
require("api." not in import_body and "librarySyncEngine" not in import_body, "local file import must not call cloud APIs")

require(".fileImporter(" in LIBRARY, "iOS library must expose a document picker")
require("allowedContentTypes: [.audio]" in LIBRARY, "iOS document picker must be limited to audio")
require("store.localAudioTracks" in LIBRARY, "iOS library must display imported audio")

print("iOS local audio import privacy and persistence checks passed.")
