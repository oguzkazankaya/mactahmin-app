# Santra Live (Android)

Tam adı: **Santra Canlı Sonuçlar ve Öngörü**. Uygulamada şimdilik kısa ad (Santra) kullanılıyor.

Süper Lig, Premier League, La Liga, Bundesliga, Serie A, Ligue 1 ve Avrupa kupaları için canlı sonuç ve maç tahmin uygulaması (Santra Live).
Veriler [mactahmin-data](https://github.com/oguzkazankaya/mactahmin-data) deposundan okunur.

## Telefona kurulum

Her `push` sonrasında GitHub Actions APK'yı derler ve **Releases** bölümüne ekler.
Telefondan en son sürümü indirmek için: <https://github.com/oguzkazankaya/mactahmin-app/releases/latest>
(`SantraLive.apk` dosyasına dokun, indir ve kur). Yeni sürüm eskisinin üzerine kurulur, veriler silinmez.

İlk kurulumdan sonra APK'yı tekrar indirmene gerek yok: uygulama açılışta (ve yenile düğmesine basınca)
yeni sürüm olup olmadığına bakar, varsa **Güncelle** penceresi çıkar. Pencerede o sürümün yenilikleri
(commit mesajı) görünür. İlk güncellemede Android, Santra'ya "bilinmeyen uygulamaları yükle" izni ister.

### İmza anahtarı

APK'lar `KEYSTORE_BASE64` adlı GitHub Actions secret'ındaki anahtarla imzalanır (anahtar depoda değildir).
Bu secret silinir ya da değişirse yeni APK'lar telefondaki sürümün üzerine kurulamaz.

## Özellikler

Tek sayfa:

- **Maçlar**: tarih şeridiyle günler arasında gezinme, lig başlıkları altında açılıp kapanan bölümler
- Her maç **10.000 kez simüle edilir**; her bahis türünden en olası durum, bahis oranı en az 1,45 olacak
  şekilde önerilir (ör. "1X & 3,5 Alt %66 · oran ~1,43"). Geçmiş maçlarda tutan tahminler yeşil tik,
  tutmayanlar kırmızı çarpı.
- **Maç Detayları** (maça dokununca): simülasyon tahminleri, skor / gol / korner / kart olasılıkları,
  oran karşılaştırması, o ligin güncel puan durumu (iki takım vurgulu, Elo puanlarıyla), son 5 maç,
  aralarındaki maçlar
- Uygulama içinden güncelleme (sağ üst menü)

## Model

- **Goller**: Elo puanı ile maç istatistiklerinin (zaman ağırlıklı Poisson, xG destekli) harmanı.
  Ligde %50 lig Elo'su + %50 istatistik; Avrupa'da %60 Avrupa Elo'su + %40 Avrupa istatistikleri.
  Ağırlıklar geçmiş maçlarda test edilerek seçildi. Lig ve Avrupa Elo'ları birbirinden tamamen ayrıdır.
- **Korner ve kart**: takım bazlı model, negatif binom dağılımı (kartta hakem etkisi büyük olduğu için
  daha güçlü ortalamaya çekme).
- **Simülasyon**: skor, korner ve kart dağılımlarından 10.000 örnek; tahminler bu örneklerden sayılır.
  Gerçek ortalama oran yoksa bahis sitesi marjıyla tahmini oran hesaplanır.
- Geçmiş maçların tahminleri yalnızca o maçtan önceki verilerle hesaplanır.
- Bu sezon maç öncesi testte 1. tahmin %68, 2.–4. tahminler %62–65 tuttu.

## Kod yapısı

- `app/src/main/java/com/mactahmin/app/core/` Android'den bağımsız model ve veri ayrıştırma
- `app/src/main/java/com/mactahmin/app/data/` veri indirme ve önbellek
- `app/src/main/java/com/mactahmin/app/ui/` Jetpack Compose ekranları

## Bildirim sesleri

- `app/src/main/res/raw/bitis_dudugu.ogg`: maç sonu düdüğü. Kaynak: Wikimedia Commons,
  "218318 splicesound referee-whistle-blow-gymnasium.wav" (CC0, splicesound / Freesound),
  tek üfleme kısa-kısa-uzun düdük olarak düzenlendi.
- `app/src/main/res/raw/gol_sevinci.ogg`: gol sevinci (tribün). Kaynak: OpenGameArt, Gregor Quendel,
  "Free Crowd Cheering Sounds" — "04 - Strong cheering - II - Short" (CC BY 4.0,
  https://creativecommons.org/licenses/by/4.0/); 4.–9,5. saniyeleri alınıp giriş / çıkış yumuşatıldı ve ses düzeyi ayarlandı.
