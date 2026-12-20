begin;

-- Defense in depth: the private schema is not exposed and has no client grants,
-- and RLS remains enabled if the API schema configuration changes in the future.
alter table private.community_play_rate_limit_secret enable row level security;
alter table private.community_play_rate_limits enable row level security;

commit;
