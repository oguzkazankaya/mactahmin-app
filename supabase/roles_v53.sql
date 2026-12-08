-- Şikâyet temizleme yorum gizlemeyle aynı kurala uyar (roles_v51.sql "yönetici yorum gizler"): yetkili, başka bir
-- yetkilinin ya da Admin'in yorumundaki şikâyetleri silemez; Admin her yorumda siler. Yorum silinince şikâyetleri
-- zaten kendiliğinden gider (yabancı anahtar), bu kural yalnızca "Şikâyetleri temizle" / "Göster" içindir.
-- Yorumun yazarı, yorumların okuma kuralına takılmadan (gizli yorum da) security definer fonksiyonla bakılır.
create or replace function public.admin_can_clear_reports(cid bigint) returns boolean
language sql stable security definer set search_path = '' as $$
  select public.admin_can('gizle') and exists (
    select 1 from public.comments c where c.id = cid and (public.is_supervisor() or not public.is_staff(c.user_id)));
$$;
revoke all on function public.admin_can_clear_reports(bigint) from public;
grant execute on function public.admin_can_clear_reports(bigint) to authenticated;

drop policy if exists "yönetici şikâyet siler" on public.comment_reports;
create policy "yönetici şikâyet siler" on public.comment_reports for delete to authenticated
  using (public.admin_can_clear_reports(comment_id));
