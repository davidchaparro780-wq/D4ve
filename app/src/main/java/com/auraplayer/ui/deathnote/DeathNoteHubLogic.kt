package com.auraplayer.ui.deathnote

import com.auraplayer.util.LibrarySearchLogic

/**
 * Lógica pura del DaVE Hub para el HUD Death Note:
 * categorías, búsqueda normalizada, recientes, sellos y formato de la Carta del Día.
 */
object DeathNoteHubLogic {
    const val CATEGORY_DOWNLOADS = "DESCARGAS"
    const val CATEGORY_AUDIO = "AUDIO LAB"
    const val CATEGORY_PARTY = "FIESTA & JUEGOS"
    const val CATEGORY_UTILITIES = "UTILIDADES"
    const val MAX_RECENTS = 5

    /** Índice 0 = todas; el resto coincide con las categorías mostradas en chips. */
    val categoryKeys: List<String> = listOf(
        "",
        CATEGORY_DOWNLOADS,
        CATEGORY_AUDIO,
        CATEGORY_PARTY,
        CATEGORY_UTILITIES
    )

    fun sanitizeCategoryIndex(index: Int): Int =
        index.coerceIn(0, categoryKeys.lastIndex)

    fun matchesCategory(toolCategory: String, selectedCategoryIndex: Int): Boolean {
        val key = categoryKeys.getOrNull(selectedCategoryIndex) ?: return false
        return key.isEmpty() || toolCategory == key
    }

    fun matchesQuery(title: String, subtitle: String, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        if (title.contains(trimmed, ignoreCase = true) ||
            subtitle.contains(trimmed, ignoreCase = true)
        ) {
            return true
        }
        val normalizedQuery = LibrarySearchLogic.normalize(trimmed)
        if (normalizedQuery.isEmpty()) return false
        return LibrarySearchLogic.normalize(title).contains(normalizedQuery) ||
            LibrarySearchLogic.normalize(subtitle).contains(normalizedQuery)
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

    /** Inserta el id al inicio de recientes, sin duplicados y con límite. */
    fun recordRecent(
        current: List<String>,
        id: String,
        max: Int = MAX_RECENTS
    ): List<String> {
        val cleanId = id.trim()
        if (max <= 0) return emptyList()
        if (cleanId.isEmpty()) return current.map { it.trim() }.filter { it.isNotEmpty() }.take(max)
        val cleaned = current.map { it.trim() }.filter { it.isNotEmpty() && it != cleanId }
        return (listOf(cleanId) + cleaned).take(max)
    }

    fun parseRecents(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENTS)
    }

    fun serializeRecents(ids: List<String>): String =
        ids.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_RECENTS)
            .joinToString("|")

    fun <T> orderByIds(
        items: List<T>,
        ids: List<String>,
        idOf: (T) -> String
    ): List<T> {
        if (items.isEmpty() || ids.isEmpty()) return emptyList()
        val byId = items.associateBy(idOf)
        return ids.mapNotNull { byId[it] }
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
