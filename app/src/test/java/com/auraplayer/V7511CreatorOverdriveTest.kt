package com.auraplayer

import com.auraplayer.ui.deathnote.CreatorCinematicsLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.5.11: overdrive exclusivo del creador (sello de Kira, plumas, ondas y golpe de Death Note). */
class V7511CreatorOverdriveTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `duraciones de creador se extienden sin cambiar las de los demas`() {
        assertEquals(980L, CreatorCinematicsLogic.creatorTrackTurnDurationMs(isCreator = true))
        assertEquals(700L, CreatorCinematicsLogic.creatorTrackTurnDurationMs(isCreator = false))
        assertEquals(920L, CreatorCinematicsLogic.creatorModeSwitchDurationMs(isCreator = true))
        assertEquals(640L, CreatorCinematicsLogic.creatorModeSwitchDurationMs(isCreator = false))
    }

    @Test
    fun `plumas flotantes quedan en pantalla, rotan acotadas y con alfa visible`() {
        assertEquals(5, CreatorCinematicsLogic.FEATHER_COUNT)
        assertEquals(0.78f, CreatorCinematicsLogic.MAX_FEATHER_ALPHA, 0.0001f)
        val w = 1080f
        val h = 1920f
        for (idx in 0..4) {
            val sp = CreatorCinematicsLogic.featherSeedPhase(0.3f, idx)
            assertTrue(sp in 0f..1f)
            assertTrue(CreatorCinematicsLogic.featherSeedPhase(Float.NaN, idx) in 0f..1f)
        }
        for (seed in 0..20) {
            for (i in 0..40) {
                val p = i / 40f
                val x = CreatorCinematicsLogic.featherX(seed, p, w)
                assertTrue(x in 0f..w)
                val rot = CreatorCinematicsLogic.featherRotation(p, seed)
                assertTrue(rot in -38f..38f)
            }
        }
        assertEquals(-0.06f * h, CreatorCinematicsLogic.featherY(0f, h), 0.01f)
        assertEquals(1.06f * h, CreatorCinematicsLogic.featherY(1f, h), 0.01f)
        assertTrue(CreatorCinematicsLogic.featherY(0f, h) < 0f)
        assertTrue(CreatorCinematicsLogic.featherY(1f, h) > h)

        assertEquals(0f, CreatorCinematicsLogic.featherAlpha(0f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.featherAlpha(1f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.featherAlpha(Float.NaN), 0.0001f)
        assertEquals(0.78f, CreatorCinematicsLogic.featherAlpha(0.5f), 0.0001f)
        assertEquals(0.78f, CreatorCinematicsLogic.featherAlpha(0.12f), 0.001f)
        var maxA = 0f
        for (i in 1..199) {
            val a = CreatorCinematicsLogic.featherAlpha(i / 200f)
            assertTrue(a in 0f..0.7801f)
            if (a > maxA) maxA = a
        }
        assertTrue(maxA > 0.75f)
    }

    @Test
    fun `sello de Kira y ondas de choque tienen envolventes seguras`() {
        for (i in 0..100) {
            val a = CreatorCinematicsLogic.kiraStampAlpha(i / 100f)
            assertTrue(a in 0.08f..CreatorCinematicsLogic.MAX_KIRA_STAMP_ALPHA + 0.0001f)
        }
        assertEquals(0.18f, CreatorCinematicsLogic.MAX_KIRA_STAMP_ALPHA, 0.0001f)
        assertTrue(CreatorCinematicsLogic.kiraStampAlpha(Float.NaN) in 0.08f..0.1801f)

        assertEquals(0f, CreatorCinematicsLogic.stampEnvelope(0f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.stampEnvelope(1f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.stampEnvelope(Float.NaN), 0.0001f)
        assertEquals(1f, CreatorCinematicsLogic.stampEnvelope(0.12f), 0.0001f)
        val mid = CreatorCinematicsLogic.stampEnvelope(0.5f)
        assertTrue(mid in 0.2f..0.5f)
        assertTrue(CreatorCinematicsLogic.stampEnvelope(0.7f) < mid)
        assertTrue(CreatorCinematicsLogic.stampEnvelope(0.11f) < 1f)

        assertEquals(2.1f, CreatorCinematicsLogic.stampScale(0f), 0.001f)
        assertEquals(1f, CreatorCinematicsLogic.stampScale(0.3f), 0.001f)
        assertEquals(1f, CreatorCinematicsLogic.stampScale(0.8f), 0.001f)
        assertEquals(2.1f, CreatorCinematicsLogic.stampScale(Float.NaN), 0.001f)
        var prevScale = 10f
        for (i in 0..50) {
            val sc = CreatorCinematicsLogic.stampScale(i / 50f)
            assertTrue(sc in 0.999f..2.1001f)
            assertTrue(sc <= prevScale + 0.0001f)
            prevScale = sc
        }

        assertEquals(0f, CreatorCinematicsLogic.shockwaveRadius(0f, 200f), 0.001f)
        assertEquals(100f, CreatorCinematicsLogic.shockwaveRadius(0.5f, 200f), 0.001f)
        assertEquals(200f, CreatorCinematicsLogic.shockwaveRadius(1f, 200f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.shockwaveRadius(0.5f, -20f), 0.001f)
        assertEquals(0f, CreatorCinematicsLogic.shockwaveAlpha(0f), 0.0001f)
        assertEquals(0f, CreatorCinematicsLogic.shockwaveAlpha(1f), 0.0001f)
        assertEquals(0.4f, CreatorCinematicsLogic.shockwaveAlpha(0.5f), 0.0001f)
        for (i in 1..99) {
            assertTrue(CreatorCinematicsLogic.shockwaveAlpha(i / 100f) in 0f..0.8001f)
        }
    }

    @Test
    fun `haces de energia, orbita y glifos de Kira respetan rangos`() {
        for (i in 0..100) {
            val p = i / 100f
            for (idx in 0 until 4) {
                val a = CreatorCinematicsLogic.energyRayAlpha(p, idx)
                assertTrue(a in 0.05f..0.1501f)
                val ang = CreatorCinematicsLogic.energyRayAngle(p, idx)
                assertTrue(ang in 0f..360f)
            }
        }
        assertTrue(CreatorCinematicsLogic.energyRayAlpha(Float.NaN, 0) in 0.05f..0.1501f)
        assertEquals(120f, CreatorCinematicsLogic.energyRayAngle(Float.NaN, 2), 0.001f)

        assertEquals(180f, CreatorCinematicsLogic.orbitAngle(0.5f, 0, 6), 0.01f)
        assertEquals(0f, CreatorCinematicsLogic.orbitAngle(0.5f, 3, 6), 0.01f)
        assertEquals(180f, CreatorCinematicsLogic.orbitAngle(0.5f, 1, 0), 0.01f)
        for (idx in 0 until 6) {
            val ang = CreatorCinematicsLogic.orbitAngle(Float.NaN, idx, 6)
            assertTrue(ang in 0f..360f)
        }

        val light = CreatorCinematicsLogic.orbitGlyphs(lMode = false)
        val l = CreatorCinematicsLogic.orbitGlyphs(lMode = true)
        assertNotEquals(light, l)
        assertTrue(light.contains("死"))
        assertTrue(light.contains("神"))
        assertTrue(l.contains("♞"))
        assertTrue(l.contains("♛"))
    }

    @Test
    fun `overdrive de creador esta montado sin afectar a no creadores`() {
        val creator = mainSource("com/auraplayer/ui/deathnote/CreatorCinematics.kt")
        listOf(
            "CREATOR_TRACK_TURN_DURATION_MS = 980L",
            "CREATOR_MODE_SWITCH_DURATION_MS = 920L",
            "FEATHER_COUNT = 5",
            "MAX_FEATHER_ALPHA = 0.78f",
            "fun featherSeedPhase(",
            "fun orbitGlyphs(",
            "fun stampEnvelope(",
            "fun shockwaveRadius(",
            "fun creatorTrackTurnDurationMs(",
            "// Overdrive: plumas rojas/teal",
            "PROTOCOLO SHINIGAMI",
            "PROTOCOLO L"
        ).forEach { token ->
            assertTrue("Falta '$token' en CreatorCinematics", creator.contains(token))
        }

        val atmosphere = mainSource("com/auraplayer/ui/deathnote/DeathNoteAtmosphere.kt")
        listOf(
            "drawCreatorFeather(",
            "segunda sombra de Ryuk",
            "CreatorCinematicsLogic.FEATHER_COUNT",
            "creatorFeatherPhase",
            "isCreator: Boolean = false"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteAtmosphere", atmosphere.contains(token))
        }

        val noteCinematics = mainSource("com/auraplayer/ui/deathnote/DeathNoteCinematics.kt")
        listOf(
            "CreatorCinematicsLogic.creatorTrackTurnDurationMs(isCreator)",
            "CreatorCinematicsLogic.creatorModeSwitchDurationMs(isCreator)",
            "CreatorCinematicsLogic.shockwaveRadius(p,",
            "CreatorCinematicsLogic.stampEnvelope(p)",
            "// PROTOCOLO SHINIGAMI",
            "\"KIRA\""
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteCinematics", noteCinematics.contains(token))
        }

        val hud = mainSource("com/auraplayer/ui/deathnote/DeathNoteHud.kt")
        listOf(
            "isCreator: Boolean = false",
            "Shinigami Eyes de creador activo",
            "rotate(degrees = if (live) phase * 360f else 0f, pivot = c)"
        ).forEach { token ->
            assertTrue("Falta '$token' en DeathNoteHud", hud.contains(token))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        val creatorArgs = Regex("isCreator = uiState\\.isCreator").findAll(player).count()
        assertTrue("PlayerScreen debe propagar isCreator a todas las capas nuevas", creatorArgs >= 6)

        val splash = mainSource("com/auraplayer/ui/components/DaveSplashIntro.kt")
        listOf(
            "creatorBurstProgress",
            "SYS://ACCESS // PROTOCOLO CREADOR",
            "CreatorCinematicsLogic.welcomeRingRadius(bp",
            "\"死\""
        ).forEach { token ->
            assertTrue("Falta '$token' en DaveSplashIntro", splash.contains(token))
        }
    }

    @Test
    fun `version 7_5_11 y novedades de overdrive configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 287"))
        assertTrue(gradle.contains("versionName = \"7.5.11\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Sello de Kira\" to",
            "\"Plumas rojas y doble Ryuk\" to",
            "\"Golpe de Death Note\" to",
            "\"Shinigami Eyes y splash de creador\" to"
        ).forEach { token ->
            assertTrue("Falta novedad $token", enhancements.contains(token))
        }
    }
}
