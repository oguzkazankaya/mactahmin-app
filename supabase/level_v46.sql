-- Santra Live: üyelik seviyeleri (v46)
-- Supabase > SQL Editor > New query: bu dosyanın tamamını yapıştırıp "Run" deyin.
--
-- Puan (uygulama data/Levels.kt ve site core.js M.levels ile aynı):
--   yorum / yanıt saatte 1 puan (bir saat içinde kaç yorum yazılırsa yazılsın),
--   yorumlarına başka üyelerden gelen her beğeni 1 puan;
--   şikâyetle gizlenen yorumlar ve onların beğenileri sayılmaz, kendi yorumunu beğenmek sayılmaz.
-- Seviye puandan uygulamada / sitede hesaplanır (eşikler katlanarak: her adım bir öncekinden %5 fazla;
-- 100. seviye 28.482 puan; en yüksek seviye 200, uygulamada); seviye sınırı değişince burası değişmez.
-- Yorumlar ve beğeniler zaten herkese açık; bu fonksiyon yalnızca sayılarını verir (e-posta vb. yok).

create index if not exists comments_user_created on public.comments (user_id, created_at);

create or replace function public.member_stats(uids uuid[])
returns table (user_id uuid, comments int, likes int, points int, since timestamptz)
language sql stable security definer set search_path = '' as $$
  with u as (
    select distinct x as id from unnest(uids[1:200]) as x where x is not null
  ),
  per_hour as (
    select c.user_id, date_trunc('hour', c.created_at) as h, count(*) as n
    from public.comments c join u on u.id = c.user_id
    where not c.hidden
    group by c.user_id, h
  ),
  cm as (
    select p.user_id, sum(p.n)::int as total, count(*)::int as counted
    from per_hour p group by p.user_id
  ),
  lk as (
    select c.user_id, count(*)::int as n
    from public.comments c
    join u on u.id = c.user_id
    join public.comment_likes l on l.comment_id = c.id
    where not c.hidden and l.user_id <> c.user_id
    group by c.user_id
  )
  select pr.id, coalesce(cm.total, 0), coalesce(lk.n, 0),
         coalesce(cm.counted, 0) + coalesce(lk.n, 0), pr.created_at
  from public.profiles pr
  join u on u.id = pr.id
  left join cm on cm.user_id = pr.id
  left join lk on lk.user_id = pr.id;
$$;
revoke all on function public.member_stats(uuid[]) from public;
grant execute on function public.member_stats(uuid[]) to anon, authenticated;
