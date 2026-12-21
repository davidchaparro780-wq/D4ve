package com.auraplayer

import com.auraplayer.data.repository.EMAIL_VERIFICATION_RESEND_COOLDOWN_MS
import com.auraplayer.data.repository.verificationResendButtonLabel
import com.auraplayer.data.repository.verificationResendCooldownRemainingMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerificationResendCooldownTest {

    @Test
    fun cooldownIsFullBeforeAnySendAndAfterClockSkew() {
        assertEquals(0L, verificationResendCooldownRemainingMs(0L, 1_000_000L))
        assertEquals(
            EMAIL_VERIFICATION_RESEND_COOLDOWN_MS,
            verificationResendCooldownRemainingMs(1_000_000L, 900_000L)
        )
    }

    @Test
    fun cooldownCountsDownAndReachesZero() {
        val sentAt = 1_700_000_000_000L
        assertEquals(60_000L, verificationResendCooldownRemainingMs(sentAt, sentAt))
        assertEquals(45_000L, verificationResendCooldownRemainingMs(sentAt, sentAt + 15_000L))
        assertEquals(0L, verificationResendCooldownRemainingMs(sentAt, sentAt + 60_000L))
        assertEquals(0L, verificationResendCooldownRemainingMs(sentAt, sentAt + 120_000L))
    }

    @Test
    fun buttonLabelShowsCountdownWhenActive() {
        assertEquals("Reenviar correo", verificationResendButtonLabel(0L))
        assertEquals("Reenviar correo", verificationResendButtonLabel(-10L))
        assertEquals("Reenviar en 60s", verificationResendButtonLabel(60_000L))
        assertEquals("Reenviar en 1s", verificationResendButtonLabel(500L))
        assertTrue(verificationResendButtonLabel(45_000L).contains("45s"))
    }
}
