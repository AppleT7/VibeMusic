begin;

-- Keep public playback counting available, but never let anonymous clients
-- invoke authenticated like or moderation RPCs.
revoke all on function public.set_community_track_like(uuid, boolean) from public, anon;
grant execute on function public.set_community_track_like(uuid, boolean) to authenticated;

revoke all on function public.moderate_community_track(uuid, boolean, text) from public, anon;
grant execute on function public.moderate_community_track(uuid, boolean, text) to authenticated;

commit;
