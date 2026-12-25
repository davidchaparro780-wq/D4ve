package com.auraplayer.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.auraplayer.ui.deathnote.DeathNoteColors
import com.auraplayer.ui.theme.AuraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba instrumentada 7.6.19: LibraryTopTabs expone semántica de pestaña
 * seleccionada, cambia de pestaña con TalkBack/click y mantiene 48 dp de alto.
 */
@RunWith(AndroidJUnit4::class)
class LibraryTopTabsInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun libraryTopTabsSelectsTabAndKeepsAccessibleTargets() {
        val tabs = listOf("Canciones", "Álbumes", "Playlists", "Favoritos")
        var selectedIndex = 0
        compose.setContent {
            AuraTheme(accent = "MYSTIC_OBSIDIAN") {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DeathNoteColors.Void)
                ) {
                    LibraryTopTabs(
                        tabs = tabs,
                        selectedTab = selectedIndex,
                        onSelectTab = { selectedIndex = it }
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("CANCIONES").assertIsSelected()
        compose.onNodeWithText("ÁLBUMES").assertIsNotSelected()

        val minHeightPx = with(compose.activity.resources.displayMetrics) { 48f * density }
        listOf("CANCIONES", "ÁLBUMES", "PLAYLISTS", "FAVORITOS").forEach { label ->
            val height = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.height
            assertTrue("$label debe medir al menos 48 dp: ${height}px", height >= minHeightPx - 0.5f)
        }

        compose.onNodeWithText("ÁLBUMES").performClick()
        compose.waitForIdle()
        assertEquals(1, selectedIndex)
        compose.onNodeWithText("ÁLBUMES").assertIsSelected()
        compose.onNodeWithText("CANCIONES").assertIsNotSelected()

        compose.onNodeWithText("FAVORITOS").performClick()
        compose.waitForIdle()
        assertEquals(3, selectedIndex)
        compose.onNodeWithText("FAVORITOS").assertIsSelected()
    }
}
