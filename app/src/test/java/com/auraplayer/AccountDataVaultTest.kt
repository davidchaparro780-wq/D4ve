package com.auraplayer

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.auraplayer.data.repository.CloudSyncLocalStore
import com.auraplayer.data.repository.CloudSyncMerge
import com.auraplayer.data.repository.CloudSyncSnapshot
import com.auraplayer.data.repository.LocalAccountDataVault
import com.auraplayer.data.repository.SyncFavorite
import com.auraplayer.data.repository.SyncSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class VaultFakePrefs : SharedPreferences {
    private val data = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = data.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        private var clearAll = false
        override fun putString(key: String?, value: String?): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor { pending[key.orEmpty()] = values; return this }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor { pending[key.orEmpty()] = value; return this }
        override fun remove(key: String?): SharedPreferences.Editor { removals += key.orEmpty(); return this }
        override fun clear(): SharedPreferences.Editor { clearAll = true; return this }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) data.clear()
            removals.forEach { data.remove(it) }
            data.putAll(pending)
        }
    }

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

private class VaultTestContext : ContextWrapper(null) {
    private val prefs = VaultFakePrefs()
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun getApplicationContext(): Context = this
}

private class VaultFakeLocal(var snapshot: CloudSyncSnapshot = CloudSyncSnapshot()) : CloudSyncLocalStore {
    override fun readLocal(): CloudSyncSnapshot = snapshot
    override fun applyMerged(snapshot: CloudSyncSnapshot): CloudSyncSnapshot {
        this.snapshot = snapshot
        return snapshot
    }
}

class AccountDataVaultTest {

    @Test
    fun `legacy data is claimed by first scope and accounts never share data`() = runTest {
        val local = VaultFakeLocal(
            CloudSyncSnapshot(
                favorites = listOf(SyncFavorite(1L, true, true, 100L)),
                settings = SyncSettings(lMode = true, theme = "DEATH_NOTE", updatedAt = 100L),
                updatedAt = 100L
            )
        )
        val vault = LocalAccountDataVault(VaultTestContext(), local)

        // Instalación existente: el primer ámbito reclama los datos actuales.
        assertFalse(vault.switchTo("uid:accountA"))
        assertEquals(1, local.snapshot.favorites.size)

        // Cuenta B nueva: no hereda favoritos ni ajustes de A.
        assertTrue(vault.switchTo("uid:accountB"))
        assertTrue(local.snapshot.favorites.isEmpty())
        assertEquals(false, local.snapshot.settings?.lMode)
        assertEquals(0L, local.snapshot.settings?.updatedAt)

        // B crea sus propios datos y luego vuelve A: cada uno conserva los suyos.
        local.snapshot = CloudSyncSnapshot(
            favorites = listOf(SyncFavorite(2L, true, false, 200L)),
            settings = SyncSettings(lMode = false, theme = "MYSTIC_OBSIDIAN", updatedAt = 200L),
            updatedAt = 200L
        )
        assertTrue(vault.switchTo("uid:accountA"))
        assertEquals(listOf(1L), local.snapshot.favorites.map { it.trackId })
        assertEquals(true, local.snapshot.settings?.lMode)
        assertEquals("DEATH_NOTE", local.snapshot.settings?.theme)

        assertTrue(vault.switchTo("uid:accountB"))
        assertEquals(listOf(2L), local.snapshot.favorites.map { it.trackId })
        assertEquals("MYSTIC_OBSIDIAN", local.snapshot.settings?.theme)

        // Invitado queda aislado de cuentas autenticadas.
        assertTrue(vault.switchTo("guest"))
        assertTrue(local.snapshot.favorites.isEmpty())
        assertTrue(local.snapshot.playlists.isEmpty())
        assertEquals(0L, local.snapshot.settings?.updatedAt)
        assertEquals("guest", LocalAccountDataVault.scopeKey("", true))
        assertEquals("uid:abc", LocalAccountDataVault.scopeKey("abc", false))

        // Volver a A tras pasar por invitado restaura A intacto.
        assertTrue(vault.switchTo("uid:accountA"))
        assertEquals(listOf(1L), local.snapshot.favorites.map { it.trackId })
        assertEquals("DEATH_NOTE", local.snapshot.settings?.theme)
    }

    @Test
    fun `switching to same scope is a no-op`() = runTest {
        val local = VaultFakeLocal(
            CloudSyncSnapshot(favorites = listOf(SyncFavorite(3L, true, true, 10L)), updatedAt = 10L)
        )
        val vault = LocalAccountDataVault(VaultTestContext(), local)
        assertFalse(vault.switchTo("uid:a"))
        assertFalse(vault.switchTo("uid:a"))
        assertEquals(1, local.snapshot.favorites.size)
        assertEquals(CloudSyncMerge.emptySnapshotForAccount(), CloudSyncMerge.emptySnapshotForAccount())
    }

    @Test
    fun `deleteScope clears active data and removes saved snapshot`() = runTest {
        val local = VaultFakeLocal(
            CloudSyncSnapshot(
                favorites = listOf(SyncFavorite(1L, true, true, 100L)),
                settings = SyncSettings(lMode = true, updatedAt = 100L),
                updatedAt = 100L
            )
        )
        val vault = LocalAccountDataVault(VaultTestContext(), local)

        assertFalse(vault.switchTo("uid:accountA"))
        assertTrue(vault.switchTo("uid:accountB"))
        assertTrue(local.snapshot.favorites.isEmpty())

        // Borrar el snapshot de A: al volver a A no debe recuperar sus datos.
        vault.deleteScope("uid:accountA")
        assertTrue(vault.switchTo("uid:accountA"))
        assertTrue(local.snapshot.favorites.isEmpty())
        assertFalse(local.snapshot.settings?.lMode ?: false)

        // Borrar el ámbito activo limpia de inmediato los datos locales actuales.
        local.snapshot = CloudSyncSnapshot(
            favorites = listOf(SyncFavorite(2L, true, true, 200L)),
            updatedAt = 200L
        )
        vault.deleteScope("uid:accountA")
        assertTrue(local.snapshot.favorites.isEmpty())
    }
}
