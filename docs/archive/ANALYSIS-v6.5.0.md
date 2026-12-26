> **Documento histórico (v6.5.0).** Se conserva solo como referencia de la evolución del proyecto.
> Para el estado actual consulta [../ARCHITECTURE.md](../ARCHITECTURE.md); datos como SDK, versiones,
> número de archivos y CI de este análisis están desactualizados.

# ANALYSIS — DaVE Player (D4ve)

Repo: `/var/home/zirakitop/Documents/proyects/D4ve` · HEAD `fb46276 feat: add Audius and Internet Archive open sources and rate-limit cooldown` · versionName `6.5.0`, versionCode `251`.
Method: read-only static analysis; no build/test was executed (per instructions). "CLAIMED but NOT FOUND" = not present in the repository.
Working-tree state at analysis time (pre-existing, not modified by this report): `M app/src/main/java/com/auraplayer/service/PlaybackService.kt`; untracked `CcMixterRepository.kt`, `DeezerFallbackRepository.kt`, `FreeMusicArchiveRepository.kt`, `SourceChainConfig.kt` under `data/repository/`.
Android app totals: 250 Kotlin files / 81,785 lines in `app/src/main/java`; 22 unit-test files / 107 `@Test` / 1,549 lines in `app/src/test`.

## 1. STACK & BUILD

- **Language / UI**: Kotlin 2.0.21, Jetpack Compose (Material 3) for the app; one XML view layout (`app/src/main/res/layout/widget_dave_compact.xml`) for the home-screen widget. `navigation-compose` is declared but no `NavHost`/`rememberNavController` is used.
- **SDK / toolchain**: `compileSdk 35`, `targetSdk 35`, `minSdk 26`, Java 17 (`sourceCompatibility`/`targetCompatibility`/`jvmTarget`), core-library desugaring (`desugar_jdk_libs 2.1.4`), AGP 8.7.3, Gradle wrapper 8.10.2 (`gradle/wrapper/gradle-wrapper.properties`; `gradlew` is a custom script that prefers a system Gradle 8.x and otherwise downloads 8.10.2 to `/tmp/gradle`).
- **Libraries** (`gradle/libs.versions.toml`, `app/build.gradle.kts`): Compose BOM 2024.12.01, Material Icons Extended 1.7.6, Media3 1.5.1 (exoplayer/session/ui/common/datasource/database), Coil 2.7.0, NewPipeExtractor v0.27.1 (JitPack), OkHttp 4.12.0, WorkManager 2.9.1, ZXing core 3.5.3, palette-ktx 1.0.0, documentfile 1.0.1, lifecycle-runtime-ktx 2.8.7, activity-compose 1.10.0, core-ktx 1.15.0.
- **Gradle setup**: `settings.gradle.kts` (`rootProject.name = "AuraPlayer"`, `include(":app")`, repos google/mavenCentral/jitpack), minimal root `build.gradle.kts`. `local.properties` points `sdk.dir` at `/var/home/zirakitop/.cache/dave-build/android-sdk`. Release/debug both use signing config `daveConfig` reading `app/dave.keystore` (present) with hardcoded store/key password `daveplayer` and auto-detected alias; release has `isMinifyEnabled = true`, `isShrinkResources = true`. Remote build configuration lives in `api-config.json` (cobalt/invidious/piped instances, NewPipe version), fetched at runtime by `YouTubeMusicRepository`.
- **Build commands** (configured in `.github/workflows/*`; not run here because this analysis is read-only and the prior attempt in this environment failed with `JAVA_HOME is not set`):
  - `./gradlew assembleDebug --no-daemon`
  - `./gradlew assembleDebug assembleRelease --no-daemon --stacktrace`
  - `./gradlew testDebugUnitTest --no-daemon` / `./gradlew testReleaseUnitTest --no-daemon`
- **Tests**: JUnit 4.13.2 + `org.json:json:20240303` only; `testInstrumentationRunner` is declared but there is no `app/src/androidTest` directory or instrumented test config; no `testOptions`, no Robolectric, no live-network tests. 22 files in `app/src/test/java/com/auraplayer/` (AlternativeMusicTest, YouTubeExtractorTest, DiagnosticsTest, etc.).
- **CI**:
  - `.github/workflows/build-apk.yml`: on push to `main` / `workflow_dispatch`; JDK 17 Temurin, Gradle setup, `assembleDebug --no-daemon`, `testDebugUnitTest --no-daemon`, uploads `app/build/outputs/apk/debug/app-debug.apk` as artifact `AuraPlayer-debug`.
  - `.github/workflows/build-release-apk.yml`: on published release / `workflow_dispatch`; accepts Android SDK licenses, runs `testReleaseUnitTest --no-daemon`, builds `assembleDebug assembleRelease --no-daemon --stacktrace`, resolves a release tag, uploads debug and release APKs to that GitHub release with `gh release upload --clobber`.
- **Non-Android sibling**: `desktop/` is a separate Electron 29 / JS app (`main.js` 178 lines, `src/app.js` 5,992 lines, `index.html`, Soulseek helpers, `package.json` `dave-player-desktop`), not part of the Gradle build.

## 2. ARCHITECTURE MAP

| Package (`com.auraplayer.*`) | Files / lines | Purpose |
|---|---|---|
| root | 2 / 3,871 | `DaVEApplication` (Coil `ImageLoaderFactory`, diagnostics install, update channel, periodic `UpdateWorker`), `MainActivity` (3,812 lines; UI host, manual screen flags, controller wiring, most app state) |
| `audio` | 49 / 6,416 | Equalizer, crossfade, gapless, visualizer FFT, sleep/alarm, stem mixer, spatial/haptic, media cache, DJ/BPM/head-tracking/sensor-driven audio helpers |
| `data.model` | 2 / 104 | `MediaModel` (local song/video metadata + format badge) and `OnlineTrack` (id/title/artist/audioUrl/coverUrl/format/bitrate/license/source/isDownloadable) |
| `data.network` | 1 / 63 | `OkHttpDownloader` adapter for NewPipeExtractor |
| `data.repository` | 42 / 14,148 | Managers (Media, Playlist, User, Settings, Vault, CoverArt, Lyrics, Backup), search sources/orchestrator (`GlobalSearchService`), download engines, platform downloaders (TikTok/Instagram/Facebook/WhatsApp), Soulseek, update manager |
| `diagnostics` | 3 / 198 | Trace/crash history (`Diagnostics`, `CrashHistory`, `CrashPanel`) |
| `notification` | 1 / 131 | Update notification channel/helper |
| `sensor` | 1 / 63 | `WaveGestureManager` |
| `service` | 4 / 1,588 | `PlaybackService` (Media3 `MediaLibraryService`), `FloatingBubbleService`, `LocalMusicServer`, `PlayCounter` |
| `ui.components` | 117 / 34,611 | Reusable UI: intro, atmosphere layer, album art skins, visualizers, dialogs, skins, sheets, share helpers |
| `ui.screens` | 12 / 18,368 | Full screens (Player, Music, Discover, Video, Equalizer, Vault, Settings, Downloads, Jukebox, StandBy, CarMode, VideoPlayer) |
| `ui.theme` | 3 / 738 | Palette (`Theme.kt`), Cursed Notebook tokens/typography/shapes/draw helpers (`CursedNotebookStyle.kt`), motion (`CursedMotion.kt`) |
| `ui.viewmodel` | 2 / 86 | `PlayerViewModel`, `LibraryViewModel` (`StateFlow` UI state) |
| `util` | 8 / 1,041 | Logging, title cleaning, artwork resolution/fetching, tag writer, palette, biometrics, activity utils |
| `widget` | 2 / 294 | `DaVEAppWidgetProvider` (compact widget), `QuickPlayTileService` |
| `worker` | 1 / 65 | `UpdateWorker` (periodic update check every 4h, network constraint) |

- **Entry points**: `DaVEApplication` (`AndroidManifest.xml` `android:name=".DaVEApplication"`), launcher `MainActivity` (also handles `VIEW` audio/video and `SEND` audio/video/text; `supportsPictureInPicture`, landscape/orientation configChanges). Manifest also declares exported Media3 `PlaybackService` (`MediaSessionService` / `MediaLibraryService` / `MediaBrowserService`, foreground `mediaPlayback`), non-exported `FloatingBubbleService`, `FileProvider` (`${applicationId}.fileprovider`), exported widget receiver `DaVEAppWidgetProvider`, `MusicAlarmReceiver`, and `QuickPlayTileService` (QS tile). Permissions include `MANAGE_EXTERNAL_STORAGE`, `SYSTEM_ALERT_WINDOW`, `CAMERA`, `RECORD_AUDIO`, `REQUEST_INSTALL_PACKAGES`, `WRITE_SETTINGS`, `POST_NOTIFICATIONS`, Bluetooth, alarms, biometrics.
- **Navigation / screens**: `MainActivity` uses manual boolean flags (`showPlayerScreen`, `showCarModeScreen`, `showJukeboxScreen`, `showStandByScreen`, `showDaveDriveScreen`, `showDownloadsScreen`, `showVaultScreen`, `showSettingsScreen`) with `AnimatedContent`, `BackHandler` and overlay conditionals — not Navigation Compose. Tabs: `MusicScreen`, `DiscoverScreen` (1), `VideoScreen` (2), `EqualizerScreen` (3); overlays/sheets: `PlayerScreen`, `CarModeScreen`, `StandByScreen`, `VaultScreen`, `DownloadsScreen`, `SettingsScreen`, `JukeboxScreen`, `VideoPlayerScreen`, `DaveDriveScreen`, `PictureInPictureMiniPlayer`, `MiniPlayerScaffoldHost`, plus many dialogs. `DaveSplashIntro` is shown when `!CursedIntroSession.hasPlayed` (`MainActivity.kt:983`). `AuraTheme` wraps `AuraApp` at `MainActivity.kt:293`.
- **State flow**: overwhelmingly local Compose state (`remember` / `mutableStateOf` / `mutableLongStateOf` / `mutableStateListOf`) in `MainActivity` and screens; `UserManager.currentUser` is a `mutableStateOf<UserProfile?>` observed directly. Only two ViewModels exist (`PlayerViewModel`, `LibraryViewModel`), both `MutableStateFlow` → `StateFlow`, constructed via `ViewModelProvider` in `MainActivity.kt:520/525`; `PlayerViewModel` updates only media/duration; most list/search/playback state bypasses ViewModels. Managers are instantiated with `remember { ... }` in `MainActivity` (e.g. `MediaRepository`, `PlaylistManager`, `GlobalSearchService`, `DownloadEngine`).
- **Playback layer**: Media3 ExoPlayer inside `PlaybackService : MediaLibraryService()` (`PlaybackService.kt`, 561 lines). Main player + second `crossfadeDeckPlayer` ExoPlayer; `MediaLibrarySession` with `MediaLibrarySession.Callback` implementing browse/search (`onGetChildren`, `onSearch`, etc. use `runBlocking(Dispatchers.IO)` and re-create `MediaRepository` per call). Playback state is held in `PlaybackService` (players, companion `activePlayer`/`isCurrentlyPlaying`) and surfaced in UI via a `MediaController` built from `SessionToken` in `MainActivity` (`MainActivity.kt:1403-1407`), with position/duration mirrored into Compose state and `PlaybackStatsManager`/`PlayCounter`/`PlaylistManager.recordPlay`. `CrossfadeManager` fades `MediaController.volume` separately; `PlaybackService` also runs a manual crossfade deck. `DaVEApplication` does not start playback.
- **Dependency injection**: none (no Hilt/Koin/Dagger). Manual singletons via `object` or `companion object { getInstance(context) }` (e.g. `EqualizerManager.instance`, `SoulseekRepository.getInstance`, `SettingsManager.getInstance`/`.instance`, `PlaybackStatsManager.getInstance`, `SleepTimerManager` companion, `Diagnostics` object, `AuraMediaCache`, `SourceChainConfig` object); UI-scoped dependencies are `remember`ed in `MainActivity`. `SourceChainConfig.attach(context)` is never called anywhere, so even its prefs-backed enable flags are never loaded or persisted.

