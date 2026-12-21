package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.AppLog
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Directorio de cuentas registradas en la app.
 *
 * Cada usuario autenticado (nunca invitados) escribe su perfil en `users/{uid}`
 * y el Creador Oficial puede listar todas las cuentas y alternar el campo `disabled`.
 * Las reglas de Firestore impiden que el propio usuario modifique `disabled`.
 */
data class AccountProfile(
    val uid: String,
    val email: String,
    val displayName: String,
    val emailVerified: Boolean,
    val isCreator: Boolean
)

data class AccountSummary(
    val uid: String,
    val email: String,
    val displayName: String,
    val emailVerified: Boolean,
    val isCreator: Boolean,
    val disabled: Boolean,
    val createdAt: Long,
    val lastSeenAt: Long
)

enum class AccountGateResult {
    ALLOWED,
    DISABLED,
    UNAVAILABLE
}

/** Cuenta inhabilitada que mantiene bloqueada la app en este dispositivo. */
data class LockedAccount(
    val uid: String,
    val email: String
)

/** Evento de estado de la cuenta; `fromCache` evita desbloquear con datos locales obsoletos. */
data class AccountStatusEvent(
    val result: AccountGateResult,
    val fromCache: Boolean
)

/** Evento del listado de usuarios en tiempo real para el Panel del Creador. */
sealed interface AccountListEvent {
    data class Success(val accounts: List<AccountSummary>, val fromCache: Boolean) : AccountListEvent
    data class Error(val error: Throwable) : AccountListEvent
}

/** Minutos de margen para considerar a una cuenta "En línea ahora" (latido cada 60 s). */
internal const val ACCOUNT_ONLINE_WINDOW_MS = 2 * 60_000L

/** True si la cuenta envió su último latido dentro de la ventana de presencia. */
internal fun isAccountOnline(lastSeenAt: Long, nowMs: Long): Boolean {
    if (lastSeenAt <= 0L) return false
    val delta = nowMs - lastSeenAt
    return delta in -60_000L..ACCOUNT_ONLINE_WINDOW_MS
}

/**
 * Etiqueta legible de presencia para el Panel del Creador:
 * "En línea ahora" o "Última vez: Hoy/Ayer/fecha".
 */
internal fun presenceLabel(
    lastSeenAt: Long,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault()
): String {
    if (lastSeenAt <= 0L) return "Última vez: desconocida"
    if (isAccountOnline(lastSeenAt, nowMs)) return "En línea ahora"
    val seen = Instant.ofEpochMilli(lastSeenAt).atZone(zone)
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(seen)
    val formatted = when (seen.toLocalDate()) {
        now.toLocalDate() -> "Hoy $time"
        now.toLocalDate().minusDays(1) -> "Ayer $time"
        else -> DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", locale).format(seen)
    }
    return "Última vez: $formatted"
}

/**
 * Calcula el bloqueo local tras una comprobación de Firestore.
 *
 * - Una cuenta inhabilitada (aunque el dato venga de caché) bloquea de inmediato.
 * - Solo un ALLOWED confirmado por el servidor (`fromCache == false`) libera el bloqueo.
 * - El Creador Oficial nunca queda bloqueado.
 */
internal fun resolveAccountLock(
    current: LockedAccount?,
    profile: AccountProfile,
    gate: AccountGateResult,
    fromCache: Boolean = false
): LockedAccount? = when {
    profile.isCreator -> null
    profile.uid.isBlank() -> current
    gate == AccountGateResult.DISABLED -> LockedAccount(uid = profile.uid, email = profile.email)
    gate == AccountGateResult.ALLOWED && !fromCache && current?.uid == profile.uid -> null
    else -> current
}

/**
 * Guarda en el dispositivo el bloqueo de una cuenta inhabilitada por el Creador Oficial.
 *
 * El bloqueo sobrevive reinicios y falta de conexión. Solo se borra cuando Firestore
 * confirma que la cuenta volvió a ser habilitada (o si la sesión es del Creador Oficial).
 */
class AccountLockStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun lockedAccount(): LockedAccount? {
        val uid = prefs.getString(KEY_UID, null)?.takeIf { it.isNotBlank() } ?: return null
        val email = prefs.getString(KEY_EMAIL, null).orEmpty()
        return LockedAccount(uid = uid, email = email)
    }

    fun lock(uid: String, email: String) {
        if (uid.isBlank()) return
        prefs.edit()
            .putString(KEY_UID, uid)
            .putString(KEY_EMAIL, email)
            .apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_UID).remove(KEY_EMAIL).apply()
    }

    private companion object {
        const val PREFS_NAME = "dave_account_lock"
        const val KEY_UID = "locked_uid"
        const val KEY_EMAIL = "locked_email"
    }
}

