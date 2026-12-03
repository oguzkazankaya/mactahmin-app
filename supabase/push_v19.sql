-- v19: inceleme düzeltmeleri
--  * gol / iptal her taraf için ayrı izlenir; skor düşüşü bir sonraki turda da sürerse "gol iptal" bildirilir
--    (ESPN'in anlık eski yanıtı sahte "iptal + gol" çifti üretmesin)
--  * VAR ile geri alınan kart takımın sonraki kartını gizlemez
--  * gönderilemeyen bildirimler (FCM 429/5xx, ağ hatası) kaybolmaz: push_requeue ile 3 kereye kadar yeniden denenir
--  * kullanıcı başına en fazla 5 cihaz anahtarı; tabloya doğrudan ekleme kapalı (yalnızca register_push_token)
--  * iptal sebebi okuyucusu bozuk ESPN değerinde takılmaz
--  * my_ban() herkese açık değil

-- güvenli dönüşümler (bozuk değer hata yerine null)
create or replace function public.int_or_null(v text) returns int
language sql immutable set search_path = '' as $$
  select case when v ~ '^\s*-?[0-9]+(\.[0-9]+)?\s*$' then round(v::numeric)::int end;
$$;
create or replace function public.ts_or_null(v text) returns timestamptz
language plpgsql immutable set search_path = '' as $$
begin
  return v::timestamptz;
exception when others then
  return null;
end; $$;
revoke all on function public.int_or_null(text) from public, anon, authenticated;
revoke all on function public.ts_or_null(text) from public, anon, authenticated;

-- cihaz anahtarları
revoke insert, update on public.push_tokens from authenticated, anon;
create or replace function public.register_push_token(t text, platform text default 'android') returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  if char_length(t) not between 20 and 4096 then raise exception 'bad_token'; end if;
  insert into public.push_tokens (token, user_id, platform, updated_at) values (t, auth.uid(), coalesce(platform, 'android'), now())
  on conflict (token) do update set user_id = auth.uid(), platform = excluded.platform, updated_at = now();
  -- kullanıcı başına en fazla 5 cihaz (en eski kullanılanlar düşer): bir hesap sahte anahtarlarla gönderimi boğamasın
  delete from public.push_tokens p
   where p.user_id = auth.uid()
     and p.token not in (select q.token from public.push_tokens q where q.user_id = auth.uid() order by q.updated_at desc limit 5);
end; $$;
revoke all on function public.register_push_token(text, text) from public, anon;
grant execute on function public.register_push_token(text, text) to authenticated;

-- yeniden denenecek bildirimler (cihaz başına)
create table if not exists public.push_retry (
  id bigserial primary key,
  token text not null,
  title text not null,
  body text not null,
  match_key text,
  tag text,
  silent boolean not null default false,
  tries int not null default 1,
  not_before timestamptz not null default now() + interval '20 seconds',
  created_at timestamptz not null default now()
);
alter table public.push_retry enable row level security;
revoke all on table public.push_retry from public, anon, authenticated;
revoke all on sequence public.push_retry_id_seq from public, anon, authenticated;

-- gönderilemeyenler kuyruğa geri (en fazla 3 deneme); rows: [{token,title,body,match_key,tag,silent,tries}]
create or replace function public.push_requeue(rows jsonb) returns void
language sql security definer set search_path = '' as $$
  insert into public.push_retry (token, title, body, match_key, tag, silent, tries, not_before)
  select r->>'token', coalesce(r->>'title', ''), coalesce(r->>'body', ''), r->>'match_key', nullif(r->>'tag', ''),
         coalesce((r->>'silent')::boolean, false), coalesce(public.int_or_null(r->>'tries'), 0) + 1,
         now() + (interval '20 seconds' * (coalesce(public.int_or_null(r->>'tries'), 0) + 1))
    from jsonb_array_elements(coalesce(rows, '[]'::jsonb)) r
   where coalesce(public.int_or_null(r->>'tries'), 0) < 3 and coalesce(r->>'token', '') <> '';
$$;
revoke all on function public.push_requeue(jsonb) from public, anon, authenticated;
grant execute on function public.push_requeue(jsonb) to service_role;

drop function if exists public.push_take(int);
create function public.push_take(n int default 200)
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
  )
  select * from (
    select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id
     order by t.id, pt.token, f.created_at desc
  ) a
  union all
  -- yeniden deneme: kimlik negatif (kuyruktaki bildirimlerle karışmasın)
  select -r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries from retried r;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;

