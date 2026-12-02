# Maç Tahmin (Android)

Süper Lig, Premier League, La Liga, Bundesliga, Serie A, Ligue 1 ve Avrupa kupaları için maç tahmin uygulaması.
Veriler [mactahmin-data](https://github.com/oguzkazankaya/mactahmin-data) deposundan okunur.

## Telefona kurulum

Her `push` sonrasında GitHub Actions APK'yı derler ve **Releases** bölümüne ekler.
Telefondan en son sürümü indirmek için: <https://github.com/oguzkazankaya/mactahmin-app/releases/latest>
(`MacTahmin.apk` dosyasına dokun, indir ve kur). Yeni sürüm eskisinin üzerine kurulur, veriler silinmez.

İlk kurulumdan sonra APK'yı tekrar indirmene gerek yok: uygulama açılışta (ve yenile düğmesine basınca)
yeni sürüm olup olmadığına bakar, varsa **Güncelle** penceresi çıkar. Pencerede o sürümün yenilikleri
(commit mesajı) görünür. İlk güncellemede Android, Maç Tahmin'e "bilinmeyen uygulamaları yükle" izni ister.

### İmza anahtarı

APK'lar `KEYSTORE_BASE64` adlı GitHub Actions secret'ındaki anahtarla imzalanır (anahtar depoda değildir).
Bu secret silinir ya da değişirse yeni APK'lar telefondaki sürümün üzerine kurulamaz.

## Özellikler

- **Maçlar**: yaklaşan maçlar, 1/X/2 olasılıkları, olası skor, beklenen gol, 2.5 üst, karşılıklı gol
- **Maç analizi**: skor olasılıkları, gol piyasaları, bahis oranlarıyla karşılaştırma, son 5 maç, aralarındaki maçlar, takım güçleri
- **Puan durumu** ve modelin **güç sıralaması**; Avrupa kupalarında lig aşaması, eleme turları ve kalan maçlar
- **Tahmin Yap**: aynı ligden istediğin iki takımı karşılaştır
- İnternet yokken son indirilen verilerle çalışır

## Model

- Lig maçları: zaman ağırlıklı Poisson modeli (Dixon-Coles düzeltmeli). Son 3 sezon kullanılır,
  maçların ağırlığı 240 günde yarıya iner; xG verisi olan maçlarda gol ve xG karıştırılır. Yeni çıkan takımlar
  zayıf varsayımla başlar.
- Avrupa kupaları: **yalnızca Avrupa kupası maçlarından** hesaplanan Avrupa Elo puanı (son 3 sezon; lig Elo'sundan
  tamamen bağımsız). Elo farkı beklenen gole çevrilir; parametreler 1.300+ kupa maçında kalibre edildi.
- Lig Elo'su yalnızca lig maçlarından hesaplanır ve sadece lig ekranlarında gösterilir.

## Avrupa kupaları ekranı (Puan Durumu sekmesi)

- **Lig Aşaması**: UEFA'nın resmi tablosu (ESPN) + kalan maçların 4000 kez simülasyonuyla "ilk 8" ve "ilk 24" olasılıkları
- **Eleme Turları**: play-off, son 16, çeyrek final, yarı final ve final eşleşmeleri; toplam skor, tur atlayan,
  oynanmamış turlarda tur atlama olasılığı
- **Kalan Maçlar**: haftalara / turlara göre gruplanmış oynanmamış maçlar ve tahminleri

## Kod yapısı

- `app/src/main/java/com/mactahmin/app/core/` Android'den bağımsız model ve veri ayrıştırma
- `app/src/main/java/com/mactahmin/app/data/` veri indirme ve önbellek
- `app/src/main/java/com/mactahmin/app/ui/` Jetpack Compose ekranları
