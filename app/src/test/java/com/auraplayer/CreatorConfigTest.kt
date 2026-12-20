package com.auraplayer

import com.auraplayer.util.CreatorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CreatorConfigTest {

    @Test
    fun exactCreatorEmailMatches() {
        assertTrue(CreatorConfig.isCreator(CreatorConfig.CREATOR_EMAIL))
        assertTrue(CreatorConfig.isCreator("Davidchaparro780@gmail.com"))
    }

    @Test
    fun caseInsensitiveAndTrimmedMatches() {
        assertTrue(CreatorConfig.isCreator("davidchaparro780@gmail.com"))
        assertTrue(CreatorConfig.isCreator("DAVIDCHAPARRO780@GMAIL.COM"))
        assertTrue(CreatorConfig.isCreator("  DavidChaparro780@Gmail.com  "))
        assertTrue(CreatorConfig.isCreator("\tDavidchaparro780@gmail.com\n"))
    }

    @Test
    fun nearMissesDoNotMatch() {
        assertFalse(CreatorConfig.isCreator("davidchaparro780@gmail.co"))
        assertFalse(CreatorConfig.isCreator("davidchaparro7801@gmail.com"))
        assertFalse(CreatorConfig.isCreator("xDavidchaparro780@gmail.com"))
        assertFalse(CreatorConfig.isCreator("Davidchaparro780@gmail.com.evil.com"))
        assertFalse(CreatorConfig.isCreator("Davidchaparro780@hotmail.com"))
        assertFalse(CreatorConfig.isCreator("david chaparro780@gmail.com"))
    }

    @Test
    fun nullAndEmptyDoNotMatch() {
        assertFalse(CreatorConfig.isCreator(null))
        assertFalse(CreatorConfig.isCreator(""))
        assertFalse(CreatorConfig.isCreator("   "))
    }

    @Test
    fun creatorEmailConstantIsExact() {
        assertEquals("Davidchaparro780@gmail.com", CreatorConfig.CREATOR_EMAIL)
    }
}