interface AccountDirectoryRemote {
    suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult
    suspend fun status(uid: String): AccountGateResult
    suspend fun list(): List<AccountSummary>
    suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String)
    fun observeStatus(uid: String): Flow<AccountStatusEvent> = emptyFlow()
    fun observeAccounts(): Flow<AccountListEvent> = emptyFlow()
    suspend fun touchPresence(uid: String) = Unit
}

class FirestoreAccountDirectoryRemote(
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() }
) : AccountDirectoryRemote {

    companion object {
        private const val TAG = "AccountDirectory"
        const val COLLECTION = "users"

        /** Convierte el documento Firestore en un resumen; ignora documentos sin perfil. */
        internal fun parseSummary(uid: String, data: Map<String, Any?>?): AccountSummary? {
            if (data == null) return null
            val email = (data["email"] as? String).orEmpty().trim()
            val displayName = (data["displayName"] as? String).orEmpty().trim()
                .ifBlank { email.substringBefore("@").trim() }
            // Documentos antiguos solo de sync (sin email ni nombre) no son cuentas del directorio.
            if (email.isBlank() && displayName.isBlank()) return null
            return AccountSummary(
                uid = uid,
                email = email,
                displayName = displayName.ifBlank { "Usuario" },
                emailVerified = data["emailVerified"] as? Boolean ?: false,
                isCreator = data["isCreator"] as? Boolean ?: false,
                disabled = data["disabled"] as? Boolean ?: false,
                createdAt = toMillis(data["createdAt"]),
                lastSeenAt = toMillis(data["lastSeenAt"])
            )
        }

        private fun toMillis(value: Any?): Long = when (value) {
            null -> 0L
            is Timestamp -> value.toDate().time
            is Number -> value.toLong()
            else -> 0L
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener { task ->
            if (!cont.isActive) return@addOnCompleteListener
            if (task.isSuccessful) {
                cont.resume(task.result)
            } else {
                cont.resumeWithException(task.exception ?: IllegalStateException("Error de Firestore"))
            }
        }
    }

    private fun document(uid: String) =
        firestoreProvider().collection(COLLECTION).document(uid)

    override suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult {
        try {
            val docRef = document(profile.uid)
            // Source.SERVER: evita leer el estado desde caché offline y expone el error real.
            val snapshot = docRef.get(Source.SERVER).awaitResult()
            if (snapshot.data?.get("disabled") == true) return AccountGateResult.DISABLED

            val data = mutableMapOf<String, Any>(
                "email" to profile.email,
                "displayName" to profile.displayName,
                "emailVerified" to profile.emailVerified,
                "isCreator" to profile.isCreator,
                "lastSeenAt" to FieldValue.serverTimestamp()
            )
            if (!snapshot.exists()) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            // merge: no pisa settings/sync ni el flag disabled controlado por el creador.
            docRef.set(data, SetOptions.merge()).awaitResult()
            return AccountGateResult.ALLOWED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo registrar la cuenta (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun status(uid: String): AccountGateResult {
        return try {
            val snapshot = document(uid).get(Source.SERVER).awaitResult()
            if (snapshot.data?.get("disabled") == true) AccountGateResult.DISABLED else AccountGateResult.ALLOWED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo consultar el estado de la cuenta (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeStatus(uid: String): Flow<AccountStatusEvent> = callbackFlow {
        val registration = document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                AppLog.w(TAG, "No se pudo observar el estado de la cuenta (${error.javaClass.simpleName}: ${error.message})")
                trySend(AccountStatusEvent(AccountGateResult.UNAVAILABLE, fromCache = false))
                return@addSnapshotListener
            }
            val disabled = snapshot?.data?.get("disabled") == true
            trySend(
                AccountStatusEvent(
                    result = if (disabled) AccountGateResult.DISABLED else AccountGateResult.ALLOWED,
                    fromCache = snapshot?.metadata?.isFromCache ?: true
                )
            )
        }
        awaitClose { registration.remove() }
    }

    override suspend fun list(): List<AccountSummary> {
        try {
            // Source.SERVER: una consulta offline devolvería una lista vacía de caché y ocultaría
            // que Firestore está inaccesible; forzamos servidor para mostrar el error real.
            val snapshot = firestoreProvider().collection(COLLECTION).get(Source.SERVER).awaitResult()
            return snapshot.documents.mapNotNull { doc -> parseSummary(doc.id, doc.data) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo listar usuarios (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeAccounts(): Flow<AccountListEvent> = callbackFlow {
        val registration = firestoreProvider().collection(COLLECTION).addSnapshotListener { snapshot, error ->
            if (error != null) {
                AppLog.w(TAG, "No se pudo observar usuarios (${error.javaClass.simpleName}: ${error.message})")
                trySend(AccountListEvent.Error(error))
                return@addSnapshotListener
            }
            val accounts = snapshot?.documents
                ?.mapNotNull { doc -> parseSummary(doc.id, doc.data) }
                .orEmpty()
            trySend(
                AccountListEvent.Success(
                    accounts = accounts,
                    fromCache = snapshot?.metadata?.isFromCache ?: true
                )
            )
        }
        awaitClose { registration.remove() }
    }

    override suspend fun touchPresence(uid: String) {
        try {
            document(uid).set(
                mapOf("lastSeenAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            ).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar la presencia (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String) {
        try {
            val data = mutableMapOf<String, Any>(
                "disabled" to disabled,
                "disabledAt" to if (disabled) FieldValue.serverTimestamp() else FieldValue.delete(),
                "disabledBy" to if (disabled) byUid else FieldValue.delete()
            )
            document(uid).set(data, SetOptions.merge()).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar el estado del usuario (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }
}

class AccountDirectoryRepository(
    private val remote: AccountDirectoryRemote = FirestoreAccountDirectoryRemote()
) {
    companion object {
        private const val TAG = "AccountDirectory"

        internal fun friendlyFirestoreError(error: Throwable): String {
            val raw = error.message.orEmpty()
            return when {
                raw.contains("Permission denied on the service", ignoreCase = true) ->
                    "Firestore no está habilitado o la API key no permite Cloud Firestore. Crea la base de datos en Firebase Console y revisa las restricciones de la API key en Google Cloud."
                raw.contains("PERMISSION_DENIED", ignoreCase = true) ||
                    raw.contains("Missing or insufficient permissions", ignoreCase = true) ->
                    "Firestore rechazó la operación. Publica las reglas actualizadas de firestore.rules."
                raw.contains("UNAVAILABLE", ignoreCase = true) ||
                    raw.contains("offline", ignoreCase = true) ||
                    raw.contains("Failed to get document", ignoreCase = true) ||
                    raw.contains("local cache", ignoreCase = true) ||
                    raw.contains("Could not reach Cloud Firestore backend", ignoreCase = true) ||
                    raw.contains("network", ignoreCase = true) ||
                    raw.contains("timeout", ignoreCase = true) ->
                    "Firestore no está disponible. Comprueba tu conexión; si tienes internet, crea la base de datos en Firebase Console y permite Cloud Firestore en las restricciones de la API key en Google Cloud."
                else ->
                    "No se pudo consultar Firestore. Revisa la configuración del proyecto Firebase y vuelve a intentarlo."
            }
        }
    }

    /** Registra/actualiza el perfil del usuario y comprueba si está inhabilitado. */
    suspend fun checkAndRegister(profile: AccountProfile): AccountGateResult = try {
        remote.registerAndCheck(profile)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AccountGateResult.UNAVAILABLE
    }

    /** Consulta el estado sin escribir (para reintentos y segundo plano). */
    suspend fun status(uid: String): AccountGateResult = try {
        remote.status(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AccountGateResult.UNAVAILABLE
    }

    /** Escucha cambios del estado de la cuenta en tiempo real (bloqueo/desbloqueo inmediato). */
    fun observeStatus(uid: String): Flow<AccountStatusEvent> = remote.observeStatus(uid)

    /** Escucha el directorio de usuarios en tiempo real, ordenado y con errores legibles. */
    fun observeAccounts(): Flow<AccountListEvent> = remote.observeAccounts().map { event ->
        when (event) {
            is AccountListEvent.Success -> AccountListEvent.Success(
                accounts = sortAccounts(event.accounts),
                fromCache = event.fromCache
            )
            is AccountListEvent.Error -> AccountListEvent.Error(
                IllegalStateException(friendlyFirestoreError(event.error), event.error)
            )
        }
    }

    /** Lista las cuentas para el Panel del Creador (más recientes primero). */
    suspend fun listAccounts(): Result<List<AccountSummary>> = try {
        Result.success(sortAccounts(remote.list()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Listado de usuarios no disponible (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }

    /** Actualiza el latido de presencia sin interrumpir la app si falla (offline o inhabilitado). */
    suspend fun touchPresence(uid: String) {
        if (uid.isBlank()) return
        try {
            remote.touchPresence(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "Presencia no actualizada (${e.javaClass.simpleName}: ${e.message})")
        }
    }

    private fun sortAccounts(accounts: List<AccountSummary>): List<AccountSummary> =
        accounts.sortedWith(
            compareByDescending<AccountSummary> { it.lastSeenAt }
                .thenBy { it.email.lowercase() }
        )

    suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String): Result<Unit> = try {
        remote.setDisabled(uid, disabled, byUid)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "No se pudo cambiar el estado del usuario (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }
}
