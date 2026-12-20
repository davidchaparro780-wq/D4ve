package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.CcMixterRepository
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

class GlobalSearchServiceTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        source: String,
        url: String = "https://example.com/$id.mp3"
    ) = OnlineTrack(
        id = id,
        title = title,
        artist = artist,
        album = "Test",
        durationSec = 180,
        audioUrl = url,
        coverUrl = "",
        source = source
    )

    @Before
    fun resetSourceChain() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @After
    fun tearDown() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
    }

    @Test
    fun sourcePriorityMatchesRequiredChainOrder() {
        assertEquals(0, SourceChainConfig.sourcePriority("YouTube"))
        assertEquals(1, SourceChainConfig.sourcePriority("Audius"))
        assertEquals(2, SourceChainConfig.sourcePriority("Archive"))
        assertEquals(3, SourceChainConfig.sourcePriority("Jamendo"))
        assertEquals(4, SourceChainConfig.sourcePriority("Soulseek"))
        assertEquals(5, SourceChainConfig.sourcePriority("ccMixter"))
        assertEquals(6, SourceChainConfig.sourcePriority("FMA"))
        assertEquals(7, SourceChainConfig.sourcePriority("Deezer"))
        assertEquals(7, SourceChainConfig.sourcePriority("TikTok / Deezer"))
        assertEquals(7, SourceChainConfig.sourcePriority("Deezer preview"))
    }

    @Test
    fun youtubeCooldownFallsBackToOpenSourcesAndRanksByChainPriority() = runBlocking {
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
            "HTTP 429",
            nowMs = System.currentTimeMillis()
        )

        val results = service.searchOrExtract("Luna", "Todas")
        assertFalse("YouTube no debe consultarse durante cooldown", youtubeCalled)
        assertTrue(results.isNotEmpty())
        assertFalse(results.any { it.source == "YouTube" })
        assertEquals(
            listOf("Audius", "Archive", "Jamendo", "Soulseek", "ccMixter", "Deezer"),
            results.map { it.source }
        )
        assertEquals("Audius", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun selectedYouTubeDuringCooldownThrowsSpanishFriendlyError() = runBlocking {
        val providers = SearchProviders(
            youtube = { error("No debe invocarse YouTube en cooldown") },
            youtubeBlockReason = { "HTTP 429" }
        )
        val service = GlobalSearchService(providers)
        SourceChainConfig.setCooldown(
            SourceChainConfig.YOUTUBE_SEARCH_KEY,
            60_000L,
            "HTTP 429",
            nowMs = System.currentTimeMillis()
        )

        try {
            service.searchOrExtract("Luna", "YouTube")
            fail("Se esperaba IOException por cooldown de YouTube")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("YouTube"))
            assertTrue(e.message!!.contains("Audius") || e.message!!.contains("Archive"))
        }
    }

    @Test
    fun searchDedupesExactThenRanksRelevanceBeforePriorityAndTieBreakers() = runBlocking {
        val audius = listOf(
            track("au_exact", "Luna", "Feid", "Audius"),
            // Duplicado exacto (mismo título/artista/fuente con distinto id y mayúsculas/espacios)
            track("au_exact_dup", "  luna  ", "FEID", "Audius")
        )
        val deezer = listOf(track("dz_exact", "Luna", "Feid", "Deezer"))
        val archive = listOf(track("ia_partial", "Luna Love", "Someone", "Archive"))
        val providers = SearchProviders(
            youtube = { emptyList() },
            audius = { audius },
            deezer = { deezer },
            archive = { archive }
        )
        val service = GlobalSearchService(providers)

        val results = service.searchOrExtract("Luna", "Todas")
        // Dedupe exacto: 1 solo track de Audius "Luna/Feid" + 1 Deezer + 1 Archive.
        assertEquals(3, results.size)

        val exactResults = results.filter { it.title.trim().equals("Luna", true) && it.artist.equals("Feid", true) }
        // Mismo título/artista (misma relevancia): prioridad Audius antes que Deezer.
        assertEquals(listOf("Audius", "Deezer"), exactResults.map { it.source })
        // Resultado con coincidencia exacta va antes que coincidencia parcial sin importar prioridad de fuente.
        assertEquals("Audius", results.first().source)
        assertEquals("ia_partial", results.last().id)
    }

    @Test
    fun relevanceTieBreakersUseShorterTitleThenAlphabetical() {
        val shortB = track("b", "Short", "Beta", "Audius")
        val shortA = track("a", "Short", "Alpha", "Audius")
        val longTitle = track("c", "A Much Longer Title", "Alpha", "Audius")

        val ranked = SourceChainConfig.dedupeAndRank(listOf(longTitle, shortB, shortA), "zzz-no-match")
        // Con relevancia 0 empatada y misma fuente: título más corto y luego alfabético por título/artista.
        assertEquals(listOf("a", "b", "c"), ranked.map { it.id })
    }

    @Test
    fun disabledSourceIsExcludedAndSpecificSelectionThrowsSpanishError() = runBlocking {
        var audiusCalled = false
        val providers = SearchProviders(
            audius = {
                audiusCalled = true
                listOf(track("au_1", "Luna", "Feid", "Audius"))
            },
            archive = { listOf(track("ia_1", "Luna", "Feid", "Archive")) }
        )
        val service = GlobalSearchService(providers)
        SourceChainConfig.setEnabled("Audius", false)

        val results = service.searchOrExtract("Luna", "Todas")
        assertFalse(audiusCalled)
        assertEquals(listOf("Archive"), results.map { it.source })

        try {
            service.searchOrExtract("Luna", "Audius")
            fail("Se esperaba error de fuente desactivada")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("desactivada"))
        }
    }

    @Test
    fun ccMixterSearchAndTrendingAreWiredThroughProviders() = runBlocking {
        var ccQuery: String? = null
        val providers = SearchProviders(
            ccMixter = { q ->
                ccQuery = q
                listOf(track("cc_1", "Open Beat", "CC Artist", "ccMixter", "https://ccmixter.org/content/a/a.mp3"))
            },
            ccMixterTrending = { listOf(track("cc_2", "Open Ambient", "CC Artist", "ccMixter", "https://ccmixter.org/content/b/b.mp3")) }
        )
        val service = GlobalSearchService(providers)

        val searchResults = service.searchOrExtract("Open Beat", "ccMixter")
        assertEquals("Open Beat", ccQuery)
        assertEquals(1, searchResults.size)
        assertEquals("ccMixter", searchResults.first().source)

        val trending = service.getTrending("ambient", "ccMixter")
        assertEquals(listOf("cc_2"), trending.map { it.id })
    }

    @Test
    fun ccMixterParserAndHeadersHandleRefererAndDuration() {
        val json = """
            [
              {
                "upload_id": "42",
                "upload_name": "Open Track",
                "user_real_name": "Real Artist",
                "user_name": "user",
                "license_name": "CC BY 4.0",
                "files": [
                  {
                    "download_url": "http://ccmixter.org/content/real/Open_Track.mp3",
                    "file_format_info": { "mime_type": "audio/mpeg", "ps": "3:05" }
                  }
                ]
              }
            ]
        """.trimIndent()
        val parsed = CcMixterRepository.parseTracks(json)
        assertEquals(1, parsed.size)
        val t = parsed.first()
        assertEquals("cc_42", t.id)
        assertEquals("Open Track", t.title)
        assertEquals("Real Artist", t.artist)
        assertEquals("ccMixter", t.source)
        assertEquals("https://ccmixter.org/content/real/Open_Track.mp3", t.audioUrl)
        assertEquals(185, t.durationSec)

        val headers = CcMixterRepository.requestHeadersFor(t.audioUrl)
        assertEquals("https://ccmixter.org/", headers["Referer"])
        assertTrue(CcMixterRepository.requestHeadersFor("https://example.com/a.mp3").isEmpty())
    }
}
