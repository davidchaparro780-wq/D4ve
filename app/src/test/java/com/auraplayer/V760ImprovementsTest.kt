package com.auraplayer

import com.auraplayer.data.repository.ListeningHistoryManager
import com.auraplayer.data.repository.PlaylistManager
import com.auraplayer.ui.deathnote.CreatorCinematicsLogic
import com.auraplayer.ui.deathnote.CreatorMotionLevel
import com.auraplayer.ui.deathnote.CreatorMotionPreferences
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Regresiones 7.6.0: flujos reactivos, rendimiento, radio en vivo, creador configurable y accesibilidad. */
class V760ImprovementsTest {

    @get:Rule val temp = TemporaryFolder()

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `playlists comparten cache y emiten flujos sin revision manual`() {
        val ctx = TempTestContext(temp.root)
        val a = PlaylistManager(ctx)
        val b = PlaylistManager(ctx)
        val revisionBefore = a.revision.value

        val created = a.createPlaylist("Favoritas")
        assertTrue(b.playlistsFlow.value.any { it.id == created.id })
        assertTrue(a.revision.value > revisionBefore)

        assertTrue(b.addSongToPlaylist(created.id, 42L))
        assertEquals(listOf(42L), a.getPlaylistById(created.id)?.songIds)
        assertEquals(listOf(42L), a.playlistsFlow.value.first { it.id == created.id }.songIds)

        b.deletePlaylist(created.id)
        assertFalse(a.playlistsFlow.value.any { it.id == created.id })
        assertFalse(a.getPlaylists().any { it.id == created.id })
    }

    @Test
    fun `historial reactivo publica inicios y cruce de 40 segundos`() {
        val ctx = TempTestContext(temp.root)
        val manager = ListeningHistoryManager(ctx)
        assertTrue(manager.history.value.isEmpty())

        val item = manager.recordPlayStart(
            trackId = "t1",
            title = "Tema",
            artist = "Artista",
            source = "Local",
            playedAt = 1_000L
        )
        assertEquals("t1", item?.trackId)
        assertEquals(1, manager.history.value.size)
        assertEquals("t1", manager.history.value.first().trackId)

        manager.addListened("t1", 1_000L)
        assertEquals(1_000L, manager.getHistory().first().listenedMs)
        // Los incrementos pequeños no saturan recomposiciones del Cuaderno.
        assertEquals(0L, manager.history.value.first().listenedMs)

        manager.addListened("t1", 40_000L, forceNotify = true)
        assertEquals(41_000L, manager.history.value.first().listenedMs)
    }

    @Test
    fun `intensidad del creador permite off suave y completo`() {
        assertEquals(CreatorMotionLevel.SUAVE, CreatorMotionLevel.fromKey(null))
        assertEquals(CreatorMotionLevel.OFF, CreatorMotionLevel.fromKey("off"))
        assertEquals(CreatorMotionLevel.COMPLETO, CreatorMotionLevel.fromKey("completo"))
        assertEquals(CreatorMotionLevel.SUAVE, CreatorMotionLevel.fromKey("desconocido"))

        assertFalse(CreatorCinematicsLogic.shouldRender(false, CreatorMotionLevel.COMPLETO))
        assertFalse(CreatorCinematicsLogic.shouldRender(true, CreatorMotionLevel.OFF))
        assertTrue(CreatorCinematicsLogic.shouldRender(true, CreatorMotionLevel.SUAVE))
        assertTrue(CreatorCinematicsLogic.shouldRender(isCreator = true))

        assertFalse(CreatorCinematicsLogic.isAnimated(CreatorMotionLevel.OFF))
        assertFalse(CreatorCinematicsLogic.isAnimated(CreatorMotionLevel.SUAVE))
        assertTrue(CreatorCinematicsLogic.isAnimated(CreatorMotionLevel.COMPLETO))

        try {
            CreatorMotionPreferences.setLevelForTest(CreatorMotionLevel.COMPLETO)
            assertEquals(CreatorMotionLevel.COMPLETO, CreatorMotionPreferences.currentLevel())
        } finally {
            CreatorMotionPreferences.setLevelForTest(CreatorMotionLevel.SUAVE)
        }
    }

    @Test
    fun `main activity observa historial sin sondeo y cuaderno usa segundo plano`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertTrue(main.contains("historyManager.history.collectAsStateWithLifecycle()"))
        assertFalse(main.contains("historySnapshot = historyManager.getHistory()"))
        assertTrue(main.contains("isCreator = userManager.currentUser?.isCreator == true"))

