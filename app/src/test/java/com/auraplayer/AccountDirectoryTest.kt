package com.auraplayer

import com.auraplayer.data.repository.AccountDirectoryRemote
import com.auraplayer.data.repository.AccountDirectoryRepository
import com.auraplayer.data.repository.AccountGateResult
import com.auraplayer.data.repository.AccountListEvent
import com.auraplayer.data.repository.AccountProfile
import com.auraplayer.data.repository.AccountStatusEvent
import com.auraplayer.data.repository.AccountSummary
import com.auraplayer.data.repository.FirestoreAccountDirectoryRemote
import com.auraplayer.data.repository.LockedAccount
import com.auraplayer.data.repository.isAccountOnline
import com.auraplayer.data.repository.presenceLabel
import com.auraplayer.data.repository.resolveAccountLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private class FakeAccountRemote(
    var registerResult: AccountGateResult = AccountGateResult.ALLOWED,
    var statusResult: AccountGateResult = AccountGateResult.ALLOWED,
    var accounts: MutableList<AccountSummary> = mutableListOf(),
    var failList: Exception? = null,
    var failSet: Exception? = null,
    var observedEvents: List<AccountListEvent> = emptyList(),
    var touchError: Exception? = null
) : AccountDirectoryRemote {
    var lastRegistered: AccountProfile? = null
    var lastDisabledCall: Triple<String, Boolean, String>? = null
    var touchUid: String? = null

    override suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult {
        lastRegistered = profile
        if (registerResult == AccountGateResult.DISABLED) return AccountGateResult.DISABLED
        if (registerResult == AccountGateResult.UNAVAILABLE) throw IllegalStateException("offline")
        return AccountGateResult.ALLOWED
    }

    override suspend fun status(uid: String): AccountGateResult = statusResult

    override suspend fun list(): List<AccountSummary> {
        failList?.let { throw it }
        return accounts.toList()
    }

    override suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String) {
        failSet?.let { throw it }
        lastDisabledCall = Triple(uid, disabled, byUid)
        accounts = accounts.map {
            if (it.uid == uid) it.copy(disabled = disabled) else it
        }.toMutableList()
    }

    override fun observeAccounts(): Flow<AccountListEvent> = flowOf(*observedEvents.toTypedArray())

    override suspend fun touchPresence(uid: String) {
        touchError?.let { throw it }
        touchUid = uid
    }
}

class AccountDirectoryTest {

    @Test
    fun parseSummaryReadsProfileAndDisabledFlag() {
        val summary = FirestoreAccountDirectoryRemote.parseSummary(
            "uid-1",
            mapOf(
                "email" to "nuevo@example.com",
                "displayName" to "Nuevo Usuario",
                "emailVerified" to true,
                "isCreator" to false,
                "disabled" to true,
                "createdAt" to 1_700_000_000_000L,
                "lastSeenAt" to 1_700_000_100_000L
            )
        )
        assertNotNull(summary)
        assertEquals("uid-1", summary!!.uid)
        assertEquals("nuevo@example.com", summary.email)
        assertEquals("Nuevo Usuario", summary.displayName)
        assertTrue(summary.emailVerified)
        assertTrue(summary.disabled)
        assertEquals(1_700_000_000_000L, summary.createdAt)
        assertEquals(1_700_000_100_000L, summary.lastSeenAt)
    }

    @Test
    fun parseSummaryFallsBackToEmailPrefixAndDefaultsDisabledFalse() {
        val summary = FirestoreAccountDirectoryRemote.parseSummary(
            "uid-2",
            mapOf("email" to "melomano@example.com", "lastSeenAt" to 42L)
        )
        assertNotNull(summary)
        assertEquals("melomano", summary!!.displayName)
        assertFalse(summary.disabled)
        assertFalse(summary.emailVerified)
        assertEquals(0L, summary.createdAt)
    }

    @Test
    fun parseSummaryIgnoresLegacySyncOnlyDocuments() {
        val summary = FirestoreAccountDirectoryRemote.parseSummary(
            "uid-3",
            mapOf("schemaVersion" to 2, "updatedAt" to 10L, "settings" to emptyMap<String, Any>())
        )
        assertNull(summary)
        assertNull(FirestoreAccountDirectoryRemote.parseSummary("uid-4", null))
    }

