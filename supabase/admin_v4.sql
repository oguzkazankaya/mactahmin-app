-- v4: süreli / kalıcı engel, yönetici atama (yalnızca yönetici, RPC ile)
alter table public.profiles add column if not exists banned_until timestamptz;
alter table public.profiles add column if not exists ban_reason text;
update public.profiles set banned_until = 'infinity' where banned and banned_until is null;

-- engel durumu artık banned_until ile: süresi dolunca kendiliğinden kalkar
create or replace function public.is_banned(uid uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select p.banned_until > now() from public.profiles p where p.id = uid), false);
$$;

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
             where c.user_id = new.user_id and c.created_at > now() - interval '5 seconds') then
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

-- beğeni ve şikâyet de engelliyken yapılamaz
drop policy if exists "üye kendi beğenisini ekler" on public.comment_likes;
create policy "üye kendi beğenisini ekler" on public.comment_likes for insert to authenticated
  with check (user_id = auth.uid() and not public.is_banned(auth.uid()));
drop policy if exists "üye şikâyet eder" on public.comment_reports;
create policy "üye şikâyet eder" on public.comment_reports for insert to authenticated
  with check (user_id = auth.uid() and not public.is_banned(auth.uid()));

-- profillerde doğrudan güncelleme yok; yönetici işlemleri RPC ile
revoke update on public.profiles from authenticated;
drop policy if exists "yönetici üye engeller" on public.profiles;

-- engelle: until null = engeli kaldır, 'infinity' = kalıcı
create or replace function public.admin_set_ban(uid uuid, until timestamptz, reason text default null) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if uid = auth.uid() then raise exception 'self'; end if;
  if (select p.is_admin from public.profiles p where p.id = uid) then raise exception 'target_admin'; end if;
  update public.profiles
     set banned_until = until,
         banned = (until is not null and until > now()),
         ban_reason = case when until is null then null else nullif(btrim(coalesce(reason, '')), '') end
   where id = uid;
end; $$;
revoke all on function public.admin_set_ban(uuid, timestamptz, text) from public;
grant execute on function public.admin_set_ban(uuid, timestamptz, text) to authenticated;

-- yönetici yap / yöneticiliği al (kendi yöneticiliğini kaldıramaz)
create or replace function public.admin_set_admin(uid uuid, make boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if uid = auth.uid() and not make then raise exception 'self'; end if;
  update public.profiles set is_admin = make, banned_until = case when make then null else banned_until end,
         banned = case when make then false else banned end where id = uid;
end; $$;
revoke all on function public.admin_set_admin(uuid, boolean) from public;
grant execute on function public.admin_set_admin(uuid, boolean) to authenticated;

drop function if exists public.admin_members();
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               is_admin boolean, comment_count bigint, banned_until timestamptz, ban_reason text, last_sign_in timestamptz)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, u.email::text, p.created_at, u.email_confirmed_at is not null, p.is_admin,
         (select count(*) from public.comments c where c.user_id = p.id),
         case when p.banned_until > now() then p.banned_until end, p.ban_reason, u.last_sign_in_at
  from public.profiles p join auth.users u on u.id = p.id
  where public.is_admin()
  order by p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;

drop function if exists public.admin_reported_comments();
create or replace function public.admin_reported_comments()
returns table (id bigint, match_key text, user_id uuid, username text, body text, hidden boolean,
               created_at timestamptz, report_count bigint, reasons text[], last_report timestamptz, banned boolean)
language sql stable security definer set search_path = '' as $$
  select c.id, c.match_key, c.user_id, c.username, c.body, c.hidden, c.created_at,
         count(r.*), array_agg(distinct r.reason), max(r.created_at), public.is_banned(c.user_id)
  from public.comments c
  join public.comment_reports r on r.comment_id = c.id
  where public.is_admin()
  group by c.id
  order by max(r.created_at) desc;
$$;
revoke all on function public.admin_reported_comments() from public;
grant execute on function public.admin_reported_comments() to authenticated;

-- uygulama: engelliysem ne zamana kadar
create or replace function public.my_ban() returns table (banned_until timestamptz, ban_reason text)
language sql stable security definer set search_path = '' as $$
  select p.banned_until, p.ban_reason from public.profiles p where p.id = auth.uid() and p.banned_until > now();
$$;
grant execute on function public.my_ban() to authenticated;
