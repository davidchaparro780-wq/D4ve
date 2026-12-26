package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.AppLog
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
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
 * Cada usuario autenticado (incluidos los invitados anónimos) escribe su perfil en
 * `users/{uid}` junto con la marca/modelo de su teléfono, y el Creador Oficial puede
 * listar todas las cuentas y alternar el campo `disabled`.
 * Las reglas de Firestore impiden que el propio usuario modifique `disabled`.
 */
data class AccountProfile(
    val uid: String,
    val email: String,
    val displayName: String,
    val emailVerified: Boolean,
    val isCreator: Boolean,
    val isGuest: Boolean = false,
    val deviceBrand: String = "",
    val deviceModel: String = ""
)

data class AccountSummary(
    val uid: String,
    val email: String,
    val displayName: String,
    val emailVerified: Boolean,
    val isCreator: Boolean,
    val disabled: Boolean,
    val createdAt: Long,
    val lastSeenAt: Long,
    val disabledReason: String = "",
    val isGuest: Boolean = false,
    val deviceBrand: String = "",
    val deviceModel: String = ""
)

/** Etiqueta legible de la marca/modelo del teléfono, sin duplicar la marca. */
internal fun deviceInfoLabel(brand: String, model: String): String {
    fun clean(value: String, max: Int) = value.trim().replace(Regex("\\s+"), " ").take(max)

    fun prettyBrand(value: String): String = value.split(' ').joinToString(" ") { word ->
        if (word.length > 1 && (word.all { it.isUpperCase() || it.isDigit() } || word.all { it.isLowerCase() || it.isDigit() })) {
            word.lowercase().replaceFirstChar { it.titlecase() }
        } else {
            word
        }
    }

    val cleanBrand = clean(brand, 40)
    val cleanModel = clean(model, 60)
    if (cleanBrand.isEmpty() && cleanModel.isEmpty()) return ""
    if (cleanBrand.isEmpty()) return cleanModel
    if (cleanModel.isEmpty()) return cleanBrand
    return if (cleanModel.startsWith(cleanBrand, ignoreCase = true)) {
        cleanModel
    } else {
        "${prettyBrand(cleanBrand)} $cleanModel"
    }
}

/** Tamaño de página del directorio: Firestore nunca recibe una consulta de más de 100 documentos. */
const val ACCOUNT_PAGE_SIZE = 50
const val ACCOUNT_MAX_QUERY_LIMIT = 100

/** Página de usuarios cargada desde Firestore. `nextCursor` es el último documento crudo consultado. */
data class AccountPage(
    val accounts: List<AccountSummary>,
    val hasMore: Boolean,
    val nextCursor: String? = null
)

enum class AccountStatusFilter { ALL, ACTIVE, DISABLED }

enum class AccountKindFilter { ALL, GUESTS, REGISTERED }

enum class AccountSortOrder { RECENT, NAME, EMAIL }

/** Filtra y ordena el directorio en cliente para búsqueda, estado, tipo y orden. */
internal fun filterAndSortAccounts(
    accounts: List<AccountSummary>,
    query: String = "",
    filter: AccountStatusFilter = AccountStatusFilter.ALL,
    sort: AccountSortOrder = AccountSortOrder.RECENT,
    kind: AccountKindFilter = AccountKindFilter.ALL
): List<AccountSummary> {
    val normalizedQuery = query.trim().lowercase()
    val filtered = accounts.filter { account ->
        val matchesStatus = when (filter) {
            AccountStatusFilter.ALL -> true
            AccountStatusFilter.ACTIVE -> !account.disabled
            AccountStatusFilter.DISABLED -> account.disabled
        }
        val matchesKind = when (kind) {
            AccountKindFilter.ALL -> true
            AccountKindFilter.GUESTS -> account.isGuest
            AccountKindFilter.REGISTERED -> !account.isGuest
        }
        val deviceText = deviceInfoLabel(account.deviceBrand, account.deviceModel).lowercase()
        val guestText = if (account.isGuest) "anonimo anónimo invitado guest" else ""
        val matchesQuery = normalizedQuery.isEmpty() ||
            account.displayName.lowercase().contains(normalizedQuery) ||
            account.email.lowercase().contains(normalizedQuery) ||
            account.uid.lowercase().contains(normalizedQuery) ||
            deviceText.contains(normalizedQuery) ||
            guestText.contains(normalizedQuery)
        matchesStatus && matchesKind && matchesQuery
    }
    val comparator = when (sort) {
        AccountSortOrder.RECENT -> compareByDescending<AccountSummary> { it.lastSeenAt }
            .thenBy { it.email.lowercase() }
            .thenBy { it.uid }
        AccountSortOrder.NAME -> compareBy<AccountSummary> { it.displayName.lowercase() }
            .thenBy { it.email.lowercase() }
            .thenBy { it.uid }
        AccountSortOrder.EMAIL -> compareBy<AccountSummary> { it.email.lowercase() }
            .thenBy { it.uid }
    }
    return filtered.sortedWith(comparator)
}

