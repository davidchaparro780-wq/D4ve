package com.auraplayer.ui.components

/** Datos puros y formateados para la tarjeta Kira compartible. */
data class KiraShareCardData(
    val title: String,
    val artist: String,
    val album: String,
    val source: String,
    val ruleNumber: Int,
    val ruleLabel: String,
    val sealText: String,
    val signature: String,
    val footer: String,
    val shareText: String
)

object KiraShareCardFormatter {
    const val SEAL_TEXT = "JUDGED"
    const val SIGNATURE = "KIRA"
    const val FOOTER = "DAVE PLAYER // DEATH NOTE HUD"
    const val MAX_TITLE_CHARS = 30
    const val MAX_ARTIST_CHARS = 36
    const val MAX_ALBUM_CHARS = 40

    fun truncate(text: String, maxChars: Int): String {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (maxChars <= 0) return ""
        if (clean.length <= maxChars) return clean
        if (maxChars == 1) return "…"
        return clean.take(maxChars - 1).trimEnd() + "…"
    }

    /** Número de regla estable 1..99 derivado del id/título/artista de la pista. */
    fun ruleNumber(trackId: String, title: String, artist: String): Int {
        val seed = trackId.ifBlank { "$title|$artist" }
        val hash = seed.hashCode() and 0x7fffffff
        return (hash % 99) + 1
    }

    fun ruleLabel(number: Int): String = "REGLA #${number.coerceIn(1, 99).toString().padStart(2, '0')}"

    fun format(
        title: String,
        artist: String,
        trackId: String,
        album: String = "",
        source: String = "",
        lMode: Boolean = false
    ): KiraShareCardData {
        val safeTitle = truncate(title.ifBlank { "Sin título" }, MAX_TITLE_CHARS)
        val safeArtist = truncate(artist.ifBlank { "Artista desconocido" }, MAX_ARTIST_CHARS)
        val safeAlbum = truncate(album, MAX_ALBUM_CHARS)
        val safeSource = truncate(source, 24)
        val rule = ruleNumber(trackId, safeTitle, safeArtist)
        val label = ruleLabel(rule)
        val shareText = buildString {
            append("\"$safeTitle\" — $safeArtist")
            append(" • $label")
            if (lMode) append(" • MODO L")
            append(" • DaVE Player")
        }
        return KiraShareCardData(
            title = safeTitle,
            artist = safeArtist,
            album = safeAlbum,
            source = safeSource,
            ruleNumber = rule,
            ruleLabel = label,
            sealText = SEAL_TEXT,
            signature = SIGNATURE,
            footer = FOOTER,
            shareText = shareText
        )
    }
}
