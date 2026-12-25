package com.auraplayer

import com.auraplayer.data.repository.LyricsCachePolicy
import com.auraplayer.data.repository.LyricsMatchScorer
import com.auraplayer.data.repository.RemoteLyrics
import com.auraplayer.data.repository.SyncedLyricsManager
import com.auraplayer.util.LyricsOffsetLogic
import com.auraplayer.util.LyricsOffsetStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.19: tamaño de letra por pista, caché de letras acotada y mejor coincidencia. */
class V7619LyricsCacheFontTest {

    @Test
    fun `tamano de letra se limita por pista y persiste con el retardo`() {
        assertEquals(1.0f, LyricsOffsetLogic.normalizeFontSize(0.2f), 0.0001f)
        assertEquals(1.0f, LyricsOffsetLogic.normalizeFontSize(Float.NaN), 0.0001f)
        assertEquals(1.6f, LyricsOffsetLogic.normalizeFontSize(9f), 0.0001f)
        assertEquals(1.15f, LyricsOffsetLogic.adjustFontSize(1.0f, 0.15f), 0.0001f)
        assertEquals(1.6f, LyricsOffsetLogic.adjustFontSize(1.55f, 0.15f), 0.0001f)
        assertEquals(1.0f, LyricsOffsetLogic.adjustFontSize(1.05f, -0.15f), 0.0001f)

        val prefs = InMemorySharedPreferences()
        val store = LyricsOffsetStore(TempTestContext(Files.createTempDirectory("dave-font-store").toFile(), prefs))
        assertEquals(1.0f, store.getFontSize("song_a"), 0.0001f)
        store.setFontSize("song_a", 1.45f)
        store.setFontSize("song_b", 1.15f)
        store.set("song_a", 1500L)
        assertEquals(1.45f, store.getFontSize("song_a"), 0.0001f)
        assertEquals(1.15f, store.getFontSize("song_b"), 0.0001f)
        assertEquals(1500L, store.get("song_a"))
        assertEquals(0L, store.get("song_b"))
        assertEquals(1.45f, prefs.getFloat("size_song_a", 0f), 0.0001f)

        // Volver a 1,0x limpia la clave para no dejar basura; los valores inválidos se limitan.
        store.setFontSize("song_a", 0.1f)
        assertEquals(1.0f, store.getFontSize("song_a"), 0.0001f)
        assertFalse(prefs.contains("size_song_a"))
        store.setFontSize("song_b", 4.0f)
        assertEquals(1.6f, store.getFontSize("song_b"), 0.0001f)
    }

    @Test
    fun `politica de cache caduca por edad y respeta limite de archivos y bytes`() {
        val now = 5_000_000_000L
        val day = 24L * 60L * 60L * 1000L
        assertTrue(LyricsCachePolicy.isExpired(now - 31L * day, now))
        assertFalse(LyricsCachePolicy.isExpired(now - 10L * day, now))
        assertFalse(LyricsCachePolicy.isExpired(0L, now))
        assertFalse(LyricsCachePolicy.isExpired(now + 1000L, now))

        fun entry(name: String, savedAt: Long, size: Long) =
            LyricsCachePolicy.Entry(File(name), savedAt, size)

        val entries = listOf(
            entry("old.json", now - 40L * day, 100L),
            entry("a.json", now - 3L * day, 100L),
            entry("b.json", now - 2L * day, 100L),
            entry("c.json", now - 1L * day, 100L),
            entry("new.json", now, 100L)
        )
        // Caducado + límite de archivos (2): se queda con los dos más recientes.
        val byFiles = LyricsCachePolicy.selectForDeletion(entries, now, maxFiles = 2)
        assertEquals(setOf("old.json", "a.json", "b.json"), byFiles.map { it.name }.toSet())

        // Límite de bytes (250): solo caben los dos más recientes de 100 bytes.
        val byBytes = LyricsCachePolicy.selectForDeletion(entries, now, maxFiles = 10, maxBytes = 250L)
        assertEquals(setOf("old.json", "a.json", "b.json"), byBytes.map { it.name }.toSet())

        // Sin caducidad ni límites no borra nada.
        assertTrue(
            LyricsCachePolicy.selectForDeletion(
                entries,
                now,
                maxFiles = 100,
                maxBytes = 1_000_000L,
                maxAgeMs = 365L * day
            ).isEmpty()
        )
    }

