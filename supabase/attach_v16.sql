-- v16: hata eki yolları başka bir bildirimin fotoğraflarını gösteremez
-- (yoksa o bildirim silinince / kapanınca gerçek sahibinin fotoğrafları da silinirdi)
create or replace function public.bug_reports_attach_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare added text[];
begin
  added := array(select unnest(new.attachments) except select unnest(coalesce(case when tg_op = 'UPDATE' then old.attachments end, '{}'::text[])));
  if cardinality(added) = 0 then return new; end if;
  if exists (select 1 from public.bug_reports b where b.id is distinct from new.id and b.attachments && added) then
    raise exception 'attachment_in_use';
  end if;
  -- yalnızca yeni yüklenmiş (son 2 saat) ve gerçekten var olan dosyalar eklenebilir
  if exists (select 1 from unnest(added) x where not exists (
      select 1 from storage.objects o where o.bucket_id = 'hata-ekleri' and o.name = x and o.created_at > now() - interval '2 hours')) then
    raise exception 'attachment_missing';
  end if;
  return new;
end; $$;
revoke all on function public.bug_reports_attach_check() from public, anon, authenticated;
drop trigger if exists bug_reports_attach_check on public.bug_reports;
create trigger bug_reports_attach_check before insert or update of attachments on public.bug_reports
  for each row execute function public.bug_reports_attach_check();
