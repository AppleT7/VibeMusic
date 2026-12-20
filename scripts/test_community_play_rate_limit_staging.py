#!/usr/bin/env python3
"""Exercise a real PostgREST rate-limit hook and prove it returns HTTP 429."""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

SUPABASE_URL = os.environ.get(
    "SUPABASE_URL",
    os.environ.get("SUPABASE_STAGING_URL", "https://aoajubarqgzoyfnaavhf.supabase.co"),
).strip().rstrip("/")
TARGET_NAME = os.environ.get("SUPABASE_TARGET_NAME", "Staging").strip() or "Supabase"
ANON_KEY = os.environ.get(
    "SUPABASE_ANON_KEY",
    os.environ.get("SUPABASE_STAGING_ANON_KEY", ""),
).strip()
NONEXISTENT_TRACK_ID = "00000000-0000-0000-0000-000000000000"


def is_rate_limit_response(error: urllib.error.HTTPError) -> bool:
    """Distinguish a real threshold rejection from fail-closed missing-IP 429."""
    try:
        payload = json.loads(error.read().decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError):
        return False
    return (
        error.code == 429
        and isinstance(payload, dict)
        and payload.get("code") == "PT429"
        and str(payload.get("message", "")).startswith("Too many community play-count requests")
    )


def main() -> int:
    if not ANON_KEY:
        raise SystemExit("Set SUPABASE_ANON_KEY (or SUPABASE_STAGING_ANON_KEY) for the HTTP smoke test")

    url = f"{SUPABASE_URL}/rest/v1/rpc/increment_community_track_play"
    payload = json.dumps({"p_track_id": NONEXISTENT_TRACK_ID}).encode("utf-8")
    headers = {
        "apikey": ANON_KEY,
        "Content-Type": "application/json",
        "Accept": "application/json",
    }
    # Match the app's auth-header behavior for legacy anon JWT vs publishable keys.
    if not ANON_KEY.startswith("sb_publishable_"):
        headers["Authorization"] = f"Bearer {ANON_KEY}"

    # A previous run may already have exhausted this runner's fixed IP bucket.
    # Accept only the explicit rate-limit message, never the missing-IP 429.
    first_request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(first_request, timeout=20) as response:
            body = response.read().decode("utf-8").strip()
            if response.status not in (200, 204):
                raise RuntimeError(f"unexpected HTTP status {response.status}")
            if body and json.loads(body) is not None:
                raise RuntimeError("nonexistent track unexpectedly returned a counter value")
    except urllib.error.HTTPError as error:
        if is_rate_limit_response(error):
            print(f"{TARGET_NAME} PostgREST HTTP smoke test passed (trusted IP was already at the guest threshold)")
            return 0
        raise SystemExit(
            f"{TARGET_NAME} smoke test could not pass its first guest request "
            f"(HTTP {error.code}); verify CF-Connecting-IP and the response format"
        ) from None
    except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as error:
        raise SystemExit(
            f"{TARGET_NAME} community play-count smoke test failed on first request: {type(error).__name__}"
        ) from None

    for attempt in range(2, 123):
        request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                body = response.read().decode("utf-8").strip()
                if response.status not in (200, 204):
                    raise RuntimeError(f"unexpected HTTP status {response.status}")
                if body and json.loads(body) is not None:
                    raise RuntimeError("nonexistent track unexpectedly returned a counter value")
        except urllib.error.HTTPError as error:
            if is_rate_limit_response(error):
                print(
                    f"{TARGET_NAME} PostgREST HTTP smoke test passed "
                    f"(first request allowed; request {attempt} returned the expected HTTP 429)"
                )
                return 0
            raise SystemExit(
                f"{TARGET_NAME} community play-count smoke test failed on request {attempt}: "
                f"HTTP {error.code} or unexpected error payload"
            ) from None
        except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as error:
            raise SystemExit(
                f"{TARGET_NAME} community play-count smoke test failed on request {attempt}: "
                f"{type(error).__name__}"
            ) from None

    raise SystemExit(f"{TARGET_NAME} rate limiter did not return HTTP 429 by guest request 122")


if __name__ == "__main__":
    sys.exit(main())
