package com.auraplayer

import com.auraplayer.audio.SleepTimerLogic
import com.auraplayer.audio.SleepTimerMode
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.DownloadFormatPlanner
import com.auraplayer.data.repository.DownloadQueueLogic
import com.auraplayer.data.repository.DownloadSpeedMeter
import com.auraplayer.data.repository.DownloadStorageGuard
import com.auraplayer.data.repository.LrcParser
import com.auraplayer.data.repository.LyricLine
import com.auraplayer.data.repository.SearchLinkParser
import com.auraplayer.data.repository.UpdateDownloadStats
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Regresiones 7.7.0: comportamiento puro, recursos traducidos, Lint y CI reforzada. */
class V770ReleaseQualityTest {
    private data class Tool(val id: String, val title: String, val category: String)

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String {
        return File(baseDir(), "app/src/main/java/$rel").readText()
    }

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    private fun track(
        id: String = "yt_abc123",
        source: String = "YouTube",
        bitrateKbps: Int = 0,
        format: String = "M4A",
        audioFormat: String = "m4a",
        audioUrl: String = "https://www.youtube.com/watch?v=abc123",
        durationSec: Int = 200,
    ) = OnlineTrack(
        id = id,
        title = "Luna",
        artist = "Feid",
        album = "YouTube Music",
        durationSec = durationSec,
        audioUrl = audioUrl,
        coverUrl = "",
        format = format,
        bitrateKbps = bitrateKbps,
        license = "YouTube",
        source = source,
        realSourceName = source.lowercase(),
        audioFormat = audioFormat,
    )

    @Test
    fun `errores de descarga cubren red conexion y texto libre`() {
        assertTrue(
            DownloadQueueLogic.friendlyError("Connection reset by peer").contains("interrumpió"),
        )
        assertTrue(DownloadQueueLogic.friendlyError("sin conexión").contains("Sin conexión"))
        assertEquals(
            "Error de descarga. Reintenta o elige otra fuente.",
            DownloadQueueLogic.friendlyError("   "),
        )
        assertEquals(
            "No se pudo completar la descarga. Reintenta o elige otra fuente.",
            DownloadQueueLogic.friendlyError("x".repeat(300)),
        )
    }

    @Test
    fun `medidor de velocidad ignora retrocesos y reinicia tras ventana`() {
        val meter = DownloadSpeedMeter(windowMs = 500L)
        meter.reset(initialBytes = 1_000L, nowMs = 0L)
        assertEquals(0L, meter.onBytes(totalBytes = 500L, nowMs = 600L))
        assertEquals(0L, meter.speedBytesPerSec)

        meter.reset(initialBytes = 0L, nowMs = 1_000L)
        assertEquals(0L, meter.onBytes(totalBytes = 100_000L, nowMs = 1_400L))
        assertEquals(400_000L, meter.onBytes(totalBytes = 200_000L, nowMs = 1_500L))
        assertEquals(400_000L, meter.onBytes(totalBytes = 210_000L, nowMs = 1_700L))
    }

    @Test
    fun `guard de almacenamiento respeta el umbral de 300 MB`() {
        val threshold = DownloadStorageGuard.MIN_FREE_BYTES
        assertTrue(DownloadStorageGuard.isLowSpace(threshold - 1L))
        assertFalse(DownloadStorageGuard.isLowSpace(threshold))
        assertFalse(DownloadStorageGuard.isLowSpace(-1L))
        assertEquals(0, DownloadStorageGuard.formatFreeMb(-10L))
        assertEquals(512, DownloadStorageGuard.formatFreeMb(512L * 1024L * 1024L))
        assertTrue(DownloadStorageGuard.warningMessage(-1L).contains("No se pudo comprobar"))
        assertTrue(DownloadStorageGuard.warningMessage(threshold - 1L).contains("299 MB"))
    }

