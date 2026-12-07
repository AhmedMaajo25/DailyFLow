-- Explicit table privileges (new Supabase projects do not grant them automatically). RLS still applies.
grant usage on schema public to anon, authenticated;
grant select, insert, update, delete on public.user_data to authenticated;
grant insert on public.feedback to anon, authenticated;
grant select, insert, delete on public.friend_profiles to authenticated;
grant update (name, stats, updated_at) on public.friend_profiles to authenticated;
grant select on public.friendships to authenticated;
grant select, insert, delete on public.challenges to authenticated;
grant select, insert, delete on public.challenge_members to authenticated;
grant update (progress, name, updated_at) on public.challenge_members to authenticated;
