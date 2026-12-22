package com.auraplayer.data.repository

import android.content.Context
import com.auraplayer.data.model.OnlineTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Fuente única de verdad para la cadena de fuentes, cooldowns y ranking:
 * YouTube → Audius → Archive → Jamendo → Soulseek → ccMixter → Deezer (preview)
 *
 * Los cooldowns de YouTube ("youtube_search" / "youtube_player") también viven aquí,
 * de modo que la UI ("YouTube en pausa — fuentes abiertas"), el Panel del Creador
 * y YouTubeMusicRepository leen y escriben exactamente el mismo estado.
 */
object SourceChainConfig {
    val ORDERED_SOURCES = listOf(
        "YouTube",
        "Audius",
        "Archive",
        "Jamendo",
        "Soulseek",
        "ccMixter",
        "Deezer"
    )

    const val YOUTUBE_SEARCH_KEY = "youtube_search"
    const val YOUTUBE_PLAYER_KEY = "youtube_player"

    private const val PREFS_NAME = "dave_source_chain_prefs"
    private val enabledMap = ConcurrentHashMap<String, Boolean>().apply {
        ORDERED_SOURCES.forEach { put(it, true) }
    }
    /** Fuentes bloqueadas por el Creador desde la configuración remota (override sobre toggles manuales). */
    private val remoteDisabledSources = ConcurrentHashMap.newKeySet<String>()
    private val cooldownUntilMap = ConcurrentHashMap<String, Long>()
    private val cooldownReasonMap = ConcurrentHashMap<String, String>()
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    @Volatile
    var lastSourceUsed: String = "—"
        private set

    @Volatile
    private var appPrefs: android.content.SharedPreferences? = null

