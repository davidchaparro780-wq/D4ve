package com.auraplayer.util

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Host del manejador de acciones de Firebase Auth para el proyecto `daveplayer-51e85`. */
const val FIREBASE_AUTH_ACTION_HOST = "daveplayer-51e85.firebaseapp.com"

/**
 * Extrae el `oobCode` de un enlace de verificación de correo de Firebase Auth.
 *
 * Acepta enlaces como:
 * `https://daveplayer-51e85.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=...`
 * y devuelve null si la URL no corresponde a una verificación válida.
 */
internal fun extractEmailVerificationCode(url: String?): String? {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (!uri.host.equals(FIREBASE_AUTH_ACTION_HOST, ignoreCase = true)) return null
    val path = uri.path.orEmpty()
    if (!path.startsWith("/__/auth/action")) return null

    val params = parseQuery(uri.rawQuery)
    val mode = params["mode"].orEmpty()
    if (!mode.equals("verifyEmail", ignoreCase = true)) return null
    val code = params["oobCode"].orEmpty().trim()
    return code.ifBlank { null }
}

private fun parseQuery(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    return rawQuery.split('&').mapNotNull { pair ->
        if (pair.isBlank()) return@mapNotNull null
        val index = pair.indexOf('=')
        val key = if (index >= 0) pair.substring(0, index) else pair
        val value = if (index >= 0) pair.substring(index + 1) else ""
        val decodedKey = runCatching {
            URLDecoder.decode(key, StandardCharsets.UTF_8.name())
        }.getOrDefault(key)
        val decodedValue = runCatching {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        }.getOrDefault(value)
        decodedKey to decodedValue
    }.toMap()
}
