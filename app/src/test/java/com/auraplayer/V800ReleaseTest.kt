package com.auraplayer

import com.auraplayer.data.repository.isSafeUpdateDownloadUrl
import com.auraplayer.data.repository.isTrustedUpdateHost
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Regresiones de la release 8.0.0: hotfix, SDK 36, actualizador, CI, calidad y documentación. */
class V800ReleaseTest {
    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun rootFile(rel: String): File = File(baseDir(), rel)

    private fun mainSource(rel: String): String = File(baseDir(), "app/src/main/java/$rel").readText()

    private fun versionAtLeast(
        actual: String,
        minimum: String,
    ): Boolean {
        val a = actual.split(".").map { it.toIntOrNull() ?: 0 }
        val b = minimum.split(".").map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return true
    }

    @Test
    fun `novedades y version 8_0_1 configuradas`() {
        val gradle = rootFile("app/build.gradle.kts").readText()
        val version = TestVersion.parse(gradle)
        assertTrue("El versionCode debe avanzar a 312", version.code >= 312)
        assertTrue("La versión debe ser 8.0.1 o superior", versionAtLeast(version.name, "8.0.1"))
        assertTrue("La comparación de versiones debe soportar 10.x", versionAtLeast("10.0.0", "8.0.1"))
        assertFalse("La comparación de versiones no debe aceptar 7.9.9", versionAtLeast("7.9.9", "8.0.1"))

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Actualizador más estricto\" to",
            "\"Compilación Gradle verificada\" to",
            "\"Reglas de cuentas endurecidas\" to",
            "\"Cuentas compatibles con reglas antiguas\" to",
            "\"CI y pruebas de regresión\" to",
        ).forEach { token ->
            assertTrue("Falta novedad 8.0.1: $token", enhancements.contains(token))
        }
        listOf(
            "\"Inhabilitar cuentas corregido\" to",
            "\"Android 16 y SDK 36\" to",
            "\"Actualizador más seguro\" to",
            "\"CI en pull requests\" to",
            "\"Documentación y operación\" to",
            "\"Calidad enfocada\" to",
        ).forEach { token ->
            assertTrue("Falta novedad 8.0.0: $token", enhancements.contains(token))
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
        val changelog = payload.getString("changelog")
        assertTrue(
            "El changelog curado debe empezar por v${version.name}:",
            changelog.startsWith("v${version.name}:"),
        )
        assertFalse("El changelog no debe contener '\\n' literales", changelog.contains("\\n"))
        assertTrue("El changelog debe tener saltos de línea reales", changelog.contains("\n"))
    }

    @Test
    fun `sdk 36 agp gradle y checksum del wrapper`() {
        val appGradle = rootFile("app/build.gradle.kts").readText()
        assertTrue(appGradle.contains("compileSdk = 36"))
        assertTrue(appGradle.contains("targetSdk = 36"))
        val benchmark = rootFile("benchmark/build.gradle.kts").readText()
        assertTrue("El módulo benchmark debe usar compileSdk 36", benchmark.contains("compileSdk = 36"))
        assertTrue("El módulo benchmark debe usar targetSdk 36", benchmark.contains("targetSdk = 36"))

        val catalog = rootFile("gradle/libs.versions.toml").readText()
        assertTrue(catalog.contains("agp = \"8.13.2\""))
        val wrapperProps = rootFile("gradle/wrapper/gradle-wrapper.properties").readText()
        assertTrue(wrapperProps.contains("gradle-8.13-bin.zip"))
        assertTrue(
            "Falta distributionSha256Sum en gradle-wrapper.properties",
            Regex("distributionSha256Sum=[0-9a-f]{64}").containsMatchIn(wrapperProps),
        )
        val gradlew = rootFile("gradlew").readText()
        assertTrue(gradlew.contains("20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78"))
        assertTrue(gradlew.contains("sha256sum -c"))
        assertFalse("gradlew no debe usar un Gradle del sistema", gradlew.contains("command -v gradle"))
        assertTrue(
            "gradlew debe verificar el zip antes de extraer",
            gradlew.contains("Verificación explícita antes de extraer"),
        )
        assertTrue("gradlew debe extraer limpio el Gradle verificado", gradlew.contains("rm -rf \"\$GRADLE_HOME\""))
    }

    @Test
    fun `actualizador solo acepta https en hosts oficiales del proyecto`() {
        assertTrue(
            isSafeUpdateDownloadUrl(
                "https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-release.apk",
            ),
        )
        assertTrue(isTrustedUpdateHost("https://objects.githubusercontent.com/github-production-release-asset/1"))
        assertTrue(isTrustedUpdateHost("https://davidchaparro780-wq.github.io/D4ve/version.json"))
        assertFalse(
            isSafeUpdateDownloadUrl(
                "http://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-release.apk",
            ),
        )
        assertFalse(isSafeUpdateDownloadUrl("https://evil.example/app-release.apk"))
        assertFalse(isSafeUpdateDownloadUrl("https://github.com.evil.example/app-release.apk"))
        assertFalse(
            isSafeUpdateDownloadUrl(
                "https://github.com/davidchaparro780-wq/D4ve/releases/download/v8.0.0/app-debug.apk",
            ),
        )
        assertFalse(isTrustedUpdateHost("https://user@github.com/x"))
        assertFalse(isTrustedUpdateHost("https://github.com:8443/x"))
        assertFalse(isTrustedUpdateHost(""))
        assertFalse(isTrustedUpdateHost("no-es-url"))
    }

