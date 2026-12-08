-- Forumda oyuncu tahmini (kullanıcı isteği: "Maç özelinde açılanlar da var. Oyuncu gol atar, oyuncu kart görür gibi").
-- v54'ün üstüne; dosya yeniden çalıştırılabilir. Uygulama ve site bu dosya uygulanmadan oyuncu seçeneklerini göstermez.
--
-- Kodlar (uygulama data/ForumPick.kt, site forum.js ile aynı):
--   "G<oyuncu kimliği>:<kısa ad>"  oyuncu gol atar   (ör. "G306:M. Salah")
--   "K<oyuncu kimliği>:<kısa ad>"  oyuncu kart görür
-- Yalnızca tek başına (İddaa'da maça özel oyuncu pazarları birleşik oynanmaz); yalnızca oyuncu pazarı açılmış maçlarda
-- (istemci veri hattındaki pazar kaydından bilir) ve maç canlı skor tablosundayken (pick_fx zorunlu: sonuç oradan).
-- Ad yalnızca görünüm içindir: harf, boşluk, nokta, kesme, tire; küfür süzgecinden geçer.
--
-- Sonuç (İddaa kuralları): 90 dakika + uzatmalar (uzatma devreleri sayılmaz); gol atar: kendi kalesine gol sayılmaz,
-- VAR'ın iptal ettiği gol sayılmaz; kart görür: sarı ya da kırmızı; oyuncu hiç oynamadıysa iade.
-- Maç bitince (FT / AET / PEN) live_fx tetikleyicisi comments.pick_hit'i yazar: 1 tuttu, 0 tutmadı, 2 iade (oynamadı).
-- Skor tahminlerinde (MS, Alt/Üst, KG) pick_hit boş kalır, istemci maç skorundan hesaplar (v54 gibi).

create or replace function public.forum_pick_player_ok(p text) returns boolean
language sql immutable set search_path = '' as $$
  select p ~ '^[GK][0-9]{1,10}:[^:&]{2,32}$'
     and split_part(p, ':', 2) !~ '[0-9<>"\\/@#_=+*!?%$;{}\[\]|~^`]'
     and split_part(p, ':', 2) !~ '[[:cntrl:]]'
     and split_part(p, ':', 2) !~* '(www|https?|\.(com|net|org|bet|io|me|tv|xyz))'
     and btrim(split_part(p, ':', 2)) = split_part(p, ':', 2)
     and not public.forum_profane(split_part(p, ':', 2));
$$;

create or replace function public.forum_pick_ok(p text) returns boolean
language plpgsql immutable set search_path = '' as $$
declare parts text[]; x text; g int; seen int[] := '{}'; h int; a int; ok boolean;
begin
  if p is null then return true; end if;
  -- oyuncu tahmini: tek başına
  if p ~ '^[GK][0-9]' then return char_length(p) <= 44 and public.forum_pick_player_ok(p); end if;
  if char_length(p) > 30 then return false; end if;
  parts := string_to_array(p, '&');
  if coalesce(array_length(parts, 1), 0) not between 1 and 3 then return false; end if;
  foreach x in array parts loop
    g := case
      when x in ('1', 'X', '2', '1X', '12', 'X2') then 1
      when x in ('U1.5', 'O1.5', 'U2.5', 'O2.5', 'U3.5', 'O3.5') then 2
      when x in ('BY', 'BN') then 3
    end;
    if g is null or g = any(seen) or (array_length(seen, 1) > 0 and g < seen[array_length(seen, 1)]) then return false; end if;
    seen := seen || g;
  end loop;
  -- yalnızca İddaa'da açılan birleşikler: MS ve 1,5 / 2,5 / 3,5 A/Ü, MS ve KG, 2,5 A/Ü ve KG (ör. "ÇŞ X-2 & 2,5 Alt" yok)
  if array_length(parts, 1) = 3 then return false; end if;
  if array_length(parts, 1) = 2 and not (
    (parts[1] in ('1', 'X', '2') and parts[2] in ('U1.5', 'O1.5', 'U2.5', 'O2.5', 'U3.5', 'O3.5'))
    or (parts[1] in ('1', 'X', '2') and parts[2] in ('BY', 'BN'))
    or (parts[1] in ('U2.5', 'O2.5') and parts[2] in ('BY', 'BN'))
  ) then return false; end if;
  -- seçenekler birlikte gerçekleşebilmeli (ör. 1,5 Alt & KG Var olamaz)
  for h in 0..10 loop
    for a in 0..10 loop
      ok := true;
      foreach x in array parts loop
        ok := ok and case x
          when '1' then h > a when 'X' then h = a when '2' then h < a
          when '1X' then h >= a when '12' then h <> a when 'X2' then h <= a
          when 'U1.5' then h + a <= 1 when 'O1.5' then h + a >= 2
          when 'U2.5' then h + a <= 2 when 'O2.5' then h + a >= 3
          when 'U3.5' then h + a <= 3 when 'O3.5' then h + a >= 4
          when 'BY' then h > 0 and a > 0 when 'BN' then h = 0 or a = 0
          else false end;
      end loop;
      if ok then return true; end if;
    end loop;
  end loop;
  return false;
end; $$;

alter table public.comments add column if not exists pick_hit smallint;  -- oyuncu tahmininin sonucu: 1 tuttu, 0 tutmadı, 2 iade
create index if not exists comments_pick_fx on public.comments (pick_fx) where pick_fx is not null;

-- v54'teki denetim + oyuncu tahmininde maç canlı skor tablosunda olmalı (sonuç oradan yazılır)
create or replace function public.comments_pick_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare fx record;
begin
  new.pick_hit := null;
  if new.pick is null then
    new.pick_fx := null;
    new.pick_ko := null;
    return new;
  end if;
  if new.parent_id is not null then
    raise exception 'pick_reply';
  end if;
  if new.pick ~ '^[GK][0-9]' and new.pick_fx is null then
    raise exception 'pick_closed';
  end if;
  -- maçın başlama zamanı: canlı skor tablosunda maç varsa oradan (esas), yoksa uygulamanın bildirdiği
  if new.pick_fx is not null then
    select x.state, x.kickoff, x.comp into fx from public.live_fx x where x.id = new.pick_fx;
    if found then
      if fx.comp is distinct from split_part(new.match_key, '|', 1) or fx.state <> 'pre' then
        raise exception 'pick_closed';
      end if;
      new.pick_ko := coalesce(fx.kickoff, new.pick_ko);
    elsif new.pick ~ '^[GK][0-9]' then
      raise exception 'pick_closed';
    end if;
  end if;
  if new.pick_ko is null or new.pick_ko <= now() or new.pick_ko > now() + interval '60 days' then
    raise exception 'pick_closed';
  end if;
  if exists (select 1 from public.comments c
             where c.user_id = new.user_id and c.match_key = new.match_key and c.pick is not null) then
    raise exception 'pick_taken';
  end if;
  return new;
end; $$;
drop trigger if exists comments_pick_check on public.comments;
create trigger comments_pick_check before insert on public.comments
  for each row execute function public.comments_pick_check();

-- üye pick_hit'i yazamaz: ekleme izni yalnızca v54'teki sütunlarda, güncelleme izni yalnızca hidden'da (yalnızca sunucu yazar)

-- olay dakikası normal sürede mi ("37'", "45'+2'", "90'+5'" evet; "105'" uzatma devresi, hayır)
create or replace function public.fx_regular_minute(m text) returns boolean
language sql immutable set search_path = '' as $$
  select coalesce(nullif(substring(coalesce(m, '') from '^\s*([0-9]+)'), '')::int <= 90, false);
$$;

-- maçın oyuncu tahminlerinin sonucu
create or replace function public.forum_pick_settle(f public.live_fx) returns void
language plpgsql security definer set search_path = '' as $$
declare c record; pid int; played boolean; n int; hit smallint;
begin
  if f.state <> 'post' or coalesce(f.status, '') not in ('FT', 'AET', 'PEN') then return; end if;
  for c in select x.id, x.pick, x.pick_hit from public.comments x
           where x.pick_fx = f.id and x.pick ~ '^[GK][0-9]' loop
    pid := substring(c.pick from '^[GK]([0-9]+)')::int;
    -- oynadı mı: maçtaki dakikası (oyuncu istatistikleri), yoksa ilk 11'de ya da oyuna girdi
    played := coalesce((f.pstats -> pid::text ->> 0)::int > 0, false)
      or exists (select 1 from jsonb_array_elements(coalesce(f.lineups, '[]'::jsonb)) t,
                   jsonb_array_elements(coalesce(t -> 'startXI', '[]'::jsonb)) s
                 where (s -> 'player' ->> 'id')::int = pid)
      or exists (select 1 from jsonb_array_elements(coalesce(f.events, '[]'::jsonb)) e
                 where e ->> 'k' = 'deg' and ((e ->> 'pi')::int = pid or (e ->> 'ai')::int = pid))
      or exists (select 1 from jsonb_array_elements(coalesce(f.events, '[]'::jsonb)) e
                 where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen', 'sari', 'kirmizi'));
    if not played then
      hit := 2;
    elsif left(c.pick, 1) = 'G' then
      n := (select count(*) from jsonb_array_elements(coalesce(f.events, '[]'::jsonb)) e
            where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen') and public.fx_regular_minute(e ->> 'm'))
         - (select count(*) from jsonb_array_elements(coalesce(f.events, '[]'::jsonb)) e
            where (e ->> 'pi')::int = pid and e ->> 'k' = 'var' and e ->> 'd' ilike 'goal cancelled%'
              and public.fx_regular_minute(e ->> 'm'));
      hit := case when n > 0 then 1 else 0 end;
    else
      hit := case when exists (select 1 from jsonb_array_elements(coalesce(f.events, '[]'::jsonb)) e
                               where (e ->> 'pi')::int = pid and e ->> 'k' in ('sari', 'kirmizi')
                                 and public.fx_regular_minute(e ->> 'm')) then 1 else 0 end;
    end if;
    if c.pick_hit is distinct from hit then
      update public.comments set pick_hit = hit where id = c.id;
    end if;
  end loop;
end; $$;
revoke all on function public.forum_pick_settle(public.live_fx) from public, anon, authenticated;

create or replace function public.live_fx_pick_settle() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if new.state = 'post' and (tg_op = 'INSERT' or old.events is distinct from new.events or old.status is distinct from new.status
                              or old.pstats is distinct from new.pstats or old.state is distinct from new.state) then
    perform public.forum_pick_settle(new);
  end if;
  return null;
end; $$;
drop trigger if exists live_fx_pick_settle on public.live_fx;
create trigger live_fx_pick_settle after insert or update on public.live_fx
  for each row execute function public.live_fx_pick_settle();

-- dosya uygulanmadan önce biten maçlar (varsa)
do $$
declare f public.live_fx;
begin
  for f in select x.* from public.live_fx x where x.state = 'post'
           and exists (select 1 from public.comments c where c.pick_fx = x.id and c.pick ~ '^[GK][0-9]') loop
    perform public.forum_pick_settle(f);
  end loop;
end $$;