    @Test
    fun checkAndRegisterReturnsDisabledWhenAccountIsBlocked() = runTest {
        val remote = FakeAccountRemote(registerResult = AccountGateResult.DISABLED)
        val repo = AccountDirectoryRepository(remote)
        val profile = AccountProfile("uid-1", "a@b.com", "A", true, false)

        val result = repo.checkAndRegister(profile)

        assertEquals(AccountGateResult.DISABLED, result)
        assertEquals("uid-1", remote.lastRegistered?.uid)
    }

    @Test
    fun checkAndRegisterReturnsUnavailableOnNetworkError() = runTest {
        val remote = FakeAccountRemote(registerResult = AccountGateResult.UNAVAILABLE)
        val repo = AccountDirectoryRepository(remote)

        val result = repo.checkAndRegister(AccountProfile("uid-1", "a@b.com", "A", true, false))

        assertEquals(AccountGateResult.UNAVAILABLE, result)
    }

    @Test
    fun listAccountsSortsByLastSeenDescendingThenEmail() = runTest {
        val remote = FakeAccountRemote(
            accounts = mutableListOf(
                AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                AccountSummary("u2", "a@example.com", "A", true, false, false, 0L, 200L),
                AccountSummary("u3", "a2@example.com", "A2", true, false, true, 0L, 100L)
            )
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isSuccess)
        val accounts = result.getOrThrow()
        assertEquals(listOf("u2", "u3", "u1"), accounts.map { it.uid })
    }

    @Test
    fun listAccountsMapsServicePermissionDeniedToActionableMessage() = runTest {
        val remote = FakeAccountRemote(
            failList = IllegalStateException("PERMISSION_DENIED: Permission denied on the service.")
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("Firestore no está habilitado", ignoreCase = true))
        assertTrue(message.contains("API key", ignoreCase = true))
    }

    @Test
    fun listAccountsMapsMissingRulesToActionableMessage() = runTest {
        val remote = FakeAccountRemote(
            failList = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
    }

    @Test
    fun listAccountsMapsOfflineErrorToFirestoreUnavailableMessage() = runTest {
        val remote = FakeAccountRemote(
            failList = IllegalStateException("Failed to get collection because the client is offline.")
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("Firestore no está disponible", ignoreCase = true))
        assertTrue(message.contains("Cloud Firestore", ignoreCase = true))
    }

    @Test
    fun listAccountsMapsServerSourceOfflineErrorToActionableMessage() = runTest {
        val remote = FakeAccountRemote(
            failList = IllegalStateException(
                "Failed to get documents from server. (However, these documents may exist in the local cache. " +
                    "Run again without setting source to SERVER to retrieve the cached documents.)"
            )
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("Firestore no está disponible", ignoreCase = true))
        assertTrue(message.contains("Cloud Firestore", ignoreCase = true))
    }

    @Test
    fun listAccountsMapsUnknownErrorToFriendlyMessage() = runTest {
        val remote = FakeAccountRemote(
            failList = IllegalStateException("INTERNAL: something unexpected")
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.listAccounts()

        assertTrue(result.isFailure)
        val message = result.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("No se pudo consultar Firestore", ignoreCase = true))
        assertFalse(message.contains("INTERNAL"))
    }

    @Test
    fun setDisabledDelegatesToRemote() = runTest {
        val remote = FakeAccountRemote(
            accounts = mutableListOf(
                AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L)
            )
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.setDisabled("u1", true, "creator-uid")

        assertTrue(result.isSuccess)
        assertEquals(Triple("u1", true, "creator-uid"), remote.lastDisabledCall)
        assertTrue(remote.accounts.single().disabled)
    }

    @Test
    fun setDisabledReturnsFailureWhenFirestoreRejectsUpdate() = runTest {
        val remote = FakeAccountRemote(
            failSet = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        )
        val repo = AccountDirectoryRepository(remote)

        val result = repo.setDisabled("u1", true, "creator-uid")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
    }

    @Test
    fun resolveAccountLockLocksOnDisabledEvenFromCache() {
        val profile = AccountProfile("u1", "a@b.com", "A", true, false)

        val locked = resolveAccountLock(null, profile, AccountGateResult.DISABLED, fromCache = true)

        assertNotNull(locked)
        assertEquals("u1", locked!!.uid)
        assertEquals("a@b.com", locked.email)
    }

    @Test
    fun resolveAccountLockKeepsLockWhenAllowedComesOnlyFromCache() {
        val profile = AccountProfile("u1", "a@b.com", "A", true, false)
        val current = LockedAccount("u1", "a@b.com")

        val result = resolveAccountLock(current, profile, AccountGateResult.ALLOWED, fromCache = true)

        assertEquals(current, result)
    }

    @Test
    fun resolveAccountLockClearsOnlyWithFreshAllowedForSameUid() {
        val profile = AccountProfile("u1", "a@b.com", "A", true, false)
        val current = LockedAccount("u1", "a@b.com")

        assertNull(resolveAccountLock(current, profile, AccountGateResult.ALLOWED, fromCache = false))
        assertEquals(
            current,
            resolveAccountLock(current, profile.copy(uid = "u2"), AccountGateResult.ALLOWED, fromCache = false)
        )
    }

    @Test
    fun resolveAccountLockNeverLocksCreatorAndKeepsLockOnUnavailable() {
        val creator = AccountProfile("c1", "c@b.com", "C", true, true)
        assertNull(resolveAccountLock(LockedAccount("c1", "c@b.com"), creator, AccountGateResult.DISABLED))

        val current = LockedAccount("u1", "a@b.com")
        val profile = AccountProfile("u1", "a@b.com", "A", true, false)
        assertEquals(current, resolveAccountLock(current, profile, AccountGateResult.UNAVAILABLE))
    }

    @Test
    fun observeStatusForwardsRemoteEvents() = runTest {
        val event = AccountStatusEvent(AccountGateResult.DISABLED, fromCache = false)
        val remote = object : AccountDirectoryRemote {
            override suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult = AccountGateResult.ALLOWED
            override suspend fun status(uid: String): AccountGateResult = AccountGateResult.ALLOWED
            override suspend fun list(): List<AccountSummary> = emptyList()
            override suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String) = Unit
            override fun observeStatus(uid: String) = flowOf(event)
        }
        val repo = AccountDirectoryRepository(remote)

        assertEquals(listOf(event), repo.observeStatus("u1").toList())
    }

