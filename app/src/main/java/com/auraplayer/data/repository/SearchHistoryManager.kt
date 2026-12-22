package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Lógica pura del historial de búsqueda: evita duplicados y limpia prefijos
 * intermedios generados al escribir (por ejemplo "can", "canc" → "cancion").
 */
object SearchHistoryLogic {
    private val DIACRITICS = Regex("\\p{M}+")

    private fun key(text: String): String =
        java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(java.util.Locale.ROOT)

    fun merge(history: List<String>, query: String, maxItems: Int = 6): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return history
        val limit = maxItems.coerceAtLeast(1)
        val cleanKey = key(clean)
        val filtered = history.filterNot { existing ->
            val existingKey = key(existing)
            existingKey == cleanKey ||
                (existingKey.isNotEmpty() && existingKey.length < cleanKey.length && cleanKey.startsWith(existingKey))
        }
        return (listOf(clean) + filtered).take(limit)
    }
}

class SearchHistoryManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("aura_search_history", Context.MODE_PRIVATE)

    var historyList by mutableStateOf(loadHistory())
        private set

    private fun loadHistory(): List<String> {
        val raw = prefs.getString(KEY_HISTORY, "") ?: ""
        return if (raw.isBlank()) emptyList()
        else raw.split(SEPARATOR).filter { it.isNotBlank() }
    }

    fun addQuery(query: String) {
        val previous = loadHistory()
        val updated = SearchHistoryLogic.merge(previous, query, MAX_ITEMS)
        if (updated == previous) return

        prefs.edit().putString(KEY_HISTORY, updated.joinToString(SEPARATOR)).apply()
        historyList = updated
    }

    fun removeQuery(query: String) {
        val current = loadHistory().toMutableList()
        current.removeAll { it.equals(query, ignoreCase = true) }
        prefs.edit().putString(KEY_HISTORY, current.joinToString(SEPARATOR)).apply()
        historyList = current
    }

    fun clear() {
        prefs.edit().remove(KEY_HISTORY).apply()
        historyList = emptyList()
    }

    companion object {
        private const val KEY_HISTORY = "recent_queries"
        private const val SEPARATOR = "|||#"
        private const val MAX_ITEMS = 6

        @Volatile
        private var INSTANCE: SearchHistoryManager? = null

        fun getInstance(context: Context): SearchHistoryManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SearchHistoryManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
