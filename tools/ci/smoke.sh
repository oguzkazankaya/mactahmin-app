#!/bin/bash
# Sanal telefonda deneme (GitHub Actions, Android öykünücüsü): derlenen APK kurulur, açılır, birkaç ekran gezilir.
# Uygulama çökerse smoke/CRASH dosyası yazılır (iş akışı bu durumda sürümü yayınlamaz).
# Ekran görüntüleri ve günlük smoke/ klasörüne yazılır (iş akışının "artifacts" bölümünden indirilebilir).
# Rastgele dokunuş kullanılmaz (monkey yalnızca uygulamayı açmak için): hata bildirimi gönderme gibi gerçek işlemler tetiklenmesin.
APK="$1"
PKG=com.mactahmin.yeni
OUT=smoke
mkdir -p "$OUT"

shot() {
  adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  # ekran günlüğe de özetlenir (görüntü dosyası indirilemese de denetlenebilsin):
  # açık pencere, görüntü boyutu (boş / tek renk ekran çok küçük olur) ve ekrandaki yazılar
  echo "== ekran $1: $(stat -c %s "$OUT/$1.png" 2>/dev/null) bayt, $(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus | tr -d '\r' | sed 's/^ *//')"
  adb shell uiautomator dump --compressed /sdcard/ui.xml 2>&1 | tr -d '\r' | grep -v "UI hierchary dumped" | head -2
  adb shell cat /sdcard/ui.xml > "$OUT/$1.xml" 2>/dev/null
  grep -o 'text="[^"]\+"\|content-desc="[^"]\+"' "$OUT/$1.xml" 2>/dev/null | sed 's/^[a-z-]*="//; s/"$//' | head -40 | tr '\n' '|' ; echo
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
}
alive() { [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; }

adb install -r "$APK" || { echo "kurulamadı"; echo "kurulum" > "$OUT/CRASH"; exit 0; }
adb logcat -c || true
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
# ilk açılış: veriler internetten indirilir ve motor kurulur
sleep 30
shot 1-acilis
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${W%x*}; SH=${W#*x}
cx=$((SW / 2))
# liste aşağı kaydırılır
adb shell input swipe $cx $((SH * 3 / 4)) $cx $((SH / 4)) 400; sleep 3; shot 2-kaydirma
adb shell input swipe $cx $((SH / 4)) $cx $((SH * 3 / 4)) 400; sleep 2
# ekranın üst-orta bölümündeki bir maça dokunulur (tahmin / maç sayfası)
adb shell input tap $cx $((SH * 2 / 5)); sleep 10; shot 3-dokunus
adb shell input keyevent KEYCODE_BACK; sleep 3; shot 4-geri
# uygulama arka plana alınıp yeniden açılır
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 6; shot 5-yeniden

adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt" || ! alive; then
  echo "::error::Uygulama sanal telefonda çöktü ya da kapandı"
  grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -80
  echo "cokme" > "$OUT/CRASH"
else
  echo "Sanal telefonda deneme geçti: uygulama açıldı, gezildi, çökme yok."
fi
grep -E "AndroidRuntime|SantraLive" "$OUT/logcat.txt" | tail -40 || true
exit 0
