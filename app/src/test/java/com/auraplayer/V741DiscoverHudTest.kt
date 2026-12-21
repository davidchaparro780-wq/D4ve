package com.auraplayer

import com.auraplayer.ui.screens.DiscoverHudLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pruebas v7.4.1: limpieza HUD Death Note de Discover/Explorar y placeholder del MiniPlayer.
 */
class V741DiscoverHudTest {

    private fun mainFile(relative: String): File =
        sequenceOf(File("app/src/main/java/$relative"), File("src/main/java/$relative"))
            .firstOrNull { it.isFile }
            ?: error("No se encontró $relative")

    @Test
    fun `genre filters are clean HUD labels without emojis and keep all keys`() {
        val keys = DiscoverHudLogic.GENRE_LABELS.map { it.first }
        assertEquals(
            listOf("TikTok", "Trending", "Pop", "Rock", "Electronic", "Lofi", "HipHop", "Jazz", "Acoustic"),
            keys
        )
        DiscoverHudLogic.GENRE_LABELS.forEach { (_, label) ->
            assertTrue("Etiqueta vacía", label.isNotBlank())
            assertTrue("La etiqueta conserva emoji: $label", label.none { it.code > 0x1F000 })
            assertEquals(label.uppercase(), label)
        }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `source filters keep required order without duplicate soulseek label`() {
        val keys = DiscoverHudLogic.SOURCE_KEYS
        assertEquals(
            listOf("Todas", "YouTube", "Audius", "Archive", "Jamendo", "Deezer", "ccMixter", "Soulseek", "Local"),
            keys
        )
        assertTrue(keys.containsAll(listOf("YouTube", "Audius", "Archive", "Jamendo", "ccMixter", "Soulseek", "Local")))
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `summary card labels and results title are deterministic`() {
        assertEquals(DiscoverHudLogic.SUMMARY_TITLE, "CUADERNO // KIRA VS L")
        assertEquals("5 REGLAS · PARTIDA ACTIVA", DiscoverHudLogic.summarySubtitle(false, 5, true))
        assertEquals("5 REGLAS · SIN HISTORIAL", DiscoverHudLogic.summarySubtitle(false, 5, false))
        assertEquals("REGLAS Y PARTIDA ABIERTAS", DiscoverHudLogic.summarySubtitle(true, 5, true))
        assertEquals("0 REGLAS · SIN HISTORIAL", DiscoverHudLogic.summarySubtitle(false, -3, false))
        assertEquals("ABRIR ▾", DiscoverHudLogic.summaryToggleLabel(false))
        assertEquals("OCULTAR ▴", DiscoverHudLogic.summaryToggleLabel(true))
        assertEquals("RESULTADOS // BÚSQUEDA", DiscoverHudLogic.resultsTitle(true, "Pop"))
        assertEquals("TENDENCIAS // TRENDING", DiscoverHudLogic.resultsTitle(false, ""))
        assertEquals("TENDENCIAS // ROCK", DiscoverHudLogic.resultsTitle(false, "rock"))
        assertEquals("DESCARGAR TODO", DiscoverHudLogic.downloadButtonLabel())
    }

    @Test
    fun `mini player artwork uri fallback logic`() {
        assertFalse(DiscoverHudLogic.miniArtworkHasUsableUri(null))
        assertFalse(DiscoverHudLogic.miniArtworkHasUsableUri(""))
        assertFalse(DiscoverHudLogic.miniArtworkHasUsableUri("   "))
        assertFalse(DiscoverHudLogic.miniArtworkHasUsableUri("null"))
        assertFalse(DiscoverHudLogic.miniArtworkHasUsableUri("NULL"))
        assertTrue(DiscoverHudLogic.miniArtworkHasUsableUri("content://media/external/audio/albumart/1"))
        assertTrue(DiscoverHudLogic.miniArtworkHasUsableUri("file:///storage/emulated/0/cover.jpg"))
        assertTrue(DiscoverHudLogic.miniArtworkHasUsableUri("https://example.com/cover.jpg"))
    }

    @Test
    fun `discover screen enforces Death Note HUD palette and removes neon gradients`() {
        val source = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        val hexColors = Regex("0xFF[0-9A-Fa-f]{6}").findAll(source).map { it.value }.toList()
        assertTrue("DiscoverScreen aún contiene colores hex hardcodeados/neón: $hexColors", hexColors.isEmpty())
        val forbiddenSnippets = listOf(
            "StellarConstellationBanner",
            "MysteriousAtmosphereLayer",
            "Soulseek · Cola y chat",
            "Soulseek · Chat",
            "Brush.horizontalGradient",
            "Brush.linearGradient",
            "MaterialTheme.colorScheme.primary"
        )
        forbiddenSnippets.forEach { snippet ->
            assertFalse("Snippet prohibido en DiscoverScreen: $snippet", source.contains(snippet))
        }
        val required = listOf(
            "DeathNoteColors.Void",
            "DeathNoteColors.Panel",
            "DeathNoteColors.Bone",
            "DeathNoteColors.BloodRed",
            "DeathNoteColors.ColdTeal",
            "ChamferShape",
            "DiscoverHudLogic.CATEGORIES_TITLE",
            "DiscoverHudLogic.SUMMARY_TITLE",
            "ShinigamiEyesToggle",
            "rememberInfiniteTransition"
        )
        required.forEach { token ->
            assertTrue("Falta token HUD en DiscoverScreen: $token", source.contains(token))
        }
    }

    @Test
    fun `discover layout orders search and filters before categories and trending and collapses notebook`() {
        val source = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        val searchIdx = source.indexOf("discover_search_hint")
        val genreIdx = source.indexOf("items(genres")
        val sourcesIdx = source.indexOf("items(sourceFilters")
        val shinigamiIdx = source.indexOf("ShinigamiEyesToggle(")
        val categoriesIdx = source.indexOf("\"bento_categories_hub\"")
        val resultsIdx = source.indexOf("\"results_header\"")
        val summaryIdx = source.indexOf("\"notebook_summary\"")
        val tracksIdx = source.indexOf("contentType = { \"online_track\" }")
        assertTrue(searchIdx > 0)
        assertTrue("Las fuentes deben ir después de la búsqueda", sourcesIdx > searchIdx)
        assertTrue("Los géneros deben ir después de las fuentes (v7.4.2)", genreIdx > sourcesIdx)
        assertTrue("Las categorías deben ir después de los géneros (v7.4.2)", categoriesIdx > genreIdx)
        assertTrue("Shinigami Eyes debe ir después de categorías", shinigamiIdx > categoriesIdx)
        assertTrue("El header de tendencias debe ir después de Shinigami Eyes", resultsIdx > shinigamiIdx)
        assertTrue("El resumen del cuaderno debe ir debajo de tendencias", summaryIdx > resultsIdx)
        assertTrue("Las pistas deben ir después del resumen colapsable", tracksIdx > summaryIdx)
        assertTrue(source.contains("notebookSummaryExpanded by rememberSaveable { mutableStateOf(false) }"))
        assertFalse(source.contains("horizontalScroll(rememberScrollState())"))
    }

    @Test
    fun `mini player uses HUD placeholder and gates motion`() {
        val source = mainFile("com/auraplayer/ui/components/MiniPlayer.kt").readText()
        val required = listOf(
            "MiniPlayerArtworkPlaceholder",
            "DiscoverHudLogic.miniArtworkHasUsableUri",
            "onError = { artworkFailed = true }",
            "rememberReducedMotion()",
            "EnterTransition.None",
            "ExitTransition.None",
            "CursedNotebookColors.Crimson.copy(alpha = 0.36f)",
            "Icons.Default.MusicNote"
        )
        required.forEach { token ->
            assertTrue("Falta token en MiniPlayer: $token", source.contains(token))
        }
        assertTrue(source.contains("private fun MiniPlayerArtworkPlaceholder"))
        assertTrue(source.contains("quadraticTo"))
    }
}
