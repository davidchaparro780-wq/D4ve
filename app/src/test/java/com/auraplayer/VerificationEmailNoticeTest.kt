package com.auraplayer

import com.auraplayer.ui.components.VERIFICATION_RESENT_NOTICE
import com.auraplayer.ui.components.verificationEmailNotice
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los avisos de verificación deben explicar cómo recuperar el correo si cae en Spam. */
class VerificationEmailNoticeTest {

    @Test
    fun `registration notice mentions inbox and spam instructions`() {
        val notice = verificationEmailNotice(isRegistration = true)
        assertTrue(notice.contains("Spam", ignoreCase = true))
        assertTrue(notice.contains("No es spam", ignoreCase = true))
        assertTrue(notice.contains("Ya verifiqué", ignoreCase = true))
    }

    @Test
    fun `login notice mentions spam folder`() {
        val notice = verificationEmailNotice(isRegistration = false)
        assertTrue(notice.contains("Spam", ignoreCase = true))
        assertTrue(notice.contains("No es spam", ignoreCase = true))
    }

    @Test
    fun `resend notice mentions inbox and spam`() {
        assertTrue(VERIFICATION_RESENT_NOTICE.contains("Reenviado", ignoreCase = true))
        assertTrue(VERIFICATION_RESENT_NOTICE.contains("Spam", ignoreCase = true))
        assertTrue(VERIFICATION_RESENT_NOTICE.contains("No es spam", ignoreCase = true))
    }
}
