-- v50: hız sınırları genişletildi (kullanıcı kararı). forum_v49.sql'den sonra çalıştırılır.
--   Son moladan sonraki yorumlar dört pencerede sayılır; sınırdan bir önceki yorumda uyarı, sınırdaki yorum yayınlanmaz ve mola başlar:
--     15 saniye: 3 uyarı / 4 mola      1 dakika: 7 uyarı / 8 mola
--     10 dakika: 29 uyarı / 30 mola    1 saat: 99 uyarı / 100 mola
--   Tekrar mesaj kuralları, mola süreleri (5 dk → 30 dk → 3 sa → 24 sa) ve 7 günde bir basamak düşmesi forum_v49.sql'deki gibi.

-- pencerelerin en doluluğu: her pencerede (sayı - sınır); 0 ise bir sonraki yorum molaya düşer, -1 ise uyarı sınırında
drop function if exists public.comment_burst(uuid);
create or replace function public.comment_burst(uid uuid) returns int
language sql stable security definer set search_path = '' as $$
  select greatest(
           count(*) filter (where c.created_at > now() - interval '15 seconds') - 4,
           count(*) filter (where c.created_at > now() - interval '1 minute') - 8,
           count(*) filter (where c.created_at > now() - interval '10 minutes') - 30,
           count(*) - 100)::int
  from public.comments c
  where c.user_id = uid and c.created_at > now() - interval '1 hour'
    and c.created_at > coalesce((select t.until from public.comment_timeouts t where t.user_id = uid), '-infinity');
$$;
revoke all on function public.comment_burst(uuid) from public, anon, authenticated;

-- tekrar ve hız denetimi (forum_v49.sql'deki; yalnızca hız koşulu değişti)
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
  -- bu yorumla birlikte bir pencere sınırına ulaşılıyorsa (yorum öncesi sayı = sınır - 1)
  if why is null and public.comment_burst(new.user_id) >= -1 then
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

-- durum: uyarı, yorumdan sonra herhangi bir pencerede sınıra bir yorum kaldıysa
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
  return json_build_object('until', null, 'warn', public.comment_burst(uid) >= -1, 'rejected', rj, 'next', nx);
end; $$;
revoke all on function public.my_comment_status() from public, anon;
grant execute on function public.my_comment_status() to authenticated;
