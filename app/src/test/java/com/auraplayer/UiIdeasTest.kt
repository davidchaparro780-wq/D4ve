package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.DownloadStatus
import com.auraplayer.data.repository.Playlist
import com.auraplayer.util.CommandPaletteLogic
import com.auraplayer.util.DownloadGroups
import com.auraplayer.util.EqAbState
import com.auraplayer.util.EqualizerAbLogic
import com.auraplayer.util.EqualizerSnapshot
import com.auraplayer.util.GlobalStatusInput
import com.auraplayer.util.GlobalStatusLogic
import com.auraplayer.util.GlobalStatusSeverity
import com.auraplayer.util.LibrarySearchGroups
import com.auraplayer.util.PaletteCommandKind
import com.auraplayer.util.PlaylistSummaryLogic
import com.auraplayer.util.QueueHudLogic
import com.auraplayer.util.SavedFilterViews
import com.auraplayer.util.SavedFilterViews.SavedFilterView
import com.auraplayer.util.SettingsSearchIndex
import com.auraplayer.util.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pruebas de las ideas de UI: lógica pura y presencia estructural de las pantallas. */
class UiIdeasTest {
    private fun song(
        id: Long,
        title: String = "Tema $id",
        artist: String = "Artista",
        album: String = "Álbum",
        duration: Long = 180_000L,
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = duration,
        uri = TestUri("content://song/$id"),
    )

    private fun mainSource(rel: String): String {
        val base = File(System.getProperty("user.dir") ?: ".")
        val root = if (File(base, "app").exists()) base else base.parentFile ?: base
        return File(root, "app/src/main/java/$rel").readText()
    }

    @Test
    fun `novedades muestra solo la version actual con historial anterior`() {
        val current = WhatsNew.currentHighlights("8.1.0")
        assertTrue(current.isNotEmpty())
        assertEquals(current, WhatsNew.currentHighlights("v8.1.0"))
        assertEquals(current, WhatsNew.currentHighlights("V8.1.0"))
        val history = WhatsNew.historyFor("8.1.0")
        assertTrue(history.isNotEmpty())
        assertEquals("8.0.1", history.first().versionName)
        assertTrue(history.any { it.versionName == "7.5.x y anteriores" })
        assertFalse(history.any { it.versionName == "8.1.0" })
        assertEquals("8.0.0", WhatsNew.historyFor("8.0.1").first().versionName)
        assertEquals(history.size - 1, WhatsNew.historyFor("8.0.1").size)
        assertEquals(WhatsNew.currentHighlights("9.9.9"), WhatsNew.currentHighlights("8.1.0"))
        assertTrue(WhatsNew.historyFor("9.9.9").isNotEmpty())
    }

    @Test
    fun `vistas guardadas de filtros codifican decodifican y limitan`() {
        val views =
            listOf(
                SavedFilterView("Noche HUD", 4, "Aura Test", "Noche", 1),
                SavedFilterView("Solo descargas", 1, null, null, 0),
            )
        val encoded = SavedFilterViews.encode(views)
        assertEquals(views, SavedFilterViews.decode(encoded))
        assertTrue(SavedFilterViews.decode(null).isEmpty())
        assertTrue(SavedFilterViews.decode("basura").isEmpty())
        assertTrue(SavedFilterViews.decode("linea|sin|campos").isEmpty())

        val many = (1..12).map { SavedFilterView("Vista $it", it, null, null, 0) }
        assertEquals(SavedFilterViews.MAX_VIEWS, SavedFilterViews.decode(SavedFilterViews.encode(many)).size)

        val upserted = SavedFilterViews.upsert(views, SavedFilterView("noche hud", 2, null, "Álbum", 0))
        assertEquals(2, upserted.size)
        assertEquals(2, upserted.first().filterIndex)
        assertEquals("Noche HUD", upserted.first().name)
        assertEquals(upserted.size, SavedFilterViews.upsert(upserted, SavedFilterView("   ", 0, null, null, 0)).size)
        assertEquals(listOf("Solo descargas"), SavedFilterViews.remove(upserted, "NOCHE HUD").map { it.name })

        var capped = emptyList<SavedFilterView>()
        repeat(12) { index -> capped = SavedFilterViews.upsert(capped, SavedFilterView("V$index", index, null, null, 0)) }
        assertEquals(SavedFilterViews.MAX_VIEWS, capped.size)
        assertEquals("V11", capped.first().name)
    }

