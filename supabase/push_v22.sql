-- push_v22: "favori-bildirim" Edge Function'ını yalnızca veritabanı tetikleyebilsin.
-- Rastgele bir sır veritabanında (Vault) üretilir; değeri hiçbir yere yazılmaz/kopyalanmaz.
-- Veritabanı fonksiyonu çağırırken sırrı "x-santra-hook" başlığında gönderir; fonksiyon da başlığı
-- service_role ile push_hook_ok() üzerinden doğrular. Başlıksız / yanlış başlıklı istek 401 alır.
-- Sıra: önce bu dosya (eski fonksiyon başlığı yok sayar, bozulma olmaz), sonra Edge Function yeniden dağıtılır.

-- 1) sır (bir kez üretilir)
do $$
begin
  if not exists (select 1 from vault.secrets where name = 'favori_bildirim_hook') then
    perform vault.create_secret(encode(extensions.gen_random_bytes(32), 'hex'), 'favori_bildirim_hook',
      'favori-bildirim Edge Function çağrı doğrulaması');
  end if;
end $$;

-- 2) çağrı başlıkları (yalnızca veritabanı içinden)
create or replace function public.push_hook_headers()
returns jsonb language sql stable security definer set search_path = '' as $$
  select jsonb_build_object('Content-Type', 'application/json', 'x-santra-hook',
    coalesce((select decrypted_secret from vault.decrypted_secrets where name = 'favori_bildirim_hook' limit 1), ''));
$$;
revoke all on function public.push_hook_headers() from public, anon, authenticated;

-- 3) Edge Function'ın doğrulaması (service_role ile çağrılır)
create or replace function public.push_hook_ok(s text)
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce(length(s) = 64 and s = (select decrypted_secret from vault.decrypted_secrets
    where name = 'favori_bildirim_hook' limit 1), false);
$$;
revoke all on function public.push_hook_ok(text) from public, anon, authenticated;
grant execute on function public.push_hook_ok(text) to service_role;

-- 4) fonksiyonu çağıran iki yerde başlıklar push_hook_headers()'tan gelsin
do $$
declare f text; d text;
begin
  foreach f in array array['public.push_kick', 'public.live_events_push'] loop
    d := pg_get_functiondef(f::regproc);
    if position('push_hook_headers' in d) = 0 then
      d := replace(d, 'headers := jsonb_build_object(''Content-Type'', ''application/json'')',
                      'headers := public.push_hook_headers()');
      if position('push_hook_headers' in d) = 0 then
        raise exception '% içinde çağrı başlığı bulunamadı', f;
      end if;
      execute d;
    end if;
  end loop;
end $$;
