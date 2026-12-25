package com.auraplayer.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.repository.DownloadStatus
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

/** Goldens 7.6.17: fila de descarga adaptable y barra de selección múltiple de cola. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi", application = android.app.Application::class)
class DownloadRowScreenshotTest {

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

    private fun track(title: String, source: String = "youtube") = OnlineTrack(
        id = "yt_$title",
        title = title,
        artist = "Artista de prueba",
        album = "Álbum",
        durationSec = 215,
        audioUrl = "https://example.com/stream",
        coverUrl = "",
        source = "YouTube",
        realSourceName = source
    )

    @Test
    fun download_row_states_adapt_to_320dp_xlarge_screenshot() {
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
                        Column(
                            modifier = Modifier.width(288.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DownloadRow(
                                track = track("Video en curso (Official Video)"),
                                isVideo = true,
                                isLocal = false,
                                status = DownloadStatus.Downloading(
                                    progress = 42,
                                    speedBytesPerSec = 1_572_864L,
                                    downloadedBytes = 4_200_000L,
                                    totalBytes = 10_000_000L
                                ),
                                onClick = {},
                                onPause = {},
                                onResume = {},
                                onCancel = {},
                                onDelete = {},
                                onRetry = {}
                            )
                            DownloadRow(
                                track = track("Canción con error de red"),
                                isVideo = false,
                                isLocal = false,
                                status = DownloadStatus.Error("SocketTimeoutException: timed out"),
                                onClick = {},
                                onPause = {},
                                onResume = {},
                                onCancel = {},
                                onDelete = {},
                                onRetry = {}
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("DESCARGANDO 42%", substring = true).assertIsDisplayed()
        compose.onNodeWithText("La descarga tardó demasiado", substring = true).assertIsDisplayed()
        compose.onNodeWithText("REINTENTAR").assertIsDisplayed()
        capture("readability_download_row_320dp_xlarge")
    }

    @Test
    fun queue_selection_bar_adapts_to_320dp_xlarge_screenshot() {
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
                            QueueSelectionBar(
                                selectedCount = 2,
                                totalCount = 5,
                                onToggleAll = {},
                                onDeleteSelected = {},
                                onCancel = {}
                            )
                        }
                    }
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("SELECCIÓN MÚLTIPLE // 2 DE 5").assertIsDisplayed()
        compose.onNodeWithText("ELIMINAR (2)").assertIsDisplayed()
        compose.onNodeWithText("CANCELAR").assertIsDisplayed()
        capture("readability_queue_selection_320dp_xlarge")
    }
}