    fun attach(context: Context) {
        if (appPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        appPrefs = prefs
        ORDERED_SOURCES.forEach { source ->
            enabledMap[source] = prefs.getBoolean("enabled_$source", true)
        }
        _revision.value++
    }

    /** Estado efectivo: activo manualmente Y no deshabilitado remotamente por el Creador. */
    fun isEnabled(source: String): Boolean {
        val canonical = canonicalSourceName(source) ?: source
        return (enabledMap[canonical] ?: true) && canonical !in remoteDisabledSources
    }

    /** Preferencia manual del usuario/creador (sin override remoto). */
    fun isManuallyEnabled(source: String): Boolean = enabledMap[source] ?: true

    fun isRemotelyDisabled(source: String): Boolean {
        val canonical = canonicalSourceName(source) ?: source
        return canonical in remoteDisabledSources
    }

    fun remoteDisabledSources(): Set<String> = remoteDisabledSources.toSet()

    /**
     * Aplica la lista `disabledSources` de la configuración remota. Tiene prioridad
     * sobre los toggles manuales: si el Creador desactiva una fuente, deja de usarse
     * aunque el interruptor local siga encendido.
     */
    fun setRemoteDisabledSources(sources: Collection<String>) {
        val normalized = GlobalConfigLogic.normalizeDisabledSources(sources).toSet()
        if (remoteDisabledSources == normalized) return
        remoteDisabledSources.clear()
        remoteDisabledSources.addAll(normalized)
        _revision.value++
    }

    fun clearRemoteDisabledSources() {
        if (remoteDisabledSources.isEmpty()) return
        remoteDisabledSources.clear()
        _revision.value++
    }

    private fun canonicalSourceName(raw: String): String? {
        val clean = raw.trim()
        if (clean.isBlank()) return null
        return ORDERED_SOURCES.firstOrNull { it.equals(clean, ignoreCase = true) }
            ?: when (clean.lowercase()) {
                "youtube music" -> "YouTube"
                "internet archive", "archive.org" -> "Archive"
                "deezer preview", "deezer-preview" -> "Deezer"
                "soulseek p2p", "slsk" -> "Soulseek"
                "ccmixter" -> "ccMixter"
                else -> null
            }
    }

    /**
     * Comprueba si la fuente de una pista (OnlineTrack/MediaModel) está habilitada.
     * Fuentes locales/desconocidas no se bloquean nunca por la cadena online.
     */
    fun isTrackSourceEnabled(source: String, url: String = ""): Boolean {
        val detected = when {
            source.contains("local", true) || source.contains("dispositivo", true) ||
                source.contains("música local", true) || source.contains("musica local", true) -> return true
            source.contains("youtube", true) -> "YouTube"
            source.contains("audius", true) -> "Audius"
            source.contains("archive", true) -> "Archive"
            source.contains("jamendo", true) -> "Jamendo"
            source.contains("soulseek", true) || source.contains("slsk", true) -> "Soulseek"
            source.contains("ccmixter", true) -> "ccMixter"
            source.contains("deezer", true) || source.contains("tiktok", true) -> "Deezer"
            else -> detectSourceForUrl(url, "—").takeIf { it != "—" } ?: return true
        }
        return isEnabled(detected)
    }

    fun setEnabled(source: String, enabled: Boolean) {
        if (source !in ORDERED_SOURCES) return
        enabledMap[source] = enabled
        appPrefs?.edit()?.putBoolean("enabled_$source", enabled)?.apply()
        _revision.value++
    }

    fun enabledSources(): List<String> = ORDERED_SOURCES.filter { isEnabled(it) }

    fun recordSourceUsed(source: String) {
        if (source.isNotBlank()) {
            lastSourceUsed = source
            _revision.value++
        }
    }

    /** Etiqueta de fuente legible a partir de una URL de audio o de la fuente declarada. */
    fun detectSourceForUrl(url: String, fallback: String = "—"): String {
        val lower = url.lowercase()
        return when {
            lower.contains("googlevideo.com") || lower.contains("youtube.com") || lower.contains("youtu.be") -> "YouTube"
            lower.contains("audius.co") || lower.contains("api.audius") -> "Audius"
            lower.contains("archive.org") -> "Archive"
            lower.contains("jamendo.com") -> "Jamendo"
            lower.contains("ccmixter.org") -> "ccMixter"
            lower.contains("deezer.com") || lower.contains("dzcdn.net") -> "Deezer"
            lower.startsWith("slsk://") || lower.startsWith("slskd://") -> "Soulseek"
            fallback.isNotBlank() && fallback != "—" -> fallback
            else -> "—"
        }
    }

    fun isYouTubeSearchCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        isInCooldown(YOUTUBE_SEARCH_KEY, nowMs)

    fun isYouTubePlayerCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        isInCooldown(YOUTUBE_PLAYER_KEY, nowMs)

    fun isYouTubePaused(nowMs: Long = System.currentTimeMillis()): Boolean =
        youtubeCooldownRemainingMs(nowMs) > 0L

    fun setCooldown(
        source: String,
        durationMs: Long,
        reason: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        cooldownUntilMap[source] = nowMs + durationMs.coerceAtLeast(1000L)
        cooldownReasonMap[source] = reason
        _revision.value++
    }

    /** Lectura pura (no muta estado): útil para composición y pruebas. */
    fun cooldownUntilMs(source: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = cooldownUntilMap[source] ?: return 0L
        return if (until > nowMs) until else 0L
    }

    fun cooldownRemainingMs(source: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = cooldownUntilMs(source, nowMs)
        return if (until > 0L) (until - nowMs).coerceAtLeast(0L) else 0L
    }

    fun cooldownReason(source: String): String? = cooldownReasonMap[source]

    fun youtubeCooldownRemainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        maxOf(
            cooldownRemainingMs(YOUTUBE_SEARCH_KEY, nowMs),
            cooldownRemainingMs(YOUTUBE_PLAYER_KEY, nowMs)
        )

    fun youtubeCooldownReason(nowMs: Long = System.currentTimeMillis()): String? {
        val searchRemaining = cooldownRemainingMs(YOUTUBE_SEARCH_KEY, nowMs)
        val playerRemaining = cooldownRemainingMs(YOUTUBE_PLAYER_KEY, nowMs)
        return when {
            playerRemaining >= searchRemaining && playerRemaining > 0L ->
                cooldownReasonMap[YOUTUBE_PLAYER_KEY] ?: cooldownReasonMap[YOUTUBE_SEARCH_KEY]
            searchRemaining > 0L ->
                cooldownReasonMap[YOUTUBE_SEARCH_KEY]
            else -> null
        }
    }

    fun clearYouTubeCooldowns() {
        cooldownUntilMap.remove(YOUTUBE_SEARCH_KEY)
        cooldownReasonMap.remove(YOUTUBE_SEARCH_KEY)
        cooldownUntilMap.remove(YOUTUBE_PLAYER_KEY)
        cooldownReasonMap.remove(YOUTUBE_PLAYER_KEY)
        cooldownUntilMap.remove("YouTube")
        cooldownReasonMap.remove("YouTube")
        _revision.value++
    }

    fun isInCooldown(source: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = cooldownUntilMap[source] ?: return false
        if (nowMs >= until) {
            cooldownUntilMap.remove(source, until)
            cooldownReasonMap.remove(source)
            _revision.value++
            return false
        }
        return true
    }

    fun cooldownRemainingSec(source: String, nowMs: Long = System.currentTimeMillis()): Long {
        val ms = cooldownRemainingMs(source, nowMs)
        return if (ms > 0L) ((ms + 999L) / 1000L) else 0L
    }

    fun clearCooldown(source: String) {
        cooldownUntilMap.remove(source)
        cooldownReasonMap.remove(source)
        _revision.value++
    }

    fun clearAllCooldowns() {
        cooldownUntilMap.clear()
        cooldownReasonMap.clear()
        _revision.value++
    }

    fun snapshotCooldowns(nowMs: Long = System.currentTimeMillis()): Map<String, Pair<Long, String>> {
        val result = linkedMapOf<String, Pair<Long, String>>()
        ORDERED_SOURCES.forEach { src ->
            val remainingMs = if (src == "YouTube") {
                youtubeCooldownRemainingMs(nowMs)
            } else {
                cooldownRemainingMs(src, nowMs)
            }
            if (remainingMs > 0L) {
                val reason = if (src == "YouTube") {
                    youtubeCooldownReason(nowMs) ?: "Limitado"
                } else {
                    cooldownReasonMap[src] ?: "Limitado"
                }
                result[src] = ((remainingMs + 999L) / 1000L) to reason
            }
        }
        return result
    }

    fun normalizeForDedupe(raw: String): String {
        val stripped = Normalizer.normalize(raw.lowercase().trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return stripped
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    fun exactDedupeKey(title: String, artist: String, source: String): String =
        "${title.lowercase().trim()}_${artist.lowercase().trim()}_${source.lowercase().trim()}"

    /** Deduplicación exacta requerida antes del ranking de relevancia. */
    fun dedupeExact(tracks: List<OnlineTrack>): List<OnlineTrack> =
        tracks.distinctBy { exactDedupeKey(it.title, it.artist, it.source) }

    /**
     * Prioridad exacta solicitada:
     * YouTube > Audius > Archive > Jamendo > Soulseek > ccMixter > FMA > Deezer preview.
     */
    fun sourcePriority(source: String): Int = when {
        source.contains("YouTube", ignoreCase = true) -> 0
        source.contains("Audius", ignoreCase = true) -> 1
        source.contains("Archive", ignoreCase = true) -> 2
        source.contains("Jamendo", ignoreCase = true) -> 3
        source.contains("Soulseek", ignoreCase = true) -> 4
        source.contains("ccMixter", ignoreCase = true) -> 5
        source.contains("FMA", ignoreCase = true) -> 6
        source.contains("Deezer", ignoreCase = true) ||
            source.contains("TikTok", ignoreCase = true) ||
            source.contains("Tendencias", ignoreCase = true) -> 7
        else -> 8
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + cost
                )
            }
            val tmp = previous
            previous = current
            current = tmp
        }
        return previous[b.length]
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        return 1.0 - levenshteinDistance(a, b).toDouble() / maxLen.toDouble()
    }

