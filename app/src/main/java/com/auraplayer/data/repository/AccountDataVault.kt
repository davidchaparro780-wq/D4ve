package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.sync.withLock

/**
 * Aísla los datos locales (favoritos, playlists, historial, ajustes, EQ y tema)
 * por cuenta. Al cambiar de uid se guarda el snapshot de la cuenta anterior y se
 * restaura el de la nueva; nunca se mezclan datos entre cuentas distintas.
 *
 * En instalaciones existentes (sin `active_scope`), los datos actuales se asignan
 * a la primera cuenta que use la app para no perderlos al actualizar.
 */
class LocalAccountDataVault(
    context: Context,
    private val localStore: CloudSyncLocalStore
) {
    companion object {
        private const val PREFS_NAME = "dave_account_vault"
        private const val KEY_ACTIVE_SCOPE = "active_scope"
        private const val KEY_SNAPSHOT_PREFIX = "snapshot_"

        fun scopeKey(uid: String, isGuest: Boolean): String =
            if (isGuest || uid.isBlank()) "guest" else "uid:$uid"
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun snapshotKey(scope: String): String = "$KEY_SNAPSHOT_PREFIX$scope"

    /**
     * Cambia el ámbito local activo. Devuelve true si aplicó un snapshot de cuenta.
     * Debe llamarse antes de cualquier sync de la cuenta nueva.
     */
    suspend fun switchTo(scope: String): Boolean = CloudSyncGate.mutex.withLock {
        val current = prefs.getString(KEY_ACTIVE_SCOPE, null)
        if (current == null) {
            // Migración legacy: los datos locales actuales pertenecen al ámbito activo.
            prefs.edit().putString(KEY_ACTIVE_SCOPE, scope).commit()
            return@withLock false
        }
        if (current == scope) return@withLock false

        val currentSnapshot = localStore.readLocal()
        val savedJson = prefs.getString(snapshotKey(scope), null)
        val targetSnapshot = savedJson?.let { CloudSyncJson.decode(it) }
            ?: CloudSyncMerge.emptySnapshotForAccount()

        prefs.edit()
            .putString(snapshotKey(current), CloudSyncJson.encode(currentSnapshot))
            .putString(KEY_ACTIVE_SCOPE, scope)
            .commit()

        localStore.applyMerged(targetSnapshot)
        true
    }

    /**
     * Borra el snapshot local de una cuenta eliminada y, si es el ámbito activo,
     * limpia también los datos locales actuales. El siguiente inicio de sesión
     * arranca sin datos de la cuenta borrada.
     */
    suspend fun deleteScope(scope: String) = CloudSyncGate.mutex.withLock {
        val current = prefs.getString(KEY_ACTIVE_SCOPE, null)
        val editor = prefs.edit().remove(snapshotKey(scope))
        if (current == null || current == scope) {
            localStore.applyMerged(CloudSyncMerge.emptySnapshotForAccount())
            if (current == null) {
                editor.putString(KEY_ACTIVE_SCOPE, scope)
            }
        }
        editor.commit()
    }
}
