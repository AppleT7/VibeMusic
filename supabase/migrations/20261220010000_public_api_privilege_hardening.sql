-- Harden public API role privileges and keep ownership policies efficient.
-- Trigger functions are executed by their triggers; clients must not call them as RPCs.

begin;

-- Browser/mobile roles do not need DDL-related table privileges. In particular,
-- TRUNCATE bypasses row-level security and must never be granted to API roles.
revoke truncate, references, trigger on table
    public.community_track_likes,
    public.community_tracks,
    public.friendships,
    public.messages,
    public.profiles,
    public.reserved_artists,
    public.track_reports,
    public.user_library_changes,
    public.user_library_favorites,
    public.user_library_history,
    public.user_library_playlist_items,
    public.user_library_playlists,
    public.user_library_sync_state,
    public.user_library_tracks
    from public, anon, authenticated;

-- These functions are internal trigger callbacks, not public RPC endpoints.
-- Revoking EXECUTE does not prevent their attached triggers from firing.
revoke all on function public.guard_community_track_insert()
    from public, anon, authenticated;
revoke all on function public.guard_community_track_update()
    from public, anon, authenticated;
revoke all on function public.guard_profile_privilege_columns()
    from public, anon, authenticated;
revoke all on function public.handle_track_report_insert()
    from public, anon, authenticated;
revoke all on function public.reset_community_track_counters_before_insert()
    from public, anon, authenticated;
revoke all on function public.generate_vibe_public_id()
    from public, anon, authenticated;
revoke all on function public.normalize_artist_slug(text)
    from public, anon, authenticated;

-- Account deletion is a signed-in user action, never an anonymous RPC.
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

-- Pin the search path for SECURITY DEFINER helpers that remain in use.
alter function public.guard_community_track_insert()
    set search_path = public, pg_temp;
alter function public.guard_community_track_update()
    set search_path = public, pg_temp;
alter function public.guard_profile_privilege_columns()
    set search_path = public, pg_temp;
alter function public.handle_track_report_insert()
    set search_path = public, pg_temp;
alter function public.is_moderator_or_admin()
    security invoker;
alter function public.is_moderator_or_admin()
    set search_path = public, pg_temp;
alter function public.delete_my_account()
    set search_path = public, pg_temp;
alter function public.generate_vibe_public_id()
    set search_path = public, pg_temp;
alter function public.normalize_artist_slug(text)
    set search_path = public, pg_temp;

-- The moderation helper is evaluated as the caller. Authenticated users can
-- read profiles under the existing profile policy; anonymous users never need
-- this helper because public reads are restricted to approved tracks.
revoke all on function public.is_moderator_or_admin() from public, anon;
grant execute on function public.is_moderator_or_admin() to authenticated;

-- Wrap auth.uid() in scalar subqueries so it is evaluated once per statement.

drop policy if exists "Users read own community likes" on public.community_track_likes;
create policy "Users read own community likes"
    on public.community_track_likes
    for select
    to authenticated
    using ((select auth.uid()) = user_id);

drop policy if exists "Community tracks are publicly readable" on public.community_tracks;
drop policy if exists "Authenticated users read community tracks" on public.community_tracks;
create policy "Community tracks are publicly readable"
    on public.community_tracks
    for select
    to anon
    using (moderation_status = 'approved');

create policy "Authenticated users read community tracks"
    on public.community_tracks
    for select
    to authenticated
    using (
        moderation_status = 'approved'
        or (select auth.uid()) = uploader_id
        or public.is_moderator_or_admin()
    );

drop policy if exists "Authenticated users upload community tracks" on public.community_tracks;
create policy "Authenticated users upload community tracks"
    on public.community_tracks
    for insert
    to authenticated
    with check ((select auth.uid()) = uploader_id);

drop policy if exists "Owners and moderators update community tracks" on public.community_tracks;
create policy "Owners and moderators update community tracks"
    on public.community_tracks
    for update
    to authenticated
    using (
        (select auth.uid()) = uploader_id
        or public.is_moderator_or_admin()
    )
    with check (
        (select auth.uid()) = uploader_id
        or public.is_moderator_or_admin()
    );

drop policy if exists "Owners delete own community tracks" on public.community_tracks;
create policy "Owners delete own community tracks"
    on public.community_tracks
    for delete
    to authenticated
    using (
        (select auth.uid()) = uploader_id
        or exists (
            select 1
            from public.profiles p
            where p.id = (select auth.uid())
              and p.role in ('admin', 'moderator')
        )
    );

drop policy if exists "Authenticated users submit track reports" on public.track_reports;
create policy "Authenticated users submit track reports"
    on public.track_reports
    for insert
    to authenticated
    with check ((select auth.uid()) = reporter_id);

drop policy if exists "Reporters and moderators read reports" on public.track_reports;
create policy "Reporters and moderators read reports"
    on public.track_reports
    for select
    to authenticated
    using (
        (select auth.uid()) = reporter_id
        or exists (
            select 1
            from public.profiles p
            where p.id = (select auth.uid())
              and p.role in ('admin', 'moderator')
        )
    );

drop policy if exists "Accept incoming friend request" on public.friendships;
create policy "Accept incoming friend request"
    on public.friendships
    for update
    to authenticated
    using (
        (select auth.uid()) = addressee_id
        or (select auth.uid()) = requester_id
    );

drop policy if exists "Create friend request" on public.friendships;
create policy "Create friend request"
    on public.friendships
    for insert
    to authenticated
    with check ((select auth.uid()) = requester_id);

drop policy if exists "Delete friendship" on public.friendships;
create policy "Delete friendship"
    on public.friendships
    for delete
    to authenticated
    using (
        (select auth.uid()) = addressee_id
        or (select auth.uid()) = requester_id
    );

drop policy if exists "View own friendships" on public.friendships;
create policy "View own friendships"
    on public.friendships
    for select
    to authenticated
    using (
        (select auth.uid()) = requester_id
        or (select auth.uid()) = addressee_id
    );

drop policy if exists "Read own messages" on public.messages;
create policy "Read own messages"
    on public.messages
    for select
    to authenticated
    using (
        (select auth.uid()) = sender_id
        or (select auth.uid()) = receiver_id
    );

drop policy if exists "Send own messages" on public.messages;
create policy "Send own messages"
    on public.messages
    for insert
    to authenticated
    with check ((select auth.uid()) = sender_id);

drop policy if exists "Users insert own profile" on public.profiles;
create policy "Users insert own profile"
    on public.profiles
    for insert
    to authenticated
    with check ((select auth.uid()) = id);

drop policy if exists "Users update own profile" on public.profiles;
create policy "Users update own profile"
    on public.profiles
    for update
    to authenticated
    using ((select auth.uid()) = id);

commit;
