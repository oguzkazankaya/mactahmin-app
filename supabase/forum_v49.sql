-- v49: yeni yorum sınırları (kullanıcı kararları). admin_v48.sql'den sonra çalıştırılır.

-- ================================================================ yorum sınırları (forum_v47.sql'dekilerin yerine)
-- Kullanıcı kararları:
--   - Hız: 15 saniyede 3. yorumda uyarı, 4. yorum yayınlanmaz ve yazma molası başlar (10 dakika kuralı yok).
--     Bunun için yorumlar arası en az bekleme 5 saniyeden 2 saniyeye iner (yalnızca çift dokunmaya karşı).
--   - Aynı mesaj (büyük / küçük harf, boşluk, noktalama ve harf uzatma yok sayılır) yayınlanmaz:
--       uzun mesaj (20 harften uzun): 24 saat içinde, hangi maç forumu olursa olsun, ikinci kez;
--       kısa mesaj: aynı maç forumunda 5 dakika içinde ya da o forumda 5 kez yazıldıysa.
--     Son moladan sonra 24 saat içinde 3 kez engellenen tekrar da yazma molası başlatır.
--   - Mola süreleri: 5 dakika → 30 dakika → 3 saat → 24 saat (sonrası hep 24 saat).
--     Pazartesi sıfırlaması yerine: son molanın bitişinden her 7 gün geçtikçe bir basamak düşer.
--   - Reddedilen yorumda hata verilmez (verilirse mola kaydı da geri alınırdı): yorum sessizce kaydedilmez,
--     uygulama / site yorumdan sonra my_comment_status ile sebebini (rejected) ve bir sonraki molanın süresini (next) öğrenir.

create index if not exists comments_user_time on public.comments (user_id, created_at desc);

-- reddedilen yorumlar (yalnızca sunucu okur; 2 günden eskiler siliniyor)
create table if not exists public.comment_rejects (
  id bigserial primary key,
  user_id uuid not null references auth.users (id) on delete cascade,
  kind text not null check (kind in ('flood', 'repeat')),
  created_at timestamptz not null default now(),
  seen boolean not null default false
);
create index if not exists comment_rejects_user on public.comment_rejects (user_id, created_at desc);
alter table public.comment_rejects enable row level security;
revoke all on public.comment_rejects from anon, authenticated;

-- karşılaştırma anahtarı: noktalama atılır (forum_norm "!" / "@" gibi işaretleri harfe çevirdiği için önce),
-- sonra forum_norm (küçük harf, Türkçe harfler, harf uzatma) ve yalnızca harf / rakam; yalnızca emoji ise boşluksuz hâli
create or replace function public.comment_key(t text) returns text
language sql immutable set search_path = '' as $$
  select coalesce(nullif(regexp_replace(public.forum_norm(regexp_replace(coalesce(t, ''), '[!?.,;:''"()\[\]{}<>*_~`^+=/\\|@#$%&-]+', '', 'g')),
                                        '[^a-z0-9]+', '', 'g'), ''),
                  lower(regexp_replace(coalesce(t, ''), '\s+', '', 'g')));
$$;

create or replace function public.comment_timeout_len(n int) returns interval
language sql immutable set search_path = '' as $$
  select case when n <= 1 then interval '5 minutes' when n = 2 then interval '30 minutes'
              when n = 3 then interval '3 hours' else interval '24 hours' end;
$$;

-- üyenin şimdiki ceza basamağı: son mola, bitişinden sonra her 7 günde bir basamak düşer
create or replace function public.comment_level(uid uuid) returns int
language sql stable security definer set search_path = '' as $$
  select coalesce((select greatest(0, t.strikes - floor(greatest(0, extract(epoch from now() - t.until)) / 604800)::int)
                   from public.comment_timeouts t where t.user_id = uid), 0);
$$;
revoke all on function public.comment_level(uuid) from public, anon, authenticated;

create or replace function public.comment_timeout_start(uid uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare n int := public.comment_level(uid) + 1;
begin
  insert into public.comment_timeouts as t (user_id, week, strikes, until)
    values (uid, current_date, n, now() + public.comment_timeout_len(n))
    on conflict (user_id) do update set week = excluded.week, strikes = excluded.strikes, until = excluded.until;
end; $$;
revoke all on function public.comment_timeout_start(uuid) from public, anon, authenticated;

-- son 15 saniyedeki (son moladan sonraki) yorum sayısı
drop function if exists public.comment_burst(uuid);
create or replace function public.comment_burst(uid uuid) returns int
language sql stable security definer set search_path = '' as $$
  select count(*)::int
  from public.comments c
  where c.user_id = uid and c.created_at > now() - interval '15 seconds'
    and c.created_at > coalesce((select t.until from public.comment_timeouts t where t.user_id = uid), '-infinity');
$$;
revoke all on function public.comment_burst(uuid) from public, anon, authenticated;

-- yorumlar arası en az 2 saniye (admin_v4.sql'deki 5 saniye yerine; gerisi aynı)
create or replace function public.comments_before_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
declare par record;
begin
  new.user_id := auth.uid();
  new.created_at := now();
  new.hidden := false;
  select p.username into new.username from public.profiles p where p.id = new.user_id;
  if new.username is null then
    raise exception 'profile_missing';
  end if;
  if public.is_banned(new.user_id) then
    raise exception 'banned';
  end if;
  if exists (select 1 from public.comments c
             where c.user_id = new.user_id and c.created_at > now() - interval '2 seconds') then
    raise exception 'too_fast';
  end if;
  if new.parent_id is not null then
    select c.match_key, c.parent_id into par from public.comments c where c.id = new.parent_id;
    if par.match_key is null or par.match_key <> new.match_key then
      raise exception 'bad_parent';
    end if;
    if par.parent_id is not null then
      new.parent_id := par.parent_id;
    end if;
  end if;
  return new;
end; $$;

-- küfür ve bağlantı süzgeci (push_v31.sql'deki; eski "10 dakikada aynı yorum" kuralı comments_spam_guard'a taşındı)
create or replace function public.comments_filter() returns trigger
language plpgsql security definer set search_path = '' as $$
declare b text := coalesce(new.body, '');
begin
  if public.forum_profane(b) then
    raise exception 'profanity';
  end if;
  if regexp_replace(lower(b), 'https?://(www\.)?santralive\.com\S*|(www\.)?santralive\.com\S*', '', 'g')
       ~ '(https?://|www\.|t\.me/|bit\.ly|wa\.me/|[a-z0-9-]{2,}\.(com|net|org|xyz|io|me|tv|bet|live|site|online|club|top|info|link|app|co)(/|\s|$))' then
    raise exception 'no_links';
  end if;
  return new;
end; $$;

-- tekrar ve hız denetimi (tetikleyiciler ad sırasıyla: comments_before_insert, comments_cooldown, comments_filter, sonra bu)
create or replace function public.comments_spam_guard() returns trigger
language plpgsql security definer set search_path = '' as $$
declare k text := public.comment_key(new.body); since timestamptz; why text;
begin
  since := coalesce((select t.until from public.comment_timeouts t where t.user_id = new.user_id), '-infinity');
  if length(k) > 20 then
    if exists (select 1 from public.comments c
               where c.user_id = new.user_id and c.created_at > now() - interval '24 hours' and public.comment_key(c.body) = k) then
      why := 'repeat';
    end if;
  elsif exists (select 1 from public.comments c
                where c.user_id = new.user_id and c.match_key = new.match_key
                  and c.created_at > now() - interval '5 minutes' and public.comment_key(c.body) = k)
     or (select count(*) from public.comments c
         where c.user_id = new.user_id and c.match_key = new.match_key and public.comment_key(c.body) = k) >= 5 then
    why := 'repeat';
  end if;
  if why is null and public.comment_burst(new.user_id) >= 3 then
    why := 'flood';
  end if;
  if why is null then
    return new;
  end if;
  delete from public.comment_rejects r where r.user_id = new.user_id and r.created_at < now() - interval '2 days';
  insert into public.comment_rejects (user_id, kind) values (new.user_id, why);
  if why = 'flood'
     or (select count(*) from public.comment_rejects r
         where r.user_id = new.user_id and r.kind = 'repeat' and r.created_at > now() - interval '24 hours' and r.created_at > since) >= 3 then
    perform public.comment_timeout_start(new.user_id);
  end if;
  return null; -- yorum kaydedilmez
end; $$;
drop trigger if exists comments_spam_guard on public.comments;
create trigger comments_spam_guard before insert on public.comments
  for each row execute function public.comments_spam_guard();

-- eski "kaydedildikten sonra mola" tetikleyicisi artık yok (mola yukarıda, yorum kaydedilmeden başlıyor)
drop trigger if exists comments_spam_check on public.comments;
drop function if exists public.comments_spam_check();

-- Uygulama / site yorumdan sonra sorar:
--   until: mola bitişi ya da null; warn: "yavaşla" uyarısı; rejected: son gönderilen yorum neden yayınlanmadı ('flood' / 'repeat' / null);
--   next: bir sonraki molanın süresi (dakika)
create or replace function public.my_comment_status() returns json
language plpgsql security definer set search_path = '' as $$
declare uid uuid := auth.uid(); u timestamptz; rj text; nx int;
begin
  if uid is null then return json_build_object('until', null, 'warn', false); end if;
  rj := (select r.kind from public.comment_rejects r
         where r.user_id = uid and not r.seen and r.created_at > now() - interval '1 minute' order by r.id desc limit 1);
  update public.comment_rejects r set seen = true where r.user_id = uid and not r.seen;
  u := (select t.until from public.comment_timeouts t where t.user_id = uid);
  nx := (extract(epoch from public.comment_timeout_len(public.comment_level(uid) + 1)) / 60)::int;
  if u is not null and u > now() then
    return json_build_object('until', u, 'warn', false, 'rejected', rj, 'next', nx);
  end if;
  return json_build_object('until', null, 'warn', public.comment_burst(uid) >= 3, 'rejected', rj, 'next', nx);
end; $$;
revoke all on function public.my_comment_status() from public, anon;
grant execute on function public.my_comment_status() to authenticated;
