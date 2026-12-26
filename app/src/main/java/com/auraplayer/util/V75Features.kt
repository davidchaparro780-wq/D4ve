package com.auraplayer.util

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.LyricLine
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.Random
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// 1) Continuidad total de sesión: posición por dispositivo de salida
// ---------------------------------------------------------------------------

/**
 * Claves de salida de audio para recordar la posición de reproducción por dispositivo
 * (altavoz, auriculares, Bluetooth...). Funciones puras + store de preferencias.
 */
object PlaybackExtras {
    fun normalizeOutputKey(raw: String?): String {
        val cleaned = raw.orEmpty().trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9áéíóúüñ]+"), "_")
            .trim('_')
        return cleaned.ifBlank { "default" }
    }

    /** Si la pista restaurada coincide con la posición guardada para la salida actual, esa manda. */
    fun resolveStartPosition(
        savedPositionMs: Long,
        savedEntryId: Long,
        savedCurrentId: Long,
        outputPositionMs: Long?
    ): Long {
        if (outputPositionMs != null && outputPositionMs >= 0L && savedEntryId > 0L && savedEntryId == savedCurrentId) {
            return outputPositionMs
        }
        return savedPositionMs.coerceAtLeast(0L)
    }

    /** Clave estable del dispositivo de salida activo (Bluetooth, cable, USB o altavoz). */
    fun currentOutputKey(context: Context): String {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return "default"
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val supportedTypes = buildSet {
                add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(AudioDeviceInfo.TYPE_BLE_HEADSET)
                    add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
                }
                add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
                add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
                add(AudioDeviceInfo.TYPE_USB_HEADSET)
                add(AudioDeviceInfo.TYPE_USB_DEVICE)
            }
            val active = devices.firstOrNull { device -> device.type in supportedTypes }
            if (active != null) {
                val product = active.productName?.toString().orEmpty()
                val address = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        @Suppress("DEPRECATION")
                        active.address?.takeIf { active.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                    } else {
                        null
                    }
                } catch (_: Throwable) {
                    null
                }
                normalizeOutputKey("t${active.type}_${address ?: product}")
            } else {
                "speaker"
            }
        } catch (_: Throwable) {
            "default"
        }
    }
}

/** Guarda posiciones por salida de audio: outputKey -> entryId -> positionMs. */
class OutputPositionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dave_output_positions", Context.MODE_PRIVATE)

    fun save(outputKey: String, entryId: Long, positionMs: Long) {
        if (entryId <= 0L || positionMs < 0L) return
        try {
            val key = PlaybackExtras.normalizeOutputKey(outputKey)
            val root = JSONObject(prefs.getString(KEY_MAP, "{}") ?: "{}")
            val outObj = root.optJSONObject(key) ?: JSONObject()
            outObj.put(entryId.toString(), positionMs)
            // Limita a 30 pistas por salida para no crecer sin control.
            if (outObj.length() > 30) {
                val keys = outObj.keys().asSequence().toList()
                keys.drop(30).forEach { outObj.remove(it) }
            }
            root.put(key, outObj)
            prefs.edit().putString(KEY_MAP, root.toString()).apply()
        } catch (e: Exception) {
            AppLog.w("OutputPositionStore", "No se pudo guardar posición por salida", e)
        }
    }

    fun load(outputKey: String, entryId: Long): Long? {
        if (entryId <= 0L) return null
        return try {
            val key = PlaybackExtras.normalizeOutputKey(outputKey)
            val root = JSONObject(prefs.getString(KEY_MAP, "{}") ?: "{}")
            val outObj = root.optJSONObject(key) ?: return null
            if (!outObj.has(entryId.toString())) return null
            outObj.optLong(entryId.toString(), -1L).takeIf { it >= 0L }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val KEY_MAP = "positions_by_output_v1"
    }
}

// ---------------------------------------------------------------------------
// 2) Mezclas diarias "Para ti"
// ---------------------------------------------------------------------------

data class DailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val songIds: List<Long>
)

object DailyMixesLogic {
    fun epochDay(nowMs: Long): Long = Math.floorDiv(nowMs, 86_400_000L)

    /** Inicio del día actual: semilla estable para que las mezclas no cambien durante el día. */
    fun daySeed(nowMs: Long): Long = epochDay(nowMs) * 86_400_000L

    fun stableShuffle(ids: List<Long>, seed: Long): List<Long> =
        ids.shuffled(Random(seed))

