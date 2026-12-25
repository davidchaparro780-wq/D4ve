#!/usr/bin/env bash
# Verifica que el APK release cumpla la alineación de páginas de 16 KB
# exigida por Android 15+ para librerías nativas.
# Uso: scripts/check-16kb-alignment.sh [apk-release]
set -euo pipefail

APK="${1:-app/build/outputs/apk/release/app-release.apk}"
if [[ ! -f "$APK" ]]; then
  echo "ERROR: falta APK en $APK" >&2
  exit 1
fi

ZIPALIGN="${ZIPALIGN:-}"
if [[ -z "$ZIPALIGN" ]]; then
  for root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk"; do
    [[ -n "$root" && -d "$root/build-tools" ]] || continue
    candidate=$(find "$root/build-tools" -maxdepth 2 -type f -name zipalign | sort -V | tail -1 || true)
    if [[ -n "$candidate" ]]; then
      ZIPALIGN="$candidate"
      break
    fi
  done
fi

if [[ -z "$ZIPALIGN" || ! -x "$ZIPALIGN" ]]; then
  echo "ERROR: no se encontró zipalign de Android SDK" >&2
  exit 1
fi

if ! "$ZIPALIGN" -c -P 16 4 "$APK"; then
  echo "ERROR: $APK no está alineado a páginas de 16 KB" >&2
  exit 1
fi

if command -v unzip >/dev/null 2>&1; then
  SO_COUNT=$(unzip -l "$APK" | grep -cE 'lib/[^/]+/.*\.so$' || true)
else
  SO_COUNT="?"
fi
echo "Alineación 16 KB OK ($APK, librerías .so: $SO_COUNT)"
