package com.auraplayer.data.repository

import com.auraplayer.data.model.OnlineTrack
import java.text.Normalizer
import java.util.Locale

/**
 * Ajustes de ranking de búsqueda:
 * - prioriza resultados oficiales (video/audio oficial, VEVO, canal Topic),
 * - penaliza covers, karaokes, videos con letra, remixes no pedidos, reversiones,
 *   recopilaciones/megamixes y subidas tipo "1 hora".
 *
 * Los valores son aditivos sobre `SourceChainConfig.relevanceScore`; un resultado
 * sin marcas especiales no se ve afectado.
 */
object SearchRankingPolicy {
    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")

    private val OFFICIAL_VIDEO = Regex("\\b(video oficial|videoclip oficial|official video|official music video|official videoclip|oficial)\\b")
    private val OFFICIAL_AUDIO = Regex("\\b(official audio|audio oficial|official lyric|audio oficial|topic)\\b")
    private val LYRIC = Regex("\\b(letra|letras|lyrics|lyric video|sub espanol|subtitulado|subtitulada|traducida|traducido|parodia|parody)\\b")
    private val COVER = Regex("\\b(cover|covered by|tribute|homenaje|karaoke|in the style of|a lo estilo|version de|version by)\\b")
    private val REMIX = Regex("\\b(remix|sped up|speed up|slowed|reverb|nightcore|8d audio|8d|bass boosted|extended mix)\\b")
    private val LIVE = Regex("\\b(en vivo|live|acoustic|acustico|unplugged|sesion en vivo)\\b")
    private val REUPLOAD = Regex("\\b(reupload|re-subido|resubido|re subido|full video|video completo)\\b")
    private val COMPILATION = Regex(
        "\\b(megamix|compilation|compilado|compilacion|recopilacion|top hits|top canciones|best of|greatest hits|" +
            "jukebox|full album|album completo|disco completo|1 hour|one hour|10 hours|hits mix|mix de|mix 20\\d\\d|" +
            "summer mix|party mix|playlist)\\b"
    )

    private fun normalize(raw: String?): String {
        val lower = raw.orEmpty().trim().lowercase(Locale.ROOT)
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(DIACRITICS, "")
    }

    private fun word(tokens: String, raw: String): Boolean {
        val clean = raw.lowercase(Locale.ROOT)
        return Regex("(^|\\s)$clean(\\s|$)").containsMatchIn(tokens)
    }

    fun isOfficialResult(title: String, artist: String): Boolean {
        val t = normalize(title)
        val a = normalize(artist)
        if (LYRIC.containsMatchIn(t) || COVER.containsMatchIn(t)) return false
        return OFFICIAL_VIDEO.containsMatchIn(t) ||
            OFFICIAL_AUDIO.containsMatchIn(t) ||
            t.contains("vevo") ||
            a.contains("vevo") ||
            a.endsWith("- topic") ||
            a.endsWith(" topic")
    }

    fun isLyricVideo(title: String): Boolean = LYRIC.containsMatchIn(normalize(title))

    fun isCoverOrKaraoke(title: String): Boolean = COVER.containsMatchIn(normalize(title))

    fun isRemixOrAltered(title: String): Boolean = REMIX.containsMatchIn(normalize(title))

    fun isCompilation(title: String): Boolean = COMPILATION.containsMatchIn(normalize(title))

    fun isReupload(title: String): Boolean = REUPLOAD.containsMatchIn(normalize(title))

    fun isLiveVersion(title: String): Boolean = LIVE.containsMatchIn(normalize(title))

    /**
     * Ajuste de puntuación (positivo = más relevante, negativo = penalizado).
     * Las penalizaciones se omiten si la propia consulta pide explícitamente esa variante
     * (por ejemplo el usuario busca "song remix" o "song cover").
     */
    fun adjustment(track: OnlineTrack, query: String): Int {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val q = normalize(query)
        if (title.isBlank() && artist.isBlank()) return 0

        var delta = 0
        val asksLyric = q.contains("letra") || q.contains("lyric")
        val asksCover = q.contains("cover") || q.contains("karaoke") || q.contains("tribute") || q.contains("homenaje")
        val asksRemix = q.contains("remix") || q.contains("sped up") || q.contains("slowed") ||
            q.contains("reverb") || q.contains("nightcore") || q.contains("8d") || q.contains("acoustic") ||
            q.contains("acustico")
        val asksLive = q.contains("live") || q.contains("en vivo") || q.contains("acoustic") ||
            q.contains("acustico") || q.contains("unplugged")
        val asksCompilation = q.contains("mix") || q.contains("compilation") || q.contains("recopilacion") ||
            q.contains("megamix") || q.contains("playlist") || q.contains("album completo") ||
            q.contains("full album") || q.contains("1 hour") || q.contains("10 hours")

        val isLyric = LYRIC.containsMatchIn(title)
        val isCover = COVER.containsMatchIn(title)
        val isRemix = REMIX.containsMatchIn(title)
        val isLive = LIVE.containsMatchIn(title)
        val isReupload = REUPLOAD.containsMatchIn(title)
        val isCompilation = COMPILATION.containsMatchIn(title)

        if (isLyric && !asksLyric) delta -= 20
        if (isCover && !asksCover) delta -= 28
        if (isRemix && !asksRemix) delta -= 14
        if (isLive && !asksLive) delta -= 10
        if (isReupload) delta -= 12
        if (isCompilation && !asksCompilation) delta -= 30

        // Recopilaciones largas (megamixes de 20-60 minutos) no deben colarse como canción.
        if (!asksCompilation && track.durationSec >= 15 * 60) delta -= 18
        if (!asksCompilation && track.durationSec in 1..20) delta -= 8

        // Resultados oficiales: prioridad sobre subidas de fans/covers/lyrics.
        if (!isLyric && !isCover) {
            if (OFFICIAL_VIDEO.containsMatchIn(title)) delta += 16
            if (OFFICIAL_AUDIO.containsMatchIn(title)) delta += 10
            if (title.contains("vevo")) delta += 12
            if (artist.contains("vevo")) delta += 10
            if (artist.endsWith("- topic") || artist.endsWith(" topic")) delta += 8
            if (title.contains("audio oficial") || title.contains("official audio")) delta += 8
        }
        return delta
    }
}
