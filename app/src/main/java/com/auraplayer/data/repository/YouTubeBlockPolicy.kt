package com.auraplayer.data.repository

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Política pura de bloqueo/cooldown de YouTube, sin dependencias de Android.
 * Centraliza la detección de rate-limit/bot-check, el parseo de `Retry-After`
 * (segundos o fecha HTTP) y los mensajes en español para la UI.
 */
internal object YouTubeBlockPolicy {
    const val DEFAULT_COOLDOWN_MS: Long = 300_000L
    const val MIN_COOLDOWN_MS: Long = 30_000L
    const val MAX_COOLDOWN_MS: Long = 1_800_000L

    fun isBotBlockOrRateLimit(message: String?, httpCode: Int = 0): Boolean {
        if (httpCode == 429 || httpCode == 403) return true
        val m = message?.lowercase() ?: return false
        return m.contains("429") ||
            m.contains("403") ||
            m.contains("login_required") ||
            m.contains("not a bot") ||
            m.contains("no eres un bot") ||
            m.contains("sign in to confirm") ||
            m.contains("inicia sesión") ||
            m.contains("too many requests")
    }

    /**
     * Interpreta `Retry-After` como segundos (`120`) o fecha HTTP RFC 1123
     * (`Sun, 20 Dec 2026 12:02:00 GMT`). Cualquier valor ausente o inválido usa
     * el cooldown por defecto de 5 minutos. El resultado siempre queda acotado
     * entre 30 segundos y 30 minutos para evitar martillear la fuente.
     */
    fun parseRetryAfterMs(headerValue: String?, nowMs: Long = System.currentTimeMillis()): Long {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isBlank()) return DEFAULT_COOLDOWN_MS
        raw.toLongOrNull()?.let { seconds ->
            return (seconds * 1000L).coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS)
        }
        val dateMs = parseHttpDateMs(raw) ?: return DEFAULT_COOLDOWN_MS
        return (dateMs - nowMs).coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS)
    }

    private fun parseHttpDateMs(raw: String): Long? = try {
        ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    fun formatUserFriendlyBlockMessage(reason: String?): String {
        val r = reason?.lowercase() ?: ""
        return when {
            r.contains("429") || r.contains("too many") ->
                "YouTube limitó temporalmente las solicitudes (HTTP 429). Prueba Audius, Jamendo o Internet Archive."
            r.contains("login_required") || r.contains("bot") || r.contains("sign in") || r.contains("inicia sesión") ->
                "YouTube solicitó verificación o inicio de sesión. No se omite esta protección; usa Audius, Jamendo o Internet Archive."
            r.contains("403") ->
                "YouTube denegó el acceso (HTTP 403). Prueba Audius, Jamendo o Internet Archive."
            else ->
                "YouTube no está disponible en este momento. Prueba Audius, Jamendo o Internet Archive."
        }
    }
}
