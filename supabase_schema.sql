-- ============================================================================
-- VibeMusic — Supabase PostgreSQL + Storage Schema (Idempotent)
-- Includes:
--   • Unique user public IDs (VM-XXXXXX) auto-generated for every account
--   • Google OAuth + Email/Password profiles with roles (user/verified_artist/moderator/admin)
--   • Reserved artist guard & server-side anti-impersonation triggers
--   • Friendships, 1-on-1 Music/Style Chat, Community Tracks, Moderation & Reports
-- Run once in Supabase Dashboard -> SQL Editor -> New Query -> Run
-- ============================================================================

-- 0. Normalization helper for artist slugs (handles lowercase, spaces, basic leet)
create or replace function public.normalize_artist_slug(raw_name text)
returns text
language plpgsql
immutable
as $$
declare
    s text;
begin
    s := lower(coalesce(raw_name, ''));
    -- Basic Cyrillic-to-Latin visual homoglyph & phonetic map
    s := replace(s, 'мэдкид', 'madkid');
    s := replace(s, 'медкид', 'madkid');
    s := replace(s, 'фейс', 'face');
    s := replace(s, 'макан', 'macan');
    s := replace(s, 'токсис', 'toxis');
    s := replace(s, 'виллиан', 'villian');
    s := replace(s, 'виллан', 'villian');
    s := replace(s, 'моргенштерн', 'morgenshtern');
    s := replace(s, 'крид', 'kreed');
    s := replace(s, 'мияги', 'miyagi');
    s := replace(s, 'скриптонит', 'scriptonite');
    s := replace(s, 'оксимирон', 'oxxxymiron');
    s := replace(s, 'баста', 'basta');
    s := replace(s, 'дора', 'dora');
    s := replace(s, 'инстасамка', 'instasamka');
    -- Homoglyph & leet folding
    s := translate(s, 'аеорсухкмтвн01347$', 'aeopcyxkmTbhOIEAST');
    s := lower(s);
    s := regexp_replace(s, '[^a-z0-9]+', '', 'g');
    return s;
end;
$$;

-- 1. User Profiles
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    public_id text unique,
    username text unique not null,
    display_name text not null,
    bio text not null default '',
    avatar_url text,
    role text not null default 'user' check (role in ('user', 'verified_artist', 'moderator', 'admin')),
    verified_artist_name text unique,
    share_listening boolean not null default true,
    now_playing_title text not null default '',
    now_playing_artist text not null default '',
    updated_at timestamptz not null default now()
);

alter table public.profiles add column if not exists public_id text unique;
alter table public.profiles add column if not exists role text not null default 'user';
alter table public.profiles add column if not exists verified_artist_name text unique;

create or replace function public.generate_vibe_public_id()
returns trigger
language plpgsql
as $$
declare
    candidate text;
    attempts int := 0;
begin
    if new.public_id is null or btrim(new.public_id) = '' then
        loop
            candidate := 'VM-' || floor(100000 + random() * 900000)::int::text;
            exit when not exists (select 1 from public.profiles where public_id = candidate);
            attempts := attempts + 1;
            if attempts > 30 then
                candidate := 'VM-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 7));
                exit;
            end if;
        end loop;
        new.public_id := candidate;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_profiles_public_id on public.profiles;
create trigger trg_profiles_public_id
before insert or update on public.profiles
for each row execute function public.generate_vibe_public_id();

-- Backfill any existing profiles without public_id
update public.profiles set public_id = null where public_id is null or btrim(public_id) = '';

alter table public.profiles enable row level security;

drop policy if exists "Profiles readable by authenticated users" on public.profiles;
create policy "Profiles readable by authenticated users"
    on public.profiles for select
    to authenticated
    using (true);

drop policy if exists "Users insert own profile" on public.profiles;
create policy "Users insert own profile"
    on public.profiles for insert
    to authenticated
    with check (auth.uid() = id);

drop policy if exists "Users update own profile" on public.profiles;
create policy "Users update own profile"
    on public.profiles for update
    to authenticated
    using (auth.uid() = id);

-- Prevent regular users from self-promoting role or verified_artist_name via REST
create or replace function public.guard_profile_privilege_columns()
returns trigger
language plpgsql
security definer
as $$
declare
    actor_role text;
