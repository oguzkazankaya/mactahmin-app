-- Forum v47: kullanıcı adı süzgeci, ortak forum, profil fotoğrafı, şikâyet seçenekleri, arka arkaya yorum sınırı
-- Supabase > SQL Editor > New query: bu dosyanın tamamını yapıştırıp "Run" deyin. (push_v31.sql'deki forum_norm / forum_profane gerekir.)

-- 1) Ortak forum: yorumlar en yeniden eskiye, 50'şer 50'şer istenir (created_at < son görülen).
--    Bu dizinle toplam yorum sayısı ne olursa olsun her istek yalnızca 50 satır okur.
create index if not exists comments_created on public.comments (created_at desc);

-- 2) Kullanıcı adı süzgeci (kullanıcı kararı): küfürlü adlar ve yalnızca takım adından oluşan adlar
--    ("Fenerbahce", "Galatasaray", "Real_Madrid") alınamaz. Karşılaştırmada büyük / küçük harf, "_" ve "." yok sayılır;
--    rakam eklenmiş ad ("fenerbahce1907") serbest. Takım listesi: lig ve Avrupa kupası takımları
--    (tools/forum/team_names.py ile üretildi; sezon değişince yeniden üretilip yalnızca bu insert çalıştırılabilir).
create table if not exists public.reserved_team_names (name text primary key);
alter table public.reserved_team_names enable row level security;
revoke all on public.reserved_team_names from anon, authenticated;
insert into public.reserved_team_names (name) values
('1fcheidenheim1846'),('1fckoln'),('1fcmagdeburg'),('1fcnurnberg'),('1fcunionberlin'),('1fsvmainz05'),
('aalborg'),('aberdeen'),('acmilan'),('adanademirspor'),('addemirspor'),('aekathens'),('aekatina'),
('aeklarnaca'),('aeklarnaka'),('afcbournemouth'),('agf'),('agfaarhus'),('ajaccio'),('ajauxerre'),('ajax'),
('ajaxamsterdam'),('alanyaspor'),('alashkert'),('alaves'),('albacete'),('alcorcon'),('almeria'),('amedsfk'),
('amedspor'),('amiens'),('anderlecht'),('andorra'),('angers'),('ankaragucu'),('annecy'),('anorthosis'),
('antalyaspor'),('antwerp'),('apoel'),('apoelnicosia'),('apollonlimassol'),('araratarmenia'),('arezzo'),
('arles'),('arminiabielefeld'),('arsenal'),('ascoli'),('asmonaco'),('asnancylorraine'),('asroma'),
('assaintetienne'),('astana'),('asterastripolis'),('astonvilla'),('astragiurgiu'),('atalanta'),('athbilbao'),
('athletic'),('athleticbilbao'),('athleticclub'),('athmadrid'),('atletico'),('atleticomadrid'),('augsburg'),
('austriavienna'),('auxerre'),('avellino'),('azalkmaar'),('ballkani'),('bandirmaspor'),('barcelona'),
('barcelonab'),('bari'),('basaksehir'),('basel'),('bateborisov'),('batmanpetrolspor'),('bayerleverkusen'),
('bayern'),('bayernmunich'),('bayernmunih'),('belenenses'),('benevento'),('benfica'),('besiktas'),('betis'),
('bielefeld'),('birmingham'),('birminghamcity'),('bkhacken'),('blackburn'),('blackburnrovers'),('blackpool'),
('bochum'),('bodoglimt'),('bodrum'),('bodrumfk'),('bodrumspor'),('bologna'),('bolton'),('boltonwanderers'),
('boluspor'),('boracbanjaluka'),('bordeaux'),('boro'),('borussiadortmund'),('boulogne'),('bournemouth'),
('braga'),('brann'),('braunschweig'),('breiablik'),('breidablik'),('bremen'),('brentford'),('brescia'),
('brest'),('brighton'),('brightonhovealbion'),('bristolcity'),('brondby'),('burgos'),('burnley'),
('bursaspor'),('buyuksehyr'),('cadiz'),('caen'),('cagliari'),('cardiff'),('cardiffcity'),('carpi'),
('carrarese'),('cartagena'),('castellon'),('catania'),('catanzaro'),('caykurrizespor'),('cdsabadell'),
('celje'),('celta'),('celtab'),('celtafortuna'),('celtavigo'),('celtic'),('cerclebrugge'),('cerclebruggeksv'),
('cesena'),('ceuta'),('cfr1907cluj'),('chamoisniortais'),('chamoisniortaisfc'),('charlton'),
('charltonathletic'),('chateauroux'),('chelsea'),('chievo'),('clermont'),('clermontfoot'),('clubbrugge'),
('cologne'),('como'),('cordoba'),('corum'),('corumfk'),('cottbus'),('coventry'),('coventrycity'),('cpalace'),
('cremonese'),('crystalpalace'),('cskamoscow'),('cskasofia'),('cskasofya'),('culturalleonesa'),('darmstadt'),
('darmstadt98'),('ddresden'),('denizlispor'),('deportivo'),('deportivolacoruna'),('derby'),('derbycounty'),
('dijon'),('dijonfco'),('dinamokiev'),('dinamominsk'),('dinamomoscow'),('dinamozagreb'),('djurgarden'),
('dnipro'),('dnipro1'),('dniprodnipropetrovsk'),('dortmund'),('dresden'),('drita'),('dritagjilan'),
('dundalk'),('dunkerque'),('dynamodresden'),('dynamokyiv'),('ebraunschweig'),('egnatia'),('eibar'),
('einfrankfurt'),('eintrachtfrankfurt'),('elche'),('eldense'),('elfsborg'),('elversberg'),('empoli'),
('energiecottbus'),('erzurum'),('erzurumbb'),('erzurumspor'),('erzurumsporfk'),('esenlererokspor'),
('espanol'),('espanyol'),('estoril'),('everton'),('eviantg'),('eyupspor'),('f91dudelange'),
('fatihkaragumruk'),('fcandorra'),('fcastana'),('fcastragiurgiu'),('fcaugsburg'),('fcbasel'),('fccologne'),
('fcheidenheim'),('fcistres'),('fckobenhavn'),('fckoln'),('fclugano'),('fcmidtjylland'),('fcnordsjaelland'),
('fcporto'),('fcsb'),('fcsion'),('fcspartaktrnava'),('fcstpauli'),('fcthun'),('fctwente'),('fcutrecht'),
('fcvaduz'),('fczoryaluhansk'),('fczurich'),('fehervar'),('fehervarfc'),('fenerbahce'),('ferencvaros'),
('feyenoord'),('feyenoordrotterdam'),('fiorentina'),('fkpartizan'),('fkqarabag'),('fktsc'),
('fkzalgirisvilnius'),('floratallinn'),('fortunadusseldorf'),('frankfurt'),('freiburg'),('frosinone'),
('fulham'),('galatasaray'),('gaziantep'),('gaziantepfk'),('genclerbirli'),('genclerbirligi'),('genk'),
('genoa'),('gent'),('getafe'),('gijon'),('gimnasticdetarragona'),('girona'),('gladbach'),('goaheadeagles'),
('goztep'),('goztepe'),('granada'),('grenoble'),('greutherfurth'),('groningen'),('guingamp'),('hacken'),
('hajduksplit'),('hamburg'),('hamburger'),('hamburgersv'),('hamburgsv'),('hamrunspartans'),('hannover'),
('hannover96'),('hapoelbeer'),('hapoelbeersheva'),('hatayspor'),('heartofmidlothian'),('hearts'),
('heidenheim'),('heidenheim1846'),('hellasverona'),('hercules'),('hertha'),('herthaberlin'),('hjkhelsinki'),
('hoffenheim'),('holsteinkiel'),('huddersfield'),('huesca'),('hull'),('hullcity'),('iberia1999'),
('ifelfsborg'),('igdir'),('igdirfk'),('inter'),('interclubdescaldes'),('interdescaldes'),('intermilan'),
('internazionale'),('ipswich'),('ipswichtown'),('istanbulbasaksehir'),('istanbulbb'),('istanbulspor'),
('istres'),('jablonec'),('jagielloniabialystok'),('juventus'),('juvestabia'),('kaagent'),('kairatalmati'),
('kairatalmaty'),('kaiserslautern'),('karabag'),('karagumruk'),('karlsruhe'),('karlsruher'),('karlsruhersc'),
('kasimpasa'),('kaunozalgiris'),('kayserispor'),('keciorengucu'),('kfshkendija'),('kizilyildiz'),
('kobenhavn'),('kocaelispor'),('koln'),('konyaspor'),('kopenhag'),('krasnodar'),('kups'),('kupskuopio'),
('lacoruna'),('larne'),('lask'),('lasklinz'),('laspalmas'),('lausannesport'),('lausannesports'),('laval'),
('lazio'),('lecce'),('lechpoznan'),('leeds'),('leedsunited'),('leganes'),('legiavarsova'),('legiawarsaw'),
('lehavre'),('lehavreac'),('leicester'),('leicestercity'),('lemans'),('lens'),('levante'),('leverkusen'),
('levskisofia'),('levskisofya'),('lille'),('lilleosc'),('lillestrom'),('lincoln'),('lincolncity'),
('lincolnredimps'),('liverpool'),('livorno'),('lokeren'),('lokomotivmoscow'),('lorca'),('lorcafc'),
('lorient'),('ludogorets'),('ludogoretsrazgrad'),('lugano'),('lugo'),('luton'),('lutontown'),('lyon'),
('maccabihaifa'),('maccabitelaviv'),('magdeburg'),('mainz'),('mainz05'),('malaga'),('mallorca'),('malmo'),
('malmoff'),('manchestercity'),('manchesterunited'),('mancity'),('manisa'),('manisafk'),('mantova'),
('manunited'),('manutd'),('mardin1969'),('maribor'),('marseille'),('metalist'),('metz'),('mgladbach'),
('middlesbrough'),('midtjylland'),('milan'),('millwall'),('mirandes'),('mjallby'),('mjallbyaif'),
('mladaboleslav'),('modena'),('molde'),('monaco'),('montpellier'),('monza'),('muglaspor'),('mura'),('nancy'),
('nancylorraine'),('nantes'),('napoli'),('necnijmegen'),('newcastle'),('newcastleunited'),('nice'),('nimes'),
('nkcelje'),('nordsjaelland'),('norwich'),('norwichcity'),('nottinghamforest'),('nottmforest'),('novara'),
('numancia'),('nurnberg'),('oficrete'),('ofigirit'),('ogcnice'),('oleksandria'),('olimpijaljubljana'),
('olympiacos'),('olympiakos'),('olympiquedemarseille'),('olympiquelyonnais'),('omonia'),('omonianicosia'),
('osasuna'),('osnabruck'),('ostersunds'),('ostersundsfk'),('otelul'),('oviedo'),('paderborn'),('paderborn07'),
('padova'),('pafos'),('palermo'),('panathinaikos'),('paok'),('paris'),('parisfc'),('parissaintgermain'),
('parissg'),('parma'),('partizan'),('pau'),('paufc'),('pendikspor'),('pescara'),('petrocub'),('pisa'),
('porto'),('portsmouth'),('preston'),('prestonnorthend'),('psg'),('psveindhoven'),('pyunikyerevan'),
('qabala'),('qarabag'),('qpr'),('queensparkrangers'),('quevillyrouen'),('racing'),('racinggenk'),
('racingsantander'),('rakowczestochowa'),('randers'),('randersfc'),('rangers'),('rapidvienna'),
('rapidviyana'),('rayo'),('rayovallecano'),('rbleipzig'),('rbsalzburg'),('rcceltafortuna'),('rclens'),
('realbetis'),('realmadrid'),('realoviedo'),('realsociedad'),('realsociedadii'),('realvalladolid'),
('redbullsalzburg'),('redstar'),('redstar93'),('redstarbelgrade'),('redstarfc'),('redstarfc93'),
('regensburg'),('reims'),('rennes'),('reus'),('rfs'),('riga'),('rigafc'),('rigasfutbolaskola'),('rijeka'),
('rioave'),('rizespor'),('robursiena'),('rodez'),('rodezaveyron'),('roma'),('rosenborg'),('rotherham'),
('rubin'),('sabadell'),('sabah'),('sabahfk'),('sahtardonetsk'),('saintetienne'),('salernitana'),('sampdoria'),
('samsunspor'),('santander'),('sariyer'),('sarpsborg08ff'),('sassuolo'),('scfreiburg'),('schalke'),
('schalke04'),('scpaderborn07'),('sedan'),('sevilla'),('sevillaatletico'),('shakhtardonetsk'),
('shamrockrovers'),('sheffieldunited'),('sheffieldutd'),('sheffieldweds'),('shelbourne'),('sherifftiraspol'),
('shkendija'),('sigmaolomouc'),('silkeborg'),('sinttruiden'),('sinttruidense'),('sion'),('sivasspor'),
('skbrann'),('skenderbeukorce'),('sksturmgraz'),('slaviaprag'),('slaviaprague'),('slovacko'),
('slovanbratislava'),('slovanliberec'),('sochaux'),('sociedad'),('sociedadb'),('southampton'),('spal'),
('spartakmoscow'),('spartaktrnava'),('spartaprag'),('spartaprague'),('spgijon'),('sporting'),('sportingcp'),
('sportinggijon'),('sportinglizbon'),('spurs'),('spvgggreutherfurth'),('stadebrestois'),('stadedereims'),
('stadelaval'),('staderennais'),('standardliege'),('stetienne'),('stgallen'),('stoke'),('stokecity'),
('stpauli'),('strasbourg'),('sturmgraz'),('stuttgart'),('sudtirol'),('sunderland'),('svdarmstadt98'),
('svelversberg'),('swansea'),('swanseacity'),('tenerife'),('thenewsaints'),('thun'),('torino'),('torreense'),
('tottenham'),('tottenhamhotspur'),('toulouse'),('trabzonspor'),('troyes'),('tsc'),('tscbackatopola'),
('tsghoffenheim'),('twente'),('ucammurcia'),('udinese'),('umraniyespor'),('unionberlin'),
('unionsaintgilloise'),('unionstgilloise'),('universitateacraiova'),('usavellino'),('utrecht'),('vaduz'),
('valencia'),('valenciennes'),('valladolid'),('vallecano'),('vannesoc'),('vanspor'),('vardarskopje'),
('venezia'),('verona'),('vfbstuttgart'),('vflbochum'),('vflosnabruck'),('vflwolfsburg'),('vicenza'),
('viking'),('vikingfk'),('vikingurreykjavik'),('viktoriaplzen'),('villarreal'),('villarrealb'),
('virtusentella'),('vitesse'),('vitoriadeguimaraes'),('vitoriaguimaraes'),('vorsklapoltava'),('watford'),
('wehen'),('werderbremen'),('westbrom'),('westbromwichalbion'),('westham'),('westhamunited'),
('wiganathletic'),('wolfsberger'),('wolfsbergerac'),('wolfsburg'),('wolves'),('wrexham'),('youngboys'),
('zalgirisvilnius'),('zaragoza'),('zenitsaintpetersburg'),('zlin'),('zoryaluhansk'),('zrinjskimostar'),
('zultewaregem'),('zurich')
on conflict do nothing;