    @Test
    fun observeAccountsSortsSuccessAndMapsErrorsToFriendlyMessage() = runTest {
        val remote = FakeAccountRemote(
            observedEvents = listOf(
                AccountListEvent.Success(
                    accounts = listOf(
                        AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                        AccountSummary("u2", "a@example.com", "A", true, false, false, 0L, 200L)
                    ),
                    fromCache = true
                ),
                AccountListEvent.Error(
                    IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
                )
            )
        )
        val repo = AccountDirectoryRepository(remote)

        val events = repo.observeAccounts().toList()

        assertEquals(2, events.size)
        val loaded = events[0] as AccountListEvent.Success
        assertEquals(listOf("u2", "u1"), loaded.accounts.map { it.uid })
        assertTrue(loaded.fromCache)
        val failed = events[1] as AccountListEvent.Error
        assertTrue(failed.error.message.orEmpty().contains("reglas", ignoreCase = true))
    }

    @Test
    fun touchPresenceDelegatesAndIgnoresFailures() = runTest {
        val remote = FakeAccountRemote()
        val repo = AccountDirectoryRepository(remote)

        repo.touchPresence("u1")
        assertEquals("u1", remote.touchUid)

        remote.touchError = IllegalStateException("offline")
        repo.touchPresence("u1")
    }

    @Test
    fun presenceLabelShowsOnlineWindowAndRelativeDates() {
        val zone = ZoneId.of("UTC")
        val locale = Locale.forLanguageTag("es-ES")
        val now = Instant.parse("2026-12-21T12:00:00Z").toEpochMilli()

        assertEquals("En línea ahora", presenceLabel(now - 30_000L, now, zone, locale))
        assertTrue(isAccountOnline(now - 30_000L, now))
        assertFalse(isAccountOnline(now - 5 * 60_000L, now))

        assertEquals("Última vez: Hoy 11:45", presenceLabel(now - 15 * 60_000L, now, zone, locale))
        val yesterday = Instant.parse("2026-12-20T23:50:00Z").toEpochMilli()
        assertEquals("Última vez: Ayer 23:50", presenceLabel(yesterday, now, zone, locale))
        val old = Instant.parse("2026-12-19T08:05:00Z").toEpochMilli()
        assertEquals("Última vez: 19/12/2026 08:05", presenceLabel(old, now, zone, locale))
        assertEquals("Última vez: desconocida", presenceLabel(0L, now, zone, locale))
    }
}
