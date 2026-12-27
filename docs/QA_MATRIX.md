# Matriz de pruebas (v8.1.2)

Los tests unitarios cubren lógica pura y JVM/Robolectric. Las pruebas instrumentadas y Macrobenchmark
requieren KVM o dispositivo físico y se ejecutan con `connectedDebugAndroidTest` y
`:benchmark:connectedBenchmarkAndroidTest`.

| Área | API 26 | API 30 | API 33 | API 35 | API 36 | Cómo se prueba |
| --- | --- | --- | --- | --- | --- | --- |
| Arranque en frío, login e invitado | Manual | Manual | Manual | Emulador/Manual | Emulador/Manual | `adb-smoke-test.sh`, QA físico |
| Biblioteca HUD (4 pestañas, filtros bajo demanda, Carpetas/Artistas) | Manual | Manual | Manual | Instrumentada + capturas | Manual | `LibraryTopTabs*`, `LibraryFilterSheet*` |
| Reproductor, cola, letras LRC, sleep timer | Unitarias | Unitarias | Unitarias | Instrumentada | Manual | `SleepTimerTest`, `LrcLyricsTest`, `PlayerViewModelTest` |
| Descargas, pausa/reanudación, offline | Unitarias | Unitarias | Unitarias | Manual | Manual | `Download*Test`, `Offline*Test` |
| Panel del Creador: inhabilitar/habilitar, motivo, autoprotección | — | Unitarias | Unitarias | Manual con cuenta de prueba | Manual con cuenta de prueba | `AccountDirectoryTest`, `V800ReleaseTest` |
| Actualizador: hash, firma, hosts HTTPS, redirecciones | Unitarias | Unitarias | Unitarias | Manual | Manual | `UpdaterHardeningTest`, `UpdateAssetSelectionTest` |
| Texto grande (200 %) y 320 dp | Capturas | Capturas | Capturas | Capturas | Manual | `Readability*`, `LibraryTopTabsScreenshotTest` |
| TalkBack y movimiento reducido | Manual | Manual | Manual | Manual | Manual | `MotionGate`/semántica en tests UI |
| Novedades, búsqueda agrupada, command palette, playlists, cola, ecualizador A/B, ajustes y estado global | Unitarias | Unitarias | Unitarias | Capturas + manual | Manual | `UiIdeasTest`, `Readability*`, `LibraryTopTabsScreenshotTest` |
| Biblioteca web Android→cuenta (metadatos, fusión aditiva, clave nombre+tamaño) | Unitarias | Unitarias | Unitarias | Manual | Manual | `WebLibrarySyncTest`, `CloudSyncTest` |
| Firma ECDSA de `version.json` y rechazo de manifiestos sin firma o manipulados | Unitarias | Unitarias | Unitarias | Manual | Manual | `UpdateManifestSigningTest`, `UpdaterHardeningTest` |
| Sin conexión / poco espacio / red lenta | Unitarias | Manual | Manual | Manual | Manual | `Offline*`, `DownloadStorageGuard` |
| Rotación y multiventana | Manual | Manual | Manual | Manual | Manual | QA físico |
| Actualización in-place desde versión anterior | Manual | Manual | Manual | Manual | Manual | QA físico con APK firmado |

## Condiciones obligatorias de QA físico

- Instalar el APK release firmado sobre una versión anterior sin desinstalar (`adb install -r`).
- No usar `pm clear` ni desinstalar durante la prueba de actualización.
- Probar con batería suficiente, Wi-Fi y datos móviles, y sin conexión.
- Verificar que las áreas protegidas (Death Note HUD, MotionGate, App Check Monitor, Cuaderno de
  Reglas, MiniPlayer, Discover HUD, Media3) no cambian visual ni funcionalmente.