    @Test
    fun `workflows validan pull requests cachean robolectric y publican notas curadas`() {
        val pr = rootFile(".github/workflows/pr-check.yml").readText()
        listOf(
            "pull_request:",
            "lintDebug ktlintCheck detekt",
            "check-quality-budgets.py",
            "testDebugUnitTest testReleaseUnitTest",
            "assembleRelease bundleRelease",
            "prefetch-robolectric.sh",
            "actions/cache@v6",
            "contents: read",
        ).forEach { token ->
            assertTrue("Falta '$token' en pr-check.yml", pr.contains(token))
        }
        listOf("build-apk.yml", "release.yml", "build-release-apk.yml").forEach { name ->
            val workflow = rootFile(".github/workflows/$name").readText()
            assertTrue("$name debe cachear Robolectric", workflow.contains("actions/cache@v6"))
            assertTrue("$name debe predescargar Robolectric", workflow.contains("scripts/prefetch-robolectric.sh"))
        }
        val buildApk = rootFile(".github/workflows/build-apk.yml").readText()
        assertTrue("build-apk debe usar permisos mínimos", buildApk.contains("contents: read"))
        assertFalse("build-apk no debe pedir contents: write", buildApk.contains("contents: write"))
        val release = rootFile(".github/workflows/release.yml").readText()
        assertTrue(release.contains("gh release edit"))
        assertTrue(release.contains("changelog curado"))
        assertTrue("release.yml debe normalizar saltos de línea", release.contains("""replace("\\n", "\n")"""))
        assertTrue("release.yml debe validar el tag contra main", release.contains(":app/build.gradle.kts"))
        assertTrue(release.contains("ref: main"))
        val dependabot = rootFile(".github/dependabot.yml").readText()
        assertTrue(dependabot.contains("groups:"))
        assertTrue(dependabot.contains("version-update:semver-major"))
        val prefetch = rootFile("scripts/prefetch-robolectric.sh").readText()
        assertTrue(prefetch.contains("sha512sum"))
    }

    @Test
    fun `firestore rules v7_4_0 y red documentadas`() {
        val rules = rootFile("firestore.rules").readText()
        assertTrue(rules.contains("v7.4.0"))
        assertTrue(rules.contains("account_locks"))
        assertTrue(rules.contains("creator_audit"))
        assertTrue(
            "account_locks no debe permitir auto-bloqueo del Creador",
            rules.contains("request.auth.uid != uid"),
        )
        assertTrue(
            "account_locks debe exigir disabledBy igual al Creador autenticado",
            rules.contains("request.resource.data.get('disabledBy', '') == request.auth.uid"),
        )
        assertTrue(
            "account_locks debe exigir un motivo de al menos 3 caracteres",
            rules.contains("request.resource.data.get('disabledReason', '').size() >= 3"),
        )

        val network = rootFile("app/src/main/res/xml/network_security_config.xml").readText()
        val doc =
            DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(rootFile("app/src/main/res/xml/network_security_config.xml"))
        val base = doc.getElementsByTagName("base-config").item(0) as Element
        assertEquals("true", base.getAttribute("cleartextTrafficPermitted"))
        val trustAnchors = base.getElementsByTagName("certificates")
        assertTrue(
            "La política base debe confiar solo en anclas del sistema",
            (0 until trustAnchors.length).any { (trustAnchors.item(it) as Element).getAttribute("src") == "system" } &&
                (0 until trustAnchors.length).none { (trustAnchors.item(it) as Element).getAttribute("src") != "system" },
        )
        val domainConfigs = doc.getElementsByTagName("domain-config")
        var forcedHttps = 0
        for (index in 0 until domainConfigs.length) {
            val config = domainConfigs.item(index) as Element
            if (config.getAttribute("cleartextTrafficPermitted") == "false") forcedHttps++
        }
        assertTrue("Debe haber dominios críticos forzados a HTTPS", forcedHttps >= 1)
        listOf(
            "googleapis.com",
            "github.com",
            "youtube.com",
            "radio-browser.info",
            "archive.org",
        ).forEach { domain ->
            assertTrue("Dominio forzado a HTTPS ausente: $domain", network.contains(">$domain<"))
        }

        val firebase = rootFile("FIREBASE_SETUP.md").readText()
        assertTrue(firebase.contains("v7.4.0"))
        assertTrue(firebase.contains("account_locks"))
        assertTrue(firebase.contains("degradado"))
    }

    @Test
    fun `documentacion operativa y script adb sin borrado`() {
        val readme = rootFile("README.md").readText()
        val version = TestVersion.parse(rootFile("app/build.gradle.kts").readText())
        assertTrue("README debe anunciar ${version.name}", readme.contains(version.name))
        assertFalse("README no debe conservar el badge 4.9.x", readme.contains("4.9.x"))
        assertTrue(readme.contains("docs/ARCHITECTURE.md"))
        listOf(
            "docs/ARCHITECTURE.md",
            "docs/RELEASE_CHECKLIST.md",
            "docs/QA_MATRIX.md",
            "docs/archive/ANALYSIS-v6.5.0.md",
            ".github/pull_request_template.md",
            ".github/ISSUE_TEMPLATE/bug_report.md",
        ).forEach { rel ->
            assertTrue("Falta documentación: $rel", rootFile(rel).exists())
        }
        val adb = rootFile("scripts/adb-smoke-test.sh").readText()
        assertTrue(adb.contains("install -r"))
        assertFalse("El smoke test nunca debe hacer pm clear", adb.contains("shell pm clear"))
        assertFalse("El smoke test nunca debe desinstalar", adb.contains("uninstall"))
    }
}
