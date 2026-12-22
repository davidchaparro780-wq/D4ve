package com.auraplayer.data.repository

import java.util.LinkedHashMap

/**
 * Caché acotada de URLs ya verificadas con sonda Range, con TTL corto (minutos).
 * Mientras está vigente evita volver a resolver/reprobar; al expirar el llamador debe
 * revalidarla con una sonda antes de refrescar el TTL o descartarla.
 */
class VerifiedUrlCache<T>(
    val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    data class Entry<T>(
        val value: T,
        val verifiedAtMs: Long,
        val expiresAtMs: Long
    )

    private val entries = object : LinkedHashMap<String, Entry<T>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry<T>>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun put(key: String, value: T, nowMs: Long = nowProvider(), ttlMs: Long = this.ttlMs): Entry<T> {
        val cleanKey = key.trim()
        val entry = Entry(
            value = value,
            verifiedAtMs = nowMs,
            expiresAtMs = nowMs + ttlMs.coerceAtLeast(1_000L)
        )
        entries[cleanKey] = entry
        return entry
    }

    /** Devuelve el valor solo si el TTL sigue vigente. */
    @Synchronized
    fun getFresh(key: String, nowMs: Long = nowProvider()): T? {
        val entry = entries[key.trim()] ?: return null
        return if (nowMs <= entry.expiresAtMs) entry.value else null
    }

    /** Devuelve la entrada aunque esté expirada para que el llamador la revalide. */
    @Synchronized
    fun getEntry(key: String): Entry<T>? = entries[key.trim()]

    @Synchronized
    fun refresh(key: String, nowMs: Long = nowProvider(), ttlMs: Long = this.ttlMs): Boolean {
        val cleanKey = key.trim()
        val entry = entries[cleanKey] ?: return false
        entries[cleanKey] = entry.copy(
            verifiedAtMs = nowMs,
            expiresAtMs = nowMs + ttlMs.coerceAtLeast(1_000L)
        )
        return true
    }

    @Synchronized
    fun invalidate(key: String) {
        entries.remove(key.trim())
    }

    /**
     * Devuelve el valor vigente sin reprobar; si expiró, invoca [revalidate].
     * Si la revalidación tiene éxito refresca el TTL y devuelve el valor; si falla
     * descarta la entrada para forzar una resolución nueva.
     */
    fun getOrRevalidate(
        key: String,
        nowMs: Long = nowProvider(),
        revalidate: (T) -> Boolean
    ): T? {
        getFresh(key, nowMs)?.let { return it }
        val stale = getEntry(key)?.value ?: return null
        val cleanKey = key.trim()
        val valid = runCatching { revalidate(stale) }.getOrDefault(false)
        if (!valid) {
            invalidate(cleanKey)
            return null
        }
        refresh(cleanKey, nowMs)
        return stale
    }

    @Synchronized
    fun invalidatePrefix(prefix: String) {
        val cleanPrefix = prefix.trim()
        val keys = entries.keys.filter { it.startsWith(cleanPrefix) }
        keys.forEach { entries.remove(it) }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size

    companion object {
        const val DEFAULT_TTL_MS = 5 * 60_000L
        const val DEFAULT_MAX_ENTRIES = 48
    }
}