    /**
     * Genera hasta 4 mezclas diarias deterministas a partir de la biblioteca,
     * favoritos, contador de reproducciones e historial reciente.
     */
    fun generate(
        songs: List<MediaModel>,
        favoriteIds: Set<Long>,
        playCounts: Map<Long, Int>,
        recentlyPlayedIds: List<Long>,
        seed: Long,
        maxPerMix: Int = 20
    ): List<DailyMix> {
        if (songs.isEmpty() || maxPerMix <= 0) return emptyList()
        val limit = maxPerMix.coerceAtLeast(1)
        val byId = songs.associateBy { it.id }
        val allIds = songs.map { it.id }
        val recentSet = recentlyPlayedIds.toSet()

        fun pick(candidates: List<Long>, mixSeed: Long, fillFrom: List<Long> = allIds): List<Long> {
            val picked = candidates.distinct().filter { it in byId }.toMutableList()
            if (picked.size < limit) {
                val extra = fillFrom.filter { it !in picked }
                picked.addAll(extra)
            }
            return stableShuffle(picked, mixSeed).take(limit)
        }

        val mixes = mutableListOf<DailyMix>()
        val day = epochDay(seed)

        // Mix 1: favoritas + más escuchadas
        val favList = songs.filter { it.id in favoriteIds }.map { it.id }
        val topPlayed = songs.sortedWith(
            compareByDescending<MediaModel> { playCounts[it.id] ?: 0 }.thenBy { it.title.lowercase(Locale.ROOT) }
        ).map { it.id }
        val mix1Candidates = (favList + topPlayed).distinct()
        val mix1 = pick(mix1Candidates, seed xor 0x11L)
        mixes += DailyMix(
            id = "daily_${day}_1",
            title = "Mix 1 · Tus favoritas",
            subtitle = if (favList.isNotEmpty()) "Tus joyas y lo que más suena" else "Lo que más suena en tu biblioteca",
            songIds = mix1
        )

        // Mix 2: redescubrimiento (poco escuchadas / no recientes)
        val rediscover = songs.filter { it.id !in recentSet }
            .sortedBy { playCounts[it.id] ?: 0 }
            .map { it.id }
        val mix2 = pick(rediscover, seed xor 0x22L)
        mixes += DailyMix(
            id = "daily_${day}_2",
            title = "Mix 2 · Redescubre",
            subtitle = "Canciones que llevan tiempo sin sonar",
            songIds = mix2
        )

        // Mix 3: afinidad por artista/álbum
        val affinitySeeds = (favList.ifEmpty { topPlayed.take(5) }).mapNotNull { byId[it] }
        val seedArtists = affinitySeeds.map { norm(it.artist) }.filter { it.isNotBlank() }.toSet()
        val seedAlbums = affinitySeeds.map { norm(it.album) }.filter { it.isNotBlank() }.toSet()
        val affinityCandidates = songs.filter { song ->
            norm(song.artist) in seedArtists || norm(song.album) in seedAlbums
        }.map { it.id }
        val mix3 = pick(affinityCandidates, seed xor 0x33L)
        val topArtist = affinitySeeds.groupingBy { it.artist.trim() }.eachCount()
            .maxByOrNull { it.value }?.key?.takeIf { it.isNotBlank() }
        mixes += DailyMix(
            id = "daily_${day}_3",
            title = "Mix 3 · Mismo rollo",
            subtitle = if (topArtist != null) "Por tu afinidad con $topArtist" else "Artistas y álbumes que te gustan",
            songIds = mix3
        )

        // Mix 4: descubrimiento diario (determinista, evita repetir lo ya puesto)
        val used = (mix1 + mix2 + mix3).toSet()
        val remaining = allIds.filter { it !in used }.ifEmpty { allIds }
        val mix4 = pick(remaining, seed xor 0x44L)
        mixes += DailyMix(
            id = "daily_${day}_4",
            title = "Mix 4 · Descubrimiento",
            subtitle = "Una selección distinta cada día",
            songIds = mix4
        )

        return mixes.filter { it.songIds.isNotEmpty() }
    }

    private fun norm(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}

/** Historial liviano de uso de las mezclas diarias. */
object MixHistoryStore {
    private const val PREFS = "dave_daily_mixes"
    private const val KEY_PREFIX = "mix_count_"
    private const val KEY_LAST_PREFIX = "mix_last_"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun recordPlayed(context: Context, mixId: String, nowMs: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        p.edit()
            .putInt(KEY_PREFIX + mixId, p.getInt(KEY_PREFIX + mixId, 0) + 1)
            .putLong(KEY_LAST_PREFIX + mixId, nowMs)
            .apply()
    }

    fun playCount(context: Context, mixId: String): Int =
        prefs(context).getInt(KEY_PREFIX + mixId, 0)

