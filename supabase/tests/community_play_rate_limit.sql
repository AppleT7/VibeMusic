-- Run on the staging database as the database owner.
-- Uses documentation-only IP ranges and rolls back every test row at the end.
begin;

-- Guest: 60 requests per 5 minutes are allowed; request 61 is rejected.
set local role anon;
select set_config('request.method', 'POST', true);
select set_config('request.path', 'rpc/increment_community_track_play', true);
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select set_config('request.headers',
    '{"cf-connecting-ip":"192.0.2.101","x-forwarded-for":"203.0.113.101"}', true);

do $guest_limit$
declare
    v_blocked boolean := false;
    i integer;
begin
    for i in 1..60 loop
        perform private.community_play_rate_limit_pre_request();
    end loop;

    begin
        perform private.community_play_rate_limit_pre_request();
    exception when sqlstate 'PGRST' then
        v_blocked := true;
    end;

    if not v_blocked then
        raise exception 'FAIL: anonymous request 61 was not rate limited';
    end if;
end;
$guest_limit$;

reset role;

do $guest_count$
declare
    v_secret bytea;
    v_key bytea;
    v_count_5m integer;
    v_count_1h integer;
begin
    select hmac_secret into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;
    v_key := extensions.hmac('ip:192.0.2.101', encode(v_secret, 'hex'), 'sha256');

    select count_5m, count_1h into v_count_5m, v_count_1h
      from private.community_play_rate_limits
     where client_key = v_key;

    if v_count_5m <> 60 or v_count_1h <> 60 then
        raise exception 'FAIL: guest counters should remain 60 after rejected request; got % / %',
            v_count_5m, v_count_1h;
    end if;
end;
$guest_count$;

-- Authenticated user: 120 requests per 5 minutes are allowed; request 121 is rejected.
set local role authenticated;
select set_config('request.method', 'POST', true);
select set_config('request.path', 'rpc/increment_community_track_play', true);
select set_config('request.jwt.claims',
    '{"role":"authenticated","sub":"550e8400-e29b-41d4-a716-446655440101"}', true);
select set_config('request.headers',
    '{"cf-connecting-ip":"192.0.2.102"}', true);

do $authenticated_limit$
declare
    v_blocked boolean := false;
    i integer;
begin
    for i in 1..120 loop
        perform private.community_play_rate_limit_pre_request();
    end loop;

    begin
        perform private.community_play_rate_limit_pre_request();
    exception when sqlstate 'PGRST' then
        v_blocked := true;
    end;

    if not v_blocked then
        raise exception 'FAIL: authenticated request 121 was not rate limited';
    end if;
end;
$authenticated_limit$;

reset role;

do $authenticated_count$
declare
    v_secret bytea;
    v_key bytea;
    v_count_5m integer;
    v_count_1h integer;
begin
    select hmac_secret into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;
    v_key := extensions.hmac(
        'user:550e8400-e29b-41d4-a716-446655440101',
        encode(v_secret, 'hex'),
        'sha256'
    );

    select count_5m, count_1h into v_count_5m, v_count_1h
      from private.community_play_rate_limits
     where client_key = v_key;

    if v_count_5m <> 120 or v_count_1h <> 120 then
        raise exception 'FAIL: authenticated counters should remain 120 after rejected request; got % / %',
            v_count_5m, v_count_1h;
    end if;
end;
$authenticated_count$;

-- Exercise hourly caps by advancing only the synthetic five-minute bucket.
-- The whole SQL test is transactional and will be rolled back at the end.
select set_config('request.method', 'POST', true);
select set_config('request.path', 'rpc/increment_community_track_play', true);
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select set_config('request.headers', '{"cf-connecting-ip":"192.0.2.104"}', true);

do $guest_hourly_limit$
declare
    v_secret bytea;
    v_key bytea;
    v_count_1h integer;
    v_blocked boolean := false;
    i integer;
begin
    select hmac_secret into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;
    v_key := extensions.hmac('ip:192.0.2.104', encode(v_secret, 'hex'), 'sha256');

    for i in 1..300 loop
        perform private.community_play_rate_limit_pre_request();
        update private.community_play_rate_limits
           set bucket_5m = bucket_5m - interval '5 minutes',
               count_5m = 0
         where client_key = v_key;
    end loop;

    begin
        perform private.community_play_rate_limit_pre_request();
    exception when sqlstate 'PGRST' then
        v_blocked := true;
    end;

    select count_1h into v_count_1h
      from private.community_play_rate_limits
     where client_key = v_key;

    if not v_blocked or v_count_1h <> 300 then
        raise exception 'FAIL: guest hourly limit should block request 301 and remain at 300; blocked=%, count=%',
            v_blocked, v_count_1h;
    end if;
