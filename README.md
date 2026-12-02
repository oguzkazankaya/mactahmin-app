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
- **Puan durumu** ve modelin **güç sıralaması**
- **Tahmin Yap**: aynı ligden istediğin iki takımı karşılaştır
- İnternet yokken son indirilen verilerle çalışır

## Model

- Lig maçları: zaman ağırlıklı Poisson modeli (Dixon-Coles düzeltmeli). Son 3 sezon kullanılır,
  maçların ağırlığı 240 günde yarıya iner; xG verisi olan maçlarda gol ve xG karıştırılır. Yeni çıkan takımlar
  zayıf varsayımla başlar.
- Avrupa kupaları: bütün lig ve kupa maçlarından hesaplanan ortak Elo puanı; Elo farkı beklenen gole çevrilir
  (Avrupa maçlarında kalibre edildi).

## Kod yapısı

- `app/src/main/java/com/mactahmin/app/core/` Android'den bağımsız model ve veri ayrıştırma
- `app/src/main/java/com/mactahmin/app/data/` veri indirme ve önbellek
- `app/src/main/java/com/mactahmin/app/ui/` Jetpack Compose ekranları
