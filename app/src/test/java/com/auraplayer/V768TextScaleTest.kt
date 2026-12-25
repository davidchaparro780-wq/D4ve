package com.auraplayer

import com.auraplayer.ui.theme.UiTextScale
import com.auraplayer.ui.theme.UiTextScaleLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.13: escala de texto Normal / Grande / Extra grande y objetivos táctiles en letras. */
class V768TextScaleTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainSource(rel: String): String =
        File(baseDir(), "app/src/main/java/$rel").readText()

    private fun testDebugSource(rel: String): String =
        File(baseDir(), "app/src/testDebug/java/$rel").readText()

    @Test
    fun `escala de texto respeta el sistema y aplica topes por nivel`() {
        assertEquals(UiTextScale.NORMAL, UiTextScale.fromKey(null))
        assertEquals(UiTextScale.NORMAL, UiTextScale.fromKey("desconocido"))
        assertEquals(UiTextScale.LARGE, UiTextScale.fromKey("LARGE"))
        assertEquals(UiTextScale.XLARGE, UiTextScale.fromKey("xlarge"))

        assertEquals(1.0f, UiTextScaleLogic.effectiveFontScale(1.0f, UiTextScale.NORMAL), 0.0001f)
        assertEquals(1.35f, UiTextScaleLogic.effectiveFontScale(1.35f, UiTextScale.NORMAL), 0.0001f)

        assertEquals(1.2f, UiTextScaleLogic.effectiveFontScale(1.0f, UiTextScale.LARGE), 0.0001f)
        assertEquals(1.6f, UiTextScaleLogic.effectiveFontScale(1.4f, UiTextScale.LARGE), 0.0001f)

        assertEquals(1.4f, UiTextScaleLogic.effectiveFontScale(1.0f, UiTextScale.XLARGE), 0.0001f)
        assertEquals(1.8f, UiTextScaleLogic.effectiveFontScale(1.3f, UiTextScale.XLARGE), 0.0001f)
        assertEquals(1.8f, UiTextScaleLogic.effectiveFontScale(2.0f, UiTextScale.XLARGE), 0.0001f)

        assertEquals("100 %", UiTextScale.NORMAL.percentLabel)
        assertEquals("120 %", UiTextScale.LARGE.percentLabel)
        assertEquals("140 %", UiTextScale.XLARGE.percentLabel)
    }

    @Test
    fun `ajustes persisten la escala y migran el interruptor anterior`() {
        val manager = mainSource("com/auraplayer/data/repository/SettingsManager.kt")
        listOf(
            "var textScale by mutableStateOf(readTextScale())",
            "KEY_TEXT_SCALE = \"ui_text_scale\"",
            "prefs.getString(KEY_TEXT_SCALE, null)",
            "prefs.getBoolean(KEY_LARGE_TEXT, false)",
            "fun updateTextScale(scale: UiTextScale)",
            "prefs.edit()\n            .putString(KEY_TEXT_SCALE, scale.key)\n            .putBoolean(KEY_LARGE_TEXT, scale != UiTextScale.NORMAL)",
            "val largeTextEnabled: Boolean\n        get() = textScale != UiTextScale.NORMAL"
        ).forEach { token ->
            assertTrue("Falta token de migración en SettingsManager: $token", manager.contains(token))
        }

        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertTrue(main.contains("settingsManager.textScale"))
        assertTrue(main.contains("UiTextScaleLogic.effectiveFontScale("))
        assertFalse(main.contains("baseDensity.fontScale * 1.2f"))

        val screen = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        assertTrue(screen.contains("TextScaleSettingsCard("))
        assertTrue(screen.contains("settings.updateTextScale(scale)"))
        assertTrue(screen.contains("selectedScale = settings.textScale"))
        assertFalse(screen.contains("Texto grande (accesibilidad)"))

        val card = mainSource("com/auraplayer/ui/components/TextScaleSettingsCard.kt")
        listOf(
            "\"Tamaño de letra\"",
            "\"VISTA PREVIA\"",
            "UiTextScale.entries.forEach",
            "Role.RadioButton",
            "contentDescription = \"\${option.label}: \${option.description}\"",
            "heightIn(min = 64.dp)"
        ).forEach { token ->
            assertTrue("Falta token en la tarjeta de escala: $token", card.contains(token))
        }
    }

    @Test
    fun `controles de letra amplian su zona tactil`() {
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        assertTrue(
            "Los cinco controles de letra deben medir al menos 48 dp",
            Regex("""modifier = Modifier\.size\(48\.dp\)""").findAll(player).count() >= 5
        )
        // 7.6.19: los controles de tamaño se limitan por pista entre 1,0x y 1,6x.
        assertTrue(player.contains("LyricsOffsetLogic.normalizeFontSize(rawSize)"))
        assertTrue(player.contains("LyricsOffsetLogic.adjustFontSize(lyricsFontSize"))
    }

    @Test
    fun `capturas de legibilidad cubren los tres niveles de texto`() {
        val visual = testDebugSource("com/auraplayer/ui/components/UiReadabilityScreenshotTest.kt")
        listOf(
            "settings_text_scale_\${option.key}",
            "readability_hub_xlarge_320dp",
            "app/build/reports/hub-ui",
            "UiTextScale.entries.forEach"
        ).forEach { token ->
            assertTrue("Falta cobertura visual: $token", visual.contains(token))
        }
    }
}
