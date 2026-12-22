package com.auraplayer

import com.auraplayer.data.repository.NetworkScope
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.data.repository.StreamSourceHealth
import com.auraplayer.data.repository.VerifiedUrlCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StreamHealthAndCacheTest {

    @Before
    fun setUp() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        StreamSourceHealth.resetForTests()
        NetworkScope.resetForTests()
    }

    @After
    fun tearDown() {
        SourceChainConfig.clearAllCooldowns()
        StreamSourceHealth.resetForTests()
        NetworkScope.resetForTests()
    }

    @Test
    fun `cache verificada respeta ttl y devuelve valor fresco sin revalidar`() {
        val cache = VerifiedUrlCache<String>(ttlMs = 60_000L, maxEntries = 4, nowProvider = { 1_000L })
        cache.put("vid1", "https://cdn/1", nowMs = 1_000L)

        var revalidations = 0
        val value = cache.getOrRevalidate("vid1", nowMs = 30_000L) {
            revalidations++
            true
        }
        assertEquals("https://cdn/1", value)
        assertEquals(0, revalidations)
        assertEquals(1, cache.size())
    }

    @Test
    fun `cache verificada revalida al expirar y descarta si la sonda falla`() {
        val cache = VerifiedUrlCache<String>(ttlMs = 10_000L, maxEntries = 4)
        cache.put("vid1", "https://cdn/1", nowMs = 1_000L)
        cache.put("vid2", "https://cdn/2", nowMs = 1_000L)

        // Expirada pero revalidación exitosa: refresca TTL.
        var calls = 0
        val ok = cache.getOrRevalidate("vid1", nowMs = 20_000L) {
            calls++
            true
        }
        assertEquals("https://cdn/1", ok)
        assertEquals(1, calls)
        assertEquals("https://cdn/1", cache.getFresh("vid1", nowMs = 25_000L))
        assertNull(cache.getFresh("vid1", nowMs = 40_000L))

        // Expirada y revalidación fallida: se invalida para forzar resolución nueva.
        val failed = cache.getOrRevalidate("vid2", nowMs = 20_000L) { false }
        assertNull(failed)
        assertNull(cache.getEntry("vid2"))
        assertEquals(1, cache.size())
    }

    @Test
    fun `cache verificada aplica limite lru e invalidacion por prefijo`() {
        val cache = VerifiedUrlCache<String>(ttlMs = 60_000L, maxEntries = 2)
        cache.put("a", "1", nowMs = 1_000L)
        cache.put("b", "2", nowMs = 1_000L)
        assertEquals("1", cache.getFresh("a", nowMs = 2_000L)) // toca "a"
        cache.put("c", "3", nowMs = 3_000L)

        assertEquals(2, cache.size())
        assertNull(cache.getFresh("b", nowMs = 4_000L))
        assertEquals("1", cache.getFresh("a", nowMs = 4_000L))
        assertEquals("3", cache.getFresh("c", nowMs = 4_000L))

        cache.put("muxed:vid", "x", nowMs = 4_000L)
        cache.put("vid", "y", nowMs = 4_000L)
        cache.invalidatePrefix("muxed:")
        assertNull(cache.getFresh("muxed:vid", nowMs = 5_000L))
        assertNotNull(cache.getFresh("vid", nowMs = 5_000L))

        cache.invalidate("vid")
        assertNull(cache.getFresh("vid", nowMs = 5_000L))
        cache.clear()
        assertEquals(0, cache.size())
    }

    @Test
    fun `fallo de mirror crea cooldown aislado con backoff exponencial sin bloquear la fuente`() {
        val mirrorA = "https://invidious-a.example"
        val mirrorB = "https://invidious-b.example"
        val now = 100_000L

        val firstDuration = StreamSourceHealth.recordFailure(
            source = "invidious",
            mirror = mirrorA,
            reason = "HTTP 500",
            network = "wifi",
            nowMs = now
        )
        assertEquals(StreamSourceHealth.BASE_COOLDOWN_MS, firstDuration)
        assertEquals("mirror:invidious:invidious-a.example", StreamSourceHealth.cooldownKey("invidious", mirrorA))
        assertTrue(StreamSourceHealth.isMirrorCoolingDown("invidious", mirrorA, now + 1_000L))
        assertFalse(StreamSourceHealth.isMirrorCoolingDown("invidious", mirrorB, now + 1_000L))
        assertFalse("El fallo de un mirror no bloquea la fuente completa", SourceChainConfig.isInCooldown("YouTube", now + 1_000L))

        // Un mirror sano sigue disponible mientras el caído está en cooldown.
        assertEquals(listOf(mirrorB), StreamSourceHealth.orderedMirrors("invidious", listOf(mirrorA, mirrorB), "wifi", now + 1_000L))

        // El segundo fallo consecutivo duplica el cooldown.
        val second = StreamSourceHealth.recordFailure("invidious", mirrorA, "timeout", "wifi", now + 2_000L)
        assertEquals(StreamSourceHealth.BASE_COOLDOWN_MS * 2, second)
        val third = StreamSourceHealth.recordFailure("invidious", mirrorA, "timeout", "wifi", now + 3_000L)
        assertEquals(StreamSourceHealth.BASE_COOLDOWN_MS * 4, third)

        // Pasado el cooldown vuelve a estar disponible.
        assertFalse(StreamSourceHealth.isMirrorCoolingDown("invidious", mirrorA, now + 3_000L + third + 1L))
        val available = StreamSourceHealth.orderedMirrors("invidious", listOf(mirrorA, mirrorB), "wifi", now + 3_000L + third + 1L)
        assertTrue(available.containsAll(listOf(mirrorA, mirrorB)))
    }

    @Test
    fun `exito limpia cooldown del mirror recuerda el ultimo bueno y ordena mirrors desconocidos estables`() {
        val mirrorA = "https://invidious-a.example"
        val mirrorB = "https://invidious-b.example"
        val mirrorC = "https://invidious-c.example"
        val now = 200_000L

        // Desconocidos conservan el orden original.
        assertEquals(
            listOf(mirrorA, mirrorB, mirrorC),
            StreamSourceHealth.orderedMirrors("invidious", listOf(mirrorA, mirrorB, mirrorC), "wifi", now)
        )

        StreamSourceHealth.recordFailure("invidious", mirrorA, "HTTP 503", "wifi", now)
        StreamSourceHealth.recordSuccess("invidious", mirrorB, "wifi", latencyMs = 250L, nowMs = now + 1_000L)
        assertFalse(StreamSourceHealth.isMirrorCoolingDown("invidious", mirrorB, now + 2_000L))

        val ordered = StreamSourceHealth.orderedMirrors("invidious", listOf(mirrorA, mirrorC, mirrorB), "wifi", now + 2_000L)
        assertEquals(listOf(mirrorB, mirrorC), ordered)

        // El éxito posterior sobre A limpia su cooldown y lo convierte en último bueno.
        StreamSourceHealth.recordSuccess("invidious", mirrorA, "wifi", latencyMs = 120L, nowMs = now + 3_000L)
        assertFalse(StreamSourceHealth.isMirrorCoolingDown("invidious", mirrorA, now + 3_000L))
        assertEquals(
            listOf(mirrorA, mirrorB, mirrorC),
            StreamSourceHealth.orderedMirrors("invidious", listOf(mirrorC, mirrorB, mirrorA), "wifi", now + 4_000L)
        )

        val snap = StreamSourceHealth.snapshot("invidious", mirrorA, "wifi")
        assertNotNull(snap)
        assertEquals(1, snap!!.successes)
        assertEquals(1, snap.failures)
        assertEquals(0, snap.consecutiveFailures)
        assertEquals(120L, snap.lastLatencyMs)
    }

    @Test
    fun `estadisticas se separan por red y fallo de fuente no activa cooldown global`() {
        val mirror = "https://piped.example"
        val now = 300_000L
        StreamSourceHealth.recordFailure("piped", mirror, "timeout", network = "wifi", nowMs = now)
        StreamSourceHealth.recordSourceFailure("newpipe", "error", network = "wifi", nowMs = now)

        assertNotNull(StreamSourceHealth.snapshot("piped", mirror, "wifi"))
        assertNull(StreamSourceHealth.snapshot("piped", mirror, "cellular"))
        assertNull(StreamSourceHealth.snapshot("newpipe", "newpipe", "wifi"))
        assertNotNull(StreamSourceHealth.snapshot("newpipe", "*", "wifi"))
        assertTrue(StreamSourceHealth.snapshot("piped", mirror, "wifi")!!.failures >= 1)
        assertFalse(SourceChainConfig.isInCooldown("newpipe", now + 1_000L))
        assertFalse(SourceChainConfig.isInCooldown("mirror:newpipe:newpipe", now + 1_000L))

        // El proveedor de red se lee en cada consulta.
        NetworkScope.provider = { "wifi" }
        assertEquals("wifi", NetworkScope.current())
        NetworkScope.provider = { "  " }
        assertEquals("default", NetworkScope.current())
    }

    @Test
    fun `puntuacion de salud premia exito y latencia baja y castiga fallos`() {
        StreamSourceHealth.resetForTests()
        val healthy = "https://healthy.example"
        val broken = "https://broken.example"
        val now = 400_000L
        StreamSourceHealth.recordSuccess("cobalt", healthy, "wifi", latencyMs = 200L, nowMs = now)
        StreamSourceHealth.recordFailure("cobalt", broken, "HTTP 500", "wifi", nowMs = now)
        StreamSourceHealth.recordFailure("cobalt", broken, "HTTP 500", "wifi", nowMs = now)

        assertTrue(StreamSourceHealth.score("cobalt", healthy, "wifi") > 0)
        assertTrue(StreamSourceHealth.score("cobalt", broken, "wifi") < 0)
        assertEquals(0, StreamSourceHealth.score("cobalt", "https://unknown.example", "wifi"))
    }
}