        val cuaderno = mainSource("com/auraplayer/ui/screens/CuadernoReglasUi.kt")
        listOf(
            "produceState<Map<CuadernoRegla, List<MediaModel>>>",
            "withContext(Dispatchers.Default)",
            "CuadernoReglasLogic.buildAll(input)",
            "rememberIsAppInForeground()",
            "if (inForeground && !reduced && cleanRemoteRules.size > 1)",
            "contentDescription = \"\${rule.title}: \$count pistas.",
            "role = Role.Button"
        ).forEach { token ->
            assertTrue("Falta '$token' en CuadernoReglasUi", cuaderno.contains(token))
        }
    }

    @Test
    fun `playlists hub usa un solo lazy column y esta separado de music screen`() {
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        val tab = mainSource("com/auraplayer/ui/screens/PlaylistsTab.kt")
        assertTrue(music.contains("PlaylistsTabContent("))
        assertTrue(music.contains("isCreator = dnUserManager.currentUser?.isCreator == true"))
        assertTrue(music.contains("playlistManager.playlistsFlow.collectAsStateWithLifecycle()"))
        assertFalse(music.contains("playlistsRevision"))
        assertTrue(tab.contains("items(playlists, key = { \"playlist_\${it.id}\" }"))
        assertTrue(tab.contains("CuadernoReglasSection("))
        assertTrue(tab.contains("contentDescription = \"Abrir playlist"))
        assertTrue(tab.contains("contentDescription = \"Eliminar playlist \${playlist.name}\""))
        assertTrue(tab.contains("role = Role.Button"))
        assertEquals("El hub y el detalle deben usar un único LazyColumn cada uno", 2, Regex("LazyColumn\\(").findAll(tab).count())

        val libraryTabs = mainSource("com/auraplayer/ui/screens/LibraryTabs.kt")
        listOf(
            "internal fun AlbumsTabContent(",
            "internal fun FavoritesTabContent(",
            "internal fun FoldersTabContent(",
            "internal fun ArtistsTabContent(",
            "onPlayQueue(albumSongs, false)",
            "onContinueContext(albumSongs, songIndex, 0L)",
            "onPlayQueue(artistSongs, false)"
        ).forEach { token ->
            assertTrue("Falta '$token' en LibraryTabs", libraryTabs.contains(token))
        }
        listOf("AlbumsTabContent(", "PlaylistsTabContent(", "FavoritesTabContent(").forEach { call ->
            assertTrue("MusicScreen debe delegar en $call", music.contains(call))
        }
        // 7.6.18: la biblioteca muestra solo las cuatro pestañas HUD limpias.
        // 7.6.19: Carpetas y Artistas se montan bajo demanda desde el menú de filtros, no como pestañas.
        val tabsBlock = Regex("val tabs = listOf\\(([\\s\\S]*?)\\n    \\)").find(music)?.groupValues?.get(1).orEmpty()
        assertEquals(4, Regex("R\\.string\\.tab_").findAll(tabsBlock).count())
        assertFalse(tabsBlock.contains("tab_folders"))
        assertFalse(tabsBlock.contains("tab_artists"))
        assertTrue("Carpetas se abre desde el explorador de filtros", music.contains("FoldersTabContent("))
        assertTrue("Artistas se abre desde el explorador de filtros", music.contains("ArtistsTabContent("))
    }

    @Test
    fun `splash corto solo en arranque real y ajustes de creador`() {
        val splash = mainSource("com/auraplayer/ui/components/DaveSplashIntro.kt")
        listOf(
            "CursedIntroSession.hasPlayed = true",
            "delay(1200L)",
            "delay(260L)",
            "creatorBurstProgress",
            "SYS://ACCESS // PROTOCOLO CREADOR",
            "CreatorCinematicsLogic.welcomeRingRadius(bp"
        ).forEach { token ->
            assertTrue("Falta '$token' en DaveSplashIntro", splash.contains(token))
        }
        assertFalse(splash.contains("delay(2000L)"))
        assertFalse(splash.contains("delay(420L)"))

        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        listOf(
            "isCreator: Boolean = false",
            "EXPERIENCIA DE CREADOR",
            "CreatorMotionLevel.entries.forEach",
            "CreatorMotionPreferences.setLevel(context, level)",
            "Role.RadioButton",
            "contentDescription = \"\${level.displayName}: \${level.summary}\""
        ).forEach { token ->
            assertTrue("Falta '$token' en SettingsScreen", settings.contains(token))
        }
        val creator = mainSource("com/auraplayer/ui/deathnote/CreatorCinematics.kt")
        assertTrue(creator.contains("rememberCreatorMotionLevel()"))
        assertTrue(creator.contains("SYS://CREATOR"))
        assertTrue(creator.contains("lineHeight = 11.sp"))
    }

    @Test
    fun `radio en vivo integrada en discover sin tocar busqueda global`() {
        val discover = mainSource("com/auraplayer/ui/screens/DiscoverScreen.kt")
        assertTrue(discover.contains("LiveRadioSheet("))
        assertTrue(discover.contains("Abrir radio en vivo"))
        val sheet = mainSource("com/auraplayer/ui/components/LiveRadioSheet.kt")
        listOf(
            "LiveRadioRepository",
            "getTopStations(initialTag)",
            "searchStations(submittedQuery)",
            "contentDescription = \"Reproducir emisora",
            "Cerrar radio en vivo"
        ).forEach { token ->
            assertTrue("Falta '$token' en LiveRadioSheet", sheet.contains(token))
        }
        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertTrue(main.contains("effectiveTrack.source == \"Radio\""))
        val global = mainSource("com/auraplayer/data/repository/GlobalSearchService.kt")
        assertFalse(global.contains("LiveRadioRepository"))
    }

    @Test
    fun `version 7_6_0 y novedades configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        TestVersion.assertConfigured(gradle)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Cuaderno de Reglas sin tirones\" to",
            "\"Playlists reactivas\" to",
            "\"Biblioteca más fluida\" to",
            "\"Radio en vivo\" to",
            "\"Intensidad del creador\" to",
            "\"Splash más ágil\" to"
        ).forEach { token ->
            assertTrue("Falta novedad $token", enhancements.contains(token))
        }
    }
}
