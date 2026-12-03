-- v21: performans ve güvenlik düzeltmeleri
--  * live_tick okuduğu ESPN yanıtını hemen siler; 10 dakikadan eski yanıtlar da silinir
--    (pg_net yanıtları varsayılan 6 saat tutar: hafta sonu onlarca canlı yarışmada 1-2 GB birikirdi)
--  * eksik indeksler (yorum hız sınırı, Yorumlarım, hata bildirimi sınırı, bildirim jetonları)
--  * favoriler: alan uzunluğu sınırları ve kullanıcı başına en fazla 500 kayıt
--  * canlı skor görünümünde gereksiz yetkiler kaldırıldı
--  * pg_cron çalışma kayıtları günde bir temizlenir (10 sn'lik görev günde ~8.600 satır yazıyor)
create or replace function public.live_tick() returns void
language plpgsql security definer set search_path = '' as $$
declare
  p record; r record; ev jsonb; c jsonb; st jsonb; h jsonb; a jsonb; body jsonb;
  d date; s text; need boolean; ended timestamptz; every interval;
  slugs text[] := array['tur.1','eng.1','esp.1','ger.1','ita.1','fra.1','eng.2','esp.2','ger.2','ita.2','fra.2',
                         'uefa.champions','uefa.europa','uefa.europa.conf','eng.fa','eng.league_cup','esp.copa_del_rey'];
  today date := (now() at time zone 'Europe/Istanbul')::date;
begin
  -- 1) yanıtları işle
  for p in select * from public.live_polls where request_id is not null loop
    select * into r from net._http_response where id = p.request_id;
    if not found then
      if p.last_request < now() - interval '60 seconds' then
        update public.live_polls set request_id = null where slug = p.slug and day = p.day;
      end if;
      continue;
    end if;
    update public.live_polls set request_id = null where slug = p.slug and day = p.day;
    -- okunan yanıt hemen silinir (pg_net yanıtları 6 saat tutar: yoğun günde veritabanı gigabaytlarca şişerdi)
    delete from net._http_response where id = p.request_id;
    if r.status_code <> 200 or r.content is null then continue; end if;
    begin body := r.content::jsonb; exception when others then continue; end;
    for ev in select * from jsonb_array_elements(coalesce(body->'events', '[]'::jsonb)) loop
      c := ev->'competitions'->0;
      st := coalesce(ev->'status', c->'status');
      select x into h from jsonb_array_elements(c->'competitors') x where x->>'homeAway' = 'home' limit 1;
      select x into a from jsonb_array_elements(c->'competitors') x where x->>'homeAway' = 'away' limit 1;
      if h is null or a is null then continue; end if;
      -- tek bir bozuk kayıt bütün turu durdurmasın
      begin
      insert into public.live_events as le (espn_id, slug, day, state, status_name, completed, clock, short_detail,
        home_name, away_name, home_score, away_score, home_logo, away_logo, kickoff, home_stats, away_stats, events, updated_at, ended_at)
      values (ev->>'id', p.slug, p.day, st->'type'->>'state', st->'type'->>'name', case lower(st->'type'->>'completed') when 'true' then true when 'false' then false end,
        st->>'displayClock', st->'type'->>'shortDetail',
        h->'team'->>'displayName', a->'team'->>'displayName', h->>'score', a->>'score', h->'team'->>'logo', a->'team'->>'logo',
        (ev->>'date')::timestamptz,
        -- maç istatistikleri: ad -> değer
        (select jsonb_object_agg(x->>'name', x->>'displayValue') from jsonb_array_elements(coalesce(h->'statistics', '[]'::jsonb)) x where x->>'name' is not null),
        (select jsonb_object_agg(x->>'name', x->>'displayValue') from jsonb_array_elements(coalesce(a->'statistics', '[]'::jsonb)) x where x->>'name' is not null),
        -- goller ve kartlar: k (gol / kk / pen / sari / kirmizi), dakika, ev mi, oyuncu
        (select jsonb_agg(jsonb_build_object(
            'k', case when x->>'ownGoal' = 'true' then 'kk' when x->>'penaltyKick' = 'true' and x->>'scoringPlay' = 'true' then 'pen'
                      when x->>'scoringPlay' = 'true' then 'gol' when x->>'redCard' = 'true' then 'kirmizi' else 'sari' end,
            'm', x->'clock'->>'displayValue',
            'h', (x->'team'->>'id') = (h->'team'->>'id'),
            'p', x->'athletesInvolved'->0->>'displayName'))
         from jsonb_array_elements(coalesce(c->'details', '[]'::jsonb)) x
         where (x->>'scoringPlay' = 'true' or x->>'yellowCard' = 'true' or x->>'redCard' = 'true') and coalesce(x->>'shootout', 'false') <> 'true'),
        now(),
        -- bitiş anı: ilk kez bitmiş görüldüğünde (ilk görülüşte zaten bitmişse yaklaşık bitiş saati)
        case when st->'type'->>'state' = 'post' then least(now(), (ev->>'date')::timestamptz + interval '115 minutes') end)
      on conflict (espn_id) do update set state = excluded.state, status_name = excluded.status_name, completed = excluded.completed,
        clock = excluded.clock, short_detail = excluded.short_detail, home_score = excluded.home_score, away_score = excluded.away_score,
        home_logo = excluded.home_logo, away_logo = excluded.away_logo, kickoff = excluded.kickoff,
        home_stats = excluded.home_stats, away_stats = excluded.away_stats, events = excluded.events, updated_at = now(),
        ended_at = case when excluded.state = 'post' then coalesce(le.ended_at, now()) end;
      exception when others then null;
      end;
    end loop;
  end loop;

  -- 2) yeni istekler: canlı ya da 15 dakika içinde başlayacak maçı olan ligler her turda (10 sn).
  --    Bütün maçları bitmiş lig-günler: bitişten sonraki 10 dk her turda, 2 saate kadar 30 dk'da bir, sonra 4 saatte bir.
  --    Başlamamış maçı olan ya da maçı olmayan lig-günler 10 dakikada bir.
  foreach s in array slugs loop
    foreach d in array array[today, today - 1] loop
      select * into p from public.live_polls where slug = s and day = d;
      if found and p.request_id is not null then continue; end if;
      every := interval '10 minutes';
      if exists (select 1 from public.live_events e where e.slug = s and e.day = d)
         and not exists (select 1 from public.live_events e where e.slug = s and e.day = d and coalesce(e.state, '') <> 'post') then
        select max(coalesce(e.ended_at, e.kickoff + interval '115 minutes')) into ended from public.live_events e where e.slug = s and e.day = d;
        every := case when ended > now() - interval '10 minutes' then interval '0 seconds'
                      when ended > now() - interval '2 hours' then interval '30 minutes'
                      else interval '4 hours' end;
      end if;
      need := not found or p.last_request is null or p.last_request < now() - every
        or exists (select 1 from public.live_events e where e.slug = s and e.day = d and
                   (e.state = 'in' or (e.state = 'pre' and e.kickoff < now() + interval '15 minutes' and e.kickoff > now() - interval '3 hours')));
      if not need then continue; end if;
      insert into public.live_polls (slug, day, last_request, request_id)
      values (s, d, now(), net.http_get(
        url := 'https://site.api.espn.com/apis/site/v2/sports/soccer/' || s || '/scoreboard?dates=' || to_char(d, 'YYYYMMDD'),
        headers := jsonb_build_object('User-Agent', 'Mozilla/5.0 (X11; Linux x86_64) santralive-live'),
        timeout_milliseconds := 15000))
      on conflict (slug, day) do update set last_request = excluded.last_request, request_id = excluded.request_id;
    end loop;
  end loop;

  -- 3) eski kayıtları temizle (okunmadan kalan ESPN yanıtları dahil: VAR bildirimi adımı da 1 dakikada vazgeçer)
  delete from net._http_response where created < now() - interval '10 minutes';
  delete from public.live_events where day < today - 3;
  delete from public.live_polls where day < today - 1;
