package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaIdentity
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.stableMediaId
import com.auraplayer.data.repository.LrcRemoteClient
import com.auraplayer.data.repository.LyricsSource
import com.auraplayer.data.repository.RemoteLyrics
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.ui.viewmodel.LyricsUiState
import com.auraplayer.ui.viewmodel.LyricsViewModel
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Regresiones 7.5.7: identidad estable online y ViewModel único de letras. */
@OptIn(ExperimentalCoroutinesApi::class)
class V757LyricsUnifiedTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun song(
        id: Long,
        title: String,
        artist: String = "Artista",
        durationMs: Long = 180_000L,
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

    private class FakeRemote : LrcRemoteClient {
        var getCalls = 0
        var searchCalls = 0
        var searchResult: RemoteLyrics? = RemoteLyrics(syncedLyrics = "[00:02.00]Manual")

        override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? {
            getCalls++
            return RemoteLyrics(syncedLyrics = "[00:01.00]Letra $title")
        }

        override suspend fun search(query: String): RemoteLyrics? {
            searchCalls++
            return searchResult
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `id online es determinista negativo y no colisiona con locales ni entre pistas`() {
        val shared = OnlineTrack(
            id = "yt_video_1",
            title = "Tema",
            artist = "Artista",
            album = "Album",
            durationSec = 180,
            audioUrl = "https://cdn/stream",
            coverUrl = ""
        )
        val first = shared.stableMediaId("https://cdn/resolved-a")
        val second = shared.stableMediaId("https://cdn/resolved-b")
        assertEquals(first, second)
        assertTrue(first < -1L)
        assertEquals(first, MediaIdentity.onlineId(
            source = shared.source,
            realSourceName = shared.realSourceName,
            rawTrackId = shared.rawTrackId,
            streamUrl = "https://otra-url",
            title = "Otro título",
            artist = "Otro artista",
            durationMs = 1L
        ))

        val otherRaw = shared.copy(id = "yt_video_2", rawTrackId = "yt_video_2").stableMediaId()
        assertNotEquals(first, otherRaw)

        val sourceA = shared.copy(source = "YouTube", realSourceName = "youtube", rawTrackId = "same").stableMediaId()
        val sourceB = shared.copy(source = "Audius", realSourceName = "audius", rawTrackId = "same").stableMediaId()
        assertNotEquals(sourceA, sourceB)

        val noRawA = shared.copy(rawTrackId = "", source = "Deezer", title = "Uno").stableMediaId()
        val noRawB = shared.copy(rawTrackId = "", source = "Deezer", title = "Dos").stableMediaId()
        assertNotEquals(noRawA, noRawB)
        assertTrue(noRawA < -1L)
    }

    @Test
    fun `mediaItemId viaja de ida y vuelta y conserva ids locales`() {
        assertEquals("42", MediaIdentity.mediaItemId(42L))
        assertEquals(42L, MediaIdentity.parseId("42"))
        val onlineId = OnlineTrack(
            id = "audius_x",
            title = "T",
            artist = "A",
            album = "",
            durationSec = 30,
            audioUrl = "https://x",
            coverUrl = ""
        ).stableMediaId()
        val mediaId = MediaIdentity.mediaItemId(onlineId)
        assertTrue(mediaId.startsWith("online_"))
        assertEquals(onlineId, MediaIdentity.parseId(mediaId))
        assertNull(MediaIdentity.parseId("online_12345"))
        assertNull(MediaIdentity.parseId("online_retry_123"))
        assertNull(MediaIdentity.parseId("queue_abc"))
        assertNull(MediaIdentity.parseId(null))
    }

    @Test
    fun `clave de pista online usa id estable cuando no hay raw`() {
        val a = MediaIdentity.trackKey(MediaIdentity.onlineId("Y", "youtube", "r1", "", "A", "B", 1000), "", "A", "B", 1000)
        val b = MediaIdentity.trackKey(MediaIdentity.onlineId("Y", "youtube", "r2", "", "A", "B", 1000), "", "A", "B", 1000)
        assertNotEquals(a, b)
        assertTrue(a.startsWith("online_"))
        // Con rawTrackId se conserva la clave histórica para no perder offsets.
        assertEquals("raw_abc", MediaIdentity.trackKey(-99L, "abc", "A", "B", 1000L))
        assertEquals("id_7", MediaIdentity.trackKey(7L, "abc", "A", "B", 1000L))
    }

    @Test
    fun `ViewModel carga una vez por pista, traduce, busca manual y limpia`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-vm").toFile()
        try {
            val remote = FakeRemote()
            val manager = SyncedLyricsManager(
                context = TempTestContext(root),
                cacheDir = File(root, "synced_lyrics"),
                remoteClient = remote,
                prefs = InMemorySharedPreferences()
            )
            val viewModel = LyricsViewModel(manager) { lines ->
                lines.associateWith { "ES:$it" }
            }
            val songA = song(id = -101L, title = "Alfa", rawTrackId = "raw_a")
            val songB = song(id = -102L, title = "Beta", rawTrackId = "raw_b")

            viewModel.loadSong(songA)
            val stateA = withTimeout(5_000) {
                viewModel.uiState.first { it.trackKey.isNotEmpty() && !it.isLoading }
            }
            assertEquals("[00:01.00]Letra Alfa", stateA.document.rawSynced)
            assertEquals("Letra Alfa", stateA.songLyrics?.lines?.single()?.text)
            assertFalse(stateA.error)
            assertEquals(1, remote.getCalls)

            // Repetir la misma pista no vuelve a consultar ni aunque se borre la caché.
            File(root, "synced_lyrics").listFiles()?.forEach { it.delete() }
            viewModel.loadSong(songA)
            delay(50)
            assertEquals(1, remote.getCalls)
            assertEquals("Letra Alfa", viewModel.uiState.value.songLyrics?.lines?.single()?.text)

            viewModel.loadSong(songB)
            val stateB = withTimeout(5_000) {
                viewModel.uiState.first {
                    it.trackKey == MediaIdentity.trackKey(songB) && !it.isLoading
                }
            }
            assertEquals("Letra Beta", stateB.songLyrics?.lines?.single()?.text)
            assertEquals(2, remote.getCalls)

            // Traducción compartida con la Página del Cuaderno.
            viewModel.setTranslationEnabled(true)
            val translated = withTimeout(5_000) {
                viewModel.uiState.first { it.translations.isNotEmpty() && !it.isTranslating }
            }
            assertEquals("ES:Letra Beta", translated.translations["Letra Beta"])

            // Búsqueda manual: actualiza documento, conserva traducción activa y cachea la letra.
            remote.searchResult = RemoteLyrics(syncedLyrics = "[00:03.00]Manual elegida")
            viewModel.searchManually("Artista", "Beta")
            val manual = withTimeout(5_000) {
                viewModel.uiState.first {
                    !it.manualSearching && it.document.lines.singleOrNull()?.text == "Manual elegida"
                }
            }
            assertEquals(LyricsSource.MANUAL, manual.document.source)
            assertEquals(1, remote.searchCalls)
            assertTrue(manual.translationEnabled)
            val cached = manager.getCachedDocument(songB)
            assertNotNull(cached)
            assertEquals("Manual elegida", cached?.lines?.singleOrNull()?.text)

            viewModel.clear()
            assertEquals(LyricsUiState(), viewModel.uiState.value)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `arquitectura de letras unificada sin fetches duplicados en UI`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        listOf(
            "LyricsViewModel.factory(syncedLyricsManager)",
            "val lyricsUiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()",
            "lyricsViewModel.loadSong(currentMedia)",
            "lyrics = lyricsUiState.songLyrics",
            "isLoadingLyrics = lyricsUiState.isLoading",
            "lyricsViewModel = lyricsViewModel"
        ).forEach { token ->
            assertTrue("Falta '$token' en MainActivity", main.contains(token))
        }
        assertFalse(main.contains("lyricsReloadCount"))
        assertFalse(main.contains("fetchLyricsDocument("))
        assertFalse(main.contains("LyricsManager(context)"))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "lyricsViewModel: LyricsViewModel",
            "val lyricsUiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()",
            "lyricsViewModel.reload()",
            "lyricsViewModel.setTranslationEnabled(",
            "lyricsViewModel = lyricsViewModel"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", player.contains(token))
        }
        assertFalse(player.contains("fetchLyricsDocument("))
        assertFalse(player.contains("batchTranslate("))

        val dialog = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        listOf(
            "lyricsViewModel: LyricsViewModel",
            "val uiState by lyricsViewModel.uiState.collectAsStateWithLifecycle()",
            "lyricsViewModel.loadSong(song)",
            "lyricsViewModel.reload()",
            "lyricsViewModel.searchManually(manualArtist, manualTitle)",
            "lyricsViewModel.setTranslationEnabled(!isTranslationEnabled)"
        ).forEach { token ->
            assertTrue("Falta '$token' en SyncedLyricsDialog", dialog.contains(token))
        }
        assertFalse(dialog.contains("fetchLyricsDocument("))
        assertFalse(dialog.contains("batchTranslate("))

        val vm = mainSource("com/auraplayer/ui/viewmodel/LyricsViewModel.kt")
        listOf(
            "lyricsManager.fetchLyricsDocument(song, forceRefresh)",
            "lyricsManager.searchLyricsDocument(cleanArtist, cleanTitle)",
            "lyricsManager.cacheManualDocument(song, result)",
            "LyricsTranslatorService.batchTranslate(lines)"
        ).forEach { token ->
            assertTrue("Falta '$token' en LyricsViewModel", vm.contains(token))
        }
    }

    @Test
    fun `version 7_5_7 y novedades de identidad y letras configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 286"))
        assertTrue(gradle.contains("versionName = \"7.5.10\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Identidad online estable\" to"))
        assertTrue(enhancements.contains("\"Letras con estado único\" to"))
        assertTrue(enhancements.contains("\"Búsqueda manual recordada\" to"))
    }
}
