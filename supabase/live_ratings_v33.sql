-- v33: Canlı oyuncu puanları. Canlı skor sunucusu ayrıntıyı zaten "fixtures?ids=" ile alıyor; o yanıtta her oyuncunun
-- maç puanı (API-Football, 0-10) da var. Puanlar live_fx.ratings sütununa yazılır: {"<oyuncu kimliği>": 7.3, ...}.
-- EK İSTEK YOK: aynı yanıttan okunur, API kullanımı değişmez.
--
-- live_fx_upsert'e dokunmadan: eski işlev live_fx_upsert_base adını alır, yeni live_fx_upsert önce onu çağırır,
-- sonra puanları yazar. Dosya birden çok kez çalıştırılabilir.

alter table public.live_fx add column if not exists ratings jsonb;

do $$
begin
  if not exists (
    select 1 from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and p.proname = 'live_fx_upsert_base'
  ) then
    alter function public.live_fx_upsert(jsonb, jsonb) rename to live_fx_upsert_base;
  end if;
end $$;
revoke all on function public.live_fx_upsert_base(jsonb, jsonb) from public, anon, authenticated;

create or replace function public.live_fx_upsert(f jsonb, comps jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  r jsonb;
begin
  perform public.live_fx_upsert_base(f, comps);
  if not (f ? 'players') then return; end if;
  select jsonb_object_agg(pl->'player'->>'id', round((pl->'statistics'->0->'games'->>'rating')::numeric, 1))
    into r
    from jsonb_array_elements(coalesce(f->'players', '[]'::jsonb)) t,
         jsonb_array_elements(coalesce(t->'players', '[]'::jsonb)) pl
   where coalesce(pl->'player'->>'id', '') ~ '^[0-9]+$'
     and coalesce(pl->'statistics'->0->'games'->>'rating', '') ~ '^[0-9]+(\.[0-9]+)?$';
  if r is null then return; end if;
  update public.live_fx x set ratings = r
   where x.id = (f->'fixture'->>'id')::bigint and x.ratings is distinct from r;
exception when others then
  -- puan yazılamasa da skor kaydı bozulmasın
  return;
end; $$;
revoke all on function public.live_fx_upsert(jsonb, jsonb) from public, anon, authenticated;

-- puan değişince satır "değişti" sayılsın (uygulama yalnızca değişen satırları ister)
create or replace function public.live_fx_changed() returns trigger
language plpgsql set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    new.changed_at := now();
  elsif (new.state, new.status, new.elapsed, new.extra, new.home_id, new.away_id, new.home_name, new.away_name,
         new.home_score, new.away_score, new.ht_home, new.ht_away, new.pen_home, new.pen_away, new.kickoff,
         new.events, new.home_stats, new.away_stats, new.lineups, new.ended_at, new.comp, new.day, new.ratings)
        is distinct from
        (old.state, old.status, old.elapsed, old.extra, old.home_id, old.away_id, old.home_name, old.away_name,
         old.home_score, old.away_score, old.ht_home, old.ht_away, old.pen_home, old.pen_away, old.kickoff,
         old.events, old.home_stats, old.away_stats, old.lineups, old.ended_at, old.comp, old.day, old.ratings) then
    new.changed_at := now();
  else
    new.changed_at := old.changed_at;
  end if;
  return new;
end; $$;

-- görünüm yeni sütunu da içersin (f.* görünüm kurulurken sabitlenir)
drop view if exists public.live_fx_v;
create view public.live_fx_v with (security_invoker = true) as
  select f.*, extract(epoch from (now() - f.updated_at))::int as age_s from public.live_fx f;
grant select on public.live_fx_v to anon, authenticated;
