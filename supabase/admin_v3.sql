-- v3: hesap silme, hata bildirimleri, yönetici yetkisi, üye engelleme

-- Yönetici ve engel bilgisi (üyeler bu sütunları değiştiremez: profiles tablosunda üyelere yazma yetkisi yok)
alter table public.profiles add column if not exists is_admin boolean not null default false;
alter table public.profiles add column if not exists banned boolean not null default false;

create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select p.is_admin from public.profiles p where p.id = auth.uid()), false);
$$;
revoke all on function public.is_admin() from public;
grant execute on function public.is_admin() to anon, authenticated;

-- Hesabımı sil: kullanıcının kendisi ve bütün yorum / beğeni / şikâyetleri silinir
create or replace function public.delete_my_account() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  delete from auth.users where id = auth.uid();
end; $$;
revoke all on function public.delete_my_account() from public;
grant execute on function public.delete_my_account() to authenticated;

-- Engellenen üye yorum yazamaz
create or replace function public.comments_before_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
declare par record;
begin
  new.user_id := auth.uid();
  new.created_at := now();
  new.hidden := false;
  select p.username into new.username from public.profiles p where p.id = new.user_id;
  if new.username is null then
    raise exception 'profile_missing';
  end if;
  if exists (select 1 from public.profiles p where p.id = new.user_id and p.banned) then
    raise exception 'banned';
  end if;
  if exists (select 1 from public.comments c
             where c.user_id = new.user_id and c.created_at > now() - interval '5 seconds') then
    raise exception 'too_fast';
  end if;
  if new.parent_id is not null then
    select c.match_key, c.parent_id into par from public.comments c where c.id = new.parent_id;
    if par.match_key is null or par.match_key <> new.match_key then
      raise exception 'bad_parent';
    end if;
    if par.parent_id is not null then
      new.parent_id := par.parent_id;
    end if;
  end if;
  return new;
end; $$;

-- Hata bildirimleri (üye olmadan da gönderilebilir; yalnızca yönetici okur)
create table if not exists public.bug_reports (
  id bigint generated always as identity primary key,
  user_id uuid default auth.uid() references auth.users (id) on delete set null,
  contact text check (contact is null or char_length(contact) <= 200),
  body text not null check (char_length(btrim(body)) between 5 and 3000),
  source text not null default 'app' check (source in ('app', 'web')),
  app_version text check (app_version is null or char_length(app_version) <= 40),
  device text check (device is null or char_length(device) <= 120),
  status text not null default 'yeni' check (status in ('yeni', 'inceleniyor', 'çözüldü', 'kapandı')),
  admin_note text,
  created_at timestamptz not null default now()
);
alter table public.bug_reports enable row level security;
revoke all on public.bug_reports from anon, authenticated;
grant insert (contact, body, source, app_version, device) on public.bug_reports to anon, authenticated;
grant select, update (status, admin_note), delete on public.bug_reports to authenticated;
drop policy if exists "herkes hata bildirir" on public.bug_reports;
create policy "herkes hata bildirir" on public.bug_reports for insert to anon, authenticated with check (true);
drop policy if exists "yönetici okur" on public.bug_reports;
create policy "yönetici okur" on public.bug_reports for select to authenticated using (public.is_admin());
drop policy if exists "yönetici günceller" on public.bug_reports;
create policy "yönetici günceller" on public.bug_reports for update to authenticated using (public.is_admin()) with check (public.is_admin());
drop policy if exists "yönetici siler" on public.bug_reports;
create policy "yönetici siler" on public.bug_reports for delete to authenticated using (public.is_admin());

-- 10 dakikada en fazla 5 bildirim (üye başına); üye değilse genel sınır: dakikada 10
create or replace function public.bug_reports_before_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  new.user_id := auth.uid();
  new.created_at := now();
  new.status := 'yeni';
  if new.user_id is not null then
    if (select count(*) from public.bug_reports b where b.user_id = new.user_id and b.created_at > now() - interval '10 minutes') >= 5 then
      raise exception 'too_fast';
    end if;
  elsif (select count(*) from public.bug_reports b where b.user_id is null and b.created_at > now() - interval '1 minute') >= 10 then
    raise exception 'too_fast';
  end if;
  return new;
end; $$;
drop trigger if exists bug_reports_before_insert on public.bug_reports;
create trigger bug_reports_before_insert before insert on public.bug_reports
  for each row execute function public.bug_reports_before_insert();

-- Yönetici: şikâyetleri okur, yorumları gizler / gösterir / siler, üyeleri engeller
grant select on public.comment_reports to authenticated;
drop policy if exists "yönetici şikâyetleri okur" on public.comment_reports;
create policy "yönetici şikâyetleri okur" on public.comment_reports for select to authenticated using (public.is_admin());
drop policy if exists "yönetici şikâyet siler" on public.comment_reports;
create policy "yönetici şikâyet siler" on public.comment_reports for delete to authenticated using (public.is_admin());
grant delete on public.comment_reports to authenticated;

drop policy if exists "yorumlar herkese açık" on public.comments;
create policy "yorumlar herkese açık" on public.comments for select
  using (not hidden or user_id = auth.uid() or public.is_admin());
drop policy if exists "üyeler kendi yorumunu siler" on public.comments;
create policy "üyeler kendi yorumunu siler" on public.comments for delete to authenticated
  using (user_id = auth.uid() or public.is_admin());
grant update (hidden) on public.comments to authenticated;
drop policy if exists "yönetici yorum gizler" on public.comments;
create policy "yönetici yorum gizler" on public.comments for update to authenticated
  using (public.is_admin()) with check (public.is_admin());

grant update (banned) on public.profiles to authenticated;
drop policy if exists "yönetici üye engeller" on public.profiles;
create policy "yönetici üye engeller" on public.profiles for update to authenticated
  using (public.is_admin()) with check (public.is_admin());

-- Yönetici özeti: şikâyet edilen yorumlar (şikâyet sayısı ve sebepleriyle)
create or replace function public.admin_reported_comments()
returns table (id bigint, match_key text, user_id uuid, username text, body text, hidden boolean,
               created_at timestamptz, report_count bigint, reasons text[], last_report timestamptz, banned boolean)
language sql stable security definer set search_path = '' as $$
  select c.id, c.match_key, c.user_id, c.username, c.body, c.hidden, c.created_at,
         count(r.*), array_agg(distinct r.reason), max(r.created_at), p.banned
  from public.comments c
  join public.comment_reports r on r.comment_id = c.id
  left join public.profiles p on p.id = c.user_id
  where public.is_admin()
  group by c.id, p.banned
  order by max(r.created_at) desc;
$$;
revoke all on function public.admin_reported_comments() from public;
grant execute on function public.admin_reported_comments() to authenticated;

-- Yönetici özeti: üyeler (e-posta dahil)
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               banned boolean, is_admin boolean, comment_count bigint)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, u.email::text, p.created_at, u.email_confirmed_at is not null, p.banned, p.is_admin,
         (select count(*) from public.comments c where c.user_id = p.id)
  from public.profiles p join auth.users u on u.id = p.id
  where public.is_admin()
  order by p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;
