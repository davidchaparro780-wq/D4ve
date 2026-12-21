package com.auraplayer.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.auraplayer.util.CreatorConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Configuración remota global de DaVE Player (Firestore `app_config/global`).
 *
 * Solo el Creador Oficial verificado puede escribirla; todos los clientes
 * autenticados pueden leerla y se conserva una caché local para arranques
 * offline o sesiones de invitado.
 */
data class GlobalConfig(
    val bannerEnabled: Boolean = false,
    val bannerText: String = "",
    val bannerSeverity: String = SEVERITY_INFO,
    val minVersionCode: Int = 0,
    val forceUpdate: Boolean = false,
    val updateMessage: String = "",
    val disabledSources: List<String> = emptyList(),
    val notebookRules: List<String> = emptyList(),
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val updatedAt: Long = 0L
) {
    companion object {
        const val SEVERITY_INFO = "info"
        const val SEVERITY_WARNING = "warning"
        const val SEVERITY_CRITICAL = "critical"
    }
}

/** Lógica pura de la configuración remota (sin Android/Firebase) para tests JVM. */
object GlobalConfigLogic {
    const val RULE_ROTATION_INTERVAL_MS = 8_000L
    const val MAX_RULES = 20
    const val MAX_RULE_CHARS = 180

    fun normalizeSeverity(raw: String?): String = when (raw?.trim()?.lowercase()) {
        GlobalConfig.SEVERITY_WARNING -> GlobalConfig.SEVERITY_WARNING
        GlobalConfig.SEVERITY_CRITICAL -> GlobalConfig.SEVERITY_CRITICAL
        else -> GlobalConfig.SEVERITY_INFO
    }

    /** Normaliza nombres de fuente a los canónicos de [SourceChainConfig.ORDERED_SOURCES]. */
    fun normalizeDisabledSources(raw: Iterable<String>): List<String> {
        val result = linkedSetOf<String>()
        raw.forEach { value ->
            val clean = value.trim().lowercase()
            if (clean.isEmpty()) return@forEach
            val canonical = SourceChainConfig.ORDERED_SOURCES.firstOrNull { it.equals(clean, ignoreCase = true) }
                ?: when (clean) {
                    "internet archive" -> "Archive"
                    "deezer preview", "deezer-preview" -> "Deezer"
                    "soulseek p2p" -> "Soulseek"
                    else -> null
                }
            if (canonical != null) result += canonical
        }
        return result.toList()
    }

    fun normalizeNotebookRules(raw: Iterable<String>): List<String> = raw
        .map { it.trim().replace(Regex("\\s+"), " ") }
        .filter { it.isNotBlank() }
        .map { if (it.length > MAX_RULE_CHARS) it.take(MAX_RULE_CHARS - 1).trimEnd() + "…" else it }
        .distinct()
        .take(MAX_RULES)

    fun sanitize(config: GlobalConfig): GlobalConfig = config.copy(
        bannerSeverity = normalizeSeverity(config.bannerSeverity),
        bannerText = config.bannerText.trim().take(300),
        minVersionCode = config.minVersionCode.coerceAtLeast(0),
        updateMessage = config.updateMessage.trim().take(500),
        disabledSources = normalizeDisabledSources(config.disabledSources),
        notebookRules = normalizeNotebookRules(config.notebookRules),
        maintenanceMessage = config.maintenanceMessage.trim().take(500),
        updatedAt = config.updatedAt.coerceAtLeast(0L)
    )

    /** Un banner crítico nunca se puede descartar; info/warning sí. */
    fun isBannerDismissible(config: GlobalConfig): Boolean =
        normalizeSeverity(config.bannerSeverity) != GlobalConfig.SEVERITY_CRITICAL

    fun bannerSignature(config: GlobalConfig): String =
        "${normalizeSeverity(config.bannerSeverity)}|${config.bannerText.trim()}"

    /** Devuelve el texto del banner si debe mostrarse, o null si está apagado/vacío/descartado. */
    fun activeBannerText(config: GlobalConfig, dismissedSignature: String?): String? {
        if (!config.bannerEnabled) return null
        val text = config.bannerText.trim()
        if (text.isBlank()) return null
        if (isBannerDismissible(config) && dismissedSignature == bannerSignature(config)) return null
        return text
    }

    /**
     * Puerta de versión no descartable:
     * - `versionCode < minVersionCode`, o
     * - `forceUpdate == true && minVersionCode > 0`.
     */
    fun isVersionBlocked(config: GlobalConfig, currentVersionCode: Int): Boolean {
        val min = config.minVersionCode.coerceAtLeast(0)
        if (min <= 0) return false
        return currentVersionCode < min || config.forceUpdate
    }

    fun versionGateMessage(config: GlobalConfig): String =
        config.updateMessage.ifBlank {
            "Esta versión de DaVE Player ya no es compatible. Instala la actualización más reciente para continuar."
        }

