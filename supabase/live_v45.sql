-- v45: milli takımlar. Canlı skor sunucusu Dünya Kupası (1), Avrupa Şampiyonası (4), UEFA Uluslar Ligi (5),
--  Dünya Kupası Avrupa Elemeleri (32), Avrupa Şampiyonası Elemeleri (960) ve hazırlık maçlarını (10) da izler.
--  Hazırlık maçlarından yalnızca en az bir tarafı resmi milli turnuvalarımızda oynamış takım olanlar alınır
--  (national_friendly_ok: veri hattının süzgeciyle aynı takımlar; dünyadaki bütün hazırlık maçları izlenmez, istek boşa gitmez).
--  Ek istek yok: günün listesi zaten bütün ligleri tek istekte getiriyor. live_tick_api() gövdesi v44 ile aynı, yalnızca
--  yarışma listesi ve hazırlık maçı süzgeci eklendi. Birden çok kez çalıştırılabilir.

create or replace function public.national_friendly_ok(f jsonb) returns boolean
language sql immutable set search_path = '' as $$
  -- 2026-12-07: Uluslar Ligi, Avrupa ve Dünya Kupası elemeleri, Avrupa Şampiyonası 2024 ve Dünya Kupası 2026 takımları
  select coalesce((f->'teams'->'home'->>'id')::int, 0) = any(ids) or coalesce((f->'teams'->'away'->>'id')::int, 0) = any(ids)
  from (select array[1,2,3,5,6,7,8,9,10,11,12,13,14,15,16,17,18,20,21,22,23,24,25,26,27,28,31,32,767,768,769,770,771,772,
                     773,774,775,776,777,778,1090,1091,1092,1093,1094,1095,1096,1097,1098,1099,1100,1101,1102,1103,1104,
                     1105,1106,1107,1108,1109,1110,1111,1112,1113,1114,1115,1116,1117,1118,1501,1504,1508,1531,1532,1533,
                     1548,1567,1568,1569,2380,2382,2384,2386,4673,5529,5530] as ids) x
$$;
revoke all on function public.national_friendly_ok(jsonb) from public, anon, authenticated;

create or replace function public.live_tick_api() returns void
language plpgsql security definer set search_path = '' as $$
declare
  -- API lig kimliği -> uygulama kodu (bütün ligler ve kupalar)
  comps jsonb := '{"39":"E0","40":"E1","140":"SP1","141":"SP2","78":"D1","79":"D2","135":"I1","136":"I2","61":"F1","62":"F2",
                   "203":"T1","204":"T2","2":"UCL","3":"UEL","848":"UECL","45":"FAC","48":"EFL","143":"CDR","81":"DFB",
                   "137":"CIT","66":"CDF","206":"TKF",
                   "1":"WC","4":"EC","5":"UNL","32":"WCQ","960":"ECQ","10":"FRI"}';
  api text := 'https://v3.football.api-sports.io/fixtures?';
  key text;
  p record; r record; body jsonb; f jsonb; errs text; rem int;
  utc date := (now() at time zone 'UTC')::date;
  today date := (now() at time zone 'Europe/Istanbul')::date;
  mode text; d date; every interval; ids bigint[]; chunk bigint[]; i int; n int; live_ids text;
