-- v40: Canlı bahis oranları (API-Football odds/live). Canlı tahmin önerileri de maç öncesindeki gibi yalnızca piyasa
-- oranı en az 1,45 olan seçeneklerden yapılır (uygulama: LiveSim, MarketBook.MIN_ODDS).
--  * Tek istek bütün canlı maçların oranlarını getirir: oynanan maç varken olağan kipte dakikada bir, tasarruf kipinde
--    3 dakikada bir, kalan hak 300'ün altındayken hiç. Hafta sonu günde en çok ~700 istek.
--  * live_fx.odds: maç öncesi oran defteriyle aynı biçim ("1=1.85 X=3.4 2=4.5 O2.5=1.9 ..."; MarketBook kodları):
--    maç sonucu, toplam gol / takım golleri alt-üst (,5 çizgileri), KG, MS & KG, korner alt-üst ve korner 1X2, kart alt-üst.
--    Askıya alınmış seçenek (gol, penaltı anı) yazılmaz; 5 dakikadır yenilenmeyen ya da biten maçın oranı silinir.
-- live_tick_api() v35'teki gövdenin aynısı (oran isteği ve yanıtı eklendi). Birden çok kez çalıştırılabilir.

alter table public.live_fx add column if not exists odds text;
alter table public.live_fx add column if not exists odds_at timestamptz;

-- oran listesindeki bir maçın pazarları -> motor kodları (aynı seçenek iki pazarda varsa ortalaması)
create or replace function public.live_odds_text(o jsonb) returns text
language sql immutable set search_path = '' as $$
  select string_agg(k || '=' || trim_scale(round(x, 3))::text, ' ' order by k)
  from (
    select k, avg(x) as x from (
      select case m->>'id'
               when '59' then case v->>'value' when 'Home' then '1' when 'Draw' then 'X' when 'Away' then '2' end
               when '69' then case v->>'value' when 'Yes' then 'BY' when 'No' then 'BN' end
               when '29' then case v->>'value' when 'Home/Yes' then '1Y' when 'Home/No' then '1N' when 'Draw/Yes' then 'XY'
                                               when 'Draw/No' then 'XN' when 'Away/Yes' then '2Y' when 'Away/No' then '2N' end
               when '78' then case v->>'value' when 'Home' then 'C1' when 'Away' then 'C2' end
               else case when v->>'value' in ('Over', 'Under') and coalesce(v->>'handicap', '') ~ '^[0-9]{1,2}\.5$' then
                      case m->>'id' when '25' then '' when '36' then '' when '58' then 'H' when '39' then 'A'
                                    when '37' then 'C' when '20' then 'C' when '119' then 'K' end
                      || left(v->>'value', 1) || (v->>'handicap') end
             end as k,
             case when coalesce(v->>'odd', '') ~ '^[0-9]{1,4}(\.[0-9]+)?$' then (v->>'odd')::numeric end as x
      from jsonb_array_elements(case when jsonb_typeof(o) = 'array' then o else '[]'::jsonb end) m,
           jsonb_array_elements(case when jsonb_typeof(m->'values') = 'array' then m->'values' else '[]'::jsonb end) v
      where coalesce(v->>'suspended', 'false') <> 'true'
    ) a
    where k is not null and x > 1.0 and x < 1000
    group by k
  ) b
$$;
revoke all on function public.live_odds_text(jsonb) from public, anon, authenticated;

-- odds/live yanıtı -> live_fx.odds (yalnızca bizim tablodaki oynanan maçlar; durdurulmuş maçta oran yok)
create or replace function public.live_fx_odds(body jsonb) returns void
language plpgsql security definer set search_path = '' as $$
begin
  update public.live_fx x set odds = s.t, odds_at = now()
  from (
    select distinct on (id) id, t from (
      select (it->'fixture'->>'id')::bigint as id,
             case when coalesce(it->'status'->>'blocked', 'false') = 'true' then null
                  else nullif(public.live_odds_text(it->'odds'), '') end as t
      from jsonb_array_elements(case when jsonb_typeof(body->'response') = 'array' then body->'response' else '[]'::jsonb end) it
      where coalesce(it->'fixture'->>'id', '') ~ '^[0-9]{1,15}$'
    ) q order by id
  ) s
  where x.id = s.id and x.state = 'in';