/** Acción administrativa registrada en la auditoría del Creador. */
enum class CreatorAuditAction(val wire: String, val label: String) {
    DISABLE("disable", "Inhabilitada"),
    ENABLE("enable", "Habilitada");

    companion object {
        fun fromWire(value: String?): CreatorAuditAction? =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) }
    }
}

/** Entrada de auditoría de una inhabilitación/habilitación hecha por el Creador. */
data class CreatorAuditEntry(
    val id: String,
    val targetUid: String,
    val targetEmail: String,
    val targetName: String,
    val targetIsGuest: Boolean,
    val action: CreatorAuditAction,
    val reason: String,
    val byUid: String,
    val byEmail: String,
    val createdAt: Long
)

/** Etiqueta legible del objetivo de una entrada de auditoría. */
internal fun auditTargetLabel(entry: CreatorAuditEntry): String = when {
    entry.targetName.isNotBlank() -> entry.targetName
    entry.targetEmail.isNotBlank() -> entry.targetEmail
    entry.targetIsGuest -> "Invitado anónimo"
    else -> entry.targetUid.take(12)
}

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

/**
 * Combina el estado de ambos listeners (`users/{uid}` y `account_locks/{uid}`).
 * Un error persistente en cualquiera de los dos mantiene el gate en UNAVAILABLE
 * hasta que ese listener vuelva a recibir un snapshot válido.
 */
internal fun accountStatusEvent(
    profileDisabled: Boolean,
    profileFromCache: Boolean,
    profileError: Boolean,
    lockExists: Boolean,
    lockFromCache: Boolean,
    lockError: Boolean
): AccountStatusEvent = if (profileError || lockError) {
    AccountStatusEvent(AccountGateResult.UNAVAILABLE, fromCache = false)
} else {
    AccountStatusEvent(
        result = if (profileDisabled || lockExists) AccountGateResult.DISABLED else AccountGateResult.ALLOWED,
        fromCache = profileFromCache || lockFromCache
    )
}

/**
 * Modos de escritura del estado de una cuenta. Se prueban en orden para mantener
 * compatibilidad con reglas de Firestore de distintas generaciones:
 * 1. Batch atómico `users/{uid}` + `account_locks/{uid}` (reglas actuales).
 * 2. Perfil con motivo y lock opcional (reglas v7.2.0+ sin `account_locks`).
 * 3. Perfil legacy sin motivo (reglas anteriores a v7.2.0).
 */
internal enum class AccountStateWriteMode {
    ATOMIC_WITH_LOCK,
    PROFILE_WITH_REASON,
    LEGACY_PROFILE
}

internal fun isFirestorePermissionDenied(error: Throwable): Boolean {
    val message = error.message.orEmpty()
    return message.contains("PERMISSION_DENIED", ignoreCase = true) ||
        message.contains("Missing or insufficient permissions", ignoreCase = true)
}

/**
 * Ejecuta una lectura de `account_locks` tolerando únicamente `PERMISSION_DENIED`
 * (reglas anteriores a v7.4.0 que aún no conocen la colección): en ese caso se usa
 * [fallback]. Cualquier otro error (red, backend) o cancelación se propaga.
 */
internal suspend fun <T> readAccountLockOrDefault(
    fallback: T,
    read: suspend () -> T,
    onPermissionDenied: (Exception) -> Unit = {},
): T =
    try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (!isFirestorePermissionDenied(e)) throw e
        onPermissionDenied(e)
        fallback
    }

