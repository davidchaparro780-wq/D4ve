package com.auraplayer

import com.auraplayer.data.repository.DownloadStorageGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.15: actualizador guiado, espacio en descargas, errores unificados, gestos y CI. */
class V7615ExperienceTest {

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
    fun `actualizador guiado explica permiso y permite reintentar`() {
        val manager = mainSource("com/auraplayer/data/repository/UpdateManager.kt")
        listOf(
            "fun canInstallPackages(): Boolean",
            "fun openInstallPermissionSettings(): Boolean",
            "Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES",
            "canInstallPackages()"
        ).forEach { token ->
            assertTrue("Falta token de permiso en UpdateManager: $token", manager.contains(token))
        }

        val dialog = mainSource("com/auraplayer/ui/components/UpdateAvailableDialog.kt")
        listOf(
            "updateManager.canInstallPackages()",
            "updateManager.openInstallPermissionSettings()",
            "Lifecycle.Event.ON_RESUME",
            "\"Abrir ajustes de permiso\"",
            "Permitir desde esta fuente",
            "\"Reintentar\"",
            "updateInfo.changelog",
            "updateInfo.sha256"
        ).forEach { token ->
            assertTrue("Falta token de actualizador guiado: $token", dialog.contains(token))
        }
    }

    @Test
    fun `aviso previo de poco espacio en descargas`() {
        assertTrue(DownloadStorageGuard.isLowSpace(120L * 1024L * 1024L))
        assertFalse(DownloadStorageGuard.isLowSpace(600L * 1024L * 1024L))
        assertFalse(DownloadStorageGuard.isLowSpace(300L * 1024L * 1024L))
        assertFalse(DownloadStorageGuard.isLowSpace(-1L))
        assertTrue(DownloadStorageGuard.warningMessage(153L * 1024L * 1024L).contains("153 MB"))
        assertTrue(DownloadStorageGuard.warningMessage(153L * 1024L * 1024L).contains("libres"))
        assertTrue(DownloadStorageGuard.warningMessage(-1L).contains("No se pudo comprobar"))

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        listOf(
            "DownloadStorageGuard.isLowSpace(freeSpaceBytes)",
            "DownloadStorageGuard.warningMessage(freeSpaceBytes)",
            "POCO ESPACIO LIBRE",
            "HudNotice("
        ).forEach { token ->
            assertTrue("Falta token de aviso de espacio: $token", downloads.contains(token))
        }

        val engine = mainSource("com/auraplayer/data/repository/DownloadEngine.kt")
        listOf(
            "processPendingQueue",
            "persistPendingQueue",
            "HttpRangeResumeLogic.rangeHeader",
            "DownloadSmartRules.retryDelayMs",
            "DownloadSmartRules.shouldAutoRetry"
        ).forEach { token ->
            assertTrue("Falta token de descargas robustas: $token", engine.contains(token))
        }
    }

    @Test
    fun `errores unificados con hudnotice y region viva`() {
        val hud = mainSource("com/auraplayer/ui/components/HudPrimitives.kt")
        listOf(
            "fun HudNotice(",
            "liveRegion = LiveRegionMode.Polite",
            "heading()",
            "HudActionButton("
        ).forEach { token ->
            assertTrue("Falta token en HudPrimitives: $token", hud.contains(token))
        }

        val discover = mainSource("com/auraplayer/ui/screens/DiscoverScreen.kt")
        listOf(
            "com.auraplayer.ui.components.HudNotice(",
            "actionLabel = \"REINTENTAR\"",
            "onAction = { runSearch() }"
        ).forEach { token ->
            assertTrue("Falta token de error en DiscoverScreen: $token", discover.contains(token))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "com.auraplayer.ui.components.HudNotice(",
            "title = \"LETRAS NO DISPONIBLES\"",
            "actionLabel = \"Reintentar búsqueda\"",
            "secondaryLabel = \"Buscar letra\"",
            "lyricsViewModel.reload()",
            "localUi.showSyncedLyricsDialog = true"
        ).forEach { token ->
            assertTrue("Falta token de error en PlayerScreen: $token", player.contains(token))
        }
    }

