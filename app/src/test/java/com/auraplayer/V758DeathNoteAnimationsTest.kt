package com.auraplayer

import com.auraplayer.ui.deathnote.DeathNoteCinematicsLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.5.8: cinemáticas Death Note (glifos, Ryuk, giro de página y flash L/Luz). */
class V758DeathNoteAnimationsTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `cambio de pista barre la pagina y respeta reduced motion`() {
        assertTrue(DeathNoteCinematicsLogic.shouldPlayTrackTurn(reducedMotion = false))
        assertFalse(DeathNoteCinematicsLogic.shouldPlayTrackTurn(reducedMotion = true))

        assertEquals(0f, DeathNoteCinematicsLogic.trackTurnEnvelope(0f), 0.0001f)
        assertEquals(0f, DeathNoteCinematicsLogic.trackTurnEnvelope(1f), 0.0001f)
        assertEquals(1f, DeathNoteCinematicsLogic.trackTurnEnvelope(0.18f), 0.0001f)
        val mid = DeathNoteCinematicsLogic.trackTurnEnvelope(0.5f)
        assertTrue(mid in 0.2f..0.6f)
        assertTrue(DeathNoteCinematicsLogic.trackTurnEnvelope(0.6f) < mid)
        assertEquals(0f, DeathNoteCinematicsLogic.trackTurnEnvelope(Float.NaN), 0.0001f)