begin
    if auth.uid() is not null then
        select role into actor_role from public.profiles where id = auth.uid();
        if coalesce(actor_role, 'user') <> 'admin' then
            if tg_op = 'INSERT' then
                new.role := 'user';
                new.verified_artist_name := null;
            else
                new.role := old.role;
                new.verified_artist_name := old.verified_artist_name;
                new.public_id := old.public_id;
            end if;
        end if;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_guard_profile_privileges on public.profiles;
create trigger trg_guard_profile_privileges
before insert or update on public.profiles
for each row execute function public.guard_profile_privilege_columns();

-- 2. Protected / Reserved Artists (Anti-Impersonation Registry)
create table if not exists public.reserved_artists (
    slug text primary key,
    display_name text not null,
    created_at timestamptz not null default now()
);

alter table public.reserved_artists enable row level security;

drop policy if exists "Reserved artists readable by everyone" on public.reserved_artists;
create policy "Reserved artists readable by everyone"
    on public.reserved_artists for select
    to anon, authenticated
    using (true);

insert into public.reserved_artists (slug, display_name) values
    ('madk1d', 'madk1d'),
    ('madkid', 'madk1d'),
    ('medkid', 'madk1d'),
    ('villian', 'VILLIAN'),
    ('face', 'FACE'),
    ('macan', 'MACAN'),
    ('egorkreed', 'Егор Крид'),
    ('egorkrid', 'Егор Крид'),
    ('morgenshtern', 'MORGENSHTERN'),
    ('toxis', 'Toxi$'),
    ('miyagi', 'MiyaGi'),
    ('endshpil', 'Эндшпиль'),
    ('scriptonite', 'Скриптонит'),
    ('oxxxymiron', 'Oxxxymiron'),
    ('kizaru', 'kizaru'),
    ('bigbabytape', 'Big Baby Tape'),
    ('friendlythug52ngg', 'FRIENDLY THUG 52 NGG'),
    ('icegergert', 'ICEGERGERT'),
    ('tfest', 'T-Fest'),
    ('pharaoh', 'PHARAOH'),
    ('basta', 'Баста'),
    ('zivert', 'Zivert'),
    ('instasamka', 'INSTASAMKA'),
    ('dora', 'Дора'),
    ('thrillpill', 'THRILL PILL'),
    ('drake', 'Drake'),
    ('theweeknd', 'The Weeknd'),
    ('travisscott', 'Travis Scott'),
    ('kanyewest', 'Kanye West'),
    ('billieeilish', 'Billie Eilish'),
    ('taylorswift', 'Taylor Swift'),
    ('eminem', 'Eminem'),
    ('playboicarti', 'Playboi Carti'),
    ('kendricklamar', 'Kendrick Lamar'),
    ('postmalone', 'Post Malone'),
    ('badbunny', 'Bad Bunny')
on conflict (slug) do nothing;

-- 3. Friendships
create table if not exists public.friendships (
    id uuid primary key default gen_random_uuid(),
    requester_id uuid not null references public.profiles(id) on delete cascade,
    addressee_id uuid not null references public.profiles(id) on delete cascade,
    status text not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED')),
    created_at timestamptz not null default now(),
    unique (requester_id, addressee_id)
);

alter table public.friendships enable row level security;

drop policy if exists "View own friendships" on public.friendships;
create policy "View own friendships"
    on public.friendships for select
    to authenticated
    using (auth.uid() = requester_id or auth.uid() = addressee_id);

drop policy if exists "Create friend request" on public.friendships;
create policy "Create friend request"
    on public.friendships for insert
    to authenticated
    with check (auth.uid() = requester_id);

drop policy if exists "Accept incoming friend request" on public.friendships;
create policy "Accept incoming friend request"
    on public.friendships for update
    to authenticated
    using (auth.uid() = addressee_id or auth.uid() = requester_id);

drop policy if exists "Delete friendship" on public.friendships;
create policy "Delete friendship"
    on public.friendships for delete
    to authenticated
    using (auth.uid() = addressee_id or auth.uid() = requester_id);

