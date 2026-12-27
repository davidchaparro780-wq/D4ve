# Arquitectura de DaVE Player (v8.1.2)

DaVE Player es una app Android monolítica (módulo `:app`) escrita en Kotlin + Jetpack Compose, con
un módulo `:benchmark` para Macrobenchmark y un `desktop/` Electron independiente que no forma
parte del build Gradle.

## Capas principales

| Capa | Ubicación | Responsabilidad |
| --- | --- | --- |
| Entrada y navegación | `MainActivity.kt`, `AppEnhancements.kt` | Estado global de UI, navegación entre pantallas, novedades, onboarding y ciclo de vida. |
| Pantallas Compose | `ui/screens/*` | Reproductor (`PlayerScreen`), biblioteca (`MusicScreen`), Descubrir (`DiscoverScreen`), Caja Fuerte, Ajustes, Ecualizador, Panel del Creador y pantallas HUD. |
| Componentes HUD | `ui/components/*`, `ui/deathnote/*` | HUD Death Note, Hub mágico, MiniPlayer, Cuaderno de Reglas, primitivas y diálogos con MotionGate. |
| Dominio de audio | `audio/*`, `service/PlaybackService.kt` | ExoPlayer/Media3, MediaSession, ecualizador, efectos, temporizador de sueño, alarmas y notificaciones. |
| Repositorios | `data/repository/*` | Cuentas (`AccountDirectory`, `UserManager`), descargas (`DownloadEngine`), búsqueda online, sync (`CloudSyncWorker`), actualizador (`UpdateManager`) y respaldo. |
| Persistencia local | `data/local/*`, DataStore/SharedPreferences | Biblioteca offline, colas durables, caché de letras/carátulas, vault de cuenta y ajustes. |
| Firebase | `google-services.json`, `firestore.rules`, `functions/` | Auth (registrado/anónimo), Firestore (`users`, `account_locks`, `creator_audit`, `app_config`), Analytics, Crashlytics, App Check y Cloud Function opcional. |
| Utilidades | `util/*`, `notification/*`, `widget/*` | Logging, diagnóstico, formato, widgets, Quick Tile y helpers de red. |

## Flujos clave

### Cuenta e inhabilitación
1. `UserManager` registra o actualiza `users/{uid}` y consulta el estado (`AccountDirectoryRepository`).
2. El Creador Oficial (`CreatorConfig`, correo verificado) abre el Panel del Creador; `setDisabled`
   valida motivo (3–200) y autoprotección, refresca el ID token y llama a
   `FirestoreAccountDirectoryRemote.setDisabledWithReason`.
3. Se intenta un batch atómico `users/{uid}` + `account_locks/{uid}` (reglas v7.4.0). Ante
   `PERMISSION_DENIED` se degrada a perfil con `disabledReason` + lock opcional (reglas v7.2–v7.3)
   y luego a perfil legacy (reglas previas a v7.2). Otros errores se propagan y la UI los muestra en
   un diálogo visible. La auditoría `creator_audit` es best-effort después de guardar el estado.
4. La cuenta afectada escucha su documento (`users/{uid}`) y `account_locks/{uid}` (si las reglas
   aún no permiten leer/observar `account_locks`, se usa solo el perfil), guarda el bloqueo en
   `AccountLockStore` y muestra la pantalla no descartable; se libera cuando el servidor confirma
   `disabled == false`.
5. Detalles operativos y publicación de reglas: [../FIREBASE_SETUP.md](../FIREBASE_SETUP.md).

### Actualizador
`UpdateManager` consulta `version.json` (raw GitHub, GitHub Pages, asset del release y repo legado) y
como respaldo la API de GitHub Releases. Solo acepta APKs de release en URLs HTTPS de hosts confiables
de GitHub, valida redirecciones, exige SHA-256 y firma ECDSA P-256 del manifiesto sobre los campos
canónicos (`versionCode`, `versionName`, `downloadUrl`, `sha256`) verificada con la clave pública
fijada en la app (`UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64`), normaliza los saltos de línea del
changelog, verifica la firma del APK contra la huella permanente (`110cd41e...`), `versionCode`
creciente y paquete; luego lanza el instalador del sistema. El workflow de release firma
`version.json` con el secreto `UPDATE_MANIFEST_PRIVATE_KEY` y verifica la firma contra
`scripts/update-manifest-public.pem` antes de publicarlo.