## 3. MUSIC SOURCES INVENTORY

No repository interface exists anywhere (`interface .*Repository` → 0 matches); all sources are concrete classes orchestrated by `GlobalSearchService` (853 lines, flagged >500) and `DownloadEngine` (1,429 lines, flagged >500). `OnlineTrack` (`data/model/OnlineTrack.kt`) is the shared DTO.

### Wired sources

- **YouTube — `data/repository/YouTubeMusicRepository.kt` (1,421 lines, flagged >500; concrete class; instantiated inside `GlobalSearchService` and `DownloadEngine`)**
  - Search: `searchYouTube(query)` (line 215), layers in order: (1) InnerTube WEB `searchViaInnerTube` (line 252), (2) NewPipeExtractor v0.27.1 `searchViaNewPipe` (line 366), (3) Invidious mirrors `searchViaInvidious` (line 411). If `youtube_search` is in cooldown, search immediately returns `emptyList()` without trying layers.
  - Stream/download: `resolveAudioStream(videoId)` (line 467), layers: (1) InnerTube ANDROID 20.10.38, (2) InnerTube IOS 20.10.4, (3) NewPipeExtractor audio-only, (4) up to 4 Invidious mirrors, (5) Cobalt API `queryCobaltApi`. Also `resolveAdaptiveVideoAudioPair`, `resolveVideoStream`, `resolveVideoStreamWithAgent`, `extractPlaylist`, `extractSingleVideo`. `GlobalSearchService.resolveValidAudioUrl` and `DownloadEngine.downloadTrack` call `resolveAudioStream`.
  - Cooldown: own in-memory `ConcurrentHashMap endpointCooldownUntilMs` with keys `youtube_search` / `youtube_player`; `RATE_LIMIT_COOLDOWN_MS = 300_000L`; `parseRetryAfterMs` reads `Retry-After` and clamps to 30s–1,800s; `recordCooldown` sets `lastBlockReason`; `clearCooldowns()` clears both. Recorded on HTTP 429/403 (search/player) and playability statuses matching `isBotBlockOrRateLimit` (429/403/LOGIN_REQUIRED/"not a bot"/sign-in/bot text). Search cooldown skips search; player cooldown skips `resolveAudioStream` and is checked before IOS layer.
  - Error handling: exceptions logged via `AppLog`, layers return empty/null; `formatUserFriendlyBlockMessage(reason)` produces Spanish messages for 429/403/login-required. `refreshRemoteConfigIfNeeded` fetches `api-config.json` from raw GitHub hourly; `checkExtractorUpdateIfNeeded` queries GitHub releases every 24h max.
- **Audius — `data/repository/AlternativeMusicRepository.kt` (314 lines, concrete class)**
  - Search: `searchAudius(query, limit, requireDownloadable)` (line 165, GET `api.audius.co/v1/tracks/search?query=...&app_name=DaVEPlayer`), `getTrendingAudius(genre, limit)` (line 198), `searchAndResolveFullTrack(artist, title, requireDownloadable)` (line 301). Parsing (`parseAudiusTracks`) rejects `is_stream_gated=true`, `is_available=false`, duration <15s, and (when `requireDownloadable`) `is_downloadable=false`.
  - Stream/download: no HTTP fetch; `getAudiusStreamUrl(id)` returns `https://api.audius.co/v1/tracks/{id}/stream?app_name=DaVEPlayer`; `GlobalSearchService.resolveValidAudioUrl` and `DownloadEngine` use it; `DownloadEngine` refuses download of non-downloadable Audius tracks with a Spanish error.
  - Cooldown: none (only connect 3.5s / read 4s timeouts and caller `withTimeoutOrNull(4000)`). Error handling: catches `CancellationException` and `Exception`, logs and returns `emptyList()`; HTTP non-200 logged.
  - Tests: `AlternativeMusicTest.parsesAudiusTracksAndRespectsGatingAndDownloadFlags` (pure JSON parsing, no network).
- **Internet Archive — `data/repository/AlternativeMusicRepository.kt` (same class)**
  - Search: `searchArchive(query, limit=6)` (line 226) queries `archive.org/advancedsearch.php` with `mediatype:audio AND collection:opensource_audio AND format:"VBR MP3" AND NOT access-restricted-item:true AND (...)`, then fetches `archive.org/metadata/{identifier}` per doc (caps `take(6)`). `pickOpenArchiveMp3` rejects `access-restricted-item=true`, skips `private=true`, only `.mp3`, requires duration 0 or >=30s, prefers `source=original`.
  - Stream/download: result `audioUrl` is direct `https://archive.org/download/{identifier}/{encodedName}`; `resolveValidAudioUrl` and `DownloadEngine` treat `ia_`/archive.org URLs as direct streams and pass them through.
  - Cooldown: none; error handling catches exceptions/logs per doc/search; tests: `AlternativeMusicTest.parsesArchiveSearchAndRejectsRestrictedOrPrivateFiles` (pure parsing).
- **Jamendo — live path is direct HTTP inside `GlobalSearchService.queryJamendo` (line 650), not a repository class; hardcoded `jamendoClientId = "3dce8b55"` at `GlobalSearchService.kt:22`**
  - Search/trending: `queryJamendo(query, isTrending)` builds `api.jamendo.com/v3.0/tracks/?client_id=...&audioformat=mp32&include=musicinfo`; called by `getTrending` and `searchFederated` with 3s timeouts.
  - Stream/download: uses API `audio` or `audiodownload` URL in returned `OnlineTrack`; `resolveValidAudioUrl` and `DownloadEngine` pass Jamendo URLs through as direct streams; no separate download method.
  - Cooldown: none. Error handling: catches exceptions/logs, returns empty list; ignores HTTP errors.
  - Duplicate/dead: `JamendoMusicRepository.kt` (96 lines) duplicates Jamendo search/trending with same client ID and old UA `AuraPlayer/1.7.4`, unreferenced anywhere; no tests.
- **Deezer (30s previews) — live path is direct HTTP inside `GlobalSearchService`: `queryDeezer` (line 538), `queryDeezerCharts` (line 595), `fetchFreshDeezerPreview` (line 117), plus Deezer album/playlist extraction in `extractFromUrl` (lines 237-331)**
  - Search: `api.deezer.com/search?q=...&limit=25` (source label `"TikTok / Deezer"` in federated results, `"Tendencias"` in charts, `"Deezer"` for album/playlist); preview only.
  - Stream/download: `preview` URL (30s) is direct; `DownloadEngine` tries to upgrade Deezer previews to open downloadable Audius/Archive then YouTube stream when not in cooldown, else falls back to fresh Deezer preview.
  - Cooldown: none in wired path. Error handling: catches exceptions/logs, returns empty list; no HTTP status handling. Untracked `DeezerFallbackRepository.kt` (143 lines, with `SourceChainConfig` cooldown and `lastError`) is not referenced anywhere; `OnlineMusicRepository.kt` (91 lines, Deezer) has only an unused import in `MainActivity.kt:135`. No tests for either.
- **Soulseek P2P — `SoulseekRepository.kt` (369 lines) + `SoulseekHub.kt` (302) + `DirectSoulseek.kt` (438), wired in `GlobalSearchService`, `DownloadEngine`, `MainActivity`, `DiscoverScreen`**
  - Search: `SoulseekRepository.search(query, limit)` (line 47); requires `SettingsManager.soulseekEnabled`, errors with `"Activa Soulseek en Ajustes"` if disabled. Mode `slskd` → `searchViaSlskd` REST (`/api/v0/searches`, polls ~4.5s, 4s connect/read, optional `X-API-Key`); default direct P2P → `SoulseekHub.client(username, password).search(...)` under a `Mutex`, returns `slsk://peer/path?size=...` URLs. Results sorted FLAC first then bitrate.
  - Stream/download: `downloadTrackToStream(audioUrl, outputStream, onProgress)` routes `slsk://` to `DirectSoulseek` client download and `slskd://` to `downloadViaSlskd`; `DownloadEngine.downloadTrack` routes `slsk://` tracks to `SoulseekHub.enqueue`; `slskd://` goes through `performSoulseekDownload`.
  - Cooldown: none. Error handling: direct smart-filter search lets `check(...)`/network exceptions propagate to UI (DiscoverScreen shows `e.message`); federated search wraps with 4s timeout + catch → empty; slskd logs and returns empty; downloads throw immediately on error (no retry).
  - Tests: none referencing Soulseek.
