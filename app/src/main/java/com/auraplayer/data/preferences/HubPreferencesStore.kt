package com.auraplayer.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auraplayer.ui.deathnote.DeathNoteHubLogic
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** Estado persistente del DaVE Hub, ya normalizado y listo para la UI. */
data class HubPrefs(
    val pinnedOrder: List<String> = DeathNoteHubLogic.DEFAULT_PINNED_IDS,
    val recentIds: List<String> = emptyList(),
    val lastCategory: Int = 0
)

private object HubPrefKeys {
    const val DATASTORE_NAME = "dave_hub_store"
    const val LEGACY_PREFS_NAME = "dave_hub_prefs"
    val PinnedOrder = stringPreferencesKey("pinned_order")
    val LegacyPinned = stringSetPreferencesKey("pinned_tools")
    val Recents = stringPreferencesKey("recent_tools")
    val LastCategory = intPreferencesKey("last_category")
}

private val Context.hubDataStore: DataStore<Preferences> by preferencesDataStore(
    name = HubPrefKeys.DATASTORE_NAME,
    produceMigrations = { context ->
        // Migra automáticamente dave_hub_prefs (SharedPreferences) a DataStore Preferences
        // conservando pinned_tools, recent_tools y last_category.
        listOf(SharedPreferencesMigration(context, HubPrefKeys.LEGACY_PREFS_NAME))
    }
)

/**
 * Preferencias del Hub sobre DataStore con migración desde SharedPreferences.
 * Expone un Flow reactivo y operaciones suspendidas para recientes, fijados y categoría.
 */
class HubPreferencesStore(context: Context) {
    private val dataStore = context.applicationContext.hubDataStore

    val preferences: Flow<HubPrefs> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toHubPrefs() }

    suspend fun snapshot(): HubPrefs = preferences.first()

    suspend fun setPinnedOrder(ids: List<String>) {
        dataStore.edit { prefs ->
            prefs[HubPrefKeys.PinnedOrder] = DeathNoteHubLogic.serializePinned(ids)
            prefs.remove(HubPrefKeys.LegacyPinned)
        }
    }

    suspend fun setRecents(ids: List<String>) {
        dataStore.edit { prefs ->
            prefs[HubPrefKeys.Recents] = DeathNoteHubLogic.serializeRecents(ids)
        }
    }

    suspend fun clearRecents() {
        setRecents(emptyList())
    }

    suspend fun setLastCategory(index: Int) {
        dataStore.edit { prefs ->
            prefs[HubPrefKeys.LastCategory] = DeathNoteHubLogic.sanitizeCategoryIndex(index)
        }
    }

    suspend fun restore(prefs: HubPrefs) {
        dataStore.edit { stored ->
            stored[HubPrefKeys.PinnedOrder] = DeathNoteHubLogic.serializePinned(prefs.pinnedOrder)
            stored[HubPrefKeys.Recents] = DeathNoteHubLogic.serializeRecents(prefs.recentIds)
            stored[HubPrefKeys.LastCategory] = DeathNoteHubLogic.sanitizeCategoryIndex(prefs.lastCategory)
            stored.remove(HubPrefKeys.LegacyPinned)
        }
    }

    private fun Preferences.toHubPrefs(): HubPrefs {
        val pinned = when {
            contains(HubPrefKeys.PinnedOrder) -> DeathNoteHubLogic.parsePinned(
                this[HubPrefKeys.PinnedOrder]
            )
            contains(HubPrefKeys.LegacyPinned) -> DeathNoteHubLogic.legacyPinnedToOrder(
                this[HubPrefKeys.LegacyPinned]
            )
            else -> DeathNoteHubLogic.DEFAULT_PINNED_IDS
        }
        return HubPrefs(
            pinnedOrder = pinned,
            recentIds = DeathNoteHubLogic.parseRecents(this[HubPrefKeys.Recents]),
            lastCategory = DeathNoteHubLogic.sanitizeCategoryIndex(
                this[HubPrefKeys.LastCategory] ?: 0
            )
        )
    }
}

/**
 * Respaldo/restauración de las preferencias del Hub dentro del JSON .davebackup.
 * Las claves se validan y sanean con la misma lógica pura del Hub.
 */
object HubPrefsBackup {
    const val KEY = "hub_prefs"

    fun mergeIntoBackup(backupJson: String, prefs: HubPrefs): String {
        val root = try {
            JSONObject(backupJson)
        } catch (_: Exception) {
            JSONObject()
        }
        root.put(KEY, encode(prefs))
        return root.toString(2)
    }

    fun encode(prefs: HubPrefs): JSONObject = JSONObject().apply {
        put("pinned_order", JSONArray(DeathNoteHubLogic.sanitizeOrder(prefs.pinnedOrder)))
        put("recent_tools", JSONArray(DeathNoteHubLogic.sanitizeOrder(prefs.recentIds, DeathNoteHubLogic.MAX_RECENTS)))
        put("last_category", DeathNoteHubLogic.sanitizeCategoryIndex(prefs.lastCategory))
    }

    fun parseFromBackup(raw: String): HubPrefs? {
        if (raw.isBlank()) return null
        return try {
            val root = JSONObject(raw)
            val hub = root.optJSONObject(KEY) ?: return null
            decode(hub)
        } catch (_: Exception) {
            null
        }
    }

    fun decode(hub: JSONObject): HubPrefs {
        val pinned = if (hub.has("pinned_order")) {
            DeathNoteHubLogic.parsePinned(hub.optJSONArray("pinned_order").joinStrings())
        } else {
            DeathNoteHubLogic.DEFAULT_PINNED_IDS
        }
        val recents = DeathNoteHubLogic.parseRecents(hub.optJSONArray("recent_tools").joinStrings())
        val category = DeathNoteHubLogic.sanitizeCategoryIndex(hub.optInt("last_category", 0))
        return HubPrefs(pinnedOrder = pinned, recentIds = recents, lastCategory = category)
    }

    private fun JSONArray?.joinStrings(): String {
        if (this == null) return ""
        val values = ArrayList<String>(length())
        for (i in 0 until length()) {
            val value = optString(i, "").trim()
            if (value.isNotEmpty()) values += value
        }
        return values.joinToString("|")
    }
}