-- 4. Direct Chat Messages (TEXT, TRACK, THEME)
create table if not exists public.messages (
    id uuid primary key default gen_random_uuid(),
    sender_id uuid not null references public.profiles(id) on delete cascade,
    receiver_id uuid not null references public.profiles(id) on delete cascade,
    body text not null default '',
    msg_type text not null default 'TEXT' check (msg_type in ('TEXT', 'TRACK', 'THEME')),
    payload_json text not null default '',
    created_at timestamptz not null default now()
);

create index if not exists idx_messages_pair_time
    on public.messages (sender_id, receiver_id, created_at desc);

alter table public.messages enable row level security;

drop policy if exists "Read own messages" on public.messages;
create policy "Read own messages"
    on public.messages for select
    to authenticated
    using (auth.uid() = sender_id or auth.uid() = receiver_id);

drop policy if exists "Send own messages" on public.messages;
create policy "Send own messages"
    on public.messages for insert
    to authenticated
    with check (auth.uid() = sender_id);

-- 5. Shared Community Tracks ("Выложенные здесь") + Anti-Impersonation + Moderation
create table if not exists public.community_tracks (
    id uuid primary key default gen_random_uuid(),
    uploader_id uuid not null references public.profiles(id) on delete cascade,
    uploader_public_id text not null default '',
    title text not null,
    artist text not null,
    artist_normalized text not null default '',
    genre text not null default 'Независимый',
    description text not null default '',
    social_link text not null default '',
    duration_ms bigint not null default 0,
    audio_url text not null,
    cover_url text,
    plays_count int not null default 0,
    likes_count int not null default 0,
    moderation_status text not null default 'pending' check (moderation_status in ('pending', 'approved', 'rejected')),
    moderation_reason text not null default '',
    artist_verified boolean not null default false,
    reports_count int not null default 0,
    created_at timestamptz not null default now()
);

alter table public.community_tracks add column if not exists uploader_public_id text not null default '';
alter table public.community_tracks add column if not exists artist_normalized text not null default '';
alter table public.community_tracks add column if not exists moderation_status text not null default 'pending';
alter table public.community_tracks add column if not exists moderation_reason text not null default '';
alter table public.community_tracks add column if not exists artist_verified boolean not null default false;
alter table public.community_tracks add column if not exists reports_count int not null default 0;

create or replace function public.guard_community_track_insert()
returns trigger
language plpgsql
security definer
as $$
declare
    prof public.profiles%rowtype;
    full_slug text;
    part text;
    part_slug text;
    matched_reserved text;
    claimed_owner uuid;
    verified_slug text;
begin
    if auth.uid() is not null then
        new.uploader_id := auth.uid();
    end if;

    select * into prof from public.profiles where id = new.uploader_id;
    full_slug := public.normalize_artist_slug(new.artist);
    verified_slug := public.normalize_artist_slug(prof.verified_artist_name);

    if length(full_slug) < 2 then
        raise exception 'ARTIST_IMPERSONATION: Слишком короткое имя артиста.';
    end if;

    -- Check whole artist name AND feat/collab split parts
    for part in
        select unnest(regexp_split_to_array(coalesce(new.artist, ''), E'(,|&|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+|\\s+x\\s+|\\s+и\\s+)', 'i'))
    loop
        part_slug := public.normalize_artist_slug(part);
        if length(part_slug) >= 2 then
            select display_name into matched_reserved
            from public.reserved_artists
            where slug = part_slug
            limit 1;

            if matched_reserved is not null
               and coalesce(prof.role, 'user') <> 'admin'
               and verified_slug <> part_slug then
                raise exception 'ARTIST_IMPERSONATION: Имя артиста «%» защищено и не принадлежит вашему аккаунту.', matched_reserved;
            end if;

            select id into claimed_owner
            from public.profiles
            where public.normalize_artist_slug(verified_artist_name) = part_slug
              and id <> new.uploader_id
            limit 1;

            if claimed_owner is not null and coalesce(prof.role, 'user') <> 'admin' then
                raise exception 'ARTIST_IMPERSONATION: Псевдоним «%» закреплён за другим подтверждённым артистом.', btrim(part);
            end if;
        end if;
    end loop;

    -- Also block impersonating another non-verified user's active artist pseudonym
    if exists (
        select 1 from public.community_tracks ct
        where ct.artist_normalized = full_slug
          and ct.uploader_id <> new.uploader_id
          and ct.moderation_status <> 'rejected'
    ) and coalesce(prof.role, 'user') <> 'admin' and verified_slug <> full_slug then
        raise exception 'ARTIST_IMPERSONATION: Под именем «%» уже выкладывает треки другой автор VibeMusic.', new.artist;
    end if;

    new.uploader_public_id := coalesce(prof.public_id, '');
    new.artist_normalized := full_slug;
    new.artist_verified := (coalesce(prof.role, 'user') in ('verified_artist', 'moderator', 'admin')
        or (verified_slug <> '' and verified_slug = full_slug));
    new.moderation_status := case
        when coalesce(prof.role, 'user') in ('verified_artist', 'moderator', 'admin') then 'approved'
        else 'pending'
    end;
    new.reports_count := 0;
    return new;