- **Hardcoded fallback catalog — `GlobalSearchService.getRealFallbackCatalog()` (line 711)**: 10 tracks with Deezer CDN preview URLs, source `"TikTok Viral"`, format claims `"MP3 Completo"`/320 kbps although URLs are previews. Used when trending is empty and when federated search is empty but query matches title/artist.
- **URL extraction / other wired inputs — `GlobalSearchService.extractFromUrl` (line 203)**: YouTube playlist/video via `YouTubeMusicRepository.extractPlaylist`/`extractSingleVideo`; Deezer album/playlist via public API; Spotify via `open.spotify.com/oembed` title then `searchFederated(title, "Todas")` (constructor `spotifyService: SpotifyMetadataService` is never used); TikTok via `tikwm.com/api` (`music_info`/`music`/`play`, source `"TikTok"`); direct `.mp3/.m4a/.aac/.ogg` URL → source `"Enlace Web"`. `LiveRadioRepository.kt` (82 lines) is unused; `"radio-browser"` only appears as a passthrough check in `resolveValidAudioUrl`.

### Unwired / stub sources (untracked working-tree files)

- **Free Music Archive — `FreeMusicArchiveRepository.kt` (129 lines, concrete, not referenced outside itself/SourceChainConfig)**: `searchTracks(query, limit)` only; no stream/download method (relies on direct `track_file`/`track_url` URL). With default `apiKey = null`, immediately sets a 1,800,000 ms `SourceChainConfig` cooldown (`"API pública FMA no disponible (HTTP 404)"`) and returns empty. Has `parseTracks(json)`; no tests. Its KDoc says legacy endpoints are 404/HTML-protected (status note dated Dec 2026).
- **ccMixter — `CcMixterRepository.kt` (150 lines, concrete, not referenced by `GlobalSearchService`/`DownloadEngine`/UI)**: `searchTracks(query, limit)` tries `?tags=` then `?search=` on `ccmixter.org/api/query`; `getTrending`; `parseTracks` picks mp3 links, ids `cc_*`, source `"ccMixter"`. No separate stream/download method; `REFERER_HEADER` is defined but never sent in `fetch`. Cooldown via `SourceChainConfig` on 429/403 using `YouTubeMusicRepository.parseRetryAfterMs`; exposes `lastError`; UA `DaVEPlayer/6.6.0`; no tests.
- **`SourceChainConfig.kt` (189 lines, object, only referenced by the three unwired repos)**: `ORDERED_SOURCES = [YouTube, Audius, Archive, Jamendo, FMA, ccMixter, Deezer]`; per-source enable map/prefs `dave_source_chain_prefs`; cooldown map with reason/remaining/snapshot; `normalizeForDedupe`, `fuzzyDedupeKey`, `sourcePriority`, `relevanceScore`, `mergeDedupeAndRank` (fuzzy dedupe + relevance sort). `attach(context)` never called; `mergeDedupeAndRank` never used by `GlobalSearchService`; sole mention of "Panel del Creador" is a KDoc comment at `SourceChainConfig.kt:15`.
- **`DeezerFallbackRepository.kt` (143 lines)**: untracked, `searchTracks`/`getCharts`/`fetchFreshPreview`, `SourceChainConfig` gating/cooldown, UA `DaVEPlayer/6.6.0`; unused.

### Fallback chain (exact order and trigger conditions)

1. **`searchOrExtract(input, selectedSource)`**: blank → empty; `selectedSource == "Soulseek"` → `soulseekRepo.search`; `"Audius"` → `altRepo.searchAudius`; `"Archive"` → `altRepo.searchArchive`; URL-like input (youtube/youtu.be/tiktok/deezer/spotify or direct audio extension; `isUrl` at line 193) → `extractFromUrl`; otherwise `searchFederated`.
2. **`searchFederated` (line 434)**: concurrently runs with timeouts — YouTube 10s (when `Todas`/`YouTube`), Deezer 3.5s (`Todas`/`Deezer`), Jamendo 3s (`Todas`/`Jamendo`), Audius 4s (`Todas`/`Audius`), Archive 4.5s (`Todas`/`Archive`), Soulseek 4s (only when selectedSource `"Todas"`). Results are interleaved round-robin in bucket order `[YouTube, Audius, Deezer, Soulseek, Jamendo, Archive]`. **Fallback trigger**: if merged list is still empty → `getRealFallbackCatalog().filter { title or artist contains query }`; if still empty → `IOException` with `formatUserFriendlyBlockMessage(youtubeRepo.lastBlockReason)` only when `selectedSource == "YouTube" && lastBlockReason != null`, otherwise generic `"No se pudieron cargar resultados de $selectedSource. Verifica tu conexión o prueba Audius, Jamendo o Archive."`. Timeouts/errors from individual sources silently produce empty buckets; YouTube cooldown immediately yields empty YouTube bucket. Final dedupe: exact key `title.lowercase_trim + "_" + artist.lowercase_trim + "_" + source`; no relevance ranking (`SourceChainConfig.mergeDedupeAndRank` unused).
3. **`getTrending(genre, selectedSource)`**: Soulseek → empty; Audius → `getTrendingAudius` else fallback catalog; Archive → `searchArchive(genre or "ambient OR electronic", 6)` else fallback catalog; otherwise concurrent Deezer (`queryDeezer("tiktok viral 2025"/"tiktok hits")` for TikTok, `queryDeezerCharts()`, or `queryDeezer(genre)`; 3.5s), Jamendo (unless TikTok and when `Todas`/`Jamendo`; 3s), Audius (when `Todas`; 3.5s); if empty → fallback catalog; dedupe exact `title_artist`; result stored in in-memory `trendingCache` (never expires/invalidated).
4. **`resolveValidAudioUrl(track)`**: Audius URL/`au_` direct stream URL → `ia_`/archive.org direct URL → existing `googlevideo.com` URL → YouTube source/id resolves `youtubeRepo.resolveAudioStream(videoId)`, and if null/blank calls `altRepo.searchAndResolveFullTrack(artist, title, requireDownloadable=false)`; then passthrough for `hdnea=`, `jamendo`, `tikwm`, `radio-browser`, `googlevideo.com`; then `fetchFreshDeezerPreview`; final fallback original `track.audioUrl`.
5. **`DownloadEngine.downloadTrack`**: `slsk://` → `SoulseekHub.enqueue`; Audius `!isDownloadable` throws; Deezer/preview identified by `dzcdn.net`/`cdns-preview-`/`cdnt-preview`/source `Deezer` → try `altRepo.searchAndResolveFullTrack(requireDownloadable=true)`, else if neither YouTube cooldown key active → `youtubeRepo.searchYouTube` + `resolveAudioStream`; YouTube watch URL needs resolution → `resolveAudioStream`, else `searchFallbackAudioUrl`; direct Audius/Jamendo/tikwm/archive/googlevideo skip resolution; download loop max 3 attempts. On failure for YouTube/googlevideo at attempt <3: if `isBotBlockOrRateLimit(message)` → `recordCooldown("youtube_player", 300s)` + `searchFallbackAudioUrl` and retry; otherwise re-resolve fresh YouTube URL (if not in cooldown) or `searchFallbackAudioUrl`. `searchFallbackAudioUrl` (line 735): (1) `altRepo.searchAndResolveFullTrack(artist, title, requireDownloadable=true)` (Audius then Archive), (2) fresh Deezer 30s preview direct HTTP; else null. Soulseek download errors are rethrown immediately.
6. **What is NOT wired**: SourceChainConfig ordered chain, FMA, ccMixter, DeezerFallbackRepository, relevance/fuzzy dedupe/ranking, `SourceChainConfig.attach`, cooldown persistence. FMA is effectively a stub (always cooldown without key); ccMixter is an untracked implementation never called; `"4 open sources"` end-to-end is at best Audius + Internet Archive + Jamendo + (Deezer previews, not open/full-track), with YouTube and Soulseek also wired.

### Tests, RYT / SoundCloud / Bandcamp, line-count flags

- **Live tests**: none. All source-related tests are offline unit tests: `AlternativeMusicTest` (3 tests: Audius parse/gating/downloadable, Archive parse/reject restricted, rate-limit cooldown state), `YouTubeExtractorTest` (3 tests: NewPipe/InnerTube client constants, NewPipe initialization, `AdaptiveMediaPair` data holder). No tests cover `GlobalSearchService`, `DownloadEngine`, Deezer/Jamendo parsing, Soulseek, ccMixter/FMA/DeezerFallback, or `SourceChainConfig`.
- **RYT Music / SoundCloud / Bandcamp**: RYT Music appears only in comments (`DiscoverScreen.kt:1270`, `RytDownloadBottomSheet.kt:123`; `RytDownloadBottomSheet.kt` is a 699-line UI sheet, no RYT API/source). SoundCloud and Bandcamp: 0 references anywhere in code/comments/docs.
- **Source repository line counts (>500 flagged)**: `YouTubeMusicRepository.kt` 1,421 (**>500**), `GlobalSearchService.kt` 853 (**>500**, orchestrator/direct Deezer+Jamendo/TikTok extraction/fallback catalog), `DownloadEngine.kt` 1,429 (**>500**, resolver/downloader), `SoulseekRepository.kt` 369, `AlternativeMusicRepository.kt` 314, `SoulseekHub.kt` 302, `SourceChainConfig.kt` 189, `CcMixterRepository.kt` 150, `DeezerFallbackRepository.kt` 143, `FreeMusicArchiveRepository.kt` 129, `JamendoMusicRepository.kt` 96, `OnlineMusicRepository.kt` 91, `LiveRadioRepository.kt` 82.

## 4. AUTH & CREATOR DETECTION