    @Test
    fun `busqueda agrupada detecta albumin artista playlist y sugerencias`() {
        val songs =
            listOf(
                song(1, "Luna", artist = "Aura Test", album = "Noche HUD"),
                song(2, "Sol", artist = "Aura Test", album = "Día HUD"),
                song(3, "Mar", artist = "Luna", album = "Noche HUD"),
                song(4, "Eco", artist = "Otra Banda", album = "Otro Álbum"),
            )
        val playlists =
            listOf(
                Playlist("p1", "Noche tranquila", listOf(1L, 3L)),
                Playlist("p2", "Fiesta", listOf(2L)),
            )
        val result = LibrarySearchGroups.search(songs, playlists, "noche")
        assertEquals(listOf("Noche HUD"), result.albums.map { it.name })
        assertEquals(2, result.albums.first().trackCount)
        assertEquals("Noche tranquila", result.playlists.single().name)
        assertTrue(result.artists.isEmpty())
        assertFalse(result.isEmpty)

        val accented = LibrarySearchGroups.search(songs, playlists, "dia")
        assertEquals(listOf("Día HUD"), accented.albums.map { it.name })
        assertTrue(LibrarySearchGroups.search(songs, playlists, "   ").isEmpty)
        assertEquals(1, LibrarySearchGroups.search(songs, playlists, "aura", limitPerGroup = 1).artists.size)

        val suggestions = LibrarySearchGroups.suggestions(songs, playlists, "aur")
        assertTrue(suggestions.contains("Aura Test"))
        val nightSuggestions = LibrarySearchGroups.suggestions(songs, playlists, "noche")
        assertTrue(nightSuggestions.contains("Noche HUD"))
        assertTrue(nightSuggestions.contains("Noche tranquila"))
        val emptyQuery = LibrarySearchGroups.suggestions(songs, playlists, "", limit = 4)
        assertEquals(4, emptyQuery.size)
    }

    @Test
    fun `indice de ajustes busca por palabras clave y clasifica simple avanzado`() {
        assertTrue(SettingsSearchIndex.matches("modo oled", "Modo OLED", "negro puro"))
        assertTrue(SettingsSearchIndex.matches("  ", "cualquier cosa"))
        assertFalse(SettingsSearchIndex.matches("modo oled", "Densidad compacta"))
        assertTrue(SettingsSearchIndex.matchingSectionKeys("modo oled").contains("visual"))
        assertTrue(SettingsSearchIndex.matchingSectionKeys("actualizaciones").contains("about"))
        assertTrue(SettingsSearchIndex.matchingSectionKeys("   ").isEmpty())
        assertTrue(SettingsSearchIndex.isSimpleSection("quick"))
        assertFalse(SettingsSearchIndex.isSimpleSection("creator"))
        assertFalse(SettingsSearchIndex.isSimpleSection("inexistente"))
        assertEquals("Acerca de & actualizaciones", SettingsSearchIndex.titleFor("about"))
        assertEquals("desconocida", SettingsSearchIndex.titleFor("desconocida"))
        assertTrue(SettingsSearchIndex.sections.any { it.simple })
        assertTrue(SettingsSearchIndex.sections.any { !it.simple })
    }

