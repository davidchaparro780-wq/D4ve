package com.auraplayer

import com.auraplayer.audio.AudioEffectsGating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectsGatingTest {

    @Test
    fun `effects only attach with a positive audio session id`() {
        assertFalse(AudioEffectsGating.shouldAttachEffects(0))
        assertFalse(AudioEffectsGating.shouldAttachEffects(-1))
        assertTrue(AudioEffectsGating.shouldAttachEffects(42))
        assertFalse(AudioEffectsGating.shouldApplyHardware(enabled = true, audioSessionId = 0))
        assertFalse(AudioEffectsGating.shouldApplyHardware(enabled = false, audioSessionId = 42))
        assertTrue(AudioEffectsGating.shouldApplyHardware(enabled = true, audioSessionId = 42))
    }

    @Test
    fun `visualizer runs only playing foreground with session and without reduced motion`() {
        assertTrue(
            AudioEffectsGating.shouldRunVisualizer(
                isPlaying = true,
                isAppInForeground = true,
                reducedMotion = false,
                audioSessionId = 7
            )
        )
        assertFalse(
            AudioEffectsGating.shouldRunVisualizer(
                isPlaying = false, isAppInForeground = true, reducedMotion = false, audioSessionId = 7
            )
        )
        assertFalse(
            AudioEffectsGating.shouldRunVisualizer(
                isPlaying = true, isAppInForeground = false, reducedMotion = false, audioSessionId = 7
            )
        )
        assertFalse(
            AudioEffectsGating.shouldRunVisualizer(
                isPlaying = true, isAppInForeground = true, reducedMotion = true, audioSessionId = 7
            )
        )
        assertFalse(
            AudioEffectsGating.shouldRunVisualizer(
                isPlaying = true, isAppInForeground = true, reducedMotion = false, audioSessionId = -1
            )
        )
    }

    @Test
    fun `organic fallback engages without hardware or live fft data`() {
        assertTrue(AudioEffectsGating.useOrganicFallback(isPlaying = true, hasRecentRealData = false, hardwareAttached = true))
        assertTrue(AudioEffectsGating.useOrganicFallback(isPlaying = true, hasRecentRealData = true, hardwareAttached = false))
        assertFalse(AudioEffectsGating.useOrganicFallback(isPlaying = true, hasRecentRealData = true, hardwareAttached = true))
        assertFalse(AudioEffectsGating.useOrganicFallback(isPlaying = false, hasRecentRealData = false, hardwareAttached = false))
    }

    @Test
    fun `bar energy is clamped and static when inactive`() {
        assertEquals(0.06f, AudioEffectsGating.barEnergy(0.9f, 3, 28, active = false))
        val energies = (0 until 28).map { AudioEffectsGating.barEnergy(1f, it, 28, active = true) }
        assertTrue(energies.all { it in 0.04f..1f })
        assertTrue(energies.max() > 0.9f)
        assertTrue(energies.min() < 0.6f)
        assertEquals(1f, AudioEffectsGating.barEnergy(2f, 14, 28, active = true), 0.001f)
    }

    @Test
    fun `fallback messages cover no session and unavailable hardware`() {
        assertEquals(
            AudioEffectsGating.FALLBACK_NO_SESSION,
            AudioEffectsGating.fallbackMessage(audioSessionId = 0, hardwareAvailable = false)
        )
        assertEquals(
            AudioEffectsGating.FALLBACK_HARDWARE_UNAVAILABLE,
            AudioEffectsGating.fallbackMessage(audioSessionId = 12, hardwareAvailable = false)
        )
        assertNull(AudioEffectsGating.fallbackMessage(audioSessionId = 12, hardwareAvailable = true))
        assertNotNull(AudioEffectsGating.FALLBACK_NO_SESSION)
    }
}