/**
 * Ejecuta los modos de escritura en orden. Solo reintenta cuando el fallo es de
 * permisos (reglas desplegadas antiguas); cualquier otro error se propaga.
 */
internal suspend fun runAccountStateWritePlan(
    attempt: suspend (AccountStateWriteMode) -> Unit,
    onPermissionDenied: (AccountStateWriteMode, Exception) -> Unit = { _, _ -> }
): AccountStateWriteMode {
    var lastError: Exception? = null
    for (mode in AccountStateWriteMode.entries) {
        try {
            attempt(mode)
            return mode
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isFirestorePermissionDenied(e)) throw e
            lastError = e
            onPermissionDenied(mode, e)
        }
    }
    throw lastError ?: IllegalStateException("No se pudo actualizar el estado de la cuenta")
}

/** Evento del listado de usuarios en tiempo real para el Panel del Creador. */
sealed interface AccountListEvent {
    data class Success(
        val accounts: List<AccountSummary>,
        val fromCache: Boolean,
        val rawCount: Int = accounts.size,
        val nextCursor: String? = null
    ) : AccountListEvent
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
    suspend fun setDisabledWithReason(uid: String, disabled: Boolean, byUid: String, reason: String) {
        setDisabled(uid, disabled, byUid)
    }
    suspend fun loadAccountsPage(afterDocumentId: String?, limit: Int): AccountPage {
        val all = list()
        val startIndex = if (afterDocumentId.isNullOrBlank()) {
            0
        } else {
            val index = all.indexOfFirst { it.uid == afterDocumentId }
            if (index >= 0) index + 1 else 0
        }
        val page = all.drop(startIndex).take(limit)
        return AccountPage(
            accounts = page,
            hasMore = startIndex + page.size < all.size,
            nextCursor = page.lastOrNull()?.uid
        )
    }
    fun observeStatus(uid: String): Flow<AccountStatusEvent> = emptyFlow()
    fun observeAccounts(): Flow<AccountListEvent> = emptyFlow()
    suspend fun touchPresence(uid: String) = Unit
    suspend fun touchPresence(uid: String, deviceBrand: String, deviceModel: String) {
        touchPresence(uid)
    }
    /** Historial de auditoría más reciente (solo el Creador puede leerlo por reglas). */
    suspend fun listAudit(limit: Int = 50): List<CreatorAuditEntry> = emptyList()
    /** Borra el documento del usuario y sus subcolecciones (lo invoca el propio dueño). */
    suspend fun deleteAccountData(uid: String) {
        throw IllegalStateException("Eliminación de cuenta no disponible")
    }
}

