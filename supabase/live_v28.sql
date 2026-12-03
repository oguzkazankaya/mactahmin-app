-- v28: canlı skor bütünüyle API-Football'dan; ESPN yoklaması kaldırılır.
--  * Bütün ligler ve kupalar (22 yarışma) canlı izlenir.
--  * İstek bütçesi: canlı / başlamak üzere / yeni biten maçlar 20'li paketlerle 15 sn'de bir sorulur. Aynı anda
--    20'den çok maç varsa paket başına aralık uzar (dakikada en çok ~6 ayrıntı isteği). Maçtan 75-15 dakika önce
--    kadrolar 5 dakikada bir. Önümüzdeki 7 günün listesi 6 saatte bir. Geçen sezonun en yoğun günleriyle hesap:
--    günde ~2.500-4.000 istek (Pro: 7.500).
--  * Olaylar: gol, kart, VAR kararı, oyuncu değişikliği. Dakika "45'+2'" biçiminde.
--  * Favori bildirimleri yeni tablodan (live_fx_push). favorites.espn_id sütunu adını korur (eski sürümler
--    bozulmasın) ama artık API maç kimliğini 'a<kimlik>' biçiminde tutar.
--  * ESPN'e ait her şey silinir: live_tick, 'canli-skor' görevi, live_events tablosu, VAR anlatım okuyucusu.

-- 1) tek maç kaydı (liste ya da ayrıntı yanıtındaki bir öğe)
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
    -- k: gol | pen | kk (kendi kalesine) | kp (kaçan penaltı) | sari | kirmizi | var | deg (oyuncu değişikliği)
    -- h: olayın yazıldığı taraf (kendi kalesine golde golün lehine olduğu takım), p: oyuncu,
    -- a: asist (golde) ya da oyuna giren / çıkan öbür oyuncu (değişiklikte), d: VAR kararı
    case when detailed then coalesce((
      select jsonb_agg(jsonb_strip_nulls(jsonb_build_object(
        'k', case when e->>'type' = 'Goal' and e->>'detail' = 'Own Goal' then 'kk'
                  when e->>'type' = 'Goal' and e->>'detail' = 'Penalty' then 'pen'
                  when e->>'type' = 'Goal' and e->>'detail' = 'Missed Penalty' then 'kp'
                  when e->>'type' = 'Goal' then 'gol'
                  when e->>'type' = 'Card' and (e->>'detail' ilike '%red%' or e->>'detail' ilike '%second yellow%') then 'kirmizi'
                  when e->>'type' = 'Card' then 'sari'
                  when e->>'type' = 'subst' then 'deg'
                  else 'var' end,
        'm', (e->'time'->>'elapsed') || '''' || coalesce('+' || (e->'time'->>'extra') || '''', ''),
        'h', (e->'team'->>'id')::int = hid,
        'p', e->'player'->>'name',
        'pi', (e->'player'->>'id')::int,
        'a', case when e->>'type' in ('Goal', 'subst') then e->'assist'->>'name' end,
        'ai', case when e->>'type' in ('Goal', 'subst') then (e->'assist'->>'id')::int end,
        'd', case when e->>'type' = 'Var' then e->>'detail' end)) order by ord)
      from jsonb_array_elements(coalesce(f->'events', '[]'::jsonb)) with ordinality as t(e, ord)
      -- penaltı atışları skor olayı değil
      where e->>'type' in ('Goal', 'Card', 'subst', 'Var') and coalesce(e->>'comments', '') <> 'Penalty Shootout'), '[]'::jsonb) end,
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
    home_name = excluded.home_name, away_name = excluded.away_name,
    -- liste yanıtında ayrıntı yok: önceki ayrıntı korunur
    events = coalesce(excluded.events, x.events), home_stats = coalesce(excluded.home_stats, x.home_stats),
    away_stats = coalesce(excluded.away_stats, x.away_stats),
    lineups = case when excluded.lineups is not null and jsonb_array_length(excluded.lineups) > 0 then excluded.lineups else x.lineups end,
    updated_at = now(),
    ended_at = case when excluded.state = 'post' then coalesce(x.ended_at, now()) end;
end; $$;
revoke all on function public.live_fx_upsert(jsonb, jsonb) from public, anon, authenticated;

-- 2) yoklama
create or replace function public.live_tick_api() returns void
language plpgsql security definer set search_path = '' as $$
declare
  -- API lig kimliği -> uygulama kodu (bütün ligler ve kupalar)
  comps jsonb := '{"39":"E0","40":"E1","140":"SP1","141":"SP2","78":"D1","79":"D2","135":"I1","136":"I2","61":"F1","62":"F2",
                   "203":"T1","204":"T2","2":"UCL","3":"UEL","848":"UECL","45":"FAC","48":"EFL","143":"CDR","81":"DFB",
                   "137":"CIT","66":"CDF","206":"TKF"}';
  key text;
  p record; r record; body jsonb; f jsonb;
  today date := (now() at time zone 'Europe/Istanbul')::date;
  d date; every interval; ids bigint[]; chunk bigint[]; i int; n int;
