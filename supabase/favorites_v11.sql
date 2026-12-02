-- v11: favori maçlar ve bildirim cihazları
create table if not exists public.favorites (
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  match_key text not null check (char_length(match_key) between 3 and 200),
  espn_id text,
  home text, away text, kickoff timestamptz,
  created_at timestamptz not null default now(),
  primary key (user_id, match_key)
);
create index if not exists favorites_espn on public.favorites (espn_id);
alter table public.favorites enable row level security;
drop policy if exists "kendi favorilerim" on public.favorites;
create policy "kendi favorilerim" on public.favorites for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.favorites from anon, authenticated;
grant select, insert, update (espn_id), delete on public.favorites to authenticated;
-- kendi satırı dışında yazılamaz
grant insert (match_key, espn_id, home, away, kickoff) on public.favorites to authenticated;

-- bildirim cihazları (FCM anahtarı); yalnızca sahibi görür / siler
create table if not exists public.push_tokens (
  token text primary key check (char_length(token) between 20 and 4096),
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  platform text not null default 'android',
  updated_at timestamptz not null default now()
);
alter table public.push_tokens enable row level security;
drop policy if exists "kendi cihazlarım" on public.push_tokens;
create policy "kendi cihazlarım" on public.push_tokens for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.push_tokens from anon, authenticated;
grant select, delete on public.push_tokens to authenticated;
grant insert (token, platform), update (updated_at) on public.push_tokens to authenticated;
