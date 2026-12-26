#!/usr/bin/env bash
# Predescarga los jars android-all-instrumented de Robolectric con reintentos y
# verificación SHA-512. Evita que MavenArtifactFetcher falle por HTTP 429/red
# durante testDebugUnitTest en CI.
set -euo pipefail

M2_REPO="${HOME}/.m2/repository"
BASE_URL="https://repo1.maven.org/maven2/org/robolectric/android-all-instrumented"

# Formato: version:sha512 del jar (SDK 34 y SDK 35 usados por Robolectric 4.14.1).
ARTIFACTS=(
  "14-robolectric-10818077-i7:7cdc0b1306e7865f1acd25a363073149654caee5b8e278c5ae37ff4724185724eff39f0b0111800b521e640bb28698d9d2e655134a801569a0f07470e7b5f455"
  "15-robolectric-12650502-i7:87bdd0341838f5f630e1ff412ab29cb2f06e0f8cb7751f14679d11b4ee6084873001f8f6a8581ae6e139fa7c9a654b632412827430f984ebecc3c2588674f7e7"
)

download_with_retry() {
  local url="$1"
  local target="$2"
  local attempt
  for attempt in 1 2 3 4 5 6; do
    if curl -fsSL --retry 4 --retry-all-errors --retry-delay 5 \
      --connect-timeout 20 --max-time 300 "$url" -o "$target"; then
      return 0
    fi
    echo "Descarga fallida (intento ${attempt}/6): ${url}" >&2
    sleep $((attempt * 5))
  done
  echo "No se pudo descargar ${url}" >&2
  return 1
}

for entry in "${ARTIFACTS[@]}"; do
  version="${entry%%:*}"
  expected="${entry##*:}"
  name="android-all-instrumented-${version}"
  dir="${M2_REPO}/org/robolectric/android-all-instrumented/${version}"
  jar="${dir}/${name}.jar"
  pom="${dir}/${name}.pom"
  sha_file="${jar}.sha512"
  mkdir -p "$dir"
  if [ -s "$jar" ] && [ -s "$pom" ] && echo "${expected}  ${jar}" | sha512sum -c - >/dev/null 2>&1; then
    echo "Robolectric ${version} ya está en caché válida"
    continue
  fi
  echo "Descargando Robolectric ${version}..."
  download_with_retry "${BASE_URL}/${version}/${name}.pom" "${pom}.tmp"
  mv "${pom}.tmp" "$pom"
  download_with_retry "${BASE_URL}/${version}/${name}.jar" "${jar}.tmp"
  actual="$(sha512sum "${jar}.tmp" | awk '{print $1}')"
  if [ "$actual" != "$expected" ]; then
    echo "SHA-512 inválido para ${name}.jar" >&2
    rm -f "${jar}.tmp"
    exit 1
  fi
  mv "${jar}.tmp" "$jar"
  printf '%s' "$expected" > "$sha_file"
  echo "Robolectric ${version} listo"
done
