package com.auraplayer.data.repository

import com.auraplayer.data.model.MediaModel
import com.auraplayer.util.AppLog
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import kotlin.coroutines.resume

/**
 * Entrada de la biblioteca compartida con el reproductor web de PC
 * (`users/{uid}.webLibrary`). Solo metadatos: el audio nunca sale del dispositivo.
 */
data class WebLibraryEntry(
    val key: String,
    val name: String,
    val size: Long,
    val lastModified: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Double,
    val addedAt: Long,
)

/** Resultado de fusionar la biblioteca local con el JSON que ya hubiera en la cuenta. */
data class WebLibraryMerge(
    val json: String,
    val changed: Boolean,
    val count: Int,
)

/**
 * Formato `webLibrary` v1 del reproductor web:
 * `{"version":1,"updatedAt":ms,"tracks":[{"key","name","size","lastModified","title","artist","album","duration","addedAt"}]}`.
 *
 * Las reglas de normalización replican `reproductor-core.js` para que las claves
 * (nombre + tamaño) coincidan y las canciones se vinculen solas al añadir los archivos en el PC.
 * La fusión es aditiva: conserva las entradas de otros equipos y los `addedAt` ya canónicos.
 */
object WebLibraryCodec {
    const val VERSION = 1

    /** Bajo el tope de 800 000 B del reproductor web y el límite de 1 MiB por documento de Firestore. */
    const val MAX_BYTES = 790_000
    private const val MAX_TEXT = 200
    private const val MS_PER_SECOND = 1000.0

    private val WHITESPACE = Regex("\\s+")
    private val EXTENSION = Regex("\\.[^.]+$")
    private val UNDERSCORES = Regex("_+")
    private val ARTIST_TITLE_SEPARATOR = Regex("^(.+?)\\s+[-\\u2013\\u2014]\\s+(.+)$")

    private val ORDER =
        Comparator<WebLibraryEntry> { a, b ->
            val byAdded = a.addedAt.compareTo(b.addedAt)
            if (byAdded != 0) byAdded else a.name.lowercase().compareTo(b.name.lowercase())
        }

    /** Clave estable: nombre normalizado (NFC, sin espacios extremos, minúsculas) + tamaño. */
    fun cloudKey(
        name: String,
        size: Long,
    ): String {
        val normalized = Normalizer.normalize(name.trim(), Normalizer.Form.NFC)
        return normalized.lowercase() + "|" + size.coerceAtLeast(0L)
    }

    private fun cleanText(
        value: String?,
        max: Int = MAX_TEXT,
    ): String = (value ?: "").replace(WHITESPACE, " ").trim().take(max)

    /** Título aproximado desde el nombre de archivo, como `parseFileName().title` del reproductor web. */
    internal fun titleFromFileName(name: String): String {
        val clean = name.trim()
        val base =
            clean.replace(EXTENSION, "")
                .replace(UNDERSCORES, " ")
                .replace(WHITESPACE, " ")
                .trim()
        val match = ARTIST_TITLE_SEPARATOR.find(base)
        return when {
            base.isEmpty() -> clean.ifEmpty { "Sin título" }
            match != null -> match.groupValues[2].trim()
            else -> base
        }
    }

