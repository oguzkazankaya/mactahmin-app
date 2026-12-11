-- v60: takım tribünleri için tekrar mesaj sınırı (forum_v50.sql'den sonra çalıştırılır; başka bir şey değişmez).
--   Maç forumu birkaç gün sürer, tribün (match_key "tribun|<takım>") hiç kapanmaz: kısa mesajın (ör. "Haydi Cimbom!")
--   "aynı forumda en fazla 5 kez" sınırı tribünde ömür boyu değil, son 24 saatte sayılır. 5 dakikada tekrar yok kuralı ve
--   uzun mesajların 24 saatte bir kuralı aynı.
-- Uygulama: Supabase SQL Editor'da bir kez çalıştırılır.

-- tekrar ve hız denetimi (forum_v50.sql'deki; yalnızca kısa mesajın "forumda en fazla 5 kez" sınırı tribünlerde son 24 saatle)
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
         where c.user_id = new.user_id and c.match_key = new.match_key and public.comment_key(c.body) = k
           and (new.match_key not like 'tribun|%' or c.created_at > now() - interval '24 hours')) >= 5 then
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
