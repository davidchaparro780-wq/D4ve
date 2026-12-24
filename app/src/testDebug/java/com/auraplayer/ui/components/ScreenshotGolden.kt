package com.auraplayer.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import org.junit.Assert.assertTrue

/**
 * Comparación de capturas contra líneas base PNG versionadas en
 * app/src/testDebug/resources/golden/. Para regenerarlas localmente:
 * UPDATE_GOLDENS=1 ./gradlew testDebugUnitTest --tests "*ScreenshotTest*"
 */
object ScreenshotGolden {
    private fun baseDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (cwd.name == "app") cwd.parentFile ?: cwd else cwd
    }

    fun goldenDir(): File = File(baseDir(), "app/src/testDebug/resources/golden")

    fun assertMatches(name: String, bitmap: Bitmap) {
        val update = System.getenv("UPDATE_GOLDENS") == "1" ||
            System.getProperty("updateGoldens") == "true"
        val baseline = File(goldenDir(), "$name.png")
        if (update || !baseline.exists()) {
            if (!update) {
                assertTrue(
                    "Falta la línea base golden/$name.png. Genera con UPDATE_GOLDENS=1.",
                    false
                )
            }
            baseline.parentFile?.mkdirs()
            FileOutputStream(baseline).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            return
        }
        val expected = BitmapFactory.decodeFile(baseline.absolutePath)
            ?: error("No se pudo leer la línea base ${baseline.absolutePath}")
        assertTrue(
            "Tamaño distinto para golden/$name.png: esperado ${expected.width}x${expected.height}, actual ${bitmap.width}x${bitmap.height}",
            expected.width == bitmap.width && expected.height == bitmap.height
        )
        var totalDiff = 0L
        var diffPixels = 0L
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in 0 until bitmap.width) {
                val actual = row[x]
                val exp = expected.getPixel(x, y)
                val dr = abs(((actual shr 16) and 0xFF) - ((exp shr 16) and 0xFF))
                val dg = abs(((actual shr 8) and 0xFF) - ((exp shr 8) and 0xFF))
                val db = abs((actual and 0xFF) - (exp and 0xFF))
                totalDiff += dr + dg + db
                if (dr > 24 || dg > 24 || db > 24) diffPixels++
            }
        }
        val totalChannels = bitmap.width.toLong() * bitmap.height * 3L
        val averageDiff = totalDiff.toDouble() / totalChannels
        val diffFraction = diffPixels.toDouble() / (bitmap.width.toLong() * bitmap.height)
        assertTrue(
            "La captura golden/$name.png cambió: diferencia media=$averageDiff, píxeles distintos=$diffFraction",
            averageDiff <= 1.5 && diffFraction <= 0.02
        )
    }
}