- **Firebase Auth / Firestore / Google Sign-In**: **CLAIMED but NOT FOUND**. No `google-services.json` anywhere, no Firebase dependencies in `app/build.gradle.kts`/`libs.versions.toml`, no `com.google.firebase`/Firestore imports or classes in the repo. `AuthDialog` has login/register tabs, email/password fields, emoji avatar picker, `"Continuar como Invitado"` and `"Omitir por ahora"`; no Google button, no email-verification step.
- **Auth files**:
  - `app/src/main/java/com/auraplayer/data/repository/UserManager.kt` (265 lines): local auth via `SharedPreferences("dave_user_auth")`; `UserProfile(email, name, avatarEmoji, memberTier, memberSince, isGuest, lastSyncTime)`. `login(email, password)` requires valid email pattern + password length ≥4; if no stored `pwd_<lowercase email>` exists it **auto-creates the account** and stores the password in plaintext under `pwd_<lowercase email>`; otherwise compares plaintext. `register(name, email, password, emoji)` stores `pwd_*`, `name_*`, `emoji_*` plaintext. `guestLogin()` creates `invitado@daveplayer.app` (`isGuest = true`). `logout()` clears session keys only. `backupUserData(favoriteIds, playlists)` / `restoreUserData()` are a local "cloud sync simulation" using `SharedPreferences("dave_cloud_sync")` keyed by `email.hashCode()`.
  - `app/src/main/java/com/auraplayer/ui/components/AuthDialog.kt` (337 lines): login/register UI, validation/error text, guest/skip actions.
  - `app/src/main/java/com/auraplayer/ui/components/UserProfileDialog.kt` (291 lines): shows avatar, name/email, member tier/since, favorites/playlists counts, last local sync; no creator section.
- **CreatorConfig / CREATOR_EMAIL**: **CLAIMED but NOT FOUND**. No `CreatorConfig` file/class/object and no email literal `Davidchaparro780@gmail.com` (case-insensitive) anywhere in the repo; no "creator" config code exists to paste. The only creator reference in Android source is the KDoc line `SourceChainConfig.kt:15` ("Controlable desde \"Panel del Creador\" (solo visible para creador verificado)").
- **Creator status check on login**: **CLAIMED but NOT FOUND** — `UserProfile` has no `isCreator`/role field and `login`/`register`/`loadSavedUser` perform no email or verification check. No email-verification concept exists.
- **Creator vs non-creator UI / anti-spoofing**: none. No "Creador Oficial" display name string, badge, panel entry, or anti-spoofing logic. (Desktop demo app has hardcoded demo emails `david.chaparro@daveplayer.app`, `usuario.google@gmail.com` in `desktop/src/app.js`/`index.html`; these are plain JS mock accounts, not Android/Firebase auth.)
- **"Panel del Creador"**: **CLAIMED but NOT FOUND** — no composable/screen/dialog/menu; `SourceChainConfig` exposes `snapshotCooldowns`, `enabledSources`, `clearAllCooldowns`, etc. but has no UI and is not attached/wired. No cooldown/source/debug tools panel is reachable.
- **Firestore schema for users**: **CLAIMED but NOT FOUND** — no Firestore dependency, collections, or schema; the only user store is local SharedPreferences described above.

## 5. UI / AESTHETIC INVENTORY

### Screens (`app/src/main/java/com/auraplayer/ui/screens/`)

| File (lines) | Main composable | How reached |
|---|---|---|
| `PlayerScreen.kt` (5,499) | `PlayerScreen` | overlay when `showPlayerScreen && currentMedia != null` |
| `MusicScreen.kt` (3,536) | `MusicScreen` | tab 0 (library/local music) |
| `DiscoverScreen.kt` (1,955) | `DiscoverScreen` (+ `AnimatedEqualizerBars`, `OnlineTrackCard`, `BentoCard`) | tab 1 (online sources) |
| `VaultScreen.kt` (1,833) | `VaultScreen` | overlay `showVaultScreen` |
| `EqualizerScreen.kt` (1,137) | `EqualizerScreen` | tab 3 |
| `SettingsScreen.kt` (1,104) | `SettingsScreen` | overlay `showSettingsScreen` |
| `VideoScreen.kt` (842) | `VideoScreen` (+ `VideoThumbnail`) | tab 2 |
| `VideoPlayerScreen.kt` (760) | `VideoPlayerScreen` (+ `getPipParams`, `cleanVideoTitle`) | overlay when `activeVideo != null` |
| `StandByScreen.kt` (509) | `StandByScreen` | overlay `showStandByScreen` |
| `CarModeScreen.kt` (≈390) | `CarModeScreen` | overlay `showCarModeScreen` (DaveDrive/Car HUD) |
| `JukeboxScreen.kt` (≈240) | `JukeboxScreen` | overlay `showJukeboxScreen` |
| `DownloadsScreen.kt` | `DownloadsScreen` | overlay `showDownloadsScreen` |

Additional visible surfaces not in `screens/`: `ui/components/DaveSplashIntro.kt` (startup overlay), `MysteriousAtmosphereLayer.kt` (background layer), `PictureInPictureMiniPlayer.kt` (PiP), `MiniPlayer.kt` / `MiniPlayerScaffoldHost` (dock mini player), `FloatingBubbleService` bubble, `res/layout/widget_dave_compact.xml` + `DaVEAppWidgetProvider.kt` widget, `QuickPlayTileService` QS tile, and 117 components total (many full-screen dialogs/skins).

### Theme system

- **`ui/theme/Theme.kt` (233 lines)**: `getAuraDarkPalette(accent)` returns Material3 `darkColorScheme` from 16 named palette branches plus fallback Velvet Purple default. `"MYSTIC_OBSIDIAN"`, `"MYSTIC"`, `"OBSIDIAN"`, `"CURSED_NOTEBOOK"`, `"DEATH_NOTE"` map to Cursed Notebook tokens (primary Crimson `#B31217`, secondary Bone `#E6DFD3`, tertiary Ash `#777777`, background Void `#070707`, surface Panel `#101010`, surfaceVariant Hover `#151515`, onSurface Bone). Other palettes: `MIDNIGHT_ECLIPSE`, `PHANTOM_SPECTER`, `NEBULA_ENIGMA`, `ABYSSAL_GOLD`, `BLOOD_VELVET`, `ASTRAL_TEAL`, `VOID_ECLIPSE`, `EMERALD_ALCHEMY`, `CRIMSON_ORACLE`, `AMOLED`, `CYBERPUNK`, `SUNSET_GOLD`, `CYAN`, `MAGENTA`, `GREEN`, else Velvet Purple. `MysteriousAccents` = 10 keys; `isMysteriousAccent()`; `AuraTheme(accent = "MYSTIC_OBSIDIAN", darkTheme = system, dynamicColor = false)` applies `CursedTypography`; dynamic color only when `dynamicColor && accent == "DYNAMIC"` on API 31+. `MainActivity.kt:280-293` reads `playlistManager.getThemeAccent()`, applies `VOID_ECLIPSE` between 20:00–06:00 when `nightSanctuaryAutoTheme` is on and current accent isn't mysterious; changing accent disables dynamic color.
- **`ui/theme/CursedNotebookStyle.kt` (236 lines)**: `CursedNotebookColors` — `Void #070707`, `Panel #101010`, `Hover #151515`, `Bone #E6DFD3`, `Ash #777777`, `Crimson #B31217`, `InkBlack #000000`, `InkStroke #28E6DFD3`, `RuledLine #16E6DFD3`. Typography: `CursedSerifFamily = FontFamily.Serif` for `displayLarge` 30sp/36, `headlineMedium` 22/28, `titleLarge` 19/24, `titleMedium` 16/21, `titleSmall` 14/19; `CursedCondensedFamily` = system `sans-serif-condensed` (fallback SansSerif) for `bodyLarge` 15/20, `bodyMedium` 14/18, `bodySmall` 12/16, `labelLarge` 13/16, `labelMedium` 11.5/14, `labelSmall` 10.5/13; no custom font files in `res` (no `res/raw`, no `.ttf/.otf`). Shapes: `CursedCutShapeSmall = RoundedCornerShape(0.dp)`, `CursedCutShape = RoundedCornerShape(2.dp)`, `CursedCutShapeSoft = RoundedCornerShape(4.dp)` (near-square rounded, **not chamfered**). Helpers: `GrayscaleHighContrastFilter` (ColorMatrix), `Modifier.notebookHardShadow(offsetX, offsetY, cornerRadius, isCircle)` (drawn solid ink shadow), `DrawScope.drawCrowWingWatermark(color, strokeColor)` (stylized wing/feather lines at line 198). Tokens are used across 15 files; also many legacy hardcoded `Color(0xFF...)` values remain in dialogs/screens (e.g. DiscoverScreen gradient colors, AuthDialog indigo/blue).
- **`ui/theme/CursedMotion.kt` (269 lines)**: `InkSettleEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)`; intro-only `InkBleedEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)`; `rememberReducedMotion()`/`isReducedMotionActive(context)` reads `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` once via `remember` (not live-observed); `rememberIsAppInForeground()` via `LocalLifecycleOwner` ON_RESUME/ON_PAUSE/ON_STOP. Named motion tokens: `Modifier.notebookReveal(delayMillis=0, offsetYDp=10, durationMillis=420)` (alpha 0→1, translateY 10dp→0, InkSettleEasing; reduced: 160ms fade only), `Modifier.notebookRowReveal(index, staggerMs=40)` (300ms, translateX −6dp→0, delay clamped 12×40ms) — **defined but never called anywhere**, `Modifier.inkBleedPressGlow()` (180ms radial crimson press glow; reduced 120ms alpha only), `Modifier.notebookButtonScale(interactionSource)` (press 1→0.97 in 80ms, release 120ms; reduced snaps to 1), `InkTimeLabel` (150ms vertical slide/fade on text change; reduced 120ms fade).
- **Consistency**: motion is mixed — newer Cursed tokens are wired into PlayerScreen, MiniPlayer, SquareAlbumArtSkin, DynamicWaveformSeekbar, PlayPauseMorphButton, plus `MysteriousAtmosphereLayer`/intro; the legacy component suite uses ad-hoc `rememberInfiniteTransition`/`tween` specs. No shared spacing/size token system; no custom fonts.