-- Adın sorunu: 'profane' (küfür), 'reserved' (yönetici / site adına benzeyen), 'team' (yalnızca takım adı) ya da null
create or replace function public.username_banned(u text) returns text
language sql stable security definer set search_path = '' as $$
  with x as (select coalesce(u, '') as raw, regexp_replace(lower(coalesce(u, '')), '[_.]', '', 'g') as flat)
  select case
    -- kısa küfürler ayrı kelime olarak ("amk_34"), uzun kökler adın herhangi bir yerinde ("xxorospuxx", "s1kt1r")
    when public.forum_profane(regexp_replace(x.raw, '[_.]', ' ', 'g'))
      or public.forum_norm(x.flat) ~ '(orospu|orspu|siktir|sikerim|sikeyim|sikis|sikik|sikici|amcik|amina|yarak|pezevenk|gavat|kahpe|kaltak|surtuk|yavsak|ibne|gotver|gotlek)'
      or public.forum_norm(regexp_replace(x.flat, '[0-9]', '', 'g')) ~ '(orospu|orspu|siktir|sikerim|sikeyim|sikis|sikik|sikici|amcik|amina|yarak|pezevenk|gavat|kahpe|kaltak|surtuk|yavsak|ibne|gotver|gotlek)'
      then 'profane'
    when x.flat ~ '^santralive' or x.flat ~ '^(santra|admin|administrator|supervisor|yonetici|yonetim|moderator|mod|destek|support)[0-9]*$'
      then 'reserved'
    when exists (select 1 from public.reserved_team_names r where r.name = x.flat)
      then 'team'
  end from x;
