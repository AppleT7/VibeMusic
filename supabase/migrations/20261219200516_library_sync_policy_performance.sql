-- Tighten library-sync RLS evaluation cost and cover dependent-row foreign keys.
begin;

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

create index if not exists idx_user_library_history_user_track
    on public.user_library_history (user_id, track_id);
create index if not exists idx_user_library_playlist_items_user_track
    on public.user_library_playlist_items (user_id, track_id);

commit;