    fun lastPlayedMs(context: Context, mixId: String): Long =
        prefs(context).getLong(KEY_LAST_PREFIX + mixId, 0L)
}

// ---------------------------------------------------------------------------
// 3) Portabilidad de playlists: M3U8, XSPF y texto para compartir
// ---------------------------------------------------------------------------

data class PortablePlaylistTrack(
    val songId: Long? = null,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val location: String = ""
)

data class PortablePlaylist(
    val name: String,
    val tracks: List<PortablePlaylistTrack> = emptyList()
)

object PlaylistPortability {
    fun xmlEscape(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    fun xmlUnescape(raw: String): String {
        if ('&' !in raw) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '&') {
                val end = raw.indexOf(';', i + 1)
                if (end in (i + 2)..(i + 10)) {
                    val entity = raw.substring(i + 1, end)
                    val decoded: String? = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity.startsWith("#x") || entity.startsWith("#X") ->
                            entity.substring(2).toIntOrNull(16)?.let { code -> String(Character.toChars(code)) }
                        entity.startsWith("#") ->
                            entity.substring(1).toIntOrNull()?.let { code -> String(Character.toChars(code)) }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = end + 1
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    fun fromMedia(name: String, songIds: List<Long>, songs: List<MediaModel>): PortablePlaylist {
        val byId = songs.associateBy { it.id }
        val tracks = songIds.mapNotNull { id ->
            val song = byId[id] ?: return@mapNotNull null
            PortablePlaylistTrack(
                songId = song.id,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.duration,
                location = song.path.ifBlank { song.uri.toString() }
            )
        }
        return PortablePlaylist(name = name, tracks = tracks)
    }

    fun encodeXspf(playlist: PortablePlaylist): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<playlist version=\"1\" xmlns=\"http://xspf.org/ns/0/\">\n")
        sb.append("  <title>").append(xmlEscape(playlist.name)).append("</title>\n")
        sb.append("  <trackList>\n")
        playlist.tracks.forEach { track ->
            sb.append("    <track>\n")
            sb.append("      <title>").append(xmlEscape(track.title)).append("</title>\n")
            if (track.artist.isNotBlank()) sb.append("      <creator>").append(xmlEscape(track.artist)).append("</creator>\n")
            if (track.album.isNotBlank()) sb.append("      <album>").append(xmlEscape(track.album)).append("</album>\n")
            if (track.durationMs > 0L) sb.append("      <duration>").append(track.durationMs).append("</duration>\n")
            if (track.location.isNotBlank()) {
                sb.append("      <location>").append(xmlEscape(track.location)).append("</location>\n")
            }
            sb.append("    </track>\n")
        }
        sb.append("  </trackList>\n")
        sb.append("</playlist>\n")
        return sb.toString()
    }

    private fun tagText(block: String, tag: String): String {
        val match = Regex("(?s)<$tag(?:\\s[^>]*)?>(.*?)</$tag>").find(block) ?: return ""
        val raw = match.groupValues[1]
            .replace(Regex("(?s)<!\\[CDATA\\[(.*?)]]>")) { it.groupValues[1] }
            .trim()
        return xmlUnescape(raw)
    }

    fun parseXspf(xml: String): PortablePlaylist? {
        if (xml.isBlank()) return null
        val firstTrackIdx = xml.indexOf("<track", ignoreCase = true)
        val header = if (firstTrackIdx >= 0) xml.substring(0, firstTrackIdx) else xml
        val name = tagText(header, "title").ifBlank { "Lista importada" }
        val trackBlocks = Regex("(?s)<track(?:\\s[^>]*)?>(.*?)</track>").findAll(xml).map { it.groupValues[1] }.toList()
        val tracks = trackBlocks.map { block ->
            val location = tagText(block, "location")
            PortablePlaylistTrack(
                title = tagText(block, "title").ifBlank { location.substringAfterLast('/') },
                artist = tagText(block, "creator").ifBlank { tagText(block, "artist") },
                album = tagText(block, "album"),
                durationMs = tagText(block, "duration").toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                location = location
            )
        }.filter { it.title.isNotBlank() || it.location.isNotBlank() }
        if (tracks.isEmpty() && name.isBlank()) return null
        return PortablePlaylist(name = name, tracks = tracks)
    }

    fun buildM3u8(name: String, tracks: List<PortablePlaylistTrack>): String {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        sb.append("#PLAYLIST:").append(name.replace('\n', ' ').trim()).append('\n')
        tracks.forEach { track ->
            val seconds = (track.durationMs / 1000L).coerceAtLeast(0L)
            val meta = if (track.artist.isNotBlank()) "${track.artist} - ${track.title}" else track.title
            sb.append("#EXTINF:").append(seconds).append(',').append(meta.replace('\n', ' ')).append('\n')
            track.songId?.takeIf { it > 0L }?.let { sb.append("#DAVE-ID:").append(it).append('\n') }
            val loc = track.location.ifBlank {
                track.songId?.takeIf { it > 0L }?.let { "dave://track/$it" } ?: ""
            }
            if (loc.isNotBlank()) sb.append(loc).append('\n')
        }
        return sb.toString()
    }

    fun shareText(name: String, tracks: List<PortablePlaylistTrack>): String {
        val sb = StringBuilder()
        sb.append("◆ ").append(name).append(" — DaVE Player\n")
        tracks.forEachIndexed { index, track ->
            sb.append(index + 1).append(". ").append(track.title)
            if (track.artist.isNotBlank()) sb.append(" — ").append(track.artist)
            sb.append('\n')
        }
        return sb.toString().trim()
    }

    fun matchToSongs(playlist: PortablePlaylist, songs: List<MediaModel>): List<Long> {
        if (songs.isEmpty()) return emptyList()
        val byLoc = songs.associateBy { it.path.ifBlank { it.uri.toString() }.trim() }
        val byId = songs.associateBy { it.id }
        val result = mutableListOf<Long>()
        playlist.tracks.forEach { track ->
            val directId = track.songId?.takeIf { it > 0L && byId.containsKey(it) }
            val byLocation = track.location.trim().takeIf { it.isNotBlank() }?.let { loc ->
                byLoc[loc]?.id ?: songs.firstOrNull { song ->
                    val uri = song.uri.toString()
                    uri == loc || uri.endsWith(loc) || loc.endsWith(song.path.ifBlank { uri })
                }?.id
            }
            val nTitle = normalizeForMatch(track.title)
            val nArtist = normalizeForMatch(track.artist)
            val byTitle = if (nTitle.isNotBlank()) {
                val exact = songs.filter { song ->
                    normalizeForMatch(song.title) == nTitle &&
                        (nArtist.isBlank() || normalizeForMatch(song.artist) == nArtist)
                }
                (exact.firstOrNull() ?: songs.firstOrNull { normalizeForMatch(it.title) == nTitle })?.id
            } else null
            val matched = directId ?: byLocation ?: byTitle
            if (matched != null && matched !in result) result.add(matched)
        }
        return result
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9áéíóúüñ\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

// ---------------------------------------------------------------------------
// 4) Bloqueo de app (huella/PIN) y modo restringido
// ---------------------------------------------------------------------------

data class AppLockConfig(
    val enabled: Boolean = false,
    val pinHash: String = "",
    val timeoutSec: Int = 0,
    val restrictedMode: Boolean = false
) {
    val hasCredential: Boolean get() = pinHash.isNotBlank()
}

object AppLockLogic {
    private const val LEGACY_SALT = "dave-v75-lock"
    private const val PBKDF2_SCHEME = "pbkdf2"
    private const val PBKDF2_PREFIX = "pbkdf2\$"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_SALT_BYTES = 16
    private const val PBKDF2_KEY_BITS = 256
    private const val MIN_PBKDF2_ITERATIONS = 10_000
    private const val MAX_PBKDF2_ITERATIONS = 2_000_000
    private val secureRandom = SecureRandom()

    fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }

    /**
     * Genera un hash PBKDF2WithHmacSHA256 con sal aleatoria por registro.
     * Formato: pbkdf2$<iteraciones>$<salBase64>$<hashBase64>.
     */
    fun hashPin(pin: String, salt: String = LEGACY_SALT): String {
        val saltBytes = if (salt == LEGACY_SALT) {
            ByteArray(PBKDF2_SALT_BYTES).also { secureRandom.nextBytes(it) }
        } else {
            salt.toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
                ?: ByteArray(PBKDF2_SALT_BYTES).also { secureRandom.nextBytes(it) }
        }
        val derived = derivePbkdf2(pin, saltBytes, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val encoder = Base64.getEncoder()
        return "$PBKDF2_SCHEME\$$PBKDF2_ITERATIONS\$${encoder.encodeToString(saltBytes)}\$${encoder.encodeToString(derived)}"
    }

    /** Hash SHA-256 legacy de una sola pasada; solo se usa para verificar credenciales antiguas. */
    private fun legacyHashPin(pin: String, salt: String = LEGACY_SALT): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun isLegacyHash(storedHash: String): Boolean =
        storedHash.isNotBlank() && !storedHash.startsWith(PBKDF2_PREFIX)

    fun needsRehash(storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        if (!storedHash.startsWith(PBKDF2_PREFIX)) return true
        val iterations = storedHash.split('$').getOrNull(1)?.toIntOrNull() ?: return true
        return iterations < PBKDF2_ITERATIONS
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || pin.isBlank()) return false
        if (storedHash.startsWith(PBKDF2_PREFIX)) return verifyPbkdf2(pin, storedHash)
        val candidate = legacyHashPin(pin).toByteArray(Charsets.UTF_8)
        val stored = storedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(candidate, stored)
    }

    /**
     * Verifica el PIN y devuelve un hash nuevo si el almacenado es legacy
     * o usa menos iteraciones que el esquema actual; devuelve null si no
     * verifica o si ya está actualizado.
     */
    fun verifyPinAndRehash(pin: String, storedHash: String): String? {
        if (!verifyPin(pin, storedHash)) return null
        return if (needsRehash(storedHash)) hashPin(pin) else null
    }

    private fun verifyPbkdf2(pin: String, storedHash: String): Boolean {
        return try {
            val parts = storedHash.split('$')
            if (parts.size != 4 || parts[0] != PBKDF2_SCHEME) return false
            val iterations = parts[1].toIntOrNull() ?: return false
            if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) return false
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[2])
            val expected = decoder.decode(parts[3])
            if (salt.isEmpty() || salt.size > 64 || expected.size !in 16..64) return false
            val actual = derivePbkdf2(pin, salt, iterations, expected.size * 8)
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }

    private fun derivePbkdf2(pin: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Decide si la app debe pedir desbloqueo al volver a primer plano.
     * lastBackgroundAt = 0 indica arranque en frío (bloquea siempre si está activo).
     */
    fun shouldLock(
        enabled: Boolean,
        hasCredential: Boolean,
        lastBackgroundAt: Long,
        nowMs: Long,
        timeoutSec: Int,
        bypassNext: Boolean = false
    ): Boolean {
        if (!enabled || !hasCredential || bypassNext) return false
        if (lastBackgroundAt <= 0L) return true
        val elapsed = (nowMs - lastBackgroundAt).coerceAtLeast(0L)
        val timeoutMs = timeoutSec.coerceAtLeast(0).toLong() * 1000L
        return elapsed >= timeoutMs
    }

    /** En modo restringido (invitados/niños) solo se permite Biblioteca y Videos. */
    fun isTabAllowed(tab: Int, restricted: Boolean): Boolean = !restricted || tab == 0 || tab == 2

    fun isDestructiveActionAllowed(restricted: Boolean): Boolean = !restricted

    fun isDownloadsAllowed(restricted: Boolean): Boolean = !restricted

    fun isSensitiveScreenAllowed(restricted: Boolean): Boolean = !restricted
}

class AppLockStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dave_app_lock", Context.MODE_PRIVATE)

    fun config(): AppLockConfig = AppLockConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        pinHash = prefs.getString(KEY_PIN_HASH, "").orEmpty(),
        timeoutSec = prefs.getInt(KEY_TIMEOUT, 0),
        restrictedMode = prefs.getBoolean(KEY_RESTRICTED, false)
    )

