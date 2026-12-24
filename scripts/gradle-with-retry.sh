#!/usr/bin/env bash
# Ejecuta Gradle con reintentos acotados ante fallos transitorios de red
# (por ejemplo HTTP 429 de Maven Central al descargar Robolectric).
set -uo pipefail

MAX_ATTEMPTS="${GRADLE_RETRY_ATTEMPTS:-4}"
BASE_DELAY="${GRADLE_RETRY_DELAY_SECONDS:-20}"

if [ "$#" -eq 0 ]; then
  echo "Uso: $0 <comando gradle...>" >&2
  exit 2
fi

LOG_DIR="${RUNNER_TEMP:-/tmp}"
mkdir -p "$LOG_DIR"

for attempt in $(seq 1 "$MAX_ATTEMPTS"); do
  LOG_FILE="$LOG_DIR/gradle-attempt-${attempt}.log"
  echo "Gradle intento ${attempt}/${MAX_ATTEMPTS}: $*"
  set +e
  "$@" 2>&1 | tee "$LOG_FILE"
  status=${PIPESTATUS[0]}
  set -e
  if [ "$status" -eq 0 ]; then
    exit 0
  fi
  if [ "$attempt" -ge "$MAX_ATTEMPTS" ]; then
    echo "Gradle falló tras ${MAX_ATTEMPTS} intentos (código $status)." >&2
    exit "$status"
  fi
  if grep -Eiq '429|Too Many Requests|Could not GET|Could not HEAD|Could not resolve|UnknownHost|ConnectException|Connection reset|Read timed out|SocketTimeout|Temporary failure in name resolution|Failed to download|Could not download' "$LOG_FILE"; then
    delay=$((BASE_DELAY * attempt))
    echo "Fallo de red temporal detectado; reintentando en ${delay}s..." >&2
    sleep "$delay"
  else
    echo "Fallo no transitorio; no se reintenta." >&2
    exit "$status"
  fi
done