end;
$guest_hourly_limit$;

select set_config('request.jwt.claims',
    '{"role":"authenticated","sub":"550e8400-e29b-41d4-a716-446655440102"}', true);
select set_config('request.headers', '{"cf-connecting-ip":"192.0.2.105"}', true);

do $authenticated_hourly_limit$
declare
    v_secret bytea;
    v_key bytea;
    v_count_1h integer;
    v_blocked boolean := false;
    i integer;
begin
    select hmac_secret into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;
    v_key := extensions.hmac(
        'user:550e8400-e29b-41d4-a716-446655440102',
        encode(v_secret, 'hex'),
        'sha256'
    );

    for i in 1..600 loop
        perform private.community_play_rate_limit_pre_request();
        update private.community_play_rate_limits
           set bucket_5m = bucket_5m - interval '5 minutes',
               count_5m = 0
         where client_key = v_key;
    end loop;

    begin
        perform private.community_play_rate_limit_pre_request();
    exception when sqlstate 'PGRST' then
        v_blocked := true;
    end;

    select count_1h into v_count_1h
      from private.community_play_rate_limits
     where client_key = v_key;

    if not v_blocked or v_count_1h <> 600 then
        raise exception 'FAIL: authenticated hourly limit should block request 601 and remain at 600; blocked=%, count=%',
            v_blocked, v_count_1h;
    end if;
end;
$authenticated_hourly_limit$;

-- Spoof-resistance: changing X-Forwarded-For must not change the guest identity. changing X-Forwarded-For must not change the guest identity.
set local role anon;
select set_config('request.method', 'POST', true);
select set_config('request.path', 'rpc/increment_community_track_play', true);
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select set_config('request.headers',
    '{"cf-connecting-ip":"192.0.2.103","x-forwarded-for":"203.0.113.1"}', true);
select private.community_play_rate_limit_pre_request();
select set_config('request.headers',
    '{"cf-connecting-ip":"192.0.2.103","x-forwarded-for":"203.0.113.2"}', true);
select private.community_play_rate_limit_pre_request();

reset role;

do $spoof_resistance$
declare
    v_secret bytea;
    v_trusted_key bytea;
    v_spoof_key_a bytea;
    v_spoof_key_b bytea;
    v_trusted_count integer;
    v_spoof_count_a integer;
    v_spoof_count_b integer;
begin
    select hmac_secret into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;

    v_trusted_key := extensions.hmac('ip:192.0.2.103', encode(v_secret, 'hex'), 'sha256');
    v_spoof_key_a := extensions.hmac('ip:203.0.113.1', encode(v_secret, 'hex'), 'sha256');
    v_spoof_key_b := extensions.hmac('ip:203.0.113.2', encode(v_secret, 'hex'), 'sha256');

    select count_5m into v_trusted_count
      from private.community_play_rate_limits
     where client_key = v_trusted_key;

    select count(*) into v_spoof_count_a
      from private.community_play_rate_limits
     where client_key = v_spoof_key_a;

    select count(*) into v_spoof_count_b
      from private.community_play_rate_limits
     where client_key = v_spoof_key_b;

    if v_trusted_count <> 2 or v_spoof_count_a <> 0 or v_spoof_count_b <> 0 then
        raise exception 'FAIL: X-Forwarded-For altered the rate-limit identity';
    end if;
end;
$spoof_resistance$;

-- Missing trusted IP must fail closed even if an attacker supplies X-Forwarded-For.
set local role anon;
select set_config('request.method', 'POST', true);
select set_config('request.path', 'rpc/increment_community_track_play', true);
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select set_config('request.headers', '{"x-forwarded-for":"203.0.113.9"}', true);

do $missing_ip$
declare
    v_blocked boolean := false;
begin
    begin
        perform private.community_play_rate_limit_pre_request();
    exception when sqlstate 'PGRST' then
        v_blocked := true;
    end;

    if not v_blocked then
        raise exception 'FAIL: request without CF-Connecting-IP was not blocked';
    end if;
end;
$missing_ip$;

-- Unrelated endpoints are unaffected, including POST requests with no IP header.
select set_config('request.path', 'community_tracks', true);
select private.community_play_rate_limit_pre_request();

reset role;

-- Verify the private hook is not exposed as a public RPC.
do $public_surface$
begin
    if to_regprocedure('public.community_play_rate_limit_pre_request()') is not null then
        raise exception 'FAIL: rate-limit hook is exposed in public schema';
    end if;
    if to_regprocedure('private.community_play_rate_limit_pre_request()') is null then
        raise exception 'FAIL: private rate-limit hook is missing';
    end if;
end;
$public_surface$;

rollback;

select 'community play rate-limit tests passed; all data rolled back' as result;
