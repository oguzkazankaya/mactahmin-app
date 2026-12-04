-- v34 (v33'ü de içerir; v33 ayrıca çalıştırılmaz): Canlı oyuncu puanları ve oyuncuların maç istatistikleri.
-- Canlı skor sunucusu ayrıntıyı zaten "fixtures?ids=" ile alıyor; o yanıtta her oyuncunun maç puanı ve istatistikleri var.
--  * live_fx.ratings: {"<oyuncu>": 7.3, ...} (kadro ekranındaki puan rozetleri)
--  * live_fx.pstats:  {"<oyuncu>": [dakika, mevki, yedek, gol, asist, şut, isabetli şut, kurtarış, yenilen gol, sarı, kırmızı,
--                      puan, pas, kilit pas, isabetli pas, top kapma, şut engelleme, pas arası, ikili mücadele, kazanılan
--                      ikili, çalım denemesi, başarılı çalım, geçilme, maruz kalınan faul, yapılan faul, ofsayt,
--                      kazandırdığı penaltı, yaptırdığı penaltı, penaltı golü, kaçan penaltı, kurtarılan penaltı, kaptan], ...}
--    (kadroda oyuncuya dokununca o maçtaki istatistikleri)
-- EK İSTEK YOK: aynı yanıttan okunur, API kullanımı değişmez.
--
-- live_fx_upsert'e dokunmadan: eski işlev live_fx_upsert_base adını alır, yeni live_fx_upsert önce onu çağırır,
-- sonra puanları yazar. Dosya birden çok kez çalıştırılabilir.

alter table public.live_fx add column if not exists ratings jsonb;
alter table public.live_fx add column if not exists pstats jsonb;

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

-- jsonb değeri -> sayı ("85%", "7.3", 12, null); sayı değilse null
create or replace function public.jnum(v jsonb) returns numeric
language sql immutable set search_path = '' as $$
  select case when v is null or jsonb_typeof(v) = 'null' then null
              when replace(trim(both '"' from v::text), '%', '') ~ '^-?[0-9]+(\.[0-9]+)?$'
                then trim_scale(round(replace(trim(both '"' from v::text), '%', '')::numeric, 2))
              end
$$;

create or replace function public.live_fx_upsert(f jsonb, comps jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
  r jsonb;
  ps jsonb;
begin
  perform public.live_fx_upsert_base(f, comps);
  if not (f ? 'players') then return; end if;
  select jsonb_object_agg(pl->'player'->>'id', round((pl->'statistics'->0->'games'->>'rating')::numeric, 1))
    into r
    from jsonb_array_elements(coalesce(f->'players', '[]'::jsonb)) t,
         jsonb_array_elements(coalesce(t->'players', '[]'::jsonb)) pl
   where coalesce(pl->'player'->>'id', '') ~ '^[0-9]+$'
     and coalesce(pl->'statistics'->0->'games'->>'rating', '') ~ '^[0-9]+(\.[0-9]+)?$'
     and public.jnum(pl->'statistics'->0->'games'->'rating') > 0;
  select jsonb_object_agg(pl->'player'->>'id', jsonb_build_array(
           public.jnum(st->'games'->'minutes'), st->'games'->>'position',
           case when (st->'games'->>'substitute')::boolean then 1 else 0 end,
           public.jnum(st->'goals'->'total'), public.jnum(st->'goals'->'assists'),
           public.jnum(st->'shots'->'total'), public.jnum(st->'shots'->'on'),
           public.jnum(st->'goals'->'saves'), public.jnum(st->'goals'->'conceded'),
           public.jnum(st->'cards'->'yellow'), public.jnum(st->'cards'->'red'),
           public.jnum(st->'games'->'rating'),
           public.jnum(st->'passes'->'total'), public.jnum(st->'passes'->'key'), public.jnum(st->'passes'->'accuracy'),
           public.jnum(st->'tackles'->'total'), public.jnum(st->'tackles'->'blocks'), public.jnum(st->'tackles'->'interceptions'),
           public.jnum(st->'duels'->'total'), public.jnum(st->'duels'->'won'),
           public.jnum(st->'dribbles'->'attempts'), public.jnum(st->'dribbles'->'success'), public.jnum(st->'dribbles'->'past'),
           public.jnum(st->'fouls'->'drawn'), public.jnum(st->'fouls'->'committed'), public.jnum(st->'offsides'),
           public.jnum(st->'penalty'->'won'), public.jnum(coalesce(st->'penalty'->'commited', st->'penalty'->'committed')),
           public.jnum(st->'penalty'->'scored'), public.jnum(st->'penalty'->'missed'), public.jnum(st->'penalty'->'saved'),
           case when (st->'games'->>'captain')::boolean then 1 else 0 end))
    into ps
    from jsonb_array_elements(coalesce(f->'players', '[]'::jsonb)) t,
         jsonb_array_elements(coalesce(t->'players', '[]'::jsonb)) pl,
         lateral (select pl->'statistics'->0 as st) s
   where coalesce(pl->'player'->>'id', '') ~ '^[0-9]+$'
     and coalesce((pl->'statistics'->0->'games'->>'minutes')::int, 0) > 0;
  if r is null and ps is null then return; end if;
  update public.live_fx x set ratings = coalesce(r, x.ratings), pstats = coalesce(ps, x.pstats)
   where x.id = (f->'fixture'->>'id')::bigint
     and (x.ratings is distinct from coalesce(r, x.ratings) or x.pstats is distinct from coalesce(ps, x.pstats));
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
         new.events, new.home_stats, new.away_stats, new.lineups, new.ended_at, new.comp, new.day, new.ratings, new.pstats)
        is distinct from
        (old.state, old.status, old.elapsed, old.extra, old.home_id, old.away_id, old.home_name, old.away_name,
         old.home_score, old.away_score, old.ht_home, old.ht_away, old.pen_home, old.pen_away, old.kickoff,
         old.events, old.home_stats, old.away_stats, old.lineups, old.ended_at, old.comp, old.day, old.ratings, old.pstats) then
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
