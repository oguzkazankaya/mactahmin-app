-- Görsel anahtarları (8 Aralık 2026, kullanıcı kararı): resmi takım / lig logoları ve oyuncu fotoğrafları sürüm
-- çıkarmadan gizlenip açılır. Uygulama (data/MediaSwitch.kt) ve site (comps.py CREST_JS window.MEDIA) bu tabloyu
-- açılışta, ön plana gelince ve birkaç dakikada bir okur; son bilinen değer cihazda saklanır.
--   - logos : takım ve lig / kupa logoları (kapalıyken takımın baş harfli arması, lig logosu hiç çizilmez)
--   - photos: oyuncu ve teknik direktör fotoğrafları (kapalıyken baş harfler / forma numarası)
-- Herkes okur (üyeliksiz de); yalnızca Admin değiştirir (admin_set_flag), değişiklik işlem kaydına yazılır.
-- roles_v51.sql'den sonra uygulanır. Yeniden çalıştırmak güvenli.

create table if not exists public.app_flags (
  key text primary key check (key in ('logos', 'photos')),
  enabled boolean not null default true,
  updated_at timestamptz not null default now(),
  updated_by uuid references public.profiles (id) on delete set null
);
insert into public.app_flags (key) values ('logos'), ('photos') on conflict (key) do nothing;

alter table public.app_flags enable row level security;
revoke all on public.app_flags from anon, authenticated;
grant select (key, enabled, updated_at) on public.app_flags to anon, authenticated;
drop policy if exists "herkes okur" on public.app_flags;
create policy "herkes okur" on public.app_flags for select to anon, authenticated using (true);

create or replace function public.admin_set_flag(k text, v boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  update public.app_flags set enabled = v, updated_at = now(), updated_by = auth.uid()
   where key = k and enabled is distinct from v;
  if found then
    perform public.admin_log_add(case when v then 'gorsel_ac' else 'gorsel_kapat' end, null,
      case k when 'logos' then 'Takım ve lig logoları' else 'Oyuncu fotoğrafları' end);
  end if;
end; $$;
revoke all on function public.admin_set_flag(text, boolean) from public;
grant execute on function public.admin_set_flag(text, boolean) to authenticated;
