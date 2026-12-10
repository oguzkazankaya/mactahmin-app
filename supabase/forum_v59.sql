-- Forumda tahmin: maçta oranı açılan ve sonucu resmi veriden hesaplanabilen bütün pazarlar (kullanıcı isteği: "o maç için
-- kaç tane oran varsa onları seçebilsin kullanıcılar, 1500 açıldıysa 1500, 20 açıldıysa 20").
-- forum_v58.sql'in üzerine uygulanır (v58 uygulandı 10 Aralık 2026). Dosya yeniden çalıştırılabilir. Uygulama ve site
-- `forum_pick_version()` 59 dönmeden yeni seçenekleri göstermez (v58'in bildiği 182 seçenek ve gol / kart oyuncuları kalır).
--
-- Kodlar uygulamadaki data/ForumPick.kt ve sitedeki assets/m/pick.js ile birebir aynı (forum_pick_single'daki liste oradan
-- üretildi). Yeni pazarlar:
--   beraberlikte iade DNB / IDNB / 2DNB | gollü beraberlik SD | 2. yarı çifte şans 2YC, KG 2KG, skor 2S, tek / çift 2TEK
--   yarı / takım gol sayıları ITG 2TG TG ETG DTG, takım yarı alt / üst IE ID 2E 2D, ilk yarıda ilk gol IIG, son gol SG
--   takımın en çok gol attığı yarı ECY DCY, iki yarıda da gol IYG / TYG.E / TYG.D / KGY, ilk 10 / 15 / 30 / 60 / 75 dk D10 ..
--   fark FM, geriden gelip kazanan GB, kendi kalesine gol OG, penaltıdan gol PNG, penaltı kaçırır PNK
--   İY / 2Y handikap IHC 2HC, korner: çifte şans CRC, takım CE / EC / DC, aralık CA, sayı CE, tek / çift, handikap CHC
--   kart: takım EK DK, sarı ESK DSK SKR, iki takım da KKG / KK2, ilk kart IK, handikap KHC
--   istatistik: şut ST, isabetli şut SO, faul FL, ofsayt OF, kurtarış SV (toplam, takım (E / D önekli), daha çok olan R)
--   oyuncu: PF.<kimlik>:<ad> ilk golü, PL son golü, PA asist, PB gol veya asist, PS<n> n+ şut, PT<n> isabetli şut,
--           PU<n> faul, PV<n> kurtarış (G / K v55'teki gibi)
--
-- Sonuç (İddaa kuralları): 90 dakika + uzatmalar. Olaydan hesaplanan (ilk / son gol, dakika sonuçları, geriden gelme,
-- penaltı golü, kendi kalesine gol, asist) yalnızca olay listesindeki normal süre golleri skorla uyuşuyorsa, yoksa iade.
-- Maç istatistiği (korner, şut, faul, ofsayt, kurtarış) ve oyuncu istatistiği (şut, faul, kurtarış) uzatmaya giden maçta
-- iade (API uzatmayı da sayar). Kart sarı + kırmızı olaylarından (v58 gibi). Oynamayan oyuncu iade.

-- ---------------------------------------------------------------- oyuncu tahmini adı
create or replace function public.forum_pick_player_ok(p text) returns boolean
language sql immutable set search_path = '' as $$
  select p ~ '^([GK][0-9]{1,10}|P[FLAB]\.[0-9]{1,10}|P[STUV][1-9]\.[0-9]{1,10}):[^:&]{2,32}$'
     and split_part(p, ':', 2) !~ '[0-9<>"\\/@#_=+*!?%$;{}\[\]|~^`]'
     and split_part(p, ':', 2) !~ '[[:cntrl:]]'
     and split_part(p, ':', 2) !~* '(www|https?|\.(com|net|org|bet|io|me|tv|xyz))'
     and btrim(split_part(p, ':', 2)) = split_part(p, ':', 2)
     and not public.forum_profane(split_part(p, ':', 2));
$$;

-- oyuncu tahmini mi (kodun başı)
create or replace function public.forum_pick_is_player(x text) returns boolean
language sql immutable set search_path = '' as $$
  select x ~ '^([GK][0-9]|P[FLAB]\.|P[STUV][1-9]\.)';
$$;

-- olayın sıralama anahtarı: "45'+2'" 45,02 (46'dan önce), "90'+5'" 90,05
create or replace function public.fx_minute_key(m text) returns numeric
language sql immutable set search_path = '' as $$
  select coalesce(nullif(substring(coalesce(m, '') from '^\s*([0-9]+)'), '')::numeric, 999)
       + coalesce(nullif(substring(coalesce(m, '') from '\+\s*([0-9]+)'), '')::numeric, 0) / 100;
$$;

-- ---------------------------------------------------------------- seçenekler
create or replace function public.forum_pick_single(x text) returns boolean
language sql immutable set search_path = '' as $$
  select x = any('{
    1,X,2,1X,12,X2,U0.5,O0.5,U1.5,O1.5,U2.5,O2.5,U3.5,O3.5,U4.5,O4.5,U5.5,O5.5,U6.5,O6.5,U7.5,O7.5,U8.5,O8.5,U9.5,
    O9.5,BY,BN,DNB.1,DNB.2,SD.1,SD.0,IY.1,IY.X,IY.2,IYC.1X,IYC.12,IYC.X2,IM.11,IM.1X,IM.12,IM.X1,IM.XX,IM.X2,IM.21,
    IM.2X,IM.22,2Y.1,2Y.X,2Y.2,IU0.5,IO0.5,IU1.5,IO1.5,IU2.5,IO2.5,IU3.5,IO3.5,IU4.5,IO4.5,IU5.5,IO5.5,IKG.1,IKG.0,
    IS0-0,IS1-0,IS0-1,IS1-1,IS2-0,IS0-2,IS2-1,IS1-2,IS2-2,IS3-0,IS0-3,IS3-1,IS1-3,IS3-2,IS2-3,IS3-3,IS4-0,IS0-4,IS4-1,
    IS1-4,IS4-2,IS2-4,IS4-3,IS3-4,IS4-4,IS5-0,IS0-5,IS5-1,IS1-5,IS5-2,IS2-5,IS5-3,IS3-5,IS5-4,IS4-5,IS5-5,2U0.5,2O0.5,
    2U1.5,2O1.5,2U2.5,2O2.5,2U3.5,2O3.5,2U4.5,2O4.5,2U5.5,2O5.5,CY.1,CY.X,CY.2,YK.E1,YK.E0,YK.D1,YK.D0,HY.E1,HY.E0,
    HY.D1,HY.D0,IDNB.1,IDNB.2,ITEK,ICIFT,ITG0,ITG1,ITG2,ITG3,ITG4,IIG.1,IIG.0,IIG.2,IEU0.5,IEO0.5,IEU1.5,IEO1.5,
    IEU2.5,IEO2.5,IEU3.5,IEO3.5,IEU4.5,IEO4.5,IDU0.5,IDO0.5,IDU1.5,IDO1.5,IDU2.5,IDO2.5,IDU3.5,IDO3.5,IDU4.5,IDO4.5,
    2YC.1X,2YC.12,2YC.X2,2DNB.1,2DNB.2,2KG.1,2KG.0,2TEK,2CIFT,2TG0,2TG1,2TG2,2TG3,2TG4,2S0-0,2S1-0,2S0-1,2S1-1,2S2-0,
    2S0-2,2S2-1,2S1-2,2S2-2,2S3-0,2S0-3,2S3-1,2S1-3,2S3-2,2S2-3,2S3-3,2S4-0,2S0-4,2S4-1,2S1-4,2S4-2,2S2-4,2S4-3,2S3-4,
    2S4-4,2S5-0,2S0-5,2S5-1,2S1-5,2S5-2,2S2-5,2S5-3,2S3-5,2S5-4,2S4-5,2S5-5,2EU0.5,2EO0.5,2EU1.5,2EO1.5,2EU2.5,2EO2.5,
    2EU3.5,2EO3.5,2EU4.5,2EO4.5,2DU0.5,2DO0.5,2DU1.5,2DO1.5,2DU2.5,2DO2.5,2DU3.5,2DO3.5,2DU4.5,2DO4.5,ECY.1,ECY.X,
    ECY.2,DCY.1,DCY.X,DCY.2,IYG.1,IYG.0,TYG.E1,TYG.E0,TYG.D1,TYG.D0,KGY.1,KGY.0,EU0.5,EO0.5,EU1.5,EO1.5,EU2.5,EO2.5,
    EU3.5,EO3.5,EU4.5,EO4.5,EU5.5,EO5.5,EU6.5,EO6.5,DU0.5,DO0.5,DU1.5,DO1.5,DU2.5,DO2.5,DU3.5,DO3.5,DU4.5,DO4.5,DU5.5,
    DO5.5,DU6.5,DO6.5,GY.E1,GY.E0,GY.D1,GY.D0,KS.E1,KS.E0,KS.D1,KS.D0,TA01,TA23,TA45,TA6,TA4,TG0,TG1,TG2,TG3,TG4,TG5,
    TG6,TEK,CIFT,ETG0,ETG1,ETG2,ETG3,DTG0,DTG1,DTG2,DTG3,ETEK,ECIFT,DTEK,DCIFT,IG.1,IG.0,IG.2,SG.1,SG.0,SG.2,FK.E3,
    FK.E2,FK.E1,FK.0,FK.D1,FK.D2,FK.D3,FM.E4,FM.E3,FM.D3,FM.D4,GB.E,GB.D,OG.1,OG.0,PN.1,PN.0,PNG.E,PNG.D,PNK.E,PNK.D,
    D10.1,D10.X,D10.2,D15.1,D15.X,D15.2,D30.1,D30.X,D30.2,D60.1,D60.X,D60.2,D75.1,D75.X,D75.2,HC01.1,HC01.X,HC01.2,
    HC02.1,HC02.X,HC02.2,HC03.1,HC03.X,HC03.2,HC04.1,HC04.X,HC04.2,HC10.1,HC10.X,HC10.2,HC20.1,HC20.X,HC20.2,HC30.1,
    HC30.X,HC30.2,HC40.1,HC40.X,HC40.2,IHC01.1,IHC01.X,IHC01.2,IHC02.1,IHC02.X,IHC02.2,IHC03.1,IHC03.X,IHC03.2,
    IHC10.1,IHC10.X,IHC10.2,IHC20.1,IHC20.X,IHC20.2,IHC30.1,IHC30.X,IHC30.2,2HC01.1,2HC01.X,2HC01.2,2HC02.1,2HC02.X,
    2HC02.2,2HC10.1,2HC10.X,2HC10.2,2HC20.1,2HC20.X,2HC20.2,S1-0,S2-0,S2-1,S3-0,S3-1,S3-2,S4-0,S4-1,S4-2,S4-3,S5-0,
    S5-1,S5-2,S5-3,S5-4,S6-0,S6-1,S6-2,S6-3,S6-4,S6-5,S7-0,S7-1,S7-2,S7-3,S7-4,S7-5,S7-6,S8-0,S8-1,S8-2,S8-3,S8-4,
    S8-5,S8-6,S8-7,S9-0,S9-1,S9-2,S9-3,S9-4,S9-5,S9-6,S9-7,S9-8,S0-0,S1-1,S2-2,S3-3,S4-4,S5-5,S6-6,S7-7,S8-8,S9-9,
    S0-1,S0-2,S1-2,S0-3,S1-3,S2-3,S0-4,S1-4,S2-4,S3-4,S0-5,S1-5,S2-5,S3-5,S4-5,S0-6,S1-6,S2-6,S3-6,S4-6,S5-6,S0-7,
    S1-7,S2-7,S3-7,S4-7,S5-7,S6-7,S0-8,S1-8,S2-8,S3-8,S4-8,S5-8,S6-8,S7-8,S0-9,S1-9,S2-9,S3-9,S4-9,S5-9,S6-9,S7-9,
    S8-9,CU3.5,CO3.5,CU4.5,CO4.5,CU5.5,CO5.5,CU6.5,CO6.5,CU7.5,CO7.5,CU8.5,CO8.5,CU9.5,CO9.5,CU10.5,CO10.5,CU11.5,
    CO11.5,CU12.5,CO12.5,CU13.5,CO13.5,CU14.5,CO14.5,CU15.5,CO15.5,CU16.5,CO16.5,CU17.5,CO17.5,CU18.5,CO18.5,CU19.5,
    CO19.5,CR.1,CR.X,CR.2,CRC.1X,CRC.12,CRC.X2,ECU0.5,ECO0.5,ECU1.5,ECO1.5,ECU2.5,ECO2.5,ECU3.5,ECO3.5,ECU4.5,ECO4.5,
    ECU5.5,ECO5.5,ECU6.5,ECO6.5,ECU7.5,ECO7.5,ECU8.5,ECO8.5,ECU9.5,ECO9.5,ECU10.5,ECO10.5,ECU11.5,ECO11.5,ECU12.5,
    ECO12.5,DCU0.5,DCO0.5,DCU1.5,DCO1.5,DCU2.5,DCO2.5,DCU3.5,DCO3.5,DCU4.5,DCO4.5,DCU5.5,DCO5.5,DCU6.5,DCO6.5,DCU7.5,
    DCO7.5,DCU8.5,DCO8.5,DCU9.5,DCO9.5,DCU10.5,DCO10.5,DCU11.5,DCO11.5,DCU12.5,DCO12.5,CA05,CA68,CA911,CA1214,CA15,
    CE0,CE1,CE2,CE3,CE4,CE5,CE6,CE7,CE8,CE9,CE10,CE11,CE12,CE13,CE14,CE15,CE16,CE17,CE18,CE19,CE20,CTEK,CCIFT,CHC01.1,
    CHC01.X,CHC01.2,CHC02.1,CHC02.X,CHC02.2,CHC03.1,CHC03.X,CHC03.2,CHC10.1,CHC10.X,CHC10.2,CHC20.1,CHC20.X,CHC20.2,
    CHC30.1,CHC30.X,CHC30.2,KU0.5,KO0.5,KU1.5,KO1.5,KU2.5,KO2.5,KU3.5,KO3.5,KU4.5,KO4.5,KU5.5,KO5.5,KU6.5,KO6.5,KU7.5,
    KO7.5,KU8.5,KO8.5,KU9.5,KO9.5,EKU0.5,EKO0.5,EKU1.5,EKO1.5,EKU2.5,EKO2.5,EKU3.5,EKO3.5,EKU4.5,EKO4.5,EKU5.5,EKO5.5,
    EKU6.5,EKO6.5,DKU0.5,DKO0.5,DKU1.5,DKO1.5,DKU2.5,DKO2.5,DKU3.5,DKO3.5,DKU4.5,DKO4.5,DKU5.5,DKO5.5,DKU6.5,DKO6.5,
    ESKU0.5,ESKO0.5,ESKU1.5,ESKO1.5,ESKU2.5,ESKO2.5,ESKU3.5,ESKO3.5,ESKU4.5,ESKO4.5,ESKU5.5,ESKO5.5,DSKU0.5,DSKO0.5,
    DSKU1.5,DSKO1.5,DSKU2.5,DSKO2.5,DSKU3.5,DSKO3.5,DSKU4.5,DSKO4.5,DSKU5.5,DSKO5.5,SKR.1,SKR.X,SKR.2,KKG.1,KKG.0,
    KK2.1,KK2.0,IK.1,IK.0,IK.2,KK.1,KK.0,KHC01.1,KHC01.X,KHC01.2,KHC02.1,KHC02.X,KHC02.2,KHC10.1,KHC10.X,KHC10.2,
    KHC20.1,KHC20.X,KHC20.2,STU10.5,STO10.5,STU11.5,STO11.5,STU12.5,STO12.5,STU13.5,STO13.5,STU14.5,STO14.5,STU15.5,
    STO15.5,STU16.5,STO16.5,STU17.5,STO17.5,STU18.5,STO18.5,STU19.5,STO19.5,STU20.5,STO20.5,STU21.5,STO21.5,STU22.5,
    STO22.5,STU23.5,STO23.5,STU24.5,STO24.5,STU25.5,STO25.5,STU26.5,STO26.5,STU27.5,STO27.5,STU28.5,STO28.5,STU29.5,
    STO29.5,STU30.5,STO30.5,STU31.5,STO31.5,STU32.5,STO32.5,STU33.5,STO33.5,STU34.5,STO34.5,STU35.5,STO35.5,STU36.5,
    STO36.5,STU37.5,STO37.5,STU38.5,STO38.5,STU39.5,STO39.5,STU40.5,STO40.5,ESTU2.5,ESTO2.5,ESTU3.5,ESTO3.5,ESTU4.5,
    ESTO4.5,ESTU5.5,ESTO5.5,ESTU6.5,ESTO6.5,ESTU7.5,ESTO7.5,ESTU8.5,ESTO8.5,ESTU9.5,ESTO9.5,ESTU10.5,ESTO10.5,
    ESTU11.5,ESTO11.5,ESTU12.5,ESTO12.5,ESTU13.5,ESTO13.5,ESTU14.5,ESTO14.5,ESTU15.5,ESTO15.5,ESTU16.5,ESTO16.5,
    ESTU17.5,ESTO17.5,ESTU18.5,ESTO18.5,ESTU19.5,ESTO19.5,ESTU20.5,ESTO20.5,ESTU21.5,ESTO21.5,ESTU22.5,ESTO22.5,
    ESTU23.5,ESTO23.5,ESTU24.5,ESTO24.5,ESTU25.5,ESTO25.5,DSTU2.5,DSTO2.5,DSTU3.5,DSTO3.5,DSTU4.5,DSTO4.5,DSTU5.5,
    DSTO5.5,DSTU6.5,DSTO6.5,DSTU7.5,DSTO7.5,DSTU8.5,DSTO8.5,DSTU9.5,DSTO9.5,DSTU10.5,DSTO10.5,DSTU11.5,DSTO11.5,
    DSTU12.5,DSTO12.5,DSTU13.5,DSTO13.5,DSTU14.5,DSTO14.5,DSTU15.5,DSTO15.5,DSTU16.5,DSTO16.5,DSTU17.5,DSTO17.5,
    DSTU18.5,DSTO18.5,DSTU19.5,DSTO19.5,DSTU20.5,DSTO20.5,DSTU21.5,DSTO21.5,DSTU22.5,DSTO22.5,DSTU23.5,DSTO23.5,
    DSTU24.5,DSTO24.5,DSTU25.5,DSTO25.5,STR.1,STR.X,STR.2,SOU1.5,SOO1.5,SOU2.5,SOO2.5,SOU3.5,SOO3.5,SOU4.5,SOO4.5,
    SOU5.5,SOO5.5,SOU6.5,SOO6.5,SOU7.5,SOO7.5,SOU8.5,SOO8.5,SOU9.5,SOO9.5,SOU10.5,SOO10.5,SOU11.5,SOO11.5,SOU12.5,
    SOO12.5,SOU13.5,SOO13.5,SOU14.5,SOO14.5,SOU15.5,SOO15.5,ESOU0.5,ESOO0.5,ESOU1.5,ESOO1.5,ESOU2.5,ESOO2.5,ESOU3.5,
    ESOO3.5,ESOU4.5,ESOO4.5,ESOU5.5,ESOO5.5,ESOU6.5,ESOO6.5,ESOU7.5,ESOO7.5,ESOU8.5,ESOO8.5,ESOU9.5,ESOO9.5,ESOU10.5,
    ESOO10.5,DSOU0.5,DSOO0.5,DSOU1.5,DSOO1.5,DSOU2.5,DSOO2.5,DSOU3.5,DSOO3.5,DSOU4.5,DSOO4.5,DSOU5.5,DSOO5.5,DSOU6.5,
    DSOO6.5,DSOU7.5,DSOO7.5,DSOU8.5,DSOO8.5,DSOU9.5,DSOO9.5,DSOU10.5,DSOO10.5,SOR.1,SOR.X,SOR.2,FLU10.5,FLO10.5,
    FLU11.5,FLO11.5,FLU12.5,FLO12.5,FLU13.5,FLO13.5,FLU14.5,FLO14.5,FLU15.5,FLO15.5,FLU16.5,FLO16.5,FLU17.5,FLO17.5,
    FLU18.5,FLO18.5,FLU19.5,FLO19.5,FLU20.5,FLO20.5,FLU21.5,FLO21.5,FLU22.5,FLO22.5,FLU23.5,FLO23.5,FLU24.5,FLO24.5,
    FLU25.5,FLO25.5,FLU26.5,FLO26.5,FLU27.5,FLO27.5,FLU28.5,FLO28.5,FLU29.5,FLO29.5,FLU30.5,FLO30.5,FLU31.5,FLO31.5,
    FLU32.5,FLO32.5,FLU33.5,FLO33.5,FLU34.5,FLO34.5,FLU35.5,FLO35.5,EFLU4.5,EFLO4.5,EFLU5.5,EFLO5.5,EFLU6.5,EFLO6.5,
    EFLU7.5,EFLO7.5,EFLU8.5,EFLO8.5,EFLU9.5,EFLO9.5,EFLU10.5,EFLO10.5,EFLU11.5,EFLO11.5,EFLU12.5,EFLO12.5,EFLU13.5,
    EFLO13.5,EFLU14.5,EFLO14.5,EFLU15.5,EFLO15.5,EFLU16.5,EFLO16.5,EFLU17.5,EFLO17.5,EFLU18.5,EFLO18.5,EFLU19.5,
    EFLO19.5,EFLU20.5,EFLO20.5,DFLU4.5,DFLO4.5,DFLU5.5,DFLO5.5,DFLU6.5,DFLO6.5,DFLU7.5,DFLO7.5,DFLU8.5,DFLO8.5,
    DFLU9.5,DFLO9.5,DFLU10.5,DFLO10.5,DFLU11.5,DFLO11.5,DFLU12.5,DFLO12.5,DFLU13.5,DFLO13.5,DFLU14.5,DFLO14.5,
    DFLU15.5,DFLO15.5,DFLU16.5,DFLO16.5,DFLU17.5,DFLO17.5,DFLU18.5,DFLO18.5,DFLU19.5,DFLO19.5,DFLU20.5,DFLO20.5,FLR.1,
    FLR.X,FLR.2,OFU0.5,OFO0.5,OFU1.5,OFO1.5,OFU2.5,OFO2.5,OFU3.5,OFO3.5,OFU4.5,OFO4.5,OFU5.5,OFO5.5,OFU6.5,OFO6.5,
    OFU7.5,OFO7.5,OFU8.5,OFO8.5,OFU9.5,OFO9.5,EOFU0.5,EOFO0.5,EOFU1.5,EOFO1.5,EOFU2.5,EOFO2.5,EOFU3.5,EOFO3.5,EOFU4.5,
    EOFO4.5,EOFU5.5,EOFO5.5,EOFU6.5,EOFO6.5,DOFU0.5,DOFO0.5,DOFU1.5,DOFO1.5,DOFU2.5,DOFO2.5,DOFU3.5,DOFO3.5,DOFU4.5,
    DOFO4.5,DOFU5.5,DOFO5.5,DOFU6.5,DOFO6.5,OFR.1,OFR.X,OFR.2,SVU0.5,SVO0.5,SVU1.5,SVO1.5,SVU2.5,SVO2.5,SVU3.5,SVO3.5,
    SVU4.5,SVO4.5,SVU5.5,SVO5.5,SVU6.5,SVO6.5,SVU7.5,SVO7.5,SVU8.5,SVO8.5,SVU9.5,SVO9.5,SVU10.5,SVO10.5,SVU11.5,
    SVO11.5,SVU12.5,SVO12.5,ESVU0.5,ESVO0.5,ESVU1.5,ESVO1.5,ESVU2.5,ESVO2.5,ESVU3.5,ESVO3.5,ESVU4.5,ESVO4.5,ESVU5.5,
    ESVO5.5,ESVU6.5,ESVO6.5,ESVU7.5,ESVO7.5,ESVU8.5,ESVO8.5,DSVU0.5,DSVO0.5,DSVU1.5,DSVO1.5,DSVU2.5,DSVO2.5,DSVU3.5,
    DSVO3.5,DSVU4.5,DSVO4.5,DSVU5.5,DSVO5.5,DSVU6.5,DSVO6.5,DSVU7.5,DSVO7.5,DSVU8.5,DSVO8.5,SVR.1,SVR.X,SVR.2
  }'::text[]);
$$;

-- tek seçeneğin sonucu: 1 tuttu, 0 tutmadı, null veri yok / iade
--   h, a: 90 dakika skoru; f: maçtan çıkarılan bilgiler (forum_pick_settle; olabilirlik denetiminde boş):
--   hh ha ilk yarı | ev: olaydaki goller skorla uyuşuyor | fg lg ilk / son golü atan (0 yok, 1 ev, 2 dep) | ig1 ilk yarıdaki ilk
--   gol | wfb geriden gelip kazanan | og kendi kalesine gol | pgh pga penaltı golü | pmh pma kaçan penaltı | pen penaltı | red
--   kh kd kart | yh yd sarı kart | fc ilk kart | m10 .. m75 [ev, dep] | istatistik ch cd sth std soh sod flh fld ofh ofd svh svd
drop function if exists public.forum_pick_eval(text, int, int, jsonb);
create or replace function public.forum_pick_eval(x text, h int, a int, f jsonb)
returns smallint language plpgsql immutable set search_path = '' as $$
declare
  r boolean; m text[]; v numeric; p int; q int; l numeric;
  hh int := (f ->> 'hh')::int; ha int := (f ->> 'ha')::int; sh int; sa int;
  ev boolean := coalesce((f ->> 'ev')::boolean, false);
  kh int := (f ->> 'kh')::int; kd int := (f ->> 'kd')::int; ch int := (f ->> 'ch')::int; cd int := (f ->> 'cd')::int;
begin
  if h is null or a is null then return null; end if;
  sh := h - hh; sa := a - ha;
  -- alt / üst
  m := regexp_match(x, '^(|I|2|E|D|IE|ID|2E|2D|C|EC|DC|K|EK|DK|ESK|DSK|ST|EST|DST|SO|ESO|DSO|FL|EFL|DFL|OF|EOF|DOF|SV|ESV|DSV)([OU])([0-9]+\.5)$');
  if m is not null then
    v := case m[1]
      when '' then h + a when 'I' then hh + ha when '2' then sh + sa when 'E' then h when 'D' then a
      when 'IE' then hh when 'ID' then ha when '2E' then sh when '2D' then sa
      when 'C' then ch + cd when 'EC' then ch when 'DC' then cd
      when 'K' then kh + kd when 'EK' then kh when 'DK' then kd
      when 'ESK' then (f ->> 'yh')::int when 'DSK' then (f ->> 'yd')::int
      when 'ST' then (f ->> 'sth')::int + (f ->> 'std')::int when 'EST' then (f ->> 'sth')::int when 'DST' then (f ->> 'std')::int
      when 'SO' then (f ->> 'soh')::int + (f ->> 'sod')::int when 'ESO' then (f ->> 'soh')::int when 'DSO' then (f ->> 'sod')::int
      when 'FL' then (f ->> 'flh')::int + (f ->> 'fld')::int when 'EFL' then (f ->> 'flh')::int when 'DFL' then (f ->> 'fld')::int
      when 'OF' then (f ->> 'ofh')::int + (f ->> 'ofd')::int when 'EOF' then (f ->> 'ofh')::int when 'DOF' then (f ->> 'ofd')::int
      when 'SV' then (f ->> 'svh')::int + (f ->> 'svd')::int when 'ESV' then (f ->> 'svh')::int when 'DSV' then (f ->> 'svd')::int
    end;
    l := m[3]::numeric;
    r := case m[2] when 'O' then v > l else v < l end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- handikap: (p:q) ilk takıma p, ikinciye q eklenir
  m := regexp_match(x, '^(HC|IHC|2HC|CHC|KHC)([0-9])([0-9])\.([1X2])$');
  if m is not null then
    select t.u + m[2]::int, t.w + m[3]::int into p, q from (select
      case m[1] when 'HC' then h when 'IHC' then hh when '2HC' then sh when 'CHC' then ch else kh end as u,
      case m[1] when 'HC' then a when 'IHC' then ha when '2HC' then sa when 'CHC' then cd else kd end as w) t;
    r := case m[4] when '1' then p > q when 'X' then p = q else p < q end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- hangi takımda daha çok (1 X 2)
  m := regexp_match(x, '^(CR|SKR|STR|SOR|FLR|OFR|SVR)\.([1X2])$');
  if m is not null then
    p := case m[1] when 'CR' then ch when 'SKR' then (f ->> 'yh')::int when 'STR' then (f ->> 'sth')::int
      when 'SOR' then (f ->> 'soh')::int when 'FLR' then (f ->> 'flh')::int when 'OFR' then (f ->> 'ofh')::int else (f ->> 'svh')::int end;
    q := case m[1] when 'CR' then cd when 'SKR' then (f ->> 'yd')::int when 'STR' then (f ->> 'std')::int
      when 'SOR' then (f ->> 'sod')::int when 'FLR' then (f ->> 'fld')::int when 'OFR' then (f ->> 'ofd')::int else (f ->> 'svd')::int end;
    r := case m[2] when '1' then p > q when 'X' then p = q else p < q end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- tam sayı
  m := regexp_match(x, '^(TG|ITG|2TG|ETG|DTG|CE)([0-9]+)$');
  if m is not null then
    v := case m[1] when 'TG' then h + a when 'ITG' then hh + ha when '2TG' then sh + sa when 'ETG' then h when 'DTG' then a else ch + cd end;
    r := v = m[2]::int;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- tek / çift
  m := regexp_match(x, '^(|I|2|E|D|C)(TEK|CIFT)$');
  if m is not null then
    v := case m[1] when '' then h + a when 'I' then hh + ha when '2' then sh + sa when 'E' then h when 'D' then a else ch + cd end;
    r := case m[2] when 'TEK' then v % 2 = 1 else v % 2 = 0 end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- kesin skor
  m := regexp_match(x, '^(S|IS|2S)([0-9])-([0-9])$');
  if m is not null then
    r := case m[1] when 'S' then h = m[2]::int and a = m[3]::int when 'IS' then hh = m[2]::int and ha = m[3]::int
      else sh = m[2]::int and sa = m[3]::int end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- ilk N dakikanın sonucu (olaylardan)
  m := regexp_match(x, '^D(10|15|30|60|75)\.([1X2])$');
  if m is not null then
    if not ev or f -> ('m' || m[1]) is null then return null; end if;
    p := (f -> ('m' || m[1]) ->> 0)::int; q := (f -> ('m' || m[1]) ->> 1)::int;
    r := case m[2] when '1' then p > q when 'X' then p = q else p < q end;
    return case when r is null then null when r then 1 else 0 end;
  end if;
  -- beraberlikte iade
  m := regexp_match(x, '^(|I|2)DNB\.([12])$');
  if m is not null then
    p := case m[1] when '' then h when 'I' then hh else sh end; q := case m[1] when '' then a when 'I' then ha else sa end;
    if p is null or q is null or p = q then return null; end if;
    return case when (m[2] = '1') = (p > q) then 1 else 0 end;
  end if;
  if x ~ '^IM\.' then
    r := (case substr(x, 4, 1) when '1' then hh > ha when 'X' then hh = ha else hh < ha end)
     and (case substr(x, 5, 1) when '1' then h > a when 'X' then h = a else h < a end);
    return case when r is null then null when r then 1 else 0 end;
  end if;
  r := case x
    when '1' then h > a when 'X' then h = a when '2' then h < a
    when '1X' then h >= a when '12' then h <> a when 'X2' then h <= a
    when 'BY' then h > 0 and a > 0 when 'BN' then h = 0 or a = 0
    when 'SD.1' then h = a and h > 0 when 'SD.0' then not (h = a and h > 0)
    when 'TA01' then h + a <= 1 when 'TA23' then h + a between 2 and 3 when 'TA45' then h + a between 4 and 5
    when 'TA6' then h + a >= 6 when 'TA4' then h + a >= 4
    when 'FK.E3' then h - a >= 3 when 'FK.E2' then h - a = 2 when 'FK.E1' then h - a = 1 when 'FK.0' then h = a
    when 'FK.D1' then a - h = 1 when 'FK.D2' then a - h = 2 when 'FK.D3' then a - h >= 3
    when 'FM.E4' then h - a >= 4 when 'FM.E3' then h - a = 3 when 'FM.D3' then a - h = 3 when 'FM.D4' then a - h >= 4
    when 'GY.E1' then h > a and a = 0 when 'GY.E0' then not (h > a and a = 0)
    when 'GY.D1' then a > h and h = 0 when 'GY.D0' then not (a > h and h = 0)
    when 'KS.E1' then a = 0 when 'KS.E0' then a > 0 when 'KS.D1' then h = 0 when 'KS.D0' then h > 0
    when 'IY.1' then hh > ha when 'IY.X' then hh = ha when 'IY.2' then hh < ha
    when 'IYC.1X' then hh >= ha when 'IYC.12' then hh <> ha when 'IYC.X2' then hh <= ha
    when '2Y.1' then sh > sa when '2Y.X' then sh = sa when '2Y.2' then sh < sa
    when '2YC.1X' then sh >= sa when '2YC.12' then sh <> sa when '2YC.X2' then sh <= sa
    when 'IKG.1' then hh > 0 and ha > 0 when 'IKG.0' then hh = 0 or ha = 0
    when '2KG.1' then sh > 0 and sa > 0 when '2KG.0' then sh = 0 or sa = 0
    when 'CY.1' then hh + ha > sh + sa when 'CY.X' then hh + ha = sh + sa when 'CY.2' then hh + ha < sh + sa
    when 'ECY.1' then hh > sh when 'ECY.X' then hh = sh when 'ECY.2' then hh < sh
    when 'DCY.1' then ha > sa when 'DCY.X' then ha = sa when 'DCY.2' then ha < sa
    when 'YK.E1' then hh > ha or sh > sa when 'YK.E0' then not (hh > ha or sh > sa)
    when 'YK.D1' then hh < ha or sh < sa when 'YK.D0' then not (hh < ha or sh < sa)
    when 'HY.E1' then hh > ha and sh > sa when 'HY.E0' then not (hh > ha and sh > sa)
    when 'HY.D1' then hh < ha and sh < sa when 'HY.D0' then not (hh < ha and sh < sa)
    when 'IYG.1' then hh + ha > 0 and sh + sa > 0 when 'IYG.0' then not (hh + ha > 0 and sh + sa > 0)
    when 'TYG.E1' then hh > 0 and sh > 0 when 'TYG.E0' then not (hh > 0 and sh > 0)
    when 'TYG.D1' then ha > 0 and sa > 0 when 'TYG.D0' then not (ha > 0 and sa > 0)
    when 'KGY.1' then hh > 0 and ha > 0 and sh > 0 and sa > 0 when 'KGY.0' then not (hh > 0 and ha > 0 and sh > 0 and sa > 0)
    -- golü olmayan maçta olay listesi gerekmez
    when 'IG.0' then h + a = 0 when 'SG.0' then h + a = 0
    when 'IG.1' then case when h + a = 0 then false when ev then (f ->> 'fg')::int = 1 end
    when 'IG.2' then case when h + a = 0 then false when ev then (f ->> 'fg')::int = 2 end
    when 'SG.1' then case when h + a = 0 then false when ev then (f ->> 'lg')::int = 1 end
    when 'SG.2' then case when h + a = 0 then false when ev then (f ->> 'lg')::int = 2 end
    when 'IIG.0' then hh + ha = 0
    when 'IIG.1' then case when hh + ha = 0 then false when ev then (f ->> 'ig1')::int = 1 end
    when 'IIG.2' then case when hh + ha = 0 then false when ev then (f ->> 'ig1')::int = 2 end
    when 'GB.E' then case when not (h > a and a > 0) then false when ev then (f ->> 'wfb')::int = 1 end
    when 'GB.D' then case when not (a > h and h > 0) then false when ev then (f ->> 'wfb')::int = 2 end
    when 'OG.1' then case when h + a = 0 then false when ev then (f ->> 'og')::boolean end
    when 'OG.0' then case when h + a = 0 then true when ev then not (f ->> 'og')::boolean end
    when 'PNG.E' then case when h = 0 then false when ev then (f ->> 'pgh')::boolean end
    when 'PNG.D' then case when a = 0 then false when ev then (f ->> 'pga')::boolean end
    when 'PNK.E' then (f ->> 'pmh')::boolean when 'PNK.D' then (f ->> 'pma')::boolean
    when 'PN.1' then (f ->> 'pen')::boolean when 'PN.0' then not (f ->> 'pen')::boolean
    when 'KK.1' then (f ->> 'red')::boolean when 'KK.0' then not (f ->> 'red')::boolean
    when 'KKG.1' then kh > 0 and kd > 0 when 'KKG.0' then not (kh > 0 and kd > 0)
    when 'KK2.1' then kh >= 2 and kd >= 2 when 'KK2.0' then not (kh >= 2 and kd >= 2)
    when 'IK.0' then kh + kd = 0
    when 'IK.1' then case when kh + kd = 0 then false else (f ->> 'fc')::int = 1 end
    when 'IK.2' then case when kh + kd = 0 then false else (f ->> 'fc')::int = 2 end
    when 'CRC.1X' then ch >= cd when 'CRC.12' then ch <> cd when 'CRC.X2' then ch <= cd
    when 'CA05' then ch + cd <= 5 when 'CA68' then ch + cd between 6 and 8 when 'CA911' then ch + cd between 9 and 11
    when 'CA1214' then ch + cd between 12 and 14 when 'CA15' then ch + cd >= 15
  end;
  return case when r is null then null when r then 1 else 0 end;
end; $$;

create or replace function public.forum_pick_ok(p text) returns boolean
language plpgsql immutable set search_path = '' as $$
declare parts text[]; x text; h int; a int; ok boolean; n int;
begin
  if p is null then return true; end if;
  -- üye dilediği tahmini paylaşır (kullanıcı kuralı): katalogdaki seçenekler ve oyuncu tahminleri dilediğince birleşir,
  -- en çok 8 parça, aynısı iki kez yok (istemci her gruptan birini ve olabilirliği de denetler)
  if char_length(p) > 420 then return false; end if;
  parts := string_to_array(p, '&');
  n := coalesce(array_length(parts, 1), 0);
  if n not between 1 and 8 then return false; end if;
  if (select count(distinct y) from unnest(parts) y) <> n then return false; end if;
  foreach x in array parts loop
    if public.forum_pick_is_player(x) then
      if char_length(x) > 48 or not public.forum_pick_player_ok(x) then return false; end if;
    elsif not public.forum_pick_single(x) then
      return false;
    end if;
  end loop;
  -- skorla belli olan seçenekler birlikte gerçekleşebilmeli (ör. 1,5 Alt & KG Var olamaz)
  for h in 0..10 loop
    for a in 0..10 loop
      ok := true;
      foreach x in array parts loop
        if not public.forum_pick_is_player(x) then
          ok := ok and public.forum_pick_eval(x, h, a, '{}'::jsonb) is distinct from 0;
        end if;
      end loop;
      if ok then return true; end if;
    end loop;
  end loop;
  return false;
end; $$;

-- istemcinin sürüm denetimi (59 ve üstü: bütün hesaplanabilen pazarlar)
create or replace function public.forum_pick_version() returns int
language sql immutable set search_path = '' as $$ select 59 $$;
grant execute on function public.forum_pick_version() to anon, authenticated;

-- ---------------------------------------------------------------- paylaşma denetimi (v58; oyuncu türleri eklendi)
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
  needs_fx := exists (select 1 from unnest(string_to_array(new.pick, '&')) x where not public.forum_pick_basic(x));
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

-- ---------------------------------------------------------------- sonuç
-- oyuncu tahmini: 1 tuttu, 0 tutmadı, null oynamadı / veri yok (iade). g: normal süre golleri (kendi kalesine gol hariç,
-- VAR'ın iptal ettiği çıkarılmış) olay listesi skorla uyuşuyorsa [{pi, ai, o}] sırayla, yoksa null
drop function if exists public.forum_pick_player_hit(public.live_fx, text);
create or replace function public.forum_pick_player_hit(f public.live_fx, x text, g jsonb default null)
returns smallint language plpgsql stable security definer set search_path = '' as $$
declare
  m text[] := case when x ~ '^[GK]' then regexp_match(x, '^([GK])()([0-9]+):')
                   else regexp_match(x, '^(P[FLABSTUV])([1-9]?)\.([0-9]+):') end;
  t text := m[1]; n int := coalesce(nullif(m[2], '')::int, 0); pid int := m[3]::int;
  ev jsonb := coalesce(f.events, '[]'::jsonb); c int; i int;
begin
  if pid is null then return null; end if;
  -- oynadı mı: maçtaki dakikası (oyuncu istatistikleri), yoksa ilk 11'de ya da oyuna girdi
  if not (coalesce((f.pstats -> pid::text ->> 0)::int > 0, false)
      or exists (select 1 from jsonb_array_elements(coalesce(f.lineups, '[]'::jsonb)) l,
                   jsonb_array_elements(coalesce(l -> 'startXI', '[]'::jsonb)) s
                 where (s -> 'player' ->> 'id')::int = pid)
      or exists (select 1 from jsonb_array_elements(ev) e
                 where e ->> 'k' = 'deg' and ((e ->> 'pi')::int = pid or (e ->> 'ai')::int = pid))
      or exists (select 1 from jsonb_array_elements(ev) e
                 where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen', 'sari', 'kirmizi'))) then
    return null;
  end if;
  if t = 'G' then
    c := (select count(*) from jsonb_array_elements(ev) e
          where (e ->> 'pi')::int = pid and e ->> 'k' in ('gol', 'pen') and public.fx_regular_minute(e ->> 'm'))
       - (select count(*) from jsonb_array_elements(ev) e
          where (e ->> 'pi')::int = pid and e ->> 'k' = 'var' and e ->> 'd' ilike 'goal cancelled%'
            and public.fx_regular_minute(e ->> 'm'));
    return case when c > 0 then 1 else 0 end;
  end if;
  if t = 'K' then
    return case when exists (select 1 from jsonb_array_elements(ev) e
                             where (e ->> 'pi')::int = pid and e ->> 'k' in ('sari', 'kirmizi')
                               and public.fx_regular_minute(e ->> 'm')) then 1 else 0 end;
  end if;
  if t in ('PF', 'PL', 'PA', 'PB') then
    if g is null then return null; end if;
    if jsonb_array_length(g) = 0 then return 0; end if;
    if t = 'PF' then return case when (g -> 0 ->> 'pi')::int = pid then 1 else 0 end; end if;
    if t = 'PL' then return case when (g -> (jsonb_array_length(g) - 1) ->> 'pi')::int = pid then 1 else 0 end; end if;
    i := (select count(*) from jsonb_array_elements(g) e
          where (e ->> 'ai')::int = pid or (t = 'PB' and (e ->> 'pi')::int = pid));
    return case when i > 0 then 1 else 0 end;
  end if;
  -- şut / isabetli şut / faul / kurtarış: oyuncunun maç istatistiği (uzatmalı maçta iade)
  if f.status in ('AET', 'PEN') or f.pstats -> pid::text is null then return null; end if;
  c := (f.pstats -> pid::text ->> (case t when 'PS' then 5 when 'PT' then 6 when 'PU' then 24 else 7 end))::int;
  if c is null then c := 0; end if;
  return case when c >= n then 1 else 0 end;
end; $$;
revoke all on function public.forum_pick_player_hit(public.live_fx, text, jsonb) from public, anon, authenticated;

-- forum_pick_settle'ın normal süre olayları (zaman sırasıyla)
create or replace function public.forum_pick_events(pe jsonb)
returns table (o int, k text, hm boolean, mk numeric, pi int, ai int)
language sql immutable set search_path = '' as $$
  select * from jsonb_to_recordset(pe) as v(o int, k text, hm boolean, mk numeric, pi int, ai int);
$$;

create or replace function public.forum_pick_settle(f public.live_fx) returns void
language plpgsql security definer set search_path = '' as $$
declare
  c record; ge record; won int; hit smallint; x text; r smallint;
  ev jsonb := coalesce(f.events, '[]'::jsonb);
  has_ev boolean := f.events is not null and jsonb_typeof(f.events) = 'array';
  extra boolean := f.status in ('AET', 'PEN');
  voided boolean := f.status in ('CANC', 'ABD', 'AWD', 'WO');
  h int; a int; pe jsonb; gh int; ga int; ih int; ia int; fx jsonb := '{}'::jsonb; g jsonb; trailed_h boolean := false; trailed_a boolean := false;
  n int;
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
  fx := jsonb_build_object('hh', f.ht_home, 'ha', f.ht_away);
  if has_ev then
    -- normal süre olayları zaman sırasıyla
    pe := coalesce((select jsonb_agg(jsonb_build_object('o', t.o, 'k', t.e ->> 'k', 'hm', (t.e ->> 'h')::boolean,
                         'mk', public.fx_minute_key(t.e ->> 'm'), 'pi', (t.e ->> 'pi')::int, 'ai', (t.e ->> 'ai')::int))
                       from jsonb_array_elements(ev) with ordinality t(e, o) where public.fx_regular_minute(t.e ->> 'm')), '[]'::jsonb);
    gh := (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and hm);
    ga := (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and not hm);
    -- olaydan hesaplananlar yalnızca goller skorla uyuşuyorsa (VAR'ın iptal ettiği gol listede kaldıysa iade)
    if gh = h and ga = a then
      ih := (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and hm and mk < 46);
      ia := (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and not hm and mk < 46);
      fx := fx || jsonb_build_object(
        'ev', true,
        'fg', coalesce((select case when hm then 1 else 2 end from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') order by mk, o limit 1), 0),
        'lg', coalesce((select case when hm then 1 else 2 end from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') order by mk desc, o desc limit 1), 0),
        'og', exists (select 1 from public.forum_pick_events(pe) where k = 'kk'),
        'pgh', exists (select 1 from public.forum_pick_events(pe) where k = 'pen' and hm), 'pga', exists (select 1 from public.forum_pick_events(pe) where k = 'pen' and not hm));
      -- ilk yarıdaki ilk gol: ilk yarı golleri devre skoruyla uyuşuyorsa
      if ih = f.ht_home and ia = f.ht_away then
        fx := fx || jsonb_build_object('ig1',
          coalesce((select case when hm then 1 else 2 end from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and mk < 46 order by mk, o limit 1), 0));
      end if;
      foreach n in array array[10, 15, 30, 60, 75] loop
        fx := fx || jsonb_build_object('m' || n, jsonb_build_array(
          (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and hm and mk < n + 1),
          (select count(*) from public.forum_pick_events(pe) where k in ('gol', 'pen', 'kk') and not hm and mk < n + 1)));
      end loop;
      -- geriden gelip kazanan: maçın bir anında gerideydi ve kazandı
      gh := 0; ga := 0;
      for ge in select v.hm from public.forum_pick_events(pe) v where v.k in ('gol', 'pen', 'kk') order by v.mk, v.o loop
        if ge.hm then gh := gh + 1; else ga := ga + 1; end if;
        if gh < ga then trailed_h := true; end if;
        if ga < gh then trailed_a := true; end if;
      end loop;
      fx := fx || jsonb_build_object('wfb', case when h > a and trailed_h then 1 when a > h and trailed_a then 2 else 0 end);
      -- oyuncu tahminleri için goller (kendi kalesine gol hariç), sırayla
      g := coalesce((select jsonb_agg(jsonb_build_object('pi', pi, 'ai', ai) order by mk, o) from public.forum_pick_events(pe) where k in ('gol', 'pen')), '[]'::jsonb);
    end if;
    fx := fx || jsonb_build_object(
      'kh', (select count(*) from public.forum_pick_events(pe) where k in ('sari', 'kirmizi') and hm),
      'kd', (select count(*) from public.forum_pick_events(pe) where k in ('sari', 'kirmizi') and not hm),
      'yh', (select count(*) from public.forum_pick_events(pe) where k = 'sari' and hm),
      'yd', (select count(*) from public.forum_pick_events(pe) where k = 'sari' and not hm),
      'fc', coalesce((select case when hm then 1 else 2 end from public.forum_pick_events(pe) where k in ('sari', 'kirmizi') order by mk, o limit 1), 0),
      'red', exists (select 1 from public.forum_pick_events(pe) where k = 'kirmizi'),
      'pen', exists (select 1 from public.forum_pick_events(pe) where k in ('pen', 'kp')),
      'pmh', exists (select 1 from public.forum_pick_events(pe) where k = 'kp' and hm), 'pma', exists (select 1 from public.forum_pick_events(pe) where k = 'kp' and not hm));
  end if;
  -- maç istatistiği uzatmayı da sayar: uzatmalı maçta yok (iade)
  if not extra then
    fx := fx || jsonb_build_object(
      'ch', public.jnum(f.home_stats -> 'Corner Kicks'), 'cd', public.jnum(f.away_stats -> 'Corner Kicks'),
      'sth', public.jnum(f.home_stats -> 'Total Shots'), 'std', public.jnum(f.away_stats -> 'Total Shots'),
      'soh', public.jnum(f.home_stats -> 'Shots on Goal'), 'sod', public.jnum(f.away_stats -> 'Shots on Goal'),
      'flh', public.jnum(f.home_stats -> 'Fouls'), 'fld', public.jnum(f.away_stats -> 'Fouls'),
      'ofh', public.jnum(f.home_stats -> 'Offsides'), 'ofd', public.jnum(f.away_stats -> 'Offsides'),
      'svh', public.jnum(f.home_stats -> 'Goalkeeper Saves'), 'svd', public.jnum(f.away_stats -> 'Goalkeeper Saves'));
  end if;
  for c in select y.id, y.pick, y.pick_hit from public.comments y where y.pick_fx = f.id and y.pick is not null loop
    if voided then
      hit := 2;
    else
      -- birleşikte (İddaa'daki gibi): biri tutmadıysa 0; sonucu belli olmayan / oynamayan parça sayılmaz (iade), kalanların
      -- hepsi tuttuysa 1; hiçbiri sayılmadıysa iade
      hit := 2; won := 0;
      foreach x in array string_to_array(c.pick, '&') loop
        if public.forum_pick_is_player(x) then r := public.forum_pick_player_hit(f, x, g);
        else r := public.forum_pick_eval(x, h, a, fx);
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

-- tetikleyici (v58'deki gibi); tahmin sonucu yazılamazsa canlı skor güncellemesi durmasın: hata yalnızca uyarı
create or replace function public.live_fx_pick_settle() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if (new.state = 'post' or new.status in ('CANC', 'ABD', 'AWD', 'WO'))
     and (tg_op = 'INSERT' or old.events is distinct from new.events or old.status is distinct from new.status
          or old.pstats is distinct from new.pstats or old.state is distinct from new.state
          or old.home_score is distinct from new.home_score or old.away_score is distinct from new.away_score
          or old.ht_home is distinct from new.ht_home or old.ht_away is distinct from new.ht_away
          or old.home_stats is distinct from new.home_stats or old.away_stats is distinct from new.away_stats) then
    begin
      perform public.forum_pick_settle(new);
    exception when others then
      raise warning 'forum_pick_settle %: %', new.id, sqlerrm;
    end;
  end if;
  return null;
end; $$;

-- v58'in tek seçenek işlevi artık kullanılmıyor
drop function if exists public.forum_pick_part(text, int, int, int, int, int, int, int, int, boolean, boolean);

-- dosya uygulanmadan önce biten maçlar (yeni kurallarla yeniden; eski seçeneklerin sonucu değişmez)
do $$
declare f public.live_fx;
begin
  for f in select x.* from public.live_fx x where (x.state = 'post' or x.status in ('CANC', 'ABD', 'AWD', 'WO'))
           and exists (select 1 from public.comments c where c.pick_fx = x.id and c.pick is not null) loop
    perform public.forum_pick_settle(f);
  end loop;
end $$;
