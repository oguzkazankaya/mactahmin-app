-- v7 (inceleme düzeltmeleri)
-- 1) profillerin özel sütunları herkese açıktı: yalnızca kullanıcı adı ve kayıt tarihi okunabilir
revoke select on public.profiles from anon, authenticated;
grant select (id, username, created_at) on public.profiles to anon, authenticated;

-- engel denetimi: politikalar yalnızca "ben engelli miyim" sorar; başkasının engel durumu sorgulanamaz
create or replace function public.am_banned() returns boolean
language sql stable security definer set search_path = '' as $$
  select public.is_banned(auth.uid());
$$;
revoke all on function public.am_banned() from public;
grant execute on function public.am_banned() to authenticated;
drop policy if exists "üye kendi beğenisini ekler" on public.comment_likes;
create policy "üye kendi beğenisini ekler" on public.comment_likes for insert to authenticated
  with check (user_id = auth.uid() and not public.am_banned());
drop policy if exists "üye şikâyet eder" on public.comment_reports;
create policy "üye şikâyet eder" on public.comment_reports for insert to authenticated
  with check (user_id = auth.uid() and not public.am_banned());
revoke all on function public.is_banned(uuid) from public, anon, authenticated;

-- 6) 1 saatten eski (onaylanmamış) silme isteği yok sayılır
create or replace function public.my_account_status()
returns table (delete_requested_at timestamptz, delete_scheduled_for timestamptz, banned_until timestamptz, ban_reason text)
language sql stable security definer set search_path = '' as $$
  select case when p.delete_scheduled_for is not null or p.delete_requested_at > now() - interval '1 hour' then p.delete_requested_at end,
         p.delete_scheduled_for,
         case when p.banned_until > now() then p.banned_until end, case when p.banned_until > now() then p.ban_reason end
  from public.profiles p where p.id = auth.uid();
$$;

-- 12) şikâyet listesinde yazarın yönetici olup olmadığı
drop function if exists public.admin_reported_comments();
create or replace function public.admin_reported_comments()
returns table (id bigint, match_key text, user_id uuid, username text, body text, hidden boolean,
               created_at timestamptz, report_count bigint, reasons text[], last_report timestamptz, banned boolean, author_admin boolean)
language sql stable security definer set search_path = '' as $$
  select c.id, c.match_key, c.user_id, c.username, c.body, c.hidden, c.created_at,
         count(r.*), array_agg(distinct r.reason), max(r.created_at), public.is_banned(c.user_id), coalesce(p.is_admin, false)
  from public.comments c
  join public.comment_reports r on r.comment_id = c.id
  left join public.profiles p on p.id = c.user_id
  where public.is_admin()
  group by c.id, p.is_admin
  order by max(r.created_at) desc;
$$;
revoke all on function public.admin_reported_comments() from public;
grant execute on function public.admin_reported_comments() to authenticated;

-- 5) silme işi (pg_cron, saatte bir) — kuruludur:
-- select cron.schedule('hesap-silme', '7 * * * *', 'select public.purge_deleted_accounts()');
