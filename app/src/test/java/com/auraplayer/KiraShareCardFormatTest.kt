package com.auraplayer

import com.auraplayer.ui.components.KiraShareCardFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KiraShareCardFormatTest {

    @Test
    fun `truncate collapses whitespace and adds ellipsis only when needed`() {
        assertEquals("Hola mundo", KiraShareCardFormatter.truncate("  Hola   mundo  ", 20))
        assertEquals("Hola…", KiraShareCardFormatter.truncate("Hola mundo", 5))
        assertEquals("", KiraShareCardFormatter.truncate("abc", 0))
        assertEquals("abcd", KiraShareCardFormatter.truncate("abcd", 4))
    }

    @Test
    fun `rule number is stable within 1 to 99 and label is padded`() {
        val n1 = KiraShareCardFormatter.ruleNumber("track-42", "Título", "Artista")
        val n2 = KiraShareCardFormatter.ruleNumber("track-42", "Otro", "Otro")
        assertTrue(n1 in 1..99)
        assertEquals(n1, n2)
        assertEquals("REGLA #01", KiraShareCardFormatter.ruleLabel(1))
        assertEquals("REGLA #07", KiraShareCardFormatter.ruleLabel(7))
        assertEquals("REGLA #99", KiraShareCardFormatter.ruleLabel(999))
        assertEquals("REGLA #01", KiraShareCardFormatter.ruleLabel(-5))
    }

    @Test
    fun `format produces Kira card data with seal signature and source metadata`() {
        val data = KiraShareCardFormatter.format(
            title = "  Un Título Muy Largo Que Supera El Límite Permitido Para La Tarjeta  ",
            artist = "Artista de Prueba",
            trackId = "audius_99",
            album = "Álbum",
            source = "Audius",
            lMode = true
        )
        assertEquals(KiraShareCardFormatter.SEAL_TEXT, data.sealText)
        assertEquals("JUDGED", data.sealText)
        assertEquals(KiraShareCardFormatter.SIGNATURE, data.signature)
        assertEquals("KIRA", data.signature)
        assertEquals(KiraShareCardFormatter.FOOTER, data.footer)
        assertTrue(data.title.endsWith("…"))
        assertTrue(data.title.length <= KiraShareCardFormatter.MAX_TITLE_CHARS)
        assertEquals("Artista de Prueba", data.artist)
        assertTrue(data.ruleLabel.startsWith("REGLA #"))
        assertTrue(data.ruleNumber in 1..99)
        assertTrue(data.shareText.contains("MODO L"))
        assertTrue(data.shareText.contains(data.ruleLabel))
        assertTrue(data.shareText.contains("DaVE Player"))
    }

    @Test
    fun `format falls back for blank title and artist`() {
        val data = KiraShareCardFormatter.format(
            title = "   ",
            artist = "",
            trackId = "",
            lMode = false
        )
        assertEquals("Sin título", data.title)
        assertEquals("Artista desconocido", data.artist)
        assertTrue(!data.shareText.contains("MODO L"))
        assertTrue(data.ruleNumber in 1..99)
    }
}
