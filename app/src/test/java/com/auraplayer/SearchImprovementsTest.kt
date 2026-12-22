package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.SearchLinkParser
import com.auraplayer.data.repository.SearchRankingPolicy
import com.auraplayer.data.repository.SourceChainConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SearchImprovementsTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artista",
        source: String = "YouTube",
        durationSec: Int = 200
    ) = OnlineTrack(
        id = id,
        title = title,
        artist = artist,
        album = "Test",
        durationSec = durationSec,
        audioUrl = "https://example.com/$id",
        coverUrl = "",
        source = source
    )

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
    fun `normaliza enlaces sin esquema y conserva consultas normales`() {
        assertEquals("https://youtu.be/abcdef12345", SearchLinkParser.normalizeInput("youtu.be/abcdef12345"))
        assertEquals("https://music.youtube.com/watch?v=abcdef12345", SearchLinkParser.normalizeInput("music.youtube.com/watch?v=abcdef12345"))
        assertEquals("https://cdn.example.com/song.flac", SearchLinkParser.normalizeInput("cdn.example.com/song.flac"))
        assertEquals("Maluma La Curiosidad", SearchLinkParser.normalizeInput("  Maluma La Curiosidad  "))
        assertEquals("https://www.youtube.com/watch?v=abcdef12345", SearchLinkParser.normalizeInput("https://www.youtube.com/watch?v=abcdef12345"))
    }

    @Test
    fun `detecta enlaces embebidos en texto y extrae el primero limpiando puntuacion`() {
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123456",
            SearchLinkParser.firstUrl("Mira esta canción: https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123456.")
        )
        assertEquals(
            "https://youtu.be/abcdef12345",
            SearchLinkParser.firstUrl("link https://youtu.be/abcdef12345, escúchalo")
        )
        assertEquals("https://song.flac", SearchLinkParser.firstUrl("archivo song.flac"))
        assertNull(SearchLinkParser.firstUrl("Maluma La Curiosidad"))
        assertFalse(SearchLinkParser.isUrlInput("Luna - Feid"))
        assertTrue(SearchLinkParser.isUrlInput("https://example.com/song.mp3"))
        assertTrue(SearchLinkParser.isUrlInput("youtu.be/abcdef12345"))
    }

    @Test
    fun `extrae videoId de watch youtu be shorts live embed y youtube music`() {
        assertEquals("dQw4w9WgXcQ", SearchLinkParser.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"))
        assertEquals("dQw4w9WgXcQ", SearchLinkParser.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?t=10"))
        assertEquals("abcdef12345", SearchLinkParser.extractYouTubeVideoId("https://www.youtube.com/shorts/abcdef12345?feature=share"))
        assertEquals("abcdef12345", SearchLinkParser.extractYouTubeVideoId("https://www.youtube.com/live/abcdef12345?si=abc"))
        assertEquals("abcdef12345", SearchLinkParser.extractYouTubeVideoId("https://www.youtube.com/embed/abcdef12345"))
        assertEquals("abcdef12345", SearchLinkParser.extractYouTubeVideoId("https://music.youtube.com/watch?v=abcdef12345&list=PL999"))
        assertNull(SearchLinkParser.extractYouTubeVideoId("https://vimeo.com/123456"))
        assertNull(SearchLinkParser.extractYouTubeVideoId("Luna"))
    }

    @Test
    fun `extrae playlist de youtube y youtube music`() {
        assertEquals("PL123456", SearchLinkParser.extractYouTubePlaylistId("https://www.youtube.com/playlist?list=PL123456"))
        assertEquals("OLAK5uy_abc", SearchLinkParser.extractYouTubePlaylistId("https://music.youtube.com/playlist?list=OLAK5uy_abc&si=x"))
        assertEquals("PL123456", SearchLinkParser.extractYouTubePlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123456&index=2"))
        assertNull(SearchLinkParser.extractYouTubePlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `detecta enlaces directos de audio con extensiones reales y titulo decodificado`() {
        assertEquals("mp3", SearchLinkParser.audioExtension("https://cdn.example.com/a.mp3?x=1"))
        assertEquals("flac", SearchLinkParser.audioExtension("https://cdn.example.com/lossless/song.flac"))
        assertEquals("wav", SearchLinkParser.audioExtension("https://cdn.example.com/song.wav"))
        assertEquals("opus", SearchLinkParser.audioExtension("https://cdn.example.com/song.opus"))
        assertEquals("m4a", SearchLinkParser.audioExtension("https://cdn.example.com/song.m4a"))
        assertTrue(SearchLinkParser.isDirectAudioUrl("https://cdn.example.com/song.flac?dl=1"))
        assertTrue(SearchLinkParser.isDirectAudioUrl("song.mp3"))
        assertFalse(SearchLinkParser.isDirectAudioUrl("https://example.com/pagina"))
        assertFalse(SearchLinkParser.isDirectAudioUrl("https://example.com/archivo.zip"))
        assertEquals(
            "My Song + Mix.flac",
            SearchLinkParser.directAudioTitle("https://cdn.example.com/My%20Song%20%2B%20Mix.flac?x=1")
        )
    }

    @Test
    fun `politica de ranking reconoce oficiales y penaliza variantes no pedidas`() {
        val official = track("yt_1", "Luna (Video Oficial)")
        val cover = track("yt_2", "Luna (Cover)")
        val lyric = track("yt_3", "Luna (Letra)")
        val remix = track("yt_4", "Luna (Remix)")
        val live = track("yt_5", "Luna (En Vivo)")
        val compilation = track("yt_6", "Top Hits Mix 1 Hour", durationSec = 3600)

        assertTrue(SearchRankingPolicy.isOfficialResult(official.title, official.artist))
        assertTrue(SearchRankingPolicy.isOfficialResult("Luna (Official Audio)", "Feid - Topic"))
        assertFalse(SearchRankingPolicy.isOfficialResult(lyric.title, lyric.artist))
        assertTrue(SearchRankingPolicy.isCoverOrKaraoke(cover.title))
        assertTrue(SearchRankingPolicy.isLyricVideo(lyric.title))
        assertTrue(SearchRankingPolicy.isRemixOrAltered(remix.title))
        assertTrue(SearchRankingPolicy.isLiveVersion(live.title))
        assertTrue(SearchRankingPolicy.isCompilation(compilation.title))

        assertTrue(SearchRankingPolicy.adjustment(official, "Luna") > 0)
        assertTrue(SearchRankingPolicy.adjustment(cover, "Luna") < 0)
        assertTrue(SearchRankingPolicy.adjustment(lyric, "Luna") < 0)
        assertTrue(SearchRankingPolicy.adjustment(remix, "Luna") < 0)
        assertTrue(SearchRankingPolicy.adjustment(live, "Luna") < 0)
        assertTrue(SearchRankingPolicy.adjustment(compilation, "Luna") < -20)

        // Si el usuario pide explícitamente la variante, la penalización desaparece.
        assertEquals(0, SearchRankingPolicy.adjustment(cover, "Luna cover"))
        assertEquals(0, SearchRankingPolicy.adjustment(lyric, "Luna letra"))
        assertEquals(0, SearchRankingPolicy.adjustment(remix, "Luna remix"))
        assertEquals(0, SearchRankingPolicy.adjustment(live, "Luna en vivo"))
        assertNotEquals(true, SearchRankingPolicy.adjustment(official, "Luna") < SearchRankingPolicy.adjustment(cover, "Luna"))
    }

    @Test
    fun `ranking integrado prioriza resultado oficial sobre cover lyric y recopilacion`() {
        val official = track("yt_1", "Luna (Video Oficial)")
        val plain = track("yt_2", "Luna", artist = "Feid")
        val cover = track("yt_3", "Luna (Cover)", artist = "Feid")
        val lyric = track("yt_4", "Luna (Letra)", artist = "Feid")
        val compilation = track("yt_5", "Luna Top Hits Mix 1 Hour", durationSec = 3600)

        val ranked = SourceChainConfig.dedupeAndRank(listOf(cover, lyric, compilation, plain, official), "Luna")
        assertEquals("yt_1", ranked.first().id)
        assertTrue(ranked.indexOfFirst { it.id == "yt_1" } < ranked.indexOfFirst { it.id == "yt_3" })
        assertTrue(ranked.indexOfFirst { it.id == "yt_2" } < ranked.indexOfFirst { it.id == "yt_4" })
        assertEquals("yt_5", ranked.last().id)
    }
}
