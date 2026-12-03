# Santra Live R8 kuralları
# Adlar karıştırılmaz: hata bildirimlerindeki yığın izleri okunur kalsın, ad üzerinden çalışan kod (enum adları,
# tercihlerde saklanan değerler) etkilenmesin. Kullanılmayan kodun atılması ve iyileştirme açık.
-dontobfuscate

# Kaynak dosya ve satır numaraları yığın izlerinde kalsın
-keepattributes SourceFile,LineNumberTable

# Firebase Cloud Messaging hizmeti bildirimde adıyla başlatılır (manifest kuralı da korur; açıkça yazıldı)
-keep class com.mactahmin.app.data.SantraMessagingService { *; }
