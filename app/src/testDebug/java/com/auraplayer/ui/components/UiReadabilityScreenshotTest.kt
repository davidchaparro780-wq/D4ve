package com.auraplayer.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.theme.AuraTheme
import com.auraplayer.ui.theme.CursedNotebookColors
import com.auraplayer.ui.theme.UiTextScale
import com.auraplayer.ui.theme.UiTextScaleLogic
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Capturas reales de legibilidad con Robolectric + Compose.
 * Guardan PNG en app/build/reports/hub-ui/ para revisar los tres niveles de
 * texto (Normal, Grande y Extra grande) y el Hub en pantalla estrecha.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi", application = android.app.Application::class)
class UiReadabilityScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        assertTrue("Vista sin medir: ${view.width}x${view.height}", view.width > 0 && view.height > 0)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val reportDir = if (cwd.name == "app") {
            File(cwd, "build/reports/hub-ui")
        } else {
            File(cwd, "app/build/reports/hub-ui")
        }
        reportDir.mkdirs()
        val out = File(reportDir, "$name.png")
        FileOutputStream(out).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        assertTrue("Captura vacía: ${out.absolutePath}", out.length() > 512L)
        assertTrue(
            "Captura demasiado pequeña: ${out.absolutePath}",
            bitmap.width > 100 && bitmap.height > 80
        )
    }

    @Test
    fun text_scale_settings_card_clicks_and_preview_screenshots() {
        var selected by mutableStateOf(UiTextScale.NORMAL)
        val clicks = mutableListOf<UiTextScale>()

        compose.setContent {
            val base = LocalDensity.current
            val scaledFont = UiTextScaleLogic.effectiveFontScale(1f, selected)
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, scaledFont)
            ) {
                AuraTheme(accent = "MYSTIC_OBSIDIAN") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CursedNotebookColors.Void)
                            .padding(12.dp)
                    ) {
                        Box(modifier = Modifier.width(360.dp)) {
                            TextScaleSettingsCard(
                                selectedScale = selected,
                                onScaleSelected = { option ->
                                    clicks += option
                                    selected = option
                                }
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("VISTA PREVIA").assertIsDisplayed()
        compose.onNodeWithText("SYS://TEXTO LEGIBLE // 100 %").assertIsDisplayed()
        capture("settings_text_scale_normal")

        val density = compose.density.density
        UiTextScale.entries.forEach { option ->
            val node = compose.onNodeWithContentDescription("${option.label}: ${option.description}")
            node.assertIsDisplayed().assertHasClickAction()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Opción ${option.label} demasiado baja: ${bounds.height / density} dp",
                bounds.height >= 48f * density - 1f
            )
            node.performClick()
            compose.waitForIdle()
            assertEquals(option, selected)
            compose.onNodeWithText("SYS://TEXTO LEGIBLE // ${option.percentLabel}").assertIsDisplayed()
            capture("settings_text_scale_${option.key}")
        }

        assertEquals(UiTextScale.entries.toList(), clicks)
    }

    @Test
    fun hub_components_xlarge_on_narrow_screen_screenshot() {
        val item = HubToolItem(
            id = "tiktok",
            title = "TikTok Downloader",
            subtitle = "Audio y video sin marcas de agua",
            icon = Icons.Default.MusicNote,
            category = "DESCARGAS",
            isActive = true,
            onClick = {}
        )
        val quickItem = HubToolItem(
            id = "flashlight",
            title = "Linterna",
            subtitle = "Luz instantánea",
            icon = Icons.Default.MusicNote,
            category = "UTILIDADES",
            isActive = true,
            onClick = {}
        )

        compose.setContent {
            val base = LocalDensity.current
            val scaledFont = UiTextScaleLogic.effectiveFontScale(1f, UiTextScale.XLARGE)
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, scaledFont)
            ) {
                AuraTheme(accent = "MYSTIC_OBSIDIAN") {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .height(360.dp)
                            .background(DeathNoteColors.Void)
                            .padding(12.dp)
                    ) {
                        Column {
                            HubSectionLabel(
                                text = "DESCARGAS",
                                accent = DeathNoteColors.ColdTeal
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            HubQuickToolChip(
                                tool = quickItem,
                                onClick = {},
                                onLongClick = {}
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            HubToolCard(
                                tool = item,
                                isPinned = true,
                                onItemClick = {},
                                onItemLongClick = {}
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("Linterna").assertIsDisplayed()
        compose.onNodeWithText("TikTok Downloader").assertIsDisplayed()
        compose.onNodeWithText("Audio y video sin marcas de agua").assertIsDisplayed()
        capture("readability_hub_xlarge_320dp")
    }
}
