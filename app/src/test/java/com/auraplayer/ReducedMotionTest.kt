package com.auraplayer

import com.auraplayer.ui.motion.MotionGate
import com.auraplayer.ui.motion.MotionPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifica que la única fuente de verdad de reduced motion desactive los
 * loops infinitos (scanlines, ambient vignette, grain, visualizer, etc.) y
 * que los hooks de Phase 3 queden colapsados a un estado estático.
 */
class ReducedMotionTest {

    @After
    fun tearDown() {
        MotionPreferences.setReducedMotionForTest(false)
    }

    @Test
    fun `system animation scales zero enable reduced motion`() {
        assertTrue(MotionPreferences.computeReducedMotion(0f, 1f, 1f))
        assertTrue(MotionPreferences.computeReducedMotion(1f, 0f, 1f))
        assertTrue(MotionPreferences.computeReducedMotion(1f, 1f, 0f))
        assertFalse(MotionPreferences.computeReducedMotion(1f, 1f, 1f))
        assertFalse(MotionPreferences.computeReducedMotion(0.5f, 0.5f, 0.5f))
    }

    @Test
    fun `reduced motion disables scanline and ambient infinite loops`() {
        assertFalse(MotionGate.isInfiniteLoopEnabled(true))
        assertFalse(MotionGate.isLoopActive(MotionGate.SCANLINES, true))
        assertFalse(MotionGate.isLoopActive(MotionGate.AMBIENT, true))
        assertFalse(MotionGate.isLoopActive(MotionGate.GRAIN, true))
        assertFalse(MotionGate.isLoopActive(MotionGate.VISUALIZER, true))
        assertFalse(MotionGate.isLoopActive(MotionGate.BREATHING_TILT, true))
        assertFalse(MotionGate.isLoopActive(MotionGate.CREATOR_BADGE, true))

        val reducedFlags = MotionGate.flags(reducedMotion = true)
        assertFalse(reducedFlags.scanlines)
        assertFalse(reducedFlags.ambientVignette)
        assertFalse(reducedFlags.grainShift)
        assertFalse(reducedFlags.visualizerBars)
        assertFalse(reducedFlags.breathingTilt)
        assertFalse(reducedFlags.creatorBadgePulse)
        assertFalse(reducedFlags.trackArtReveal)
        assertFalse(reducedFlags.anyEnabled)

        val normalFlags = MotionGate.flags(reducedMotion = false)
        assertTrue(normalFlags.scanlines)
        assertTrue(normalFlags.ambientVignette)
        assertTrue(normalFlags.visualizerBars)
        assertTrue(normalFlags.anyEnabled)
        assertTrue(MotionGate.isLoopActive(MotionGate.SCANLINES, false))
        assertTrue(MotionGate.isLoopActive(MotionGate.AMBIENT, false))
    }

    @Test
    fun `gated values and phase 3 reveal collapse to static under reduced motion`() {
        assertEquals(0.05f, MotionGate.gatedValue(true, 0.05f, 0.10f), 0.0001f)
        assertEquals(0.10f, MotionGate.gatedValue(false, 0.05f, 0.10f), 0.0001f)
        assertEquals(0f, MotionGate.revealFraction(true, 0f), 0.0001f)
        assertEquals(1f, MotionGate.revealFraction(true, 0.25f), 0.0001f)
        assertEquals(0.25f, MotionGate.revealFraction(false, 0.25f), 0.0001f)
        assertEquals(1f, MotionGate.revealFraction(false, 2f), 0.0001f)
    }

    @Test
    fun `preference state flow is reactive and single source of truth`() {
        MotionPreferences.setReducedMotionForTest(false)
        assertFalse(MotionPreferences.isReducedMotion)
        assertFalse(MotionPreferences.reducedMotion.value)

        MotionPreferences.setReducedMotionForTest(true)
        assertTrue(MotionPreferences.isReducedMotion)
        assertTrue(MotionPreferences.reducedMotion.value)

        MotionPreferences.setReducedMotionForTest(false)
        assertFalse(MotionPreferences.isReducedMotion)
        assertFalse(MotionPreferences.reducedMotion.value)
    }
}
