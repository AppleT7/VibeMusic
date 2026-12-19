#!/usr/bin/env python3
"""Two-account staging smoke test for the Supabase personal-library sync schema.

Requires two ordinary authenticated staging users. It deliberately does not accept
or use a service-role key. All test rows are left as tombstones so the smoke test
also verifies the change-feed delete protocol.
"""
from __future__ import annotations

import atexit
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime, timezone
from typing import Any


class ApiError(RuntimeError):
    def __init__(self, status: int, message: str):
        super().__init__(f"Supabase REST returned HTTP {status}: {message}")
        self.status = status


def required_env(name: str) -> str:
    value = os.environ.get(name, "").strip()
    if not value:
        raise RuntimeError(f"Required staging environment variable is missing: {name}")
    return value


def canonical_uuid(value: str, label: str) -> str:
    try:
        return str(uuid.UUID(value))
    except (ValueError, AttributeError, TypeError) as exc:
        raise RuntimeError(f"{label} must be a UUID") from exc


def token_claims(token: str) -> dict[str, Any]:
    """Read JWT claims for local safety checks; Supabase still verifies the signature."""
    parts = token.split(".")
    if len(parts) != 3:
        raise RuntimeError("A staging access token is not a JWT")
    import base64

    payload = parts[1] + "=" * (-len(parts[1]) % 4)
    try:
        decoded = json.loads(base64.urlsafe_b64decode(payload.encode("ascii")))
    except Exception as exc:
        raise RuntimeError("Could not read staging access token claims") from exc
    if not isinstance(decoded, dict):
        raise RuntimeError("Staging access token claims are not a JSON object")
    return decoded


class SupabaseRest:
    def __init__(self, base_url: str, anon_key: str):
        self.base_url = base_url.rstrip("/")
        if not self.base_url.startswith("https://"):
            raise RuntimeError("Staging Supabase URL must use HTTPS")
        self.anon_key = anon_key

    def request(
        self,
        token: str,
        method: str,
        table: str,
        *,
        filters: dict[str, str] | None = None,
        select: str = "*",
        body: dict[str, Any] | None = None,
        expected: tuple[int, ...] = (200, 201, 204),
    ) -> Any:
        params: dict[str, str] = {"select": select}
        if filters:
            params.update(filters)
        query = urllib.parse.urlencode(params, quote_via=urllib.parse.quote)
        url = f"{self.base_url}/rest/v1/{table}?{query}"
        payload = None if body is None else json.dumps(body, separators=(",", ":")).encode("utf-8")
        headers = {
            "apikey": self.anon_key,
            "Authorization": "Bearer " + token,
            "Accept": "application/json",
        }
        if payload is not None:
            headers["Content-Type"] = "application/json"
            headers["Prefer"] = "return=representation"
        request = urllib.request.Request(url, data=payload, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=25) as response:
                raw = response.read().decode("utf-8")
                if response.status not in expected:
                    raise ApiError(response.status, "unexpected response status")
                if not raw:
                    return None
                try:
                    return json.loads(raw)
                except json.JSONDecodeError:
                    return raw
        except urllib.error.HTTPError as error:
            raw = error.read(2048).decode("utf-8", errors="replace")
            try:
                obj = json.loads(raw)
                message = str(obj.get("message") or obj.get("code") or "request rejected")
            except Exception:
                message = "request rejected"
            raise ApiError(error.code, message) from None
        except urllib.error.URLError as error:
            raise RuntimeError("Could not reach the staging Supabase REST endpoint") from error

    def sign_in_password(self, email: str, password: str) -> tuple[str, str]:
        url = self.base_url + "/auth/v1/token?grant_type=password"
        payload = json.dumps(
            {"email": email, "password": password},
            separators=(",", ":"),
        ).encode("utf-8")
        request = urllib.request.Request(
            url,
            data=payload,
            headers={
                "apikey": self.anon_key,
                "Content-Type": "application/json",
                "Accept": "application/json",
            },
            method="POST",
        )
        try:
            with urllib.request.urlopen(request, timeout=25) as response:
                data = json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as error:
            raw = error.read(2048).decode("utf-8", errors="replace")
            try:
                message = str(json.loads(raw).get("msg") or json.loads(raw).get("message") or "sign-in rejected")
            except Exception:
                message = "sign-in rejected"
            raise RuntimeError(f"Staging test-account sign-in failed (HTTP {error.code}): {message}") from None
        except (urllib.error.URLError, json.JSONDecodeError) as error:
            raise RuntimeError("Could not authenticate a staging test account") from error

        token = str(data.get("access_token") or "")
        user = data.get("user") or {}
        user_id = canonical_uuid(str(user.get("id") or ""), "Signed-in staging user ID")
        if not token:
            raise RuntimeError("Supabase Auth did not return an access token for a staging test account")
        return token, user_id


