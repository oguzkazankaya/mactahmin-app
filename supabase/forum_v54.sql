-- Forumda tahmin paylaşma (kullanıcı isteği): üye yorumuna maç tahmini ekler ("MS 1 & KG VAR"), yorumun başında başlık olarak görünür.
-- Kurallar: yalnızca maç başlamadan, yalnızca ana yorumda (yanıtta değil), maç başına üye başına bir tahmin.
-- Kodlar uygulamadaki data/ForumPick.kt ve site forum.js PICK ile aynı: gruplar sırasıyla "&" ile:
--   maç sonucu 1 X 2 1X 12 X2 | toplam gol U1.5 O1.5 U2.5 O2.5 U3.5 O3.5 | karşılıklı gol BY BN
-- Yalnızca piyasada olan tahmin (kullanıcı kuralı): tek seçenek ya da MS (1 / X / 2) & 1,5 / 2,5 Alt-Üst, MS & KG,
-- 2,5 Alt-Üst & KG; çifte şans ve 3,5 hiçbir şeyle birleşmez, üçlü yok. Dosya yeniden çalıştırılabilir.
-- Uygulama ve site sütun yokken + düğmesini göstermez; bu dosya uygulanınca kendiliğinden açılır.

create or replace function public.forum_pick_ok(p text) returns boolean
language plpgsql immutable set search_path = '' as $$
declare parts text[]; x text; g int; seen int[] := '{}'; h int; a int; ok boolean;
begin
  if p is null then return true; end if;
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

alter table public.comments add column if not exists pick text;
alter table public.comments add column if not exists pick_fx bigint;   -- API-Football maç kimliği (canlı skor tablosunda varsa denetim ondan)
alter table public.comments add column if not exists pick_ko timestamptz; -- maçın başlama zamanı
alter table public.comments drop constraint if exists comments_pick_format;
alter table public.comments add constraint comments_pick_format check (public.forum_pick_ok(pick));
create unique index if not exists comments_one_pick on public.comments (match_key, user_id) where pick is not null;

grant insert (match_key, body, parent_id, pick, pick_fx, pick_ko) on public.comments to authenticated;

-- tetikleyiciler ad sırasıyla çalışır: comments_before_insert, comments_cooldown, comments_filter, bu, comments_spam_guard
create or replace function public.comments_pick_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare fx record;
begin
  if new.pick is null then
    new.pick_fx := null;
    new.pick_ko := null;
    return new;
  end if;
  if new.parent_id is not null then
    raise exception 'pick_reply';
  end if;
  -- maçın başlama zamanı: canlı skor tablosunda maç varsa oradan (esas), yoksa uygulamanın bildirdiği
  if new.pick_fx is not null then
    select x.state, x.kickoff, x.comp into fx from public.live_fx x where x.id = new.pick_fx;
    if found then
      if fx.comp is distinct from split_part(new.match_key, '|', 1) or fx.state <> 'pre' then
        raise exception 'pick_closed';
      end if;
      new.pick_ko := coalesce(fx.kickoff, new.pick_ko);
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
