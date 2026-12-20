#!/usr/bin/env python3
"""Static guardrails for the public community play-count rate limiter."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SQL = (ROOT / "supabase/migrations/20261220135131_community_play_rate_limit.sql").read_text(
    encoding="utf-8"
)
RLS_SQL = (ROOT / "supabase/migrations/20261220135422_community_play_rate_limit_rls.sql").read_text(
    encoding="utf-8"
)


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"Community play-rate-limit check failed: {message}")


require("create schema if not exists private" in SQL,
        "rate-limit state must live outside exposed public API schemas")
require("revoke all on schema private from public, anon, authenticated" in SQL,
        "client roles must not have private-schema access")
require("private.community_play_rate_limit_secret" in SQL
        and "extensions.gen_random_bytes(32)" in SQL,
        "a random server-side HMAC key must be created once")
require("client_key bytea primary key" in SQL
        and "extensions.hmac(v_identity, encode(v_secret, 'hex'), 'sha256')" in SQL,
        "client identifiers must be stored as keyed HMACs, not raw IPs or user IDs")
require("v_identity := 'ip:' || host(v_ip)" in SQL
        and "v_identity := 'user:' || v_subject" in SQL,
        "guest IPs and authenticated user IDs must use separate rate-limit identities")
require("v_method <> 'POST' or v_path <> 'rpc/increment_community_track_play'" in SQL,
        "the pre-request hook must leave every unrelated Data API route untouched")
require("v_limit_5m := 60" in SQL and "v_limit_1h := 300" in SQL,
        "guest limits must be 60 requests per five minutes and 300 per hour")
require("v_limit_5m := 120" in SQL and "v_limit_1h := 600" in SQL,
        "authenticated limits must be 120 requests per five minutes and 600 per hour")
require("if v_count_5m > v_limit_5m or v_count_1h > v_limit_1h then" in SQL
        and "status', 429" in SQL,
        "excess requests must be rejected with HTTP 429")
require("security definer" in SQL and "set search_path = pg_catalog, public, extensions, private" in SQL,
        "the pre-request function must use a pinned search_path")
require("revoke all on function public.community_play_rate_limit_pre_request() from public, anon, authenticated" in SQL
        and "grant execute on function public.community_play_rate_limit_pre_request() to authenticator" in SQL,
        "only PostgREST's authenticator role may execute the hook")
require("alter role authenticator" in SQL
        and "pgrst.db_pre_request = 'public.community_play_rate_limit_pre_request'" in SQL
        and "notify pgrst, 'reload config'" in SQL,
        "PostgREST must load the targeted pre-request hook")
require("delete from private.community_play_rate_limits" in SQL
        and "updated_at < v_now - interval '24 hours'" in SQL,
        "expired pseudonymous rate-limit keys must be pruned")

require("alter table private.community_play_rate_limit_secret enable row level security" in RLS_SQL
        and "alter table private.community_play_rate_limits enable row level security" in RLS_SQL,
        "both private rate-limit tables must have RLS enabled")

print("Community play-rate-limit static checks passed")