    fun setEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()

    fun setPin(pin: String) {
        prefs.edit().putString(KEY_PIN_HASH, AppLockLogic.hashPin(pin)).apply()
    }

    /** Verifica el PIN guardado y migra hashes legacy a PBKDF2 tras un acierto. */
    fun verifyPin(pin: String): Boolean {
        val stored = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        if (!AppLockLogic.verifyPin(pin, stored)) return false
        if (AppLockLogic.needsRehash(stored)) {
            prefs.edit().putString(KEY_PIN_HASH, AppLockLogic.hashPin(pin)).apply()
        }
        return true
    }

    fun setTimeoutSec(sec: Int) {
        prefs.edit().putInt(KEY_TIMEOUT, sec.coerceIn(0, 3600)).apply()
    }

    fun setRestrictedMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RESTRICTED, enabled).apply()
    }

    fun lastBackgroundAt(): Long = prefs.getLong(KEY_LAST_BG, 0L)

    fun markBackground(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_BG, nowMs).apply()
    }

    fun clearBackground() {
        prefs.edit().remove(KEY_LAST_BG).apply()
    }

    companion object {
        private const val KEY_ENABLED = "lock_enabled"
        private const val KEY_PIN_HASH = "lock_pin_hash"
        private const val KEY_TIMEOUT = "lock_timeout_sec"
        private const val KEY_RESTRICTED = "restricted_mode"
        private const val KEY_LAST_BG = "last_background_at"
    }
}