    @Test
    fun `gestos del reproductor configurables desde ajustes`() {
        val manager = mainSource("com/auraplayer/data/repository/SettingsManager.kt")
        listOf(
            "var playerGesturesEnabled by mutableStateOf(prefs.getBoolean(KEY_PLAYER_GESTURES, true))",
            "fun updatePlayerGesturesEnabled(enabled: Boolean)",
            "KEY_PLAYER_GESTURES = \"player_gestures_enabled\""
        ).forEach { token ->
            assertTrue("Falta token de gestos en SettingsManager: $token", manager.contains(token))
        }

        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        listOf(
            "\"Gestos del reproductor\"",
            "checked = settings.playerGesturesEnabled",
            "settings.updatePlayerGesturesEnabled(it)"
        ).forEach { token ->
            assertTrue("Falta token de gestos en SettingsScreen: $token", settings.contains(token))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "val playerGesturesEnabled = deathNoteSettings.playerGesturesEnabled",
            ".pointerInput(localUi.isPocketLocked, playerGesturesEnabled)",
            "localUi.isPocketLocked || !playerGesturesEnabled",
            ".pointerInput(localUi.isPocketLocked, playerCenterMode, playerGesturesEnabled)"
        ).forEach { token ->
            assertTrue("Falta token de gestos en PlayerScreen: $token", player.contains(token))
        }
        assertTrue(
            "Los cinco gestos deben respetar el interruptor",
            Regex("pointerInput\\(localUi\\.isPocketLocked[^)]*playerGesturesEnabled\\)").findAll(player).count() >= 5
        )
    }

    @Test
    fun `workflows usan actions actualizadas sin node 20 obsoleto`() {
        val workflows = File(baseDir(), ".github/workflows").listFiles()
            ?.filter { it.extension == "yml" }
            ?.associate { it.name to it.readText() }
            .orEmpty()
        assertTrue("Faltan workflows", workflows.isNotEmpty())

        val release = workflows.getValue("release.yml")
        val buildApk = workflows.getValue("build-apk.yml")
        val buildRelease = workflows.getValue("build-release-apk.yml")
        listOf(
            "actions/checkout@v7",
            "actions/setup-java@v6",
            "gradle/actions/setup-gradle@v6"
        ).forEach { token ->
            assertTrue("Falta $token en release.yml", release.contains(token))
            assertTrue("Falta $token en build-apk.yml", buildApk.contains(token))
            assertTrue("Falta $token en build-release-apk.yml", buildRelease.contains(token))
        }
        assertTrue(release.contains("actions/upload-artifact@v7"))
        assertTrue(buildApk.contains("actions/upload-artifact@v7"))

        workflows.values.forEach { text ->
            listOf(
                "actions/checkout@v4",
                "actions/setup-java@v5",
                "gradle/actions/setup-gradle@v4",
                "actions/upload-artifact@v4"
            ).forEach { old ->
                assertFalse("Workflow aún usa $old", text.contains(old))
            }
        }
    }

    @Test
    fun `cache de caratulas y busqueda con historial siguen configurados`() {
        val app = mainSource("com/auraplayer/DaVEApplication.kt")
        listOf(
            "maxSizePercent(0.20)",
            "maxSizeBytes(60L * 1024L * 1024L)",
            "respectCacheHeaders(false)",
            "AudioArtworkFetcher.Factory"
        ).forEach { token ->
            assertTrue("Falta configuración de caché de carátulas: $token", app.contains(token))
        }

        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "SearchHistoryManager.getInstance(context)",
            "searchHistoryManager.historyList",
            "searchHistoryManager.addQuery",
            "searchHistoryManager.removeQuery",
            "searchHistoryManager.clear()",
            "SearchHistoryLogic.merge"
        ).forEach { token ->
            val source = if (token.contains("SearchHistoryLogic")) {
                mainSource("com/auraplayer/data/repository/SearchHistoryManager.kt")
            } else {
                music
            }
            assertTrue("Falta token de historial de búsqueda: $token", source.contains(token))
        }
    }

    @Test
    fun `novedades 7_6_15 configuradas y golden de HudNotice presente`() {
        val gradle = rootFile("app/build.gradle.kts").readText()
        TestVersion.assertConfigured(gradle)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Filtros de artista sin nombres\" to",
            "\"Actualizador guiado\" to",
            "\"Aviso de poco espacio en descargas\" to",
            "\"Errores unificados con HudNotice\" to",
            "\"Gestos del reproductor configurables\" to",
            "\"Dependencias de CI actualizadas\" to"
        ).forEach { token ->
            assertTrue("Falta novedad 7.6.15: $token", enhancements.contains(token))
        }

        val golden = File(baseDir(), "app/src/testDebug/resources/golden/readability_hud_notice_320dp_xlarge.png")
        assertTrue("Falta golden de HudNotice", golden.isFile && golden.length() > 512L)
        val primitivesTest = testDebugSource("com/auraplayer/ui/components/HudPrimitivesTest.kt")
        assertTrue(primitivesTest.contains("readability_hud_notice_320dp_xlarge"))
        assertTrue(primitivesTest.contains("hud_notice_actions_and_live_region_screenshot"))
    }
}