-- bekleyen (gönderilemeyen ya da yeniden denenecek) bildirim varsa gönderim fonksiyonunu dürt (en fazla 20 sn'de bir)
create or replace function public.push_kick() returns void
language plpgsql security definer set search_path = '' as $$
begin
  update public.push_state set last_kick = now() where id = 1 and last_kick < now() - interval '20 seconds';
  if not found then return; end if;
  delete from public.push_outbox o where o.created_at < now() - interval '15 minutes';
  if exists (select 1 from public.push_outbox o where o.created_at < now() - interval '20 seconds')
     or exists (select 1 from public.push_retry r where r.not_before <= now()) then
    perform net.http_post(
      url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/favori-bildirim',
      body := '{}'::jsonb,
      headers := jsonb_build_object('Content-Type', 'application/json'),
      timeout_milliseconds := 20000);
  end if;
exception when others then
  return;
end; $$;
revoke all on function public.push_kick() from public, anon, authenticated;

-- ESPN summary yanıtından iptal sebebi. Bulunamazsa satır dönmez.
create or replace function public.var_reason(body jsonb, team text, since timestamptz, espn text)
returns table (anchor int, title text, detail text)
language plpgsql stable set search_path = '' as $$
declare a record; r record;
begin
  -- iptal edilen gol: takımın son "VAR ile iptal" kaydı (daha önce kullanılmamış ve yeni olan)
  select public.int_or_null(x->'play'->'clock'->>'value') as clk, n
    into a
    from jsonb_array_elements(coalesce(body->'commentary', '[]'::jsonb)) with ordinality as t(x, n)
   where x->'play'->'team'->>'displayName' = team
     and (x->'play'->'type'->>'type' = 'deleted-after-review' or x->>'text' like 'VAR Decision: No Goal%')
     and coalesce(public.ts_or_null(x->'play'->>'wallclock'), now()) > since - interval '10 minutes'
     and not exists (select 1 from public.push_sent s where s.espn_id = espn and s.sig like 'varok:%'
                      and split_part(s.sig, ':', 2) ~ '^-?[0-9]+$' and abs(split_part(s.sig, ':', 2)::int - public.int_or_null(x->'play'->'clock'->>'value')) <= 150)
   order by (x->'play'->'type'->>'type' = 'deleted-after-review') desc, n desc
   limit 1;
  if a is null or a.clk is null then return; end if;

  -- sebep: aynı takımın ±150 sn içindeki ofsayt / elle oynama / faul satırı (zamanca en yakını)
  select x->>'text' as txt into r
    from jsonb_array_elements(body->'commentary') with ordinality as t(x, n)
   where x->'play'->'team'->>'displayName' = team
     and abs(public.int_or_null(x->'play'->'clock'->>'value') - a.clk) <= 150
     and (x->>'text' like 'Offside, %' or x->>'text' like 'Handball by %' or x->>'text' like 'Foul by %' or x->>'text' like 'Dangerous play by %')
   order by abs(public.int_or_null(x->'play'->'clock'->>'value') - a.clk), abs(n - a.n)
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

create or replace function public.live_events_push() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  score text; teams text; sent boolean := false; ev record; who text; nh int; na int; oh int; oa int;
  valid boolean; side boolean; gn int; tm text; gev jsonb; gbody text; gtag text; gtitle text; nn int; oo int; pr record;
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

  -- gol / iptal: her taraf ayrı izlenir (1-0 → 0-1 gibi toplamı değişmeyen değişimler de görülür).
  -- Gövde: dakika + golü atan takım (oyuncu biliniyorsa oyuncu da). Oyuncu bilgisi ESPN'e sonradan gelirse aynı
  -- bildirim sessizce güncellenir (etiket: gol:<maç>:<taraf>:<takımın kaçıncı golü>).
  nh := coalesce(substring(new.home_score from '^[0-9]+$')::int, 0); na := coalesce(substring(new.away_score from '^[0-9]+$')::int, 0);
  oh := coalesce(substring(old.home_score from '^[0-9]+$')::int, 0); oa := coalesce(substring(old.away_score from '^[0-9]+$')::int, 0);
  valid := coalesce(new.home_score, '') ~ '^[0-9]+$' and coalesce(new.away_score, '') ~ '^[0-9]+$'
       and coalesce(old.home_score, '') ~ '^[0-9]+$' and coalesce(old.away_score, '') ~ '^[0-9]+$';
  -- skor boş geldiyse (ESPN'in anlık eksik yanıtı) gol / iptal değerlendirilmez: 0 sayılırsa yanlış iptal ve gol bildirilirdi
  if valid and new.state in ('in', 'post') then
    foreach side in array array[true, false] loop
      nn := case when side then nh else na end;
      oo := case when side then oh else oa end;
      tm := case when side then new.home_name else new.away_name end;
      if nn > oo then
        -- bu tarafın bekleyen iptali geçersiz (skor geri geldi); önceki iptal kayıtları da temizlenir
        -- (aynı gol yeniden iptal edilirse yine bildirilsin)
        delete from public.push_sent s where s.espn_id = new.espn_id
           and (s.sig like 'iptalbekle:' || side || ':%' or s.sig like 'iptal:' || side || ':%' or s.sig like 'iptalneden:' || side || ':%');
        gn := nn;
        -- takımın gn. gol olayı (ESPN olayları sırayla verir; henüz gelmemiş olabilir)
        select x into gev from jsonb_array_elements(coalesce(new.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset gn - 1 limit 1;
        gbody := public.goal_text(gev, coalesce(gev->>'m', nullif(new.clock, '')), tm);
        gtag := 'gol:' || new.espn_id || ':' || side || ':' || gn;
        gtitle := '⚽ GOL! ' || score;
        if public.push_enqueue(new.espn_id, 'skor:' || side || ':' || gn, gtitle, gbody, gtag, false) then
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
      elsif nn < oo and new.state = 'in' then
        -- skor düştü: ESPN'in anlık eski yanıtı da olabilir; bir sonraki turda hâlâ düşükse "gol iptal" bildirilir.
        -- iptal edilen gol (eski olaylardaki o takımın oo. golü) şimdiden saklanır
        select x into gev from jsonb_array_elements(coalesce(old.events, '[]'::jsonb)) with ordinality as t(x, n)
         where x->>'k' in ('gol', 'pen', 'kk') and (x->>'h')::boolean = side order by n offset oo - 1 limit 1;
        insert into public.push_sent (espn_id, sig, info)
        values (new.espn_id, 'iptalbekle:' || side || ':' || oo, coalesce(public.goal_text(gev, gev->>'m', tm), ''))
        on conflict do nothing;
      end if;
    end loop;
  end if;

  -- bekleyen iptaller: skor geri geldiyse unutulur; en az 8 sn (bir sonraki tur) sonra hâlâ düşükse bildirilir
  if valid then
    for pr in select s.sig, s.info, s.created_at from public.push_sent s
               where s.espn_id = new.espn_id and s.sig like 'iptalbekle:%' loop
      side := split_part(pr.sig, ':', 2)::boolean;
      oo := split_part(pr.sig, ':', 3)::int;
      nn := case when side then nh else na end;
      tm := case when side then new.home_name else new.away_name end;
      if nn >= oo then
        delete from public.push_sent s where s.espn_id = new.espn_id and s.sig = pr.sig;
      elsif pr.created_at <= now() - interval '8 seconds' then
        delete from public.push_sent s where s.espn_id = new.espn_id and s.sig = pr.sig;
        gbody := concat_ws(' · ', nullif(pr.info, ''), score);
        gtag := 'iptal:' || new.espn_id || ':' || side || ':' || oo;
        if public.push_enqueue(new.espn_id, 'iptal:' || side || ':' || oo, '❌ Gol iptal edildi', gbody, gtag, false) then
          sent := true;
          -- sebebi ESPN anlatımından sonradan eklenecek
          if new.slug is not null and tm is not null then
            insert into public.push_var (espn_id, slug, team, tag, title, body, sig)
            values (new.espn_id, new.slug, tm, gtag, '❌ Gol iptal edildi', gbody, 'iptalneden:' || side || ':' || oo);
            perform public.push_var_step(new.espn_id);
          end if;
        end if;
        -- iptal edilen golün kayıtları silinir: aynı sıradaki gol gerçekten atılırsa yeniden bildirilsin
        delete from public.push_sent s
         where s.espn_id = new.espn_id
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
    -- VAR ile geri alınan kart: sayaç düştüyse üstündeki kayıtlar silinir (takımın sonraki kartı da bildirilsin).
    -- Olay listesi tümden gelmediyse (null: ESPN'in eksik yanıtı) silinmez, yoksa kartlar ikinci kez bildirilirdi.
    if ev.cnt_new < ev.cnt_old and new.events is not null then
      delete from public.push_sent s
       where s.espn_id = new.espn_id and s.sig like ev.k || ':' || ev.h || ':%'
         and split_part(s.sig, ':', 3) ~ '^[0-9]+$' and split_part(s.sig, ':', 3)::int > ev.cnt_new;
    end if;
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

revoke all on function public.my_ban() from public, anon;
grant execute on function public.my_ban() to authenticated;