// ---------------------------------------------------------------------------
// 5) Retardo de letras sincronizadas (±0.5 s)
// ---------------------------------------------------------------------------

object LyricsOffsetLogic {
    const val STEP_MS = 500L
    const val MAX_ABS_MS = 5000L
    const val FONT_STEP = 0.15f
    const val MIN_FONT_MULTIPLIER = 1.0f
    const val MAX_FONT_MULTIPLIER = 1.6f

    fun adjust(currentMs: Long, deltaMs: Long = STEP_MS): Long =
        (currentMs + deltaMs).coerceIn(-MAX_ABS_MS, MAX_ABS_MS)

    /** Tamaño de letra por pista: pasos de 0,15 entre 1,0 y 1,6. */
    fun adjustFontSize(current: Float, delta: Float = FONT_STEP): Float =
        normalizeFontSize(current + delta)

    fun normalizeFontSize(raw: Float): Float {
        if (!raw.isFinite()) return MIN_FONT_MULTIPLIER
        return raw.coerceIn(MIN_FONT_MULTIPLIER, MAX_FONT_MULTIPLIER)
    }

    /** Posición efectiva usada para localizar la línea activa. */
    fun effectivePosition(positionMs: Long, offsetMs: Long): Long =
        (positionMs - offsetMs).coerceAtLeast(0L)

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (lines.isEmpty()) return -1
        val pos = effectivePosition(positionMs, offsetMs)
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= pos) idx = i else break
        }
        return idx.coerceAtLeast(0)
    }

    fun activeLine(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): LyricLine? {
        val idx = activeLineIndex(lines, positionMs, offsetMs)
        return lines.getOrNull(idx)
    }

    /**
     * Posición de reproducción que activa una línea con el retardo configurado.
     * Si offset > 0 la línea suena más tarde, por lo que hay que avanzar el tiempo.
     */
    fun seekPositionForLine(lineTimeMs: Long, offsetMs: Long): Long =
        (lineTimeMs + offsetMs).coerceAtLeast(0L)

    /**
     * Clave estable por pista para retardo de letras. Evita colisiones entre pistas
     * online (todas con id = -1) usando su identificador crudo o título/artista/duración.
     */
    fun trackKey(
        id: Long,
        rawTrackId: String,
        title: String,
        artist: String,
        durationMs: Long
    ): String {
        val raw = rawTrackId.trim()
        if (raw.isNotEmpty()) return "raw_$raw"
        if (id > 0L) return "id_$id"
        val basis = buildString {
            append(title.trim().lowercase(Locale.ROOT))
            append('|')
            append(artist.trim().lowercase(Locale.ROOT))
            append('|')
            append((durationMs / 1000L).coerceAtLeast(0L))
        }
        return "fp_${Integer.toHexString(basis.hashCode())}"
    }

    fun formatOffset(offsetMs: Long): String {
        val sign = if (offsetMs > 0) "+" else if (offsetMs < 0) "-" else ""
        val abs = kotlin.math.abs(offsetMs)
        val secs = abs / 1000.0
        return if (abs % 1000L == 0L) "${sign}${abs / 1000}.0 s" else String.format(Locale.US, "%s%.1f s", sign, secs)
    }
}

class LyricsOffsetStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("dave_lyrics_offsets", Context.MODE_PRIVATE)

    fun get(songKey: String): Long = prefs.getLong("off_$songKey", 0L)

    fun set(songKey: String, offsetMs: Long) {
        val clamped = offsetMs.coerceIn(-LyricsOffsetLogic.MAX_ABS_MS, LyricsOffsetLogic.MAX_ABS_MS)
        if (clamped == 0L) prefs.edit().remove("off_$songKey").apply()
        else prefs.edit().putLong("off_$songKey", clamped).apply()
    }

    fun getFontSize(songKey: String): Float =
        LyricsOffsetLogic.normalizeFontSize(prefs.getFloat("size_$songKey", LyricsOffsetLogic.MIN_FONT_MULTIPLIER))

    fun setFontSize(songKey: String, multiplier: Float) {
        val clamped = LyricsOffsetLogic.normalizeFontSize(multiplier)
        if (clamped == LyricsOffsetLogic.MIN_FONT_MULTIPLIER) {
            prefs.edit().remove("size_$songKey").apply()
        } else {
            prefs.edit().putFloat("size_$songKey", clamped).apply()
        }
    }
}

// ---------------------------------------------------------------------------
// 6) Descargas inteligentes
// ---------------------------------------------------------------------------

object DownloadSmartRules {
    fun effectiveMaxConcurrent(raw: Int): Int = raw.coerceIn(1, 4)

    fun canStartNext(activeCount: Int, maxConcurrent: Int, isOnline: Boolean): Boolean =
        isOnline && activeCount < effectiveMaxConcurrent(maxConcurrent)

    fun isWifiOnlyBlocked(wifiOnly: Boolean, isOnWifi: Boolean): Boolean = wifiOnly && !isOnWifi

    fun retryDelayMs(attempt: Int, baseMs: Long = 3000L, capMs: Long = 30_000L): Long {
        val safeAttempt = attempt.coerceAtLeast(1)
        var delay = baseMs
        repeat(safeAttempt - 1) { delay = (delay * 2).coerceAtMost(capMs) }
        return delay.coerceAtMost(capMs)
    }

    fun shouldAutoRetry(
        autoRetryEnabled: Boolean,
        attempt: Int,
        maxAttempts: Int = 2,
        hasNetwork: Boolean,
        isRestrictedError: Boolean
    ): Boolean = autoRetryEnabled && !isRestrictedError && hasNetwork && attempt < maxAttempts

