#!/usr/bin/env python3
"""Static guard ensuring iOS user-facing errors use clean Russian copy instead of raw HTTP dumps."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
IOS_DIR = ROOT / "ios/VibeMusic"


def require(cond: bool, msg: str) -> None:
    if not cond:
        raise SystemExit(f"iOS clean-error check failed: {msg}")


supabase = (IOS_DIR / "SupabaseService.swift").read_text(encoding="utf-8")
itunes = (IOS_DIR / "ITunesAPI.swift").read_text(encoding="utf-8")
discovery = (IOS_DIR / "MusicDiscoveryAPI.swift").read_text(encoding="utf-8")
store = (IOS_DIR / "AppStore.swift").read_text(encoding="utf-8")
collection = (IOS_DIR / "LibraryCollectionView.swift").read_text(encoding="utf-8")
community = (IOS_DIR / "CommunityView.swift").read_text(encoding="utf-8")

require("func vmFriendlyError(" in supabase, "SupabaseService must define vmFriendlyError helper")
require('HTTP \\(status)' not in itunes, "ITunesAPI must not expose raw HTTP status codes to users")
require('HTTP \\(status)' not in discovery, "MusicDiscoveryAPI must not expose raw HTTP status codes to users")
require('HTTP \\(status)' not in supabase, "SupabaseService must not fall back to raw HTTP status codes")
require('HTTP \\(http.statusCode)' not in store, "AppStore downloadTrack must not show raw HTTP status codes")
require(
    "vmFriendlyError(error, fallback:" in store
    and "vmFriendlyError(error, fallback:" in collection
    and "vmFriendlyError(error, fallback:" in community,
    "iOS views and store must route user-facing errors through vmFriendlyError",
)

print("iOS clean Russian error checks passed")
