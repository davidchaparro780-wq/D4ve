package com.auraplayer.data.repository

import android.content.Context
import com.auraplayer.util.AppLog
import com.auraplayer.util.CreatorConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Repositorio de la configuración remota (`app_config/global`).
 *
 * - Lectura: todos los clientes autenticados; se cachea localmente y cualquier
 *   fallo (offline, permisos, rate limit) degrada silenciosamente a la caché.
 * - Escritura: SOLO el Creador Oficial verificado. Se comprueba tanto el perfil
 *   recibido como el usuario real de FirebaseAuth antes de tocar Firestore.
 */
class GlobalConfigRepository(
    context: Context? = null,
    private val remoteReader: (suspend () -> String?)? = null,
    private val remoteWriter: (suspend (String) -> Unit)? = null
) {
    private val tag = "GlobalConfigRepository"
    private val appPrefs = context?.applicationContext?.let {
        GlobalConfigStore.attach(it)
        it.getSharedPreferences(GlobalConfigParser.PREFS_NAME, Context.MODE_PRIVATE)
    }

    init {
        if (context != null) GlobalConfigStore.attach(context.applicationContext)
    }

    fun cached(): GlobalConfig {
        val stored = appPrefs?.let { GlobalConfigParser.fromPrefs(it) }
        return stored ?: GlobalConfigStore.current()
    }

    /** Lee `app_config/global`; si falla conserva la caché local sin romper la app. */
    suspend fun refresh(): Result<GlobalConfig> = withContext(Dispatchers.IO) {
        val cachedConfig = cached()
        try {
            val raw = remoteReader?.invoke() ?: readRemote()
            if (raw.isNullOrBlank()) {
                // Documento inexistente: se mantiene la última configuración conocida.
                GlobalConfigStore.apply(cachedConfig, persist = appPrefs != null)
                return@withContext Result.success(cachedConfig)
            }
            val parsed = GlobalConfigParser.parse(raw)
                ?: return@withContext Result.failure(IllegalStateException("Configuración remota inválida"))
            GlobalConfigStore.apply(parsed, persist = appPrefs != null)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo leer la configuración remota; usando caché local (${e.javaClass.simpleName})")
            GlobalConfigStore.apply(cachedConfig, persist = false)
            Result.failure(e)
        }
    }

    /**
     * Publica la configuración en Firestore. Verifica el guard de creador ANTES
     * de cualquier escritura; un no-creador o correo no verificado nunca escribe.
     */
    suspend fun publish(
        config: GlobalConfig,
        actorEmail: String?,
        actorEmailVerified: Boolean
    ): Result<GlobalConfig> = withContext(Dispatchers.IO) {
        if (!GlobalConfigLogic.canWriteRemoteConfig(actorEmail, actorEmailVerified)) {
            return@withContext Result.failure(
                SecurityException("Solo el Creador Oficial verificado puede cambiar los interruptores remotos.")
            )
        }
        // Con Firestore real se revalida además el usuario autenticado de FirebaseAuth.
        if (remoteWriter == null) {
            val authUser = try {
                FirebaseAuth.getInstance().currentUser
            } catch (e: Exception) {
                null
            }
            val authOk = authUser != null &&
                authUser.isEmailVerified &&
                CreatorConfig.isCreator(authUser.email)
            if (!authOk) {
                return@withContext Result.failure(
                    SecurityException("La sesión de Firebase no corresponde al Creador Oficial verificado.")
                )
            }
        }
        val normalized = GlobalConfigLogic.sanitize(
            config.copy(updatedAt = System.currentTimeMillis())
        )
        try {
            val json = GlobalConfigParser.toJson(normalized)
            if (remoteWriter != null) remoteWriter.invoke(json) else writeRemote(json)
            GlobalConfigStore.apply(normalized, persist = true)
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w(tag, "No se pudo publicar la configuración remota (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    private suspend fun readRemote(): String? {
        val db = FirebaseFirestore.getInstance()
        val snapshot = db.collection(GlobalConfigParser.COLLECTION)
            .document(GlobalConfigParser.DOCUMENT)
            .get()
            .awaitTask()
        return if (snapshot.exists()) snapshot.data?.let { map -> mapToJson(map) } else null
    }

    private suspend fun writeRemote(json: String) {
        val db = FirebaseFirestore.getInstance()
        val data = jsonObjectToMap(org.json.JSONObject(json))
        db.collection(GlobalConfigParser.COLLECTION)
            .document(GlobalConfigParser.DOCUMENT)
            .set(data, SetOptions.merge())
            .awaitTask()
    }

    private fun mapToJson(map: Map<String, Any?>): String = org.json.JSONObject().apply {
        map.forEach { (key, value) ->
            when (value) {
                null -> put(key, org.json.JSONObject.NULL)
                is Map<*, *> -> put(key, org.json.JSONObject(value))
                is List<*> -> put(key, org.json.JSONArray(value))
                else -> put(key, value)
            }
        }
    }.toString()

    private fun jsonObjectToMap(obj: org.json.JSONObject): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = when (val value = obj.get(key)) {
                org.json.JSONObject.NULL -> null
                is org.json.JSONArray -> {
                    val list = mutableListOf<Any?>()
                    for (i in 0 until value.length()) list += value.opt(i)
                    list
                }
                is org.json.JSONObject -> jsonObjectToMap(value)
                else -> value
            }
        }
        return result
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { cont ->
            addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    cont.resume(task.result)
                } else {
                    cont.resumeWithException(task.exception ?: IllegalStateException("Error de Firestore"))
                }
            }
        }
}
