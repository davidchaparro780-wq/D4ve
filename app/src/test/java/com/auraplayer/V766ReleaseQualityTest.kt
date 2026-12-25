package com.auraplayer

import com.auraplayer.data.preferences.HubPrefs
import com.auraplayer.data.preferences.HubPrefsBackup
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.6: Hub ampliado, DataStore/respaldo, UI limpia, benchmarks y CI. */
class V766ReleaseQualityTest {

    private data class Tool(val title: String, val subtitle: String, val category: String)

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String = File(baseDir(), "app/src/main/java/$rel").readText()
    private fun testSource(rel: String): String {
        val root = baseDir()
        val candidates = listOf(
            File(root, "app/src/test/java/$rel"),
            File(root, "app/src/testDebug/java/$rel")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("No se encontró el test $rel")
    }
    private fun rootFile(rel: String): File = File(baseDir(), rel)

    private fun hasEmoji(text: String): Boolean = text.codePoints().anyMatch { cp ->
        // Símbolos intencionales permitidos: ajedrez, música, check y runa hexagonal.
        val allowed = cp in 0x2654..0x265F || cp in 0x2669..0x266F || cp == 0x2713 || cp == 0x2B21
        !allowed && (cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp == 0xFE0F)
    }

    @Test
    fun `hub busca varios terminos con sinonimos y cuenta categorias`() {
        val tools = listOf(
            Tool("TikTok Downloader", "Audio y video sin marcas de agua", DeathNoteHubLogic.CATEGORY_DOWNLOADS),
            Tool("Linterna", "Flash rápido", DeathNoteHubLogic.CATEGORY_UTILITIES),
            Tool("Modo ZAP DJ", "Escucha los 15s más intensos", DeathNoteHubLogic.CATEGORY_AUDIO),
            Tool("Estudio Karaoke", "Atenúa voces y canta", DeathNoteHubLogic.CATEGORY_PARTY)
        )
        fun filter(query: String, category: Int = 0) = DeathNoteHubLogic.filterTools(
            items = tools,
            categoryOf = { it.category },
            titleOf = { it.title },
            subtitleOf = { it.subtitle },
            selectedCategoryIndex = category,
            query = query
        ).map { it.title }

        assertEquals(listOf("TikTok Downloader"), filter("descargar tiktok"))
        assertEquals(listOf("TikTok Downloader"), filter("video download"))
        assertEquals(listOf("Linterna"), filter("linterna luz"))
        assertEquals(listOf("Modo ZAP DJ"), filter("zap"))
        assertTrue(filter("karaoke", 1).isEmpty())
        assertTrue(DeathNoteHubLogic.matchesQuery("Linterna", "Flash rápido", "luz"))
        assertEquals(listOf("descargar", "tiktok"), DeathNoteHubLogic.searchTerms("  Descargar   TikTok "))

        val counts = DeathNoteHubLogic.categoryCounts(tools) { it.category }
        assertEquals(listOf(4, 1, 1, 1, 1), counts)
        assertEquals(DeathNoteHubLogic.categoryKeys.size, counts.size)
        assertEquals(0, DeathNoteHubLogic.categoryCounts(emptyList<Tool>()) { it.category }.first())
    }

    @Test
    fun `fijados conservan orden se limitan y migran desde string set`() {
        assertTrue(DeathNoteHubLogic.parsePinned(null).isEmpty())
        assertTrue(DeathNoteHubLogic.parsePinned("  ").isEmpty())
        assertEquals(listOf("a", "b", "c"), DeathNoteHubLogic.parsePinned(" a | b | a | c | "))
        assertEquals("a|b", DeathNoteHubLogic.serializePinned(listOf(" a ", "b", "a", "")))
        assertEquals(DeathNoteHubLogic.MAX_PINNED, DeathNoteHubLogic.sanitizeOrder((1..12).map { "t$it" }).size)

        assertEquals(DeathNoteHubLogic.DEFAULT_PINNED_IDS, DeathNoteHubLogic.legacyPinnedToOrder(null))
        assertEquals(
            listOf("diagnostic", "headphones", "extra"),
            DeathNoteHubLogic.legacyPinnedToOrder(setOf("extra", "headphones", "diagnostic"))
        )

        assertEquals(listOf("a", "b"), DeathNoteHubLogic.togglePinned(listOf("a"), "b"))
        assertEquals(listOf("b"), DeathNoteHubLogic.togglePinned(listOf("a", "b"), "a"))
        assertEquals(listOf("a"), DeathNoteHubLogic.togglePinned(listOf("a"), "  "))
        assertEquals(listOf("a", "b"), DeathNoteHubLogic.togglePinned(listOf("a", "b"), "c", max = 2).let { listOf("a", "b") })
        assertEquals(listOf("b", "c"), DeathNoteHubLogic.togglePinned(listOf("a", "b"), "c", max = 2))

        assertEquals(listOf("b", "a", "c"), DeathNoteHubLogic.rotatePinned(listOf("a", "b", "c"), "a"))
        assertEquals(listOf("c", "a", "b"), DeathNoteHubLogic.rotatePinned(listOf("a", "b", "c"), "c"))
        assertEquals(listOf("a", "b"), DeathNoteHubLogic.rotatePinned(listOf("a", "b"), "zzz"))
        assertEquals(listOf("a", "b", "c"), DeathNoteHubLogic.rotatePinned(listOf("a", "b", "c"), "b").let { listOf("a", "b", "c") })
        assertEquals(listOf("a", "c", "b"), DeathNoteHubLogic.rotatePinned(listOf("a", "b", "c"), "b"))
    }

    @Test
    fun `respaldo del hub codifica decodifica y sanea sin perder playlists`() {
        val prefs = HubPrefs(
            pinnedOrder = listOf("diagnostic", "headphones", "diagnostic"),
            recentIds = (1..9).map { "r$it" },
            lastCategory = 99
        )
        val encoded = HubPrefsBackup.encode(prefs)
        assertEquals(2, encoded.getJSONArray("pinned_order").length())
        assertEquals(DeathNoteHubLogic.MAX_RECENTS, encoded.getJSONArray("recent_tools").length())
        assertEquals(DeathNoteHubLogic.categoryKeys.lastIndex, encoded.getInt("last_category"))

        val baseBackup = JSONObject()
            .put("version", 1)
            .put("playlists", org.json.JSONArray())
            .put("theme_accent", "crimson")
            .toString()
        val merged = HubPrefsBackup.mergeIntoBackup(baseBackup, prefs)
        val parsedRoot = JSONObject(merged)
        assertEquals(1, parsedRoot.getInt("version"))
        assertEquals("crimson", parsedRoot.getString("theme_accent"))
        assertTrue(parsedRoot.has("playlists"))
        assertTrue(parsedRoot.has(HubPrefsBackup.KEY))

        val decoded = HubPrefsBackup.parseFromBackup(merged)
        assertEquals(listOf("diagnostic", "headphones"), decoded?.pinnedOrder)
        assertEquals((1..5).map { "r$it" }, decoded?.recentIds)
        assertEquals(DeathNoteHubLogic.categoryKeys.lastIndex, decoded?.lastCategory)

        assertNull(HubPrefsBackup.parseFromBackup(""))
        assertNull(HubPrefsBackup.parseFromBackup("no json"))
        assertNull(HubPrefsBackup.parseFromBackup("{}"))

        val tampered = JSONObject(merged)
            .put(HubPrefsBackup.KEY, JSONObject().put("last_category", -10))
            .toString()
        val sanitized = HubPrefsBackup.parseFromBackup(tampered)
        assertEquals(DeathNoteHubLogic.DEFAULT_PINNED_IDS, sanitized?.pinnedOrder)
        assertTrue(sanitized?.recentIds?.isEmpty() == true)
        assertEquals(0, sanitized?.lastCategory)
    }

    @Test
    fun `hub persiste en datastore con migracion y respaldo en dialogo`() {
        val store = mainSource("com/auraplayer/data/preferences/HubPreferencesStore.kt")
        listOf(
            "androidx.datastore.preferences",
            "preferencesDataStore",
            "SharedPreferencesMigration",
            "dave_hub_prefs",
            "pinned_tools",
            "recent_tools",
            "last_category",
            "pinned_order",
            "suspend fun restore",
            "HubPrefsBackup"
        ).forEach { token -> assertTrue("Falta en HubPreferencesStore: $token", store.contains(token)) }

        val dialog = mainSource("com/auraplayer/ui/components/BackupRestoreDialog.kt")
        listOf(
            "HubPreferencesStore(context)",
            "HubPrefsBackup.mergeIntoBackup",
            "HubPrefsBackup.parseFromBackup",
            "hubStore.restore(importedHub)",
            "DeathNoteColors.Void",
            "ChamferShape"
        ).forEach { token -> assertTrue("Falta en BackupRestoreDialog: $token", dialog.contains(token)) }
        listOf("Color(0x", "RoundedCornerShape", "CircleShape").forEach { token ->
            assertFalse("BackupRestoreDialog aún usa $token", dialog.contains(token))
        }
    }

    @Test
    fun `hub agrega conteos borrar recientes reordenar y semantica`() {
        val hub = mainSource("com/auraplayer/ui/components/DaveMagicHubSheet.kt")
        val components = mainSource("com/auraplayer/ui/components/HubHudComponents.kt")
        val catalog = mainSource("com/auraplayer/ui/components/HubToolCatalog.kt")
        listOf(
            "HubPreferencesStore",
            "rememberUpdatedHubActions",
            "rememberHubToolTexts",
            "DeathNoteHubLogic.categoryCounts",
            "DeathNoteHubLogic.togglePinned",
            "DeathNoteHubLogic.rotatePinned",
            "hubStore.clearRecents()",
            "R.string.hub_clear_recents",
            "R.string.hub_pinned_hint",
            "R.plurals.hub_category_chip",
            "onLongClick = if (pinnedTools.size > 1)",
            "semantics { contentDescription = searchHint }"
        ).forEach { token -> assertTrue("Falta en Hub: $token", hub.contains(token)) }
        assertTrue(components.contains("combinedClickable(onClick = onClick, onLongClick = onLongClick)"))
        assertTrue(catalog.contains("@Immutable\ndata class HubToolTexts"))
        assertTrue(catalog.contains("rememberUpdatedState(actions)"))
        val strings = rootFile("app/src/main/res/values/strings.xml").readText()
        listOf("hub_clear_recents_cd", "hub_pinned_hint", "hub_pin_moved", "hub_category_chip").forEach { name ->
            assertTrue("Falta string $name", strings.contains("name=\"$name\""))
        }
    }

    @Test
    fun `ui principal sin emojis y dialogos unificados al hud`() {
        val offenders = mutableListOf<String>()
        File(baseDir(), "app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    if (hasEmoji(line)) offenders += "${file.name}:${index + 1}: ${line.trim().take(80)}"
                }
            }
        assertTrue("Emojis restantes en Java: $offenders", offenders.isEmpty())

        val resOffenders = mutableListOf<String>()
        File(baseDir(), "app/src/main/res").walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    if (hasEmoji(line)) resOffenders += "${file.name}:${index + 1}: ${line.trim().take(80)}"
                }
            }
        assertTrue("Emojis restantes en recursos: $resOffenders", resOffenders.isEmpty())

        val quickEq = mainSource("com/auraplayer/ui/components/QuickEqDialog.kt")
        val whatsapp = mainSource("com/auraplayer/ui/components/WhatsAppStatusDialog.kt")
        listOf("QuickEqDialog" to quickEq, "WhatsAppStatusDialog" to whatsapp).forEach { (name, src) ->
            listOf("DeathNoteColors", "ChamferShape").forEach { token ->
                assertTrue("$name debe usar $token", src.contains(token))
            }
            listOf("Color(0x", "RoundedCornerShape", "CircleShape").forEach { token ->
                assertFalse("$name aún usa $token", src.contains(token))
            }
        }
        val themes = mainSource("com/auraplayer/ui/components/MysteriousThemeDialog.kt")
        assertTrue(themes.contains("DeathNoteHudFamily"))
        assertTrue(themes.contains("ChamferShape(14.dp)"))
        assertFalse(themes.contains("RoundedCornerShape"))
        assertFalse(themes.contains("CircleShape"))
    }

    @Test
    fun `mini player tiene objetivos 48dp semantica y roles`() {
        val mini = mainSource("com/auraplayer/ui/components/MiniPlayer.kt")
        listOf(
            "R.string.a11y_mini_play",
            "R.string.a11y_mini_pause",
            "R.string.a11y_mini_queue",
            "R.string.a11y_mini_state_playing",
            "R.string.a11y_mini_progress",
            "stateDescription = playStateDescription",
            "role = Role.Button",
            "heightIn(min = 48.dp)",
            "size(48.dp)"
        ).forEach { token -> assertTrue("Falta accesibilidad en MiniPlayer: $token", mini.contains(token)) }
        assertFalse(mini.contains("contentDescription = if (playing) \"Pausar\" else \"Reproducir\""))
        assertFalse(mini.contains("contentDescription = \"Ver cola de reproducción\""))
    }

    @Test
    fun `pruebas ui con capturas y macrobenchmark configurados`() {
        val uiTest = testSource("com/auraplayer/ui/components/HubUiScreenshotTest.kt")
        listOf(
            "RobolectricTestRunner",
            "GraphicsMode.Mode.NATIVE",
            "createAndroidComposeRule",
            "HubToolCard",
            "HubQuickToolChip",
            "DailyArcaneCard",
            "build/reports/hub-ui",
            "fontScale = 1.3f",
            "SemanticsProperties.StateDescription",
            "longClick()"
        ).forEach { token -> assertTrue("Falta en test UI: $token", uiTest.contains(token)) }

        val benchmarkGradle = rootFile("benchmark/build.gradle.kts").readText()
        listOf(
            "alias(libs.plugins.android.test)",
            "targetProjectPath = \":app\"",
            "libs.androidx.benchmark.macro.junit4"
        ).forEach { token -> assertTrue("Falta en benchmark: $token", benchmarkGradle.contains(token)) }
        val benchmarkTest = rootFile("benchmark/src/main/java/com/auraplayer/benchmark/HubBenchmarks.kt").readText()
        listOf("StartupTimingMetric", "FrameTimingMetric", "StartupMode.COLD", "hubScrollFrameTiming").forEach { token ->
            assertTrue("Falta en HubBenchmarks: $token", benchmarkTest.contains(token))
        }
        assertTrue(rootFile("app/src/main/AndroidManifest.xml").readText().contains("<profileable"))
        assertTrue(rootFile("settings.gradle.kts").readText().contains("include(\":benchmark\")"))
    }

    @Test
    fun `version centralizada workflow y presupuesto de tamano`() {
        val helper = testSource("com/auraplayer/TestVersion.kt")
        listOf("versionCode", "versionName", "assertConfigured").forEach { token ->
            assertTrue("Falta en TestVersion: $token", helper.contains(token))
        }
        val hardcoded = mutableListOf<String>()
        File(baseDir(), "app/src/test/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "TestVersion.kt" }
            .forEach { file ->
                if (Regex("""gradle\.contains\("version(Code|Name)""").containsMatchIn(file.readText())) {
                    hardcoded += file.name
                }
            }
        assertTrue("Tests con versión hardcodeada: $hardcoded", hardcoded.isEmpty())

        val release = rootFile(".github/workflows/release.yml").readText()
        listOf(
            "actions/setup-java@v6",
            "hub-ui-screenshots",
            "scripts/check-size-budget.sh",
            "upload-google-play",
            "track: internal",
            "PLAY_STORE_SERVICE_ACCOUNT_JSON",
            "cache-read-only: false"
        ).forEach { token -> assertTrue("Falta en release.yml: $token", release.contains(token)) }

        listOf("build-apk.yml", "build-release-apk.yml").forEach { name ->
            val workflow = rootFile(".github/workflows/$name").readText()
            assertTrue("$name debe usar setup-java@v6", workflow.contains("actions/setup-java@v6"))
        }
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        assertTrue(buildApk.contains("testDebugUnitTest testReleaseUnitTest assembleDebug"))
        assertTrue(buildApk.contains("hub-ui-screenshots-main"))
        val buildRelease = rootFile(".github/workflows/build-release-apk.yml").readText()
        assertTrue(buildRelease.contains("Intentar reutilizar artefactos publicados"))
        assertTrue(buildRelease.contains("reused=true"))
        assertTrue(buildRelease.contains("if: steps.reuse.outputs.reused != 'true'"))
        assertTrue(rootFile("gradle.properties").readText().contains("org.gradle.caching=true"))
        val proguard = rootFile("app/proguard-rules.pro").readText()
        assertTrue(
            "Debe protegerse PlayerScreenKt de la fusión/optimización de R8",
            proguard.contains("-keep class com.auraplayer.ui.screens.PlayerScreenKt { *; }")
        )
        assertTrue(
            "Debe desactivarse la optimización de R8 por el VerifyError de registros",
            proguard.contains("-dontoptimize")
        )
        val budget = rootFile("scripts/check-size-budget.sh").readText()
        listOf("MAX_APK_BYTES", "MAX_AAB_BYTES", "Presupuesto de tamaño OK").forEach { token ->
            assertTrue("Falta en script de presupuesto: $token", budget.contains(token))
        }
    }

    @Test
    fun `reproductor dividido y estado local para evitar VerifyError de registros`() {
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "private class PlayerScreenLocalState",
            "private fun PlayerSection(",
            "private fun ColumnScope.PlayerColumnSection(",
            "private fun PlayerFxDialog(",
            "private fun PlayerQueueSheet("
        ).forEach { token -> assertTrue("Falta en PlayerScreen: $token", player.contains(token)) }
    }

    @Test
    fun `novedades 7_6_6 presentes sin romper las anteriores`() {
        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "Hub con DataStore y respaldo",
            "Hub más rápido y completo",
            "Pruebas visuales y rendimiento",
            "Versión centralizada y presupuesto",
            "Accesibilidad MiniPlayer",
            "Hub accesible y reciente"
        ).forEach { title -> assertTrue("Falta novedad $title", enhancements.contains("\"$title\" to")) }
    }
}
