package com.auraplayer

import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.16: cola en bloque, actualizador cancelable, estados vacíos y avisos limpios. */
class V7616PolishTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    @Test
    fun `cola de descargas permite pausar y reanudar en bloque`() {
        val states = linkedMapOf<String, DownloadStatus>(
            "a" to DownloadStatus.Downloading(10),
            "b" to DownloadStatus.Paused(20),
            "vid_v1" to DownloadStatus.Downloading(5),
            "c" to DownloadStatus.Tagging,
            "d" to DownloadStatus.Completed,
            "e" to DownloadStatus.Error("x"),
            "vid_v2" to DownloadStatus.Paused(10)
        )
        // Desde 7.6.17 los videos también forman parte de la cola en bloque.
        assertEquals(listOf("a", "vid_v1", "c"), DownloadQueueLogic.pausableKeys(states))
        assertEquals(listOf("b", "vid_v2"), DownloadQueueLogic.resumableKeys(states))
        assertTrue(DownloadQueueLogic.pausableKeys(emptyMap()).isEmpty())
        assertTrue(DownloadQueueLogic.resumableKeys(emptyMap()).isEmpty())

        val engine = mainSource("com/auraplayer/data/repository/DownloadEngine.kt")
        listOf(
            "fun pauseAllActive(): Int",
            "DownloadQueueLogic.pausableKeys(_downloadStates.value)",
            "fun resumeAllPaused(): Int",
            "DownloadQueueLogic.resumableKeys(_downloadStates.value)",
            "if (resumeDownload(track)) resumed++"
        ).forEach { token ->
            assertTrue("Falta token de cola en bloque en DownloadEngine: $token", engine.contains(token))
        }

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        listOf(
            "PAUSAR TODO (${'$'}{pausableKeys.size})",
            "REANUDAR TODO (${'$'}{resumableKeys.size})",
            "downloadEngine.pauseAllActive()",
            "downloadEngine.resumeAllPaused()",
            "LIBRE: ${'$'}{formatBytes(freeSpaceBytes)}",
            "HudActionButton("
        ).forEach { token ->
            assertTrue("Falta token de cola en bloque en DownloadsScreen: $token", downloads.contains(token))
        }
    }

    @Test
    fun `actualizador permite cancelar descarga y conserva el parcial`() {
        val dialog = mainSource("com/auraplayer/ui/components/UpdateAvailableDialog.kt")
        listOf(
            "var downloadJob by remember(updateInfo) { mutableStateOf<Job?>(null) }",
            "\"Cancelar descarga\"",
            "downloadJob?.cancel()",
            "downloadJob = null",
            "catch (_: CancellationException)",
            "El archivo parcial se conserva para reanudarla"
        ).forEach { token ->
            assertTrue("Falta token de cancelación en UpdateAvailableDialog: $token", dialog.contains(token))
        }
        val manager = mainSource("com/auraplayer/data/repository/UpdateManager.kt")
        listOf(
            "// Se conserva el .tmp parcial para reanudar en el próximo intento.",
            "val resumedFromPartial = tempFile.exists() && tempFile.length() > 0L"
        ).forEach { token ->
            assertTrue("Falta token de reanudación en UpdateManager: $token", manager.contains(token))
        }
    }

    @Test
    fun `estados vacios y avisos usan primitivas hud consistentes`() {
        val discover = mainSource("com/auraplayer/ui/screens/DiscoverScreen.kt")
        listOf(
            "com.auraplayer.ui.components.HudEmptyState(",
            "title = DeathNoteLogic.EMPTY_STATE_TEXT",
            "icon = Icons.Default.Headphones",
            "actionLabel = \"REINTENTAR\"",
            "onAction = { runSearch() }",
            "Prueba con otro nombre, artista o pega un enlace de YouTube/Spotify arriba."
        ).forEach { token ->
            assertTrue("Falta token de estado vacío en DiscoverScreen: $token", discover.contains(token))
        }

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        listOf(
            "title = \"LIMPIEZA AUTOMÁTICA DE BIBLIOTECA\"",
            "message = cleanupNotice?.summaryText().orEmpty()",
            "icon = Icons.Default.CleaningServices",
            "onAction = { downloadEngine.dismissOfflineCleanupNotice() }"
        ).forEach { token ->
            assertTrue("Falta token de HudNotice de limpieza: $token", downloads.contains(token))
        }
        assertFalse(
            "La limpieza automática ya no debe usar el panel manual antiguo",
            downloads.contains("SmallAction(\"ENTENDIDO\", DeathNoteColors.ColdTeal)")
        )
    }

    @Test
    fun `reproductor sin condicion redundante en bucle a-b`() {
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(player.contains("if (isAbActive && dispA != null && dispB != null) {"))
        assertFalse(player.contains("val isLoopOn = isAbActive && dispA != null && dispB != null"))
    }

    @Test
    fun `novedades 7_6_16 configuradas`() {
        val gradle = File(baseDir(), "app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar", version.code >= 305)
        assertTrue("La versión debe ser 7.6.16 o superior", version.name.compareTo("7.6.16") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Cola de descargas en bloque\" to",
            "\"Actualizador cancelable\" to",
            "\"Estados vacíos consistentes\" to",
            "\"Avisos de compilación limpios\" to"
        ).forEach { token ->
            assertTrue("Falta novedad 7.6.16: $token", enhancements.contains(token))
        }
    }
}
