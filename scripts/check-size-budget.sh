#!/usr/bin/env bash
# Presupuesto de tamaño para DaVE Player (v7.6.6).
# Uso: scripts/check-size-budget.sh <apk-release> [aab-release]
set -euo pipefail

APK="${1:-app/build/outputs/apk/release/app-release.apk}"
AAB="${2:-app/build/outputs/bundle/release/app-release.aab}"
MAX_APK_BYTES="${MAX_APK_BYTES:-12582912}"   # 12 MiB
MAX_AAB_BYTES="${MAX_AAB_BYTES:-22020096}"   # 21 MiB (el AAB incluye recursos sin optimizar por split)

human() { awk -v b="$1" 'BEGIN { printf "%.2f MiB", b / 1048576 }'; }
check() {
  local label="$1" file="$2" limit="$3"
  if [[ ! -f "$file" ]]; then
    echo "ERROR: falta $label en $file" >&2
    return 1
  fi
  local bytes
  bytes=$(stat -c%s "$file")
  echo "$label: $(human "$bytes") ($bytes bytes) / límite $(human "$limit") ($limit bytes)"
  if (( bytes > limit )); then
    echo "ERROR: $label supera el presupuesto de tamaño" >&2
    return 1
  fi
}

check "APK release" "$APK" "$MAX_APK_BYTES"
if [[ -n "$AAB" && -f "$AAB" ]]; then
  check "AAB release" "$AAB" "$MAX_AAB_BYTES"
fi
echo "Presupuesto de tamaño OK"
