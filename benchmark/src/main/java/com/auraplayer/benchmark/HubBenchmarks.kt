package com.auraplayer.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmarks de DaVE Player (7.6.6).
 * Miden arranque en frío y desplazamiento del Hub en un dispositivo/emulador real.
 * Se ejecutan con: ./gradlew :benchmark:connectedBenchmarkAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class HubBenchmarks {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    private val packageName = "com.auraplayer"

    @Test
    fun coldStartup() {
        benchmarkRule.measureRepeated(
            packageName = packageName,
            metrics = listOf(StartupTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.COLD,
            compilationMode = CompilationMode.Partial()
        ) {
            pressHome()
            startActivityAndWait()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.wait(Until.hasObject(By.pkg(packageName).depth(0)), 5_000)
        }
    }

    @Test
    fun hubScrollFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = packageName,
            metrics = listOf(FrameTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial()
        ) {
            killProcess()
            startActivityAndWait()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.waitForIdle()
            val tools = device.findObject(By.desc("Herramientas Pro"))
            if (tools != null) {
                tools.click()
                device.wait(Until.hasObject(By.textContains("DAVE HUB")), 5_000)
                repeat(3) {
                    device.swipe(
                        device.displayWidth / 2,
                        (device.displayHeight * 0.78f).toInt(),
                        device.displayWidth / 2,
                        (device.displayHeight * 0.25f).toInt(),
                        12
                    )
                    device.waitForIdle()
                }
            }
        }
    }

    @Test
    fun libraryScrollFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = packageName,
            metrics = listOf(FrameTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial()
        ) {
            killProcess()
            startActivityAndWait()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.waitForIdle()
            val library = device.findObject(By.desc("Biblioteca"))
                ?: device.findObject(By.textContains("BIBLIOTECA"))
            if (library != null) {
                library.click()
                device.waitForIdle()
                repeat(4) {
                    device.swipe(
                        device.displayWidth / 2,
                        (device.displayHeight * 0.78f).toInt(),
                        device.displayWidth / 2,
                        (device.displayHeight * 0.22f).toInt(),
                        12
                    )
                    device.waitForIdle()
                }
            }
        }
    }

    @Test
    fun queueScrollFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = packageName,
            metrics = listOf(FrameTimingMetric()),
            iterations = 5,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial()
        ) {
            killProcess()
            startActivityAndWait()
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            device.waitForIdle()
            val queueButton = device.findObject(By.desc("Ver cola de reproducción"))
            if (queueButton != null) {
                queueButton.click()
                device.wait(Until.hasObject(By.textContains("COLA DE REPRODUCCIÓN")), 3_000)
                device.waitForIdle()
                repeat(4) {
                    device.swipe(
                        device.displayWidth / 2,
                        (device.displayHeight * 0.75f).toInt(),
                        device.displayWidth / 2,
                        (device.displayHeight * 0.28f).toInt(),
                        12
                    )
                    device.waitForIdle()
                }
            }
        }
    }
}
