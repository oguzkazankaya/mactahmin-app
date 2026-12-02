-- v12: favori maçlar için anlık bildirim (FCM)
-- live_events her güncellendiğinde (10 sn'de bir) favorilenmiş maçlarda gol, kart, ilk yarı, maç sonu ve
-- başlama değişiklikleri algılanır, push_outbox kuyruğuna yazılır ve "favori-bildirim" Edge Function'ı
-- çağrılır. Fonksiyon kuyruğu push_take() ile alır ve FCM'e gönderir.

-- cihaz kaydı: aynı telefonda hesap değişse de anahtar yeni üyeye geçer
create or replace function public.register_push_token(t text, platform text default 'android') returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  if char_length(t) not between 20 and 4096 then raise exception 'bad_token'; end if;
  insert into public.push_tokens (token, user_id, platform, updated_at) values (t, auth.uid(), coalesce(platform, 'android'), now())
  on conflict (token) do update set user_id = auth.uid(), platform = excluded.platform, updated_at = now();
end; $$;
revoke all on function public.register_push_token(text, text) from public, anon;
grant execute on function public.register_push_token(text, text) to authenticated;

-- çıkış yapınca: anahtarı bilen cihaz kendi kaydını siler (oturum süresi dolmuş olsa da)
create or replace function public.drop_push_token(t text) returns void
language sql security definer set search_path = '' as $$
  delete from public.push_tokens where token = t;
$$;
revoke all on function public.drop_push_token(text) from public;
grant execute on function public.drop_push_token(text) to anon, authenticated;

-- gönderilecek bildirimler
create table if not exists public.push_outbox (
  id bigint generated always as identity primary key,
  espn_id text not null,
  title text not null,
  body text not null default '',
  created_at timestamptz not null default now()
);
alter table public.push_outbox enable row level security;
revoke all on public.push_outbox from anon, authenticated;

-- aynı olay iki kez bildirilmesin (ESPN verisi geri gidip gelse de)
create table if not exists public.push_sent (
  espn_id text not null,
  sig text not null,
  created_at timestamptz not null default now(),
  primary key (espn_id, sig)
);
alter table public.push_sent enable row level security;
revoke all on public.push_sent from anon, authenticated;

create or replace function public.push_enqueue(e text, s text, ttl text, bdy text) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.push_sent (espn_id, sig) values (e, s) on conflict do nothing;
  if not found then return false; end if;
  insert into public.push_outbox (espn_id, title, body) values (e, ttl, coalesce(bdy, ''));
  return true;
end; $$;
revoke all on function public.push_enqueue(text, text, text, text) from public, anon, authenticated;

create or replace function public.live_events_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  scorer text;
begin
  -- bu maçı favorileyen yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = new.espn_id) then return new; end if;
  teams := coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?');
  score := coalesce(new.home_name, '?') || ' ' || coalesce(new.home_score, '0') || '-' || coalesce(new.away_score, '0') || ' ' || coalesce(new.away_name, '?');

  -- maç başladı
  if new.state = 'in' and coalesce(old.state, 'pre') = 'pre' then
    sent := public.push_enqueue(new.espn_id, 'ko', '▶️ Maç başladı', teams) or sent;
  end if;

  -- gol: skora göre (atan oyuncu olay listesinden)
  nh := coalesce(nullif(new.home_score, '')::int, 0); na := coalesce(nullif(new.away_score, '')::int, 0);
  oh := coalesce(nullif(old.home_score, '')::int, 0); oa := coalesce(nullif(old.away_score, '')::int, 0);
  if new.state in ('in', 'post') and nh + na > oh + oa then
    -- yeni eklenen gol olayı (aynı oyuncunun gol sayısı arttıysa)
    select x->>'m' || ' ' || coalesce(x->>'p', '') ||
           case x->>'k' when 'pen' then ' (penaltı)' when 'kk' then ' (kendi kalesine)' else '' end ||
           ' • ' || case when (x->>'h')::boolean then new.home_name else new.away_name end
      into scorer
      from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
     where x->>'k' in ('gol', 'pen', 'kk')
       and (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', ''))
         > (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', ''))
     order by n desc limit 1;
    sent := public.push_enqueue(new.espn_id, 'skor:' || nh || '-' || na, '⚽ GOL! ' || score, coalesce(scorer, '')) or sent;
  elsif new.state = 'in' and nh + na < oh + oa then
    sent := public.push_enqueue(new.espn_id, 'iptal:' || nh || '-' || na || ':' || oh || '-' || oa, '❌ Gol iptal edildi', score) or sent;
  end if;

  -- kartlar: oyuncu başına kart sayısı arttıysa
  for ev in
    select x->>'k' as k, (x->>'h')::boolean as h, coalesce(x->>'p', '') as p, x->>'m' as m,
           (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', '')) as cnt_new,
           (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = x->>'k' and y->>'h' = x->>'h' and coalesce(y->>'p', '') = coalesce(x->>'p', '')) as cnt_old
      from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) x
     where x->>'k' in ('sari', 'kirmizi')
  loop
    if ev.cnt_new > ev.cnt_old then
      who := case when ev.p <> '' then ev.p || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(new.espn_id, ev.k || ':' || ev.h || ':' || ev.p || ':' || ev.cnt_new,
        case ev.k when 'kirmizi' then '🟥 Kırmızı kart: ' else '🟨 Sarı kart: ' end || who,
        coalesce(ev.m || ' • ', '') || score) or sent;
    end if;
  end loop;

  -- ilk yarı sonucu
  if new.status_name = 'STATUS_HALFTIME' and coalesce(old.status_name, '') <> 'STATUS_HALFTIME' then
    sent := public.push_enqueue(new.espn_id, 'iy', '⏸ İlk yarı sonucu', score) or sent;
  end if;
  -- maç sonucu
  if new.state = 'post' and coalesce(old.state, '') = 'in' then
    sent := public.push_enqueue(new.espn_id, 'ms', '🏁 Maç sonucu', score) or sent;
  end if;

  if sent then
    perform net.http_post(
      url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
      body := '{}'::jsonb,
      headers := jsonb_build_object('Content-Type', 'application/json'),
      timeout_milliseconds := 20000);
  end if;
  return new;
exception when others then
  -- bildirim hatası canlı skor güncellemesini asla bozmasın
  return new;
end; $$;
revoke all on function public.live_events_push() from public, anon, authenticated;

drop trigger if exists live_events_push on public.live_events;
create trigger live_events_push after update on public.live_events
  for each row execute function public.live_events_push();

-- Edge Function (service_role) kuyruğu alır: her bildirim, maçı favorileyen üyelerin her cihazı için bir satır
create or replace function public.push_take(n int default 200)
returns table (id bigint, token text, title text, body text, match_key text)
language plpgsql security definer set search_path = '' as $$
begin
  -- 15 dakikadan eski bildirimler artık anlamsız
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  delete from public.push_sent s where s.created_at < now() - interval '4 days';
  return query
  with taken as (
    delete from public.push_outbox o
     where o.id in (select o2.id from public.push_outbox o2 order by o2.id limit n for update skip locked)
    returning o.id, o.espn_id, o.title, o.body
  )
  select t.id, pt.token, t.title, t.body, f.match_key
    from taken t
    join public.favorites f on f.espn_id = t.espn_id
    join public.push_tokens pt on pt.user_id = f.user_id
   order by t.id;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;

-- FCM "kayıtlı değil" dediği anahtarlar
create or replace function public.push_drop_tokens(ts text[]) returns void
language sql security definer set search_path = '' as $$
  delete from public.push_tokens where token = any(ts);
$$;
revoke all on function public.push_drop_tokens(text[]) from public, anon, authenticated;
grant execute on function public.push_drop_tokens(text[]) to service_role;
