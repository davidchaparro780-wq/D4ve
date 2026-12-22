package com.auraplayer

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.4/7.6.5: resalte de texto de alto contraste en el Hub y la Carta del Día. */
class V764HubContrastTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int): Double =
        0.2126 * channel((rgb shr 16) and 0xFF) +
            0.7152 * channel((rgb shr 8) and 0xFF) +
            0.0722 * channel(rgb and 0xFF)

    private fun contrast(fg: Int, bg: Int): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        val light = maxOf(a, b)
        val dark = minOf(a, b)
        return (light + 0.05) / (dark + 0.05)
    }

    @Test
    fun `ambar hud y hueso brillante superan contraste aa y aaa sobre los paneles`() {
        val panel = 0x0E0E10
        val panelElevated = 0x131316
        val highlight = 0xFFD166
        val holoWhite = 0xF5F5F0
        val bone = 0xE6DFD3

        assertTrue(contrast(highlight, panel) >= 7.0)
        assertTrue(contrast(highlight, panelElevated) >= 7.0)
        assertTrue(contrast(holoWhite, panel) >= 15.0)
        assertTrue(contrast(bone, panel) >= 12.0)
        assertEquals(contrast(highlight, panel), contrast(panel, highlight), 0.0001)
    }

    @Test
    fun `hub usa el color highlight y elimina el texto muted de bajo contraste`() {
        val style = mainSource("com/auraplayer/ui/deathnote/DeathNoteStyle.kt")
        assertTrue(style.contains("val Highlight = Color(0xFFFFD166)"))

        val hubAll = mainSource("com/auraplayer/ui/components/DaveMagicHubSheet.kt") +
            "\n" + mainSource("com/auraplayer/ui/components/HubHudComponents.kt") +
            "\n" + mainSource("com/auraplayer/ui/components/HubToolCatalog.kt")
        val highlightUses = Regex("DeathNoteColors\\.Highlight").findAll(hubAll).count()
        assertTrue("El Hub debe usar Highlight en rótulos y estados (usos=$highlightUses)", highlightUses >= 10)
        assertFalse("El Hub no debe usar Muted para texto", hubAll.contains("DeathNoteColors.Muted"))
        listOf(
            "color = DeathNoteColors.Highlight",
            "DeathNoteColors.Bone.copy(alpha = 0.68f)",
            "DeathNoteColors.Bone.copy(alpha = 0.82f)",
            "DeathNoteColors.Bone.copy(alpha = 0.86f)",
            "color = DeathNoteColors.HoloWhite"
        ).forEach { token ->
            assertTrue("Falta '$token' en el Hub", hubAll.contains(token))
        }

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Texto HUD de alto contraste\" to"))
    }

    @Test
    fun `hud futurista aclara texto secundario y usa highlight`() {
        val style = mainSource("com/auraplayer/ui/theme/FuturisticHudStyle.kt")
        assertTrue(style.contains("val TextMuted = Color(0xFFA9BEE3)"))
        assertTrue(style.contains("val Highlight = Color(0xFFFFD166)"))

        val voidBg = 0x03060F
        val panelBg = 0x081020
        val muted = 0xA9BEE3
        val highlight = 0xFFD166
        assertTrue(contrast(muted, voidBg) >= 7.0)
        assertTrue(contrast(muted, panelBg) >= 7.0)
        assertTrue(contrast(highlight, voidBg) >= 7.0)

        val mini = mainSource("com/auraplayer/ui/components/MiniPlayer.kt")
        assertTrue(mini.contains("FuturisticHudColors.Highlight"))

        val base = File(System.getProperty("user.dir") ?: ".").let {
            val direct = File(it, "app/src/main/java/com/auraplayer/ui")
            if (direct.exists()) direct else File(it, "src/main/java/com/auraplayer/ui")
        }
        val exempt = listOf("Skin", "MinidiscRetroDialog")
        val leftovers = base.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file -> exempt.none { file.name.contains(it) } }
            .filter { file ->
                val text = file.readText()
                text.contains("Color(0xFF64748B)") || text.contains("Color(0xFF94A3B8)")
            }
            .map { it.name }
            .toList()
        assertTrue("Quedan grises de bajo contraste: $leftovers", leftovers.isEmpty())
    }
}
