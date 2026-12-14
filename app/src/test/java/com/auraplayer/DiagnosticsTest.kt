package com.auraplayer

import com.auraplayer.diagnostics.*
import com.auraplayer.data.repository.readVideoResponse
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.io.path.createTempDirectory

class DiagnosticsTest {
    @Test fun reportOmitsMessagesAndFileNames() {
        val failure = IllegalStateException("token=abc", Exception("secret.mp4"))
        failure.stackTrace = arrayOf(StackTraceElement("Player", "search", "/private/secret", 72))
        val text = safeTrace(failure)
        assertFalse(text.contains("token"))
        assertFalse(text.contains("secret"))
        assertTrue(text.contains("Player.search(SourceFile:72)"))
        assertTrue(text.contains("java.lang.Exception"))
    }

    @Test fun historySurvivesRestartAndIsBounded() {
        val dir = createTempDirectory().toFile()
        try {
            val history = CrashHistory(dir)
            repeat(7) { history.save("report$it", 1700000000000L + it) }
            val reopened = CrashHistory(dir)
            assertTrue(reopened.pending())
            reopened.acknowledge()
            assertFalse(history.pending())
            assertEquals((6 downTo 2).map { "report$it" }, reopened.reports().map { it.substringAfter('\n') })
            reopened.clear()
            assertTrue(history.reports().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun trailIsBoundedAndCollapsesRepeatedActions() {
        val trail = Trail()
        repeat(10) {
            trail.record(Event.CLIP)
            trail.record(Event.CLIP)
            trail.record(Event.DOWNLOAD)
        }
        assertEquals(12, trail.describe().split(" → ").size)
    }

    @Test fun videoResponseAcceptsExactLimit() {
        val text = "x".repeat(8193)
        assertEquals(text, text.reader().readVideoResponse(8193))
    }

    @Test(expected = IOException::class) fun oversizedVideoResponseFailsBeforeParsing() {
        "x".repeat(8193).reader().readVideoResponse(8192)
    }
}
