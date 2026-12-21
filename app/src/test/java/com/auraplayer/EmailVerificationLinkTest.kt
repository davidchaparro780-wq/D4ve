package com.auraplayer

import com.auraplayer.util.extractEmailVerificationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmailVerificationLinkTest {

    @Test
    fun extractsCodeFromFirebaseVerificationLink() {
        val url = "https://daveplayer-51e85.firebaseapp.com/__/auth/action" +
            "?mode=verifyEmail&oobCode=ABC123xyz&apiKey=AIzaFake&lang=es"
        assertEquals("ABC123xyz", extractEmailVerificationCode(url))
    }

    @Test
    fun decodesUrlEncodedCode() {
        val url = "https://daveplayer-51e85.firebaseapp.com/__/auth/action" +
            "?oobCode=code%2Bwith%2Fchars%3D&mode=verifyEmail"
        assertEquals("code+with/chars=", extractEmailVerificationCode(url))
    }

    @Test
    fun rejectsOtherModesHostsSchemesAndMissingCode() {
        assertNull(
            extractEmailVerificationCode(
                "https://daveplayer-51e85.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=ABC"
            )
        )
        assertNull(
            extractEmailVerificationCode(
                "https://otro-proyecto.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=ABC"
            )
        )
        assertNull(
            extractEmailVerificationCode(
                "http://daveplayer-51e85.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=ABC"
            )
        )
        assertNull(
            extractEmailVerificationCode(
                "https://daveplayer-51e85.firebaseapp.com/__/auth/action?mode=verifyEmail"
            )
        )
        assertNull(extractEmailVerificationCode(null))
        assertNull(extractEmailVerificationCode("no es una url"))
    }
}
