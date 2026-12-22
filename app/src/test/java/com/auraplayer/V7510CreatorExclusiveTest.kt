package com.auraplayer

import com.auraplayer.ui.deathnote.CreatorCinematicsLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.5.10: cinemáticas exclusivas del creador (sello, ojo, insignia y bienvenida). */
class V7510CreatorExclusiveTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `solo el creador renderiza las capas exclusivas`() {
        assertFalse(CreatorCinematicsLogic.shouldRender(isCreator = false))
        assertTrue(CreatorCinematicsLogic.shouldRender(isCreator = true))
    }

    @Test
    fun `sello giratorio y aura pulsante quedan acotados y son seguros con NaN`() {
        assertEquals(0f, CreatorCinematicsLogic.sigilRotation(0f), 0.0001f)
        assertEquals(180f, CreatorCinematicsLogic.sigilRotation(0.5f), 0.0001f)
        assertEquals(360f, CreatorCinematicsLogic.sigilRotation(1f), 0.0001f)
        assertEquals(360f, CreatorCinematicsLogic.sigilRotation(4f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.sigilRotation(-2f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.sigilRotation(Float.NaN), 0.0001f)

        assertEquals(0f, CreatorCinematicsLogic.auraPulse(0f), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.auraPulse(0.5f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.auraPulse(1f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.auraPulse(Float.NaN), 0.0001f)
        for (i in 0..100) {
            val p = CreatorCinematicsLogic.auraPulse(i / 100f)
            assertTrue(p in 0f..1f)
            val a = CreatorCinematicsLogic.sigilAlpha(i / 100f)
            assertTrue(a in 0.06f..CreatorCinematicsLogic.MAX_SIGIL_ALPHA + 0.0001f)
        }
        assertEquals(0.16f, CreatorCinematicsLogic.MAX_SIGIL_ALPHA, 0.0001f)
        assertTrue(CreatorCinematicsLogic.sigilAlpha(Float.NaN) in 0.06f..0.1601f)

        assertEquals(75f, CreatorCinematicsLogic.cornerArmLength(1000f, 2000f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.cornerArmLength(-10f, 500f), 0.001f)
    }

    @Test
    fun `columnas internas de creador usan kanji y quedan fuera del centro`() {
        val w = 1080f
        val left = CreatorCinematicsLogic.creatorRainX(0, w)
        val right = CreatorCinematicsLogic.creatorRainX(1, w)
        assertTrue(left in w * 0.20f..w * 0.30f)
        assertTrue(right in w * 0.70f..w * 0.80f)
        assertEquals(left, CreatorCinematicsLogic.creatorRainX(-1, w), 0.001f)
        assertEquals(right, CreatorCinematicsLogic.creatorRainX(8, w), 0.001f)
        assertEquals(2, CreatorCinematicsLogic.CREATOR_RAIN_COLUMNS)

        val light = CreatorCinematicsLogic.creatorGlyphPool(lMode = false)
        val l = CreatorCinematicsLogic.creatorGlyphPool(lMode = true)
        assertNotEquals(light, l)
        assertTrue(light.contains("死"))
        assertTrue(light.contains("神"))
        assertTrue(l.contains("L"))
        assertTrue(l.contains("⬡"))

        assertEquals(0f, CreatorCinematicsLogic.creatorGlyphAlpha(5, 0f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.creatorGlyphAlpha(5, 1f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.creatorGlyphAlpha(5, Float.NaN), 0.0001f)
        var maxAlpha = 0f
        for (i in 1..200) {
            val a = CreatorCinematicsLogic.creatorGlyphAlpha(i, i / 201f)
            assertTrue(a >= 0f && a <= CreatorCinematicsLogic.MAX_CREATOR_GLYPH_ALPHA + 0.0001f)
            if (a > maxAlpha) maxAlpha = a
        }
        assertTrue("Los glifos de creador deben ser bien visibles", maxAlpha > 0.5f)
        assertTrue(maxAlpha <= 0.6201f)
        assertTrue(CreatorCinematicsLogic.creatorGlyphAlpha(3, 0.5f) >= 0.30f)
    }

    @Test
    fun `ojo ampliado parpadea y su pupila se desplaza dentro de rango`() {
        val closed = CreatorCinematicsLogic.eyeBlinkOpenness(0.5f)
        assertTrue(closed in 0.06f..0.15f)
        assertEquals(1f, CreatorCinematicsLogic.eyeBlinkOpenness(0f), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.eyeBlinkOpenness(0.25f), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.eyeBlinkOpenness(0.75f), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.eyeBlinkOpenness(1f), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.eyeBlinkOpenness(Float.NaN), 0.0001f)
        assertTrue(CreatorCinematicsLogic.eyeBlinkOpenness(0.495f) < 0.5f)

        assertEquals(0f, CreatorCinematicsLogic.eyePupilShift(0f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.eyePupilShift(0.5f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.eyePupilShift(1f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.eyePupilShift(Float.NaN), 0.001f)
        assertTrue(CreatorCinematicsLogic.eyePupilShift(0.25f) > 0.5f)
        assertTrue(CreatorCinematicsLogic.eyePupilShift(0.75f) < -0.5f)
        for (i in 0..100) {
            val shift = CreatorCinematicsLogic.eyePupilShift(i / 100f)
            assertTrue(shift in -0.86f..0.86f)
        }
    }

    @Test
    fun `glitch y anillos de bienvenida respetan rangos y reduced motion`() {
        assertEquals(0f, CreatorCinematicsLogic.glitchOffset(0f, 3), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.glitchOffset(1f, 3), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.glitchOffset(Float.NaN, 3), 0.0001f)
        for (i in 1..99) {
            val g = CreatorCinematicsLogic.glitchOffset(i / 100f, i)
            assertTrue(g in -1f..1f)
        }

        assertEquals(0f, CreatorCinematicsLogic.welcomeRingRadius(0f, 200f), 0.001f)
        assertEquals(200f, CreatorCinematicsLogic.welcomeRingRadius(1f, 200f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.welcomeRingRadius(0.5f, -50f), 0.001f)
        var prev = -1f
        for (i in 0..50) {
            val r = CreatorCinematicsLogic.welcomeRingRadius(i / 50f, 200f)
            assertTrue(r >= prev)
            prev = r
        }
        assertEquals(0f, CreatorCinematicsLogic.welcomeRingAlpha(0f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.welcomeRingAlpha(1f), 0.0001f)
        assertTrue(CreatorCinematicsLogic.welcomeRingAlpha(0.5f) in 0.80f..0.8501f)
        for (i in 1..99) {
            val a = CreatorCinematicsLogic.welcomeRingAlpha(i / 100f)
            assertTrue(a in 0f..0.8501f)
        }
    }

    @Test
    fun `capa de creador esta montada y gateada en reproductor, letras y reglas`() {
        val cinematics = mainSource("com/auraplayer/ui/deathnote/CreatorCinematics.kt")
        listOf(
            "object CreatorCinematicsLogic",
            "fun CreatorAuraOverlay(",
            "if (!CreatorCinematicsLogic.shouldRender(isCreator)) return",
            "rememberReducedMotion()",
            "rememberIsAppInForeground()",
            "SYS://CREATOR",
            "CreatorCinematicsLogic.sigilRotation(sigilPhase)",
            "CreatorCinematicsLogic.auraPulse(auraPhase)",
            "fun eyeBlinkOpenness(phase: Float)",
            "CreatorCinematicsLogic.eyePupilShift(eyePhase)"
        ).forEach { token ->
            assertTrue("Falta '$token' en CreatorCinematics", cinematics.contains(token))
        }

        val atmosphere = mainSource("com/auraplayer/ui/deathnote/DeathNoteAtmosphere.kt")
        listOf(
            "isCreator: Boolean = false",
            "val creatorActive = CreatorCinematicsLogic.shouldRender(isCreator)",
            "drawCreatorShinigamiEye(",
            "CreatorCinematicsLogic.creatorRainX(col, w)",
            "CreatorCinematicsLogic.creatorGlyphPool(lMode)",
            "CreatorCinematicsLogic.creatorGlyphAlpha(seed, cellPhase)",
            "dn_creator_atmosphere"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteAtmosphere", atmosphere.contains(token))
        }

        val components = mainSource("com/auraplayer/ui/deathnote/DeathNoteComponents.kt")
        listOf(
            "SYS://OWNER · D4VE",
            "CreatorCinematicsLogic.glitchOffset(phase01, 17)",
            "drawCreatorWelcomeWing(",
            "CreatorCinematicsLogic.welcomeRingRadius(rp, maxR)",
            "// D4VE · ACCESO DE CREADOR"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteComponents", components.contains(token))
        }

        val noteCinematics = mainSource("com/auraplayer/ui/deathnote/DeathNoteCinematics.kt")
        listOf(
            "isCreator: Boolean = false",
            "CreatorCinematicsLogic.shouldRender(isCreator)",
            "SYS://CREATOR · ACCESO TOTAL"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteCinematics", noteCinematics.contains(token))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(player.contains("CreatorAuraOverlay("))
        val creatorArgs = Regex("isCreator = uiState\\.isCreator").findAll(player).count()
        assertTrue("PlayerScreen debe propagar isCreator a atmósfera y overlays", creatorArgs >= 4)

        val lyrics = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        assertTrue(lyrics.contains("isCreator: Boolean = false"))
        assertTrue(lyrics.contains("isCreator = isCreator"))

        val rules = mainSource("com/auraplayer/ui/screens/CuadernoReglasUi.kt")
        assertTrue(rules.contains("isCreator: Boolean = false"))
        assertTrue(rules.contains("isCreator = isCreator"))

        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        assertTrue(music.contains("isCreator = dnUserManager.currentUser?.isCreator == true"))
        val discover = mainSource("com/auraplayer/ui/screens/DiscoverScreen.kt")
        assertTrue(discover.contains("isCreator = isCreatorUser"))
    }

    @Test
    fun `version 7_5_10 y novedades de creador configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 287"))
        assertTrue(gradle.contains("versionName = \"7.5.11\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Sello de creador\" to",
            "\"Ojo de Shinigami ampliado\" to",
            "\"Insignia y bienvenida de creador\" to",
            "\"Cinemáticas de creador\" to"
        ).forEach { token ->
            assertTrue("Falta novedad $token", enhancements.contains(token))
        }
    }
}
