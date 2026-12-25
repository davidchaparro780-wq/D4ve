package com.auraplayer

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.12: textos legibles, contraste secundario y detalles táctiles de la UI. */
class V767UiReadabilityTest {

    private fun baseDir(): File {
        val base = File(System.getProperty("user.dir") ?: ".")
        return if (File(base, "app").exists()) base else base.parentFile ?: base
    }

    private fun mainFile(rel: String): File = File(baseDir(), "app/src/main/java/$rel")

    private fun mainSource(rel: String): String = mainFile(rel).readText()

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int): Double =
        0.2126 * channel((rgb shr 16) and 0xFF) +
            0.7152 * channel((rgb shr 8) and 0xFF) +
            0.0722 * channel(rgb and 0xFF)

    private fun contrast(fg: Int, bg: Int): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun themeToken(source: String, name: String): Int {
        val match = Regex("""val $name = Color\(0xFF([0-9A-Fa-f]{6})\)""").find(source)
            ?: error("No se encontró el token $name")
        return match.groupValues[1].toInt(16)
    }

    @Test
    fun `textos secundarios del tema superan contraste aaa sobre paneles oscuros`() {
        val cursed = mainSource("com/auraplayer/ui/theme/CursedNotebookStyle.kt")
        val deathNote = mainSource("com/auraplayer/ui/deathnote/DeathNoteStyle.kt")
        val ash = themeToken(cursed, "Ash")
        val muted = themeToken(deathNote, "Muted")
        val backgrounds = listOf(0x050505, 0x0E0E10, 0x131316)
        backgrounds.forEach { bg ->
            assertTrue("Ash debe superar 7:1 sobre ${bg.toString(16)}", contrast(ash, bg) >= 7.0)
            assertTrue("Muted debe superar 7:1 sobre ${bg.toString(16)}", contrast(muted, bg) >= 7.0)
        }
    }

    @Test
    fun `ningun texto de la ui baja de 12sp`() {
        val files = mutableListOf<File>()
        File(baseDir(), "app/src/main/java/com/auraplayer/ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "HubHudComponents.kt" }
            .forEach { files += it }
        files += mainFile("com/auraplayer/MainActivity.kt")

        val pattern = Regex("""fontSize\s*=\s*(\d+(?:\.\d+)?)\.sp""")
        val offenders = mutableListOf<String>()
        files.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                pattern.findAll(line).forEach { match ->
                    val size = match.groupValues[1].toDoubleOrNull() ?: return@forEach
                    if (size < 12.0) {
                        offenders += "${file.name}:${index + 1}: ${match.value}"
                    }
                }
            }
        }
        assertTrue("Textos demasiado pequeños: ${offenders.take(10)}", offenders.isEmpty())
    }

    @Test
    fun `letras futuras de letras sincronizadas y ayudas mantienen legibilidad`() {
        val synced = mainSource("com/auraplayer/ui/components/SyncedLyricsDialog.kt")
        assertTrue(synced.contains("else -> DeathNoteColors.Bone.copy(alpha = 0.72f)"))
        assertFalse(synced.contains("else -> DeathNoteColors.Bone.copy(alpha = 0.30f)"))

        val audiophile = mainSource("com/auraplayer/ui/components/AudiophileDacHudDialog.kt")
        assertFalse(audiophile.contains("Color.White.copy(alpha = 0.6f)"))

        val globalConfig = mainSource("com/auraplayer/ui/components/GlobalConfigHud.kt")
        assertFalse(globalConfig.contains("HudBone.copy(alpha = 0.55f)"))
        assertFalse(globalConfig.contains("HudBone.copy(alpha = 0.65f)"))

        val renderer = mainSource("com/auraplayer/ui/components/KiraShareCardRenderer.kt")
        assertTrue(renderer.contains("#A8A29A"))
        assertFalse(renderer.contains("#6E6A66"))

        val deathNoteHud = mainSource("com/auraplayer/ui/deathnote/DeathNoteHud.kt")
        assertFalse(deathNoteHud.contains("7.5.sp"))
        assertFalse(deathNoteHud.contains("9.5.sp"))
        val motion = mainSource("com/auraplayer/ui/theme/CursedMotion.kt")
        assertFalse(motion.contains("11.5.sp"))
        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        // 7.6.19: el tamaño de letra se limita y persiste por pista con LyricsOffsetLogic.
        assertTrue(player.contains("LyricsOffsetLogic.normalizeFontSize(rawSize)"))
        assertTrue(player.contains("lyricsOffsetStore.setFontSize(lyricsSongKey, clamped)"))
    }

    @Test
    fun `navegacion y avisos principales usan objetivos tactiles comodos`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        assertTrue(main.contains(".height(72.dp)"))
        assertTrue(main.contains("fontSize = 12.sp, letterSpacing = 0.6.sp"))
        assertFalse(main.contains("Color(0xFF94A3B8)"))
        assertFalse(main.contains(".size(32.dp)"))
        assertFalse(main.contains(".height(34.dp)"))

        val settings = mainSource("com/auraplayer/ui/screens/SettingsScreen.kt")
        assertFalse(settings.contains(".size(42.dp)"))
        val downloads = mainSource("com/auraplayer/ui/screens/DownloadsScreen.kt")
        assertTrue(downloads.contains("Column(modifier = Modifier.weight(1f))"))
    }
}
