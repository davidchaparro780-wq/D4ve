package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.DownloadFormatPlanner
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.LrcRemoteClient
import com.auraplayer.data.repository.LrclibClient
import com.auraplayer.data.repository.LyricsSource
import com.auraplayer.data.repository.QueueStore
import com.auraplayer.data.repository.RemoteLyrics
import com.auraplayer.data.repository.SavedQueueEntry
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.data.repository.UpdateDownloadPolicy
import com.auraplayer.data.repository.UpdateDownloadStats
import com.auraplayer.data.repository.VideoDownloadResumeLogic
import com.auraplayer.util.QueueHudLogic
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.17: videos en cola, selección múltiple, actualizador, letras, UI y benchmarks. */
class V7617ReleaseTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    private fun testDebugSource(rel: String): String =
        File(baseDir(), "app/src/testDebug/java/$rel").readText()

    private fun song(id: Long = 1L, title: String = "Tema", artist: String = "Artista") = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Álbum",
        duration = 200_000L,
        uri = TestUri("test://track/$id")
    )

    private class FailingRemote : LrcRemoteClient {
        var getCalls = 0
        var searchCalls = 0
        override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? {
            getCalls++
            throw IllegalStateException("sin red")
        }

        override suspend fun search(query: String): RemoteLyrics? {
            searchCalls++
            throw IllegalStateException("sin red")
        }
    }

    private class OkRemote(var result: RemoteLyrics?) : LrcRemoteClient {
        var lastQuery = ""
        override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? = result
        override suspend fun search(query: String): RemoteLyrics? {
            lastQuery = query
            return result
        }
    }

    @Test
    fun `videos tienen archivos parciales deterministas y claves de cola`() {
        val first = VideoDownloadResumeLogic.partialFileName("vid_yt abc/123", "mp4")
        val second = VideoDownloadResumeLogic.partialFileName("vid_yt abc/123", "mp4")
        assertEquals(first, second)
        assertTrue(first.startsWith("dave_video_"))
        assertTrue(first.endsWith("_mp4.part"))
        assertFalse(first.contains(" "))
        assertFalse(first.contains("/"))
        assertEquals("dave_video_video_main.part", VideoDownloadResumeLogic.partialFileName("", ""))
        assertEquals("dave_video_video_main.part", VideoDownloadResumeLogic.partialFileName("   ", "main"))

        val states = linkedMapOf<String, DownloadStatus>(
            "audio" to DownloadStatus.Downloading(10),
            "vid_v1" to DownloadStatus.Downloading(30),
            "vid_v2" to DownloadStatus.Paused(40),
            "done" to DownloadStatus.Completed
        )
        assertEquals(listOf("audio", "vid_v1"), DownloadQueueLogic.pausableKeys(states))
        assertEquals(listOf("vid_v2"), DownloadQueueLogic.resumableKeys(states))
        assertEquals("vid_v1", DownloadQueueLogic.videoKeyForTrack(track("v1")))
        assertEquals("vid_v1", DownloadQueueLogic.videoKeyForTrack(track("vid_v1")))

        val engine = mainSource("com/auraplayer/data/repository/DownloadEngine.kt")
        listOf(
            "DownloadQueueLogic.videoKeyForTrack(track)",
            "activeJobs.containsKey(downloadId)",
            "runVideoDownload(track, downloadId, onComplete, onError)",
            "VideoDownloadResumeLogic.partialFileName(downloadId, \"mp4\")",
            "VideoDownloadResumeLogic.partialFileName(downloadId, \"v\")",
            "HttpRangeResumeLogic.rangeHeader(existingOffset)",
            "catch (control: DownloadControlException)",
            "DownloadStatus.Paused(control.progress.coerceIn(0, 99), \"Descarga de video en pausa\")",
            "engineScope.launch { downloadVideo(track = track) }"
        ).forEach { token ->
            assertTrue("Falta token de video en DownloadEngine: $token", engine.contains(token))
        }
    }

    private fun track(id: String) = com.auraplayer.data.model.OnlineTrack(
        id = id,
        title = "Video",
        artist = "Artista",
        album = "Álbum",
        durationSec = 200,
        audioUrl = "https://example.com/$id.mp4",
        coverUrl = ""
    )

    @Test
    fun `cola del reproductor soporta seleccion multiple borrado y deshacer`() {
        assertEquals(setOf(1), QueueHudLogic.toggleSelection(emptySet(), 1, 4))
        assertEquals(emptySet<Int>(), QueueHudLogic.toggleSelection(setOf(1), 1, 4))
        assertEquals(setOf(1), QueueHudLogic.toggleSelection(setOf(1), 9, 4))
        assertEquals(setOf(0, 1, 2), QueueHudLogic.toggleAllSelected(setOf(1), 3))
        assertEquals(emptySet<Int>(), QueueHudLogic.toggleAllSelected(setOf(0, 1, 2), 3))

        val list = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("a", "d"), QueueHudLogic.removeIndices(list, setOf(1, 2, 4)))
        assertEquals(list, QueueHudLogic.removeIndices(list, emptySet()))
        assertEquals(0, QueueHudLogic.adjustedCurrentIndex(0, setOf(1, 2), 3))
        assertEquals(1, QueueHudLogic.adjustedCurrentIndex(2, setOf(0), 4))
        assertEquals(1, QueueHudLogic.adjustedCurrentIndex(4, setOf(1, 2, 4), 2))
        assertEquals(-1, QueueHudLogic.adjustedCurrentIndex(0, setOf(0), 0))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "fun QueueSelectionBar(",
            "queueSelectionMode",
            "queueSelectedIndices",
            "QueueHudLogic.toggleSelection(",
            "QueueHudLogic.toggleAllSelected(",
            "QueueHudLogic.removeIndices(",
            "captureQueueUndo()",
            "queueUndoMessage",
            "ELIMINAR (\$selectedCount)",
            "Seleccionada para eliminar"
        ).forEach { token ->
            assertTrue("Falta token de selección múltiple en PlayerScreen: $token", player.contains(token))
        }
    }

    @Test
    fun `queue store persiste cola posicion modo y entradas entre instancias`() {
        val root = Files.createTempDirectory("dave-queue-store").toFile()
        try {
            val prefs = InMemorySharedPreferences()
            val ctx = TempTestContext(root, prefs)
            val entries = listOf(
                SavedQueueEntry(1L, "content://song/1", "Uno", "Artista", "Álbum", "content://art/1", 180_000L),
                SavedQueueEntry(-5L, "https://stream/2", "Dos", "Otro", "", null, 210_000L)
            )
            QueueStore(ctx).save(
                entries = entries,
                currentIndex = 1,
                positionMs = 42_000L,
                isPlaying = true,
                shuffleEnabled = true,
                repeatMode = 2
            )

            val restored = QueueStore(TempTestContext(root, prefs)).load()
            assertEquals(entries, restored?.entries)
            assertEquals(1, restored?.currentIndex)
            assertEquals(42_000L, restored?.positionMs)
            assertEquals(true, restored?.wasPlaying)
            assertEquals(true, restored?.shuffleEnabled)
            assertEquals(2, restored?.repeatMode)

            QueueStore(ctx).save(emptyList(), 0, 0L, false)
            assertNull(QueueStore(ctx).load())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `actualizador muestra velocidad eta y respeta solo wifi`() {
        assertEquals("", DownloadFormatPlanner.formatEta(100L, 0L))
        assertEquals("", DownloadFormatPlanner.formatEta(0L, 1000L))
        assertEquals("1s", DownloadFormatPlanner.formatEta(1000L, 1000L))
        assertEquals("2s", DownloadFormatPlanner.formatEta(1001L, 1000L))
        assertEquals("45s", DownloadFormatPlanner.formatEta(45_000L, 1000L))
        assertEquals("2m 5s", DownloadFormatPlanner.formatEta(125_000L, 1000L))
        assertEquals("1h 0m", DownloadFormatPlanner.formatEta(3_600_000L, 1000L))

        val stats = UpdateDownloadStats(downloadedBytes = 500L, totalBytes = 1500L, speedBytesPerSec = 500L)
        assertEquals(33, stats.progress)
        assertEquals(DownloadFormatPlanner.formatSpeed(500L), stats.speedText())
        assertEquals("2s", stats.etaText())
        assertTrue(stats.speedText().isNotBlank())

        assertTrue(UpdateDownloadPolicy.isWifiOnlyBlocked(wifiOnly = true, onWifi = false))
        assertFalse(UpdateDownloadPolicy.isWifiOnlyBlocked(wifiOnly = true, onWifi = true))
        assertFalse(UpdateDownloadPolicy.isWifiOnlyBlocked(wifiOnly = false, onWifi = false))
        assertTrue(UpdateDownloadPolicy.blockedMessage().contains("Wi-Fi"))

        val manager = mainSource("com/auraplayer/data/repository/UpdateManager.kt")
        listOf("onStats: (UpdateDownloadStats) -> Unit", "speedMeter.onBytes(totalDownloaded, nowMs)", "onStats(stats)").forEach {
            assertTrue("Falta estadísticas en UpdateManager: $it", manager.contains(it))
        }
        val dialog = mainSource("com/auraplayer/ui/components/UpdateAvailableDialog.kt")
        listOf(
            "Descargar solo por Wi-Fi",
            "UpdateDownloadPolicy.isWifiOnlyBlocked",
            "s.speedText()",
            "s.etaText()",
            "liveRegion = LiveRegionMode.Polite",
            "settings.updateUpdateWifiOnly",
            "El archivo parcial se conserva para reanudarla"
        ).forEach { assertTrue("Falta token en UpdateAvailableDialog: $it", dialog.contains(it)) }
        val settings = mainSource("com/auraplayer/data/repository/SettingsManager.kt")
        assertTrue(settings.contains("var updateWifiOnly"))
        assertTrue(settings.contains("fun updateUpdateWifiOnly"))
        assertTrue(mainSource("com/auraplayer/ui/screens/SettingsScreen.kt").contains("Actualizaciones solo con Wi-Fi"))
        assertTrue(mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt").contains("DownloadFormatPlanner.formatEta("))
    }

    @Test
    fun `limpieza de letras ignora calificadores y conserva titulos reales`() {
        val clean = { raw: String -> LrclibClient.cleanText(raw) }
        assertEquals("Tema", clean("Tema (Remix)"))
        assertEquals("Tema", clean("Tema [Lyrics]"))
        assertEquals("Tema", clean("Tema (En Vivo)"))
        assertEquals("Tema", clean("Tema ft. Artista"))
        assertEquals("Tema", clean("Tema feat. Artista"))
        assertEquals("Tema", clean("Tema featuring Artista"))
        assertEquals("Tema", clean("Tema - Remastered 2011"))
        assertEquals("Tema", clean("Tema - 2011 Remaster"))
        assertEquals("Tema", clean("Tema - Live at Wembley"))
        assertEquals("Tema", clean("Tema - En Vivo"))
        assertEquals("Tema", clean("Tema - Official Audio"))
        assertEquals("Tema", clean("Tema - Official Video"))
        assertEquals("Tema", clean("Tema - Video Oficial"))
        assertEquals("Tema", clean("Tema - Lyrics"))
        assertEquals("Tema", clean("Tema - Versión Acústica"))
        assertEquals("Tema", clean("Tema Official Video"))
        assertEquals("Tema", clean("Tema Remastered 2011"))
        assertEquals("Artista", clean("Artista feat. Otro"))
        assertEquals("A-B", clean("A-B"))
        assertEquals("La Luna", clean("  La   Luna  "))
        assertEquals("", clean("   "))
        assertEquals("Tema - Parte 2", clean("Tema - Parte 2"))
    }

    @Test
    fun `busqueda manual rescata letras en cache sin conexion`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-offline").toFile()
        try {
            val cache = File(root, "synced_lyrics")
            val ok = OkRemote(RemoteLyrics(syncedLyrics = "[00:01.00]Línea manual"))
            val writer = SyncedLyricsManager(
                context = TempTestContext(root),
                cacheDir = cache,
                remoteClient = ok,
                prefs = InMemorySharedPreferences()
            )
            val found = writer.searchLyricsDocument("Artista", "Tema (Live)")
            assertEquals(LyricsSource.MANUAL, found.source)
            assertEquals("Línea manual", found.lines.single().text)
            assertTrue(ok.lastQuery.contains("Tema"))
            assertFalse(ok.lastQuery.contains("Live"))
            // La UI guarda el resultado manual asociado a la pista actual.
            writer.cacheManualDocument(song(title = "Tema", artist = "Artista"), found)

            // Nueva instancia con red caída: la búsqueda manual rescata la copia local.
            val failing = FailingRemote()
            val reader = SyncedLyricsManager(
                context = TempTestContext(root),
                cacheDir = cache,
                remoteClient = failing,
                prefs = InMemorySharedPreferences()
            )
            val offline = reader.searchLyricsDocument("Artista", "Tema")
            assertEquals("Línea manual", offline.lines.single().text)
            assertEquals(1, failing.searchCalls)
            assertTrue(reader.searchLyricsDocument("Artista", "Otra").isEmpty)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `ui accesible chips hud descargas adaptables y dialogos semanticos`() {
        val discover = mainSource("com/auraplayer/ui/screens/DiscoverScreen.kt")
        assertTrue(discover.contains("HudChip("))
        assertTrue(discover.contains("contentDescription = \"Buscar de nuevo: \$q\""))
        assertTrue(discover.contains("contentDescription = \"Género \$label\""))
        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        listOf(
            "internal fun DownloadRow(",
            "FlowRow(",
            "this.selected = selected",
            "stateDescription = if (selected) \"Pestaña seleccionada\"",
            "restan \$it",
            "liveRegion = LiveRegionMode.Polite"
        ).forEach { assertTrue("Falta token de accesibilidad en descargas: $it", downloads.contains(it)) }
        val lyrics = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        assertTrue(lyrics.contains("modifier = Modifier.semantics { heading() }"))
        val screenshots = testDebugSource("com/auraplayer/ui/screens/DownloadRowScreenshotTest.kt")
        listOf(
            "DownloadRow",
            "QueueSelectionBar",
            "readability_download_row_320dp_xlarge",
            "readability_queue_selection_320dp_xlarge"
        ).forEach {
            assertTrue("Falta cobertura visual: $it", screenshots.contains(it))
        }
    }

    @Test
    fun `prueba instrumentada y benchmark de biblioteca y cola presentes`() {
        val instrumented = File(baseDir(), "app/src/androidTest/java/com/auraplayer/VersionInstrumentedTest.kt")
        assertTrue("Falta prueba instrumentada", instrumented.isFile)
        val text = instrumented.readText()
        listOf(
            "AndroidJUnit4",
            "InstrumentationRegistry",
            "BuildConfig.VERSION_NAME",
            "targetContext",
            "context.packageName"
        ).forEach {
            assertTrue("Falta token instrumentado: $it", text.contains(it))
        }
        val benchmark = File(baseDir(), "benchmark/src/main/java/com/auraplayer/benchmark/HubBenchmarks.kt").readText()
        listOf("libraryScrollFrameTiming", "queueScrollFrameTiming", "FrameTimingMetric", "By.desc(\"Biblioteca\")").forEach {
            assertTrue("Falta benchmark: $it", benchmark.contains(it))
        }
        val gradle = File(baseDir(), "app/build.gradle.kts").readText()
        assertTrue(gradle.contains("androidTestImplementation"))
        assertTrue(gradle.contains("testInstrumentationRunner"))
    }

    @Test
    fun `novedades 7_6_17 configuradas`() {
        val gradle = File(baseDir(), "app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar", version.code >= 306)
        assertTrue("La versión debe ser 7.6.17 o superior", version.name.compareTo("7.6.17") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "Videos en cola con pausa y reanudación",
            "Cola del reproductor con selección múltiple",
            "Actualizador con velocidad ETA y Wi-Fi",
            "Letras más precisas y offline",
            "Chips HUD y filas adaptables",
            "Pruebas instrumentadas y benchmark",
            "Rendimiento de descargas y biblioteca",
            "Progreso visible en descargas",
            "Diálogos con semántica y región viva",
            "Dependencias y SDK evaluados"
        ).forEach { title ->
            assertTrue("Falta novedad 7.6.17: $title", enhancements.contains("\"$title\" to"))
        }
    }
}
