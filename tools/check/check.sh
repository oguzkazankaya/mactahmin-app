#!/usr/bin/env bash
# Yayından önce hızlı denetim (Android SDK gerekmez): tahmin motoru (core) ve bülten üreticisi Kotlin ile derlenir,
# motor veri deposunun kopyası üzerinde çalıştırılıp parmak izi yazdırılır.
#   tools/check/check.sh ../mactahmin-data/data [2026-12-03]
# Derleyici ilk çalışmada ~/.cache/santra-kotlinc altına indirilir (bulletin.sh ile aynı sürüm).
set -euo pipefail
DATA="${1:?veri klasörü gerekli (mactahmin-data/data)}"
DAY="${2:-}"
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
KV=2.0.21
KC="$HOME/.cache/santra-kotlinc/$KV"
if [ ! -x "$KC/kotlinc/bin/kotlinc" ]; then
  mkdir -p "$KC"
  curl -sSfL -o "$KC/kc.zip" "https://github.com/JetBrains/kotlin/releases/download/v$KV/kotlin-compiler-$KV.zip"
  unzip -q -o "$KC/kc.zip" -d "$KC" && rm -f "$KC/kc.zip"
fi
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
if ! "$KC/kotlinc/bin/kotlinc" "$ROOT"/app/src/main/java/com/mactahmin/app/core/*.kt "$ROOT/tools/bulletin/Export.kt" \
  "$ROOT/tools/check/Fp.kt" -include-runtime -d "$OUT/check.jar" > "$OUT/kc.log" 2>&1 || [ ! -s "$OUT/check.jar" ]; then
  grep -v '^warning' "$OUT/kc.log" || true
  echo "DERLEME HATASI"; exit 1
fi
echo "derleme tamam"
java -cp "$OUT/check.jar" com.mactahmin.tools.FpKt "$DATA" $DAY 2>&1 | grep -v '^Picked up'
