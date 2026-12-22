package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.QueueHudLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V754FuturisticTest {

    private fun song(id: Long, title: String = "Tema $id") = MediaModel(
        id = id,
        title = title,
        artist = "Artista",
        album = "Álbum",
        duration = 180_000L,
        uri = TestUri("content://song/$id")
    )

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `cola hud calcula indice destino al arrastrar`() {
        assertEquals(0, QueueHudLogic.targetIndex(0, 10f, 78f, 5))
        assertEquals(1, QueueHudLogic.targetIndex(0, 90f, 78f, 5))
        assertEquals(4, QueueHudLogic.targetIndex(1, 10_000f, 78f, 5))
        assertEquals(0, QueueHudLogic.targetIndex(3, -10_000f, 78f, 5))
        assertEquals(-1, QueueHudLogic.targetIndex(0, 90f, 78f, 0))
        assertEquals(2, QueueHudLogic.targetIndex(2, 50f, 0f, 5))
        assertEquals(2, QueueHudLogic.targetIndex(2, Float.NaN, 78f, 5))
    }

    @Test
    fun `cola hud reordena elementos y conserva la lista si el destino es invalido`() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), QueueHudLogic.moveItem(list, 0, 2))
        assertEquals(listOf("d", "a", "b", "c"), QueueHudLogic.moveItem(list, 3, 0))
        assertEquals(list, QueueHudLogic.moveItem(list, 1, 1))
        assertEquals(list, QueueHudLogic.moveItem(list, -1, 2))
        assertEquals(list, QueueHudLogic.moveItem(list, 0, 9))
    }

    @Test
    fun `guardar cola filtra pistas online duplicados y sugiere nombre libre`() {
        val queue = listOf(song(5), song(-2, "Online"), song(5), song(9), song(-7, "Otra"))
        assertEquals(listOf(5L, 9L), QueueHudLogic.localSongIds(queue))

        assertEquals("Mi cola", QueueHudLogic.suggestedPlaylistName(emptyList()))
        assertEquals("Mi cola 2", QueueHudLogic.suggestedPlaylistName(listOf("Mi cola")))
        assertEquals(
            "Mi cola 3",
            QueueHudLogic.suggestedPlaylistName(listOf(" mi cola ", "MI COLA 2", "Otras"))
        )
    }

    @Test
    fun `mini reproductor futurista incorpora doble toque y acciones rapidas`() {
        val source = mainSource("com/auraplayer/ui/components/MiniPlayer.kt")
        listOf(
            "detectTapGestures",
            "onDoubleTap =",
            "onLongPress =",
            "ACCIONES RÁPIDAS",
            "Doble toque: reproducir / pausar",
            "FuturisticCutShape",
            "FuturisticHudColors",
            "hudCornerBrackets",
            "onToggleFavorite",
            "MiniQuickActionTile"
        ).forEach { token ->
            assertTrue("Falta '$token' en MiniPlayer", source.contains(token))
        }
    }

    @Test
    fun `cola futurista permite arrastrar y guardar como playlist`() {
        val source = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "DAVE // MATRIZ DE COLA",
            "QueueHudLogic.targetIndex",
            "QueueHudLogic.moveItem",
            "QueueHudLogic.suggestedPlaylistName",
            "QueueHudLogic.localSongIds",
            "Icons.Default.DragHandle",
            "Guardar cola como playlist",
            "createPlaylistWithSongs",
            "FuturisticCutShape",
            "hudCornerBrackets"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", source.contains(token))
        }
        val playlistManager = mainSource("com/auraplayer/data/repository/PlaylistManager.kt")
        assertTrue(playlistManager.contains("fun createPlaylistWithSongs("))
        assertTrue(playlistManager.contains("songIds.filter { it > 0L }.distinct()"))
    }

    @Test
    fun `ecualizador muestra salida activa y vincula preset por dispositivo`() {
        val source = mainSource("com/auraplayer/ui/screens/EqualizerScreen.kt")
        listOf(
            "SALIDA DE AUDIO // AUTO-EQ",
            "refreshAudioDevices(applyAutoEq = false)",
            "setCustomDevicePreset",
            "VINCULAR PRESET ACTUAL",
            "setAutoEqBluetoothEnabled",
            "FuturisticCutShape",
            "hudCornerBrackets"
        ).forEach { token ->
            assertTrue("Falta '$token' en EqualizerScreen", source.contains(token))
        }
        val headphones = mainSource("com/auraplayer/audio/HeadphoneManager.kt")
        assertTrue(headphones.contains("fun refreshAudioDevices(applyAutoEq: Boolean = true)"))
        assertTrue(headphones.contains("!isBt && !isWired && !isUsb"))
    }

    @Test
    fun `crossfade usa panel hud futurista y version 7_5_4 configurada`() {
        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("MOTOR DE TRANSICIÓN // CROSSFADE"))
        assertTrue(settings.contains("waveHeights"))
        assertTrue(settings.contains("FuturisticHudColors.Cyan"))

        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 286"))
        assertTrue(gradle.contains("versionName = \"7.5.10\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Mini-reproductor futurista\" to"))
        assertTrue(enhancements.contains("\"Cola arrastrable\" to"))
        assertTrue(enhancements.contains("\"AutoEQ por dispositivo\" to"))
        assertFalse(enhancements.contains("GlobalSearchOverlay"))
    }
}