### Startup intro

- **`ui/components/DaveSplashIntro.kt` (367 lines)**: `DaveSplashIntro(onFinish)`; 7 documented steps: (1) 0.0s bone line draws 500ms (`InkBleedEase`), (2) 0.4s radial crimson pulse 0→0.25→0.05 over 900ms, (3) 0.7s three dark-bone feathers drift down 1,600ms with 0/120/240ms stagger, (4) 1.1s "DaVE PLAYER" letter-by-letter 40ms stagger/320ms + red underline 500ms, (5) 1.6s ink drop falls 320ms and triggers crimson screen ring 900ms, (6) 2.0s UI beneath reveals while overlay fades 400ms, (7) 2.4s component unmounts (`onFinish`). KDoc says "~3.2s" but scheduled events end at ~2.4s (2.0s + 0.4s fade).
- **Skippable**: yes — tap/click or key (`onKeyEvent`) calls `finishGracefully()`, fades 400ms (or 180ms reduced) and finishes immediately.
- **Session flag**: `object CursedIntroSession { @Volatile var hasPlayed: Boolean = false }` (line 59) — **in-memory process-global only**, not SharedPreferences/saved state; intro replays after every process restart. `MainActivity.kt:983` gates `showAppIntro` on `!CursedIntroSession.hasPlayed`.
- **Reduced motion**: snaps line/letters/underline, waits 420ms, fades 180ms, finishes. No glyph rain and no creator welcome flash in the intro.

### Futuristic HUD / aesthetic elements

- **Scanlines — PRESENT**: diagonal 1px bone scan line sweeps every 12s (`delay 10_600ms` + 1,400ms sweep, alpha 0→0.08→0) in `MysteriousAtmosphereLayer.kt` (Canvas step 5, line ~150); it is a single moving scanline, not a dense CRT grid.
- **Chamfered corners — CLAIMED but NOT FOUND**: no `CutCornerShape`, `GenericShape`, chamfer, or cut-corner path anywhere in `app/src/main/java`; `CursedCutShape*` are `RoundedCornerShape(0/2/4dp)`; most cards/buttons use `RoundedCornerShape(12–28dp)` (e.g. `DiscoverScreen.OnlineTrackCard` 16/12dp, `AuthDialog`/`UserProfileDialog` 28dp).
- **Monospace labels — PARTIAL**: `FontFamily.Monospace` is used in `PlayerScreen.kt` (3 sites: 2874, 2948, 2985), `StandByScreen.kt` (4), `JukeboxScreen.kt` (6), and legacy dialogs/skins (`AnalogVuMetersSkin`, `CassetteTapeSkin`, `IpodClassicSkin`, `MinidiscRetroDialog`, `LofiCafeDialog`, `WifiServerDialog`, `WhatsAppStatusDialog`); the app-wide `CursedTypography` uses serif/`sans-serif-condensed`, not monospace.
- **Source badges — PRESENT**: `DiscoverScreen.OnlineTrackCard` (lines ~1572-1728) renders a colored source badge from `track.source` (Soulseek/YouTube/Audius/Jamendo/Deezer/Archive/TikTok/else) plus a format/bitrate badge (`track.format`, and `format · bitrateKbps kbps` for Soulseek); `OnlineTrackCard` is used for Discover results. Source filter chips (`DiscoverScreen.kt:192-200`) list `Todas, YouTube, Audius, Jamendo, Archive, Deezer, Soulseek P2P` (+ Soulseek chat/config chips); FMA/ccMixter absent.
- **HUD labels**: `CarModeScreen.kt:180` `"MODO CONDUCCIÓN HUD"`, clock/battery HUD pill and reactive equalizer bars; StandBy clock/date/battery in monospace; PlayerScreen `"DaVE PLAYER"` label. No hex-grid/HUD overlay component found.
- **Death Note allusive motifs**:
  - **Crow wing / feather — PRESENT**: `drawCrowWingWatermark` (`CursedNotebookStyle.kt:198`), drawn by `MysteriousAtmosphereLayer.kt:158` (wired in 6 screens) and `SquareAlbumArtSkin.kt:234`; three stylized feathers drift in `DaveSplashIntro.kt:213-235/329` (`drawDriftingFeather`). Stylized wing/feather, not a literal crow silhouette.
  - **Ruled notebook / ink / crimson / bone — PRESENT**: `MysteriousAtmosphereLayer.kt` draws black ink base, 34dp ruled notebook lines at 0.038 alpha, crimson margin line at 24dp, 260-spec paper grain, crimson breathing vignette, dark edge vignette; tokens in `CursedNotebookStyle.kt`.
  - **Shinigami eye — NOT FOUND** (no eye motif/shinigami references in app source).
  - **Hourglass — NOT FOUND as Death Note motif**: only `TimeCapsuleDialog.kt:41` uses `Icons.Default.HourglassTop` for a time-capsule dialog; desktop uses FontAwesome `fa-hourglass-*` for sleep timer.
  - **"L" watermark / monospace-hex overlay — NOT FOUND**.
  - **Kira seal / "judged" mark — NOT FOUND** (only unrelated comment "Sello rúnico" at `DaveMagicHubSheet.kt:1002`).
  - Only literal "DEATH_NOTE" in app source is the theme alias string in `Theme.kt:19`.

## 6. MOTION / ANIMATION AUDIT

### Named animations / effects implemented

| Animation | File / location | Timing / behavior | Wired & visible? | Guards |
|---|---|---|---|---|
| Ink entrance reveal (`notebookReveal`) | `ui/theme/CursedMotion.kt:98`; called `PlayerScreen.kt:2767,3016,3024,4112`, `MiniPlayer.kt:198` | 420ms default (10dp translateY + alpha), InkSettleEasing; reduced → 160ms fade | Yes | reduced motion |
| Track-row stagger (`notebookRowReveal`) | `CursedMotion.kt:127` | 300ms, 40ms stagger, −6dp X | **No** — 0 call sites (defined only) | reduced motion |
| Ink-bleed press glow | `CursedMotion.kt:161`; `SquareAlbumArtSkin.kt:157` | 180ms radial crimson glow at tap point | Yes (SquareAlbumArtSkin) | reduced motion |
| Dry button scale | `CursedMotion.kt:212`; `MiniPlayer.kt:356` | press 80ms to 0.97, release 120ms | Yes (MiniPlayer) | reduced motion |
| Ink time label | `CursedMotion.kt:242`; `PlayerScreen.kt:3050,3074` | 150ms slide/fade on time text change | Yes | reduced motion |
| Startup intro 7-step sequence | `ui/components/DaveSplashIntro.kt` | line 500ms, pulse 900ms, 3 feathers 1,600ms, letters 40ms stagger, drop 320ms, ring 900ms, fade 400ms; total ~2.4s | Yes (until skipped/process restart) | reduced motion path; skippable |
| Ambient notebook atmosphere | `ui/components/MysteriousAtmosphereLayer.kt`; called `PlayerScreen.kt:926`, `MusicScreen.kt:485` (with `isPlaying=false`), `DiscoverScreen.kt:299`, `VideoScreen.kt:248`, `EqualizerScreen.kt:133`, `SettingsScreen.kt:162` | crimson vignette 4s reverse breath only when playing+foreground+!reduced; scanline 12s cycle (1.4s sweep); grain shift 800ms; static ruled lines/watermark | Yes in 6 screens (guarded screens by `isMysterious`; Settings call appears unconditional) | reduced + foreground + playing |
| Breathing tilt | `SquareAlbumArtSkin.kt:107-121` (`art_breathing_tilt`), wired `PlayerScreen.kt:1756` | rotation −0.4°↔0.4° over 3,000ms reverse (6s cycle), only when playing+foreground+!reduced | Yes (when square skin active) | reduced + foreground + playing |
| Crossfade + radial ink-bleed mask on track change | `SquareAlbumArtSkin.kt:124-145` | crossfade 350ms / expanding radial mask ~250–350ms (tween 150ms alpha + 350ms reveal) | Yes | reduced motion; no explicit foreground guard on reveal (runs once) |
| Playing-art scale | `SquareAlbumArtSkin.kt:101`, `PlayerScreen.kt:784` (`artPlayingScale`) | spring scale 1.0↔0.93 (PlayerScreen) / 0.95↔1.0 (skin) | Yes | — |
| Page-turn on track change | `PlayerScreen.kt:2742-2761` | rotateY 0→−8°→0 in 2×130ms (260ms), alpha dip 0.7 | Yes | — (not reduced-motion checked specifically) |
| 3D parallax tilt + gyro | `PlayerScreen.kt:757-769, 1703...` | `animateFloatAsState` tiltX/tiltY ±14°, plus gyroscope pitch/roll ±18° | Yes | — |
| Vinyl rotation | `PlayerScreen.kt:795-820`; `StandByScreen.kt:293+`; `JukeboxScreen.kt:40+` | Player 12,000ms per 360° while playing; Jukebox 3,000ms linear/800ms reverse; StandBy 12s/15s loops | Yes | Player stops when `!isPlaying` (LaunchedEffect); Jukebox/StandBy lack foreground guard |
| Ambient stage bloom | `PlayerScreen.kt:1618` (`ambient_stage_bloom`) | infinite transition halo; bass-reactive glow layers | Yes | no reduced-motion check in that block |
| Visualizer engines | `WaveformVisualizer.kt` (24 bars, spring physics via `withFrameNanos`, 110ms target refresh); `PlayerScreen.kt:2182+` spectrum/wave/radial/starfield (8 center visualizer modes via `cycleVisualizerSkin`); `DynamicWaveformSeekbar.kt` (animateFloat progress, thumb spring); `LiveEqualizerMini.kt`; `DiscoverScreen.AnimatedEqualizerBars`; `VisualizerFullscreenDialog.kt` | Waveform spring stiffness 180/damping 22; eq bars 380/310/460/390ms (MusicScreen), 420/310/520ms (Discover), 420/340/490/400ms (LiveEqualizerMini); fullscreen 2,500ms | Yes (Waveform/Dynamic/PlayMorph wired in PlayerScreen; LiveEqualizerMini in MiniPlayer/SyncedLyricsDialog; Discover bars in track cards) | Waveform: reduced + foreground + breaks when settled paused; others mostly no reduced/foreground |
| Play/pause morph + ink ripple + ring pulse | `PlayPauseMorphButton.kt` (wired `PlayerScreen.kt:4170`) | 700ms infinite ring pulse only playing+foreground+!reduced; single ink-drop ripple 420ms; icon cross-fade/rotate 140ms; press 80/120ms | Yes | reduced + foreground + playing (ring only) |
| Heart burst particles | `PlayerScreen.kt:2731` + `ExplosiveHeartBurst.kt` | one-shot on favorite | Yes | — |
| Floating bubble pulse | `FloatingBubbleService.kt` | 1,200ms pulse loop | Yes (when bubble active) | no reduced motion |
| `SupernovaShockwave` | `PlayerScreen.kt:1750,2034,2320` | one-shot/triggered shockwave | Yes | — |

