#!/usr/bin/env python3
"""Regression guards for Desktop community-chart diagnostics and request races."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
controller = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/AppController.kt").read_text(encoding="utf-8")
supabase = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/net/SupabaseClient.kt").read_text(encoding="utf-8")
screen = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/ScreensSocial.kt").read_text(encoding="utf-8")
client = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/net/SupabaseClient.kt").read_text(encoding="utf-8")
baseline = (ROOT / "supabase/migrations/20261219235909_application_schema_baseline.sql").read_text(encoding="utf-8")


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"Desktop community diagnostics check failed: {message}")


require("var communityError by mutableStateOf<String?>(null)" in controller,
        "community loading errors must be observable by the UI")
require("var communityEndpointHost by mutableStateOf<String?>(null)" in controller,
        "the UI must know which backend host was queried")
require("private var communityRequestId = 0L" in controller,
        "community reloads need a monotonically increasing request identity")
require("val requestId = ++communityRequestId" in controller,
        "each reload must capture its own request identity")
require("if (requestId != communityRequestId) return@launch" in controller,
        "late responses from a previous backend must not overwrite newer data")
require("communityError = error.message" in controller,
        "the fetch failure must be retained for inline diagnostics")
require("/rest/v1/community_tracks?moderation_status=eq.approved" in supabase,
        "the Desktop community request must use the canonical table name")
require("/rest/v1/comunity_tracks" not in supabase and "/rest/v1/public_comunity_tracks" not in supabase,
        "the Desktop client must not request the misspelled legacy table name")
require("msg.contains(\"schema cache\", true)" in client and "базовая миграция VibeMusic" in client,
        "PostgREST missing-community-table errors must explain the base-schema cause")
require("Не удалось загрузить общий чарт" in screen,
        "the screen must show a visible community loading failure")
require("c.communityEndpointHost" in screen and "c.communityError" in screen,
        "the error panel must expose the current endpoint host and useful error")
require("c.refreshCommunity()" in screen and 'c.navigate("settings")' in screen,
        "the error state must provide retry and settings actions")
require("communityError != null" in screen,
        "an empty failed response must not be presented as a successfully empty chart")
require("create table if not exists public.community_tracks" in baseline,
        "the staging baseline migration must include the shared community table")

print("Desktop community diagnostics checks passed")
