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
