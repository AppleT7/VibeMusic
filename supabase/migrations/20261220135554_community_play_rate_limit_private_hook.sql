begin;

-- PostgREST invokes db_pre_request after switching to the request's JWT role.
-- Keep the hook out of exposed schemas, but grant only the narrow schema/function
-- privileges required for PostgREST to call it as anon/authenticated/service_role.
grant usage on schema private to anon, authenticated, service_role, authenticator;

create or replace function private.community_play_rate_limit_pre_request()
returns void
language plpgsql
security definer
set search_path = pg_catalog, public, extensions, private
as $function$
declare
    v_path text := ltrim(coalesce(current_setting('request.path', true), ''), '/');
    v_method text := upper(coalesce(current_setting('request.method', true), ''));
    v_headers jsonb := coalesce(nullif(current_setting('request.headers', true), ''), '{}')::jsonb;
    v_claims jsonb := coalesce(nullif(current_setting('request.jwt.claims', true), ''), '{}')::jsonb;
    v_role text := coalesce(v_claims ->> 'role', current_setting('request.jwt.claim.role', true), '');
    v_subject text := nullif(v_claims ->> 'sub', '');
    v_ip_text text;
    v_ip inet;
    v_identity text;
    v_secret bytea;
    v_client_key bytea;
    v_bucket_5m timestamptz;
    v_bucket_1h timestamptz;
    v_count_5m integer;
    v_count_1h integer;
    v_limit_5m integer;
    v_limit_1h integer;
    v_now timestamptz := clock_timestamp();
begin
    if v_method <> 'POST' or v_path <> 'rpc/increment_community_track_play' then
        return;
    end if;

    if v_role = 'authenticated' and v_subject is not null then
        v_identity := 'user:' || v_subject;
        v_limit_5m := 120;
        v_limit_1h := 600;
    else
        v_ip_text := nullif(btrim(split_part(
            coalesce(
                nullif(v_headers ->> 'x-forwarded-for', ''),
                nullif(v_headers ->> 'cf-connecting-ip', ''),
                nullif(v_headers ->> 'x-real-ip', ''),
                ''
            ),
            ',',
            1
        )), '');

        begin
            v_ip := v_ip_text::inet;
        exception when others then
            v_ip := null;
        end;

        if v_ip is null then
            raise sqlstate 'PGRST' using
                message = json_build_object('message', 'Playback statistics are temporarily unavailable')::text,
                detail = json_build_object('status', 429, 'status_text', 'Too Many Requests')::text;
        end if;

        v_identity := 'ip:' || host(v_ip);
        v_limit_5m := 60;
        v_limit_1h := 300;
    end if;

    select hmac_secret
      into strict v_secret
      from private.community_play_rate_limit_secret
     where singleton = true;

    v_client_key := extensions.hmac(v_identity, encode(v_secret, 'hex'), 'sha256');
    v_bucket_5m := date_bin(interval '5 minutes', v_now, timestamptz '2000-01-01 00:00:00+00');
    v_bucket_1h := date_trunc('hour', v_now);

    insert into private.community_play_rate_limits as existing (
        client_key, bucket_5m, count_5m, bucket_1h, count_1h, updated_at
    )
    values (v_client_key, v_bucket_5m, 1, v_bucket_1h, 1, v_now)
    on conflict (client_key) do update
       set bucket_5m = excluded.bucket_5m,
           count_5m = case
               when existing.bucket_5m = excluded.bucket_5m then existing.count_5m + 1
               else 1
           end,
           bucket_1h = excluded.bucket_1h,
           count_1h = case
               when existing.bucket_1h = excluded.bucket_1h then existing.count_1h + 1
               else 1
           end,
           updated_at = excluded.updated_at
    returning count_5m, count_1h into v_count_5m, v_count_1h;

    if v_count_5m > v_limit_5m or v_count_1h > v_limit_1h then
        raise sqlstate 'PGRST' using
            message = json_build_object('message', 'Too many community play-count requests. Try again later.')::text,
            detail = json_build_object('status', 429, 'status_text', 'Too Many Requests')::text;
    end if;

    if random() < 0.01 then
        delete from private.community_play_rate_limits
         where updated_at < v_now - interval '24 hours';
    end if;
end;
$function$;

revoke all on function private.community_play_rate_limit_pre_request() from public;
grant execute on function private.community_play_rate_limit_pre_request()
    to anon, authenticated, service_role, authenticator;

-- Older staging iterations briefly placed this hook in public. The final
-- migration chain no longer creates that public function, so remove it only
-- when upgrading a database that still has the temporary version.
drop function if exists public.community_play_rate_limit_pre_request();

alter role authenticator
    set pgrst.db_pre_request = 'private.community_play_rate_limit_pre_request';

notify pgrst, 'reload config';

commit;