class FirestoreAccountDirectoryRemote(
    private val firestoreProvider: () -> FirebaseFirestore = { FirebaseFirestore.getInstance() }
) : AccountDirectoryRemote {

    companion object {
        private const val TAG = "AccountDirectory"
        const val COLLECTION = "users"
        const val LOCK_COLLECTION = "account_locks"
        const val AUDIT_COLLECTION = "creator_audit"
        const val MAX_AUDIT_QUERY = 100
        private val SYNC_SUBCOLLECTIONS = listOf("favorites", "playlists", "history")
        private const val DELETE_BATCH_SIZE = 400

        /** Convierte el documento Firestore en un resumen; ignora documentos sin perfil. */
        internal fun parseSummary(uid: String, data: Map<String, Any?>?): AccountSummary? {
            if (data == null) return null
            val isGuest = (data["isGuest"] as? Boolean)
                ?: (data["isAnonymous"] as? Boolean)
                ?: false
            val email = (data["email"] as? String).orEmpty().trim()
            val rawDisplayName = (data["displayName"] as? String).orEmpty().trim()
            val displayName = rawDisplayName.ifBlank {
                if (isGuest) "" else email.substringBefore("@").trim()
            }
            // Documentos antiguos solo de sync (sin email, nombre ni marca de invitado) no son cuentas.
            if (!isGuest && email.isBlank() && displayName.isBlank()) return null
            return AccountSummary(
                uid = uid,
                email = email,
                displayName = displayName.ifBlank { if (isGuest) "Invitado anónimo" else "Usuario" },
                emailVerified = data["emailVerified"] as? Boolean ?: false,
                isCreator = data["isCreator"] as? Boolean ?: false,
                disabled = data["disabled"] as? Boolean ?: false,
                createdAt = toMillis(data["createdAt"]),
                lastSeenAt = toMillis(data["lastSeenAt"]),
                disabledReason = (data["disabledReason"] as? String).orEmpty().trim(),
                isGuest = isGuest,
                deviceBrand = (data["deviceBrand"] as? String).orEmpty().trim(),
                deviceModel = (data["deviceModel"] as? String).orEmpty().trim()
            )
        }

        private fun toMillis(value: Any?): Long = when (value) {
            null -> 0L
            is Timestamp -> value.toDate().time
            is Number -> value.toLong()
            else -> 0L
        }

        /** Convierte un documento de `creator_audit` en una entrada; ignora documentos inválidos. */
        internal fun parseAudit(id: String, data: Map<String, Any?>?): CreatorAuditEntry? {
            if (data == null) return null
            val targetUid = (data["targetUid"] as? String).orEmpty().trim()
            val action = CreatorAuditAction.fromWire(data["action"] as? String) ?: return null
            if (targetUid.isBlank()) return null
            return CreatorAuditEntry(
                id = id,
                targetUid = targetUid,
                targetEmail = (data["targetEmail"] as? String).orEmpty().trim(),
                targetName = (data["targetName"] as? String).orEmpty().trim(),
                targetIsGuest = data["targetIsGuest"] as? Boolean ?: false,
                action = action,
                reason = (data["reason"] as? String).orEmpty().trim(),
                byUid = (data["byUid"] as? String).orEmpty().trim(),
                byEmail = (data["byEmail"] as? String).orEmpty().trim(),
                createdAt = toMillis(data["createdAt"])
            )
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

    private fun lockDocument(uid: String) =
        firestoreProvider().collection(LOCK_COLLECTION).document(uid)

    /**
     * Indica si existe un bloqueo persistente. Con reglas anteriores a v7.4.0 la
     * colección `account_locks` no existe para las reglas y la lectura se deniega:
     * en ese caso se degrada al estado del perfil `users/{uid}` en lugar de dejar
     * la app inutilizable. Otros errores (red, permisos del propio perfil) se propagan.
     */
    private suspend fun hasAccountLock(uid: String): Boolean =
        readAccountLockOrDefault(
            fallback = false,
            read = { lockDocument(uid).get(Source.SERVER).awaitResult().exists() },
            onPermissionDenied = {
                AppLog.w(TAG, "Las reglas aún no permiten leer account_locks; se usará solo el perfil para el gate")
            },
        )

    override suspend fun registerAndCheck(profile: AccountProfile): AccountGateResult {
        try {
            val docRef = document(profile.uid)
            // El registro de bloqueos es independiente del perfil: sobrevive aunque el
            // usuario borre y recree `users/{uid}`.
            if (hasAccountLock(profile.uid)) return AccountGateResult.DISABLED
            // Source.SERVER: evita leer el estado desde caché offline y expone el error real.
            val snapshot = docRef.get(Source.SERVER).awaitResult()
            if (snapshot.data?.get("disabled") == true) return AccountGateResult.DISABLED

            val data = mutableMapOf<String, Any>(
                "email" to profile.email.trim(),
                "displayName" to profile.displayName.trim()
                    .ifBlank { if (profile.isGuest) "Invitado anónimo" else "Usuario" },
                "emailVerified" to profile.emailVerified,
                "isCreator" to profile.isCreator,
                "isGuest" to profile.isGuest,
                "lastSeenAt" to FieldValue.serverTimestamp()
            )
            val brand = profile.deviceBrand.trim().take(60)
            val model = profile.deviceModel.trim().take(80)
            if (brand.isNotEmpty()) data["deviceBrand"] = brand
            if (model.isNotEmpty()) data["deviceModel"] = model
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
            if (hasAccountLock(uid)) return AccountGateResult.DISABLED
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
        var profileDisabled = false
        var lockExists = false
        // Ambos listeners deben confirmar desde servidor: si a uno le falta llegar
        // o viene de caché, el evento se marca fromCache=true y el gate no libera.
        var profileFromCache = true
        var lockFromCache = true
        var profileError = false
        var lockError = false
        fun emitStatus() {
            trySend(
                accountStatusEvent(
                    profileDisabled = profileDisabled,
                    profileFromCache = profileFromCache,
                    profileError = profileError,
                    lockExists = lockExists,
                    lockFromCache = lockFromCache,
                    lockError = lockError
                )
            )
        }
        val profileRegistration = document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                profileError = true
                AppLog.w(TAG, "No se pudo observar el estado de la cuenta (${error.javaClass.simpleName}: ${error.message})")
                emitStatus()
                return@addSnapshotListener
            }
            profileError = false
            profileDisabled = snapshot?.data?.get("disabled") == true
            profileFromCache = snapshot?.metadata?.isFromCache ?: true
            emitStatus()
        }
        val lockRegistration = lockDocument(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                if (!isFirestorePermissionDenied(error)) {
                    // Si el registro de bloqueo no se puede observar, falla cerrado hasta que se recupere.
                    lockError = true
                    AppLog.w(TAG, "No se pudo observar el bloqueo de la cuenta (${error.javaClass.simpleName}: ${error.message})")
                } else {
                    // Reglas anteriores a v7.4.0: sin acceso a account_locks se usa solo users/{uid}.
                    lockError = false
                    lockExists = false
                    lockFromCache = false
                    AppLog.w(TAG, "Las reglas aún no permiten observar account_locks; el gate usará solo el perfil")
                }
                emitStatus()
                return@addSnapshotListener
            }
            lockError = false
            lockExists = snapshot?.exists() == true
            lockFromCache = snapshot?.metadata?.isFromCache ?: true
            emitStatus()
        }
        awaitClose {
            profileRegistration.remove()
            lockRegistration.remove()
        }
    }

    private suspend fun fetchAccountsPage(afterDocumentId: String?, limit: Int): AccountPage {
        val safeLimit = limit.coerceIn(1, ACCOUNT_MAX_QUERY_LIMIT)
        val base = firestoreProvider().collection(COLLECTION)
            .orderBy(FieldPath.documentId())
            .limit(safeLimit.toLong())
        val query = if (afterDocumentId.isNullOrBlank()) base else base.startAfter(afterDocumentId)
        val snapshot = query.get(Source.SERVER).awaitResult()
        val rawDocs = snapshot.documents
        return AccountPage(
            accounts = rawDocs.mapNotNull { doc -> parseSummary(doc.id, doc.data) },
            hasMore = rawDocs.size >= safeLimit,
            nextCursor = rawDocs.lastOrNull()?.id
        )
    }

    override suspend fun list(): List<AccountSummary> {
        try {
            // Source.SERVER: una consulta offline devolvería una lista vacía de caché y ocultaría
            // que Firestore está inaccesible; forzamos servidor para mostrar el error real.
            // Paginamos con cursor en bloques de máximo 100 documentos.
            val all = mutableListOf<AccountSummary>()
            var cursor: String? = null
            while (true) {
                val page = fetchAccountsPage(cursor, ACCOUNT_MAX_QUERY_LIMIT)
                all += page.accounts
                val next = page.nextCursor
                if (!page.hasMore || next == null || next == cursor) break
                cursor = next
            }
            return all
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo listar usuarios (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun loadAccountsPage(afterDocumentId: String?, limit: Int): AccountPage {
        try {
            return fetchAccountsPage(afterDocumentId, limit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo cargar la siguiente página de usuarios (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeAccounts(): Flow<AccountListEvent> = callbackFlow {
        // La escucha en vivo cubre la primera página; el resto se carga bajo demanda.
        val registration = firestoreProvider().collection(COLLECTION)
            .orderBy(FieldPath.documentId())
            .limit(ACCOUNT_PAGE_SIZE.toLong())
            .addSnapshotListener { snapshot, error ->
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
                        fromCache = snapshot?.metadata?.isFromCache ?: true,
                        rawCount = snapshot?.documents?.size ?: accounts.size,
                        nextCursor = snapshot?.documents?.lastOrNull()?.id
                    )
                )
            }
        awaitClose { registration.remove() }
    }

    override suspend fun touchPresence(uid: String) {
        touchPresence(uid, "", "")
    }

    override suspend fun touchPresence(uid: String, deviceBrand: String, deviceModel: String) {
        try {
            val data = mutableMapOf<String, Any>(
                "lastSeenAt" to FieldValue.serverTimestamp()
            )
            val brand = deviceBrand.trim().take(60)
            val model = deviceModel.trim().take(80)
            if (brand.isNotEmpty()) data["deviceBrand"] = brand
            if (model.isNotEmpty()) data["deviceModel"] = model
            document(uid).set(data, SetOptions.merge()).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar la presencia (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String) {
        setDisabledWithReason(
            uid = uid,
            disabled = disabled,
            byUid = byUid,
            reason = if (disabled) "Sin motivo especificado" else ""
        )
    }

    private suspend fun refreshAuthTokenBestEffort() {
        try {
            FirebaseAuth.getInstance().currentUser?.getIdToken(true)?.awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo refrescar el token de Auth (${e.javaClass.simpleName})")
        }
    }

    private suspend fun writeLockBestEffort(
        lockRef: DocumentReference,
        lockData: Map<String, Any>,
    ) {
        try {
            lockRef.set(lockData, SetOptions.merge()).awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "Las reglas aún no permiten account_locks; publica firestore.rules para fijar el bloqueo")
        }
    }

    /**
     * Al habilitar en modo compatible no se puede ignorar un fallo al borrar el lock:
     * si el lock existe y no se borra, el gate seguiría bloqueando la cuenta aunque
     * el panel la muestre habilitada. Se tolera únicamente que las reglas antiguas
     * no permitan leer `account_locks` (en ese caso la colección tampoco es escribible).
     */
    private suspend fun clearLockAfterProfileEnable(lockRef: DocumentReference) {
        val lockSnapshot =
            readAccountLockOrDefault<DocumentSnapshot?>(
                fallback = null,
                read = { lockRef.get(Source.SERVER).awaitResult() },
                onPermissionDenied = {
                    AppLog.w(TAG, "Reglas sin account_locks; no hay lock que borrar tras habilitar")
                },
            ) ?: return
        if (lockSnapshot.exists()) {
            lockRef.delete().awaitResult()
        }
    }

    override suspend fun setDisabledWithReason(uid: String, disabled: Boolean, byUid: String, reason: String) {
        try {
            // Si el claim email_verified del ID token está obsoleto, las reglas del
            // Creador rechazan la escritura. Se intenta refrescar antes de escribir.
            refreshAuthTokenBestEffort()
            val firestore = firestoreProvider()
            val docRef = document(uid)
            val lockRef = lockDocument(uid)
            val targetData = try {
                docRef.get(Source.SERVER).awaitResult().data
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo leer el perfil antes de auditar (${e.javaClass.simpleName})")
                null
            }
            val cleanReason = reason.trim().take(200)
            val safeReason = cleanReason.ifBlank { "Sin motivo especificado" }
            val data = mutableMapOf<String, Any>(
                "disabled" to disabled,
                "disabledAt" to if (disabled) FieldValue.serverTimestamp() else FieldValue.delete(),
                "disabledBy" to if (disabled) byUid else FieldValue.delete(),
                "disabledReason" to if (disabled) safeReason else FieldValue.delete()
            )
            val lockData = mapOf<String, Any>(
                "disabled" to true,
                "disabledAt" to FieldValue.serverTimestamp(),
                "disabledBy" to byUid,
                "disabledReason" to safeReason
            )
            val legacyData = mutableMapOf<String, Any>(
                "disabled" to disabled,
                "disabledAt" to if (disabled) FieldValue.serverTimestamp() else FieldValue.delete(),
                "disabledBy" to if (disabled) byUid else FieldValue.delete()
            )
            val usedMode = runAccountStateWritePlan(
                attempt = { mode ->
                    when (mode) {
                        AccountStateWriteMode.ATOMIC_WITH_LOCK -> {
                            val batch = firestore.batch()
                            batch.set(docRef, data, SetOptions.merge())
                            if (disabled) {
                                batch.set(lockRef, lockData, SetOptions.merge())
                            } else {
                                batch.delete(lockRef)
                            }
                            batch.commit().awaitResult()
                        }
                        AccountStateWriteMode.PROFILE_WITH_REASON -> {
                            docRef.set(data, SetOptions.merge()).awaitResult()
                            if (disabled) {
                                writeLockBestEffort(lockRef, lockData)
                            } else {
                                clearLockAfterProfileEnable(lockRef)
                            }
                        }
                        AccountStateWriteMode.LEGACY_PROFILE -> {
                            docRef.set(legacyData, SetOptions.merge()).awaitResult()
                            if (disabled) {
                                writeLockBestEffort(lockRef, lockData)
                            } else {
                                clearLockAfterProfileEnable(lockRef)
                            }
                        }
                    }
                },
                onPermissionDenied = { mode, error ->
                    AppLog.w(
                        TAG,
                        "Reglas de Firestore rechazaron ${mode.name}; probando compatibilidad " +
                            "(${error.javaClass.simpleName})"
                    )
                }
            )
            if (usedMode != AccountStateWriteMode.ATOMIC_WITH_LOCK) {
                AppLog.w(TAG, "Cambio aplicado en modo compatible ${usedMode.name}; publica firestore.rules actualizado para fijar el bloqueo")
            }
            // La auditoría es best-effort: si las reglas aún no incluyen creator_audit,
            // la inhabilitación ya quedó guardada y no se rompe el flujo del panel.
            try {
                recordAudit(uid, targetData, disabled, byUid, cleanReason)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "No se pudo guardar la auditoría (${e.javaClass.simpleName}: ${e.message})")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo actualizar el estado del usuario (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    private suspend fun recordAudit(
        targetUid: String,
        targetData: Map<String, Any?>?,
        disabled: Boolean,
        byUid: String,
        reason: String
    ) {
        val actorEmail = runCatching { FirebaseAuth.getInstance().currentUser?.email.orEmpty() }
            .getOrDefault("")
            .trim()
        val payload = mutableMapOf<String, Any>(
            "targetUid" to targetUid,
            "targetEmail" to (targetData?.get("email") as? String).orEmpty().trim().take(254),
            "targetName" to (targetData?.get("displayName") as? String).orEmpty().trim().take(120),
            "targetIsGuest" to (targetData?.get("isGuest") as? Boolean ?: false),
            "action" to if (disabled) CreatorAuditAction.DISABLE.wire else CreatorAuditAction.ENABLE.wire,
            "reason" to if (disabled) reason.trim().take(200).ifBlank { "Sin motivo especificado" } else "",
            "byUid" to byUid,
            "byEmail" to actorEmail,
            "createdAt" to FieldValue.serverTimestamp()
        )
        firestoreProvider().collection(AUDIT_COLLECTION).document().set(payload).awaitResult()
    }

    override suspend fun listAudit(limit: Int): List<CreatorAuditEntry> {
        val safeLimit = limit.coerceIn(1, MAX_AUDIT_QUERY)
        return try {
            val snapshot = firestoreProvider().collection(AUDIT_COLLECTION)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit.toLong())
                .get(Source.SERVER)
                .awaitResult()
            snapshot.documents.mapNotNull { doc -> parseAudit(doc.id, doc.data) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo cargar la auditoría (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }

    override suspend fun deleteAccountData(uid: String) {
        try {
            val firestore = firestoreProvider()
            val docRef = document(uid)
            // Subcolecciones de sincronización (v2). Se borran en lotes de 400.
            for (subcollection in SYNC_SUBCOLLECTIONS) {
                while (true) {
                    val snapshot = docRef.collection(subcollection)
                        .limit(DELETE_BATCH_SIZE.toLong())
                        .get(Source.SERVER)
                        .awaitResult()
                    if (snapshot.documents.isEmpty()) break
                    val batch = firestore.batch()
                    snapshot.documents.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().awaitResult()
                    if (snapshot.documents.size < DELETE_BATCH_SIZE) break
                }
            }
            // El documento principal guarda perfil, ajustes y (legacy v1) arrays de datos.
            docRef.delete().awaitResult()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudieron borrar los datos de la cuenta (${e.javaClass.simpleName}: ${e.message})")
            throw e
        }
    }
}

/** Gateway de borrado en Firestore con mensajes de error legibles para la UI. */
class FirestoreAccountDeletionGateway(
    private val remote: AccountDirectoryRemote = FirestoreAccountDirectoryRemote()
) : AccountDeletionGateway {
    override suspend fun deleteAccountData(uid: String) {
        try {
            remote.deleteAccountData(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException(AccountDirectoryRepository.friendlyFirestoreError(e), e)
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
                    "Firestore rechazó la operación. Publica las reglas actualizadas de firestore.rules o vuelve a iniciar sesión como Creador Oficial."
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
                accounts = filterAndSortAccounts(event.accounts),
                fromCache = event.fromCache,
                rawCount = event.rawCount,
                nextCursor = event.nextCursor
            )
            is AccountListEvent.Error -> AccountListEvent.Error(
                IllegalStateException(friendlyFirestoreError(event.error), event.error)
            )
        }
    }

    /** Lista las cuentas para el Panel del Creador (más recientes primero). */
    suspend fun listAccounts(): Result<List<AccountSummary>> = try {
        Result.success(filterAndSortAccounts(remote.list()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Listado de usuarios no disponible (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }

    /**
     * Búsqueda en servidor: consulta el directorio completo en Firestore (todas las
     * páginas) y aplica el filtro de texto, tipo, estado y orden. Así encuentra cuentas
     * que todavía no se habían cargado en la lista en vivo del panel.
     */
    suspend fun searchAccounts(
        query: String,
        kind: AccountKindFilter = AccountKindFilter.ALL,
        status: AccountStatusFilter = AccountStatusFilter.ALL,
        sort: AccountSortOrder = AccountSortOrder.RECENT
    ): Result<List<AccountSummary>> = try {
        Result.success(filterAndSortAccounts(remote.list(), query, status, sort, kind))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Búsqueda de usuarios no disponible (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }

    /** Carga una página adicional del directorio (máximo 100 documentos por consulta). */
    suspend fun loadAccountsPage(
        afterDocumentId: String?,
        limit: Int = ACCOUNT_PAGE_SIZE
    ): Result<AccountPage> = try {
        val safeLimit = limit.coerceIn(1, ACCOUNT_MAX_QUERY_LIMIT)
        val page = remote.loadAccountsPage(afterDocumentId, safeLimit)
        Result.success(page.copy(accounts = filterAndSortAccounts(page.accounts)))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Página de usuarios no disponible (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }

    /** Carga las últimas entradas de la auditoría del Creador (inhabilitaciones/habilitaciones). */
    suspend fun listAudit(limit: Int = 50): Result<List<CreatorAuditEntry>> = try {
        Result.success(remote.listAudit(limit))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w(TAG, "Auditoría no disponible (${e.javaClass.simpleName}: ${e.message})")
        Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
    }

    /** Actualiza el latido de presencia y el teléfono sin interrumpir la app si falla. */
    suspend fun touchPresence(
        uid: String,
        deviceBrand: String = "",
        deviceModel: String = ""
    ) {
        if (uid.isBlank()) return
        try {
            remote.touchPresence(uid, deviceBrand, deviceModel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "Presencia no actualizada (${e.javaClass.simpleName}: ${e.message})")
        }
    }

    suspend fun setDisabled(uid: String, disabled: Boolean, byUid: String): Result<Unit> =
        setDisabled(uid, disabled, byUid, if (disabled) "Sin motivo especificado" else "")

    /**
     * Cambia el estado de una cuenta con motivo obligatorio al inhabilitar.
     * El Creador Oficial nunca puede inhabilitarse a sí mismo (defensa adicional a las reglas).
     */
    suspend fun setDisabled(
        uid: String,
        disabled: Boolean,
        byUid: String,
        reason: String
    ): Result<Unit> {
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("La cuenta indicada no es válida."))
        }
        if (disabled && uid == byUid) {
            return Result.failure(IllegalStateException("El Creador Oficial no puede inhabilitar su propia cuenta."))
        }
        val cleanReason = reason.trim().take(200)
        if (disabled && cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Indica un motivo de al menos 3 caracteres para inhabilitar la cuenta."))
        }
        return try {
            remote.setDisabledWithReason(uid, disabled, byUid, cleanReason)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(TAG, "No se pudo cambiar el estado del usuario (${e.javaClass.simpleName}: ${e.message})")
            Result.failure(IllegalStateException(friendlyFirestoreError(e), e))
        }
    }
}
