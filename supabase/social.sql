-- DailyFlow: feedback, friends and challenges. Safe to run more than once.
-- After this file, run grants.sql, harden.sql and perf.sql (they replace the helper functions and tune the policies).

-- ---------- Feedback (anyone can send, only the project owner reads it in the dashboard) ----------
create table if not exists public.feedback (
  id          bigint generated always as identity primary key,
  created_at  timestamptz not null default now(),
  user_id     uuid references auth.users(id) on delete set null,
  email       text check (email is null or char_length(email) <= 200),
  kind        text not null default 'idea' check (kind in ('idea','problem','praise','other')),
  message     text not null check (char_length(message) between 1 and 4000),
  app_version text check (char_length(app_version) <= 40),
  platform    text check (char_length(platform) <= 40),
  lang        text check (char_length(lang) <= 8)
);
alter table public.feedback enable row level security;
drop policy if exists "send feedback" on public.feedback;
create policy "send feedback" on public.feedback for insert to anon, authenticated
  with check (user_id is null or user_id = auth.uid());
-- No select policy on purpose: users can send, nobody can read through the app.

-- ---------- Friends ----------
create table if not exists public.friend_profiles (
  user_id    uuid primary key references auth.users(id) on delete cascade,
  code       text unique not null default upper(substr(md5(gen_random_uuid()::text), 1, 6)),
  name       text not null default '' check (char_length(name) <= 40),
  stats      jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);
create table if not exists public.friendships (
  user_id    uuid not null references auth.users(id) on delete cascade,
  friend_id  uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, friend_id)
);
create table if not exists public.challenges (
  id         uuid primary key default gen_random_uuid(),
  code       text unique not null default upper(substr(md5(gen_random_uuid()::text), 1, 6)),
  owner      uuid not null references auth.users(id) on delete cascade,
  title      text not null check (char_length(title) between 1 and 80),
  kind       text not null check (kind in ('prayers','habits','focus','pages','steps')),
  target     int  not null check (target > 0),
  starts     date not null,
  ends       date not null check (ends >= starts),
  created_at timestamptz not null default now()
);
create table if not exists public.challenge_members (
  challenge_id uuid not null references public.challenges(id) on delete cascade,
  user_id      uuid not null references auth.users(id) on delete cascade,
  name         text not null default '' check (char_length(name) <= 40),
  progress     int  not null default 0,
  updated_at   timestamptz not null default now(),
  primary key (challenge_id, user_id)
);
alter table public.friend_profiles   enable row level security;
alter table public.friendships       enable row level security;
alter table public.challenges        enable row level security;
alter table public.challenge_members enable row level security;

create or replace function public.df_is_friend(other uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.friendships where user_id = auth.uid() and friend_id = other)
$$;
create or replace function public.df_in_challenge(cid uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.challenge_members where challenge_id = cid and user_id = auth.uid())
$$;

drop policy if exists "fp read"   on public.friend_profiles;
drop policy if exists "fp insert" on public.friend_profiles;
drop policy if exists "fp update" on public.friend_profiles;
drop policy if exists "fp delete" on public.friend_profiles;
create policy "fp read"   on public.friend_profiles for select to authenticated using (user_id = auth.uid() or public.df_is_friend(user_id));
create policy "fp insert" on public.friend_profiles for insert to authenticated with check (user_id = auth.uid());
create policy "fp update" on public.friend_profiles for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
create policy "fp delete" on public.friend_profiles for delete to authenticated using (user_id = auth.uid());

drop policy if exists "fr read" on public.friendships;
create policy "fr read" on public.friendships for select to authenticated using (user_id = auth.uid());

drop policy if exists "ch read"   on public.challenges;
drop policy if exists "ch insert" on public.challenges;
drop policy if exists "ch delete" on public.challenges;
create policy "ch read"   on public.challenges for select to authenticated using (owner = auth.uid() or public.df_in_challenge(id));
create policy "ch insert" on public.challenges for insert to authenticated with check (owner = auth.uid());
create policy "ch delete" on public.challenges for delete to authenticated using (owner = auth.uid());

drop policy if exists "cm read"   on public.challenge_members;
drop policy if exists "cm insert" on public.challenge_members;
drop policy if exists "cm update" on public.challenge_members;
drop policy if exists "cm delete" on public.challenge_members;
create policy "cm read"   on public.challenge_members for select to authenticated using (public.df_in_challenge(challenge_id));
create policy "cm insert" on public.challenge_members for insert to authenticated
  with check (user_id = auth.uid() and exists (select 1 from public.challenges c where c.id = challenge_id and c.owner = auth.uid()));
create policy "cm update" on public.challenge_members for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
create policy "cm delete" on public.challenge_members for delete to authenticated using (user_id = auth.uid());

-- Add a friend by their code (both people then see each other's shared stats)
create or replace function public.df_add_friend(p_code text) returns json
language plpgsql security definer set search_path = public as $$
declare f public.friend_profiles;
begin
  if auth.uid() is null then raise exception 'Not signed in'; end if;
  if not exists (select 1 from public.friend_profiles where user_id = auth.uid()) then raise exception 'Turn on sharing first'; end if;
  select * into f from public.friend_profiles where code = upper(trim(p_code));
  if not found then raise exception 'No one has that code'; end if;
  if f.user_id = auth.uid() then raise exception 'That is your own code'; end if;
  insert into public.friendships(user_id, friend_id) values (auth.uid(), f.user_id), (f.user_id, auth.uid()) on conflict do nothing;
  return json_build_object('name', f.name);
end $$;

create or replace function public.df_remove_friend(p_friend uuid) returns void
language sql security definer set search_path = public as $$
  delete from public.friendships where (user_id = auth.uid() and friend_id = p_friend) or (user_id = p_friend and friend_id = auth.uid());
$$;

-- Stop sharing: removes your public profile, friendships and challenge places
create or replace function public.df_stop_sharing() returns void
language sql security definer set search_path = public as $$
  delete from public.friendships where user_id = auth.uid() or friend_id = auth.uid();
  delete from public.challenge_members where user_id = auth.uid();
  delete from public.friend_profiles where user_id = auth.uid();
$$;

create or replace function public.df_join_challenge(p_code text) returns json
language plpgsql security definer set search_path = public as $$
declare c public.challenges; nm text;
begin
  if auth.uid() is null then raise exception 'Not signed in'; end if;
  select * into c from public.challenges where code = upper(trim(p_code));
  if not found then raise exception 'No challenge has that code'; end if;
  if c.ends < current_date then raise exception 'That challenge has ended'; end if;
  select name into nm from public.friend_profiles where user_id = auth.uid();
  insert into public.challenge_members(challenge_id, user_id, name) values (c.id, auth.uid(), coalesce(nm, '')) on conflict do nothing;
  return json_build_object('id', c.id, 'title', c.title);
end $$;

revoke all on function public.df_add_friend(text), public.df_remove_friend(uuid), public.df_stop_sharing(), public.df_join_challenge(text) from public, anon;
grant execute on function public.df_add_friend(text), public.df_remove_friend(uuid), public.df_stop_sharing(), public.df_join_challenge(text) to authenticated;
grant execute on function public.df_is_friend(uuid), public.df_in_challenge(uuid) to authenticated;

-- Members may only change their own progress and name, profiles only their name and stats
revoke update on public.challenge_members from authenticated;
grant update (progress, name, updated_at) on public.challenge_members to authenticated;
revoke update on public.friend_profiles from authenticated;
grant update (name, stats, updated_at) on public.friend_profiles to authenticated;
