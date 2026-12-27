# DaVE Player — Reproductor Multimedia Místico, Potente y Sin Anuncios

[![Android Build](https://github.com/davidchaparro780-wq/D4ve/actions/workflows/build-apk.yml/badge.svg)](https://github.com/davidchaparro780-wq/D4ve/actions/workflows/build-apk.yml)
[![Release](https://github.com/davidchaparro780-wq/D4ve/actions/workflows/release.yml/badge.svg)](https://github.com/davidchaparro780-wq/D4ve/actions/workflows/release.yml)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B%20(API%2026--36)-3DDC84.svg?logo=android&logoColor=white)](https://developer.android.com)
[![Ads](https://img.shields.io/badge/Ads-0%20(Sin%20Anuncios)-brightgreen.svg)]()
[![Version](https://img.shields.io/badge/Versi%C3%B3n-8.1.1-8B5CF6.svg)](https://github.com/davidchaparro780-wq/D4ve/releases/latest)

> **DaVE Player** es un reproductor de música y video para Android con una suite visual arcano-misteriosa completa, motor de audio de estudio, descargas online y biblioteca offline — 100 % libre de anuncios.

**Versión actual:** `8.1.1` (`versionCode 314`) · **SDK:** compileSdk/targetSdk 36, minSdk 26 · **Firma release:** SHA-256 `110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634`.

---

## Cómo instalarlo

1. Entra a **[Releases](https://github.com/davidchaparro780-wq/D4ve/releases/latest)** desde tu celular.
2. Descarga el **`app-release.apk`** (firmado) o el `app-debug.apk`.
3. Instálalo. La app se **auto-actualiza** sola cuando hay versión nueva (con tu permiso).

---

## Reproductor web (PC)

También puedes escuchar tu música en el PC sin instalar la app: abre **[davidchaparro780-wq.github.io/D4ve/reproductor.html](https://davidchaparro780-wq.github.io/D4ve/reproductor.html)**, añade canciones o carpetas locales (MP3, FLAC, WAV, M4A, OGG u OPUS) y usa ecualizador, aleatorio, repetición y visualizador. También puedes escuchar por WiFi las canciones de tu Android en la misma página: arranca el puente local en el PC con `python3 scripts/dave-phone-bridge.py` (escucha solo en `127.0.0.1:8788`), abre **Servidor WiFi** en la app y escribe en la tarjeta «Celular por WiFi» la dirección del celular (por ejemplo `192.168.0.161:8080`) y el código de 4 dígitos. El puente reenvía el audio solo por tu red local, con CORS y rangos: no descarga archivos ni los sube a la nube. Si el navegador pide permiso para acceder a la red local, pulsa **Permitir**. El puente recuerda la última dirección y código válidos (`~/.config/dave-phone-bridge/config.json`, permisos 0600) y el reproductor se conecta automáticamente al iniciar sesión, sin volver a escribir la dirección ni el código. La consola del celular sigue disponible en «Abrir consola del celular».

Si inicias sesión con tu misma cuenta DaVE Player (correo y contraseña de la app Android), la **lista** de tu biblioteca (nombre de archivo, título, artista, álbum, duración, tamaño y fechas) se guarda en tu cuenta y se recupera en cualquier PC como filas «Solo en la nube». La app Android publica automáticamente esa lista con la música local del teléfono en el mismo campo `webLibrary`, y el reproductor web la fusiona con lo añadido en otros PC. Los archivos de audio **nunca se suben**: siguen en el almacenamiento de cada dispositivo (el teléfono o IndexedDB en el navegador) y se vinculan automáticamente con su entrada de la cuenta cuando añades los mismos archivos en el PC. El estado de sincronización y el cerrar sesión están en el botón de cuenta del reproductor.

El código vive en `docs/reproductor.html`, `docs/reproductor.css`, `docs/reproductor.js`, `docs/reproductor-core.js` y `docs/reproductor-cloud.js` (cliente REST de Firebase Auth y Firestore, sin SDKs ni CDN externos); las pruebas del núcleo están en `tests/web-player/core.test.js` (`node --test tests/web-player/core.test.js`). Se publica con GitHub Pages al subir `docs/` a `main`.

---

## Lo que hace DaVE Player

### Audio de estudio
- **Ecualizador de 10 bandas** con curva interactiva, comparación A/B, medidores en vivo, presets, Refuerzo de Graves, Espacial 8D, Crossfeed, Normalización de Volumen (ReplayGain) y Realismo de Válvulas.
- **Loop A-B de estudio**, recorte de silencios, crossfade DJ inteligente, BPM workout y mezclador de stems con IA.
- **Modo ZAP DJ**, scrubbing de vinilo, speed/pitch independientes y Consola de Resonancia Arcana (frecuencias Solfeggio con fase lunar real).

### Suite visual misteriosa
- 7 skins de reproductor: Tornamesa de Vinilo, Cassette, Discman, iPod Classic, Vúmetros Vintage, Monolito Arcano y más.
- Fondos reactivos al FFT real: Phantom Mist, constelaciones estelares, órbitas rúnicas y transiciones de velo.
- 4 temas misteriosos (Mystic Obsidian, Midnight Eclipse, Phantom Specter, Nebula Enigma) y HUD Death Note con movimiento reducido (`MotionGate`).

### Descubre y descarga
- Búsqueda y descarga desde YouTube (RYT), TikTok, Instagram, Facebook y estados de WhatsApp.
- Explorar con tendencias por género (Jamendo / Deezer / Archive).
- Extractor de audio desde videos locales.

### Herramientas Pro
- **Caja Fuerte** con PIN y biometría, Escudo de Carpetas, limpia-duplicados, editor de tags y carátulas por lotes.
- **Servidor WiFi** con código de invocación de 4 dígitos: controla tu música desde la PC y descarga tu biblioteca de forma segura.
- Party Link (discoteca silenciosa), Karaoke DJ, quiz musical, ruleta, torneo de canciones, Wrapped e Insights.
- Widget de escritorio, Quick Tile, modos Auto y Sueño Etéreo con despedida de niebla.
- Biblioteca con 4 pestañas HUD (Canciones, Álbumes, Playlists y Favoritos), filtros bajo demanda con vistas guardadas, búsqueda agrupada, command palette global y accesos compactos a Carpetas y Artistas.
- Ajustes con buscador, secciones pegajosas, modo simple/avanzado, alto contraste/reducir transparencias, acento HUD limitado y widget configurable con vista previa.

### Cuenta y Panel del Creador
- Inicio de sesión con Firebase Auth (registrado o invitado anónimo), sincronización en la nube y eliminación de cuenta desde la app.
- **Panel del Creador:** listado de usuarios en tiempo real, búsqueda, filtros, inhabilitación con motivo obligatorio, bloqueo local + `account_locks`, auditoría `creator_audit` y errores visibles en diálogo.
- Reglas de Firestore v7.4.0 en `firestore.rules`; consulta [FIREBASE_SETUP.md](FIREBASE_SETUP.md) para publicarlas y verificar la inhabilitación.

---

## Stack tecnológico

- **Lenguaje / UI:** Kotlin 2.0.21, Jetpack Compose (Material 3), Navigation Compose, Coil.
- **Plataforma:** Android 8.0+ (API 26), compileSdk/targetSdk 36, AGP 8.13.2, Gradle 8.13, JDK 17, desugaring de librerías.
- **Audio y multimedia:** AndroidX Media3 1.5.1 (ExoPlayer + MediaSessionService), Visualizer FFT en tiempo real, MediaMuxer/MediaCodec.
- **Datos y red:** OkHttp, Firebase Auth/Firestore/Analytics/Crashlytics/App Check, WorkManager, DataStore, NewPipeExtractor + Cobalt + espejos Invidious.
- **Pruebas:** JUnit 4, Robolectric 4.14.1 (capturas Compose), coroutines-test, `compileDebugAndroidTestKotlin` y módulo `benchmark` (Macrobenchmark, requiere KVM/dispositivo).
- **Calidad:** Android Lint, ktlint 12.1.1, detekt 1.23.7 con líneas base y presupuesto en `scripts/quality-budgets.json`.
- **CI/CD:** GitHub Actions — `Pull Request Checks`, `Build Aura Player APK` y `Release v*`.

---

## Compilar en local

Requisitos: JDK 17, Android SDK con plataformas 35 y 36 y build-tools 36.0.0.

```bash
export ANDROID_HOME=/ruta/al/android-sdk
export JAVA_HOME=/ruta/al/jdk17
export DAVE_KEYSTORE_FILE="$PWD/app/dave.keystore"
export DAVE_KEYSTORE_PASSWORD=daveplayer

# Puerta de calidad completa
./gradlew lintDebug ktlintCheck detekt --no-daemon
python3 scripts/check-quality-budgets.py --show
./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug assembleRelease bundleRelease \
  --no-daemon -Dorg.gradle.java.home="$JAVA_HOME"
```

- El wrapper `gradlew` descarga Gradle 8.13 con verificación SHA-256 si no hay Gradle 8.x en el `PATH`.
- La firma de release solo se configura con secretos explícitos (variables de entorno o propiedades Gradle); nunca hay contraseñas por defecto en el build.
- Si Robolectric falla por descarga de artefactos, ejecuta `bash scripts/prefetch-robolectric.sh` (usa caché y verificación SHA-512).
- Prueba física best-effort: `bash scripts/adb-smoke-test.sh [apk]` (sin `pm clear` ni desinstalación; se omite si no hay dispositivo).

---

## Arquitectura y documentación

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): capas, flujos principales, áreas protegidas y deuda técnica conocida.
- [FIREBASE_SETUP.md](FIREBASE_SETUP.md): configuración de Firebase, reglas v7.4.0 y verificación de inhabilitación.
- [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md): checklist de release, verificación del APK y rollback.
- [docs/QA_MATRIX.md](docs/QA_MATRIX.md): matriz de pruebas por API, dispositivo y condiciones.
- [docs/archive/ANALYSIS-v6.5.0.md](docs/archive/ANALYSIS-v6.5.0.md): análisis histórico de v6.5.0 (solo referencia).

### Áreas que no se deben modificar sin revisión explícita
`app/google-services.json`, `app/dave.keystore`, `CreatorConfig.kt`, `DeathNoteHud.kt`, `DeathNoteCinematics.kt`, `DiscoverScreen.kt`, `HubHudComponents.kt`, `DaveMagicHubSheet.kt`, `MiniPlayer.kt`, `CuadernoReglasUi.kt`, la lógica de Death Note HUD, `MotionGate`/movimiento reducido, App Check Monitor, reglas Protobuf/R8, comportamiento de Media3, offline, LRC, sleep timer, panel creador (salvo correcciones puntuales aprobadas), `firestore.rules` v7.4.0, HUD de Descubrir/MiniPlayer y Cuaderno de Reglas.

---

## Publicar una versión nueva

El flujo completo está en [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md). En resumen:

1. Actualiza `versionCode`/`versionName` en `app/build.gradle.kts`, las novedades en `AppEnhancements.kt` y el changelog curado en `version.json` y `docs/version.json` (mismo contenido, `sha256` vacío antes del tag; la firma `signature` la añade el workflow al publicar).
2. Ejecuta la puerta de calidad completa y comprueba firma, alineación 16 KB y presupuesto de tamaño.
3. Fusiona a `main` con los checks del PR en verde y crea el tag `vX.Y.Z`: `git tag vX.Y.Z && git push origin vX.Y.Z`.
4. El workflow **Release v\*** ejecuta tests, Lint/ktlint/detekt, presupuesto, build debug/release/AAB, verifica firma y 16 KB, publica los assets, adjunta `version.json` y actualiza en `main` el SHA-256, tamaño, firma ECDSA P-256 y notas del release con el changelog curado. Requiere el secreto `UPDATE_MANIFEST_PRIVATE_KEY`; la clave pública fijada en la app está en `scripts/update-manifest-public.pem`.
5. Verifica el APK descargado del release: SHA-256, firma permanente, `versionCode`/`versionName`, alineación 16 KB, firma del manifiesto y `version.json` remoto.

**Firma permanente del APK:** los releases de CI y los builds locales se firman con `app/dave.keystore` (SHA-256 `110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634`). No uses otra clave: rompe las actualizaciones in-place y la verificación de firma de la app. **Firma del manifiesto:** `UPDATE_MANIFEST_PRIVATE_KEY` es una clave ECDSA P-256 independiente de la keystore Android; su pública vive en el código (`UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64`) y en `scripts/update-manifest-public.pem`. Nunca reescribas un tag publicado; publica un parche nuevo.
