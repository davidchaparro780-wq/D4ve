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
        editor.putLong("fav_ts_$songId", System.currentTimeMillis())
        editor.apply()
        CloudSyncEvents.notifyChanged()
        return !current
    }

    fun getFavoriteIds(): Set<Long> {
        return prefs.all.filter { it.key.startsWith("fav_") && it.value == true }
            .mapNotNull { it.key.removePrefix("fav_").toLongOrNull() }
            .toSet()
    }

    fun setFavorites(ids: Set<Long>) {
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        val previous = getFavoriteIds() + getJudgedIds()
        prefs.all.keys.filter { it.startsWith("fav_") }.forEach { editor.remove(it) }
        (previous - ids).forEach { removed ->
            editor.remove("judged_$removed")
            editor.putLong("fav_ts_$removed", now)
        }
        ids.forEach {
            editor.putBoolean("fav_$it", true)
            editor.putBoolean("judged_$it", true)
            editor.putLong("fav_ts_$it", now)
        }
        editor.apply()
        CloudSyncEvents.notifyChanged()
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
            prefs.edit()
                .putBoolean("judged_$songId", true)
                .putLong("fav_ts_$songId", System.currentTimeMillis())
                .apply()
        } else {
            prefs.edit()
                .remove("judged_$songId")
                .putLong("fav_ts_$songId", System.currentTimeMillis())
                .apply()
        }
        CloudSyncEvents.notifyChanged()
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
        CloudSyncEvents.notifyChanged()
    }

    // ------------------------------------------------------------------
    // Sincronización en la nube (favoritos + sello Kira con timestamps)
    // ------------------------------------------------------------------

    fun getSyncFavorites(): List<SyncFavorite> {
        // Incluye pistas con timestamp aunque ya no sean favoritas ni juzgadas: son tombstones
        // que impiden que otro dispositivo resucite el estado antiguo desde la nube.
        val ids = buildSet {
            addAll(getFavoriteIds())
            addAll(getJudgedIds())
            prefs.all.keys.forEach { key ->
                if (key.startsWith("fav_ts_")) {
                    key.removePrefix("fav_ts_").toLongOrNull()?.let { add(it) }
                }
            }
        }
        return ids.sorted().map { id ->
            SyncFavorite(
                trackId = id,
                favorite = isFavorite(id),
                judged = isJudged(id),
                updatedAt = prefs.getLong("fav_ts_$id", 0L)
            )
        }
    }

    fun applySyncedFavorites(favorites: List<SyncFavorite>) {
        CloudSyncEvents.suppressing {
            val editor = prefs.edit()
            prefs.all.keys.filter {
                it.startsWith("fav_") || it.startsWith("judged_") || it.startsWith("fav_ts_")
            }.forEach { editor.remove(it) }
            favorites.forEach { fav ->
                if (fav.favorite) editor.putBoolean("fav_${fav.trackId}", true)
                if (fav.judged || fav.favorite) editor.putBoolean("judged_${fav.trackId}", true)
                // Se conserva el timestamp también para tombstones (favorite=false, judged=false).
                if (fav.updatedAt > 0L) editor.putLong("fav_ts_${fav.trackId}", fav.updatedAt)
            }
            editor.apply()
        }
    }
}
