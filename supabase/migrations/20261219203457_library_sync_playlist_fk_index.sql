-- Index the complete playlist-item foreign key, including tombstoned rows.
begin;

create index if not exists idx_user_library_playlist_items_user_playlist
    on public.user_library_playlist_items (user_id, playlist_id);

commit;
