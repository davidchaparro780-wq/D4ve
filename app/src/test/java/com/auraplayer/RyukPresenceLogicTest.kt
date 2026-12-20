package com.auraplayer

import com.auraplayer.ui.deathnote.RyukPresenceLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RyukPresenceLogicTest {

    @Test
    fun `feather overlay is gated by reduced motion`() {
        assertTrue(RyukPresenceLogic.shouldShowFeatherOverlay(reducedMotion = false))
        assertFalse(RyukPresenceLogic.shouldShowFeatherOverlay(reducedMotion = true))
        assertEquals(400L, RyukPresenceLogic.OVERLAY_DURATION_MS)
        assertTrue(RyukPresenceLogic.ALL_SOURCES_FAILED_TEXT.contains("NINGUNA FUENTE RESPONDIÓ"))
    }

    @Test
    fun `broken apple shows during cooldown and regrows on expiry`() {
        assertTrue(RyukPresenceLogic.shouldShowBrokenApple(1000L))
        assertFalse(RyukPresenceLogic.shouldShowBrokenApple(0L))
        assertFalse(RyukPresenceLogic.shouldShowBrokenApple(-5L))
        assertEquals(0f, RyukPresenceLogic.regrowthFraction(60_000L, 60_000L))
        assertEquals(0.5f, RyukPresenceLogic.regrowthFraction(30_000L, 60_000L))
        assertEquals(1f, RyukPresenceLogic.regrowthFraction(0L, 60_000L))
        assertEquals("01:05", RyukPresenceLogic.formatCooldown(65_000L))
        assertEquals("00:01", RyukPresenceLogic.formatCooldown(0L))
    }

    @Test
    fun `apple bite animation is disabled with reduced motion`() {
        assertEquals(0f, RyukPresenceLogic.biteRadiusFraction(reducedMotion = true, consumeProgress = 0.2f))
        assertTrue(RyukPresenceLogic.biteRadiusFraction(false, 0f) > 0.3f)
        assertEquals(0f, RyukPresenceLogic.biteRadiusFraction(false, 1f))
    }
}
