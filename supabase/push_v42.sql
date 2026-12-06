-- v42: üyeliksiz favoriler. Giriş yapmamış cihazlar da favori maç (m_<maç>) ve favori takım (t_<takım>) konularına
-- abone olur; hangi konuların izlendiği push_watch tablosunda tutulur (cihaz ya da üye bilgisi yok, yalnızca konu ve
-- son geçerlilik zamanı). Cihaz konularını watch_topics ile bildirir (anon çağırabilir, en fazla 120 konu, biçim
-- denetlenir; maç konusu 10 gün, takım konusu 30 gün geçerli, uygulama açıldıkça yenilenir).
-- live_fx_push, live_fx_lineup_push ve push_take üyesiz izleyicileri de sayar; üye konusu zaten gönderiliyorsa aynı
-- konu ikinci kez gönderilmez. Geri kalan her şey push_v41 / push_v36 ile aynı (bütün gövdeler aşağıda).

create table if not exists public.push_watch (
  topic text primary key check (topic ~ '^(m_a[0-9]{1,12}|t_[0-9]{1,9})$'),
  until timestamptz not null
);
alter table public.push_watch enable row level security;
revoke all on public.push_watch from anon, authenticated;

create or replace function public.watch_topics(topics text[])
returns void language plpgsql security definer set search_path = '' as $$
begin
  if topics is null or coalesce(array_length(topics, 1), 0) = 0 then return; end if;
  if array_length(topics, 1) > 120 then raise exception 'çok fazla konu'; end if;
  insert into public.push_watch (topic, until)
  select distinct t, now() + case when t like 'm_%' then interval '10 days' else interval '30 days' end
    from unnest(topics) t
   where t ~ '^(m_a[0-9]{1,12}|t_[0-9]{1,9})$'
  on conflict (topic) do update set until = greatest(public.push_watch.until, excluded.until);
  delete from public.push_watch w where w.until < now();
end; $$;
revoke all on function public.watch_topics(text[]) from public;
grant execute on function public.watch_topics(text[]) to anon, authenticated;

