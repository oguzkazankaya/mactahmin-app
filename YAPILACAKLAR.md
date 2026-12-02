# Google Play öncesi yapılacaklar

Uygulama Google Play'e yüklenmeden önce mutlaka tamamlanacak işler.

## 1. Canlı veriyi resmi bir API'ye taşı (zorunlu)
- Şu an fikstür, canlı skor, kadro ve maç olayları ESPN'in resmi olmayan uç noktalarından geliyor; ESPN kapatır ya da değiştirirse uygulama ve site bozulur.
- Ücretli, uygun fiyatlı bir futbol API'si seçilecek (ör. API-Football, SportMonks; güncel fiyat ve kapsam — özellikle Süper Lig ve UEFA kupaları — karşılaştırılacak).
- API anahtarı uygulamaya / siteye konmayacak: Supabase'de bir ara katman (Edge Function + zamanlanmış görev) API'yi sabit aralıkla sorgulayıp sonucu veritabanına yazacak; uygulama ve site oradan okuyacak (herkes aynı veriyi eş zamanlı görür, kullanıcı sayısı API kotasını etkilemez).
- Geçmiş istatistikler (football-data.co.uk) tahmin modeli için kalmaya devam edebilir.

## 2. Google Play politikaları
- Uygulama bahis oranı ve öneri gösteriyor: Google Play'in kumar / bahis içerik politikası gözden geçirilecek; gerekirse oran ve "öneri" dili buna göre düzenlenecek, 18+ içerik derecelendirmesi alınacak.
- Gizlilik politikası hazır: https://santralive.com/gizlilik.html (Play Console'daki Veri güvenliği formuyla uyumlu doldurulacak).
- Hesap silme bağlantısı hazır: https://santralive.com/hesap.html (Play, uygulama dışından hesap silme yolu ister).

## 3. Teknik
- Uygulama Play için App Bundle (AAB) olarak ve Play App Signing ile yayınlanacak; uygulama içi GitHub güncellemesi Play sürümünde kapatılacak.
- Hedef Android sürümü (targetSdk) Play'in o günkü şartına göre güncellenecek.
- Supabase'deki geçici yönetim erişim anahtarı (claude) silinecek.
