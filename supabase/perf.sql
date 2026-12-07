-- Performance Advisor fixes: evaluate auth.uid() once per query, index foreign keys
drop policy if exists "read own data"   on public.user_data;
drop policy if exists "insert own data" on public.user_data;
drop policy if exists "update own data" on public.user_data;
drop policy if exists "delete own data" on public.user_data;
create policy "read own data"   on public.user_data for select to authenticated using ((select auth.uid()) = user_id);
create policy "insert own data" on public.user_data for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "update own data" on public.user_data for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "delete own data" on public.user_data for delete to authenticated using ((select auth.uid()) = user_id);

drop policy if exists "send feedback" on public.feedback;
create policy "send feedback" on public.feedback for insert to anon, authenticated with check (user_id is null or user_id = (select auth.uid()));

drop policy if exists "fp insert" on public.friend_profiles;
drop policy if exists "fp update" on public.friend_profiles;
drop policy if exists "fp delete" on public.friend_profiles;
create policy "fp insert" on public.friend_profiles for insert to authenticated with check (user_id = (select auth.uid()));
create policy "fp update" on public.friend_profiles for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "fp delete" on public.friend_profiles for delete to authenticated using (user_id = (select auth.uid()));

drop policy if exists "fr read" on public.friendships;
create policy "fr read" on public.friendships for select to authenticated using (user_id = (select auth.uid()));

drop policy if exists "ch insert" on public.challenges;
drop policy if exists "ch delete" on public.challenges;
create policy "ch insert" on public.challenges for insert to authenticated with check (owner = (select auth.uid()));
create policy "ch delete" on public.challenges for delete to authenticated using (owner = (select auth.uid()));

drop policy if exists "cm insert" on public.challenge_members;
drop policy if exists "cm update" on public.challenge_members;
drop policy if exists "cm delete" on public.challenge_members;
create policy "cm insert" on public.challenge_members for insert to authenticated
  with check (user_id = (select auth.uid()) and exists (select 1 from public.challenges c where c.id = challenge_id and c.owner = (select auth.uid())));
create policy "cm update" on public.challenge_members for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "cm delete" on public.challenge_members for delete to authenticated using (user_id = (select auth.uid()));

create index if not exists feedback_user_idx on public.feedback(user_id);
create index if not exists friendships_friend_idx on public.friendships(friend_id);
create index if not exists challenges_owner_idx on public.challenges(owner);
create index if not exists challenge_members_user_idx on public.challenge_members(user_id);
