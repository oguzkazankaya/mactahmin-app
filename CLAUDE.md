# Santra Live — çalışma notları

Kullanıcıyla Türkçe konuşulur. Android uygulaması (Kotlin/Compose), santralive.com sitesi (`docs/`, GitHub Pages) ve Supabase arka ucu bu depoda; veriler `oguzkazankaya/mactahmin-data` deposunda.

## Yayın akışı
- Her push (docs/, supabase/, tools/ ve .md dışı) CI'da APK derler ve **sürüm yayınlar** (`.github/workflows/build.yml`).
- Sürüm serisi `app/version.txt` (ör. `1.2`), yama numarası sırayla verilir (v1.2.0, v1.2.1 …).
- Ara çalışmayı yayınlamadan yedeklemek için commit mesajına `[yayınsız]` yaz: yalnızca derlenir, notları bir sonraki sürüme girer.
- Commit mesajları Türkçe ve sürüm notu olarak okunur (kullanıcı "Sürüm geçmişi"nde görür).
- **Sürüm yalnızca kullanıcı "çıkart" deyince yayınlanır (kullanıcı kuralı):** talimatlar uygulanırken her commit `[yayınsız]` olur; her talimat için ayrı sürüm çıkarılmaz. Kullanıcı "yeni versiyonu çıkart" deyince denetim yapılır, ardından yayınlayan push (`[yayınsız]` olmayan commit) gönderilir.
- **Her sürümden önce hata ve çökme denetimi (kullanıcı kuralı, her zaman geçerli):** son sürümden bu yana bütün değişiklikler (`git diff <son sürüm etiketi>..HEAD`) çökme ve hata açısından incelenir (boş liste / sıfıra bölme / NaN boyut / `weight(0f)` / yinelenen LazyColumn anahtarı / `!!`, jest ve geri tuşu durumu, eşzamanlılık), derleme + `check.sh` + ekran görüntüsü testleri çalıştırılır; sorun varsa sürümden önce düzeltilir. Bu yüzden ara işler `[yayınsız]` ile gönderilir, sürümü yayınlayan push denetimden sonra yapılır. Denetimsiz bir derleme yayına gidecekse iptal edilir (`gh api -X POST repos/oguzkazankaya/mactahmin-app/actions/runs/<id>/cancel`).