    @Test
    fun `estadisticas de actualizacion calculan progreso y textos`() {
        assertEquals(0, UpdateDownloadStats(0L, 0L, 0L).progress)
        assertEquals(100, UpdateDownloadStats(150L, 100L, 0L).progress)
        assertEquals(50, UpdateDownloadStats(50L, 100L, 100L).progress)
        assertEquals("", UpdateDownloadStats(0L, 1000L, 0L).etaText())
        assertEquals("5s", UpdateDownloadStats(0L, 5000L, 1000L).etaText())
        assertEquals("2.0 MB/s", UpdateDownloadStats(0L, 1L, 2L * 1024L * 1024L).speedText())
    }

    @Test
    fun `planificador mantiene etiquetas honestas y tope de video`() {
        val yt = track()
        assertEquals(160, DownloadFormatPlanner.audioBitrateKbps(yt))
        assertEquals("AAC ~128–160k", DownloadFormatPlanner.audioQualityBadge(yt))

        val flac =
            track(
                id = "jam_1",
                source = "Jamendo",
                bitrateKbps = 0,
                format = "FLAC",
                audioFormat = "flac",
                audioUrl = "https://cdn.example.com/a.flac",
            )
        assertEquals(700, DownloadFormatPlanner.audioBitrateKbps(flac))
        assertEquals("FLAC sin pérdida", DownloadFormatPlanner.audioQualityBadge(flac))
    }

    @Test
    fun `parser lrc formatea y exporta roundtrip con metadatos y marcas mejoradas`() {
        val raw =
            "\uFEFF[ti:Cancion]\r\n[ar:Artista]\r\n[offset:500]\r\n" +
                "[00:01.00][00:03.00]Hola <00:02.00>mundo\r\n[99:99.00]Ignorada\r\n[Verse 1]"
        val parsed = LrcParser.parse(raw)
        assertEquals("Cancion", parsed.metadata["ti"])
        assertEquals("Artista", parsed.metadata["ar"])
        assertEquals(500L, parsed.offsetMs)
        assertEquals(2, parsed.lines.size)
        assertEquals(1_500L, parsed.lines[0].timeMs)
        assertEquals("Hola mundo", parsed.lines[0].text)
        assertEquals(3_500L, parsed.lines[1].timeMs)

        assertEquals("[00:00.00]", LrcParser.formatTimestamp(-50L))
        assertEquals("[00:01.23]", LrcParser.formatTimestamp(1_234L))
        assertEquals("[01:01.23]", LrcParser.formatTimestamp(61_230L))
        val lrc = LrcParser.toLrcText(listOf(LyricLine(0L, "A")))
        assertEquals("[00:00.00]A", lrc)

        val plain = LrcParser.parse("Sin marcas\n[Verse 1]")
        assertEquals(listOf("Sin marcas", "[Verse 1]"), plain.plainLines)
    }

    @Test
    fun `parser de enlaces resuelve youtube audio directo y consultas`() {
        assertTrue(SearchLinkParser.isUrlInput("mira https://youtu.be/abc123, gracias"))
        assertFalse(SearchLinkParser.isUrlInput("hola mundo"))
        assertEquals(
            "https://youtu.be/abc123",
            SearchLinkParser.firstUrl("mira https://youtu.be/abc123, gracias"),
        )
        assertNull(SearchLinkParser.firstUrl("  "))
        assertTrue(SearchLinkParser.isYouTubeUrl("music.youtube.com/watch?v=abc123"))
        assertEquals(
            "abc_123-XYZ",
            SearchLinkParser.extractYouTubeVideoId(
                "https://www.youtube.com/shorts/abc_123-XYZ?t=3",
            ),
        )
        assertNull(SearchLinkParser.extractYouTubeVideoId("https://example.com/watch?v=abc123"))
        assertEquals(
            "PL12345",
            SearchLinkParser.extractYouTubePlaylistId(
                "https://www.youtube.com/playlist?list=PL12345",
            ),
        )
        assertEquals("flac", SearchLinkParser.audioExtension("https://cdn.example.com/a.FLAC?t=1"))
        assertTrue(SearchLinkParser.isDirectAudioUrl("https://cdn.example.com/pista.mp3"))
        assertFalse(SearchLinkParser.isDirectAudioUrl("https://cdn.example.com/pagina.html"))
        assertEquals(
            "Mi Canción+Plus.flac",
            SearchLinkParser.directAudioTitle(
                "https://cdn.example.com/Mi%20Canci%C3%B3n+Plus.flac",
            ),
        )
    }

