package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences

class FavoritesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("aura_favorites", Context.MODE_PRIVATE)

    fun isFavorite(songId: Long): Boolean {
        return prefs.getBoolean("fav_$songId", false)
    }

    /**
     * Alterna favorito. Al marcar favorito la pista queda "juzgada" (sello persistente).
     * Quitar favorito no borra el juicio: el sello JUDGED permanece hasta desafiar explícitamente.
     */
    fun toggleFavorite(songId: Long): Boolean {
        val current = isFavorite(songId)
        val editor = prefs.edit()
        if (current) {
            editor.remove("fav_$songId")
        } else {
            editor.putBoolean("fav_$songId", true)
            // Persistir el juicio (JUDGED) de forma independiente al favorito.
            editor.putBoolean("judged_$songId", true)
        }
        editor.apply()
        return !current
    }

    fun getFavoriteIds(): Set<Long> {
        return prefs.all.filter { it.key.startsWith("fav_") && it.value == true }
            .mapNotNull { it.key.removePrefix("fav_").toLongOrNull() }
            .toSet()
    }

    fun setFavorites(ids: Set<Long>) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("fav_") }.forEach { editor.remove(it) }
        ids.forEach {
            editor.putBoolean("fav_$it", true)
            editor.putBoolean("judged_$it", true)
        }
        editor.apply()
    }

    // ------------------------------------------------------------------
    // Sello JUDGED persistente (Phase 3)
    // ------------------------------------------------------------------

    /** True si la pista fue marcada como juzgada (por favorito o juicio explícito). */
    fun isJudged(songId: Long): Boolean {
        return prefs.getBoolean("judged_$songId", false) || isFavorite(songId)
    }

    fun markJudged(songId: Long, judged: Boolean = true) {
        if (judged) {
            prefs.edit().putBoolean("judged_$songId", true).apply()
        } else {
            prefs.edit().remove("judged_$songId").apply()
        }
    }

    /** Alterna el sello JUDGED sin alterar el estado de favorito. */
    fun toggleJudged(songId: Long): Boolean {
        val next = !isJudged(songId)
        markJudged(songId, next)
        return next
    }

    fun getJudgedIds(): Set<Long> {
        val explicit = prefs.all.filter { it.key.startsWith("judged_") && it.value == true }
            .mapNotNull { it.key.removePrefix("judged_").toLongOrNull() }
        return explicit.toSet() + getFavoriteIds()
    }

    fun setJudged(ids: Set<Long>) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("judged_") }.forEach { editor.remove(it) }
        ids.forEach { editor.putBoolean("judged_$it", true) }
        editor.apply()
    }
}