### Defined-but-unused / dead visual components

Reachability from root files (`MainActivity`, screens, services, widgets, workers, application) through component call sites: **105 of 117** components are reachable; **12 are unreachable**: `ArcaneRunicOrbit`, `AuraTouchSparks`, `AuroraMeshBackground`, `BounceClick`, `EdgeAuroraGlow`, `FloatingMusicParticles`, `HyperdriveWarpTunnel`, `LiquidShimmerProgressBar`, `RingtoneMakerDialog`, `ShimmerBox`, `SoulseekPanel`, `StoryShareHelper`. Several are only `import`ed in `PlayerScreen.kt` and never called (`AuraTouchSparks`, `FloatingMusicParticles`, `AuroraMeshBackground`, `EdgeAuroraGlow`, `HyperdriveWarpTunnel`, `LiquidShimmerProgressBar`); `ShimmerBox`, `BounceClick`, `RingtoneMakerDialog` have no external references at all. `DynamicWaveformSeekbar` / `WaveformVisualizer` are wired; `MysteriousAtmosphereLayer` wired in 6 screens; `CursedCutShape` tokens are used in Discover/Player.

### Infinite loops (46 files use `rememberInfiniteTransition`/`infiniteRepeatable`; durations from code, `~` = repeating/reverse)

Only 5 of these 46 check reduced motion (`MysteriousAtmosphereLayer`, `PlayPauseMorphButton`, `SquareAlbumArtSkin`, `MusicScreen`, `PlayerScreen`); 41 do not. Compose cancels effects when a composable leaves composition, but most loops have no explicit pause/background check. Listed below: file — durations — effective guard.

- `AquaZenDialog.kt` — 4,000ms — isPlaying prop only (no reduced/foreground)
- `ArcaneMonolithSkin.kt` — 2,200ms — isPlaying-dependent
- `ArcaneRunicOrbit.kt` — 3,200ms — isPlaying-dependent (component unreachable)
- `AuraGalaxyDialog.kt` — 2,200ms — none
- `AuraLiquidCanvas.kt` — 16,000 / 23,000 / 8,500ms — none
- `AuraRippleRings.kt` — 2,800ms — none (wired PlayerScreen:1689)
- `AuraSanctuaryDialog.kt` — 1,600ms tween + 4,000ms loop + 16ms frame loop — none
- `AuroraMeshBackground.kt` — playing-dependent tween — unused
- `Boombox80sDialog.kt` — 1,800ms + 16ms frame loop — none
- `CanvasLoopsOverlay.kt` — 3,000ms — none (wired PlayerScreen:1017)
- `CassetteTapeSkin.kt` — 2,400ms — none
- `ClubPartyDialog.kt` — 2,500ms — none (wired PlayerScreen:5279)
- `DaveMagicHubSheet.kt` — 2,600ms — none
- `DaveRadarDialog.kt` — 1,400ms — none
- `EdgeAuroraGlow.kt` — 3,200 / 6,000ms — unused
- `EdgeLighting.kt` — playing-dependent tween — none
- `FloatingMusicParticles.kt` — 12,000ms — unused
- `HeadphonesDialog.kt` — 1,200ms — none
- `HoloCockpitDialog.kt` — 3,200 / 2,100ms + 16ms loop — none
- `HyperdriveWarpTunnel.kt` — playing-dependent — unused
- `LiquidShimmerProgressBar.kt` — 2,200 / 1,000ms — unused
- `LiveEqualizerMini.kt` — 420 / 340 / 490 / 400ms — freezes heights via `isPlaying` but infinite transition still runs
- `LofiCafeDialog.kt` — 1,000 / 1,200 / 2,800ms — none
- `MinidiscRetroDialog.kt` — 450ms — none
- `MysteriousAtmosphereLayer.kt` — 4,000ms vignette + 1,400ms scan every 10.6s + 800ms grain — **reduced + foreground + playing** (the model implementation)
- `NecronomicScrollText.kt` — 4,000ms per message cycle — none (wired PlayerScreen:2996, MusicScreen:766)
- `NeonPlasmaCrown.kt` — 4,500ms — none (wired PlayerScreen:1681)
- `OledSaverDialog.kt` — 2,400ms + 1,000ms delay — none (wired MusicScreen:2995)
- `OracleCard.kt` — 1,500 / 8,000 / 2,000ms — none
- `PhantomMistOverlay.kt` — playing-dependent — none (wired PlayerScreen:989)
- `PictureInPictureMiniPlayer.kt` — 600ms pulse — none (bars recompute on pulse)
- `PixelArcadeDialog.kt` — 2,400 / 500ms + 16ms loop — none
- `PlayPauseMorphButton.kt` — 700ms ring pulse, 130ms icons, 80/120ms press, 420ms ripple — **reduced + foreground + playing** (ring only)
- `RetroDiscmanSkin.kt` — 1,800ms — none
- `ShimmerBox.kt` — 900ms — none (unreachable)
- `SongHunterDialog.kt` — 1,100ms — none
- `SquareAlbumArtSkin.kt` — 3,000ms tilt, 400/350/180/150ms transitions — **reduced + foreground + playing** (tilt only)
- `SteampunkPhonographDialog.kt` — 770ms + 16ms loop — none
- `StellarConstellationBanner.kt` — 90,000 / 2,700ms — none (wired DiscoverScreen:446)
- `SupercarCockpitDialog.kt` — 140ms + 16ms loop — none
- `VisualizerFullscreenDialog.kt` — 2,500ms — none (wired PlayerScreen:5077)
- `DiscoverScreen.kt` — 420 / 310 / 520ms eq bars — none
- `JukeboxScreen.kt` — 3,000ms + 800ms — none
- `MusicScreen.kt` — 380/310/460/390ms eq bars, 180/160/140/1200ms transitions, active-row pulse — **reduced + foreground** on row pulse/parts; eq bars still infinite
- `PlayerScreen.kt` — 12,000ms vinyl, 700ms/850/950/1200ms transitions, ambient bloom, 420/310/520ms bars — **reduced** on some effects (vinyl/pulse gated by `isPlaying`); several legacy blocks unguarded
- `StandByScreen.kt` — 12,000ms vinyl, 60,000ms pixel shift, 15,000ms battery refresh, 1,000ms clock/battery ticks — none (clock/refresh loops only, vinyl tied to playing state)

Additional non-infinite/while loops: `CarModeScreen.kt` (1,000ms blink, 30,000ms clock refresh, 1,200ms message cycle; `while(true)`), `VideoPlayerScreen.kt` (2,000 / 7,000 / 800ms `while(true)` progress/controls loops), `AudioCutterDialog.kt` (16ms preview tick + `while(true)` at line 618), `PlaybackService.kt` (crossfade tick 1,000ms/150ms), `FloatingBubbleService.kt` (1,200ms), `HapticBassManager.kt` (400/250/40ms). None of the while-loops check foreground/reduced motion; they stop on unmount/coroutine cancellation.

### prefers-reduced-motion handling

- Implemented only in `ui/theme/CursedMotion.kt` and consumed by 10 files total: `CursedMotion.kt`, `MysteriousAtmosphereLayer.kt`, `DaveSplashIntro.kt`, `SquareAlbumArtSkin.kt`, `PlayPauseMorphButton.kt`, `WaveformVisualizer.kt`, `DynamicWaveformSeekbar.kt`, `MiniPlayer.kt`, `PlayerScreen.kt`, `MusicScreen.kt`.
- Detection is `ANIMATOR_DURATION_SCALE == 0f` (only scale 0, not `< 0.5`; cached for composition lifetime, so changing system setting requires recreation). Foreground detection exists in `CursedMotion.rememberIsAppInForeground()` and is used by atmosphere/tilt/ring/waveform/row pulse. 41 infinite-transition files and the while-loop screens ignore both.

## 7. KNOWN GAPS vs. REQUESTED FEATURES