    /** Construye una entrada normalizada; devuelve null si no hay nombre o tamaño válidos. */
    @Suppress("LongParameterList")
    fun entry(
        name: String,
        size: Long,
        lastModified: Long,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        addedAt: Long,
    ): WebLibraryEntry? {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || size <= 0L) return null
        val cleanTitle =
            cleanText(title)
                .ifEmpty { cleanText(titleFromFileName(cleanName)) }
                .ifEmpty { cleanText(cleanName) }
        val seconds = if (durationMs > 0L) durationMs / MS_PER_SECOND else 0.0
        return WebLibraryEntry(
            key = cloudKey(cleanName, size),
            name = cleanName,
            size = size,
            lastModified = lastModified.coerceAtLeast(0L),
            title = cleanTitle,
            artist = cleanText(artist),
            album = cleanText(album),
            duration = Math.round(seconds * MS_PER_SECOND) / MS_PER_SECOND,
            addedAt = addedAt.coerceAtLeast(0L),
        )
    }

    private fun entryFromJson(raw: JSONObject): WebLibraryEntry? {
        val duration = raw.optDouble("duration", 0.0)
        val durationMs = if (duration.isFinite() && duration > 0.0) Math.round(duration * MS_PER_SECOND) else 0L
        return entry(
            name = raw.optString("name", ""),
            size = raw.optLong("size", 0L),
            lastModified = raw.optLong("lastModified", 0L),
            title = raw.optString("title", ""),
            artist = raw.optString("artist", ""),
            album = raw.optString("album", ""),
            durationMs = durationMs,
            addedAt = raw.optLong("addedAt", 0L),
        )
    }

    /** Lee el JSON con tolerancia a datos corruptos o incompletos, igual que `parseCloudLibrary`. */
    fun parse(json: String?): List<WebLibraryEntry> {
        val root =
            json?.takeIf { it.isNotBlank() }
                ?.let { text -> runCatching { JSONObject(text) }.getOrNull() }
                ?: return emptyList()
        val tracks = root.optJSONArray("tracks") ?: JSONArray()
        val result = ArrayList<WebLibraryEntry>(tracks.length())
        val seen = HashSet<String>()
        for (index in 0 until tracks.length()) {
            val raw = tracks.optJSONObject(index)
            val entry = raw?.let { entryFromJson(it) }
            if (entry != null && seen.add(entry.key)) result.add(entry)
        }
        return result
    }

    private fun toJson(
        entries: List<WebLibraryEntry>,
        updatedAt: Long,
    ): String {
        val tracks = JSONArray()
        entries.forEach { entry ->
            val item = JSONObject()
            item.put("key", entry.key)
            item.put("name", entry.name)
            item.put("size", entry.size)
            item.put("lastModified", entry.lastModified)
            item.put("title", entry.title)
            item.put("artist", entry.artist)
            item.put("album", entry.album)
            item.put("duration", entry.duration)
            item.put("addedAt", entry.addedAt)
            tracks.put(item)
        }
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("updatedAt", updatedAt)
        root.put("tracks", tracks)
        return root.toString()
    }

    private fun utf8Bytes(json: String): Int = json.toByteArray(Charsets.UTF_8).size

    /** Conserva las entradas más recientes si la lista completa no cabe en el presupuesto. */
    private fun fitBudget(
        sorted: List<WebLibraryEntry>,
        updatedAt: Long,
    ): List<WebLibraryEntry> {
        if (utf8Bytes(toJson(sorted, updatedAt)) <= MAX_BYTES) return sorted
        var low = 0
        var high = sorted.size - 1
        while (low < high) {
            val mid = (low + high) / 2
            if (utf8Bytes(toJson(sorted.subList(mid, sorted.size), updatedAt)) <= MAX_BYTES) {
                high = mid
            } else {
                low = mid + 1
            }
        }
        return sorted.subList(low, sorted.size)
    }

    /**
     * Fusiona [local] con el JSON existente de la cuenta.
     * - Las entradas locales pisan los metadatos de su misma clave, pero conservan el `addedAt` previo.
     * - Las entradas de la nube que no están en el teléfono (añadidas en otro PC) se conservan.
     * - Si el resultado no cambia, `changed` es false y no se escribe nada.
     */
    fun merge(
        existingJson: String?,
        local: List<WebLibraryEntry>,
        now: Long,
    ): WebLibraryMerge {
        val existing = parse(existingJson)
        val merged = LinkedHashMap<String, WebLibraryEntry>()
        existing.forEach { merged[it.key] = it }
        local.forEach { incoming ->
            val prior = merged[incoming.key]
            val addedAt = if (prior != null && prior.addedAt > 0L) prior.addedAt else incoming.addedAt
            // El teléfono no conoce la fecha de modificación real: si el PC ya la publicó, se conserva.
            val lastModified =
                if (incoming.lastModified == 0L && prior != null && prior.lastModified > 0L) {
                    prior.lastModified
                } else {
                    incoming.lastModified
                }
            merged[incoming.key] =
                if (incoming.addedAt == addedAt && incoming.lastModified == lastModified) {
                    incoming
                } else {
                    incoming.copy(addedAt = addedAt, lastModified = lastModified)
                }
        }
        val sorted = merged.values.sortedWith(ORDER)
        val fitted = fitBudget(sorted, now)
        val changed = existing.sortedWith(ORDER) != fitted
        if (!changed) return WebLibraryMerge(existingJson ?: toJson(existing, now), false, existing.size)
        return WebLibraryMerge(toJson(fitted, now), true, fitted.size)
    }
}

/** Obtiene las entradas `webLibrary` a partir de la biblioteca local que muestra la app. */
object WebLibrarySource {
    private const val MS_PER_SECOND = 1000L
    private const val MILLIS_THRESHOLD = 100_000_000_000L

