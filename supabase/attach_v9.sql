-- v9: hata eki sertleştirme
-- yükleme hız sınırı: depoya dakikada en fazla 20 fotoğraf (kötüye kullanımı sınırlar)
create or replace function public.bug_upload_allowed() returns boolean
language sql stable security definer set search_path = '' as $$
  select (select count(*) from storage.objects o
          where o.bucket_id = 'hata-ekleri' and o.created_at > now() - interval '1 minute') < 20;
$$;
revoke all on function public.bug_upload_allowed() from public;
grant execute on function public.bug_upload_allowed() to anon, authenticated;
drop policy if exists "hata eki yüklenir" on storage.objects;
create policy "hata eki yüklenir" on storage.objects for insert to anon, authenticated
  with check (bucket_id = 'hata-ekleri' and name ~ '^[0-9]{8}/[0-9a-f-]{36}\.(jpg|png|webp)$' and public.bug_upload_allowed());

-- bildirimdeki ek yolları yalnızca yükleme biçiminde olabilir
create or replace function public.attachments_ok(a text[]) returns boolean
language sql immutable set search_path = '' as $$
  select coalesce(bool_and(x ~ '^[0-9]{8}/[0-9a-f-]{36}\.(jpg|png|webp)$'), true) from unnest(a) x;
$$;
alter table public.bug_reports drop constraint if exists bug_reports_attachments_paths;
alter table public.bug_reports add constraint bug_reports_attachments_paths check (public.attachments_ok(attachments));
