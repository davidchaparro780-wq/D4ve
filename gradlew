#!/usr/bin/env bash
set -euo pipefail

# Gradle 8.13 fijado y verificado por SHA-256. No se reutiliza un Gradle del
# sistema ni una extracción cacheada sin verificar: cada ejecución extrae el
# binario desde el zip íntegro verificado.
GRADLE_VERSION="8.13"
GRADLE_SHA256="20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78"
GRADLE_DIR="/tmp/gradle"
GRADLE_HOME="${GRADLE_DIR}/gradle-${GRADLE_VERSION}"
GRADLE_ZIP="${GRADLE_DIR}/gradle-${GRADLE_VERSION}-bin.zip"

mkdir -p "$GRADLE_DIR"

if [ -f "$GRADLE_ZIP" ] && ! echo "${GRADLE_SHA256}  ${GRADLE_ZIP}" | sha256sum -c - >/dev/null 2>&1; then
    echo "El Gradle cacheado no coincide con el SHA-256 esperado; se descarta." >&2
    rm -f "$GRADLE_ZIP"
fi

if [ ! -f "$GRADLE_ZIP" ]; then
    echo "Downloading Gradle ${GRADLE_VERSION} with retry and fallback mirrors..."
    DOWNLOAD_SUCCESS=0
    for URL in \
        "https://mirrors.cloud.tencent.com/gradle/gradle-${GRADLE_VERSION}-bin.zip" \
        "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" \
        "https://repo.gradle.org/artifactory/libs-releases/org/gradle/gradle/${GRADLE_VERSION}/gradle-${GRADLE_VERSION}-bin.zip"
    do
        echo "Trying: $URL"
        if curl -f -sSL --retry 3 --retry-delay 2 "$URL" -o "${GRADLE_ZIP}.tmp"; then
            if echo "${GRADLE_SHA256}  ${GRADLE_ZIP}.tmp" | sha256sum -c - >/dev/null 2>&1; then
                mv "${GRADLE_ZIP}.tmp" "$GRADLE_ZIP"
                DOWNLOAD_SUCCESS=1
                break
            fi
            echo "SHA-256 inválido para ${URL}; se descarta el archivo." >&2
            rm -f "${GRADLE_ZIP}.tmp"
        fi
    done

    if [ "$DOWNLOAD_SUCCESS" -ne 1 ]; then
        echo "Failed to download Gradle ${GRADLE_VERSION} from all mirrors."
        exit 1
    fi
fi

# Verificación explícita antes de extraer (cubre también zips traídos de caché).
if ! echo "${GRADLE_SHA256}  ${GRADLE_ZIP}" | sha256sum -c - >/dev/null 2>&1; then
    echo "SHA-256 inválido para ${GRADLE_ZIP}; se descarta el archivo." >&2
    rm -f "$GRADLE_ZIP"
    exit 1
fi

echo "Extracting Gradle ${GRADLE_VERSION}..."
rm -rf "$GRADLE_HOME"
unzip -q "$GRADLE_ZIP" -d "$GRADLE_DIR"
chmod +x "$GRADLE_HOME/bin/gradle"

echo "Executing Gradle ${GRADLE_VERSION}..."
exec "$GRADLE_HOME/bin/gradle" "$@"