    fun isRestrictedErrorMessage(message: String): Boolean {
        val lower = message.lowercase(Locale.ROOT)
        return lower.contains("muestra") || lower.contains("preview") ||
            lower.contains("no permiti") || lower.contains("no se puede descargar") ||
            lower.contains("deshabilitada")
    }

    fun shouldAutoDownloadFavorite(
        enabled: Boolean,
        isFavorite: Boolean,
        alreadyDownloaded: Boolean,
        isLocalFile: Boolean
    ): Boolean = enabled && isFavorite && !alreadyDownloaded && !isLocalFile
}

// ---------------------------------------------------------------------------
// 7) Estilos del widget
// ---------------------------------------------------------------------------

data class WidgetPalette(
    val key: String,
    val label: String,
    val background: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int
)

object WidgetStyleLogic {
    val styles: List<WidgetPalette> = listOf(
        WidgetPalette("dark", "Nocturno", 0xFF101014.toInt(), 0xFFF1F2F4.toInt(), 0xFF9AA0A8.toInt(), 0xFFD64550.toInt()),
        WidgetPalette("oled", "OLED puro", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFA1A1AA.toInt(), 0xFFEF4444.toInt()),
        WidgetPalette("crimson", "Carmesí", 0xFF1C0B0E.toInt(), 0xFFFDE8E8.toInt(), 0xFFD6A4A8.toInt(), 0xFFFF4D5E.toInt()),
        WidgetPalette("violet", "Violeta", 0xFF150F26.toInt(), 0xFFF3E8FF.toInt(), 0xFFB9A7D9.toInt(), 0xFFA855F7.toInt()),
        WidgetPalette("light", "Claro", 0xFFF5F1E8.toInt(), 0xFF18181B.toInt(), 0xFF52525B.toInt(), 0xFFB31217.toInt())
    )

    fun styleFor(key: String?): WidgetPalette =
        styles.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: styles.first()

    fun next(currentKey: String?): WidgetPalette {
        val idx = styles.indexOfFirst { it.key.equals(currentKey?.trim(), ignoreCase = true) }
        return styles[(idx.coerceAtLeast(0) + 1) % styles.size]
    }
}

// ---------------------------------------------------------------------------
// 8) Reconocimiento musical (AudD)
// ---------------------------------------------------------------------------

data class RecognizedSong(
    val artist: String,
    val title: String,
    val album: String = "",
    val releaseDate: String = "",
    val songLink: String = "",
    val coverUrl: String = ""
) {
    fun searchQuery(): String = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
}

object MusicRecognitionLogic {
    fun parseAudDResponse(json: String): RecognizedSong? {
        return try {
            val root = JSONObject(json)
            if (!root.optString("status").equals("success", ignoreCase = true)) return null
            val result = root.opt("result")
            val obj: JSONObject = when (result) {
                is JSONObject -> result
                is JSONArray -> if (result.length() > 0) result.optJSONObject(0) else null
                else -> null
            } ?: return null
            val title = obj.optString("title").trim()
            val artist = obj.optString("artist").trim()
            if (title.isBlank() && artist.isBlank()) return null
            val album = obj.optString("album").trim()
            val release = obj.optString("release_date").trim()
            val link = obj.optString("song_link").trim()
            val apple = obj.optJSONObject("apple_music")
            val cover = apple?.optJSONObject("artwork")?.optString("url")?.trim().orEmpty()
                .ifBlank {
                    obj.optJSONObject("spotify")
                        ?.optJSONObject("album")
                        ?.optJSONArray("images")
                        ?.optJSONObject(0)
                        ?.optString("url")
                        ?.trim()
                        .orEmpty()
                }
            RecognizedSong(
                artist = artist.ifBlank { "Artista desconocido" },
                title = title.ifBlank { "Título desconocido" },
                album = album,
                releaseDate = release,
                songLink = link,
                coverUrl = cover
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Construye un WAV PCM 16-bit mono a partir de bytes PCM crudos. */
    fun buildWav(pcm: ByteArray, sampleRate: Int = 16000, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val dataSize = pcm.size
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val out = ByteArray(44 + dataSize)
        fun writeAscii(offset: Int, text: String) {
            text.toByteArray(Charsets.US_ASCII).copyInto(out, offset)
        }
        fun writeIntLe(offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value shr 8) and 0xFF).toByte()
            out[offset + 2] = ((value shr 16) and 0xFF).toByte()
            out[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }
        writeAscii(0, "RIFF")
        writeIntLe(4, 36 + dataSize)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeIntLe(16, 16)
        out[20] = 1
        out[22] = channels.toByte()
        writeIntLe(24, sampleRate)
        writeIntLe(28, byteRate)
        out[32] = blockAlign.toByte()
        out[34] = bitsPerSample.toByte()
        writeAscii(36, "data")
        writeIntLe(40, dataSize)
        pcm.copyInto(out, 44)
        return out
    }
}

// ---------------------------------------------------------------------------
// 9) Red / nube
// ---------------------------------------------------------------------------

object NetworkStateLogic {
    fun isOnWifi(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Throwable) {
            false
        }
    }

    fun isOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) } ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            false
        }
    }
}

