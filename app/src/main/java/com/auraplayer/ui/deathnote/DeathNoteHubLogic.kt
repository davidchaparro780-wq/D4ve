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
    const val MAX_PINNED = 8

    /** Orden por defecto de accesos rápidos; también sirve para migrar el antiguo StringSet. */
    val DEFAULT_PINNED_IDS: List<String> = listOf(
        "diagnostic",
        "headphones",
        "folder_shield",
        "flip_to_pause"
    )

    /** Sinónimos en español/inglés para que la búsqueda entienda la intención del usuario. */
    private val SEARCH_SYNONYMS: Map<String, List<String>> = mapOf(
        "descargar" to listOf("descarga", "descargas", "download", "bajar"),
        "descarga" to listOf("descargar", "download"),
        "download" to listOf("descargar", "descarga"),
        "guardar" to listOf("descargar", "download", "guarda"),
        "musica" to listOf("audio", "cancion", "canciones", "track"),
        "cancion" to listOf("musica", "audio", "track"),
        "audio" to listOf("musica", "sonido"),
        "fiesta" to listOf("juego", "juegos", "party"),
        "juego" to listOf("fiesta", "party"),
        "linterna" to listOf("flash", "luz"),
        "flash" to listOf("linterna", "luz"),
        "luz" to listOf("linterna", "flash"),
        "radio" to listOf("emisora", "dj", "locutor"),
        "ecualizador" to listOf("eq", "sonido", "audio"),
        "sueno" to listOf("dormir", "sleep", "inactividad"),
        "dormir" to listOf("sueno", "sleep"),
        "temporizador" to listOf("timer", "alarma"),
        "alarma" to listOf("timer", "despertar"),
        "diagnostico" to listOf("limpieza", "duplicados"),
        "temas" to listOf("colores", "paleta", "atmosfera"),
        "caratulas" to listOf("covers", "album"),
        "ajustes" to listOf("configuracion", "settings"),
        "bateria" to listOf("oled", "ahorro"),
        "privacidad" to listOf("carpeta", "segura", "shield")
    )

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
        val haystack = LibrarySearchLogic.normalize("$title $subtitle")
        if (haystack.contains(normalizedQuery)) return true
        val terms = searchTerms(query)
        if (terms.isEmpty()) return false
        return terms.all { term ->
            termVariants(term).any { variant -> variant.isNotEmpty() && haystack.contains(variant) }
        }
    }

    /** Términos normalizados de una búsqueda; permite "descargar tiktok" en cualquier orden. */
    fun searchTerms(query: String): List<String> =
        LibrarySearchLogic.normalize(query)
            .split(' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun termVariants(term: String): List<String> {
        val variants = mutableListOf(term)
        SEARCH_SYNONYMS[term]?.let { aliases ->
            aliases.forEach { alias ->
                LibrarySearchLogic.normalize(alias).split(' ').forEach { part ->
                    if (part.isNotBlank()) variants += part
                }
            }
        }
        return variants.distinct()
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

    /** Cuántas herramientas hay en cada categoría; índice 0 = total. */
    fun <T> categoryCounts(items: List<T>, categoryOf: (T) -> String): List<Int> {
        val counts = IntArray(categoryKeys.size)
        counts[0] = items.size
        items.forEach { item ->
            val idx = categoryKeys.indexOf(categoryOf(item))
            if (idx > 0) counts[idx] += 1
        }
        return counts.toList()
    }

    fun sanitizeOrder(ids: List<String>, max: Int = MAX_PINNED): List<String> =
        ids.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(max.coerceAtLeast(0))

    fun parsePinned(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return sanitizeOrder(raw.split('|'))
    }

    fun serializePinned(ids: List<String>): String = sanitizeOrder(ids).joinToString("|")

    /** Convierte el antiguo StringSet sin orden en una lista estable. */
    fun legacyPinnedToOrder(legacy: Set<String>?): List<String> {
        if (legacy == null) return DEFAULT_PINNED_IDS
        val rank = DEFAULT_PINNED_IDS.withIndex().associate { it.value to it.index }
        return sanitizeOrder(
            legacy.map { it.trim() }
                .filter { it.isNotEmpty() }
                .sortedWith(compareBy<String> { rank[it] ?: Int.MAX_VALUE }.thenBy { it })
        )
    }

    fun togglePinned(
        current: List<String>,
        id: String,
        max: Int = MAX_PINNED
    ): List<String> {
        val cleanId = id.trim()
        val cleaned = sanitizeOrder(current, max)
        if (cleanId.isEmpty() || max <= 0) return cleaned
        if (cleaned.contains(cleanId)) return cleaned - cleanId
        return (cleaned + cleanId).takeLast(max)
    }

    /** Mueve un fijo un lugar a la derecha; el último vuelve al inicio. */
    fun rotatePinned(current: List<String>, id: String): List<String> {
        val cleaned = sanitizeOrder(current)
        val index = cleaned.indexOf(id)
        if (index < 0 || cleaned.size <= 1) return cleaned
        val next = cleaned.toMutableList()
        next.removeAt(index)
        val target = if (index == cleaned.lastIndex) 0 else index + 1
        next.add(target.coerceIn(0, next.size), id)
        return next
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
