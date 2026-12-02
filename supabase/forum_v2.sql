-- Forum v2: yanıtlar, beğeniler ve şikâyetler

-- Yanıtlar (tek seviye) ve şikâyetle gizleme
alter table public.comments add column if not exists parent_id bigint references public.comments (id) on delete cascade;
alter table public.comments add column if not exists hidden boolean not null default false;
create index if not exists comments_parent on public.comments (parent_id);

-- Gizlenen yorumları yalnızca yazarı görür
drop policy if exists "yorumlar herkese açık" on public.comments;
create policy "yorumlar herkese açık" on public.comments for select
  using (not hidden or user_id = auth.uid());

grant insert (match_key, body, parent_id) on public.comments to authenticated;

-- Yazan sunucuda belirlenir; 5 saniyede en fazla 1 yorum; yanıt aynı maçtaki ana yoruma olmalı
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
      new.parent_id := par.parent_id; -- yanıta yanıt: ana yoruma bağlanır
    end if;
  end if;
  return new;
end; $$;

-- Beğeniler
create table if not exists public.comment_likes (
  comment_id bigint not null references public.comments (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (comment_id, user_id)
);
create index if not exists comment_likes_user on public.comment_likes (user_id);
alter table public.comment_likes enable row level security;
drop policy if exists "beğeniler herkese açık" on public.comment_likes;
create policy "beğeniler herkese açık" on public.comment_likes for select using (true);
drop policy if exists "üye kendi beğenisini ekler" on public.comment_likes;
create policy "üye kendi beğenisini ekler" on public.comment_likes for insert to authenticated with check (user_id = auth.uid());
drop policy if exists "üye kendi beğenisini kaldırır" on public.comment_likes;
create policy "üye kendi beğenisini kaldırır" on public.comment_likes for delete to authenticated using (user_id = auth.uid());
revoke all on public.comment_likes from anon, authenticated;
grant select on public.comment_likes to anon, authenticated;
grant insert (comment_id), delete on public.comment_likes to authenticated;

-- Şikâyetler (yalnızca yönetici panelden görür); 3 farklı üye şikâyet edince yorum gizlenir
create table if not exists public.comment_reports (
  comment_id bigint not null references public.comments (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  reason text not null check (char_length(reason) between 1 and 200),
  created_at timestamptz not null default now(),
  primary key (comment_id, user_id)
);
alter table public.comment_reports enable row level security;
drop policy if exists "üye şikâyet eder" on public.comment_reports;
create policy "üye şikâyet eder" on public.comment_reports for insert to authenticated with check (user_id = auth.uid());
revoke all on public.comment_reports from anon, authenticated;
grant insert (comment_id, reason) on public.comment_reports to authenticated;

create or replace function public.reports_after_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.comment_reports r where r.comment_id = new.comment_id) >= 3 then
    update public.comments set hidden = true where id = new.comment_id;
  end if;
  return new;
end; $$;
drop trigger if exists reports_after_insert on public.comment_reports;
create trigger reports_after_insert after insert on public.comment_reports
  for each row execute function public.reports_after_insert();
