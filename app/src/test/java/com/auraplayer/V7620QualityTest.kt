package com.auraplayer

import android.media.MediaCodec
import android.media.MediaExtractor
import com.auraplayer.audio.MuxerSampleFlags
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Regresiones 7.6.20: deuda de Lint reducida, catálogo TOML y presupuesto de calidad en CI. */
class V7620QualityTest {
    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String = File(baseDir(), "app/src/main/java/$rel").readText()

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    @Test
    fun `mapeo de banderas MediaExtractor a MediaCodec es explicito`() {
        assertEquals(0, MuxerSampleFlags.forMuxer(0))
        assertEquals(
            MediaCodec.BUFFER_FLAG_KEY_FRAME,
            MuxerSampleFlags.forMuxer(MediaExtractor.SAMPLE_FLAG_SYNC),
        )
        assertEquals(
            MediaCodec.BUFFER_FLAG_PARTIAL_FRAME,
            MuxerSampleFlags.forMuxer(MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME),
        )
        assertEquals(
            MediaCodec.BUFFER_FLAG_KEY_FRAME or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME,
            MuxerSampleFlags.forMuxer(
                MediaExtractor.SAMPLE_FLAG_SYNC or MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME,
            ),
        )
    }

    @Test
    fun `novedades y version 7_6_20 configuradas`() {
        val gradle = rootFile("app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar a 309", version.code >= 309)
        assertTrue("La versión debe ser 7.6.20 o superior", version.name.compareTo("7.6.20") >= 0)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Deuda de Lint reducida\" to",
            "\"Dependencias centralizadas en el catálogo\" to",
            "\"Presupuesto de calidad en CI\" to",
            "\"Pruebas y rendimiento reforzados\" to",
        ).forEach { token ->
            assertTrue("Falta novedad 7.6.20: $token", enhancements.contains(token))
        }

