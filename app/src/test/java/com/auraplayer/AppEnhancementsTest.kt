package com.auraplayer

import android.net.TestUri
import android.net.Uri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AutoBackup
import com.auraplayer.util.CacheMaintenance
import com.auraplayer.util.FriendlyErrors
import com.auraplayer.util.SmartLibraryFilters
import com.auraplayer.util.WhatsNew
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.UnknownHostException

class AppEnhancementsTest {

    private fun song(
        id: Long,
        title: String = "Tema",
        artist: String = "Artista",
        artworkUri: Uri? = TestUri("content://cover/$id"),
        dateAdded: Long = 0L
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Álbum",
        duration = 180_000L,
        uri = TestUri("content://song/$id"),
        artworkUri = artworkUri,
        dateAdded = dateAdded
    )

    @Test
    fun `filtro sin caratula detecta portada ausente`() {
        val songs = listOf(song(1), song(2, artworkUri = null))
        val filtered = SmartLibraryFilters.apply(SmartLibraryFilters.INDEX_NO_COVER, songs)
        assertEquals(listOf(2L), filtered?.map { it.id })
    }

    @Test
    fun `filtro sin artista detecta vacios y genericos`() {
        val songs = listOf(
            song(1, artist = "Maluma"),
            song(2, artist = ""),
            song(3, artist = "Artista desconocido"),
            song(4, artist = "Unknown Artist"),
            song(5, artist = "Artista")
        )
        val filtered = SmartLibraryFilters.apply(SmartLibraryFilters.INDEX_NO_ARTIST, songs)
        assertEquals(listOf(2L, 3L, 4L, 5L), filtered?.map { it.id })
    }

    @Test
    fun `filtro anadidas este mes respeta segundos y milisegundos`() {
        val now = 1_800_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val songs = listOf(
            song(1, dateAdded = (now - 3 * dayMs) / 1000L), // en segundos, hace 3 días
            song(2, dateAdded = (now - 3 * dayMs)),        // en milisegundos
            song(3, dateAdded = (now - 45 * dayMs) / 1000L), // hace 45 días
            song(4, dateAdded = 0L)                        // sin fecha
        )
        val filtered = SmartLibraryFilters.apply(SmartLibraryFilters.INDEX_ADDED_THIS_MONTH, songs, now)
        assertEquals(listOf(1L, 2L), filtered?.map { it.id })
        assertNull(SmartLibraryFilters.apply(0, songs, now))
    }

    @Test
    fun `cache se limpia solo si supera el limite y paso el intervalo`() {
        val now = 1_800_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        assertTrue(CacheMaintenance.shouldAutoClean(300L * 1024 * 1024, 200, now, 0L))
        assertFalse(CacheMaintenance.shouldAutoClean(100L * 1024 * 1024, 200, now, 0L))
        assertFalse(CacheMaintenance.shouldAutoClean(300L * 1024 * 1024, 200, now, now - 1000L))
        assertFalse(CacheMaintenance.shouldAutoClean(300L * 1024 * 1024, 0, now, 0L))
        assertEquals("1.0 MB", CacheMaintenance.formatBytes(1024L * 1024L))
        assertEquals("512 KB", CacheMaintenance.formatBytes(512L * 1024L))
    }

    @Test
    fun `rotacion de copias conserva las mas recientes`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "dave_auto_backup_test_${System.nanoTime()}")
        dir.mkdirs()
        try {
            listOf("20260101_000000", "20260102_000000", "20260103_000000", "20260104_000000", "20260105_000000")
                .forEach { stamp -> File(dir, "dave_auto_backup_$stamp.json").writeText("{}") }
            val removed = AutoBackup.rotateBackups(dir, keep = 3)
            assertEquals(2, removed.size)
            val remaining = dir.listFiles()!!.map { it.name }.sorted()
            assertEquals(
                listOf(
                    "dave_auto_backup_20260103_000000.json",
                    "dave_auto_backup_20260104_000000.json",
                    "dave_auto_backup_20260105_000000.json"
                ),
                remaining
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `novedades se muestran una vez por version`() {
        assertTrue(WhatsNew.shouldShow(seenVersion = 274, currentVersion = 275))
        assertFalse(WhatsNew.shouldShow(seenVersion = 275, currentVersion = 275))
        assertFalse(WhatsNew.shouldShow(seenVersion = 0, currentVersion = 0))
    }

    @Test
    fun `errores de red se traducen a mensajes claros`() {
        assertEquals(
            "Sin conexión a internet. Revisa tu red e inténtalo de nuevo.",
            FriendlyErrors.forThrowable(UnknownHostException("no host"))
        )
        assertEquals("Algo salió mal. Inténtalo de nuevo.", FriendlyErrors.forThrowable(null))
        assertTrue(FriendlyErrors.forThrowable(RuntimeException("Fallo puntual")).contains("Fallo puntual"))
    }
}