end; $$;
revoke all on function public.live_fx_odds(jsonb) from public, anon, authenticated;

create or replace function public.live_tick_api() returns void
language plpgsql security definer set search_path = '' as $$
declare
  -- API lig kimliği -> uygulama kodu (bütün ligler ve kupalar)
  comps jsonb := '{"39":"E0","40":"E1","140":"SP1","141":"SP2","78":"D1","79":"D2","135":"I1","136":"I2","61":"F1","62":"F2",
                   "203":"T1","204":"T2","2":"UCL","3":"UEL","848":"UECL","45":"FAC","48":"EFL","143":"CDR","81":"DFB",
                   "137":"CIT","66":"CDF","206":"TKF"}';
  api text := 'https://v3.football.api-sports.io/fixtures?';
  key text;
  p record; r record; body jsonb; f jsonb; errs text; rem int;
  utc date := (now() at time zone 'UTC')::date;
  today date := (now() at time zone 'Europe/Istanbul')::date;
  mode text; d date; every interval; ids bigint[]; chunk bigint[]; i int; n int; live_ids text;
begin
  select decrypted_secret into key from vault.decrypted_secrets where name = 'apisports_key' limit 1;
  if key is null then return; end if;
  insert into public.api_usage (day) values (utc) on conflict do nothing;

  -- gelen yanıtları işle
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
    -- kalan günlük hak (başlık adı büyük / küçük harf fark etmez)
    rem := null;
    begin
      select h.v::int into rem from jsonb_each_text(coalesce(to_jsonb(r) -> 'headers', '{}'::jsonb)) as h(k, v)
      where lower(h.k) = 'x-ratelimit-requests-remaining' and h.v ~ '^-?[0-9]+$' limit 1;
    exception when others then rem := null; end;
    if rem is not null then
      update public.api_usage set remaining = least(coalesce(remaining, rem), rem), updated_at = now() where day = utc;
    end if;
    if r.status_code = 429 then
      update public.api_usage set backoff_until = now() + interval '2 minutes' where day = utc;
      continue;
    end if;
    if r.status_code <> 200 or r.content is null then continue; end if;
    begin body := r.content::jsonb; exception when others then continue; end;
    errs := case when jsonb_typeof(body->'errors') = 'object' and body->'errors' <> '{}'::jsonb then (body->'errors')::text
                 when jsonb_typeof(body->'errors') = 'array' and jsonb_array_length(body->'errors') > 0 then (body->'errors')::text end;
    if errs is not null then
      -- günlük hak bitti / hesap kapalı: yeni güne kadar; dakika sınırı: iki dakika
      update public.api_usage
      set backoff_until = case when errs ilike '%ratelimit%' or errs ilike '%per minute%' then now() + interval '2 minutes'
                               else ((utc + 1)::timestamp at time zone 'UTC') end
      where day = utc;
      continue;
    end if;
    -- canlı oranlar (v40): yanıt maç değil, oran listesi
    if p.k = 'odds' then
      begin perform public.live_fx_odds(body); exception when others then null; end;
      continue;
    end if;
    for f in select * from jsonb_array_elements(coalesce(body->'response', '[]'::jsonb)) loop
      begin perform public.live_fx_upsert(f, comps); exception when others then null; end;
    end loop;
  end loop;

  select case when u.backoff_until > now() then 'wait'
              when u.remaining is null or u.remaining > 1500 then 'normal'
              when u.remaining > 300 then 'save' else 'stop' end
  into mode from public.api_usage u where u.day = utc;
  if mode = 'wait' then return; end if;

  -- günün listesi (bütün ligler tek istek): bugün 15 dk, dün 3 saat, önümüzdeki 7 gün 12 saatte bir
  -- (ileri tarihli favori maçların kimliği önceden bilinsin). Tasarruf kipinde yalnız bugün, yarım saatte bir.
  foreach d in array array[today, today - 1, today + 1, today + 2, today + 3, today + 4, today + 5, today + 6, today + 7] loop
    every := case when d = today then case mode when 'normal' then interval '15 minutes' when 'save' then interval '30 minutes'
                                                else interval '60 minutes' end
                  when mode <> 'normal' then null
                  when d = today - 1 then interval '3 hours' else interval '12 hours' end;
    if every is null or not public.api_due('day:' || d, every) then continue; end if;
    perform public.api_get('day:' || d, api || 'date=' || d || '&timezone=Europe/Istanbul', key);
  end loop;

  -- canlı, 15 dakika içinde başlayacak ve son 10 dakikada biten maçlar
  select array_agg(x.id order by x.id) into ids from public.live_fx x
  where x.state = 'in'
     or (x.state = 'pre' and x.kickoff < now() + interval '15 minutes' and x.kickoff > now() - interval '3 hours')
     or (x.state = 'post' and x.ended_at > now() - interval '10 minutes' and x.status in ('FT', 'AET', 'PEN'));
  n := coalesce(array_length(ids, 1), 0);

  if n > 0 and n <= 20 and mode = 'normal' then
    -- az maç: tek paket her şeyi getirir (skor, olaylar, istatistik, kadro)
    if public.api_due('ids:' || ids[1], interval '15 seconds') then
      perform public.api_get('ids:' || ids[1], api || 'ids=' || array_to_string(ids, '-') || '&timezone=Europe/Istanbul', key);
    end if;
  elsif n > 0 then
    -- çok maç ya da tasarruf: bütün canlı maçlar tek istekte (skor + olaylar; bildirimler buradan)
    if exists (select 1 from public.live_fx x where x.id = any(ids) and (x.state = 'in' or x.kickoff < now() + interval '1 minute')) then
      select string_agg(k, '-') into live_ids from jsonb_object_keys(comps) k;
      if public.api_due('live', case mode when 'normal' then interval '15 seconds' when 'save' then interval '60 seconds'
                                          else interval '120 seconds' end) then
        perform public.api_get('live', api || 'live=' || live_ids || '&timezone=Europe/Istanbul', key);
      end if;
    end if;
    if mode <> 'stop' then
      -- başlayan / biten maçlar (canlı listeye girmeyen, listeden düşen, bitişten sonraki son istatistik): dakikada bir
      select array_agg(x.id order by x.id) into ids from public.live_fx x
      where (x.state = 'pre' and x.kickoff < now() + interval '2 minutes' and x.kickoff > now() - interval '3 hours')
         or (x.state = 'in' and x.updated_at < now() - interval '50 seconds')
         or (x.state = 'post' and x.status in ('FT', 'AET', 'PEN') and x.ended_at > now() - interval '10 minutes'
             and x.ended_at < now() - interval '2 minutes' and x.updated_at < x.ended_at + interval '90 seconds');
      i := 1;
      while i <= coalesce(array_length(ids, 1), 0) loop
        chunk := ids[i:i + 19];
        if public.api_due('tr:' || chunk[1], case mode when 'normal' then interval '60 seconds' else interval '120 seconds' end) then
          perform public.api_get('tr:' || chunk[1], api || 'ids=' || array_to_string(chunk, '-') || '&timezone=Europe/Istanbul', key);
        end if;
        i := i + 20;
      end loop;
    end if;
    if mode = 'normal' then
      -- oynanan maçların istatistikleri: 3 dakikada bir
      select array_agg(x.id order by x.id) into ids from public.live_fx x where x.state = 'in';
      i := 1;
      while i <= coalesce(array_length(ids, 1), 0) loop
        chunk := ids[i:i + 19];
        if public.api_due('st:' || chunk[1], interval '3 minutes') then
          perform public.api_get('st:' || chunk[1], api || 'ids=' || array_to_string(chunk, '-') || '&timezone=Europe/Istanbul', key);
        end if;
        i := i + 20;
      end loop;
    end if;
  end if;

  -- kadrolar: maçtan 75-15 dakika önce, kadrosu henüz gelmemiş maçlar 4 dakikada bir (yalnız olağan kipte)
  if mode = 'normal' then
    select array_agg(x.id order by x.id) into ids from public.live_fx x
    where x.state = 'pre' and x.kickoff >= now() + interval '15 minutes' and x.kickoff < now() + interval '75 minutes'
      and (x.lineups is null or jsonb_array_length(x.lineups) = 0);
    i := 1;
    while i <= coalesce(array_length(ids, 1), 0) loop
      chunk := ids[i:i + 19];
      if public.api_due('lu:' || chunk[1], interval '4 minutes') then
        perform public.api_get('lu:' || chunk[1], api || 'ids=' || array_to_string(chunk, '-') || '&timezone=Europe/Istanbul', key);
      end if;
      i := i + 20;
    end loop;
  end if;

  -- canlı oranlar (v40): bütün canlı maçların oranları tek istekte (odds/live); oynanan maç varken olağan kipte
  -- dakikada bir, tasarruf kipinde 3 dakikada bir, hak azalınca (stop) hiç. Günde en çok ~700 istek (hafta sonu).
  if mode in ('normal', 'save') and exists (select 1 from public.live_fx x where x.state = 'in' and x.status not in ('HT', 'BT', 'P')) then
    if public.api_due('odds', case mode when 'normal' then interval '60 seconds' else interval '3 minutes' end) then
      perform public.api_get('odds', 'https://v3.football.api-sports.io/odds/live', key);
    end if;
  end if;
  -- eskiyen oran (5 dakikadır gelmeyen) ya da biten maçın oranı silinir: uygulama eski oranla öneri yapmasın
  update public.live_fx set odds = null, odds_at = null
  where odds is not null and (state <> 'in' or odds_at is null or odds_at < now() - interval '5 minutes');

  -- temizlik: biten maçların olayları / kadroları 14 gün tutulur (maç sayfası); kullanım kaydı 90 gün
  delete from public.live_fx where day < today - 14;
  delete from public.live_fx_polls where last_request < now() - interval '1 day';
  delete from public.api_usage where day < utc - 90;
