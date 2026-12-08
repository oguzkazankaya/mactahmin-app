-- v50 (TASLAK, henüz uygulanmadı): yöneticilerin ad çerçeveleri (kullanıcı kararı). forum_v49.sql'den sonra çalıştırılır.
--   - Supervisor'ın ve yöneticilerin adı forumda ve üye kartında renkli çerçeve (rozet) içinde görünür:
--     Supervisor'da taç, yöneticide kalkan simgesi (uygulama ui/LevelViews.kt NameFrames, site core.js M.FRAMES).
--   - Çerçeveyi yalnızca Supervisor seçer (yönetim paneli → üye kartı ⋮ → Ad çerçevesi), kendisininki dahil.
--   - Seçilmemişse Supervisor "kizil", yönetici "safir". Yöneticiliği kalkan üyenin çerçevesi görünmez.

alter table public.profiles add column if not exists name_frame text;
alter table public.profiles drop constraint if exists profiles_name_frame_check;
alter table public.profiles add constraint profiles_name_frame_check
  check (name_frame is null or name_frame in ('kizil', 'altin', 'zumrut', 'safir', 'ametist', 'gul', 'platin', 'gece'));

-- görünen çerçeve: yalnızca Supervisor ve yöneticilerde
create or replace function public.staff_frame(sup boolean, adm boolean, f text) returns text
language sql immutable set search_path = '' as $$
  select case when sup then coalesce(f, 'kizil') when adm then coalesce(f, 'safir') end;
$$;

-- çerçeveyi yalnızca Supervisor değiştirir; f null ise varsayılana döner
create or replace function public.admin_set_frame(uid uuid, f text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  if not exists (select 1 from public.profiles p where p.id = uid and (p.is_admin or p.is_supervisor)) then
    raise exception 'not_staff';
  end if;
  update public.profiles set name_frame = nullif(f, '') where id = uid;
end; $$;
revoke all on function public.admin_set_frame(uuid, text) from public;
grant execute on function public.admin_set_frame(uuid, text) to authenticated;

-- seviye sayıları + fotoğraf + Supervisor mı + ad çerçevesi (dönüş tipi değiştiği için önce silinir)
drop function if exists public.member_stats(uuid[]);
create or replace function public.member_stats(uids uuid[])
returns table (user_id uuid, comments int, likes int, points int, since timestamptz, avatar text, supervisor boolean, frame text)
language sql stable security definer set search_path = '' as $$
  with u as (select distinct x as id from unnest(uids[1:200]) as x where x is not null),
  per_hour as (select c.user_id, date_trunc('hour', c.created_at) as h, count(*) as n
    from public.comments c join u on u.id = c.user_id where not c.hidden group by c.user_id, h),
  cm as (select p.user_id, sum(p.n)::int as total, count(*)::int as counted from per_hour p group by p.user_id),
  lk as (select c.user_id, count(*)::int as n from public.comments c join u on u.id = c.user_id
    join public.comment_likes l on l.comment_id = c.id where not c.hidden and l.user_id <> c.user_id group by c.user_id)
  select pr.id, coalesce(cm.total, 0), coalesce(lk.n, 0), coalesce(cm.counted, 0) + coalesce(lk.n, 0), pr.created_at, pr.avatar,
         pr.is_supervisor, public.staff_frame(pr.is_supervisor, pr.is_admin, pr.name_frame)
  from public.profiles pr join u on u.id = pr.id left join cm on cm.user_id = pr.id left join lk on lk.user_id = pr.id;
$$;
revoke all on function public.member_stats(uuid[]) from public;
grant execute on function public.member_stats(uuid[]) to anon, authenticated;

-- üyeler listesi: ad çerçevesi sütunu
drop function if exists public.admin_members();
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               is_admin boolean, comment_count bigint, banned_until timestamptz, ban_reason text, last_sign_in timestamptz,
               delete_scheduled_for timestamptz, is_supervisor boolean, name_frame text)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, u.email::text, p.created_at, u.email_confirmed_at is not null, p.is_admin or p.is_supervisor,
         (select count(*) from public.comments c where c.user_id = p.id),
         case when p.banned_until > now() then p.banned_until end, p.ban_reason, u.last_sign_in_at, p.delete_scheduled_for,
         p.is_supervisor, public.staff_frame(p.is_supervisor, p.is_admin, p.name_frame)
  from public.profiles p join auth.users u on u.id = p.id
  where public.is_admin()
  order by p.is_supervisor desc, p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;