begin
  select decrypted_secret into key from vault.decrypted_secrets where name = 'apisports_key' limit 1;
  if key is null then return; end if;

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
    if r.status_code <> 200 or r.content is null then continue; end if;
    begin body := r.content::jsonb; exception when others then continue; end;
    for f in select * from jsonb_array_elements(coalesce(body->'response', '[]'::jsonb)) loop
      begin perform public.live_fx_upsert(f, comps); exception when others then null; end;
    end loop;
  end loop;

  -- günün listesi (bütün ligler tek istek): bugün 10 dakikada bir, dün saatte bir, önümüzdeki 7 gün 6 saatte bir
  -- (ileri tarihli favori maçların kimliği önceden bilinsin: bildirimler maç günü uygulama açılmasa da çalışır)
  foreach d in array array[today, today - 1, today + 1, today + 2, today + 3, today + 4, today + 5, today + 6, today + 7] loop
    every := case when d = today then interval '10 minutes' when d = today - 1 then interval '60 minutes' else interval '6 hours' end;
    select * into p from public.live_fx_polls where k = 'day:' || d;
    if found and (p.request_id is not null or p.last_request > now() - every) then continue; end if;
    insert into public.live_fx_polls (k, last_request, request_id)
    values ('day:' || d, now(), net.http_get(
      url := 'https://v3.football.api-sports.io/fixtures?date=' || d || '&timezone=Europe/Istanbul',
      headers := jsonb_build_object('x-apisports-key', key),
      timeout_milliseconds := 20000))
    on conflict (k) do update set last_request = excluded.last_request, request_id = excluded.request_id;
  end loop;

  -- canlı, 15 dakika içinde başlayacak ve son 10 dakikada biten maçlar: 20'li paketler.
  -- Paket sayısı arttıkça her paketin aralığı uzar (1-2 paket 15 sn, 3 paket 30 sn ...).
  select array_agg(x.id order by x.id) into ids from public.live_fx x
  where x.state = 'in'
     or (x.state = 'pre' and x.kickoff < now() + interval '15 minutes' and x.kickoff > now() - interval '3 hours')
     or (x.state = 'post' and x.ended_at > now() - interval '10 minutes' and x.status in ('FT', 'AET', 'PEN'));
  if ids is not null then
    n := (array_length(ids, 1) + 19) / 20;
    every := greatest(interval '15 seconds', interval '10 seconds' * n);
    i := 1;
    while i <= array_length(ids, 1) loop
      chunk := ids[i:i + 19];
      select * into p from public.live_fx_polls where k = 'ids:' || chunk[1];
      if not (found and (p.request_id is not null or p.last_request > now() - every)) then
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

  -- kadrolar: maçtan 75-15 dakika önce, kadrosu henüz gelmemiş maçlar 5 dakikada bir
  select array_agg(x.id order by x.id) into ids from public.live_fx x
  where x.state = 'pre' and x.kickoff >= now() + interval '15 minutes' and x.kickoff < now() + interval '75 minutes'
    and (x.lineups is null or jsonb_array_length(x.lineups) = 0);
  if ids is not null then
    i := 1;
    while i <= array_length(ids, 1) loop
      chunk := ids[i:i + 19];
      select * into p from public.live_fx_polls where k = 'lu:' || chunk[1];
      if not (found and (p.request_id is not null or p.last_request > now() - interval '5 minutes')) then
        insert into public.live_fx_polls (k, last_request, request_id)
        values ('lu:' || chunk[1], now(), net.http_get(
          url := 'https://v3.football.api-sports.io/fixtures?ids=' || array_to_string(chunk, '-') || '&timezone=Europe/Istanbul',
          headers := jsonb_build_object('x-apisports-key', key),
          timeout_milliseconds := 20000))
        on conflict (k) do update set last_request = excluded.last_request, request_id = excluded.request_id;
      end if;
      i := i + 20;
    end loop;
  end if;

  -- temizlik
  -- biten maçların olayları / kadroları 14 gün tutulur (maç sayfası)
  delete from public.live_fx where day < today - 14;
  delete from public.live_fx_polls where last_request < now() - interval '1 day';
end; $$;
revoke all on function public.live_tick_api() from public, anon, authenticated;

