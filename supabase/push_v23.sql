-- push_v23: hata eki yükleme sınırı sıkılaştırıldı (depolama kotası kötüye kullanılmasın).
-- Önce: herkes için dakikada 20 dosya (3 MB'a kadar) → günde ~85 GB'a çıkabilirdi.
-- Şimdi: dakikada 6, saatte 30, günde 100 dosya (toplamda, ~300 MB/gün üst sınır).
create or replace function public.bug_upload_allowed()
returns boolean language sql stable security definer set search_path = '' as $$
  select count(*) filter (where o.created_at > now() - interval '1 minute') < 6
     and count(*) filter (where o.created_at > now() - interval '1 hour') < 30
     and count(*) < 100
  from storage.objects o
  where o.bucket_id = 'hata-ekleri' and o.created_at > now() - interval '1 day';
$$;

-- anonim hata bildirimi: dakikada 10'a ek olarak günde en fazla 300 (toplam)
-- yorum: 5 saniyede bir sınırına ek olarak üye başına saatte en fazla 60
do $$
declare d text;
begin
  d := pg_get_functiondef('public.bug_reports_before_insert'::regproc);
  if position('interval ''1 day''' in d) = 0 then
    d := replace(d,
      'b.user_id is null and b.created_at > now() - interval ''1 minute'') >= 10 then',
      'b.user_id is null and b.created_at > now() - interval ''1 minute'') >= 10
     or (select count(*) from public.bug_reports b where b.user_id is null and b.created_at > now() - interval ''1 day'') >= 300 then');
    if position('interval ''1 day''' in d) = 0 then raise exception 'bug_reports_before_insert değişmedi'; end if;
    execute d;
  end if;

  d := pg_get_functiondef('public.comments_before_insert'::regproc);
  if position('interval ''1 hour''' in d) = 0 then
    d := replace(d,
      'c.user_id = new.user_id and c.created_at > now() - interval ''5 seconds'') then',
      'c.user_id = new.user_id and c.created_at > now() - interval ''5 seconds'')
     or (select count(*) from public.comments c
         where c.user_id = new.user_id and c.created_at > now() - interval ''1 hour'') >= 60 then');
    if position('interval ''1 hour''' in d) = 0 then raise exception 'comments_before_insert değişmedi'; end if;
    execute d;
  end if;
end $$;
create index if not exists bug_reports_anon_created on public.bug_reports (created_at) where user_id is null;
create index if not exists comment_reports_user on public.comment_reports (user_id);
