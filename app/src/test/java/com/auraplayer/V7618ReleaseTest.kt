package com.auraplayer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.18: biblioteca sin bloque de filtros amontonado y pestañas HUD limpias. */
class V7618ReleaseTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    private fun testDebugSource(rel: String): String =
        File(baseDir(), "app/src/testDebug/java/$rel").readText()

    @Test
    fun `canciones ya no muestra filas de chips ni artistas y album numerados`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "Aesthetic Quick Filter Chips",
            "val anonymousLabel =",
            "Artista \${index + 1}",
            "\"Artista \${index + 1} (\${option.count})\"",
            "itemsIndexed(filters)",
            "\"Todas\" to Icons.AutoMirrored.Filled.QueueMusic",
            "\"Descargas\" to Icons.Default.Download",
            "\"Recientes\" to Icons.Default.Schedule",
            "\"Más Escuchadas\" to Icons.Default.Whatshot",
            "text = \"ARTISTA\"",
            "text = \"ÁLBUM\"",
            "\"ARTISTA\",",
            "\"ÁLBUM\",",
            "icon = Icons.Default.Person",
            "icon = Icons.Default.Album",
            "FilterChip(",
            "ScrollableTabRow("
        ).forEach { token ->
            assertFalse("Token eliminado aún presente en MusicScreen: $token", music.contains(token))
        }
    }

    @Test
    fun `pestanas superiores quedan solo en canciones albumes playlists y favoritos`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "stringResource(com.auraplayer.R.string.tab_songs)",
            "stringResource(com.auraplayer.R.string.tab_albums)",
            "stringResource(com.auraplayer.R.string.tab_playlists)",
            "stringResource(com.auraplayer.R.string.tab_favorites)",
            "LibraryTopTabs(",
            "tabs = tabs",
            "selectedTab = selectedTab",
            "selectedTab = index"
        ).forEach { token ->
            assertTrue("Falta token de pestañas limpias en MusicScreen: $token", music.contains(token))
        }
        assertFalse("Carpetas no debe estar en las pestañas superiores", music.contains("R.string.tab_folders"))
        assertFalse("Artistas no debe estar en las pestañas superiores", music.contains("R.string.tab_artists"))

        val tabsBlock = Regex("val tabs = listOf\\(([\\s\\S]*?)\\n    \\)").find(music)?.groupValues?.get(1).orEmpty()
        assertFalse("Carpetas no debe estar en la lista de pestañas", tabsBlock.contains("tab_folders"))
        assertFalse("Artistas no debe estar en la lista de pestañas", tabsBlock.contains("tab_artists"))
        // 7.6.19: Carpetas y Artistas vuelven como explorador bajo demanda desde el menú de filtros,
        // nunca como pestañas superiores ni filas fijas.
        listOf(
            "selectedFolderForView",
            "selectedArtistForView",
            "FoldersTabContent(",
            "ArtistsTabContent(",
            "LibraryExploreHeader(",
            "onOpenFolders = {",
            "onOpenArtists = {"
        ).forEach { token ->
            assertTrue("Carpetas/Artistas deben accederse desde el explorador: $token", music.contains(token))
        }
        assertEquals(
            "Las pestañas superiores deben ser exactamente cuatro",
            4,
            Regex("R\\.string\\.tab_").findAll(tabsBlock).count()
        )

        val tabs = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "internal fun LibraryTopTabs(",
            "ChamferShape(10.dp)",
            "DeathNoteColors.Void",
            "DeathNoteColors.PanelElevated",
            "DeathNoteColors.Bone",
            "DeathNoteColors.BloodRed",
            "Role.Tab",
            "selectableGroup()",
            "selectable(",
            "stateDescription = if (selected) \"Pestaña seleccionada\" else \"Pestaña no seleccionada\"",
            "heightIn(min = 48.dp)",
            "maxLines = 1",
            "softWrap = false",
            "val fittedSp ="
        ).forEach { token ->
            assertTrue("Falta estilo HUD en LibraryTopTabs: $token", tabs.contains(token))
        }
    }

    @Test
    fun `filtros siguen disponibles bajo demanda sin filas fijas bajo las pestanas`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "var showFilterMenu by remember { mutableStateOf(false) }",
            "contentDescription = \"Filtrar biblioteca\"",
            "stateDescription = if (activeFilterCount > 0) \"\$activeFilterCount filtros activos\" else \"Sin filtros activos\"",
            "showFilterMenu = true",
            "if (showFilterMenu) {",
            "LibraryFilterSheet(",
            "internal fun LibraryFilterSheet(",
            "LIBRARY_QUICK_FILTERS",
            "LibraryFacetFilters.artistOptions(songs)",
            "LibraryFacetFilters.albumOptions(songs)",
            "LibraryFacetFilters.apply(list, facetSelection)",
            "contentDescription = \"Artista \${option.label}, \${option.count} canciones\"",
            "contentDescription = \"Álbum \${option.label}, \${option.count} canciones\"",
            "label = \"\${option.label} (\${option.count})\"",
            "HudChip(",
            "onClear = {",
            "selectedFilterIndex = 0",
            "selectedArtistFacet = null",
            "selectedAlbumFacet = null",
            "TextButton(",
            "LIMPIAR",
            "FlowRow(",
            "heading()",
            "Se aplican solo a la pestaña Canciones."
        ).forEach { token ->
            assertTrue("Falta token de filtros bajo demanda: $token", music.contains(token))
        }
        // Las etiquetas de artistas son reales, nunca placeholders numéricos.
        assertFalse(music.contains("Artista \${index + 1}"))
        assertFalse(music.contains("contentDescription = \"Filtro de artista \${index + 1}"))

        val expectedFilters = listOf(
            "Todas", "Descargas", "Recientes", "Más escuchadas", "Lossless", "Olvidadas",
            "Cortas", "Largas", "Locales", "Sin carátula", "Sin artista", "Añadidas este mes"
        )
        expectedFilters.forEach { label ->
            assertTrue("Falta filtro rápido en el menú: $label", music.contains("LibraryQuickFilter(") && music.contains("\"$label\""))
        }
        val quickBlock = Regex("LIBRARY_QUICK_FILTERS = listOf\\(([\\s\\S]*?)\\n\\)").find(music)?.value.orEmpty()
        assertEquals(12, Regex("LibraryQuickFilter\\(").findAll(quickBlock).count())
        assertTrue(quickBlock.contains("INDEX_NO_COVER"))
        assertTrue(quickBlock.contains("INDEX_NO_ARTIST"))
        assertTrue(quickBlock.contains("INDEX_ADDED_THIS_MONTH"))

        // La librería pura de filtros sigue disponible para el menú compacto.
        assertTrue(mainSource("com/auraplayer/util/LibraryFacetFilters.kt").contains("object LibraryFacetFilters"))
    }

    @Test
    fun `biblioteca conserva funcionalidad de albumes playlists favoritos y estados vacios`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "AlbumsTabContent(",
            "PlaylistsTabContent(",
            "FavoritesTabContent(",
            "HudEmptyState(",
            "Buscar y descargar en línea",
            "onImportLocalMusic",
            "lyricsMatch = { lyricsManager.hasCachedLyricsMatching(it, searchQuery) }",
            "LibrarySearchLogic.filter(",
            "SearchHistoryManager.getInstance(context)"
        ).forEach { token ->
            assertTrue("La biblioteca perdió funcionalidad esperada: $token", music.contains(token))
        }
    }

    @Test
    fun `golden de pestanas HUD en 320dp y texto extra grande registrado`() {
        val golden = File(baseDir(), "app/src/testDebug/resources/golden/readability_library_tabs_320dp_xlarge.png")
        assertTrue("Falta golden de pestañas de biblioteca", golden.isFile && golden.length() > 512L)
        val test = testDebugSource("com/auraplayer/ui/screens/LibraryTopTabsScreenshotTest.kt")
        listOf(
            "LibraryTopTabs(",
            "LibraryTopTabs",
            "readability_library_tabs_320dp_xlarge",
            "ScreenshotGolden.assertMatches(name, bitmap)",
            "assertIsSelected()",
            "w320dp-h900dp-xhdpi"
        ).forEach { token ->
            assertTrue("Falta cobertura visual de pestañas: $token", test.contains(token))
        }
        val integration = File(baseDir(), "app/src/test/java/com/auraplayer/V769IntegrationTest.kt").readText()
        assertTrue(integration.contains("\"readability_library_tabs_320dp_xlarge\""))
    }

    @Test
    fun `novedades y version 7_6_18 configuradas`() {
        val gradle = File(baseDir(), "app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar a 307 o más", version.code >= 307)
        assertTrue("La versión debe ser 7.6.18 o superior", version.name.compareTo("7.6.18") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Biblioteca HUD despejada\" to",
            "\"Pestañas HUD chamferadas\" to",
            "\"Filtros de biblioteca bajo demanda\" to"
        ).forEach { token ->
            assertTrue("Falta novedad 7.6.18: $token", enhancements.contains(token))
        }

        listOf("version.json", "docs/version.json").forEach { rel ->
            val json = File(baseDir(), rel).readText()
            assertTrue("$rel debe anunciar versionCode ${version.code}", json.contains("\"versionCode\": ${version.code}"))
            assertTrue("$rel debe anunciar versionName ${version.name}", json.contains("\"versionName\": \"${version.name}\""))
            assertTrue(
                "$rel debe apuntar al release v${version.name}",
                json.contains("releases/download/v${version.name}/app-release.apk")
            )
        }
    }
}