| Requested feature | Status | Evidence / gap |
|---|---|---|
| YouTube bot-block handled with friendly Spanish message + fallback (no hang) | **PARTIAL** | `YouTubeMusicRepository.isBotBlockOrRateLimit`/`formatUserFriendlyBlockMessage` + 300s/Retry-After cooldown + 10s search timeout + layer chain exist; `GlobalSearchService.searchFederated` only surfaces the friendly Spanish message when `selectedSource == "YouTube"` and the list is empty; in `"Todas"` mode or when fallback catalog matches, the error is silent. `DownloadEngine` uses the message and falls back to Audius/Archive/Deezer preview. No hang due to timeouts/cooldowns, but no status surface. |
| At least 4 open sources working end-to-end (search + stream) | **PARTIAL** | Wired end-to-end: Audius (search + direct stream, gating/downloadable respected), Internet Archive (search + metadata + direct MP3), Jamendo (direct HTTP query + direct audio URL), Deezer 30s previews (not open/full-track). FMA (`FreeMusicArchiveRepository`) and ccMixter (`CcMixterRepository`) exist only as untracked, unreferenced classes; FMA returns empty without API key; `SourceChainConfig` is unwired. |
| Deduplication + relevance sort in global search | **PARTIAL** | Exact dedupe only: `searchFederated` `distinctBy(title_artist_source)`, trending `distinctBy(title_artist)`. No relevance scoring/sort (`SourceChainConfig.relevanceScore`/`mergeDedupeAndRank`/`fuzzyDedupeKey` unused). Round-robin interleaving fixed bucket order (`buckets` line 508). |
| Source badges on search results | **PRESENT** | `DiscoverScreen.OnlineTrackCard` line 1572+: colored source badge + format/bitrate badge; `OnlineTrackCard` used for Discover track list. (Values like bitrate 256/320/192 are estimated/hardcoded per source, not measured.) |
| "YouTube en pausa" banner when cooldown active | **MISSING / CLAIMED but NOT FOUND** | No string/banner/UI reading `youtubeRepo.lastBlockReason`, cooldown maps, or `"en pausa"` for YouTube anywhere in `ui/` or `MainActivity`; only generic `searchError` card in DiscoverScreen when result list is empty; no cooldown countdown/source status banner. |
| Firebase Auth: email/password, guest, Google Sign-In | **MISSING (Firebase/Google) / local-only PARTIAL** | No Firebase SDK/config/google-services.json, no Google Sign-In. Local `UserManager` SharedPreferences has email/password (auto-creating, plaintext password) and guest login; `AuthDialog` has no Google/verification. |
| Email verification required for creator status | **MISSING / CLAIMED but NOT FOUND** | No creator status, no verification flag/flow anywhere. |
| Creator display name "Creador Oficial" + badge | **MISSING / CLAIMED but NOT FOUND** | No string/field/badge; `UserProfile` has no creator role. |
| Panel del Creador visible only to creator with cooldown/source/debug tools | **MISSING / CLAIMED but NOT FOUND** | Only comment `SourceChainConfig.kt:15`; no panel UI; SourceChainConfig never attached/wired; no debug tools exposed. |
| Futuristic HUD: scanlines, chamfered corners, monospace labels | **PARTIAL** | Scanline **PRESENT** (`MysteriousAtmosphereLayer` diagonal sweep + ruled lines); monospace **PARTIAL** (PlayerScreen/StandBy/Jukebox/legacy skins only; global typography serif+sans-condensed); chamfered corners **MISSING** (no `CutCornerShape`/`GenericShape`; `CursedCutShape*` = `RoundedCornerShape(0/2/4dp)`; many cards 12–28dp rounded). |
| Death Note motifs: Light (grid/hourglass), Kira (seal), L (monospace/hex overlay) | **PARTIAL** | Grid/ruled notebook lines + ink/crimson/crow-feather present (`MysteriousAtmosphereLayer`, `CursedNotebookStyle`, intro feathers). Hourglass **MISSING** as Death Note motif (only unrelated `TimeCapsuleDialog` icon); Kira seal **MISSING**; L watermark/hex overlay **MISSING**; no "L"/Shinigami references. |
| Startup intro with glyph rain and creator welcome flash | **PARTIAL** | 7-step intro with line/pulse/feathers/title/ink drop/ring/fade exists (`DaveSplashIntro.kt`) but no glyph rain, no creator welcome flash/creator greeting. Session flag `CursedIntroSession.hasPlayed` is in-memory per process, not persisted. |
| prefers-reduced-motion support | **PARTIAL** | 10 files honor `rememberReducedMotion()`/`CursedMotion` modifiers; 41 of 46 infinite-transition files and all `while(true)` screens ignore it; cached check only `== 0f`; legacy dialogs/skins unguarded. |
| 60fps target: any animation touching width/height/top/left | **PARTIAL / violations listed** | Layout-touching animations: `DiscoverScreen.AnimatedEqualizerBars` lines 1537/1544/1551 `.fillMaxHeight(bar1/bar3/bar2)` updated every 420/310/520ms frame (relayout); `PictureInPictureMiniPlayer.kt:154` `.height(barHeight)` recomputed from 600ms pulse + bass every recomposition; `StemMixerDialog.kt:426` `.fillMaxWidth(animatedVu)` (`animateFloatAsState` on band energy, line 380); `LiquidShimmerProgressBar.kt:108/135` `.fillMaxWidth(safeProgress)` + `.offset(x=thumbOffset)` (unreachable component); `DynamicWaveformSeekbar.kt:251` `.offset(x=bubbleOffsetXDp, y=-26.dp)` seek bubble during drag; `StandByScreen.kt:387` `.fillMaxWidth(progress)` position bar and line 267 `.offset { IntOffset(burnInOffsetX..., burnInOffsetY...) }` pixel shifter; `RetroIpodSkin.kt:241` `.fillMaxWidth(progress)`; `WaveformVisualizer` uses graphicsLayer scaleY (safe) and static height. `PlayerScreen.kt:2114 .width(maxArtSize)` is static size. Many other effects correctly use `graphicsLayer`/Canvas. |

## 8. CODE HEALTH

### Largest files (top 10, lines)

1. `ui/screens/PlayerScreen.kt` — 5,499
2. `MainActivity.kt` — 3,812
3. `ui/screens/MusicScreen.kt` — 3,536
4. `ui/screens/DiscoverScreen.kt` — 1,955
5. `ui/screens/VaultScreen.kt` — 1,833
6. `data/repository/DownloadEngine.kt` — 1,429
7. `data/repository/YouTubeMusicRepository.kt` — 1,421
8. `ui/components/WhatsAppStatusDialog.kt` — 1,169
9. `ui/screens/EqualizerScreen.kt` — 1,137
10. `ui/screens/SettingsScreen.kt` — 1,104

### All 34 files over 500 lines (flagged)

- `PlayerScreen.kt` 5,499 — monolithic player screen, many visual skins/dialogs/state blocks in one composable file.
- `MainActivity.kt` 3,812 — manual navigation flags, controller/playback state, permissions, intents, overlays all in one Activity.
- `MusicScreen.kt` 3,536 — library/filter/search/playlists/live EQ/dialogs in one file.
- `DiscoverScreen.kt` 1,955 — search/trending/extraction UI, source chips, track cards, multiple dialogs.
- `VaultScreen.kt` 1,833 — vault UI and tools; very large screen.
- `DownloadEngine.kt` 1,429 — resolution/fallback/retry/download/notification monolith.
- `YouTubeMusicRepository.kt` 1,421 — 3-layer search + 5-layer stream + playlists/video/InnerTube payloads in one class.
- `WhatsAppStatusDialog.kt` 1,169 — large WhatsApp status picker/UI dialog.
- `EqualizerScreen.kt` 1,137 — EQ UI plus presets/controls.
- `SettingsScreen.kt` 1,104 — all settings sections in one file.
- `DaveMagicHubSheet.kt` 1,053 — large "magic hub" sheet with many modes.
- `WhatsAppStatusManager.kt` 1,021 — status scanning/saving/sharing logic.
- `VaultManager.kt` 901 — vault encryption/file/PIN logic.
- `GlobalSearchService.kt` 853 — orchestrator + direct Deezer/Jamendo HTTP + URL extraction + 10-track fallback catalog + hardcoded client ID.
- `VideoScreen.kt` 842 — video library UI.
- `VideoPlayerScreen.kt` 760 — video player UI/PiP.
- `TikTokDownloader.kt` 726 — TikTok extraction/download/share object.
- `RytDownloadBottomSheet.kt` 699 — download-options UI sheet (RYT-styled, no RYT API).
- `LocalMusicServer.kt` 681 — embedded HTTP server/WiFi sync.
- `TikTokDownloaderDialog.kt` 673 — TikTok dialog UI.
- `AudioCutterDialog.kt` 666 — audio cutter preview UI.
- `DaveRadarDialog.kt` 652 — radar-style discovery dialog.
- `Boombox80sDialog.kt` 611 — retro boombox dialog/skin.
- `SteampunkPhonographDialog.kt` 569 — phonograph dialog/skin.
- `PlaybackService.kt` 561 — Media3 service with MediaLibrarySession callbacks and uncommitted crossfade edits.
- `SyncedLyricsDialog.kt` 559 — synced lyrics overlay/dialog.
- `QuickEqDialog.kt` 558 — quick EQ dialog.
- `PixelArcadeDialog.kt` 539 — arcade-style dialog.
- `SongOptionsBottomSheet.kt` 538 — per-song options sheet.
- `CoverArtManager.kt` 537 — artwork lookup/caching manager.
- `PlayerMoreOptionsSheet.kt` 533 — player options sheet.
- `EqualizerManager.kt` 527 — 10-band EQ/effects audio manager.
- `TagEditorDialog.kt` 510 — tag editor dialog.
- `StandByScreen.kt` 509 — always-on standby clock/OLED shifter screen.

### Duplicate logic

- **Cooldown state duplicated/parallel**: `YouTubeMusicRepository.endpointCooldownUntilMs` (in-memory keys `youtube_search`/`youtube_player`, `lastBlockReason`), `SourceChainConfig.cooldownUntilMap/cooldownReasonMap` (unused by wired search), plus per-repo handling in `CcMixterRepository`/`FreeMusicArchiveRepository`/`DeezerFallbackRepository` all using `YouTubeMusicRepository.parseRetryAfterMs`; no single source of truth or persistence. `DownloadEngine` records cooldown on YouTube repo while `GlobalSearchService` checks the same maps, but `SourceChainConfig` stays out of sync.
- **Deezer HTTP parsing duplicated 3×**: `GlobalSearchService.queryDeezer`/`queryDeezerCharts`/`fetchFreshDeezerPreview` + album/playlist extraction, `OnlineMusicRepository.fetchFromDeezer` (unused), `DeezerFallbackRepository.fetchList` (unused).
- **Jamendo HTTP parsing duplicated 2×**: `GlobalSearchService.queryJamendo` (live, hardcoded client ID) vs `JamendoMusicRepository.fetchFromJamendo` (unused, same ID, old UA).
- **Fallback/friendly-message logic duplicated**: `GlobalSearchService.searchFederated` error formatting vs `DownloadEngine` message branch; `searchAndResolveFullTrack` called from both `GlobalSearchService.resolveValidAudioUrl` (requireDownloadable=false) and `DownloadEngine`/`searchFallbackAudioUrl` (requireDownloadable=true) with different semantics.
- **YouTube layer/extraction logic** large and repeated (InnerTube POST payload builders for search vs player; adaptive pair vs audio stream; playlist/video extraction share parsing chunks).
- **Orchestration plumbing**: `PlaybackService` MediaLibrarySession callbacks each construct `MediaRepository(this)` inside `runBlocking(Dispatchers.IO)` for browse/search; `GlobalSearchService` constructor instantiates repos directly.
- **Search state/UI**: `DiscoverScreen` has local duplicate job/cancel/isLoading/error state plus filtering; same source-chip color `when` duplicated between chips (line 671) and `OnlineTrackCard` badge (line 1572).
- **Hardcoded audio fallback catalog** 10 entries in `GlobalSearchService` with claimed "MP3 Completo"/320 kbps but preview CDN URLs.

