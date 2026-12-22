package com.auraplayer

import com.auraplayer.data.repository.CobaltResponseParser
import com.auraplayer.data.repository.PipedResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceMirrorParsersTest {

    @Test
    fun `construye urls de Piped codificando consulta e id`() {
        assertEquals(
            "https://piped.example/search?q=Luna%20Feid&filter=videos",
            PipedResponseParser.searchUrl("https://piped.example/", "Luna Feid")
        )
        assertEquals(
            "https://piped.example/streams/abc123",
            PipedResponseParser.streamsUrl("https://piped.example/", "abc123")
        )
    }

    @Test
    fun `parsea busqueda Piped ignorando canales playlists y entradas sin id`() {
        val json = """
            {
              "items": [
                {"type":"stream","url":"/watch?v=abc123","title":" Luna ","uploaderName":"Feid","duration":200,"thumbnail":"https://thumb/1"},
                {"type":"channel","url":"/channel/xyz","name":"Canal"},
                {"type":"playlist","url":"/playlist?list=PL1","name":"Lista"},
                {"url":"/watch?v=def456","title":"Otra","uploader":"Artista"},
                {"type":"stream","url":"/watch?v=","title":"Vacía"}
              ]
            }
        """.trimIndent()
        val items = PipedResponseParser.parseSearch(json)
        assertEquals(2, items.size)
        assertEquals("abc123", items[0].videoId)
        assertEquals("Luna", items[0].title)
        assertEquals("Feid", items[0].uploader)
        assertEquals(200, items[0].durationSec)
        assertEquals("def456", items[1].videoId)
        assertEquals("Artista", items[1].uploader)
        assertTrue(PipedResponseParser.parseSearch("no-json").isEmpty())
        assertTrue(PipedResponseParser.parseSearch(null).isEmpty())

        val tracks = PipedResponseParser.searchItemsToTracks(items)
        assertEquals("yt_abc123", tracks[0].id)
        assertEquals("YouTube", tracks[0].source)
        assertEquals("youtube", tracks[0].realSourceName)
        assertEquals("M4A", tracks[0].format)
        assertEquals(0, tracks[0].bitrateKbps)
        assertTrue(tracks[0].isDownloadable)
        assertEquals("https://www.youtube.com/watch?v=abc123", tracks[0].audioUrl)
        assertEquals("https://i.ytimg.com/vi/def456/hqdefault.jpg", tracks[1].coverUrl)
    }

    @Test
    fun `parsea streams Piped priorizando MP4 y separando muxed de adaptativo`() {
        val json = """
            {
              "audioStreams": [
                {"url":"https://cdn/audio-webm.opus","mimeType":"audio/webm","bitrate":160000},
                {"url":"https://cdn/audio-m4a.m4a","mimeType":"audio/mp4","bitrate":128000},
                {"url":"","mimeType":"audio/mp4","bitrate":128000}
              ],
              "videoStreams": [
                {"url":"https://cdn/video-720.mp4","mimeType":"video/mp4","quality":"720p","videoOnly":true},
                {"url":"https://cdn/video-360.mp4","mimeType":"video/mp4","quality":"360p","videoOnly":false},
                {"url":"https://cdn/video-1080.mp4","mimeType":"video/mp4","quality":"1080p","videoOnly":true},
                {"url":"https://cdn/video-webm.webm","mimeType":"video/webm","quality":"1080p","videoOnly":false}
              ]
            }
        """.trimIndent()
        val streams = PipedResponseParser.parseStreams(json)
        assertEquals("https://cdn/audio-m4a.m4a", streams.audioUrls.first())
        assertEquals("https://cdn/audio-webm.opus", streams.audioUrls.last())
        assertEquals(listOf("https://cdn/video-360.mp4"), streams.muxedVideoUrls)
        assertEquals(listOf("https://cdn/video-720.mp4", "https://cdn/video-1080.mp4"), streams.adaptiveVideoUrls)
        assertEquals(2, streams.audioUrls.size)

        val empty = PipedResponseParser.parseStreams(null)
        assertTrue(empty.audioUrls.isEmpty())
        assertTrue(empty.muxedVideoUrls.isEmpty())
        assertTrue(empty.adaptiveVideoUrls.isEmpty())
        assertTrue(PipedResponseParser.parseStreams("bad").audioUrls.isEmpty())
    }

    @Test
    fun `parsea respuestas de Cobalt directas picker y errores`() {
        assertEquals(
            "https://cdn.example/audio.m4a",
            CobaltResponseParser.extractUrl("{\"status\":\"stream\",\"url\":\"https://cdn.example/audio.m4a\"}")
        )
        assertEquals(
            "https://cdn.example/tunnel.mp4",
            CobaltResponseParser.extractUrl("{\"status\":\"tunnel\",\"url\":\"https://cdn.example/tunnel.mp4\"}")
        )
        assertEquals(
            "https://cdn.example/picked.m4a",
            CobaltResponseParser.extractUrl("{\"status\":\"picker\",\"picker\":[{\"url\":\"https://cdn.example/picked.m4a\"},{\"url\":\"https://cdn.example/second.m4a\"}]}")
        )
        assertEquals(
            "https://cdn.example/success.mp3",
            CobaltResponseParser.extractUrl("{\"url\":\"https://cdn.example/success.mp3\"}")
        )
        assertNull(CobaltResponseParser.extractUrl("{\"status\":\"error\",\"error\":{\"code\":\"api.rate-limit\"}}"))
        assertNull(CobaltResponseParser.extractUrl("{\"status\":\"stream\",\"url\":\"\"}"))
        assertNull(CobaltResponseParser.extractUrl("{\"status\":\"picker\",\"picker\":[]}"))
        assertNull(CobaltResponseParser.extractUrl("no-json"))
        assertNull(CobaltResponseParser.extractUrl(null))
    }
}
