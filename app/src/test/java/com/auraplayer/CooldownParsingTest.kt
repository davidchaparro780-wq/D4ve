package com.auraplayer

import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.YouTubeMusicRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class CooldownParsingTest {

    @Before
    fun setUp() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @After
    fun tearDown() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @Test
    fun `retry after seconds are parsed and clamped`() {
        assertEquals(120_000L, YouTubeMusicRepository.parseRetryAfterMs("120"))
        assertEquals(120_000L, YouTubeMusicRepository.parseRetryAfterMs("  120  "))
        // Mínimo 30s y máximo 30min para no martillear la fuente.
        assertEquals(30_000L, YouTubeMusicRepository.parseRetryAfterMs("5"))
        assertEquals(30_000L, YouTubeMusicRepository.parseRetryAfterMs("0"))
        assertEquals(30_000L, YouTubeMusicRepository.parseRetryAfterMs("-10"))
        assertEquals(1_800_000L, YouTubeMusicRepository.parseRetryAfterMs("9999"))
    }

    @Test
    fun `retry after http date is parsed relative to now`() {
        val nowMs = Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()
        val header = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            ZonedDateTime.ofInstant(Instant.parse("2026-12-20T12:02:00Z"), ZoneOffset.UTC)
        )
        assertEquals(120_000L, YouTubeMusicRepository.parseRetryAfterMs(header, nowMs))
    }

    @Test
    fun `retry after missing invalid or past date uses default or minimum`() {
        val default = 300_000L
        assertEquals(default, YouTubeMusicRepository.parseRetryAfterMs(null))
        assertEquals(default, YouTubeMusicRepository.parseRetryAfterMs(""))
        assertEquals(default, YouTubeMusicRepository.parseRetryAfterMs("   "))
        assertEquals(default, YouTubeMusicRepository.parseRetryAfterMs("not-a-date"))

        val nowMs = Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()
        val pastHeader = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            ZonedDateTime.ofInstant(Instant.parse("2026-12-20T11:50:00Z"), ZoneOffset.UTC)
        )
        assertEquals(30_000L, YouTubeMusicRepository.parseRetryAfterMs(pastHeader, nowMs))

        val farFutureHeader = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            ZonedDateTime.ofInstant(Instant.parse("2026-12-20T18:00:00Z"), ZoneOffset.UTC)
        )
        assertEquals(1_800_000L, YouTubeMusicRepository.parseRetryAfterMs(farFutureHeader, nowMs))
    }

    @Test
    fun `default five minute cooldown is applied and expires cleanly`() {
        val now = 1_000_000L
        val defaultDuration = YouTubeMusicRepository.parseRetryAfterMs(null)
        assertEquals(300_000L, defaultDuration)
        SourceChainConfig.setCooldown(
            SourceChainConfig.YOUTUBE_SEARCH_KEY,
            defaultDuration,
            "HTTP 429",
            nowMs = now
        )
        assertEquals(300_000L, SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_SEARCH_KEY, now))
        assertTrue(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_SEARCH_KEY, now + 299_999L))
        assertFalse(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_SEARCH_KEY, now + 300_000L))
        assertEquals(0L, SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_SEARCH_KEY, now + 300_000L))
        assertNull(SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_SEARCH_KEY))
    }

    @Test
    fun `bot block detection covers 429 403 and login required`() {
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit(null, 429))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit(null, 403))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit("LOGIN_REQUIRED"))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit("Sign in to confirm you're not a bot"))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit("HTTP 429 Too Many Requests"))
        assertFalse(YouTubeMusicRepository.isBotBlockOrRateLimit("Network timeout", 500))
        assertFalse(YouTubeMusicRepository.isBotBlockOrRateLimit(null))
    }

    @Test
    fun `friendly block messages are spanish and mention open alternatives`() {
        val rate = YouTubeMusicRepository.formatUserFriendlyBlockMessage("HTTP 429")
        assertTrue(rate.contains("HTTP 429"))
        assertTrue(rate.contains("Audius"))

        val forbidden = YouTubeMusicRepository.formatUserFriendlyBlockMessage("HTTP 403")
        assertTrue(forbidden.contains("HTTP 403"))
        assertTrue(forbidden.contains("Audius"))

        val login = YouTubeMusicRepository.formatUserFriendlyBlockMessage("LOGIN_REQUIRED")
        assertTrue(login.contains("verificación"))
        assertTrue(login.contains("Audius"))

        val unknown = YouTubeMusicRepository.formatUserFriendlyBlockMessage(null)
        assertTrue(unknown.contains("no está disponible"))
    }
}
