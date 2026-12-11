#!/usr/bin/env bash
# Tahmin isabet ölçümü (Android SDK gerekmez):
#   tools/check/backtest.sh ../mactahmin-data/data [ilk sezon, ör. 2425] [oran defteri, prematch.csv biçimi]
# Bu sezonun (ya da verilen sezondan sonraki) oynanmış, korner / kart oranları da olan (tam oran defterli) maçları
# (son zamanlar; bütün sezon için BT_ALL=1) maç öncesi tahminle yeniden değerlendirilir ve piyasa oranlarıyla karşılaştırılır (~1-2 dk).
set -euo pipefail
DATA="${1:?veri klasörü gerekli (mactahmin-data/data)}"
FROM="${2:-2627}"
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
if ! "$KC/kotlinc/bin/kotlinc" "$ROOT"/app/src/main/java/com/mactahmin/app/core/*.kt "$ROOT/tools/check/Backtest.kt" \
  -include-runtime -d "$OUT/bt.jar" > "$OUT/kc.log" 2>&1 || [ ! -s "$OUT/bt.jar" ]; then
  grep -v '^warning' "$OUT/kc.log" || true
  echo "DERLEME HATASI"; exit 1
fi
java -cp "$OUT/bt.jar" com.mactahmin.tools.BacktestKt "$DATA" "$OUT/preds.csv" "$FROM" ${3:+"$3"} 2>&1 | grep -v '^Picked up' || true
python3 "$ROOT/tools/check/backtest.py" "$OUT/preds.csv"
# BT_TRACE=<klasör>: bütün aday seçenekler ve öneriler o klasöre kopyalanır (seçim kurallarını denemek için)
if [ -n "${BT_TRACE:-}" ]; then mkdir -p "$BT_TRACE" && cp "$OUT"/preds*.csv "$BT_TRACE"/; fi