    @Test
    fun `puntuacion prefiere titulo artista duracion sincronia y evita versiones no pedidas`() {
        val exact = LyricsMatchScorer.score(
            candidateTitle = "La Luna",
            candidateArtist = "Aura",
            candidateDurationSec = 200L,
            candidateSynced = true,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        val remix = LyricsMatchScorer.score(
            candidateTitle = "La Luna (Remix)",
            candidateArtist = "Aura",
            candidateDurationSec = 200L,
            candidateSynced = true,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        assertTrue("La coincidencia exacta debe ganar al remix: $exact vs $remix", exact > remix)

        val askedRemix = LyricsMatchScorer.score(
            candidateTitle = "La Luna (Remix)",
            candidateArtist = "Aura",
            candidateDurationSec = 200L,
            candidateSynced = true,
            queryTitle = "La Luna (Remix)",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        assertTrue("Si se pide el remix, la versión remix debe sumar: $askedRemix", askedRemix > remix)

        val wrongArtist = LyricsMatchScorer.score(
            candidateTitle = "La Luna",
            candidateArtist = "Otro",
            candidateDurationSec = 200L,
            candidateSynced = true,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        assertTrue(exact > wrongArtist)

        val plainOnly = LyricsMatchScorer.score(
            candidateTitle = "La Luna",
            candidateArtist = "Aura",
            candidateDurationSec = 200L,
            candidateSynced = false,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        assertTrue("La letra sincronizada debe preferirse: $exact vs $plainOnly", exact > plainOnly)

        val closeDuration = LyricsMatchScorer.score(
            candidateTitle = "La Luna",
            candidateArtist = "Aura",
            candidateDurationSec = 201L,
            candidateSynced = true,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        val farDuration = LyricsMatchScorer.score(
            candidateTitle = "La Luna",
            candidateArtist = "Aura",
            candidateDurationSec = 260L,
            candidateSynced = true,
            queryTitle = "La Luna",
            queryArtist = "Aura",
            queryDurationSec = 200L
        )
        assertTrue(closeDuration > farDuration)
    }

    @Test
    fun `gestor poda cache caducada por archivos y lee solo entradas vigentes`() = runBlocking {
        val root = Files.createTempDirectory("dave-lyrics-cache").toFile()
        try {
            val cache = File(root, "synced_lyrics").apply { mkdirs() }
            val prefs = InMemorySharedPreferences()
            val manager = SyncedLyricsManager(
                context = TempTestContext(root, prefs),
                cacheDir = cache,
                remoteClient = object : com.auraplayer.data.repository.LrcRemoteClient {
                    override suspend fun getByTrack(title: String, artist: String, durationSec: Long): RemoteLyrics? = null
                    override suspend fun search(query: String): RemoteLyrics? = null
                },
                prefs = prefs
            )
            fun song(id: Long, title: String) = com.auraplayer.data.model.MediaModel(
                id = id,
                title = title,
                artist = "Aura",
                album = "Álbum",
                duration = 200_000L,
                uri = android.net.TestUri("test://track/$title")
            )
            val now = System.currentTimeMillis()
            val songVieja = song(id = 21L, title = "Vieja")
            val songNueva = song(id = 22L, title = "Nueva")
            val fpVieja = manager.fingerprintFor(songVieja)
            val fpNueva = manager.fingerprintFor(songNueva)
            val expired = File(cache, "lyrics_${fpVieja}_cache.json").apply {
                writeText(
                    JSONObject()
                        .put("title", "Vieja")
                        .put("artist", "Aura")
                        .put("durationMs", 200_000L)
                        .put("syncedLyrics", "[00:01.00]Vieja")
                        .put("plainLyrics", "")
                        .put("source", "CACHE")
                        .put("savedAt", now - 45L * 24L * 60L * 60L * 1000L)
                        .toString()
                )
            }
            val fresh = File(cache, "lyrics_${fpNueva}_cache.json").apply {
                writeText(
                    JSONObject()
                        .put("title", "Nueva")
                        .put("artist", "Aura")
                        .put("durationMs", 200_000L)
                        .put("syncedLyrics", "[00:02.00]Nueva")
                        .put("plainLyrics", "")
                        .put("source", "CACHE")
                        .put("savedAt", now)
                        .toString()
                )
            }
            val legacyOld = File(cache, "lrc_7.lrc").apply {
                writeText("[00:01.00]Legado viejo")
                setLastModified(now - 45L * 24L * 60L * 60L * 1000L)
            }
            val legacyFresh = File(cache, "lrc_8.lrc").apply {
                writeText("[00:01.00]Legado nuevo")
                setLastModified(now - 1000L)
            }
            val foreign = File(cache, "nota.txt").apply { writeText("no tocar") }

            assertNull("Una entrada caducada nunca se lee como caché", manager.getCachedDocument(songVieja))
            assertEquals("Nueva", manager.getCachedDocument(songNueva)?.lines?.single()?.text)

            // Sin poda, las 4 entradas gestionadas conviven; la poda elimina caducadas y sobrantes.
            assertEquals(2, manager.pruneCache(nowMs = now, maxFiles = 2))
            assertFalse(expired.exists())
            assertFalse(legacyOld.exists())
            assertTrue(fresh.exists())
            assertTrue(legacyFresh.exists())
            assertTrue(foreign.exists())

            assertEquals(1, manager.pruneCache(nowMs = now, maxFiles = 1))
            assertTrue(fresh.exists())
            assertFalse(legacyFresh.exists())
            assertTrue(foreign.exists())
            assertEquals("Nueva", manager.getCachedDocument(songNueva)?.lines?.single()?.text)
            assertNull(manager.getCachedDocument(songVieja))
        } finally {
            root.deleteRecursively()
        }
    }
}
