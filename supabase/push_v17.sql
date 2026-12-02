-- v17: gol bildiriminde dakika ve golü atan takım; oyuncu adı ESPN'e sonradan gelirse bildirim (hâlâ açıksa)
-- sessizce güncellenir. Bildirimlere etiket (tag) ve "sessiz güncelleme" bilgisi eklenir.

alter table public.push_outbox add column if not exists tag text;
alter table public.push_outbox add column if not exists silent boolean not null default false;
alter table public.push_sent add column if not exists info text;

-- gol metni: "23' Kane (pen.) · Tottenham" ya da oyuncu yoksa "23' · Tottenham"
create or replace function public.goal_text(gev jsonb, minute text, team text) returns text
language sql immutable set search_path = '' as $$
  select concat_ws(' · ',
    nullif(concat_ws(' ', nullif(minute, ''), nullif(gev->>'p', ''),
      case gev->>'k' when 'pen' then '(penaltı)' when 'kk' then '(kendi kalesine)' end), ''),
    team);
$$;
revoke all on function public.goal_text(jsonb, text, text) from public, anon, authenticated;

create or replace function public.push_enqueue(e text, s text, ttl text, bdy text, tg text default null, sil boolean default false) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.push_sent (espn_id, sig) values (e, s) on conflict do nothing;
  if not found then return false; end if;
  insert into public.push_outbox (espn_id, title, body, tag, silent) values (e, ttl, coalesce(bdy, ''), tg, coalesce(sil, false));
  return true;
end; $$;
revoke all on function public.push_enqueue(text, text, text, text, text, boolean) from public, anon, authenticated;
drop function if exists public.push_enqueue(text, text, text, text);

drop function if exists public.push_take(int);
create function public.push_take(n int default 200)
returns table (id bigint, token text, title text, body text, match_key text, tag text, silent boolean)
language plpgsql security definer set search_path = '' as $$
begin
  -- 15 dakikadan eski bildirimler artık anlamsız
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  delete from public.push_sent s where s.created_at < now() - interval '4 days';
  return query
  with taken as (
    delete from public.push_outbox o
     where o.id in (select o2.id from public.push_outbox o2 order by o2.id limit n for update skip locked)
    returning o.id, o.espn_id, o.title, o.body, o.tag, o.silent
  )
  select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key, t.tag, t.silent
    from taken t
    join public.favorites f on f.espn_id = t.espn_id
    join public.push_tokens pt on pt.user_id = f.user_id
   order by t.id, pt.token, f.created_at desc;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;

