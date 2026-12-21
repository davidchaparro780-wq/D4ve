package com.auraplayer

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.auraplayer.data.repository.AccountLockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private class LockFakePrefs : SharedPreferences {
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

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
            pending[key.orEmpty()] = values
            return this
        }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            pending[key.orEmpty()] = value
            return this
        }
        override fun remove(key: String?): SharedPreferences.Editor {
            removals += key.orEmpty()
            return this
        }
        override fun clear(): SharedPreferences.Editor {
            clearAll = true
            return this
        }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearAll) data.clear()
            removals.forEach { data.remove(it) }
            data.putAll(pending)
        }
    }

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

private class LockTestContext : ContextWrapper(null) {
    private val prefs = LockFakePrefs()
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    override fun getApplicationContext(): Context = this
}

class AccountLockStoreTest {

    @Test
    fun `lock persists uid and email across store instances`() {
        val context = LockTestContext()
        val store = AccountLockStore(context)

        store.lock("uid-123", "persona@example.com")

        val reloaded = AccountLockStore(context).lockedAccount()
        assertNotNull(reloaded)
        assertEquals("uid-123", reloaded!!.uid)
        assertEquals("persona@example.com", reloaded.email)
    }

    @Test
    fun `clear removes persisted lock`() {
        val context = LockTestContext()
        val store = AccountLockStore(context)
        store.lock("uid-123", "persona@example.com")

        store.clear()

        assertNull(AccountLockStore(context).lockedAccount())
    }

    @Test
    fun `blank uid never creates a lock`() {
        val store = AccountLockStore(LockTestContext())

        store.lock("   ", "persona@example.com")

        assertNull(store.lockedAccount())
    }

    @Test
    fun `lock accepts blank email and previous lock is replaced`() {
        val store = AccountLockStore(LockTestContext())
        store.lock("uid-old", "vieja@example.com")

        store.lock("uid-new", "")

        val locked = store.lockedAccount()
        assertNotNull(locked)
        assertEquals("uid-new", locked!!.uid)
        assertEquals("", locked.email)
    }

    @Test
    fun `store without lock returns null`() {
        assertNull(AccountLockStore(LockTestContext()).lockedAccount())
    }
}
