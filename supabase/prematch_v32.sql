-- v32: Maç öncesi işini (veri deposunda .github/workflows/prematch.yml: ilk 11 + son oranlar, tahmin güncellemesi)
-- Supabase zamanlayıcısı tetikler. GitHub'ın kendi zamanlayıcısı yoğunlukta 1-2 saat gecikiyor; elle tetikleme
-- (workflow_dispatch) ise hemen başlar.
--
-- Deneme: select public.prematch_kick(true);  (maç olmasa da işi bir kez başlatır)
-- 15 dakikada bir: 80 dakika içinde başlayacak maç yoksa hiçbir şey yapmaz (istek de atmaz).
-- Anahtar: Vault'ta 'github_dispatch_token' (yalnızca mactahmin-data deposu, "Actions: Read and write" izinli
-- ince ayarlı GitHub anahtarı). Anahtar yoksa sessizce çıkar.

create or replace function public.prematch_kick(force boolean default false) returns void
language plpgsql security definer set search_path = public as $$
declare
  tok text;
begin
  if not force and not exists (
    select 1 from public.live_fx x
    where x.state = 'pre' and x.kickoff > now() and x.kickoff <= now() + interval '80 minutes'
  ) then
    return;
  end if;
  select decrypted_secret into tok from vault.decrypted_secrets where name = 'github_dispatch_token' limit 1;
  if coalesce(tok, '') = '' then
    return;
  end if;
  perform net.http_post(
    url := 'https://api.github.com/repos/oguzkazankaya/mactahmin-data/actions/workflows/prematch.yml/dispatches',
    body := jsonb_build_object('ref', 'main'),
    headers := jsonb_build_object(
      'Authorization', 'Bearer ' || tok,
      'Accept', 'application/vnd.github+json',
      'X-GitHub-Api-Version', '2022-11-28',
      'User-Agent', 'santra-live-prematch'),
    timeout_milliseconds := 10000);
exception when others then
  -- tetikleme hatası başka hiçbir işi bozmasın
  return;
end; $$;
revoke all on function public.prematch_kick(boolean) from public, anon, authenticated;

select cron.unschedule(jobid) from cron.job where jobname = 'mac-oncesi';
select cron.schedule('mac-oncesi', '4,19,34,49 * * * *', 'select public.prematch_kick()');
