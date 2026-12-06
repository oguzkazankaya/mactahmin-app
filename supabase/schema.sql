-- Santra Live: üyelik ve maç forumu
-- Supabase > SQL Editor > New query: bu dosyanın tamamını yapıştırıp "Run" deyin.

-- Üye profilleri (kullanıcı adı benzersiz, büyük/küçük harf duyarsız)
create table if not exists public.profiles (
  id uuid primary key references auth.users on delete cascade,
  username text not null check (username ~ '^[A-Za-z0-9_.]{3,20}$'),
  adult boolean not null default true,
  created_at timestamptz not null default now()
);
create unique index if not exists profiles_username_lower on public.profiles (lower(username));
alter table public.profiles enable row level security;
drop policy if exists "profiller herkese açık" on public.profiles;
create policy "profiller herkese açık" on public.profiles for select using (true);

-- Kayıt olunca profil oluşturulur; 18 yaş onayı olmadan kayıt reddedilir
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if coalesce((new.raw_user_meta_data->>'adult')::boolean, false) is not true then
    raise exception 'adult_required';
  end if;
  insert into public.profiles (id, username, adult)
  values (new.id, new.raw_user_meta_data->>'username', true);
  return new;
end; $$;
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- Maç yorumları: her maçın forumu match_key ile ayrıdır
create table if not exists public.comments (
  id bigint generated always as identity primary key,
  match_key text not null check (char_length(match_key) between 3 and 200),
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  username text not null default '',
  body text not null check (char_length(btrim(body)) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index if not exists comments_match on public.comments (match_key, created_at);
alter table public.comments enable row level security;
drop policy if exists "yorumlar herkese açık" on public.comments;
create policy "yorumlar herkese açık" on public.comments for select using (true);
drop policy if exists "üyeler kendi adına yazar" on public.comments;
create policy "üyeler kendi adına yazar" on public.comments for insert to authenticated with check (user_id = auth.uid());
drop policy if exists "üyeler kendi yorumunu siler" on public.comments;
create policy "üyeler kendi yorumunu siler" on public.comments for delete to authenticated using (user_id = auth.uid());

-- Yazan ve kullanıcı adı sunucuda belirlenir (başkası adına yazılamaz); 5 saniyede en fazla 1 yorum
create or replace function public.comments_before_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  new.user_id := auth.uid();
  new.created_at := now();
  select p.username into new.username from public.profiles p where p.id = new.user_id;
  if new.username is null then
    raise exception 'profile_missing';
  end if;
  if exists (select 1 from public.comments c
             where c.user_id = new.user_id and c.created_at > now() - interval '5 seconds') then
    raise exception 'too_fast';
  end if;
  return new;
end; $$;
drop trigger if exists comments_before_insert on public.comments;
create trigger comments_before_insert before insert on public.comments
  for each row execute function public.comments_before_insert();

-- Data API yetkileri (yeni projelerde tablolar otomatik açılmaz)
revoke all on public.comments, public.profiles from anon, authenticated;
grant select on public.comments, public.profiles to anon, authenticated;
grant insert (match_key, body) on public.comments to authenticated;
grant delete on public.comments to authenticated;

-- Kayıttan önce kullanıcı adı kontrolü (kullanıcı adları zaten herkese açık)
create or replace function public.username_available(u text) returns boolean
language sql stable security definer set search_path = '' as $$
  select not exists (select 1 from public.profiles p where lower(p.username) = lower(u));
$$;
revoke all on function public.username_available(text) from public;
grant execute on function public.username_available(text) to anon, authenticated;
