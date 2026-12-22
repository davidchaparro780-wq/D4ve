package com.auraplayer

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.5.12: versión calmada del creador y Cuaderno de Reglas sin lag. */
class V7512CreatorCalmTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `sin overdrive ni ruido visual en el reproductor`() {
        val creator = mainSource("com/auraplayer/ui/deathnote/CreatorCinematics.kt")
        listOf(
            "creator_feather_phase",
            "FEATHER_COUNT",
            "featherY",
            "stampEnvelope",
            "stampScale",
            "shockwaveAlpha",
            "energyRayAngle",
            "orbitAngle",
            "kiraStampAlpha"
        ).forEach { token ->
            assertFalse("No debe volver el ruido '$token'", creator.contains(token))
        }
        assertFalse(
            "La etiqueta inferior de protocolo no debe estar en el reproductor",
            creator.contains("PROTOCOLO SHINIGAMI")
        )

        val atmosphere = mainSource("com/auraplayer/ui/deathnote/DeathNoteAtmosphere.kt")
        listOf(
            "creatorGlyphPhase",
            "creatorFeatherPhase",
            "drawCreatorFeather",
            "CreatorCinematicsLogic.creatorRainX",
            "CreatorCinematicsLogic.creatorGlyphPool",
            "segunda sombra de Ryuk"
        ).forEach { token ->
            assertFalse("No debe volver el ruido '$token'", atmosphere.contains(token))
        }
        assertTrue(atmosphere.contains("drawCreatorShinigamiEye("))
        assertTrue(atmosphere.contains("dn_creator_eye"))
    }

    @Test
    fun `insignia, hud, splash y bienvenida quedan sobrios`() {
        val components = mainSource("com/auraplayer/ui/deathnote/DeathNoteComponents.kt")
        assertFalse(components.contains("CreatorCinematicsLogic.glitchOffset"))
        assertFalse(components.contains("Columnas de glitch verticales"))
        assertTrue(components.contains("SYS://OWNER · D4VE"))
        assertTrue(components.contains("drawCreatorWelcomeWing("))

        val hud = mainSource("com/auraplayer/ui/deathnote/DeathNoteHud.kt")
        assertTrue(hud.contains("isCreator: Boolean = false"))
        assertTrue(hud.contains("Shinigami Eyes de creador activo"))
        assertFalse("El ojo de la esquina no debe girar", hud.contains("rotate(degrees = if (live) phase * 360f"))
        assertFalse("Sin marcas orbitales extra alrededor del ojo", hud.contains("for (i in 0 until 4)"))

        val splash = mainSource("com/auraplayer/ui/components/DaveSplashIntro.kt")
        assertTrue(splash.contains("creatorBurstProgress"))
        assertTrue(splash.contains("SYS://ACCESS // PROTOCOLO CREADOR"))
        assertTrue(splash.contains("CreatorCinematicsLogic.welcomeRingRadius(bp"))
        assertFalse("El splash del creador no lleva kanji gigante", splash.contains("\"死\""))
        assertFalse(splash.contains("creatorStampPaint"))
    }

    @Test
    fun `novedades y version actualizadas sin prometer overdrive`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 288"))
        assertTrue(gradle.contains("versionName = \"7.5.12\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Sello de Kira\" to",
            "\"Plumas rojas y doble Ryuk\" to",
            "\"Golpe de Death Note\" to",
            "\"Shinigami Eyes y splash de creador\" to"
        ).forEach { token ->
            assertFalse("La novedad de overdrive $token debe desaparecer", enhancements.contains(token))
        }
        listOf(
            "\"Sello de creador\" to",
            "\"Ojo de Shinigami ampliado\" to",
            "\"Insignia y bienvenida de creador\" to",
            "\"Cinemáticas de creador\" to"
        ).forEach { token ->
            assertTrue("Falta novedad limpia $token", enhancements.contains(token))
        }
    }

    @Test
    fun `reglas del cuaderno indexan identidades y precompilan regex`() {
        val rules = mainSource("com/auraplayer/data/repository/CuadernoReglas.kt")
        assertTrue(rules.contains("private val DIACRITIC_MARKS = Regex(\"\\\\p{M}+\")"))
        assertTrue(rules.contains("private val MULTI_SPACE = Regex(\"\\\\s+\")"))
        assertTrue(rules.contains("private class SongIdentityIndex"))
        assertTrue(rules.contains("accumulateListened("))
        assertFalse("normalizeText no debe recompilar regex en cada llamada", rules.contains(".replace(Regex("))
    }
}
