-- v10: canlı skor ara katmanı. Supabase ESPN'i yoklar (tarayıcıdaki bot korumasına takılmaz), site buradan okur.
create extension if not exists pg_net;

create table if not exists public.live_events (
  espn_id text primary key,
  slug text not null,
  day date not null,
  state text, status_name text, completed boolean,
  clock text, short_detail text,
  home_name text, away_name text, home_score text, away_score text, home_logo text, away_logo text,
  kickoff timestamptz,
  home_stats jsonb, away_stats jsonb, events jsonb,
  updated_at timestamptz not null default now()
);
create index if not exists live_events_day on public.live_events (day, slug);
alter table public.live_events enable row level security;
drop policy if exists "canlı skor herkese açık" on public.live_events;
create policy "canlı skor herkese açık" on public.live_events for select using (true);
revoke all on public.live_events from anon, authenticated;
grant select on public.live_events to anon, authenticated;

create table if not exists public.live_polls (
  slug text not null, day date not null,
  last_request timestamptz, request_id bigint,
  primary key (slug, day)
);
alter table public.live_polls enable row level security;
revoke all on public.live_polls from anon, authenticated;

-- gelen yanıtları tabloya işler, sonra gereken ligler için yeni istek atar
create or replace function public.live_tick() returns void
language plpgsql security definer set search_path = '' as $$
declare
  p record; r record; ev jsonb; c jsonb; st jsonb; h jsonb; a jsonb; body jsonb;
  d date; s text; need boolean;
  slugs text[] := array['tur.1','eng.1','esp.1','ger.1','ita.1','fra.1','uefa.champions','uefa.europa','uefa.europa.conf'];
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
        home_name, away_name, home_score, away_score, home_logo, away_logo, kickoff, home_stats, away_stats, events, updated_at)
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
        now())
      on conflict (espn_id) do update set state = excluded.state, status_name = excluded.status_name, completed = excluded.completed,
        clock = excluded.clock, short_detail = excluded.short_detail, home_score = excluded.home_score, away_score = excluded.away_score,
        home_logo = excluded.home_logo, away_logo = excluded.away_logo, kickoff = excluded.kickoff,
        home_stats = excluded.home_stats, away_stats = excluded.away_stats, events = excluded.events, updated_at = now();
      exception when others then null;
      end;
    end loop;
  end loop;

  -- 2) yeni istekler: canlı ya da 15 dakika içinde başlayacak maçı olan ligler her turda, diğerleri 10 dakikada bir
  foreach s in array slugs loop
    foreach d in array array[today, today - 1] loop
      select * into p from public.live_polls where slug = s and day = d;
      if found and p.request_id is not null then continue; end if;
      need := not found or p.last_request is null or p.last_request < now() - interval '10 minutes'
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

  -- 3) eski kayıtları temizle
  delete from public.live_events where day < today - 3;
  delete from public.live_polls where day < today - 1;
end; $$;
revoke all on function public.live_tick() from public, anon, authenticated;

alter table public.live_events add column if not exists home_stats jsonb;
alter table public.live_events add column if not exists away_stats jsonb;
alter table public.live_events add column if not exists events jsonb;

-- site tazeliği sunucu saatine göre ölçer (telefon saati yanlış olsa da)
drop view if exists public.live_events_v;
create view public.live_events_v with (security_invoker = true) as
  select e.*, extract(epoch from (now() - e.updated_at))::int as age_s from public.live_events e;
grant select on public.live_events_v to anon, authenticated;
-- zamanlanmış görev (kurulu): select cron.schedule('canli-skor', '10 seconds', 'select public.live_tick()');
