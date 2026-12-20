#!/usr/bin/env python3
"""Regression guards for Desktop's persisted Supabase endpoint reset."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
controller = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/AppController.kt").read_text(encoding="utf-8")
settings = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/ui/ScreensAccountSettings.kt").read_text(encoding="utf-8")
prefs = (ROOT / "desktop/src/main/kotlin/com/vibemusic/desktop/core/Prefs.kt").read_text(encoding="utf-8")
build = (ROOT / "desktop/build.gradle.kts").read_text(encoding="utf-8")
release = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"Desktop backend reset check failed: {message}")


require("fun restoreBundledSupabaseConfig(): Boolean" in controller,
        "controller must expose an explicit bundled-backend reset")
require("AppBuildInfo.supabaseUrl.trim().trimEnd('/')" in controller,
        "reset must use the URL embedded in this build")
require("AppBuildInfo.supabaseAnonKey.trim()" in controller,
        "reset must restore the build's publishable/anon key")
require('rootLocal.getProperty("supabase.url")' in build and 'rootLocal.getProperty("supabase.anonKey")' in build,
        "Desktop build must embed server values from local.properties")
require("supabase.url=" + "$" + "{{ secrets.SUPABASE_URL }}" in release and
        "supabase.anonKey=" + "$" + "{{ secrets.SUPABASE_ANON_KEY }}" in release,
        "release workflow must populate local.properties from GitHub secrets")
require("updateSettings { it.copy(supabaseUrl = url, supabaseAnonKey = key) }" in controller,
        "reset must persist both server fields")
require("confirmBackendReset" in settings and "restoreBundledSupabaseConfig()" in settings,
        "the reset must require an explicit confirmation in Settings")
require("URI(c.settings.supabaseUrl).host" in settings,
        "the UI should show the current backend host without showing the key")
require("после сброса выйдите из него и войдите повторно" in settings,
        "the UI should explain sessions tied to a different project")
require("loaded.supabaseUrl.ifBlank { AppBuildInfo.supabaseUrl }" in prefs,
        "normal upgrades must not silently overwrite a user's configured backend")
require("loaded.supabaseAnonKey.ifBlank { AppBuildInfo.supabaseAnonKey }" in prefs,
        "normal upgrades must not silently overwrite a user's configured key")

print("Desktop backend reset checks passed")