def rows(value: Any) -> list[dict[str, Any]]:
    if value is None:
        return []
    if not isinstance(value, list) or not all(isinstance(item, dict) for item in value):
        raise RuntimeError("Supabase returned an unexpected table response")
    return value


def one(value: Any, label: str) -> dict[str, Any]:
    result = rows(value)
    if len(result) != 1:
        raise RuntimeError(f"Expected one {label} row, received {len(result)}")
    return result[0]


def check(condition: bool, message: str) -> None:
    if not condition:
        raise RuntimeError(message)


def main() -> int:
    base_url = required_env("SUPABASE_STAGING_URL")
    expected_project_ref = required_env("SUPABASE_STAGING_PROJECT_REF")
    actual_host = urllib.parse.urlparse(base_url).hostname
    check(
        actual_host == f"{expected_project_ref}.supabase.co",
        "Refusing to run: SUPABASE_STAGING_URL does not match the explicitly configured staging project",
    )
    anon_key = required_env("SUPABASE_STAGING_ANON_KEY")
    api = SupabaseRest(base_url, anon_key)
    token_a, user_a = api.sign_in_password(
        required_env("SUPABASE_STAGING_USER_A_EMAIL"),
        required_env("SUPABASE_STAGING_USER_A_PASSWORD"),
    )
    token_b, user_b = api.sign_in_password(
        required_env("SUPABASE_STAGING_USER_B_EMAIL"),
        required_env("SUPABASE_STAGING_USER_B_PASSWORD"),
    )

    check(user_a != user_b, "The two staging accounts must be different users")
    claims_a = token_claims(token_a)
    claims_b = token_claims(token_b)
    check(claims_a.get("role") == "authenticated",
          "User A must use an ordinary authenticated JWT; service-role tokens are forbidden")
    check(claims_b.get("role") == "authenticated",
          "User B must use an ordinary authenticated JWT; service-role tokens are forbidden")
    check(canonical_uuid(str(claims_a.get("sub", "")), "User A JWT sub") == user_a,
          "User A access token does not match User A ID")
    check(canonical_uuid(str(claims_b.get("sub", "")), "User B JWT sub") == user_b,
          "User B access token does not match User B ID")

    cleanup_rows: list[tuple[str, str, str, str]] = []

    def remember_for_cleanup(token: str, table: str, key_column: str, row_id: str) -> None:
        cleanup_rows.append((token, table, key_column, row_id))

    def tombstone_created_rows() -> None:
        for cleanup_token, table, key_column, row_id in reversed(cleanup_rows):
            try:
                api.request(
                    cleanup_token,
                    "PATCH",
                    table,
                    filters={key_column: "eq." + row_id, "deleted_at": "is.null"},
                    select="deleted_at",
                    body={"deleted_at": datetime.now(timezone.utc).isoformat()},
                )
            except Exception:
                # Best effort only: keep the original smoke-test failure as the primary error.
                print(f"WARNING: Could not tombstone a staging test row in {table}.", file=sys.stderr)

    # Also run on assertion/network failures so partial tests do not leave active rows.
    atexit.register(tombstone_created_rows)

    test_id = uuid.uuid4()
    provider_track_id = str(test_id)
    track_title = f"VibeMusic staging smoke {test_id.hex[:10]}"
    playlist_id = str(uuid.uuid4())
    item_id = str(uuid.uuid4())
    history_id = str(uuid.uuid4())
    played_at = datetime.now(timezone.utc).isoformat()

    print("1/6 Verify no cross-account sync state is exposed before test writes.")
    own_a = rows(api.request(
        token_a, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_a},
        select="user_id,current_revision",
    ))
    own_b = rows(api.request(
        token_b, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_b},
        select="user_id,current_revision",
    ))
    check(all(row.get("user_id") == user_a for row in own_a), "User A received another account's sync state")
    check(all(row.get("user_id") == user_b for row in own_b), "User B received another account's sync state")
    hidden_before_a = rows(api.request(
        token_a, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_b},
        select="user_id,current_revision",
    ))
    hidden_before_b = rows(api.request(
        token_b, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_a},
        select="user_id,current_revision",
    ))
    check(not hidden_before_a and not hidden_before_b,
          "An account can read the other account's sync state before the test starts")

    baseline_rows = rows(api.request(
        token_a, "GET", "user_library_changes",
        filters={
            "user_id": "eq." + user_a,
            "order": "server_revision.desc",
            "limit": "1",
        },
        select="server_revision",
    ))
    baseline_revision = int(baseline_rows[0]["server_revision"]) if baseline_rows else 0

    print("2/6 Create a provider-backed library row and its dependent collection records.")
    track = one(api.request(
        token_a, "POST", "user_library_tracks",
        select="id,user_id,provider,provider_track_id,server_revision,deleted_at",
        body={
            "provider": "community",
            "provider_track_id": provider_track_id,
            "title": track_title,
            "artist": "VibeMusic staging test",
            "album": "Smoke tests",
            "artwork_url": "",
            "duration_ms": 180000,
        },
    ), "track")
    track_id = canonical_uuid(str(track["id"]), "Created track ID")
    remember_for_cleanup(token_a, "user_library_tracks", "id", track_id)
    check(track.get("user_id") == user_a, "The server did not stamp User A onto the inserted track")
    check(int(track.get("server_revision", 0)) > baseline_revision, "The track did not receive a server revision")

    user_b_track_id = str(uuid.uuid4())
    user_b_track = one(api.request(
        token_b, "POST", "user_library_tracks",
        select="id,user_id,provider,provider_track_id,server_revision",
        body={
            "provider": "community",
            "provider_track_id": user_b_track_id,
            "title": f"VibeMusic User B smoke {user_b_track_id[:8]}",
            "artist": "VibeMusic staging test B",
        },
    ), "User B track")
    user_b_cloud_track_id = canonical_uuid(str(user_b_track["id"]), "User B track ID")
    remember_for_cleanup(token_b, "user_library_tracks", "id", user_b_cloud_track_id)
    check(user_b_track.get("user_id") == user_b, "The server did not stamp User B onto User B's own row")

    own_a_state = one(api.request(
        token_a, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_a},
        select="user_id,current_revision",
    ), "User A sync state after a write")
    own_b_state = one(api.request(
        token_b, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_b},
        select="user_id,current_revision",
    ), "User B sync state after a write")
    check(own_a_state.get("user_id") == user_a and int(own_a_state.get("current_revision", 0)) > 0,
          "User A's sync cursor was not created or advanced")
    check(own_b_state.get("user_id") == user_b and int(own_b_state.get("current_revision", 0)) > 0,
          "User B's sync cursor was not created or advanced")
    hidden_a_state = rows(api.request(
        token_b, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_a},
        select="user_id,current_revision",
    ))
    hidden_b_state = rows(api.request(
        token_a, "GET", "user_library_sync_state",
        filters={"user_id": "eq." + user_b},
        select="user_id,current_revision",
    ))
    check(not hidden_a_state and not hidden_b_state,
          "A user can read another account's library sync cursor")

    own_b_track = one(api.request(
        token_b, "GET", "user_library_tracks",
        filters={"id": "eq." + user_b_cloud_track_id},
        select="id,user_id",
    ), "User B's own track")
    check(own_b_track.get("user_id") == user_b, "User B cannot read its own track")
    hidden_b_track = rows(api.request(
        token_a, "GET", "user_library_tracks",
        filters={"id": "eq." + user_b_cloud_track_id},
        select="id",
    ))
    check(not hidden_b_track, "User A can read User B's track")

    favorite = one(api.request(
        token_a, "POST", "user_library_favorites",
        select="track_id,user_id,server_revision,deleted_at",
        body={"track_id": track_id},
    ), "favorite")
    remember_for_cleanup(token_a, "user_library_favorites", "track_id", track_id)
    check(favorite.get("user_id") == user_a and favorite.get("track_id") == track_id,
          "The favorite row was not scoped to User A")

    playlist = one(api.request(
        token_a, "POST", "user_library_playlists",
        select="id,user_id,name,server_revision,deleted_at",
        body={"id": playlist_id, "name": "Staging sync smoke"},
    ), "playlist")
    remember_for_cleanup(token_a, "user_library_playlists", "id", playlist_id)
    check(playlist.get("user_id") == user_a, "The playlist was not scoped to User A")

    item = one(api.request(
        token_a, "POST", "user_library_playlist_items",
        select="id,user_id,playlist_id,track_id,position,server_revision,deleted_at",
        body={"id": item_id, "playlist_id": playlist_id, "track_id": track_id, "position": 1024},
    ), "playlist item")
    remember_for_cleanup(token_a, "user_library_playlist_items", "id", item_id)
    check(item.get("playlist_id") == playlist_id and item.get("track_id") == track_id,
          "The playlist item references the wrong parent rows")

    history = one(api.request(
        token_a, "POST", "user_library_history",
        select="id,user_id,track_id,played_at,server_revision,deleted_at",
        body={
            "id": history_id,
            "track_id": track_id,
            "played_at": played_at,
            "listened_ms": 42000,
            "completed": False,
        },
    ), "history event")
    remember_for_cleanup(token_a, "user_library_history", "id", history_id)
    check(history.get("user_id") == user_a, "The history event was not scoped to User A")

    print("3/6 Verify revision order, change-feed payloads and idempotent constraints.")
    feed = rows(api.request(
        token_a, "GET", "user_library_changes",
        filters={
            "user_id": "eq." + user_a,
            "server_revision": "gt." + str(baseline_revision),
            "order": "server_revision.asc",
        },
        select="server_revision,entity_type,entity_id,operation,payload",
    ))
    revisions = [int(row["server_revision"]) for row in feed]
    check(revisions == sorted(revisions) and len(revisions) == len(set(revisions)),
          "The user change feed contains duplicate or unordered revisions")
    expected = {
        ("track", track_id),
        ("favorite", track_id),
        ("playlist", playlist_id),
        ("playlist_item", item_id),
        ("history_event", history_id),
    }
    observed = {(row["entity_type"], str(row["entity_id"])) for row in feed}
    check(expected.issubset(observed), "The change feed is missing one or more collection entity types")
    for row in feed:
        payload = row.get("payload") or {}
        if str(row["entity_id"]) in {track_id, playlist_id, item_id, history_id} or row["entity_type"] == "favorite":
            check(payload.get("user_id") == user_a, "A change-feed payload has the wrong user_id")

    try:
        api.request(
            token_a, "POST", "user_library_favorites",
            select="track_id",
            body={"track_id": track_id},
        )
        raise RuntimeError("A duplicate favourite insert unexpectedly succeeded")
    except ApiError as error:
        check(error.status == 409, "A duplicate favourite did not return HTTP 409")

    print("4/6 Verify User B cannot read or modify User A's rows.")
    for table, row_id in (
        ("user_library_tracks", track_id),
        ("user_library_favorites", track_id),
        ("user_library_playlists", playlist_id),
        ("user_library_playlist_items", item_id),
        ("user_library_history", history_id),
    ):
        visible = rows(api.request(
            token_b, "GET", table,
            filters={"id": "eq." + row_id} if table != "user_library_favorites"
                else {"track_id": "eq." + row_id},
            select="*",
        ))
        check(not visible, f"User B can read User A's {table} row")

    foreign_feed = rows(api.request(
        token_b, "GET", "user_library_changes",
        filters={"user_id": "eq." + user_a, "entity_id": "eq." + track_id},
        select="server_revision,entity_type,entity_id",
    ))
    check(not foreign_feed, "User B can read User A's change-feed rows")

    own_b_feed = rows(api.request(
        token_b, "GET", "user_library_changes",
        filters={"user_id": "eq." + user_b, "entity_id": "eq." + user_b_cloud_track_id},
        select="server_revision,entity_type,entity_id,payload",
    ))
    check(any(row.get("entity_type") == "track" for row in own_b_feed),
          "User B cannot read its own change-feed row")
    hidden_b_feed = rows(api.request(
        token_a, "GET", "user_library_changes",
        filters={"user_id": "eq." + user_b, "entity_id": "eq." + user_b_cloud_track_id},
        select="server_revision,entity_type,entity_id",
    ))
    check(not hidden_b_feed, "User A can read User B's change-feed row")

    changed = rows(api.request(
        token_b, "PATCH", "user_library_playlists",
        filters={"id": "eq." + playlist_id},
        select="id,name",
        body={"name": "Tampered by User B"},
    ))
    check(not changed, "User B modified User A's playlist")

    try:
        api.request(
            token_b, "POST", "user_library_tracks",
            select="id",
            body={
                "user_id": user_a,
                "provider": "community",
                "provider_track_id": str(uuid.uuid4()),
                "title": "Foreign user injection",
                "artist": "Should be rejected",
            },
        )
        raise RuntimeError("User B unexpectedly inserted a row with User A's user_id")
    except ApiError as error:
        check(error.status in (400, 401, 403), "Forged user_id insert failed for an unexpected reason")

    unchanged = one(api.request(
        token_a, "GET", "user_library_playlists",
        filters={"id": "eq." + playlist_id},
        select="id,name,user_id",
    ), "playlist after cross-account write")
    check(unchanged.get("name") == "Staging sync smoke" and unchanged.get("user_id") == user_a,
          "User B's attempted write changed User A's playlist")

    print("5/6 Write tombstones and verify that the ordered feed reports deletes.")
    tombstones = (
        ("user_library_favorites", {"track_id": "eq." + track_id, "deleted_at": "is.null"}, "favorite", track_id),
        ("user_library_playlist_items", {"id": "eq." + item_id, "deleted_at": "is.null"}, "playlist_item", item_id),
        ("user_library_history", {"id": "eq." + history_id, "deleted_at": "is.null"}, "history_event", history_id),
        ("user_library_playlists", {"id": "eq." + playlist_id, "deleted_at": "is.null"}, "playlist", playlist_id),
        ("user_library_tracks", {"id": "eq." + track_id, "deleted_at": "is.null"}, "track", track_id),
    )
    for table, filters, _, _ in tombstones:
        updated = rows(api.request(
            token_a, "PATCH", table,
            filters=filters,
            select="deleted_at,server_revision",
            body={"deleted_at": datetime.now(timezone.utc).isoformat()},
        ))
        check(len(updated) == 1 and updated[0].get("deleted_at"),
              f"Could not tombstone the staging {table} row")

        if table == "user_library_favorites":
            # Re-add only while the referenced track is still active.
            restored_favorite = one(api.request(
                token_a, "PATCH", "user_library_favorites",
                filters={"track_id": "eq." + track_id},
                select="track_id,deleted_at,server_revision",
                body={"deleted_at": None},
            ), "explicitly restored favorite")
            check(restored_favorite.get("deleted_at") is None,
                  "An explicit favourite add could not restore its tombstone")
            favorite_redeleted = rows(api.request(
                token_a, "PATCH", "user_library_favorites",
                filters={"track_id": "eq." + track_id, "deleted_at": "is.null"},
                select="track_id,deleted_at,server_revision",
                body={"deleted_at": datetime.now(timezone.utc).isoformat()},
            ))
            check(len(favorite_redeleted) == 1 and favorite_redeleted[0].get("deleted_at"),
                  "The explicitly restored favorite could not be tombstoned again")

    # A client may explicitly add a favourite again, but stale upserts must not
    # resurrect deleted tracks, playlists, memberships or history events.
    for table, row_id in (
        ("user_library_playlist_items", item_id),
        ("user_library_history", history_id),
        ("user_library_playlists", playlist_id),
        ("user_library_tracks", track_id),
    ):
        try:
            api.request(
                token_a, "PATCH", table,
                filters={"id": "eq." + row_id},
                select="id,deleted_at",
                body={"deleted_at": None},
            )
            raise RuntimeError(f"A stale update unexpectedly resurrected {table}")
        except ApiError as error:
            check(error.status in (400, 409),
                  f"Stale {table} resurrection failed for an unexpected reason")
        still_deleted = one(api.request(
            token_a, "GET", table,
            filters={"id": "eq." + row_id},
            select="id,deleted_at",
        ), f"tombstoned {table}")
        check(still_deleted.get("deleted_at"),
              f"The stale update cleared the {table} tombstone")

    delete_feed = rows(api.request(
        token_a, "GET", "user_library_changes",
        filters={
            "user_id": "eq." + user_a,
            "server_revision": "gt." + str(baseline_revision),
            "order": "server_revision.asc",
        },
        select="server_revision,entity_type,entity_id,operation,payload",
    ))
    deleted = {
        (row["entity_type"], str(row["entity_id"]))
        for row in delete_feed if row["operation"] == "delete"
    }
    # User B's independent row is also tombstoned under User B's own JWT.
    b_deleted = rows(api.request(
        token_b, "PATCH", "user_library_tracks",
        filters={"id": "eq." + user_b_cloud_track_id, "deleted_at": "is.null"},
        select="deleted_at,server_revision",
        body={"deleted_at": datetime.now(timezone.utc).isoformat()},
    ))
    check(len(b_deleted) == 1 and b_deleted[0].get("deleted_at"),
          "User B could not tombstone its own staging row")

    expected_deletes = {(kind, row_id) for _, _, kind, row_id in tombstones}
    check(expected_deletes.issubset(deleted), "The change feed is missing one or more tombstone events")
    for row in delete_feed:
        if row["operation"] == "delete" and (row["entity_type"], str(row["entity_id"])) in expected_deletes:
            payload = row.get("payload") or {}
            check(payload.get("user_id") == user_a and payload.get("deleted_at"),
                  "A tombstone payload is missing its account ID or deleted_at timestamp")
    favorite_events = [
        row for row in delete_feed
        if row["entity_type"] == "favorite" and str(row["entity_id"]) == track_id
    ]
    check([row["operation"] for row in favorite_events[-3:]] == ["delete", "upsert", "delete"],
          "Explicit favourite restoration must emit delete, upsert, delete in order")
    check((favorite_events[-2].get("payload") or {}).get("deleted_at") is None,
          "Favourite restoration feed row did not clear deleted_at")
    delete_revisions = [int(row["server_revision"]) for row in delete_feed]
    check(delete_revisions == sorted(delete_revisions), "Tombstone revisions are not ordered")

    print("6/6 Verify User B still cannot observe the tombstones or source rows.")
    for table, row_id in (
        ("user_library_tracks", track_id),
        ("user_library_playlists", playlist_id),
        ("user_library_playlist_items", item_id),
        ("user_library_history", history_id),
    ):
        visible = rows(api.request(
            token_b, "GET", table,
            filters={"id": "eq." + row_id},
            select="id",
        ))
        check(not visible, f"User B can observe User A's tombstoned {table} row")

    print("PASS: staging RLS, write isolation, monotonic revisions, change feed, idempotency and tombstones.")
    print("Test rows were left as tombstones; no service-role key or physical DELETE was used.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as error:
        print("FAIL: " + str(error), file=sys.stderr)
        raise SystemExit(1)
