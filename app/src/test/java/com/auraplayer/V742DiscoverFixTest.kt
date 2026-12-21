package com.auraplayer

import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.toTrackMetadata
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.screens.DiscoverHudLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pruebas v7.4.2: fix de solapamiento en Discover, tarjetas compactas con
 * Shinigami Eyes, bloqueo de descarga de previews y visibilidad del MiniPlayer.
 */
class V742DiscoverFixTest {

    private fun mainFile(relative: String): File =
        sequenceOf(File("app/src/main/java/$relative"), File("src/main/java/$relative"))
            .firstOrNull { it.isFile }
            ?: error("No se encontró $relative")

    private fun previewTrack(isDownloadableFlag: Boolean = true): OnlineTrack = OnlineTrack(
        id = "dz_preview_1",
        title = "Preview Song",
        artist = "Artist",
        album = "Album",
        durationSec = 30,
        audioUrl = "https://cdnt-preview.dzcdn.net/api/1/1/x.mp3",
        coverUrl = "",
        format = "Preview 30s",
        bitrateKbps = 128,
        license = "Deezer Preview 30s",
        source = "Deezer",
        isDownloadable = isDownloadableFlag,
        isPreview = true
    )

    @Test
    fun `preview tracks force isDownloadable false in metadata and shinigami eyes`() {
        val preview = previewTrack(isDownloadableFlag = true)
        assertTrue(preview.isPreview)
        assertFalse("Un preview nunca debe ser descargable", preview.effectiveDownloadable)

        val metadata = preview.toTrackMetadata()
        assertTrue(metadata.isPreview)
        assertFalse("TrackMetadata debe exponer isDownloadable=false para previews", metadata.isDownloadable)

        val map = DeathNoteLogic.shinigamiMetadataLines(metadata, enabled = true).toMap()
        assertEquals("true", map["IS_PREVIEW"])
        assertEquals("false", map["IS_DOWNLOADABLE"])
        assertEquals("deezer-preview", map["REAL_SOURCE"])
        assertEquals("128 kbps", map["BITRATE"])
    }

    @Test
    fun `deezer preview inferred from format or url is locked even with default flags`() {
        val inferredByFormat = OnlineTrack(
            id = "dz_inferred_format",
            title = "T",
            artist = "A",
            album = "Al",
            durationSec = 30,
            audioUrl = "https://example.com/a.mp3",
            coverUrl = "",
            format = "Preview 30s",
            source = "Deezer"
        )
        assertTrue(inferredByFormat.isPreview)
        assertFalse(inferredByFormat.effectiveDownloadable)
        assertFalse(inferredByFormat.toTrackMetadata().isDownloadable)

        val inferredByUrl = OnlineTrack(
            id = "dz_inferred_url",
            title = "T",
            artist = "A",
            album = "Al",
            durationSec = 30,
            audioUrl = "https://cdnt-preview.dzcdn.net/a.mp3",
            coverUrl = "",
            format = "MP3",
            source = "Deezer"
        )
        assertTrue(inferredByUrl.isPreview)
        assertFalse(inferredByUrl.effectiveDownloadable)
    }

    @Test
    fun `full downloadable tracks stay downloadable across open sources and tiktok complete audio`() {
        val jamendo = OnlineTrack(
            id = "j_full",
            title = "Full Song",
            artist = "Artist",
            album = "Album",
            durationSec = 210,
            audioUrl = "https://prod-1.storage.jamendo.com/?trackid=1&format=mp32",
            coverUrl = "",
            format = "MP3 320",
            bitrateKbps = 320,
            source = "Jamendo",
            isDownloadable = true
        )
        assertFalse(jamendo.isPreview)
        assertTrue(jamendo.effectiveDownloadable)
        assertTrue(jamendo.toTrackMetadata().isDownloadable)

        val tiktokComplete = OnlineTrack(
            id = "tt_full",
            title = "TikTok Audio",
            artist = "Author",
            album = "TikTok Audio Completo",
            durationSec = 45,
            audioUrl = "https://example.com/tiktok-audio.mp3",
            coverUrl = "",
            format = "MP3 Completo",
            bitrateKbps = 320,
            source = "TikTok",
            isDownloadable = true,
            isPreview = false
        )
        assertFalse(tiktokComplete.isPreview)
        assertTrue(tiktokComplete.effectiveDownloadable)
    }

    @Test
    fun `shinigami grid chunks technical fields into compact two column rows`() {
        val lines = listOf(
            "REAL_SOURCE" to "deezer-preview",
            "BITRATE" to "128 kbps",
            "FORMAT" to "MP3",
            "IS_PREVIEW" to "true",
            "IS_DOWNLOADABLE" to "false",
            "RAW_TRACK_ID" to "123"
        )
        val grid = DiscoverHudLogic.shinigamiGrid(lines)
        assertEquals(3, grid.size)
        assertEquals(listOf("REAL_SOURCE" to "deezer-preview", "BITRATE" to "128 kbps"), grid[0])
        assertEquals(listOf("FORMAT" to "MP3", "IS_PREVIEW" to "true"), grid[1])
        assertEquals(listOf("IS_DOWNLOADABLE" to "false", "RAW_TRACK_ID" to "123"), grid[2])
        assertEquals(6, DiscoverHudLogic.shinigamiGrid(lines, columns = 1).size)
        assertTrue(DiscoverHudLogic.shinigamiGrid(emptyList()).isEmpty())
        assertTrue(DiscoverHudLogic.downloadBlockedMessage(true).contains("preview"))
        assertTrue(DiscoverHudLogic.downloadBlockedMessage(false).contains("creador"))
    }

