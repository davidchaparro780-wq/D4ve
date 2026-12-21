package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.CUADERNO_EMPTY_LABEL
import com.auraplayer.data.repository.CondenadoEntry
import com.auraplayer.data.repository.CondenadosCodec
import com.auraplayer.data.repository.CondenadosStore
import com.auraplayer.data.repository.CuadernoRegla
import com.auraplayer.data.repository.CuadernoReglasInput
import com.auraplayer.data.repository.CuadernoReglasLogic
import com.auraplayer.data.repository.ListeningHistoryItem
import com.auraplayer.data.repository.OfflineDownloadRecord
import com.auraplayer.ui.viewmodel.PlayerEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CuadernoReglasTest {

    private fun song(
        id: Long,
        title: String,
        artist: String = "Artista",
        source: String = "Local",
        rawTrackId: String = "",
        path: String = "",
        durationMs: Long = 180_000L
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = durationMs,
        uri = TestUri("test://track/$id"),
        path = path,
        source = source,
        rawTrackId = rawTrackId
    )

    private fun history(
        trackId: String,
        title: String,
        artist: String = "Artista",
        listenedMs: Long,
        playedAt: Long = 1L
    ) = ListeningHistoryItem(
        trackId = trackId,
        title = title,
        artist = artist,
        source = "Local",
        playedAt = playedAt,
        listenedMs = listenedMs
    )

    private fun record(
        trackId: String = "audius_1",
        title: String,
        artist: String = "Artista",
        localPath: String = "/storage/Music/DaVEPlayer/$title.mp3",
        fileName: String = "$title.mp3",
        downloadedAt: Long = 1_000L,
        rawTrackId: String = ""
    ) = OfflineDownloadRecord(
        trackId = trackId,
        rawTrackId = rawTrackId,
        title = title,
        artist = artist,
        localUri = "file://$localPath",
        localPath = localPath,
        fileName = fileName,
        downloadedAt = downloadedAt
    )

    // ---------------------------------------------------------------------
    // Reglas
    // ---------------------------------------------------------------------

    @Test
    fun `escritos includes favorites and judged seal deduped`() {
        val a = song(1, "Uno")
        val b = song(2, "Dos")
        val c = song(3, "Tres")
        val result = CuadernoReglasLogic.escritos(listOf(a, b, c), favoriteIds = setOf(1L), judgedIds = setOf(1L, 2L))
        assertEquals(listOf("Uno", "Dos"), result.map { it.title })
        assertTrue(CuadernoReglasLogic.escritos(listOf(a, b), emptySet(), emptySet()).isEmpty())
    }

    @Test
    fun `juzgados 40s includes tracks with at least 40 seconds listened`() {
        val a = song(1, "Cuarenta")
        val b = song(2, "TreintaYNueve")
        val c = song(3, "Suma")
        val d = song(4, "Nunca")
        val hist = listOf(
            history("1", "Cuarenta", listenedMs = 40_000L),
            history("2", "TreintaYNueve", listenedMs = 39_999L),
            history("3", "Suma", listenedMs = 25_000L, playedAt = 1L),
            history("3", "Suma", listenedMs = 15_000L, playedAt = 2L)
        )
        val result = CuadernoReglasLogic.juzgados40s(listOf(a, b, c, d), hist)
        assertEquals(listOf("Cuarenta", "Suma"), result.map { it.title })
        assertFalse(result.contains(d))

        // fortySecondMarkReached en vivo también cuenta sin historial completo.
        val live = CuadernoReglasLogic.juzgados40s(listOf(d), emptyList(), reachedFortyTrackIds = setOf("4"))
        assertEquals(listOf(d), live)
        // Un id alcanzado no debe marcar a otras pistas por coincidencia de título.
        val onlyOne = CuadernoReglasLogic.juzgados40s(listOf(a, b, c, d), emptyList(), reachedFortyTrackIds = setOf("4"))
        assertEquals(listOf(d), onlyOne)
    }

    @Test
    fun `condenados matches skips before forty and orders by most recent`() {
        val a = song(1, "Saltada", rawTrackId = "raw_a", source = "Audius")
        val b = song(2, "Otra", artist = "Otro")
        val entries = listOf(
            CondenadoEntry(trackId = "raw_a", title = "Saltada", artist = "Artista", skippedAt = 100L, positionMs = 12_000L, count = 2),
            CondenadoEntry(trackId = "2", title = "Otra", artist = "Otro", skippedAt = 200L, positionMs = 5_000L, count = 1)
        )
        val result = CuadernoReglasLogic.condenados(listOf(a, b), entries)
        assertEquals(listOf("Otra", "Saltada"), result.map { it.title })
        assertTrue(CuadernoReglasLogic.condenados(listOf(a, b), emptyList()).isEmpty())
    }

    @Test
    fun `descargadas matches offline records by path name title artist and raw id`() {
        val byPath = song(1, "Por Ruta", path = "/storage/Music/DaVEPlayer/Por Ruta.mp3")
        val byTitle = song(2, "Por Título", artist = "Artista")
        val byRaw = song(3, "Por Raw", source = "Audius", rawTrackId = "raw_3")
        val notDownloaded = song(4, "No Descargada")
        val records = listOf(
            record(trackId = "x1", title = "Otro Nombre", localPath = "/storage/Music/DaVEPlayer/Por Ruta.mp3", fileName = "Por Ruta.mp3", downloadedAt = 10L),
            record(trackId = "x2", title = "Por Titulo", artist = "Artista", downloadedAt = 20L),
            record(trackId = "x3", rawTrackId = "raw_3", title = "Por Raw", artist = "Artista", downloadedAt = 30L)
        )
        val result = CuadernoReglasLogic.descargadas(
            listOf(byPath, byTitle, byRaw, notDownloaded),
            records
        )
        assertEquals(setOf("Por Ruta", "Por Título", "Por Raw"), result.map { it.title }.toSet())
        assertEquals("Por Raw", result.first().title) // downloadedAt más reciente
        assertTrue(CuadernoReglasLogic.descargadas(listOf(notDownloaded), records).isEmpty())
    }

    @Test
    fun `mas escuchadas orders by plays then listened time then title tie break`() {
        val a = song(1, "Zeta")
        val b = song(2, "Alfa")
        val c = song(3, "Beta")
        val d = song(4, "Gamma")
        val e = song(5, "Nunca")
        val counts = mapOf(1L to 3, 2L to 3, 3L to 5, 4L to 0, 5L to 0)
        val hist = listOf(
            history("1", "Zeta", listenedMs = 100_000L),
            history("2", "Alfa", listenedMs = 100_000L),
            history("4", "Gamma", listenedMs = 50_000L)
        )
        val result = CuadernoReglasLogic.masEscuchadas(
            listOf(a, b, c, d, e),
            playCountProvider = { counts[it] ?: 0 },
            history = hist
        )
        assertEquals(listOf("Beta", "Alfa", "Zeta", "Gamma"), result.map { it.title })
        assertFalse(result.contains(e))
        assertTrue(CuadernoReglasLogic.masEscuchadas(listOf(a), { 0 }, emptyList()).isEmpty())
    }

    @Test
    fun `dedupe uses stable key source plus raw id or title artist`() {
        val a1 = song(1, "Misma", source = "Audius", rawTrackId = "raw_1")
        val a2 = song(2, "Misma (alt)", source = "Audius", rawTrackId = "raw_1")
        val b1 = song(3, "Título", artist = "Artista", source = "Local")
        val b2 = song(4, "titulo", artist = "ARTISTA", source = "Local")
        val c = song(5, "Título", artist = "Artista", source = "YouTube")
        val deduped = CuadernoReglasLogic.dedupe(listOf(a1, a2, b1, b2, c))
        assertEquals(listOf(1L, 3L, 5L), deduped.map { it.id })
        assertEquals("audius|raw:raw_1", CuadernoReglasLogic.stableTrackKey(a1))
        assertEquals("local|ta:cuarenta|artista", CuadernoReglasLogic.stableTrackKey(song(9, "Cuarenta", artist = "Artista")))
    }

    @Test
    fun `all rules return empty when there is no data`() {
        val input = CuadernoReglasInput(songs = listOf(song(1, "Sola")))
        val all = CuadernoReglasLogic.buildAll(input)
        assertEquals(CuadernoRegla.values().toList(), all.keys.toList())
        assertTrue(all.values.all { it.isEmpty() })
        assertEquals("// SIN PISTAS — REGLA VACÍA", CUADERNO_EMPTY_LABEL)
        assertTrue(CuadernoReglasLogic.buildAll(CuadernoReglasInput()).values.all { it.isEmpty() })
    }

    // ---------------------------------------------------------------------
    // Persistencia Condenados
    // ---------------------------------------------------------------------

    @Test
    fun `condenados store persists skips and dedupes incrementing count`() {
        val prefs = InMemorySharedPreferences()
        val store = CondenadosStore(prefs, clock = { 5_000L })
        store.recordSkip(
            PlayerEvent.SkipBeforeFortySeconds(trackId = "raw_1", title = "Tema", positionMs = 12_000L),
            artist = "Artista",
            skippedAt = 1_000L
        )
        store.recordSkip(
            PlayerEvent.SkipBeforeFortySeconds(trackId = "raw_1", title = "Tema", positionMs = 20_000L),
            artist = "Artista",
            skippedAt = 2_000L
        )
        val entries = store.getAll()
        assertEquals(1, entries.size)
        assertEquals(2, entries.single().count)
        assertEquals(20_000L, entries.single().positionMs)
        assertEquals(2_000L, entries.single().skippedAt)

        // Otra instancia sobre las mismas prefs lee lo persistido.
        val restored = CondenadosStore(prefs).getAll()
        assertEquals(entries, restored)

        // El codec tolera JSON inválido.
        assertTrue(CondenadosCodec.decode("no-json").isEmpty())
        assertTrue(CondenadosCodec.decode(null).isEmpty())

        store.clear()
        assertTrue(store.getAll().isEmpty())
    }

    @Test
    fun `condenados store event overload uses clock and empty artist fallback`() {
        val prefs = InMemorySharedPreferences()
        val store = CondenadosStore(prefs, clock = { 9_999L })
        val updated = store.recordSkip(
            PlayerEvent.SkipBeforeFortySeconds(trackId = "abc", title = "Pista", positionMs = 3_000L)
        )
        assertEquals(9_999L, updated.single().skippedAt)
        assertEquals("abc", updated.single().trackId)
        assertEquals(1, updated.single().count)
    }
}
