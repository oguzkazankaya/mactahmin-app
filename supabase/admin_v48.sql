-- v48: yönetici seviyeleri (kullanıcı kararı): Supervisor > Yönetici > üye.
--   - Supervisor tek hesaptır (şimdiki kullanıcı adı "Supervisor"); her şeye tam yetkilidir.
--   - Yönetici yapma / yöneticiliği alma yalnızca Supervisor'ındır (yönetim panelinde).
--   - Yönetici Supervisor'a ve diğer yöneticilere işlem yapamaz (engel, ad sıfırlama, fotoğraf kaldırma, yorum gizleme / silme);
--     Supervisor yöneticilere de yapabilir (yöneticiyi engellerse yöneticiliği de kalkar). Kimse kendine işlem yapamaz.
-- forum_v47.sql'den sonra çalıştırılır (admin_clear_avatar / admin_reset_username orada tanımlı).

alter table public.profiles add column if not exists is_supervisor boolean not null default false;
-- tek Supervisor
create unique index if not exists profiles_one_supervisor on public.profiles ((true)) where is_supervisor;

-- şimdiki "Supervisor" hesabı (başka Supervisor yoksa)
update public.profiles
   set is_supervisor = true, is_admin = true, banned = false, banned_until = null, ban_reason = null
 where lower(username) = 'supervisor'
   and not exists (select 1 from public.profiles q where q.is_supervisor);

create or replace function public.is_supervisor() returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select p.is_supervisor from public.profiles p where p.id = auth.uid()), false);
$$;
revoke all on function public.is_supervisor() from public;
grant execute on function public.is_supervisor() to anon, authenticated;

-- Supervisor yöneticidir
create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select p.is_admin or p.is_supervisor from public.profiles p where p.id = auth.uid()), false);
$$;
revoke all on function public.is_admin() from public;
grant execute on function public.is_admin() to anon, authenticated;

-- uygulama / site: 'supervisor' | 'admin' | null
create or replace function public.admin_role() returns text
language sql stable security definer set search_path = '' as $$
  select case when p.is_supervisor then 'supervisor' when p.is_admin then 'admin' end
  from public.profiles p where p.id = auth.uid();
$$;
revoke all on function public.admin_role() from public;
grant execute on function public.admin_role() to authenticated;

-- üye yönetici ya da Supervisor mı (iç kullanım)
create or replace function public.is_staff(uid uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select p.is_admin or p.is_supervisor from public.profiles p where p.id = uid), false);
$$;
revoke all on function public.is_staff(uuid) from public;
grant execute on function public.is_staff(uuid) to authenticated;