    @Test
    fun `discover section order is strict and source keeps content below filters`() {
        assertEquals(
            listOf("header", "search", "sources", "genres", "categories", "shinigami", "trending", "summary", "tracks"),
            DiscoverHudLogic.SECTION_ORDER
        )
        val source = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        val idx = mapOf(
            "header" to source.indexOf("R.string.discover_title"),
            "search" to source.indexOf("R.string.discover_search_hint"),
            "sources" to source.indexOf("items(sourceFilters"),
            "genres" to source.indexOf("items(genres"),
            "categories" to source.indexOf("\"bento_categories_hub\""),
            "shinigami" to source.indexOf("ShinigamiEyesToggle("),
            "trending" to source.indexOf("\"results_header\""),
            "summary" to source.indexOf("\"notebook_summary\""),
            "tracks" to source.indexOf("contentType = { \"online_track\" }")
        )
        DiscoverHudLogic.SECTION_ORDER.forEach { key ->
            assertTrue("Índice ausente para $key", (idx[key] ?: -1) > 0)
        }
        for (i in 0 until DiscoverHudLogic.SECTION_ORDER.size - 1) {
            val a = DiscoverHudLogic.SECTION_ORDER[i]
            val b = DiscoverHudLogic.SECTION_ORDER[i + 1]
            assertTrue("$a debe ir antes que $b", idx.getValue(a) < idx.getValue(b))
        }
    }

    @Test
    fun `discover content uses weighted lazy columns inside one vertical flow and respects scaffold inset`() {
        val source = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        assertFalse(
            "El contenido no debe apilarse en un Box sobre la cabecera",
            source.contains("Box(modifier = Modifier.fillMaxSize().background(DeathNoteColors.Void))")
        )
        val weightedCount = Regex("Modifier\\.fillMaxWidth\\(\\)\\.weight\\(1f\\)").findAll(source).count()
        assertTrue("Los estados y la lista principal deben usar weight(1f): $weightedCount", weightedCount >= 4)
        assertTrue(source.contains("padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp)"))
        val mainSource = mainFile("com/auraplayer/MainActivity.kt").readText()
        assertTrue("El Scaffold debe aplicar innerPadding (status bar + bottomBar)", mainSource.contains("modifier = Modifier.padding(innerPadding)"))
    }

    @Test
    fun `online track card is compact and gates preview downloads`() {
        val source = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        val cardStart = source.indexOf("fun OnlineTrackCard(")
        assertTrue(cardStart > 0)
        val cardSource = source.substring(cardStart)
        val required = listOf(
            "val canDownload = track.effectiveDownloadable",
            "DiscoverHudLogic.shinigamiGrid(lines)",
            "rows.forEach { rowItems ->",
            "Icons.Default.Lock",
            "clickable(enabled = canDownload)",
            "maxLines = 1",
            "overflow = TextOverflow.Ellipsis",
            ".size(46.dp)",
            ".size(32.dp)"
        )
        required.forEach { token ->
            assertTrue("Falta token de tarjeta compacta: $token", cardSource.contains(token))
        }
        assertFalse(
            "La tarjeta no debe volver a mostrar el panel Shinigami en filas gigantes",
            cardSource.contains("lines.forEach { (key, value) ->")
        )
    }

    @Test
    fun `preview download lock is enforced in discover UI and download engine`() {
        val discover = mainFile("com/auraplayer/ui/screens/DiscoverScreen.kt").readText()
        assertTrue(discover.contains("trackList.filter { it.effectiveDownloadable }"))
        assertTrue(discover.contains("if (!track.effectiveDownloadable)"))
        assertTrue(discover.contains("DiscoverHudLogic.downloadBlockedMessage(track.isPreview)"))

        val engine = mainFile("com/auraplayer/data/repository/DownloadEngine.kt").readText()
        assertTrue(engine.contains("if (!track.effectiveDownloadable)"))
        assertTrue(engine.contains("tracks.filter { it.effectiveDownloadable }"))
        assertTrue(engine.contains("isDownloadable = track.effectiveDownloadable"))

        val deezer = mainFile("com/auraplayer/data/repository/DeezerFallbackRepository.kt").readText()
        assertTrue(deezer.contains("source = \"Deezer\","))
        assertTrue(deezer.contains("isDownloadable = false,"))
        assertTrue(deezer.contains("isPreview = true,"))
    }

    @Test
    fun `mini player is hosted in scaffold bottom bar above navigation and uses placeholder art`() {
        val mainSource = mainFile("com/auraplayer/MainActivity.kt").readText()
        val bottomBarIdx = mainSource.indexOf("bottomBar = {")
        val miniIdx = mainSource.indexOf("MiniPlayerScaffoldHost(")
        val navIdx = mainSource.indexOf("NavigationBar(")
        assertTrue(bottomBarIdx > 0)
        assertTrue("MiniPlayer debe ir dentro de bottomBar", miniIdx > bottomBarIdx)
        assertTrue("MiniPlayer debe ir antes de la NavigationBar (encima)", navIdx > miniIdx)

        val mini = mainFile("com/auraplayer/ui/components/MiniPlayer.kt").readText()
        assertTrue(mini.contains("MiniPlayerArtworkPlaceholder"))
        assertTrue(mini.contains("onError = { artworkFailed = true }"))
    }
}
