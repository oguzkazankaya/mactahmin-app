-- push_v24: favori sınırı yalnızca güncel favorileri sayar.
-- live_v21'deki sınır kullanıcının bütün geçmiş favorilerini sayıyordu: düzenli kullanan biri birkaç ayda 500'e
-- ulaşıp yeni maç favorileyemezdi (eski favoriler hiç silinmiyor). Şimdi: başlamamış / son 3 günde başlamış
-- (ya da saati bilinmeyen) en fazla 500 favori; kötüye kullanıma karşı toplamda 20.000 satır üst sınırı.
create or replace function public.favorites_limit() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.favorites f
      where f.user_id = new.user_id and (f.kickoff is null or f.kickoff > now() - interval '3 days')) >= 500
     or (select count(*) from public.favorites f where f.user_id = new.user_id) >= 20000 then
    raise exception 'Favori sınırına ulaşıldı (500)';
  end if;
  return new;
end; $$;
revoke all on function public.favorites_limit() from public, anon, authenticated;
