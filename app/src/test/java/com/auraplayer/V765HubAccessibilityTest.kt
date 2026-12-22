package com.auraplayer

import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.5: accesibilidad, recientes, workflows y auditoría de movimiento. */
class V765HubAccessibilityTest {

    private data class Tool(val id: String)

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    private fun rootFile(rel: String): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        for (root in listOf(base, base.parentFile ?: base)) {
            val candidate = File(root, rel)
            if (candidate.exists()) return candidate
        }
        return File(base, rel)
    }

    @Test
    fun `recientes se ordenan sin duplicados y respetan el maximo`() {
        assertEquals(listOf("b", "a"), DeathNoteHubLogic.recordRecent(listOf("a", "b"), "b"))
        assertEquals(listOf("nuevo", "a", "b"), DeathNoteHubLogic.recordRecent(listOf("a", "b"), "nuevo"))
        assertEquals(listOf("a"), DeathNoteHubLogic.recordRecent(listOf("a"), "   "))
        assertEquals(emptyList<String>(), DeathNoteHubLogic.recordRecent(listOf("a"), "x", max = 0))

        val many = (1..7).map { "t$it" }
        val recents = DeathNoteHubLogic.recordRecent(many, "nuevo")
        assertEquals(DeathNoteHubLogic.MAX_RECENTS, recents.size)
        assertEquals("nuevo", recents.first())
        assertFalse(recents.contains("t7"))

        val ordered = DeathNoteHubLogic.orderByIds(
            items = listOf(Tool("a"), Tool("b"), Tool("c")),
            ids = listOf("c", "x", "a")
        ) { it.id }
        assertEquals(listOf("c", "a"), ordered.map { it.id })
        assertTrue(DeathNoteHubLogic.orderByIds(listOf(Tool("a")), emptyList<String>()) { it.id }.isEmpty())
    }

    @Test
    fun `recientes se serializan y la categoria se acota`() {
        assertEquals(listOf("a", "b"), DeathNoteHubLogic.parseRecents(" a | b | | a "))
        assertTrue(DeathNoteHubLogic.parseRecents(null).isEmpty())
        assertTrue(DeathNoteHubLogic.parseRecents("   ").isEmpty())
        assertEquals("a|b", DeathNoteHubLogic.serializeRecents(listOf(" a ", "b", "a", "")))
        assertEquals(
            "a|b",
            DeathNoteHubLogic.serializeRecents(DeathNoteHubLogic.parseRecents("a|b"))
        )
        assertEquals(0, DeathNoteHubLogic.sanitizeCategoryIndex(-3))
        assertEquals(2, DeathNoteHubLogic.sanitizeCategoryIndex(2))
        assertEquals(DeathNoteHubLogic.categoryKeys.lastIndex, DeathNoteHubLogic.sanitizeCategoryIndex(99))
    }

    @Test
    fun `busqueda del hub ignora tildes y mayusculas`() {
        assertTrue(DeathNoteHubLogic.matchesQuery("Música", "Configuración", "musica"))
        assertTrue(DeathNoteHubLogic.matchesQuery("Configuración", "Ajustes", "configuracion"))
        assertTrue(DeathNoteHubLogic.matchesQuery("Radar", "Identifica música", "MUSICA"))
        assertTrue(DeathNoteHubLogic.matchesQuery("Linterna", "Flash", "linterna"))
        assertFalse(DeathNoteHubLogic.matchesQuery("Radar", "Identifica música", "zzz"))
    }

    @Test
    fun `hub tiene objetivos tactiles de 48dp semantica y fuentes legibles`() {
        val hub = mainSource("com/auraplayer/ui/components/DaveMagicHubSheet.kt")
        val components = mainSource("com/auraplayer/ui/components/HubHudComponents.kt")
        val store = mainSource("com/auraplayer/data/preferences/HubPreferencesStore.kt")
        val strings = rootFile("app/src/main/res/values/strings.xml").readText()
        val combined = hub + "\n" + components + "\n" + store

        listOf(
            ".size(48.dp)",
            ".heightIn(min = 48.dp)",
            "recent_tools",
            "last_category",
            "openTool(tool)",
            "clearFilters()",
            "HubQuickToolChip",
            "HubSectionLabel",
            "R.string.hub_recents",
            "R.string.hub_clear_filters",
            "R.string.hub_a11y_active",
            "R.string.hub_a11y_pinned",
            "R.string.hub_a11y_tool",
            "stateDescription = stateText",
            "contentDescription = cardDescription",
            "heightIn(min = 112.dp)",
            "@Immutable",
            "openTool(tool)"
        ).forEach { token ->
            assertTrue("Falta token de accesibilidad/recientes: $token", combined.contains(token))
        }
        assertFalse("Tarjeta fija antigua aún presente", components.contains(".height(102.dp)"))
        assertFalse("Badge demasiado pequeño", components.contains("fontSize = 7.5.sp"))
        assertFalse("Badge demasiado pequeño", components.contains("fontSize = 8.5.sp"))
        assertTrue(components.contains("fontSize = 9.sp"))
        assertTrue(components.contains("fontSize = 13.5.sp"))
        assertTrue(components.contains("fontSize = 10.5.sp"))
        listOf(
            "<string name=\"hub_recents\">RECIENTES // ÚLTIMOS USOS</string>",
            "<string name=\"hub_clear_filters\">LIMPIAR FILTROS</string>",
            "<string name=\"hub_a11y_active\">Activo</string>",
            "<string name=\"hub_a11y_pinned\">Fijado en accesos rápidos</string>",
            "<string name=\"hub_a11y_tool\">%1\$s. %2\$s</string>"
        ).forEach { token ->
            assertTrue("Falta string $token", strings.contains(token))
        }
    }

    @Test
    fun `workflows no se duplican y version json no relanza builds`() {
        val release = rootFile(".github/workflows/release.yml").readText()
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        val buildRelease = rootFile(".github/workflows/build-release-apk.yml").readText()

        assertTrue(release.contains("tags: [ 'v*' ]"))
        assertFalse(release.contains("branches: [ main ]"))
        assertTrue(release.contains("group: release-"))
        assertTrue(buildApk.contains("paths-ignore:"))
        assertTrue(buildApk.contains("'version.json'"))
        assertTrue(buildApk.contains("'docs/version.json'"))
        assertTrue(buildApk.contains("group: build-apk-"))
        assertFalse(buildRelease.contains("types: [published]"))
        assertTrue(buildRelease.contains("workflow_dispatch:"))
    }

    @Test
    fun `todo bucle infinito pasa por motion gate`() {
        val base = rootFile("app/src/main/java")
        val violations = mutableListOf<String>()
        base.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            val name = file.name
            if (name != "MotionTransition.kt" &&
                text.contains("import androidx.compose.animation.core.rememberInfiniteTransition")
            ) {
                violations += "$name importa rememberInfiniteTransition de plataforma"
            }
            if (name != "MotionTransition.kt" && text.contains("infiniteRepeatable(")) {
                if (!text.contains("com.auraplayer.ui.motion.rememberInfiniteTransition") &&
                    !text.contains("MotionTransition")
                ) {
                    violations += "$name usa infiniteRepeatable sin MotionGate"
                }
            }
        }
        assertTrue("Violaciones de movimiento: $violations", violations.isEmpty())
        val wrapper = mainSource("com/auraplayer/ui/motion/MotionTransition.kt")
        assertTrue(wrapper.contains("rememberReducedMotionState()"))
    }
}
