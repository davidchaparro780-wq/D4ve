package com.auraplayer.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.auraplayer.ui.components.ScreenshotGolden
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.theme.AuraTheme
import com.auraplayer.ui.theme.UiTextScale
import com.auraplayer.ui.theme.UiTextScaleLogic
import com.auraplayer.util.LibraryFacetFilters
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
 * Golden 7.6.19: menú compacto de filtros HUD en 320 dp con texto extra grande
 * y filtros activos, incluidos los accesos a Carpetas y Artistas.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h900dp-xhdpi", application = android.app.Application::class)
class LibraryFilterSheetScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val artistOptions = listOf(
        LibraryFacetFilters.FacetOption(value = "aura test", label = "Aura Test", count = 3),
        LibraryFacetFilters.FacetOption(value = "luna", label = "Luna", count = 1)
    )
    private val albumOptions = listOf(
        LibraryFacetFilters.FacetOption(value = "noche hud", label = "Noche HUD", count = 3),
        LibraryFacetFilters.FacetOption(value = "dia hud", label = "Día HUD", count = 1)
    )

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
    fun library_filter_sheet_hud_fit_320dp_xlarge_screenshot() {
        var selectedQuick = 4
        var selectedArtist: String? = "aura test"
        var selectedAlbum: String? = "noche hud"
        var openFolders = 0
        var openArtists = 0
        var cleared = 0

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
                            .background(DeathNoteColors.Panel)
                    ) {
                        LibraryFilterSheetContent(
                            selectedFilterIndex = selectedQuick,
                            onSelectFilter = { selectedQuick = it },
                            artistOptions = artistOptions,
                            albumOptions = albumOptions,
                            selectedArtist = selectedArtist,
                            selectedAlbum = selectedAlbum,
                            onToggleArtist = { value ->
                                selectedArtist = if (selectedArtist == value) null else value
                            },
                            onToggleAlbum = { value ->
                                selectedAlbum = if (selectedAlbum == value) null else value
                            },
                            onClear = {
                                cleared++
                                selectedQuick = 0
                                selectedArtist = null
                                selectedAlbum = null
                            },
                            onOpenFolders = { openFolders++ },
                            onOpenArtists = { openArtists++ },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        compose.waitForIdle()

        val rootWidth = compose.onNodeWithContentDescription("Filtro Todas").fetchSemanticsNode().boundsInRoot.width
        assertTrue("El chip de filtro no debe superar los 320 dp: $rootWidth", rootWidth in 1f..320f)
        compose.onNodeWithText("FILTROS DE BIBLIOTECA").assertIsDisplayed()
        compose.onNodeWithText("Se aplican solo a la pestaña Canciones.").assertIsDisplayed()
        compose.onNodeWithText("CARPETAS").assertIsDisplayed()
        compose.onNodeWithText("ARTISTAS").assertIsDisplayed()

        capture("readability_library_filter_sheet_320dp_xlarge")

        compose.onNodeWithText("CARPETAS").performClick()
        compose.onNodeWithText("ARTISTAS").performClick()
        compose.onNodeWithText("AURA TEST (3)").performScrollTo().performClick()
        compose.onNodeWithText("LIMPIAR").performScrollTo().performClick()

        compose.runOnIdle {
            assertEquals(1, openFolders)
            assertEquals(1, openArtists)
            assertEquals(null, selectedArtist)
            assertEquals(0, selectedQuick)
            assertEquals(1, cleared)
        }
    }
}
