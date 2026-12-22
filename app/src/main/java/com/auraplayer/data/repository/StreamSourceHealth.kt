package com.auraplayer.data.repository

import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Red activa en forma legible ("wifi", "cellular", "ethernet", "default").
 * La app registra un proveedor real en [com.auraplayer.DaVEApplication]; en pruebas JVM
 * se mantiene "default". La salud de mirrors/fuentes se registra por red.
 */
object NetworkScope {
    @Volatile
    var provider: () -> String = { "default" }

    fun current(): String = runCatching { provider.invoke() }
        .getOrDefault("default")
        .trim()
        .lowercase()
        .ifBlank { "default" }

    internal fun resetForTests() {
        provider = { "default" }
    }
}

/**
 * Salud y cooldown individual por fuente/mirror/red:
 * - éxito: guarda latencia, limpia cooldown y recuerda el mejor mirror;
 * - fallo: incrementa fallos consecutivos y aplica cooldown exponencial en
 *   [SourceChainConfig] con clave propia del mirror (`mirror:<fuente>:<host>`),
 *   de modo que un mirror caído no bloquea a los demás ni a la fuente completa.
 */
object StreamSourceHealth {
    const val BASE_COOLDOWN_MS = 30_000L
    const val MAX_COOLDOWN_MS = 10 * 60_000L

    data class Snapshot(
        val successes: Int = 0,
        val failures: Int = 0,
        val consecutiveFailures: Int = 0,
        val lastSuccessMs: Long = 0L,
        val lastFailureMs: Long = 0L,
        val lastLatencyMs: Long = 0L,
        val lastReason: String = ""
    )

    private val snapshots = ConcurrentHashMap<String, Snapshot>()
    private val lastGoodMirror = ConcurrentHashMap<String, String>()

    private fun normMirror(mirror: String): String = mirror.trim().trimEnd('/').lowercase()

    private fun snapshotKey(source: String, mirror: String, network: String): String =
        "${source.trim().lowercase()}|${normMirror(mirror)}|${network.trim().lowercase().ifBlank { "default" }}"

    private fun lastGoodKey(source: String, network: String): String =
        "${source.trim().lowercase()}|${network.trim().lowercase().ifBlank { "default" }}"

    fun hostOf(mirror: String): String = runCatching {
        URL(mirror.trim()).host?.lowercase().orEmpty()
    }.getOrElse {
        mirror.trim().lowercase().substringAfter("://").substringBefore("/")
    }.ifBlank { mirror.trim().lowercase() }

    fun cooldownKey(source: String, mirror: String): String =
        "mirror:${source.trim().lowercase()}:${hostOf(mirror)}"

    fun recordSuccess(
        source: String,
        mirror: String,
        network: String = NetworkScope.current(),
        latencyMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val key = snapshotKey(source, mirror, network)
        snapshots.compute(key) { _, prev ->
            val base = prev ?: Snapshot()
            base.copy(
                successes = base.successes + 1,
                consecutiveFailures = 0,
                lastSuccessMs = nowMs,
                lastLatencyMs = latencyMs.coerceAtLeast(0L)
            )
        }
        lastGoodMirror[lastGoodKey(source, network)] = normMirror(mirror)
        SourceChainConfig.clearCooldown(cooldownKey(source, mirror))
    }

    fun recordFailure(
        source: String,
        mirror: String,
        reason: String,
        network: String = NetworkScope.current(),
        nowMs: Long = System.currentTimeMillis(),
        applyCooldown: Boolean = true
    ): Long {
        val key = snapshotKey(source, mirror, network)
        var consecutive = 1
        snapshots.compute(key) { _, prev ->
            val base = prev ?: Snapshot()
            consecutive = (base.consecutiveFailures + 1).coerceAtLeast(1)
            base.copy(
                failures = base.failures + 1,
                consecutiveFailures = consecutive,
                lastFailureMs = nowMs,
                lastReason = reason
            )
        }
        val shift = (consecutive - 1).coerceIn(0, 5)
        val duration = (BASE_COOLDOWN_MS shl shift).coerceAtMost(MAX_COOLDOWN_MS)
        if (applyCooldown) {
            SourceChainConfig.setCooldown(cooldownKey(source, mirror), duration, reason, nowMs)
        }
        return duration
    }

    fun recordSourceSuccess(
        source: String,
        latencyMs: Long = 0L,
        network: String = NetworkScope.current(),
        nowMs: Long = System.currentTimeMillis()
    ) = recordSuccess(source, "*", network, latencyMs, nowMs)

    fun recordSourceFailure(
        source: String,
        reason: String,
        network: String = NetworkScope.current(),
        nowMs: Long = System.currentTimeMillis()
    ) {
        recordFailure(source, "*", reason, network, nowMs, applyCooldown = false)
    }

    fun snapshot(
        source: String,
        mirror: String = "*",
        network: String = NetworkScope.current()
    ): Snapshot? {
        snapshots[snapshotKey(source, mirror, network)]?.let { return it }
        if (mirror == "*") return null
        val sourcePart = source.trim().lowercase()
        val mirrorPart = normMirror(mirror)
        val netPart = network.trim().lowercase().ifBlank { "default" }
        return snapshots.entries.firstOrNull { (key, _) ->
            key.startsWith("$sourcePart|$mirrorPart|") && key.endsWith("|$netPart")
        }?.value
    }

    /**
     * Puntuación heurística para ordenar mirrors: éxito reciente y baja latencia suman,
     * fallos consecutivos restan. Un mirror desconocido parte de 0 y conserva el orden base.
     */
    fun score(
        source: String,
        mirror: String,
        network: String = NetworkScope.current()
    ): Int {
        val snap = snapshots[snapshotKey(source, mirror, network)] ?: return 0
        var score = snap.successes * 12 - snap.failures * 8 - snap.consecutiveFailures * 30
        if (snap.successes > 0 && snap.consecutiveFailures == 0) score += 20
        if (snap.lastSuccessMs > 0L && snap.lastFailureMs > snap.lastSuccessMs) score -= 25
        if (snap.lastLatencyMs in 1..1500) score += 15
        else if (snap.lastLatencyMs > 4000) score -= 10
        return score
    }

    fun isMirrorCoolingDown(
        source: String,
        mirror: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = SourceChainConfig.isInCooldown(cooldownKey(source, mirror), nowMs)

    /**
     * Ordena mirrors para una fuente/red:
     * 1) excluye los que están en cooldown individual,
     * 2) intenta primero el último mirror que funcionó en esa red,
     * 3) ordena por salud/latencia; los empates conservan el orden original.
     */
    fun orderedMirrors(
        source: String,
        mirrors: List<String>,
        network: String = NetworkScope.current(),
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val lastGood = lastGoodMirror[lastGoodKey(source, network)]
        val unique = mirrors.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { normMirror(it) }
        val available = unique.filterNot { isMirrorCoolingDown(source, it, nowMs) }
        if (available.isEmpty()) return emptyList()
        val ranked = available.withIndex().sortedWith(
            compareByDescending<IndexedValue<String>> { lastGood != null && normMirror(it.value) == lastGood }
                .thenByDescending { score(source, it.value, network) }
                .thenBy { it.index }
        ).map { it.value }
        return ranked
    }

    internal fun resetForTests() {
        snapshots.clear()
        lastGoodMirror.clear()
    }
}
