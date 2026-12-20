package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.GlobalSearchService
import com.auraplayer.data.repository.SearchProviders
import com.auraplayer.data.repository.SourceChainConfig
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

class GlobalSearchFallbackCoverageTest {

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
        durationSec = 180,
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
    fun `youtube cooldown reasons 429 403 and login required skip youtube and fallback in order`() = runBlocking {
        val reasons = listOf("HTTP 429", "HTTP 403", "LOGIN_REQUIRED")
        for (reason in reasons) {
            SourceChainConfig.clearAllCooldowns()
            SourceChainConfig.recordSourceUsed("—")
            var youtubeCalled = false
            val providers = SearchProviders(
                youtube = {
                    youtubeCalled = true
                    listOf(track("yt_1", "Luna", "Feid", "YouTube"))
                },
                audius = { listOf(track("au_1", "Luna", "Feid", "Audius")) },
                archive = { listOf(track("ia_1", "Luna", "Feid", "Archive")) },
                jamendo = { _, _ -> listOf(track("jm_1", "Luna", "Feid", "Jamendo")) },
                soulseek = { listOf(track("sl_1", "Luna", "Feid", "Soulseek")) },
                ccMixter = { listOf(track("cc_1", "Luna", "Feid", "ccMixter")) },
                deezer = { listOf(track("dz_1", "Luna", "Feid", "Deezer")) }
            )
            val service = GlobalSearchService(providers)
            SourceChainConfig.setCooldown(
                SourceChainConfig.YOUTUBE_SEARCH_KEY,
                60_000L,
                reason,
                nowMs = System.currentTimeMillis()
            )
            val results = service.searchOrExtract("Luna", "Todas")
            assertFalse("YouTube no debe consultarse con cooldown $reason", youtubeCalled)
            assertEquals(
                "Orden de fallback incorrecto para $reason",
                listOf("Audius", "Archive", "Jamendo", "Soulseek", "ccMixter", "Deezer"),
                results.map { it.source }
            )
            assertEquals("Audius", SourceChainConfig.lastSourceUsed)
            assertEquals(6, results.size)
        }
    }

    @Test
    fun `youtube disabled is skipped even without cooldown`() = runBlocking {
        var youtubeCalled = false
        val providers = SearchProviders(
            youtube = {
                youtubeCalled = true
                listOf(track("yt_1", "Luna", "Feid", "YouTube"))
            },
            archive = { listOf(track("ia_1", "Luna", "Feid", "Archive")) }
        )
        val service = GlobalSearchService(providers)
        SourceChainConfig.setEnabled("YouTube", false)
        val results = service.searchOrExtract("Luna", "Todas")
        assertFalse(youtubeCalled)
        assertEquals(listOf("Archive"), results.map { it.source })
        assertEquals("Archive", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `fuzzy relevance ranking beats source priority for typos`() = runBlocking {
        val exactOnYoutube = track("yt_1", "Luna", "Feid", "YouTube")
        val fuzzyOnAudius = track("au_1", "Lunaa", "Feid", "Audius")
        val unrelatedOnDeezer = track("dz_1", "Otra Cosa", "Otro", "Deezer")
        val providers = SearchProviders(
            youtube = { listOf(exactOnYoutube) },
            audius = { listOf(fuzzyOnAudius) },
            deezer = { listOf(unrelatedOnDeezer) }
        )
        val service = GlobalSearchService(providers)

        assertTrue(
            SourceChainConfig.relevanceScore(exactOnYoutube, "Luna") >
                SourceChainConfig.relevanceScore(fuzzyOnAudius, "Luna")
        )
        assertTrue(
            SourceChainConfig.relevanceScore(fuzzyOnAudius, "Luna") >
                SourceChainConfig.relevanceScore(unrelatedOnDeezer, "Luna")
        )
        val results = service.searchOrExtract("Luna", "Todas")
        assertEquals(listOf("yt_1", "au_1", "dz_1"), results.map { it.id })
    }

    @Test
    fun `equal relevance ties break by source priority order`() {
        val tracks = listOf(
            track("dz", "Starlight", "Nova", "Deezer"),
            track("cc", "Starlight", "Nova", "ccMixter"),
            track("ia", "Starlight", "Nova", "Archive"),
            track("au", "Starlight", "Nova", "Audius"),
            track("yt", "Starlight", "Nova", "YouTube")
        )
        val ranked = SourceChainConfig.dedupeAndRank(tracks, "Starlight")
        assertEquals(
            listOf("YouTube", "Audius", "Archive", "ccMixter", "Deezer"),
            ranked.map { it.source }
        )
    }

    @Test
    fun `selected youtube 403 and login required produce spanish friendly errors`() = runBlocking {
        val cases = mapOf(
            "HTTP 403" to "HTTP 403",
            "LOGIN_REQUIRED" to "verificación"
        )
        for ((reason, expectedFragment) in cases) {
            val providers = SearchProviders(
                youtube = { emptyList() },
                youtubeBlockReason = { reason }
            )
            val service = GlobalSearchService(providers)
            try {
                service.searchOrExtract("Luna", "YouTube")
                fail("Se esperaba IOException para $reason")
            } catch (e: IOException) {
                val message = e.message.orEmpty()
                assertTrue("Mensaje inesperado para $reason: $message", message.contains(expectedFragment))
                assertTrue(message.contains("Audius"))
                assertTrue(message.contains("Jamendo") || message.contains("Archive"))
            }
        }
    }
}
