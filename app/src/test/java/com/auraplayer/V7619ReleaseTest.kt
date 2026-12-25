package com.auraplayer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.19: filtros/explorador HUD, letras por pista, video durable, accesibilidad y CI. */
class V7619ReleaseTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    private fun testDebugSource(rel: String): String =
        File(baseDir(), "app/src/testDebug/java/$rel").readText()

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    @Test
    fun `historial de busqueda y hoja de orden usan HUD con objetivos 48dp`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "HudActionButton(",
            "label = \"Borrar historial\"",
            "contentDescription = \"Eliminar búsqueda \$historyItem\"",
            "imageVector = Icons.Default.History",
            "heightIn(min = 48.dp)",
            "size(48.dp)"
        ).forEach { token ->
            assertTrue("Falta token HUD de historial: $token", music.contains(token))
        }
        assertFalse("El historial ya no debe usar el icono diminuto de 12 dp", music.contains(".size(12.dp)"))

        val sort = mainSource("com/auraplayer/ui/components/DaveSortBottomSheet.kt")
        listOf(
            "DeathNoteColors",
            "ChamferShape",
            "DeathNoteHudFamily",
            "selectableGroup()",
            "role = Role.RadioButton",
            "selectable(",
            "stateDescription = if (isSelected) \"Seleccionado\" else \"No seleccionado\"",
            "rememberReducedMotion()",
            "MotionGate.isSheetAnimationEnabled(reducedMotion)",
            "heightIn(min = 64.dp)"
        ).forEach { token ->
            assertTrue("Falta token HUD en DaveSortBottomSheet: $token", sort.contains(token))
        }
        listOf("Color(0x", "RoundedCornerShape", "Brush.", "CircleShape").forEach { token ->
            assertFalse("DaveSortBottomSheet aún usa estilo antiguo: $token", sort.contains(token))
        }
    }

    @Test
    fun `carpetas y artistas se abren desde el menu de filtros sin pestanas extra`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "private fun LibraryExploreHeader(",
            "onOpenFolders: () -> Unit",
            "onOpenArtists: () -> Unit",
            "label = \"Carpetas\"",
            "label = \"Artistas\"",
            "icon = Icons.Default.Folder",
            "icon = Icons.Default.People",
            "contentDescription = \"Explorar carpetas\"",
            "contentDescription = \"Explorar artistas\"",
            "libraryExploreSection = \"folders\"",
            "libraryExploreSection = \"artists\"",
            "FoldersTabContent(",
            "ArtistsTabContent(",
            "onOpenFolders = {",
            "onOpenArtists = {",
            "selectedFolderForView = null",
            "selectedArtistForView = null",
            "contentDescription = \"Volver a la biblioteca\""
        ).forEach { token ->
            assertTrue("Falta token de explorador de biblioteca: $token", music.contains(token))
        }
        val tabsBlock = Regex("val tabs = listOf\\(([\\s\\S]*?)\\n    \\)").find(music)?.groupValues?.get(1).orEmpty()
        assertEquals(4, Regex("R\\.string\\.tab_").findAll(tabsBlock).count())
        assertFalse(tabsBlock.contains("tab_folders"))
        assertFalse(tabsBlock.contains("tab_artists"))
    }

    @Test
    fun `movimiento reducido salta transiciones y hojas`() {
        val motion = mainSource("com/auraplayer/ui/motion/MotionPreferences.kt")
        listOf(
            "fun isSheetAnimationEnabled(reducedMotion: Boolean): Boolean = !reducedMotion",
            "fun isTransitionAnimationEnabled(reducedMotion: Boolean): Boolean = !reducedMotion"
        ).forEach { token ->
            assertTrue("Falta token en MotionPreferences: $token", motion.contains(token))
        }
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "import com.auraplayer.ui.motion.MotionGate",
            "val reducedMotion = rememberReducedMotion()",
            "if (reducedMotion) {",
            "EnterTransition.None togetherWith ExitTransition.None",
            "val animateSheet = MotionGate.isSheetAnimationEnabled(reducedMotion)"
        ).forEach { token ->
            assertTrue("Falta movimiento reducido en MusicScreen: $token", music.contains(token))
        }
        val sort = mainSource("com/auraplayer/ui/components/DaveSortBottomSheet.kt")
        assertTrue(sort.contains("MotionGate.isSheetAnimationEnabled(reducedMotion)"))
        assertTrue(sort.contains("if (animateSheet) {"))
    }

    @Test
    fun `tamano de letra por pista se persiste y usa en reproductor y dialogo`() {
        val logic = mainSource("com/auraplayer/util/V75Features.kt")
        listOf(
            "const val FONT_STEP = 0.15f",
            "const val MIN_FONT_MULTIPLIER = 1.0f",
            "const val MAX_FONT_MULTIPLIER = 1.6f",
            "fun adjustFontSize(",
            "fun normalizeFontSize(",
            "fun getFontSize(songKey: String): Float",
            "fun setFontSize(songKey: String, multiplier: Float)",
            "\"size_\$songKey\""
        ).forEach { token ->
            assertTrue("Falta token de tamaño por pista: $token", logic.contains(token))
        }
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "var lyricsFontSize by remember(lyricsSongKey) { mutableFloatStateOf(lyricsOffsetStore.getFontSize(lyricsSongKey)) }",
            "val updateLyricsFontSize: (Float) -> Unit",
            "lyricsOffsetStore.setFontSize(lyricsSongKey, clamped)",
            "LyricsOffsetLogic.adjustFontSize(lyricsFontSize, -0.15f)",
            "LyricsOffsetLogic.adjustFontSize(lyricsFontSize, 0.15f)",
            "fontSizeMultiplier = lyricsFontSize",
            "onFontSizeChange = updateLyricsFontSize"
        ).forEach { token ->
            assertTrue("Falta token de tamaño en PlayerScreen: $token", player.contains(token))
        }
        assertFalse("El tamaño ya no debe vivir solo en memoria", player.contains("lyricsFontSizeMultiplier"))

        val dialog = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        listOf(
            "fontSizeMultiplier: Float = 1.0f",
            "onFontSizeChange: (Float) -> Unit = {}",
            "val effectiveFontScale = com.auraplayer.util.LyricsOffsetLogic.normalizeFontSize(fontSizeMultiplier)",
            "Icons.Default.TextDecrease",
            "Icons.Default.TextIncrease",
            "contentDescription = \"Reducir tamaño de letra\"",
            "contentDescription = \"Aumentar tamaño de letra\"",
            "(21 * effectiveFontScale).sp else (16 * effectiveFontScale).sp",
            "(29 * effectiveFontScale).sp else (23 * effectiveFontScale).sp",
            "(17 * effectiveFontScale).sp",
            "(26 * effectiveFontScale).sp"
        ).forEach { token ->
            assertTrue("Falta token de tamaño en SyncedLyricsDialog: $token", dialog.contains(token))
        }
    }

    @Test
    fun `cache de letras se poda y coincidencias se puntuan`() {
        val synced = mainSource("com/auraplayer/data/repository/SyncedLyricsManager.kt")
        listOf(
            "object LyricsCachePolicy",
            "const val MAX_AGE_MS",
            "const val MAX_FILES",
            "const val MAX_TOTAL_BYTES",
            "fun selectForDeletion(",
            "object LyricsMatchScorer",
            "fun score(",
            "suspend fun searchBest(artist: String, title: String, durationSec: Long): RemoteLyrics?",
            "override suspend fun searchBest(",
            "LyricsMatchScorer.score(",
            "remoteClient.searchBest(cleanArtist, cleanTitle, durationSec)",
            "fun pruneCache(",
            "pruneCache()",
            "isCacheEntryExpired("
        ).forEach { token ->
            assertTrue("Falta token de caché/puntuación de letras: $token", synced.contains(token))
        }
        val store = mainSource("com/auraplayer/util/V75Features.kt")
        assertTrue(store.contains("prefs.getFloat(\"size_\$songKey\""))
        assertTrue(store.contains("prefs.edit().putFloat(\"size_\$songKey\", clamped)"))
    }

    @Test
    fun `cola durable de video y limpieza de parts huerfanos`() {
        val engine = mainSource("com/auraplayer/data/repository/DownloadEngine.kt")
        listOf(
            "addPendingQueueTrack(track, downloadId)",
            "removePendingQueueTrack(downloadId)",
            "val paused = _downloadStates.value[downloadId] is DownloadStatus.Paused",
            "cleanupOrphanPartials()",
            "fun cleanupOrphanPartials(nowMs: Long = System.currentTimeMillis()): Int",
            "OrphanPartCleanupLogic.selectOrphans(",
            "queue_keys_v1",
            "DownloadQueueCodec.encodeKeys(entries.map { it.first })",
            "DownloadQueueCodec.decodeKeys(registryPrefs.getString(\"queue_keys_v1\", null))",
            "if (isVideo) {",
            "engineScope.launch { downloadVideo(track = track) }"
        ).forEach { token ->
            assertTrue("Falta token de video durable/limpieza: $token", engine.contains(token))
        }
        val support = mainSource("com/auraplayer/data/repository/DownloadQueueSupport.kt")
        listOf(
            "object OrphanPartCleanupLogic",
            "fun protectedVideoParts(",
            "fun selectOrphans(",
            "fun isManagedVideoPart(",
            "fun encodeKeys(keys: Collection<String>): String",
            "fun decodeKeys(raw: String?): List<String>"
        ).forEach { token ->
            assertTrue("Falta token en DownloadQueueSupport: $token", support.contains(token))
        }
    }

    @Test
    fun `estado de filtros puro y golden de filtros 320dp registrados`() {
        val facets = mainSource("com/auraplayer/util/LibraryFacetFilters.kt")
        listOf(
            "data class LibraryFilterState(",
            "val activeFilterCount: Int",
            "fun selectQuickFilter(index: Int): LibraryFilterState",
            "fun toggleArtist(value: String): LibraryFilterState",
            "fun toggleAlbum(value: String): LibraryFilterState",
            "fun clearFilters(): LibraryFilterState",
            "fun onTabSelected(index: Int): LibraryFilterState",
            "fun filterSongs("
        ).forEach { token ->
            assertTrue("Falta token de LibraryFilterState: $token", facets.contains(token))
        }
        val golden = rootFile("app/src/testDebug/resources/golden/readability_library_filter_sheet_320dp_xlarge.png")
        assertTrue("Falta golden del menú de filtros", golden.isFile && golden.length() > 512L)
        val test = testDebugSource("com/auraplayer/ui/screens/LibraryFilterSheetScreenshotTest.kt")
        listOf(
            "LibraryFilterSheetContent(",
            "readability_library_filter_sheet_320dp_xlarge",
            "ScreenshotGolden.assertMatches(name, bitmap)",
            "w320dp-h900dp-xhdpi",
            "UiTextScale.XLARGE",
            "onOpenFolders",
            "onOpenArtists"
        ).forEach { token ->
            assertTrue("Falta token en test visual de filtros: $token", test.contains(token))
        }
        assertTrue(rootFile("app/src/test/java/com/auraplayer/V7619LibraryFilterStateTest.kt").isFile)
        assertTrue(rootFile("app/src/test/java/com/auraplayer/V7619DownloadVideoTest.kt").isFile)
        assertTrue(rootFile("app/src/test/java/com/auraplayer/V7619LyricsCacheFontTest.kt").isFile)
    }

    @Test
    fun `prueba instrumentada de pestanas y CI con lint instrumentados y benchmark`() {
        val instrumented = rootFile("app/src/androidTest/java/com/auraplayer/ui/screens/LibraryTopTabsInstrumentedTest.kt")
        assertTrue("Falta prueba instrumentada de LibraryTopTabs", instrumented.isFile)
        val text = instrumented.readText()
        listOf(
            "AndroidJUnit4",
            "createAndroidComposeRule<ComponentActivity>",
            "LibraryTopTabs(",
            "assertIsSelected()",
            "assertIsNotSelected()",
            "performClick()",
            "48f * density"
        ).forEach { token ->
            assertTrue("Falta token en prueba instrumentada: $token", text.contains(token))
        }
        val gradle = rootFile("app/build.gradle.kts").readText()
        listOf(
            "androidTestImplementation(platform(libs.androidx.compose.bom))",
            "androidTestImplementation(libs.androidx.ui.test.junit4)",
            "alias(libs.plugins.ktlint)",
            "alias(libs.plugins.detekt)",
            "warningsAsErrors = true",
            "baseline = file(\"lint-baseline.xml\")",
            "baseline = file(\"ktlint-baseline.xml\")",
            "baseline = file(\"detekt-baseline.xml\")"
        ).forEach { token ->
            assertTrue("Falta configuración de calidad en Gradle: $token", gradle.contains(token))
        }
        val lintBaseline = rootFile("app/lint-baseline.xml")
        assertTrue(
            "Debe existir la línea base de Lint para deuda histórica",
            lintBaseline.isFile && lintBaseline.length() > 512L && lintBaseline.readText().contains("type=\"baseline\"")
        )
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        listOf(
            "lintDebug ktlintCheck detekt",
            "connectedDebugAndroidTest",
            ":benchmark:connectedBenchmarkAndroidTest",
            "reactivecircus/android-emulator-runner@v2",
            "Comprobar aceleración KVM",
            "steps.kvm.outputs.available == 'true'",
            "android-lint-reports",
            "instrumented-test-reports",
            "benchmark-reports"
        ).forEach { token ->
            assertTrue("Falta job de calidad en CI: $token", buildApk.contains(token))
        }
        val release = rootFile(".github/workflows/release.yml").readText()
        assertTrue(
            "El release debe ejecutar lint, ktlint y detekt",
            release.contains("lintDebug ktlintCheck detekt")
        )
    }

    @Test
    fun `novedades y version 7_6_19 configuradas`() {
        val gradle = rootFile("app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar a 308", version.code >= 308)
        assertTrue("La versión debe ser 7.6.19 o superior", version.name.compareTo("7.6.19") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Carpetas y Artistas bajo demanda\" to",
            "\"Historial de búsqueda y orden HUD\" to",
            "\"Tamaño de letra por pista y caché de letras\" to",
            "\"Descargas de video más fiables\" to",
            "\"Accesibilidad y movimiento reducido\" to",
            "\"Calidad de compilación y CI\" to",
            "\"Migración a SDK 36 en rama aparte\" to"
        ).forEach { token ->
            assertTrue("Falta novedad 7.6.19: $token", enhancements.contains(token))
        }

        listOf("version.json", "docs/version.json").forEach { rel ->
            val json = rootFile(rel).readText()
            assertTrue("$rel debe anunciar versionCode ${version.code}", json.contains("\"versionCode\": ${version.code}"))
            assertTrue("$rel debe anunciar versionName ${version.name}", json.contains("\"versionName\": \"${version.name}\""))
            assertTrue(
                "$rel debe apuntar al release v${version.name}",
                json.contains("releases/download/v${version.name}/app-release.apk")
            )
        }
    }
}
