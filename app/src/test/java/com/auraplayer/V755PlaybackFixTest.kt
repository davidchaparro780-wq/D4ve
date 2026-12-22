package com.auraplayer

import com.auraplayer.audio.PlaybackPolishLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones de reproducción 7.5.5: velocidad que quedaba en 2x/efectos persistentes y crossfade que repetía la intro. */
class V755PlaybackFixTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `crossfade gains mantiene curva continua y acota progreso invalido`() {
        val (out0, in0) = PlaybackPolishLogic.crossfadeGains(0f)
        assertEquals(1f, out0, 0.0001f)
        assertEquals(0f, in0, 0.0001f)
        val (out1, in1) = PlaybackPolishLogic.crossfadeGains(1f)
        assertEquals(0f, out1, 0.0001f)
        assertEquals(1f, in1, 0.0001f)
        val (outMid, inMid) = PlaybackPolishLogic.crossfadeGains(0.5f)
        assertEquals(0.7071f, outMid, 0.001f)
        assertEquals(0.7071f, inMid, 0.001f)
        val (outNeg, inNeg) = PlaybackPolishLogic.crossfadeGains(-2f)
        assertEquals(1f, outNeg, 0.0001f)
        assertEquals(0f, inNeg, 0.0001f)
        val (outBig, inBig) = PlaybackPolishLogic.crossfadeGains(5f)
        assertEquals(0f, outBig, 0.0001f)
        assertEquals(1f, inBig, 0.0001f)
        val (outNan, inNan) = PlaybackPolishLogic.crossfadeGains(Float.NaN)
        assertEquals(1f, outNan, 0.0001f)
        assertEquals(0f, inNan, 0.0001f)
    }

    @Test
    fun `posicion de reanudacion evita repetir intro y respeta duracion`() {
        assertEquals(0L, PlaybackPolishLogic.crossfadeResumePositionMs(0L, 200_000L))
        assertEquals(0L, PlaybackPolishLogic.crossfadeResumePositionMs(-50L, 200_000L))
        assertEquals(0L, PlaybackPolishLogic.crossfadeResumePositionMs(150L, 200_000L))
        assertEquals(650L, PlaybackPolishLogic.crossfadeResumePositionMs(650L, 200_000L))
        assertEquals(200_000L, PlaybackPolishLogic.crossfadeResumePositionMs(999_999L, 200_000L))
        assertEquals(900L, PlaybackPolishLogic.crossfadeResumePositionMs(900L, -1L))
    }

    @Test
    fun `gesto de 2x restaura velocidad capturada antes del boost`() {
        val source = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "var preBoostSpeed = 1.0f",
            "var preBoostPitch = 1.0f",
            "preBoostSpeed = latestSpeedForGestures",
            "preBoostPitch = latestPitchForGestures",
            "onAudioFxChange(2.0f, preBoostPitch)",
            "onAudioFxChange(preBoostSpeed, preBoostPitch)",
            "viralEffectsManager.cycleMode(null)",
            "onAudioFxChange(nextMode.speed, nextMode.speed)"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", source.contains(token))
        }
        assertFalse(source.contains("onAudioFxChange(latestSpeedForGestures, latestPitchForGestures)"))
    }

    @Test
    fun `efectos de velocidad no persisten y el servicio no los reaplica por pista`() {
        val vibe = mainSource("com/auraplayer/audio/VibeModeManager.kt")
        assertTrue(vibe.contains("currentVibe = AudioVibe.NORMAL"))
        assertTrue(vibe.contains("remove(KEY_VIBE)"))
        assertFalse(vibe.contains("putString(KEY_VIBE"))
        assertTrue(vibe.contains("vibeForcedSpatial8D"))

        val viral = mainSource("com/auraplayer/audio/ViralAudioEffectsManager.kt")
        assertFalse(viral.contains("getSharedPreferences"))
        assertFalse(viral.contains("viral_mode"))
        assertTrue(viral.contains("var currentMode: ViralAudioMode = ViralAudioMode.NORMAL"))

        val service = mainSource("com/auraplayer/service/PlaybackService.kt")
        assertEquals(1, Regex("VibeModeManager\\.setVibe").findAll(service).count())
        listOf(
            "deck.playbackParameters = player.playbackParameters",
            "overlapSourceIndex",
            "MEDIA_ITEM_TRANSITION_REASON_AUTO",
            "PlaybackPolishLogic.crossfadeResumePositionMs",
            "PlaybackPolishLogic.crossfadeGains",
            "CROSSFADE_HANDOFF_REMAINING_MS"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlaybackService", service.contains(token))
        }
    }

    @Test
    fun `ui sincroniza velocidad real y version 7_5_5 configurada`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        listOf(
            "override fun onPlaybackParametersChanged(",
            "playbackSpeed = playbackParameters.speed",
            "playbackPitch = playbackParameters.pitch",
            "val next = com.auraplayer.audio.VibeModeManager.cycleNext(controller ?: PlaybackService.activePlayer)",
            "playerViewModel?.setAudioFx(next.speed, next.pitch)"
        ).forEach { token ->
            assertTrue("Falta '$token' en MainActivity", main.contains(token))
        }

        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 287"))
        assertTrue(gradle.contains("versionName = \"7.5.11\""))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        assertTrue(enhancements.contains("\"Velocidad estable\" to"))
        assertTrue(enhancements.contains("\"Crossfade sin repetir\" to"))
        assertTrue(enhancements.contains("\"Reverb temporal limpio\" to"))
    }
}