    /**
     * Puntuación difusa de coincidencia título + artista (mayor = más relevante).
     * No incluye bonificaciones ajenas a la consulta: el desempate es por prioridad de fuente.
     */
    fun relevanceScore(track: OnlineTrack, query: String): Int {
        val q = normalizeForDedupe(query)
        if (q.isBlank()) return 0
        val t = normalizeForDedupe(track.title)
        val a = normalizeForDedupe(track.artist)
        if (t.isBlank() && a.isBlank()) return 0

        var score = 0
        when {
            t == q -> score += 100
            t.startsWith(q) -> score += 70
            t.contains(q) -> score += 50
        }
        when {
            a == q -> score += 60
            a.contains(q) -> score += 30
        }

        val qTokens = q.split(" ").filter { it.isNotBlank() }
        val tTokens = t.split(" ").filter { it.isNotBlank() }
        val aTokens = a.split(" ").filter { it.isNotBlank() }

        if (qTokens.isNotEmpty() && qTokens.all { qt -> tTokens.any { it == qt || it.startsWith(qt) } }) {
            score += 24
        }

        var tokenPoints = 0
        for (qt in qTokens) {
            tokenPoints += when {
                tTokens.any { it == qt } -> 18
                tTokens.any { it.startsWith(qt) || (qt.startsWith(it) && it.length >= 3) } -> 12
                t.contains(qt) -> 8
                else -> 0
            }
            tokenPoints += when {
                aTokens.any { it == qt } -> 12
                a.contains(qt) -> 6
                else -> 0
            }
        }
        score += tokenPoints.coerceAtMost(72)

        val titleSim = similarity(q, t)
        val artistSim = similarity(q, a)
        if (titleSim >= 0.45) score += (titleSim * 50.0).toInt()
        if (artistSim >= 0.55) score += (artistSim * 25.0).toInt()
        if ("$t $a".contains(q)) score += 10

        // Prioriza resultados oficiales (video/audio oficial, VEVO, Topic) y penaliza
        // covers, karaokes, lyric videos, remixes no pedidos, recopilaciones y subidas.
        score += SearchRankingPolicy.adjustment(track, query)
        return score.coerceAtLeast(0)
    }

    /**
     * Orden final: relevancia descendente, prioridad de fuente ascendente,
     * título más corto y luego alfabético (título, artista).
     */
    fun rankTracks(tracks: List<OnlineTrack>, query: String): List<OnlineTrack> {
        val comparator = compareByDescending<OnlineTrack> { relevanceScore(it, query) }
            .thenBy { sourcePriority(it.source) }
            .thenBy { it.title.trim().length }
            .thenBy { it.title.trim().lowercase() }
            .thenBy { it.artist.trim().lowercase() }
        return tracks.sortedWith(comparator)
    }

    fun dedupeAndRank(tracks: List<OnlineTrack>, query: String): List<OnlineTrack> =
        rankTracks(dedupeExact(tracks), query)

    fun mergeDedupeAndRank(buckets: List<List<OnlineTrack>>, query: String): List<OnlineTrack> =
        dedupeAndRank(buckets.flatten(), query)
}
