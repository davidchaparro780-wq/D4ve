#!/usr/bin/env bash
# Prueba smoke best-effort por ADB: instala el APK con -r, lanza la app, recoge
# versión y logcat y busca crashes. Nunca ejecuta `pm clear` ni desinstala.
# Si no hay dispositivo conectado, termina con éxito y lo indica.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APK="${1:-$ROOT/app/build/outputs/apk/debug/app-debug.apk}"
PKG="${DAVE_PACKAGE:-com.auraplayer}"
ACTIVITY="${DAVE_ACTIVITY:-$PKG/.MainActivity}"
OUT_DIR="${ADB_SMOKE_OUT:-/tmp/opencode/adb-smoke}"

ADB_BIN="${ADB:-}"
if [ -z "$ADB_BIN" ]; then
  if command -v adb >/dev/null 2>&1; then
    ADB_BIN="$(command -v adb)"
  elif [ -x /var/home/zirakitop/.cache/dave-build/android-sdk/platform-tools/adb ]; then
    ADB_BIN=/var/home/zirakitop/.cache/dave-build/android-sdk/platform-tools/adb
  else
    echo "ADB no disponible; se omite la prueba física (best-effort)."
    exit 0
  fi
fi

state="$("$ADB_BIN" get-state 2>/dev/null || true)"
if [ "$state" != "device" ]; then
  echo "ADB sin dispositivo conectado (estado: ${state:-desconocido}); se omite la prueba física (best-effort)."
  exit 0
fi

if [ ! -f "$APK" ]; then
  echo "No se encontró el APK: $APK" >&2
  exit 2
fi

mkdir -p "$OUT_DIR"
echo "Instalando $APK sobre la versión existente (install -r, sin desinstalar)..."
if ! "$ADB_BIN" install -r "$APK"; then
  echo "Fallo al instalar el APK; revisa espacio, firma y bloqueo de instalación." >&2
  exit 1
fi

"$ADB_BIN" logcat -c 2>/dev/null || true
if ! "$ADB_BIN" shell am start -W -n "$ACTIVITY" > "$OUT_DIR/start.txt" 2>&1; then
  echo "No se pudo lanzar $ACTIVITY; revisa la salida en $OUT_DIR/start.txt" >&2
  cat "$OUT_DIR/start.txt" >&2
  exit 1
fi
sleep 4

{
  echo "APK: $APK"
  echo "SHA-256: $(sha256sum "$APK" | awk '{print $1}')"
  "$ADB_BIN" shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionCode=|versionName=' | head -2 || true
  "$ADB_BIN" shell getprop ro.build.version.release 2>/dev/null || true
  "$ADB_BIN" shell getprop ro.build.version.sdk 2>/dev/null || true
  "$ADB_BIN" shell getprop ro.product.model 2>/dev/null || true
} | tee "$OUT_DIR/version.txt"

"$ADB_BIN" logcat -d -t 600 > "$OUT_DIR/logcat.txt" 2>/dev/null || true
if grep -E 'FATAL EXCEPTION|AndroidRuntime: (FATAL|Process: )|Process: com\.auraplayer.* has died' "$OUT_DIR/logcat.txt" >/dev/null 2>&1; then
  echo "Se detectaron errores fatales en logcat; revisa $OUT_DIR/logcat.txt" >&2
  grep -n -A 12 'FATAL EXCEPTION' "$OUT_DIR/logcat.txt" | head -60 >&2
  exit 1
fi

if "$ADB_BIN" shell pidof "$PKG" >/dev/null 2>&1; then
  echo "App en ejecución; sin crashes fatales en la ventana revisada."
else
  echo "Aviso: el proceso de $PKG no aparece activo tras el arranque; revisa $OUT_DIR/logcat.txt" >&2
  exit 1
fi
echo "Salida guardada en $OUT_DIR"
