package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.auraplayer.util.AppLog
import com.auraplayer.util.CreatorConfig
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class UserProfile(
    val email: String,
    val name: String,
    val avatarEmoji: String = "◆",
    val memberTier: String = "DaVE VIP Melómano",
    val memberSince: String = "Septiembre 2026",
    val isGuest: Boolean = false,
    val lastSyncTime: Long = 0L,
    val uid: String = "",
    val isEmailVerified: Boolean = false,
    val isCreator: Boolean = false
)

/** Representación mínima e independiente de Android/Firebase del usuario autenticado. */
data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val isAnonymous: Boolean
)

/** Contrato de autenticación para permitir pruebas unitarias sin Firebase real. */
interface AuthGateway {
    val currentUser: AuthUser?
    fun addAuthStateListener(listener: (AuthUser?) -> Unit)
    suspend fun signInWithEmail(email: String, password: String): AuthUser
    suspend fun createUserWithEmail(email: String, password: String): AuthUser
    suspend fun signInAnonymously(): AuthUser
    fun signOut()
    suspend fun sendEmailVerification()
    suspend fun sendPasswordResetEmail(email: String)
    suspend fun updateDisplayName(name: String)
    suspend fun reloadCurrentUser(): AuthUser?
    /** Aplica un código de acción de Firebase (por ejemplo verifyEmail desde un enlace). */
    suspend fun applyActionCode(code: String): Boolean = false
    /** Reautentica con correo/contraseña antes de una operación sensible (eliminar cuenta). */
    suspend fun reauthenticateWithPassword(password: String): Boolean = false
    /** Elimina la cuenta actual de Firebase Authentication. */
    suspend fun deleteCurrentUser(): Boolean = false
}

/** Elimina los datos del usuario en la nube (perfil, subcolecciones) antes de borrar la cuenta de Auth. */
fun interface AccountDeletionGateway {
    suspend fun deleteAccountData(uid: String)
}

/** Tiempo mínimo entre reenvíos de correo de verificación desde la interfaz. */
internal const val EMAIL_VERIFICATION_RESEND_COOLDOWN_MS = 60_000L

/** Milisegundos que faltan para poder reenviar el correo de verificación. */
internal fun verificationResendCooldownRemainingMs(lastSentAtMs: Long, nowMs: Long): Long {
    if (lastSentAtMs <= 0L) return 0L
    val elapsed = nowMs - lastSentAtMs
    if (elapsed < 0L) return EMAIL_VERIFICATION_RESEND_COOLDOWN_MS
    return (EMAIL_VERIFICATION_RESEND_COOLDOWN_MS - elapsed).coerceAtLeast(0L)
}

/** Texto del botón de reenvío con cuenta atrás cuando el cooldown sigue activo. */
internal fun verificationResendButtonLabel(remainingMs: Long): String {
    if (remainingMs <= 0L) return "Reenviar correo"
    val seconds = (remainingMs + 999L) / 1000L
    return "Reenviar en ${seconds}s"
}

