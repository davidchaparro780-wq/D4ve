package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.GlobalSearchService
import com.auraplayer.data.repository.SearchProviders
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.YouTubeDiscoveryLogic
import com.auraplayer.data.repository.YouTubeDiscoveryRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URLEncoder

/**
 * Pruebas de la integración de descubrimiento de YouTube inspirada en YT3:
 * autocompletado de búsqueda y playlists curadas (globales y por país).
 */
class YouTubeDiscoveryTest {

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
    fun `base playlists mirror the ids used by yt3`() {
        assertEquals(
            listOf(
                "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI",
                "PLFgquLnL59alW3xmYiWRaoz0oM3H17Lth",
                "PLDIoUOhQQPlXr63I_vwF9GD8sAKh77dWU",
                "PL4fGSI1pDJn6jXS_Tv_N9B8Z0HTRVJE0m"
            ),
            YouTubeDiscoveryLogic.BASE_PLAYLISTS.map { it.playlistId }
        )
        assertEquals(setOf("es", "mx", "pt", "tr"), YouTubeDiscoveryLogic.COUNTRY_PLAYLISTS.keys)
        assertEquals(
            "PLFgquLnL59anUbTCum31nHshzm-3pAMP-",
            YouTubeDiscoveryLogic.COUNTRY_PLAYLISTS.getValue("es").playlistId
        )
        assertEquals(
            "PL4fGSI1pDJn5cDciLg1q9tabl7gzBZWOp",
            YouTubeDiscoveryLogic.COUNTRY_PLAYLISTS.getValue("mx").playlistId
        )
        assertEquals(
            "PL4fGSI1pDJn6G_VdIB6wxGYzuai0iA1hC",
            YouTubeDiscoveryLogic.COUNTRY_PLAYLISTS.getValue("pt").playlistId
        )
        assertEquals(
            "PLFgquLnL59an-05S-d-D1md6qdfjC0GOO",
            YouTubeDiscoveryLogic.COUNTRY_PLAYLISTS.getValue("tr").playlistId
        )
        YouTubeDiscoveryLogic.BASE_PLAYLISTS.forEach { playlist ->
            assertTrue(playlist.title.isNotBlank())
            assertTrue(playlist.subtitle.isNotBlank())
            assertTrue(playlist.url.startsWith("https://www.youtube.com/playlist?list="))
        }
        val keys = YouTubeDiscoveryLogic.BASE_PLAYLISTS.map { it.key }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun `curated playlists append matching country without duplicates`() {
        val spain = YouTubeDiscoveryLogic.curatedPlaylists("ES")
        assertEquals(5, spain.size)
        assertTrue(spain.any { it.key == "country_es" })

        val mexico = YouTubeDiscoveryLogic.curatedPlaylists(" mx ")
        assertEquals(5, mexico.size)
        assertTrue(mexico.any { it.key == "country_mx" })

        val unknown = YouTubeDiscoveryLogic.curatedPlaylists("co")
        assertEquals(YouTubeDiscoveryLogic.BASE_PLAYLISTS, unknown)

        val blank = YouTubeDiscoveryLogic.curatedPlaylists("")
        assertEquals(YouTubeDiscoveryLogic.BASE_PLAYLISTS, blank)

        listOf("es", "mx", "pt", "tr").forEach { code ->
            val playlists = YouTubeDiscoveryLogic.curatedPlaylists(code)
            assertEquals(5, playlists.size)
            assertEquals(playlists.size, playlists.map { it.playlistId }.distinct().size)
            assertEquals(playlists.size, playlists.map { it.key }.distinct().size)
        }
        val allUnique = listOf("es", "mx", "pt", "tr")
            .flatMap { YouTubeDiscoveryLogic.curatedPlaylists(it) }
            .map { it.playlistId }
            .distinct()
        assertEquals(8, allUnique.size)
    }

    @Test
    fun `suggestion url uses https google suggest and encodes the query`() {
        val url = YouTubeDiscoveryLogic.buildSuggestionsUrl("bad bunny ñ", "ES")
        assertTrue(url.startsWith("https://suggestqueries.google.com/complete/search?"))
        assertTrue(url.contains("client=firefox"))
        assertTrue(url.contains("ds=yt"))
        assertTrue(url.contains("hl=es"))
        assertTrue(url.contains("q=" + URLEncoder.encode("bad bunny ñ", "UTF-8")))
        assertFalse(url.contains(" "))
        assertTrue(YouTubeDiscoveryLogic.buildSuggestionsUrl("rock", "").contains("hl=es"))
    }

    @Test
    fun `parse suggestions dedupes trims caps and tolerates invalid payloads`() {
        assertEquals(
            listOf("Rock Nacional", "rock en español"),
            YouTubeDiscoveryLogic.parseSuggestions("""["rock",[" Rock Nacional ","rock en español","Rock Nacional",""]]""")
        )
        assertTrue(YouTubeDiscoveryLogic.parseSuggestions(null).isEmpty())
        assertTrue(YouTubeDiscoveryLogic.parseSuggestions("").isEmpty())
        assertTrue(YouTubeDiscoveryLogic.parseSuggestions("no-json").isEmpty())
        assertTrue(YouTubeDiscoveryLogic.parseSuggestions("""{"unexpected":true}""").isEmpty())
        assertTrue(YouTubeDiscoveryLogic.parseSuggestions("""["rock"]""").isEmpty())

        val many = (1..20).map { "sugerencia $it" }
        val raw = "[\"q\",[" + many.joinToString(",") { "\"$it\"" } + "]]"
        val parsed = YouTubeDiscoveryLogic.parseSuggestions(raw)
        assertEquals(YouTubeDiscoveryLogic.MAX_SUGGESTIONS, parsed.size)
        assertEquals(many.take(YouTubeDiscoveryLogic.MAX_SUGGESTIONS), parsed)
    }

    @Test
    fun `repository fetches suggestions and skips short queries`() = runBlocking {
        var requestedUrl: String? = null
        val repo = YouTubeDiscoveryRepository { url ->
            requestedUrl = url
            """["luna",["Luna","Luna de miel","Luna"]]"""
        }

        val suggestions = repo.suggestions("luna", "es")
        assertEquals(listOf("Luna", "Luna de miel"), suggestions)
        assertNotNull(requestedUrl)
        assertTrue(requestedUrl!!.startsWith("https://"))
        assertTrue(requestedUrl!!.contains("q=luna"))

        requestedUrl = null
        assertTrue(repo.suggestions("l").isEmpty())
        assertNull(requestedUrl)
    }

    @Test
    fun `repository returns empty list when the fetch fails`() = runBlocking {
        val repo = YouTubeDiscoveryRepository { throw IllegalStateException("sin red") }
        assertTrue(repo.suggestions("luna").isEmpty())
        val nullRepo = YouTubeDiscoveryRepository { null }
        assertTrue(nullRepo.suggestions("luna").isEmpty())
    }

    @Test
    fun `service suggestions respect youtube toggle and providers`() = runBlocking {
        var receivedQuery: String? = null
        val service = GlobalSearchService(
            SearchProviders(
                youtubeSuggestions = { q ->
                    receivedQuery = q
                    listOf("$q oficial", "$q remix")
                }
            )
        )

        assertEquals(listOf("luna oficial", "luna remix"), service.getYouTubeSuggestions(" luna "))
        assertEquals("luna", receivedQuery)

        SourceChainConfig.setEnabled("YouTube", false)
        receivedQuery = null
        assertTrue(service.getYouTubeSuggestions("luna").isEmpty())
        assertNull(receivedQuery)

        // Con una consulta demasiado corta no se consulta al proveedor.
        SourceChainConfig.setEnabled("YouTube", true)
        receivedQuery = null
        assertTrue(service.getYouTubeSuggestions("l").isEmpty())
        assertNull(receivedQuery)
    }

    @Test
    fun `service curated playlist load delegates to provider and respects youtube toggle`() = runBlocking {
        val expected = listOf(
            OnlineTrack(
                id = "yt_pl_1",
                title = "Playlist Track",
                artist = "Artist",
                album = "Album",
                durationSec = 200,
                audioUrl = "https://example.com/yt_pl_1.mp3",
                coverUrl = "",
                source = "YouTube"
            )
        )
        var requestedId: String? = null
        val service = GlobalSearchService(
            SearchProviders(
                youtubeCuratedPlaylist = { id ->
                    requestedId = id
                    expected
                }
            )
        )

        assertEquals(expected, service.loadCuratedYouTubePlaylist(" PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI "))
        assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", requestedId)
        assertEquals("YouTube", SourceChainConfig.lastSourceUsed)

        SourceChainConfig.setEnabled("YouTube", false)
        requestedId = null
        assertTrue(service.loadCuratedYouTubePlaylist("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI").isEmpty())
        assertNull(requestedId)

        SourceChainConfig.setEnabled("YouTube", true)
        requestedId = null
        assertTrue(service.loadCuratedYouTubePlaylist("   ").isEmpty())
        assertNull(requestedId)
    }

    @Test
    fun `hud results title shows playlist name when active and keeps legacy labels`() {
        assertEquals("RESULTADOS // BÚSQUEDA", com.auraplayer.ui.screens.DiscoverHudLogic.resultsTitle(true, "Pop"))
        assertEquals("TENDENCIAS // TRENDING", com.auraplayer.ui.screens.DiscoverHudLogic.resultsTitle(false, ""))
        assertEquals(
            "PLAYLIST // TOP POP",
            com.auraplayer.ui.screens.DiscoverHudLogic.resultsTitle(false, "Trending", " top pop ")
        )
        assertTrue(com.auraplayer.ui.screens.DiscoverHudLogic.PLAYLISTS_TITLE.contains("YOUTUBE"))
    }
}
