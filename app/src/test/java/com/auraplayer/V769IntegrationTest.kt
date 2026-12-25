package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.ui.theme.HudReadability
import com.auraplayer.util.LibraryFacetFilters
import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.14: integración de accesibilidad, golden tests, contraste, HUD, filtros y CI. */
class V769IntegrationTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    private fun testDebugSource(rel: String): String =
        File(baseDir(), "app/src/testDebug/java/$rel").readText()

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    private fun song(
        id: Long,
        title: String = "Tema $id",
        artist: String = "Artista $id",
        album: String = "Álbum $id"
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = album,
        duration = 180_000L,
        uri = TestUri("content://song/$id")
    )

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int): Double =
        0.2126 * channel((rgb shr 16) and 0xFF) +
            0.7152 * channel((rgb shr 8) and 0xFF) +
            0.0722 * channel(rgb and 0xFF)

    private fun contrast(fg: Int, bg: Int): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun iconButtonViolations(source: String, file: String): List<String> {
        val violations = mutableListOf<String>()
        var pos = 0
        while (true) {
            val idx = source.indexOf("IconButton(", pos)
            if (idx < 0) break
            val open = idx + "IconButton".length
            var depth = 0
            var i = open
            var inStr = false
            var inLine = false
            var inBlock = false
            while (i < source.length) {
                val c = source[i]
                val n = source.getOrNull(i + 1) ?: '\u0000'
                if (inLine) {
                    if (c == '\n') inLine = false
                    i++
                    continue
                }
                if (inBlock) {
                    if (c == '*' && n == '/') {
                        inBlock = false
                        i += 2
                        continue
                    }
                    i++
                    continue
                }
                if (inStr) {
                    if (c == '\\') {
                        i += 2
                        continue
                    }
                    if (c == '"') inStr = false
                    i++
                    continue
                }
                if (c == '/' && n == '/') {
                    inLine = true
                    i += 2
                    continue
                }
                if (c == '/' && n == '*') {
                    inBlock = true
                    i += 2
                    continue
                }
                if (c == '"') {
                    inStr = true
                    i++
                    continue
                }
                if (c == '(') depth++
                if (c == ')') {
                    depth--
                    if (depth == 0) break
                }
                i++
            }
            if (i >= source.length) break
            val call = source.substring(open, i + 1)
            Regex("""\.size\((\d+(?:\.\d+)?)\.dp\)""").findAll(call).forEach { match ->
                val value = match.groupValues[1].toFloatOrNull() ?: 0f
                if (value < 48f) {
                    violations += "$file: IconButton con ${match.value}"
                }
            }
            pos = i + 1
        }
        return violations
    }

    @Test
    fun `todos los iconbutton de la ui tienen objetivo tactil de 48dp`() {
        val uiRoot = File(baseDir(), "app/src/main/java/com/auraplayer/ui")
        val files = uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() +
            File(baseDir(), "app/src/main/java/com/auraplayer/MainActivity.kt")
        val violations = files.flatMap { file ->
            iconButtonViolations(file.readText(), file.name)
        }
        assertTrue("IconButton menores de 48 dp: ${violations.take(12)}", violations.isEmpty())

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(
            "Los controles de letra deben medir 48 dp",
            Regex("""modifier = Modifier\.size\(48\.dp\)""").findAll(player).count() >= 6
        )
        assertTrue(player.contains("Retrasar letra medio segundo"))
        assertTrue(player.contains("Adelantar letra medio segundo"))
        assertTrue(player.contains("Traducción de letra"))
        assertTrue(player.contains("heightIn(min = 48.dp)"))

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        assertTrue(downloads.contains("heightIn(min = 48.dp)"))
        assertTrue(downloads.contains("clickable(role = Role.Tab"))
        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        assertTrue(music.contains("HudChip("))
        assertTrue(music.contains("heightIn(min = 48.dp)"))
    }

    @Test
    fun `capturas golden y pruebas de fontScale cubren 320dp`() {
        val goldenDir = File(baseDir(), "app/src/testDebug/resources/golden")
        val expected = listOf(
            "hub_tool_card",
            "hub_quick_chip",
            "hub_daily_card_font_scale_130",
            "settings_text_scale_normal",
            "settings_text_scale_large",
            "settings_text_scale_xlarge",
            "readability_hub_xlarge_320dp",
            "readability_settings_320dp_font_13",
            "readability_settings_320dp_font_16",
            "readability_settings_320dp_font_20",
            "readability_hud_primitives_320dp_xlarge",
            "readability_hud_empty_state_320dp_xlarge",
            "readability_hud_notice_320dp_xlarge",
            "readability_download_row_320dp_xlarge",
            "readability_queue_selection_320dp_xlarge",
            "readability_library_tabs_320dp_xlarge",
            "readability_library_filter_sheet_320dp_xlarge"
        )
        expected.forEach { name ->
            val file = File(goldenDir, "$name.png")
            assertTrue("Falta golden ${file.name}", file.isFile && file.length() > 512L)
        }

        val golden = testDebugSource("com/auraplayer/ui/components/ScreenshotGolden.kt")
        listOf("UPDATE_GOLDENS", "averageDiff <= 1.5", "diffFraction <= 0.02", "BitmapFactory.decodeFile").forEach { token ->
            assertTrue("Falta token golden: $token", golden.contains(token))
        }
        val hubTest = testDebugSource("com/auraplayer/ui/components/HubUiScreenshotTest.kt")
        assertTrue(hubTest.contains("ScreenshotGolden.assertMatches(name, bitmap)"))

        val readability = testDebugSource("com/auraplayer/ui/components/UiReadabilityScreenshotTest.kt")
        listOf(
            "ScreenshotGolden.assertMatches(name, bitmap)",
            "text_scale_settings_adapts_to_system_font_scale_on_320dp",
            "listOf(1.3f, 1.6f, 2.0f)",
            "hasVisualOverflow",
            "readability_settings_320dp_font_",
            "288.dp",
            "assertOptionHeightsEqual"
        ).forEach { token ->
            assertTrue("Falta cobertura visual: $token", readability.contains(token))
        }
        val primitivesTest = testDebugSource("com/auraplayer/ui/components/HudPrimitivesTest.kt")
        assertTrue(primitivesTest.contains("readability_hud_primitives_320dp_xlarge"))
        assertTrue(primitivesTest.contains("readability_hud_empty_state_320dp_xlarge"))
        assertTrue(primitivesTest.contains("readability_hud_notice_320dp_xlarge"))
    }

    @Test
    fun `scrims de contraste garantizan aaa sobre arte dinamico`() {
        val readability = mainSource("com/auraplayer/ui/theme/HudReadability.kt")
        listOf(
            "SCRIM_TOP_ALPHA = 0.86f",
            "SCRIM_BOTTOM_ALPHA = 0.90f",
            "TITLE_SCRIM_ALPHA = 0.84f",
            "LYRICS_TOP_ALPHA = 0.84f",
            "LYRICS_BOTTOM_ALPHA = 0.90f",
            "worstCaseComposite"
        ).forEach { token ->
            assertTrue("Falta token de contraste: $token", readability.contains(token))
        }
        val base = HudReadability.ScrimBase
        val baseRgb = ((base.red * 255).toInt() shl 16) or
            ((base.green * 255).toInt() shl 8) or
            (base.blue * 255).toInt()
        val textColors = listOf(0xFFFFFF, 0xF5F0E6, 0xC5D2E0, 0xFFD166)
        listOf(
            HudReadability.SCRIM_TOP_ALPHA,
            HudReadability.TITLE_SCRIM_ALPHA,
            HudReadability.LYRICS_TOP_ALPHA
        ).forEach { alpha ->
            val composite = HudReadability.worstCaseComposite(alpha)
            val bg = ((composite.red * 255).toInt() shl 16) or
                ((composite.green * 255).toInt() shl 8) or
                (composite.blue * 255).toInt()
            textColors.forEach { fg ->
                val ratio = contrast(fg, bg)
                assertTrue(
                    "Contraste insuficiente ${fg.toString(16)} sobre scrim alpha $alpha: $ratio",
                    ratio >= 7.0
                )
            }
        }
        assertTrue(baseRgb != 0)

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "HudReadability.topScrimBrush()",
            "HudReadability.titleScrimBrush()",
            "HudReadability.LYRICS_TOP_ALPHA",
            "HudReadability.LYRICS_BOTTOM_ALPHA",
            "liveRegion = LiveRegionMode.Polite"
        ).forEach { token ->
            assertTrue("PlayerScreen debe usar $token", player.contains(token))
        }
        assertFalse(player.contains("Color(0xFF090E1A).copy(alpha = 0.65f)"))
    }

    @Test
    fun `componentes hud compartidos se usan en pantallas clave`() {
        val primitives = mainSource("com/auraplayer/ui/components/HudPrimitives.kt")
        listOf(
            "fun HudScreenHeader(",
            "fun HudPanel(",
            "fun HudChip(",
            "fun HudActionButton(",
            "fun HudEmptyState(",
            "ChamferShape",
            "deathNoteChamferPanel",
            "deathNoteCornerTicks",
            "heightIn(min = 48.dp)",
            "Role.Button",
            "stateDescription",
            "LiveRegionMode.Polite",
            "fontSize = 12.sp",
            "fontSize = 13.sp",
            "fontSize = 16.sp",
            "fontSize = 20.sp"
        ).forEach { token ->
            assertTrue("Falta token en HudPrimitives: $token", primitives.contains(token))
        }
        assertTrue(mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt").contains("HudScreenHeader("))
        assertTrue(mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt").contains("HudEmptyState("))
        assertTrue(mainSource("com/auraplayer/ui/screens/SettingsScreen.kt").contains("HudScreenHeader("))
        assertTrue(mainSource("com/auraplayer/ui/screens/MusicScreen.kt").contains("HudChip("))
        assertTrue(mainSource("com/auraplayer/ui/screens/MusicScreen.kt").contains("HudEmptyState("))
        assertTrue(mainSource("com/auraplayer/ui/screens/PlayerScreen.kt").contains("HudScreenHeader("))
        assertTrue(mainSource("com/auraplayer/ui/screens/PlayerScreen.kt").contains("HudEmptyState("))
    }

    @Test
    fun `ajustes adaptan columnas a pantallas estrechas y texto grande`() {
        val card = mainSource("com/auraplayer/ui/components/TextScaleSettingsCard.kt")
        listOf(
            "BoxWithConstraints",
            "maxWidth < 300.dp",
            "fontScale >= 1.5f",
            "IntrinsicSize.Min",
            "fillMaxHeight",
            "heightIn(min = 64.dp)"
        ).forEach { token ->
            assertTrue("Falta adaptación en TextScaleSettingsCard: $token", card.contains(token))
        }
        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        listOf(
            "BoxWithConstraints",
            "CreatorMotionOption",
            "fontScale >= 1.5f",
            "IntrinsicSize.Min",
            "stateDescription = if (selected)",
            "heightIn(min = 64.dp)"
        ).forEach { token ->
            assertTrue("Falta adaptación en SettingsScreen: $token", settings.contains(token))
        }
    }

    @Test
    fun `filtros combinables por artista y album se aplican con busqueda`() {
        val songs = listOf(
            song(1, artist = "Aura Test", album = "Noche HUD"),
            song(2, artist = "Aura Test", album = "Día HUD"),
            song(3, artist = "Luna", album = "Noche HUD"),
            song(4, artist = "Aura Test", album = "Noche HUD"),
            song(5, artist = "Artista desconocido", album = ""),
            song(6, artist = "  ", album = "  ")
        )
        val artists = LibraryFacetFilters.artistOptions(songs)
        assertEquals(listOf("Aura Test", "Luna"), artists.map { it.label })
        assertEquals(listOf(3, 1), artists.map { it.count })
        val albums = LibraryFacetFilters.albumOptions(songs)
        assertEquals(listOf("Noche HUD", "Día HUD"), albums.map { it.label })
        assertEquals(listOf(3, 1), albums.map { it.count })
        assertEquals(1, LibraryFacetFilters.artistOptions(songs, limit = 1).size)
        assertTrue(LibraryFacetFilters.artistOptions(emptyList()).isEmpty())

        val aura = LibraryFacetFilters.Selection().toggleArtist("aura test")
        assertEquals("aura test", aura.artist)
        val combined = aura.toggleAlbum("noche hud")
        assertTrue(combined.isActive)
        val filtered = LibraryFacetFilters.apply(songs, combined)
        assertEquals(listOf(1L, 4L), filtered.map { it.id })
        assertEquals(3, LibraryFacetFilters.apply(songs, aura).size)
        assertEquals(3, LibraryFacetFilters.apply(songs, LibraryFacetFilters.Selection(album = "NOCHE HUD")).size)
        assertEquals(combined, combined.toggleArtist("AURA TEST").toggleArtist("aura test"))
        assertFalse(combined.clear().isActive)
        assertEquals(songs, LibraryFacetFilters.apply(songs, LibraryFacetFilters.Selection()))

        val music = mainSource("com/auraplayer/ui/screens/MusicScreen.kt")
        listOf(
            "LibraryFacetFilters.artistOptions(songs)",
            "LibraryFacetFilters.albumOptions(songs)",
            "LibraryFacetFilters.apply(list, facetSelection)",
            "selectedArtistFacet",
            "selectedAlbumFacet",
            "LibraryTopTabs(",
            "LibraryFilterSheet(",
            "HudChip(",
            "HudEmptyState(",
            "Importar música",
            "Limpiar filtros",
            "Buscar y descargar en línea",
            "onImportLocalMusic"
        ).forEach { token ->
            assertTrue("Falta token de filtros/estados vacíos en MusicScreen: $token", music.contains(token))
        }
        // 7.6.18: sin filas fijas de chips, sin artistas numerados y sin filas ARTISTA/ÁLBUM bajo las pestañas.
        assertFalse(music.contains("val anonymousLabel ="))
        assertFalse(music.contains("Artista \${index + 1}"))
        assertFalse(music.contains("Aesthetic Quick Filter Chips"))
        assertFalse(music.contains("text = \"ARTISTA\""))
        assertFalse(music.contains("text = \"ÁLBUM\""))
        assertTrue(music.contains("contentDescription = \"Artista \${option.label}, \${option.count} canciones\""))
        assertFalse(music.contains("ScrollableTabRow("))
        assertTrue(mainSource("com/auraplayer/MainActivity.kt").contains("onImportLocalMusic = { launchLocalSafPicker() }"))
    }

    @Test
    fun `errores de descarga y cola muestran mensajes concretos`() {
        assertTrue(DownloadQueueLogic.friendlyError("HTTP 429 Too Many Requests").contains("429"))
        assertTrue(DownloadQueueLogic.friendlyError("403 Forbidden").contains("403"))
        assertTrue(DownloadQueueLogic.friendlyError("404 Not Found").contains("404"))
        assertTrue(DownloadQueueLogic.friendlyError("SocketTimeoutException: timed out").contains("tardó demasiado"))
        assertTrue(DownloadQueueLogic.friendlyError("UnknownHostException: no address").contains("Sin conexión"))
        assertTrue(DownloadQueueLogic.friendlyError("ENOSPC: No space left on device").contains("espacio"))
        assertTrue(DownloadQueueLogic.friendlyError("SSLHandshakeException: certificate").contains("conexión segura"))
        assertTrue(DownloadQueueLogic.friendlyError("").contains("Error de descarga"))
        assertEquals("La fuente no entregó el audio", DownloadQueueLogic.friendlyError("La fuente no entregó el audio"))
        assertTrue(DownloadQueueLogic.friendlyError("x".repeat(300)).contains("No se pudo completar"))

        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        assertTrue(downloads.contains("DownloadQueueLogic.friendlyError(status.message)"))
        assertTrue(downloads.contains("liveRegion = LiveRegionMode.Polite"))
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(player.contains("Cola vacía"))
        assertTrue(player.contains("HudEmptyState("))
        assertTrue(player.contains("actionLabel = \"CERRAR\""))
    }

    @Test
    fun `ci reintenta fallos de red y version se actualiza`() {
        val script = rootFile("scripts/gradle-with-retry.sh")
        assertTrue("Falta script de reintentos", script.isFile)
        val scriptText = script.readText()
        listOf(
            "MAX_ATTEMPTS",
            "PIPESTATUS",
            "429|Too Many Requests",
            "sleep",
            "Fallo no transitorio"
        ).forEach { token ->
            assertTrue("Falta token en gradle-with-retry.sh: $token", scriptText.contains(token))
        }
        val release = rootFile(".github/workflows/release.yml").readText()
        assertTrue(release.contains("bash scripts/gradle-with-retry.sh ./gradlew testDebugUnitTest testReleaseUnitTest"))
        assertTrue(release.contains("bash scripts/gradle-with-retry.sh ./gradlew assembleDebug assembleRelease bundleRelease"))
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        assertTrue(
            buildApk.contains(
                "bash scripts/gradle-with-retry.sh ./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug",
            ),
        )
        val buildRelease = rootFile(".github/workflows/build-release-apk.yml").readText()
        assertTrue(buildRelease.contains("bash scripts/gradle-with-retry.sh ./gradlew testReleaseUnitTest"))
        assertTrue(buildRelease.contains("bash scripts/gradle-with-retry.sh ./gradlew assembleDebug assembleRelease"))

        val gradle = rootFile("app/build.gradle.kts").readText()
        TestVersion.assertConfigured(gradle)
        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "Objetivos táctiles de 48 dp",
            "Capturas golden y texto grande",
            "HUD compartido y contraste",
            "Biblioteca con filtros combinables",
            "Descargas y cola más claras",
            "CI con reintentos de red"
        ).forEach { token ->
            assertTrue("Falta highlight 7.6.14: $token", enhancements.contains(token))
        }
    }
}
