-- v31: çok kullanıcıya hazırlık
--  1. Canlı skor: telefon ve site her 10 saniyede bütün listeyi değil, yalnızca değişen maçları ister
--     (live_fx.changed_at: satırın içeriği gerçekten değiştiğinde güncellenir; updated_at ise sunucunun son yoklamasıdır).
--  2. Bildirimler: yeni uygulama sürümleri favori maçların FCM konusuna (m_<maç kimliği>) abone olur;
--     o cihazlara maç başına tek "konu" mesajı gider (binlerce cihaz tek istek). Eski sürümler eskisi gibi tek tek alır.
--     ÖNCE favori-bildirim fonksiyonunun yeni sürümünü dağıt, SONRA bu dosyayı çalıştır.
--  3. Forum: küfür ve bağlantı (reklam) süzgeci, aynı yorumu tekrar tekrar gönderme engeli.

-- 1. canlı skor: değişiklik zamanı -------------------------------------------------------------------
alter table public.live_fx add column if not exists changed_at timestamptz not null default now();
create index if not exists live_fx_changed on public.live_fx (day, changed_at);

create or replace function public.live_fx_changed() returns trigger
language plpgsql set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    new.changed_at := now();
  elsif (new.state, new.status, new.elapsed, new.extra, new.home_id, new.away_id, new.home_name, new.away_name,
         new.home_score, new.away_score, new.ht_home, new.ht_away, new.pen_home, new.pen_away, new.kickoff,
         new.events, new.home_stats, new.away_stats, new.lineups, new.ended_at, new.comp, new.day)
        is distinct from
        (old.state, old.status, old.elapsed, old.extra, old.home_id, old.away_id, old.home_name, old.away_name,
         old.home_score, old.away_score, old.ht_home, old.ht_away, old.pen_home, old.pen_away, old.kickoff,
         old.events, old.home_stats, old.away_stats, old.lineups, old.ended_at, old.comp, old.day) then
    new.changed_at := now();
  else
    new.changed_at := old.changed_at;
  end if;
  return new;
end; $$;
drop trigger if exists live_fx_changed on public.live_fx;
create trigger live_fx_changed before insert or update on public.live_fx
  for each row execute function public.live_fx_changed();

-- görünüm yeni sütunu da içersin (f.* görünüm kurulurken sabitlenir)
drop view if exists public.live_fx_v;
create view public.live_fx_v with (security_invoker = true) as
  select f.*, extract(epoch from (now() - f.updated_at))::int as age_s from public.live_fx f;
grant select on public.live_fx_v to anon, authenticated;

-- 2. bildirimler: konu aboneliği ------------------------------------------------------------------------
alter table public.push_tokens add column if not exists topics boolean not null default false;

-- uygulama, favori maçlarının konularına abone olunca bu cihazı "konudan alır" diye işaretler
create or replace function public.set_push_topics(t text, enabled boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  update public.push_tokens p set topics = coalesce(enabled, false) where p.token = t and p.user_id = auth.uid();
end; $$;
revoke all on function public.set_push_topics(text, boolean) from public, anon;
grant execute on function public.set_push_topics(text, boolean) to authenticated;

-- Konu mesajı, token sütununda 'topic:<konu>' olarak döner (dönüş biçimi ve yeniden deneme tablosu değişmez).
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
  )
  select * from (
    -- eski sürümler: cihaz başına
    select distinct on (t.id, pt.token) t.id, pt.token, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and not pt.topics
     order by t.id, pt.token, f.created_at desc
  ) a
  union all
  select * from (
    -- yeni sürümler: maç başına tek konu mesajı (en az bir konu cihazı bu maçı izliyorsa)
    select distinct on (t.id) t.id, 'topic:m_' || t.espn_id, t.title, t.body, f.match_key, t.tag, t.silent, 0 as tries
      from taken t
      join public.favorites f on f.espn_id = t.espn_id
      join public.push_tokens pt on pt.user_id = f.user_id and pt.topics
     where t.espn_id ~ '^[A-Za-z0-9_-]{1,60}$'
     order by t.id, f.created_at desc
  ) b
  union all
  -- yeniden deneme: kimlik negatif (kuyruktaki bildirimlerle karışmasın)
  select -r.id, r.token, r.title, r.body, r.match_key, r.tag, r.silent, r.tries from retried r;
end; $$;
revoke all on function public.push_take(int) from public, anon, authenticated;
grant execute on function public.push_take(int) to service_role;

-- 3. forum süzgeci --------------------------------------------------------------------------------------
-- Yazı küçük harfe çevrilir, Türkçe harfler ve rakamla yazılan harfler (0→o, 1→i, 3→e, 4→a, 5→s, @→a, $→s)
-- sadeleştirilir ("İ" küçülünce kalan nokta işareti atılır), tekrar eden harfler teke indirilir; sonra kelime kökleri aranır.
create or replace function public.forum_norm(t text) returns text
language sql immutable set search_path = '' as $$
  select regexp_replace(
           translate(replace(lower(coalesce(t, '')), U&'\0307', ''), 'çğıöşüâîû0134@$5!|', 'cgiosuaiuoieaassii'),
           '([a-z])\1+', '\1', 'g');
$$;

create or replace function public.forum_profane(t text) returns boolean
language sql immutable set search_path = '' as $$
  select public.forum_norm(t) ~ (
    -- yalnızca tek başına kelime olarak
    '(^|[^a-z])(amk|amq|aq|mk|oc|sktr|skm|pic|got|yarak|tasak|siker|sikim|sikik)([^a-z]|$)'
    -- kökler (ekleriyle birlikte: "siktirgit", "orospuçocuğu" ...)
    || '|(^|[^a-z])(amina|amini|amcik|orospu|orspu|siktir|sikerim|sikeyim|sikis|yarag|dalyarak|piclik|gotver|ibne|'
    || 'pezevenk|gavat|kahpe|kaltak|surtuk|yavsak|pust)'
  );
$$;

create or replace function public.comments_filter() returns trigger
language plpgsql security definer set search_path = '' as $$
declare b text := coalesce(new.body, '');
begin
  if public.forum_profane(b) then
    raise exception 'profanity';
  end if;
  -- bağlantı yasak (reklam / üye toplama); santralive.com bağlantıları serbest
  if regexp_replace(lower(b), 'https?://(www\.)?santralive\.com\S*|(www\.)?santralive\.com\S*', '', 'g')
       ~ '(https?://|www\.|t\.me/|bit\.ly|wa\.me/|[a-z0-9-]{2,}\.(com|net|org|xyz|io|me|tv|bet|live|site|online|club|top|info|link|app|co)(/|\s|$))' then
    raise exception 'no_links';
  end if;
  -- aynı yorumu 10 dakika içinde tekrar göndermek (spam)
  if exists (select 1 from public.comments c
             where c.user_id = auth.uid() and c.created_at > now() - interval '10 minutes'
               and lower(btrim(c.body)) = lower(btrim(b))) then
    raise exception 'repeat_comment';
  end if;
  return new;
end; $$;
-- tetikleyiciler ad sırasıyla çalışır: comments_before_insert (kimlik, yasak, hız) önce, bu sonra
drop trigger if exists comments_filter on public.comments;
create trigger comments_filter before insert on public.comments
  for each row execute function public.comments_filter();
