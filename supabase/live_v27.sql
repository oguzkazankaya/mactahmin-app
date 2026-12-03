-- v27: canlı skor API-Football'dan (lisanslı kaynak). ESPN yoklaması (live_tick) uygulama ve site yeni tabloya
-- geçene dek yanında çalışmaya devam eder; geçişten sonra ESPN kısmı kaldırılacak.
--
-- Önce (bir kez, kullanıcı): API anahtarı Supabase Vault'a "apisports_key" adıyla eklenir
--   (Dashboard -> Project Settings -> Vault -> New secret). Anahtar bu dosyaya ya da depoya asla yazılmaz.
--
-- İstek tasarrufu:
--   * Günün maç listesi: bütün ligler tek istekte (fixtures?date=), 10 dakikada bir; dünkü liste saatte bir.
--   * Canlı / 15 dakika içinde başlayacak / yeni biten maçlar: 20'li paketler (fixtures?ids=), 15 saniyede bir.
--     Skor, dakika, olaylar (gol, asist, kart), istatistikler ve kadrolar aynı yanıtta gelir.
--   * Yoğun maç gününde ~1.500-2.500 istek (Pro plan: günde 7.500).
-- Öncelik: 5 büyük lig + Süper Lig (diğer ligler ve kupalar sonra listeye eklenecek).

create table if not exists public.live_fx (
  id bigint primary key,              -- API-Football maç kimliği
  league int not null,
  comp text not null,                 -- uygulamadaki yarışma kodu (E0, T1 ...)
  day date not null,                  -- İstanbul saatiyle maç günü
  state text not null,                -- pre / in / post
  status text,                        -- API kısa durum (NS, 1H, HT, 2H, ET, P, FT, AET, PEN, PST, CANC ...)
  elapsed int, extra int,
  home_id int, away_id int, home_name text, away_name text,
  home_score int, away_score int,
  ht_home int, ht_away int, pen_home int, pen_away int,
  kickoff timestamptz,
  events jsonb,                       -- [{k: gol|pen|kk|kp|sari|kirmizi, m: "45+2", h: ev mi, p: oyuncu, a: asist}]
  home_stats jsonb, away_stats jsonb, -- {"Total Shots": 12, "Corner Kicks": 5, "expected_goals": "1.23", ...}
  lineups jsonb,
  updated_at timestamptz not null default now(),
  ended_at timestamptz
);
create index if not exists live_fx_day on public.live_fx (day, comp);
alter table public.live_fx enable row level security;
drop policy if exists "canlı skor herkese açık (api)" on public.live_fx;
create policy "canlı skor herkese açık (api)" on public.live_fx for select using (true);
revoke all on public.live_fx from anon, authenticated;
grant select on public.live_fx to anon, authenticated;

create or replace view public.live_fx_v with (security_invoker = true) as
  select f.*, extract(epoch from (now() - f.updated_at))::int as age_s from public.live_fx f;
grant select on public.live_fx_v to anon, authenticated;

create table if not exists public.live_fx_polls (
  k text primary key,                 -- 'day:2026-12-03' ya da 'ids:<ilk maç kimliği>'
  last_request timestamptz, request_id bigint
);
alter table public.live_fx_polls enable row level security;
revoke all on public.live_fx_polls from anon, authenticated;

