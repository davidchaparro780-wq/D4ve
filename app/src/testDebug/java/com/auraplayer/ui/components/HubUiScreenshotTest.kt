package com.auraplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.auraplayer.R
import com.auraplayer.data.model.MediaModel
import com.auraplayer.ui.deathnote.DeathNoteColors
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
 * Pruebas UI reales del Hub con Robolectric + Compose.
 * Verifican clics, pulsación larga, semántica de TalkBack, objetivos táctiles,
 * escala de fuente y generan capturas PNG en app/build/reports/hub-ui/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi", application = android.app.Application::class)
class HubUiScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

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
        assertTrue("Captura demasiado pequeña: ${out.absolutePath}", bitmap.width > 100 && bitmap.height > 80)
        ScreenshotGolden.assertMatches(name, bitmap)
    }

    private fun tool(
        id: String,
        title: String,
        subtitle: String,
        category: String,
        active: Boolean = false,
        onClick: () -> Unit = {}
    ) = HubToolItem(
        id = id,
        title = title,
        subtitle = subtitle,
        icon = Icons.Default.MusicNote,
        category = category,
        isActive = active,
        onClick = onClick
    )

    @Test
    fun hub_tool_card_click_semantics_and_screenshot() {
        var clicks = 0
        var longClicks = 0
        val item = tool(
            id = "tiktok",
            title = "TikTok Downloader",
            subtitle = "Audio y video sin marcas de agua",
            category = "DESCARGAS",
            active = true
        )
        compose.setContent {
            Box(
                modifier = Modifier
                    .width(360.dp)
                    .height(220.dp)
                    .background(DeathNoteColors.Void)
                    .padding(12.dp)
            ) {
                HubToolCard(
                    tool = item,
                    isPinned = true,
                    onItemClick = { clicks++ },
                    onItemLongClick = { longClicks++ }
                )
            }
        }

        val cardDesc = context.getString(
            R.string.hub_a11y_tool,
            item.title,
            item.subtitle
        )
        val activeLabel = context.getString(R.string.hub_a11y_active)
        val pinnedLabel = context.getString(R.string.hub_a11y_pinned)
        val node = compose.onNodeWithContentDescription(cardDesc)
        node.assertIsDisplayed()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$activeLabel // $pinnedLabel"))

        val density = compose.density.density
        val bounds = node.fetchSemanticsNode().boundsInRoot
        assertTrue("Altura mínima de tarjeta: ${bounds.height / density}dp", bounds.height >= 112f * density - 1f)

        node.performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)

        node.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(1, longClicks)

        capture("hub_tool_card")
    }

    @Test
    fun hub_quick_chip_long_press_and_screenshot() {
        var clicks = 0
        var longClicks = 0
        val item = tool(
            id = "flashlight",
            title = "Linterna",
            subtitle = "Luz instantánea",
            category = "UTILIDADES",
            active = true
        ).copy(icon = Icons.Default.FlashlightOn)

        compose.setContent {
            Box(
                modifier = Modifier
                    .width(360.dp)
                    .height(160.dp)
                    .background(DeathNoteColors.Void)
                    .padding(12.dp)
            ) {
                Column {
                    HubSectionLabel(
                        text = "ACCESOS RÁPIDOS",
                        accent = DeathNoteColors.ColdTeal
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    HubQuickToolChip(
                        tool = item,
                        onClick = { clicks++ },
                        onLongClick = { longClicks++ }
                    )
                }
            }
        }

        val node = compose.onNodeWithText("Linterna")
        node.assertIsDisplayed()
            .assertHasClickAction()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    context.getString(R.string.hub_a11y_active)
                )
            )
        val density = compose.density.density
        val bounds = node.fetchSemanticsNode().boundsInRoot
        assertTrue("Altura mínima de chip: ${bounds.height / density}dp", bounds.height >= 48f * density - 1f)

        node.performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)

        node.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(1, longClicks)

        capture("hub_quick_chip")
    }

    @Test
    fun daily_card_font_scale_and_screenshot() {
        var plays = 0
        val song = MediaModel(
            id = 7L,
            title = "Luna Llena",
            artist = "Aura Test",
            album = "Noche HUD",
            duration = 240_000L,
            uri = Uri.parse("test://luna-llena")
        )
        val playDesc = context.getString(R.string.hub_play_daily_cd, song.title)

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = base.density, fontScale = 1.3f)
            ) {
                Box(
                    modifier = Modifier
                        .width(360.dp)
                        .height(190.dp)
                        .background(DeathNoteColors.Void)
                        .padding(12.dp)
                ) {
                    DailyArcaneCard(
                        song = song,
                        label = "CARTA DEL DÍA // 98%",
                        subtitle = "Aura Test // Luna Llena",
                        rune = "⬡",
                        reducedMotion = true,
                        playDescription = playDesc,
                        onPlay = { plays++ }
                    )
                }
            }
        }

        val node = compose.onNodeWithContentDescription(playDesc)
        node.assertIsDisplayed().assertHasClickAction()
        node.performClick()
        compose.waitForIdle()
        assertEquals(1, plays)
        compose.onNodeWithText("Luna Llena").assertIsDisplayed()

        capture("hub_daily_card_font_scale_130")
    }
}
