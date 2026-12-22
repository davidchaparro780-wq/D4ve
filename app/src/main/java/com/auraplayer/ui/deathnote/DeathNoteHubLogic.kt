package com.auraplayer.ui.deathnote

/**
 * Lógica pura del DaVE Hub para el HUD Death Note:
 * categorías, búsqueda, sellos de estado y formato de la Carta del Día.
 */
object DeathNoteHubLogic {
    const val CATEGORY_DOWNLOADS = "DESCARGAS"
    const val CATEGORY_AUDIO = "AUDIO LAB"
    const val CATEGORY_PARTY = "FIESTA & JUEGOS"
    const val CATEGORY_UTILITIES = "UTILIDADES"

    /** Índice 0 = todas; el resto coincide con las categorías mostradas en chips. */
    val categoryKeys: List<String> = listOf(
        "",
        CATEGORY_DOWNLOADS,
        CATEGORY_AUDIO,
        CATEGORY_PARTY,
        CATEGORY_UTILITIES
    )

    fun matchesCategory(toolCategory: String, selectedCategoryIndex: Int): Boolean {
        val key = categoryKeys.getOrNull(selectedCategoryIndex) ?: return false
        return key.isEmpty() || toolCategory == key
    }

    fun matchesQuery(title: String, subtitle: String, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        return title.contains(trimmed, ignoreCase = true) ||
            subtitle.contains(trimmed, ignoreCase = true)
    }

    fun <T> filterTools(
        items: List<T>,
        categoryOf: (T) -> String,
        titleOf: (T) -> String,
        subtitleOf: (T) -> String,
        selectedCategoryIndex: Int,
        query: String
    ): List<T> {
        if (selectedCategoryIndex == 0 && query.isBlank()) return items
        return items.filter { item ->
            matchesCategory(categoryOf(item), selectedCategoryIndex) &&
                matchesQuery(titleOf(item), subtitleOf(item), query)
        }
    }

    fun dailyCardLabel(illuminationPercent: Int): String =
        "CARTA DEL DÍA // ${illuminationPercent.coerceIn(0, 100)}%"

    fun dailyCardSubtitle(artist: String, phaseName: String): String =
        listOf(artist.trim(), phaseName.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" // ")

    fun activeBadge(isActive: Boolean): String? = if (isActive) "ACTIVO" else null

    fun pinBadge(isPinned: Boolean): String? = if (isPinned) "PIN" else null
}