end; $$;
revoke all on function public.live_tick_api() from public, anon, authenticated;

-- oran değişince de satır "değişti" sayılsın (uygulama yalnızca değişen satırları ister)
create or replace function public.live_fx_changed() returns trigger
language plpgsql set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    new.changed_at := now();
  elsif (new.state, new.status, new.elapsed, new.extra, new.home_id, new.away_id, new.home_name, new.away_name,
         new.home_score, new.away_score, new.ht_home, new.ht_away, new.pen_home, new.pen_away, new.kickoff,
         new.events, new.home_stats, new.away_stats, new.lineups, new.ended_at, new.comp, new.day, new.ratings, new.pstats, new.odds)
        is distinct from
        (old.state, old.status, old.elapsed, old.extra, old.home_id, old.away_id, old.home_name, old.away_name,
         old.home_score, old.away_score, old.ht_home, old.ht_away, old.pen_home, old.pen_away, old.kickoff,
         old.events, old.home_stats, old.away_stats, old.lineups, old.ended_at, old.comp, old.day, old.ratings, old.pstats, old.odds) then
    new.changed_at := now();
  else
    new.changed_at := old.changed_at;
  end if;
  return new;
end; $$;

-- görünüm yeni sütunları da içersin (f.* görünüm kurulurken sabitlenir)
drop view if exists public.live_fx_v;
create view public.live_fx_v with (security_invoker = true) as
  select f.*, extract(epoch from (now() - f.updated_at))::int as age_s from public.live_fx f;
grant select on public.live_fx_v to anon, authenticated;