end;
$$;

drop trigger if exists trg_community_track_guard on public.community_tracks;
create trigger trg_community_track_guard
before insert on public.community_tracks
for each row execute function public.guard_community_track_insert();

create or replace function public.guard_community_track_update()
returns trigger
language plpgsql
security definer
as $$
declare
    actor_role text;
begin
    if auth.uid() is not null then
        select role into actor_role from public.profiles where id = auth.uid();
    end if;
    if coalesce(actor_role, 'user') not in ('admin', 'moderator') then
        new.moderation_status := old.moderation_status;
        new.moderation_reason := old.moderation_reason;
        new.artist_verified := old.artist_verified;
        new.uploader_id := old.uploader_id;
        new.uploader_public_id := old.uploader_public_id;
        new.artist := old.artist;
        new.artist_normalized := old.artist_normalized;
    end if;
    return new;
end;
$$;

drop trigger if exists trg_community_track_update_guard on public.community_tracks;
create trigger trg_community_track_update_guard
before update on public.community_tracks
for each row execute function public.guard_community_track_update();

create or replace function public.is_moderator_or_admin()
returns boolean
language sql
security definer
stable
as $$
    select exists (
        select 1 from public.profiles
        where id = auth.uid() and role in ('admin', 'moderator')
    );
$$;

alter table public.community_tracks enable row level security;

drop policy if exists "Community tracks are publicly readable" on public.community_tracks;
create policy "Community tracks are publicly readable"
    on public.community_tracks for select
    to anon, authenticated
    using (
        moderation_status = 'approved'
        or auth.uid() = uploader_id
        or public.is_moderator_or_admin()
    );

drop policy if exists "Authenticated users upload community tracks" on public.community_tracks;
create policy "Authenticated users upload community tracks"
    on public.community_tracks for insert
    to authenticated
    with check (auth.uid() = uploader_id);

drop policy if exists "Anyone can update play/like stats or owner edit" on public.community_tracks;
drop policy if exists "Owners and moderators update community tracks" on public.community_tracks;
create policy "Owners and moderators update community tracks"
    on public.community_tracks
    for update
    to authenticated
    using (
        auth.uid() = uploader_id
        or public.is_moderator_or_admin()
    )
    with check (
        auth.uid() = uploader_id
        or public.is_moderator_or_admin()
    );

drop policy if exists "Owners delete own community tracks" on public.community_tracks;
create policy "Owners delete own community tracks"
    on public.community_tracks for delete
    to authenticated
    using (
        auth.uid() = uploader_id
        or exists (
            select 1 from public.profiles p
            where p.id = auth.uid() and p.role in ('admin', 'moderator')
        )
    );

-- 6. User Reports against Impersonation / Fake Uploads
create table if not exists public.track_reports (
    id uuid primary key default gen_random_uuid(),
    track_id uuid not null references public.community_tracks(id) on delete cascade,
    reporter_id uuid not null references public.profiles(id) on delete cascade,
    reason text not null default '',
    created_at timestamptz not null default now(),
    unique (track_id, reporter_id)
);

alter table public.track_reports enable row level security;

drop policy if exists "Authenticated users submit track reports" on public.track_reports;
create policy "Authenticated users submit track reports"
    on public.track_reports for insert
    to authenticated
    with check (auth.uid() = reporter_id);