$$;
revoke all on function public.username_banned(text) from public;

-- Kayıttan önce: null (uygun) | 'taken' | 'profane' | 'reserved' | 'team'
create or replace function public.username_check(u text) returns text
language sql stable security definer set search_path = '' as $$
  select coalesce(public.username_banned(u),
    case when exists (select 1 from public.profiles p where lower(p.username) = lower(u)) then 'taken' end);
$$;
revoke all on function public.username_check(text) from public;
grant execute on function public.username_check(text) to anon, authenticated;

-- Eski sürümler bunu soruyor: yasaklı ad da "alınmış" görünür
create or replace function public.username_available(u text) returns boolean
language sql stable security definer set search_path = '' as $$
  select public.username_check(u) is null;
$$;
revoke all on function public.username_available(text) from public;
grant execute on function public.username_available(text) to anon, authenticated;

-- Asıl engel: kayıtta profil yazılırken (eski sürümler ve doğrudan API istekleri de geçemez)
create or replace function public.profiles_username_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare why text := public.username_banned(new.username);
begin
  if why is not null then
    raise exception 'username_%', why;
  end if;
  return new;
end; $$;
drop trigger if exists profiles_username_check on public.profiles;
create trigger profiles_username_check before insert or update of username on public.profiles
  for each row execute function public.profiles_username_check();