-- tek bir maç kaydını işler (liste ya da ayrıntı yanıtındaki bir öğe)
create or replace function public.live_fx_upsert(f jsonb, comps jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  lg int := (f->'league'->>'id')::int;
  code text := comps->>(lg::text);
  st text := upper(coalesce(f->'fixture'->'status'->>'short', ''));
  state text;
  ko timestamptz := (f->'fixture'->>'date')::timestamptz;
  hid int := (f->'teams'->'home'->>'id')::int;
  detailed boolean := f ? 'events' or f ? 'statistics';
begin
  if code is null then return; end if;
  state := case when st in ('FT', 'AET', 'PEN', 'PST', 'CANC', 'ABD', 'AWD', 'WO') then 'post'
                when st in ('1H', 'HT', '2H', 'ET', 'BT', 'P', 'SUSP', 'INT', 'LIVE') then 'in'
                else 'pre' end;
  insert into public.live_fx as x (id, league, comp, day, state, status, elapsed, extra, home_id, away_id, home_name, away_name,
    home_score, away_score, ht_home, ht_away, pen_home, pen_away, kickoff, events, home_stats, away_stats, lineups, updated_at, ended_at)
  values ((f->'fixture'->>'id')::bigint, lg, code, (ko at time zone 'Europe/Istanbul')::date, state, st,
    (f->'fixture'->'status'->>'elapsed')::int, (f->'fixture'->'status'->>'extra')::int,
    hid, (f->'teams'->'away'->>'id')::int, f->'teams'->'home'->>'name', f->'teams'->'away'->>'name',
    (f->'goals'->>'home')::int, (f->'goals'->>'away')::int,
    (f->'score'->'halftime'->>'home')::int, (f->'score'->'halftime'->>'away')::int,
    (f->'score'->'penalty'->>'home')::int, (f->'score'->'penalty'->>'away')::int,
    ko,
    case when detailed then (
      select jsonb_agg(jsonb_build_object(
        'k', case when e->>'type' = 'Goal' and e->>'detail' = 'Own Goal' then 'kk'
                  when e->>'type' = 'Goal' and e->>'detail' = 'Penalty' then 'pen'
                  when e->>'type' = 'Goal' and e->>'detail' = 'Missed Penalty' then 'kp'
                  when e->>'type' = 'Goal' then 'gol'
                  when e->>'detail' ilike '%red%' or e->>'detail' ilike '%second yellow%' then 'kirmizi'
                  else 'sari' end,
        'm', (e->'time'->>'elapsed') || coalesce('+' || (e->'time'->>'extra'), ''),
        'h', (e->'team'->>'id')::int = hid,
        'p', e->'player'->>'name',
        'a', case when e->>'type' = 'Goal' then e->'assist'->>'name' end) order by ord)
      from jsonb_array_elements(coalesce(f->'events', '[]'::jsonb)) with ordinality as t(e, ord)
      -- penaltı atışları (dakika 120 sonrası "Penalty Shootout") skor olayı değil
      where e->>'type' in ('Goal', 'Card') and coalesce(e->>'comments', '') <> 'Penalty Shootout') end,
    case when detailed then (select jsonb_object_agg(s->>'type', s->'value')
      from jsonb_array_elements(coalesce(f->'statistics', '[]'::jsonb)) t, jsonb_array_elements(coalesce(t->'statistics', '[]'::jsonb)) s
      where (t->'team'->>'id')::int = hid) end,
    case when detailed then (select jsonb_object_agg(s->>'type', s->'value')
      from jsonb_array_elements(coalesce(f->'statistics', '[]'::jsonb)) t, jsonb_array_elements(coalesce(t->'statistics', '[]'::jsonb)) s
      where (t->'team'->>'id')::int = (f->'teams'->'away'->>'id')::int) end,
    case when detailed then f->'lineups' end,
    now(),
    case when state = 'post' then least(now(), ko + interval '115 minutes') end)
  on conflict (id) do update set state = excluded.state, status = excluded.status, elapsed = excluded.elapsed, extra = excluded.extra,
    home_score = excluded.home_score, away_score = excluded.away_score, ht_home = excluded.ht_home, ht_away = excluded.ht_away,
    pen_home = excluded.pen_home, pen_away = excluded.pen_away, kickoff = excluded.kickoff, day = excluded.day,
    -- liste yanıtında ayrıntı yok: önceki ayrıntı korunur
    events = coalesce(excluded.events, x.events), home_stats = coalesce(excluded.home_stats, x.home_stats),
    away_stats = coalesce(excluded.away_stats, x.away_stats),
    lineups = case when excluded.lineups is not null and jsonb_array_length(excluded.lineups) > 0 then excluded.lineups else x.lineups end,
    updated_at = now(),
    ended_at = case when excluded.state = 'post' then coalesce(x.ended_at, now()) end;
end; $$;
revoke all on function public.live_fx_upsert(jsonb, jsonb) from public, anon, authenticated;

create or replace function public.live_tick_api() returns void
language plpgsql security definer set search_path = '' as $$
declare
  -- API lig kimliği -> uygulama kodu (öncelik: 5 büyük lig + Süper Lig)
  comps jsonb := '{"39":"E0","140":"SP1","78":"D1","135":"I1","61":"F1","203":"T1"}';
  key text;
  p record; r record; body jsonb; f jsonb;
  today date := (now() at time zone 'Europe/Istanbul')::date;
  d date; every interval; ids bigint[]; chunk bigint[]; i int;
begin
  select decrypted_secret into key from vault.decrypted_secrets where name = 'apisports_key' limit 1;
  if key is null then return; end if;

  -- 1) gelen yanıtları işle
  for p in select * from public.live_fx_polls where request_id is not null loop
    select * into r from net._http_response where id = p.request_id;
    if not found then
      if p.last_request < now() - interval '60 seconds' then
        update public.live_fx_polls set request_id = null where k = p.k;
      end if;
      continue;
    end if;
    update public.live_fx_polls set request_id = null where k = p.k;
    delete from net._http_response where id = p.request_id;
    if r.status_code <> 200 or r.content is null then continue; end if;
    begin body := r.content::jsonb; exception when others then continue; end;
    for f in select * from jsonb_array_elements(coalesce(body->'response', '[]'::jsonb)) loop
      begin perform public.live_fx_upsert(f, comps); exception when others then null; end;
    end loop;
  end loop;

  -- 2) günün listesi (bütün ligler tek istek): bugün 10 dakikada bir, dün saatte bir
  foreach d in array array[today, today - 1] loop
    every := case when d = today then interval '10 minutes' else interval '60 minutes' end;
    select * into p from public.live_fx_polls where k = 'day:' || d;
    if found and (p.request_id is not null or p.last_request > now() - every) then continue; end if;
    insert into public.live_fx_polls (k, last_request, request_id)
    values ('day:' || d, now(), net.http_get(
      url := 'https://v3.football.api-sports.io/fixtures?date=' || d || '&timezone=Europe/Istanbul',
      headers := jsonb_build_object('x-apisports-key', key),
      timeout_milliseconds := 20000))
    on conflict (k) do update set last_request = excluded.last_request, request_id = excluded.request_id;
  end loop;

  -- 3) canlı, 15 dakika içinde başlayacak ve son 10 dakikada biten maçlar: 20'li paketlerle 15 saniyede bir
  select array_agg(id order by id) into ids from public.live_fx
  where state = 'in'
     or (state = 'pre' and kickoff < now() + interval '15 minutes' and kickoff > now() - interval '3 hours')
     or (state = 'post' and ended_at > now() - interval '10 minutes');
  if ids is not null then
    i := 1;
    while i <= array_length(ids, 1) loop
      chunk := ids[i:i + 19];
      select * into p from public.live_fx_polls where k = 'ids:' || chunk[1];
      if not (found and (p.request_id is not null or p.last_request > now() - interval '15 seconds')) then
        insert into public.live_fx_polls (k, last_request, request_id)
        values ('ids:' || chunk[1], now(), net.http_get(
          url := 'https://v3.football.api-sports.io/fixtures?ids=' || array_to_string(chunk, '-') || '&timezone=Europe/Istanbul',
          headers := jsonb_build_object('x-apisports-key', key),
          timeout_milliseconds := 20000))
        on conflict (k) do update set last_request = excluded.last_request, request_id = excluded.request_id;
      end if;
      i := i + 20;
    end loop;
  end if;

  -- 4) temizlik
  delete from public.live_fx where day < today - 3;
  delete from public.live_fx_polls where last_request < now() - interval '1 day';
end; $$;
revoke all on function public.live_tick_api() from public, anon, authenticated;

-- Zamanlama: yeni bir zamanlanmış görev eklenmez. Var olan 10 saniyelik 'canli-skor' görevi live_tick() çağırıyor;
-- geçiş süresince o fonksiyonun sonundan live_tick_api() de çağrılır (aşağıdaki satır, onaydan sonra çalıştırılır):
--   alter function ... yerine: live_tick() gövdesinin sonuna "perform public.live_tick_api();" eklenir.
-- Ayrı denemek için elle: select public.live_tick_api();  (birkaç saniye sonra tekrar; sonra select * from public.live_fx;)