    @Test
    fun `temporizador de sueno limita restantes y redondea formato`() {
        assertEquals(0L, SleepTimerLogic.remainingMs(deadlineMs = 1_000L, nowMs = 1_500L))
        assertEquals(500L, SleepTimerLogic.remainingMs(deadlineMs = 1_500L, nowMs = 1_000L))
        assertEquals("00:00", SleepTimerLogic.formatMmSs(0L))
        assertEquals("00:01", SleepTimerLogic.formatMmSs(1L))
        assertEquals("00:02", SleepTimerLogic.formatMmSs(1_001L))
        assertEquals("01:00", SleepTimerLogic.formatMmSs(60_000L))
        assertEquals("HORA DE MUERTE // 01:05", SleepTimerLogic.hudLabel(65_000L))
        assertEquals(5, SleepTimerMode.PRESETS.size)
        assertEquals(SleepTimerMode.MIN_5, SleepTimerMode.fromMinutes(5))
        assertEquals(SleepTimerMode.CUSTOM, SleepTimerMode.fromMinutes(7))
        assertFalse(SleepTimerMode.END_OF_TRACK.isTimed)
        assertTrue(SleepTimerMode.CUSTOM.isTimed)
        assertEquals(1f, SleepTimerLogic.endOfTrackFadeFactor(0L, 0L), 0.0001f)
        assertEquals(0f, SleepTimerLogic.endOfTrackFadeFactor(101L, 100L), 0.0001f)
    }

    @Test
    fun `hub sanea categorias tarjetas y conteos desconocidos`() {
        val tools =
            listOf(
                Tool("a", "TikTok Downloader", DeathNoteHubLogic.CATEGORY_DOWNLOADS),
                Tool("b", "Linterna", DeathNoteHubLogic.CATEGORY_UTILITIES),
                Tool("c", "Rara", "OTRA"),
            )
        assertEquals(0, DeathNoteHubLogic.sanitizeCategoryIndex(-4))
        assertEquals(
            DeathNoteHubLogic.categoryKeys.lastIndex,
            DeathNoteHubLogic.sanitizeCategoryIndex(99),
        )
        assertFalse(DeathNoteHubLogic.matchesCategory("X", 99))
        assertTrue(DeathNoteHubLogic.matchesCategory(DeathNoteHubLogic.CATEGORY_DOWNLOADS, 1))
        assertEquals(listOf(3, 1, 0, 0, 1), DeathNoteHubLogic.categoryCounts(tools) { it.category })
        assertSame(
            tools,
            DeathNoteHubLogic.filterTools(
                items = tools,
                categoryOf = { it.category },
                titleOf = { it.title },
                subtitleOf = { "" },
                selectedCategoryIndex = 0,
                query = "  ",
            ),
        )
        assertEquals("CARTA DEL DÍA // 100%", DeathNoteHubLogic.dailyCardLabel(150))
        assertEquals("CARTA DEL DÍA // 0%", DeathNoteHubLogic.dailyCardLabel(-5))
        assertEquals("", DeathNoteHubLogic.dailyCardSubtitle("  ", ""))
        assertEquals("Artista // Fase", DeathNoteHubLogic.dailyCardSubtitle("Artista", "Fase"))
        assertEquals("ACTIVO", DeathNoteHubLogic.activeBadge(true))
        assertNull(DeathNoteHubLogic.activeBadge(false))
        assertEquals("PIN", DeathNoteHubLogic.pinBadge(true))
        assertNull(DeathNoteHubLogic.pinBadge(false))
    }