-- Var olan üyeler etkilenmez. Süzgece takılan eski adları görmek için:
--   select username, public.username_banned(username) from public.profiles where public.username_banned(username) is not null;

-- 3) Profil fotoğrafı (kullanıcı kararı): üye isterse fotoğraf ekler; forumda, üye kartında ve Hesabım'da
--    seviyesinin renginde çerçeveyle görünür. Dosya herkese açık "avatars" deposunda <üye kimliği>/<rastgele>.jpg
--    (telefonda / tarayıcıda 256 piksel kareye küçültülmüş JPEG, en fazla 200 KB); profilde yalnızca yolu durur.
alter table public.profiles add column if not exists avatar text;
alter table public.profiles add column if not exists avatar_at timestamptz;
grant select (id, username, created_at, avatar) on public.profiles to anon, authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', true, 204800, array['image/jpeg', 'image/webp'])
on conflict (id) do update set public = true, file_size_limit = 204800, allowed_mime_types = array['image/jpeg', 'image/webp'];
drop policy if exists "üye kendi fotoğrafını yükler" on storage.objects;
create policy "üye kendi fotoğrafını yükler" on storage.objects for insert to authenticated
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists "üye kendi fotoğrafını görür" on storage.objects;
create policy "üye kendi fotoğrafını görür" on storage.objects for select to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists "üye kendi fotoğrafını siler" on storage.objects;
create policy "üye kendi fotoğrafını siler" on storage.objects for delete to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);

