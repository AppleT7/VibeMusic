#!/usr/bin/env python3
"""Offline static guards for iOS parity invariants (mail.com, semver compare, SoundCloud theme)."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
supabase = (ROOT / "ios/VibeMusic/SupabaseService.swift").read_text(encoding="utf-8")
store = (ROOT / "ios/VibeMusic/AppStore.swift").read_text(encoding="utf-8")
theme = (ROOT / "ios/VibeMusic/Theme.swift").read_text(encoding="utf-8")
search_views = (ROOT / "ios/VibeMusic/HomeChartsSearchViews.swift").read_text(encoding="utf-8")


def require(cond: bool, msg: str) -> None:
    if not cond:
        raise SystemExit(f"iOS parity guard failed: {msg}")


require(
    '["mail.ru", "mail.com"].contains(domain)' in supabase,
    "iOS SupabaseService must allow legitimate mail.com email addresses",
)
require(
    "(2...4).contains(components.count)" in store and 'cleaned.hasPrefix("v")' in store,
    "iOS AppStore.isNewerAppVersion must normalize optional v prefix and validate 2..4 numeric segments",
)
require(
    "case soundcloud" in theme.lower() or "SOUNDCLOUD" in theme,
    "iOS Theme.swift must expose the SOUNDCLOUD preset",
)
require(
    'recentSearchesKey = "vm_recent_searches_v1"' in store
    and "func recordRecentSearch(" in store
    and "store.recentSearches" in search_views
    and "store.clearRecentSearches()" in search_views,
    "iOS search must persist and render recent search history chips",
)

print("iOS parity guards passed")