### Hardcoded strings / constants (should be constants/config)

- Email literal: `UserManager.kt:150` `"invitado@daveplayer.app"`; desktop demo accounts in `desktop/src/app.js:2131,2139,2159,2167,5882` and `desktop/src/index.html:2917` (`david.chaparro@daveplayer.app`, `usuario.google@gmail.com`, `ejemplo@correo.com`, `correo@gmail.com`). No Android creator email literal exists.
- Secrets/config: `app/build.gradle.kts` keystore passwords `"daveplayer"`; `GlobalSearchService.kt:22` and `JamendoMusicRepository.kt:13` Jamendo client ID `"3dce8b55"`; `MainActivity.kt:458-459` Spotify placeholder credentials `"TU_CLIENT_ID_AQUI"`/`"TU_CLIENT_SECRET_AQUI"` (passed into unused `SpotifyMetadataService`); `GlobalSearchService` Spotify oEmbed bypasses it.
- API/user-agent/version strings scattered: `DaVEPlayer/6.5.0` (AlternativeMusicRepository), `DaVEPlayer/6.6.0` (CcMixter/FMA/DeezerFallback), `DaVEPlayer/6.5.0` vs build `versionName = "6.5.0"`/`version.json` 6.5.0, `AuraPlayer/1.7.4` (JamendoMusicRepository), old `Mozilla/5.0` UAs in direct HTTP; repo slug `davidchaparro780-wq/D4ve` hardcoded in `YouTubeMusicRepository.refreshRemoteConfigIfNeeded`, `UpdateManager`, `version.json` download URL; `YouTubeMusicRepository` constants for client versions/URLs; `api-config.json` URLs.
- UI strings: many Spanish literals inline (e.g., Discover error texts, `"Música en segundo plano"`, dialog copy) alongside `res/values/strings.xml` + `values-en/strings.xml`; source names (`"YouTube"`, `"Audius"`, `"Archive"`, `"Jamendo"`, `"Deezer"`, `"Soulseek"`, `"FMA"`, `"ccMixter"`) are repeated string literals across `GlobalSearchService`, `DownloadEngine`, `SourceChainConfig`, `DiscoverScreen`, `OnlineTrack` default; source color map duplicated.
- Fallback catalog URLs/covers/hardcoded durations and `RATE_LIMIT_COOLDOWN_MS`/`UNAVAILABLE_COOLDOWN_MS` constants are inline.

### TODO / FIXME / XXX

- Count in `app/src/main/java`: **0** matches for `\b(TODO|FIXME|XXX)\b`. Whole repo has one false positive (`desktop/src/app.js:2004` Spanish `"TODO EL REPRODUCTOR"`). Top 10 examples: none (0 occurrences).

## 9. RECOMMENDATIONS (max 10, ROI order)

1. **Wire and validate the source chain (`SourceChainConfig`, FMA, ccMixter, DeezerFallback) or remove the dead files** — why: four untracked files and a documented 7-source chain create a false impression of working fallbacks while only 3 open sources + previews are wired; effort **M**.
2. **Decompose `PlayerScreen`/`MainActivity`/`MusicScreen` and hoist playback/queue state into the existing ViewModels** — why: the 5.5k-line player and boolean-flag Activity are the main risk for every Death Note UI overlay and for 40-second/skip/time-aware features; effort **L**.
3. **Harden auth before adding creator features**: replace plaintext SharedPreferences passwords/auto-account-creation and add real Firebase Auth + verified creator check/role — why: current local auth is insecure and `CreatorConfig`/creator detection/panel do not exist; effort **L** (local hardening **S**).
4. **Add a single cooldown/status source of truth and a real cooldown banner (e.g., "YouTube en pausa")** — why: cooldown state is split across two maps and friendly fallback text only appears in one empty-YouTube-result case; effort **M**.
5. **Add unit tests for search orchestration, fallback chain, dedupe/rank, and new parsers** — why: critical paths (`GlobalSearchService`, `DownloadEngine`, ccMixter/FMA/SourceChainConfig) have zero tests and only pure parsing tests exist; effort **M**.
6. **Replace layout-touching animation bars/offsets with `graphicsLayer`/Canvas and extend reduced-motion/foreground guards to the 41 unguarded infinite loops** — why: meets the 60fps/accessibility target and avoids background animation drain; effort **M**.
7. **Consolidate config/constants** (Jamendo client ID, Spotify placeholders/removal, fallback catalog, repo slug, user-agent/version `6.6.0` mismatch, signing passwords via env/local properties) — why: hardcoded/placeholder values break search paths and release hygiene; effort **S**.
8. **Build the READY Death Note subset first** (Shinigami Eyes on real metadata fields, notebook-rule rotating tips, hidden-half album art after 40s) — why: reuses `OnlineTrack` badges, `CursedNotebookStyle`/`CursedMotion` and `SquareAlbumArtSkin` reveal mask with low effort; effort **S/M**.
9. **Remove or quarantine unreachable components/unused deps** (12 unreachable components, unused `navigation-compose`, unused `SpotifyMetadataService`, dead `JamendoMusicRepository`/`OnlineMusicRepository`/`LiveRadioRepository`) — why: reduces maintenance surface and misleading "implemented" features; effort **S**.
10. **Make `CursedIntroSession` persistence explicit (or intentionally per-process) and add reduced-motion/foreground semantics to intro and `while(true)` screens** — why: intro currently replays every process and several clock/blink loops ignore lifecycle/accessibility; effort **S**.

## 10. DEATH NOTE FEATURE READINESS

| Proposed idea | Readiness | Rationale (current code) |
|---|---|---|
| Shinigami Eyes (toggle revealing real source/bitrate/format per track) | **READY** | `OnlineTrack` already carries `source`, `format`, `bitrateKbps`, `license`; `DiscoverScreen.OnlineTrackCard` already renders source + format/bitrate badges (lines 1572-1728). Toggle can gate existing metadata display. Note: bitrates are hardcoded estimates for several sources (YouTube 256, Jamendo 320, Archive 192), so "real" values need honest labeling or measurement later. |
| 40-second rule (skip-before-40s visual tension) | **READY** | `PlayerScreen` already receives `currentPositionMs`, `durationMs`, `onSeek*`, `isPlaying` from `MainActivity`'s `MediaController` (`positionState`); no new data layer is required for a position/track-change-driven tension effect. Caveat: no central skip-event stream, so event wiring is local to player/MainActivity state. |
| L vs Kira chess match (listening history as chess board) | **NEEDS PREP** | History is thin: `PlaylistManager.getRecentlyPlayedIds()` keeps only the last 50 IDs (`recordPlay`, SharedPrefs) and `PlaybackStatsManager` stores aggregate seconds/artists/hours; no per-play timestamps, skip/match/session events, or board model. Needs a proper history/event store and state hoisting before a chess-board UI can reflect real listening. |
| Notebook rules as rotating tips | **READY** | Pure text/UI feature; Cursed typography/motion (`CursedTypography`, `InkTimeLabel`, `notebookReveal`) and rotatable content mechanisms already exist; no dependencies. Can be placed in existing settings/discover/player overlays. |
| Ryuk presence (apple favorites, laugh on all-sources-fail) | **NEEDS PREP** | `FavoritesManager` exists for favorites, but there are no audio assets (`res/raw` absent) and no event/callback exposed from `GlobalSearchService` for "all sources failed" (it collapses into a generic UI error); needs asset addition + failure event/sound hook and a render spot across screens. Not BLOCKED (adding a local sound asset is feasible). |
| Hidden-half album art revealed after 40s | **READY** | `SquareAlbumArtSkin.kt` (wired at `PlayerScreen.kt:1756`) already uses `drawWithContent` with alpha/radial reveal masks and receives `isPlaying`; `PlayerScreen` has `currentPositionMs`/`durationMs`. Can gate a half-cover mask on position ≥40s without refactor. |
| Clock tower background with minute-hand progress | **NEEDS PREP** | Background drawing exists (`MysteriousAtmosphereLayer.kt` Canvas, plus `CanvasLoopsOverlay`/`AuroraMeshBackground`), but atmosphere receives only `intensity`/`isPlaying`, not playback progress, and is embedded in 6 screens; requires threading position/time into the layer plus considering per-frame performance/reduced-motion policy. |
| L monochrome mode | **NEEDS PREP** | Theme infrastructure has palette switching and `GrayscaleHighContrastFilter` (used on album art), but hundreds of hardcoded `Color(0xFF...)`/`Color.White` literals across screens/components (e.g., `DiscoverScreen`, `AuthDialog`) bypass Material palette; a true global monochrome mode requires centralizing colors or applying a global filter layer first. |
| Kira seal on "judged" tracks | **NEEDS PREP** | No "judged" flag/state exists in `OnlineTrack` or `MediaModel`, no persistence for it, and `OnlineTrackCard` badges cover only source/format; needs a data field/store plus UI badge hook. `SourceChainConfig` or playlist prefs could host it but are not attached/wired. |
| Shareable Kira card | **READY** | `StoryShareHelper.kt` (currently unreferenced) already renders a 1080×1920 PNG bitmap and shares it via `FileProvider`; `StoryCardDialog.kt` provides a styled share-card dialog flow; FileProvider paths and Android share intents are configured. Can reuse the existing bitmap/share pipeline with Death Note styling without new dependencies. |
