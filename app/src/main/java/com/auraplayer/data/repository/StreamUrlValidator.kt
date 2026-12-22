package com.auraplayer.data.repository

import java.net.HttpURLConnection
import java.net.URL

/** Resultado de verificar que una URL de stream responde con contenido multimedia real. */
data class StreamProbeResult(
    val ok: Boolean,
    val statusCode: Int = 0,
    val contentType: String = "",
    val reason: String = ""
)

/** Transporte desacoplado para validar URLs de stream en pruebas JVM. */
fun interface StreamUrlProbe {
    fun probe(url: String, userAgent: String): StreamProbeResult
}

/**
 * Hace una petición GET mínima (Range bytes=0-) y cierra la conexión tras leer
 * unos pocos bytes. Si el servidor rechaza el Range con 403/416 reintenta una
 * vez sin Range, igual que la descarga real, para no descartar URLs válidas.
 */
object HttpStreamUrlProbe : StreamUrlProbe {
    private const val MAX_REDIRECTS = 5
    private const val READ_LIMIT = 64

    override fun probe(url: String, userAgent: String): StreamProbeResult {
        if (url.isBlank()) return StreamProbeResult(false, reason = "URL vacía")
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return StreamProbeResult(false, reason = "Esquema no soportado")
        }

        var currentUrl = url
        var redirects = 0
        var useRange = true
        var rangeRetried = false

        while (true) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 3500
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    setRequestProperty("Accept-Encoding", "identity;q=1, *;q=0")
                    setRequestProperty("Connection", "close")
                    if (useRange) setRequestProperty("Range", "bytes=0-")
                }

                val code = connection.responseCode
                if (code in 301..308 && code != 304) {
                    val location = connection.getHeaderField("Location")
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        return StreamProbeResult(false, code, reason = "Redirección inválida")
                    }
                    currentUrl = runCatching { URL(URL(currentUrl), location).toString() }
                        .getOrElse { location }
                    redirects++
                    continue
                }

                if ((code == 403 || code == 416) && useRange && !rangeRetried) {
                    useRange = false
                    rangeRetried = true
                    continue
                }

                if (code !in 200..299) {
                    return StreamProbeResult(false, code, reason = "HTTP $code")
                }

                val contentType = connection.contentType.orEmpty()
                val lowerType = contentType.lowercase()
                if (lowerType.startsWith("text/") ||
                    lowerType.contains("text/html") ||
                    lowerType.contains("application/json") ||
                    lowerType.contains("application/xml")
                ) {
                    return StreamProbeResult(false, code, contentType, "tipo no multimedia ($contentType)")
                }

                val declaredLength = connection.getHeaderField("Content-Length")?.trim()?.toLongOrNull()
                if (declaredLength != null && declaredLength == 0L) {
                    return StreamProbeResult(false, code, contentType, "respuesta vacía")
                }

                val bytesRead = runCatching {
                    connection.inputStream.use { it.read(ByteArray(READ_LIMIT)) }
                }.getOrDefault(-1)
                if (bytesRead <= 0) {
                    return StreamProbeResult(false, code, contentType, "sin cuerpo")
                }
                return StreamProbeResult(true, code, contentType)
            } catch (e: Exception) {
                val detail = e.javaClass.simpleName + ": " + (e.message ?: "")
                return StreamProbeResult(false, 0, reason = detail)
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
    }
}

/** Valida URLs de audio/video antes de aceptarlas para reproducción o descarga. */
class StreamUrlValidator(
    private val probe: StreamUrlProbe = HttpStreamUrlProbe
) {
    fun validate(url: String, userAgent: String): StreamProbeResult = probe.probe(url, userAgent)

    fun isValid(url: String, userAgent: String): Boolean = validate(url, userAgent).ok
}