drop policy if exists "Reporters and moderators read reports" on public.track_reports;
create policy "Reporters and moderators read reports"
    on public.track_reports for select
    to authenticated
    using (
        auth.uid() = reporter_id
        or exists (
            select 1 from public.profiles p
            where p.id = auth.uid() and p.role in ('admin', 'moderator')
        )
    );

create or replace function public.handle_track_report_insert()
returns trigger
language plpgsql
security definer
as $$
declare
    total_reports int;
begin
    select count(*) into total_reports from public.track_reports where track_id = new.track_id;
    update public.community_tracks
    set reports_count = total_reports,
        moderation_status = case when total_reports >= 3 then 'pending' else moderation_status end,
        moderation_reason = case
            when total_reports >= 3 then 'Авто-скрытие на проверку по жалобам пользователей'
            else moderation_reason
        end
    where id = new.track_id;
    return new;
end;
$$;

drop trigger if exists trg_track_report_insert on public.track_reports;
create trigger trg_track_report_insert
after insert on public.track_reports
for each row execute function public.handle_track_report_insert();

-- 7. Storage Buckets (avatars, community-audio, community-covers)
insert into storage.buckets (id, name, public) values
    ('avatars', 'avatars', true),
    ('community-audio', 'community-audio', true),
    ('community-covers', 'community-covers', true)
on conflict (id) do nothing;

drop policy if exists "Public read avatars and community media" on storage.objects;
create policy "Public read avatars and community media"
    on storage.objects for select
    to public
    using (bucket_id in ('avatars', 'community-audio', 'community-covers'));

drop policy if exists "Authenticated users upload media" on storage.objects;
create policy "Authenticated users upload media"
    on storage.objects for insert
    to authenticated
    with check (bucket_id in ('avatars', 'community-audio', 'community-covers'));

-- 8. Explicit Role Grants (required on newer Supabase projects)
grant usage on schema public to anon, authenticated;
grant select, insert, update, delete on public.profiles to authenticated;
grant select on public.reserved_artists to anon, authenticated;
grant select, insert, update, delete on public.friendships to authenticated;
grant select, insert, update, delete on public.messages to authenticated;
grant select on public.community_tracks to anon, authenticated;
grant delete on public.community_tracks to authenticated;
grant select, insert on public.track_reports to authenticated;

-- 9. Self-service Full Account Deletion RPC
create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
as $$
declare
    uid uuid;
begin
    uid := auth.uid();
    if uid is null then
        raise exception 'Not authenticated';
    end if;
    delete from public.profiles where id = uid;
    delete from auth.users where id = uid;
end;
$$;

grant execute on function public.delete_my_account() to authenticated;

-- Keep fresh installations aligned with the incremental community-track security migration.
-- Restrict community track writes and move counters/likes/moderation to narrow RPCs.
-- Safe to apply to an existing VibeMusic Supabase project.

begin;

-- A signed-in user may update only their own tracks (moderators/admins may
-- update tracks for moderation). The trigger continues protecting author and
-- moderation columns from non-moderators.
drop policy if exists "Anyone can update play/like stats or owner edit" on public.community_tracks;
drop policy if exists "Owners and moderators update community tracks" on public.community_tracks;
create policy "Owners and moderators update community tracks"
    on public.community_tracks
    for update
    to authenticated
    using (
        auth.uid() = uploader_id
        or public.is_moderator_or_admin()
    )
    with check (
        auth.uid() = uploader_id
        or public.is_moderator_or_admin()
    );

-- Prevent client-side writes to aggregate counters, uploader identity and
-- moderation fields. Track owners retain the ordinary content-edit fields;
-- moderation and counters are changed only by the RPCs below.
revoke update on public.community_tracks from anon, authenticated;
grant update (
    title,
    genre,
    description,
    social_link,
    duration_ms,
    audio_url,
    cover_url
) on public.community_tracks to authenticated;

-- Restrict INSERT to client-editable content fields. The database triggers
-- generate uploader identity/moderation metadata and reset all public counters.
revoke insert on public.community_tracks from anon, authenticated;
grant insert (
    title,
    artist,
    genre,
    description,
    social_link,
    duration_ms,
    audio_url,
    cover_url
) on public.community_tracks to authenticated;