/** Implementación real de autenticación con Firebase Auth. */
class FirebaseAuthGateway(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : AuthGateway {

    init {
        // Los correos de verificación/restablecimiento salen en español desde Firebase.
        runCatching { auth.setLanguageCode("es") }
    }

    override val currentUser: AuthUser?
        get() = auth.currentUser?.toAuthUser()

    override fun addAuthStateListener(listener: (AuthUser?) -> Unit) {
        auth.addAuthStateListener { firebaseAuth -> listener(firebaseAuth.currentUser?.toAuthUser()) }
    }

    override suspend fun signInWithEmail(email: String, password: String): AuthUser {
        val result = auth.signInWithEmailAndPassword(email, password).awaitTask()
        return result.user?.toAuthUser() ?: throw IllegalStateException("No se pudo iniciar sesión")
    }

    override suspend fun createUserWithEmail(email: String, password: String): AuthUser {
        val result = auth.createUserWithEmailAndPassword(email, password).awaitTask()
        return result.user?.toAuthUser() ?: throw IllegalStateException("No se pudo crear la cuenta")
    }

    override suspend fun signInAnonymously(): AuthUser {
        val result = auth.signInAnonymously().awaitTask()
        return result.user?.toAuthUser() ?: throw IllegalStateException("No se pudo iniciar como invitado")
    }

    override fun signOut() {
        auth.signOut()
    }

    override suspend fun sendEmailVerification() {
        val user = auth.currentUser ?: throw IllegalStateException("No hay sesión activa")
        user.sendEmailVerification().awaitTask()
    }

    override suspend fun sendPasswordResetEmail(email: String) {
        auth.sendPasswordResetEmail(email).awaitTask()
    }

    override suspend fun updateDisplayName(name: String) {
        val user = auth.currentUser ?: return
        val request = UserProfileChangeRequest.Builder().setDisplayName(name).build()
        user.updateProfile(request).awaitTask()
    }

    override suspend fun reloadCurrentUser(): AuthUser? {
        val user = auth.currentUser ?: return null
        user.reload().awaitTask()
        // Fuerza un ID token nuevo para que los claims (email_verified) que validan
        // las reglas de Firestore reflejen la verificación de inmediato.
        runCatching { user.getIdToken(true).awaitTask() }
        return auth.currentUser?.toAuthUser()
    }

    override suspend fun applyActionCode(code: String): Boolean {
        auth.applyActionCode(code).awaitTask()
        return true
    }

    override suspend fun reauthenticateWithPassword(password: String): Boolean {
        val user = auth.currentUser ?: throw IllegalStateException("No hay sesión activa")
        val email = user.email?.trim().orEmpty()
        if (email.isBlank()) {
            throw IllegalStateException("La cuenta no tiene correo para confirmar la contraseña")
        }
        val credential = EmailAuthProvider.getCredential(email, password)
        user.reauthenticate(credential).awaitTask()
        return true
    }

    override suspend fun deleteCurrentUser(): Boolean {
        val user = auth.currentUser ?: throw IllegalStateException("No hay sesión activa")
        user.delete().awaitTask()
        return true
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        email = email,
        displayName = displayName,
        isEmailVerified = isEmailVerified,
        isAnonymous = isAnonymous
    )
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (!cont.isActive) return@addOnCompleteListener
        if (task.isSuccessful) {
            cont.resume(task.result)
        } else {
            cont.resumeWithException(task.exception ?: IllegalStateException("Error de autenticación"))
        }
    }
}

/** Persistencia local de metadatos no sensibles (avatar, antigüedad, respaldo simulado). */
interface UserStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
    fun remove(key: String)
    fun clearLegacyAuthData()
}

class SharedPrefsUserStore(context: Context) : UserStore {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("dave_user_profile_v2", Context.MODE_PRIVATE)

    init {
        clearLegacyAuthData()
    }

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)

    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun clearLegacyAuthData() {
        // Elimina contraseñas en texto plano y sesiones del esquema SharedPreferences anterior.
        val legacy = appContext.getSharedPreferences("dave_user_auth", Context.MODE_PRIVATE)
        if (legacy.all.isNotEmpty()) {
            legacy.edit().clear().apply()
        }
    }
}

