package com.auraplayer

import com.auraplayer.data.repository.AccountDirectoryRemote
import com.auraplayer.data.repository.AccountDirectoryRepository
import com.auraplayer.data.repository.AccountGateResult
import com.auraplayer.data.repository.AccountKindFilter
import com.auraplayer.data.repository.AccountListEvent
import com.auraplayer.data.repository.AccountProfile
import com.auraplayer.data.repository.AccountSortOrder
import com.auraplayer.data.repository.AccountStateWriteMode
import com.auraplayer.data.repository.AccountStatusEvent
import com.auraplayer.data.repository.AccountStatusFilter
import com.auraplayer.data.repository.AccountSummary
import com.auraplayer.data.repository.CreatorAuditAction
import com.auraplayer.data.repository.CreatorAuditEntry
import com.auraplayer.data.repository.FirestoreAccountDeletionGateway
import com.auraplayer.data.repository.FirestoreAccountDirectoryRemote
import com.auraplayer.data.repository.LockedAccount
import com.auraplayer.data.repository.auditTargetLabel
import com.auraplayer.data.repository.deviceInfoLabel
import com.auraplayer.data.repository.filterAndSortAccounts
import com.auraplayer.data.repository.isAccountOnline
import com.auraplayer.data.repository.isFirestorePermissionDenied
import com.auraplayer.data.repository.presenceLabel
import com.auraplayer.data.repository.readAccountLockOrDefault
import com.auraplayer.data.repository.resolveAccountLock
import com.auraplayer.data.repository.runAccountStateWritePlan
import kotlinx.coroutines.CancellationException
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
    var touchError: Exception? = null,
    var auditEntries: MutableList<CreatorAuditEntry> = mutableListOf(),
    var failAudit: Exception? = null,
    var deleteFailure: Exception? = null,
) : AccountDirectoryRemote {
    var lastRegistered: AccountProfile? = null
    var lastDisabledCall: Triple<String, Boolean, String>? = null
    var lastDisabledReason: String? = null
    var touchUid: String? = null
    var lastTouchDevice: Triple<String, String, String>? = null
    var deletedUid: String? = null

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

    override suspend fun setDisabled(
        uid: String,
        disabled: Boolean,
        byUid: String,
    ) {
        failSet?.let { throw it }
        lastDisabledCall = Triple(uid, disabled, byUid)
        accounts =
            accounts.map {
                if (it.uid == uid) {
                    it.copy(
                        disabled = disabled,
                        disabledReason = if (disabled) lastDisabledReason.orEmpty() else "",
                    )
                } else {
                    it
                }
            }.toMutableList()
    }

    override suspend fun setDisabledWithReason(
        uid: String,
        disabled: Boolean,
        byUid: String,
        reason: String,
    ) {
        lastDisabledReason = reason
        setDisabled(uid, disabled, byUid)
    }

    override fun observeAccounts(): Flow<AccountListEvent> = flowOf(*observedEvents.toTypedArray())

    override suspend fun touchPresence(uid: String) {
        touchPresence(uid, "", "")
    }

    override suspend fun touchPresence(
        uid: String,
        deviceBrand: String,
        deviceModel: String,
    ) {
        touchError?.let { throw it }
        touchUid = uid
        lastTouchDevice = Triple(uid, deviceBrand, deviceModel)
    }

    override suspend fun listAudit(limit: Int): List<CreatorAuditEntry> {
        failAudit?.let { throw it }
        return auditEntries.take(limit)
    }

    override suspend fun deleteAccountData(uid: String) {
        deleteFailure?.let { throw it }
        deletedUid = uid
    }
}

