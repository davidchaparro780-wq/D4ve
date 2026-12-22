package com.auraplayer.ui.screens

/**
 * Lógica pura del rediseño HUD Death Note de la pantalla Explorar/Descubrir (v7.4.1).
 * Sin dependencias Android para poder probarse en JVM.
 */
object DiscoverHudLogic {
    const val SUMMARY_TITLE = "CUADERNO // KIRA VS L"
    const val CATEGORIES_TITLE = "CATEGORÍAS // EXPLORAR"

    /** Claves y etiquetas limpias (sin emojis ni neón) de las categorías/géneros. */
    val GENRE_LABELS: List<Pair<String, String>> = listOf(
        "TikTok" to "TIKTOK",
        "Trending" to "TENDENCIAS",
        "Pop" to "POP",
        "Rock" to "ROCK",
        "Electronic" to "DANCE / EDM",
        "Lofi" to "LO-FI",
        "HipHop" to "HIP-HOP",
        "Jazz" to "JAZZ",
        "Acoustic" to "ACÚSTICO"
    )

    /** Orden canónico de fuentes en la fila horizontal de filtros. */
    val SOURCE_KEYS: List<String> = listOf(
        "Todas",
        "YouTube",
        "Audius",
        "Archive",
        "Jamendo",
        "Deezer",
        "ccMixter",
        "Soulseek",
        "Local"
    )

    /** Resumen compacto del cuaderno/partida cuando la tarjeta está colapsada o abierta. */
    fun summarySubtitle(expanded: Boolean, ruleCount: Int, hasChessHistory: Boolean): String {
        val safeRules = ruleCount.coerceAtLeast(0)
        return if (expanded) {
            "REGLAS Y PARTIDA ABIERTAS"
        } else {
            val chess = if (hasChessHistory) "PARTIDA ACTIVA" else "SIN HISTORIAL"
            "$safeRules REGLAS · $chess"
        }
    }

    fun summaryToggleLabel(expanded: Boolean): String = if (expanded) "OCULTAR ▴" else "ABRIR ▾"

    /** Una URI de carátula es utilizable si no está vacía ni es el literal "null". */
    fun miniArtworkHasUsableUri(uri: String?): Boolean {
        val clean = uri?.trim().orEmpty()
        return clean.isNotEmpty() && !clean.equals("null", ignoreCase = true)
    }

    fun resultsTitle(isSearch: Boolean, genre: String, playlistTitle: String? = null): String =
        when {
            isSearch -> "RESULTADOS // BÚSQUEDA"
            !playlistTitle.isNullOrBlank() -> "PLAYLIST // ${playlistTitle.trim().uppercase()}"
            else -> "TENDENCIAS // ${genre.trim().ifBlank { "TRENDING" }.uppercase()}"
        }

    const val PLAYLISTS_TITLE = "PLAYLISTS // YOUTUBE"

    fun downloadButtonLabel(): String = "DESCARGAR TODO"

    /** Orden vertical canónico de secciones de Discover (v7.4.2): sin solapamientos. */
    val SECTION_ORDER: List<String> = listOf(
        "header",
        "search",
        "sources",
        "genres",
        "categories",
        "shinigami",
        "trending",
        "summary",
        "tracks"
    )

    /** Divide los metadatos de Shinigami Eyes en filas de [columns] chips compactos. */
    fun shinigamiGrid(
        lines: List<Pair<String, String>>,
        columns: Int = 2
    ): List<List<Pair<String, String>>> {
        if (lines.isEmpty()) return emptyList()
        return lines.chunked(columns.coerceAtLeast(1))
    }

    /** Texto de bloqueo de descarga para previews o pistas restringidas por el creador. */
    fun downloadBlockedMessage(isPreview: Boolean): String =
        if (isPreview) {
            "Esta pista es una muestra de 30s (preview) y no se puede descargar. Elige una pista completa o cambia de fuente."
        } else {
            "El creador no permitió descargar esta pista. Puedes escucharla en streaming."
        }
}