        listOf("version.json", "docs/version.json").forEach { rel ->
            val json = rootFile(rel).readText()
            assertTrue(
                "$rel debe anunciar versionCode ${version.code}",
                json.contains("\"versionCode\": ${version.code}"),
            )
            assertTrue(
                "$rel debe anunciar versionName ${version.name}",
                json.contains("\"versionName\": \"${version.name}\""),
            )
            assertTrue(
                "$rel debe apuntar al release v${version.name}",
                json.contains("releases/download/v${version.name}/app-release.apk"),
            )
        }
    }

    @Test
    fun `lineas base de calidad respetan el presupuesto y no reintroducen ids corregidos`() {
        val budgets = JSONObject(rootFile("scripts/quality-budgets.json").readText())
        val factory = DocumentBuilderFactory.newInstance()

        val lintDoc = factory.newDocumentBuilder().parse(rootFile("app/lint-baseline.xml"))
        val lintIssues = lintDoc.getElementsByTagName("issue")
        val lintIds =
            (0 until lintIssues.length)
                .map { (lintIssues.item(it) as Element).getAttribute("id") }
                .toSet()
        val lintBudget = budgets.getJSONObject("lint").getInt("maxIssues")
        assertTrue("Lint creció: ${lintIds.size} > $lintBudget", lintIssues.length <= lintBudget)
        val forbidden = budgets.getJSONArray("forbiddenLintIds")
        for (index in 0 until forbidden.length()) {
            val id = forbidden.getString(index)
            assertFalse("Lint volvió a introducir $id", id in lintIds)
        }

        val ktlintDoc = factory.newDocumentBuilder().parse(rootFile("app/ktlint-baseline.xml"))
        val ktlintFiles = ktlintDoc.getElementsByTagName("file").length
        val ktlintErrors = ktlintDoc.getElementsByTagName("error").length
        val invalidKtlintPaths =
            (0 until ktlintFiles)
                .map { (ktlintDoc.getElementsByTagName("file").item(it) as Element).getAttribute("name") }
                .filter { name ->
                    name.isBlank() ||
                        name.startsWith("/") ||
                        name.contains("..") ||
                        !(name.startsWith("src/") || name.startsWith("build.gradle"))
                }
        assertTrue(
            "ktlint-baseline.xml contiene rutas no portables: ${invalidKtlintPaths.take(5)}",
            invalidKtlintPaths.isEmpty(),
        )
        val ktlintBudget = budgets.getJSONObject("ktlint")
        assertTrue(
            "ktlint supera presupuesto de archivos: $ktlintFiles",
            ktlintFiles <= ktlintBudget.getInt("maxFiles"),
        )
        assertTrue(
            "ktlint supera presupuesto de incidencias: $ktlintErrors",
            ktlintErrors <= ktlintBudget.getInt("maxIssues"),
        )

        val detektDoc = factory.newDocumentBuilder().parse(rootFile("app/detekt-baseline.xml"))
        val detektIssues =
            (0 until detektDoc.getElementsByTagName("ID").length).count { index ->
                val node = detektDoc.getElementsByTagName("ID").item(index)
                node.parentNode?.nodeName == "CurrentIssues"
            }
        val detektBudget = budgets.getJSONObject("detekt").getInt("maxIssues")
        assertTrue("detekt creció: $detektIssues > $detektBudget", detektIssues <= detektBudget)
    }

    @Test
    fun `dependencias centralizadas en libs versions toml`() {
        val appGradle = rootFile("app/build.gradle.kts").readText()
        val benchmarkGradle = rootFile("benchmark/build.gradle.kts").readText()
        val catalog = rootFile("gradle/libs.versions.toml").readText()

        listOf(
            "implementation(\"com.github.teamnewpipe",
            "implementation(\"com.squareup.okhttp3",
            "implementation(\"androidx.palette",
            "implementation(\"androidx.work",
            "implementation(\"androidx.profileinstaller",
            "implementation(\"com.google.zxing",
            "implementation(\"androidx.documentfile",
            "implementation(\"androidx.datastore",
            "implementation(platform(\"com.google.firebase",
            "testImplementation(\"junit:junit",
            "coreLibraryDesugaring(\"com.android.tools",
        ).forEach { token ->
            assertFalse("Dependencia hardcodeada en app/build.gradle.kts: $token", appGradle.contains(token))
        }
        listOf(
            "coreLibraryDesugaring(libs.desugar.jdk.libs)",
            "implementation(libs.newpipe.extractor)",
            "implementation(libs.okhttp)",
            "implementation(libs.androidx.palette.ktx)",
            "implementation(libs.androidx.work.runtime.ktx)",
            "implementation(libs.androidx.profileinstaller)",
            "implementation(libs.zxing.core)",
            "implementation(libs.androidx.documentfile)",
            "implementation(libs.androidx.datastore.preferences)",
            "implementation(platform(libs.firebase.bom))",
            "testImplementation(libs.junit)",
            "testImplementation(libs.json)",
            "testImplementation(libs.kotlinx.coroutines.test)",
            "androidTestImplementation(libs.androidx.test.runner)",
        ).forEach { token ->
            assertTrue("Falta dependencia del catálogo en app: $token", appGradle.contains(token))
        }
        assertTrue(
            "El benchmark debe usar el catálogo para uiautomator",
            benchmarkGradle.contains("implementation(libs.androidx.test.uiautomator)"),
        )
        listOf(
            "newpipe-extractor = {",
            "okhttp = {",
            "androidx-palette-ktx = {",
            "androidx-datastore-preferences = {",
            "firebase-bom = {",
            "firebase-appcheck-playintegrity = {",
            "desugar-jdk-libs = {",
            "androidx-test-runner = {",
            "androidx-test-uiautomator = {",
        ).forEach { token ->
            assertTrue("Falta entrada en libs.versions.toml: $token", catalog.contains(token))
        }
    }

    @Test
    fun `correcciones de lint y rendimiento aplicadas en fuentes`() {
        val vault = mainSource("com/auraplayer/data/repository/AccountDataVault.kt")
        assertFalse("AccountDataVault no debe usar commit()", vault.contains(".commit()"))
        assertTrue(vault.contains(".apply()"))

        val update = mainSource("com/auraplayer/notification/UpdateNotificationHelper.kt")
        assertFalse("UpdateNotificationHelper no debe usar commit()", update.contains(".commit()"))
        assertTrue(update.contains("PendingIntent.FLAG_IMMUTABLE"))

        val headphones = mainSource("com/auraplayer/audio/HeadphoneManager.kt")
        listOf("Manifest.permission.BLUETOOTH_CONNECT", "checkSelfPermission").forEach { token ->
            assertTrue("Falta guardia Bluetooth: $token", headphones.contains(token))
        }

        val flags = mainSource("com/auraplayer/audio/MuxerSampleFlags.kt")
        listOf(
            "SAMPLE_FLAG_SYNC",
            "BUFFER_FLAG_KEY_FRAME",
            "SAMPLE_FLAG_PARTIAL_FRAME",
            "BUFFER_FLAG_PARTIAL_FRAME",
        ).forEach { token ->
            assertTrue("Falta mapeo de banderas: $token", flags.contains(token))
        }
        listOf(
            "com/auraplayer/audio/VideoToAudioConverter.kt",
            "com/auraplayer/audio/VideoToAudioExtractor.kt",
            "com/auraplayer/ui/components/AudioCutterDialog.kt",
        ).forEach { rel ->
            val source = mainSource(rel)
            assertFalse(
                "$rel no debe copiar sampleFlags directo",
                source.contains("bufferInfo.flags = extractor.sampleFlags"),
            )
            assertTrue(
                "$rel debe usar MuxerSampleFlags",
                source.contains("MuxerSampleFlags.forMuxer(extractor.sampleFlags)"),
            )
        }

        val playback = mainSource("com/auraplayer/service/PlaybackService.kt")
        assertTrue(playback.contains("SessionError.ERROR_PERMISSION_DENIED"))

        val silence = mainSource("com/auraplayer/audio/SilenceTrimmerManager.kt")
        listOf("@UnstableApi", "fun applyToActivePlayer(enabled: Boolean)").forEach { token ->
            assertTrue("Falta encapsulado de skipSilence: $token", silence.contains(token))
        }
        listOf(
            "com/auraplayer/ui/components/QuickEqDialog.kt",
            "com/auraplayer/ui/screens/SettingsScreen.kt",
        ).forEach { rel ->
            val source = mainSource(rel)
            assertFalse(
                "$rel no debe tocar skipSilenceEnabled directo",
                source.contains("activePlayer?.skipSilenceEnabled"),
            )
            assertTrue(
                "$rel debe usar applyToActivePlayer",
                source.contains("applyToActivePlayer("),
            )
        }

        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertFalse("MainActivity ya no debe usar positionState.value", main.contains("positionState.value"))
        assertTrue(main.contains("positionState.longValue"))
        assertFalse("MainActivity ya no debe usar produceState", main.contains("produceState("))
        assertTrue(main.contains("collectAsStateWithLifecycle("))

        listOf(
            "com/auraplayer/audio/AudioWaveformExtractor.kt",
            "com/auraplayer/ui/screens/VideoScreen.kt",
            "com/auraplayer/ui/components/WhatsAppStatusDialog.kt",
        ).forEach { rel ->
            val source = mainSource(rel)
            assertFalse("$rel no debe usar produceState", source.contains("produceState"))
            assertTrue("$rel debe usar LaunchedEffect", source.contains("LaunchedEffect("))
        }

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "@androidx.media3.common.util.UnstableApi",
            "mutableFloatStateOf(lyricsOffsetStore.getFontSize",
            "mutableLongStateOf(lyricsOffsetStore.get(",
            "remember(activeAccent, targetId)",
        ).forEach { token ->
            assertTrue("Falta token en PlayerScreen: $token", player.contains(token))
        }

        val biometric = mainSource("com/auraplayer/util/BiometricHelper.kt")
        listOf("VERSION_CODES.R", "canAuthenticate(authenticators)", "canAuthenticate()").forEach { token ->
            assertTrue("Falta guardia biométrica: $token", biometric.contains(token))
        }
        val features = mainSource("com/auraplayer/util/V75Features.kt")
        listOf("VERSION_CODES.S", "TYPE_BLE_HEADSET", "VERSION_CODES.P", "active.address").forEach { token ->
            assertTrue("Falta guardia de dispositivo de audio: $token", features.contains(token))
        }

        listOf(
            "com/auraplayer/data/repository/DownloadEngine.kt",
            "com/auraplayer/audio/PartyLinkManager.kt",
            "com/auraplayer/audio/SmartSleepSensorManager.kt",
            "com/auraplayer/data/repository/SoulseekHub.kt",
            "com/auraplayer/data/repository/SoulseekRepository.kt",
            "com/auraplayer/data/repository/SyncedLyricsManager.kt",
        ).forEach { rel ->
            assertTrue(
                "Falta justificación StaticFieldLeak en $rel",
                mainSource(rel).contains("SuppressLint(\"StaticFieldLeak\")"),
            )
        }
    }

    @Test
    fun `recursos de widgets y cadenas sin deuda de lint`() {
        val strings = rootFile("app/src/main/res/values/strings.xml").readText()
        val stringsEn = rootFile("app/src/main/res/values-en/strings.xml").readText()
        listOf("widget_label", "widget_no_playback", "widget_app_title", "widget_favorite", "widget_play_pause")
            .forEach { key ->
                assertTrue("Falta string $key en values", strings.contains("name=\"$key\""))
                assertTrue("Falta traducción de $key en values-en", stringsEn.contains("name=\"$key\""))
            }
        assertTrue(strings.contains("formatted=\"false\">Pantalla negra pura con 0% gasto"))
        assertTrue(strings.contains("Buscar canciones, artistas, álbumes…"))
        listOf("action_pause", "tab_folders", "tab_artists", "unknown_artist", "grant_permission")
            .forEach { key -> assertFalse("String sin uso aún presente: $key", strings.contains("name=\"$key\"")) }

        listOf(
            "app/src/main/res/layout/widget_dave_compact.xml",
            "app/src/main/res/layout/widget_dave_square.xml",
        ).forEach { rel ->
            val layout = rootFile(rel).readText()
            listOf(
                "android:text=\"DAVE PLAYER\"",
                "android:text=\"Sin reproducción\"",
                "android:contentDescription=\"Favorito\"",
                "android:textSize=\"8sp\"",
                "android:textSize=\"9sp\"",
                "android:textSize=\"10sp\"",
            ).forEach { token ->
                assertFalse("$rel mantiene deuda de recursos: $token", layout.contains(token))
            }
            assertTrue("$rel debe usar @string/widget_label", layout.contains("@string/widget_label"))
            assertTrue("$rel debe usar @string/widget_favorite", layout.contains("@string/widget_favorite"))
        }
        assertFalse(
            "Los drawables de launcher sin uso deben haberse eliminado",
            rootFile("app/src/main/res/drawable/ic_launcher_background.xml").exists(),
        )
    }

    @Test
    fun `ci verifica presupuesto de calidad y ejecuta tests release en main`() {
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        val release = rootFile(".github/workflows/release.yml").readText()
        val gradle = rootFile("app/build.gradle.kts").readText()
        val script = rootFile("scripts/check-quality-budgets.py").readText()

        assertTrue(
            "main debe ejecutar tests debug y release",
            buildApk.contains("testDebugUnitTest testReleaseUnitTest assembleDebug"),
        )
        assertTrue(buildApk.contains("python3 scripts/check-quality-budgets.py --show"))
        assertTrue(release.contains("python3 scripts/check-quality-budgets.py --show"))
        assertTrue(gradle.contains("disable += setOf(\"GradleDependency\")"))

        listOf(
            "load_lint",
            "load_ktlint",
            "load_detekt",
            "forbiddenLintIds",
            "quality-budgets.json",
            "Presupuesto de calidad incumplido",
        ).forEach { token ->
            assertTrue("Falta token en el script de presupuesto: $token", script.contains(token))
        }
    }
}
