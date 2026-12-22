package com.auraplayer

import org.junit.Assert.assertTrue

/**
 * Fuente única para validar la versión en tests.
 * Al subir versionCode/versionName solo se edita app/build.gradle.kts;
 * los tests existentes llaman a [assertConfigured] y no repiten el número.
 */
object TestVersion {
    data class Configured(val code: Int, val name: String)

    private val codeRegex = Regex("""versionCode\s*=\s*(\d+)""")
    private val nameRegex = Regex("""versionName\s*=\s*"([^"]+)"""")

    fun parse(gradle: String): Configured {
        val code = codeRegex.find(gradle)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val name = nameRegex.find(gradle)?.groupValues?.getOrNull(1).orEmpty()
        assertTrue("versionCode inválido en app/build.gradle.kts", code != null && code > 0)
        assertTrue(
            "versionName inválido en app/build.gradle.kts: '$name'",
            name.matches(Regex("""\d+\.\d+\.\d+"""))
        )
        return Configured(code!!, name)
    }

    fun assertConfigured(gradle: String) {
        parse(gradle)
    }
}
