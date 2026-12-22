package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.DownloadFallbackResolver
import com.auraplayer.data.repository.SourceChainConfig
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DownloadFallbackResolverTest {

    private fun track(
        id: String,
        source: String,
        url: String,
        downloadable: Boolean = true
    ) = OnlineTrack(
        id = id,
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationSec = 180,
        audioUrl = url,
        coverUrl = "",
        source = source,
        isDownloadable = downloadable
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
    fun `open source Audius is used first and short-circuits later providers`() = runBlocking {
        var jamendoCalls = 0
        var ccCalls = 0
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ ->
                track("au_1", "Audius", "https://api.audius.co/v1/tracks/1/stream")
            },
            jamendoProvider = { _, _ -> jamendoCalls++; null },
            ccMixterProvider = { _, _ -> ccCalls++; null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("https://api.audius.co/v1/tracks/1/stream", result?.url)
        assertEquals("Audius", result?.source)
        assertEquals(0, jamendoCalls)
        assertEquals(0, ccCalls)
        assertEquals("Audius", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `archive open source is accepted and recorded`() = runBlocking {
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ ->
                track("ia_1", "Archive", "https://archive.org/download/item/track.mp3")
            },
            jamendoProvider = { _, _ -> null },
            ccMixterProvider = { _, _ -> null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("https://archive.org/download/item/track.mp3", result?.url)
        assertEquals("Archive", result?.source)
        assertEquals("Archive", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `jamendo is used after open sources fail`() = runBlocking {
        var ccCalls = 0
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> null },
            jamendoProvider = { _, _ ->
                track("jm_1", "Jamendo", "https://prod-1.storage.jamendo.com/track.mp3")
            },
            ccMixterProvider = { _, _ -> ccCalls++; null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("https://prod-1.storage.jamendo.com/track.mp3", result?.url)
        assertEquals("Jamendo", result?.source)
        assertEquals(0, ccCalls)
        assertEquals("Jamendo", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `ccmixter is used after open and jamendo fail`() = runBlocking {
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> null },
            jamendoProvider = { _, _ -> null },
            ccMixterProvider = { _, _ ->
                track("cc_1", "ccMixter", "https://ccmixter.org/content/artist/track.mp3")
            }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("https://ccmixter.org/content/artist/track.mp3", result?.url)
        assertEquals("ccMixter", result?.source)
        assertEquals("ccMixter", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `deezer preview is never returned as a full downloadable fallback`() = runBlocking {
        var jamendoCalls = 0
        var ccCalls = 0
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ ->
                track("dz_1", "Deezer", "https://cdnt-preview.dzcdn.net/api/1/1/preview.mp3")
            },
            jamendoProvider = { _, _ -> jamendoCalls++; null },
            ccMixterProvider = { _, _ -> ccCalls++; null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertNull("Un preview de 30s nunca debe ser un fallback de descarga completa", result)
        // El preview rechazado no corta la cadena: se intentan las fuentes restantes.
        assertEquals(1, jamendoCalls)
        assertEquals(1, ccCalls)
        assertEquals("—", SourceChainConfig.lastSourceUsed)
    }

    @Test
    fun `preview url is rejected even if another source claims it is downloadable`() = runBlocking {
        val preview = track(
            "au_preview",
            "Audius",
            "https://cdns-preview-3.dzcdn.net/stream/preview-30s.mp3"
        )
        val jamendo = track("jm_real", "Jamendo", "https://prod-1.storage.jamendo.com/full.mp3")
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> preview },
            jamendoProvider = { _, _ -> jamendo },
            ccMixterProvider = { _, _ -> null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals(jamendo.audioUrl, result?.url)
        assertEquals("Jamendo", result?.source)
    }

    @Test
    fun `disabled or cooling sources are skipped`() = runBlocking {
        SourceChainConfig.setEnabled("Jamendo", false)
        SourceChainConfig.setCooldown("ccMixter", 60_000L, "HTTP 429")
        var jamendoCalls = 0
        var ccCalls = 0
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> null },
            jamendoProvider = { _, _ -> jamendoCalls++; track("jm_1", "Jamendo", "https://jamendo.com/a.mp3") },
            ccMixterProvider = { _, _ -> ccCalls++; track("cc_1", "ccMixter", "https://ccmixter.org/a.mp3") }
        )
        val result = resolver.resolve("Artist", "Song")
        assertNull(result)
        assertEquals(0, jamendoCalls)
        assertEquals(0, ccCalls)
    }

    @Test
    fun `open provider exception falls through to next source`() = runBlocking {
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> throw IllegalStateException("network down") },
            jamendoProvider = { _, _ -> track("jm_1", "Jamendo", "https://prod-1.storage.jamendo.com/track.mp3") },
            ccMixterProvider = { _, _ -> null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("Jamendo", result?.source)
    }

    @Test
    fun `mismatched open result is rejected and matching later source is used`() = runBlocking {
        val unrelated = OnlineTrack(
            id = "au_bad",
            title = "Otra Canción",
            artist = "Otro Artista",
            album = "Album",
            durationSec = 180,
            audioUrl = "https://api.audius.co/v1/tracks/bad/stream",
            coverUrl = "",
            source = "Audius"
        )
        val matching = OnlineTrack(
            id = "jm_ok",
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationSec = 180,
            audioUrl = "https://prod-1.storage.jamendo.com/track-ok.mp3",
            coverUrl = "",
            source = "Jamendo"
        )
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> unrelated },
            jamendoProvider = { _, _ -> matching },
            ccMixterProvider = { _, _ -> null }
        )
        val result = resolver.resolve("Artist", "Song")
        assertEquals("Jamendo", result?.source)
        assertEquals(matching.audioUrl, result?.url)
    }

    @Test
    fun `all sources failing returns null`() = runBlocking {
        val resolver = DownloadFallbackResolver(
            openTrackProvider = { _, _ -> null },
            jamendoProvider = { _, _ -> null },
            ccMixterProvider = { _, _ -> null }
        )
        assertNull(resolver.resolve("Artist", "Song"))
    }
}
