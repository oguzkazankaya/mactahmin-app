-- Forumda İddaa'nın maç pazarları (kullanıcı isteği: "Normalde bu maça 1521 tane yasal bahis varken bizim uygulamada
-- neden 14 seçenek var") ve dilediği tahmin (kullanıcı kuralı: "Kullanıcı dilediği tahmini paylaşabilmeli").
-- forum_v55.sql'i de içerir (oyuncu tahmini); v55 uygulanmadıysa yalnızca bu dosya yeter. v56 / v57 taslaklarının yerine
-- geçer. Dosya yeniden çalıştırılabilir. Uygulama ve site `forum_pick_version()` 58 dönmeden yeni pazarları göstermez.
--
-- Kodlar (uygulama data/ForumPick.kt, site assets/m/pick.js ile aynı):
--   MS 1 X 2 | ÇŞ 1X 12 X2 | toplam gol U0.5..O5.5 | KG BY BN                     (v54: 1,5 / 2,5 / 3,5 ve ÇŞ, MS, KG)
--   İY sonucu IY.1 IY.X IY.2 | İY çifte şans IYC.1X IYC.12 IYC.X2 | İY/MS IM.11 .. IM.22 | 2. yarı 2Y.1 2Y.X 2Y.2
--   İY alt/üst IU0.5 .. IO2.5 | en çok gol olan yarı CY.1 CY.X CY.2 | yarı kazanır YK.E1 YK.E0 YK.D1 YK.D0
--   iki yarıyı da kazanır HY.E1 HY.E0 HY.D1 HY.D0 | ev / dep. alt/üst EU0.5 .. EO3.5, DU0.5 .. DO3.5
--   İY karşılıklı gol IKG.1 IKG.0 | İY skoru IS0-0 .. IS2-2 | 2. yarı alt/üst 2U0.5 .. 2O2.5 (toplam gol 6,5'e kadar)
--   gol yemeden kazanır GY.E1 GY.E0 GY.D1 GY.D0 | kalesini gole kapatır KS.E1 KS.E0 KS.D1 KS.D0
--   gol aralığı TA01 TA23 TA45 TA6 | tek / çift TEK CIFT | ilk gol IG.1 IG.0 IG.2 | fark FK.E3 FK.E2 FK.E1 FK.0 FK.D1 FK.D2 FK.D3
--   handikap HC01.1 .. HC30.2 ((0:1), (0:2), (0:3), (1:0), (2:0), (3:0)) | skor S0-0 .. S4-4
--   korner alt/üst CU7.5 .. CO11.5 | en çok korner CR.1 CR.X CR.2 | kart alt/üst KU2.5 .. KO5.5 | kırmızı kart KK.1 KK.0
--   penaltı PN.1 PN.0
--   oyuncu G<kimlik>:<kısa ad> gol atar, K<kimlik>:<kısa ad> kart görür (v55)
-- Birleşik: seçenekler ve oyuncu tahminleri dilediğince ("&" ile, en çok 8 parça; skorla belli olanlar birlikte olabilmeli).
--
-- Sonuç (İddaa kuralları; maç bitince live_fx tetikleyicisi comments.pick_hit'i yazar: 1 tuttu, 0 tutmadı, 2 iade):
--   90 dakika + uzatmalar (uzatma devreleri ve penaltı atışları sayılmaz); ilk yarı skoru API'nin devre skoru;
--   korner maç istatistiğinden (uzatmalı maçta iade: istatistik uzatmayı da sayar); kart sarı + kırmızı olaylarından;
--   penaltı: verilen penaltı (atılan ya da kaçan); ilk gol: olay listesindeki ilk gol (liste skorla uyuşmazsa iade);
--   maç iptal / ertelenip oynanmadıysa (CANC, ABD, AWD, WO) iade; gereken veri yoksa iade.
--   Birleşikte biri tutmadıysa tutmadı; iade olan parça sayılmaz, kalanların hepsi tuttuysa tuttu.

-- ---------------------------------------------------------------- v55: oyuncu tahmini
create or replace function public.forum_pick_player_ok(p text) returns boolean
language sql immutable set search_path = '' as $$
  select p ~ '^[GK][0-9]{1,10}:[^:&]{2,32}$'
     and split_part(p, ':', 2) !~ '[0-9<>"\\/@#_=+*!?%$;{}\[\]|~^`]'
     and split_part(p, ':', 2) !~ '[[:cntrl:]]'
     and split_part(p, ':', 2) !~* '(www|https?|\.(com|net|org|bet|io|me|tv|xyz))'
     and btrim(split_part(p, ':', 2)) = split_part(p, ':', 2)
     and not public.forum_profane(split_part(p, ':', 2));
$$;

alter table public.comments add column if not exists pick_hit smallint;  -- 1 tuttu, 0 tutmadı, 2 iade
create index if not exists comments_pick_fx on public.comments (pick_fx) where pick_fx is not null;

-- olay dakikası normal sürede mi ("37'", "45'+2'", "90'+5'" evet; "105'" uzatma devresi, hayır)
create or replace function public.fx_regular_minute(m text) returns boolean
language sql immutable set search_path = '' as $$
  select coalesce(nullif(substring(coalesce(m, '') from '^\s*([0-9]+)'), '')::int <= 90, false);
$$;

-- ---------------------------------------------------------------- seçenekler
-- v54'ün bildiği seçenekler (bunlar canlı skor tablosu olmadan da paylaşılabilir; istemci skordan da hesaplar)
create or replace function public.forum_pick_basic(x text) returns boolean
language sql immutable set search_path = '' as $$
  select x in ('1', 'X', '2', '1X', '12', 'X2', 'U1.5', 'O1.5', 'U2.5', 'O2.5', 'U3.5', 'O3.5', 'BY', 'BN');
$$;

create or replace function public.forum_pick_single(x text) returns boolean
language sql immutable set search_path = '' as $$
  select x in ('1', 'X', '2', '1X', '12', 'X2', 'BY', 'BN', 'TEK', 'CIFT', 'TA01', 'TA23', 'TA45', 'TA6',
               'CY.1', 'CY.X', 'CY.2', 'IG.1', 'IG.0', 'IG.2', 'KK.1', 'KK.0', 'PN.1', 'PN.0',
               'YK.E1', 'YK.E0', 'YK.D1', 'YK.D0', 'HY.E1', 'HY.E0', 'HY.D1', 'HY.D0',
               'FK.E3', 'FK.E2', 'FK.E1', 'FK.0', 'FK.D1', 'FK.D2', 'FK.D3', 'IKG.1', 'IKG.0',
               'GY.E1', 'GY.E0', 'GY.D1', 'GY.D0', 'KS.E1', 'KS.E0', 'KS.D1', 'KS.D0', 'CR.1', 'CR.X', 'CR.2')
      or x ~ '^[OU][0-6]\.5$' or x ~ '^I[OU][0-2]\.5$' or x ~ '^2[OU][0-2]\.5$' or x ~ '^[ED][OU][0-3]\.5$'
      or x ~ '^IS(0-0|1-0|0-1|1-1|2-0|0-2|2-1|1-2|2-2)$'
      or x ~ '^(IY|2Y)\.[1X2]$' or x ~ '^IYC\.(1X|12|X2)$' or x ~ '^IM\.[1X2][1X2]$'
      or x ~ '^HC(01|02|03|10|20|30)\.[1X2]$' or x ~ '^S[0-4]-[0-4]$'
      or x ~ '^C[OU]([7-9]|1[01])\.5$' or x ~ '^K[OU][2-5]\.5$';
$$;

-- tek seçeneğin sonucu: 1 tuttu, 0 tutmadı, null veri yok (iade)
--   h, a: 90 dakika skoru; hh, ha: ilk yarı; fg: ilk golü atan (1 ev, 2 deplasman, 0 gol yok);
--   co: toplam korner; ka: toplam kart; red: kırmızı kart çıktı mı; pen: penaltı verildi mi
-- v56 taslağının imzası (köşe vuruşu ev / dep ayrı geldi)
drop function if exists public.forum_pick_part(text, int, int, int, int, int, int, int, boolean, boolean);
create or replace function public.forum_pick_part(x text, h int, a int, hh int, ha int, fg int, ch int, cd int, ka int, red boolean, pen boolean)
returns smallint language plpgsql immutable set search_path = '' as $$
declare r boolean; l numeric; sh int; sa int; dx int; dy int; t text; co int := ch + cd;
begin
  if h is null or a is null then return null; end if;
  sh := h - hh; sa := a - ha; -- ikinci yarı (ilk yarı yoksa null)
  if x ~ '^[OU][0-9]\.5$' then
    l := substring(x from 2)::numeric; r := case left(x, 1) when 'O' then h + a > l else h + a < l end;
  elsif x ~ '^I[OU][0-9]\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then hh + ha > l else hh + ha < l end;
  elsif x ~ '^2[OU][0-9]\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then sh + sa > l else sh + sa < l end;
  elsif x ~ '^IS[0-9]-[0-9]$' then
    r := hh = substr(x, 3, 1)::int and ha = substr(x, 5, 1)::int;
  elsif x ~ '^E[OU][0-9]\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then h > l else h < l end;
  elsif x ~ '^D[OU][0-9]\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then a > l else a < l end;
  elsif x ~ '^C[OU][0-9]+\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then co > l else co < l end;
  elsif x ~ '^K[OU][0-9]\.5$' then
    l := substring(x from 3)::numeric; r := case substr(x, 2, 1) when 'O' then ka > l else ka < l end;
  elsif x ~ '^HC[0-9][0-9]\.' then
    dx := substr(x, 3, 1)::int; dy := substr(x, 4, 1)::int; t := split_part(x, '.', 2);
    r := case t when '1' then h + dx > a + dy when 'X' then h + dx = a + dy else h + dx < a + dy end;
  elsif x ~ '^S[0-9]-[0-9]$' then
    r := h = substr(x, 2, 1)::int and a = substr(x, 4, 1)::int;
  elsif x ~ '^IM\.' then
    r := (case substr(x, 4, 1) when '1' then hh > ha when 'X' then hh = ha else hh < ha end)
     and (case substr(x, 5, 1) when '1' then h > a when 'X' then h = a else h < a end);
  else
    r := case x
      when '1' then h > a when 'X' then h = a when '2' then h < a
      when '1X' then h >= a when '12' then h <> a when 'X2' then h <= a
      when 'BY' then h > 0 and a > 0 when 'BN' then h = 0 or a = 0
      when 'TEK' then (h + a) % 2 = 1 when 'CIFT' then (h + a) % 2 = 0
      when 'TA01' then h + a <= 1 when 'TA23' then h + a between 2 and 3 when 'TA45' then h + a between 4 and 5 when 'TA6' then h + a >= 6
      when 'FK.E3' then h - a >= 3 when 'FK.E2' then h - a = 2 when 'FK.E1' then h - a = 1 when 'FK.0' then h = a
      when 'FK.D1' then a - h = 1 when 'FK.D2' then a - h = 2 when 'FK.D3' then a - h >= 3
      when 'IY.1' then hh > ha when 'IY.X' then hh = ha when 'IY.2' then hh < ha
      when 'IYC.1X' then hh >= ha when 'IYC.12' then hh <> ha when 'IYC.X2' then hh <= ha
      when '2Y.1' then sh > sa when '2Y.X' then sh = sa when '2Y.2' then sh < sa
      when 'CY.1' then hh + ha > sh + sa when 'CY.X' then hh + ha = sh + sa when 'CY.2' then hh + ha < sh + sa
      when 'YK.E1' then hh > ha or sh > sa when 'YK.E0' then not (hh > ha or sh > sa)
      when 'YK.D1' then hh < ha or sh < sa when 'YK.D0' then not (hh < ha or sh < sa)
      when 'HY.E1' then hh > ha and sh > sa when 'HY.E0' then not (hh > ha and sh > sa)
      when 'HY.D1' then hh < ha and sh < sa when 'HY.D0' then not (hh < ha and sh < sa)
      when 'IG.1' then case when h + a = 0 then false else fg = 1 end
      when 'IG.2' then case when h + a = 0 then false else fg = 2 end
      when 'IG.0' then h + a = 0
      when 'IKG.1' then hh > 0 and ha > 0 when 'IKG.0' then hh = 0 or ha = 0
      when 'GY.E1' then h > a and a = 0 when 'GY.E0' then not (h > a and a = 0)
      when 'GY.D1' then a > h and h = 0 when 'GY.D0' then not (a > h and h = 0)
      when 'KS.E1' then a = 0 when 'KS.E0' then a > 0 when 'KS.D1' then h = 0 when 'KS.D0' then h > 0
      when 'CR.1' then ch > cd when 'CR.X' then ch = cd when 'CR.2' then ch < cd
      when 'KK.1' then red when 'KK.0' then not red
      when 'PN.1' then pen when 'PN.0' then not pen
    end;
  end if;
  return case when r is null then null when r then 1 else 0 end;
end; $$;

create or replace function public.forum_pick_ok(p text) returns boolean
language plpgsql immutable set search_path = '' as $$
declare parts text[]; x text; h int; a int; ok boolean; n int;
begin
  if p is null then return true; end if;
  -- üye dilediği tahmini paylaşır (kullanıcı kuralı): katalogdaki seçenekler ve oyuncu tahminleri dilediğince birleşir,
  -- en çok 8 parça, aynısı iki kez yok (istemci her gruptan birini ve olabilirliği de denetler)
  if char_length(p) > 400 then return false; end if;
  parts := string_to_array(p, '&');
  n := coalesce(array_length(parts, 1), 0);
  if n not between 1 and 8 then return false; end if;
  if (select count(distinct y) from unnest(parts) y) <> n then return false; end if;
  foreach x in array parts loop
    if x ~ '^[GK][0-9]' then
      if char_length(x) > 44 or not public.forum_pick_player_ok(x) then return false; end if;
    elsif not public.forum_pick_single(x) then
      return false;
    end if;
  end loop;
  -- skorla belli olan seçenekler birlikte gerçekleşebilmeli (ör. 1,5 Alt & KG Var olamaz)
  for h in 0..10 loop
    for a in 0..10 loop
      ok := true;
      foreach x in array parts loop
        if x !~ '^[GK][0-9]' then
          ok := ok and public.forum_pick_part(x, h, a, null, null, null, null, null, null, null, null) is distinct from 0;
        end if;
      end loop;
      if ok then return true; end if;
    end loop;
  end loop;
  return false;
end; $$;

-- istemcinin sürüm denetimi (58 ve üstü: bütün pazarlar, dilediğince birleşim)
create or replace function public.forum_pick_version() returns int
language sql immutable set search_path = '' as $$ select 58 $$;
grant execute on function public.forum_pick_version() to anon, authenticated;

-- ---------------------------------------------------------------- paylaşma denetimi
-- v54 + v55: maç başlamadan, ana yorumda, maç başına bir; oyuncu tahmini ve v54 dışındaki pazarlarda maç canlı skor
-- tablosunda olmalı (sonuç oradan yazılır)
create or replace function public.comments_pick_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare fx record; needs_fx boolean;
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
  needs_fx := new.pick ~ '^[GK][0-9]'
    or exists (select 1 from unnest(string_to_array(new.pick, '&')) x where not public.forum_pick_basic(x));
  if needs_fx and new.pick_fx is null then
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
    elsif needs_fx then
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

-- ---------------------------------------------------------------- sonuç
-- oyuncu tahmini (forum_v55.sql): 1 tuttu, 0 tutmadı, null oynamadı (iade); 90 dakika + uzatmalar, kendi kalesine gol ve
-- VAR'ın iptal ettiği gol sayılmaz, sarı ya da kırmızı kart
create or replace function public.forum_pick_player_hit(f public.live_fx, x text) returns smallint
language plpgsql stable security definer set search_path = '' as $$
declare pid int := substring(x from '^[GK]([0-9]+)')::int; ev jsonb := coalesce(f.events, '[]'::jsonb); n int;
begin
  -- oynadı mı: maçtaki dakikası (oyuncu istatistikleri), yoksa ilk 11'de ya da oyuna girdi
  if not (coalesce((f.pstats -> pid::text ->> 0)::int > 0, false)
      or exists (select 1 from jsonb_array_elements(coalesce(f.lineups, '[]'::jsonb)) t,
                   jsonb_array_elements(coalesce(t -> 'startXI', '[]'::jsonb)) s
                 where (s -> 'player' ->> 'id')::int = pid)
      or exists (select 1 from jsonb_array_elements(ev) e
                 where e ->> 'k' = 'deg' and ((e ->> 'pi')::int = pid or (e ->> 'ai')::int = pid))
      or exists (select 1 from jsonb_array_elements(ev) e
                 where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen', 'sari', 'kirmizi'))) then
    return null;
  end if;
  if left(x, 1) = 'G' then
    n := (select count(*) from jsonb_array_elements(ev) e
          where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen') and public.fx_regular_minute(e ->> 'm'))
       - (select count(*) from jsonb_array_elements(ev) e
          where (e ->> 'pi')::int = pid and e ->> 'k' = 'var' and e ->> 'd' ilike 'goal cancelled%'
            and public.fx_regular_minute(e ->> 'm'));
    return case when n > 0 then 1 else 0 end;
  end if;
  return case when exists (select 1 from jsonb_array_elements(ev) e
                           where (e ->> 'pi')::int = pid and e ->> 'k' in ('sari', 'kirmizi')
                             and public.fx_regular_minute(e ->> 'm')) then 1 else 0 end;
end; $$;
revoke all on function public.forum_pick_player_hit(public.live_fx, text) from public, anon, authenticated;

create or replace function public.forum_pick_settle(f public.live_fx) returns void
language plpgsql security definer set search_path = '' as $$
declare
  c record; won int; hit smallint; x text; r smallint;
  ev jsonb := coalesce(f.events, '[]'::jsonb);
  has_ev boolean := f.events is not null and jsonb_typeof(f.events) = 'array';
  extra boolean := f.status in ('AET', 'PEN');
  voided boolean := f.status in ('CANC', 'ABD', 'AWD', 'WO');
  h int; a int; fg int; ch int; cd int; ka int; red boolean; pen boolean; gh int; ga int;
begin
  if not voided and (f.state <> 'post' or coalesce(f.status, '') not in ('FT', 'AET', 'PEN')) then return; end if;
  -- 90 dakika skoru: uzatmalı maçta uzatma devrelerindeki goller çıkarılır
  h := f.home_score; a := f.away_score;
  if extra then
    if not has_ev then h := null; a := null;
    else
      h := h - (select count(*) from jsonb_array_elements(ev) e
                where e ->> 'k' in ('gol', 'pen', 'kk') and (e ->> 'h')::boolean and not public.fx_regular_minute(e ->> 'm'));
      a := a - (select count(*) from jsonb_array_elements(ev) e
                where e ->> 'k' in ('gol', 'pen', 'kk') and not (e ->> 'h')::boolean and not public.fx_regular_minute(e ->> 'm'));
    end if;
  end if;
  if has_ev then
    -- ilk gol: olay listesindeki normal süre golleri skorla uyuşuyorsa (VAR'ın iptal ettiği gol listede kaldıysa iade)
    gh := (select count(*) from jsonb_array_elements(ev) e where e ->> 'k' in ('gol', 'pen', 'kk') and (e ->> 'h')::boolean and public.fx_regular_minute(e ->> 'm'));
    ga := (select count(*) from jsonb_array_elements(ev) e where e ->> 'k' in ('gol', 'pen', 'kk') and not (e ->> 'h')::boolean and public.fx_regular_minute(e ->> 'm'));
    if gh = h and ga = a then
      fg := coalesce((select case when (e ->> 'h')::boolean then 1 else 2 end from jsonb_array_elements(ev) with ordinality t(e, o)
                      where e ->> 'k' in ('gol', 'pen', 'kk') and public.fx_regular_minute(e ->> 'm') order by o limit 1), 0);
    end if;
    ka := (select count(*) from jsonb_array_elements(ev) e where e ->> 'k' in ('sari', 'kirmizi') and public.fx_regular_minute(e ->> 'm'));
    red := exists (select 1 from jsonb_array_elements(ev) e where e ->> 'k' = 'kirmizi' and public.fx_regular_minute(e ->> 'm'));
    pen := exists (select 1 from jsonb_array_elements(ev) e where e ->> 'k' in ('pen', 'kp') and public.fx_regular_minute(e ->> 'm'));
  end if;
  if not extra then
    ch := public.jnum(f.home_stats -> 'Corner Kicks'); cd := public.jnum(f.away_stats -> 'Corner Kicks');
  end if;
  for c in select y.id, y.pick, y.pick_hit from public.comments y where y.pick_fx = f.id and y.pick is not null loop
    if voided then
      hit := 2;
    else
      -- birleşikte (İddaa'daki gibi): biri tutmadıysa 0; sonucu belli olmayan / oynamayan parça sayılmaz (iade), kalanların
      -- hepsi tuttuysa 1; hiçbiri sayılmadıysa iade
      hit := 2; won := 0;
      foreach x in array string_to_array(c.pick, '&') loop
        if x ~ '^[GK][0-9]' then r := public.forum_pick_player_hit(f, x);
        else r := public.forum_pick_part(x, h, a, f.ht_home, f.ht_away, fg, ch, cd, ka, red, pen);
        end if;
        if r = 0 then hit := 0; exit; end if;
        if r = 1 then won := won + 1; end if;
      end loop;
      if hit <> 0 and won > 0 then hit := 1; end if;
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
  if (new.state = 'post' or new.status in ('CANC', 'ABD', 'AWD', 'WO'))
     and (tg_op = 'INSERT' or old.events is distinct from new.events or old.status is distinct from new.status
          or old.pstats is distinct from new.pstats or old.state is distinct from new.state
          or old.home_score is distinct from new.home_score or old.away_score is distinct from new.away_score
          or old.ht_home is distinct from new.ht_home or old.ht_away is distinct from new.ht_away
          or old.home_stats is distinct from new.home_stats or old.away_stats is distinct from new.away_stats) then
    perform public.forum_pick_settle(new);
  end if;
  return null;
end; $$;
drop trigger if exists live_fx_pick_settle on public.live_fx;
create trigger live_fx_pick_settle after insert or update on public.live_fx
  for each row execute function public.live_fx_pick_settle();

-- dosya uygulanmadan önce biten maçlar
do $$
declare f public.live_fx;
begin
  for f in select x.* from public.live_fx x where (x.state = 'post' or x.status in ('CANC', 'ABD', 'AWD', 'WO'))
           and exists (select 1 from public.comments c where c.pick_fx = x.id and c.pick is not null) loop
    perform public.forum_pick_settle(f);
  end loop;
end $$;