    @Test
    fun `descargas se agrupan por estado con orden y reintentos visibles`() {
        assertEquals(DownloadGroups.Group.ACTIVE, DownloadGroups.groupOf(DownloadStatus.Downloading(10)))
        assertEquals(DownloadGroups.Group.ACTIVE, DownloadGroups.groupOf(DownloadStatus.Tagging))
        assertEquals(DownloadGroups.Group.PAUSED, DownloadGroups.groupOf(DownloadStatus.Paused(20)))
        assertEquals(DownloadGroups.Group.ERROR, DownloadGroups.groupOf(DownloadStatus.Error("x")))
        assertEquals(DownloadGroups.Group.PENDING, DownloadGroups.groupOf(DownloadStatus.Idle))
        assertEquals(DownloadGroups.Group.PENDING, DownloadGroups.groupOf(null))
        assertEquals(DownloadGroups.Group.COMPLETED, DownloadGroups.groupOf(DownloadStatus.Completed))

        val entries = listOf("a", "b", "c", "d", "e")
        val states =
            mapOf(
                "a" to DownloadStatus.Downloading(15),
                "b" to DownloadStatus.Error("fallo"),
                "c" to DownloadStatus.Completed,
                "d" to DownloadStatus.Idle,
                "e" to DownloadStatus.Paused(40),
            )
        val grouped = DownloadGroups.group(entries, states) { it }
        assertEquals(
            listOf(
                DownloadGroups.Group.ACTIVE to listOf("a"),
                DownloadGroups.Group.PAUSED to listOf("e"),
                DownloadGroups.Group.ERROR to listOf("b"),
                DownloadGroups.Group.PENDING to listOf("d"),
                DownloadGroups.Group.COMPLETED to listOf("c"),
            ),
            grouped,
        )
        assertTrue(DownloadGroups.group(emptyList<String>(), states) { it }.isEmpty())
    }

    @Test
    fun `resumen de playlists calcula duracion collage y filtro por nombre`() {
        val songs =
            listOf(
                song(1, duration = 60_000L),
                song(2, duration = 120_000L),
                song(3, duration = -5_000L),
                song(4, duration = 0L),
                song(5, duration = 3_600_000L),
            )
        assertEquals(3_780_000L, PlaylistSummaryLogic.totalDurationMs(songs))
        assertEquals("0 min", PlaylistSummaryLogic.formatTotalDuration(0L))
        assertEquals("35 s", PlaylistSummaryLogic.formatTotalDuration(35_000L))
        assertEquals("42 min", PlaylistSummaryLogic.formatTotalDuration(42L * 60_000L))
        assertEquals("1 h 12 min", PlaylistSummaryLogic.formatTotalDuration(72L * 60_000L))

        val collage = PlaylistSummaryLogic.collageSongs(listOf(3L, 99L, 1L, 5L, 2L), songs)
        assertEquals(listOf(3L, 1L, 5L, 2L), collage.map { it.id })
        assertTrue(PlaylistSummaryLogic.collageSongs(emptyList(), songs).isEmpty())
        assertTrue(PlaylistSummaryLogic.collageSongs(listOf(1L), songs, max = 0).isEmpty())

        val names = listOf("Noche HUD", "Día claro", "Noche tranquila")
        assertEquals(
            listOf("Noche HUD", "Noche tranquila"),
            PlaylistSummaryLogic.filterByName(names, "noche") { it },
        )
        assertEquals(
            listOf("Día claro"),
            PlaylistSummaryLogic.filterByName(names, "DIA") { it },
        )
        assertEquals(names, PlaylistSummaryLogic.filterByName(names, "   ") { it })
    }

    @Test
    fun `cola permite reproducir siguiente y reordenar sin perder pistas`() {
        assertEquals(1, QueueHudLogic.playNextIndex(currentIndex = 0, fromIndex = 2, itemCount = 4))
        assertEquals(2, QueueHudLogic.playNextIndex(currentIndex = 1, fromIndex = 3, itemCount = 4))
        assertEquals(1, QueueHudLogic.playNextIndex(currentIndex = 1, fromIndex = 0, itemCount = 4))
        assertEquals(-1, QueueHudLogic.playNextIndex(currentIndex = 1, fromIndex = 1, itemCount = 4))
        assertEquals(-1, QueueHudLogic.playNextIndex(currentIndex = 0, fromIndex = 1, itemCount = 1))
        assertEquals(-1, QueueHudLogic.playNextIndex(currentIndex = 5, fromIndex = 0, itemCount = 4))

        assertEquals(
            listOf("A", "B", "D", "C"),
            QueueHudLogic.moveToPlayNext(listOf("A", "B", "C", "D"), currentIndex = 1, fromIndex = 3),
        )
        assertEquals(
            listOf("B", "A", "C", "D"),
            QueueHudLogic.moveToPlayNext(listOf("A", "B", "C", "D"), currentIndex = 1, fromIndex = 0),
        )
        val unchanged = listOf("A", "B")
        assertEquals(unchanged, QueueHudLogic.moveToPlayNext(unchanged, currentIndex = 0, fromIndex = 0))
    }