    /** Creador verificado = correo canónico en CreatorConfig + email verificado en Auth. */
    fun isVerifiedCreator(email: String?, emailVerified: Boolean): Boolean =
        emailVerified && CreatorConfig.isCreator(email)

    fun canWriteRemoteConfig(email: String?, emailVerified: Boolean): Boolean =
        isVerifiedCreator(email, emailVerified)

    /** Mantenimiento bloquea a todos salvo al creador verificado (bypass). */
    fun isMaintenanceBlocked(config: GlobalConfig, isVerifiedCreator: Boolean): Boolean =
        config.maintenanceMode && !isVerifiedCreator

    fun maintenanceMessage(config: GlobalConfig): String =
        config.maintenanceMessage.ifBlank {
            "DaVE Player está en mantenimiento. Volveremos muy pronto."
        }

    /** Rotación determinista de reglas del cuaderno; null si no hay reglas. */
    fun rotatingRule(rules: List<String>, tick: Int): String? {
        val clean = rules.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return null
        val index = ((tick % clean.size) + clean.size) % clean.size
        return clean[index]
    }

    fun nextRuleTick(rules: List<String>, currentTick: Int): Int {
        val size = rules.count { it.isNotBlank() }
        return if (size <= 1) 0 else (currentTick + 1) % size
    }
}

/** Serialización/parseo tolerante y caché local de [GlobalConfig]. */
object GlobalConfigParser {
    const val PREFS_NAME = "dave_global_config"
    const val KEY_JSON = "config_json"
    const val COLLECTION = "app_config"
    const val DOCUMENT = "global"

    fun parse(raw: String?): GlobalConfig? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(raw)
            val disabled = mutableListOf<String>()
            obj.optJSONArray("disabledSources")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "")
                    if (value.isNotBlank()) disabled += value
                }
            }
            val rules = mutableListOf<String>()
            obj.optJSONArray("notebookRules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "")
                    if (value.isNotBlank()) rules += value
                }
            }
            GlobalConfigLogic.sanitize(
                GlobalConfig(
                    bannerEnabled = obj.optBoolean("bannerEnabled", false),
                    bannerText = obj.optString("bannerText", ""),
                    bannerSeverity = obj.optString("bannerSeverity", GlobalConfig.SEVERITY_INFO),
                    minVersionCode = obj.optInt("minVersionCode", 0),
                    forceUpdate = obj.optBoolean("forceUpdate", false),
                    updateMessage = obj.optString("updateMessage", ""),
                    disabledSources = disabled,
                    notebookRules = rules,
                    maintenanceMode = obj.optBoolean("maintenanceMode", false),
                    maintenanceMessage = obj.optString("maintenanceMessage", ""),
                    updatedAt = obj.optLong("updatedAt", 0L)
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    fun toJson(config: GlobalConfig): String {
        val clean = GlobalConfigLogic.sanitize(config)
        return JSONObject().apply {
            put("bannerEnabled", clean.bannerEnabled)
            put("bannerText", clean.bannerText)
            put("bannerSeverity", clean.bannerSeverity)
            put("minVersionCode", clean.minVersionCode)
            put("forceUpdate", clean.forceUpdate)
            put("updateMessage", clean.updateMessage)
            put("disabledSources", JSONArray(clean.disabledSources))
            put("notebookRules", JSONArray(clean.notebookRules))
            put("maintenanceMode", clean.maintenanceMode)
            put("maintenanceMessage", clean.maintenanceMessage)
            put("updatedAt", clean.updatedAt)
        }.toString()
    }

    fun fromPrefs(prefs: SharedPreferences?): GlobalConfig {
        val raw = runCatching { prefs?.getString(KEY_JSON, null) }.getOrNull()
        return parse(raw) ?: GlobalConfig()
    }

    fun saveToPrefs(prefs: SharedPreferences?, config: GlobalConfig) {
        runCatching {
            prefs?.edit()?.putString(KEY_JSON, toJson(config))?.apply()
        }
    }
}

/**
 * Estado observable global de la configuración remota. Mantiene sincronizada la
 * caché local y el override de fuentes deshabilitadas en [SourceChainConfig].
 */
object GlobalConfigStore {
    private val _config = MutableStateFlow(GlobalConfig())
    val config: StateFlow<GlobalConfig> = _config.asStateFlow()

    @Volatile
    private var appPrefs: SharedPreferences? = null

    fun attach(context: Context) {
        if (appPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences(
            GlobalConfigParser.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        appPrefs = prefs
        val cached = GlobalConfigParser.fromPrefs(prefs)
        _config.value = cached
        SourceChainConfig.setRemoteDisabledSources(cached.disabledSources)
    }

    fun apply(config: GlobalConfig, persist: Boolean = true) {
        val clean = GlobalConfigLogic.sanitize(config)
        _config.value = clean
        if (persist) GlobalConfigParser.saveToPrefs(appPrefs, clean)
        SourceChainConfig.setRemoteDisabledSources(clean.disabledSources)
    }

    fun current(): GlobalConfig = _config.value
}
