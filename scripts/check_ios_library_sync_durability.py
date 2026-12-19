#!/usr/bin/env python3
"""Guard the iOS library-sync inbox/collection durability contract."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENGINE = (ROOT / "ios/VibeMusic/LibrarySyncEngine.swift").read_text(encoding="utf-8")
STORE = (ROOT / "ios/VibeMusic/AppStore.swift").read_text(encoding="utf-8")


def section(source: str, start: str, end: str) -> str:
    start_at = source.find(start)
    if start_at < 0:
        raise AssertionError(f"missing section start: {start}")
    end_at = source.find(end, start_at + len(start))
    if end_at < 0:
        raise AssertionError(f"missing section end: {end}")
    return source[start_at:end_at]


result_type = section(ENGINE, "struct VMCollectionSyncResult {", "@MainActor")
assert "var inboxThroughRevision: Int64?" in result_type

sync_once = section(ENGINE, "    func syncOnce(", "    private func assertAccount(")
assert "inboxThroughRevision: state.inbox.map { $0.serverRevision }.max()" in sync_once
assert "applied += count" in sync_once
assert "var appliedThroughRevision = state.inbox.map { $0.serverRevision }.max()" in sync_once
assert "afterRevision: appliedThroughRevision" in sync_once
assert "appliedThroughRevision = state.inbox.map { $0.serverRevision }.max() ?? appliedThroughRevision" in sync_once

pull_page = section(ENGINE, "    private func pullPage(", "    private func applyInbox(")
assert "guard state.inbox.isEmpty else { return 0 }" not in pull_page
assert "maxInbox" in pull_page
assert "let availableCapacity = maxInbox - state.inbox.count" in pull_page
assert "guard availableCapacity > 0 else { return 0 }" in pull_page
assert "min(limit, availableCapacity)" in pull_page

apply_inbox = section(ENGINE, "    private func applyInbox(", "    private func snapshotFromPayload(")
assert "nextState.inbox.removeAll()" not in apply_inbox
assert "Keep the durable inbox until AppStore confirms collection persistence." in apply_inbox
assert "afterRevision == nil || $0.serverRevision > afterRevision!" in apply_inbox

playlist_item = section(ENGINE, '            case "playlist_item":', '            case "history_event":')
assert "if deleted {" in playlist_item
assert "if let idx = nextPlaylists.firstIndex" in playlist_item
assert "let snapshot = nextState.tracks[cloudTrackId.lowercased()]" in playlist_item

ack = section(ENGINE, "    func acknowledgeAppliedInbox(", "    private func bootstrapOperationKey(")
assert "state.inbox.filter { $0.serverRevision > throughRevision }" in ack
assert "JSONEncoder().encode(state)" in ack
assert "defaults.set(data, forKey: stateKey(userId))" in ack

persist = section(STORE, "    private func persistCollection(", "    private func favoriteMutation(")
assert "-> Bool" in persist
assert "guard let favoriteData" in persist
assert 'defaults.set(favoriteData, forKey: "vm.favoriteTracks")' in persist
assert 'defaults.set(playlistsData, forKey: "vm.playlists")' in persist
assert 'defaults.set(historyData, forKey: "vm.playHistory")' in persist
assert "return true" in persist

sync_library = section(STORE, "    func syncLibrary() {", "    private func mergeConcurrentCollectionChanges(")
persist_at = sync_library.find("guard persistCollection() else")
ack_at = sync_library.find("acknowledgeAppliedInbox(")
assert persist_at >= 0 and ack_at > persist_at, "inbox must be acknowledged after successful collection persistence"

print("iOS library-sync durability contract: OK")