    @Test
    fun `novedades y version 7_7_0 configuradas`() {
        val gradle = rootFile("app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar a 310", version.code >= 310)
        assertTrue("La versión debe ser 7.7.0 o superior", version.name.compareTo("7.7.0") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Menos deuda de Lint\" to",
            "\"Traducciones y plurales completos\" to",
            "\"Pruebas de comportamiento\" to",
            "\"CI y release más seguros\" to",
            "\"Detekt más enfocado\" to",
            "\"Manifest y PiP endurecidos\" to",
        ).forEach { token ->
            assertTrue("Falta novedad 7.7.0: $token", enhancements.contains(token))
        }

        val mainJson = rootFile("version.json").readText()
        assertEquals(mainJson, rootFile("docs/version.json").readText())
        val payload = JSONObject(mainJson)
        assertEquals(version.code, payload.getInt("versionCode"))
        assertEquals(version.name, payload.getString("versionName"))
        val expectedUrl =
            "https://github.com/davidchaparro780-wq/D4ve/releases/" +
                "download/v${version.name}/app-release.apk"
        assertEquals(expectedUrl, payload.getString("downloadUrl"))
        assertTrue(
            "El changelog curado debe empezar por v${version.name}:",
            payload.getString("changelog").startsWith("v${version.name}:"),
        )
    }

    @Test
    fun `traducciones plurales manifest launcher y extraccion de datos`() {
        val factory = DocumentBuilderFactory.newInstance()

        fun resourceKeys(path: String): Set<String> {
            val doc = factory.newDocumentBuilder().parse(rootFile(path))
            val nodes = doc.documentElement.childNodes
            val keys = mutableSetOf<String>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                if (element.getAttribute("translatable") == "false") continue
                if (element.tagName == "string" || element.tagName == "plurals") {
                    keys += "${element.tagName}:${element.getAttribute("name")}"
                }
            }
            return keys
        }
        val values = resourceKeys("app/src/main/res/values/strings.xml")
        assertEquals(values, resourceKeys("app/src/main/res/values-en/strings.xml"))
        assertTrue("plurals:hub_category_chip" in values)

        val strings = rootFile("app/src/main/res/values/strings.xml").readText()
        val stringsEn = rootFile("app/src/main/res/values-en/strings.xml").readText()
        listOf(strings, stringsEn).forEach { text ->
            assertTrue(text.contains("<plurals name=\"hub_category_chip\">"))
            assertTrue(text.contains("quantity=\"one\""))
            assertTrue(text.contains("quantity=\"other\""))
        }
        val hub = mainSource("com/auraplayer/ui/components/DaveMagicHubSheet.kt")
        assertTrue(hub.contains("R.plurals.hub_category_chip"))
        assertTrue(hub.contains("pluralStringResource("))

        val manifest = rootFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        assertTrue(manifest.contains("android.hardware.camera\" android:required=\"false\""))
        assertTrue(manifest.contains("android.hardware.microphone\" android:required=\"false\""))
        val rules = rootFile("app/src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(rules.contains("<cloud-backup>"))
        assertTrue(rules.contains("<device-transfer>"))

        listOf(
            "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
            "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
        ).forEach { path ->
            val icon = rootFile(path).readText()
            assertTrue("$path debe incluir <monochrome>", icon.contains("<monochrome"))
        }
        val legacyPngs =
            File(baseDir(), "app/src/main/res").walkTopDown()
                .filter { it.isFile && it.parentFile?.name?.startsWith("mipmap") == true }
                .filter { it.extension.equals("png", ignoreCase = true) }
                .toList()
        assertTrue("No deben quedar PNG heredados en mipmap: $legacyPngs", legacyPngs.isEmpty())
        assertTrue(
            rootFile("app/src/main/res/drawable-xxxhdpi/ic_dave_foreground.png").exists(),
        )
        assertFalse(rootFile("app/src/main/res/drawable/ic_dave_foreground.png").exists())
        assertTrue(mainSource("com/auraplayer/MainActivity.kt").contains("setSourceRectHint"))
        assertTrue(mainSource("com/auraplayer/MainActivity.kt").contains("setAutoEnterEnabled"))
    }