-- Yüklenen dosya profile bağlanır (null: fotoğrafı kaldır). Eski dosyayı uygulama / site siler.
create or replace function public.set_avatar(p text) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  if p is not null then
    if public.is_banned(auth.uid()) then raise exception 'banned'; end if;
    if split_part(p, '/', 1) <> auth.uid()::text or p !~ '^[0-9a-f-]{36}/[A-Za-z0-9_-]{8,64}\.(jpg|webp)$' then
      raise exception 'bad_path';
    end if;
    if not exists (select 1 from storage.objects o where o.bucket_id = 'avatars' and o.name = p) then
      raise exception 'avatar_missing';
    end if;
  end if;
  update public.profiles set avatar = p, avatar_at = case when p is null then null else now() end where id = auth.uid();
end; $$;
revoke all on function public.set_avatar(text) from public;
grant execute on function public.set_avatar(text) to authenticated;

-- Seviye sayıları + fotoğraf (level_v46.sql'deki fonksiyonun yerine; dönüş tipi değiştiği için önce silinir)
drop function if exists public.member_stats(uuid[]);
create or replace function public.member_stats(uids uuid[])
returns table (user_id uuid, comments int, likes int, points int, since timestamptz, avatar text)
language sql stable security definer set search_path = '' as $$
  with u as (select distinct x as id from unnest(uids[1:200]) as x where x is not null),
  per_hour as (select c.user_id, date_trunc('hour', c.created_at) as h, count(*) as n
    from public.comments c join u on u.id = c.user_id where not c.hidden group by c.user_id, h),
  cm as (select p.user_id, sum(p.n)::int as total, count(*)::int as counted from per_hour p group by p.user_id),
  lk as (select c.user_id, count(*)::int as n from public.comments c join u on u.id = c.user_id
    join public.comment_likes l on l.comment_id = c.id where not c.hidden and l.user_id <> c.user_id group by c.user_id)
  select pr.id, coalesce(cm.total, 0), coalesce(lk.n, 0), coalesce(cm.counted, 0) + coalesce(lk.n, 0), pr.created_at, pr.avatar
  from public.profiles pr join u on u.id = pr.id left join cm on cm.user_id = pr.id left join lk on lk.user_id = pr.id;
$$;
revoke all on function public.member_stats(uuid[]) from public;
grant execute on function public.member_stats(uuid[]) to anon, authenticated;

-- 4) Şikâyet seçenekleri: "Uygunsuz ad" ve "Uygunsuz profil fotoğrafı" yorumu gizlemez (yorumun kendisi suçlu değil);
--    yönetici panelinde görünür. Fotoğrafı 3 farklı üye şikâyet edince fotoğraf kendiliğinden kalkar
--    (yalnızca fotoğraf yüklendikten sonraki şikâyetler sayılır).
create or replace function public.reports_after_insert() returns trigger
language plpgsql security definer set search_path = '' as $$
declare author uuid;
begin
  if new.reason = 'Uygunsuz profil fotoğrafı' then
    author := (select c.user_id from public.comments c where c.id = new.comment_id);
    if (select count(distinct r.user_id) from public.comment_reports r
          join public.comments c on c.id = r.comment_id
          join public.profiles p on p.id = c.user_id
        where c.user_id = author and r.reason = new.reason and p.avatar is not null and r.created_at >= p.avatar_at) >= 3 then
      update public.profiles set avatar = null, avatar_at = null where id = author;
    end if;
    return new;
  end if;
  if new.reason = 'Uygunsuz ad' then
    return new;
  end if;
  if (select count(*) from public.comment_reports r where r.comment_id = new.comment_id
        and r.reason not in ('Uygunsuz ad', 'Uygunsuz profil fotoğrafı')) >= 3 then
    update public.comments set hidden = true where id = new.comment_id;
  end if;
  return new;