-- 1. maç olayları
create or replace function public.live_fx_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  mid text := 'a' || new.id;
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  valid boolean; side boolean; gn int; tm text; gev jsonb; gbody text; gtag text; gtitle text; nn int; oo int; pr record;
begin
  -- kuyrukta bekleyen (gönderimi başarısız olmuş) bildirim varsa yeniden dene (en fazla 20 sn'de bir)
  perform public.push_kick();
  -- bu maçı favorileyen üye ya da izleyen üyesiz cihaz (push_watch) yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = mid)
     and not exists (select 1 from public.push_watch w where w.topic = 'm_' || mid and w.until > now()) then return new; end if;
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
             -- sebep: takımın son VAR gol kararından (API çoğunlukla yalnızca "Goal cancelled" verir; ofsayt / elle oynama /
             -- faul yazıyorsa başlığa eklenir)
             coalesce((select case when y->>'d' ilike '%offside%' then '❌ Gol iptal edildi: ofsayt (VAR)'
                                   when y->>'d' ilike '%hand%' then '❌ Gol iptal edildi: elle oynama (VAR)'
                                   when y->>'d' ilike '%foul%' then '❌ Gol iptal edildi: faul (VAR)'
                                   else '❌ Gol iptal edildi (VAR)' end
                         from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(y, i)
                        where y->>'k' = 'var' and (y->>'d' ilike 'goal%cancel%' or y->>'d' ilike 'goal%disallow%')
                          and (y->>'h')::boolean = side
                        order by i desc limit 1),
                      '❌ Gol iptal edildi'),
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

  -- kırmızı kartlar: takıma göre sayı arttıysa (sarı kart bildirilmez, v37)
  for ev in
    select k.k, h.h,
           (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_new,
           (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
             where y->>'k' = k.k and (y->>'h')::boolean = h.h) as cnt_old,
           (select y from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(y, n)
             where y->>'k' = k.k and (y->>'h')::boolean = h.h order by n desc limit 1) as last
      from (values ('kirmizi')) as k(k), (values (true), (false)) as h(h)
  loop
    -- VAR ile geri alınan kart: sayaç düştüyse üstündeki kayıtlar silinir (takımın sonraki kartı da bildirilsin).
    -- Kırmızı kart: hemen silinmez; bir sonraki turda (en az 8 sn) hâlâ düşükse "kırmızı kart iptal" bildirilir (v37)
    if ev.cnt_new < ev.cnt_old and new.events is not null then
      if ev.k = 'kirmizi' and new.state = 'in' then
        -- olay listesi kartlardan fazla kısaldıysa eksik yanıt: hiçbir şey yapılmaz (liste geri gelince kart yeniden sayılır,
        -- bildirimi zaten gittiği için tekrar gönderilmez)
        continue when jsonb_array_length(new.events) < jsonb_array_length(coalesce(old.events, '[]'::jsonb)) - (ev.cnt_old - ev.cnt_new);
        for gn in ev.cnt_new + 1 .. ev.cnt_old loop
          -- yalnızca bildirimi gönderilmiş kart için
          continue when not exists (select 1 from public.push_sent s where s.espn_id = mid and s.sig = 'kirmizi:' || ev.h || ':' || gn);
          select y into gev from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) with ordinality as t(y, n)
           where y->>'k' = 'kirmizi' and (y->>'h')::boolean = ev.h order by n offset gn - 1 limit 1;
          insert into public.push_sent (espn_id, sig, info)
          values (mid, 'kartiptalbekle:' || ev.h || ':' || gn,
                  case when coalesce(gev->>'p', '') <> '' then (gev->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                       else case when ev.h then new.home_name else new.away_name end end)
          on conflict do nothing;
        end loop;
      else
        delete from public.push_sent s
         where s.espn_id = mid and s.sig like ev.k || ':' || ev.h || ':%'
           and split_part(s.sig, ':', 3) ~ '^[0-9]+$' and split_part(s.sig, ':', 3)::int > ev.cnt_new;
      end if;
    end if;
    if ev.cnt_new > ev.cnt_old then
      who := case when coalesce(ev.last->>'p', '') <> '' then (ev.last->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(mid, ev.k || ':' || ev.h || ':' || ev.cnt_new,
        '🟥 Kırmızı kart: ' || who,
        coalesce((ev.last->>'m') || ' • ', '') || score) or sent;
    end if;
  end loop;

  -- bekleyen kırmızı kart iptalleri: kart geri geldiyse unutulur; en az 8 sn sonra hâlâ eksikse bildirilir
  for pr in select s.sig, s.info, s.created_at from public.push_sent s
             where s.espn_id = mid and s.sig like 'kartiptalbekle:%' loop
    side := split_part(pr.sig, ':', 2)::boolean;
    oo := split_part(pr.sig, ':', 3)::int;
    nn := (select count(*) from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
            where y->>'k' = 'kirmizi' and (y->>'h')::boolean = side);
    -- bu turda olay listesi kısaldıysa (eksik yanıt olabilir) iptal onaylanmaz, sonraki tura kalır
    if nn >= oo or new.events is null
       or jsonb_array_length(new.events) < jsonb_array_length(coalesce(old.events, '[]'::jsonb)) then
      if nn >= oo then delete from public.push_sent s where s.espn_id = mid and s.sig = pr.sig; end if;
    elsif pr.created_at <= now() - interval '8 seconds' then
      delete from public.push_sent s where s.espn_id = mid and s.sig = pr.sig;
      if public.push_enqueue(mid, 'kartiptal:' || side || ':' || oo,
           case when exists (select 1 from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) y
                             where y->>'k' = 'var' and y->>'d' ilike '%card%' and (y->>'h')::boolean = side)
                then '❌ Kırmızı kart iptal edildi (VAR): ' else '❌ Kırmızı kart iptal edildi: ' end || coalesce(nullif(pr.info, ''), '?'),
           score, 'kartiptal:' || mid || ':' || side || ':' || oo, false) then
        sent := true;
      end if;
      -- iptal edilen kartın kayıtları silinir: aynı sıradaki kırmızı kart gerçekten görülürse yeniden bildirilsin
      delete from public.push_sent s
       where s.espn_id = mid and (s.sig like 'kirmizi:' || side || ':%' or s.sig like 'kartiptal:' || side || ':%')
         and split_part(s.sig, ':', 3) ~ '^[0-9]+$' and split_part(s.sig, ':', 3)::int > nn;
    end if;
  end loop;

  -- kaçan penaltı: takıma göre sayı arttıysa (v39)
  -- ilk ayrıntılı yanıtta (önceki olay listesi yok) maçın eski kaçan penaltıları bildirilmez
  if new.state = 'in' and new.events is not null
     and (old.events is not null or coalesce(old.state, 'pre') = 'pre') then
    for ev in
      select h.h,
             (select count(*) from jsonb_array_elements(new.events) y
               where y->>'k' = 'kp' and (y->>'h')::boolean = h.h) as cnt_new,
             (select count(*) from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) y
               where y->>'k' = 'kp' and (y->>'h')::boolean = h.h) as cnt_old,
             (select y from jsonb_array_elements(new.events) with ordinality as t(y, n)
               where y->>'k' = 'kp' and (y->>'h')::boolean = h.h order by n desc limit 1) as last
        from (values (true), (false)) as h(h)
    loop
      continue when ev.cnt_new <= ev.cnt_old;
      who := case when coalesce(ev.last->>'p', '') <> '' then (ev.last->>'p') || ' (' || case when ev.h then new.home_name else new.away_name end || ')'
                  else case when ev.h then new.home_name else new.away_name end end;
      sent := public.push_enqueue(mid, 'kp:' || ev.h || ':' || ev.cnt_new,
        '🚫 Penaltı kaçtı: ' || who,
        coalesce((ev.last->>'m') || ' • ', '') || score) or sent;
    end loop;
  end if;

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