create or replace function public.live_events_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  valid boolean; side boolean; gn int; tm text; gev jsonb; gbody text; gtag text; gtitle text;
begin
  -- kuyrukta bekleyen (gönderimi başarısız olmuş) bildirim varsa yeniden dene (en fazla 20 sn'de bir)
  perform public.push_kick();
  -- bu maçı favorileyen yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = new.espn_id) then return new; end if;
  teams := coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?');
  score := coalesce(new.home_name, '?') || ' ' || coalesce(new.home_score, '0') || '-' || coalesce(new.away_score, '0') || ' ' || coalesce(new.away_name, '?');

  -- maç başladı
  if new.state = 'in' and coalesce(old.state, 'pre') = 'pre' then
    sent := public.push_enqueue(new.espn_id, 'ko', '▶️ Maç başladı', teams) or sent;
  end if;

  -- gol: skora göre. Gövde: dakika + golü atan takım (oyuncu biliniyorsa oyuncu da).
  -- Oyuncu bilgisi ESPN'e sonradan gelirse aynı bildirim sessizce güncellenir (etiket: gol:<maç>:<taraf>:<takımın kaçıncı golü>).
  nh := coalesce(substring(new.home_score from '^[0-9]+$')::int, 0); na := coalesce(substring(new.away_score from '^[0-9]+$')::int, 0);
  oh := coalesce(substring(old.home_score from '^[0-9]+$')::int, 0); oa := coalesce(substring(old.away_score from '^[0-9]+$')::int, 0);
  valid := coalesce(new.home_score, '') ~ '^[0-9]+$' and coalesce(new.away_score, '') ~ '^[0-9]+$'
       and coalesce(old.home_score, '') ~ '^[0-9]+$' and coalesce(old.away_score, '') ~ '^[0-9]+$';
  -- skor boş geldiyse (ESPN'in anlık eksik yanıtı) gol / iptal değerlendirilmez: 0 sayılırsa yanlış iptal ve gol bildirilirdi
  if not valid then
    null;
  elsif new.state in ('in', 'post') and nh + na > oh + oa then
    -- yeni gol: daha önceki iptal kayıtları temizlenir (aynı skor yeniden iptal edilirse yine bildirilsin)
    delete from public.push_sent s where s.espn_id = new.espn_id and s.sig like 'iptal:%';
    foreach side in array array[true, false] loop
      if (side and nh > oh) or (not side and na > oa) then
        gn := case when side then nh else na end;
        tm := case when side then new.home_name else new.away_name end;
        -- takımın gn. gol olayı (ESPN olayları sırayla verir; henüz gelmemiş olabilir)
        select x into gev from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset gn - 1 limit 1;
        gbody := public.goal_text(gev, coalesce(gev->>'m', nullif(new.clock, '')), tm);
        gtag := 'gol:' || new.espn_id || ':' || side || ':' || gn;
        gtitle := '⚽ GOL! ' || score;
        if public.push_enqueue(new.espn_id, 'skor:' || nh || '-' || na || ':' || side, gtitle, gbody, gtag, false) then
          sent := true;
          -- bildirimin başlığı sonraki güncelleme için saklanır; oyuncu zaten biliniyorsa güncelleme gerekmez
          insert into public.push_sent (espn_id, sig, info) values (new.espn_id, 'golbil:' || side || ':' || gn, gtitle)
            on conflict (espn_id, sig) do update set info = excluded.info, created_at = now();
          if coalesce(gev->>'p', '') <> '' then
            insert into public.push_sent (espn_id, sig) values (new.espn_id, 'golcu:' || side || ':' || gn) on conflict do nothing;
          else
            delete from public.push_sent s where s.espn_id = new.espn_id and s.sig = 'golcu:' || side || ':' || gn;
          end if;
        end if;
      end if;
    end loop;
  elsif new.state = 'in' and nh + na < oh + oa then
    sent := public.push_enqueue(new.espn_id, 'iptal:' || nh || '-' || na || ':' || oh || '-' || oa, '❌ Gol iptal edildi', score) or sent;
    -- iptal edilen skorun gol kayıtları silinir: aynı skor gerçek bir golle yeniden gelirse bildirilsin
    delete from public.push_sent s
     where s.espn_id = new.espn_id and s.sig like 'skor:%'
       and split_part(split_part(s.sig, ':', 2), '-', 1)::int + split_part(split_part(s.sig, ':', 2), '-', 2)::int > nh + na;
    delete from public.push_sent s
     where s.espn_id = new.espn_id and (s.sig like 'golbil:%' or s.sig like 'golcu:%')
       and split_part(s.sig, ':', 3)::int > case when split_part(s.sig, ':', 2) = 'true' then nh else na end;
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
        select s.info into gtitle from public.push_sent s where s.espn_id = new.espn_id and s.sig = 'golbil:' || side || ':' || gn;
        continue when gtitle is null;
        if public.push_enqueue(new.espn_id, 'golcu:' || side || ':' || gn, gtitle,
             public.goal_text(gev, gev->>'m', tm), 'gol:' || new.espn_id || ':' || side || ':' || gn, true) then
          sent := true;
        end if;
      end loop;
    end loop;
  end if;

  -- kartlar: takım ve kart türüne göre sayı arttıysa (oyuncu adı sonradan gelse ya da düzeltilse de tek bildirim)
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
    if ev.cnt_new > ev.cnt_old then
      who := case when coalesce(ev.last->>'p', '') <> '' then (ev.last->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(new.espn_id, ev.k || ':' || ev.h || ':' || ev.cnt_new,
        case ev.k when 'kirmizi' then '🟥 Kırmızı kart: ' else '🟨 Sarı kart: ' end || who,
        coalesce((ev.last->>'m') || ' • ', '') || score) or sent;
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
