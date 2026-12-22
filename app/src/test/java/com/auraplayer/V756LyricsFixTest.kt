package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.LrcParser
import com.auraplayer.data.repository.LrcRemoteClient
import com.auraplayer.data.repository.LyricsDocument
import com.auraplayer.data.repository.LyricsSource
import com.auraplayer.data.repository.RemoteLyrics
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.data.repository.toSongLyrics
import com.auraplayer.util.LyricsOffsetLogic
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones de letras 7.5.6: recarga entre pistas online, caché sin colisiones y seguimiento LRC. */
class V756LyricsFixTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun song(
        id: Long = -1L,
        title: String = "Tema",
        artist: String = "Artista",
        durationMs: Long = 200_000L,
        rawTrackId: String = ""
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = durationMs,
        uri = TestUri("test://track/$title"),
        rawTrackId = rawTrackId
    )

    private class CountingRemote(
        var getResult: RemoteLyrics? = null
    ) : LrcRemoteClient {
        var getCalls = 0
        override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? {
            getCalls++
            return getResult
        }
        override suspend fun search(query: String): RemoteLyrics? = null
    }

    private fun manager(root: File, remote: LrcRemoteClient = CountingRemote()) = SyncedLyricsManager(
        context = TempTestContext(root),
        cacheDir = File(root, "synced_lyrics"),
        remoteClient = remote,
        prefs = InMemorySharedPreferences()
    )

    @Test
    fun `seek a linea respeta el retardo configurado`() {
        assertEquals(10_000L, LyricsOffsetLogic.seekPositionForLine(10_000L, 0L))
        assertEquals(10_500L, LyricsOffsetLogic.seekPositionForLine(10_000L, 500L))
        assertEquals(9_500L, LyricsOffsetLogic.seekPositionForLine(10_000L, -500L))
        assertEquals(0L, LyricsOffsetLogic.seekPositionForLine(200L, -500L))
    }

    @Test
    fun `clave de pista online no colisiona entre canciones`() {
        val a = LyricsOffsetLogic.trackKey(-1L, "raw_a", "Canción A", "Artista", 180_000L)
        val b = LyricsOffsetLogic.trackKey(-1L, "raw_b", "Canción B", "Artista", 180_000L)
        assertNotEquals(a, b)
        assertEquals(a, LyricsOffsetLogic.trackKey(-1L, "raw_a", "Otro título", "Otro", 1L))

        val localA = LyricsOffsetLogic.trackKey(42L, "", "A", "X", 1000L)
        val localB = LyricsOffsetLogic.trackKey(43L, "", "A", "X", 1000L)
        assertNotEquals(localA, localB)

        val fpA = LyricsOffsetLogic.trackKey(-1L, "", "Tema", "Artista", 200_000L)
        val fpB = LyricsOffsetLogic.trackKey(-1L, "", "Otro", "Artista", 200_000L)
        assertNotEquals(fpA, fpB)
        assertTrue(fpA.startsWith("fp_"))
    }

    @Test
    fun `convierte documento a letras de UI conservando sincronia y texto plano`() {
        val synced = LyricsDocument(
            lines = listOf(com.auraplayer.data.repository.LyricLine(1000L, "Hola")),
            isSynced = true
        ).toSongLyrics()
        assertNotNull(synced)
        assertTrue(synced!!.isSynced)
        assertEquals(listOf("Hola"), synced.lines.map { it.text })

        val plain = LyricsDocument(
            plainLines = listOf("Uno", "Dos"),
            isSynced = false
        ).toSongLyrics()
        assertNotNull(plain)
        assertFalse(plain!!.isSynced)
        assertTrue(plain.lines.isEmpty())
        assertEquals("Uno\nDos", plain.plainLyrics)

        assertNull(LyricsDocument.EMPTY.toSongLyrics())
    }

    @Test
    fun `parser tolera BOM y limpia marcas de tiempo mejoradas`() {
        val parsed = LrcParser.parse("\uFEFF[00:10.00]Hola <00:11.00>mundo\n[00:05.00]Inicio")
        assertEquals(listOf(5000L, 10_000L), parsed.lines.map { it.timeMs })
        assertEquals(listOf("Inicio", "Hola mundo"), parsed.lines.map { it.text })
    }

    @Test
    fun `pistas online con id menos uno no comparten cache ni lrc global`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-online").toFile()
        try {
            val remote = CountingRemote(RemoteLyrics(syncedLyrics = "[00:01.00]Primera"))
            val mgr = manager(root, remote)
            val a = song(title = "Primera", durationMs = 100_000L, rawTrackId = "a")
            val docA = mgr.fetchLyricsDocument(a)
            assertEquals("Primera", docA.lines.single().text)
            assertFalse(File(root, "synced_lyrics/lrc_-1.lrc").exists())

            remote.getResult = RemoteLyrics(syncedLyrics = "[00:02.00]Segunda")
            val b = song(title = "Segunda", durationMs = 200_000L, rawTrackId = "b")
            val docB = mgr.fetchLyricsDocument(b)
            assertEquals("Segunda", docB.lines.single().text)
            assertEquals("Primera", mgr.getCachedDocument(a)?.lines?.single()?.text)
            assertEquals("Segunda", mgr.getCachedDocument(b)?.lines?.single()?.text)
            assertFalse(File(root, "synced_lyrics/lrc_-1.lrc").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `rescate cercano por titulo artista y duracion aproximada`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-nearby").toFile()
        try {
            val remote = CountingRemote(RemoteLyrics(syncedLyrics = "[00:01.00]Rescatada"))
            val mgr = manager(root, remote)
            val original = song(id = 11L, title = "Canción (Remix)", artist = "Artista", durationMs = 200_000L)
            assertEquals("Rescatada", mgr.fetchLyricsDocument(original).lines.single().text)
            // 202s cae fuera de la huella exacta (200s) pero dentro de la tolerancia ±5s.
            val nearby = mgr.getCachedDocument(original.copy(id = -1L, duration = 202_000L))
            assertEquals("Rescatada", nearby?.lines?.single()?.text)

            val other = mgr.getCachedDocument(original.copy(id = -1L, title = "Otra canción", duration = 200_000L))
            assertNull(other)
            val tooFar = mgr.getCachedDocument(original.copy(id = -1L, duration = 206_000L))
            assertNull(tooFar)
            val wayTooFar = mgr.getCachedDocument(original.copy(id = -1L, duration = 220_000L))
            assertNull(wayTooFar)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `cache legado se lee para id local pero nunca para id negativo`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-legacy").toFile()
        try {
            val legacyDir = File(root, "lyrics").apply { mkdirs() }
            File(legacyDir, "5.json").writeText("{\"syncedLyrics\":\"[00:01.00]Legado local\",\"plainLyrics\":\"\"}")
            File(legacyDir, "-1.json").writeText("{\"syncedLyrics\":\"[00:01.00]Contaminada\",\"plainLyrics\":\"\"}")
            val mgr = manager(root)
            assertEquals("Legado local", mgr.getCachedDocument(song(id = 5L))?.lines?.single()?.text)
            assertNull(mgr.getCachedDocument(song(id = -1L, title = "Otra", rawTrackId = "x")))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `vista principal recarga letras por clave completa y permite reintentar`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        listOf(
            "val syncedLyricsManager = remember { SyncedLyricsManager.getInstance(context) }",
            "val lyricsTrackKey = remember(",
            "MediaIdentity.trackKey(it)",
            "LyricsViewModel.factory(syncedLyricsManager)",
            "lyricsViewModel.loadSong(currentMedia)",
            "lyrics = lyricsUiState.songLyrics",
            "isLoadingLyrics = lyricsUiState.isLoading",
            "lyricsViewModel = lyricsViewModel"
        ).forEach { token ->
            assertTrue("Falta '$token' en MainActivity", main.contains(token))
        }
        assertFalse(main.contains("lyrics = lyricsManager.getLyrics(song)"))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "lyricsViewModel: LyricsViewModel",
            "MediaIdentity.trackKey(currentMedia)",
            "Reintentar búsqueda",
            "Buscar letra",
            "showSyncedLyricsDialog = true",
            "lyricsViewModel.reload()",
            "LaunchedEffect(activeIndex, lyrics.lines)",
            "listState.animateScrollBy(delta)",
            "LyricsOffsetLogic.seekPositionForLine(",
            "lyricsViewModel.setTranslationEnabled(",
            "lyricsUiState.translations"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", player.contains(token))
        }

        val dialog = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        assertTrue(dialog.contains("LaunchedEffect(activeIndex, autoScrollPaused, document.isSynced, reduced, songKey, document)"))
        assertTrue(dialog.contains("LyricsOffsetLogic.seekPositionForLine("))
        assertTrue(dialog.contains("lyricsViewModel: LyricsViewModel"))
        assertTrue(dialog.contains("lyricsViewModel.loadSong(song)"))
    }

    @Test
    fun `fachada de letras delega en el gestor unificado y la biblioteca busca por pista`() {
        val facade = mainSource("com/auraplayer/data/repository/LyricsManager.kt")
        listOf(
            "private val delegate = SyncedLyricsManager(context)",
            "delegate.fetchLyricsDocument(song).toSongLyrics()",
            "fun LyricsDocument.toSongLyrics(): SongLyrics?",
            "fun hasCachedLyricsMatching(song: MediaModel, query: String): Boolean"
        ).forEach { token ->
            assertTrue("Falta '$token' en LyricsManager", facade.contains(token))
        }
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        assertTrue(music.contains("lyricsManager.hasCachedLyricsMatching(it, searchQuery)"))

        val synced = mainSource("com/auraplayer/data/repository/SyncedLyricsManager.kt")
        listOf(
            "private fun findNearbyCachedDocument(song: MediaModel): LyricsDocument?",
            "put(\"durationMs\", song.duration)",
            "if (songId <= 0L) return",
            "if (!syncedRaw.isNullOrBlank() && song.id > 0L)",
            "private val legacyJsonDir: File"
        ).forEach { token ->
            assertTrue("Falta '$token' en SyncedLyricsManager", synced.contains(token))
        }
    }

    @Test
    fun `version actual y novedades de letras configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 287"))
        assertTrue(gradle.contains("versionName = \"7.5.11\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Letras que siguen la música\" to"))
        assertTrue(enhancements.contains("\"Reintentar y buscar letra\" to"))
        assertTrue(enhancements.contains("\"Caché de letras sin colisiones\" to"))
    }
}
