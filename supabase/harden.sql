-- Move the RLS helper functions out of the public API (Security Advisor fix)
create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

create or replace function private.is_friend(other uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.friendships where user_id = (select auth.uid()) and friend_id = other)
$$;
create or replace function private.in_challenge(cid uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.challenge_members where challenge_id = cid and user_id = (select auth.uid()))
$$;
revoke all on function private.is_friend(uuid), private.in_challenge(uuid) from public, anon;
grant execute on function private.is_friend(uuid), private.in_challenge(uuid) to authenticated;

drop policy if exists "fp read" on public.friend_profiles;
create policy "fp read" on public.friend_profiles for select to authenticated using (user_id = (select auth.uid()) or private.is_friend(user_id));
drop policy if exists "ch read" on public.challenges;
create policy "ch read" on public.challenges for select to authenticated using (owner = (select auth.uid()) or private.in_challenge(id));
drop policy if exists "cm read" on public.challenge_members;
create policy "cm read" on public.challenge_members for select to authenticated using (private.in_challenge(challenge_id));

drop function if exists public.df_is_friend(uuid);
drop function if exists public.df_in_challenge(uuid);
