package com.auraplayer

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas estructurales de la tanda UI 7.5.1. */
class V751UiFeaturesTest {

    private fun mainFile(relative: String): File {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$relative")
        return if (direct.exists()) direct else File(base, "src/main/java/$relative")
    }

    private fun assertContainsAll(label: String, source: String, tokens: List<String>) {
        tokens.forEach { token ->
            assertTrue("Falta '$token' en $label", source.contains(token))
        }
    }

    @Test
    fun `reproductor incluye modos deslizables y cola con pestanas y deshacer`() {
        val source = mainFile("com/auraplayer/ui/screens/PlayerScreen.kt").readText()
        assertContainsAll(
            "PlayerScreen",
            source,
            listOf(
                "private enum class PlayerCenterMode",
                "ART(\"Portada\")",
                "LYRICS(\"Letras\")",
                "VISUALIZER(\"Visualizador\")",
                "fun selectCenterMode(mode: PlayerCenterMode)",
                "lastVisualizerSkin",
                "detectHorizontalDragGestures",
                "Vistas del reproductor",
                "QueueUndoSnapshot",
                "queueTab",
                "\"Historial\"",
                "Cola vaciada",
                "DESHACER",
                "onPlayHistorySong",
                "queueTab = tabIndex",
                "getRecentlyPlayedIds()"
            )
        )
        // cycleVisualizerSkin debe salir del modo letras
        val cycleIdx = source.indexOf("fun cycleVisualizerSkin()")
        assertTrue(cycleIdx > 0)
        assertTrue(source.substring(cycleIdx, cycleIdx + 220).contains("showLyricsView = false"))
    }

    @Test
    fun `mini reproductor tiene asa arrastrable y desplazamiento vertical`() {
        val source = mainFile("com/auraplayer/ui/components/MiniPlayer.kt").readText()
        assertContainsAll(
            "MiniPlayer",
            source,
            listOf(
                "val dragOffsetY = remember { Animatable(0f) }",
                "Asa de arrastre",
                "dragOffsetY.snapTo(targetY)",
                "Toca o desliza hacia arriba"
            )
        )
    }

    @Test
    fun `busqueda global y triggers estan conectados en toda la app`() {
        val overlay = mainFile("com/auraplayer/ui/components/GlobalSearchOverlay.kt").readText()
        assertContainsAll(
            "GlobalSearchOverlay",
            overlay,
            listOf(
                "fun GlobalSearchOverlay(",
                "val filters = listOf(\"Todo\", \"Canciones\", \"Artistas\", \"Álbumes\", \"Listas\")",
                "BÚSQUEDAS RECIENTES",
                "GlobalSearchLogic.filterSongs",
                "GlobalSearchLogic.filterArtists",
                "GlobalSearchLogic.filterAlbums",
                "ACCESOS RÁPIDOS",
                "Buscar «"
            )
        )

        val music = mainFile("com/auraplayer/ui/screens/MusicScreen.kt").readText()
        assertContainsAll(
            "MusicScreen",
            music,
            listOf(
                "onOpenGlobalSearch",
                "pendingArtistRequest",
                "pendingAlbumRequest",
                "pendingPlaylistRequest",
                "TOP CANCIONES",
                "TAMBIÉN EN TU BIBLIOTECA",
                "TODAS LAS CANCIONES",
                "getAllPlayCounts()",
                "ArtistStatChip"
            )
        )

        val main = mainFile("com/auraplayer/MainActivity.kt").readText()
        assertContainsAll(
            "MainActivity",
            main,
            listOf(
                "var showGlobalSearch by remember",
                "GlobalSearchOverlay(",
                "onOpenGlobalSearch = { showGlobalSearch = true }",
                "pendingArtistRequest = pendingArtistRequest",
                "librarySongs = songs",
                "onPlayHistorySong = { song ->"
            )
        )

        val discover = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        val video = mainFile("com/auraplayer/ui/screens/VideoScreen.kt").readText()
        val eq = mainFile("com/auraplayer/ui/screens/EqualizerScreen.kt").readText()
        val rail = mainFile("com/auraplayer/ui/components/AdaptiveNavRail.kt").readText()
        listOf(
            "DiscoverScreen" to discover,
            "VideoScreen" to video,
            "EqualizerScreen" to eq,
            "AdaptiveNavRail" to rail
        ).forEach { (name, source) ->
            assertTrue("$name debe exponer onOpenGlobalSearch", source.contains("onOpenGlobalSearch"))
            assertTrue("$name debe etiquetar la búsqueda global", source.contains("Búsqueda global"))
        }
    }

    @Test
    fun `novedades y version 7_5_1 configuradas`() {
        val gradle = File(System.getProperty("user.dir") ?: ".", "app/build.gradle.kts").let { direct ->
            if (direct.exists()) direct else File(System.getProperty("user.dir") ?: ".", "build.gradle.kts")
        }.readText()
        assertTrue(gradle.contains("versionCode = 277"))
        assertTrue(gradle.contains("versionName = \"7.5.1\""))
        val enhancements = mainFile("com/auraplayer/util/AppEnhancements.kt").readText()
        assertContainsAll(
            "WhatsNew",
            enhancements,
            listOf(
                "\"Búsqueda global\" to",
                "\"Reproductor deslizable\" to",
                "\"Cola con pestañas\" to",
                "\"Página de artista completa\" to",
                "\"Mini-reproductor arrastrable\" to"
            )
        )
    }
}
