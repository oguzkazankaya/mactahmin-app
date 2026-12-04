-- v36: favori takımlar ve "İlk 11'ler açıklandı" bildirimi
--  1. favorite_teams: üyenin favori takımları (uygulama yazar; telefon değişse de kalır). Takımın maçları uygulama
--     tarafından favorilere kendiliğinden eklenir, bu yüzden gol / kart / sonuç bildirimleri eskisi gibi gelir.
--  2. İlk 11 bildirimi: canlı skor sunucusu kadroları maçtan 75-15 dakika önce alır (live_v35). Kadro ilk kez
--     gelince yalnızca o takımları favorileyen üyelere bildirim gider: yeni sürümlere takım konusu (t_<API takım
--     kimliği>, uygulama favori takımlarının konusuna abone olur), konu aboneliği olmayan cihazlara tek tek.
--  favori-bildirim fonksiyonunda değişiklik yok ('topic:t_<kimlik>' mevcut konu biçimine uyar).

-- 1. favori takımlar ---------------------------------------------------------------------------------------
create table if not exists public.favorite_teams (
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  team text not null check (char_length(team) between 1 and 100),
  team_id int not null check (team_id > 0),
  created_at timestamptz not null default now(),
  primary key (user_id, team)
);
create index if not exists favorite_teams_team on public.favorite_teams (team_id);
alter table public.favorite_teams enable row level security;
drop policy if exists "kendi favori takımlarım" on public.favorite_teams;
create policy "kendi favori takımlarım" on public.favorite_teams for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.favorite_teams from anon, authenticated;
grant select, delete on public.favorite_teams to authenticated;
grant insert (team, team_id) on public.favorite_teams to authenticated;

-- 2. kadro açıklanınca bildirim -----------------------------------------------------------------------------
create or replace function public.live_fx_lineup_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  mid text := 'a' || new.id;
begin
  if new.state <> 'pre' or new.kickoff is null or new.kickoff < now() - interval '5 minutes' then return new; end if;
  if new.lineups is null or jsonb_typeof(new.lineups) <> 'array' or jsonb_array_length(new.lineups) = 0 then return new; end if;
  if old.lineups is not null and jsonb_typeof(old.lineups) = 'array' and jsonb_array_length(old.lineups) > 0 then return new; end if;
  if not exists (select 1 from public.favorite_teams ft where ft.team_id in (new.home_id, new.away_id)) then return new; end if;
  if public.push_enqueue(mid, 'ilk11', '📋 İlk 11''ler açıklandı',
       coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?') || ' · '
         || to_char(new.kickoff at time zone 'Europe/Istanbul', 'HH24:MI'),
       'ilk11:' || mid, false) then
    perform net.http_post(
      url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
      body := '{}'::jsonb,
      headers := public.push_hook_headers(),
      timeout_milliseconds := 20000);
  end if;
  return new;
exception when others then
  -- bildirim hatası canlı skor güncellemesini asla bozmasın
  return new;
end; $$;
revoke all on function public.live_fx_lineup_push() from public, anon, authenticated;
drop trigger if exists live_fx_lineup_push on public.live_fx;
create trigger live_fx_lineup_push after update of lineups on public.live_fx
  for each row when (old.lineups is distinct from new.lineups) execute function public.live_fx_lineup_push();

-- 3. kuyruk: ilk 11 bildirimleri favori takım sahiplerine, diğerleri eskisi gibi favori maç sahiplerine ------------
create or replace function public.push_take(n int default 200)
returns table (id bigint, token text, title text, body text, match_key text, tag text, silent boolean, tries int)
language plpgsql security definer set search_path = '' as $$
begin
  -- 15 dakikadan eski bildirimler artık anlamsız
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  delete from public.push_retry r where r.created_at < now() - interval '15 minutes';
  delete from public.push_sent s where s.created_at < now() - interval '4 days';
  return query
  with taken as (
    delete from public.push_outbox o
     where o.id in (select o2.id from public.push_outbox o2 order by o2.id limit n for update skip locked)
    returning o.id, o.espn_id, o.title, o.body, o.tag, o.silent
  ), retried as (
    delete from public.push_retry r
     where r.id in (select r2.id from public.push_retry r2 where r2.not_before <= now() order by r2.id limit n for update skip locked)
    returning r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries
  ), lineup as (
    -- ilk 11 bildirimi: maçın iki takımı (API takım kimliği)
    select t.*, x.home_id, x.away_id
      from taken t
      join public.live_fx x on t.espn_id = 'a' || x.id
     where coalesce(t.tag, '') like 'ilk11:%'
  )
  select * from (
    -- eski sürümler: cihaz başına
    select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and not pt.topics
     where coalesce(t.tag, '') not like 'ilk11:%'
     order by t.id, pt.token, f.created_at desc
  ) a
  union all
  select * from (
    -- yeni sürümler: maç başına tek konu mesajı (en az bir konu cihazı bu maçı izliyorsa)
    select distinct on (t.id) t.id, 'topic:m_' || t.espn_id, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and pt.topics
     where t.espn_id ~ '^[A-Za-z0-9_-]{1,60}$' and coalesce(t.tag, '') not like 'ilk11:%'
     order by t.id, f.created_at desc
  ) b
  union all
  select * from (
    -- ilk 11: konu aboneliği olmayan cihazlara tek tek
    select distinct on (l.id, pt.token) l.id, pt.token, l.title, l.body,
           (select f.match_key from public.favorites f where f.espn_id = l.espn_id and f.user_id = ft.user_id limit 1),
           l.tag, l.silent, 0 as tries
      from lineup l
      join public.favorite_teams ft on ft.team_id in (l.home_id, l.away_id)
      join public.push_tokens pt on pt.user_id = ft.user_id and not pt.topics
     order by l.id, pt.token
  ) c
  union all
  select * from (
    -- ilk 11: takım konusu (t_<takım kimliği>), konu cihazı o takımı favorilediyse
    select distinct on (l.id, ft.team_id) l.id, 'topic:t_' || ft.team_id, l.title, l.body,
           (select f.match_key from public.favorites f where f.espn_id = l.espn_id limit 1),
           l.tag, l.silent, 0 as tries
      from lineup l
      join public.favorite_teams ft on ft.team_id in (l.home_id, l.away_id)
      join public.push_tokens pt on pt.user_id = ft.user_id and pt.topics
     order by l.id, ft.team_id
  ) d
  union all
  -- yeniden deneme: kimlik negatif (kuyruktaki bildirimlerle karışmasın)
  select -r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries from retried r;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;
