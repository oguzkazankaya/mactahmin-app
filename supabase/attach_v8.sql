-- v8: hata bildirimlerine fotoğraf (en fazla 3, her biri en fazla 3 MB; yalnızca yönetici görür)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('hata-ekleri', 'hata-ekleri', false, 3145728, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do update set public = false, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "hata eki yüklenir" on storage.objects;
create policy "hata eki yüklenir" on storage.objects for insert to anon, authenticated
  with check (bucket_id = 'hata-ekleri' and name ~ '^[0-9]{8}/[0-9a-f-]{36}\.(jpg|png|webp)$');
drop policy if exists "hata ekini yönetici görür" on storage.objects;
create policy "hata ekini yönetici görür" on storage.objects for select to authenticated
  using (bucket_id = 'hata-ekleri' and public.is_admin());
drop policy if exists "hata ekini yönetici siler" on storage.objects;
create policy "hata ekini yönetici siler" on storage.objects for delete to authenticated
  using (bucket_id = 'hata-ekleri' and public.is_admin());

alter table public.bug_reports add column if not exists attachments text[] not null default '{}';
alter table public.bug_reports drop constraint if exists bug_reports_attachments_check;
alter table public.bug_reports add constraint bug_reports_attachments_check
  check (cardinality(attachments) <= 3);
grant insert (attachments) on public.bug_reports to anon, authenticated;

-- kapatılma zamanı (fotoğraflar kapandıktan 7 gün sonra yönetim panelince silinir)
alter table public.bug_reports add column if not exists closed_at timestamptz;
create or replace function public.bug_reports_status_time() returns trigger
language plpgsql set search_path = '' as $$
begin
  if new.status in ('çözüldü', 'kapandı') and (old.status is null or old.status not in ('çözüldü', 'kapandı')) then
    new.closed_at := now();
  elsif new.status not in ('çözüldü', 'kapandı') then
    new.closed_at := null;
  end if;
  return new;
end; $$;
drop trigger if exists bug_reports_status_time on public.bug_reports;
create trigger bug_reports_status_time before update of status on public.bug_reports
  for each row execute function public.bug_reports_status_time();
grant update (attachments) on public.bug_reports to authenticated;