-- 2. kadro açıklanınca bildirim
create or replace function public.live_fx_lineup_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  mid text := 'a' || new.id;
begin
  if new.state <> 'pre' or new.kickoff is null or new.kickoff < now() - interval '5 minutes' then return new; end if;
  if new.lineups is null or jsonb_typeof(new.lineups) <> 'array' or jsonb_array_length(new.lineups) = 0 then return new; end if;
  if old.lineups is not null and jsonb_typeof(old.lineups) = 'array' and jsonb_array_length(old.lineups) > 0 then return new; end if;
  if not exists (select 1 from public.favorite_teams ft where ft.team_id in (new.home_id, new.away_id))
     and not exists (select 1 from public.push_watch w where w.topic in ('t_' || new.home_id, 't_' || new.away_id) and w.until > now())
     then return new; end if;
  if public.push_enqueue(mid, 'ilk11', '📋 İlk 11''ler açıklandı',
       coalesce(new.home_name, '?') || ' - ' || coalesce(new.away_name, '?') || ' · '
         || to_char(new.kickoff at time zone 'Europe/Istanbul', 'HH24:MI'),
       'ilk11:' || mid, false) then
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
revoke all on function public.live_fx_lineup_push() from public, anon, authenticated;
drop trigger if exists live_fx_lineup_push on public.live_fx;
create trigger live_fx_lineup_push after update of lineups on public.live_fx
  for each row when (old.lineups is distinct from new.lineups) execute function public.live_fx_lineup_push();