object CloudBackupLogic {
    const val KEEP = 5
    const val PREFIX = "dave_cloud_backup_"

    fun backupFileName(stamp: String): String = "$PREFIX$stamp.json"

    fun isBackupName(name: String): Boolean =
        name.startsWith(PREFIX) && name.endsWith(".json")

    /** Nombres que deben borrarse para conservar solo las [keep] copias más recientes. */
    fun namesToPrune(names: List<String>, keep: Int = KEEP): List<String> {
        val sorted = names.filter { isBackupName(it) }.sortedDescending()
        if (sorted.size <= keep.coerceAtLeast(1)) return emptyList()
        return sorted.drop(keep.coerceAtLeast(1))
    }
}

// ---------------------------------------------------------------------------
// 10) Cola HUD: reordenar arrastrando y guardar cola como playlist
// ---------------------------------------------------------------------------

object QueueHudLogic {
    /** Índice destino al arrastrar una fila [dragDeltaY] píxeles con filas de [rowHeightPx]. */
    fun targetIndex(fromIndex: Int, dragDeltaY: Float, rowHeightPx: Float, itemCount: Int): Int {
        if (itemCount <= 0) return -1
        val from = fromIndex.coerceIn(0, itemCount - 1)
        if (rowHeightPx <= 0f || !dragDeltaY.isFinite()) return from
        val steps = (dragDeltaY / rowHeightPx).roundToInt()
        return (from + steps).coerceIn(0, itemCount - 1)
    }

    fun <T> moveItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
        val mutable = items.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    /** Selección múltiple de la cola: alterna un índice sin permitir fuera de rango. */
    fun toggleSelection(selected: Set<Int>, index: Int, itemCount: Int): Set<Int> {
        if (index !in 0 until itemCount) return selected
        return if (index in selected) selected - index else selected + index
    }

    /** Selecciona todos los índices o los deselecciona si ya estaban todos. */
    fun toggleAllSelected(selected: Set<Int>, itemCount: Int): Set<Int> {
        if (itemCount <= 0) return emptySet()
        val all = (0 until itemCount).toSet()
        return if (selected.containsAll(all)) emptySet() else all
    }

    /** Elimina varios índices de la cola de una sola vez. */
    fun <T> removeIndices(items: List<T>, indices: Set<Int>): List<T> =
        items.filterIndexed { index, _ -> index !in indices }

    /** Índice actual tras eliminar varios elementos; -1 si la cola queda vacía. */
    fun adjustedCurrentIndex(oldIndex: Int, removedIndices: Set<Int>, newSize: Int): Int {
        if (newSize <= 0) return -1
        if (oldIndex < 0) return 0.coerceAtMost(newSize - 1)
        val removedBefore = removedIndices.count { it in 0 until oldIndex }
        return (oldIndex - removedBefore).coerceIn(0, newSize - 1)
    }

    /**
     * Índice destino para "Reproducir siguiente": coloca la pista justo después
     * de la canción actual. Devuelve -1 si no aplica (sin cambio posible).
     */
    fun playNextIndex(currentIndex: Int, fromIndex: Int, itemCount: Int): Int {
        val valid =
            itemCount > 1 &&
                currentIndex in 0 until itemCount &&
                fromIndex in 0 until itemCount &&
                fromIndex != currentIndex
        return if (!valid) {
            -1
        } else if (fromIndex < currentIndex) {
            currentIndex
        } else {
            currentIndex + 1
        }
    }

    /** Mueve una pista para que suene justo después de la actual. */
    fun <T> moveToPlayNext(items: List<T>, currentIndex: Int, fromIndex: Int): List<T> {
        val target = playNextIndex(currentIndex, fromIndex, items.size)
        if (target < 0 || target !in items.indices) return items
        return moveItem(items, fromIndex, target)
    }

    /** Ids guardables en playlists locales: solo pistas locales (id > 0), sin duplicados. */
    fun localSongIds(songs: List<MediaModel>): List<Long> =
        songs.map { it.id }.filter { it > 0L }.distinct()

    /** Nombre sugerido libre de colisiones para guardar la cola actual como playlist. */
    fun suggestedPlaylistName(existingNames: List<String>): String {
        val existing = existingNames.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        if ("mi cola" !in existing) return "Mi cola"
        var n = 2
        while (n < 10_000) {
            val candidate = "Mi cola $n"
            if (candidate.lowercase(Locale.ROOT) !in existing) return candidate
            n++
        }
        return "Mi cola ${System.currentTimeMillis()}"
    }
}
