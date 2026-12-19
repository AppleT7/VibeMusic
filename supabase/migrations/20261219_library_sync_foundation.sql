-- Device-independent VibeMusic library sync foundation.
-- Additive only: does not read, move or delete any existing device-local library data.
-- Apply after 20261219_community_track_write_security.sql.

begin;

create table if not exists public.user_library_sync_state (
    user_id uuid primary key references auth.users(id) on delete cascade,
    current_revision bigint not null default 0 check (current_revision >= 0),
    updated_at timestamptz not null default now()
);

create table if not exists public.user_library_tracks (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    provider text not null check (provider in ('itunes', 'apple_music', 'youtube_music', 'youtube', 'community')),
    provider_track_id text not null check (length(btrim(provider_track_id)) between 1 and 512),
    title text not null check (length(title) <= 300),
    artist text not null default '' check (length(artist) <= 300),
    album text not null default '' check (length(album) <= 300),
    artwork_url text not null default '' check (artwork_url = '' or artwork_url ~ '^https://'),
    duration_ms bigint not null default 0 check (duration_ms between 0 and 86400000),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    server_revision bigint not null default 0 check (server_revision >= 0),
    constraint user_library_tracks_user_id_id_key unique (user_id, id),
    constraint user_library_tracks_provider_identity_key unique (user_id, provider, provider_track_id)
);

create table if not exists public.user_library_favorites (
    user_id uuid not null references auth.users(id) on delete cascade,
    track_id uuid not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    server_revision bigint not null default 0 check (server_revision >= 0),
    primary key (user_id, track_id),
    constraint user_library_favorites_track_fk
        foreign key (user_id, track_id)
        references public.user_library_tracks(user_id, id)
        on delete restrict
);

create table if not exists public.user_library_playlists (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null check (length(btrim(name)) between 1 and 80),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    server_revision bigint not null default 0 check (server_revision >= 0),
    constraint user_library_playlists_user_id_id_key unique (user_id, id)
);