begin
  key := (select v.decrypted_secret from vault.decrypted_secrets v where v.name = 'apisports_key' limit 1);
  if key is null then return; end if;
  insert into public.api_usage (day) values (utc) on conflict do nothing;

  -- gelen yanıtları işle
  for p in select * from public.live_fx_polls where request_id is not null loop
    if not exists (select 1 from net._http_response h where h.id = p.request_id) then
      if p.last_request < now() - interval '60 seconds' then
        update public.live_fx_polls set request_id = null where k = p.k;
      end if;
      continue;
    end if;
    -- yanıt satırı r değişkenine (döngüyle: SQL Editor tek satırlık atamayı tablo oluşturma sanıyordu)
    for r in select * from net._http_response h where h.id = p.request_id limit 1 loop end loop;
    update public.live_fx_polls set request_id = null where k = p.k;
    delete from net._http_response where id = p.request_id;
    -- kalan günlük hak (başlık adı büyük / küçük harf fark etmez)
    rem := null;
    begin
      rem := (select h.v::int from jsonb_each_text(coalesce(to_jsonb(r) -> 'headers', '{}'::jsonb)) as h(k, v)
              where lower(h.k) = 'x-ratelimit-requests-remaining' and h.v ~ '^-?[0-9]+$' limit 1);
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
      -- v43: hatanın metni saklanır (tanı için). Yalnızca günlük hak bittiyse ya da hesap / anahtar kapalıysa yeni güne
      -- kadar beklenir; oran isteğinin hatası canlı skoru hiç durdurmaz; geri kalan her hata (dakika sınırı, geçici API
      -- hatası, istek biçimi) yalnızca iki dakika bekletir. Önceden her hata canlı skoru UTC gece yarısına kadar durduruyordu.
      update public.api_usage set last_error = left(p.k || ': ' || errs, 500), last_error_at = now() where day = utc;
      if p.k = 'odds' then continue; end if;
      update public.api_usage set backoff_until = public.api_error_backoff(errs) where day = utc;
      continue;
    end if;
    -- canlı oranlar (v40): yanıt maç değil, oran listesi
    if p.k = 'odds' then
      begin perform public.live_fx_odds(body); exception when others then null; end;
      continue;
    end if;
    for f in select * from jsonb_array_elements(coalesce(body->'response', '[]'::jsonb)) loop
      -- v45: hazırlık maçlarından yalnızca bizim milli takımlarımızınkiler (dünyadaki bütün hazırlık maçları izlenmez)
      if (f->'league'->>'id') = '10' and not public.national_friendly_ok(f) then continue; end if;
      begin perform public.live_fx_upsert(f, comps); exception when others then null; end;
    end loop;
  end loop;

  mode := (select case when u.backoff_until > now() then 'wait'
                       when u.remaining is null or u.remaining > 1500 then 'normal'
                       when u.remaining > 300 then 'save' else 'stop' end
             from public.api_usage u where u.day = utc);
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
  ids := (select array_agg(x.id order by x.id) from public.live_fx x
  where x.state = 'in'
     or (x.state = 'pre' and x.kickoff < now() + interval '15 minutes' and x.kickoff > now() - interval '3 hours')
     or (x.state = 'post' and x.ended_at > now() - interval '10 minutes' and x.status in ('FT', 'AET', 'PEN')));
  n := coalesce(array_length(ids, 1), 0);

  if n > 0 and n <= 20 and mode = 'normal' then
    -- az maç: tek paket her şeyi getirir (skor, olaylar, istatistik, kadro)
    if public.api_due('ids:' || ids[1], interval '15 seconds') then
      perform public.api_get('ids:' || ids[1], api || 'ids=' || array_to_string(ids, '-') || '&timezone=Europe/Istanbul', key);
    end if;
  elsif n > 0 then
    -- çok maç ya da tasarruf: bütün canlı maçlar tek istekte (skor + olaylar; bildirimler buradan)
    if exists (select 1 from public.live_fx x where x.id = any(ids) and (x.state = 'in' or x.kickoff < now() + interval '1 minute')) then
      live_ids := (select string_agg(k, '-') from jsonb_object_keys(comps) k);
      if public.api_due('live', case mode when 'normal' then interval '15 seconds' when 'save' then interval '60 seconds'
                                          else interval '120 seconds' end) then
        perform public.api_get('live', api || 'live=' || live_ids || '&timezone=Europe/Istanbul', key);
      end if;
    end if;
    if mode <> 'stop' then
      -- başlayan / biten maçlar (canlı listeye girmeyen, listeden düşen, bitişten sonraki son istatistik): dakikada bir
      ids := (select array_agg(x.id order by x.id) from public.live_fx x
      where (x.state = 'pre' and x.kickoff < now() + interval '2 minutes' and x.kickoff > now() - interval '3 hours')
         or (x.state = 'in' and x.updated_at < now() - interval '50 seconds')
         or (x.state = 'post' and x.status in ('FT', 'AET', 'PEN') and x.ended_at > now() - interval '10 minutes'
             and x.ended_at < now() - interval '2 minutes' and x.updated_at < x.ended_at + interval '90 seconds'));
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
      ids := (select array_agg(x.id order by x.id) from public.live_fx x where x.state = 'in');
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
    ids := (select array_agg(x.id order by x.id) from public.live_fx x
    where x.state = 'pre' and x.kickoff >= now() + interval '15 minutes' and x.kickoff < now() + interval '75 minutes'
      and (x.lineups is null or jsonb_array_length(x.lineups) = 0));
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

select public.national_friendly_ok('{"league":{"id":10},"teams":{"home":{"id":777},"away":{"id":9999}}}'::jsonb) as turkiye_ok,
       not public.national_friendly_ok('{"league":{"id":10},"teams":{"home":{"id":9998},"away":{"id":9999}}}'::jsonb) as diger_yok;