end; $$;

-- Yönetici: fotoğrafı kaldır / uygunsuz adı "uye123456" biçiminde yeni bir adla değiştir (yorumlardaki ad da)
create or replace function public.admin_clear_avatar(uid uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  update public.profiles set avatar = null, avatar_at = null where id = uid;
end; $$;
revoke all on function public.admin_clear_avatar(uuid) from public;
grant execute on function public.admin_clear_avatar(uuid) to authenticated;

create or replace function public.admin_reset_username(uid uuid) returns text
language plpgsql security definer set search_path = '' as $$
declare n text;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  loop
    n := 'uye' || lpad((floor(random() * 1000000))::int::text, 6, '0');
    exit when not exists (select 1 from public.profiles p where lower(p.username) = n);
  end loop;
  update public.profiles set username = n where id = uid;
  update public.comments set username = n where user_id = uid;
  return n;
end; $$;
revoke all on function public.admin_reset_username(uuid) from public;
grant execute on function public.admin_reset_username(uuid) to authenticated;

-- 5) Arka arka yorum sınırı (kullanıcı kararı; spam): maç forumları herkese açık kalır (yalnızca ortak forum
--    ekranı üyelere açık; o da uygulama / sitede, veri zaten maç forumlarında açık).
--    - 2 dakikada 3 ya da 10 dakikada 9 yorum: uygulama / site uyarır ("Arka arkaya çok fazla yorum yazıyorsun ...").
--    - 2 dakikada 5 ya da 10 dakikada 12 yorum: yazma molası; her ihlalde uzar: 5 dk, 15 dk, 1 saat, 6 saat, 24 saat.
--    - İhlal sayısı her pazartesi 00:00'da (Türkiye) sıfırlanır. Moladan önceki yorumlar sonraki hesaba katılmaz.
--    Mola, sınırı aşan yorum kaydedildikten sonra başlar (istisna fırlatan tetikleyici kaydı geri alırdı); molada
--    gönderilen yorum 'comment_timeout <bitiş>' hatasıyla reddedilir (eski sürümler de geçemez).
create table if not exists public.comment_timeouts (
  user_id uuid primary key references auth.users (id) on delete cascade,
  week date not null,
  strikes int not null default 0,
  until timestamptz
);
alter table public.comment_timeouts enable row level security;
revoke all on public.comment_timeouts from anon, authenticated;

