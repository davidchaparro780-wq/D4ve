package com.auraplayer

import com.auraplayer.data.repository.AccountDeletionGateway
import com.auraplayer.data.repository.AuthGateway
import com.auraplayer.data.repository.AuthUser
import com.auraplayer.data.repository.UserManager
import com.auraplayer.data.repository.UserStore
import com.auraplayer.util.CreatorConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryUserStore : UserStore {
    private val strings = mutableMapOf<String, String>()
    private val longs = mutableMapOf<String, Long>()
    var legacyCleared = false

    override fun getString(key: String): String? = strings[key]
    override fun putString(key: String, value: String) { strings[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
    override fun putLong(key: String, value: Long) { longs[key] = value }
    override fun remove(key: String) { strings.remove(key); longs.remove(key) }
    override fun clearLegacyAuthData() { legacyCleared = true }
}

private class FakeAuthGateway : AuthGateway {
    private data class Account(val password: String, var user: AuthUser)

    private val listeners = mutableListOf<(AuthUser?) -> Unit>()
    private val accounts = mutableMapOf<String, Account>()
    private var active: AuthUser? = null
    private var anonymousCounter = 0

    var verificationsSent = 0
    var resetEmails = mutableListOf<String>()
    var updateDisplayNameCalls = 0

    override val currentUser: AuthUser?
        get() = active

    override fun addAuthStateListener(listener: (AuthUser?) -> Unit) {
        listeners += listener
    }

    private fun publish(user: AuthUser?) {
        active = user
        listeners.forEach { it(user) }
    }

    private fun normalize(email: String) = email.trim().lowercase()

    override suspend fun signInWithEmail(email: String, password: String): AuthUser {
        val account = accounts[normalize(email)] ?: throw IllegalStateException("No existe una cuenta con este correo")
        if (account.password != password) throw IllegalStateException("Correo o contraseña incorrectos")
        publish(account.user)
        return account.user
    }

    override suspend fun createUserWithEmail(email: String, password: String): AuthUser {
        val key = normalize(email)
        if (accounts.containsKey(key)) throw IllegalStateException("Este correo ya está registrado")
        val user = AuthUser(
            uid = "uid_$key",
            email = email.trim(),
            displayName = null,
            isEmailVerified = false,
            isAnonymous = false
        )
        accounts[key] = Account(password, user)
        publish(user)
        return user
    }

    override suspend fun signInAnonymously(): AuthUser {
        anonymousCounter++
        val guest = AuthUser(
            uid = "anon_$anonymousCounter",
            email = null,
            displayName = null,
            isEmailVerified = false,
            isAnonymous = true
        )
        publish(guest)
        return guest
    }

    override fun signOut() {
        publish(null)
    }

    override suspend fun sendEmailVerification() {
        verificationsSent++
    }

    override suspend fun sendPasswordResetEmail(email: String) {
        resetEmails += email
    }

    override suspend fun updateDisplayName(name: String) {
        updateDisplayNameCalls++
        val current = active ?: return
        val updated = current.copy(displayName = name)
        active = updated
        accounts[normalize(current.email ?: "")]?.user = updated
    }

    override suspend fun reloadCurrentUser(): AuthUser? = active

    var applyActionCodeCalls = 0

    override suspend fun applyActionCode(code: String): Boolean {
        applyActionCodeCalls++
        if (code == "invalid") return false
        markActiveEmailVerified()
        return true
    }

    var reauthCalls = 0
    var deleteCalls = 0
    var deleteShouldFail = false

    override suspend fun reauthenticateWithPassword(password: String): Boolean {
        reauthCalls++
        if (password != "secret123") throw IllegalStateException("Correo o contraseña incorrectos")
        return true
    }

    override suspend fun deleteCurrentUser(): Boolean {
        deleteCalls++
        if (deleteShouldFail) throw IllegalStateException("ERROR_NETWORK_REQUEST_FAILED")
        publish(null)
        return true
    }

    /** Simula un proveedor comprometido que inyecta un displayName de creador en la sesión activa. */
    fun spoofActiveDisplayName(spoofName: String) {
        val current = active ?: return
        val updated = current.copy(displayName = spoofName)
        active = updated
        accounts[normalize(current.email ?: "")]?.user = updated
    }

    /** Simula que el usuario pulsó el enlace del correo (sin notificar al listener). */
    fun markActiveEmailVerified() {
        val current = active ?: return
        val updated = current.copy(isEmailVerified = true)
        active = updated
        accounts[normalize(current.email ?: "")]?.user = updated
    }
}

private class FakeAccountDeletion : AccountDeletionGateway {
    var deletedUid: String? = null
    var failure: Exception? = null

    override suspend fun deleteAccountData(uid: String) {
        failure?.let { throw it }
        deletedUid = uid
    }
}

class UserManagerAuthTest {

    @Test
    fun creatorOnlyAfterVerifiedEmailAndAntiSpoofName() = runBlocking {
        val auth = FakeAuthGateway()
        val store = InMemoryUserStore()
        val manager = UserManager(store = store, auth = auth)

        assertTrue(store.legacyCleared)
        assertNull(manager.currentUser)

        val register = manager.register("David", CreatorConfig.CREATOR_EMAIL, "Password123")
        val registered = register.getOrThrow()
        assertFalse(registered.isEmailVerified)
        assertFalse(registered.isCreator)
        assertNotEquals("Creador Oficial", registered.name)
        assertEquals("David", registered.name)
        assertEquals(1, auth.verificationsSent)

        // Aún sin verificar no obtiene el rango de creador.
        manager.refreshUser().getOrThrow()
        assertFalse(manager.currentUser!!.isCreator)

        // Tras verificar el correo y refrescar, obtiene apodo e insignia de creador.
        auth.markActiveEmailVerified()
        val refreshed = manager.refreshUser().getOrThrow()
        assertTrue(refreshed.isEmailVerified)
        assertTrue(refreshed.isCreator)
        assertEquals("Creador Oficial", refreshed.name)

        // Cerrar sesión y volver a entrar conserva el estado verificado del proveedor.
        manager.logout()
        assertNull(manager.currentUser)

        val login = manager.login(CreatorConfig.CREATOR_EMAIL, "Password123").getOrThrow()
        assertTrue(login.isCreator)
        assertEquals("Creador Oficial", login.name)
    }

    @Test
    fun registerLoginAndSignOutRoundTrip() = runBlocking {
        val auth = FakeAuthGateway()
        val store = InMemoryUserStore()
        val manager = UserManager(store = store, auth = auth)

        val email = "melomano@example.com"
        val created = manager.register("Melómano", email, "secret123", "🎧").getOrThrow()
        assertNotNull(created)
        assertEquals("Melómano", created.name)
        assertEquals(email, created.email)
        assertFalse(created.isCreator)
        assertFalse(created.isGuest)

        manager.logout()
        assertNull(manager.currentUser)
        assertFalse(manager.isLoggedIn)

        val loggedIn = manager.login("  $email ", "secret123").getOrThrow()
        assertEquals("Melómano", loggedIn.name)
        assertTrue(manager.isLoggedIn)
        assertTrue(auth.resetEmails.isEmpty())

        val badLogin = manager.login(email, "wrong-password")
        assertTrue(badLogin.isFailure)

        manager.logout()
        assertNull(manager.currentUser)
    }

    @Test
    fun nonCreatorCannotSpoofCreatorNameOrRank() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        val created = manager.register("Creador Oficial", "fan@example.com", "secret123").getOrThrow()
        assertFalse(created.isCreator)
        assertNotEquals("Creador Oficial", created.name)
        assertEquals("fan", created.name)

        // Aunque el proveedor permita cambiar el displayName, nunca concede creador.
        val updated = manager.updateProfile("Creador Oficial", "🎧").getOrThrow()
        assertFalse(updated.isCreator)
        assertNotEquals("Creador Oficial", updated.name)

        // Correo parecido al del creador tampoco concede el rango.
        manager.logout()
        val nearMiss = manager.register("Casi", "davidchaparro7801@gmail.com", "secret123").getOrThrow()
        auth.markActiveEmailVerified()
        val verifiedNear = manager.refreshUser().getOrThrow()
        assertTrue(verifiedNear.isEmailVerified)
        assertFalse(verifiedNear.isCreator)
        assertNotEquals("Creador Oficial", verifiedNear.name)
    }

    @Test
    fun unverifiedCreatorEmailKeepsCreatorBadgeOff() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        val created = manager.register("Creador Oficial", CreatorConfig.CREATOR_EMAIL, "secret123").getOrThrow()
        assertFalse(created.isEmailVerified)
        assertFalse(created.isCreator)
        assertNotEquals("Creador Oficial", created.name)
    }

    @Test
    fun verifiedNonCreatorCannotSpoofRankViaProviderDisplayName() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        manager.register("Fan", "fan2@example.com", "secret123", "🎧").getOrThrow()
        auth.markActiveEmailVerified()
        val verified = manager.refreshUser().getOrThrow()
        assertTrue(verified.isEmailVerified)
        assertFalse(verified.isCreator)

        // Incluso si el proveedor de auth devuelve el displayName reservado, no otorga rango.
        auth.spoofActiveDisplayName("Creador Oficial")
        val refreshed = manager.refreshUser().getOrThrow()
        assertTrue(refreshed.isEmailVerified)
        assertFalse(refreshed.isCreator)
        assertNotEquals("Creador Oficial", refreshed.name)
        // Al rechazar el nombre reservado cae al prefijo del correo, nunca a "Creador Oficial".
        assertEquals("fan2", refreshed.name)
    }

    @Test
    fun anonymousGuestLoginNeedsNoPasswordAndGetsNoCreatorStatus() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        val guest = manager.guestLogin().getOrThrow()
        assertTrue(guest.isGuest)
        assertTrue(guest.isCreator.not())
        assertEquals("Melómano Invitado", guest.name)
        assertEquals("", guest.email)
        assertFalse(guest.isEmailVerified)

        manager.logout()
        assertNull(manager.currentUser)
    }

    @Test
    fun passwordResetAndVerificationResendDelegateToGateway() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        assertTrue(manager.resetPassword("fan@example.com").isSuccess)
        assertEquals(listOf("fan@example.com"), auth.resetEmails)
        assertTrue(manager.resetPassword("no-es-correo").isFailure)

        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()
        assertTrue(manager.resendVerificationEmail().isSuccess)
        assertTrue(auth.verificationsSent >= 2)
    }

    @Test
    fun verificationResendCooldownStartsAfterRegisterAndResend() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()
        val now = System.currentTimeMillis()
        assertTrue(manager.verificationResendRemainingMs(now) > 0L)
        assertEquals(0L, manager.verificationResendRemainingMs(now + 60_001L))

        manager.logout()
        assertEquals(0L, manager.verificationResendRemainingMs(now))
    }

    @Test
    fun applyEmailVerificationCodeVerifiesSessionAndHandlesLoggedOut() = runBlocking {
        val auth = FakeAuthGateway()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth)

        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()
        assertFalse(manager.currentUser!!.isEmailVerified)

        val invalid = manager.applyEmailVerificationCode("invalid")
        assertTrue(invalid.isFailure)
        assertTrue(invalid.exceptionOrNull()?.message.orEmpty().contains("no es válido", ignoreCase = true))

        val verified = manager.applyEmailVerificationCode("good-code").getOrThrow()
        assertTrue(verified!!.isEmailVerified)
        assertTrue(manager.currentUser!!.isEmailVerified)

        manager.logout()
        val loggedOut = manager.applyEmailVerificationCode("good-code").getOrThrow()
        assertNull(loggedOut)
    }

    @Test
    fun deleteAccountRequiresPasswordReauthenticatesAndCleansEverything() = runBlocking {
        val auth = FakeAuthGateway()
        val deletion = FakeAccountDeletion()
        val store = InMemoryUserStore()
        val manager = UserManager(store = store, auth = auth, accountDeletion = deletion)
        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()
        val uid = manager.currentUser!!.uid

        val noPassword = manager.deleteAccount()
        assertTrue(noPassword.isFailure)
        assertNull(deletion.deletedUid)
        assertEquals(0, auth.deleteCalls)
        assertNotNull(manager.currentUser)

        val wrongPassword = manager.deleteAccount("incorrecta")
        assertTrue(wrongPassword.isFailure)
        assertTrue(wrongPassword.exceptionOrNull()?.message.orEmpty().contains("incorrectos", ignoreCase = true))
        assertNull(deletion.deletedUid)
        assertEquals(0, auth.deleteCalls)
        assertNotNull(manager.currentUser)

        val ok = manager.deleteAccount("secret123")
        assertTrue(ok.isSuccess)
        assertEquals(uid, deletion.deletedUid)
        assertEquals(1, auth.deleteCalls)
        assertNull(manager.currentUser)
        assertFalse(manager.isLoggedIn)
        assertNull(store.getString("since_$uid"))
        assertNull(store.getString("emoji_$uid"))
    }

    @Test
    fun deleteGuestAccountNeedsNoPasswordAndRemovesCloudData() = runBlocking {
        val auth = FakeAuthGateway()
        val deletion = FakeAccountDeletion()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth, accountDeletion = deletion)
        val guest = manager.guestLogin().getOrThrow()

        val result = manager.deleteAccount()

        assertTrue(result.isSuccess)
        assertEquals(guest.uid, deletion.deletedUid)
        assertEquals(0, auth.reauthCalls)
        assertEquals(1, auth.deleteCalls)
        assertNull(manager.currentUser)
    }

    @Test
    fun creatorAccountCannotBeDeletedFromTheApp() = runBlocking {
        val auth = FakeAuthGateway()
        val deletion = FakeAccountDeletion()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth, accountDeletion = deletion)
        manager.register("Creador Oficial", CreatorConfig.CREATOR_EMAIL, "secret123").getOrThrow()
        auth.markActiveEmailVerified()
        manager.refreshUser().getOrThrow()
        assertTrue(manager.currentUser!!.isCreator)

        val result = manager.deleteAccount("secret123")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("Creador", ignoreCase = true))
        assertNull(deletion.deletedUid)
        assertEquals(0, auth.reauthCalls)
        assertEquals(0, auth.deleteCalls)
        assertNotNull(manager.currentUser)
    }

    @Test
    fun deleteAccountStopsBeforeAuthWhenCloudDeletionFails() = runBlocking {
        val auth = FakeAuthGateway()
        val deletion = FakeAccountDeletion().apply {
            failure = IllegalStateException("Firestore rechazó la operación. Publica las reglas actualizadas de firestore.rules.")
        }
        val manager = UserManager(store = InMemoryUserStore(), auth = auth, accountDeletion = deletion)
        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()

        val result = manager.deleteAccount("secret123")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("reglas", ignoreCase = true))
        assertEquals(0, auth.deleteCalls)
        assertNotNull(manager.currentUser)
    }

    @Test
    fun deleteAccountReportsAuthFailureAfterCloudDataWasDeleted() = runBlocking {
        val auth = FakeAuthGateway().apply { deleteShouldFail = true }
        val deletion = FakeAccountDeletion()
        val manager = UserManager(store = InMemoryUserStore(), auth = auth, accountDeletion = deletion)
        manager.register("Fan", "fan@example.com", "secret123").getOrThrow()
        val uid = manager.currentUser!!.uid

        val result = manager.deleteAccount("secret123")

        assertTrue(result.isFailure)
        assertEquals(uid, deletion.deletedUid)
        assertEquals(1, auth.deleteCalls)
        assertNotNull(manager.currentUser)
    }
}
