-- v18: gol iptal bildirimi sebebiyle birlikte.
-- Skor geri alındığında "Gol iptal edildi" hemen gider (iptal edilen golün dakikası ve oyuncusuyla).
-- Ardından ESPN maç anlatımından (summary/commentary) sebep aranır: VAR ile iptal edilen golün
-- (deleted-after-review / "VAR Decision: No Goal") yakınındaki aynı takıma ait ofsayt, elle oynama ya da faul satırı.
-- Sebep bulununca aynı bildirim (etiketi aynı) sessizce güncellenir; kullanıcı bildirimi kapattıysa bir şey gösterilmez.
-- Sorgu canlı skor turuyla (live_events güncellemesi) en fazla 20 sn'de bir yinelenir, 8 dakika sonra bırakılır.

create table if not exists public.push_var (
  id bigserial primary key,
  espn_id text not null,
  slug text not null,
  team text not null,
  tag text not null,
  title text not null,
  body text not null,
  sig text not null,
  request_id bigint,
  last_request timestamptz,
  created_at timestamptz not null default now()
);
alter table public.push_var enable row level security;
revoke all on table public.push_var from public, anon, authenticated;
revoke all on sequence public.push_var_id_seq from public, anon, authenticated;

-- ESPN summary yanıtından iptal sebebi. Bulunamazsa satır dönmez.
create or replace function public.var_reason(body jsonb, team text, since timestamptz, espn text)
returns table (anchor int, title text, detail text)
language plpgsql stable set search_path = '' as $$
declare a record; r record;
begin
  -- iptal edilen gol: takımın son "VAR ile iptal" kaydı (daha önce kullanılmamış ve yeni olan)
  select (x->'play'->'clock'->>'value')::numeric::int as clk, n
    into a
    from jsonb_array_elements(coalesce(body->'commentary', '[]'::jsonb)) with ordinality as t(x, n)
   where x->'play'->'team'->>'displayName' = team
     and (x->'play'->'type'->>'type' = 'deleted-after-review' or x->>'text' like 'VAR Decision: No Goal%')
     and coalesce((x->'play'->>'wallclock')::timestamptz, now()) > since - interval '10 minutes'
     and not exists (select 1 from public.push_sent s where s.espn_id = espn and s.sig like 'varok:%'
                      and abs(split_part(s.sig, ':', 2)::int - (x->'play'->'clock'->>'value')::numeric::int) <= 150)
   order by (x->'play'->'type'->>'type' = 'deleted-after-review') desc, n desc
   limit 1;
  if a is null or a.clk is null then return; end if;

  -- sebep: aynı takımın ±150 sn içindeki ofsayt / elle oynama / faul satırı (zamanca en yakını)
  select x->>'text' as txt into r
    from jsonb_array_elements(body->'commentary') with ordinality as t(x, n)
   where x->'play'->'team'->>'displayName' = team
     and abs((x->'play'->'clock'->>'value')::numeric::int - a.clk) <= 150
     and (x->>'text' like 'Offside, %' or x->>'text' like 'Handball by %' or x->>'text' like 'Foul by %' or x->>'text' like 'Dangerous play by %')
   order by abs((x->'play'->'clock'->>'value')::numeric::int - a.clk), abs(n - a.n)
   limit 1;

  anchor := a.clk;
  if r.txt like 'Offside, %' then
    title := 'Ofsayt';
    detail := coalesce(substring(r.txt from '\. (.+) is caught offside') || ' ofsaytta', 'Ofsayt');
  elsif r.txt like 'Handball by %' then
    title := 'Elle oynama';
    detail := coalesce(substring(r.txt from '^Handball by (.+?) \(') || ' elle oynadı', 'Elle oynama');
  elsif r.txt is not null then
    title := 'Faul';
    detail := coalesce(substring(r.txt from '^(?:Foul|Dangerous play) by (.+?) \(') || ' faul yaptı', 'Faul');
  else
    title := null;
    detail := 'VAR incelemesi sonucu';
  end if;
  return next;
end; $$;
revoke all on function public.var_reason(jsonb, text, timestamptz, text) from public, anon, authenticated;

