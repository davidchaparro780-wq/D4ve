package com.auraplayer

import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.5: DaVE Hub y Carta del Día en HUD Death Note. */
class V763DeathNoteHubTest {

    private data class Tool(
        val title: String,
        val subtitle: String,
        val category: String
    )

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun resSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/res/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/res/$rel")).readText()
    }

    @Test
    fun `categorias y busqueda del hub filtran sin emojis`() {
        assertEquals(5, DeathNoteHubLogic.categoryKeys.size)
        assertEquals("", DeathNoteHubLogic.categoryKeys[0])
        assertEquals(DeathNoteHubLogic.CATEGORY_AUDIO, DeathNoteHubLogic.categoryKeys[2])

        assertTrue(DeathNoteHubLogic.matchesCategory(DeathNoteHubLogic.CATEGORY_DOWNLOADS, 0))
        assertTrue(DeathNoteHubLogic.matchesCategory(DeathNoteHubLogic.CATEGORY_DOWNLOADS, 1))
        assertFalse(DeathNoteHubLogic.matchesCategory(DeathNoteHubLogic.CATEGORY_AUDIO, 1))
        assertFalse(DeathNoteHubLogic.matchesCategory(DeathNoteHubLogic.CATEGORY_AUDIO, 99))

        val tools = listOf(
            Tool("TikTok Downloader", "Audio y video sin marcas de agua", DeathNoteHubLogic.CATEGORY_DOWNLOADS),
            Tool("Modo ZAP DJ", "Escucha los 15s más intensos", DeathNoteHubLogic.CATEGORY_AUDIO),
            Tool("Estudio Karaoke", "Atenúa voces y canta", DeathNoteHubLogic.CATEGORY_PARTY)
        )
        fun filter(index: Int, query: String) = DeathNoteHubLogic.filterTools(
            items = tools,
            categoryOf = { it.category },
            titleOf = { it.title },
            subtitleOf = { it.subtitle },
            selectedCategoryIndex = index,
            query = query
        ).map { it.title }

        assertEquals(tools.size, filter(0, "   ").size)
        assertEquals(listOf("Modo ZAP DJ"), filter(2, ""))
        assertEquals(listOf("Estudio Karaoke"), filter(0, "  karaoke "))
        assertEquals(listOf("TikTok Downloader"), filter(1, "video"))
        assertTrue(filter(1, "karaoke").isEmpty())
        assertTrue(DeathNoteHubLogic.matchesQuery("Radar", "Identifica música", "MÚSICA"))
    }

    @Test
    fun `carta del dia formatea iluminacion fase y sellos`() {
        assertEquals("CARTA DEL DÍA // 98%", DeathNoteHubLogic.dailyCardLabel(98))
        assertEquals("CARTA DEL DÍA // 0%", DeathNoteHubLogic.dailyCardLabel(-5))
        assertEquals("CARTA DEL DÍA // 100%", DeathNoteHubLogic.dailyCardLabel(150))
        assertEquals(
            "Artista // Luna Llena",
            DeathNoteHubLogic.dailyCardSubtitle("  Artista ", " Luna Llena ")
        )
        assertEquals("Artista", DeathNoteHubLogic.dailyCardSubtitle("Artista", "   "))
        assertEquals("ACTIVO", DeathNoteHubLogic.activeBadge(true))
        assertNull(DeathNoteHubLogic.activeBadge(false))
        assertEquals("PIN", DeathNoteHubLogic.pinBadge(true))
        assertNull(DeathNoteHubLogic.pinBadge(false))
    }

    @Test
    fun `hub usa superficies chamferadas death note sin neon ni animaciones infinitas`() {
        val hub = mainSource("com/auraplayer/ui/components/DaveMagicHubSheet.kt")
        val components = mainSource("com/auraplayer/ui/components/HubHudComponents.kt")
        val catalog = mainSource("com/auraplayer/ui/components/HubToolCatalog.kt")
        val hubAll = hub + "\n" + components + "\n" + catalog
        listOf(
            "DeathNoteColors.Void",
            "DeathNoteColors.Panel",
            "DeathNoteColors.BloodRed",
            "DeathNoteColors.ColdTeal",
            "ChamferShape",
            "DeathNoteHudFamily",
            "DeathNoteBodyFamily",
            "DeathNoteHubLogic.filterTools",
            "DeathNoteHubLogic.dailyCardLabel",
            "DeathNoteHubLogic.dailyCardSubtitle",
            "DeathNoteHubLogic.activeBadge",
            "DeathNoteHubLogic.pinBadge",
            "rememberReducedMotion()",
            "deathNoteGlitchPress(enabled = !reducedMotion)",
            "R.string.hub_header_title",
            "R.string.hub_header_subtitle",
            "R.string.hub_search_placeholder",
            "R.string.hub_quick_access",
            "R.string.hub_category_downloads",
            "R.string.hub_empty_results"
        ).forEach { token ->
            assertTrue("Falta '$token' en el Hub", hubAll.contains(token))
        }

        val forbidden = listOf(
            "rememberInfiniteTransition",
            "Brush.linearGradient",
            "Brush.horizontalGradient",
            "Brush.verticalGradient",
            "Color(0xFF",
            "CircleShape",
            "RoundedCornerShape",
            "Icons.Default.Whatshot",
            "Icons.Default.Star",
            "phaseEmoji",
            "🔥",
            "📥",
            "🎛",
            "🎉",
            "🧰",
            "⭐",
            "🟣"
        )
        forbidden.forEach { token ->
            assertFalse("No debe quedar '$token' en el Hub", hubAll.contains(token))
        }
        assertTrue(catalog.contains("CATEGORY_DOWNLOADS"))
        assertEquals(37, Regex("HubToolItem\\(").findAll(catalog).count())
    }

    @Test
    fun `etiquetas del hub en strings son limpias y sin emojis`() {
        val strings = resSource("values/strings.xml")
        listOf(
            "<string name=\"hub_header_title\">DAVE HUB</string>",
            "<string name=\"hub_header_subtitle\">HERRAMIENTAS &amp; EXPERIENCIAS</string>",
            "<string name=\"hub_search_placeholder\">Buscar herramienta...</string>",
            "<string name=\"hub_category_all\">TODO</string>",
            "<string name=\"hub_category_downloads\">DESCARGAS</string>",
            "<string name=\"hub_category_audio\">AUDIO LAB</string>",
            "<string name=\"hub_category_party\">FIESTA &amp; JUEGOS</string>",
            "<string name=\"hub_category_utilities\">UTILIDADES</string>",
            "<string name=\"hub_flip_title\">Voltear para Pausar</string>",
            "<string name=\"hub_flip_subtitle\">Pausa la música al colocar el móvil boca abajo</string>"
        ).forEach { token ->
            assertTrue("Falta etiqueta limpia $token", strings.contains(token))
        }
        fun hasEmoji(text: String): Boolean = text.codePoints().anyMatch { cp ->
            cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp == 0xFE0F
        }
        strings.lineSequence()
            .filter { it.contains("name=\"hub_") }
            .forEach { line ->
                assertFalse("Etiqueta hub con emoji: $line", hasEmoji(line))
            }
    }

    @Test
    fun `version 7_6_5 y novedades configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 294"))
        assertTrue(gradle.contains("versionName = \"7.6.5\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Hub accesible y reciente\" to",
            "\"Contraste global y movimiento\" to",
            "\"Workflows sin duplicados\" to",
            "\"DaVE Hub HUD Death Note\" to",
            "\"Carta del Día sellada\" to",
            "\"Servicio en reposo\" to"
        ).forEach { token -> assertTrue("Falta novedad $token", enhancements.contains(token)) }
    }
}