## Yayından önce denetim
- `tools/check/check.sh ../mactahmin-data/data` — tahmin motoru (`core/`) ve bülten üreticisi Kotlin ile derlenir (Android SDK gerekmez, ~15 sn), parmak izi yazdırılır.
- Davranışı değiştirmemesi gereken düzenlemede (hızlandırma, yeniden düzenleme) hash önce ve sonra aynı olmalı.
- `ui/` ve `data/` Android'e bağlı: yalnızca CI derler.
- Tahmin motorunda davranış değiştiren bir değişiklikten sonra isabet ölçümü: `tools/check/backtest.sh ../mactahmin-data/data [ilk sezon] [oran defteri]` (~20 sn; varsayılan 2026-27, lig + Avrupa + kupa maçları maç öncesi tahminle yeniden değerlendirilir, piyasa oranlarıyla ve önerilerin isabetiyle). Değişiklikten önce ve sonra log-loss / RPS karşılaştırılır.
- Uygulama bu ortamda da derlenebilir: `ANDROID_HOME=$HOME/android-sdk ./gradlew assembleSiteDebug --no-daemon -q` (SDK yoksa önce kurulmalı: platform 36, build-tools 35). Ekran görüntüsü testleri: `testSiteDebugUnitTest -Pshots`.
- Açılış profili (baseline profile): `baselineprofile/` modülü, `.github/workflows/build.yml` içindeki `profil` işi (commit mesajında `[profil]` olunca çalışır, sanal telefonda üretip `app/src/main/generated/baselineProfiles/`'e yazar). Arayüz çok değişince yeniden çalıştırılır.
- İki dağıtım (product flavor): `site` (indirilen APK, uygulama içi güncelleyici: `src/site`) ve `play` (Google Play, AAB; güncelleyici ve kurulum izni yok: `src/play`). CI her sürümde `SantraLive.apk` ve `SantraLive-play.aab` yayınlar.

## Arayüz kuralı
- Her yeni ekran / öğe uygulamanın temasına uygun yapılır (tekdüze liste bırakılmaz): kartlar `SoftCard` (geniş köşe, yumuşak gölge), vurgu `MaterialTheme.colorScheme.primary` (marka yeşili) ve açık tonları, başlık bantları `BrandGradient`, sekmeler `PillTabRow`, düğmeler `SoftChip`, bölüm başlıkları renkli çizgi / büyük harf; açık ve koyu temada ekran görüntüsüyle (`-Pshots`) denetlenir.
- Menü (`ui/SideMenu.kt`, üst çubuktaki üç çizgi): sağdan açılan panel; hesap, KISAYOLLAR, AYARLAR, KVKK VE HAKKINDA, DESTEK. Yeni ayar / bağlantı uygun kategoriye eklenir. Satırlarda açıklama yazısı yok (yalnızca başlık; durum değeri varsa sağda kısa). Menü Scaffold dışında çizilir: yazı rengi açıkça verilir, test de aynı koşulda (`LocalContentColor` siyah) ve büyük yazı boyutunda çekilir.
- Gezinme: alt çubuk yok; ana bölümler (puan durumları, tahmin karnesi, favori takımlar …) menüdeki KISAYOLLAR'dan açılır, maç listesi dışındaki her sayfada geri oku var. Kenardan geri kaydırırken önceki sayfa altta bulanık ve soluk çizilir (`revealStyle`), geri onaylanınca aynı sayfa `movableContentOf` ile durumu korunarak geçişe taşınır (`App.kt` `pageHost`); düzen `SwipeRevealTest` ile denetlenir (alttaki kapsayıcı hep yerinde kalmalı, yoksa Compose çöker).
- Yapay zekâ moderatör (ileride, kullanıcı sayısı artınca yeniden değerlendirilecek): Claude API ile forum yorumu sınıflandırma (`comments_filter` sonrası; yayınla / gizle / incelemeye al) ve maç sonu metni (maç başına bir kez üretilip saklanır, kural tabanlı manşet yedek). Gereken: Anthropic API anahtarı Supabase gizli anahtarlarında, edge function, KVKK aydınlatma metnine yurt dışı aktarım. Şimdilik yapılmadı.
- Renk paleti (ileride): menüde AYARLAR altında "Renk paleti" yer tutucusu (`SideMenu.kt`, `enabled = false`, "Yakında"). Şimdilik tek palet (marka yeşili, önizlemede tek daire `THEME_SWATCHES`). Her palet açık ve koyu mod için ayrı ayrı tasarlanacak; paletler eklenince satır etkinleştirilip kullanıcının palet seçtiği ekrana bağlanır.

## Site
- Paylaşılan maç bağlantısı `https://santralive.com/bulten#<tarih>/<maç anahtarı>`: uygulama yüklüyse App Links ile uygulamada açılır (`MainActivity.handleLink`, doğrulama `docs/.well-known/assetlinks.json`, site APK'sinin imza parmak izi). Play sürümü için Play Console'daki uygulama imzalama anahtarının parmak izi de bu dosyaya eklenmeli.
- Uygulamanın yazı tipi: Plus Jakarta Sans (`res/font/jakarta.ttf`, değişken; `Theme.kt` `AppFont`), lisans `third_party/PlusJakartaSans-OFL.txt`.
- Sayfalar `tools/site/build.py` ile üretilir (`python3 tools/site/build.py` → `docs/*.html`); `docs/*.html` elle düzenlenmez (`onay.html` hariç).
- Bülten verisi veri deposundaki `data/bulletin/*.json` (aynı motor, `tools/bulletin/Export.kt`, `bulletin.sh` ile üretilir).

## Supabase
- Veritabanı değişiklikleri `supabase/push_vNN.sql` dosyalarında; uygulandıktan sonra dosya olarak saklanır.
- Edge function (`supabase/functions/favori-bildirim`) bu oturumlardan dağıtılamaz: kullanıcı Supabase panelinden dağıtır.
- Ölçek (v31): canlı skor `live_fx.changed_at` ile yalnızca değişen satırlar istenir; bildirimler yeni sürümlerde FCM konusu (`m_<maç>`, `push_tokens.topics`) ile maç başına tek mesaj; forum küfür/bağlantı süzgeci `comments_filter`.
- Favoriler (uygulama): maçlar tek tek favorilenmez. Favori **takımlar** (maçları listenin başında, lig / kupa / Avrupa maçlarının bildirimleri hep açık) ve favori **ligler / turnuvalar** (`MainViewModel.favoriteComps`, telefonda `fav_ligler`, bildirim yok; maç listesinde en üstte, lig başlığında ve puan durumu üst çubuğunda yıldız). Menü: KISAYOLLAR → Favorilerim (`FavoriteTeamsPage.kt`, iki sekme). Takım seçme ekranı `TeamPickerPage.kt` (lig sekmeleri, sınırsız takım); yeni hesabın ilk girişinde açılır (`markNewAccount` / `takeNewAccount`). Sunucudaki `favorites` tablosu yalnızca favori takımların maçları için kullanılır (uygulama ekler); eski elle favorilenmiş, başlamamış maçlar kendiliğinden bırakılır (`syncFollowed`).
- Favori takımlar (v36, `push_v36.sql`): `favorite_teams` tablosu (uygulama yazar, telefonda da `takip_takimlar`). Favori takımın 7 gün içindeki maçları sunucudaki `favorites` tablosuna kendiliğinden eklenir (`MainViewModel.syncFollowed`, bildirimler hep açık; maçlar tek tek favorilenmez). Kadro ilk gelince `live_fx_lineup_push` tetikleyicisi "İlk 11'ler açıklandı" bildirimini yalnızca favori takım sahiplerine kuyruğa koyar (`ilk11:` etiketi; `push_take`: konu `t_<API takım kimliği>` ya da cihaz başına). Menüde KISAYOLLAR → Favorilerim (`FavoriteTeamsPage.kt`). Eşitleme: sunucudaki liste esas, telefonda yazılamamış ekleme / çıkarmalar (`takip_ekle`, `takip_sil`) üstüne uygulanıp sırayla yeniden denenir (`MainViewModel.flushFollow`).
- Favori maç bildirimleri (`live_fx_push`, en son `push_v38.sql`: olay listesi eksik gelince kırmızı kart iptali bildirilmez): maç başladı, gol / gol iptali (VAR), kırmızı kart (sarı kart bildirilmez), kırmızı kart iptali (VAR; 8 sn doğrulama, gol iptaliyle aynı yöntem), ilk yarı, maç sonucu. Fonksiyon değişince bütün gövde yeni `push_vNN.sql` dosyasına yazılır.
- Gizli anahtarlar (imza anahtarı, service_role, FCM hizmet hesabı) asla sohbete ya da depoya yazılmaz.

## API-Football hakkı (Pro: günde 7500, dakikada 300)
- Anahtar yalnızca sunucuda: Supabase Vault `apisports_key`, GitHub gizli anahtarı `APISPORTS_KEY` (veri deposu), bu ortamda proxy (`x-apisports-key: proxy-injected`). Uygulama ve site API'ye hiç istek atmaz.
- Tüketiciler: canlı skor sunucusu (`supabase/live_v29.sql`, `api_usage` tablosu günlük sayaç ve kalan hak; kalan <1500 tasarruf, <300 yalnız canlı skor) ve veri güncellemesi (`fetch_apif.py --write`, çalışma başına ≤500, 2500 hak canlı skora bırakılır; kullanım gizli depodaki `usage.csv`).
- Ham API kaydı lisans gereği gizli depoda (`oguzkazankaya/mactahmin-apif`, veri deposunda `apif/store`); açık depoya ham veri konmaz.
- Arşiv (2010-11 .. 2022-23): bir kez indirildi, ham kayıt `mactahmin-apif` deposunun `arsiv` dalında; dosyalar `apif_archive.py --csv` ile yazıldı (`data/events/`, `data/archive/teams.csv`, eski sezon CSV'leri). Uygulama arşivi `data/ArchiveService.kt` ile istenince indirir; motor yalnızca son 4 sezonu okur.
- Sakatlık / ceza: `injuries?date=` (günde ~20 istek; bugün-yarın 2,5 saatte, sonraki 2 gün 12 saatte bir) → yan dosya `injuries` → `data/matchinfo/<sc>.json` (−3..+7 gün maçlar: eksikler, **muhtemel 11**, stadyum, şehir, hakem, teknik direktör). Muhtemel 11: son 45 günde yerel kupa dışı son maçın kadrosu; sakat/cezalı ya da kadroda olmayanın yerine son 6 maçta aynı mevkide en çok oynayan (bayrak 1 yeni, 2 şüpheli). Uygulama: `data/MatchData.kt`.
- Bitmiş maç dosyaları: `data/match/<sc>/<Londra tarihi>_<evApi>_<depApi>.json` (istatistikler, kadrolar, olaylar, oyuncu başına 20 alanlı ayrıntı `fetch_apif._detail_stats`); canlı tabloda olmayan maçlarda uygulama bunları okur (`MainViewModel.matchFile`). Oyuncu günlüğü satırının 20. alanı aynı ayrıntı dizisi.
- Maç olaylarında oyuncu adına dokununca oyuncu sayfası açılır (`MatchEvent.playerId` / `assistId`, canlı veride `pi` / `ai`; yalnızca güncel sezon).
- Teknik direktör profili: skor kartındaki "TD" adına dokununca (`LocalOpenCoach`, `ui/CoachPage.kt`, `Page.Coach`). Veri `data/coaches/<sezon>.json` (ek API isteği yok); son 4 sezon motorun maçlarıyla, eskileri (2011-12'den) istenince arşivden (`MainViewModel.coachGames`). Ad eşleştirme baş harf + soyad (`Coaches.key`: "T. Frank" = "Thomas Frank").
- Puan durumları sayfası: üstte tek yarışma seçici (`Table.kt` `CompPicker`, Ligler / Avrupa grupları), başlıklar `CompTitle` ("bayrak Ülke - logo Lig"; takım sayfası da). Maç listesi ve sitedeki bülten başlıklarında lig logosu yok ("bayrak Ülke - Lig", `showLogo = false`; kullanıcı beğenmedi). Maç listesinde lig favoriye eklenip çıkarılınca bölüm animasyonsuz hemen yerine geçer, liste olduğu yerde kalır (`requestScrollToItem`).
- Hesabım → Engellenenler (`ForumViews.kt` `BlockedUsers`, boşken de görünür). Kullanım koşulları / gizlilik metni (`tools/site/build.py`) uygulamadaki bölüm adlarıyla aynı tutulur; uygulamada değişen bir özellik (favoriler, bildirimler, hesap silme, engelleme) metne de işlenir.
- Lig / kupa logoları veri deposunda saklanır (`logos/l/<API kimliği>.png`, `apif_write.mirror_logos`); uygulama `CompLogo` / `Media.leagueMirror`, site aynı adres.
- Maç sonu manşeti: `core/Headline.kt` (`Headlines.build`: skor, olaylar, istatistik, oyuncu puanı; ek istek yok), kart `ui/HeadlineCard.kt` biten maçta "Maç olayları"nın üstünde. Her durumun birkaç kalıbı var, maç anahtarından türetilen `seed` ile seçilir (aynı maç hep aynı manşet, farklı maçlar farklı kalıp). Takım adlarına ek getirilmez ("karşısında", "deplasmanında", "ile"); oyuncu adına ilgi / ayrılma eki (`genitive`, `ablative`), sayılara bulunma / ayrılma / -lık eki (`locative`, `numAblative`, `numLik`). Oyuncu adının doğru yazımı oyuncu dizininden (`players/<sezon>/index.csv`, olaydaki `MatchEvent.playerId` ile; uzun yabancı adlarda maçtaki kısa ad).
- Canlı maçta oyuncu istatistikleri: `supabase/live_players_v34.sql` (`live_fx.ratings` / `pstats`, ek API isteği yok).
- Krallıklar `leaders.csv`: gol, asist (ilk 25) + şut, kilit pas, top kapma+araya girme, çalım, kurtarış, kart, puan ortalaması (ilk 15).
- Bitmiş maçın ayrıntısı bir kez alınır; geçmiş sezonlar yeniden istenmez. Elle deneme yaparken `status` sorgusu (kotadan düşmez) ile kalan hak kontrol edilir.

## Tahmin motoru: maç öncesi ve canlı (iki ayrı motor)
- **Maç öncesi** (merkezde, veri CI'ı): modelimiz (reyting + istatistik + Elo, ilk 11) maçın kendi piyasa oranlarıyla harmanlanır (`core/MarketFit.kt`: kâr payı çıkarılır, 1X2 + 2,5 Alt/Üst + KG'ye skor dağılımı oturtulur; goller %90 piyasa, korner/kart toplamı %70 piyasa). Tahminler `Engine.PREDICTIONS_SINCE` (2026-01-01) ve sonrası başlayan maçlar için (`Engine.predictable`); öncesi hiç hesaplanmaz, yalnızca skor ve maç bilgisi gösterilir.
- Öneri kuralı: yalnızca piyasa oranı **1,30'u geçen** seçenekler (`MarketBook.MIN_ODDS`), oranı olmayan seçenek hiç hesaplanmaz; olasılık sınırı canlıyla aynı (`Simulator.MIN_PROB`..`MAX_PROB`).
- Oranlar veri hattında `Mk` sütunu (`fetch_apif.market_book`, pazar kodları `MarketBook` belgesinde). Verisi yetersiz yerel kupa maçı (`limited`) hesaplanmaz.
- **Kilitli tahminler**: `data/frozen/<sezon>/<KOD>.csv` (maç başlayınca kilitlenir, bir daha değişmez) ve `open.csv` (başlamamış maçlar, başlangıca kadar güncellenir). Bülten üreticisi (`tools/bulletin/Export.kt`, `Prematch`) yazar; uygulama ve site kaydı gösterir, yeniden hesaplamaz.
- Son bilgiler: veri deposunda `prematch.py` + `.github/workflows/prematch.yml` (15 dakikada bir; 75 dk içinde başlayacak maçların ilk 11'i ve son oranları → `data/prematch/<sezon>.csv`; yaklaşan maç yoksa istek atmaz).
- **Canlı** (uygulamada, `core/LiveSim.kt`): önce kendi simülasyonu (modelimiz `Analysis.model`, sahadaki kadro gücü / oyuncu değişiklikleri, kırmızı kart, isabetli şut; piyasa oranı yok), sonra maç öncesinin son kilitli tahmini aynı skordan kalan süreye uygulanır ve skor dağılımları `LiveSim.PREMATCH_WEIGHT` (0,75, ölçümle seçildi) payıyla karıştırılır; maç bitince gösterilmez.
- Motor değişikliğinden sonra: `check.sh` + `backtest.sh ../mactahmin-data/data 2627 [oran defteri]` (3. argüman prematch.csv biçiminde tam oran defteri: bütün pazarlarla ölçüm).

## Sezonluk güncelleme
- Ulusal liglerde Avrupa kupası / küme düşme bölgeleri `core/Zones.kt` içinde (uygulama ve site aynı yerden okur). Sezon sonuna doğru (Mayıs) UEFA katsayı sıralamasına ve lig kurallarına göre gözden geçirilir; `SEASON` / `NEXT` güncellenir.

## Dikkat
- Bildirim zamanlayıcıları / cron değişiklikleri kullanıcı onayı ister.
- Veri deposunun `main` dalına push her seferinde kullanıcı onayı ister.
