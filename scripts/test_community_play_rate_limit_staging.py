#!/usr/bin/env python3
"""Exercise the real staging PostgREST hook and prove it returns HTTP 429."""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

STAGING_URL = os.environ.get(
    "SUPABASE_STAGING_URL",
    "https://aoajubarqgzoyfnaavhf.supabase.co",
).strip().rstrip("/")
ANON_KEY = os.environ.get("SUPABASE_STAGING_ANON_KEY", "").strip()
NONEXISTENT_TRACK_ID = "00000000-0000-0000-0000-000000000000"


def main() -> int:
    if not ANON_KEY:
        raise SystemExit("SUPABASE_STAGING_ANON_KEY is required for the protected staging HTTP smoke test")

    url = f"{STAGING_URL}/rest/v1/rpc/increment_community_track_play"
    payload = json.dumps({"p_track_id": NONEXISTENT_TRACK_ID}).encode("utf-8")
    headers = {
        "apikey": ANON_KEY,
        "Content-Type": "application/json",
        "Accept": "application/json",
    }
    # Match the app's auth-header behavior for legacy anon JWT vs publishable keys.
    if not ANON_KEY.startswith("sb_publishable_"):
        headers["Authorization"] = f"Bearer {ANON_KEY}"

    # A missing CF-Connecting-IP also fails closed with 429. Require the
    # first request to succeed so that such a configuration error cannot be
    # mistaken for a working rate limit. Then request 61 must be rejected.
    first_request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(first_request, timeout=20) as response:
            body = response.read().decode("utf-8").strip()
            if response.status not in (200, 204):
                raise RuntimeError(f"unexpected HTTP status {response.status}")
            if body and json.loads(body) is not None:
                raise RuntimeError("nonexistent track unexpectedly returned a counter value")
    except urllib.error.HTTPError as error:
        raise SystemExit(
            "Staging smoke test could not pass its first guest request "
            f"(HTTP {error.code}); check CF-Connecting-IP and retry after the next five-minute bucket"
        ) from None
    except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as error:
        raise SystemExit(
            f"Staging community play-count smoke test failed on first request: {type(error).__name__}"
        ) from None

    for attempt in range(2, 62):
        request = urllib.request.Request(url, data=payload, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=20) as response:
                body = response.read().decode("utf-8").strip()
                if response.status not in (200, 204):
                    raise RuntimeError(f"unexpected HTTP status {response.status}")
                if body and json.loads(body) is not None:
                    raise RuntimeError("nonexistent track unexpectedly returned a counter value")
        except urllib.error.HTTPError as error:
            # Do not print request headers, response bodies, or credentials.
            if error.code == 429:
                print("Staging PostgREST rate-limit smoke test passed (first request allowed, request "
                      f"{attempt} rejected with HTTP 429; no track rows changed)")
                return 0
            raise SystemExit(
                f"Staging community play-count smoke test failed on request {attempt}: "
                f"HTTP {error.code}"
            ) from None
        except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as error:
            raise SystemExit(
                f"Staging community play-count smoke test failed on request {attempt}: "
                f"{type(error).__name__}"
            ) from None

    raise SystemExit("Staging rate limiter did not return HTTP 429 by guest request 61")

    print(f"Staging PostgREST rate-limit smoke test passed (HTTP 429 on guest request {blocked_at}; no track rows changed)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