    @Test
    fun `comparacion A B guarda copia y restaura configuracion`() {
        val initial = EqualizerSnapshot(listOf(1f, 2f, 3f), 10f, 20f, 30f)
        val same = EqualizerAbLogic.select(EqAbState(), EqAbState.SLOT_A, initial)
        assertNull(same.second)
        assertEquals(EqAbState(), same.first)

        val (stateB, copied) = EqualizerAbLogic.select(EqAbState(), EqAbState.SLOT_B, initial)
        assertEquals(EqAbState.SLOT_B, stateB.activeSlot)
        assertEquals(initial, copied)
        assertEquals(initial, stateB.slotA)
        assertEquals(initial, stateB.slotB)
        assertNotNull(stateB.snapshotFor(EqAbState.SLOT_A))
        assertNotNull(stateB.snapshotFor(EqAbState.SLOT_B))

        val modifiedB = EqualizerSnapshot(listOf(9f, 8f, 7f), 40f, 50f, 60f)
        val (stateA, restoredA) = EqualizerAbLogic.select(stateB, EqAbState.SLOT_A, modifiedB)
        assertEquals(EqAbState.SLOT_A, stateA.activeSlot)
        assertEquals(initial, restoredA)
        assertEquals(modifiedB, stateA.slotB)

        val invalid = EqualizerAbLogic.select(stateA, "C", modifiedB)
        assertEquals(stateA, invalid.first)
        assertEquals(null, invalid.second)
        assertEquals(listOf(1f, 2f, 3f), restoredA?.bands)
        assertEquals(initial, stateA.slotA)
        assertEquals(modifiedB, stateA.slotB)
    }

    @Test
    fun `tarjetas de estado global se ocultan cuando todo va bien`() {
        assertTrue(GlobalStatusLogic.cards(GlobalStatusInput()).isEmpty())

        val offline =
            GlobalStatusLogic.cards(
                GlobalStatusInput(isOnline = false, wifiOnlyDownloadsEnabled = true, isOnWifi = false),
            )
        assertEquals(listOf("offline"), offline.map { it.key })
        assertEquals(GlobalStatusSeverity.WARNING, offline.first().severity)

        val wifiOnly =
            GlobalStatusLogic.cards(
                GlobalStatusInput(isOnline = true, wifiOnlyDownloadsEnabled = true, isOnWifi = false),
            )
        assertEquals(listOf("wifi_only"), wifiOnly.map { it.key })
        assertTrue(
            GlobalStatusLogic.cards(
                GlobalStatusInput(isOnline = true, wifiOnlyDownloadsEnabled = true, isOnWifi = true),
            ).isEmpty(),
        )

        val downloads = GlobalStatusLogic.cards(GlobalStatusInput(activeDownloads = 1))
        assertEquals("1 descarga en curso", downloads.single().message)
        val many = GlobalStatusLogic.cards(GlobalStatusInput(activeDownloads = 3))
        assertEquals("3 descargas en curso", many.single().message)

        val pendingOnline = GlobalStatusLogic.cards(GlobalStatusInput(syncPending = true))
        assertEquals("sync", pendingOnline.single().key)
        val pendingOffline = GlobalStatusLogic.cards(GlobalStatusInput(isOnline = false, syncPending = true))
        assertEquals(listOf("offline", "sync"), pendingOffline.map { it.key })
        assertTrue(pendingOffline.last().message.contains("recuperar conexión"))

        val all =
            GlobalStatusLogic.cards(
                GlobalStatusInput(
                    isOnline = false,
                    syncPending = true,
                    activeDownloads = 2,
                    lowStorage = true,
                ),
            )
        assertEquals(listOf("offline", "downloads", "sync", "storage"), all.map { it.key })
        assertEquals(GlobalStatusSeverity.CRITICAL, all.last().severity)
    }

