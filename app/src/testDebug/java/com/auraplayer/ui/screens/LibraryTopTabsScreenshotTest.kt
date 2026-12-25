package com.auraplayer.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.auraplayer.ui.components.ScreenshotGolden
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.theme.AuraTheme
import com.auraplayer.ui.theme.UiTextScale
import com.auraplayer.ui.theme.UiTextScaleLogic
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Golden 7.6.18: pestañas de biblioteca HUD en 320 dp con texto extra grande, sin recortes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h900dp-xhdpi", application = android.app.Application::class)
class LibraryTopTabsScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val tabs = listOf("Canciones", "Álbumes", "Playlists", "Favoritos")

    private fun capture(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        assertTrue("Vista sin medir: ${view.width}x${view.height}", view.width > 0 && view.height > 0)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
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
        ScreenshotGolden.assertMatches(name, bitmap)
    }

    @Test
    fun library_top_tabs_hud_fit_320dp_xlarge_screenshot() {
        compose.setContent {
            var selectedTab by remember { mutableIntStateOf(0) }
            val base = LocalDensity.current
            val fontScale = UiTextScaleLogic.effectiveFontScale(2.0f, UiTextScale.XLARGE)
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale)
            ) {
                AuraTheme(accent = "MYSTIC_OBSIDIAN") {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DeathNoteColors.Void)
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
                            LibraryTopTabs(
                                tabs = tabs,
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()

        // Las cuatro pestañas se ven completas dentro de los 320 dp, sin recorte horizontal.
        val rootWidth = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        listOf("CANCIONES", "ÁLBUMES", "PLAYLISTS", "FAVORITOS").forEach { label ->
            val node = compose.onNodeWithText(label)
            node.assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$label se sale por la izquierda: $bounds", bounds.left >= 0f)
            assertTrue("$label se recorta a la derecha ($rootWidth): $bounds", bounds.right <= rootWidth + 0.5f)
            assertTrue("$label sin ancho visible: $bounds", bounds.width > 0f)
        }
        compose.onNodeWithText("CANCIONES").assertIsSelected()
        compose.onNodeWithText("ÁLBUMES").assertIsNotSelected()

        capture("readability_library_tabs_320dp_xlarge")

        // Estado de pestaña: al pulsar ÁLBUMES cambia la selección semántica.
        compose.onNodeWithText("ÁLBUMES").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ÁLBUMES").assertIsSelected()
        compose.onNodeWithText("CANCIONES").assertIsNotSelected()
    }
}