    /** Nombre de archivo a partir de una ruta física; vacío para URIs content:// o URLs. */
    fun fileNameFromPath(path: String): String {
        if (path.isBlank() || path.startsWith("content:", ignoreCase = true) || path.startsWith("http", ignoreCase = true)) {
            return ""
        }
        return path.substringAfterLast('/').substringAfterLast('\\')
    }

    /** Nombre de archivo real de una pista local (MediaStore o SAF). */
    fun fileNameOf(
        song: MediaModel,
        safNames: Map<Long, String> = emptyMap(),
    ): String {
        val fromPath = fileNameFromPath(song.path)
        return fromPath.ifEmpty { safNames[song.id].orEmpty() }
    }

    fun entriesFromSongs(
        songs: List<MediaModel>,
        safNames: Map<Long, String> = emptyMap(),
        now: Long = System.currentTimeMillis(),
    ): List<WebLibraryEntry> {
        val result = ArrayList<WebLibraryEntry>(songs.size)
        val seen = HashSet<String>()
        songs.forEach { song ->
            if (song.realSourceName.isNotBlank() && !song.realSourceName.equals(LocalMusicMapper.REAL_SOURCE, ignoreCase = true)) {
                return@forEach
            }
            val addedMs = if (song.dateAdded > MILLIS_THRESHOLD) song.dateAdded else song.dateAdded * MS_PER_SECOND
            val entry =
                WebLibraryCodec.entry(
                    name = fileNameOf(song, safNames),
                    size = song.size,
                    lastModified = 0L,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    durationMs = song.duration,
                    addedAt = if (addedMs > 0L) addedMs else now,
                ) ?: return@forEach
            if (seen.add(entry.key)) result.add(entry)
        }
        return result
    }
}

/**
 * Publica la lista local en `users/{uid}.webLibrary` mediante un `set(merge)` que solo
 * toca ese campo (respeta perfil, reglas de identidad y el resto del documento).
 */
class FirestoreWebLibraryUploader(
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() },
) {
    private suspend fun <T> Task<T>.awaitResult(): Result<T> =
        suspendCancellableCoroutine { continuation ->
            addOnCompleteListener { task ->
                if (!continuation.isActive) return@addOnCompleteListener
                if (task.isSuccessful) {
                    continuation.resume(Result.success(task.result))
                } else {
                    val error = task.exception ?: IllegalStateException("Error de Firestore")
                    continuation.resume(Result.failure(error))
                }
            }
        }

    /** Devuelve true si escribió una lista nueva en la cuenta. Nunca lanza errores de red o permisos. */
    suspend fun sync(
        uid: String,
        local: List<WebLibraryEntry>,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (uid.isBlank() || local.isEmpty()) return false
        val docRef = firestoreProvider().collection(COLLECTION).document(uid)
        val docResult = docRef.get().awaitResult()
        val data = docResult.getOrNull()?.data
        val writeResult =
            when {
                data == null || data[DISABLED_FIELD] == true -> null
                else -> {
                    val existing = data[WEB_LIBRARY_FIELD] as? String
                    val merged = WebLibraryCodec.merge(existing, local, now)
                    if (merged.changed) {
                        docRef.set(mapOf(WEB_LIBRARY_FIELD to merged.json), SetOptions.merge()).awaitResult()
                    } else {
                        null
                    }
                }
            }
        docResult.exceptionOrNull()?.let { error ->
            AppLog.w(TAG, "Biblioteca web no leída (${error.javaClass.simpleName})")
        }
        writeResult?.exceptionOrNull()?.let { error ->
            AppLog.w(TAG, "Biblioteca web no sincronizada (${error.javaClass.simpleName})")
        }
        return writeResult?.isSuccess == true
    }

    /** Lee la biblioteca local del dispositivo y la publica; nunca lanza errores. */
    suspend fun syncLocalLibrary(
        uid: String,
        songs: List<MediaModel>,
        localMusic: LocalMusicRepository,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (uid.isBlank() || songs.isEmpty()) return false
        val entries =
            runCatching {
                val safNames =
                    if (localMusic.hasSafUris()) {
                        localMusic.loadSafTracks().associate { it.id to it.displayName }
                    } else {
                        emptyMap()
                    }
                WebLibrarySource.entriesFromSongs(songs, safNames, now)
            }.getOrElse { error ->
                AppLog.w(TAG, "Biblioteca local no leída (${error.javaClass.simpleName})")
                emptyList()
            }
        return entries.isNotEmpty() && sync(uid, entries, now)
    }

    companion object {
        private const val TAG = "WebLibrarySync"
        private const val COLLECTION = "users"
        private const val WEB_LIBRARY_FIELD = "webLibrary"
        private const val DISABLED_FIELD = "disabled"
    }
}