create or replace function public.comment_timeout_len(n int) returns interval
language sql immutable set search_path = '' as $$
  select case when n <= 1 then interval '5 minutes' when n = 2 then interval '15 minutes'
              when n = 3 then interval '1 hour' when n = 4 then interval '6 hours' else interval '24 hours' end;
$$;

-- Bu haftanın başı (pazartesi, Türkiye saati)
create or replace function public.comment_week() returns date
language sql stable set search_path = '' as $$
  select date_trunc('week', now() at time zone 'Europe/Istanbul')::date;
$$;

-- Son moladan sonraki yorum sayıları (2 ve 10 dakika)
create or replace function public.comment_burst(uid uuid, out n2 int, out n10 int)
language sql stable security definer set search_path = '' as $$
  select count(*) filter (where c.created_at > now() - interval '2 minutes')::int,
         count(*)::int
  from public.comments c
  where c.user_id = uid and c.created_at > now() - interval '10 minutes'
    and c.created_at > coalesce((select t.until from public.comment_timeouts t where t.user_id = uid), '-infinity');
$$;
revoke all on function public.comment_burst(uuid) from public, anon, authenticated;

-- Molada yazılan yorum reddedilir (ad sırasıyla comments_before_insert'ten sonra, comments_filter'dan önce çalışır)
create or replace function public.comments_cooldown() returns trigger
language plpgsql security definer set search_path = '' as $$
declare u timestamptz;
begin
  u := (select t.until from public.comment_timeouts t where t.user_id = new.user_id);
  if u is not null and u > now() then
    raise exception 'comment_timeout %', to_char(u at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"');
  end if;
  return new;
end; $$;
drop trigger if exists comments_cooldown on public.comments;
create trigger comments_cooldown before insert on public.comments
  for each row execute function public.comments_cooldown();

-- Kaydedilen yorum sınırı aştıysa mola başlar
create or replace function public.comments_spam_check() returns trigger
language plpgsql security definer set search_path = '' as $$
declare b record; wk date := public.comment_week(); n int;
begin
  b := public.comment_burst(new.user_id);
  if b.n2 >= 5 or b.n10 >= 12 then
    n := coalesce((select t.strikes from public.comment_timeouts t where t.user_id = new.user_id and t.week = wk), 0) + 1;
    insert into public.comment_timeouts as t (user_id, week, strikes, until)
      values (new.user_id, wk, n, now() + public.comment_timeout_len(n))
      on conflict (user_id) do update set week = excluded.week, strikes = excluded.strikes, until = excluded.until;
  end if;
  return null;
end; $$;
drop trigger if exists comments_spam_check on public.comments;
create trigger comments_spam_check after insert on public.comments
  for each row execute function public.comments_spam_check();

-- Uygulama / site yorumdan sonra sorar: { "until": mola bitişi ya da null, "warn": uyarı gösterilsin mi }
create or replace function public.my_comment_status() returns json
language plpgsql stable security definer set search_path = '' as $$
declare u timestamptz; b record;
begin
  if auth.uid() is null then return json_build_object('until', null, 'warn', false); end if;
  u := (select t.until from public.comment_timeouts t where t.user_id = auth.uid());
  if u is not null and u > now() then return json_build_object('until', u, 'warn', false); end if;
  b := public.comment_burst(auth.uid());
  return json_build_object('until', null, 'warn', b.n2 >= 3 or b.n10 >= 9);
end; $$;
revoke all on function public.my_comment_status() from public, anon;
grant execute on function public.my_comment_status() to authenticated;

-- 6) Fotoğraf ve hesap dosyası temizliği (kullanıcı kararı: hemen ve kendiliğinden):
--    - profil fotoğrafı kaldırılınca / değiştirilince (üye, yönetici ya da 3 şikâyet) eski dosya hemen silinir;
--    - hesap silinince üyenin bütün fotoğrafları ve hata bildirimleri (ekleriyle) silinir (yorum, beğeni, favori,
--      bildirim kaydı, engel, yazma molası kayıtları zaten hesapla birlikte siliniyor);
--    - saatte bir yedek tarama: hiçbir profile bağlı olmayan 1 saatten eski fotoğraflar (yarıda kalan yüklemeler).
--    Dosyaları "foto-sil" Edge Function'ı siler (supabase/functions/foto-sil/index.ts): Supabase panelinde
--    Edge Functions → Deploy new function → adı foto-sil, kodu yapıştırılır, "Verify JWT" KAPALI (favori-bildirim gibi).
create or replace function public.foto_sil(payload jsonb) returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform net.http_post(
    url := 'https://pvthsrzrurautohnwhnn.supabase.co/functions/v1/foto-sil',
    body := payload,
    headers := public.push_hook_headers(),
    timeout_milliseconds := 20000);
