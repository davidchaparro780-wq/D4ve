package com.auraplayer

import com.auraplayer.data.repository.WebLibraryCodec
import com.auraplayer.data.repository.WebLibraryEntry
import com.auraplayer.data.repository.WebLibrarySource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLibrarySyncTest {
    @Suppress("LongParameterList")
    private fun entry(
        name: String = "Cancion.mp3",
        size: Long = 1000L,
        title: String = "Canción",
        artist: String = "Artista",
        album: String = "Álbum",
        durationMs: Long = 12_345L,
        addedAt: Long = 1_700_000_000_000L,
    ): WebLibraryEntry =
        WebLibraryCodec.entry(
            name = name,
            size = size,
            lastModified = 0L,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            addedAt = addedAt,
        ) ?: error("entrada de prueba inválida")

    private fun rawEntry(
        name: String,
        size: Long,
        title: String = "x",
    ): WebLibraryEntry? =
        WebLibraryCodec.entry(
            name = name,
            size = size,
            lastModified = 0L,
            title = title,
            artist = "",
            album = "",
            durationMs = 0L,
            addedAt = 0L,
        )

    @Test
    fun `cloud key normaliza unicode mayusculas espacios y tamano`() {
        val decomposed = "  Cancio\u0301n Ñ.MP3  "
        assertEquals(WebLibraryCodec.cloudKey("canción ñ.mp3", 4321L), WebLibraryCodec.cloudKey(decomposed, 4321L))
        assertEquals("canción ñ.mp3|4321", WebLibraryCodec.cloudKey(decomposed, 4321L))
        assertEquals("x.mp3|0", WebLibraryCodec.cloudKey("x.mp3", -5L))
    }

    @Test
    fun `entry limpia texto redondea duracion y rechaza pistas invalidas`() {
        val e =
            entry(
                name = "  Artista - Tema   Uno.flac ",
                title = "  Título \n  con   espacios ",
                artist = "A".repeat(250),
                durationMs = 15_432L,
            )
        assertEquals("Artista - Tema   Uno.flac", e.name)
        assertEquals("Título con espacios", e.title)
        assertEquals(200, e.artist.length)
        assertEquals(15.432, e.duration, 0.0001)
        assertEquals("artista - tema   uno.flac|1000", e.key)
        assertNull(rawEntry(name = "   ", size = 100L))
        assertNull(rawEntry(name = "a.mp3", size = 0L))
    }

    @Test
    fun `entry sin titulo lo deduce del nombre del archivo`() {
        val e = entry(name = "Los Prisioneros - Tren al Sur.mp3", title = "  ")
        assertEquals("Tren al Sur", e.title)
        val e2 = entry(name = "Sola_Cancion.mp3", title = "")
        assertEquals("Sola Cancion", e2.title)
    }

    @Test
    fun `merge crea json v1 ordenado por addedAt`() {
        val merged =
            WebLibraryCodec.merge(
                existingJson = null,
                local = listOf(entry(name = "b.mp3", addedAt = 2000L), entry(name = "a.mp3", addedAt = 1000L)),
                now = 5000L,
            )
        assertTrue(merged.changed)
        assertEquals(2, merged.count)
        val root = JSONObject(merged.json)
        assertEquals(1, root.getInt("version"))
        assertEquals(5000L, root.getLong("updatedAt"))
        val tracks = root.getJSONArray("tracks")
        assertEquals("a.mp3", tracks.getJSONObject(0).getString("name"))
        assertEquals("b.mp3", tracks.getJSONObject(1).getString("name"))
        assertEquals("a.mp3|1000", tracks.getJSONObject(0).getString("key"))
        assertEquals(12.345, tracks.getJSONObject(0).getDouble("duration"), 0.0001)
        assertEquals(1000L, tracks.getJSONObject(0).getLong("addedAt"))
    }

    @Test
    fun `merge conserva entradas de otros equipos y el addedAt canonico`() {
        val phoneFirst = WebLibraryCodec.merge(null, listOf(entry(name = "phone.mp3", addedAt = 1000L)), 10_000L)
        val cloud =
            WebLibraryCodec.merge(
                phoneFirst.json,
                listOf(
                    entry(name = "pc.mp3", title = "Del PC", addedAt = 500L),
                    entry(name = "shared.mp3", title = "Título PC", addedAt = 1500L),
                ),
                11_000L,
            )
        val updated =
            WebLibraryCodec.merge(
                cloud.json,
                listOf(
                    entry(name = "shared.mp3", title = "Título del teléfono", addedAt = 9000L),
                    entry(name = "phone.mp3", addedAt = 1000L),
                ),
                20_000L,
            )
        assertTrue(updated.changed)
        val parsed = WebLibraryCodec.parse(updated.json)
        assertEquals(3, parsed.size)
        assertNotNull(parsed.firstOrNull { it.name == "pc.mp3" })
        val shared = parsed.first { it.name == "shared.mp3" }
        assertEquals(1500L, shared.addedAt)
        assertEquals("Título del teléfono", shared.title)
        assertEquals(1000L, parsed.first { it.name == "phone.mp3" }.addedAt)
        assertEquals(listOf("pc.mp3", "phone.mp3", "shared.mp3"), parsed.map { it.name })
    }

    @Test
    fun `merge sin cambios no reescribe ni toca updatedAt`() {
        val local = listOf(entry(name = "a.mp3", addedAt = 1000L), entry(name = "b.mp3", addedAt = 2000L))
        val first = WebLibraryCodec.merge(null, local, 1000L)
        val second = WebLibraryCodec.merge(first.json, local, 99_999L)
        assertFalse(second.changed)
        assertEquals(first.json, second.json)
        assertEquals(2, second.count)
        assertEquals(1000L, JSONObject(second.json).getLong("updatedAt"))
    }

    @Test
    fun `merge conserva lastModified de la nube cuando el telefono no lo conoce`() {
        val cloudJson =
            "{\"version\":1,\"updatedAt\":1,\"tracks\":[" +
                "{\"name\":\"a.mp3\",\"size\":1000,\"lastModified\":123456789,\"title\":\"Canción\"," +
                "\"artist\":\"Artista\",\"album\":\"Álbum\",\"duration\":12.345,\"addedAt\":10}]}"
        val merged = WebLibraryCodec.merge(cloudJson, listOf(entry(name = "a.mp3", addedAt = 99L)), 5000L)
        assertFalse(merged.changed)
        assertEquals(cloudJson, merged.json)
    }

    @Test
    fun `merge tolera json corrupto o entradas incompletas`() {
        val local = listOf(entry(name = "nueva.mp3", addedAt = 1000L))
        val fromBroken = WebLibraryCodec.merge("{esto no es json", local, 5000L)
        assertTrue(fromBroken.changed)
        assertEquals(1, fromBroken.count)

        val partial =
            "{\"version\":1,\"tracks\":[" +
                "{\"name\":\"sin-tamano.mp3\"}," +
                "{\"name\":\"valida.mp3\",\"size\":123,\"title\":\"Válida\",\"duration\":-3,\"addedAt\":50}]}"
        val merged = WebLibraryCodec.merge(partial, local, 5000L)
        assertTrue(merged.changed)
        val parsed = WebLibraryCodec.parse(merged.json)
        assertEquals(listOf("valida.mp3", "nueva.mp3"), parsed.map { it.name })
        val valid = parsed.first { it.name == "valida.mp3" }
        assertEquals("valida.mp3|123", valid.key)
        assertEquals(0.0, valid.duration, 0.0001)
    }

    @Test
    fun `merge respeta el presupuesto y conserva las canciones mas recientes`() {
        val local =
            (0 until 6000).map { index ->
                entry(
                    name = "Artista de prueba - Canción número $index con nombre largo.mp3",
                    title = "Título de prueba número $index con texto suficiente para ocupar espacio",
                    artist = "Artista de prueba $index",
                    album = "Álbum de prueba $index",
                    size = 200_000L + index,
                    addedAt = 1_000_000L + index,
                )
            }
        val merged = WebLibraryCodec.merge(null, local, 9_000_000L)
        assertTrue(merged.changed)
        assertTrue(merged.count in 1 until 6000)
        assertTrue(merged.json.toByteArray(Charsets.UTF_8).size <= WebLibraryCodec.MAX_BYTES)
        val parsed = WebLibraryCodec.parse(merged.json)
        assertEquals(merged.count, parsed.size)
        assertNotNull(parsed.firstOrNull { it.name.contains("número 5999 ") })
        assertNull(parsed.firstOrNull { it.name.contains("número 0 ") })
        assertEquals(1_000_000L + 5999, parsed.maxOf { it.addedAt })
    }

    @Test
    fun `nombre de archivo desde ruta fisica o saf`() {
        assertEquals(
            "Los Prisioneros - Tren al Sur.mp3",
            WebLibrarySource.fileNameFromPath("/storage/emulated/0/Music/Los Prisioneros - Tren al Sur.mp3"),
        )
        assertEquals("Tema.flac", WebLibrarySource.fileNameFromPath("C:\\Musica\\Tema.flac"))
        assertEquals(
            "",
            WebLibrarySource.fileNameFromPath("content://com.android.providers.media.documents/document/audio%3A123"),
        )
        assertEquals("", WebLibrarySource.fileNameFromPath("https://ejemplo.com/a.mp3"))
        assertEquals("", WebLibrarySource.fileNameFromPath(""))
    }
}
