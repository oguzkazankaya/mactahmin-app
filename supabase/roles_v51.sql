-- v51: yönetici rolleri ve ad çerçeveleri (kullanıcı kararları). forum_v50.sql'den sonra çalıştırılır.
--   - Her yöneticinin bir rolü vardır: rolün adı (ör. "Moderatör"), ad çerçevesinin rengi ve yetkileri.
--   - Seviyeler (kullanıcı kararı, 8 Aralık 2026): Admin (en üst hesap; kodda "supervisor") > Supervisor > Kıdemli moderatör > Moderatör.
--     "Yönetici" adlı rol yok. Kodda "yönetici" (is_admin) = rolü olan her yetkili.
--   - Roller tablosunu yalnızca Admin görür ve düzenler (yönetim paneli → Roller). Yetki verirken listeden rol seçilir.
--   - Yetkiler: gizle (yorum gizle / göster, şikâyetleri temizle), sil (yorum sil), engel (üye engelle / engeli kaldır),
--     ad (uygunsuz adı değiştir), foto (profil fotoğrafını kaldır), istek (istek, öneri ve hata bildirimleri),
--     uyeler (üye listesi, e-posta adresleriyle), atama (moderatör ata / kaldır). Kapalı yetkiyi sunucu da reddeder.
--   - "atama" yetkili (Supervisor) başka bir üyeyi en fazla kıdemli moderatör yapabilir (kullanıcı kararı): yalnızca Admin'in
--     "Supervisor verebilir" diye işaretlediği rolleri (şimdilik Moderatör ve Kıdemli moderatör) verir ve yalnızca o roldekilerin rolünü
--     değiştirir / kaldırır; kendine, Admin'e ve daha üst roldekilere dokunamaz. Diğer bütün rolleri Admin verir.
--   - Her Supervisor'ın kendi moderatörleri vardır (kullanıcı kararı): atayanı profiles.appointed_by'da; Supervisor yalnızca
--     kendi atadıklarının rolünü değiştirir / kaldırır. Admin bütün ekipleri görür (panel → Roller → Ekipler); Admin'in
--     atadıkları appointed_by null. Supervisor atama yetkisini kaybedince (yetkisi kalkar, rolü değişir, engellenir, rolünden
--     "atama" çıkar) moderatörleri Admin'e geçer, yetkileri sürer.
--   - İşlem kaydı (kullanıcı kararı): her yetkilinin her işlemi admin_log'a yazılır (yorum gizle / göster / sil, şikâyet temizle,
--     engel, ad, fotoğraf, yetki ver / değiştir / kaldır, istek durumu / not / silme, rol ekle / düzenle / sil). Yalnızca Admin okur:
--     panel → Yetkililer (ekipler: hangi Supervisor kime yetki verdi) → yetkili profili (işlem sayıları, işlem geçmişi, yetki geçmişi).
--   - Admin her şeye yetkilidir; adı taçlı Altın çerçevede (Altın rollere verilmez). Yöneticinin adı rolünün renginde, kalkanlı çerçevede;
--     üye kartında rol adı da görünür (yetkiler görünmez).
--   - Şimdiki yöneticiler "Supervisor" rolüyle başlar (bütün yetkiler).
--   - En üst seviyenin (kodda "supervisor") kullanıcıya görünen adı ve yetkisinin adı "Admin" (kullanıcı kararı; eski "Supervisor" adı artık bir rolün): hesabın kullanıcı adı
--     "Admin" yapılır (yorumlardaki ad da), üye kartında "Admin · Seviye …". "Admin" ayrılmış ad: yeni üyeye ve rollere verilmez;
--     ad süzgeci yalnızca bu hesaba izin verir.

create table if not exists public.admin_roles (
  id bigserial primary key,
  name text not null check (char_length(btrim(name)) between 2 and 30),
  -- Altın yalnızca Admin'in (kullanıcı kararı), rollere verilmez
  frame text not null check (frame in ('kizil', 'zumrut', 'safir', 'ametist', 'gul', 'platin', 'gece')),
  perms text[] not null default '{}'
    check (perms <@ array['gizle', 'sil', 'engel', 'ad', 'foto', 'istek', 'uyeler', 'atama']::text[]),
  -- yöneticiler ("atama" yetkisiyle) bu rolü verebilir mi
  assignable boolean not null default false,
  created_at timestamptz not null default now()
);
create unique index if not exists admin_roles_name on public.admin_roles (lower(btrim(name)));
alter table public.admin_roles enable row level security;
revoke all on public.admin_roles from anon, authenticated;

