-- v35: ilk 11'ler daha çabuk gelsin. Kadrosu henüz gelmemiş maçlar (başlamaya 75-15 dakika kala) 10 yerine 4 dakikada bir
-- sorulur; kadro gelince o maç için istek kesilir. 20 maç tek istekte sorulduğundan ek yük günde birkaç düzine istek.
-- Yalnızca live_tick_api() yeniden tanımlanır (v29'daki gövdenin aynısı, tek fark aralık). Birden çok kez çalıştırılabilir.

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

  -- temizlik: biten maçların olayları / kadroları 14 gün tutulur (maç sayfası); kullanım kaydı 90 gün
  delete from public.live_fx where day < today - 14;
  delete from public.live_fx_polls where last_request < now() - interval '1 day';
  delete from public.api_usage where day < utc - 90;
end; $$;
revoke all on function public.live_tick_api() from public, anon, authenticated;
