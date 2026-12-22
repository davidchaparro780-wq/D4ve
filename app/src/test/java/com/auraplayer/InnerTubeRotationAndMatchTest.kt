package com.auraplayer

import com.auraplayer.data.repository.InnerTubeHttpRequest
import com.auraplayer.data.repository.InnerTubeHttpResponse
import com.auraplayer.data.repository.InnerTubeHttpTransport
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.TrackMatchPolicy
import com.auraplayer.data.repository.YouTubeInnerTubeClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InnerTubeRotationAndMatchTest {

    private val now = 1_000_000L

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

    private fun clientNameOf(request: InnerTubeHttpRequest): String =
        JSONObject(request.body)
            .optJSONObject("context")
            ?.optJSONObject("client")
            ?.optString("clientName")
            .orEmpty()

    private val okPlayerJson = """
        {
          "playabilityStatus": { "status": "OK" },
          "videoDetails": {
            "videoId": "abc123",
            "title": "Canción de prueba",
            "author": "Artista",
            "lengthSeconds": "180"
          },
          "streamingData": {
            "adaptiveFormats": [
              {
                "url": "https://rr1.googlevideo.com/videoplayback?audio=1",
                "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                "bitrate": 128000,
                "contentLength": "1000"
              },
              {
                "url": "https://rr1.googlevideo.com/videoplayback?video=1",
                "mimeType": "video/mp4; codecs=\"avc1.4d401f\"",
                "bitrate": 1000000,
                "qualityLabel": "720p",
                "height": 720,
                "width": 1280,
                "contentLength": "2000"
              }
            ]
          }
        }
    """.trimIndent()

    private fun playerFailure(kind: String): InnerTubeHttpResponse = when (kind) {
        "403" -> InnerTubeHttpResponse(statusCode = 403, body = "")
        "429" -> InnerTubeHttpResponse(statusCode = 429, body = "", retryAfterHeader = "60")
        "login_age" -> InnerTubeHttpResponse(
            statusCode = 200,
            body = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm your age"}}"""
        )
        "unplayable" -> InnerTubeHttpResponse(
            statusCode = 200,
            body = """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"Video unavailable"}}"""
        )
        "unauthenticated" -> InnerTubeHttpResponse(
            statusCode = 200,
            body = """{"error":{"status":"UNAUTHENTICATED","message":"Authentication required"}}"""
        )
        "bot_check" -> InnerTubeHttpResponse(
            statusCode = 200,
            body = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
        )
        else -> error("unknown failure $kind")
    }

    @Test
    fun `player rotates to next client after 403 429 login required unplayable or unauthenticated first client`() {
        val failures = listOf("403", "429", "login_age", "unplayable", "unauthenticated")
        for (failure in failures) {
            SourceChainConfig.clearAllCooldowns()
            var calls = 0
            val transport = InnerTubeHttpTransport { request ->
                calls++
                if (calls == 1) {
                    playerFailure(failure)
                } else {
                    InnerTubeHttpResponse(statusCode = 200, body = okPlayerJson)
                }
            }
            val client = YouTubeInnerTubeClient(
                transport = transport,
                prefs = null,
                nowProvider = { now }
            )
            val result = client.player("abc123")
            assertEquals("Fallo $failure: debe rotar al segundo cliente", 2, result.attempts)
            assertEquals("Fallo $failure: segundo cliente es IOS", "IOS", result.clientName)
            assertFalse("Fallo $failure no debe marcar bloqueo global", result.blocked)
            assertFalse("Fallo $failure no debe omitir la llamada", result.skipped)
            assertNotNull("Fallo $failure debe devolver JSON exitoso", result.json)
            val parsed = YouTubeInnerTubeClient.parsePlayer(result.json)
            assertEquals("Canción de prueba", parsed.title)
            assertEquals("https://rr1.googlevideo.com/videoplayback?audio=1", parsed.bestAudioUrl())
            assertEquals("https://rr1.googlevideo.com/videoplayback?video=1", parsed.bestVideoUrl())
            assertFalse(
                "Fallo $failure no debe intoxicar el cooldown global del player",
                SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now)
            )
        }
    }

    @Test
    fun `player records cooldown only after all clients are blocked`() {
        val seenClients = mutableListOf<String>()
        val transport = InnerTubeHttpTransport { request ->
            seenClients += clientNameOf(request)
            InnerTubeHttpResponse(statusCode = 429, body = "", retryAfterHeader = "120")
        }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123")
        assertEquals(4, result.attempts)
        assertEquals(listOf("ANDROID", "IOS", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "WEB"), seenClients)
        assertTrue(result.blocked)
        assertNull(result.json)
        assertTrue(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now))
        assertEquals(
            120_000L,
            SourceChainConfig.cooldownRemainingMs(SourceChainConfig.YOUTUBE_PLAYER_KEY, now)
        )
        assertEquals("HTTP 429", SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_PLAYER_KEY))
    }

    @Test
    fun `player records cooldown after all clients return embedded bot check`() {
        val transport = InnerTubeHttpTransport { playerFailure("bot_check") }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123")
        assertEquals(4, result.attempts)
        assertTrue(result.blocked)
        assertTrue(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now))
        assertTrue(
            SourceChainConfig.cooldownReason(SourceChainConfig.YOUTUBE_PLAYER_KEY).orEmpty()
                .contains("not a bot")
        )
    }

    @Test
    fun `per-video login required on every client does not poison global cooldown`() {
        val transport = InnerTubeHttpTransport { playerFailure("login_age") }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123")
        assertEquals(4, result.attempts)
        assertFalse(result.blocked)
        assertFalse(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now))
        assertEquals(
            "LOGIN_REQUIRED",
            result.json?.optJSONObject("playabilityStatus")?.optString("status")
        )
    }

    @Test
    fun `transport error aborts rotation without cooldown`() {
        var calls = 0
        val transport = InnerTubeHttpTransport {
            calls++
            InnerTubeHttpResponse(statusCode = 0, errorMessage = "timeout")
        }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123")
        assertEquals(1, calls)
        assertEquals(1, result.attempts)
        assertFalse(result.blocked)
        assertFalse(SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now))
    }

    @Test
    fun `player rotates to next client when stream url validation rejects first client`() {
        val seenClients = mutableListOf<String>()
        val transport = InnerTubeHttpTransport { request ->
            seenClients += clientNameOf(request)
            InnerTubeHttpResponse(statusCode = 200, body = okPlayerJson)
        }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        var filtered = 0
        val result = client.player("abc123") { _, spec ->
            filtered++
            // La URL del cliente ANDROID pasa el parseo pero no es descargable (403 real);
            // debe rotarse al siguiente cliente sin activar cooldown global.
            spec.clientName != "ANDROID"
        }
        assertEquals(listOf("ANDROID", "IOS"), seenClients)
        assertEquals(2, filtered)
        assertEquals(2, result.attempts)
        assertEquals("IOS", result.clientName)
        assertFalse(result.blocked)
        assertFalse(result.skipped)
        assertNotNull(result.json)
        assertFalse(
            "Un fallo de URL/formato no debe activar el cooldown global del player",
            SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now)
        )
    }

    @Test
    fun `player rejects all playable responses with unusable urls without cooldown`() {
        val transport = InnerTubeHttpTransport { InnerTubeHttpResponse(statusCode = 200, body = okPlayerJson) }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123") { _, _ -> false }
        assertEquals(4, result.attempts)
        assertFalse(result.blocked)
        assertFalse(
            "Todas las URLs no reproducibles no equivalen a bloqueo global",
            SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now)
        )
        assertTrue(result.error.orEmpty().contains("Stream no reproducible"))
    }

    @Test
    fun `player does not set cooldown when a block is mixed with unusable streams`() {
        var calls = 0
        val transport = InnerTubeHttpTransport {
            calls++
            if (calls == 1) playerFailure("429") else InnerTubeHttpResponse(statusCode = 200, body = okPlayerJson)
        }
        val client = YouTubeInnerTubeClient(
            transport = transport,
            prefs = null,
            nowProvider = { now }
        )
        val result = client.player("abc123") { _, _ -> false }
        assertEquals(4, result.attempts)
        assertFalse(result.blocked)
        assertFalse(
            "La mezcla de bloqueo y fallos de URL no debe intoxicar el cooldown global",
            SourceChainConfig.isInCooldown(SourceChainConfig.YOUTUBE_PLAYER_KEY, now)
        )
    }

    @Test
    fun `search parses lockupViewModel video results and skips playlist mixes`() {
        val json = JSONObject(
            """
            {
              "contents": {
                "twoColumnSearchResultsRenderer": {
                  "primaryContents": {
                    "sectionListRenderer": {
                      "contents": [{
                        "itemSectionRenderer": {
                          "contents": [
                            {
                              "lockupViewModel": {
                                "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                "contentId": "a1Femq4NPxs",
                                "contentImage": {
                                  "thumbnailViewModel": {
                                    "image": {
                                      "sources": [
                                        { "url": "https://i.ytimg.com/vi/a1Femq4NPxs/hq720.jpg?w=360", "width": 360, "height": 202 },
                                        { "url": "https://i.ytimg.com/vi/a1Femq4NPxs/hq720.jpg?w=720", "width": 720, "height": 404 }
                                      ]
                                    },
                                    "overlays": [{
                                      "thumbnailBottomOverlayViewModel": {
                                        "badges": [{
                                          "thumbnailBadgeViewModel": { "text": "6:19" }
                                        }]
                                      }
                                    }]
                                  }
                                },
                                "metadata": {
                                  "lockupMetadataViewModel": {
                                    "title": { "content": "BAD BUNNY - BAILE INoLVIDABLE (Video Oficial)" },
                                    "metadata": {
                                      "contentMetadataViewModel": {
                                        "metadataRows": [{
                                          "metadataParts": [
                                            { "text": { "content": "Bad Bunny" } },
                                            { "text": { "content": "589 M de visualizaciones" } },
                                            { "text": { "content": "hace 1 año" } }
                                          ]
                                        }]
                                      }
                                    }
                                  }
                                }
                              }
                            },
                            {
                              "lockupViewModel": {
                                "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                "contentId": "PL123",
                                "metadata": {
                                  "lockupMetadataViewModel": {
                                    "title": { "content": "Mix de Bad Bunny" }
                                  }
                                }
                              }
                            }
                          ]
                        }
                      }]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val parsed = YouTubeInnerTubeClient.parseSearchResults(json)
        assertEquals(1, parsed.size)
        val track = parsed.first()
        assertEquals("a1Femq4NPxs", track.videoId)
        assertEquals("BAD BUNNY - BAILE INoLVIDABLE (Video Oficial)", track.title)
        assertEquals("Bad Bunny", track.artist)
        assertEquals(379, track.durationSec)
        assertEquals("https://i.ytimg.com/vi/a1Femq4NPxs/hq720.jpg?w=720", track.thumbnailUrl)
        assertEquals("YouTube", track.source)
        assertEquals("youtube", track.realSourceName)
    }

    @Test
    fun `match policy accepts youtube title and channel variations`() {
        assertTrue(
            TrackMatchPolicy.matches(
                "Bad Bunny - Tití Me Preguntó (Video Oficial)",
                "BadBunnyVEVO",
                "Tití Me Preguntó",
                "Bad Bunny"
            )
        )
        assertTrue(
            TrackMatchPolicy.matches(
                "Tití Me Preguntó",
                "Bad Bunny - Topic",
                "Tití Me Preguntó",
                "Bad Bunny"
            )
        )
        assertFalse(
            TrackMatchPolicy.matches(
                "Otra Cosa",
                "Otro Artista",
                "Tití Me Preguntó",
                "Bad Bunny"
            )
        )
    }

    @Test
    fun `match policy filters search results unrelated to the query`() {
        assertTrue(TrackMatchPolicy.isRelevantToQuery("Tití Me Preguntó", "Bad Bunny", "bad bunny"))
        assertTrue(TrackMatchPolicy.isRelevantToQuery("Moscow Mule", "Bad Bunny", "Bad Bunny"))
        assertFalse(TrackMatchPolicy.isRelevantToQuery("Otra Cosa", "Otro Artista", "bad bunny"))
        assertFalse(TrackMatchPolicy.isRelevantToQuery("Starlight", "Nova", "bad bunny"))
    }

}
