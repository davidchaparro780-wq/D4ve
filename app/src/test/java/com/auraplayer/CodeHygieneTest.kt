package com.auraplayer

import com.auraplayer.util.CreatorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CodeHygieneTest {

    private fun mainJavaRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("No se encontró el directorio de fuentes principales")

    private fun mainSourceFiles(): List<File> =
        mainJavaRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun `creator email literal is not duplicated outside CreatorConfig`() {
        val occurrences = mainSourceFiles().flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (line.contains(CreatorConfig.CREATOR_EMAIL)) "${file.name}:${index + 1}" else null
            }
        }
        assertEquals("El correo del creador solo debe existir en CreatorConfig.kt: $occurrences", 1, occurrences.size)
        assertTrue(occurrences.single().startsWith("CreatorConfig.kt:"))
    }

    @Test
    fun `no log statement interpolates emails passwords or tokens`() {
        val forbidden = listOf(
            "\$email", "\${email}", "\$cleanEmail", "\${cleanEmail}", "\$password", "\${password}",
            "\$token", "\${token}", "\$creatorEmail", "\${creatorEmail}", ".email)", ".email,",
            "CREATOR_EMAIL"
        )
        val offenders = mutableListOf<String>()
        mainSourceFiles().forEach { file ->
            if (file.name == "AppLog.kt") return@forEach
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trim()
                val isLogLine = trimmed.contains("AppLog.") && !trimmed.startsWith("//")
                if (isLogLine && forbidden.any { trimmed.contains(it) }) {
                    offenders += "${file.name}:${index + 1}: $trimmed"
                }
            }
        }
        assertTrue("Logs con datos sensibles: $offenders", offenders.isEmpty())
    }

    @Test
    fun `direct android Log usage stays centralized in AppLog`() {
        val offenders = mainSourceFiles()
            .filter { it.name != "AppLog.kt" }
            .filter { file ->
                file.readLines().any { line ->
                    val trimmed = line.trim()
                    !trimmed.startsWith("//") && Regex("\\bandroid\\.util\\.Log\\b|(?<![A-Za-z])Log\\.[vdwie]\\(").containsMatchIn(trimmed)
                }
            }
            .map { it.name }
        assertTrue("Uso directo de Log fuera de AppLog: $offenders", offenders.isEmpty())
    }

    @Test
    fun `creator anti-spoof derives creator flag only from verified email`() {
        val userManager = mainSourceFiles().first { it.name == "UserManager.kt" }.readText()
        assertTrue(userManager.contains("CreatorConfig.isCreator(verifiedEmail)"))
        assertTrue(userManager.contains("if (!isGuest && authUser.isEmailVerified)"))
        assertFalse(userManager.contains("isCreator = true"))
        // El nombre visible "Creador Oficial" nunca se guarda como dato de autorización.
        assertFalse(userManager.contains("isCreator = displayName"))
    }
}