create table if not exists public.user_library_playlist_items (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    playlist_id uuid not null,
    track_id uuid not null,
    position bigint not null default 1024 check (position >= 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    server_revision bigint not null default 0 check (server_revision >= 0),
    constraint user_library_playlist_items_user_id_id_key unique (user_id, id),
    constraint user_library_playlist_items_playlist_fk
        foreign key (user_id, playlist_id)
        references public.user_library_playlists(user_id, id)
        on delete restrict,
    constraint user_library_playlist_items_track_fk
        foreign key (user_id, track_id)
        references public.user_library_tracks(user_id, id)
        on delete restrict
);

create unique index if not exists idx_user_library_playlist_items_active_track
    on public.user_library_playlist_items (user_id, playlist_id, track_id)
    where deleted_at is null;

create table if not exists public.user_library_history (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    track_id uuid not null,
    played_at timestamptz not null,
    listened_ms bigint not null default 0 check (listened_ms between 0 and 86400000),
    completed boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz,
    server_revision bigint not null default 0 check (server_revision >= 0),
    constraint user_library_history_user_id_id_key unique (user_id, id),
    constraint user_library_history_track_fk
        foreign key (user_id, track_id)
        references public.user_library_tracks(user_id, id)
        on delete restrict
);

-- A single per-user revision stream avoids cursor races across separate tables.
-- Each row change writes a full row snapshot (including tombstones) in the same transaction.
create table if not exists public.user_library_changes (
    user_id uuid not null references auth.users(id) on delete cascade,
    server_revision bigint not null,
    entity_type text not null check (entity_type in ('track', 'favorite', 'playlist', 'playlist_item', 'history_event')),
    entity_id uuid not null,
    operation text not null check (operation in ('upsert', 'delete')),
    payload jsonb not null,
    created_at timestamptz not null default now(),
    primary key (user_id, server_revision)
);

create index if not exists idx_user_library_tracks_revision
    on public.user_library_tracks (user_id, server_revision);
create index if not exists idx_user_library_favorites_revision
    on public.user_library_favorites (user_id, server_revision);
create index if not exists idx_user_library_playlists_revision
    on public.user_library_playlists (user_id, server_revision);
create index if not exists idx_user_library_playlist_items_revision
    on public.user_library_playlist_items (user_id, server_revision);
create index if not exists idx_user_library_history_revision
    on public.user_library_history (user_id, server_revision);
create index if not exists idx_user_library_playlist_items_order
    on public.user_library_playlist_items (user_id, playlist_id, position, id)
    where deleted_at is null;
create index if not exists idx_user_library_history_played
    on public.user_library_history (user_id, played_at desc)
    where deleted_at is null;
create index if not exists idx_user_library_history_user_track
    on public.user_library_history (user_id, track_id);
create index if not exists idx_user_library_playlist_items_user_track
    on public.user_library_playlist_items (user_id, track_id);
create index if not exists idx_user_library_changes_revision
    on public.user_library_changes (user_id, server_revision);

alter table public.user_library_sync_state enable row level security;
alter table public.user_library_tracks enable row level security;
alter table public.user_library_favorites enable row level security;
alter table public.user_library_playlists enable row level security;
alter table public.user_library_playlist_items enable row level security;
alter table public.user_library_history enable row level security;
alter table public.user_library_changes enable row level security;

drop policy if exists "Users read own library sync state" on public.user_library_sync_state;
create policy "Users read own library sync state"
    on public.user_library_sync_state for select to authenticated
    using ((select auth.uid()) = user_id);

drop policy if exists "Users read own library tracks" on public.user_library_tracks;
create policy "Users read own library tracks"
    on public.user_library_tracks for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists "Users insert own library tracks" on public.user_library_tracks;
create policy "Users insert own library tracks"
    on public.user_library_tracks for insert to authenticated
    with check ((select auth.uid()) = user_id);
drop policy if exists "Users update own library tracks" on public.user_library_tracks;
create policy "Users update own library tracks"
    on public.user_library_tracks for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users read own library favorites" on public.user_library_favorites;
create policy "Users read own library favorites"
    on public.user_library_favorites for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists "Users insert own library favorites" on public.user_library_favorites;
create policy "Users insert own library favorites"
    on public.user_library_favorites for insert to authenticated
    with check ((select auth.uid()) = user_id);
drop policy if exists "Users update own library favorites" on public.user_library_favorites;
create policy "Users update own library favorites"
    on public.user_library_favorites for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users read own library playlists" on public.user_library_playlists;
create policy "Users read own library playlists"
    on public.user_library_playlists for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists "Users insert own library playlists" on public.user_library_playlists;
create policy "Users insert own library playlists"
    on public.user_library_playlists for insert to authenticated
    with check ((select auth.uid()) = user_id);
drop policy if exists "Users update own library playlists" on public.user_library_playlists;
create policy "Users update own library playlists"
    on public.user_library_playlists for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users read own library playlist items" on public.user_library_playlist_items;
create policy "Users read own library playlist items"
    on public.user_library_playlist_items for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists "Users insert own library playlist items" on public.user_library_playlist_items;
create policy "Users insert own library playlist items"
    on public.user_library_playlist_items for insert to authenticated
    with check ((select auth.uid()) = user_id);
drop policy if exists "Users update own library playlist items" on public.user_library_playlist_items;
create policy "Users update own library playlist items"
    on public.user_library_playlist_items for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users read own library history" on public.user_library_history;
create policy "Users read own library history"
    on public.user_library_history for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists "Users insert own library history" on public.user_library_history;
create policy "Users insert own library history"
    on public.user_library_history for insert to authenticated
    with check ((select auth.uid()) = user_id);
drop policy if exists "Users update own library history" on public.user_library_history;
create policy "Users update own library history"
    on public.user_library_history for update to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop policy if exists "Users read own library changes" on public.user_library_changes;
create policy "Users read own library changes"
    on public.user_library_changes for select to authenticated
    using ((select auth.uid()) = user_id);

-- user_id, timestamps and server_revision are server-owned. A client cannot
-- stamp another account, choose conflict order with its device clock, or forge a cursor.
create or replace function public.stamp_user_library_revision()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_user_id uuid := auth.uid();
    v_revision bigint;
    v_now timestamptz := clock_timestamp();
begin
    if v_user_id is null then
        raise exception 'Authentication required for library sync';
    end if;

    if tg_op = 'INSERT' then
        new.user_id := v_user_id;
        new.created_at := v_now;
        new.deleted_at := null;
    else
        if old.user_id <> v_user_id then
            raise exception 'Cannot modify another user library';
        end if;
        new.user_id := old.user_id;
        new.created_at := old.created_at;
        if old.deleted_at is not null
           and new.deleted_at is null
           and tg_table_name <> 'user_library_favorites' then
            raise exception 'Deleted library entities cannot be restored';
        end if;
        if new.deleted_at is distinct from old.deleted_at and new.deleted_at is not null then
            new.deleted_at := v_now;
        end if;
    end if;

    new.updated_at := v_now;

    insert into public.user_library_sync_state (user_id, current_revision, updated_at)
    values (v_user_id, 1, v_now)
    on conflict (user_id) do update
        set current_revision = public.user_library_sync_state.current_revision + 1,
            updated_at = excluded.updated_at
    returning current_revision into v_revision;

    new.server_revision := v_revision;
    return new;
end;
$$;

create or replace function public.append_user_library_change()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_payload jsonb;
    v_entity_type text;
    v_entity_id uuid;
begin
    v_payload := to_jsonb(new);

    case tg_table_name
        when 'user_library_tracks' then
            v_entity_type := 'track';
            v_entity_id := (v_payload ->> 'id')::uuid;
        when 'user_library_favorites' then
            v_entity_type := 'favorite';
            v_entity_id := (v_payload ->> 'track_id')::uuid;
        when 'user_library_playlists' then
            v_entity_type := 'playlist';
            v_entity_id := (v_payload ->> 'id')::uuid;
        when 'user_library_playlist_items' then
            v_entity_type := 'playlist_item';
            v_entity_id := (v_payload ->> 'id')::uuid;
        when 'user_library_history' then
            v_entity_type := 'history_event';
            v_entity_id := (v_payload ->> 'id')::uuid;
        else
            raise exception 'Unsupported user library table: %', tg_table_name;
    end case;

    insert into public.user_library_changes (
        user_id, server_revision, entity_type, entity_id, operation, payload
    )
    values (
        new.user_id,
        new.server_revision,
        v_entity_type,
        v_entity_id,
        case when new.deleted_at is null then 'upsert' else 'delete' end,
        v_payload
    );

    return new;
end;
$$;

drop trigger if exists trg_user_library_tracks_stamp on public.user_library_tracks;
create trigger trg_user_library_tracks_stamp
before insert or update on public.user_library_tracks
for each row execute function public.stamp_user_library_revision();
drop trigger if exists trg_user_library_tracks_change on public.user_library_tracks;
create trigger trg_user_library_tracks_change
after insert or update on public.user_library_tracks
for each row execute function public.append_user_library_change();

drop trigger if exists trg_user_library_favorites_stamp on public.user_library_favorites;
create trigger trg_user_library_favorites_stamp
before insert or update on public.user_library_favorites
for each row execute function public.stamp_user_library_revision();
drop trigger if exists trg_user_library_favorites_change on public.user_library_favorites;
create trigger trg_user_library_favorites_change
after insert or update on public.user_library_favorites
for each row execute function public.append_user_library_change();

drop trigger if exists trg_user_library_playlists_stamp on public.user_library_playlists;
create trigger trg_user_library_playlists_stamp
before insert or update on public.user_library_playlists
for each row execute function public.stamp_user_library_revision();
drop trigger if exists trg_user_library_playlists_change on public.user_library_playlists;
create trigger trg_user_library_playlists_change
after insert or update on public.user_library_playlists
for each row execute function public.append_user_library_change();

drop trigger if exists trg_user_library_playlist_items_stamp on public.user_library_playlist_items;
create trigger trg_user_library_playlist_items_stamp
before insert or update on public.user_library_playlist_items
for each row execute function public.stamp_user_library_revision();
drop trigger if exists trg_user_library_playlist_items_change on public.user_library_playlist_items;
create trigger trg_user_library_playlist_items_change
after insert or update on public.user_library_playlist_items
for each row execute function public.append_user_library_change();

drop trigger if exists trg_user_library_history_stamp on public.user_library_history;
create trigger trg_user_library_history_stamp
before insert or update on public.user_library_history
for each row execute function public.stamp_user_library_revision();
drop trigger if exists trg_user_library_history_change on public.user_library_history;
create trigger trg_user_library_history_change
after insert or update on public.user_library_history
for each row execute function public.append_user_library_change();

-- No hard deletes. Tombstones are required so offline devices can observe removals.
revoke all on public.user_library_sync_state,
    public.user_library_tracks,
    public.user_library_favorites,
    public.user_library_playlists,
    public.user_library_playlist_items,
    public.user_library_history,
    public.user_library_changes
from public, anon, authenticated;

grant select on public.user_library_sync_state to authenticated;
grant select on public.user_library_changes to authenticated;

grant select on public.user_library_tracks to authenticated;
grant insert (provider, provider_track_id, title, artist, album, artwork_url, duration_ms)
    on public.user_library_tracks to authenticated;
grant update (title, artist, album, artwork_url, duration_ms, deleted_at)
    on public.user_library_tracks to authenticated;

grant select on public.user_library_favorites to authenticated;
grant insert (track_id) on public.user_library_favorites to authenticated;
grant update (deleted_at) on public.user_library_favorites to authenticated;

grant select on public.user_library_playlists to authenticated;
grant insert (id, name) on public.user_library_playlists to authenticated;
grant update (name, deleted_at) on public.user_library_playlists to authenticated;

grant select on public.user_library_playlist_items to authenticated;
grant insert (id, playlist_id, track_id, position) on public.user_library_playlist_items to authenticated;
grant update (position, deleted_at) on public.user_library_playlist_items to authenticated;

grant select on public.user_library_history to authenticated;
grant insert (id, track_id, played_at, listened_ms, completed) on public.user_library_history to authenticated;
grant update (deleted_at) on public.user_library_history to authenticated;

revoke all on function public.stamp_user_library_revision() from public, anon, authenticated;
revoke all on function public.append_user_library_change() from public, anon, authenticated;

commit;
