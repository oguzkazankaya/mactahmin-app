-- v41: gol iptal bildiriminde sebep. Canlı veride VAR kararı "Goal Disallowed - offside / handball / foul" gibi sebep
-- içeriyorsa başlık "❌ Gol iptal edildi: ofsayt (VAR)" olur (elle oynama, faul); sebep yoksa önceki gibi
-- "❌ Gol iptal edildi (VAR)". API-Football çoğu iptalde yalnızca "Goal cancelled" verir: sebep ancak verildiğinde görünür.
-- "Goal Disallowed" kararları da artık VAR iptali sayılır (önceden yalnızca "Goal cancelled").
-- Geri kalan her şey push_v39.sql ile aynı (maç başladı, gol, gol iptal, kırmızı kart, kırmızı kart iptali, kaçan penaltı,
-- ilk yarı, maç sonucu; sarı kart bildirilmez). favori-bildirim fonksiyonunda değişiklik yok. push_v39 çalıştırılmadıysa
-- yalnızca bu dosya yeterli (v39'u da içerir).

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