insert into public.admin_roles (name, frame, perms, assignable)
select * from (values
  ('Moderatör', 'safir', array['gizle', 'sil']::text[], true),
  ('Kıdemli moderatör', 'zumrut', array['gizle', 'sil', 'engel', 'ad', 'foto']::text[], true),
  ('Supervisor', 'ametist', array['gizle', 'sil', 'engel', 'ad', 'foto', 'istek', 'uyeler', 'atama']::text[], false)
) v(name, frame, perms, assignable)
where not exists (select 1 from public.admin_roles);

alter table public.profiles add column if not exists role_id bigint references public.admin_roles (id) on delete set null;
-- moderatörü atayan Supervisor (Admin'in seçtiklerinde null)
alter table public.profiles add column if not exists appointed_by uuid references public.profiles (id) on delete set null;
-- yetkinin verildiği an (rol değişince aynı kalır)
alter table public.profiles add column if not exists appointed_at timestamptz;
update public.profiles set appointed_at = coalesce(appointed_at, created_at) where is_admin and not is_supervisor;

-- yetkililerin işlem kaydı: yapan (adı da saklanır, hesap silinse de kayıt okunur), işlem, hedef üye, ayrıntı, maç
create table if not exists public.admin_log (
  id bigserial primary key,
  actor uuid references public.profiles (id) on delete set null,
  actor_name text,
  action text not null,
  target uuid references public.profiles (id) on delete set null,
  target_name text,
  detail text,
  ref text,
  created_at timestamptz not null default now()
);
create index if not exists admin_log_actor on public.admin_log (actor, id desc);
create index if not exists admin_log_target on public.admin_log (target, id desc);
alter table public.admin_log enable row level security;
revoke all on public.admin_log from anon, authenticated;

-- kayda yaz (yalnızca yetkili çağırınca; sunucu işlevleri ve tetikleyiciler kullanır)
create or replace function public.admin_log_add(act text, tgt uuid, det text default null, rf text default null) returns void
language sql security definer set search_path = '' as $$
  insert into public.admin_log (actor, actor_name, action, target, target_name, detail, ref)
  select auth.uid(), (select p.username from public.profiles p where p.id = auth.uid()), act, tgt,
         (select p.username from public.profiles p where p.id = tgt), left(det, 300), rf
  where public.is_admin();
$$;
revoke all on function public.admin_log_add(text, uuid, text, text) from public;

-- ad süzgeci: ayrılmış ad ("Admin" …) yalnızca en üst hesaba (istemci profili hiç güncelleyemez; yalnızca sunucu işlevleri)
create or replace function public.profiles_username_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare why text := public.username_banned(new.username);
begin
  if why is not null and not (why = 'reserved' and new.is_supervisor) then
    raise exception 'username_%', why;
  end if;
  return new;
end; $$;

-- en üst hesabın adı "Admin" (yorumlarda saklanan ad da)
update public.profiles p set username = 'Admin'
 where p.is_supervisor and p.username is distinct from 'Admin'
   and not exists (select 1 from public.profiles q where lower(q.username) = 'admin' and q.id <> p.id);
update public.comments c set username = 'Admin'
  from public.profiles p where p.id = c.user_id and p.is_supervisor and p.username = 'Admin' and c.username is distinct from 'Admin';

-- şimdiki yöneticiler: bütün yetkili "Supervisor" rolü
update public.profiles
   set role_id = (select r.id from public.admin_roles r where r.name = 'Supervisor')
 where is_admin and not is_supervisor and role_id is null;

-- oturumdaki hesabın bu yetkisi var mı (Admin hep)
create or replace function public.admin_can(perm text) returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((
    select p.is_supervisor or (p.is_admin and coalesce(r.perms, '{}') @> array[perm])
    from public.profiles p left join public.admin_roles r on r.id = p.role_id
    where p.id = auth.uid()), false);
$$;
revoke all on function public.admin_can(text) from public;
grant execute on function public.admin_can(text) to authenticated;

-- uygulama / site: oturumdaki yöneticinin rolü ve yetkileri (yönetici değilse null)
create or replace function public.admin_me() returns json
language sql stable security definer set search_path = '' as $$
  select case when p.is_supervisor then
           json_build_object('supervisor', true, 'role', 'Admin', 'frame', 'altin',
             'perms', array['gizle', 'sil', 'engel', 'ad', 'foto', 'istek', 'uyeler', 'atama'])
         when p.is_admin then
           json_build_object('supervisor', false, 'role', r.name, 'frame', r.frame, 'perms', coalesce(r.perms, '{}'))
         end
  from public.profiles p left join public.admin_roles r on r.id = p.role_id
  where p.id = auth.uid();
$$;
revoke all on function public.admin_me() from public;
grant execute on function public.admin_me() to authenticated;

-- roller tablosu: Admin'e hepsi; "atama" yetkili yöneticiye yalnızca verebileceği roller (kaç yöneticide olduğuyla)
drop function if exists public.admin_roles_list();
create or replace function public.admin_roles_list()
returns table (id bigint, name text, frame text, perms text[], members int, assignable boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.admin_can('atama') then raise exception 'forbidden'; end if;
  return query
    select r.id, r.name, r.frame, r.perms,
           (select count(*)::int from public.profiles p where p.role_id = r.id and p.is_admin and not p.is_supervisor),
           r.assignable
    from public.admin_roles r
    where public.is_supervisor() or r.assignable
    order by cardinality(r.perms), r.id;
end; $$;
revoke all on function public.admin_roles_list() from public;
grant execute on function public.admin_roles_list() to authenticated;

-- rol ekle (rid null) / düzenle: yalnızca Admin; rolün id'si döner
drop function if exists public.admin_save_role(bigint, text, text, text[]);
create or replace function public.admin_save_role(rid bigint, rname text, rframe text, rperms text[], rassign boolean default false)
returns bigint
language plpgsql security definer set search_path = '' as $$
declare n text := btrim(coalesce(rname, '')); out_id bigint;
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  if char_length(n) < 2 or char_length(n) > 30 then raise exception 'role_name'; end if;
  -- "Admin" en üst seviyenin adı, role verilmez
  if lower(n) in ('admin', 'administrator') then raise exception 'role_name_reserved'; end if;
  if exists (select 1 from public.admin_roles r where lower(btrim(r.name)) = lower(n) and r.id is distinct from rid) then
    raise exception 'role_name_taken';
  end if;
  if rid is null then
    insert into public.admin_roles (name, frame, perms, assignable)
    values (n, rframe, (select coalesce(array_agg(distinct x order by x), '{}') from unnest(rperms) x), coalesce(rassign, false))
    returning id into out_id;
  else
    update public.admin_roles
       set name = n, frame = rframe, perms = (select coalesce(array_agg(distinct x order by x), '{}') from unnest(rperms) x),
           assignable = coalesce(rassign, false)
     where id = rid returning id into out_id;
    if out_id is null then raise exception 'role_missing'; end if;
  end if;
  perform public.admin_orphan_teams(); -- rolünden "atama" çıktıysa ekipler Admin'e
  perform public.admin_log_add(case when rid is null then 'rol_ekle' else 'rol_duzenle' end, null, n);
  return out_id;
end; $$;
revoke all on function public.admin_save_role(bigint, text, text, text[], boolean) from public;
grant execute on function public.admin_save_role(bigint, text, text, text[], boolean) to authenticated;

-- rol sil: yalnızca Admin; kullanılan rol ve son rol silinmez
create or replace function public.admin_delete_role(rid bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  if exists (select 1 from public.profiles p where p.role_id = rid and p.is_admin and not p.is_supervisor) then
    raise exception 'role_in_use';
  end if;
  if (select count(*) from public.admin_roles) <= 1 then raise exception 'last_role'; end if;
  perform public.admin_log_add('rol_sil', null, (select r.name from public.admin_roles r where r.id = rid));
  delete from public.admin_roles where id = rid;
end; $$;
revoke all on function public.admin_delete_role(bigint) from public;
grant execute on function public.admin_delete_role(bigint) to authenticated;

-- atama yetkisini kaybeden Supervisor'ın moderatörleri Admin'e geçer
create or replace function public.admin_orphan_teams() returns void
language sql security definer set search_path = '' as $$
  update public.profiles m set appointed_by = null
   where m.appointed_by is not null
     and (not m.is_admin or not exists (
       select 1 from public.profiles s join public.admin_roles r on r.id = s.role_id
        where s.id = m.appointed_by and s.is_admin and not s.is_supervisor and 'atama' = any (r.perms)
          and not coalesce(s.banned_until > now(), false)));
$$;
revoke all on function public.admin_orphan_teams() from public;

-- yönetici yap / rolünü değiştir (rid) ya da yöneticiliği al (rid null): Admin her rolü; "atama" yetkili yönetici
-- yalnızca verilebilir rolleri (en fazla kıdemli moderatör) ve yalnızca üyelere ya da verilebilir roldekilere
create or replace function public.admin_set_role(uid uuid, rid bigint) returns void
language plpgsql security definer set search_path = '' as $$
declare t record; top boolean := public.is_supervisor();
begin
  if not public.admin_can('atama') then raise exception 'forbidden'; end if;
  if uid = auth.uid() then raise exception 'self'; end if;
  select p.is_supervisor, p.is_admin, p.banned_until, p.appointed_by, r.assignable into t
    from public.profiles p left join public.admin_roles r on r.id = p.role_id where p.id = uid;
  if t.is_supervisor then raise exception 'target_supervisor'; end if;
  if rid is not null and not exists (select 1 from public.admin_roles r where r.id = rid) then raise exception 'role_missing'; end if;
  if not top then
    if rid is not null and not (select r.assignable from public.admin_roles r where r.id = rid) then raise exception 'role_not_assignable'; end if;
    if t.is_admin and not coalesce(t.assignable, false) then raise exception 'target_admin'; end if;
    -- başka bir Supervisor'ın (ya da Admin'in) moderatörü
    if t.is_admin and t.appointed_by is distinct from auth.uid() then raise exception 'target_other'; end if;
    if t.banned_until > now() then raise exception 'target_banned'; end if;
  end if;
  update public.profiles
     set is_admin = rid is not null, role_id = rid,
         -- Supervisor atadıysa ekibine; Admin verilebilir bir rol arasında değiştirdiyse ekip aynı kalır, yoksa Admin'in
         appointed_by = case
           when rid is null then null
           when not top then auth.uid()
           when t.is_admin and (select r.assignable from public.admin_roles r where r.id = rid) then t.appointed_by
         end,
         appointed_at = case when rid is null then null when t.is_admin then coalesce(appointed_at, now()) else now() end,
         banned_until = case when rid is not null then null else banned_until end,
         banned = case when rid is not null then false else banned end
   where id = uid;
  perform public.admin_log_add(case when rid is null then 'yetki_kaldir' when t.is_admin then 'rol_degistir' else 'yetki_ver' end,
                               uid, (select r.name from public.admin_roles r where r.id = rid));
  perform public.admin_orphan_teams();
end; $$;
revoke all on function public.admin_set_role(uuid, bigint) from public;
grant execute on function public.admin_set_role(uuid, bigint) to authenticated;

-- eski sürümler: yönetici yapınca en az yetkili rol verilir
create or replace function public.admin_set_admin(uid uuid, make boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform public.admin_set_role(uid, case when make then coalesce(
    (select p.role_id from public.profiles p where p.id = uid),
    (select r.id from public.admin_roles r order by cardinality(r.perms), r.id limit 1)) end);
end; $$;
revoke all on function public.admin_set_admin(uuid, boolean) from public;
grant execute on function public.admin_set_admin(uuid, boolean) to authenticated;

-- engel: "engel" yetkisi; engellenen yöneticinin yöneticiliği ve rolü kalkar
create or replace function public.admin_set_ban(uid uuid, until timestamptz, reason text default null) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.admin_can('engel') then raise exception 'forbidden'; end if;
  if uid = auth.uid() then raise exception 'self'; end if;
  if (select p.is_supervisor from public.profiles p where p.id = uid) then raise exception 'target_supervisor'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  update public.profiles
     set banned_until = until,
         banned = (until is not null and until > now()),
         ban_reason = case when until is null then null else nullif(btrim(coalesce(reason, '')), '') end,
         is_admin = case when until is not null and until > now() then false else is_admin end,
         role_id = case when until is not null and until > now() then null else role_id end,
         appointed_by = case when until is not null and until > now() then null else appointed_by end
   where id = uid;
  perform public.admin_log_add(case when until is null or until <= now() then 'engel_kaldir' else 'engel' end, uid,
    case when until is null or until <= now() then null
         when until > now() + interval '50 years' then 'kalıcı' else ceil(extract(epoch from until - now()) / 86400)::int || ' gün' end
    || coalesce(' · ' || nullif(btrim(coalesce(reason, '')), ''), ''));
  perform public.admin_orphan_teams(); -- engellenen Supervisor'ın moderatörleri Admin'e
end; $$;

create or replace function public.admin_clear_avatar(uid uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.admin_can('foto') then raise exception 'forbidden'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  update public.profiles set avatar = null, avatar_at = null where id = uid;
  perform public.admin_log_add('foto_kaldir', uid);
end; $$;

create or replace function public.admin_reset_username(uid uuid) returns text
language plpgsql security definer set search_path = '' as $$
declare n text;
begin
  if not public.admin_can('ad') then raise exception 'forbidden'; end if;
  if not public.admin_can_touch(uid) then raise exception 'target_admin'; end if;
  loop
    n := 'uye' || lpad((floor(random() * 1000000))::int::text, 6, '0');
    exit when not exists (select 1 from public.profiles p where lower(p.username) = n);
  end loop;
  perform public.admin_log_add('ad_degistir', uid, (select p.username from public.profiles p where p.id = uid) || ' → ' || n);
  update public.profiles set username = n where id = uid;
  update public.comments set username = n where user_id = uid;
  return n;
end; $$;

-- yorum gizleme ("gizle") / silme ("sil"); yönetici, yöneticilerin ve Admin'in yorumlarına dokunamaz
drop policy if exists "üyeler kendi yorumunu siler" on public.comments;
create policy "üyeler kendi yorumunu siler" on public.comments for delete to authenticated
  using (user_id = auth.uid() or (public.admin_can('sil') and (public.is_supervisor() or not public.is_staff(user_id))));
drop policy if exists "yönetici yorum gizler" on public.comments;
create policy "yönetici yorum gizler" on public.comments for update to authenticated
  using (public.admin_can('gizle') and (public.is_supervisor() or not public.is_staff(user_id)))
  with check (public.admin_can('gizle'));
-- şikâyetleri temizlemek yorumu yeniden gösterir: "gizle"
drop policy if exists "yönetici şikâyet siler" on public.comment_reports;
create policy "yönetici şikâyet siler" on public.comment_reports for delete to authenticated using (public.admin_can('gizle'));

-- istek, öneri ve hata bildirimleri ile ekleri: "istek"
drop policy if exists "yönetici okur" on public.bug_reports;
create policy "yönetici okur" on public.bug_reports for select to authenticated using (public.admin_can('istek'));
drop policy if exists "yönetici günceller" on public.bug_reports;
create policy "yönetici günceller" on public.bug_reports for update to authenticated
  using (public.admin_can('istek')) with check (public.admin_can('istek'));
drop policy if exists "yönetici siler" on public.bug_reports;
create policy "yönetici siler" on public.bug_reports for delete to authenticated using (public.admin_can('istek'));
drop policy if exists "hata ekini yönetici görür" on storage.objects;
create policy "hata ekini yönetici görür" on storage.objects for select to authenticated
  using (bucket_id = 'hata-ekleri' and public.admin_can('istek'));
drop policy if exists "hata ekini yönetici siler" on storage.objects;
create policy "hata ekini yönetici siler" on storage.objects for delete to authenticated
  using (bucket_id = 'hata-ekleri' and public.admin_can('istek'));

-- seviye sayıları + fotoğraf + Admin mı + ad çerçevesi + rol adı (dönüş tipi değiştiği için önce silinir)
-- doğrudan tablo işlemlerinin kaydı (istemci RLS ile yazar): yalnızca yetkili başkasının kaydına dokununca ve yalnızca
-- en üst düzeyde (pg_trigger_depth() = 1: başka tetikleyicinin yaptığı, ör. otomatik gizleme, kaydedilmez)
create or replace function public.admin_log_comments() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if pg_trigger_depth() > 1 or not public.is_admin() then return null; end if;
  if tg_op = 'DELETE' then
    -- ana yorumla birlikte zincirleme silinen yanıtlar ayrıca kaydedilmez (ana yorum artık yok)
    if old.user_id is distinct from auth.uid()
       and (old.parent_id is null or exists (select 1 from public.comments c where c.id = old.parent_id)) then
      perform public.admin_log_add('yorum_sil', old.user_id, old.body, old.match_key);
    end if;
  elsif new.hidden is distinct from old.hidden and old.user_id is distinct from auth.uid() then
    perform public.admin_log_add(case when new.hidden then 'yorum_gizle' else 'yorum_goster' end, old.user_id, old.body, old.match_key);
  end if;
  return null;
end; $$;
drop trigger if exists comments_admin_log on public.comments;
create trigger comments_admin_log after update of hidden or delete on public.comments
  for each row execute function public.admin_log_comments();

create or replace function public.admin_log_reports() returns trigger
language plpgsql security definer set search_path = '' as $$
declare c record;
begin
  if pg_trigger_depth() > 1 or not public.is_admin() then return null; end if;
  for c in select distinct on (m.id) m.id, m.user_id, m.body, m.match_key
             from gone g join public.comments m on m.id = g.comment_id loop
    perform public.admin_log_add('sikayet_temizle', c.user_id, c.body, c.match_key);
  end loop;
  return null;
end; $$;
drop trigger if exists comment_reports_admin_log on public.comment_reports;
create trigger comment_reports_admin_log after delete on public.comment_reports
  referencing old table as gone for each statement execute function public.admin_log_reports();

create or replace function public.admin_log_bugs() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if pg_trigger_depth() > 1 or not public.is_admin() then return null; end if;
  if tg_op = 'DELETE' then
    perform public.admin_log_add('istek_sil', null, old.body);
  elsif new.status is distinct from old.status then
    perform public.admin_log_add('istek_durum', null, new.status || ' · ' || left(old.body, 200));
  elsif new.admin_note is distinct from old.admin_note then
    perform public.admin_log_add('istek_not', null, coalesce(new.admin_note, '(not silindi)'));
  end if;
  return null;
end; $$;
drop trigger if exists bug_reports_admin_log on public.bug_reports;
create trigger bug_reports_admin_log after update of status, admin_note or delete on public.bug_reports
  for each row execute function public.admin_log_bugs();

-- Yetkililer (yalnızca Admin): şimdiki yetkililer ve kaydı olan eski yetkililer; kimin verdiği, ne zaman, son 30 günün
-- işlem sayıları (işleme göre), toplam ve son işlem
create or replace function public.admin_staff()
returns table (id uuid, username text, active boolean, is_supervisor boolean, role_name text, frame text,
               appointed_by uuid, appointed_by_name text, appointed_at timestamptz,
               total int, last30 int, last_at timestamptz, counts jsonb)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  return query
    select p.id, p.username, p.is_admin or p.is_supervisor, p.is_supervisor,
           case when p.is_supervisor then 'Admin' when p.is_admin then r.name end,
           case when p.is_supervisor then 'altin' when p.is_admin then r.frame end,
           case when p.is_admin then p.appointed_by end, case when p.is_admin then a.username end,
           case when p.is_admin then p.appointed_at end,
           (select count(*)::int from public.admin_log l where l.actor = p.id),
           (select count(*)::int from public.admin_log l where l.actor = p.id and l.created_at > now() - interval '30 days'),
           (select max(l.created_at) from public.admin_log l where l.actor = p.id),
           (select coalesce(jsonb_object_agg(x.action, x.n), '{}') from (select l.action, count(*)::int n from public.admin_log l
              where l.actor = p.id and l.created_at > now() - interval '30 days' group by l.action) x)
    from public.profiles p left join public.admin_roles r on r.id = p.role_id left join public.profiles a on a.id = p.appointed_by
    where p.is_admin or p.is_supervisor or exists (select 1 from public.admin_log l where l.actor = p.id)
    order by p.is_supervisor desc, (p.is_admin or p.is_supervisor) desc, p.appointed_at nulls last, p.username;
end; $$;
revoke all on function public.admin_staff() from public;
grant execute on function public.admin_staff() to authenticated;

-- bir yetkilinin işlem geçmişi (yeniden eskiye, sayfalı) ya da ([received]) ona yapılan yetki işlemleri
create or replace function public.admin_staff_log(uid uuid, before_id bigint default null, lim int default 50, received boolean default false)
returns table (id bigint, actor uuid, actor_name text, action text, target uuid, target_name text, detail text, ref text, created_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not public.is_supervisor() then raise exception 'forbidden'; end if;
  return query
    select l.id, l.actor, coalesce(pa.username, l.actor_name), l.action, l.target, coalesce(pt.username, l.target_name), l.detail, l.ref, l.created_at
    from public.admin_log l left join public.profiles pa on pa.id = l.actor left join public.profiles pt on pt.id = l.target
    where case when received then l.target = uid and l.action in ('yetki_ver', 'rol_degistir', 'yetki_kaldir') else l.actor = uid end
      and (before_id is null or l.id < before_id)
    order by l.id desc
    limit least(greatest(coalesce(lim, 50), 1), 200);
end; $$;
revoke all on function public.admin_staff_log(uuid, bigint, int, boolean) from public;
grant execute on function public.admin_staff_log(uuid, bigint, int, boolean) to authenticated;

drop function if exists public.member_stats(uuid[]);
create or replace function public.member_stats(uids uuid[])
returns table (user_id uuid, comments int, likes int, points int, since timestamptz, avatar text, supervisor boolean,
               frame text, role text)
language sql stable security definer set search_path = '' as $$
  with u as (select distinct x as id from unnest(uids[1:200]) as x where x is not null),
  per_hour as (select c.user_id, date_trunc('hour', c.created_at) as h, count(*) as n
    from public.comments c join u on u.id = c.user_id where not c.hidden group by c.user_id, h),
  cm as (select p.user_id, sum(p.n)::int as total, count(*)::int as counted from per_hour p group by p.user_id),
  lk as (select c.user_id, count(*)::int as n from public.comments c join u on u.id = c.user_id
    join public.comment_likes l on l.comment_id = c.id where not c.hidden and l.user_id <> c.user_id group by c.user_id)
  select pr.id, coalesce(cm.total, 0), coalesce(lk.n, 0), coalesce(cm.counted, 0) + coalesce(lk.n, 0), pr.created_at, pr.avatar,
         pr.is_supervisor,
         case when pr.is_supervisor then 'altin' when pr.is_admin then r.frame end,
         case when pr.is_supervisor then 'Admin' when pr.is_admin then r.name end
  from public.profiles pr join u on u.id = pr.id left join cm on cm.user_id = pr.id left join lk on lk.user_id = pr.id
  left join public.admin_roles r on r.id = pr.role_id;
$$;
revoke all on function public.member_stats(uuid[]) from public;
grant execute on function public.member_stats(uuid[]) to anon, authenticated;

-- üyeler listesi: "uyeler" yetkisiyle herkes (e-postalarla); yalnızca "engel" yetkisiyle engelli üyeler ve yöneticiler
-- (e-postasız; Engelli üyeler sekmesi ve kimin yönetici olduğu için). Rol ve çerçeve sütunları.
drop function if exists public.admin_members();
create or replace function public.admin_members()
returns table (id uuid, username text, email text, created_at timestamptz, confirmed boolean,
               is_admin boolean, comment_count bigint, banned_until timestamptz, ban_reason text, last_sign_in timestamptz,
               delete_scheduled_for timestamptz, is_supervisor boolean, role_id bigint, role_name text, frame text,
               appointed_by uuid, appointed_by_name text)
language sql stable security definer set search_path = '' as $$
  select p.id, p.username, case when public.admin_can('uyeler') then u.email::text end, p.created_at,
         u.email_confirmed_at is not null, p.is_admin or p.is_supervisor,
         (select count(*) from public.comments c where c.user_id = p.id),
         case when p.banned_until > now() then p.banned_until end, p.ban_reason, u.last_sign_in_at, p.delete_scheduled_for,
         p.is_supervisor,
         case when p.is_admin and not p.is_supervisor then p.role_id end,
         case when p.is_supervisor then 'Admin' when p.is_admin then r.name end,
         case when p.is_supervisor then 'altin' when p.is_admin then r.frame end,
         -- moderatörü atayan Supervisor (ekipler: Admin hepsini, Supervisor kendininkileri ayırt eder)
         case when p.is_admin then p.appointed_by end,
         case when p.is_admin then a.username end
  from public.profiles p join auth.users u on u.id = p.id left join public.admin_roles r on r.id = p.role_id
  left join public.profiles a on a.id = p.appointed_by
  where public.is_admin()
    and (public.admin_can('uyeler') or public.admin_can('atama') or p.is_admin or p.is_supervisor
         or (public.admin_can('engel') and p.banned_until > now()))
  order by p.is_supervisor desc, p.created_at desc;
$$;
revoke all on function public.admin_members() from public;
grant execute on function public.admin_members() to authenticated;