create or replace function public.reset_community_track_counters_before_insert()
returns trigger
language plpgsql
set search_path = public, pg_temp
as $$
begin
    new.plays_count := 0;
    new.likes_count := 0;
    new.reports_count := 0;
    return new;
end;
$$;

drop trigger if exists trg_community_track_counter_reset on public.community_tracks;
create trigger trg_community_track_counter_reset
before insert on public.community_tracks
for each row execute function public.reset_community_track_counters_before_insert();

-- Likes are represented per authenticated user. Clients cannot write the
-- aggregate count or impersonate another user's like state.
create table if not exists public.community_track_likes (
    track_id uuid not null references public.community_tracks(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (track_id, user_id)
);

create index if not exists idx_community_track_likes_user
    on public.community_track_likes (user_id, created_at desc);

alter table public.community_track_likes enable row level security;

drop policy if exists "Users read own community likes" on public.community_track_likes;
create policy "Users read own community likes"
    on public.community_track_likes
    for select
    to authenticated
    using (auth.uid() = user_id);

revoke all on public.community_track_likes from anon, authenticated;
grant select on public.community_track_likes to authenticated;

-- Public playback is allowed to increment only the counter of an approved
-- track. UPDATE itself remains unavailable to ordinary non-owners.
create or replace function public.increment_community_track_play(p_track_id uuid)
returns integer
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_plays_count integer;
begin
    update public.community_tracks
       set plays_count = plays_count + 1
     where id = p_track_id
       and moderation_status = 'approved'
    returning plays_count into v_plays_count;

    return v_plays_count;
end;
$$;

revoke all on function public.increment_community_track_play(uuid) from public;
grant execute on function public.increment_community_track_play(uuid) to anon, authenticated;

-- A user's like/unlike is idempotent and updates the aggregate using an
-- atomic +/- 1 only when the per-user row actually changes.
create or replace function public.set_community_track_like(
    p_track_id uuid,
    p_is_liked boolean
)
returns integer
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_user_id uuid := auth.uid();
    v_changed integer := 0;
    v_likes_count integer;
    v_status text;
begin
    if v_user_id is null then
        raise exception 'Authentication required';
    end if;

    select moderation_status
      into v_status
      from public.community_tracks
     where id = p_track_id;

    if not found then
        raise exception 'Community track not found';
    end if;

    if p_is_liked then
        if v_status <> 'approved' then
            raise exception 'Only approved community tracks can be liked';
        end if;

        insert into public.community_track_likes (track_id, user_id)
        values (p_track_id, v_user_id)
        on conflict (track_id, user_id) do nothing;

        get diagnostics v_changed = row_count;

        if v_changed > 0 then
            update public.community_tracks
               set likes_count = likes_count + 1
             where id = p_track_id
            returning likes_count into v_likes_count;
        end if;
    else
        delete from public.community_track_likes
         where track_id = p_track_id
           and user_id = v_user_id;

        get diagnostics v_changed = row_count;

        if v_changed > 0 then
            update public.community_tracks
               set likes_count = greatest(likes_count - 1, 0)
             where id = p_track_id
            returning likes_count into v_likes_count;
        end if;
    end if;

    if v_likes_count is null then
        select likes_count
          into v_likes_count
          from public.community_tracks
         where id = p_track_id;
    end if;

    return coalesce(v_likes_count, 0);
end;
$$;

revoke all on function public.set_community_track_like(uuid, boolean) from public;
grant execute on function public.set_community_track_like(uuid, boolean) to authenticated;

-- Moderation has a dedicated server-side entry point and checks the caller's
-- current database role. It does not expose general-purpose row updates.
create or replace function public.moderate_community_track(
    p_track_id uuid,
    p_approve boolean,
    p_reason text default ''
)
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
    if auth.uid() is null or not public.is_moderator_or_admin() then
        raise exception 'Moderator or administrator role required';
    end if;

    update public.community_tracks
       set moderation_status = case when p_approve then 'approved' else 'rejected' end,
           moderation_reason = left(coalesce(p_reason, ''), 1000)
     where id = p_track_id;

    if not found then
        raise exception 'Community track not found';
    end if;
end;
$$;

revoke all on function public.moderate_community_track(uuid, boolean, text) from public;
grant execute on function public.moderate_community_track(uuid, boolean, text) to authenticated;

commit;