    @Test
    fun `lint resuelto solo conserva modifier en areas protegidas`() {
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(rootFile("app/lint-baseline.xml"))
        val issues = doc.getElementsByTagName("issue")
        val forbidden =
            setOf(
                "MissingTranslation",
                "SetWorldReadable",
                "UnsafeOptInUsageError",
                "UsableSpace",
                "RememberReturnType",
                "SetTextI18n",
                "DataExtractionRules",
                "ExportedService",
                "StartActivityAndCollapseDeprecated",
                "PluralsCandidate",
                "MonochromeLauncherIcon",
                "IconLauncherShape",
                "IconXmlAndPng",
                "IconLocation",
                "UnusedAttribute",
                "PictureInPictureIssue",
                "AppLinkUrlError",
                "IntentFilterUniqueDataAttributes",
            )
        val protectedModifierFiles =
            setOf(
                "CuadernoReglasUi.kt",
                "DaveMagicHubSheet.kt",
                "DeathNoteCinematics.kt",
                "DeathNoteHud.kt",
                "DiscoverScreen.kt",
                "HubHudComponents.kt",
                "MiniPlayer.kt",
            )
        val modifierFiles = mutableSetOf<String>()
        for (index in 0 until issues.length) {
            val issue = issues.item(index) as Element
            val id = issue.getAttribute("id")
            assertFalse("Lint reintrodujo $id", id in forbidden)
            if (id == "ModifierParameter") {
                val location = issue.getElementsByTagName("location").item(0) as Element
                modifierFiles += File(location.getAttribute("file")).name
            }
        }
        assertTrue(
            "ModifierParameter solo debe quedar en áreas protegidas: $modifierFiles",
            protectedModifierFiles.containsAll(modifierFiles),
        )
        val detekt = rootFile("app/detekt.yml").readText()
        val detektTokens =
            listOf("MagicNumber:", "FunctionNaming:", "ignoreAnnotated:", "- 'Composable'")
        detektTokens.forEach { token ->
            assertTrue("Falta token en detekt.yml: $token", detekt.contains(token))
        }
        val gradle = rootFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("config.setFrom(files(\"detekt.yml\"))"))
    }

    @Test
    fun `ci release verifica 16kb dependabot y conserva changelog curado`() {
        val script = rootFile("scripts/check-16kb-alignment.sh").readText()
        listOf("-P 16", "zipalign", "Alineación 16 KB OK").forEach { token ->
            assertTrue("Falta token en check-16kb-alignment.sh: $token", script.contains(token))
        }
        val release = rootFile(".github/workflows/release.yml").readText()
        val buildRelease = rootFile(".github/workflows/build-release-apk.yml").readText()
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        listOf(release, buildRelease).forEach { workflow ->
            assertTrue(workflow.contains("scripts/check-16kb-alignment.sh"))
        }
        assertTrue(release.contains("compileDebugAndroidTestKotlin"))
        assertTrue(buildApk.contains("compileDebugAndroidTestKotlin"))
        assertTrue(release.contains("curated"))
        assertTrue(release.contains("data.get(\"changelog\""))
        assertTrue(release.contains("scripts/check-quality-budgets.py --show"))
        assertTrue(buildApk.contains("python3 scripts/check-quality-budgets.py --show"))
        val dependabot = rootFile(".github/dependabot.yml").readText()
        val ecosystems =
            listOf(
                "package-ecosystem: \"gradle\"",
                "package-ecosystem: \"github-actions\"",
            )
        ecosystems.forEach { token ->
            assertTrue("Falta token en dependabot.yml: $token", dependabot.contains(token))
        }
        assertTrue(dependabot.contains("com.android.application"))
        assertNotNull(rootFile("app/detekt.yml"))
    }
}