-- 3. kuyruk
create or replace function public.push_take(n int default 200)
returns table (id bigint, token text, title text, body text, match_key text, tag text, silent boolean, tries int)
language plpgsql security definer set search_path = '' as $$
begin
  -- 15 dakikadan eski bildirimler artık anlamsız
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  delete from public.push_retry r where r.created_at < now() - interval '15 minutes';
  delete from public.push_sent s where s.created_at < now() - interval '4 days';
  return query
  with taken as (
    delete from public.push_outbox o
     where o.id in (select o2.id from public.push_outbox o2 order by o2.id limit n for update skip locked)
    returning o.id, o.espn_id, o.title, o.body, o.tag, o.silent
  ), retried as (
    delete from public.push_retry r
     where r.id in (select r2.id from public.push_retry r2 where r2.not_before <= now() order by r2.id limit n for update skip locked)
    returning r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries
  ), lineup as (
    -- ilk 11 bildirimi: maçın iki takımı (API takım kimliği)
    select t.*, x.home_id, x.away_id
      from taken t
      join public.live_fx x on t.espn_id = 'a' || x.id
     where coalesce(t.tag, '') like 'ilk11:%'
  )
  select * from (
    -- eski sürümler: cihaz başına
    select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and not pt.topics
     where coalesce(t.tag, '') not like 'ilk11:%'
     order by t.id, pt.token, f.created_at desc
  ) a
  union all
  select * from (
    -- yeni sürümler: maç başına tek konu mesajı (en az bir konu cihazı bu maçı izliyorsa)
    select distinct on (t.id) t.id, 'topic:m_' || t.espn_id, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and pt.topics
     where t.espn_id ~ '^[A-Za-z0-9_-]{1,60}$' and coalesce(t.tag, '') not like 'ilk11:%'
     order by t.id, f.created_at desc
  ) b
  union all
  select * from (
    -- ilk 11: konu aboneliği olmayan cihazlara tek tek
    select distinct on (l.id, pt.token) l.id, pt.token, l.title, l.body,
           (select f.match_key from public.favorites f where f.espn_id = l.espn_id and f.user_id = ft.user_id limit 1),
           l.tag, l.silent, 0 as tries
      from lineup l
      join public.favorite_teams ft on ft.team_id in (l.home_id, l.away_id)
      join public.push_tokens pt on pt.user_id = ft.user_id and not pt.topics
     order by l.id, pt.token
  ) c
  union all
  select * from (
    -- ilk 11: takım konusu (t_<takım kimliği>), konu cihazı o takımı favorilediyse
    select distinct on (l.id, ft.team_id) l.id, 'topic:t_' || ft.team_id, l.title, l.body,
           (select f.match_key from public.favorites f where f.espn_id = l.espn_id limit 1),
           l.tag, l.silent, 0 as tries
      from lineup l
      join public.favorite_teams ft on ft.team_id in (l.home_id, l.away_id)
      join public.push_tokens pt on pt.user_id = ft.user_id and pt.topics
     order by l.id, ft.team_id
  ) d
  union all
  select * from (
    -- üyesiz cihazlar (push_v42): maçı izleyen varsa maç konusu; yukarıda zaten gönderildiyse eklenmez
    select t.id, 'topic:m_' || t.espn_id, t.title, t.body,
           (select f.match_key from public.favorites f where f.espn_id = t.espn_id limit 1),
           t.tag, t.silent, 0 as tries
      from taken t
     where t.espn_id ~ '^[A-Za-z0-9_-]{1,60}$' and coalesce(t.tag, '') not like 'ilk11:%'
       and exists (select 1 from public.push_watch w where w.topic = 'm_' || t.espn_id and w.until > now())
       and not exists (select 1 from public.favorites f join public.push_tokens pt on pt.user_id = f.user_id and pt.topics
                        where f.espn_id = t.espn_id)
  ) e
  union all
  select * from (
    -- üyesiz cihazlar: ilk 11 takım konusu (t_<takım kimliği>), üye konusu yoksa
    select distinct on (l.id, w.topic) l.id, 'topic:' || w.topic, l.title, l.body,
           (select f.match_key from public.favorites f where f.espn_id = l.espn_id limit 1),
           l.tag, l.silent, 0 as tries
      from lineup l
      join public.push_watch w on w.topic in ('t_' || l.home_id, 't_' || l.away_id) and w.until > now()
     where not exists (select 1 from public.favorite_teams ft join public.push_tokens pt on pt.user_id = ft.user_id and pt.topics
                        where 't_' || ft.team_id = w.topic)
     order by l.id, w.topic
  ) g
  union all
  -- yeniden deneme: kimlik negatif (kuyruktaki bildirimlerle karışmasın)
  select -r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries from retried r;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;