class UserManager(
    private val store: UserStore,
    private val auth: AuthGateway,
    private val accountDeletion: AccountDeletionGateway = AccountDeletionGateway { _ ->
        throw IllegalStateException("Eliminación de cuenta no disponible")
    }
) {
    companion object {
        private const val TAG = "UserManager"
        private const val CREATOR_DISPLAY_NAME = "Creador Oficial"
        private const val GUEST_DISPLAY_NAME = "Melómano Invitado"
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

        fun friendlyAuthError(error: Throwable): String {
            val code = (error as? FirebaseAuthException)?.errorCode
            val rawMessage = error.message.orEmpty()
            return when {
                code == "ERROR_INVALID_EMAIL" -> "Ingresa un correo electrónico válido"
                code == "ERROR_WRONG_PASSWORD" || code == "ERROR_INVALID_CREDENTIAL" -> "Correo o contraseña incorrectos"
                code == "ERROR_USER_NOT_FOUND" -> "No existe una cuenta con este correo"
                code == "ERROR_EMAIL_ALREADY_IN_USE" -> "Este correo ya está registrado"
                code == "ERROR_WEAK_PASSWORD" -> "La contraseña es demasiado débil (mínimo 6 caracteres)"
                code == "ERROR_TOO_MANY_REQUESTS" -> "Demasiados intentos. Espera un momento e inténtalo de nuevo"
                code == "ERROR_NETWORK_REQUEST_FAILED" -> "Sin conexión. Verifica tu internet e inténtalo de nuevo"
                code == "ERROR_USER_DISABLED" -> "Esta cuenta está deshabilitada"
                code == "ERROR_EXPIRED_ACTION_CODE" ->
                    "El enlace del correo ya venció. Pide un correo nuevo."
                code == "ERROR_INVALID_ACTION_CODE" ->
                    "El enlace del correo no es válido o ya fue usado."
                code == "ERROR_REQUIRES_RECENT_LOGIN" ->
                    "Por seguridad, confirma tu contraseña de nuevo para continuar."
                code == "ERROR_OPERATION_NOT_ALLOWED" -> "El método de acceso no está habilitado en Firebase Console"
                code == "ERROR_CONFIGURATION_NOT_FOUND" ||
                    rawMessage.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) ||
                    rawMessage.contains("configuration-not-found", ignoreCase = true) ->
                    "Firebase Authentication no está configurado completamente. Activa el proveedor de correo/contraseña en Firebase Console."
                rawMessage.contains("API key not valid", ignoreCase = true) ||
                    rawMessage.contains("api-key-not-valid", ignoreCase = true) ||
                    code == "ERROR_INVALID_API_KEY" ->
                    "Firebase no está configurado correctamente. Reemplaza google-services.json con el real."
                error is FirebaseException && rawMessage.isNotBlank() -> rawMessage
                error.localizedMessage?.isNotBlank() == true -> error.localizedMessage!!
                else -> "Error de autenticación"
            }
        }
    }

    constructor(context: Context) : this(
        store = SharedPrefsUserStore(context.applicationContext),
        auth = FirebaseAuthGateway(),
        accountDeletion = FirestoreAccountDeletionGateway()
    )

    var currentUser by mutableStateOf<UserProfile?>(null)
        private set

    private var lastVerificationSentUid: String? = null
    private var lastVerificationSentAtMs: Long = 0L

    val isLoggedIn: Boolean
        get() = currentUser != null

    /** Tiempo restante del cooldown de reenvío de verificación para la sesión actual. */
    fun verificationResendRemainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        val uid = currentUser?.uid ?: return 0L
        if (uid != lastVerificationSentUid) return 0L
        return verificationResendCooldownRemainingMs(lastVerificationSentAtMs, nowMs)
    }

    private fun markVerificationEmailSent() {
        lastVerificationSentUid = currentUser?.uid
        lastVerificationSentAtMs = System.currentTimeMillis()
    }

    init {
        // Limpia cualquier rastro del esquema anterior (contraseñas en texto plano).
        store.clearLegacyAuthData()
        auth.addAuthStateListener { authUser -> applyAuthUser(authUser) }
        applyAuthUser(auth.currentUser)
    }

    private fun applyAuthUser(authUser: AuthUser?) {
        if (authUser == null) {
            currentUser = null
            return
        }
        val isGuest = authUser.isAnonymous
        val verifiedEmail = if (!isGuest && authUser.isEmailVerified) {
            authUser.email?.trim()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val isCreator = CreatorConfig.isCreator(verifiedEmail)
        // Logging seguro: solo booleanos, nunca el correo ni el nombre.
        runCatching { AppLog.d(TAG, "Sesión actualizada: invitado=$isGuest, verificado=${authUser.isEmailVerified}, isCreator=$isCreator") }

        val key = accountKey(authUser.uid, authUser.email)
        val since = store.getString("since_$key") ?: formatCurrentMonth().also {
            store.putString("since_$key", it)
        }
        val emoji = store.getString("emoji_$key") ?: if (isGuest) "○" else "◆"
        val rawDisplayName = authUser.displayName?.trim()?.takeIf { it.isNotBlank() }
        val safeNonCreatorName = rawDisplayName?.takeUnless {
            it.equals(CREATOR_DISPLAY_NAME, ignoreCase = true)
        }
        val displayName = when {
            isCreator -> CREATOR_DISPLAY_NAME
            isGuest -> GUEST_DISPLAY_NAME
            else -> safeNonCreatorName
                ?: authUser.email?.substringBefore("@")?.trim()?.takeIf { it.isNotBlank() }
                ?: "Melómano"
        }
        val syncTime = store.getLong("sync_time_$key", 0L)

        currentUser = UserProfile(
            email = if (isGuest) "" else authUser.email.orEmpty(),
            name = displayName,
            avatarEmoji = emoji,
            memberTier = if (isGuest) "Pase de Invitado" else "DaVE VIP Melómano",
            memberSince = since,
            isGuest = isGuest,
            lastSyncTime = syncTime,
            uid = authUser.uid,
            isEmailVerified = authUser.isEmailVerified && !isGuest,
            isCreator = isCreator
        )
    }

    private fun accountKey(uid: String, email: String?): String =
        uid.ifBlank { email.orEmpty().trim().lowercase().hashCode().toString() }

    private fun formatCurrentMonth(): String {
        val raw = SimpleDateFormat("MMMM yyyy", Locale("es", "ES")).format(Date())
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("es", "ES")) else it.toString() }
    }

    private fun validateEmail(email: String): String? {
        if (email.isBlank() || !EMAIL_REGEX.matches(email)) {
            return "Ingresa un correo electrónico válido"
        }
        return null
    }

    private fun validatePassword(password: String): String? {
        if (password.length < 6) return "La contraseña debe tener al menos 6 caracteres"
        return null
    }

    suspend fun login(email: String, password: String): Result<UserProfile> {
        val cleanEmail = email.trim()
        validateEmail(cleanEmail)?.let { return Result.failure(IllegalArgumentException(it)) }
        validatePassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }
        return try {
            val signedIn = auth.signInWithEmail(cleanEmail, password)
            val refreshed = runCatching { auth.reloadCurrentUser() }.getOrNull() ?: signedIn
            applyAuthUser(refreshed)
            Result.success(currentUser ?: error("No se pudo cargar el perfil"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al iniciar sesión (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    suspend fun register(name: String, email: String, password: String, emoji: String = "◆"): Result<UserProfile> {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Ingresa tu nombre o apodo"))
        validateEmail(cleanEmail)?.let { return Result.failure(IllegalArgumentException(it)) }
        validatePassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }
        return try {
            val created = auth.createUserWithEmail(cleanEmail, password)
            auth.updateDisplayName(cleanName)
            val key = accountKey(created.uid, created.email)
            store.putString("emoji_$key", emoji)
            store.putString("since_$key", formatCurrentMonth())
            val verificationSent = runCatching { auth.sendEmailVerification() }.isSuccess
            val refreshed = runCatching { auth.reloadCurrentUser() }.getOrNull()
                ?: auth.currentUser
                ?: created.copy(displayName = cleanName)
            applyAuthUser(refreshed)
            if (verificationSent) markVerificationEmailSent()
            Result.success(currentUser ?: error("No se pudo cargar el perfil"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al registrar cuenta (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    /** Invitado anónimo real de Firebase Auth (sin correo ni contraseña). */
    suspend fun guestLogin(): Result<UserProfile> {
        return try {
            val anonymous = auth.signInAnonymously()
            applyAuthUser(anonymous)
            Result.success(currentUser ?: error("No se pudo iniciar como invitado"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al iniciar como invitado (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    suspend fun resetPassword(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        validateEmail(cleanEmail)?.let { return Result.failure(IllegalArgumentException(it)) }
        return try {
            auth.sendPasswordResetEmail(cleanEmail)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al enviar restablecimiento de contraseña (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    suspend fun resendVerificationEmail(): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("No hay sesión activa"))
        if (user.isGuest) return Result.failure(IllegalStateException("Los invitados no tienen correo que verificar"))
        if (user.isEmailVerified) return Result.success(Unit)
        return try {
            auth.sendEmailVerification()
            markVerificationEmailSent()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al reenviar verificación (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    /**
     * Aplica un código de acción de Firebase recibido desde el enlace del correo
     * (por ejemplo `mode=verifyEmail&oobCode=...`) y recarga la sesión si existe.
     */
    suspend fun applyEmailVerificationCode(code: String): Result<UserProfile?> {
        val cleanCode = code.trim()
        if (cleanCode.isBlank()) {
            return Result.failure(IllegalArgumentException("El enlace de verificación no es válido."))
        }
        return try {
            val applied = auth.applyActionCode(cleanCode)
            if (!applied) {
                return Result.failure(IllegalStateException("El enlace de verificación no es válido o ya fue usado."))
            }
            val refreshed = runCatching { auth.reloadCurrentUser() }.getOrNull()
            if (refreshed != null) applyAuthUser(refreshed)
            Result.success(currentUser)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al aplicar código de verificación (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    /** Recarga el usuario desde Firebase para reflejar la verificación de correo. */
    suspend fun refreshUser(): Result<UserProfile> {
        if (currentUser == null) return Result.failure(IllegalStateException("No hay sesión activa"))
        return try {
            val refreshed = auth.reloadCurrentUser()
            applyAuthUser(refreshed)
            val profile = currentUser
            if (profile != null) Result.success(profile)
            else Result.failure(IllegalStateException("La sesión expiró"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = friendlyAuthError(e)
            runCatching { AppLog.w(TAG, "Fallo al actualizar el usuario (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    suspend fun updateProfile(name: String, avatarEmoji: String): Result<UserProfile> {
        val user = currentUser ?: return Result.failure(IllegalStateException("No hay sesión activa"))
        val key = accountKey(user.uid, user.email)
        store.putString("emoji_$key", avatarEmoji)
        if (!user.isGuest && name.isNotBlank()) {
            runCatching { auth.updateDisplayName(name.trim()) }
        }
        return refreshUser()
    }

    /**
     * Elimina definitivamente la cuenta actual:
     * 1) Reautentica con contraseña (cuentas registradas) para confirmar identidad.
     * 2) Borra el perfil, subcolecciones y datos sincronizados en Firestore.
     * 3) Elimina el usuario de Firebase Authentication.
     * 4) Limpia los metadatos locales y cierra la sesión.
     *
     * El Creador Oficial no puede eliminar su cuenta desde la app.
     */
    suspend fun deleteAccount(password: String = ""): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("No hay sesión activa"))
        if (user.isCreator) {
            return Result.failure(IllegalStateException("La cuenta del Creador Oficial no se puede eliminar desde la app."))
        }
        if (!user.isGuest && password.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingresa tu contraseña para confirmar la eliminación."))
        }
        return try {
            if (!user.isGuest) {
                val reauthenticated = auth.reauthenticateWithPassword(password)
                if (!reauthenticated) {
                    return Result.failure(IllegalStateException("No se pudo confirmar tu contraseña. Inténtalo de nuevo."))
                }
            }
            accountDeletion.deleteAccountData(user.uid)
            val deleted = auth.deleteCurrentUser()
            if (!deleted) {
                return Result.failure(IllegalStateException("No se pudo eliminar la cuenta en Firebase Authentication."))
            }
            clearLocalProfile(user)
            currentUser = null
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = when {
                e is FirebaseAuthException || e.message.orEmpty().startsWith("ERROR_") -> friendlyAuthError(e)
                e.localizedMessage?.isNotBlank() == true -> e.localizedMessage!!
                else -> "No se pudo eliminar la cuenta. Inténtalo de nuevo."
            }
            runCatching { AppLog.w(TAG, "Fallo al eliminar cuenta (${e.javaClass.simpleName})") }
            Result.failure(IllegalStateException(message))
        }
    }

    private fun clearLocalProfile(user: UserProfile) {
        val key = accountKey(user.uid, user.email)
        store.remove("since_$key")
        store.remove("emoji_$key")
        store.remove("sync_time_$key")
        if (lastVerificationSentUid == user.uid) {
            lastVerificationSentUid = null
            lastVerificationSentAtMs = 0L
        }
    }

    fun logout() {
        auth.signOut()
        currentUser = null
    }

    /** Registra el último sync real con Firestore para mostrarlo en el perfil. */
    fun recordCloudSyncTime(timestamp: Long = System.currentTimeMillis()) {
        val user = currentUser ?: return
        val key = accountKey(user.uid, user.email)
        store.putLong("sync_time_$key", timestamp)
        currentUser = user.copy(lastSyncTime = timestamp)
    }
}