-- bekleyen sebep sorgularını ilerlet (bu maç için)
create or replace function public.push_var_step(e text) returns boolean
language plpgsql security definer set search_path = '' as $$
declare v record; r record; body jsonb; rs record; sent boolean := false;
begin
  delete from public.push_var p where p.created_at < now() - interval '8 minutes';
  for v in select * from public.push_var p where p.espn_id = e order by p.id loop
    if v.request_id is not null then
      select * into r from net._http_response where id = v.request_id;
      if not found then
        if v.last_request < now() - interval '60 seconds' then
          update public.push_var set request_id = null where id = v.id;
        end if;
        continue;
      end if;
      update public.push_var set request_id = null where id = v.id;
      body := null;
      if r.status_code = 200 and r.content is not null then
        begin body := r.content::jsonb; exception when others then body := null; end;
      end if;
      if body is not null then
        select * into rs from public.var_reason(body, v.team, v.created_at, v.espn_id);
        if rs.anchor is not null then
          insert into public.push_sent (espn_id, sig) values (v.espn_id, 'varok:' || rs.anchor) on conflict do nothing;
          if public.push_enqueue(v.espn_id, v.sig,
               case when rs.title is null then '❌ Gol VAR ile iptal edildi' else '❌ Gol iptal edildi: ' || rs.title end,
               rs.detail || ' · ' || v.body, v.tag, true) then
            sent := true;
          end if;
          delete from public.push_var where id = v.id;
          continue;
        end if;
      end if;
      -- sebep henüz anlatıma düşmedi: sonraki turda yeniden sorulur
      v.last_request := now();
    end if;
    if v.last_request is null or v.last_request < now() - interval '20 seconds' then
      update public.push_var
         set request_id = net.http_get(
               url := 'https://site.api.espn.com/apis/site/v2/sports/soccer/' || v.slug || '/summary?event=' || v.espn_id,
               timeout_milliseconds := 15000),
             last_request = now()
       where id = v.id;
    end if;
  end loop;
  return sent;
exception when others then
  return sent;
end; $$;
revoke all on function public.push_var_step(text) from public, anon, authenticated;

create or replace function public.live_events_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  valid boolean; side boolean; gn int; tm text; gev jsonb; gbody text; gtag text; gtitle text;
begin
  -- kuyrukta bekleyen (gönderimi başarısız olmuş) bildirim varsa yeniden dene (en fazla 20 sn'de bir)
  perform public.push_kick();
  -- bu maçta sebebi beklenen gol iptali varsa ESPN anlatımını sor / yanıtı işle
  if exists (select 1 from public.push_var p where p.espn_id = new.espn_id) then
    sent := public.push_var_step(new.espn_id) or sent;
  end if;
  -- bu maçı favorileyen yoksa bir şey yapma
  if not exists (select 1 from public.favorites f where f.espn_id = new.espn_id) then
    if sent then
      perform net.http_post(
        url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
        body := '{}'::jsonb,
        headers := jsonb_build_object('Content-Type', 'application/json'),
        timeout_milliseconds := 20000);
    end if;
    return new;
  end if;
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
    delete from public.push_sent s where s.espn_id = new.espn_id and (s.sig like 'iptal:%' or s.sig like 'iptalneden:%');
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
    -- iptal edilen gol: skoru düşen taraf, eski olaylardaki o takımın son golü
    side := oh > nh;
    tm := case when side then new.home_name else new.away_name end;
    gn := case when side then oh else oa end;
    select x into gev from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) with ordinality as t(x, n)
     where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset gn - 1 limit 1;
    gbody := concat_ws(' · ', nullif(public.goal_text(gev, gev->>'m', tm), ''), score);
    gtag := 'iptal:' || new.espn_id || ':' || side || ':' || oh || '-' || oa;
    if public.push_enqueue(new.espn_id, 'iptal:' || nh || '-' || na || ':' || oh || '-' || oa, '❌ Gol iptal edildi', gbody, gtag, false) then
      sent := true;
      -- sebebi ESPN anlatımından sonradan eklenecek
      if new.slug is not null and tm is not null then
        insert into public.push_var (espn_id, slug, team, tag, title, body, sig)
        values (new.espn_id, new.slug, tm, gtag, '❌ Gol iptal edildi', gbody, 'iptalneden:' || side || ':' || oh || '-' || oa);
        perform public.push_var_step(new.espn_id);
      end if;
    end if;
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