-- 3) favori maç bildirimleri (live_events_push'un yeni tablodaki karşılığı)
create or replace function public.live_fx_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  mid text := 'a' || new.id;
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  valid boolean; side boolean; gn int; tm text; gev jsonb; gbody text; gtag text; gtitle text; nn int; oo int; pr record;
begin
  -- kuyrukta bekleyen (gönderimi başarısız olmuş) bildirim varsa yeniden dene (en fazla 20 sn'de bir)
  perform public.push_kick();
  -- bu maçı favorileyen yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = mid) then return new; end if;
  teams := coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?');
  score := coalesce(new.home_name, '?') || ' ' || coalesce(new.home_score, 0) || '-' || coalesce(new.away_score, 0) || ' ' || coalesce(new.away_name, '?');

  -- maç başladı
  if new.state = 'in' and coalesce(old.state, 'pre') = 'pre' then
    sent := public.push_enqueue(mid, 'ko', '▶️ Maç başladı', teams) or sent;
  end if;

  -- gol / iptal: her taraf ayrı izlenir. Gövde: dakika + golü atan (biliniyorsa) + takım. Oyuncu sonradan gelirse
  -- aynı bildirim sessizce güncellenir (etiket: gol:<maç>:<taraf>:<takımın kaçıncı golü>).
  nh := coalesce(new.home_score, 0); na := coalesce(new.away_score, 0);
  oh := coalesce(old.home_score, 0); oa := coalesce(old.away_score, 0);
  -- başlamamış maçın skoru boştur: ilk canlı yanıtta skor 0-1 gelirse (gol ilk yoklamadan önce atıldıysa) gol yine bildirilir
  valid := new.home_score is not null and new.away_score is not null
       and ((old.home_score is not null and old.away_score is not null) or coalesce(old.state, 'pre') = 'pre');
  if valid and new.state in ('in', 'post') then
    foreach side in array array[true, false] loop
      nn := case when side then nh else na end;
      oo := case when side then oh else oa end;
      tm := case when side then new.home_name else new.away_name end;
      if nn > oo then
        delete from public.push_sent s where s.espn_id = mid
           and (s.sig like 'iptalbekle:' || side || ':%' or s.sig like 'iptal:' || side || ':%');
        gn := nn;
        select x into gev from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset gn - 1 limit 1;
        gbody := public.goal_text(gev, coalesce(gev->>'m', new.elapsed || ''''), tm);
        gtag := 'gol:' || mid || ':' || side || ':' || gn;
        gtitle := '⚽ GOL! ' || score;
        if public.push_enqueue(mid, 'skor:' || side || ':' || gn, gtitle, gbody, gtag, false) then
          sent := true;
          insert into public.push_sent (espn_id, sig, info) values (mid, 'golbil:' || side || ':' || gn, gtitle)
            on conflict (espn_id, sig) do update set info = excluded.info, created_at = now();
          if coalesce(gev->>'p', '') <> '' then
            insert into public.push_sent (espn_id, sig) values (mid, 'golcu:' || side || ':' || gn) on conflict do nothing;
          else
            delete from public.push_sent s where s.espn_id = mid and s.sig = 'golcu:' || side || ':' || gn;
          end if;
        end if;
      elsif nn < oo and new.state = 'in' then
        -- skor düştü: bir sonraki turda da düşükse "gol iptal" bildirilir
        select x into gev from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset oo - 1 limit 1;
        insert into public.push_sent (espn_id, sig, info)
        values (mid, 'iptalbekle:' || side || ':' || oo, coalesce(public.goal_text(gev, gev->>'m', tm), ''))
        on conflict do nothing;
      end if;
    end loop;
  end if;

  -- bekleyen iptaller: skor geri geldiyse unutulur; en az 8 sn (bir sonraki tur) sonra hâlâ düşükse bildirilir
  if valid then
    for pr in select s.sig, s.info, s.created_at from public.push_sent s
               where s.espn_id = mid and s.sig like 'iptalbekle:%' loop
      side := split_part(pr.sig, ':', 2)::boolean;
      oo := split_part(pr.sig, ':', 3)::int;
      nn := case when side then nh else na end;
      if nn >= oo then
        delete from public.push_sent s where s.espn_id = mid and s.sig = pr.sig;
      elsif pr.created_at <= now() - interval '8 seconds' then
        delete from public.push_sent s where s.espn_id = mid and s.sig = pr.sig;
        gbody := concat_ws(' · ', nullif(pr.info, ''), score);
        gtag := 'iptal:' || mid || ':' || side || ':' || oo;
        if public.push_enqueue(mid, 'iptal:' || side || ':' || oo,
             case when exists (select 1 from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
                               where y->>'k' = 'var' and y->>'d' ilike 'goal%cancel%' and (y->>'h')::boolean = side)
                  then '❌ Gol iptal edildi (VAR)' else '❌ Gol iptal edildi' end,
             gbody, gtag, false) then
          sent := true;
        end if;
        -- iptal edilen golün kayıtları silinir: aynı sıradaki gol gerçekten atılırsa yeniden bildirilsin
        delete from public.push_sent s
         where s.espn_id = mid
           and (s.sig like 'skor:' || side || ':%' or s.sig like 'golbil:' || side || ':%' or s.sig like 'golcu:' || side || ':%')
           and split_part(s.sig, ':', 3) ~ '^[0-9]+$' and split_part(s.sig, ':', 3)::int > nn;
      end if;
    end loop;
  end if;

  -- golü atan oyuncu sonradan geldiyse: gönderilmiş gol bildirimi oyuncu adıyla sessizce güncellenir
  if valid then
    foreach side in array array[true, false] loop
      tm := case when side then new.home_name else new.away_name end;
      for gev, gn in
        select x, row_number() over (order by n)::int from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side
      loop
        continue when coalesce(gev->>'p', '') = '' or gn > case when side then nh else na end;
        select s.info into gtitle from public.push_sent s where s.espn_id = mid and s.sig = 'golbil:' || side || ':' || gn;
        continue when gtitle is null;
        -- bildirim oyuncusuz gittiyse bir kez güncellenir (oyuncuyla gittiyse golcu kaydı zaten vardır)
        if public.push_enqueue(mid, 'golcu:' || side || ':' || gn, gtitle,
             public.goal_text(gev, gev->>'m', tm), 'gol:' || mid || ':' || side || ':' || gn, true) then
          sent := true;
        end if;
      end loop;
    end loop;
  end if;

  -- kartlar: takım ve kart türüne göre sayı arttıysa
  for ev in
    select k.k, h.h,
           (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_new,
           (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_old,
           (select y from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(y, n)
             where y->>'k' = k.k and (y->>'h')::boolean = h.h order by n desc limit 1) as last
      from (values ('sari'), ('kirmizi')) as k(k), (values (true), (false)) as h(h)
  loop
    -- VAR ile geri alınan kart: sayaç düştüyse üstündeki kayıtlar silinir (takımın sonraki kartı da bildirilsin)
    if ev.cnt_new < ev.cnt_old and new.events is not null then
      delete from public.push_sent s
       where s.espn_id = mid and s.sig like ev.k || ':' || ev.h || ':%'
         and split_part(s.sig, ':', 3) ~ '^[0-9]+$' and split_part(s.sig, ':', 3)::int > ev.cnt_new;
    end if;
    if ev.cnt_new > ev.cnt_old then
      who := case when coalesce(ev.last->>'p', '') <> '' then (ev.last->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(mid, ev.k || ':' || ev.h || ':' || ev.cnt_new,
        case ev.k when 'kirmizi' then '🟥 Kırmızı kart: ' else '🟨 Sarı kart: ' end || who,
        coalesce((ev.last->>'m') || ' • ', '') || score) or sent;
    end if;
  end loop;

  -- ilk yarı sonucu
  if new.status = 'HT' and coalesce(old.status, '') <> 'HT' then
    sent := public.push_enqueue(mid, 'iy', '⏸ İlk yarı sonucu', score) or sent;
  end if;
  -- maç sonucu
  if new.state = 'post' and coalesce(old.state, '') = 'in' and new.status in ('FT', 'AET', 'PEN') then
    sent := public.push_enqueue(mid, 'ms', '🏁 Maç sonucu',
      score || case when new.pen_home is not null and new.pen_away is not null
                    then ' (penaltılar ' || new.pen_home || '-' || new.pen_away || ')' else '' end) or sent;
  end if;

  if sent then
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
revoke all on function public.live_fx_push() from public, anon, authenticated;
drop trigger if exists live_fx_push on public.live_fx;
create trigger live_fx_push after update on public.live_fx for each row execute function public.live_fx_push();

-- 4) ESPN'e ait her şey kaldırılır
select cron.unschedule('canli-skor') where exists (select 1 from cron.job where jobname = 'canli-skor');
drop trigger if exists live_events_push on public.live_events;
drop view if exists public.live_events_v;
drop table if exists public.live_events;
drop table if exists public.live_polls;
drop table if exists public.push_var;
drop function if exists public.live_tick();
drop function if exists public.live_events_push();
drop function if exists public.push_var_step(text);
drop function if exists public.var_reason(jsonb, text, timestamptz, text);
-- eski (ESPN kimlikli) favoriler artık bildirim almaz; bildirim kayıtları da temizlenir
delete from public.push_sent where espn_id !~ '^a[0-9]+$';
delete from public.push_outbox where espn_id !~ '^a[0-9]+$';
