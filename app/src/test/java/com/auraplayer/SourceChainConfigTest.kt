package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.SourceChainConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SourceChainConfigTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        source: String
    ) = OnlineTrack(
        id = id,
        title = title,
        artist = artist,
        album = "Test",
        durationSec = 120,
        audioUrl = "https://example.com/$id.mp3",
        coverUrl = "",
        source = source
    )

    @Before
    fun setUp() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        SourceChainConfig.recordSourceUsed("—")
    }

    @After
    fun tearDown() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        SourceChainConfig.recordSourceUsed("—")
    }

    @Test
    fun youtubeCooldownIsSharedBetweenSearchAndPlayer() {
        val now = 1_000_000L
        SourceChainConfig.setCooldown(
            SourceChainConfig.YOUTUBE_SEARCH_KEY,
            30_000L,
            "HTTP 429",
            nowMs = now
        )
        assertTrue(SourceChainConfig.isYouTubePaused(now))
        assertTrue(SourceChainConfig.isYouTubeSearchCoolingDown(now))
        assertFalse(SourceChainConfig.isYouTubePlayerCoolingDown(now))
        assertEquals(30_000L, SourceChainConfig.youtubeCooldownRemainingMs(now))
        assertEquals("HTTP 429", SourceChainConfig.youtubeCooldownReason(now))
        assertEquals(30L, SourceChainConfig.snapshotCooldowns(now)["YouTube"]?.first)
        assertEquals("HTTP 429", SourceChainConfig.snapshotCooldowns(now)["YouTube"]?.second)

        SourceChainConfig.setCooldown(
            SourceChainConfig.YOUTUBE_PLAYER_KEY,
            60_000L,
            "HTTP 403",
            nowMs = now
        )
        assertEquals(60_000L, SourceChainConfig.youtubeCooldownRemainingMs(now))
        assertEquals("HTTP 403", SourceChainConfig.youtubeCooldownReason(now))
        assertTrue(SourceChainConfig.isYouTubePlayerCoolingDown(now))

        // Al expirar el tiempo ya no está en pausa.
        assertFalse(SourceChainConfig.isYouTubePaused(now + 60_001L))

        SourceChainConfig.clearYouTubeCooldowns()
        assertFalse(SourceChainConfig.isYouTubePaused(now))
        assertNull(SourceChainConfig.youtubeCooldownReason(now))
    }

    @Test
    fun sourceEnableDisableAndLastSourceUsedTrackRevision() {
        val before = SourceChainConfig.revision.value
        SourceChainConfig.setEnabled("ccMixter", false)
        assertFalse(SourceChainConfig.isEnabled("ccMixter"))
        assertFalse(SourceChainConfig.enabledSources().contains("ccMixter"))
        assertTrue(SourceChainConfig.revision.value > before)

        SourceChainConfig.recordSourceUsed("Audius")
        assertEquals("Audius", SourceChainConfig.lastSourceUsed)

        SourceChainConfig.setEnabled("ccMixter", true)
        assertTrue(SourceChainConfig.isEnabled("ccMixter"))
    }

    @Test
    fun dedupeIsExactByTitleArtistSourceAndThenRanksPriority() {
        val tracks = listOf(
            track("dz", "Same", "Artist", "Deezer"),
            track("cc", "Same", "Artist", "ccMixter"),
            track("au", "Same", "Artist", "Audius"),
            track("au_dup", "  same ", "ARTIST", "Audius"),
            track("yt", "Same", "Artist", "YouTube")
        )
        val result = SourceChainConfig.dedupeAndRank(tracks, "Same")
        assertEquals(4, result.size)
        assertEquals(listOf("YouTube", "Audius", "ccMixter", "Deezer"), result.map { it.source })
    }
}