end; $$;
revoke all on function public.live_tick() from public, anon, authenticated;
revoke all on function public.live_tick() from public, anon, authenticated;

create index if not exists comments_user_created on public.comments (user_id, created_at);
create index if not exists bug_reports_user_created on public.bug_reports (user_id, created_at);
create index if not exists push_tokens_user on public.push_tokens (user_id);

alter table public.favorites drop constraint if exists favorites_lengths;
alter table public.favorites add constraint favorites_lengths check (
  char_length(coalesce(home, '')) <= 100 and char_length(coalesce(away, '')) <= 100 and char_length(coalesce(espn_id, '')) <= 20);

create or replace function public.favorites_limit() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.favorites f where f.user_id = new.user_id) >= 500 then
    raise exception 'Favori sınırına ulaşıldı (500)';
  end if;
  return new;
end; $$;
revoke all on function public.favorites_limit() from public, anon, authenticated;
drop trigger if exists favorites_limit on public.favorites;
create trigger favorites_limit before insert on public.favorites for each row execute function public.favorites_limit();

revoke truncate, trigger, references on public.live_events_v from anon, authenticated;

select cron.unschedule('cron-kayit-temizligi') where exists (select 1 from cron.job where jobname = 'cron-kayit-temizligi');
select cron.schedule('cron-kayit-temizligi', '23 4 * * *', $$delete from cron.job_run_details where end_time < now() - interval '2 days'$$);
