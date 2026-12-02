-- v5: hesap silme = istek + e-posta onayı + 7 gün bekleme (bu sürede iptal edilebilir)
alter table public.profiles add column if not exists delete_requested_at timestamptz;
alter table public.profiles add column if not exists delete_scheduled_for timestamptz;

-- anında silme artık yok
revoke execute on function public.delete_my_account() from authenticated;

-- 1) istek: şifreyle girişli üye ister (onay e-postası uygulama / site tarafından gönderilir)
create or replace function public.request_account_deletion() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  update public.profiles set delete_requested_at = now() where id = auth.uid() and delete_scheduled_for is null;
end; $$;
revoke all on function public.request_account_deletion() from public;
grant execute on function public.request_account_deletion() to authenticated;

-- 2) onay: e-postadaki bağlantıyla (tek kullanımlık giriş) açılan oturumdan; son 1 saatteki istek gerekir
create or replace function public.confirm_account_deletion() returns timestamptz
language plpgsql security definer set search_path = '' as $$
declare via_email boolean; req timestamptz; sched timestamptz;
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  select exists (select 1 from jsonb_array_elements(coalesce(auth.jwt() -> 'amr', '[]'::jsonb)) a
                 where a ->> 'method' in ('otp', 'magiclink', 'email')
                   and to_timestamp((a ->> 'timestamp')::double precision) > now() - interval '1 hour')
    into via_email;
  if not via_email then raise exception 'email_link_required'; end if;
  select p.delete_requested_at, p.delete_scheduled_for into req, sched from public.profiles p where p.id = auth.uid();
  if sched is not null then return sched; end if;
  if req is null or req < now() - interval '1 hour' then raise exception 'no_request'; end if;
  update public.profiles set delete_scheduled_for = now() + interval '7 days' where id = auth.uid()
    returning delete_scheduled_for into sched;
  return sched;
end; $$;
revoke all on function public.confirm_account_deletion() from public;
grant execute on function public.confirm_account_deletion() to authenticated;

-- 3) vazgeç
create or replace function public.cancel_account_deletion() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  update public.profiles set delete_requested_at = null, delete_scheduled_for = null where id = auth.uid();
end; $$;
revoke all on function public.cancel_account_deletion() from public;
grant execute on function public.cancel_account_deletion() to authenticated;

-- hesabımın durumu (silme planı, engel)
create or replace function public.my_account_status()
returns table (delete_requested_at timestamptz, delete_scheduled_for timestamptz, banned_until timestamptz, ban_reason text)
language sql stable security definer set search_path = '' as $$
  select p.delete_requested_at, p.delete_scheduled_for,
         case when p.banned_until > now() then p.banned_until end, case when p.banned_until > now() then p.ban_reason end
  from public.profiles p where p.id = auth.uid();
$$;
revoke all on function public.my_account_status() from public;
grant execute on function public.my_account_status() to authenticated;

-- süresi dolan hesapları silen iş (saatte bir)
create or replace function public.purge_deleted_accounts() returns integer
language plpgsql security definer set search_path = '' as $$
declare n integer;
begin
  with gone as (
    delete from auth.users u using public.profiles p
     where p.id = u.id and p.delete_scheduled_for is not null and p.delete_scheduled_for <= now()
    returning u.id
  ) select count(*) into n from gone;
  return n;
end; $$;
revoke all on function public.purge_deleted_accounts() from public;

drop function if exists public.admin_members();
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               is_admin boolean, comment_count bigint, banned_until timestamptz, ban_reason text, last_sign_in timestamptz,
               delete_scheduled_for timestamptz)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, u.email::text, p.created_at, u.email_confirmed_at is not null, p.is_admin,
         (select count(*) from public.comments c where c.user_id = p.id),
         case when p.banned_until > now() then p.banned_until end, p.ban_reason, u.last_sign_in_at, p.delete_scheduled_for
  from public.profiles p join auth.users u on u.id = p.id
  where public.is_admin()
  order by p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;
