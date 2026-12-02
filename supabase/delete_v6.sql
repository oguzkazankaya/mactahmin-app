-- v6: silme e-postasında "Silmekten vazgeç" bağlantısı (girişsiz, tek kişiye özel jeton; silme gerçekleşene kadar geçerli)
alter table public.profiles add column if not exists delete_cancel_token uuid;

create or replace function public.request_account_deletion() returns void
language plpgsql security definer set search_path = '' as $$
declare tok uuid;
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  select p.delete_cancel_token into tok from public.profiles p where p.id = auth.uid();
  if tok is null then tok := gen_random_uuid(); end if;
  update public.profiles set delete_requested_at = now(), delete_cancel_token = tok
   where id = auth.uid() and delete_scheduled_for is null;
  -- e-posta şablonu jetonu {{ .Data.delete_cancel }} ile kullanır
  update auth.users set raw_user_meta_data = coalesce(raw_user_meta_data, '{}'::jsonb) || jsonb_build_object('delete_cancel', tok::text)
   where id = auth.uid();
end; $$;

create or replace function public.cancel_account_deletion() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  update public.profiles set delete_requested_at = null, delete_scheduled_for = null, delete_cancel_token = null where id = auth.uid();
  update auth.users set raw_user_meta_data = raw_user_meta_data - 'delete_cancel' where id = auth.uid();
end; $$;

-- e-postadaki bağlantı: giriş gerekmez, jeton yalnızca o hesabın sahibine e-postayla gönderilir
create or replace function public.cancel_account_deletion_by_token(tok uuid) returns boolean
language plpgsql security definer set search_path = '' as $$
declare uid uuid;
begin
  update public.profiles set delete_requested_at = null, delete_scheduled_for = null, delete_cancel_token = null
   where delete_cancel_token = tok and (delete_requested_at is not null or delete_scheduled_for is not null)
  returning id into uid;
  if uid is null then return false; end if;
  update auth.users set raw_user_meta_data = raw_user_meta_data - 'delete_cancel' where id = uid;
  return true;
end; $$;
revoke all on function public.cancel_account_deletion_by_token(uuid) from public;
grant execute on function public.cancel_account_deletion_by_token(uuid) to anon, authenticated;