        val w = 1000f
        assertEquals(1050f, DeathNoteCinematicsLogic.trackTurnSweepX(0f, w), 0.001f)
        assertEquals(400f, DeathNoteCinematicsLogic.trackTurnSweepX(0.5f, w), 0.001f)
        assertEquals(-250f, DeathNoteCinematicsLogic.trackTurnSweepX(1f, w), 0.001f)
        assertEquals(1050f, DeathNoteCinematicsLogic.trackTurnSweepX(-3f, w), 0.001f)
        assertEquals(-250f, DeathNoteCinematicsLogic.trackTurnSweepX(4f, w), 0.001f)
        assertEquals(1050f, DeathNoteCinematicsLogic.trackTurnSweepX(Float.NaN, w), 0.001f)
    }

    @Test
    fun `flash de modo solo se dispara al alternar L y Luz sin reduced motion`() {
        assertFalse(DeathNoteCinematicsLogic.shouldPlayModeSwitch(null, true, false))
        assertFalse(DeathNoteCinematicsLogic.shouldPlayModeSwitch(false, false, false))
        assertFalse(DeathNoteCinematicsLogic.shouldPlayModeSwitch(true, true, false))
        assertFalse(DeathNoteCinematicsLogic.shouldPlayModeSwitch(false, true, true))
        assertFalse(DeathNoteCinematicsLogic.shouldPlayModeSwitch(true, false, true))
        assertTrue(DeathNoteCinematicsLogic.shouldPlayModeSwitch(false, true, false))
        assertTrue(DeathNoteCinematicsLogic.shouldPlayModeSwitch(true, false, false))

        assertEquals(0f, DeathNoteCinematicsLogic.modeSwitchEnvelope(0f), 0.0001f)
        assertEquals(1f, DeathNoteCinematicsLogic.modeSwitchEnvelope(0.12f), 0.0001f)
        assertEquals(0f, DeathNoteCinematicsLogic.modeSwitchEnvelope(1f), 0.0001f)
        assertTrue(DeathNoteCinematicsLogic.modeSwitchEnvelope(0.3f) > 0f)
        assertEquals(0f, DeathNoteCinematicsLogic.modeSwitchSlitHeight(0f, 500f), 0.001f)
        assertEquals(500f, DeathNoteCinematicsLogic.modeSwitchSlitHeight(0.5f, 500f), 0.001f)
        assertEquals(0f, DeathNoteCinematicsLogic.modeSwitchSlitHeight(1f, 500f), 0.001f)
        assertEquals(0f, DeathNoteCinematicsLogic.modeSwitchSlitHeight(Float.NaN, 500f), 0.001f)
    }

    @Test
    fun `lluvia de glifos usa bordes, pools por modo y alfas tenues`() {
        val w = 1080f
        for (col in 0 until DeathNoteCinematicsLogic.RAIN_COLUMNS) {
            val x = DeathNoteCinematicsLogic.glyphColumnX(col, w)
            assertTrue(x in 0f..w)
            val left = x < w * 0.2f
            val right = x > w * 0.8f
            assertTrue("La columna $col debe vivir en un borde", left || right)
        }
        assertEquals(6, DeathNoteCinematicsLogic.RAIN_COLUMNS)
        assertEquals(11, DeathNoteCinematicsLogic.GLYPH_ROWS)
        // Índices fuera de rango se acotan sin salir de pantalla.
        assertEquals(DeathNoteCinematicsLogic.glyphColumnX(0, w), DeathNoteCinematicsLogic.glyphColumnX(-5, w), 0.001f)
        assertEquals(DeathNoteCinematicsLogic.glyphColumnX(5, w), DeathNoteCinematicsLogic.glyphColumnX(99, w), 0.001f)

        val light = DeathNoteCinematicsLogic.glyphPool(lMode = false)
        val l = DeathNoteCinematicsLogic.glyphPool(lMode = true)
        assertNotEquals(light, l)
        assertTrue(light.contains("K"))
        assertTrue(l.contains("♞"))
        assertTrue(l.contains("⬡"))

        assertEquals(0f, DeathNoteCinematicsLogic.glyphAlpha(7, 0f), 0.0001f)
        assertEquals(0f, DeathNoteCinematicsLogic.glyphAlpha(7, 1f), 0.0001f)
        var maxAlpha = 0f
        for (i in 1..200) {
            val p = i / 201f
            val a = DeathNoteCinematicsLogic.glyphAlpha(i, p)
            assertTrue(a >= 0f && a <= DeathNoteCinematicsLogic.MAX_LEAD_GLYPH_ALPHA + 0.0001f)
            if (a > maxAlpha) maxAlpha = a
        }
        assertTrue("La cabeza de los glifos debe ser claramente visible", maxAlpha > 0.5f)
        assertTrue(maxAlpha <= 0.8001f)
        // La cola del glifo también tiene presencia visible (no desaparece).
        assertTrue(DeathNoteCinematicsLogic.glyphAlpha(3, 0.5f) >= 0.20f)
        assertTrue(DeathNoteCinematicsLogic.glyphFallY(0f, 1000f) < 0f)
        assertTrue(DeathNoteCinematicsLogic.glyphFallY(1f, 1000f) > 1000f)
        assertEquals(0f, DeathNoteCinematicsLogic.glyphCellPhase(0f, 0, 0), 0.0001f)
        val cell = DeathNoteCinematicsLogic.glyphCellPhase(0.37f, 2, 4)
        assertTrue(cell in 0f..1f)
    }

    @Test
    fun `presencia de Ryuk deriva, aparece y parpadea en rangos seguros`() {
        assertEquals(0f, DeathNoteCinematicsLogic.shadowPresenceAlpha(0f), 0.0001f)
        assertEquals(0f, DeathNoteCinematicsLogic.shadowPresenceAlpha(1f), 0.0001f)
        assertEquals(1f, DeathNoteCinematicsLogic.shadowPresenceAlpha(0.5f), 0.0001f)
        assertEquals(1f, DeathNoteCinematicsLogic.shadowPresenceAlpha(0.1f), 0.0001f)
        assertTrue(DeathNoteCinematicsLogic.shadowPresenceAlpha(0.05f) in 0.01f..0.99f)
        assertEquals(0f, DeathNoteCinematicsLogic.shadowPresenceAlpha(Float.NaN), 0.0001f)

        val closed = DeathNoteCinematicsLogic.shadowEyeOpenness(0.46f)
        assertTrue(closed in 0.08f..0.2f)
        assertEquals(1f, DeathNoteCinematicsLogic.shadowEyeOpenness(0f), 0.0001f)
        assertEquals(1f, DeathNoteCinematicsLogic.shadowEyeOpenness(0.8f), 0.0001f)
        assertTrue(DeathNoteCinematicsLogic.shadowEyeOpenness(0.45f) < 1f)

        for (i in 0..100) {
            val p = i / 100f
            val drift = DeathNoteCinematicsLogic.shadowDriftX(p, spanPx = 100f)
            assertTrue(drift in -50.1f..50.1f)
        }
        assertEquals(0f, DeathNoteCinematicsLogic.shadowDriftX(0f, 100f), 0.001f)
        assertEquals(0f, DeathNoteCinematicsLogic.shadowDriftX(0.5f, 100f), 0.001f)
        assertEquals(0f, DeathNoteCinematicsLogic.shadowDriftX(1f, 100f), 0.001f)
    }

    @Test
    fun `atmosfera y reproductor montan las nuevas cinematicas Death Note`() {
        val atmosphere = mainSource("com/auraplayer/ui/deathnote/DeathNoteAtmosphere.kt")
        listOf(
            "dn_glyph_rain",
            "dn_ryuk_presence",
            "DeathNoteCinematicsLogic.glyphPool(lMode)",
            "DeathNoteCinematicsLogic.glyphColumnX(col, w)",
            "drawRyukShadow(",
            "rememberReducedMotion()",
            "rememberIsAppInForeground()"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteAtmosphere", atmosphere.contains(token))
        }

        val cinematics = mainSource("com/auraplayer/ui/deathnote/DeathNoteCinematics.kt")
        listOf(
            "object DeathNoteCinematicsLogic",
            "fun DeathNoteTrackChangeOverlay(",
            "fun DeathNoteModeSwitchOverlay(",
            "shouldPlayTrackTurn(reduced)",
            "shouldPlayModeSwitch(",
            "rememberReducedMotion()",
            "rememberIsAppInForeground()",
            "// NUEVA PISTA",
            "// MODO L",
            "// MODO LUZ",
            "MAX_LEAD_GLYPH_ALPHA = 0.80f"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteCinematics", cinematics.contains(token))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "DeathNoteTrackChangeOverlay(",
            "trackKey = lyricsSongKey",
            "DeathNoteModeSwitchOverlay(",
            "lMode = lMode"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", player.contains(token))
        }
    }

    @Test
    fun `version actual y novedades de animaciones Death Note configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 286"))
        assertTrue(gradle.contains("versionName = \"7.5.10\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Lluvia de glifos Shinigami\" to"))
        assertTrue(enhancements.contains("\"Sombra de Ryuk\" to"))
        assertTrue(enhancements.contains("\"Cambio de pista cinematográfico\" to"))
        assertTrue(enhancements.contains("\"Flash modo L / Luz\" to"))
    }
}
