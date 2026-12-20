begin;

-- Keep the rate-limit state outside exposed Data API schemas.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table if not exists private.community_play_rate_limit_secret (
    singleton boolean primary key default true check (singleton),
    hmac_secret bytea not null check (octet_length(hmac_secret) = 32)
);

insert into private.community_play_rate_limit_secret (singleton, hmac_secret)
values (true, extensions.gen_random_bytes(32))
on conflict (singleton) do nothing;

create table if not exists private.community_play_rate_limits (
    client_key bytea primary key,
    bucket_5m timestamptz not null,
    count_5m integer not null check (count_5m >= 0),
    bucket_1h timestamptz not null,
    count_1h integer not null check (count_1h >= 0),
    updated_at timestamptz not null default clock_timestamp()
);

create index if not exists community_play_rate_limits_updated_at_idx
    on private.community_play_rate_limits (updated_at);

revoke all on table
    private.community_play_rate_limit_secret,
    private.community_play_rate_limits
from public, anon, authenticated, authenticator;

commit;