class AccountDirectoryTest {
    @Test
    fun parseSummaryReadsProfileAndDisabledFlag() {
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "uid-1",
                mapOf(
                    "email" to "nuevo@example.com",
                    "displayName" to "Nuevo Usuario",
                    "emailVerified" to true,
                    "isCreator" to false,
                    "disabled" to true,
                    "createdAt" to 1_700_000_000_000L,
                    "lastSeenAt" to 1_700_000_100_000L,
                ),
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
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "uid-2",
                mapOf("email" to "melomano@example.com", "lastSeenAt" to 42L),
            )
        assertNotNull(summary)
        assertEquals("melomano", summary!!.displayName)
        assertFalse(summary.disabled)
        assertFalse(summary.emailVerified)
        assertEquals(0L, summary.createdAt)
    }

    @Test
    fun parseSummaryIgnoresLegacySyncOnlyDocuments() {
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "uid-3",
                mapOf("schemaVersion" to 2, "updatedAt" to 10L, "settings" to emptyMap<String, Any>()),
            )
        assertNull(summary)
        assertNull(FirestoreAccountDirectoryRemote.parseSummary("uid-4", null))
    }

    @Test
    fun checkAndRegisterReturnsDisabledWhenAccountIsBlocked() =
        runTest {
            val remote = FakeAccountRemote(registerResult = AccountGateResult.DISABLED)
            val repo = AccountDirectoryRepository(remote)
            val profile = AccountProfile("uid-1", "a@b.com", "A", true, false)

            val result = repo.checkAndRegister(profile)

            assertEquals(AccountGateResult.DISABLED, result)
            assertEquals("uid-1", remote.lastRegistered?.uid)
        }

    @Test
    fun checkAndRegisterReturnsUnavailableOnNetworkError() =
        runTest {
            val remote = FakeAccountRemote(registerResult = AccountGateResult.UNAVAILABLE)
            val repo = AccountDirectoryRepository(remote)

            val result = repo.checkAndRegister(AccountProfile("uid-1", "a@b.com", "A", true, false))

            assertEquals(AccountGateResult.UNAVAILABLE, result)
        }

    @Test
    fun listAccountsSortsByLastSeenDescendingThenEmail() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                            AccountSummary("u2", "a@example.com", "A", true, false, false, 0L, 200L),
                            AccountSummary("u3", "a2@example.com", "A2", true, false, true, 0L, 100L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isSuccess)
            val accounts = result.getOrThrow()
            assertEquals(listOf("u2", "u3", "u1"), accounts.map { it.uid })
        }

    @Test
    fun listAccountsMapsServicePermissionDeniedToActionableMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failList = IllegalStateException("PERMISSION_DENIED: Permission denied on the service."),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue(message.contains("Firestore no está habilitado", ignoreCase = true))
            assertTrue(message.contains("API key", ignoreCase = true))
        }

    @Test
    fun listAccountsMapsMissingRulesToActionableMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failList = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions."),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
        }

    @Test
    fun listAccountsMapsOfflineErrorToFirestoreUnavailableMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failList = IllegalStateException("Failed to get collection because the client is offline."),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue(message.contains("Firestore no está disponible", ignoreCase = true))
            assertTrue(message.contains("Cloud Firestore", ignoreCase = true))
        }

    @Test
    fun listAccountsMapsServerSourceOfflineErrorToActionableMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failList =
                        IllegalStateException(
                            "Failed to get documents from server. (However, these documents may exist in the local cache. " +
                                "Run again without setting source to SERVER to retrieve the cached documents.)",
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue(message.contains("Firestore no está disponible", ignoreCase = true))
            assertTrue(message.contains("Cloud Firestore", ignoreCase = true))
        }

    @Test
    fun listAccountsMapsUnknownErrorToFriendlyMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failList = IllegalStateException("INTERNAL: something unexpected"),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.listAccounts()

            assertTrue(result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue(message.contains("No se pudo consultar Firestore", ignoreCase = true))
            assertFalse(message.contains("INTERNAL"))
        }

    @Test
    fun setDisabledDelegatesToRemote() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.setDisabled("u1", true, "creator-uid")

            assertTrue(result.isSuccess)
            assertEquals(Triple("u1", true, "creator-uid"), remote.lastDisabledCall)
            assertTrue(remote.accounts.single().disabled)
        }

    @Test
    fun setDisabledReturnsFailureWhenFirestoreRejectsUpdate() =
        runTest {
            val remote =
                FakeAccountRemote(
                    failSet = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions."),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.setDisabled("u1", true, "creator-uid")

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
        }

    @Test
    fun setDisabledRejectsDisablingCreatorOwnAccount() =
        runTest {
            val remote = FakeAccountRemote()
            val repo = AccountDirectoryRepository(remote)

            val result = repo.setDisabled("creator-uid", true, "creator-uid", "Motivo valido")

            assertTrue(result.isFailure)
            assertTrue(
                result.exceptionOrNull()?.message.orEmpty()
                    .contains("no puede inhabilitar su propia cuenta", ignoreCase = true),
            )
            assertNull(remote.lastDisabledCall)
        }

    @Test
    fun setDisabledRequiresReasonOfAtLeastThreeCharacters() =
        runTest {
            val remote = FakeAccountRemote()
            val repo = AccountDirectoryRepository(remote)

            val result = repo.setDisabled("u1", true, "creator-uid", "  ab  ")

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("al menos 3 caracteres"))
            assertNull(remote.lastDisabledCall)
        }

    @Test
    fun setDisabledWithReasonTrimsAndTruncatesReasonAndAllowsEnableWithoutReason() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)
            val longReason = "x".repeat(250)

            val disable = repo.setDisabled("u1", true, "creator-uid", "  $longReason  ")
            assertTrue(disable.isSuccess)
            assertEquals(200, remote.lastDisabledReason?.length)
            assertEquals("u1", remote.lastDisabledCall?.first)
            assertTrue(remote.accounts.single().disabled)

            val enable = repo.setDisabled("u1", false, "creator-uid", "")
            assertTrue(enable.isSuccess)
            assertEquals("", remote.lastDisabledReason)
            assertFalse(remote.accounts.single().disabled)
        }

    @Test
    fun enabledAccountWriteSurvivesPermissionDeniedFallbackPlan() =
        runTest {
            val attempts = mutableListOf<AccountStateWriteMode>()
            val used =
                runAccountStateWritePlan(
                    attempt = { mode ->
                        attempts += mode
                        when (mode) {
                            AccountStateWriteMode.ATOMIC_WITH_LOCK ->
                                throw IllegalStateException("PERMISSION_DENIED")
                            AccountStateWriteMode.PROFILE_WITH_REASON ->
                                throw IllegalStateException("Missing or insufficient permissions.")
                            AccountStateWriteMode.LEGACY_PROFILE -> Unit
                        }
                    },
                )
            assertEquals(AccountStateWriteMode.LEGACY_PROFILE, used)
            assertEquals(AccountStateWriteMode.entries.toList(), attempts)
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
            resolveAccountLock(current, profile.copy(uid = "u2"), AccountGateResult.ALLOWED, fromCache = false),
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
    fun observeStatusForwardsRemoteEvents() =
        runTest {
            val event = AccountStatusEvent(AccountGateResult.DISABLED, fromCache = false)
            val remote =
                object : AccountDirectoryRemote {
                    override suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult = AccountGateResult.ALLOWED

                    override suspend fun status(uid: String): AccountGateResult = AccountGateResult.ALLOWED

                    override suspend fun list(): List<AccountSummary> = emptyList()

                    override suspend fun setDisabled(
                        uid: String,
                        disabled: Boolean,
                        byUid: String,
                    ) = Unit

                    override fun observeStatus(uid: String) = flowOf(event)
                }
            val repo = AccountDirectoryRepository(remote)

            assertEquals(listOf(event), repo.observeStatus("u1").toList())
        }

    @Test
    fun observeAccountsSortsSuccessAndMapsErrorsToFriendlyMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    observedEvents =
                        listOf(
                            AccountListEvent.Success(
                                accounts =
                                    listOf(
                                        AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                                        AccountSummary("u2", "a@example.com", "A", true, false, false, 0L, 200L),
                                    ),
                                fromCache = true,
                                rawCount = 50,
                                nextCursor = "u2",
                            ),
                            AccountListEvent.Error(
                                IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions."),
                            ),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val events = repo.observeAccounts().toList()

            assertEquals(2, events.size)
            val loaded = events[0] as AccountListEvent.Success
            assertEquals(listOf("u2", "u1"), loaded.accounts.map { it.uid })
            assertTrue(loaded.fromCache)
            assertEquals(50, loaded.rawCount)
            assertEquals("u2", loaded.nextCursor)
            val failed = events[1] as AccountListEvent.Error
            assertTrue(failed.error.message.orEmpty().contains("reglas", ignoreCase = true))
        }

    @Test
    fun touchPresenceDelegatesAndIgnoresFailures() =
        runTest {
            val remote = FakeAccountRemote()
            val repo = AccountDirectoryRepository(remote)

            repo.touchPresence("u1", "Infinix", "X6528")
            assertEquals("u1", remote.touchUid)
            assertEquals(Triple("u1", "Infinix", "X6528"), remote.lastTouchDevice)

            remote.touchError = IllegalStateException("offline")
            repo.touchPresence("u1", "Infinix", "X6528")
        }

    @Test
    fun deviceInfoLabelFormatsBrandAndModelWithoutDuplicatingIt() {
        assertEquals("Infinix X6528", deviceInfoLabel("Infinix", "X6528"))
        assertEquals("Samsung SM-A546E", deviceInfoLabel("samsung", "SM-A546E"))
        assertEquals("Infinix X6528", deviceInfoLabel("Infinix", "Infinix X6528"))
        assertEquals("Infinix", deviceInfoLabel("Infinix", "  "))
        assertEquals("Pixel 8", deviceInfoLabel("", "Pixel 8"))
        assertEquals("", deviceInfoLabel("", "   "))
    }

    @Test
    fun parseSummaryReadsGuestAndDeviceInfo() {
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "guest-uid",
                mapOf(
                    "email" to "",
                    "displayName" to "Melómano Invitado",
                    "isGuest" to true,
                    "deviceBrand" to "Infinix",
                    "deviceModel" to "X6528",
                    "lastSeenAt" to 1234L,
                ),
            )
        assertNotNull(summary)
        assertTrue(summary!!.isGuest)
        assertEquals("", summary.email)
        assertEquals("Melómano Invitado", summary.displayName)
        assertEquals("Infinix", summary.deviceBrand)
        assertEquals("X6528", summary.deviceModel)
        assertEquals(1234L, summary.lastSeenAt)
    }

    @Test
    fun parseSummaryShowsGuestEvenWithoutNameOrEmail() {
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "guest-uid-2",
                mapOf(
                    "isGuest" to true,
                    "deviceBrand" to "motorola",
                    "deviceModel" to "moto g84 5G",
                ),
            )
        assertNotNull(summary)
        assertTrue(summary!!.isGuest)
        assertEquals("Invitado anónimo", summary.displayName)
        assertEquals("Motorola moto g84 5G", deviceInfoLabel(summary.deviceBrand, summary.deviceModel))
    }

    @Test
    fun filterAndSortAccountsFindsGuestsAndMatchesPhoneBrand() {
        val accounts =
            listOf(
                AccountSummary("u1", "zeta@example.com", "Zeta", true, false, false, 0L, 300L),
                AccountSummary(
                    uid = "g1",
                    email = "",
                    displayName = "Melómano Invitado",
                    emailVerified = false,
                    isCreator = false,
                    disabled = false,
                    createdAt = 0L,
                    lastSeenAt = 400L,
                    isGuest = true,
                    deviceBrand = "Infinix",
                    deviceModel = "X6528",
                ),
            )

        assertEquals(listOf("g1"), filterAndSortAccounts(accounts, query = "infinix").map { it.uid })
        assertEquals(listOf("g1"), filterAndSortAccounts(accounts, query = "X6528").map { it.uid })
        assertEquals(listOf("g1"), filterAndSortAccounts(accounts, query = "anónimo").map { it.uid })
        assertEquals(listOf("g1", "u1"), filterAndSortAccounts(accounts).map { it.uid })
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

    @Test
    fun parseSummaryReadsDisabledReason() {
        val summary =
            FirestoreAccountDirectoryRemote.parseSummary(
                "uid-r",
                mapOf(
                    "email" to "r@example.com",
                    "disabled" to true,
                    "disabledReason" to "  Incumplimiento de normas  ",
                ),
            )
        assertNotNull(summary)
        assertTrue(summary!!.disabled)
        assertEquals("Incumplimiento de normas", summary.disabledReason)
    }

    @Test
    fun setDisabledWithReasonForwardsTrimmedReason() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "b@example.com", "B", true, false, false, 0L, 100L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val result = repo.setDisabled("u1", true, "creator-uid", "  Spam masivo  ")

            assertTrue(result.isSuccess)
            assertEquals(Triple("u1", true, "creator-uid"), remote.lastDisabledCall)
            assertEquals("Spam masivo", remote.lastDisabledReason)
            assertEquals("Spam masivo", remote.accounts.single().disabledReason)
        }

    @Test
    fun setDisabledRejectsCreatorSelfDisableAndBlankReason() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("creator-uid", "creator@example.com", "Creador", true, true, false, 0L, 100L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val self = repo.setDisabled("creator-uid", true, "creator-uid", "Prueba")
            assertTrue(self.isFailure)
            assertTrue(self.exceptionOrNull()?.message.orEmpty().contains("propia cuenta", ignoreCase = true))
            assertNull(remote.lastDisabledCall)

            val blank = repo.setDisabled("other-uid", true, "creator-uid", "  ")
            assertTrue(blank.isFailure)
            assertTrue(blank.exceptionOrNull()?.message.orEmpty().contains("motivo", ignoreCase = true))
            assertNull(remote.lastDisabledCall)

            val enable = repo.setDisabled("other-uid", false, "creator-uid", "")
            assertTrue(enable.isSuccess)
            assertEquals(Triple("other-uid", false, "creator-uid"), remote.lastDisabledCall)
        }

    @Test
    fun filterAndSortAccountsFiltersByStatusQueryAndOrder() {
        val accounts =
            listOf(
                AccountSummary("u1", "zeta@example.com", "Zeta", true, false, false, 0L, 300L),
                AccountSummary("u2", "alfa@example.com", "Alfa", true, false, true, 0L, 100L, "Spam"),
                AccountSummary("u3", "beta@example.com", "Beta", true, false, false, 0L, 200L),
            )

        assertEquals(
            listOf("u1", "u3"),
            filterAndSortAccounts(accounts, filter = AccountStatusFilter.ACTIVE).map { it.uid },
        )
        assertEquals(
            listOf("u2"),
            filterAndSortAccounts(accounts, filter = AccountStatusFilter.DISABLED).map { it.uid },
        )
        assertEquals(
            listOf("u2"),
            filterAndSortAccounts(accounts, query = "alfa@").map { it.uid },
        )
        assertEquals(
            listOf("u2", "u3", "u1"),
            filterAndSortAccounts(accounts, sort = AccountSortOrder.NAME).map { it.uid },
        )
        assertEquals(
            listOf("u2", "u3", "u1"),
            filterAndSortAccounts(accounts, sort = AccountSortOrder.EMAIL).map { it.uid },
        )
        assertEquals(
            listOf("u1", "u3", "u2"),
            filterAndSortAccounts(accounts, sort = AccountSortOrder.RECENT).map { it.uid },
        )
    }

    @Test
    fun filterAndSortAccountsFiltersByKindGuestsAndRegistered() =
        runTest {
            val accounts =
                listOf(
                    AccountSummary("u1", "zeta@example.com", "Zeta", true, false, false, 0L, 300L),
                    AccountSummary("u2", "", "Invitado anónimo", false, false, false, 0L, 200L, isGuest = true),
                    AccountSummary("u3", "beta@example.com", "Beta", false, false, false, 0L, 100L),
                )

            assertEquals(
                listOf("u2"),
                filterAndSortAccounts(accounts, kind = AccountKindFilter.GUESTS).map { it.uid },
            )
            assertEquals(
                listOf("u1", "u3"),
                filterAndSortAccounts(accounts, kind = AccountKindFilter.REGISTERED).map { it.uid },
            )
            assertEquals(
                listOf("u1", "u2", "u3"),
                filterAndSortAccounts(accounts, kind = AccountKindFilter.ALL).map { it.uid },
            )
            assertEquals(
                listOf("u2"),
                filterAndSortAccounts(accounts, query = "invitado", kind = AccountKindFilter.GUESTS).map { it.uid },
            )
        }

    @Test
    fun searchAccountsQueriesWholeDirectoryOnServer() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "uno@example.com", "Uno", true, false, false, 0L, 300L),
                            AccountSummary("u2", "dos@example.com", "Dos", false, false, false, 0L, 200L, isGuest = true),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val found = repo.searchAccounts("dos@").getOrThrow()
            assertEquals(listOf("u2"), found.map { it.uid })

            val guests = repo.searchAccounts("", kind = AccountKindFilter.GUESTS).getOrThrow()
            assertEquals(listOf("u2"), guests.map { it.uid })
        }

    @Test
    fun loadAccountsPageUsesCursorAndReportsHasMore() =
        runTest {
            val remote =
                FakeAccountRemote(
                    accounts =
                        mutableListOf(
                            AccountSummary("u1", "c@example.com", "C", true, false, false, 0L, 300L),
                            AccountSummary("u2", "a@example.com", "A", true, false, false, 0L, 100L),
                            AccountSummary("u3", "b@example.com", "B", true, false, false, 0L, 200L),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val first = repo.loadAccountsPage(afterDocumentId = null, limit = 2).getOrThrow()
            assertEquals(listOf("u1", "u2"), first.accounts.map { it.uid })
            assertTrue(first.hasMore)
            assertEquals("u2", first.nextCursor)

            val second = repo.loadAccountsPage(afterDocumentId = first.nextCursor, limit = 2).getOrThrow()
            assertEquals(listOf("u3"), second.accounts.map { it.uid })
            assertFalse(second.hasMore)
            assertEquals("u3", second.nextCursor)
        }

    @Test
    fun parseAuditReadsEntryAndIgnoresInvalidDocuments() {
        val entry =
            FirestoreAccountDirectoryRemote.parseAudit(
                "audit-1",
                mapOf(
                    "targetUid" to "u1",
                    "targetEmail" to "u1@example.com",
                    "targetName" to "Usuario Uno",
                    "targetIsGuest" to false,
                    "action" to "disable",
                    "reason" to "  Spam masivo  ",
                    "byUid" to "creator-uid",
                    "byEmail" to "creator@example.com",
                    "createdAt" to 1_700_000_000_000L,
                ),
            )
        assertNotNull(entry)
        assertEquals("audit-1", entry!!.id)
        assertEquals("u1", entry.targetUid)
        assertEquals("Usuario Uno", entry.targetName)
        assertEquals(CreatorAuditAction.DISABLE, entry.action)
        assertEquals("Spam masivo", entry.reason)
        assertEquals("creator-uid", entry.byUid)
        assertEquals("creator@example.com", entry.byEmail)
        assertEquals(1_700_000_000_000L, entry.createdAt)

        val enable =
            FirestoreAccountDirectoryRemote.parseAudit(
                "audit-2",
                mapOf("targetUid" to "g1", "action" to "enable", "targetIsGuest" to true),
            )
        assertNotNull(enable)
        assertEquals(CreatorAuditAction.ENABLE, enable!!.action)
        assertTrue(enable.targetIsGuest)
        assertEquals("Invitado anónimo", auditTargetLabel(enable))

        assertNull(FirestoreAccountDirectoryRemote.parseAudit("x1", mapOf("action" to "disable")))
        assertNull(FirestoreAccountDirectoryRemote.parseAudit("x2", mapOf("targetUid" to "u1", "action" to "otra")))
        assertNull(FirestoreAccountDirectoryRemote.parseAudit("x3", null))
    }

    @Test
    fun listAuditReturnsEntriesAndMapsErrorsToFriendlyMessage() =
        runTest {
            val remote =
                FakeAccountRemote(
                    auditEntries =
                        mutableListOf(
                            CreatorAuditEntry(
                                id = "a1",
                                targetUid = "u1",
                                targetEmail = "u1@example.com",
                                targetName = "Uno",
                                targetIsGuest = false,
                                action = CreatorAuditAction.DISABLE,
                                reason = "Spam",
                                byUid = "creator-uid",
                                byEmail = "creator@example.com",
                                createdAt = 200L,
                            ),
                        ),
                )
            val repo = AccountDirectoryRepository(remote)

            val entries = repo.listAudit().getOrThrow()
            assertEquals(listOf("a1"), entries.map { it.id })
            assertEquals("Uno", auditTargetLabel(entries.single()))

            remote.failAudit = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
            val failed = repo.listAudit()
            assertTrue(failed.isFailure)
            assertTrue(failed.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
        }

    @Test
    fun accountStateWritePlanFallsBackOnlyOnPermissionErrors() =
        runTest {
            val attempts = mutableListOf<AccountStateWriteMode>()
            val denied = mutableListOf<AccountStateWriteMode>()
            val used =
                runAccountStateWritePlan(
                    attempt = { mode ->
                        attempts += mode
                        if (mode == AccountStateWriteMode.ATOMIC_WITH_LOCK) {
                            throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
                        }
                    },
                    onPermissionDenied = { mode, _ -> denied += mode },
                )
            assertEquals(AccountStateWriteMode.PROFILE_WITH_REASON, used)
            assertEquals(
                listOf(AccountStateWriteMode.ATOMIC_WITH_LOCK, AccountStateWriteMode.PROFILE_WITH_REASON),
                attempts,
            )
            assertEquals(listOf(AccountStateWriteMode.ATOMIC_WITH_LOCK), denied)
        }

    @Test
    fun accountStateWritePlanRetriesUntilLegacyProfile() =
        runTest {
            val attempts = mutableListOf<AccountStateWriteMode>()
            val used =
                runAccountStateWritePlan(
                    attempt = { mode ->
                        attempts += mode
                        if (mode != AccountStateWriteMode.LEGACY_PROFILE) {
                            throw IllegalStateException("Missing or insufficient permissions.")
                        }
                    },
                )
            assertEquals(AccountStateWriteMode.LEGACY_PROFILE, used)
            assertEquals(AccountStateWriteMode.entries.toList(), attempts)
        }

    @Test
    fun accountStateWritePlanDoesNotSwallowNonPermissionErrors() =
        runTest {
            val attempts = mutableListOf<AccountStateWriteMode>()
            val result =
                runCatching {
                    runAccountStateWritePlan(
                        attempt = { mode ->
                            attempts += mode
                            throw IllegalStateException("UNAVAILABLE: backend offline")
                        },
                    )
                }
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("UNAVAILABLE"))
            assertEquals(listOf(AccountStateWriteMode.ATOMIC_WITH_LOCK), attempts)
        }

    @Test
    fun permissionDeniedDetectionCoversFirestoreMessages() {
        assertTrue(isFirestorePermissionDenied(IllegalStateException("PERMISSION_DENIED: nope")))
        assertTrue(isFirestorePermissionDenied(IllegalStateException("Missing or insufficient permissions.")))
        assertFalse(isFirestorePermissionDenied(IllegalStateException("UNAVAILABLE: offline")))
    }

    @Test
    fun lockReadFallbackToleratesPermissionDeniedButPropagatesOtherErrors() =
        runTest {
            var tolerated = false
            val fallback =
                readAccountLockOrDefault(
                    fallback = false,
                    read = { throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.") },
                    onPermissionDenied = { tolerated = true },
                )
            assertFalse(fallback)
            assertTrue(tolerated)

            val available = readAccountLockOrDefault(fallback = false, read = { true })
            assertTrue(available)

            val failure =
                runCatching {
                    readAccountLockOrDefault(
                        fallback = false,
                        read = { throw IllegalStateException("UNAVAILABLE: backend offline") },
                    )
                }
            assertTrue(failure.isFailure)
            assertTrue(failure.exceptionOrNull()?.message.orEmpty().contains("UNAVAILABLE"))

            val cancelled =
                runCatching {
                    readAccountLockOrDefault(
                        fallback = false,
                        read = { throw CancellationException("cancelado") },
                    )
                }
            assertTrue(cancelled.isFailure)
            assertTrue(cancelled.exceptionOrNull() is CancellationException)
        }

    @Test
    fun deletionGatewayDelegatesAndMapsFirestoreErrors() =
        runTest {
            val remote = FakeAccountRemote()
            val gateway = FirestoreAccountDeletionGateway(remote)

            gateway.deleteAccountData("u1")
            assertEquals("u1", remote.deletedUid)

            remote.deleteFailure = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
            val failed = runCatching { gateway.deleteAccountData("u2") }
            assertTrue(failed.isFailure)
            assertTrue(failed.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
        }
}