### Descargas y reproducción offline
`DownloadEngine` mantiene colas durables en disco, reanuda por HTTP Range, reintenta con backoff y
verifica integridad. La reproducción usa Media3 sin cambios de comportamiento en v8.1.0; las
descargas, letras LRC y el temporizador de sueño están cubiertos por tests unitarios.

### UI HUD 8.1.0
`WhatsNew`, `SavedFilterViews`, `LibrarySearchGroups`, `CommandPaletteLogic`, `DownloadGroups`,
`GlobalStatusLogic`, `EqualizerAbLogic`, `PlaylistSummaryLogic` y `SettingsSearchIndex` concentran
lógica pura probable con tests. Las pantallas HUD nuevas (`CommandPaletteDialog`, `WideNowPlayingPane`,
`WidgetConfigDialog`, `GlobalStatusCards`, `AddToPlaylistSheet`, `PlayerOverlayComponents` y
`MusicSearchSections`) respetan MotionGate, TalkBack y los objetivos táctiles de 48 dp.

### Biblioteca web 8.1.1
`WebLibrarySync.kt` (`WebLibraryCodec`, `WebLibrarySource`, `FirestoreWebLibraryUploader`) publica solo
metadatos de la música local (MediaStore y SAF) en `users/{uid}.webLibrary` con fusión aditiva y tope
de tamaño. `MainActivity` lo lanza tras cargar la biblioteca y `CloudSyncWorker` lo respalda. El
reproductor web usa el mismo `key` (nombre normalizado + tamaño) para vincular los archivos locales
con las entradas de la cuenta sin subir audio.

## Calidad y CI

- **Puertas locales:** `lintDebug`, `ktlintCheck`, `detekt`, `scripts/check-quality-budgets.py`,
  `testDebugUnitTest`, `testReleaseUnitTest`, `assembleDebug`, `assembleRelease`, `bundleRelease`,
  `compileDebugAndroidTestKotlin`.
- **Workflows:** `pr-check.yml` (PRs), `build-apk.yml` (push a `main`), `release.yml` (tags `v*`) y
  `build-release-apk.yml` (respaldo manual). Robolectric se predescarga con `scripts/prefetch-robolectric.sh`
  y se cachea en `~/.m2/repository/org/robolectric`.
- **Líneas base:** `app/lint-baseline.xml`, `app/ktlint-baseline.xml`, `app/detekt-baseline.xml`;
  los presupuestos solo pueden bajar o mantenerse en `scripts/quality-budgets.json`.

## Áreas protegidas

No se modifican sin revisión explícita: `app/google-services.json`, `app/dave.keystore`,
`CreatorConfig.kt`, `DeathNoteHud.kt`, `DeathNoteCinematics.kt`, `DiscoverScreen.kt`,
`HubHudComponents.kt`, `DaveMagicHubSheet.kt`, `MiniPlayer.kt`, `CuadernoReglasUi.kt`, Death Note HUD,
`MotionGate`/movimiento reducido, App Check Monitor, reglas R8/Protobuf, Media3, offline, LRC,
sleep timer, panel creador (salvo el hotfix aprobado de inhabilitación), `firestore.rules` v7.4.0,
HUD de Descubrir/MiniPlayer y Cuaderno de Reglas.

## Deuda técnica conocida (post v8.1.2)

- Archivos grandes pendientes de división gradual: `PlayerScreen.kt`, `MainActivity.kt`,
  `MusicScreen.kt`, `DownloadEngine.kt`, `YouTubeMusicRepository.kt`.
- Migración gradual de pantallas a ViewModels/state holders; hoy parte del estado vive en Composables.
- Pruebas instrumentadas y Macrobenchmark requieren KVM o dispositivo físico; en CI sin `/dev/kvm`
  se omiten y solo se compila `androidTest`.
- Repositorios heredados sin cablear (radio en vivo/online duplicados) pendientes de limpieza con tests.
- Cobertura de código aún no medida con JaCoCo/Kover; siguiente hito junto con la división de archivos.
- Reglas de Firestore sin pruebas automatizadas con emulador; el entorno de desarrollo no tiene
  `firebase-tools` ni credenciales para desplegar/emular.
