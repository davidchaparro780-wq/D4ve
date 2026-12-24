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
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.theme.AuraTheme
import com.auraplayer.ui.theme.UiTextScale
import com.auraplayer.ui.theme.UiTextScaleLogic
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi", application = android.app.Application::class)
class HudPrimitivesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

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

    private fun TextLayoutResult.isCut(): Boolean {
        if (multiParagraph.didExceedMaxLines) return true
        if (size.height + 0.5f < multiParagraph.height) return true
        for (line in 0 until lineCount) {
            if (isLineEllipsized(line)) return true
        }
        return false
    }

    private fun assertNoTextOverflow() {
        val nodes = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        val results = mutableListOf<TextLayoutResult>()
        nodes.forEach { node ->
            results.clear()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            results.forEach { layout ->
                assertFalse(
                    "Texto cortado: '${layout.layoutInput.text}' size=${layout.size} mp=${layout.multiParagraph.width}x${layout.multiParagraph.height} constraints=${layout.layoutInput.constraints} lines=${layout.lineCount} maxLines=${layout.layoutInput.maxLines}",
                    layout.isCut()
                )
            }
        }
    }

    @Test
    fun hud_primitives_chip_panel_and_header_semantics_screenshot() {
        var selected by mutableStateOf(true)
        var actions = 0

        compose.setContent {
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
                            .padding(8.dp)
                    ) {
                        Column(modifier = Modifier.width(288.dp)) {
                            HudScreenHeader(
                                title = "BIBLIOTECA OFFLINE",
                                subtitle = "SYS://LOCAL-STORAGE // 12 PISTAS LOCALES"
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            HudPanel {
                                Text(
                                    text = "PANEL HUD COMPARTIDO",
                                    color = DeathNoteColors.Highlight,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                HudChip(
                                    label = "Aura Test",
                                    selected = selected,
                                    onClick = { selected = !selected },
                                    icon = Icons.Default.Person,
                                    contentDescription = "Artista Aura Test, 4 canciones"
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                HudActionButton(
                                    label = "Importar música",
                                    onClick = { actions++ },
                                    filled = true
                                )
                            }
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("BIBLIOTECA OFFLINE").assertIsDisplayed()
        compose.onNodeWithText("PANEL HUD COMPARTIDO").assertIsDisplayed()
        val chip = compose.onNodeWithText("AURA TEST")
        chip.assertIsDisplayed().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Seleccionado"))
        val density = compose.density.density
        val chipBounds = chip.fetchSemanticsNode().boundsInRoot
        assertTrue("Chip menor de 48 dp: ${chipBounds.height / density}", chipBounds.height >= 48f * density - 1f)
        chip.performClick()
        compose.waitForIdle()
        assertFalse(selected)
        chip.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "No seleccionado"))

        val action = compose.onNodeWithText("IMPORTAR MÚSICA")
        action.assertIsDisplayed().assertHasClickAction()
        val actionBounds = action.fetchSemanticsNode().boundsInRoot
        assertTrue("Botón menor de 48 dp: ${actionBounds.height / density}", actionBounds.height >= 48f * density - 1f)
        action.performClick()
        compose.waitForIdle()
        assertEquals(1, actions)
        assertNoTextOverflow()
        capture("readability_hud_primitives_320dp_xlarge")
    }

    @Test
    fun hud_empty_state_actions_and_live_region_screenshot() {
        var primary = 0
        var secondary = 0

        compose.setContent {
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
                            .padding(8.dp)
                    ) {
                        Box(modifier = Modifier.width(288.dp)) {
                            HudEmptyState(
                                title = "Sin canciones con estos filtros",
                                message = "Ninguna pista coincide con el artista y el álbum seleccionados. Prueba otra combinación.",
                                icon = Icons.Default.FilterAlt,
                                actionLabel = "Limpiar filtros",
                                onAction = { primary++ },
                                secondaryLabel = "Importar música",
                                onSecondaryAction = { secondary++ }
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("Sin canciones con estos filtros").assertIsDisplayed()
        val density = compose.density.density
        val primaryNode = compose.onNodeWithText("LIMPIAR FILTROS")
        primaryNode.assertIsDisplayed().assertHasClickAction()
        assertTrue(
            "Acción principal menor de 48 dp",
            primaryNode.fetchSemanticsNode().boundsInRoot.height >= 48f * density - 1f
        )
        primaryNode.performClick()
        compose.waitForIdle()
        assertEquals(1, primary)

        val secondaryNode = compose.onNodeWithText("IMPORTAR MÚSICA")
        secondaryNode.assertIsDisplayed().assertHasClickAction()
        assertTrue(
            "Acción secundaria menor de 48 dp",
            secondaryNode.fetchSemanticsNode().boundsInRoot.height >= 48f * density - 1f
        )
        secondaryNode.performClick()
        compose.waitForIdle()
        assertEquals(1, secondary)
        assertNoTextOverflow()
        capture("readability_hud_empty_state_320dp_xlarge")
    }

    @Test
    fun hud_notice_actions_and_live_region_screenshot() {
        var retry = 0
        var search = 0

        compose.setContent {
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
                            .padding(8.dp)
                    ) {
                        Box(modifier = Modifier.width(288.dp)) {
                            HudNotice(
                                title = "LETRAS NO DISPONIBLES",
                                message = "No se encontraron letras en vivo para esta pista.",
                                icon = Icons.Default.Person,
                                accent = DeathNoteColors.Highlight,
                                actionLabel = "Reintentar búsqueda",
                                onAction = { retry++ },
                                secondaryLabel = "Buscar letra",
                                onSecondaryAction = { search++ }
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("LETRAS NO DISPONIBLES").assertIsDisplayed()
        compose.onNodeWithText("No se encontraron letras en vivo para esta pista.").assertIsDisplayed()
        val density = compose.density.density
        val retryNode = compose.onNodeWithText("REINTENTAR BÚSQUEDA")
        retryNode.assertIsDisplayed().assertHasClickAction()
        assertTrue(
            "Acción principal de HudNotice menor de 48 dp",
            retryNode.fetchSemanticsNode().boundsInRoot.height >= 48f * density - 1f
        )
        retryNode.performClick()
        compose.waitForIdle()
        assertEquals(1, retry)

        val searchNode = compose.onNodeWithText("BUSCAR LETRA")
        searchNode.assertIsDisplayed().assertHasClickAction()
        assertTrue(
            "Acción secundaria de HudNotice menor de 48 dp",
            searchNode.fetchSemanticsNode().boundsInRoot.height >= 48f * density - 1f
        )
        searchNode.performClick()
        compose.waitForIdle()
        assertEquals(1, search)
        assertNoTextOverflow()
        capture("readability_hud_notice_320dp_xlarge")
    }
}
