#!/usr/bin/env bash
set -e

# 1. If gradle command is already available, use it directly
if command -v gradle >/dev/null 2>&1; then
    GRADLE_VER=$(gradle -v | grep 'Gradle ' | awk '{print $2}')
    if [[ "$GRADLE_VER" == 8.* ]]; then
        echo "Using system Gradle $GRADLE_VER"
        exec gradle "$@"
    fi
fi

# 2. Resilient download and extract of Gradle 8.13 with retries, mirror fallback
# and SHA-256 verification (same digest as gradle-wrapper.properties).
GRADLE_VERSION="8.13"
GRADLE_SHA256="20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78"
GRADLE_HOME="/tmp/gradle/gradle-${GRADLE_VERSION}"
GRADLE_ZIP="/tmp/gradle/gradle-${GRADLE_VERSION}-bin.zip"
if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
    echo "Downloading Gradle ${GRADLE_VERSION} with retry and fallback mirrors..."
    mkdir -p /tmp/gradle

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

    echo "Extracting Gradle ${GRADLE_VERSION}..."
    unzip -q -o "$GRADLE_ZIP" -d /tmp/gradle
    chmod +x "$GRADLE_HOME/bin/gradle"
fi

echo "Executing Gradle ${GRADLE_VERSION}..."
exec "$GRADLE_HOME/bin/gradle" "$@"
