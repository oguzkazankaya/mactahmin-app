-- push_v30: güvenlik sertleştirmesi (denetim sonrası)
--  * Şikâyetler: üye başına saatte en fazla 20 şikâyet; yorum yalnızca hesabı 1 günden eski ve e-postası doğrulanmış
--    3 farklı üyenin şikâyetiyle kendiliğinden gizlenir (sahte hesaplarla toplu gizleme engellenir); yöneticinin
--    yorumu kendiliğinden gizlenmez, kimse kendi yorumunu şikâyet edemez.
--  * Hata eki: klasör adı (yyyymmdd) bugünün tarihi olmalı (ileri tarihli klasörler temizlikten kaçamaz).
--  * Kullanılmayan delete_my_account() kaldırıldı; api_usage tablosuna istemciden erişim kapatıldı.

create or replace function public.reports_before_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  -- aynı üyenin eşzamanlı istekleri sırayla sayılır
  perform pg_advisory_xact_lock(hashtext('report:' || new.user_id::text));
  if exists (select 1 from public.comments c where c.id = new.comment_id and c.user_id = new.user_id) then
    raise exception 'own_comment';
  end if;
  if (select count(*) from public.comment_reports r
      where r.user_id = new.user_id and r.created_at > now() - interval '1 hour') >= 20 then
    raise exception 'rate_limited';
  end if;
  return new;
end; $$;
revoke all on function public.reports_before_insert() from public, anon, authenticated;
drop trigger if exists reports_before_insert on public.comment_reports;
create trigger reports_before_insert before insert on public.comment_reports
  for each row execute function public.reports_before_insert();

create or replace function public.reports_after_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.comment_reports r
      join auth.users u on u.id = r.user_id
      where r.comment_id = new.comment_id
        and u.email_confirmed_at is not null
        and u.created_at < now() - interval '1 day') >= 3
     and not exists (select 1 from public.comments c
                     join public.profiles p on p.id = c.user_id
                     where c.id = new.comment_id and p.is_admin) then
    update public.comments set hidden = true where id = new.comment_id;
  end if;
  return new;
end; $$;
revoke all on function public.reports_after_insert() from public, anon, authenticated;

-- hata eki: yalnızca bugünün klasörüne (UTC; gece yarısı geçişi için dün de kabul) yüklenir
drop policy if exists "hata eki yüklenir" on storage.objects;
create policy "hata eki yüklenir" on storage.objects for insert to anon, authenticated
  with check (bucket_id = 'hata-ekleri'
              and name ~ '^[0-9]{8}/[0-9a-f-]{36}\.(jpg|png|webp)$'
              and left(name, 8) in (to_char(now() at time zone 'UTC', 'YYYYMMDD'),
                                    to_char((now() at time zone 'UTC') - interval '1 day', 'YYYYMMDD'),
                                    to_char((now() at time zone 'UTC') + interval '1 day', 'YYYYMMDD'))
              and public.bug_upload_allowed());

drop function if exists public.delete_my_account();
revoke all on public.api_usage from anon, authenticated;
