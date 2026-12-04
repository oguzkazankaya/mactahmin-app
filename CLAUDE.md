# Santra Live — çalışma notları

Kullanıcıyla Türkçe konuşulur. Android uygulaması (Kotlin/Compose), santralive.com sitesi (`docs/`, GitHub Pages) ve Supabase arka ucu bu depoda; veriler `oguzkazankaya/mactahmin-data` deposunda.

## Yayın akışı
- Her push (docs/, supabase/, tools/ ve .md dışı) CI'da APK derler ve **sürüm yayınlar** (`.github/workflows/build.yml`).
- Sürüm serisi `app/version.txt` (ör. `1.2`), yama numarası sırayla verilir (v1.2.0, v1.2.1 …).
- Ara çalışmayı yayınlamadan yedeklemek için commit mesajına `[yayınsız]` yaz: yalnızca derlenir, notları bir sonraki sürüme girer.
- Commit mesajları Türkçe ve sürüm notu olarak okunur (kullanıcı "Sürüm geçmişi"nde görür).

## Yayından önce denetim
- `tools/check/check.sh ../mactahmin-data/data` — tahmin motoru (`core/`) ve bülten üreticisi Kotlin ile derlenir (Android SDK gerekmez, ~15 sn), parmak izi yazdırılır.
- Davranışı değiştirmemesi gereken düzenlemede (hızlandırma, yeniden düzenleme) hash önce ve sonra aynı olmalı.
- `ui/` ve `data/` Android'e bağlı: yalnızca CI derler.
- Tahmin motorunda davranış değiştiren bir değişiklikten sonra isabet ölçümü: `tools/check/backtest.sh ../mactahmin-data/data` (~35 sn; 2024-25'ten beri üst lig maçları maç öncesi tahminle yeniden değerlendirilir, piyasa oranlarıyla karşılaştırılır). Değişiklikten önce ve sonra log-loss / RPS karşılaştırılır.
- Uygulama bu ortamda da derlenebilir: `ANDROID_HOME=$HOME/android-sdk ./gradlew assembleSiteDebug --no-daemon -q` (SDK yoksa önce kurulmalı: platform 36, build-tools 35). Ekran görüntüsü testleri: `testSiteDebugUnitTest -Pshots`.
- Açılış profili (baseline profile): `baselineprofile/` modülü, `.github/workflows/build.yml` içindeki `profil` işi (commit mesajında `[profil]` olunca çalışır, sanal telefonda üretip `app/src/main/generated/baselineProfiles/`'e yazar). Arayüz çok değişince yeniden çalıştırılır.
- İki dağıtım (product flavor): `site` (indirilen APK, uygulama içi güncelleyici: `src/site`) ve `play` (Google Play, AAB; güncelleyici ve kurulum izni yok: `src/play`). CI her sürümde `SantraLive.apk` ve `SantraLive-play.aab` yayınlar.

## Site
- Sayfalar `tools/site/build.py` ile üretilir (`python3 tools/site/build.py` → `docs/*.html`); `docs/*.html` elle düzenlenmez (`onay.html` hariç).
- Bülten verisi veri deposundaki `data/bulletin/*.json` (aynı motor, `tools/bulletin/Export.kt`, `bulletin.sh` ile üretilir).

## Supabase
- Veritabanı değişiklikleri `supabase/push_vNN.sql` dosyalarında; uygulandıktan sonra dosya olarak saklanır.
- Edge function (`supabase/functions/favori-bildirim`) bu oturumlardan dağıtılamaz: kullanıcı Supabase panelinden dağıtır.
- Ölçek (v31): canlı skor `live_fx.changed_at` ile yalnızca değişen satırlar istenir; bildirimler yeni sürümlerde FCM konusu (`m_<maç>`, `push_tokens.topics`) ile maç başına tek mesaj; forum küfür/bağlantı süzgeci `comments_filter`.
- Gizli anahtarlar (imza anahtarı, service_role, FCM hizmet hesabı) asla sohbete ya da depoya yazılmaz.

## API-Football hakkı (Pro: günde 7500, dakikada 300)
- Anahtar yalnızca sunucuda: Supabase Vault `apisports_key`, GitHub gizli anahtarı `APISPORTS_KEY` (veri deposu), bu ortamda proxy (`x-apisports-key: proxy-injected`). Uygulama ve site API'ye hiç istek atmaz.
- Tüketiciler: canlı skor sunucusu (`supabase/live_v29.sql`, `api_usage` tablosu günlük sayaç ve kalan hak; kalan <1500 tasarruf, <300 yalnız canlı skor) ve veri güncellemesi (`fetch_apif.py --write`, çalışma başına ≤500, 2500 hak canlı skora bırakılır; kullanım gizli depodaki `usage.csv`).
- Ham API kaydı lisans gereği gizli depoda (`oguzkazankaya/mactahmin-apif`, veri deposunda `apif/store`); açık depoya ham veri konmaz.
- Arşiv (2010-11 .. 2022-23): bir kez indirildi, ham kayıt `mactahmin-apif` deposunun `arsiv` dalında; dosyalar `apif_archive.py --csv` ile yazıldı (`data/events/`, `data/archive/teams.csv`, eski sezon CSV'leri). Uygulama arşivi `data/ArchiveService.kt` ile istenince indirir; motor yalnızca son 4 sezonu okur.
- Bitmiş maçın ayrıntısı bir kez alınır; geçmiş sezonlar yeniden istenmez. Elle deneme yaparken `status` sorgusu (kotadan düşmez) ile kalan hak kontrol edilir.

## Sezonluk güncelleme
- Ulusal liglerde Avrupa kupası / küme düşme bölgeleri `core/Zones.kt` içinde (uygulama ve site aynı yerden okur). Sezon sonuna doğru (Mayıs) UEFA katsayı sıralamasına ve lig kurallarına göre gözden geçirilir; `SEASON` / `NEXT` güncellenir.

## Dikkat
- Bildirim zamanlayıcıları / cron değişiklikleri kullanıcı onayı ister.
- Veri deposunun `main` dalına push her seferinde kullanıcı onayı ister.