    @Test
    fun `command palette busca acciones y canciones normalizando tildes`() {
        val songs =
            listOf(
                song(1, "Canción del Mar", artist = "Aura", album = "Noche"),
                song(2, "Luna", artist = "Otra", album = "Día"),
                song(3, "Sol", artist = "Aura", album = "Noche"),
            )
        val blank = CommandPaletteLogic.search("", songs)
        assertTrue(blank.commands.isNotEmpty())
        assertEquals(3, blank.songs.size)
        assertTrue(blank.all.size == blank.commands.size + blank.songs.size)

        val settings = CommandPaletteLogic.search("ajustes", songs)
        assertTrue(settings.commands.any { it.id == "open_settings" })
        val eq = CommandPaletteLogic.search("ecualizador", songs)
        assertTrue(eq.commands.any { it.id == "nav_equalizer" })

        val songResult = CommandPaletteLogic.search("cancion", songs)
        assertEquals(listOf(1L), songResult.songs.map { it.songId })
        assertEquals(PaletteCommandKind.SONG, songResult.songs.single().kind)
        assertEquals(1, songResult.songs.size)

        val artist = CommandPaletteLogic.search("aura", songs, limitSongs = 1)
        assertTrue(artist.commands.isEmpty())
        assertEquals(1, artist.songs.size)
        assertTrue(CommandPaletteLogic.search("zzzz", songs).isEmpty)
        assertNotNull(CommandPaletteLogic.builtInCommands.firstOrNull { it.id == "toggle_play" })
    }

    @Test
    fun `pantallas nuevas y controles HUD estan conectados`() {
        val equalizer = mainSource("com/auraplayer/ui/screens/EqualizerScreen.kt")
        listOf(
            "EqualizerAbLogic.select",
            "comparación A/B",
            "pointerInput(isEqEnabled)",
            "Toca o arrastra los nodos",
            "Medidores en vivo por banda",
            "awaitEachGesture",
        ).forEach { token ->
            assertTrue("EqualizerScreen debe incluir: $token", equalizer.contains(token, ignoreCase = true))
        }

        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        assertTrue(music.contains("GlobalStatusCardsHost"))
        assertTrue(music.contains("LibrarySearchGroups"))
        val statusCards = mainSource("com/auraplayer/ui/components/GlobalStatusCards.kt")
        assertTrue(statusCards.contains("rememberNetworkStatus"))
        assertTrue(statusCards.contains("GlobalStatusCardsHost"))

        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertTrue(main.contains("CommandPaletteDialog"))
        assertTrue(main.contains("WideNowPlayingPane"))
        assertTrue(main.contains("PendingSyncTracker.markSynced"))

        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("stickyHeader"))
        assertTrue(settings.contains("SettingsSearchIndex"))
        assertTrue(settings.contains("updateSettingsSimpleMode"))

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        assertTrue(downloads.contains("DownloadGroups"))
        assertTrue(downloads.contains("retryAllFailed"))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(player.contains("FocusModeMinimalPanel"))
        assertTrue(player.contains("PlayerGesturesHelpDialog"))
        assertTrue(player.contains("moveToPlayNext"))

        val playlists = mainSource("com/auraplayer/ui/screens/PlaylistsTab.kt")
        assertTrue(playlists.contains("collageSongs"))
        assertTrue(playlists.contains("totalDurationMs"))

        val libraryTabs = mainSource("com/auraplayer/ui/screens/LibraryTabs.kt")
        assertTrue(libraryTabs.contains("AlbumsGridContent"))
        assertTrue(libraryTabs.contains("LazyVerticalGrid"))

        val theme = mainSource("com/auraplayer/ui/theme/Theme.kt")
        assertTrue(theme.contains("LocalHighContrast"))
        assertTrue(theme.contains("LocalReduceTransparency"))
        assertTrue(theme.contains("LocalCompactDensity"))
        assertTrue(theme.contains("LocalLimitedHudAccent"))
        assertTrue(settings.contains("updateLimitedHudAccentEnabled"))

        val widget = mainSource("com/auraplayer/ui/components/WidgetConfigDialog.kt")
        assertTrue(widget.contains("DaVEAppWidgetProvider.refreshAll"))
        val widgetProvider = mainSource("com/auraplayer/widget/DaVEAppWidgetProvider.kt")
        assertTrue(widgetProvider.contains("widgetShowArtwork"))
        assertTrue(widgetProvider.contains("widgetShowSecondaryText"))
    }
}
