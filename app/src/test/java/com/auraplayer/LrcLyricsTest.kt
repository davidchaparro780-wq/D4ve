package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.LrcParser
import com.auraplayer.data.repository.LrcRemoteClient
import com.auraplayer.data.repository.LyricsSource
import com.auraplayer.data.repository.OfflineDownloadRecord
import com.auraplayer.data.repository.RemoteLyrics
import com.auraplayer.data.repository.SyncedLyricsManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LrcLyricsTest {

    private fun song(
        id: Long = 1L,
        title: String = "Tema (Remix)",
        artist: String = "Artista",
        durationMs: Long = 200_000L,
        path: String = "",
        rawTrackId: String = "",
        source: String = "Local"
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        duration = durationMs,
        uri = TestUri("test://track/$id"),
        path = path,
        rawTrackId = rawTrackId,
        source = source
    )

    private class CountingRemote(
        var getResult: RemoteLyrics? = null,
        var searchResult: RemoteLyrics? = null,
        var throwOnGet: Boolean = false,
        var throwOnSearch: Boolean = false
    ) : LrcRemoteClient {
        var getCalls = 0
        var searchCalls = 0
        override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? {
            getCalls++
            if (throwOnGet) throw IllegalStateException("network down")
            return getResult
        }

        override suspend fun search(query: String): RemoteLyrics? {
            searchCalls++
            if (throwOnSearch) throw IllegalStateException("network down")
            return searchResult
        }
    }

    private fun tempDir(): File = Files.createTempDirectory("dave-lyrics-test").toFile()

    private fun manager(
        root: File,
        remote: LrcRemoteClient = CountingRemote(),
        records: List<OfflineDownloadRecord> = emptyList()
    ) = SyncedLyricsManager(
        context = TempTestContext(root),
        cacheDir = File(root, "synced_lyrics"),
        offlineRecordsProvider = { records },
        remoteClient = remote,
        prefs = InMemorySharedPreferences()
    )

    // ---------------------------------------------------------------------
    // Parser LRC
    // ---------------------------------------------------------------------

    @Test
    fun `parser reads centiseconds milliseconds and seconds timestamps`() {
        val parsed = LrcParser.parse(
            """
            [00:01.50]Hola
            [01:02.345]Mundo
            [00:03]Tres
            """.trimIndent()
        )
        assertEquals(3, parsed.lines.size)
        assertEquals(1500L, parsed.lines[0].timeMs)
        assertEquals("Hola", parsed.lines[0].text)
        assertEquals(3000L, parsed.lines[1].timeMs)
        assertEquals("Tres", parsed.lines[1].text)
        assertEquals(62_345L, parsed.lines[2].timeMs)
        assertEquals("Mundo", parsed.lines[2].text)
        assertTrue(parsed.hasTimedLines)
    }

    @Test
    fun `parser expands multiple timestamps per line and sorts by time`() {
        val parsed = LrcParser.parse(
            """
            [00:20.00][00:10.00]Estribillo
            [00:05.00]Intro
            """.trimIndent()
        )
        assertEquals(listOf(5000L, 10_000L, 20_000L), parsed.lines.map { it.timeMs })
        assertEquals(listOf("Intro", "Estribillo", "Estribillo"), parsed.lines.map { it.text })
    }

    @Test
    fun `parser reads metadata case insensitive and applies offset with clamp`() {
        val parsed = LrcParser.parse(
            """
            [TI:Tema]
            [ar:Artista]
            [al:Álbum]
            [offset:500]
            [00:01.00]Uno
            [00:00.10]Cero
            """.trimIndent()
        )
        assertEquals("Tema", parsed.metadata["ti"])
        assertEquals("Artista", parsed.metadata["ar"])
        assertEquals("Álbum", parsed.metadata["al"])
        assertEquals(500L, parsed.offsetMs)
        assertEquals(600L, parsed.lines[0].timeMs)
        assertEquals(1500L, parsed.lines[1].timeMs)

        val negative = LrcParser.parse("[offset:-2000]\n[00:01.00]Tarde")
        assertEquals(0L, negative.lines.single().timeMs)
    }

    @Test
    fun `parser ignores malformed timestamps and invalid seconds`() {
        val parsed = LrcParser.parse(
            """
            [00:10.00]Buena
            [00:99.00]Segundos inválidos
            [aa:bb]No timestamp
            [01:02.1234]Fracción inválida
            [00:20.00][00:xx]Mixta inválida
            [00:30.00]Otra buena
            """.trimIndent()
        )
        assertEquals(listOf("Buena", "Otra buena"), parsed.lines.map { it.text })
        assertEquals(listOf(10_000L, 30_000L), parsed.lines.map { it.timeMs })
        assertTrue(parsed.plainLines.isEmpty())
    }

    @Test
    fun `parser falls back to plain text when no timed lines exist`() {
        val parsed = LrcParser.parse(
            """
            [Verse 1]
            Primera línea
            Segunda línea
            """.trimIndent()
        )
        assertTrue(parsed.lines.isEmpty())
        assertFalse(parsed.isEmpty)
        assertEquals(listOf("[Verse 1]", "Primera línea", "Segunda línea"), parsed.plainLines)
    }

    @Test
    fun `active line lookup returns last line at or before position`() {
        val lines = LrcParser.parse("[00:05.00]A\n[00:10.00]B\n[00:20.00]C").lines
        assertEquals(-1, LrcParser.activeLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.activeLineIndex(lines, 4999L))
        assertEquals(0, LrcParser.activeLineIndex(lines, 5000L))
        assertEquals(1, LrcParser.activeLineIndex(lines, 15_000L))
        assertEquals(2, LrcParser.activeLineIndex(lines, 99_000L))
        assertEquals(-1, LrcParser.activeLineIndex(emptyList(), 1000L))
    }

    // ---------------------------------------------------------------------
    // Resolución offline / caché / online
    // ---------------------------------------------------------------------

    @Test
    fun `offline sidecar next to audio wins over cache and remote`() = runBlocking {
        val root = tempDir()
        try {
            val audio = File(root, "cancion.mp3").apply { writeText("fake-audio") }
            val lrc = File(root, "cancion.lrc").apply { writeText("[00:01.00]Offline\n[00:02.00]Primero") }
            assertTrue(lrc.exists())
            val remote = CountingRemote(getResult = RemoteLyrics(syncedLyrics = "[00:09.00]Online"))
            val mgr = manager(root, remote)
            val doc = mgr.fetchLyricsDocument(song(path = audio.absolutePath))
            assertTrue(doc.isSynced)
            assertEquals(LyricsSource.OFFLINE_SIDECAR, doc.source)
            assertEquals(listOf("Offline", "Primero"), doc.lines.map { it.text })
            assertEquals(0, remote.getCalls)
            assertEquals(0, remote.searchCalls)
            // Se persiste en caché por fingerprint+fuente.
            val fp = mgr.fingerprintFor(song(path = audio.absolutePath))
            assertTrue(File(root, "synced_lyrics/lyrics_${fp}_offline_sidecar.json").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `offline index record sidecar is resolved by track id and local path`() = runBlocking {
        val root = tempDir()
        try {
            val downloadDir = File(root, "downloads").apply { mkdirs() }
            val audio = File(downloadDir, "Artista - Tema.mp3").apply { writeText("audio") }
            File(downloadDir, "Artista - Tema.lrc").writeText("[00:03.00]Desde índice offline")
            val record = OfflineDownloadRecord(
                trackId = "audius_1",
                rawTrackId = "raw_1",
                title = "Tema",
                artist = "Artista",
                localUri = "file://${audio.absolutePath}",
                localPath = audio.absolutePath,
                fileName = audio.name
            )
            val remote = CountingRemote(getResult = RemoteLyrics(syncedLyrics = "[00:05.00]Online"))
            val mgr = manager(root, remote, records = listOf(record))
            val doc = mgr.fetchLyricsDocument(
                song(title = "Tema", artist = "Artista", rawTrackId = "raw_1", source = "Audius")
            )
            assertEquals(LyricsSource.OFFLINE_SIDECAR, doc.source)
            assertEquals("Desde índice offline", doc.lines.single().text)
            assertEquals(0, remote.getCalls)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `online get is used and cached for next fetch without network`() = runBlocking {
        val root = tempDir()
        try {
            val remote = CountingRemote(
                getResult = RemoteLyrics(syncedLyrics = "[00:01.00]Get line", plainLyrics = "plain")
            )
            val mgr = manager(root, remote)
            val s = song(id = 7L, title = "Tema", artist = "Artista")
            val first = mgr.fetchLyricsDocument(s)
            assertEquals(LyricsSource.LRCLIB_GET, first.source)
            assertTrue(first.isSynced)
            assertEquals("Get line", first.lines.single().text)
            assertEquals(1, remote.getCalls)
            assertEquals(0, remote.searchCalls)
            val fp = mgr.fingerprintFor(s)
            assertTrue(File(root, "synced_lyrics/lyrics_${fp}_lrclib_get.json").exists())

            // Nueva instancia (misma caché) con remoto que fallaría: debe servir caché.
            val failing = CountingRemote(throwOnGet = true, throwOnSearch = true)
            val mgr2 = manager(root, failing)
            val cached = mgr2.fetchLyricsDocument(s)
            assertEquals(LyricsSource.LRCLIB_GET, cached.source)
            assertEquals("Get line", cached.lines.single().text)
            assertEquals(0, failing.getCalls)
            assertEquals(0, failing.searchCalls)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `search fallback is used when get misses or errors`() = runBlocking {
        val root = tempDir()
        try {
            val remote = CountingRemote(
                getResult = null,
                searchResult = RemoteLyrics(syncedLyrics = "[00:02.00]Search line")
            )
            val mgr = manager(root, remote)
            val doc = mgr.fetchLyricsDocument(song(id = 8L))
            assertEquals(LyricsSource.LRCLIB_SEARCH, doc.source)
            assertEquals("Search line", doc.lines.single().text)
            assertEquals(1, remote.getCalls)
            assertEquals(1, remote.searchCalls)

            // get lanza error y search responde: debe recuperar por search.
            val root2 = tempDir()
            try {
                val remote2 = CountingRemote(
                    throwOnGet = true,
                    searchResult = RemoteLyrics(syncedLyrics = "[00:02.00]Tras error")
                )
                val mgr2 = manager(root2, remote2)
                val doc2 = mgr2.fetchLyricsDocument(song(id = 9L, title = "Otra"))
                assertEquals(LyricsSource.LRCLIB_SEARCH, doc2.source)
                assertEquals("Tras error", doc2.lines.single().text)
            } finally {
                root2.deleteRecursively()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `get plain only is upgraded by synced search result`() = runBlocking {
        val root = tempDir()
        try {
            val remote = CountingRemote(
                getResult = RemoteLyrics(plainLyrics = "Solo texto plano"),
                searchResult = RemoteLyrics(syncedLyrics = "[00:01.00]Sincronizada")
            )
            val mgr = manager(root, remote)
            val doc = mgr.fetchLyricsDocument(song(id = 10L))
            assertEquals(LyricsSource.LRCLIB_SEARCH, doc.source)
            assertTrue(doc.isSynced)
            assertEquals("Sincronizada", doc.lines.single().text)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `plain lyrics fallback keeps lines and no synced highlight`() = runBlocking {
        val root = tempDir()
        try {
            val remote = CountingRemote(
                getResult = RemoteLyrics(plainLyrics = "Línea uno\n\nLínea dos"),
                searchResult = null
            )
            val mgr = manager(root, remote)
            val doc = mgr.fetchLyricsDocument(song(id = 11L))
            assertFalse(doc.isSynced)
            assertTrue(doc.lines.isEmpty())
            assertEquals(listOf("Línea uno", "Línea dos"), doc.plainLines)
            assertEquals(LyricsSource.LRCLIB_GET, doc.source)
            assertFalse(doc.isEmpty)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `network errors return empty document and manual search works`() = runBlocking {
        val root = tempDir()
        try {
            val failing = CountingRemote(throwOnGet = true, throwOnSearch = true)
            val mgr = manager(root, failing)
            val empty = mgr.fetchLyricsDocument(song(id = 12L))
            assertTrue(empty.isEmpty)
            assertNull(empty.source)
            assertTrue(mgr.searchLyricsDocument("Artista", "Tema").isEmpty)

            val ok = CountingRemote(searchResult = RemoteLyrics(syncedLyrics = "[00:04.00]Manual"))
            val mgrOk = manager(root, ok)
            val manual = mgrOk.searchLyricsDocument("Artista", "Tema")
            assertEquals(LyricsSource.MANUAL, manual.source)
            assertEquals("Manual", manual.lines.single().text)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `legacy cache file is still honored`() = runBlocking {
        val root = tempDir()
        try {
            val remote = CountingRemote(getResult = RemoteLyrics(syncedLyrics = "[00:09.00]Online"))
            val mgr = manager(root, remote)
            mgr.saveSyncedLyrics(5L, "[00:01.00]Legado")
            val doc = mgr.fetchLyricsDocument(song(id = 5L))
            assertEquals("Legado", doc.lines.single().text)
            assertEquals(0, remote.getCalls)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `cancelling fetch propagates cancellation and writes no cache`() = runBlocking {
        val root = tempDir()
        try {
            val started = CompletableDeferred<Unit>()
            val remote = object : LrcRemoteClient {
                override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? {
                    started.complete(Unit)
                    awaitCancellation()
                }

                override suspend fun search(query: String): RemoteLyrics? = null
            }
            val mgr = manager(root, remote)
            val s = song(id = 21L)
            val job = launch(Dispatchers.Default) { mgr.fetchLyricsDocument(s) }
            started.await()
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            assertNull(mgr.getCachedDocument(s))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `fingerprint is stable across punctuation and accents`() {
        val mgr = manager(tempDir())
        val a = mgr.fingerprint("Canción (Remix)", "Artista", 180_000L)
        val b = mgr.fingerprint("cancion", "ARTISTA", 180_500L)
        assertEquals(a, b)
        assertNotNull(a)
        assertEquals(24, a.length)
    }
}