-- oturumdaki yönetici bu üyeye işlem yapabilir mi: Supervisor herkese (kendisi hariç), yönetici yalnızca üyelere
create or replace function public.admin_can_touch(uid uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select uid is distinct from auth.uid()
     and (public.is_supervisor() or (public.is_admin() and not public.is_staff(uid)));
$$;
revoke all on function public.admin_can_touch(uuid) from public;
grant execute on function public.admin_can_touch(uuid) to authenticated;

-- engelle: until null = engeli kaldır, 'infinity' = kalıcı. Supervisor engellenemez; yöneticiyi yalnızca Supervisor
-- engeller ve engelle birlikte yöneticiliği kalkar.
create or replace function public.admin_set_ban(uid uuid, until timestamptz, reason text default null) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if uid = auth.uid() then raise exception 'self'; end if;
  if (select p.is_supervisor from public.profiles p where p.id = uid) then raise exception 'target_supervisor'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  update public.profiles
     set banned_until = until,
         banned = (until is not null and until > now()),
         ban_reason = case when until is null then null else nullif(btrim(coalesce(reason, '')), '') end,
         is_admin = case when until is not null and until > now() then false else is_admin end
   where id = uid;
end; $$;
revoke all on function public.admin_set_ban(uuid, timestamptz, text) from public;
grant execute on function public.admin_set_ban(uuid, timestamptz, text) to authenticated;

-- yönetici yap / yöneticiliği al: yalnızca Supervisor (kendisine ve Supervisor'a uygulanmaz)
create or replace function public.admin_set_admin(uid uuid, make boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  if uid = auth.uid() then raise exception 'self'; end if;
  if (select p.is_supervisor from public.profiles p where p.id = uid) then raise exception 'target_supervisor'; end if;
  update public.profiles set is_admin = make, banned_until = case when make then null else banned_until end,
         banned = case when make then false else banned end where id = uid;
end; $$;
revoke all on function public.admin_set_admin(uuid, boolean) from public;
grant execute on function public.admin_set_admin(uuid, boolean) to authenticated;

-- uygunsuz fotoğraf / ad (forum_v47.sql): yönetici, yöneticiye ve Supervisor'a uygulayamaz
create or replace function public.admin_clear_avatar(uid uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  update public.profiles set avatar = null, avatar_at = null where id = uid;
end; $$;
revoke all on function public.admin_clear_avatar(uuid) from public;
grant execute on function public.admin_clear_avatar(uuid) to authenticated;

create or replace function public.admin_reset_username(uid uuid) returns text
language plpgsql security definer set search_path = '' as $$
declare n text;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  loop
    n := 'uye' || lpad((floor(random() * 1000000))::int::text, 6, '0');
    exit when not exists (select 1 from public.profiles p where lower(p.username) = n);
  end loop;
  update public.profiles set username = n where id = uid;
  update public.comments set username = n where user_id = uid;
  return n;
end; $$;
revoke all on function public.admin_reset_username(uuid) from public;
grant execute on function public.admin_reset_username(uuid) to authenticated;

-- yorum gizleme / silme: yönetici, yöneticilerin ve Supervisor'ın yorumlarına dokunamaz (Supervisor dokunur)
drop policy if exists "üyeler kendi yorumunu siler" on public.comments;
create policy "üyeler kendi yorumunu siler" on public.comments for delete to authenticated
  using (user_id = auth.uid() or (public.is_admin() and (public.is_supervisor() or not public.is_staff(user_id))));
drop policy if exists "yönetici yorum gizler" on public.comments;
create policy "yönetici yorum gizler" on public.comments for update to authenticated
  using (public.is_admin() and (public.is_supervisor() or not public.is_staff(user_id)))
  with check (public.is_admin());

-- üyeler listesi: Supervisor sütunu
drop function if exists public.admin_members();
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               is_admin boolean, comment_count bigint, banned_until timestamptz, ban_reason text, last_sign_in timestamptz,
               delete_scheduled_for timestamptz, is_supervisor boolean)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, u.email::text, p.created_at, u.email_confirmed_at is not null, p.is_admin or p.is_supervisor,
         (select count(*) from public.comments c where c.user_id = p.id),
         case when p.banned_until > now() then p.banned_until end, p.ban_reason, u.last_sign_in_at, p.delete_scheduled_for,
         p.is_supervisor
  from public.profiles p join auth.users u on u.id = p.id
  where public.is_admin()
  order by p.is_supervisor desc, p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;

-- şikâyet listesi: yazar yönetici / Supervisor mı
drop function if exists public.admin_reported_comments();
create or replace function public.admin_reported_comments()
returns table (id bigint, match_key text, user_id uuid, username text, body text, hidden boolean,
               created_at timestamptz, report_count bigint, reasons text[], last_report timestamptz, banned boolean,
               author_admin boolean, author_supervisor boolean)
language sql stable security definer set search_path = '' as $$
  select c.id, c.match_key, c.user_id, c.username, c.body, c.hidden, c.created_at,
         count(r.*), array_agg(distinct r.reason), max(r.created_at), public.is_banned(c.user_id),
         coalesce(p.is_admin or p.is_supervisor, false), coalesce(p.is_supervisor, false)
  from public.comments c
  join public.comment_reports r on r.comment_id = c.id
  left join public.profiles p on p.id = c.user_id
  where public.is_admin()
  group by c.id, p.is_admin, p.is_supervisor
  order by max(r.created_at) desc;
$$;
revoke all on function public.admin_reported_comments() from public;
grant execute on function public.admin_reported_comments() to authenticated;

-- Seviye sayıları + fotoğraf + Supervisor mı (forumda Supervisor'ın adı çerçeveli görünür; dönüş tipi değiştiği için önce silinir)
drop function if exists public.member_stats(uuid[]);
create or replace function public.member_stats(uids uuid[])
returns table (user_id uuid, comments int, likes int, points int, since timestamptz, avatar text, supervisor boolean)
language sql stable security definer set search_path = '' as $$
  with u as (select distinct x as id from unnest(uids[1:200]) as x where x is not null),
  per_hour as (select c.user_id, date_trunc('hour', c.created_at) as h, count(*) as n
    from public.comments c join u on u.id = c.user_id where not c.hidden group by c.user_id, h),
  cm as (select p.user_id, sum(p.n)::int as total, count(*)::int as counted from per_hour p group by p.user_id),
  lk as (select c.user_id, count(*)::int as n from public.comments c join u on u.id = c.user_id
    join public.comment_likes l on l.comment_id = c.id where not c.hidden and l.user_id <> c.user_id group by c.user_id)
  select pr.id, coalesce(cm.total, 0), coalesce(lk.n, 0), coalesce(cm.counted, 0) + coalesce(lk.n, 0), pr.created_at, pr.avatar,
         pr.is_supervisor
  from public.profiles pr join u on u.id = pr.id left join cm on cm.user_id = pr.id left join lk on lk.user_id = pr.id;
$$;
revoke all on function public.member_stats(uuid[]) from public;
grant execute on function public.member_stats(uuid[]) to anon, authenticated;
