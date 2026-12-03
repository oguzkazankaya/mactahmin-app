-- v26: forumda kullanıcı engelleme (Google Play kullanıcı içeriği politikası).
-- Üye başka bir üyeyi engeller; engellediği üyenin yorumları ve yanıtları ona gösterilmez (süzme uygulamada).
-- Her üye yalnızca kendi engel listesini görür ve değiştirir. Engellenen kişiye bildirilmez.
create table if not exists public.user_blocks (
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  blocked_id uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, blocked_id),
  check (user_id <> blocked_id)
);
alter table public.user_blocks enable row level security;
drop policy if exists "üye kendi engellerini görür" on public.user_blocks;
create policy "üye kendi engellerini görür" on public.user_blocks for select to authenticated using (user_id = auth.uid());
drop policy if exists "üye engeller" on public.user_blocks;
create policy "üye engeller" on public.user_blocks for insert to authenticated with check (user_id = auth.uid());
drop policy if exists "üye engeli kaldırır" on public.user_blocks;
create policy "üye engeli kaldırır" on public.user_blocks for delete to authenticated using (user_id = auth.uid());
revoke all on public.user_blocks from anon, authenticated;
grant select, delete on public.user_blocks to authenticated;
grant insert (blocked_id) on public.user_blocks to authenticated;

-- kötüye kullanıma karşı üst sınır: üye başına 1000 engel
create or replace function public.user_blocks_limit() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.user_blocks b where b.user_id = new.user_id) >= 1000 then
    raise exception 'Engel sınırına ulaşıldı';
  end if;
  return new;
end; $$;
revoke all on function public.user_blocks_limit() from public, anon, authenticated;
drop trigger if exists user_blocks_limit on public.user_blocks;
create trigger user_blocks_limit before insert on public.user_blocks for each row execute function public.user_blocks_limit();

-- engel listesi kullanıcı adlarıyla (Hesabım > Engellenen kullanıcılar)
create or replace function public.my_blocks() returns table (blocked_id uuid, username text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select b.blocked_id, p.username, b.created_at from public.user_blocks b
  join public.profiles p on p.id = b.blocked_id
  where b.user_id = auth.uid() order by b.created_at desc;
$$;
revoke all on function public.my_blocks() from public, anon;
grant execute on function public.my_blocks() to authenticated;