exception when others then
  null; -- temizlik hatası asıl işlemi bozmasın (saatlik tarama yakalar)
end; $$;
revoke all on function public.foto_sil(jsonb) from public, anon, authenticated;

-- Edge Function'ın yedek taraması için (yalnızca service_role)
create or replace function public.orphan_avatars() returns setof text
language sql stable security definer set search_path = '' as $$
  select o.name from storage.objects o
  where o.bucket_id = 'avatars' and o.created_at < now() - interval '1 hour'
    and not exists (select 1 from public.profiles p where p.avatar = o.name)
  order by o.created_at limit 1000;
$$;
revoke all on function public.orphan_avatars() from public, anon, authenticated;
grant execute on function public.orphan_avatars() to service_role;

create or replace function public.profiles_files_gone() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'DELETE' then
    perform public.foto_sil(jsonb_build_object('folders', jsonb_build_array(old.id::text)));
  elsif old.avatar is not null and old.avatar is distinct from new.avatar then
    perform public.foto_sil(jsonb_build_object('avatars', jsonb_build_array(old.avatar)));
  end if;
  return null;
end; $$;
drop trigger if exists profiles_files_gone on public.profiles;
create trigger profiles_files_gone after update of avatar or delete on public.profiles
  for each row execute function public.profiles_files_gone();

-- Hesap silinirken hata bildirimleri de silinir (önceden "gönderen silindi" diye kalıyordu)
create or replace function public.santra_user_gone() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  delete from public.bug_reports b where b.user_id = old.id;
  return old;
end; $$;
drop trigger if exists santra_user_gone on auth.users;
create trigger santra_user_gone before delete on auth.users
  for each row execute function public.santra_user_gone();

-- Hata bildirimi silinince ya da ekleri kaldırılınca dosyalar silinir
create or replace function public.bug_reports_files_gone() returns trigger
language plpgsql security definer set search_path = '' as $$
declare gone text[];
begin
  if tg_op = 'DELETE' then gone := old.attachments;
  else gone := array(select x from unnest(old.attachments) x where not (x = any (coalesce(new.attachments, '{}'))));
  end if;
  if coalesce(array_length(gone, 1), 0) > 0 then
    perform public.foto_sil(jsonb_build_object('bugs', to_jsonb(gone)));
  end if;
  return null;
end; $$;
drop trigger if exists bug_reports_files_gone on public.bug_reports;
create trigger bug_reports_files_gone after update of attachments or delete on public.bug_reports
  for each row execute function public.bug_reports_files_gone();

-- saatte bir yedek tarama
select cron.unschedule(jobid) from cron.job where jobname = 'foto-temizligi';
select cron.schedule('foto-temizligi', '41 * * * *', $$select public.foto_sil('{"sweep": true}'::jsonb)$$);
